package dev.stray.client.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.visual.SpaceRoof;
import dev.stray.client.util.SafeFiles;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * The world editor's block layer: purely visual. The client's world data is never changed, so
 * movement, collisions, clicks, fluids, other mods and the server all see the real blocks, as
 * if no edit existed. Edits only go into the copies of chunk sections the renderer builds its
 * meshes from (vanilla's {@code SectionCopy} and Sodium's {@code ClonedChunkSection}), see
 * {@link #decorated}.
 *
 * <p>Two kinds of edits, saved per {@link EditArea} (island, dungeon floor, Kuudra tier):
 * placed blocks (one position, one block; air means "removed") and replace rules (every block
 * of one type shows as another, in every chunk).
 */
public final class GhostBlocks {
	/** Biggest number of placed positions one area keeps. */
	public static final int MAX_PLACED = 2_000_000;
	public static final int MAX_RULES = 64;
	private static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("stray").resolve("editor");

	public static final class Rule {
		public final Block from;
		public final BlockState to;
		private final Reference2ObjectOpenHashMap<BlockState, BlockState> forward = new Reference2ObjectOpenHashMap<>();

		Rule(Block from, BlockState to) {
			this.from = from;
			this.to = to;
		}

		synchronized BlockState apply(BlockState original) {
			BlockState out = forward.get(original);
			if (out == null) {
				out = reshape(original, to);
				forward.put(original, out);
			}
			return out;
		}
	}

	/** The placed blocks of one 16x16x16 section. */
	private static final class Placed {
		static final int SIZE = 4096;
		final BlockState[] states = new BlockState[SIZE];
		int count;
		/** Goes up with every edit, so a merged section knows when it's outdated. */
		int version;

		void set(long pos, BlockState state) {
			int i = (BlockPos.getY(pos) & 15) << 8 | (BlockPos.getZ(pos) & 15) << 4 | BlockPos.getX(pos) & 15;
			count += (state == null ? 0 : 1) - (states[i] == null ? 0 : 1);
			states[i] = state;
			version++;
		}
	}

	/** One area's saved edits. */
	private static final class Area {
		final String key;
		final Long2ObjectOpenHashMap<BlockState> placed = new Long2ObjectOpenHashMap<>();
		/** Section key -> placed blocks in it. */
		final Long2ObjectOpenHashMap<Placed> bySection = new Long2ObjectOpenHashMap<>();
		final List<Rule> rules = new ArrayList<>();

		Area(String key) {
			this.key = key;
		}

		void put(long pos, BlockState state) {
			placed.put(pos, state);
			bySection.computeIfAbsent(sectionOf(pos), k -> new Placed()).set(pos, state);
		}

		void remove(long pos) {
			if (placed.remove(pos) != null) {
				long section = sectionOf(pos);
				Placed in = bySection.get(section);
				in.set(pos, null);
				if (in.count == 0) {
					bySection.remove(section);
				}
			}
		}

		boolean empty() {
			return placed.isEmpty() && rules.isEmpty();
		}
	}

	/** The loaded edits; only set while {@link #level} is. */
	private static Area area;
	private static ClientLevel level;
	private static final Reference2ObjectOpenHashMap<Block, Rule> BY_FROM = new Reference2ObjectOpenHashMap<>();

	/** Sections edited so far while {@link #bulk} runs, else null. */
	private static LongOpenHashSet bulkSections;
	private static int rulesVersion;
	private static boolean dirty;
	private static long saveAt;
	/** Where-am-I bookkeeping. */
	private static String pendingKey;
	private static int pendingTicks;
	private static int settleTicks;
	private static String loadingKey;
	private static CompletableFuture<Area> loading;
	private static int redrawAgain;
	private static int redrawAt;

	private GhostBlocks() {
	}

	private static long sectionOf(long pos) {
		return SectionPos.asLong(BlockPos.getX(pos) >> 4, BlockPos.getY(pos) >> 4, BlockPos.getZ(pos) >> 4);
	}

	/** Edits are drawn right now (an area is loaded, edits are shown, and it's this world). */
	public static boolean applied() {
		return area != null && StrayConfig.get().editorShowEdits && Minecraft.getInstance().level == level;
	}

	// ------------------------------------------------------------------ the render hook

	/** Whether {@link #decorated} would change anything in this section (checked before copying it). */
	public static boolean touches(Level from, int sx, int sy, int sz) {
		return from == level && applied() && (!BY_FROM.isEmpty() || area.bySection.containsKey(SectionPos.asLong(sx, sy, sz)));
	}

	/**
	 * The section as it should be drawn: rules first (every block of a type), then placed blocks on top.
	 * Renderers ask for the same section again and again (also as a neighbour) on the render thread, so the
	 * result is kept on the section until its blocks or its edits change. Shared: never write to it.
	 */
	public static PalettedContainer<BlockState> decorated(Level from, LevelChunkSection section, int sx, int sy, int sz) {
		if (from != level || !applied() || !(section instanceof GhostSection ghost)) {
			return null;
		}
		Placed placed = area.bySection.get(SectionPos.asLong(sx, sy, sz));
		int edits = placed == null ? 0 : placed.version;
		if (ghost.stray$merged() instanceof Merged merged && merged.placed == placed && merged.edits == edits && merged.rules == rulesVersion) {
			return merged.states;
		}
		PalettedContainer<BlockState> states = section.getStates().copy();
		try {
			if (!BY_FROM.isEmpty() && states.maybeHas(state -> BY_FROM.containsKey(state.getBlock()))) {
				for (int y = 0; y < 16; y++) {
					for (int z = 0; z < 16; z++) {
						for (int x = 0; x < 16; x++) {
							BlockState state = states.get(x, y, z);
							Rule rule = BY_FROM.get(state.getBlock());
							if (rule != null) {
								states.getAndSetUnchecked(x, y, z, rule.apply(state));
							}
						}
					}
				}
			}
			if (placed != null) {
				for (int i = 0; i < Placed.SIZE; i++) {
					BlockState state = placed.states[i];
					if (state != null) {
						states.getAndSetUnchecked(i & 15, i >> 8, i >> 4 & 15, state);
					}
				}
			}
		} catch (RuntimeException e) {
			// Never break chunk rendering over an edit.
		}
		ghost.stray$setMerged(new Merged(states, placed, edits, rulesVersion));
		return states;
	}

	private record Merged(PalettedContainer<BlockState> states, Placed placed, int edits, int rules) {
	}

	/**
	 * Sections that hold only air are skipped by the renderers, so a section with placed blocks
	 * is marked as "not empty" (see GhostSectionMixin).
	 */
	public static void onChunkLoaded(LevelChunk chunk) {
		if (chunk != null && area != null && chunk.getLevel() == level) {
			tagChunk(chunk);
		}
	}

	private static void tagChunk(LevelChunk chunk) {
		LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sections.length; i++) {
			long key = SectionPos.asLong(chunk.getPos().x(), chunk.getSectionYFromSectionIndex(i), chunk.getPos().z());
			if (area.bySection.containsKey(key)) {
				tag(sections[i], key);
			}
		}
	}

	private static void tag(LevelChunkSection section, long key) {
		if (section instanceof GhostSection ghost && !ghost.stray$ghost()) {
			ghost.stray$setGhost(true);
			if (ghost.stray$reallyEmpty()) {
				level.getChunkSource().getLightEngine().updateSectionStatus(SectionPos.of(key), false);
				// The renderer keeps its own list of empty sections it never draws.
				level.getChunkSource().onSectionEmptinessChanged(SectionPos.x(key), SectionPos.y(key), SectionPos.z(key), false);
			}
		}
	}

	/** Implemented on LevelChunkSection by GhostSectionMixin. */
	public interface GhostSection {
		boolean stray$ghost();

		void stray$setGhost(boolean ghost);

		boolean stray$reallyEmpty();

		/** The section with its edits merged in, or null when its blocks changed since. */
		Object stray$merged();

		void stray$setMerged(Object merged);
	}

	// ------------------------------------------------------------------ redrawing

	/** Runs many edits in one go: every section they touch is redrawn once at the end instead of per block. */
	public static void bulk(Runnable edits) {
		if (bulkSections != null) {
			edits.run();
			return;
		}
		LongOpenHashSet sections = new LongOpenHashSet();
		bulkSections = sections;
		try {
			edits.run();
		} finally {
			bulkSections = null;
			for (long key : sections) {
				redrawn(key);
			}
		}
	}

	/** Draws a section again, and lets the space roof know its blocks look different now. */
	private static void redrawn(long section) {
		int sx = SectionPos.x(section);
		int sy = SectionPos.y(section);
		int sz = SectionPos.z(section);
		level.setSectionDirtyWithNeighbors(sx, sy, sz);
		SpaceRoof.onEdited(sx, sy, sz);
	}

	/** Redraws every loaded section that has placed blocks or blocks the rules of {@code of} touch. */
	private static void redrawAll(Area of) {
		if (Minecraft.getInstance().player == null) {
			return;
		}
		for (long key : of.bySection.keySet()) {
			redrawn(key);
		}
		if (of.rules.isEmpty()) {
			return;
		}
		Set<Block> blocks = new HashSet<>();
		for (Rule rule : of.rules) {
			blocks.add(rule.from);
		}
		forEachLoaded(chunk -> {
			LevelChunkSection[] sections = chunk.getSections();
			for (int i = 0; i < sections.length; i++) {
				LevelChunkSection section = sections[i];
				if (section != null && !section.hasOnlyAir() && section.maybeHas(state -> blocks.contains(state.getBlock()))) {
					redrawn(SectionPos.asLong(chunk.getPos().x(), chunk.getSectionYFromSectionIndex(i), chunk.getPos().z()));
				}
			}
		});
	}

	/** Every chunk the client has around the player. */
	public static void forEachLoaded(Consumer<LevelChunk> action) {
		Minecraft client = Minecraft.getInstance();
		ClientLevel world = client.level;
		if (world == null || client.player == null) {
			return;
		}
		int radius = Math.max(client.options.renderDistance().get(), 2) + 5;
		int pcx = client.player.blockPosition().getX() >> 4;
		int pcz = client.player.blockPosition().getZ() >> 4;
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				LevelChunk chunk = world.getChunkSource().getChunk(pcx + dx, pcz + dz, ChunkStatus.FULL, false);
				if (chunk != null) {
					action.accept(chunk);
				}
			}
		}
	}

	private static void showArea() {
		forEachLoaded(GhostBlocks::tagChunk);
		redrawAll(area);
	}

	// ------------------------------------------------------------------ edits

	public static boolean ready() {
		return area != null;
	}

	public static String areaKey() {
		return area == null ? null : area.key;
	}

	public static int placedCount() {
		return area == null ? 0 : area.placed.size();
	}

	public static List<Rule> rules() {
		return area == null ? List.of() : Collections.unmodifiableList(area.rules);
	}

	/** What the editor put at {@code pos}, or null when the position isn't edited. */
	public static BlockState placedAt(BlockPos pos) {
		return area == null ? null : area.placed.get(pos.asLong());
	}

	/** What the world shows at {@code pos}, edits included. */
	public static BlockState shown(BlockPos pos) {
		ClientLevel world = Minecraft.getInstance().level;
		return world == null ? Blocks.AIR.defaultBlockState() : shown(pos, world.getBlockState(pos));
	}

	/** {@code real} as it is drawn at {@code pos}. */
	public static BlockState shown(BlockPos pos, BlockState real) {
		if (!applied()) {
			return real;
		}
		BlockState placed = area.placed.get(pos.asLong());
		if (placed != null) {
			return placed;
		}
		Rule rule = BY_FROM.get(real.getBlock());
		return rule == null ? real : rule.apply(real);
	}

	/**
	 * The world as it is drawn now, edits included, for reading on another thread (the space roof's
	 * builds). Null when nothing is edited here. Blocks placed while it is read may or may not show up;
	 * {@link #redrawn} tells the roof to build again then.
	 */
	public static View view() {
		if (!applied() || area.empty()) {
			return null;
		}
		return new View(level, new Long2ObjectOpenHashMap<>(area.bySection), new Reference2ObjectOpenHashMap<>(BY_FROM));
	}

	public static final class View {
		private final Level world;
		private final Long2ObjectOpenHashMap<Placed> bySection;
		private final Reference2ObjectOpenHashMap<Block, Rule> byFrom;

		private View(Level world, Long2ObjectOpenHashMap<Placed> bySection, Reference2ObjectOpenHashMap<Block, Rule> byFrom) {
			this.world = world;
			this.bySection = bySection;
			this.byFrom = byFrom;
		}

		public BlockState at(BlockPos pos) {
			Placed in = bySection.get(SectionPos.asLong(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4));
			BlockState placed = in == null ? null : in.states[(pos.getY() & 15) << 8 | (pos.getZ() & 15) << 4 | pos.getX() & 15];
			if (placed != null) {
				return placed;
			}
			BlockState real = world.getBlockState(pos);
			Rule rule = byFrom.isEmpty() ? null : byFrom.get(real.getBlock());
			return rule == null ? real : rule.apply(real);
		}
	}

	/** Every placed block in this place (position as a long, state). */
	public static void forEachPlaced(BiConsumer<Long, BlockState> action) {
		if (area == null) {
			return;
		}
		for (Long2ObjectMap.Entry<BlockState> entry : area.placed.long2ObjectEntrySet()) {
			action.accept(entry.getLongKey(), entry.getValue());
		}
	}

	/** {@code real} with only the replace rules applied (what a whole-type search matches on). */
	public static Block ruled(Block real) {
		if (!applied()) {
			return real;
		}
		Rule rule = BY_FROM.get(real);
		return rule == null ? real : rule.to.getBlock();
	}

	/**
	 * Shows {@code state} at {@code pos} (air hides the block there). {@code null} undoes the
	 * edit and shows the real block again. Returns false when the area is full.
	 */
	public static boolean set(BlockPos pos, BlockState state) {
		if (area == null) {
			return false;
		}
		long key = pos.asLong();
		BlockState old = area.placed.get(key);
		if (old == state) {
			return true;
		}
		if (state == null) {
			area.remove(key);
		} else {
			if (old == null && area.placed.size() >= MAX_PLACED) {
				return false;
			}
			area.put(key, state);
			LevelChunk chunk = level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false);
			int index = chunk == null ? -1 : chunk.getSectionIndex(pos.getY());
			if (index >= 0 && index < chunk.getSections().length) {
				tag(chunk.getSection(index), sectionOf(key));
			}
		}
		if (bulkSections != null && applied()) {
			bulkSections.add(sectionOf(key));
		} else if (applied()) {
			redrawn(sectionOf(key));
		}
		changed();
		return true;
	}

	/** Adds (or changes) the rule that shows every {@code from} as {@code to}. */
	public static boolean addRule(Block from, BlockState to) {
		if (area == null || from == null || to == null || from == Blocks.AIR || to.getBlock() == from) {
			return false;
		}
		List<Rule> next = new ArrayList<>(area.rules);
		next.removeIf(rule -> rule.from == from);
		if (next.size() >= MAX_RULES) {
			return false;
		}
		next.add(new Rule(from, to));
		replaceRules(next);
		return true;
	}

	public static void removeRule(Block from) {
		if (area == null) {
			return;
		}
		List<Rule> next = new ArrayList<>(area.rules);
		next.removeIf(rule -> rule.from == from);
		replaceRules(next);
	}

	/** The rule for {@code from} blocks, or null. */
	public static Rule ruleFor(Block from) {
		for (Rule rule : rules()) {
			if (rule.from == from) {
				return rule;
			}
		}
		return null;
	}

	/** Swaps the rule list and redraws what it touches. */
	public static void replaceRules(List<Rule> rules) {
		if (area == null) {
			return;
		}
		Area touched = new Area(area.key);
		touched.rules.addAll(area.rules);
		touched.rules.addAll(rules);
		area.rules.clear();
		area.rules.addAll(rules);
		rebuildRuleIndex();
		if (applied()) {
			redrawAll(touched);
		}
		changed();
	}

	private static void rebuildRuleIndex() {
		rulesVersion++;
		BY_FROM.clear();
		for (Rule rule : area.rules) {
			BY_FROM.put(rule.from, rule);
		}
	}

	/** Removes every edit in the current area. */
	public static void clearArea() {
		if (area == null) {
			return;
		}
		Area old = area;
		area = new Area(old.key);
		rebuildRuleIndex();
		redrawAll(old);
		changed();
	}

	/** Show / hide all edits without forgetting them. */
	public static void setShown(boolean shown) {
		StrayConfig config = StrayConfig.get();
		if (config.editorShowEdits == shown) {
			return;
		}
		config.editorShowEdits = shown;
		config.save();
		if (ready()) {
			if (shown) {
				forEachLoaded(GhostBlocks::tagChunk);
			}
			redrawAll(area);
		}
	}

	private static void changed() {
		dirty = true;
		saveAt = System.currentTimeMillis() + 2500;
	}

	// ------------------------------------------------------------------ area tracking

	/** End of every client tick: follows the area you are in and saves pending changes. */
	public static void tick(Minecraft client) {
		if (client.level != level) {
			// New world or dimension, or none: wait a little for the scoreboard to say where we are.
			saveNow();
			area = null;
			BY_FROM.clear();
			level = client.level;
			pendingKey = null;
			pendingTicks = 0;
			settleTicks = 40;
			loading = null;
		}
		if (level == null) {
			return;
		}
		if (settleTicks > 0) {
			settleTicks--;
		} else {
			String key = EditArea.key();
			String current = areaKey();
			if (key != null && !key.equals(current)) {
				if (key.equals(pendingKey)) {
					pendingTicks++;
				} else {
					pendingKey = key;
					pendingTicks = 0;
				}
				// A new place has to stay the same for a second, so a flickering scoreboard
				// doesn't swap edits back and forth.
				if (pendingTicks >= (current == null ? 5 : 20) && loaded(key)) {
					Area old = area;
					saveNow();
					area = loading.join();
					loading = null;
					rebuildRuleIndex();
					WorldEditor.forgetHistory();
					pendingKey = null;
					pendingTicks = 0;
					if (old != null) {
						redrawAll(old);
					}
					if (StrayConfig.get().editorShowEdits) {
						showArea();
						// Sections the renderer only starts tracking a little later get redrawn too.
						redrawAgain = 3;
						redrawAt = 20;
					}
				}
			} else {
				pendingKey = null;
				pendingTicks = 0;
			}
		}
		if (redrawAgain > 0 && --redrawAt <= 0) {
			redrawAgain--;
			redrawAt = 40;
			if (applied()) {
				showArea();
			}
		}
		if (dirty && System.currentTimeMillis() >= saveAt) {
			saveNow();
		}
	}

	// ------------------------------------------------------------------ saving

	public static void saveNow() {
		if (!dirty || area == null) {
			dirty = false;
			return;
		}
		dirty = false;
		Path file = DIR.resolve(area.key + ".json");
		try {
			Files.createDirectories(DIR);
			if (area.empty()) {
				Files.deleteIfExists(file);
				return;
			}
			SafeFiles.write(file, toJson(area).toString());
		} catch (IOException | RuntimeException e) {
			dirty = true;
			saveAt = System.currentTimeMillis() + 10_000;
		}
	}

	private static JsonObject toJson(Area of) {
		JsonObject root = new JsonObject();
		root.addProperty("v", 1);
		root.addProperty("area", of.key);
		Object2IntOpenHashMap<BlockState> ids = new Object2IntOpenHashMap<>();
		ids.defaultReturnValue(-1);
		JsonArray states = new JsonArray();
		StringBuilder placed = new StringBuilder(of.placed.size() * 16);
		for (Long2ObjectMap.Entry<BlockState> entry : of.placed.long2ObjectEntrySet()) {
			int id = ids.getInt(entry.getValue());
			if (id < 0) {
				id = states.size();
				ids.put(entry.getValue(), id);
				states.add(BlockStateParser.serialize(entry.getValue()));
			}
			long pos = entry.getLongKey();
			if (!placed.isEmpty()) {
				placed.append(' ');
			}
			placed.append(BlockPos.getX(pos)).append(',').append(BlockPos.getY(pos)).append(',').append(BlockPos.getZ(pos)).append(',').append(id);
		}
		root.add("states", states);
		root.addProperty("placed", placed.toString());
		JsonArray rules = new JsonArray();
		for (Rule rule : of.rules) {
			JsonObject row = new JsonObject();
			row.addProperty("from", BuiltInRegistries.BLOCK.getKey(rule.from).toString());
			row.addProperty("to", BlockStateParser.serialize(rule.to));
			rules.add(row);
		}
		root.add("rules", rules);
		return root;
	}

	/** Starts reading the edits for {@code key} if needed; true once they're there. Big ones are read in the background. */
	private static boolean loaded(String key) {
		if (loading == null || !key.equals(loadingKey)) {
			saveNow();
			loadingKey = key;
			long size;
			try {
				size = Files.size(DIR.resolve(key + ".json"));
			} catch (IOException e) {
				size = 0;
			}
			loading = size < 500_000 ? CompletableFuture.completedFuture(load(key)) : CompletableFuture.supplyAsync(() -> load(key));
		}
		return loading.isDone();
	}

	private static Area load(String key) {
		Area out = new Area(key);
		Path file = DIR.resolve(key + ".json");
		if (!Files.isRegularFile(file)) {
			return out;
		}
		try {
			fill(out, JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject());
		} catch (IOException | RuntimeException e) {
			// A broken file starts the area empty; the next save replaces it.
		}
		return out;
	}

	private static void fill(Area out, JsonObject root) {
		List<BlockState> states = new ArrayList<>();
		if (root.has("states")) {
			for (JsonElement element : root.getAsJsonArray("states")) {
				states.add(parseState(element.getAsString()));
			}
		}
		String placed = root.has("placed") ? root.get("placed").getAsString() : "";
		for (String part : placed.split(" ")) {
			String[] bits = part.split(",");
			if (bits.length != 4) {
				continue;
			}
			int id = Integer.parseInt(bits[3]);
			if (id < 0 || id >= states.size() || states.get(id) == null) {
				continue;
			}
			out.put(BlockPos.asLong(Integer.parseInt(bits[0]), Integer.parseInt(bits[1]), Integer.parseInt(bits[2])), states.get(id));
			if (out.placed.size() >= MAX_PLACED) {
				break;
			}
		}
		if (root.has("rules")) {
			for (JsonElement element : root.getAsJsonArray("rules")) {
				JsonObject row = element.getAsJsonObject();
				BlockState from = parseState(row.get("from").getAsString());
				BlockState to = parseState(row.get("to").getAsString());
				if (from != null && to != null && from.getBlock() != to.getBlock() && out.rules.size() < MAX_RULES) {
					out.rules.add(new Rule(from.getBlock(), to));
				}
			}
		}
	}

	// ------------------------------------------------------------------ sharing

	private static final String CODE_PREFIX = "stray-build:";

	/** A shared build: where it was made, its placed blocks, its replace rules and how many entries couldn't be read. */
	public record Build(String area, Long2ObjectOpenHashMap<BlockState> placed, List<Rule> rules, int skipped) {
	}

	public static Path sharedDir() {
		return DIR.resolve("shared");
	}

	/** Writes this place's edits to {@code config/stray/editor/shared}. Returns the file, or null. */
	public static Path exportFile() {
		if (area == null || area.empty()) {
			return null;
		}
		try {
			String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
			Path file = sharedDir().resolve(area.key + "_" + stamp + ".json");
			SafeFiles.write(file, toJson(area).toString());
			return file;
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	/** This place's edits as one line of text to paste to someone (null when too big or empty). */
	public static String shareCode() {
		if (area == null || area.empty()) {
			return null;
		}
		try {
			ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
				gzip.write(toJson(area).toString().getBytes(StandardCharsets.UTF_8));
			}
			String code = CODE_PREFIX + Base64.getEncoder().encodeToString(bytes.toByteArray());
			return code.length() > 4_000_000 ? null : code;
		} catch (IOException e) {
			return null;
		}
	}

	/** Reads a share code or a build file's text. Returns null when it isn't one. */
	public static Build readBuild(String text) {
		if (text == null) {
			return null;
		}
		try {
			String json = text.trim();
			if (json.startsWith(CODE_PREFIX)) {
				byte[] packed = Base64.getDecoder().decode(json.substring(CODE_PREFIX.length()).trim());
				try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(packed))) {
					json = new String(gzip.readAllBytes(), StandardCharsets.UTF_8);
				}
			}
			if (!json.startsWith("{")) {
				return null;
			}
			JsonObject root = JsonParser.parseString(json).getAsJsonObject();
			if (!root.has("placed") && !root.has("rules")) {
				return readBlockConfig(root);
			}
			Area read = new Area(root.has("area") ? root.get("area").getAsString() : "");
			fill(read, root);
			return new Build(read.key, read.placed, read.rules, 0);
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	/**
	 * A "cb" block config: {@code {"minecraft:overworld": {"x,y,z": "minecraft:stone", ...}}}. A "!" in front
	 * of a block is a flag of the mod it comes from; the block shown there is the same. Returns null when it isn't one.
	 */
	private static Build readBlockConfig(JsonObject root) {
		ClientLevel world = Minecraft.getInstance().level;
		String here = world == null ? "" : world.dimension().identifier().toString();
		JsonObject blocks = null;
		for (var entry : root.entrySet()) {
			if (entry.getValue().isJsonObject() && (blocks == null || entry.getKey().equals(here))) {
				blocks = entry.getValue().getAsJsonObject();
			}
		}
		if (blocks == null) {
			return null;
		}
		Long2ObjectOpenHashMap<BlockState> placed = new Long2ObjectOpenHashMap<>(blocks.size());
		Map<String, BlockState> states = new HashMap<>();
		int skipped = 0;
		for (var entry : blocks.entrySet()) {
			String[] bits = entry.getKey().split(",");
			BlockState state = null;
			if (bits.length == 3 && entry.getValue().isJsonPrimitive()) {
				String name = entry.getValue().getAsString();
				state = states.computeIfAbsent(name, raw -> parseState(raw.startsWith("!") ? raw.substring(1) : raw));
			}
			if (state == null || placed.size() >= MAX_PLACED) {
				skipped++;
				continue;
			}
			try {
				placed.put(BlockPos.asLong(Integer.parseInt(bits[0].trim()), Integer.parseInt(bits[1].trim()), Integer.parseInt(bits[2].trim())), state);
			} catch (NumberFormatException e) {
				skipped++;
			}
		}
		return placed.isEmpty() ? null : new Build("", placed, List.of(), skipped);
	}

	public static Build readBuild(Path file) {
		try {
			return readBuild(Files.readString(file, StandardCharsets.UTF_8));
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	/** Build files in the shared folder, newest first. */
	public static List<Path> sharedFiles() {
		try (var stream = Files.list(sharedDir())) {
			return stream.filter(path -> path.getFileName().toString().endsWith(".json"))
				.sorted((a, b) -> {
					try {
						return Files.getLastModifiedTime(b).compareTo(Files.getLastModifiedTime(a));
					} catch (IOException e) {
						return 0;
					}
				})
				.limit(30)
				.toList();
		} catch (IOException | RuntimeException e) {
			return List.of();
		}
	}

	public static BlockState parseState(String text) {
		try {
			return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, text, false).blockState();
		} catch (Exception e) {
			return null;
		}
	}

	public static String describe(BlockState state) {
		return state == null ? "" : BlockStateParser.serialize(state);
	}

	// ------------------------------------------------------------------ helpers

	/**
	 * What {@code original} becomes when it is replaced with {@code paint}: the new material,
	 * but the original's shape and orientation. Stairs stay stairs facing the same way (a full
	 * block picks its matching stairs, e.g. stone -> stone stairs), slabs stay slabs.
	 */
	public static BlockState reshape(BlockState original, BlockState paint) {
		if (paint.isAir() || original.isAir()) {
			return paint;
		}
		Block from = original.getBlock();
		Class<? extends Block> kind = from instanceof StairBlock ? StairBlock.class : from instanceof SlabBlock ? SlabBlock.class : null;
		Block variant = kind == null || kind.isInstance(paint.getBlock()) ? null
			: variant(paint.getBlock(), kind == StairBlock.class ? "_stairs" : "_slab", kind);
		return copyProperties(original, variant == null ? paint : variant.defaultBlockState());
	}

	/** How a material's name ends, and what that ending becomes in the names of its stairs and slabs. */
	private static final String[][] ENDINGS = {{"", ""}, {"_planks", ""}, {"_block", ""}, {"s", ""}, {"_bricks", "_brick"}};

	/** The stairs / slab made of {@code block}'s material (stone_bricks -> stone_brick_stairs), or null. */
	private static Block variant(Block block, String suffix, Class<? extends Block> kind) {
		Identifier id = BuiltInRegistries.BLOCK.getKey(block);
		String path = id.getPath();
		for (String[] ending : ENDINGS) {
			if (path.endsWith(ending[0])) {
				String name = path.substring(0, path.length() - ending[0].length()) + ending[1] + suffix;
				Block found = BuiltInRegistries.BLOCK.getOptional(id.withPath(name)).orElse(null);
				if (kind.isInstance(found)) {
					return found;
				}
			}
		}
		return null;
	}

	static BlockState copyProperties(BlockState source, BlockState target) {
		BlockState out = target;
		for (Property<?> property : source.getProperties()) {
			if (out.hasProperty(property)) {
				out = copy(source, out, property);
			}
		}
		return out;
	}

	private static <T extends Comparable<T>> BlockState copy(BlockState source, BlockState target, Property<T> property) {
		return target.setValue(property, source.getValue(property));
	}
}

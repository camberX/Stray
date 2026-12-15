package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Gemstone blocks (stained glass and panes) near the player, for two features:
 * Gemstone ESP, where each gemstone is turned on by itself, and the gemstone part of the
 * commission ESP, which shows the gemstones that an unfinished "… Gemstone Collector"
 * commission asks for.
 */
public final class GemstoneTracker {
	public enum Gem {
		RUBY("Ruby", 0xFF3B3B, Blocks.STAINED_GLASS.pick(DyeColor.RED), Blocks.STAINED_GLASS_PANE.pick(DyeColor.RED)),
		AMBER("Amber", 0xFF9A1F, Blocks.STAINED_GLASS.pick(DyeColor.ORANGE), Blocks.STAINED_GLASS_PANE.pick(DyeColor.ORANGE)),
		AMETHYST("Amethyst", 0xA64DFF, Blocks.STAINED_GLASS.pick(DyeColor.PURPLE), Blocks.STAINED_GLASS_PANE.pick(DyeColor.PURPLE)),
		JADE("Jade", 0x7CFF4D, Blocks.STAINED_GLASS.pick(DyeColor.LIME), Blocks.STAINED_GLASS_PANE.pick(DyeColor.LIME)),
		SAPPHIRE("Sapphire", 0x4DC3FF, Blocks.STAINED_GLASS.pick(DyeColor.LIGHT_BLUE), Blocks.STAINED_GLASS_PANE.pick(DyeColor.LIGHT_BLUE)),
		TOPAZ("Topaz", 0xFFE14D, Blocks.STAINED_GLASS.pick(DyeColor.YELLOW), Blocks.STAINED_GLASS_PANE.pick(DyeColor.YELLOW)),
		JASPER("Jasper", 0xFF4DD2, Blocks.STAINED_GLASS.pick(DyeColor.MAGENTA), Blocks.STAINED_GLASS_PANE.pick(DyeColor.MAGENTA)),
		OPAL("Opal", 0xF2F2F2, Blocks.STAINED_GLASS.pick(DyeColor.WHITE), Blocks.STAINED_GLASS_PANE.pick(DyeColor.WHITE)),
		AQUAMARINE("Aquamarine", 0x3D5BFF, Blocks.STAINED_GLASS.pick(DyeColor.BLUE), Blocks.STAINED_GLASS_PANE.pick(DyeColor.BLUE)),
		CITRINE("Citrine", 0xA8662E, Blocks.STAINED_GLASS.pick(DyeColor.BROWN), Blocks.STAINED_GLASS_PANE.pick(DyeColor.BROWN)),
		ONYX("Onyx", 0x3A3A3A, Blocks.STAINED_GLASS.pick(DyeColor.BLACK), Blocks.STAINED_GLASS_PANE.pick(DyeColor.BLACK)),
		PERIDOT("Peridot", 0x3FA33F, Blocks.STAINED_GLASS.pick(DyeColor.GREEN), Blocks.STAINED_GLASS_PANE.pick(DyeColor.GREEN));

		public final String label;
		public final int rgb;
		private final Block glass;
		private final Block pane;

		Gem(String label, int rgb, Block glass, Block pane) {
			this.label = label;
			this.rgb = rgb;
			this.glass = glass;
			this.pane = pane;
		}

		public int bit() {
			return 1 << ordinal();
		}
	}

	private static final Gem[] GEMS = Gem.values();
	/** Most blocks kept; past this the nearest ones win. */
	private static final int CAP = 2500;
	/** Chunk columns read per tick, so a sweep is spread over many ticks instead of one spike. */
	private static final int CHUNKS_PER_TICK = 3;
	private static final Map<Block, Gem> BY_BLOCK = new IdentityHashMap<>();
	private static final GemstoneTracker INSTANCE = new GemstoneTracker();

	/** Chunk column → (packed block position → gem ordinal) found there on the last read. */
	private final Map<Long, Map<Long, Integer>> chunks = new HashMap<>();
	@SuppressWarnings("unchecked")
	private List<BlockPos>[] view = new List[GEMS.length];
	/** Per gem: how far it is shown (0 = not shown). */
	private final int[] want = new int[GEMS.length];
	private final ArrayDeque<Long> queue = new ArrayDeque<>();
	private boolean dirty;
	private int tick;
	private int lastRadius;

	private GemstoneTracker() {
		clearView();
	}

	public static GemstoneTracker get() {
		return INSTANCE;
	}

	/** The gemstone a block is, or null. */
	public static Gem gem(BlockState state) {
		if (state == null) {
			return null;
		}
		if (BY_BLOCK.isEmpty()) {
			synchronized (BY_BLOCK) {
				if (BY_BLOCK.isEmpty()) {
					for (Gem gem : GEMS) {
						BY_BLOCK.put(gem.glass, gem);
						BY_BLOCK.put(gem.pane, gem);
					}
				}
			}
		}
		return BY_BLOCK.get(state.getBlock());
	}

	/** Gems an unfinished commission asks for, as a bit mask. */
	public static int commissionGems() {
		int mask = 0;
		for (MiningTracker.Commission commission : MiningTracker.commissions()) {
			if (commission.done()) {
				continue;
			}
			String name = commission.name().toLowerCase(Locale.ROOT);
			if (!name.contains("gemstone")) {
				continue;
			}
			// Only commissions that name a gemstone; the plain "Gemstone Collector" (any gemstone)
			// would light up every gemstone around you.
			for (Gem gem : GEMS) {
				if (name.contains(gem.label.toLowerCase(Locale.ROOT))) {
					mask |= gem.bit();
				}
			}
		}
		return mask;
	}

	/** Returns whether which gems are wanted (or how far) changed. */
	private boolean updateWant() {
		StrayConfig config = StrayConfig.get();
		boolean mining = MiningTracker.inMiningIsland();
		int espMask = mining && config.gemstoneEsp ? config.gemstoneEspGems : 0;
		int comMask = mining && config.titaniumEsp && config.commissionEspGems ? commissionGems() : 0;
		boolean changed = false;
		for (Gem gem : GEMS) {
			int range = 0;
			if ((espMask & gem.bit()) != 0) {
				range = config.gemstoneEspRange;
			}
			if ((comMask & gem.bit()) != 0) {
				range = Math.max(range, config.titaniumEspRange);
			}
			if (want[gem.ordinal()] != range) {
				changed = true;
				want[gem.ordinal()] = range;
			}
		}
		return changed;
	}

	public void tick(Minecraft client) {
		boolean changed = (tick++ % 10 == 0) && updateWant();
		int radius = 0;
		for (int r : want) {
			radius = Math.max(radius, r);
		}
		if (radius == 0 || client.player == null || client.level == null) {
			if (!chunks.isEmpty() || !queue.isEmpty()) {
				clear();
			}
			return;
		}
		if (changed || radius != lastRadius) {
			// What is shown changed: start over so nothing stale stays.
			chunks.clear();
			queue.clear();
			dirty = true;
			lastRadius = radius;
		}
		BlockPos origin = client.player.blockPosition();
		if (queue.isEmpty()) {
			startSweep(origin, radius);
		}
		ClientLevel level = client.level;
		for (int i = 0; i < CHUNKS_PER_TICK && !queue.isEmpty(); i++) {
			long key = queue.poll();
			int cx = chunkX(key);
			int cz = chunkZ(key);
			if (!level.hasChunk(cx, cz)) {
				if (chunks.remove(key) != null) {
					dirty = true;
				}
				continue;
			}
			Map<Long, Integer> found = new HashMap<>();
			scanChunk(level.getChunk(cx, cz), origin, radius, found);
			Map<Long, Integer> old = found.isEmpty() ? chunks.remove(key) : chunks.put(key, found);
			if (old == null ? !found.isEmpty() : !old.equals(found)) {
				dirty = true;
			}
		}
		if (dirty && tick % 4 == 0) {
			rebuildView(origin);
			dirty = false;
		}
	}

	/** Queues every chunk column in range, nearest first, and forgets columns now out of range. */
	private void startSweep(BlockPos origin, int radius) {
		int ocx = origin.getX() >> 4;
		int ocz = origin.getZ() >> 4;
		int reach = (radius >> 4) + 1;
		List<long[]> order = new ArrayList<>();
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				order.add(new long[] {chunkKey(ocx + dx, ocz + dz), (long) dx * dx + (long) dz * dz});
			}
		}
		order.sort(Comparator.comparingLong(entry -> entry[1]));
		for (long[] entry : order) {
			queue.add(entry[0]);
		}
		if (chunks.keySet().removeIf(key -> Math.abs(chunkX(key) - ocx) > reach || Math.abs(chunkZ(key) - ocz) > reach)) {
			dirty = true;
		}
	}

	/** A block changed (broken, placed or regrown): update it right away instead of at the next sweep. */
	public void onBlockChanged(BlockPos pos, BlockState state) {
		if (lastRadius == 0) {
			return;
		}
		long key = chunkKey(pos.getX() >> 4, pos.getZ() >> 4);
		Gem gem = gem(state);
		long packed = pos.asLong();
		Map<Long, Integer> inChunk = chunks.get(key);
		if (gem == null || want[gem.ordinal()] == 0) {
			if (inChunk != null && inChunk.remove(packed) != null) {
				dirty = true;
			}
			return;
		}
		if (inChunk == null) {
			inChunk = new HashMap<>();
			chunks.put(key, inChunk);
		}
		Integer before = inChunk.put(packed, gem.ordinal());
		if (before == null || before != gem.ordinal()) {
			dirty = true;
		}
	}

	public void clear() {
		chunks.clear();
		queue.clear();
		dirty = false;
		lastRadius = 0;
		clearView();
	}

	private void clearView() {
		for (int i = 0; i < view.length; i++) {
			view[i] = List.of();
		}
	}

	/** The blocks of one gem currently shown; the same list object while nothing changed. */
	public List<BlockPos> snapshot(Gem gem) {
		return view[gem.ordinal()];
	}

	/** Whether this gem is shown because of the commission ESP (and not Gemstone ESP). */
	public static boolean fromCommission(Gem gem) {
		StrayConfig config = StrayConfig.get();
		return !(config.gemstoneEsp && (config.gemstoneEspGems & gem.bit()) != 0);
	}

	private void rebuildView(BlockPos origin) {
		List<long[]> all = new ArrayList<>();
		for (Map<Long, Integer> inChunk : chunks.values()) {
			for (Map.Entry<Long, Integer> entry : inChunk.entrySet()) {
				int gem = entry.getValue();
				int r = want[gem];
				long packed = entry.getKey();
				long dx = BlockPos.getX(packed) - origin.getX();
				long dy = BlockPos.getY(packed) - origin.getY();
				long dz = BlockPos.getZ(packed) - origin.getZ();
				long d = dx * dx + dy * dy + dz * dz;
				if (r > 0 && d <= (long) r * r) {
					all.add(new long[] {packed, gem, d});
				}
			}
		}
		if (all.size() > CAP) {
			all.sort(Comparator.comparingLong(entry -> entry[2]));
			all = all.subList(0, CAP);
		}
		@SuppressWarnings("unchecked")
		List<BlockPos>[] lists = new List[GEMS.length];
		for (int i = 0; i < lists.length; i++) {
			lists[i] = new ArrayList<>();
		}
		for (long[] entry : all) {
			lists[(int) entry[1]].add(BlockPos.of(entry[0]));
		}
		@SuppressWarnings("unchecked")
		List<BlockPos>[] next = new List[GEMS.length];
		for (int i = 0; i < lists.length; i++) {
			lists[i].sort(Comparator.comparingLong(BlockPos::asLong));
			List<BlockPos> made = List.copyOf(lists[i]);
			next[i] = made.equals(view[i]) ? view[i] : made;
		}
		view = next;
	}

	private void scanChunk(LevelChunk chunk, BlockPos origin, int radius, Map<Long, Integer> out) {
		LevelChunkSection[] sections = chunk.getSections();
		int minSectionY = chunk.getMinSectionY();
		int baseX = chunk.getPos().getMinBlockX();
		int baseZ = chunk.getPos().getMinBlockZ();
		int minY = origin.getY() - radius;
		int maxY = origin.getY() + radius;
		for (int index = 0; index < sections.length; index++) {
			LevelChunkSection section = sections[index];
			int baseY = (minSectionY + index) << 4;
			if (baseY + 15 < minY || baseY > maxY) {
				continue;
			}
			if (section == null || section.hasOnlyAir() || !section.maybeHas(this::wanted)) {
				continue;
			}
			for (int ly = 0; ly < 16; ly++) {
				int y = baseY + ly;
				for (int lz = 0; lz < 16; lz++) {
					int z = baseZ + lz;
					for (int lx = 0; lx < 16; lx++) {
						Gem gem = gem(section.getBlockState(lx, ly, lz));
						if (gem == null) {
							continue;
						}
						int r = want[gem.ordinal()];
						int x = baseX + lx;
						long dx = x - origin.getX();
						long dy = y - origin.getY();
						long dz = z - origin.getZ();
						if (r == 0 || dx * dx + dy * dy + dz * dz > (long) r * r) {
							continue;
						}
						out.put(BlockPos.asLong(x, y, z), gem.ordinal());
					}
				}
			}
		}
	}

	private boolean wanted(BlockState state) {
		Gem gem = gem(state);
		return gem != null && want[gem.ordinal()] > 0;
	}

	private static long chunkKey(int x, int z) {
		return ((long) x << 32) | (z & 0xFFFFFFFFL);
	}

	private static int chunkX(long key) {
		return (int) (key >> 32);
	}

	private static int chunkZ(long key) {
		return (int) key;
	}
}

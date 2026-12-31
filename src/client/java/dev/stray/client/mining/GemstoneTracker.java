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
import it.unimi.dsi.fastutil.ints.IntArrays;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongArrays;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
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
 * Gemstone ESP, where each gemstone is turned on by itself (or the ones a commission needs), and the gemstone part of the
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
		CITRINE("Citrine", 0xD6863A, Blocks.STAINED_GLASS.pick(DyeColor.BROWN), Blocks.STAINED_GLASS_PANE.pick(DyeColor.BROWN)),
		ONYX("Onyx", 0x9696AF, Blocks.STAINED_GLASS.pick(DyeColor.BLACK), Blocks.STAINED_GLASS_PANE.pick(DyeColor.BLACK)),
		PERIDOT("Peridot", 0x3FBE50, Blocks.STAINED_GLASS.pick(DyeColor.GREEN), Blocks.STAINED_GLASS_PANE.pick(DyeColor.GREEN));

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

	/**
	 * Cache: chunk column → (packed block position → gem ordinal) for every gemstone in it, whatever
	 * is turned on. A column is read once when it loads; block updates keep it current after that.
	 * Changing which gems or how far only filters this again, without reading any chunk.
	 */
	private final Map<Long, Long2ByteOpenHashMap> chunks = new HashMap<>();
	/** Columns already read (and loaded since); a column that loads again is read again. */
	private final LongOpenHashSet scanned = new LongOpenHashSet();
	@SuppressWarnings("unchecked")
	private List<BlockPos>[] view = new List[GEMS.length];
	/** The shown blocks as sorted packed positions, to see without making BlockPos whether a list changed. */
	private long[][] viewPacked = new long[GEMS.length][];
	/**
	 * Goes up when a cached gemstone, or a block next to one, changes. A pane's shape follows its
	 * neighbours, so the renderer rebuilds pane outlines only when this moved.
	 */
	private int revision;
	/** Per gem: how far it is shown (0 = not shown). */
	private final int[] want = new int[GEMS.length];
	/** The gems Gemstone ESP shows right now. */
	private int espMask;
	private final ArrayDeque<Long> queue = new ArrayDeque<>();
	private boolean dirty;
	private boolean showing;
	private int tick;
	private int lastRadius;
	private BlockPos lastOrigin = BlockPos.ZERO;

	private GemstoneTracker() {
		clearView();
		// A column that (re)loads may hold other blocks than when it was read: read it again.
		ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> scanned.remove(chunkKey(chunk.getPos().x(), chunk.getPos().z())));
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
		boolean forCommission = config.gemstoneEsp && config.gemstoneEspCommission;
		int needed = mining && (forCommission || config.titaniumEsp && config.commissionEspGems) ? commissionGems() : 0;
		espMask = !mining || !config.gemstoneEsp ? 0 : forCommission ? needed : config.gemstoneEspGems;
		int comMask = config.titaniumEsp && config.commissionEspGems ? needed : 0;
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
		if ((tick++ % 10 == 0) && updateWant()) {
			dirty = true;
		}
		int radius = 0;
		for (int r : want) {
			radius = Math.max(radius, r);
		}
		if (radius == 0 || client.player == null || client.level == null) {
			// Nothing shown: keep the cache for later, just hide everything.
			queue.clear();
			lastRadius = 0;
			if (showing) {
				clearView();
				showing = false;
			}
			return;
		}
		if (radius != lastRadius) {
			lastRadius = radius;
			queue.clear();
			dirty = true;
		}
		BlockPos origin = client.player.blockPosition();
		if (origin.distSqr(lastOrigin) >= 9) {
			dirty = true;
		}
		ClientLevel level = client.level;
		if (queue.isEmpty() && tick % 5 == 0) {
			queueUnread(level, origin, radius);
		}
		for (int i = 0; i < CHUNKS_PER_TICK && !queue.isEmpty(); i++) {
			long key = queue.poll();
			int cx = chunkX(key);
			int cz = chunkZ(key);
			if (scanned.contains(key) || !level.hasChunk(cx, cz)) {
				continue;
			}
			Long2ByteOpenHashMap found = new Long2ByteOpenHashMap();
			scanChunk(level.getChunk(cx, cz), found);
			scanned.add(key);
			Long2ByteOpenHashMap old = found.isEmpty() ? chunks.remove(key) : chunks.put(key, found);
			if (old == null ? !found.isEmpty() : !old.equals(found)) {
				dirty = true;
			}
		}
		if (dirty && tick % 4 == 0) {
			rebuildView(origin, radius);
			lastOrigin = origin;
			showing = true;
			dirty = false;
		}
	}

	/** Queues the loaded chunk columns in range that are not in the cache yet, nearest first. */
	private void queueUnread(ClientLevel level, BlockPos origin, int radius) {
		int ocx = origin.getX() >> 4;
		int ocz = origin.getZ() >> 4;
		int reach = (radius >> 4) + 1;
		List<long[]> order = new ArrayList<>();
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				long key = chunkKey(ocx + dx, ocz + dz);
				if (!scanned.contains(key) && level.hasChunk(ocx + dx, ocz + dz)) {
					order.add(new long[] {key, (long) dx * dx + (long) dz * dz});
				}
			}
		}
		order.sort(Comparator.comparingLong(entry -> entry[1]));
		for (long[] entry : order) {
			queue.add(entry[0]);
		}
	}

	/** A block changed (broken, placed or regrown): update the cache right away. */
	public void onBlockChanged(BlockPos pos, BlockState state) {
		long key = chunkKey(pos.getX() >> 4, pos.getZ() >> 4);
		if (!scanned.contains(key)) {
			return; // read in full when it is needed
		}
		if (gem(state) != null || touchesGem(pos)) {
			revision++;
		}
		Gem gem = gem(state);
		long packed = pos.asLong();
		Long2ByteOpenHashMap inChunk = chunks.get(key);
		if (gem == null) {
			if (inChunk != null && inChunk.containsKey(packed)) {
				int before = inChunk.remove(packed);
				if (want[before] > 0) {
					dirty = true;
				}
			}
			return;
		}
		if (inChunk == null) {
			inChunk = new Long2ByteOpenHashMap();
			chunks.put(key, inChunk);
		}
		boolean had = inChunk.containsKey(packed);
		int before = inChunk.put(packed, (byte) gem.ordinal());
		if ((!had || before != gem.ordinal()) && (want[gem.ordinal()] > 0 || (had && want[before] > 0))) {
			dirty = true;
		}
	}

	/** Whether the block or one of its six neighbours is a cached gemstone. */
	private boolean touchesGem(BlockPos pos) {
		if (isCachedGem(pos.getX(), pos.getY(), pos.getZ())) {
			return true;
		}
		for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
			if (isCachedGem(pos.getX() + dir.getStepX(), pos.getY() + dir.getStepY(), pos.getZ() + dir.getStepZ())) {
				return true;
			}
		}
		return false;
	}

	private boolean isCachedGem(int x, int y, int z) {
		Long2ByteOpenHashMap inChunk = chunks.get(chunkKey(x >> 4, z >> 4));
		return inChunk != null && inChunk.containsKey(BlockPos.asLong(x, y, z));
	}

	/** See {@link #revision}. */
	public int revision() {
		return revision;
	}

	/** World or lobby changed: the cache belongs to the old one. */
	public void clear() {
		chunks.clear();
		scanned.clear();
		queue.clear();
		dirty = false;
		showing = false;
		lastRadius = 0;
		clearView();
	}

	private void clearView() {
		for (int i = 0; i < view.length; i++) {
			view[i] = List.of();
			viewPacked[i] = new long[0];
		}
	}

	/** The blocks of one gem currently shown; the same list object while nothing changed. */
	public List<BlockPos> snapshot(Gem gem) {
		return view[gem.ordinal()];
	}

	/** Whether this gem is shown because of the commission ESP (and not Gemstone ESP). */
	public static boolean fromCommission(Gem gem) {
		return (INSTANCE.espMask & gem.bit()) == 0;
	}

	/**
	 * The shown blocks: every cached gem in range, nearest {@link #CAP} if there are more. Kept to
	 * primitive arrays; a gem's BlockPos list is only made again when its blocks changed.
	 */
	private void rebuildView(BlockPos origin, int radius) {
		int ox = origin.getX();
		int oy = origin.getY();
		int oz = origin.getZ();
		int ocx = ox >> 4;
		int ocz = oz >> 4;
		int reach = (radius >> 4) + 1;
		LongArrayList packedList = new LongArrayList();
		LongArrayList distList = new LongArrayList();
		it.unimi.dsi.fastutil.bytes.ByteArrayList gemList = new it.unimi.dsi.fastutil.bytes.ByteArrayList();
		long radiusSq = (long) radius * radius;
		for (int cdx = -reach; cdx <= reach; cdx++) {
			for (int cdz = -reach; cdz <= reach; cdz++) {
				int cx = ocx + cdx;
				int cz = ocz + cdz;
				// Skip a column whose nearest point is out of range of every gem.
				long nx = Math.max(0, Math.max((cx << 4) - ox, ox - ((cx << 4) + 15)));
				long nz = Math.max(0, Math.max((cz << 4) - oz, oz - ((cz << 4) + 15)));
				if (nx * nx + nz * nz > radiusSq) {
					continue;
				}
				Long2ByteOpenHashMap inChunk = chunks.get(chunkKey(cx, cz));
				if (inChunk == null) {
					continue;
				}
				for (Long2ByteMap.Entry entry : inChunk.long2ByteEntrySet()) {
					byte gem = entry.getByteValue();
					int r = want[gem];
					if (r == 0) {
						continue;
					}
					long packed = entry.getLongKey();
					long dx = BlockPos.getX(packed) - ox;
					long dy = BlockPos.getY(packed) - oy;
					long dz = BlockPos.getZ(packed) - oz;
					long d = dx * dx + dy * dy + dz * dz;
					if (d <= (long) r * r) {
						packedList.add(packed);
						distList.add(d);
						gemList.add(gem);
					}
				}
			}
		}
		int count = packedList.size();
		int[] order = new int[count];
		for (int i = 0; i < count; i++) {
			order[i] = i;
		}
		if (count > CAP) {
			long[] dist = distList.elements();
			IntArrays.quickSort(order, 0, count, (i, j) -> Long.compare(dist[i], dist[j]));
			count = CAP;
		}
		int[] perGem = new int[GEMS.length];
		byte[] gems = gemList.elements();
		for (int i = 0; i < count; i++) {
			perGem[gems[order[i]]]++;
		}
		long[][] packedByGem = new long[GEMS.length][];
		for (int g = 0; g < GEMS.length; g++) {
			packedByGem[g] = new long[perGem[g]];
			perGem[g] = 0;
		}
		long[] packed = packedList.elements();
		for (int i = 0; i < count; i++) {
			int at = order[i];
			int g = gems[at];
			packedByGem[g][perGem[g]++] = packed[at];
		}
		@SuppressWarnings("unchecked")
		List<BlockPos>[] next = new List[GEMS.length];
		for (int g = 0; g < GEMS.length; g++) {
			long[] sorted = packedByGem[g];
			LongArrays.quickSort(sorted);
			if (java.util.Arrays.equals(sorted, viewPacked[g])) {
				next[g] = view[g];
				continue;
			}
			BlockPos[] made = new BlockPos[sorted.length];
			for (int i = 0; i < sorted.length; i++) {
				made[i] = BlockPos.of(sorted[i]);
			}
			next[g] = List.of(made);
			viewPacked[g] = sorted;
		}
		view = next;
	}

	/** Every gemstone in the column, whatever is turned on, so the cache serves any setting. */
	private void scanChunk(LevelChunk chunk, Long2ByteOpenHashMap out) {
		LevelChunkSection[] sections = chunk.getSections();
		int minSectionY = chunk.getMinSectionY();
		int baseX = chunk.getPos().getMinBlockX();
		int baseZ = chunk.getPos().getMinBlockZ();
		for (int index = 0; index < sections.length; index++) {
			LevelChunkSection section = sections[index];
			if (section == null || section.hasOnlyAir() || !section.maybeHas(state -> gem(state) != null)) {
				continue;
			}
			int baseY = (minSectionY + index) << 4;
			for (int ly = 0; ly < 16; ly++) {
				for (int lz = 0; lz < 16; lz++) {
					for (int lx = 0; lx < 16; lx++) {
						Gem gem = gem(section.getBlockState(lx, ly, lz));
						if (gem != null) {
							out.put(BlockPos.asLong(baseX + lx, baseY + ly, baseZ + lz), (byte) gem.ordinal());
						}
					}
				}
			}
		}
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

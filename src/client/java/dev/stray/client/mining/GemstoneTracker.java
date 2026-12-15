package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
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
	private static final int CAP = 6000;
	private static final GemstoneTracker INSTANCE = new GemstoneTracker();

	/** Packed block position → gem ordinal. */
	private final Map<Long, Integer> blocks = new ConcurrentHashMap<>();
	@SuppressWarnings("unchecked")
	private List<BlockPos>[] view = new List[GEMS.length];
	/** Per gem: how far it is shown (0 = not shown). */
	private final int[] want = new int[GEMS.length];
	private int tick;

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
		Block block = state.getBlock();
		for (Gem gem : GEMS) {
			if (block == gem.glass || block == gem.pane) {
				return gem;
			}
		}
		return null;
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
			boolean named = false;
			for (Gem gem : GEMS) {
				if (name.contains(gem.label.toLowerCase(Locale.ROOT))) {
					mask |= gem.bit();
					named = true;
				}
			}
			if (!named && name.contains("collector")) {
				// "Gemstone Collector": any gemstone counts.
				mask |= (1 << GEMS.length) - 1;
			}
		}
		return mask;
	}

	private void updateWant() {
		StrayConfig config = StrayConfig.get();
		boolean mining = MiningTracker.inMiningIsland();
		int espMask = mining && config.gemstoneEsp ? config.gemstoneEspGems : 0;
		int comMask = mining && config.titaniumEsp && config.commissionEspGems ? commissionGems() : 0;
		for (Gem gem : GEMS) {
			int range = 0;
			if ((espMask & gem.bit()) != 0) {
				range = config.gemstoneEspRange;
			}
			if ((comMask & gem.bit()) != 0) {
				range = Math.max(range, config.titaniumEspRange);
			}
			want[gem.ordinal()] = range;
		}
	}

	public void tick(Minecraft client) {
		updateWant();
		int radius = 0;
		for (int r : want) {
			radius = Math.max(radius, r);
		}
		if (radius == 0 || client.player == null || client.level == null) {
			if (!blocks.isEmpty()) {
				clear();
			}
			return;
		}
		tick++;
		ClientLevel level = client.level;
		BlockPos origin = client.player.blockPosition();
		if (tick % 12 == 0) {
			scan(level, origin, radius);
		}
		blocks.entrySet().removeIf(entry -> {
			BlockPos pos = BlockPos.of(entry.getKey());
			int r = want[entry.getValue()];
			if (r == 0 || origin.distSqr(pos) > (long) r * r) {
				return true;
			}
			if (!level.hasChunkAt(pos)) {
				return false;
			}
			Gem now = gem(level.getBlockState(pos));
			return now == null || now.ordinal() != entry.getValue();
		});
		rebuildView();
	}

	public void clear() {
		blocks.clear();
		clearView();
	}

	private void clearView() {
		for (int i = 0; i < view.length; i++) {
			view[i] = List.of();
		}
	}

	/** The blocks of one gem currently shown, sorted so the list compares equal while unchanged. */
	public List<BlockPos> snapshot(Gem gem) {
		return view[gem.ordinal()];
	}

	/** Whether this gem is shown because of the commission ESP (and not Gemstone ESP). */
	public static boolean fromCommission(Gem gem) {
		StrayConfig config = StrayConfig.get();
		return !(config.gemstoneEsp && (config.gemstoneEspGems & gem.bit()) != 0);
	}

	private void rebuildView() {
		@SuppressWarnings("unchecked")
		List<BlockPos>[] lists = new List[GEMS.length];
		for (int i = 0; i < lists.length; i++) {
			lists[i] = new ArrayList<>();
		}
		blocks.forEach((packed, gem) -> lists[gem].add(BlockPos.of(packed)));
		@SuppressWarnings("unchecked")
		List<BlockPos>[] next = new List[GEMS.length];
		for (int i = 0; i < lists.length; i++) {
			lists[i].sort(Comparator.comparingLong(BlockPos::asLong));
			List<BlockPos> made = List.copyOf(lists[i]);
			next[i] = made.equals(view[i]) ? view[i] : made;
		}
		view = next;
	}

	private void scan(ClientLevel level, BlockPos origin, int radius) {
		int minX = origin.getX() - radius;
		int maxX = origin.getX() + radius;
		int minY = Math.max(level.getMinY(), origin.getY() - radius);
		int maxY = Math.min(level.getMaxY(), origin.getY() + radius);
		int minZ = origin.getZ() - radius;
		int maxZ = origin.getZ() + radius;
		for (int chunkX = minX >> 4; chunkX <= maxX >> 4; chunkX++) {
			for (int chunkZ = minZ >> 4; chunkZ <= maxZ >> 4; chunkZ++) {
				if (!level.hasChunk(chunkX, chunkZ)) {
					continue;
				}
				scanChunk(level.getChunk(chunkX, chunkZ), origin, minX, maxX, minY, maxY, minZ, maxZ);
				if (blocks.size() >= CAP) {
					return;
				}
			}
		}
	}

	private boolean wanted(BlockState state) {
		Gem gem = gem(state);
		return gem != null && want[gem.ordinal()] > 0;
	}

	private void scanChunk(LevelChunk chunk, BlockPos origin, int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
		LevelChunkSection[] sections = chunk.getSections();
		int minSectionY = chunk.getMinSectionY();
		int baseX = chunk.getPos().getMinBlockX();
		int baseZ = chunk.getPos().getMinBlockZ();
		for (int index = 0; index < sections.length; index++) {
			LevelChunkSection section = sections[index];
			if (section == null || section.hasOnlyAir() || !section.maybeHas(this::wanted)) {
				continue;
			}
			int baseY = (minSectionY + index) << 4;
			if (baseY + 15 < minY || baseY > maxY) {
				continue;
			}
			for (int ly = 0; ly < 16; ly++) {
				int y = baseY + ly;
				if (y < minY || y > maxY) {
					continue;
				}
				for (int lx = 0; lx < 16; lx++) {
					int x = baseX + lx;
					if (x < minX || x > maxX) {
						continue;
					}
					for (int lz = 0; lz < 16; lz++) {
						int z = baseZ + lz;
						if (z < minZ || z > maxZ) {
							continue;
						}
						Gem gem = gem(section.getBlockState(lx, ly, lz));
						if (gem == null) {
							continue;
						}
						int r = want[gem.ordinal()];
						long dx = x - origin.getX();
						long dy = y - origin.getY();
						long dz = z - origin.getZ();
						if (r == 0 || dx * dx + dy * dy + dz * dz > (long) r * r) {
							continue;
						}
						blocks.put(BlockPos.asLong(x, y, z), gem.ordinal());
						if (blocks.size() >= CAP) {
							return;
						}
					}
				}
			}
		}
	}
}

package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Polished diorite is Hypixel's Titanium ore block in the Dwarven Mines.
 * Scans loaded chunks while an unfinished Titanium commission is on the tab list.
 * {@code [Area] Titanium} jobs only keep ores in that named region;
 * {@code Titanium Miner} keeps every vein in range.
 * {@link StrayConfig#titaniumEspAll} skips the commission and the named zone.
 */
public final class TitaniumTracker {
	private static final TitaniumTracker INSTANCE = new TitaniumTracker();
	private final Map<Long, BlockPos> blocks = new ConcurrentHashMap<>();
	private List<BlockPos> view = List.of();
	private MiningAreas.TitaniumFilter filter = MiningAreas.TitaniumFilter.NONE;
	private int tick;

	private TitaniumTracker() {
	}

	public static TitaniumTracker get() {
		return INSTANCE;
	}

	public void tick(Minecraft client) {
		if (!StrayConfig.get().titaniumEsp) {
			if (!blocks.isEmpty() || filter.active()) {
				clear();
			}
			return;
		}
		MiningAreas.TitaniumFilter next = filter();
		boolean filterChanged = !next.equals(filter);
		filter = next;
		if (!active() || client.player == null || client.level == null) {
			if (!blocks.isEmpty()) {
				blocks.clear();
				view = List.of();
			}
			return;
		}
		tick++;
		ClientLevel level = client.level;
		BlockPos origin = client.player.blockPosition();
		int radius = StrayConfig.get().titaniumEspRange;
		if (filterChanged || tick % 12 == 0) {
			scan(level, origin, radius);
		}
		blocks.values().removeIf(pos -> !filter.allows(pos)
			|| origin.distSqr(pos) > radius * radius * 4L
			|| level.hasChunkAt(pos) && !isTitanium(level.getBlockState(pos)));
		rebuildView();
	}

	public void clear() {
		blocks.clear();
		view = List.of();
		filter = MiningAreas.TitaniumFilter.NONE;
	}

	public List<BlockPos> snapshot() {
		return view;
	}

	public static MiningAreas.TitaniumFilter filter() {
		return StrayConfig.get().titaniumEspAll ? MiningAreas.TitaniumFilter.ALL : MiningTracker.titaniumFilter();
	}

	public static boolean active() {
		StrayConfig config = StrayConfig.get();
		return config.titaniumEsp && MiningTracker.inMiningIsland()
			&& (config.titaniumEspAll || MiningTracker.hasTitaniumCommission());
	}

	private void rebuildView() {
		ArrayList<BlockPos> copy = new ArrayList<>(blocks.values());
		copy.sort(Comparator.comparingLong(BlockPos::asLong));
		// The same list while nothing changed, so the renderer can tell.
		if (!copy.equals(view)) {
			view = List.copyOf(copy);
		}
	}

	private static boolean isTitanium(BlockState state) {
		return state.is(Blocks.POLISHED_DIORITE);
	}

	private void scan(ClientLevel level, BlockPos origin, int radius) {
		for (int chunkX = (origin.getX() - radius) >> 4; chunkX <= (origin.getX() + radius) >> 4; chunkX++) {
			for (int chunkZ = (origin.getZ() - radius) >> 4; chunkZ <= (origin.getZ() + radius) >> 4; chunkZ++) {
				if (level.hasChunk(chunkX, chunkZ)) {
					scanChunk(level.getChunk(chunkX, chunkZ), origin, radius);
				}
			}
		}
	}

	private void scanChunk(LevelChunk chunk, BlockPos origin, int radius) {
		LevelChunkSection[] sections = chunk.getSections();
		int baseX = chunk.getPos().getMinBlockX();
		int baseZ = chunk.getPos().getMinBlockZ();
		for (int index = 0; index < sections.length; index++) {
			LevelChunkSection section = sections[index];
			int baseY = (chunk.getMinSectionY() + index) << 4;
			if (section == null || section.hasOnlyAir()
				|| baseY + 15 < origin.getY() - radius || baseY > origin.getY() + radius
				|| !section.maybeHas(TitaniumTracker::isTitanium)) {
				continue;
			}
			for (int ly = 0; ly < 16; ly++) {
				for (int lx = 0; lx < 16; lx++) {
					for (int lz = 0; lz < 16; lz++) {
						int x = baseX + lx;
						int y = baseY + ly;
						int z = baseZ + lz;
						long dx = x - origin.getX();
						long dy = y - origin.getY();
						long dz = z - origin.getZ();
						if (dx * dx + dy * dy + dz * dz <= radius * radius
							&& isTitanium(section.getBlockState(lx, ly, lz))
							&& filter.allows(x, y, z)) {
							BlockPos pos = new BlockPos(x, y, z);
							blocks.put(pos.asLong(), pos);
						}
					}
				}
			}
		}
	}
}

package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.world.level.block.Blocks;
//? if <26.3 {
/*import net.minecraft.world.level.block.entity.BlockEntityType;*///?}
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Treasure chests that spawn next to the player in Dwarven Mines / Crystal
 * Hollows. Fed only from packets so Sodium particle settings do not matter.
 */
public final class ChestEsp {
	private static final ChestEsp INSTANCE = new ChestEsp();
	private static final double RANGE = 5.0;
	private static final double RANGE_SQ = RANGE * RANGE;
	private static final long CRIT_MS = 400L;
	private static final double CRIT_CHEST = 0.3;
	private static final int MAX_CHESTS = 64;
	private static final int MAX_CRITS = 32;
	/** Parts of the area names in the Dwarven Mines and the Crystal Hollows. */
	private static final String[] AREAS = {
		"dwarven", "the forge", "rampart", "upper mines", "royal mines", "cliffside", "lava springs",
		"far reserve", "goblin burrow", "divan's gateway", "divans gateway", "great ice wall",
		"barracks of heroes", "aristocrat passage",
		"crystal hollow", "precursor", "goblin holdout", "mithril deposit", "magma field", "mines of divan",
		"crystal nucleus", "fairy grotto", "khazad", "jungle temple"
	};

	private final Map<Long, Mark> chests = new ConcurrentHashMap<>();
	private final List<Mark> crits = new ArrayList<>();
	private List<Mark> chestView = List.of();
	private List<Mark> critView = List.of();
	private boolean dirty = true;

	private ChestEsp() {
	}

	public static ChestEsp get() {
		return INSTANCE;
	}

	public static boolean active() {
		StrayConfig config = StrayConfig.get();
		return config.powderMiningEnabled && config.chestEspEnabled && inIsland();
	}

	private static boolean inIsland() {
		if (!SkyblockLocation.inSkyblock) {
			return false;
		}
		String area = SkyblockLocation.area.toLowerCase(Locale.ROOT);
		for (String name : AREAS) {
			if (area.contains(name)) {
				return true;
			}
		}
		return area.equals("the lift") || area.equals("jungle");
	}

	public static void onPacket(Packet<?> packet) {
		StrayConfig config = StrayConfig.get();
		if (!config.powderMiningEnabled || !config.chestEspEnabled) {
			return;
		}
		if (packet instanceof ClientboundLevelParticlesPacket particles) {
			//? if >=26.3 {
			if (!isCrit(particles.particle().getType())) {
			//?} else {
			/*if (!isCrit(particles.getParticle().getType())) {*///?}
				return;
			}
			//? if >=26.3 {
			double x = particles.x();
			double y = particles.y();
			double z = particles.z();
			//?} else {
			/*double x = particles.getX();
			double y = particles.getY();
			double z = particles.getZ();*///?}
			Minecraft.getInstance().execute(() -> INSTANCE.onCrit(x, y, z));
			return;
		}
		if (packet instanceof ClientboundBlockUpdatePacket update) {
			BlockPos pos = update.getPos();
			BlockState state = update.getBlockState();
			Minecraft.getInstance().execute(() -> INSTANCE.onBlock(pos, state));
		} else if (packet instanceof ClientboundSectionBlocksUpdatePacket section) {
			section.runUpdates((pos, state) -> {
				BlockPos copy = pos.immutable();
				Minecraft.getInstance().execute(() -> INSTANCE.onBlock(copy, state));
			});
		} else if (packet instanceof ClientboundBlockEntityDataPacket data
			&& (data.getType() == BlockEntityTypes.CHEST || data.getType() == BlockEntityTypes.TRAPPED_CHEST)) {
			BlockPos pos = data.getPos();
			Minecraft.getInstance().execute(() -> {
				if (active()) {
					INSTANCE.rememberChest(pos);
				}
			});
		}
	}

	public void tick(Minecraft client) {
		if (!active() || client.player == null || client.level == null) {
			if (!chests.isEmpty() || !crits.isEmpty()) {
				clear();
			}
			return;
		}
		long now = System.currentTimeMillis();
		dirty |= chests.values().removeIf(mark ->
			client.level.hasChunkAt(mark.pos) && !isChest(client.level.getBlockState(mark.pos)));
		synchronized (crits) {
			dirty |= crits.removeIf(mark -> now - mark.born > CRIT_MS);
		}
	}

	public void clear() {
		chests.clear();
		synchronized (crits) {
			crits.clear();
		}
		chestView = List.of();
		critView = List.of();
		dirty = false;
	}

	public List<Mark> chests() {
		rebuild();
		return chestView;
	}

	public List<Mark> crits() {
		rebuild();
		return critView;
	}

	public Mark nearestChest(Vec3 from) {
		Mark best = null;
		double bestDist = Double.MAX_VALUE;
		for (Mark mark : chests.values()) {
			double dist = from.distanceToSqr(mark.x, mark.y, mark.z);
			if (dist < bestDist) {
				bestDist = dist;
				best = mark;
			}
		}
		return best;
	}

	private void onCrit(double x, double y, double z) {
		if (!active()) {
			return;
		}
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || player.distanceToSqr(x, y, z) > RANGE_SQ * 4.0 || !nearAnyChest(x, y, z)) {
			return;
		}
		long now = System.currentTimeMillis();
		synchronized (crits) {
			for (Mark existing : crits) {
				if (existing.nearBox(x, y, z)) {
					existing.placeBox(x, y, z, now);
					dirty = true;
					return;
				}
			}
			while (crits.size() >= MAX_CRITS) {
				crits.removeFirst();
			}
			Mark mark = new Mark(BlockPos.containing(x, y, z), x, y, z);
			mark.placeBox(x, y, z, now);
			crits.add(mark);
		}
		dirty = true;
	}

	private void onBlock(BlockPos pos, BlockState state) {
		if (!active()) {
			return;
		}
		if (isChest(state)) {
			rememberChest(pos);
		} else if (chests.remove(pos.asLong()) != null) {
			dirty = true;
		}
	}

	private void rememberChest(BlockPos pos) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || chests.containsKey(pos.asLong())) {
			return;
		}
		Vec3 center = Vec3.atCenterOf(pos);
		if (player.distanceToSqr(center) > RANGE_SQ) {
			return;
		}
		if (chests.size() >= MAX_CHESTS) {
			chests.values().stream()
				.max(Comparator.comparingDouble(mark -> player.distanceToSqr(mark.x, mark.y, mark.z)))
				.ifPresent(farthest -> chests.remove(farthest.pos.asLong()));
		}
		chests.put(pos.asLong(), new Mark(pos.immutable(), center.x, center.y, center.z));
		dirty = true;
	}

	private void rebuild() {
		if (!dirty) {
			return;
		}
		ArrayList<Mark> nextChests = new ArrayList<>(chests.values());
		nextChests.sort(Comparator.comparingLong(mark -> mark.pos.asLong()));
		chestView = List.copyOf(nextChests);
		synchronized (crits) {
			critView = List.copyOf(crits);
		}
		dirty = false;
	}

	private boolean nearAnyChest(double x, double y, double z) {
		for (Mark chest : chests.values()) {
			if (new AABB(chest.pos).inflate(CRIT_CHEST).contains(x, y, z)) {
				return true;
			}
		}
		return false;
	}

	private static boolean isChest(BlockState state) {
		return state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST);
	}

	private static boolean isCrit(ParticleType<?> type) {
		return type == ParticleTypes.CRIT || type == ParticleTypes.ENCHANTED_HIT;
	}

	public static final class Mark {
		public final BlockPos pos;
		public final double x;
		public final double y;
		public final double z;
		public double boxX;
		public double boxY;
		public double boxZ;
		/** Set for crits: where the particle was seen last. */
		public boolean hasBox;
		private long born;

		private Mark(BlockPos pos, double x, double y, double z) {
			this.pos = pos;
			this.x = x;
			this.y = y;
			this.z = z;
		}

		public Vec3 box() {
			return new Vec3(boxX, boxY, boxZ);
		}

		private void placeBox(double x, double y, double z, long now) {
			boxX = x;
			boxY = y;
			boxZ = z;
			hasBox = true;
			born = now;
		}

		private boolean nearBox(double x, double y, double z) {
			double dx = boxX - x;
			double dy = boxY - y;
			double dz = boxZ - z;
			return dx * dx + dy * dy + dz * dz <= 0.10 * 0.10;
		}
	}
}

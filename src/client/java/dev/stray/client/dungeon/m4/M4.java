package dev.stray.client.dungeon.m4;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.DevMode;
import dev.stray.client.dungeon.DungeonParty.DungeonClass;
import dev.stray.client.dungeon.DungeonParty.Member;
import dev.stray.client.dungeon.DungeonParty;
import dev.stray.client.location.SkyblockLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * Shared M4 (Thorn) state, ported from BirdAddon by BarefootBird (BSD 3-Clause, see
 * THIRD_PARTY_NOTICES.md): boss lifecycle, the boss timer in server ticks, Spirit Bear
 * spawn / kill times, the Spirit Bow, mob kills and overkill, the mobs in the arena, the
 * bear particle trail prediction, and the cgm4 / M4Miku practice islands.
 *
 * <p>Server ticks come from {@link dev.stray.client.net.ServerTicks}: a {@code ClientboundPingPacket}
 * with a non-zero id that arrived on its own, as in Odin, which BirdAddon is built on. Packets are handled on the render thread, before vanilla's own
 * handling of the same packet.
 */
public final class M4 {
	public static final List<Class<? extends Entity>> ANIMALS = List.of(Cow.class, Sheep.class, Chicken.class, Bat.class, Wolf.class, Rabbit.class);

	private static final String ENTERED = "[BOSS] Thorn: Welcome Adventurers! I am Thorn, the Spirit! And host of the Vegan Trials!";
	static final String BEAR_SPAWN = "A Spirit Bear has appeared!";
	static final String BOW_DROP = "The Spirit Bow has dropped!";
	private static final Pattern BOW_PICKUP_SUBTITLE = Pattern.compile("^.* picked up the Spirit Bow!$");
	private static final Pattern END = Pattern.compile("^\\s*☠ Defeated Thorn in 0?([\\dhms ]+?)\\s*(\\(NEW RECORD!\\))?$");

	private static final AABB ARENA = new AABB(-36.0, 68.0, -36.0, 47.0, 110.0, 47.0);
	private static final BlockPos LAST_RING_BLOCK = new BlockPos(7, 77, 34);

	// ---------------------------------------------------------------- lifecycle and timers

	public static boolean thornDialogueStarted;
	public static boolean ended;
	/** -1 not spawning, 0 alive, 1+ ticks until the bear spawns. */
	public static int bearTimer = -1;
	/** Server ticks since Thorn's first line. */
	public static int timer;

	// ---------------------------------------------------------------- bears

	public static final List<Integer> spawnTimes = new ArrayList<>();
	public static final List<Integer> killTimes = new ArrayList<>();
	public static final List<Integer> spawnStartTimes = new ArrayList<>();
	/** Roughly where the bear spawns, 0.85 above the middle of the arena. */
	public static Vec3 spawnSpot = new Vec3(5.5, 69.85, 5.5);

	// ---------------------------------------------------------------- bow

	public static Integer bowPickup;
	public static Integer bowDraw;
	public static Integer bowRelease;
	private static boolean bowDrawn;

	// ---------------------------------------------------------------- kills

	public static int kills;
	public static final Map<Class<? extends Entity>, Integer> overkill = new LinkedHashMap<>();

	// ---------------------------------------------------------------- mobs

	private static Map<Class<? extends Entity>, List<Entity>> animals = Map.of();
	public static List<ArmorStand> bows = List.of();
	public static Ghast thorn;
	public static Player bear;

	// ---------------------------------------------------------------- islands

	public static boolean onCgm4;
	public static boolean onM4Miku;

	private M4() {
	}

	// ---------------------------------------------------------------- queries

	/** All features off: what the M4 code sees while the M4 Features module is off. */
	private static final M4Config OFF = new M4Config();

	public static M4Config config() {
		StrayConfig config = StrayConfig.get();
		if (config.m4 == null) {
			config.m4 = new M4Config();
		}
		return config.m4.enabled ? config.m4 : OFF;
	}

	/** In the F4 / M4 boss room (or Stray's dev mode). */
	public static boolean inBoss() {
		return DevMode.inBoss(4);
	}

	public static boolean master() {
		return SkyblockLocation.dungeonMaster;
	}

	public static int maxKills() {
		return master() ? 30 : 25;
	}

	public static DungeonClass myClass() {
		Member self = DungeonParty.self();
		return self == null || self.clazz == null ? DungeonClass.EMPTY : self.clazz;
	}

	public static boolean spawning() {
		return spawnStartTimes.size() > spawnTimes.size();
	}

	public static boolean spawned() {
		return spawnTimes.size() > killTimes.size();
	}

	public static List<Entity> animalsOf(Class<? extends Entity> type) {
		return animals.getOrDefault(type, List.of());
	}

	public static List<Entity> allAnimals() {
		List<Entity> out = new ArrayList<>();
		for (Class<? extends Entity> type : ANIMALS) {
			out.addAll(animalsOf(type));
		}
		return out;
	}

	public static Class<? extends Entity> animalType(Entity entity) {
		for (Class<? extends Entity> type : ANIMALS) {
			if (type.isInstance(entity)) {
				return type;
			}
		}
		return null;
	}

	/** An animal's name in the counters and its colour: BirdAddon's default highlight colours (Minecraft palette), ARGB. */
	record Animal(String name, String shortName, int color) {
	}

	private static final Map<Class<? extends Entity>, Animal> INFO = Map.of(
		Cow.class, new Animal("Cows", "C", 0xFF55FFFF),
		Sheep.class, new Animal("Sheep", "S", 0xFFFFFF55),
		Chicken.class, new Animal("Chickens", "Ch", 0xFFFF5555),
		Bat.class, new Animal("Bats", "B", 0xFF0000AA),
		Wolf.class, new Animal("Wolves", "W", 0xFFFFAA00),
		Rabbit.class, new Animal("Rabbits", "R", 0xFF00AA00)
	);

	/** For one of {@link #ANIMALS}. */
	static Animal info(Class<? extends Entity> type) {
		return INFO.get(type);
	}

	public static int mobColor(Class<? extends Entity> type) {
		return info(type).color();
	}

	public static final int THORN_COLOR = 0xFFFFFFFF;
	public static final int THORN_DAMAGED_COLOR = 0xFFFF5555;
	public static final int BEAR_COLOR = 0xFFAA00AA;

	// ---------------------------------------------------------------- events

	private static void bearSpawnStart() {
		if (!spawning()) {
			bearTimer = 70;
			spawnStartTimes.add(timer);
			M4Titles.title(config().titleBearTimer, config().bearTimerText);
		}
	}

	private static void bearSpawn() {
		spawnTimes.add(timer);
		M4Titles.title(config().titleBearSpawned, config().bearSpawnedTitleText);
		M4Stats.onBearSpawn();
	}

	private static void bearKill() {
		bearTimer = -1;
		kills = 0;
		killTimes.add(timer);
		M4Stats.onBearKill();
		M4Titles.title(config().titleBearKilled, config().bearKilledText);
	}

	private static void end() {
		ended = true;
		M4Stats.onEnd();
	}

	// ---------------------------------------------------------------- input

	/** One Hypixel server tick. */
	public static void serverTick() {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || client.player == null) {
			return;
		}
		// Timers
		if (thornDialogueStarted && !ended) {
			if (spawning()) {
				if (config().bearExperimental && M4Particles.predictionsRemaining > 0) {
					bearTimer = M4Particles.predictionsRemaining - 1;
				} else {
					bearTimer--;
				}
				if (!M4Particles.particleAddedThisTick && M4Particles.predictionsRemaining > -1) {
					M4Particles.predictionsRemaining--;
				}
				M4Particles.particleAddedThisTick = false;
			}
			timer++;
		}
		scanMobs(client.level);
		checkIslands(client.level);
		M4Particles.serverTick();
		if (inBoss()) {
			trackBow(client.level);
		}
		updateSpawnSpot();
		M4Features.serverTick(client);
	}

	/** A chat line, colour codes removed. Returns false to hide it. */
	public static boolean onChat(String message) {
		if (message == null) {
			return true;
		}
		if (message.equals(ENTERED)) {
			thornDialogueStarted = true;
		}
		if (inBoss()) {
			if (message.equals(BEAR_SPAWN)) {
				bearSpawn();
			}
			if (message.equals(BOW_DROP) && spawned()) {
				bearKill();
			}
			if (!ended && END.matcher(message).matches()) {
				end();
			}
		}
		M4Titles.onChat(message);
		return M4Features.allowChat(message);
	}

	/** A subtitle from the server. Returns false to hide it. */
	public static boolean onSubtitle(String plain) {
		if (plain != null && BOW_PICKUP_SUBTITLE.matcher(plain).matches()) {
			bowPickup = timer;
		}
		return M4Titles.allowServer();
	}

	public static void onEntityDeath(Entity entity) {
		Class<? extends Entity> type = inBoss() ? animalType(entity) : null;
		if (type == null) {
			return;
		}
		if (spawning() || spawned()) {
			overkill.merge(type, 1, Integer::sum);
		} else if (++kills >= maxKills()) {
			bearSpawnStart();
		}
	}

	public static void onHurt(Entity entity) {
		if (inBoss() && entity instanceof Ghast) {
			M4Features.onThornHurt();
		}
	}

	/** Coal turning into sea lanterns around the arena counts kills too. */
	public static void onBlockUpdate(BlockPos pos, BlockState old, BlockState updated) {
		if (!inBoss() || updated.getBlock() != Blocks.SEA_LANTERN || old.getBlock() != Blocks.COAL_BLOCK) {
			return;
		}
		// 0 for a block that isn't part of the ring.
		int count = (master() ? M4_RING : F4_RING).indexOf(pos) + 1;
		if (kills < maxKills() && count > kills) {
			kills = count;
		}
		if (pos.equals(LAST_RING_BLOCK)) {
			bearSpawnStart();
		}
	}

	public static void onParticle(ParticleOptions options, double x, double y, double z) {
		if (!inBoss() || !spawning() || !(options instanceof DustParticleOptions dust)) {
			return;
		}
		Vector3f color = dust.getColor();
		float bear = 0.09803922f;
		if (color.x() == bear && color.y() == bear && color.z() == bear) {
			M4Particles.onBearParticle(new Vec3(x, y, z));
		}
	}

	public static void onWorldLoad() {
		thornDialogueStarted = false;
		ended = false;
		bearTimer = -1;
		timer = 0;
		spawnTimes.clear();
		killTimes.clear();
		spawnStartTimes.clear();
		bowPickup = null;
		bowDraw = null;
		bowRelease = null;
		bowDrawn = false;
		kills = 0;
		overkill.clear();
		animals = Map.of();
		bows = List.of();
		thorn = null;
		bear = null;
		onCgm4 = false;
		onM4Miku = false;
		M4Particles.reset();
		M4Features.onWorldLoad();
	}

	// ---------------------------------------------------------------- trackers

	private static void scanMobs(ClientLevel level) {
		if (!inBoss()) {
			return;
		}
		Map<Class<? extends Entity>, List<Entity>> found = new LinkedHashMap<>();
		for (Class<? extends Entity> type : ANIMALS) {
			found.put(type, new ArrayList<>());
		}
		List<ArmorStand> bowsNew = new ArrayList<>();
		Ghast thornNew = null;
		Player bearNew = null;
		for (Entity entity : level.getEntities((Entity) null, ARENA, e -> true)) {
			if (!entity.isAlive()) {
				continue;
			}
			if (entity instanceof ArmorStand stand && stand.getName().getString().equals("Spirit Bow")) {
				bowsNew.add(stand);
			} else if (entity instanceof Ghast ghast) {
				thornNew = ghast;
			} else if (entity instanceof Player player && "Spirit Bear".equals(player.getGameProfile().name())) {
				bearNew = player;
			}
			Class<? extends Entity> type = animalType(entity);
			if (type != null && !(entity instanceof Bat && entity.isInvisible())) {
				found.get(type).add(entity);
			}
		}
		found.replaceAll((type, list) -> Collections.unmodifiableList(list));
		animals = found;
		bows = bowsNew;
		thorn = thornNew;
		bear = bearNew;
	}

	private static void trackBow(ClientLevel level) {
		boolean drawing = false;
		for (Player player : level.players()) {
			if (player != null && player.isUsingItem()
				&& player.getItemInHand(InteractionHand.MAIN_HAND).getHoverName().getString().contains("Spirit Bow")) {
				drawing = true;
				break;
			}
		}
		if (drawing && !bowDrawn) {
			bowDraw = timer;
		} else if (!drawing && bowDrawn) {
			bowRelease = timer - 1;
		}
		bowDrawn = drawing;
	}

	private static void updateSpawnSpot() {
		if (!spawning()) {
			return;
		}
		if (M4Particles.spawnPrediction.y != 0.0 && config().bearExperimental) {
			spawnSpot = M4Particles.spawnPrediction;
		} else if (thorn != null) {
			// The bear spawns on a circle of radius 0.7 around (5.5, 5.5), at the point
			// closest to where Thorn was when it started spawning.
			double angle = Math.atan2(thorn.getZ() - 5.5, thorn.getX() - 5.5);
			spawnSpot = new Vec3(5.5 + 0.7 * Math.cos(angle), 69.85, 5.5 + 0.7 * Math.sin(angle));
		}
	}

	// ---------------------------------------------------------------- islands

	private static final String[] MIKU = {"##@##", "##@@#", "#@.#@", "@@###", "@@###"};
	private static final String[] CGM4 = {"##@@#", "%#@@#", "#%.#@", "@@@@@", "@@##@"};

	private static void checkIslands(ClientLevel level) {
		if (!SkyblockLocation.area.contains("Private Island") || onCgm4 || onM4Miku) {
			return;
		}
		onM4Miku = pattern(level, new BlockPos(7, 68, 7), MIKU);
		onCgm4 = pattern(level, new BlockPos(9, 109, 9), CGM4);
	}

	private static boolean pattern(ClientLevel level, BlockPos start, String[] rows) {
		for (int row = 0; row < rows.length; row++) {
			for (int col = 0; col < rows[row].length(); col++) {
				Block expected = switch (rows[row].charAt(col)) {
					case '#' -> Blocks.COARSE_DIRT;
					case '@' -> Blocks.DIRT;
					case '.' -> Blocks.STAINED_GLASS.brown();
					default -> null;
				};
				if (expected != null && level.getBlockState(start.offset(-col, 0, -row)).getBlock() != expected) {
					return false;
				}
			}
		}
		return true;
	}

	/** Block spots at the height of the ring, given as x, z, x, z, ... */
	private static List<BlockPos> ring(int... xz) {
		return IntStream.range(0, xz.length / 2).mapToObj(i -> new BlockPos(xz[i * 2], 77, xz[i * 2 + 1])).toList();
	}

	// One block of the coal / sea lantern ring per kill.
	private static final List<BlockPos> F4_RING = ring(
		-3, 33, -9, 31, -16, 26, -20, 20, -23, 13, -24, 6, -24, 0, -22, -7, -18, -13, -12, -19,
		-5, -22, 1, -24, 8, -24, 14, -23, 21, -19, 27, -14, 31, -8, 33, -1, 34, 5, 33, 12,
		31, 19, 27, 25, 20, 30, 14, 33, 7, 34
	);

	private static final List<BlockPos> M4_RING = ring(
		-2, 33, -7, 32, -13, 28, -17, 24, -21, 18, -23, 13, -24, 7, -24, 2, -23, -4, -21, -9,
		-17, -14, -12, -19, -6, -22, -1, -23, 5, -24, 10, -24, 16, -22, 21, -19, 27, -15, 30, -10,
		32, -5, 34, 1, 34, 7, 33, 12, 31, 18, 28, 23, 23, 28, 18, 31, 12, 33, 7, 34
	);
}

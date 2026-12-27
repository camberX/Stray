package dev.stray.client.dungeon;

import dev.stray.client.combat.OdinClicks;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.ItemIds;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mining.SmoothRotate;
import dev.stray.client.net.ServerTicks;
import dev.stray.client.net.SlotGuard;
import dev.stray.client.ui.SignatureLook;
import dev.stray.client.visual.combat.CombatColors;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Auto I4, ported from NoammAddons' AutoI4 and I4Helper (Noamm9, used with permission): on the
 * F7 fourth device it aims at each emerald as it lights up and shoots it, pre-aims and shoots
 * the predicted next block, re-shoots a block that stays lit for a second, and does the rod
 * swap, mask swap and leap on Noamm's server-tick timings after Goldor's first line.
 *
 * <p>Same targets as Noamm: the aim spots (67.5 / 65.5 between the blocks, one above each row),
 * the prediction with its rerolls, the stall re-shot and the 70 / 140 / 203 tick timings. What
 * Stray changes:
 * <ul>
 * <li>Aim: Noamm eases the look on its own thread every millisecond. Here it is moved once per
 *   frame in whole mouse steps (like a real mouse), along a slightly curved path, with a short
 *   reaction delay, at a steady glide paced by the bow's shot interval (Attack Speed), to a
 *   random spot on the target and, by chance, past the target and back.</li>
 * <li>Every click, slot change and menu click happens at tick start through the normal paths:
 *   the use key, the hotbar slot the way the number keys set it, a container click, a typed
 *   command. Nothing is sent that a player could not send.</li>
 * <li>By default right click stays held for the whole device, the way people do it: the bow
 *   fires at its own pace and the look waits on a block until an arrow has left for it.</li>
 * <li>The mask menu is closed one tick after the click instead of in the same moment.</li>
 * <li>Highlights and chat lines are Stray's own.</li>
 * </ul>
 */
public final class AutoI4 {
	private static final String GOLDOR = "[BOSS] Goldor: Who dares trespass into my domain?";
	private static final java.util.regex.Pattern DEVICE_DONE = java.util.regex.Pattern.compile("^(\\w{3,16}) completed a device! \\(\\d/\\d\\)$");
	public static final String[] SWAP_ORDER = {"Rod first", "Mask first"};
	public static final DungeonParty.DungeonClass[] LEAP_CLASSES = {
		DungeonParty.DungeonClass.TANK, DungeonParty.DungeonClass.MAGE, DungeonParty.DungeonClass.HEALER, DungeonParty.DungeonClass.ARCHER
	};
	public static final String[] LEAP_LABELS = {"Tank", "Mage", "Healer", "Archer"};

	/** The 3x3 targets, top row first, right to left as you look at them (Noamm's order). */
	private static final BlockPos[] DEV = {
		new BlockPos(68, 130, 50), new BlockPos(66, 130, 50), new BlockPos(64, 130, 50),
		new BlockPos(68, 128, 50), new BlockPos(66, 128, 50), new BlockPos(64, 128, 50),
		new BlockPos(68, 126, 50), new BlockPos(66, 126, 50), new BlockPos(64, 126, 50)
	};
	private static final net.minecraft.world.level.block.Block BLUE_TERRACOTTA = Blocks.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.BLUE);
	private static final int MAX_ATTEMPTS = 2;
	private static final int MAX_REROLLS = 3;
	private static final long STALL_TICKS = 20L;
	/**
	 * A lit block we shot at that is still lit this many server ticks later was missed (the
	 * arrow needs about 5 ticks to get there): go straight back to it.
	 */
	private static final long MISS_TICKS = 8L;

	/** Test mode moves the whole device by this much (0 on the real one). */
	private static BlockPos offset = BlockPos.ZERO;
	private static boolean testMode;
	/** Noamm's "i4" debug flag: a chat line for every rod swap, mask swap and leap. */
	private static boolean debug;
	/**
	 * Debug for test servers whose Terminator fires by click speed: right clicks every tick
	 * (20 cps) the whole time it aims, while moving too. A lit block moves on after two clicks
	 * on it; a prediction is held until something lights up.
	 */
	private static boolean cpsMode;
	/** Dev: act as if a Terror armor piece is on (/stray debug dev terror). */
	private static boolean forceTerror;
	private static long testNextLightMs;

	private static final Set<BlockPos> done = new HashSet<>();
	/** Every device block seen lit this run: each lights once, so none of them is ever predicted. */
	private static final Set<BlockPos> lit = new HashSet<>();
	/** When the player was last on the device; a run only resets after a while off it. */
	private static long lastOnDevMs;
	private static final Map<BlockPos, Long> doneAt = new HashMap<>();
	private static final Map<BlockPos, Integer> lastPredictions = new HashMap<>();
	private static BlockPos target;
	private static long targetAt;
	private static Vec3 targetAim;
	private static BlockPos prediction;
	private static Vec3 predictionAim;
	private static BlockPos activeEmerald;
	private static long lastAttemptTick;
	/** Server tick of the last shot at the lit block, -1 when it hasn't been shot yet. */
	private static long shotActiveTick = -1L;

	// Timings from Goldor's line, in server ticks (-1 = not running).
	private static int tickTimer = -1;
	private static long timerStartMs;
	private static boolean maskChanged;
	private static boolean rodSwapped;
	private static boolean leaped;
	private static boolean alerted;
	private static long completedAt;
	private static long deviceStartMs;
	private static int shots;
	private static int predictedShots;

	/** Work for the next tick start, flagged from server ticks and chat. */
	private static boolean wantRod;
	private static boolean wantMask;
	private static int leapInTicks = -1;

	private static net.minecraft.client.multiplayer.ClientLevel lastLevel;

	private AutoI4() {
	}

	public static void init() {
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> render());
	}

	// ------------------------------------------------------------------ state

	private static boolean enabled() {
		return StrayConfig.get().autoI4;
	}

	private static boolean inBoss() {
		// Dev mode is Noamm's "dev" flag: anywhere counts as the F7 boss (P3 sim servers).
		return testMode || DevMode.on() || SkyblockLocation.inDungeon && SkyblockLocation.inBoss && SkyblockLocation.dungeonFloor == 7;
	}

	/** Standing on the I4 platform (Noamm's spot check), moved with the test offset. */
	private static boolean onDev(LocalPlayer player) {
		return player != null
			&& Math.abs(player.getY() - (127.0 + offset.getY())) < 0.5
			&& player.getX() >= 62.0 + offset.getX() && player.getX() <= 65.0 + offset.getX()
			&& player.getZ() >= 34.0 + offset.getZ() && player.getZ() <= 37.0 + offset.getZ();
	}

	private static BlockPos dev(int i) {
		return DEV[i].offset(offset);
	}

	private static int index(BlockPos pos) {
		for (int i = 0; i < DEV.length; i++) {
			if (dev(i).equals(pos)) {
				return i;
			}
		}
		return -1;
	}

	private static boolean isEmerald(BlockPos pos) {
		Minecraft client = Minecraft.getInstance();
		return client.level != null && client.level.getBlockState(pos).is(Blocks.EMERALD_BLOCK);
	}

	public static void tick(Minecraft client) {
		if (client.level != lastLevel) {
			lastLevel = client.level;
			if (testMode) {
				testMode = false;
				offset = BlockPos.ZERO;
			}
			resetAll();
		}
	}

	public static void onChat(String plain) {
		if (plain == null || !enabled() || !inBoss()) {
			return;
		}
		if (GOLDOR.equals(plain)) {
			startTimer();
			return;
		}
		java.util.regex.Matcher matcher = DEVICE_DONE.matcher(plain);
		if (debug && plain.contains("completed a device!")) {
			debug("device line: " + (matcher.matches() ? "§amatches" : "§cno match") + " §8· " + flag("platform", onDev(Minecraft.getInstance().player)));
		}
		if (matcher.matches()) {
			Minecraft client = Minecraft.getInstance();
			if (client.player == null || !matcher.group(1).equals(client.player.getGameProfile().name()) || !onDev(client.player)) {
				return;
			}
			complete();
		}
	}

	private static void startTimer() {
		tickTimer = 0;
		timerStartMs = System.currentTimeMillis();
		StrayConfig config = StrayConfig.get();
		if (onDev(Minecraft.getInstance().player)) {
			List<String> plan = new ArrayList<>();
			boolean rodFirst = config.autoI4SwapOrder == 0;
			if (config.autoI4Rod && config.autoI4Mask) {
				plan.add((rodFirst ? "rod" : "mask") + " 3.5s");
				plan.add((rodFirst ? "mask" : "rod") + " 7s");
			} else if (config.autoI4Rod) {
				plan.add("rod 3.5s");
			} else if (config.autoI4Mask) {
				plan.add(config.autoI4Rod ? "mask 7s" : "mask 3.5s");
			}
			if (config.autoI4Leap) {
				plan.add("leap 10s");
			}
			say("§fArmed" + (plan.isEmpty() ? "" : " §8· §7" + String.join(", ", plan)));
		}
	}

	/** One server tick (lag slows it, like Noamm's TickEvent.Server). */
	public static void serverTick() {
		if (tickTimer < 0) {
			return;
		}
		if (System.currentTimeMillis() - timerStartMs > 30_000L) {
			tickTimer = -1;
			return;
		}
		int timer = ++tickTimer;
		Minecraft client = Minecraft.getInstance();
		if (!enabled() || !onDev(client.player)) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		boolean rod = config.autoI4Rod;
		boolean mask = config.autoI4Mask;
		if (timer == 203 && config.autoI4Leap) {
			debug("saveLeap");
			leapInTicks = 0;
		} else if (timer == 140) {
			if (rod && mask) {
				if (config.autoI4SwapOrder == 0 && !maskChanged) {
					maskChanged = true;
					wantMask = true;
					debug("changeMaskAction");
				} else if (!rodSwapped) {
					rodSwapped = true;
					wantRod = true;
					debug("rodSwap");
				}
			} else if (mask && !maskChanged) {
				maskChanged = true;
				wantMask = true;
				debug("changeMaskAction");
			} else if (rod && !rodSwapped) {
				rodSwapped = true;
				wantRod = true;
				debug("rodSwap");
			}
		} else if (timer == 70) {
			if (rod && mask) {
				if (config.autoI4SwapOrder == 0) {
					if (!rodSwapped) {
						rodSwapped = true;
						wantRod = true;
						debug("rodSwap");
					}
				} else {
					maskChanged = true;
					wantMask = true;
					debug("changeMaskAction");
				}
			} else if (rod && !rodSwapped) {
				rodSwapped = true;
				wantRod = true;
				debug("rodSwap");
			} else if (mask) {
				maskChanged = true;
				wantMask = true;
				debug("changeMaskAction");
			}
		}
	}

	private static void complete() {
		if (alerted) {
			return;
		}
		alerted = true;
		completedAt = System.currentTimeMillis();
		tickTimer = -1;
		// Done: stop clicking right away and let the look run out.
		letGo();
		aim = null;
		chainPrediction = false;
		activeEmerald = null;
		StrayConfig config = StrayConfig.get();
		String time = deviceStartMs == 0L ? "" : String.format(java.util.Locale.ROOT, " in §f%.2fs§7", (System.currentTimeMillis() - deviceStartMs) / 1000.0);
		say("§aI4 done§7" + time + " §8· §7" + done.size() + "/9"
			+ (holdMode() ? "" : " §8· §7" + shots + " shots")
			+ (predictedShots > 0 ? ", " + predictedShots + " predicted" : ""));
		if (config.autoI4Party && !testMode && deviceStartMs != 0L) {
			Minecraft client = Minecraft.getInstance();
			if (client.player != null) {
				client.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "pc Stray > I4 done in %.2fs", (System.currentTimeMillis() - deviceStartMs) / 1000.0));
			}
		}
		if (config.autoI4Leap) {
			leapInTicks = 2;
		}
	}

	// ------------------------------------------------------------------ blocks

	/** A block update on the client, before vanilla applies it. */
	public static void onBlockUpdate(BlockPos pos, BlockState before, BlockState after) {
		if (debug) {
			trace(pos, before, after);
		}
		if (!enabled() || !inBoss()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null) {
			return;
		}
		long nowMs = System.currentTimeMillis();
		if (onDev(player)) {
			lastOnDevMs = nowMs;
		} else if (nowMs - lastOnDevMs > 3000L) {
			// Noamm's reset(), keeping the timer: a sim server's next run starts clean. Only after
			// 3 s off the device, so a jump or a lag-back doesn't forget which blocks were done.
			resetDevice();
			maskChanged = false;
			rodSwapped = false;
			leaped = false;
			alerted = false;
			return;
		}
		if (index(pos) < 0) {
			return;
		}
		// Lit before, by the level or by what we saw (the level can already hold the new state).
		if ((before.is(Blocks.EMERALD_BLOCK) || lit.contains(pos)) && !after.is(Blocks.EMERALD_BLOCK) && !done.contains(pos)) {
			done.add(pos);
			doneAt.put(pos, System.currentTimeMillis());
			if (pos.equals(activeEmerald)) {
				activeEmerald = null;
			}
			helperTarget(pos);
			if (done.size() >= DEV.length) {
				complete();
			}
			return;
		}
		if (!after.is(Blocks.EMERALD_BLOCK)) {
			return;
		}
		if (alerted && System.currentTimeMillis() - completedAt < 3000L) {
			// Blocks changing right after the device is done are not a new run.
			return;
		}
		if (alerted || done.contains(pos)) {
			// A done block lit again, or a block lit well after the device was finished: the device
			// was reset (a sim server restarting the phase while you stand on it). New run.
			debug("device restarted");
			resetDevice();
			maskChanged = false;
			rodSwapped = false;
			leaped = false;
			alerted = false;
		}
		if (deviceStartMs == 0L) {
			deviceStartMs = System.currentTimeMillis();
		}
		lit.add(pos);
		helperTarget(pos);
		if (!onDev(player)) {
			// Briefly off the device (a jump, a lag-back): remember it, but don't aim from there.
			return;
		}
		ItemStack held = player.getMainHandItem();
		if (!held.is(Items.BOW) && !held.is(Items.FISHING_ROD)) {
			return;
		}
		activeEmerald = pos;
		shotActiveTick = -1L;
		lastAttemptTick = ServerTicks.seen();
		Aim plan = aim;
		if (plan != null && plan.pos.equals(pos)) {
			// The prediction came true. Still turning to it: keep going, no fresh start. Already
			// on it (holding): shoot again next tick, then straight on to the next prediction.
			plan.predicted = false;
			plan.holding = false;
			plan.clicks = 0;
			// Already on it: the click still waits for the eye to see it light up.
			plan.clickAfter = System.nanoTime() + reaction(0.85f);
			chainPrediction = StrayConfig.get().autoI4Predict;
			return;
		}
		shootAt(pos, false);
	}

	/** I4Helper's target and prediction, worked out when a block lights up or is hit. */
	private static void helperTarget(BlockPos pos) {
		target = pos;
		targetAt = System.currentTimeMillis();
		targetAim = targetVector(pos);
		if (!StrayConfig.get().autoI4Predict) {
			prediction = null;
			predictionAim = null;
			return;
		}
		prediction = predictionTarget(pos, Set.of());
		predictionAim = prediction == null ? null : targetVector(prediction);
		Set<BlockPos> excluded = new HashSet<>();
		int rerolls = 0;
		while (prediction != null && predictionAim != null && predictionAim.equals(targetAim) && rerolls < MAX_REROLLS) {
			excluded.add(prediction);
			prediction = predictionTarget(pos, excluded);
			predictionAim = prediction == null ? null : targetVector(prediction);
			rerolls++;
		}
	}

	/** Noamm's aim spot: between this block and a neighbour, one above its row. */
	private static Vec3 targetVector(BlockPos pos) {
		int i = Math.max(0, index(pos));
		int col = i % 3;
		int row = i / 3;
		boolean leftDone = col < 2 && done.contains(dev(i + 1));
		boolean rightDone = col > 0 && done.contains(dev(i - 1));
		double x = wearingTerror() ? 66.5 : switch (col) {
			case 0 -> 67.5;
			case 2 -> 65.5;
			default -> rightDone && !leftDone ? 65.5 : leftDone && !rightDone ? 67.5 : ThreadLocalRandom.current().nextBoolean() ? 65.5 : 67.5;
		};
		return new Vec3(x + offset.getX(), 131 - 2 * row + offset.getY(), 50 + offset.getZ());
	}

	/**
	 * Any Terror armor piece on: its arrows hit the blocks beside the one they land on, so every
	 * aim goes to the middle column and only moves up and down between the rows.
	 */
	private static boolean wearingTerror() {
		if (forceTerror) {
			return true;
		}
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return false;
		}
		for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[]{
			net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
			net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
			String id = ItemIds.skyblockId(player.getItemBySlot(slot));
			if (id != null && id.contains("TERROR")) {
				return true;
			}
		}
		return false;
	}

	private static BlockPos predictionTarget(BlockPos last, Set<BlockPos> exclude) {
		List<BlockPos> valid = new ArrayList<>();
		for (int i = 0; i < DEV.length; i++) {
			BlockPos pos = dev(i);
			if (!done.contains(pos) && !lit.contains(pos) && !pos.equals(last) && !exclude.contains(pos) && !isEmerald(pos)) {
				valid.add(pos);
			}
		}
		if (valid.isEmpty()) {
			return null;
		}
		List<BlockPos> candidates = new ArrayList<>();
		for (BlockPos pos : valid) {
			if (lastPredictions.getOrDefault(pos, 0) < MAX_ATTEMPTS) {
				candidates.add(pos);
			}
		}
		if (candidates.isEmpty()) {
			candidates = valid;
		}
		java.util.Collections.shuffle(candidates);
		Map<Integer, List<BlockPos>> rows = new java.util.LinkedHashMap<>();
		for (BlockPos pos : candidates) {
			rows.computeIfAbsent(pos.getY(), k -> new ArrayList<>()).add(pos);
		}
		List<BlockPos[]> pairs = new ArrayList<>();
		for (List<BlockPos> row : rows.values()) {
			row.sort(java.util.Comparator.comparingInt(BlockPos::getX));
			for (int i = 0; i < row.size() - 1; i++) {
				if (row.get(i + 1).getX() - row.get(i).getX() == 2) {
					pairs.add(new BlockPos[]{row.get(i), row.get(i + 1)});
				}
			}
		}
		ThreadLocalRandom random = ThreadLocalRandom.current();
		BlockPos chosen = pairs.isEmpty()
			? candidates.get(random.nextInt(candidates.size()))
			: pairs.get(random.nextInt(pairs.size()))[random.nextInt(2)];
		lastPredictions.merge(chosen, 1, Integer::sum);
		return chosen;
	}

	/** A lit block other than these, not done and not the one being worked on (Noamm's getEmerald). */
	private static BlockPos newerEmerald(BlockPos exclude) {
		for (int i = 0; i < DEV.length; i++) {
			BlockPos pos = dev(i);
			if (pos.equals(exclude) || done.contains(pos) || pos.equals(activeEmerald)) {
				continue;
			}
			if (isEmerald(pos)) {
				return pos;
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ aim

	/**
	 * What the look is heading for. The look itself is moved by a small steering controller in
	 * {@link #frame}, not along a timed curve: it speeds up softly, glides at a steady speed,
	 * brakes softly into the block, and when the target changes it bends round to the new one
	 * from the speed it already has (so switching sides is one smooth arc, never a snap).
	 */
	private static final class Aim {
		BlockPos pos;
		boolean predicted;
		float endYaw, endPitch;
		/**
		 * Where the look heads, in order: {yaw, pitch, speed share}. Normally just the target.
		 * With overaim: past the target, then an imperfect correction back (a bit short or still a
		 * bit past), sometimes a second small nudge, then settling near the target. The steps
		 * after the first are slower, and the look moves on to the next before stopping dead.
		 */
		float[][] points;
		int point;
		/** When the look starts heading here (after the reaction delay), nanoseconds. */
		long begin;
		/** This move's top speed, degrees per second, and the steady glide used for corrections. */
		float topSpeed;
		float cruise;
		/** Seconds to speed up to the top speed: a share of the time between two shots. */
		float ramp;
		/** How far this move goes in degrees, and how much it bows to one side on the way (radians). */
		float distance;
		float bow;
		/** Clicks sent on this aim while on target. */
		int clicks;
		/** Ticks in a row on target with the button held. */
		int heldTicks;
		/** A prediction already shot, held until it (or another block) lights up. */
		boolean holding;
		/** No click before this (nanoseconds): the reaction to a held prediction lighting up. */
		long clickAfter;
		long holdSince;
	}

	private static Aim aim;
	/** The predicted block to aim at after this shot. */
	private static boolean chainPrediction;
	private static BlockPos lastShotPos;
	private static long lastShotMs;

	/** The controller: exact look (the real one follows it in whole mouse steps) and its speed. */
	private static boolean ctrlOn;
	private static float ctrlYaw, ctrlPitch;
	private static float velYaw, velPitch;
	private static long ctrlNs;
	/** Where it is steering to right now (the old target until a new one's reaction delay is over). */
	private static float goalYaw, goalPitch;
	private static boolean hasGoal;

	/** Share of the time between two shots that the look takes to reach its glide. */
	private static final float RAMP_SHARE = 0.4f;
	private static final java.util.regex.Pattern TAB_SPEED = java.util.regex.Pattern.compile(
		"(?i)attack speed:?[^0-9]{0,8}(\\d{1,3})(?:\\.\\d+)?%?\\s*$");
	private static int tabSpeed = -1;
	private static long tabReadMs;

	/** Glide speed, degrees per second, that covers the device (about 17 degrees) in roughly this time. */
	private static float glide(float seconds) {
		return 21f / seconds * StrayConfig.get().autoI4AimSpeed / 100f;
	}

	/** Bonus Attack Speed: the tab list's Stats widget when it is there, else the slider. */
	private static int attackSpeed() {
		long now = System.currentTimeMillis();
		if (now - tabReadMs > 1000L) {
			tabReadMs = now;
			tabSpeed = -1;
			LocalPlayer player = Minecraft.getInstance().player;
			if (player != null && SkyblockLocation.inSkyblock) {
				for (net.minecraft.client.multiplayer.PlayerInfo info : player.connection.getListedOnlinePlayers()) {
					Component line = info.getTabListDisplayName();
					java.util.regex.Matcher matcher = line == null ? null : TAB_SPEED.matcher(dev.stray.client.util.Text.strip(line.getString()));
					if (matcher != null && matcher.find()) {
						tabSpeed = Math.min(150, Integer.parseInt(matcher.group(1)));
						break;
					}
				}
			}
		}
		return tabSpeed >= 0 ? tabSpeed : StrayConfig.get().autoI4AttackSpeed;
	}

	public static String attackSpeedLabel() {
		int speed = attackSpeed();
		return tabSpeed >= 0 ? speed + " (tab list)" : String.valueOf(speed);
	}

	/** Ticks between two shots of a shortbow: 10 at 0 Attack Speed, 5 at 100, always rounded up. */
	private static int shotTicks() {
		return (int) Math.ceil(1000.0 / (100.0 + attackSpeed()) - 1.0e-9);
	}

	/** Degrees: longer than any move from block to block on the device. */
	private static final float FAR_TURN = 18f;

	private static void shootAt(BlockPos pos, boolean predicted) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null) {
			return;
		}
		BlockPos newer = newerEmerald(pos);
		if (newer != null) {
			activeEmerald = newer;
			shotActiveTick = -1L;
			lastAttemptTick = ServerTicks.seen();
			pos = newer;
			predicted = false;
		}
		Vec3 spot;
		if (pos.equals(prediction) && predictionAim != null) {
			spot = predictionAim;
		} else if (pos.equals(target) && targetAim != null) {
			spot = targetAim;
		} else {
			spot = targetVector(pos);
		}
		StrayConfig config = StrayConfig.get();
		ThreadLocalRandom random = ThreadLocalRandom.current();
		boolean human = config.autoI4Humanize;
		if (human) {
			spot = vary(player.getEyePosition(), spot, pos, predicted, random);
		}
		SmoothRotate.Rotation want = SmoothRotate.to(player.getEyePosition(), spot);
		float fromYaw = ctrlOn ? ctrlYaw : player.getYRot();
		float fromPitch = ctrlOn ? ctrlPitch : player.getXRot();
		Aim next = new Aim();
		next.pos = pos;
		next.predicted = predicted;
		next.endYaw = fromYaw + SmoothRotate.normalizeYaw(want.yaw() - fromYaw);
		next.endPitch = want.pitch();
		// The bow sets the pace: the longest move takes about the time between two shots, and
		// every move on the device glides at that same speed.
		float shotSeconds = shotTicks() / 20f;
		next.cruise = glide(shotSeconds);
		if (human) {
			next.cruise *= (float) random.nextDouble(0.94, 1.06);
		}
		next.topSpeed = next.cruise;
		next.ramp = RAMP_SHARE * shotSeconds * 100f / StrayConfig.get().autoI4AimSpeed;
		float dYaw = next.endYaw - fromYaw;
		float dPitch = next.endPitch - fromPitch;
		float angle = (float) Math.sqrt(dYaw * dYaw + dPitch * dPitch);
		if (angle > FAR_TURN) {
			// Looking away from the device: a long turn is a faster swing, about half a second
			// however far it is, and also with a slow bow.
			float swing = glide(0.25f) * 0.7f * angle / FAR_TURN;
			if (swing > next.topSpeed) {
				next.topSpeed = swing;
				next.ramp = Math.min(next.ramp, RAMP_SHARE * 0.25f);
			}
		}
		next.distance = angle;
		float speed = (float) Math.sqrt(velYaw * velYaw + velPitch * velPitch);
		if (ctrlOn && speed > next.topSpeed * 1.3f && angle > 0.5f) {
			// A new block lit up in the middle of a long swing: brake from that speed in the
			// distance there is, instead of sailing past.
			next.topSpeed = speed;
			next.ramp = Math.min(next.ramp, angle / (speed * 0.9f));
		}
		long delay = 0L;
		if (human) {
			if (!predicted) {
				// Noticing a block light up takes a moment; a planned move to a prediction doesn't.
				delay = reaction(1f);
			}
			next.bow = (float) Mth.clamp(random.nextGaussian() * 0.12, -0.26, 0.26);
			if (angle > 2f && random.nextInt(100) < config.autoI4Overaim) {
				float ux = dYaw / angle;
				float uy = dPitch / angle;
				float past = Mth.clamp(angle * (float) random.nextDouble(0.06, 0.14), 0.45f, 2.8f);
				float side = past * (float) random.nextDouble(-0.3, 0.3);
				List<float[]> points = new ArrayList<>();
				points.add(new float[]{next.endYaw + ux * past - uy * side, Mth.clamp(next.endPitch + uy * past + ux * side, -90f, 90f), 1f});
				// The way back rarely lands: a bit short, or still a bit past, and off to a side.
				float k = (float) random.nextDouble(-0.4, 0.35);
				float drift = past * (float) random.nextDouble(-0.25, 0.25);
				points.add(new float[]{next.endYaw + ux * past * k - uy * drift, next.endPitch + uy * past * k + ux * drift, (float) random.nextDouble(0.75, 0.95)});
				if (random.nextInt(100) < 55) {
					// A second small nudge.
					double a = random.nextDouble(Math.PI * 2);
					float r = (float) random.nextDouble(0.12, 0.3);
					points.add(new float[]{next.endYaw + r * (float) Math.cos(a), next.endPitch + r * (float) Math.sin(a), (float) random.nextDouble(0.6, 0.8)});
				}
				points.add(settle(next, random, (float) random.nextDouble(0.6, 0.8)));
				next.points = points.toArray(new float[0][]);
			}
		}
		if (next.points == null) {
			next.points = new float[][]{human ? settle(next, random, 1f) : new float[]{next.endYaw, next.endPitch, 1f}};
		}
		next.begin = System.nanoTime() + delay;
		aim = next;
		chainPrediction = !predicted && config.autoI4Predict;
	}

	/**
	 * A different spot each time, up to 0.3 blocks sideways and 0.24 up or down, so the look never
	 * lines up on the same column or row twice. Sideways only as far as the Terminator arrow meant
	 * for this block (5 degrees to a side) still lands on it. A guess keeps both blocks beside
	 * the spot covered, which leaves less room.
	 */
	private static Vec3 vary(Vec3 eye, Vec3 spot, BlockPos pos, boolean both, ThreadLocalRandom random) {
		double lo = -0.12;
		double hi = 0.12;
		if (!wearingTerror()) {
			double depth = spot.z - eye.z;
			double middle = Math.atan2(spot.x - eye.x, depth);
			double left = eye.x + depth * Math.tan(middle + Math.toRadians(5.0)) - spot.x;
			double right = eye.x + depth * Math.tan(middle - Math.toRadians(5.0)) - spot.x;
			// How far the spot may move with each arrow still inside its block (half a block to
			// one and a half away from the spot), less a margin for where the shot really goes.
			double margin = both ? 0.04 : 0.15;
			double highLo = 0.5 - left + margin;
			double highHi = 1.5 - left - margin;
			double lowLo = -1.5 - right + margin;
			double lowHi = -0.5 - right - margin;
			boolean high = pos.getX() + 0.5 > spot.x;
			lo = Math.max(-0.3, both ? Math.max(highLo, lowLo) : high ? highLo : lowLo);
			hi = Math.min(0.3, both ? Math.min(highHi, lowHi) : high ? highHi : lowHi);
			if (!(lo < hi)) {
				lo = -0.05;
				hi = 0.05;
			}
		}
		// Two throws averaged: mostly around the middle, now and then near an edge.
		double x = lo + (hi - lo) * (random.nextDouble() + random.nextDouble()) / 2.0;
		double y = 0.24 * (random.nextDouble() + random.nextDouble() - 1.0);
		return spot.add(x, y, 0.0);
	}

	/** Where a move comes to rest: near the target, never exactly on it. */
	private static float[] settle(Aim plan, ThreadLocalRandom random, float speed) {
		double a = random.nextDouble(Math.PI * 2);
		float r = (float) random.nextDouble(0.0, 0.1);
		return new float[]{plan.endYaw + r * (float) Math.cos(a), plan.endPitch + r * (float) Math.sin(a), speed};
	}

	/** Every frame: steer the look toward the goal and move it in whole mouse steps. */
	public static void frame(Minecraft client) {
		LocalPlayer player = client.player;
		long now = System.nanoTime();
		Aim plan = aim;
		if (player == null || !enabled() || client.gui.screen() != null) {
			// Not aiming: the mouse is yours. Start fresh from wherever it is next time.
			stopLook();
			return;
		}
		if (plan == null || now < plan.begin && !hasGoal) {
			// Nothing to aim at (or not noticed yet): the look runs out instead of stopping dead.
			coast(player, now);
			return;
		}
		coastStart = 0L;
		float dt = ctrlOn ? Math.min(0.05f, (now - ctrlNs) / 1.0e9f) : 0f;
		ctrlNs = now;
		if (!ctrlOn || Math.abs(SmoothRotate.normalizeYaw(player.getYRot() - ctrlYaw)) > 3f || Math.abs(player.getXRot() - ctrlPitch) > 3f) {
			// First frame, or the look was moved by something else (a teleport): start from it, at rest.
			ctrlOn = true;
			ctrlYaw = player.getYRot();
			ctrlPitch = player.getXRot();
			velYaw = 0f;
			velPitch = 0f;
		}
		// After the reaction delay the new target takes over; until then it keeps going for the old one.
		if (now >= plan.begin) {
			float[] at = plan.points[plan.point];
			goalYaw = at[0];
			goalPitch = at[1];
			if (plan.point < plan.points.length - 1) {
				// On to the next point once close, without stopping there (except the turn
				// back from an overaim, which slows right down on its own).
				float ey = goalYaw - ctrlYaw;
				float ep = goalPitch - ctrlPitch;
				float near = plan.point == 0 ? 0.8f : 0.25f;
				if (ey * ey + ep * ep < near * near) {
					plan.point++;
					at = plan.points[plan.point];
					goalYaw = at[0];
					goalPitch = at[1];
				}
			}
			hasGoal = true;
		}
		if (dt > 0f) {
			steer(plan, (plan.point == 0 ? plan.topSpeed : plan.cruise) * plan.points[plan.point][2], plan.ramp, dt);
		}
		applyLook(player);
	}

	/** Running out: when it began (0 = not), how long it takes, the speed it began with. */
	private static long coastStart;
	private static float coastSeconds;
	private static float coastVelYaw, coastVelPitch;
	/** The look as last set here, to add your own mouse movement on top while it runs out. */
	private static float appliedYaw, appliedPitch;

	private static void stopLook() {
		ctrlOn = false;
		hasGoal = false;
		coastStart = 0L;
		velYaw = 0f;
		velPitch = 0f;
	}

	/** Fades the speed it still has to zero over a moment. Your own mouse counts at once. */
	private static void coast(LocalPlayer player, long now) {
		hasGoal = false;
		if (!ctrlOn) {
			return;
		}
		float movedYaw = SmoothRotate.normalizeYaw(player.getYRot() - appliedYaw);
		float movedPitch = player.getXRot() - appliedPitch;
		if (Math.abs(movedYaw) > 30f || Math.abs(movedPitch) > 30f) {
			// A teleport turned the look: leave it there.
			stopLook();
			return;
		}
		if (coastStart == 0L) {
			coastStart = ctrlNs;
			coastSeconds = (float) ThreadLocalRandom.current().nextDouble(0.11, 0.17);
			coastVelYaw = velYaw;
			coastVelPitch = velPitch;
		}
		float t = (now - coastStart) / 1.0e9f / coastSeconds;
		if (t >= 1f) {
			stopLook();
			return;
		}
		float dt = Math.min(0.05f, (now - ctrlNs) / 1.0e9f);
		ctrlNs = now;
		float left = 1f - t * t * (3f - 2f * t);
		velYaw = coastVelYaw * left;
		velPitch = coastVelPitch * left;
		ctrlYaw += movedYaw + velYaw * dt;
		ctrlPitch = Mth.clamp(ctrlPitch + movedPitch + velPitch * dt, -90f, 90f);
		applyLook(player);
	}

	private static void applyLook(LocalPlayer player) {
		SmoothRotate.apply(player, ctrlYaw, Mth.clamp(ctrlPitch, -90f, 90f));
		appliedYaw = player.getYRot();
		appliedPitch = player.getXRot();
	}

	/**
	 * One step of the controller: the wanted velocity points at the goal, at the top speed, less
	 * near the goal so it brakes to a stop exactly there; the real velocity turns and speeds up
	 * toward it with a limited acceleration, which makes every change of direction a curve.
	 */
	private static void steer(Aim plan, float top, float ramp, float dt) {
		float ey = goalYaw - ctrlYaw;
		float ep = goalPitch - ctrlPitch;
		float dist = (float) Math.sqrt(ey * ey + ep * ep);
		ramp = Math.max(0.015f, ramp);
		// Reaches top speed in the ramp time.
		float accel = top / ramp;
		if (dist < 0.02f && velYaw * velYaw + velPitch * velPitch < 1f) {
			ctrlYaw = goalYaw;
			ctrlPitch = goalPitch;
			velYaw = 0f;
			velPitch = 0f;
			return;
		}
		// Soft landing: inside the braking zone the wanted speed falls off gently with the
		// distance left, so the brake comes on softly, firms up, and fades out at the end
		// (no sudden full brake, no wall).
		float zone = top * ramp * 0.9f;
		float speed = dist >= zone ? top : top * (float) Math.pow(dist / zone, 0.6);
		// Never ask for more than half the gap in one frame, so it settles instead of buzzing.
		speed = Math.min(speed, 0.5f * dist / Math.max(1.0e-3f, dt));
		float wantY = dist > 1.0e-4f ? ey / dist * speed : 0f;
		float wantP = dist > 1.0e-4f ? ep / dist * speed : 0f;
		if (plan.bow != 0f && plan.distance > 1f) {
			// Head a little to one side of the goal, less and less on the way: a slightly bowed path.
			float bow = plan.bow * Math.min(1f, dist / plan.distance);
			float cos = Mth.cos(bow);
			float sin = Mth.sin(bow);
			float turned = wantY * cos - wantP * sin;
			wantP = wantY * sin + wantP * cos;
			wantY = turned;
		}
		float dvy = wantY - velYaw;
		float dvp = wantP - velPitch;
		float dv = (float) Math.sqrt(dvy * dvy + dvp * dvp);
		float maxDv = accel * dt;
		if (dv > maxDv) {
			dvy *= maxDv / dv;
			dvp *= maxDv / dv;
		}
		velYaw += dvy;
		velPitch += dvp;
		// No hard stop on the goal: a fast frame that carries it a hair past just drifts back.
		ctrlYaw += velYaw * dt;
		ctrlPitch += velPitch * dt;
	}

	private static boolean onTarget(LocalPlayer player, Aim plan) {
		double gcd = mouseStep();
		float tolerance = (float) Math.max(0.5, gcd * 1.5);
		return Math.abs(SmoothRotate.normalizeYaw(player.getYRot() - plan.endYaw)) <= tolerance
			&& Math.abs(player.getXRot() - plan.endPitch) <= tolerance;
	}

	private static double mouseStep() {
		Minecraft client = Minecraft.getInstance();
		double sensitivity = client.options == null ? 0.5 : client.options.sensitivity().get();
		double f = sensitivity * 0.6 + 0.2;
		return Math.max(1.0E-4, f * f * f * 8.0 * 0.15);
	}

	// ------------------------------------------------------------------ tick start

	private enum RodStep { IDLE, SELECT, USE, BACK }

	private static RodStep rodStep = RodStep.IDLE;
	private static int rodSlot = -1;
	private static int rodPrevSlot = -1;
	private static int rodWait;

	private enum MaskStep { IDLE, AWAIT_MENU, CLICK, CLOSE }

	private static MaskStep maskStep = MaskStep.IDLE;
	private static int maskWait;
	private static int maskMenuTicks;
	private static String maskName;

	/** Tick start, before keys are handled: one step of whatever is running. */
	public static void beforeKeybinds(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || client.gameMode == null) {
			return;
		}
		if (!enabled()) {
			if (aim != null || pressing || rodStep != RodStep.IDLE) {
				resetAll();
			}
			return;
		}
		holdTicks++;
		if (testMode) {
			testTick(client);
		}
		if (leapInTicks >= 0 && leapInTicks-- == 0) {
			leap(client);
		}
		if (rodStep != RodStep.IDLE) {
			letGo();
			rodTick(client, player);
			return;
		}
		if (wantMask && maskStep == MaskStep.IDLE) {
			wantMask = false;
			startMask(client, player);
		}
		if (wantRod) {
			wantRod = false;
			letGo();
			startRod(client, player);
			return;
		}
		if (!onDev(player)) {
			aim = null;
			letGo();
			return;
		}
		shootTick(client, player);
		stallTick();
		holdTick(client, player);
	}

	/** Right click is held down by Auto I4 right now. */
	private static boolean pressing;
	private static long lastAimMs;
	private static int holdTicks;
	private static int lastArrowTick = -100;

	private static boolean holdMode() {
		return StrayConfig.get().autoI4Hold && !cpsMode;
	}

	/**
	 * Holds right click from the first block until the device is done. It starts once the look is
	 * nearly there (not while still turning round to the device) and stays down between blocks.
	 */
	private static void holdTick(Minecraft client, LocalPlayer player) {
		long now = System.currentTimeMillis();
		Aim plan = aim;
		if (plan != null) {
			lastAimMs = now;
		}
		if (!holdMode() || alerted || client.gui.screen() != null || !player.getMainHandItem().is(Items.BOW)
			|| plan == null && now - lastAimMs > 1000L) {
			letGo();
			return;
		}
		if (!pressing) {
			long nano = System.nanoTime();
			if (plan == null || nano < plan.begin || nano < plan.clickAfter
				|| Math.abs(SmoothRotate.normalizeYaw(player.getYRot() - plan.endYaw)) > 6f
				|| Math.abs(player.getXRot() - plan.endPitch) > 6f) {
				return;
			}
			pressing = true;
		}
		OdinClicks.holdUse();
	}

	private static void letGo() {
		if (pressing) {
			pressing = false;
			OdinClicks.releaseUse();
		}
	}

	/** Vanilla is about to use the held item: with the button held, this is when an arrow leaves. */
	public static void onUse(Minecraft client) {
		Aim plan = aim;
		LocalPlayer player = client.player;
		if (!pressing || plan == null || player == null || !player.getMainHandItem().is(Items.BOW)) {
			return;
		}
		// Vanilla repeats a held use every 4 ticks; the bow ignores the ones inside its cooldown
		// (one tick of slack, the two clocks don't line up exactly).
		if (holdTicks - lastArrowTick < shotTicks() - 1) {
			return;
		}
		lastArrowTick = holdTicks;
		if (!plan.holding && onTargetNow(plan, player, System.nanoTime())) {
			fired(plan, player);
		}
	}

	private static void shootTick(Minecraft client, LocalPlayer player) {
		Aim plan = aim;
		if (plan == null || client.gui.screen() != null) {
			return;
		}
		// Noamm: a new block lit up while turning: go to that one instead.
		BlockPos newer = newerEmerald(plan.pos);
		if (newer != null && !newer.equals(plan.pos)) {
			activeEmerald = newer;
			shotActiveTick = -1L;
			lastAttemptTick = ServerTicks.seen();
			shootAt(newer, false);
			return;
		}
		if (alerted || done.size() >= 9) {
			aim = null;
			return;
		}
		if (plan.holding && System.currentTimeMillis() - plan.holdSince > 2500L) {
			// Nothing lit for a while: let go of the mouse.
			aim = null;
			return;
		}
		boolean bow = player.getMainHandItem().is(Items.BOW);
		boolean on = onTargetNow(plan, player, System.nanoTime());
		if (cpsMode) {
			// 20 cps the whole time, like holding a fast click while moving: the aim never waits
			// for the clicks. A lit block moves on after two clicks on it; a prediction is held.
			if (!bow) {
				return;
			}
			OdinClicks.rightClick();
			if (!on) {
				return;
			}
			shot(plan, player);
			if (plan.predicted || plan.holding || plan.clicks < 2) {
				return;
			}
			moveOn(plan);
			return;
		}
		if (!on || !bow || plan.holding) {
			plan.heldTicks = 0;
			return;
		}
		if (holdMode()) {
			// Held: onUse sees each arrow leave. If the bow is being drawn on this side there is
			// only one use to see and the server fires on its own; every bow has shot by then.
			if (pressing && ++plan.heldTicks >= shotTicks()) {
				fired(plan, player);
			}
			return;
		}
		OdinClicks.rightClick();
		fired(plan, player);
	}

	/** An arrow went out at this block: wait on a guess, or go on to the next one. */
	private static void fired(Aim plan, LocalPlayer player) {
		plan.heldTicks = 0;
		shot(plan, player);
		if (plan.predicted) {
			// Stay on the prediction: if it lights up, it is shot again at once (Noamm re-shoots
			// a lit block the look is already on, in case the early arrow landed too soon).
			plan.holding = true;
			plan.holdSince = System.currentTimeMillis();
			return;
		}
		moveOn(plan);
	}

	/** On target this tick: the look is on it (shot on the way in, no stop needed). */
	private static boolean onTargetNow(Aim plan, LocalPlayer player, long now) {
		// A single click waits for the way back from an overaim. With the button held, an arrow that
		// leaves while the look crosses the target counts too.
		return now >= plan.begin && now >= plan.clickAfter && (holdMode() || plan.point > 0 || plan.points.length == 1) && onTarget(player, plan);
	}

	/**
	 * A human reaction delay in nanoseconds: Reaction time times this share, varied by 25 %
	 * (skewed slow, like real reactions). None without Humanize.
	 */
	private static long reaction(float share) {
		StrayConfig config = StrayConfig.get();
		if (!config.autoI4Humanize || config.autoI4ReactionMs <= 0) {
			return 0L;
		}
		ThreadLocalRandom random = ThreadLocalRandom.current();
		double spread = Math.max(-0.25, Math.min(0.25, random.nextGaussian() * 0.1 + Math.abs(random.nextGaussian()) * 0.05));
		return (long) (config.autoI4ReactionMs * share * (1.0 + spread) * 1_000_000.0);
	}

	private static void shot(Aim plan, LocalPlayer player) {
		if (plan.pos.equals(activeEmerald)) {
			shotActiveTick = ServerTicks.seen();
		}
		lastShotPos = plan.pos;
		lastShotMs = System.currentTimeMillis();
		if (plan.clicks++ == 0) {
			testShot(player);
			shots++;
			if (plan.predicted) {
				predictedShots++;
			}
		}
	}

	/** Done with this block: straight on to the prediction (a sweep), or let go. */
	private static void moveOn(Aim plan) {
		if (chainPrediction) {
			chainPrediction = false;
			BlockPos next = prediction != null && !prediction.equals(plan.pos) ? prediction : predictionTarget(plan.pos, Set.of());
			if (next != null && !done.contains(next)) {
				shootAt(next, true);
				return;
			}
		}
		aim = null;
	}

	/** Noamm's watchdog: the lit block is still lit a second after the last try: shoot again. */
	private static void stallTick() {
		if (activeEmerald == null || !isEmerald(activeEmerald)) {
			return;
		}
		if (aim != null && aim.pos.equals(activeEmerald)) {
			return;
		}
		long tick = ServerTicks.seen();
		if (shotActiveTick >= 0L) {
			// Shot at it and it is still lit: missed. Straight back, no reaction delay (we know
			// where it is), even in the middle of a move to a prediction.
			if (tick - shotActiveTick < MISS_TICKS) {
				return;
			}
			debug("missed " + activeEmerald.toShortString() + ", going back");
			shotActiveTick = -1L;
			lastAttemptTick = tick;
			shootAt(activeEmerald, false);
			if (aim != null) {
				// Noticing a miss is a bit quicker than a surprise: you were watching that block.
				aim.begin = System.nanoTime() + reaction(0.6f);
			}
			return;
		}
		// Noamm's watchdog: never got a shot off at it for a second (and not aiming at it).
		if (aim != null && !aim.holding) {
			return;
		}
		if (tick - lastAttemptTick < STALL_TICKS) {
			return;
		}
		lastAttemptTick = tick;
		shootAt(activeEmerald, false);
	}

	// ------------------------------------------------------------------ rod swap

	private static void startRod(Minecraft client, LocalPlayer player) {
		int slot = -1;
		for (int i = 0; i < 9; i++) {
			ItemStack stack = player.getInventory().getItem(i);
			if (stack.is(Items.FISHING_ROD)) {
				slot = i;
				break;
			}
		}
		if (slot < 0) {
			say("§cNo fishing rod in your hotbar");
			return;
		}
		if (testMode) {
			say("§7Test: would rod swap now");
			return;
		}
		rodSlot = slot;
		rodPrevSlot = player.getInventory().getSelectedSlot();
		rodStep = RodStep.SELECT;
		rodTick(client, player);
	}

	private static void rodTick(Minecraft client, LocalPlayer player) {
		switch (rodStep) {
			case SELECT -> {
				if (!SlotGuard.canSwap()) {
					return;
				}
				drainHotbarKeys(client);
				player.getInventory().setSelectedSlot(rodSlot);
				SlotGuard.markSwapped();
				rodWait = 2;
				rodStep = RodStep.USE;
			}
			case USE -> {
				if (rodWait-- > 0) {
					return;
				}
				if (player.getMainHandItem().is(Items.FISHING_ROD)) {
					OdinClicks.rightClick();
				}
				rodWait = 2;
				rodStep = RodStep.BACK;
			}
			case BACK -> {
				if (rodWait-- > 0 || !SlotGuard.canSwap()) {
					return;
				}
				drainHotbarKeys(client);
				if (rodPrevSlot >= 0 && rodPrevSlot < 9 && rodPrevSlot != rodSlot) {
					player.getInventory().setSelectedSlot(rodPrevSlot);
					SlotGuard.markSwapped();
				}
				rodStep = RodStep.IDLE;
				say("§fRod swapped");
				// The look kept going during the swap; the next shot waits a moment for the bow.
				if (aim != null) {
					aim.clickAfter = Math.max(aim.clickAfter, System.nanoTime() + 50_000_000L + reaction(0.4f));
				}
			}
			default -> {
			}
		}
	}

	/** Your own number keys this tick would be a second slot change. */
	private static void drainHotbarKeys(Minecraft client) {
		for (KeyMapping key : client.options.keyHotbarSlots) {
			while (key.consumeClick()) {
				// drained
			}
		}
	}

	// ------------------------------------------------------------------ mask swap

	private static void startMask(Minecraft client, LocalPlayer player) {
		if (testMode) {
			say("§7Test: would swap masks now");
			return;
		}
		if (player.isDeadOrDying()) {
			return;
		}
		player.connection.sendCommand("stats");
		maskStep = MaskStep.AWAIT_MENU;
		maskWait = 0;
		maskMenuTicks = 0;
	}

	/**
	 * Tick start with a screen open (vanilla skips keys then): the mask click in Stats &amp;
	 * Equipment, 7 ticks after it opens (Noamm waits 350 ms), then closing it a tick later.
	 */
	public static void screenStep(Minecraft client) {
		if (maskStep == MaskStep.IDLE) {
			return;
		}
		LocalPlayer player = client.player;
		if (player == null || client.gameMode == null) {
			maskStep = MaskStep.IDLE;
			return;
		}
		switch (maskStep) {
			case AWAIT_MENU -> {
				if (++maskWait > 100) {
					maskStep = MaskStep.IDLE;
					say("§cStats menu did not open");
					return;
				}
				if (statsMenuOpen(client)) {
					maskStep = MaskStep.CLICK;
				}
			}
			case CLICK -> {
				if (!statsMenuOpen(client)) {
					maskStep = MaskStep.IDLE;
					return;
				}
				if (++maskMenuTicks < 7) {
					return;
				}
				AbstractContainerMenu menu = player.containerMenu;
				List<Slot> slots = menu.slots;
				Slot found = null;
				for (int i = Math.max(0, slots.size() - 36); i < slots.size(); i++) {
					String id = ItemIds.skyblockId(slots.get(i).getItem());
					if (id != null && (id.contains("SPIRIT_MASK") || id.contains("BONZO_MASK"))) {
						found = slots.get(i);
						break;
					}
				}
				if (found == null) {
					say("§cNo Spirit or Bonzo Mask in your inventory");
					maskStep = MaskStep.CLOSE;
					return;
				}
				maskName = found.getItem().getHoverName().getString();
				OdinClicks.guiClick(menu.containerId, found.index, 0, ContainerInput.PICKUP);
				maskStep = MaskStep.CLOSE;
			}
			case CLOSE -> {
				if (client.gui.screen() instanceof AbstractContainerScreen<?>) {
					player.closeContainer();
				}
				maskStep = MaskStep.IDLE;
				if (maskName != null) {
					say("§fSwapped to §r" + maskName);
					maskName = null;
				}
			}
			default -> {
			}
		}
	}

	private static boolean statsMenuOpen(Minecraft client) {
		if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
			return false;
		}
		String title = screen.getTitle().getString().toLowerCase(java.util.Locale.ROOT).trim();
		return title.contains("stats & equipment") || title.contains("stats and equipment");
	}

	// ------------------------------------------------------------------ leap

	private static void leap(Minecraft client) {
		if (leaped) {
			return;
		}
		leaped = true;
		tickTimer = -1;
		if (testMode) {
			say("§7Test: would leap now");
			return;
		}
		if (dev.stray.client.dungeon.autoleap.LeapRunner.busy() || !onDev(client.player)) {
			// Auto Leap's own I4 leap already went (or you left the device).
			return;
		}
		StrayConfig config = StrayConfig.get();
		List<DungeonParty.Member> alive = new ArrayList<>();
		for (DungeonParty.Member member : DungeonParty.others()) {
			if (!member.dead) {
				alive.add(member);
			}
		}
		DungeonParty.Member pick = null;
		String melody = dev.stray.client.dungeon.autoleap.AutoLeap.melodyTarget();
		if (config.autoI4LeapMelody && melody != null) {
			for (DungeonParty.Member member : alive) {
				if (member.name.equals(melody)) {
					pick = member;
				}
			}
		}
		if (pick == null) {
			DungeonParty.DungeonClass preferred = LEAP_CLASSES[Math.floorMod(config.autoI4LeapClass, LEAP_CLASSES.length)];
			pick = firstOf(alive, preferred);
			for (int i = 0; pick == null && i < LEAP_CLASSES.length; i++) {
				pick = firstOf(alive, LEAP_CLASSES[i]);
			}
		}
		if (pick == null) {
			say("§cNobody to leap to");
			return;
		}
		dev.stray.client.dungeon.autoleap.LeapRunner.leapAs("Auto I4", pick.name);
	}

	private static DungeonParty.Member firstOf(List<DungeonParty.Member> members, DungeonParty.DungeonClass clazz) {
		for (DungeonParty.Member member : members) {
			if (member.clazz == clazz) {
				return member;
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ visuals

	private static void render() {
		Minecraft client = Minecraft.getInstance();
		StrayConfig config = StrayConfig.get();
		if (!config.autoI4 || !config.autoI4Highlight || client.level == null || !inBoss() || !onDev(client.player)) {
			return;
		}
		if (target == null && done.isEmpty()) {
			return;
		}
		int rgb = CombatColors.rgb(config.autoI4Accent, config.autoI4Rgb);
		long now = System.currentTimeMillis();
		// Done blocks: a bright pop that settles into a faint mark.
		for (BlockPos pos : done) {
			long age = now - doneAt.getOrDefault(pos, 0L);
			float t = Mth.clamp(age / 450f, 0f, 1f);
			float ease = 1f - (1f - t) * (1f - t) * (1f - t);
			int fillA = (int) Mth.lerp(ease, 0x70, 0x14);
			int strokeA = (int) Mth.lerp(ease, 0xFF, 0x40);
			double grow = 0.12 * (1f - ease);
			Gizmos.cuboid(new AABB(pos).inflate(0.004 + grow), GizmoStyle.strokeAndFill(strokeA << 24 | rgb, 1.5f, fillA << 24 | rgb));
		}
		// The lit block: brackets that close in on it, then a soft breathing fill.
		if (target != null && isEmerald(target) && !done.contains(target)) {
			float t = Mth.clamp((now - targetAt) / 220f, 0f, 1f);
			float ease = 1f - (1f - t) * (1f - t) * (1f - t);
			double closeIn = 0.35 * (1f - ease);
			float breathe = 0.5f + 0.5f * (float) Math.sin(now / 140.0);
			int fillA = (int) (0x38 + 0x38 * breathe * ease);
			Gizmos.cuboid(new AABB(target).inflate(0.006 + closeIn), GizmoStyle.strokeAndFill(0xFF000000 | rgb, 2.5f, fillA << 24 | rgb));
		}
		// The prediction: just a thin outline, half strength.
		if (config.autoI4Predict && prediction != null && !prediction.equals(target) && !done.contains(prediction)) {
			Gizmos.cuboid(new AABB(prediction).inflate(0.004), GizmoStyle.stroke(0x90000000 | rgb, 1.5f));
		}
	}

	// ------------------------------------------------------------------ chat

	private static void say(String text) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || !StrayConfig.get().autoI4Chat) {
			return;
		}
		MutableComponent line = Component.literal("Stray").withColor(SignatureLook.accent() & 0xFFFFFF)
			.append(Component.literal(" » ").withColor(0x5A5A66))
			.append(Component.literal("I4 ").withColor(0xE8E8F0))
			.append(Component.literal("§8│ §7" + text));
		client.player.sendSystemMessage(line);
	}

	// ------------------------------------------------------------------ test

	public static boolean toggleTerror() {
		forceTerror = !forceTerror;
		return forceTerror;
	}

	public static boolean toggleCps() {
		cpsMode = !cpsMode;
		return cpsMode;
	}

	public static boolean toggleDebug() {
		debug = !debug;
		return debug;
	}

	/**
	 * Debug: every emerald change near you and every change on the device, with each check
	 * Auto I4 makes, so a sim server that does something different shows where it stops.
	 */
	private static void trace(BlockPos pos, BlockState before, BlockState after) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null) {
			return;
		}
		boolean device = index(pos) >= 0;
		boolean emerald = after.is(Blocks.EMERALD_BLOCK) || before.is(Blocks.EMERALD_BLOCK);
		if (!device && !(emerald && player.blockPosition().distSqr(pos) < 40 * 40)) {
			return;
		}
		String held = player.getMainHandItem().is(Items.BOW) ? "§abow" : player.getMainHandItem().is(Items.FISHING_ROD) ? "§arod" : "§c" + player.getMainHandItem().getItem();
		debug("§f" + pos.toShortString() + " §7" + name(before) + " → " + name(after)
			+ " §8· " + flag("device", device)
			+ " §8· " + flag("on", enabled())
			+ " §8· " + flag("boss", inBoss())
			+ " §8· " + flag("platform", onDev(player))
			+ (onDev(player) ? "" : String.format(java.util.Locale.ROOT, " §8(you %.1f %.1f %.1f)", player.getX(), player.getY(), player.getZ()))
			+ " §8· §7" + held);
	}

	/** One line with each check, for the debug command. */
	public static String status() {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return "";
		}
		String held = player.getMainHandItem().is(Items.BOW) ? "§abow" : player.getMainHandItem().is(Items.FISHING_ROD) ? "§arod" : "§cno bow";
		return flag("Auto I4 on", enabled()) + " §8· " + flag("boss (dev mode)", inBoss()) + " §8· " + flag("platform", onDev(player))
			+ String.format(java.util.Locale.ROOT, " §8(you %.1f %.1f %.1f, needs x 62-65, y 127, z 34-37)", player.getX(), player.getY(), player.getZ())
			+ " §8· " + held + " §8· §7timer " + (tickTimer < 0 ? "off" : tickTimer + " ticks");
	}

	private static String flag(String name, boolean ok) {
		return (ok ? "§a" : "§c") + name;
	}

	private static String name(BlockState state) {
		return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
	}

	private static void debug(String text) {
		Minecraft client = Minecraft.getInstance();
		if (debug && client.player != null) {
			client.player.sendSystemMessage(Component.literal("§bStray §7» §8[i4] §7" + text));
		}
	}

	public static boolean testMode() {
		return testMode;
	}

	/**
	 * Test mode: a copy of the device, client side only (nothing is placed on the server), set
	 * where you stand as if you were on the I4 platform. Blocks light up one by one; a block you
	 * shot (looking at it within a block when the shot goes) turns blue a moment later. The rod,
	 * mask and leap only say what they would do.
	 */
	public static void startTest(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null || client.level == null) {
			return;
		}
		resetAll();
		BlockPos feet = player.blockPosition();
		offset = new BlockPos(feet.getX() - 63, feet.getY() - 127, feet.getZ() - 35);
		for (int i = 0; i < DEV.length; i++) {
			client.level.setBlock(dev(i), BLUE_TERRACOTTA.defaultBlockState(), 3);
		}
		testMode = true;
		testNextLightMs = System.currentTimeMillis() + 1500L;
		startTimer();
	}

	public static void stopTest(Minecraft client) {
		if (client.level != null) {
			for (int i = 0; i < DEV.length; i++) {
				client.level.setBlock(dev(i), Blocks.AIR.defaultBlockState(), 3);
			}
		}
		testMode = false;
		offset = BlockPos.ZERO;
		resetAll();
	}

	private static BlockPos testLit;
	private static long testHitMs;

	private static void testTick(Minecraft client) {
		long now = System.currentTimeMillis();
		if (testLit != null && testHitMs != 0L && now >= testHitMs) {
			BlockState before = client.level.getBlockState(testLit);
			BlockState after = BLUE_TERRACOTTA.defaultBlockState();
			onBlockUpdate(testLit, before, after);
			client.level.setBlock(testLit, after, 3);
			testLit = null;
			testHitMs = 0L;
			testNextLightMs = now + ThreadLocalRandom.current().nextLong(150, 600);
			if (done.size() >= 9) {
				complete();
			}
		}
		if (testLit == null && now >= testNextLightMs && done.size() < 9) {
			List<BlockPos> left = new ArrayList<>();
			for (int i = 0; i < DEV.length; i++) {
				if (!done.contains(dev(i))) {
					left.add(dev(i));
				}
			}
			testLit = left.get(ThreadLocalRandom.current().nextInt(left.size()));
			BlockState before = client.level.getBlockState(testLit);
			BlockState after = Blocks.EMERALD_BLOCK.defaultBlockState();
			onBlockUpdate(testLit, before, after);
			client.level.setBlock(testLit, after, 3);
		}
	}

	/** Test mode: a shot just went; if it was aimed at the lit block, it turns blue soon. */
	private static void testShot(LocalPlayer player) {
		if (!testMode || testLit == null || testHitMs != 0L) {
			return;
		}
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getViewVector(1f);
		Vec3 centre = Vec3.atCenterOf(testLit);
		double along = centre.subtract(eye).dot(look);
		Vec3 closest = eye.add(look.scale(along));
		if (closest.distanceTo(centre) < 1.6) {
			testHitMs = System.currentTimeMillis() + 250L;
		}
	}

	// ------------------------------------------------------------------ reset

	private static void resetDevice() {
		done.clear();
		lit.clear();
		doneAt.clear();
		lastPredictions.clear();
		lastShotPos = null;
		target = null;
		targetAim = null;
		prediction = null;
		predictionAim = null;
		activeEmerald = null;
		shotActiveTick = -1L;
		aim = null;
		chainPrediction = false;
		deviceStartMs = 0L;
		shots = 0;
		predictedShots = 0;
	}

	private static void resetAll() {
		resetDevice();
		stopLook();
		letGo();
		tickTimer = -1;
		maskChanged = false;
		rodSwapped = false;
		leaped = false;
		alerted = false;
		wantRod = false;
		wantMask = false;
		leapInTicks = -1;
		rodStep = RodStep.IDLE;
		maskStep = MaskStep.IDLE;
		testLit = null;
		testHitMs = 0L;
	}

}

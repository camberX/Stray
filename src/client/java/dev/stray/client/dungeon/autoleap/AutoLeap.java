package dev.stray.client.dungeon.autoleap;

import dev.stray.client.config.LeapPreset;
import dev.stray.client.config.LeapTargetConfig;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.DevMode;
import dev.stray.client.dungeon.DungeonParty.DungeonClass;
import dev.stray.client.dungeon.DungeonParty.Member;
import dev.stray.client.dungeon.DungeonParty;
import dev.stray.client.dungeon.PositionAlerts;
import dev.stray.client.item.ItemIds;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mixin.BossHealthOverlayAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.AABB;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static dev.stray.client.dungeon.DungeonParty.DungeonClass.ARCHER;
import static dev.stray.client.dungeon.DungeonParty.DungeonClass.BERSERK;
import static dev.stray.client.dungeon.DungeonParty.DungeonClass.HEALER;
import static dev.stray.client.dungeon.DungeonParty.DungeonClass.MAGE;
import static dev.stray.client.dungeon.DungeonParty.DungeonClass.TANK;
import static dev.stray.client.dungeon.autoleap.F7Phase.Phase.P1;
import static dev.stray.client.dungeon.autoleap.F7Phase.Phase.P2;
import static dev.stray.client.dungeon.autoleap.F7Phase.Phase.P3;
import static dev.stray.client.dungeon.autoleap.F7Phase.Phase.P4;
import static dev.stray.client.dungeon.autoleap.F7Phase.Phase.P5;
import static dev.stray.client.dungeon.autoleap.F7Phase.inPhase;
import static dev.stray.client.dungeon.autoleap.F7Phase.inPhaseAt;

/**
 * Auto Leap and Fast Leap, ported from quoi's autoleap module (jcnlk/quoi, used with
 * permission). Auto Leap leaps by itself on F7 events (crystals, Storm's crushes and death,
 * predev, I4, finished P3 sections, Necron, the relic, door openers during clear). Fast Leap
 * turns a left click with the Spirit Leap into a leap to the target set for where you
 * stand. Targets are a class or a player name ({@link StrayConfig#leapMode}). The leaping
 * itself is {@link LeapRunner}. Full edition only.
 */
public final class AutoLeap {
	/** One leap target: its id in the config, label and what it does in each mode. */
	public record Target(String id, String label, String autoDesc, String fastDesc, boolean auto, boolean fast, BooleanSupplier matches) {
	}

	private static final AABB MIDDLE = new AABB(47, 64, 69, 62, 75, 84);
	private static final AABB CRYSTAL_A = new AABB(78, 233, 46, 87, 243, 55);
	private static final AABB CRYSTAL_B = new AABB(60, 233, 46, 69, 243, 55);
	private static final AABB I4 = new AABB(62, 127, 34, 65, 130, 37);
	private static final AABB YELLOW = new AABB(24, 170, 86, 41, 172, 103);
	private static final AABB PURPLE = new AABB(106, 170, 86, 125, 172, 103);
	private static final AABB BETWEEN = new AABB(41, 163, 86, 106, 172, 103);
	private static final Set<String> RELICS = Set.of("GREEN_KING_RELIC", "PURPLE_KING_RELIC", "BLUE_KING_RELIC", "ORANGE_KING_RELIC", "RED_KING_RELIC");
	private static final Pattern DOOR = Pattern.compile("^(?:\\[\\w+] )?(\\w+) opened a (?:WITHER|Blood) door!");
	private static final Pattern PARTY = Pattern.compile("^Party > (?:\\[[^\\]]+\\] )?(\\w{1,16}): (.+)$");
	private static final Set<String> MELODY = Set.of("1/3", "2/3", "33%", "66%", "67%");

	/** Filled in by {@link #targets()}; the conditions read the player's spot at call time. */
	private static List<Target> targets;

	private static int crystalCount;
	private static int crushCount;
	private static boolean p4Leaped;
	private static boolean relicLeaped;
	private static boolean bloodOpen;
	private static String melodyTarget;
	private static String lastDoorOpener;
	private static ClientLevel lastLevel;
	private static boolean listening;

	private AutoLeap() {
	}

	/** Who said they are on melody in party chat this run, or null. */
	public static String melodyTarget() {
		return melodyTarget;
	}

	public static List<Target> targets() {
		if (targets == null) {
			targets = List.of(
				new Target("door", "Door opener", "Leap when a teammate opens a Wither or Blood door.", "Leap to the last Wither or Blood door opener during clear.", true, true, () -> true),
				new Target("crystal", "Crystal", "Leap when you pick up an Energy Crystal.", "Leap from either P1 crystal platform.", true, true,
					() -> inPhase(P1) && at(CRYSTAL_A, CRYSTAL_B)),
				new Target("p1", "P1", "Leap on the second Energy Laser charge in P1.", "Leap from P1 (Crystal takes priority on the platforms).", true, true,
					() -> inPhase(P1) && inPhaseAt(P1) && !(enabled("crystal", autoMode) && at(CRYSTAL_A, CRYSTAL_B))),
				new Target("crush1", "First crush", "Leap after Storm's first crush.", "", true, false, () -> inPhase(P2)),
				new Target("crush2", "Second crush", "Leap after Storm's second crush.", "", true, false, () -> inPhase(P2)),
				new Target("enrage", "Storm enrage", "Leap when Storm is enraged.", "", true, false, () -> inPhase(P2)),
				new Target("stormdeath", "Storm death", "Leap on Storm's death line.", "Leap from P2 outside the pads and the area between them.", true, true,
					() -> inPhase(P2) && (autoMode || inPhaseAt(P2) && !at(YELLOW, PURPLE, BETWEEN))),
				new Target("yellow", "Yellow pad", "", "Leap from the yellow pad.", false, true, () -> inPhase(P2) && at(YELLOW)),
				new Target("purple", "Purple pad", "", "Leap from the purple pad.", false, true, () -> inPhase(P2) && at(PURPLE)),
				new Target("between", "Between pads", "", "Leap from between the purple and yellow pads.", false, true, () -> inPhase(P2) && at(BETWEEN)),
				new Target("predev", "Predev", "Leap on Storm's lightning line while you are in P3.", "Leap from P3 while Maxor or Storm is still up.", true, true,
					() -> inPhaseAt(P3) && inPhase(P1, P2)),
				new Target("i4", "I4", "Leap after you finish I4 in section 1 or 2.", "Leap from the I4 device.", true, true,
					() -> inPhase(P3) && at(I4)),
				section(1), section(2), section(3), section(4),
				new Target("middle", "Middle", "Leap on Necron's 'Goodbye.' while outside the middle in P4.", "Leap from P4 outside the middle platform.", true, true,
					() -> inPhase(P4) && inPhaseAt(P4) && !at(MIDDLE)),
				new Target("p4", "P4", "Leap once at about 5% Necron health.", "Leap from the P4 middle platform.", true, true,
					() -> inPhase(P4) && inPhaseAt(P4) && (autoMode || at(MIDDLE))),
				new Target("relic", "Relic", "Leap once after you pick up a relic in M7 P5.", "Leap during M7 P5.", true, true,
					() -> inPhase(P5) && inPhaseAt(P5))
			);
		}
		return targets;
	}

	private static Target section(int n) {
		return new Target("s" + n, "Section " + n, "Leaving or finishing section " + n + ".", "Your P3 section is " + n + ".", true, true, () -> inPhase(P3));
	}

	/** Set while a target condition is checked for Auto Leap (some conditions differ). */
	private static boolean autoMode;

	public static void init() {
		if (listening) {
			return;
		}
		listening = true;
		F7Phase.listen((stage, full) -> {
			StrayConfig config = StrayConfig.get();
			if (config.autoLeap && config.autoLeapP3 && config.autoLeapOnlyGate == full && inPhaseAt(P3) && !matches("i4", true)) {
				leapToSection(stage, true);
			}
		});
	}

	// ------------------------------------------------------------------ config access

	public static LeapTargetConfig config(String id, boolean auto) {
		StrayConfig config = StrayConfig.get();
		return (auto ? config.autoLeapTargets : config.fastLeapTargets).computeIfAbsent(id, k -> new LeapTargetConfig());
	}

	private static Target target(String id) {
		for (Target target : targets()) {
			if (target.id.equals(id)) {
				return target;
			}
		}
		return null;
	}

	/**
	 * On: a target is on once it has someone to leap to (a class, or a name in name mode);
	 * the section targets also need the P3 toggle. The door opener has its own toggle.
	 */
	public static boolean enabled(String id, boolean auto) {
		StrayConfig config = StrayConfig.get();
		LeapTargetConfig target = config(id, auto);
		if ("door".equals(id)) {
			return target.on;
		}
		return isSet(target) && (!isSection(id) || (auto ? config.autoLeapP3 : config.fastLeapP3));
	}

	/** Has someone to leap to: a name in name mode, else a class. */
	private static boolean isSet(LeapTargetConfig target) {
		return StrayConfig.get().leapMode == 1 ? target.name != null && !target.name.isBlank() : classAt(target.clazz) != null;
	}

	public static boolean isSection(String id) {
		return id.length() == 2 && id.charAt(0) == 's' && Character.isDigit(id.charAt(1));
	}

	private static boolean matches(String id, boolean auto) {
		Target target = target(id);
		if (target == null) {
			return false;
		}
		boolean prior = autoMode;
		autoMode = auto;
		try {
			return target.matches.getAsBoolean();
		} finally {
			autoMode = prior;
		}
	}

	/** Leaps to this target's class or name when it is on and its condition holds. */
	private static boolean leap(String id, boolean auto) {
		if (!enabled(id, auto) || !matches(id, auto)) {
			return false;
		}
		StrayConfig config = StrayConfig.get();
		if ("i4".equals(id) && melodyTarget != null && (auto ? config.autoLeapMelody : config.fastLeapMelody)) {
			LeapRunner.leapAs(source(auto), melodyTarget);
			return true;
		}
		return leap(config(id, auto), auto);
	}

	/** Leaps to a target's class or name; false when none is set. */
	private static boolean leap(LeapTargetConfig target, boolean auto) {
		if (!isSet(target)) {
			return false;
		}
		if (StrayConfig.get().leapMode == 1) {
			LeapRunner.leapAs(source(auto), target.name.trim());
		} else {
			LeapRunner.source = source(auto);
			LeapRunner.leapToClass(classAt(target.clazz));
		}
		return true;
	}

	private static String source(boolean auto) {
		return auto ? "Auto leap" : "Fast leap";
	}

	/**
	 * Debug: leap the way this target is set up, ignoring its boss condition and whether Auto
	 * or Fast Leap is on. Returns why it could not, or null.
	 */
	public static String debugLeap(String id, boolean auto) {
		if (target(id) == null) {
			return "unknown target";
		}
		LeapRunner.setLoose();
		return leap(config(id, auto), auto) ? null
			: "no " + (StrayConfig.get().leapMode == 1 ? "player name" : "class") + " set for it (" + (auto ? "Auto" : "Fast") + " Leap settings)";
	}

	public static List<String> targetIds() {
		return targets().stream().map(Target::id).toList();
	}

	public static final DungeonClass[] CLASSES = {ARCHER, BERSERK, HEALER, MAGE, TANK};

	public static DungeonClass classAt(int index) {
		return index >= 0 && index < CLASSES.length ? CLASSES[index] : null;
	}

	private static void leapToSection(int stage, boolean auto) {
		int at = F7Phase.stageAt(Minecraft.getInstance().player);
		if (at != 0 && at <= stage && stage >= 1 && stage <= 4) {
			String id = "s" + stage;
			String area = auto ? config(id, true).waitArea : "";
			if (area != null && !area.isBlank() && enabled(id, true) && matches(id, true)) {
				// Wait for position: hold the leap until the target stands in that area.
				waitId = id;
				waitArea = area.trim();
				waitUntil = System.currentTimeMillis() + WAIT_MS;
				return;
			}
			leap(id, auto);
		}
	}

	private static final long WAIT_MS = 20_000L;
	private static String waitId;
	private static String waitArea;
	private static long waitUntil;

	/** The teammate a section leap would go to, if loaded near you. */
	private static Member waitTarget(String id) {
		LeapTargetConfig target = config(id, true);
		for (Member member : DungeonParty.others()) {
			if (StrayConfig.get().leapMode == 1 ? member.name.equalsIgnoreCase(target.name == null ? "" : target.name.trim())
				: member.clazz == classAt(target.clazz)) {
				return member;
			}
		}
		return null;
	}

	private static void tickWait() {
		if (waitId == null) {
			return;
		}
		if (System.currentTimeMillis() > waitUntil || !inPhase(P3)) {
			waitId = null;
			return;
		}
		Member member = waitTarget(waitId);
		if (member != null && member.entity != null && !member.dead
			&& PositionAlerts.isIn(waitArea, member.entity.position())) {
			String id = waitId;
			waitId = null;
			leap(id, true);
		}
	}

	private static boolean leapToDoorOpener(String name, boolean auto) {
		StrayConfig config = StrayConfig.get();
		Minecraft client = Minecraft.getInstance();
		if (!enabled("door", auto) || name == null || client.player == null
			|| name.equals(client.player.getGameProfile().name())
			|| bloodOpen && (auto ? config.autoLeapDoorAfterBlood : config.fastLeapDoorAfterBlood)) {
			return false;
		}
		LeapRunner.leapAs(source(auto), name);
		return true;
	}

	private static boolean at(AABB... boxes) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null) {
			return false;
		}
		for (AABB box : boxes) {
			if (box.contains(player.position())) {
				return true;
			}
		}
		return false;
	}

	// ------------------------------------------------------------------ events

	private static boolean inDungeon() {
		return SkyblockLocation.inDungeon || DevMode.on();
	}

	public static void tick(Minecraft client) {
		if (client.level != lastLevel) {
			lastLevel = client.level;
			reset();
		}
		followOwnClass();
		StrayConfig config = StrayConfig.get();
		if (!config.autoLeap || client.player == null || !F7Phase.inF7Boss()) {
			waitId = null;
			return;
		}
		tickWait();
		var bossBars = ((BossHealthOverlayAccessor) client.gui.hud.getBossOverlay()).stray$events().values();
		// P4: once at about 5% Necron health.
		if (!p4Leaped && enabled("p4", true) && matches("p4", true)) {
			for (LerpingBossEvent event : bossBars) {
				float progress = event.getProgress();
				if (progress >= 0.001f && progress <= 0.051f && event.getName().getString().toLowerCase(Locale.ROOT).contains("necron")) {
					p4Leaped = true;
					leap("p4", true);
					break;
				}
			}
		}
		for (LerpingBossEvent event : bossBars) {
			F7Phase.onBossBar(event.getName().getString());
		}
		// Relic: once, when one is in the last hotbar slot.
		if (!relicLeaped && enabled("relic", true) && matches("relic", true) && hasRelic(client.player)) {
			relicLeaped = leap("relic", true);
		}
	}

	/** An M7 relic is in the last hotbar slot. */
	static boolean hasRelic(LocalPlayer player) {
		String id = ItemIds.skyblockId(player.getInventory().getItem(8));
		return id != null && RELICS.contains(id);
	}

	private static void reset() {
		waitId = null;
		crystalCount = 0;
		crushCount = 0;
		p4Leaped = false;
		relicLeaped = false;
		bloodOpen = false;
		melodyTarget = null;
		lastDoorOpener = null;
	}

	public static void onChat(String plain) {
		if (plain == null || !inDungeon()) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		Matcher party = PARTY.matcher(plain);
		if (party.matches() && !party.group(2).endsWith(")") && MELODY.stream().anyMatch(party.group(2)::contains)) {
			melodyTarget = party.group(1);
		}
		if ("The BLOOD DOOR has been opened!".equals(plain)) {
			bloodOpen = true;
		}
		Matcher door = DOOR.matcher(plain);
		if (door.find()) {
			lastDoorOpener = door.group(1);
			if (config.autoLeap && !SkyblockLocation.inBoss) {
				leapToDoorOpener(lastDoorOpener, true);
			}
		}
		if (!config.autoLeap || !F7Phase.inF7Boss()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		String self = client.player == null ? "" : client.player.getGameProfile().name();
		switch (plain) {
			case "[BOSS] Storm: Oof", "[BOSS] Storm: Ouch, that hurt!" -> {
				if (++crushCount <= 2) {
					leap("crush" + crushCount, true);
				}
			}
			case "The Energy Laser is charging up!" -> {
				if (enabled("p1", true) && ++crystalCount == 2) {
					leap("p1", true);
				}
			}
			case "⚠ Storm is enraged! ⚠" -> leap("enrage", true);
			case "[BOSS] Storm: I'd be happy to show you what that's like!" -> leap("predev", true);
			case "[BOSS] Necron: Goodbye." -> leap("middle", true);
			case "[BOSS] Storm: I should have known that I stood no chance." -> leap("stormdeath", true);
			default -> {
				if (plain.equals(self + " picked up an Energy Crystal!")) {
					leap("crystal", true);
				} else if ((F7Phase.stage() == 1 || F7Phase.stage() == 2) && plain.startsWith(self + " completed a device!")) {
					leap("i4", true);
				}
			}
		}
	}

	/** A left click Fast Leap took from the mouse, waiting for the next tick start. */
	private static boolean fastClick;

	/**
	 * Mouse button pressed (before the game sees it): with Fast Leap on and a Spirit Leap in
	 * hand in a dungeon, a left click is Fast Leap's and the game never gets it, like quoi.
	 */
	public static boolean takeLeftClick(int button) {
		boolean take = button == 0 && fastReady(Minecraft.getInstance());
		fastClick |= take;
		return take;
	}

	/** Fast Leap could take a click now: in a dungeon, no menu open, a Spirit Leap in hand. */
	private static boolean fastReady(Minecraft client) {
		return StrayConfig.get().fastLeap && client.player != null && client.gui.screen() == null && inDungeon()
			&& LeapRunner.isLeap(client.player.getMainHandItem());
	}

	/**
	 * Fast Leap, at tick start: a left click while holding the Spirit Leap becomes a leap to
	 * the target for where you stand. The click itself is dropped (it would do nothing with
	 * the leap anyway).
	 */
	public static void beforeKeybinds(Minecraft client) {
		boolean clicked = fastClick;
		fastClick = false;
		if (!fastReady(client)) {
			return;
		}
		// Attack bound to a key instead of the mouse: the same click, taken here.
		while (client.options.keyAttack.consumeClick()) {
			clicked = true;
		}
		// No extra wait between clicks, as in quoi: clicks in one tick count once, and a click
		// while a leap runs is queued by LeapRunner.
		if (clicked && !attemptFastLeap() && StrayConfig.get().fastLeapP3 && F7Phase.inF7Boss()) {
			leapToSection(F7Phase.stageAt(client.player), false);
		}
	}

	private static final String[] FAST_ORDER = {"crystal", "predev", "relic", "p1", "p4", "yellow", "purple", "between", "stormdeath", "middle", "i4"};

	private static boolean attemptFastLeap() {
		if (!SkyblockLocation.inBoss && !DevMode.on()) {
			Member opener = DungeonParty.lastDoorOpener();
			String name = opener != null ? opener.name : lastDoorOpener;
			return leapToDoorOpener(name, false);
		}
		if (!F7Phase.inF7Boss()) {
			return false;
		}
		for (String id : FAST_ORDER) {
			if (enabled(id, false) && matches(id, false)) {
				return leap(id, false);
			}
		}
		return false;
	}

	// ------------------------------------------------------------------ class profiles

	/** With class profiles on: your class in this run, once the tab list shows it. */
	private static void followOwnClass() {
		StrayConfig config = StrayConfig.get();
		if (!config.leapClassProfiles || !inDungeon() || !(config.autoLeap || config.fastLeap)) {
			return;
		}
		Member self = DungeonParty.self();
		if (self != null && self.clazz != null && self.clazz != DungeonClass.EMPTY && !self.clazz.label.equals(config.leapClassActive)) {
			switchClassProfile(self.clazz, true);
		}
	}

	/** The class whose leap settings are live, or null before any. */
	public static DungeonClass activeClassProfile() {
		DungeonClass clazz = DungeonClass.fromName(StrayConfig.get().leapClassActive);
		return clazz == DungeonClass.EMPTY ? null : clazz;
	}

	/** Menu: edit the next class's profile (Archer, Berserk, Healer, Mage, Tank, round). */
	public static void cycleClassProfile() {
		int current = Arrays.asList(CLASSES).indexOf(activeClassProfile());
		switchClassProfile(CLASSES[(current + 1) % CLASSES.length], false);
	}

	/**
	 * Keeps the live settings as the profile of the class they belonged to, then loads this
	 * class's profile. A class with no profile yet starts from the live settings.
	 */
	private static void switchClassProfile(DungeonClass clazz, boolean announce) {
		StrayConfig config = StrayConfig.get();
		String from = config.leapClassActive == null ? "" : config.leapClassActive;
		if (!from.isEmpty()) {
			config.leapClassPresets.put(from, snapshot(config));
		}
		LeapPreset next = config.leapClassPresets.get(clazz.label);
		if (next != null) {
			apply(config, next);
		} else {
			config.leapClassPresets.put(clazz.label, snapshot(config));
		}
		config.leapClassActive = clazz.label;
		config.save();
		if (announce) {
			LeapRunner.tell("§aLeap settings switched to your §f" + clazz.label + " §aprofile.");
		}
	}

	private static LeapPreset snapshot(StrayConfig config) {
		LeapPreset preset = new LeapPreset();
		preset.mode = config.leapMode;
		preset.swapBack = config.leapSwapBack;
		preset.autoP3 = config.autoLeapP3;
		preset.fastP3 = config.fastLeapP3;
		preset.autoOnlyGate = config.autoLeapOnlyGate;
		preset.autoDoorAfterBlood = config.autoLeapDoorAfterBlood;
		preset.fastDoorAfterBlood = config.fastLeapDoorAfterBlood;
		preset.autoMelody = config.autoLeapMelody;
		preset.fastMelody = config.fastLeapMelody;
		config.autoLeapTargets.forEach((k, v) -> preset.auto.put(k, v.copy()));
		config.fastLeapTargets.forEach((k, v) -> preset.fast.put(k, v.copy()));
		return preset;
	}

	private static void apply(StrayConfig config, LeapPreset preset) {
		config.leapMode = preset.mode;
		config.leapSwapBack = preset.swapBack;
		config.autoLeapP3 = preset.autoP3;
		config.fastLeapP3 = preset.fastP3;
		config.autoLeapOnlyGate = preset.autoOnlyGate;
		config.autoLeapDoorAfterBlood = preset.autoDoorAfterBlood;
		config.fastLeapDoorAfterBlood = preset.fastDoorAfterBlood;
		config.autoLeapMelody = preset.autoMelody;
		config.fastLeapMelody = preset.fastMelody;
		config.autoLeapTargets.clear();
		config.fastLeapTargets.clear();
		preset.auto.forEach((k, v) -> config.autoLeapTargets.put(k, v.copy()));
		preset.fast.forEach((k, v) -> config.fastLeapTargets.put(k, v.copy()));
	}

	// ------------------------------------------------------------------ presets

	public static void savePreset(String rawName) {
		StrayConfig config = StrayConfig.get();
		String key = presetKey(rawName);
		if (key != null) {
			config.leapPresets.put(key, snapshot(config));
			usePreset(key, "Saved");
		}
	}

	public static void loadPreset(String rawName) {
		StrayConfig config = StrayConfig.get();
		String key = presetKey(rawName);
		if (key == null) {
			return;
		}
		LeapPreset preset = config.leapPresets.get(key);
		if (preset == null) {
			LeapRunner.tell("§cLeap preset §f" + rawName.trim() + " §cdoesn't exist.");
			return;
		}
		apply(config, preset);
		usePreset(key, "Loaded");
	}

	private static void usePreset(String key, String done) {
		StrayConfig.get().leapPresetName = key;
		StrayConfig.get().save();
		LeapRunner.tell("§a" + done + " leap preset §f" + key + "§a.");
	}

	/** The key of the preset with that name in any case, else the name; null without a name. */
	private static String presetKey(String rawName) {
		String name = rawName == null ? "" : rawName.trim();
		if (name.isEmpty()) {
			LeapRunner.tell("§cEnter a preset name first.");
			return null;
		}
		for (String key : StrayConfig.get().leapPresets.keySet()) {
			if (key.equalsIgnoreCase(name)) {
				return key;
			}
		}
		return name;
	}
}

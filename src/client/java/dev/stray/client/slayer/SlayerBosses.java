package dev.stray.client.slayer;

import dev.stray.client.farming.PestCooldown;
import dev.stray.client.util.Text;
import dev.stray.client.config.SlayerSettings;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.ItemIds;
import dev.stray.client.location.SkyblockLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Per-boss logic: kill times and personal bests, boss phases for the slayer HUD, Inferno
 * hellion shields, daggers, fire pits and fire pillars, Tarantula invincibility, the gummy
 * warning, and wrong/missing-quest checks when hitting slayer mobs.
 */
public final class SlayerBosses {
	public enum Shield {
		AURIC("Auric", 0xFFFF55), ASHEN("Ashen", 0x555555), SPIRIT("Spirit", 0xFFFFFF), CRYSTAL("Crystal", 0x55FFFF);

		public final String label;
		public final int rgb;

		Shield(String label, int rgb) {
			this.label = label;
			this.rgb = rgb;
		}
	}

	private enum Dagger {
		TWILIGHT(new String[] {"Twilight Dagger", "Mawdredge Dagger", "Deathripper Dagger"}, Shield.SPIRIT, Shield.CRYSTAL),
		FIREDUST(new String[] {"Firedust Dagger", "Kindlebane Dagger", "Pyrochaos Dagger"}, Shield.ASHEN, Shield.AURIC);

		final String[] names;
		final Shield[] shields;
		Shield active;
		boolean known;

		Dagger(String[] names, Shield first, Shield second) {
			this.names = names;
			this.shields = new Shield[] {first, second};
			this.active = first;
		}

		Dagger other() {
			return this == TWILIGHT ? FIREDUST : TWILIGHT;
		}

		/** The shield the dagger does not have now. */
		Shield inactive() {
			return active == shields[0] ? shields[1] : shields[0];
		}
	}

	static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	/** One line of the boss phase readout. */
	public record Phase(String text, int rgb) {
	}

	private static final Pattern HITS = Pattern.compile("(\\d+) Hits?");
	private static final Pattern PILLAR = Pattern.compile("^(\\d+(?:\\.\\d+)?)s 8 hits");
	private static final Pattern ATTUNEMENT = Pattern.compile("^Strike using the .+ attunement on your dagger!");
	private static final String HELLION_REDUCED = "Your hit was reduced by Hellion Shield!";
	private static final String HATCHLINGS = "You need to kill the Broodfather's hatchlings before it can be damaged again!";

	private static long spawnMs;
	private static SlayerType spawnType;
	private static int spawnTier;
	private static long lastHealth = -1;
	private static long firePitsAt;
	private static boolean stuck;
	private static double stuckX;
	private static double stuckZ;
	private static long lastGummy;
	private static String pillar;
	private static long pillarSeen;
	private static String tabFooter = "";
	private static long gummyAte;
	private static int tick;

	private SlayerBosses() {
	}

	private static SlayerSettings settings() {
		return StrayConfig.get().slayer;
	}

	// ---------------------------------------------------------------- lifecycle

	/** A new boss fight began (first boss entity or "Slay the boss!"), not every entity swap. */
	public static void onFightStart() {
		spawnMs = SlayerApi.fightStartMs();
		spawnType = SlayerApi.type();
		spawnTier = SlayerApi.tier();
		lastHealth = -1;
	}

	public static void onBossSpawn() {
		stuck = false;
	}

	/** The quest went to "Boss slain": report the kill time. */
	public static void onSlain() {
		if (spawnMs == 0 || spawnType == null) {
			return;
		}
		long took = System.currentTimeMillis() - spawnMs;
		SlayerType type = spawnType;
		int tier = spawnTier;
		spawnMs = 0;
		SlayerSettings s = settings();
		if (!s.alerts || (!s.timeToKill && !s.timePb)) {
			return;
		}
		String name = type.displayName + " " + (tier > 0 ? SlayerData.ROMAN.get(tier - 1) : "0");
		String key = type.name() + " " + tier;
		Long pb = s.personalBests.get(key);
		boolean newPb = pb == null || took < pb;
		if (newPb) {
			s.personalBests.put(key, took);
		}
		String time = formatTime(took);
		if (s.timeToKill) {
			SlayerAlerts.chat(s.timeCompact ? name + " §etook §b" + time : "It took §b" + time + "§e to kill " + name);
		}
		if (s.timePb) {
			if (newPb) {
				SlayerAlerts.chat(pb == null
					? (s.timeCompact ? "§e§lNEW PB! §r§e" + name + " in §a" + time : "§e§lNEW PERSONAL BEST! §a" + time + " §efor " + name)
					: (s.timeCompact ? "§e§lNEW PB! §r§e" + name + " §c" + formatTime(pb) + " §e-> §a" + time
						: "§e§lNEW PERSONAL BEST! §a" + time + " §7(previous " + formatTime(pb) + ") §efor " + name));
			} else {
				SlayerAlerts.chat(name + (s.timeCompact ? " §ePB: §6" : " §epersonal best: §6") + formatTime(pb));
			}
		}
	}

	// ---------------------------------------------------------------- chat, titles, attacks

	/** Returns false to hide the line. */
	public static boolean onChat(String text) {
		SlayerSettings s = settings();
		if (text.startsWith("You ate a Re-heated Gummy Polar Bear")) {
			gummyAte = System.currentTimeMillis();
		}
		if (text.startsWith(HATCHLINGS) && SlayerApi.boss() != null) {
			stuck = true;
			stuckX = SlayerApi.boss().getX();
			stuckZ = SlayerApi.boss().getZ();
		}
		return !s.inferno || !s.hideDaggerChat || !ATTUNEMENT.matcher(text).find() && !text.startsWith(HELLION_REDUCED);
	}

	/** Titles from the server; returns false to hide them. */
	public static boolean onTitle(Component title) {
		SlayerSettings s = settings();
		if (!s.inferno || !s.daggers || title == null) {
			return true;
		}
		String text = Text.strip(title.getString()).trim();
		for (Shield shield : Shield.values()) {
			if (text.equals(shield.name())) {
				for (Dagger dagger : Dagger.values()) {
					if (dagger.shields[0] == shield || dagger.shields[1] == shield) {
						dagger.active = shield;
						dagger.known = true;
					}
				}
				return false;
			}
		}
		return true;
	}

	/** Right click with a dagger swaps its attunement (until the server confirms). */
	public static void onUse(ItemStack held) {
		Dagger dagger = dagger(held);
		if (dagger != null) {
			dagger.active = dagger.inactive();
		}
	}

	public static void onAttack(Entity target) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || !SkyblockLocation.inSkyblock) {
			return;
		}
		SlayerType area = SlayerApi.areaType();
		if (area != null && area.matches(target) && target.distanceTo(client.player) < 6
			&& !target.getName().getString().equals("Oubliette Guard")) {
			SlayerAlerts.onSlayerMobHit(area);
		}
		SlayerWorld.onAttack(target);
		gummy(client);
	}

	private static void gummy(Minecraft client) {
		SlayerSettings s = settings();
		SlayerType type = SlayerApi.type();
		if (!s.alerts || !s.gummyWarning || type == null
			|| SlayerData.weaponWisdom(type, ItemIds.skyblockId(client.player.getMainHandItem())) < 0) {
			return;
		}
		boolean needed = "Smoldering Tomb".equals(SkyblockLocation.poi) || "The Wasteland".equals(SkyblockLocation.poi);
		for (EquipmentSlot slot : ARMOR) {
			needed |= NeuIds.enchant(client.player.getItemBySlot(slot), "ultimate_habanero_tactics") > 0;
		}
		long now = System.currentTimeMillis();
		if (!needed || smoldering(client) || now - lastGummy < 10_000) {
			return;
		}
		lastGummy = now;
		SlayerAlerts.sound(SoundEvents.ANVIL_LAND, 1f, 0.5f);
		SlayerAlerts.title("No polar bear active!", 0xAA0000, 60);
		SlayerAlerts.chat("You do not have an active Re-Heated Gummy Polar Bear!");
	}

	/** Smoldering Polarization (Re-heated Gummy Polar Bear) is active: tab footer, tab list or eaten this hour. */
	private static boolean smoldering(Minecraft client) {
		return System.currentTimeMillis() - gummyAte < 3_600_000L
			|| tabFooter.contains("Smoldering Polarization")
			|| SlayerTags.has(PestCooldown.tabLines(client), "Smoldering Polarization");
	}

	public static void onTabFooter(Component footer) {
		tabFooter = footer == null ? "" : Text.strip(footer.getString());
	}

	// ---------------------------------------------------------------- tick

	public static void tick(Minecraft client) {
		tick++;
		SlayerSettings s = settings();
		LivingEntity boss = SlayerApi.boss();
		if (boss == null || Math.abs(boss.getX() - stuckX) > 0.3 || Math.abs(boss.getZ() - stuckZ) > 0.3) {
			stuck = false;
		}
		// Fire pits: Inferno III/IV dropping below a third of its health.
		long health = SlayerApi.bossHealth();
		long max = SlayerApi.bossMaxHealth();
		if (s.inferno && s.firePits && boss != null && SlayerApi.type() == SlayerType.INFERNO && SlayerApi.tier() >= 3 && max > 0) {
			double third = max * 0.33;
			if (lastHealth > third && health >= 0 && health < third) {
				firePitsAt = System.currentTimeMillis();
				SlayerAlerts.title("Fire pits!", 0xFF5555, 40);
			}
		}
		lastHealth = health;
		if (firePitsAt != 0 && System.currentTimeMillis() - firePitsAt < 2000 && tick % 10 == 0) {
			SlayerAlerts.sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f, 0.8f);
		}
		if (s.inferno && s.pillar && client.level != null && client.player != null && tick % 2 == 0) {
			scanPillar();
		}
	}

	private static void scanPillar() {
		for (SlayerTags.Tag tag : SlayerTags.all()) {
			for (String line : tag.lines()) {
				Matcher m = PILLAR.matcher(line);
				if (m.find()) {
					pillar = m.group(1);
					pillarSeen = System.currentTimeMillis();
					return;
				}
			}
		}
		if (System.currentTimeMillis() - pillarSeen > 500) {
			pillar = null;
		}
	}

	/** Seconds left on a fire pillar ("2.5"), or null. */
	public static String pillar() {
		return pillar;
	}

	// ---------------------------------------------------------------- readouts

	/** The hellion shield the own boss has now, or null. */
	public static Shield bossShield() {
		return shieldOf(SlayerApi.bossTags());
	}

	/** The hellion shield named in a mob's tags ("ASHEN ♨3"), or null. */
	public static Shield shieldOf(List<String> tags) {
		for (String tag : tags) {
			for (Shield shield : Shield.values()) {
				if (tag.contains(shield.name()) && tag.contains("♨")) {
					return shield;
				}
			}
		}
		return null;
	}

	private static String shieldNumber() {
		for (String tag : SlayerApi.bossTags()) {
			int at = tag.indexOf('♨');
			if (at >= 0 && at + 1 < tag.length()) {
				return tag.substring(at + 1).trim().split(" ")[0];
			}
		}
		return "";
	}

	/** Phase lines for the own boss (empty when there is nothing to say). */
	public static List<Phase> phases() {
		List<Phase> out = new ArrayList<>();
		LivingEntity boss = SlayerApi.boss();
		SlayerType type = SlayerApi.type();
		if (boss == null || type == null) {
			return out;
		}
		long health = SlayerApi.bossHealth();
		long max = SlayerApi.bossMaxHealth();
		int tier = SlayerApi.tier();
		switch (type) {
			case INFERNO -> {
				out.add(healthPhase(health, max, tier >= 3 ? 3 : 2));
				Shield shield = bossShield();
				if (shield != null) {
					out.add(new Phase(shield.name() + " " + shieldNumber(), shield.rgb));
				}
			}
			case VOID -> {
				out.add(healthPhase(health, max, tier >= 4 ? 6 : 3));
				for (String tag : SlayerApi.bossTags()) {
					Matcher m = HITS.matcher(tag);
					if (m.find()) {
						int maxHits = switch (tier) {
							case 1 -> 15;
							case 2 -> 30;
							case 3 -> 60;
							default -> 100;
						};
						int hits = Integer.parseInt(m.group(1));
						out.add(new Phase(hits + " hits", percentColor(hits, maxHits)));
						break;
					}
				}
				Entity vehicle = boss.getVehicle();
				if (vehicle != null) {
					out.add(new Phase(String.format(Locale.ROOT, "Laser %.1fs", Math.max(0, 8.2 - vehicle.tickCount / 20.0)), 0xFF55FF));
				}
			}
			case TARANTULA -> {
				if (tier >= 5) {
					boolean second = boss.getName().getString().contains("Conjoined") || SlayerTags.has(SlayerApi.bossTags(), "Conjoined");
					out.add(new Phase(second ? "Phase 2/2" : "Phase 1/2", 0xFFFF55));
				}
				if (stuck) {
					out.add(new Phase("Kill the hatchlings!", 0xFFFF55));
				}
			}
			case REVENANT -> {
				if (SlayerTags.has(SlayerApi.bossTags(), "Boom!")) {
					out.add(new Phase("BOOM!", 0xFFFFFF));
				}
			}
			case SVEN -> {
				if (SlayerTags.has(SlayerApi.bossTags(), "Calling the pups")) {
					out.add(new Phase("Pups!", 0xFFAA00));
				}
			}
			case VAMPIRE -> {
				if (max > 0 && health >= 0) {
					out.add(new Phase(String.format(Locale.ROOT, "%.0f%%", 100.0 * health / max), 0xFFFF55));
					double untilSteak = health - max * 0.2;
					if (untilSteak <= 0) {
						out.add(new Phase("Steak!", 0xFF5555));
					} else if (untilSteak < 300) {
						out.add(new Phase(String.format(Locale.ROOT, "%,.0f HP till steak", untilSteak), 0xFF5555));
					}
				}
				Entity vehicle = boss.getVehicle();
				if (vehicle != null && vehicle.tickCount > 40) {
					double left = (20 * 26 - vehicle.tickCount) / 20.0;
					out.add(new Phase(String.format(Locale.ROOT, "Mania circles %.1fs", left), 0x55FFFF));
				}
				if (SlayerTags.has(SlayerApi.bossTags(), "TWINCLAWS")) {
					out.add(new Phase("TWINCLAWS", 0xFFAA00));
				}
			}
		}
		return out;
	}

	private static Phase healthPhase(long health, long max, int steps) {
		if (health < 0 || max <= 0) {
			return new Phase("", 0xFFFFFF);
		}
		long step = Math.max(1, max / steps);
		int phase = (int) Math.min(steps, Math.max(1, steps - (health - 1) / step));
		int rgb = phase == steps ? 0x55FF55 : phase == 1 ? 0xFF5555 : 0xFFFF55;
		return new Phase("Phase " + phase + "/" + steps, rgb);
	}

	private static int percentColor(long have, long max) {
		double f = max <= 0 ? 0 : (double) have / max;
		if (f > 0.75) {
			return 0x55FF55;
		}
		if (f > 0.5) {
			return 0xFFFF55;
		}
		if (f > 0.25) {
			return 0xFFAA00;
		}
		return 0xFF5555;
	}

	/** Dagger helper lines (top, bottom) while holding a blaze dagger, or null. */
	public static String[] daggerLines() {
		SlayerSettings s = settings();
		Minecraft client = Minecraft.getInstance();
		if (!s.inferno || !s.daggers || client.player == null) {
			return null;
		}
		Dagger held = dagger(client.player.getMainHandItem());
		if (held == null) {
			return null;
		}
		readFromInventory(client);
		Shield nearest = s.markShield ? bossShield() : null;
		Dagger first = Dagger.values()[Math.max(0, Math.min(1, s.firstDagger))];
		Dagger second = first.other();
		String top = format(held, true, first, nearest) + "  " + format(held, true, second, nearest);
		String bottom = format(held, false, first, nearest) + "  " + format(held, false, second, nearest);
		return new String[] {top, bottom};
	}

	private static String format(Dagger holding, boolean active, Dagger column, Shield nearest) {
		Shield shield = active ? column.active : column.inactive();
		String color = switch (shield) {
			case AURIC -> "§e";
			case ASHEN -> "§8";
			case SPIRIT -> "§f";
			case CRYSTAL -> "§b";
		};
		if (holding == column && active) {
			if (nearest == null) {
				return "§7[" + color + shield.label + "§7]";
			}
			return shield == nearest ? "§a[" + color + shield.label.toUpperCase(Locale.ROOT) + "§a]" : "§c[§m" + color + shield.label + "§c]";
		}
		return shield == nearest ? "§6[" + color + shield.label + "§6]" : color + shield.label;
	}

	private static Dagger dagger(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return null;
		}
		String name = stack.getHoverName().getString();
		for (Dagger dagger : Dagger.values()) {
			for (String n : dagger.names) {
				if (name.contains(n)) {
					return dagger;
				}
			}
		}
		return null;
	}

	private static void readFromInventory(Minecraft client) {
		for (Dagger dagger : Dagger.values()) {
			if (dagger.known) {
				continue;
			}
			for (ItemStack stack : client.player.getInventory().getNonEquipmentItems()) {
				var lore = dagger(stack) == dagger ? stack.get(DataComponents.LORE) : null;
				if (lore == null) {
					continue;
				}
				for (Component line : lore.lines()) {
					String text = line.getString();
					for (Shield shield : dagger.shields) {
						if (text.contains("Attuned: ") && text.contains(shield.label)) {
							dagger.active = shield;
							dagger.known = true;
						}
					}
				}
			}
		}
	}

	// ---------------------------------------------------------------- helpers

	public static String formatTime(long ms) {
		long minutes = ms / 60_000;
		return (minutes > 0 ? minutes + "m " : "") + String.format(Locale.ROOT, "%d.%03ds", ms / 1000 % 60, ms % 1000);
	}

	public static boolean stuck() {
		return stuck;
	}
}

package dev.stray.client.slayer;

import dev.stray.client.config.SlayerSettings;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sven Packmaster V. Its second form, the Packmaster Soul, turns invisible and hides in one of
 * its four wolves; only hits on that wolf count. This finds the wolf, and reads the boss's
 * Bloodfrenzy stacks. How to tell the wolves apart is from SkyHanni's WolfSlayerFeatures
 * (https://github.com/hannibal002/SkyHanni, LGPL-2.1): the boss's name tag floats over the
 * possessed wolf, soul particles fly to it, and it alone moves and uses its ability.
 */
public final class SlayerWolf {
	private static final String BOSS = "Packmaster Soul";
	private static final Pattern MINION = Pattern.compile("(Warrior|Ranger|Howling|Explosive) Wolf");
	/** The boss's timer tag; a number right before the time is the Bloodfrenzy count. */
	private static final Pattern TIMER = Pattern.compile(".*?(?:(\\d+) )?\\d+:\\d+");
	private static final Pattern SPAWNED_BY = Pattern.compile("Spawned by: (\\w+)");
	/** Ticks after the boss vanished before wolves are judged by what they do. */
	private static final int SETTLE = 7;
	/** Score from which a wolf may be picked, and from which it is shown. */
	private static final double PICK = 3;
	private static final double SURE = 8;

	private static final class Minion {
		final LivingEntity entity;
		final String kind;
		Vec3 last;
		/** How likely it is the possessed one; fades every tick. */
		double score;
		boolean acted;
		boolean ruledOut;

		Minion(LivingEntity entity, String kind) {
			this.entity = entity;
			this.kind = kind;
		}

		/** Knocked out wolves stay at 1 health. */
		boolean candidate() {
			return !ruledOut && entity.getHealth() > 1f;
		}

		void acted() {
			if (!ruledOut && !acted) {
				acted = true;
				score += 10;
			}
		}
	}

	private static LivingEntity boss;
	private static Entity nameTag;
	private static final Map<Integer, Minion> MINIONS = new HashMap<>();
	private static Minion possessed;
	private static LivingEntity target;
	private static int hiddenTicks;
	/** The wolf the still visible boss is flying into, and when its trail was seen. */
	private static Minion trail;
	private static long trailMs;
	private static final List<Long> SPITS = new ArrayList<>();
	private static boolean teleported;
	private static int frenzy = -1;
	private static boolean alerted;

	private SlayerWolf() {
	}

	private static SlayerSettings settings() {
		return StrayConfig.get().slayer;
	}

	/** Your Packmaster Soul (also while it is invisible), or null. */
	public static LivingEntity boss() {
		return boss;
	}

	/** What to hit: the boss, or the wolf it is in; null while that is not known. */
	public static LivingEntity target() {
		return target;
	}

	/** One of your boss's wolves, which carry a "Spawned by" tag like the boss itself. */
	public static boolean minion(Entity entity) {
		return entity != null && MINIONS.containsKey(entity.getId());
	}

	/** Bloodfrenzy stacks on your boss, or -1 when there is no boss (or timer tag) to read. */
	public static int frenzy() {
		return boss == null ? -1 : frenzy;
	}

	public static void reset() {
		MINIONS.clear();
		endFight();
	}

	private static void endFight() {
		boss = null;
		nameTag = null;
		target = null;
		hiddenTicks = 0;
		trail = null;
		frenzy = -1;
		alerted = false;
		endPossession();
	}

	private static void endPossession() {
		possessed = null;
		SPITS.clear();
		teleported = false;
		for (Minion wolf : MINIONS.values()) {
			wolf.score = 0;
			wolf.acted = false;
			wolf.ruledOut = false;
		}
	}

	// ---------------------------------------------------------------- tick

	/** Every client tick, right after the name tags were read. */
	static void tick(Minecraft client, String me) {
		MINIONS.values().removeIf(wolf -> gone(client, wolf.entity));
		if (boss != null && gone(client, boss)) {
			endFight();
		}
		find(client, me);
		if (boss == null) {
			return;
		}
		readTimer();
		alert();
		hiddenTicks = boss.isInvisible() ? hiddenTicks + 1 : 0;
		for (Minion wolf : MINIONS.values()) {
			Vec3 at = wolf.entity.position();
			if (hiddenTicks > SETTLE && wolf.last != null && wolf.entity.hurtTime == 0 && flat(at, wolf.last) > 0.4) {
				wolf.acted();
			}
			wolf.last = at;
		}
		target = pickTarget();
	}

	private static boolean gone(Minecraft client, LivingEntity entity) {
		return entity.isRemoved() || entity.isDeadOrDying() || entity.level() != client.level;
	}

	/**
	 * Learns the boss and its wolves from their tags once, then remembers them: during a
	 * possession the boss's tags float over a wolf and would be taken for that wolf's.
	 */
	private static void find(Minecraft client, String me) {
		for (SlayerTags.Tag tag : SlayerTags.all()) {
			LivingEntity mob = tag.owner();
			if (mob == null || mob == boss || minion(mob) || gone(client, mob)) {
				continue;
			}
			String kind = null;
			boolean soul = false;
			boolean mine = false;
			for (String line : SlayerTags.of(mob)) {
				Matcher wolf = MINION.matcher(line);
				if (wolf.find()) {
					kind = wolf.group(1);
				}
				soul |= line.contains(BOSS);
				Matcher spawned = SPAWNED_BY.matcher(line);
				mine |= spawned.find() && spawned.group(1).equalsIgnoreCase(me);
			}
			if (!mine) {
				continue;
			}
			if (kind != null) {
				MINIONS.put(mob.getId(), new Minion(mob, kind));
			} else if (soul && boss == null) {
				endFight();
				boss = mob;
			}
		}
		if (boss != null && (nameTag == null || nameTag.isRemoved())) {
			nameTag = null;
			for (SlayerTags.Tag tag : SlayerTags.all()) {
				int after = tag.entity().getId() - boss.getId();
				if (tag.has(BOSS) && (tag.owner() == boss || after > 0 && after <= 4)) {
					nameTag = tag.entity();
					break;
				}
			}
		}
	}

	/** The tags floating with the boss's name tag, wherever that is now. */
	static List<String> nameLines() {
		List<String> out = new ArrayList<>();
		if (nameTag != null) {
			for (SlayerTags.Tag tag : SlayerTags.all()) {
				if (tag.entity() == nameTag) {
					out.addAll(0, tag.lines());
				} else if (tag.entity().distanceToSqr(nameTag) <= 1 && !MINION.matcher(tag.first()).find()) {
					out.addAll(tag.lines());
				}
			}
		}
		return out;
	}

	private static void readTimer() {
		for (String line : nameLines()) {
			int count = stacks(line);
			if (count >= 0) {
				frenzy = count;
				return;
			}
		}
	}

	/** "Vulnerable (2s) 1 03:18" is 1, "03:58" is 0, anything but a timer is -1. */
	static int stacks(String line) {
		Matcher timer = TIMER.matcher(line);
		return !timer.matches() ? -1 : timer.group(1) == null ? 0 : Integer.parseInt(timer.group(1));
	}

	private static void alert() {
		SlayerSettings s = settings();
		if (!s.wolf || !s.frenzyAlert || frenzy < s.frenzyAlertStacks) {
			alerted = false;
			return;
		}
		if (alerted) {
			return;
		}
		alerted = true;
		SlayerAlerts.title("RIGHT CLICK! " + frenzy + " Bloodfrenzy", 0xFF5555, 40);
		SlayerAlerts.chat("Your boss has §c" + frenzy + " §eBloodfrenzy stacks, right click to remove them!");
		SlayerAlerts.sound(SoundEvents.NOTE_BLOCK_PLING.value(), 1.6f, 0.8f);
	}

	// ---------------------------------------------------------------- which wolf

	private static LivingEntity pickTarget() {
		if (!boss.isInvisible()) {
			endPossession();
			return boss;
		}
		for (Minion wolf : MINIONS.values()) {
			wolf.score *= 0.9;
		}
		if (trail != null) {
			if (System.currentTimeMillis() - trailMs < 1000) {
				trail.acted();
			}
			trail = null;
		}
		if (nameTag != null) {
			Vec3 tag = nameTag.position();
			nearest(1.5, wolf -> flat(wolf.entity.position(), tag), 1.5);
		}
		Minion best = null;
		for (Minion wolf : MINIONS.values()) {
			if (wolf.candidate() && wolf.score > PICK && (best == null || wolf.score > best.score)) {
				best = wolf;
			}
		}
		boolean keep = possessed != null && possessed.candidate() && MINIONS.containsValue(possessed);
		// Keep the current wolf unless another one is clearly more likely.
		if (!keep || best != null && best.score >= possessed.score + 2) {
			possessed = best;
		}
		return possessed != null && (possessed.acted || possessed.score >= SURE) ? possessed.entity : null;
	}

	/** Adds {@code points} to the closest wolf that can be the one, when it is within {@code radius}. */
	private static void nearest(double radius, ToDoubleFunction<Minion> distance, double points) {
		Minion best = null;
		double bestDistance = radius;
		for (Minion wolf : MINIONS.values()) {
			double d = distance.applyAsDouble(wolf);
			if (wolf.candidate() && d <= bestDistance) {
				bestDistance = d;
				best = wolf;
			}
		}
		if (best != null) {
			best.score += points;
		}
	}

	private static double flat(Vec3 a, Vec3 b) {
		return Math.hypot(a.x - b.x, a.z - b.z);
	}

	/** A particle packet: souls fly from the boss into its wolf, and circle the possessed one. */
	public static void onParticle(ParticleType<?> type, double x, double y, double z, int count) {
		if (boss == null || type != ParticleTypes.SOUL || count != 2) {
			return;
		}
		Vec3 at = new Vec3(x, y - 0.5, z);
		if (boss.isInvisible()) {
			nearest(2, wolf -> wolf.entity.position().distanceTo(at), 4);
			return;
		}
		for (Minion wolf : MINIONS.values()) {
			if (wolf.entity.getHealth() > 1f && wolf.entity.position().distanceTo(at) <= 1) {
				trail = wolf;
				trailMs = System.currentTimeMillis();
				return;
			}
		}
	}

	/** A sound packet: each kind of wolf has an ability only the possessed one uses. */
	public static void onSound(SoundEvent sound, double x, double y, double z) {
		if (boss == null || hiddenTicks <= SETTLE) {
			return;
		}
		if (sound == SoundEvents.EVOKER_FANGS_ATTACK) {
			acted("Howling");
		} else if (sound == SoundEvents.LLAMA_SPIT) {
			long now = System.currentTimeMillis();
			SPITS.removeIf(ms -> now - ms > 2000);
			SPITS.add(now);
			if (SPITS.size() >= 3) {
				acted("Ranger");
			}
		} else if (sound == SoundEvents.ENDERMAN_TELEPORT) {
			teleported |= acted("Explosive");
		} else if (sound == SoundEvents.GENERIC_EXPLODE.value() && !teleported) {
			// Blowing up without teleporting first is what a normal one does.
			for (Minion wolf : MINIONS.values()) {
				if (wolf.kind.equals("Explosive") && wolf.entity.distanceToSqr(x, y, z) < 16) {
					wolf.ruledOut = true;
					wolf.score = 0;
				}
			}
		}
	}

	private static boolean acted(String kind) {
		for (Minion wolf : MINIONS.values()) {
			if (wolf.kind.equals(kind)) {
				wolf.acted();
				return true;
			}
		}
		return false;
	}

	/** The two sounds of the Wolf Repellent, told apart from others by their exact pitch. */
	public static boolean mutes(SoundEvent sound, float pitch) {
		SlayerSettings s = settings();
		return s.wolf && s.muteRepellent && SkyblockLocation.inSkyblock
			&& (sound == SoundEvents.TRIDENT_RIPTIDE_1.value() && pitch == 1.7936507f
				|| sound == SoundEvents.GENERIC_EXTINGUISH_FIRE && pitch == 1.5873016f);
	}
}

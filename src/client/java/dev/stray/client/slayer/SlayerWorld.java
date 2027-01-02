package dev.stray.client.slayer;

import dev.stray.Edition;
import dev.stray.client.render.MobGlowRenderer;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.util.Text;
import dev.stray.client.config.SlayerSettings;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.farming.PestEsp;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.profile.ProfileViewer;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.render.NametagRenderer;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

/**
 * Slayer things drawn in the world: glow on mini-bosses, egg sacs, beacons, Nukekubi skulls,
 * Bloodfiend bosses, ichors and springs, the own boss (hellion shield / invincible colours),
 * lines from the crosshair to them, and labels for beacons, skulls, ichors and valuable drops.
 */
public final class SlayerWorld {
	private record Line(Entity entity, Vec3 fixed, int rgb, double up) {
	}

	private record Label(Vec3 at, String text, int rgb, boolean through) {
	}

	/** A see-through box around a mob with an optional text above it, following the mob. */
	private record Fill(Entity entity, int rgb, String text) {
	}

	private static volatile List<Fill> fills = List.of();
	private static volatile List<Fill> texts = List.of();
	/** Hypixel name tags replaced by Stray's own text (shielded Inferno bosses and demons). */
	private static volatile IntOpenHashSet hidden = new IntOpenHashSet();
	/** Highest health seen per mob, for tags that only show current health. */
	private static final Int2LongOpenHashMap MAX_SEEN = new Int2LongOpenHashMap();

	public static boolean hiddenTag(Entity entity) {
		IntOpenHashSet set = hidden;
		return !set.isEmpty() && set.contains(entity.getId());
	}

	/** "20.3M❤" from a mob's tags, coloured from green (full) to dark red (almost dead). */
	private static String health(Entity mob, List<String> tags) {
		for (String line : tags) {
			Matcher m = SlayerApi.HEALTH.matcher(line);
			String cur = null;
			String max = null;
			while (m.find()) {
				cur = m.group(1);
				max = m.group(2);
			}
			if (cur == null) {
				continue;
			}
			long now = SlayerApi.parseShort(cur);
			long full = max != null ? SlayerApi.parseShort(max) : 0;
			if (mob == SlayerApi.boss() && SlayerApi.bossMaxHealth() > full) {
				full = SlayerApi.bossMaxHealth();
			}
			long seen = Math.max(MAX_SEEN.get(mob.getId()), now);
			MAX_SEEN.put(mob.getId(), seen);
			full = Math.max(full, seen);
			double f = full <= 0 ? 1 : (double) now / full;
			String color = f > 0.75 ? "§a" : f > 0.5 ? "§e" : f > 0.3 ? "§6" : f > 0.12 ? "§c" : "§4";
			// Twilight Arrow Poison shows as a purple ᛤ in the boss's tags.
			return color + cur + "❤" + (SlayerTags.has(tags, "ᛤ") ? " §5ᛤ" : "");
		}
		return null;
	}

	private static final Pattern ZERO_HP = Pattern.compile("(?:^|\\s)0(?:/[\\d.,]+[kKmMbB]?)?\\s*❤");
	private static final Pattern SHIELD_HITS = Pattern.compile("♨\\s*(\\d+)");

	private static final String NUKEKUBI = "eb07594e2df273921a77c101d0bfdfa1115abed5b9b2029eb496ceba9bdbb4b3";
	private static final String ICHOR = "c0340923a6de4825a176813d133503eff186db0896e32b6704928c2a2bf68422";
	private static final String SPRING = "77f7a7bc8ac86f23ca7bf98afeb76960227e1832fe209a3026f6ceb8bde74f54";
	private static final Pattern EGG_TIMER = Pattern.compile("^\\d+s \\d+/\\d+$");

	private static volatile Int2IntOpenHashMap glow = new Int2IntOpenHashMap();
	private static volatile List<Line> lines = List.of();
	private static volatile List<Label> labels = List.of();
	private static final IntOpenHashSet TAGGED = new IntOpenHashSet();
	private static final Map<BlockPos, Long> SITTING = new HashMap<>();
	private static final Map<Integer, Vec3> FLYING = new HashMap<>();
	private static final IntOpenHashSet WARNED = new IntOpenHashSet();
	private static long steakTitle;
	private static long clawTitle;
	private static int tick;

	private SlayerWorld() {
	}

	public static void init() {
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> emit());
	}

	private static SlayerSettings settings() {
		return StrayConfig.get().slayer;
	}

	/** Whether any slayer glow can be on (so the glow pipeline runs). */
	public static boolean glowActive() {
		return !glow.isEmpty();
	}

	public static String debug() {
		Int2IntOpenHashMap map = glow;
		Minecraft client = Minecraft.getInstance();
		StringBuilder out = new StringBuilder("glow=" + map.size() + " (render on=" + MobGlowRenderer.glowEnabled() + ")");
		int n = 0;
		for (var e : map.int2IntEntrySet()) {
			Entity entity = client.level == null ? null : client.level.getEntity(e.getIntKey());
			out.append(n == 0 ? ": " : ", ").append(entity == null ? "gone" : entity.getType().toShortString())
				.append(String.format(Locale.ROOT, " #%06X", e.getIntValue() & 0xFFFFFF));
			if (++n >= 6) {
				break;
			}
		}
		out.append(" lines=").append(lines.size());
		return out.toString();
	}

	/**
	 * Outline alpha that tells the glow shader to also fill the mob's shape: 231..234 out of
	 * 255, between normal ESP glow (at most 230) and vanilla glowing (235+), for 20/35/50/65% fill.
	 */
	public static int fillAlpha(float opacity) {
		return 231 + fillLevel(opacity);
	}

	public static int fillLevel(float opacity) {
		return Math.max(0, Math.min(3, Math.round((opacity - 0.2f) / 0.15f)));
	}

	/** ARGB outline for an entity, 0 for none. */
	public static int glow(Entity entity) {
		Int2IntOpenHashMap map = glow;
		if (map.isEmpty() || entity == null) {
			return 0;
		}
		int rgb = map.getOrDefault(entity.getId(), 0);
		return rgb == 0 || dying(entity) ? 0 : rgb;
	}

	/** Dead or playing the death animation (or its tag already reads 0 health). */
	static boolean dying(Entity entity) {
		if (entity.isRemoved() || entity instanceof LivingEntity living && (living.isDeadOrDying() || living.deathTime > 0)) {
			return true;
		}
		for (String line : SlayerTags.of(entity)) {
			if (ZERO_HP.matcher(line).find()) {
				return true;
			}
		}
		return false;
	}

	public static void onAttack(Entity target) {
		if (target instanceof RemotePlayer && target.getName().getString().trim().equals("Bloodfiend")) {
			String owner = owner(target);
			if (owner != null && !owner.equalsIgnoreCase(SlayerApi.playerName()) && !coop(owner)) {
				TAGGED.add(target.getId());
			}
		}
	}

	public static void reset() {
		glow = new Int2IntOpenHashMap();
		lines = List.of();
		labels = List.of();
		fills = List.of();
		texts = List.of();
		hidden = new IntOpenHashSet();
		MAX_SEEN.clear();
		TAGGED.clear();
		SITTING.clear();
		FLYING.clear();
		WARNED.clear();
	}

	// ---------------------------------------------------------------- scan

	public static void tick(Minecraft client) {
		if (client.player == null || client.level == null || !SkyblockLocation.inSkyblock) {
			if (!glow.isEmpty() || !lines.isEmpty() || !labels.isEmpty()) {
				reset();
			}
			return;
		}
		if (++tick % 4 != 0) {
			return;
		}
		SlayerSettings s = settings();
		Int2IntOpenHashMap nextGlow = new Int2IntOpenHashMap();
		List<Line> nextLines = new ArrayList<>();
		List<Label> nextLabels = new ArrayList<>();
		List<Entity> nearby = client.level.getEntities(client.player, client.player.getBoundingBox().inflate(32), e -> true);

		LivingEntity boss = SlayerApi.boss();
		SlayerType type = SlayerApi.type();
		if (boss != null && type != null) {
			int rgb = 0;
			if (s.esp && s.invincible && type == SlayerType.TARANTULA && SlayerBosses.stuck()) {
				rgb = s.invincibleRgb;
			} else if (s.inferno && s.shieldColors && type == SlayerType.INFERNO) {
				SlayerBosses.Shield shield = SlayerBosses.bossShield();
				rgb = shield == null ? 0 : shield.rgb;
			}
			// The wolf helper marks the Packmaster Soul or the wolf it is in (below).
			if (rgb == 0 && s.esp && s.bossGlow && !(s.wolf && s.wolfHighlight && boss == SlayerWolf.boss())) {
				rgb = s.bossRgb;
			}
			if (rgb != 0) {
				nextGlow.put(boss.getId(), rgb);
			}
			if (s.esp && s.bossLine && (type == SlayerType.VOID || type == SlayerType.TARANTULA) && boss.distanceTo(client.player) < 30) {
				nextLines.add(new Line(boss, null, s.bossLineRgb, 1.0));
			}
		}

		// Hellion shields: colour every Inferno boss / demon by the shield on its tags, with a
		// see-through fill and the shield, hits left on it and the boss phase above it.
		List<Fill> nextFills = new ArrayList<>();
		IntOpenHashSet nextHidden = new IntOpenHashSet();
		LivingEntity wolf = s.wolf ? SlayerWolf.target() : null;
		if (wolf != null) {
			boolean seen = wolf.distanceTo(client.player) < 30 && visible(client, wolf.getEyePosition());
			if (s.wolfHighlight) {
				nextGlow.put(wolf.getId(), s.wolfRgb);
				if (seen && wolf != SlayerWolf.boss()) {
					nextFills.add(new Fill(wolf, 0xFF55FF, "§lPOSSESSED"));
				}
			}
			if (s.wolfLine && seen) {
				nextLines.add(new Line(wolf, null, s.wolfLineRgb, 0.5));
			}
		}
		if (s.inferno && (s.shieldColors || s.shieldText)) {
			Set<Integer> seen = new HashSet<>();
			for (SlayerTags.Tag tag : SlayerTags.all()) {
				LivingEntity mob = tag.owner();
				if (mob == null || !seen.add(mob.getId())) {
					continue;
				}
				List<String> mobTags = SlayerTags.of(mob);
				SlayerBosses.Shield shield = SlayerBosses.shieldOf(mobTags);
				if (shield == null) {
					continue;
				}
				if (s.shieldColors) {
					nextGlow.putIfAbsent(mob.getId(), shield.rgb);
				}
				if (s.shieldText) {
					String text = shield.name();
					// Hits only on the Demonlord itself, not on its demons (Quazii, Typhoeus).
					for (String line : SlayerType.INFERNO.matches(mob) ? mobTags : List.<String>of()) {
						Matcher m = SHIELD_HITS.matcher(line);
						if (line.contains(shield.name()) && m.find()) {
							int hits = Integer.parseInt(m.group(1));
							text += "  " + hits + (hits == 1 ? " hit" : " hits");
							break;
						}
					}
					// Health above the shield, in place of Hypixel's name tags (hidden below).
					String hp = health(mob, mobTags);
					nextFills.add(new Fill(mob, shield.rgb, hp == null ? text : hp + "\n" + text));
					for (SlayerTags.Tag t : SlayerTags.all()) {
						if (t.owner() == mob || t.owner() == null
							&& mob.getBoundingBox().inflate(1.5, 3.5, 1.5).contains(t.entity().position())) {
							nextHidden.add(t.entity().getId());
						}
					}
				}
			}
		}

		List<ArmorStand> stands = new ArrayList<>();
		for (Entity entity : nearby) {
			if (entity instanceof ArmorStand stand) {
				stands.add(stand);
			}
		}

		// Mini-bosses (and their cocoons): any mob whose name tags name a slayer mini-boss.
		if (s.esp && (s.miniHighlight || s.miniLine)) {
			Set<Entity> mobs = new LinkedHashSet<>();
			for (SlayerTags.Tag tag : SlayerTags.all()) {
				if (tag.owner() != null) {
					mobs.add(tag.owner());
				}
			}
			for (Entity entity : nearby) {
				if (entity instanceof LivingEntity && !SlayerTags.isTag(entity)) {
					mobs.add(entity);
				}
			}
			for (Entity mob : mobs) {
				if (!miniBoss(SlayerTags.of(mob))) {
					continue;
				}
				if (s.miniHighlight) {
					nextGlow.put(mob.getId(), s.miniRgb);
				}
				if (s.miniLine && mob.distanceTo(client.player) < 10) {
					nextLines.add(new Line(mob, null, s.miniRgb, 1.0));
				}
			}
		}

		// Tarantula egg sacs during the boss fight.
		if (s.esp && s.eggSacs && type == SlayerType.TARANTULA && SlayerApi.inBossFight()) {
			List<Entity> shoot = new ArrayList<>();
			List<Entity> timers = new ArrayList<>();
			for (SlayerTags.Tag tag : SlayerTags.all()) {
				for (String line : tag.lines()) {
					if (line.equalsIgnoreCase("SHOOT ME!")) {
						shoot.add(tag.entity());
					} else if (EGG_TIMER.matcher(line).matches()) {
						timers.add(tag.entity());
					}
				}
			}
			for (Entity timer : timers) {
				if (shoot.stream().noneMatch(sh -> sh.distanceTo(timer) < 2.5)) {
					continue;
				}
				nextGlow.put(timer.getId(), s.eggSacRgb);
				for (ArmorStand part : stands) {
					if (!part.hasCustomName() && part.distanceTo(timer) < 1.2) {
						nextGlow.put(part.getId(), s.eggSacRgb);
					}
				}
			}
		}

		// Voidgloom: beacons (carried, flying, placed) and Nukekubi skulls.
		if (s.voidgloom && "The End".equalsIgnoreCase(SkyblockLocation.area)) {
			boolean beaconAny = s.beaconHighlight || s.beaconWarning || s.beaconLine;
			Set<Integer> seenFlying = new HashSet<>();
			for (Entity entity : nearby) {
				if (s.beaconHighlight && entity instanceof Enderman man) {
					BlockState carried = man.getCarriedBlock();
					if (carried != null && carried.is(Blocks.BEACON) && man.distanceTo(client.player) < 15) {
						nextGlow.put(man.getId(), s.beaconRgb);
					}
				}
				if (!(entity instanceof ArmorStand stand)) {
					continue;
				}
				ItemStack helmet = stand.getItemBySlot(EquipmentSlot.HEAD);
				if (beaconAny && !helmet.isEmpty() && helmet.getHoverName().getString().equals("Beacon") && stand.distanceTo(client.player) < 15) {
					seenFlying.add(stand.getId());
					FLYING.put(stand.getId(), stand.position());
					if (s.beaconHighlight) {
						nextGlow.put(stand.getId(), s.beaconRgb);
						nextLabels.add(new Label(stand.position().add(0, 2.2, 0), "Beacon", 0xAA0000, true));
					}
					if (s.beaconLine) {
						nextLines.add(new Line(stand, null, s.beaconRgb, 1.5));
					}
					if (s.beaconWarning && WARNED.add(stand.getId())) {
						SlayerAlerts.title("Beacon", 0xAA0000, 40);
					}
					continue;
				}
				if (s.skulls && nukekubi(stand) && !SlayerSeraph.hidden(stand)) {
					nextGlow.put(stand.getId(), 0xFFAA00);
					nextLabels.add(new Label(stand.position().add(0, 2.0, 0), "Nukekubi Skull", 0xFFAA00, false));
					if (s.skullLine && stand.distanceTo(client.player) < 20 && visible(client, stand.position().add(0, 1.5, 0))) {
						nextLines.add(new Line(stand, null, 0xFFAA00, 1.5));
					}
				}
			}
			// A flying beacon that vanished landed: find the placed block.
			FLYING.entrySet().removeIf(entry -> {
				if (seenFlying.contains(entry.getKey())) {
					return false;
				}
				BlockPos center = BlockPos.containing(entry.getValue());
				for (BlockPos pos : BlockPos.betweenClosed(center.offset(-3, -3, -3), center.offset(3, 3, 3))) {
					if (client.level.getBlockState(pos).is(Blocks.BEACON)) {
						SITTING.put(pos.immutable(), System.currentTimeMillis());
						break;
					}
				}
				return true;
			});
			long now = System.currentTimeMillis();
			SITTING.entrySet().removeIf(entry -> now - entry.getValue() > 7000 || !client.level.getBlockState(entry.getKey()).is(Blocks.BEACON));
			for (Map.Entry<BlockPos, Long> entry : SITTING.entrySet()) {
				Vec3 center = Vec3.atCenterOf(entry.getKey());
				if (center.distanceTo(client.player.position()) > 20) {
					continue;
				}
				if (s.beaconLine) {
					nextLines.add(new Line(null, center.add(0, 0.5, 0), s.beaconRgb, 0));
				}
				if (s.beaconHighlight) {
					double left = Math.max(0, 5.0 - (now - entry.getValue()) / 1000.0);
					nextLabels.add(new Label(center.add(0, 1.0, 0), String.format(Locale.ROOT, "Beacon %.1fs", left), 0xAA0000, true));
				}
			}
		} else {
			SITTING.clear();
			FLYING.clear();
		}

		// Riftstalker Bloodfiend: bosses, ichors, springs.
		if (s.bloodfiend && (type == SlayerType.VAMPIRE || SlayerApi.areaType() == SlayerType.VAMPIRE)) {
			String me = SlayerApi.playerName();
			long now = System.currentTimeMillis();
			for (Entity entity : nearby) {
				if (!(entity instanceof RemotePlayer bf) || !bf.getName().getString().trim().equals("Bloodfiend") || bf.distanceTo(client.player) > 15) {
					continue;
				}
				String owner = owner(bf);
				if (owner == null) {
					continue;
				}
				boolean own = owner.equalsIgnoreCase(me);
				boolean coop = !own && coop(owner);
				boolean other = !own && !coop && TAGGED.contains(bf.getId());
				if (!(own && s.ownBoss || coop && s.coopBoss || other && s.othersBoss)) {
					continue;
				}
				float max = bf.getMaxHealth();
				boolean steak = max > 0 && bf.getHealth() <= max * 0.2f;
				if (own) {
					long h = SlayerApi.bossHealth();
					long m = SlayerApi.bossMaxHealth();
					if (h >= 0 && m > 0) {
						steak = h <= m * 0.2;
					}
				}
				int rgb = steak && s.steakColor ? s.steakRgb : own ? s.ownRgb : coop ? s.coopRgb : s.othersRgb;
				nextGlow.put(bf.getId(), rgb);
				if (s.bloodLine && visible(client, bf.getEyePosition())) {
					nextLines.add(new Line(bf, null, s.bloodLineRgb, 1.4));
				}
				if (steak && s.ownSteakAlert && (own || coop) && now - steakTitle > 300) {
					steakTitle = now;
					SlayerAlerts.title("STEAK!", 0xFF5555, 6);
				}
				if (s.ownTwinclaws && (own || coop) && now - clawTitle > 5000 && twinclaws(bf)) {
					clawTitle = now + Math.max(0, s.twinclawsDelay);
					int ticks = Math.max(5, (1750 - Math.max(0, s.twinclawsDelay)) / 50);
					SlayerAlerts.title("TWINCLAWS", 0xFFAA00, ticks);
				}
			}
			for (ArmorStand stand : stands) {
				if (stand.distanceTo(client.player) > 15) {
					continue;
				}
				String tex = texture(stand.getItemBySlot(EquipmentSlot.HEAD));
				boolean ichor = s.ichor && tex.equals(ICHOR);
				boolean spring = s.spring && tex.equals(SPRING);
				if (!ichor && !spring) {
					continue;
				}
				int rgb = ichor ? s.ichorRgb : s.springRgb;
				nextGlow.put(stand.getId(), rgb);
				nextLabels.add(new Label(stand.position().add(0, 2.5, 0), ichor ? "Ichor" : "Spring", 0xAA0000, false));
				if ((ichor && s.ichorLines || spring && s.springLines) && boss != null && visible(client, stand.position().add(0, 1.5, 0))) {
					nextLines.add(new Line(stand, boss.getEyePosition(), rgb, 1.5));
				}
			}
		} else {
			TAGGED.clear();
		}

		// Valuable drops on the ground.
		if (s.esp && s.itemsOnGround && SlayerApi.hasQuest() && SlayerApi.plausibleArea()) {
			for (Entity entity : nearby) {
				if (!(entity instanceof ItemEntity item) || item.distanceTo(client.player) > 15) {
					continue;
				}
				ItemStack stack = item.getItem();
				String id = stack.getItem() instanceof SpawnEggItem ? null : NeuIds.of(stack);
				if (id == null) {
					continue;
				}
				double price = ProfileViewer.price(id) * stack.getCount();
				if (price < s.itemsMinPrice) {
					continue;
				}
				String name = (stack.getCount() > 1 ? stack.getCount() + "x " : "") + Text.strip(stack.getHoverName().getString())
					+ " §6" + shortCoins(price);
				nextLabels.add(new Label(item.position().add(0, 0.8, 0), name, 0xFFFFFF, false));
			}
		}

		// Style: outline (glow), box, or both; the outline can also fill the mob's shape.
		int style = Math.max(0, Math.min(2, s.espStyle));
		Int2IntOpenHashMap outGlow = new Int2IntOpenHashMap();
		List<Fill> boxes = new ArrayList<>();
		int outlineAlpha = s.outlineFill ? fillAlpha(s.fillOpacity) : 0xD9;
		for (var e : nextGlow.int2IntEntrySet()) {
			int rgb = e.getIntValue() & 0xFFFFFF;
			if (style != 1) {
				outGlow.put(e.getIntKey(), (outlineAlpha << 24) | rgb);
			}
			if (style != 0) {
				Entity entity = client.level.getEntity(e.getIntKey());
				if (entity != null) {
					boxes.add(new Fill(entity, rgb, null));
				}
			}
		}
		glow = outGlow;
		lines = List.copyOf(nextLines);
		labels = List.copyOf(nextLabels);
		fills = List.copyOf(boxes);
		texts = List.copyOf(nextFills);
		hidden = nextHidden;
	}

	private static boolean twinclaws(Entity bf) {
		for (String name : linesNear(bf)) {
			if (name.matches(".*TWINCLAWS [0-9.,]+s.*")) {
				return true;
			}
		}
		return false;
	}

	/** A mob's tags plus unmatched tags floating right above it. */
	private static List<String> linesNear(Entity mob) {
		List<String> out = new ArrayList<>(SlayerTags.of(mob));
		SlayerTags.addLoose(mob, out);
		return out;
	}

	private static boolean coop(String owner) {
		String members = settings().coopMembers;
		if (members == null || members.isBlank()) {
			return false;
		}
		for (String m : members.split(",")) {
			if (m.trim().equalsIgnoreCase(owner)) {
				return true;
			}
		}
		return false;
	}

	private static String owner(Entity mob) {
		for (String line : linesNear(mob)) {
			String name = SlayerTags.spawnedBy(line);
			if (name != null) {
				return name;
			}
		}
		return null;
	}

	private static boolean miniBoss(List<String> lines) {
		for (String name : lines) {
			// Hypixel marks them with a "[SLAYER MINIBOSS]" tag.
			if (name.toUpperCase(Locale.ROOT).contains("SLAYER MINIBOSS")) {
				return true;
			}
			for (SlayerType type : SlayerType.values()) {
				for (String mini : type.miniBosses) {
					if (name.contains(mini)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/** One of a Voidgloom's flying heads. */
	static boolean nukekubi(ArmorStand stand) {
		return texture(stand.getItemBySlot(EquipmentSlot.HEAD)).equals(NUKEKUBI);
	}

	private static String texture(ItemStack stack) {
		String raw = PestEsp.headTexture(stack);
		return raw.isEmpty() ? "" : PestEsp.textureHash(raw);
	}

	private static boolean visible(Minecraft client, Vec3 to) {
		Vec3 from = client.player.getEyePosition();
		HitResult hit = client.level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, client.player));
		return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceToSqr(from) + 0.36 >= to.distanceToSqr(from);
	}

	private static String shortCoins(double v) {
		return v >= 1e9 ? String.format(Locale.ROOT, "%.1fB", v / 1e9)
			: v >= 1e6 ? String.format(Locale.ROOT, "%.1fM", v / 1e6)
			: v >= 1e3 ? String.format(Locale.ROOT, "%.1fk", v / 1e3)
			: String.format(Locale.ROOT, "%.0f", v);
	}

	// ---------------------------------------------------------------- draw

	private static void emit() {
		List<Line> current = lines;
		List<Fill> boxes = fills;
		if (current.isEmpty() && boxes.isEmpty()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return;
		}
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		int alpha = Math.round(StrayConfig.clamp(settings().boxOpacity, 0.05f, 0.9f) * 255f);
		for (Fill fill : boxes) {
			if (dying(fill.entity)) {
				continue;
			}
			AABB box = fill.entity.getBoundingBox().move(fill.entity.getPosition(partial).subtract(fill.entity.position())).inflate(0.05);
			var gizmo = Gizmos.cuboid(box, GizmoStyle.strokeAndFill(0xFF000000 | fill.rgb, 2.0f, (alpha << 24) | fill.rgb));
			// Stray Legit has no through-walls ESP.
			if (!Edition.LEGIT) {
				gizmo.setAlwaysOnTop();
			}
		}
		Vec3 camera = client.gameRenderer.mainCamera().position();
		Vec3 look = client.player.getViewVector(partial);
		Vec3 eye = camera.add(look.scale(0.4));
		float width = Math.max(1, Math.min(10, settings().lineWidth));
		for (Line line : current) {
			if (line.entity != null && dying(line.entity)) {
				continue;
			}
			// To the entity (from a fixed point if there is one) or from the crosshair to a fixed point.
			Vec3 from = line.entity != null && line.fixed != null ? line.fixed : eye;
			Vec3 to = line.entity != null ? line.entity.getPosition(partial).add(0, line.up, 0) : line.fixed;
			var gizmo = Gizmos.line(from, to, 0xFF000000 | line.rgb, width);
			if (!Edition.LEGIT) {
				gizmo.setAlwaysOnTop();
			}
		}
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		List<Label> current = labels;
		List<Fill> boxes = texts;
		Minecraft client = Minecraft.getInstance();
		if (current.isEmpty() && boxes.isEmpty() || client.player == null || client.level == null || client.font == null
			|| client.gui.hud.isHidden() || !client.gameRenderer.mainCamera().isInitialized()) {
			return;
		}
		if (!boxes.isEmpty()) {
			float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
			current = new ArrayList<>(current);
			for (Fill fill : boxes) {
				if (!dying(fill.entity)) {
					// In the middle of the mob, so it sits on the fill and stays readable.
					Vec3 at = fill.entity.getPosition(partial).add(0, fill.entity.getBbHeight() * 0.5, 0);
					current.add(new Label(at, fill.text, fill.rgb, true));
				}
			}
		}
		Vec3 camera = client.gameRenderer.mainCamera().position();
		Vector3fc forward = client.gameRenderer.mainCamera().forwardVector();
		Font font = client.font;
		for (Label label : current) {
			Vec3 rel = label.at.subtract(camera);
			if (rel.x * forward.x() + rel.y * forward.y() + rel.z * forward.z() <= 0.12 || !label.through && !visible(client, label.at)) {
				continue;
			}
			Vec3 ndc = client.gameRenderer.projectPointToScreen(label.at);
			if (ndc.x < -1.2 || ndc.x > 1.2 || ndc.y < -1.2 || ndc.y > 1.2) {
				continue;
			}
			float x = (float) ((ndc.x * 0.5 + 0.5) * graphics.guiWidth());
			float y = (float) ((-ndc.y * 0.5 + 0.5) * graphics.guiHeight());
			float scale = NametagRenderer.distanceScale(rel.length()) * 1.4f;
			// Several lines stack upwards from the point, first line on top.
			String[] rows = label.text.split("\n");
			for (int i = 0; i < rows.length; i++) {
				Component text = MenuFont.hudText(rows[i]);
				float w = font.width(text);
				float rowY = y - (rows.length - i) * (font.lineHeight + 1) * scale;
				GuiDraw.text(graphics, font, text, x - w * scale * 0.5f, rowY, scale, 0xFF000000 | label.rgb, true);
			}
		}
	}
}

package dev.stray.client.render;

import dev.stray.client.util.Sight;
import dev.stray.client.util.Text;
import dev.stray.client.config.EntityKind;
import dev.stray.client.config.EntityVisuals;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Side-of-entity health bars. Height matches the mob on screen. Fill eases
 * toward real health and shifts green to red as it drops. Skyblock mobs use the
 * hologram armor-stand name; no HP in that name means no bar.
 */
public final class EntityHealthBars {
	private static final float WIDTH_RATIO = 0.09f;
	private static final float GAP_RATIO = 0.11f;
	private static final int TRACK = 0xCC0B0E14;
	private static final int LINE = 0x661C2430;

	private static final Pattern SLASH_HP = Pattern.compile(
		"(?i)(\\d{1,3}(?:,\\d{3})+|\\d+(?:\\.\\d+)?)\\s*([kmb])?\\s*/\\s*(\\d{1,3}(?:,\\d{3})+|\\d+(?:\\.\\d+)?)\\s*([kmb])?"
	);
	private static final Pattern HEART_HP = Pattern.compile(
		"(?i)(\\d{1,3}(?:,\\d{3})+|\\d+(?:\\.\\d+)?)\\s*([kmb])?\\s*[❤♥]"
	);
	private static final Pattern HEART_LEAD = Pattern.compile(
		"(?i)[❤♥]\\s*(\\d{1,3}(?:,\\d{3})+|\\d+(?:\\.\\d+)?)\\s*([kmb])?"
	);
	private static final Map<UUID, Bar> BARS = new HashMap<>();
	private static final Map<UUID, Float> PEAKS = new HashMap<>();
	private static long lastNs = System.nanoTime();

	private EntityHealthBars() {
	}

	static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft client = Minecraft.getInstance();
		if (HudLayout.hudOff() || client.level == null) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		if (!config.anyHealth()) {
			BARS.clear();
			PEAKS.clear();
			return;
		}
		long now = System.nanoTime();
		float dt = Math.min(0.05f, (now - lastNs) / 1_000_000_000f);
		lastNs = now;
		Camera camera = client.gameRenderer.mainCamera();
		if (!camera.isInitialized()) {
			return;
		}
		double range = StrayConfig.clamp(Math.max(range(config.playerVisuals), Math.max(range(config.mobVisuals), range(config.starVisuals))), 16, 96);
		Vec3 camPos = camera.position();
		Vector3fc forward = camera.forwardVector();
		float partial = delta.getGameTimeDeltaPartialTick(true);
		boolean skyblock = SkyblockLocation.inSkyblock;
		Map<Integer, Float> holograms = skyblock ? hologramHealth(client, range * range, camPos) : Map.of();
		float guiW = graphics.guiWidth();
		float guiH = graphics.guiHeight();
		Set<UUID> seen = new HashSet<>();
		for (Entity entity : client.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living)) {
				continue;
			}
			EntityKind kind = EntityKind.of(living);
			EntityVisuals visuals = config.visuals(kind);
			if (!visuals.healthEnabled || !EntityKind.overlay(living)) {
				continue;
			}
			Float sky = skyblock ? holograms.get(living.getId()) : null;
			if (!include(client, living, kind, visuals, camPos, skyblock, sky != null)) {
				continue;
			}
			Vec3 feet = living.getPosition(partial);
			Vec3 mid = feet.add(0.0, living.getBbHeight() * 0.5, 0.0);
			if (!EntityScreenBoxes.facing(mid, camPos, forward) || !visuals.healthThroughWalls && Sight.occluded(client, camPos, mid)) {
				continue;
			}
			EntityScreenBoxes.Box screen = EntityScreenBoxes.project(client, EntityScreenBoxes.boxBounds(living, feet), guiW, guiH);
			if (screen == null || screen.h() < 4f) {
				continue;
			}
			float target = sky != null ? sky : Mth.clamp(living.getHealth() / Math.max(0.001f, living.getMaxHealth()), 0f, 1f);
			UUID id = living.getUUID();
			Bar bar = BARS.computeIfAbsent(id, ignored -> new Bar(target));
			bar.tick(target, dt);
			seen.add(id);
			draw(graphics, screen, bar.shown, visuals);
		}
		Iterator<UUID> it = BARS.keySet().iterator();
		while (it.hasNext()) {
			UUID id = it.next();
			if (!seen.contains(id)) {
				it.remove();
				PEAKS.remove(id);
			}
		}
	}

	private static int range(EntityVisuals visuals) {
		return visuals.healthEnabled ? visuals.healthRange : 16;
	}

	private static Map<Integer, Float> hologramHealth(Minecraft client, double maxSq, Vec3 camPos) {
		Map<Integer, Float> out = new HashMap<>();
		double standSq = maxSq + 36.0;
		for (Entity entity : client.level.entitiesForRendering()) {
			if (!(entity instanceof ArmorStand stand) || stand.distanceToSqr(camPos) > standSq) {
				continue;
			}
			String name = plate(stand);
			Reading reading = parseHealth(name);
			if (reading == null) {
				continue;
			}
			LivingEntity mob = bindStand(stand, name, client.player);
			if (mob == null) {
				continue;
			}
			UUID id = mob.getUUID();
			float max = reading.max > 0f ? reading.max : Math.max(reading.current, PEAKS.getOrDefault(id, reading.current));
			if (max <= 0f) {
				continue;
			}
			PEAKS.put(id, max);
			out.put(mob.getId(), Mth.clamp(reading.current / max, 0f, 1f));
		}
		return out;
	}

	private static String plate(ArmorStand stand) {
		Component custom = stand.getCustomName();
		if (custom != null) {
			String raw = custom.getString();
			if (!raw.isEmpty()) {
				return raw;
			}
		}
		return stand.getDisplayName().getString();
	}

	private static Reading parseHealth(String raw) {
		String plain = Text.strip(raw);
		boolean heart = plain.indexOf('❤') >= 0 || plain.indexOf('♥') >= 0;
		if (heart || plain.indexOf('/') >= 0) {
			Matcher slash = SLASH_HP.matcher(plain);
			if (slash.find()) {
				float max = readAmount(slash.group(3), slash.group(4));
				if (max > 0f) {
					return new Reading(readAmount(slash.group(1), slash.group(2)), max);
				}
			}
		}
		if (!heart) {
			return null;
		}
		Matcher amount = HEART_HP.matcher(plain);
		if (!amount.find()) {
			amount = HEART_LEAD.matcher(plain);
			if (!amount.find()) {
				return null;
			}
		}
		return new Reading(readAmount(amount.group(1), amount.group(2)), Float.NaN);
	}

	private static float readAmount(String digits, String suffix) {
		float value = Float.parseFloat(digits.replace(",", ""));
		return suffix == null ? value : value * switch (suffix.charAt(0)) {
			case 'k', 'K' -> 1000f;
			case 'm', 'M' -> 1_000_000f;
			default -> 1_000_000_000f;
		};
	}

	private static LivingEntity bindStand(ArmorStand stand, String name, Player self) {
		String plain = Text.strip(name).toUpperCase();
		int offset = plain.contains("WITHERMANCER") ? 3 : 1;
		Entity byId = stand.level().getEntity(stand.getId() - offset);
		if (byId instanceof LivingEntity living && skyMob(living, self)) {
			return living;
		}
		AABB box = stand.getBoundingBox().inflate(0.8, 1.8, 0.8).move(0.0, -1.2, 0.0);
		List<Entity> nearby = stand.level().getEntities(stand, box, other -> other instanceof LivingEntity living && skyMob(living, self));
		LivingEntity best = null;
		double bestDist = Double.MAX_VALUE;
		Vec3 at = stand.position().add(0.0, -1.0, 0.0);
		for (Entity other : nearby) {
			LivingEntity living = (LivingEntity) other;
			double dist = other.distanceToSqr(at);
			if (StarMobEsp.marked(living)) {
				dist -= 1000.0;
			}
			if (dist < bestDist) {
				bestDist = dist;
				best = living;
			}
		}
		return best;
	}

	private static boolean skyMob(LivingEntity living, Player self) {
		if (living.isRemoved() || living instanceof ArmorStand || living == self) {
			return false;
		}
		return !(living instanceof Player) || living.getUUID().version() == 2;
	}

	private static boolean include(Minecraft client, LivingEntity living, EntityKind kind, EntityVisuals visuals, Vec3 camPos, boolean skyblock, boolean hologram) {
		if (living.isRemoved() || living instanceof ArmorStand || living.isInvisibleTo(client.player) || living == client.player) {
			return false;
		}
		// Hypixel dungeon / Skyblock mobs often have 0 client health. The
		// hologram is the real HP; treating them as dead hid every star bar.
		if (living.isDeadOrDying() && !(skyblock && hologram)) {
			return false;
		}
		boolean known = kind == EntityKind.PLAYER || (skyblock ? hologram : living.getMaxHealth() > 0f);
		return known && living.distanceToSqr(camPos) <= visuals.healthRange * (double) visuals.healthRange;
	}

	private static void draw(GuiGraphicsExtractor graphics, EntityScreenBoxes.Box box, float shown, EntityVisuals visuals) {
		float h = box.h();
		float want = Mth.clamp(visuals.healthWidth, 1f, 6f);
		float w = Mth.clamp(h * WIDTH_RATIO * (want / 3f), 1f, want);
		float gap = Mth.clamp(h * GAP_RATIO, 1.5f, 5f);
		float pad = Mth.clamp(h * 0.03f, 0.4f, 1f);
		float x = visuals.healthRight() ? box.x() + box.w() + gap : box.x() - gap - w;
		float y = box.y();
		float fillH = h * Mth.clamp(shown, 0f, 1f);
		int color = 0xFF000000 | healthColor(shown, visuals);
		if (visuals.healthCsgo()) {
			GuiDraw.fillSmooth(graphics, x - pad, y - pad, w + pad * 2f, h + pad * 2f, 0xFF000000);
			if (fillH >= 0.5f) {
				GuiDraw.fillSmooth(graphics, x, y + h - fillH, w, fillH, color);
			}
			return;
		}
		float radius = Math.min(w * 0.45f, h * 0.12f);
		GuiDraw.rounded(graphics, x - pad, y - pad, w + pad * 2f, h + pad * 2f, radius + pad * 0.4f, LINE);
		GuiDraw.rounded(graphics, x, y, w, h, radius, TRACK);
		if (fillH >= 0.6f) {
			GuiDraw.rounded(graphics, x, y + h - fillH, w, fillH, radius, color);
		}
	}

	private static int healthColor(float t, EntityVisuals visuals) {
		t = Mth.clamp(t, 0f, 1f);
		int start = visuals.healthFullRgb;
		int end = visuals.healthEmptyRgb;
		int r = Math.round(Mth.lerp(t, (end >> 16) & 0xFF, (start >> 16) & 0xFF));
		int g = Math.round(Mth.lerp(t, (end >> 8) & 0xFF, (start >> 8) & 0xFF));
		int b = Math.round(Mth.lerp(t, end & 0xFF, start & 0xFF));
		return (r << 16) | (g << 8) | b;
	}

	private record Reading(float current, float max) {
	}

	private static final class Bar {
		float shown;

		Bar(float start) {
			this.shown = start;
		}

		void tick(float target, float dt) {
			float k = 1f - (float) Math.exp(-14f * dt);
			shown += (target - shown) * k;
			if (Math.abs(target - shown) < 0.002f) {
				shown = target;
			}
		}
	}
}

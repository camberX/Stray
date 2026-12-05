package dev.stray.client.visual.combat;

import dev.stray.client.combat.OdinClicks;
import dev.stray.client.config.StrayConfig;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;


/**
 * Salvation beam: when the Terminator's Salvation goes off, a beam in the accent (or picked)
 * colour shoots from your bow hand along your view: layered soft glow round a white-hot core, a
 * glowing spiral, rings running out, sparks drifting off it, a flash at the bow and a bigger one
 * where it hits, fading in about 0.9 s. /stray beam shows it any time.
 *
 * <p>Salvation's own beam is a line of dripping lava particles the server sends out from your
 * eyes. While you hold a Terminator, lava particles close to the line from your eyes along your
 * view are collected; a few of them within a moment, starting near you, is a Salvation. The beam
 * runs to the first block in your view, at most 50 blocks. Reads particles only.
 */
public final class SalvationBeam {
	private static final float LIFE = 0.9f;
	/** The beam runs to the first block, at most this far. */
	private static final double RANGE = 50.0;
	private static final int SPIRAL = 160;
	/** How close to your view line a particle must be, how many make a beam, and within how long. */
	private static final double LINE_DIST = 0.9;
	private static final int MIN_PARTICLES = 4;
	private static final long WINDOW = 200_000_000L;

	private record Seen(long at, double along) {
	}

	private static final java.util.ArrayDeque<Seen> SEEN = new java.util.ArrayDeque<>();
	private static long lastFired;
	private static Vec3 from;
	private static Vec3 to;
	private static long firedAt;

	private SalvationBeam() {
	}

	public static void init() {
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
			if (from == null || context.poseStack() == null || !dev.stray.client.render.StrayShaders.ready()) {
				return;
			}
			var camera = Minecraft.getInstance().gameRenderer.mainCamera();
			if (!camera.isInitialized()) {
				return;
			}
			KillBurst.Draw draw = new KillBurst.Draw(context.levelState().cameraRenderState.pos, camera.leftVector(), camera.upVector());
			context.submitNodeCollector().order(2).submitCustomGeometry(context.poseStack(), KillBurst.glowType(), (pose, out) -> {
				draw.pose = pose;
				draw.out = out;
				emit(draw);
			});
		});
	}

	private static boolean enabled() {
		StrayConfig config = StrayConfig.get();
		return config != null && config.salvationBeam;
	}

	/** A particle from the server, on the render thread. */
	public static void onParticle(ParticleType<?> type, double x, double y, double z) {
		if (!enabled() || (type != ParticleTypes.DRIPPING_LAVA && type != ParticleTypes.FALLING_LAVA && type != ParticleTypes.LANDING_LAVA)) {
			return;
		}
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || !"TERMINATOR".equals(OdinClicks.itemId(player.getMainHandItem()))) {
			return;
		}
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getViewVector(1f);
		Vec3 v = new Vec3(x, y, z).subtract(eye);
		double along = v.dot(look);
		if (along < 0.3 || along > RANGE + 5.0 || v.subtract(look.scale(along)).length() > LINE_DIST) {
			return;
		}
		long now = System.nanoTime();
		SEEN.addLast(new Seen(now, along));
		while (!SEEN.isEmpty() && now - SEEN.peekFirst().at > WINDOW) {
			SEEN.removeFirst();
		}
		if (SEEN.size() < MIN_PARTICLES || now - lastFired < 400_000_000L) {
			return;
		}
		double near = Double.MAX_VALUE;
		double far = 0.0;
		for (Seen s : SEEN) {
			near = Math.min(near, s.along);
			far = Math.max(far, s.along);
		}
		// A beam starts at you: one of them close by, and they spread out along the line.
		if (near > 6.0 || far - near < 2.0) {
			return;
		}
		lastFired = now;
		SEEN.clear();
		show();
	}

	/** Draws the beam from you along your view now, whether or not the feature is on (/stray beam). */
	public static boolean show() {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null || client.level == null) {
			return false;
		}
		Vec3 look = player.getViewVector(1f);
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(look.scale(RANGE));
		BlockHitResult hit = client.level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		// From the bow hand: right of and below your eyes, a little forward.
		Vec3 right = look.cross(new Vec3(0, 1, 0));
		right = right.lengthSqr() < 1.0e-6 ? new Vec3(1, 0, 0) : right.normalize();
		Vec3 down = right.cross(look).normalize().scale(-1.0);
		from = eye.add(look.scale(0.7)).add(right.scale(0.28)).add(down.scale(0.22));
		to = hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
		firedAt = System.nanoTime();
		return true;
	}

	/** The beam's looks, in the order of the settings' dropdown. */
	public static final String[] STYLES = {"Salvation", "Simple line", "Laser", "Helix", "Pulse"};

	private static void emit(KillBurst.Draw d) {
		if (from == null) {
			return;
		}
		float age = (System.nanoTime() - firedAt) / 1.0e9f;
		if (age > LIFE) {
			from = null;
			return;
		}
		StrayConfig config = StrayConfig.get();
		int rgb = CombatColors.rgb(config == null || config.salvationBeamAccent, config == null ? 0 : config.salvationBeamRgb);
		int style = config == null ? 0 : Math.floorMod(config.salvationBeamStyle, STYLES.length);
		double k = config == null ? 1.0 : Math.max(0.25, Math.min(3.0, config.salvationBeamWidth / 100.0));
		int hot = KillBurst.mixWhite(rgb, 0.7f);
		// Snaps on in a blink, holds, then fades.
		float life = age < 0.04f ? age / 0.04f : age < 0.15f ? 1f : 1f - (age - 0.15f) / (LIFE - 0.15f);
		Vec3 axis = to.subtract(from);
		double length = axis.length();
		if (length < 0.5) {
			return;
		}
		Vec3 dir = axis.scale(1.0 / length);
		Vec3 side = Math.abs(dir.y) > 0.95 ? new Vec3(1, 0, 0) : dir.cross(new Vec3(0, 1, 0)).normalize();
		Vec3 up = side.cross(dir).normalize();
		float thin = 0.6f + 0.4f * life;
		switch (style) {
			case 1 -> {
				// Just a clean line in the colour.
				d.line(from, to, 0.05 * k, rgb, life, life);
			}
			case 2 -> {
				// Glow round a white-hot core, a flash where it hits.
				d.line(from, to, 0.42 * k * thin, rgb, 0.3f * life, 0.3f * life);
				d.line(from, to, 0.18 * k * thin, rgb, 0.75f * life, 0.75f * life);
				d.line(from, to, 0.06 * k * thin, hot, life, life);
				d.dot(to, 0.8 * k * (0.5 + 0.5 * life), rgb, 0.9f * life);
			}
			case 3 -> {
				// Two strands twisting round a thin core.
				d.line(from, to, 0.04 * k, hot, 0.9f * life, 0.9f * life);
				for (int strand = 0; strand < 2; strand++) {
					spiral(d, dir, side, up, length, 0.28 * Math.sqrt(k), strand * Math.PI, age, 0.05 * k, rgb, life);
				}
				d.dot(to, 0.6 * k, rgb, 0.8f * life);
			}
			case 4 -> {
				// A core with rings pulsing out along it.
				d.line(from, to, 0.16 * k * thin, rgb, 0.5f * life, 0.5f * life);
				d.line(from, to, 0.05 * k, hot, life, life);
				for (int i = 0; i < 9; i++) {
					double p = ((age * 2.2) + i / 9.0) % 1.0;
					d.ring(from.add(dir.scale(p * length)), side, up, (0.2 + 0.3 * Math.sin(p * Math.PI)) * Math.sqrt(k), 0.045 * k, rgb, 0.9f * life);
				}
				d.ring(to, side, up, (0.3 + 1.2 * Math.min(1.0, age / 0.5)) * Math.sqrt(k), 0.06 * k, rgb, 0.8f * Math.max(0f, 1f - age / 0.5f));
			}
			default -> salvation(d, dir, side, up, length, age, life, thin, k, rgb, hot);
		}
	}

	/** The full beam: layered glow, a white-hot core, a spiral, rings, sparks and two flashes. */
	private static void salvation(KillBurst.Draw d, Vec3 dir, Vec3 side, Vec3 up, double length, float age, float life, float thin, double k, int rgb, int hot) {
		d.line(from, to, 0.42 * k * thin, rgb, 0.3f * life, 0.3f * life);
		d.line(from, to, 0.2 * k * thin, rgb, 0.7f * life, 0.7f * life);
		d.line(from, to, 0.07 * k * thin, hot, life, life);
		spiral(d, dir, side, up, length, 0.3 * Math.sqrt(k), 0.0, age, 0.045 * k, rgb, 0.85f * life);
		for (int i = 0; i < 5; i++) {
			double p = ((age * 1.4) + i / 5.0) % 1.0;
			d.ring(from.add(dir.scale(p * length)), side, up, (0.25 + 0.35 * p) * Math.sqrt(k), 0.04 * k, rgb, 0.85f * life * (float) (1.0 - p));
		}
		for (int i = 0; i < 28; i++) {
			double f = ((i * 0.6180339887) % 1.0);
			double a = i * 2.39996;
			double out = (0.15 + age * (0.8 + (i % 5) * 0.25)) * Math.sqrt(k);
			Vec3 p = from.add(dir.scale(f * length)).add(side.scale(Math.cos(a) * out)).add(up.scale(Math.sin(a) * out));
			d.dot(p, 0.06 * Math.sqrt(k), hot, 0.8f * life);
		}
		float flash = Math.max(0f, 1f - age / 0.25f);
		d.dot(from, 0.55 * k * (0.6 + 0.4 * flash), hot, flash);
		d.dot(to, 1.0 * k * (0.5 + 0.5 * life), rgb, 0.9f * life);
		d.dot(to, 0.4 * k, hot, life);
		d.ring(to, side, up, (0.3 + 1.2 * Math.min(1.0, age / 0.5)) * Math.sqrt(k), 0.06 * k, rgb, 0.8f * Math.max(0f, 1f - age / 0.5f));
	}

	private static void spiral(KillBurst.Draw d, Vec3 dir, Vec3 side, Vec3 up, double length, double radius, double phase, float age, double width, int rgb, float alpha) {
		Vec3 prev = null;
		for (int i = 0; i <= SPIRAL; i++) {
			double s = i / (double) SPIRAL * length;
			double a = s * 1.8 - age * 26.0 + phase;
			Vec3 p = from.add(dir.scale(s)).add(side.scale(Math.cos(a) * radius)).add(up.scale(Math.sin(a) * radius));
			if (prev != null) {
				d.line(prev, p, width, rgb, alpha, alpha);
			}
			prev = p;
		}
	}
}

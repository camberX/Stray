package dev.stray.client.visual.combat;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.mixin.RenderPipelinesInvoker;
import dev.stray.client.mixin.RenderTypeAccessor;
import dev.stray.client.render.StrayShaders;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Kill burst: when a mob dies, a burst in the accent (or picked) colour. Everything glowing is
 * drawn as soft additive light (dots, and lines that glow across their width) from a small
 * shader, like the menu's previews; the pixel shatter's cubes are solid and shaded.
 *
 * <p>Styles: rings and shards (a flash, two rings facing you, glowing shards and embers),
 * shockwave (rings running out along the ground, a light pillar, dust), sparks (white-hot
 * sparks with curved glowing trails), pixel shatter (cubes that tumble, fall and land, a few in
 * the mob's colour) and soul (wisps spiralling up with trails, motes and a ring). Visual only.
 */
public final class KillBurst {
	public static final String[] STYLES = {"Rings and shards", "Shockwave", "Sparks", "Pixel shatter", "Soul"};
	private static final float LIFE = 0.8f;
	private static final int PARTS = 20;
	private static final int MAX_BURSTS = 24;
	private static final int RING = 48;

	private record Burst(Vec3 at, double feet, long start, float size, double[] r, int style, int rgb, int bodyRgb) {
	}

	private static final List<Burst> BURSTS = new ArrayList<>();
	/** Mobs already dying last tick, so each death bursts once. */
	private static Set<Integer> dying = new HashSet<>();
	/**
	 * Mobs hit in the last moment, where they were and how tall: many SkyBlock mobs are removed the
	 * moment they die, with no death animation, so a hit mob that vanishes bursts where it was.
	 */
	private record Hit(Vec3 pos, float height, long at) {
	}

	private static final java.util.Map<Integer, Hit> HIT = new java.util.HashMap<>();
	/** Mobs that already burst (on their death animation), so they don't burst again when removed. */
	private static final Set<Integer> BURST = new HashSet<>();
	private static final long HIT_MEMORY = 1_200_000_000L;
	private static RenderType glowType;

	private KillBurst() {
	}

	public static void init() {
		ClientTickEvents.START_CLIENT_TICK.register(client -> {
			HitFlash.tick();
			tick();
		});
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
			if (BURSTS.isEmpty() || context.poseStack() == null || !StrayShaders.ready()) {
				return;
			}
			Vec3 eye = context.levelState().cameraRenderState.pos;
			Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
			if (!camera.isInitialized()) {
				return;
			}
			long now = System.nanoTime();
			BURSTS.removeIf(b -> (now - b.start) / 1.0e9f > LIFE);
			List<Burst> live = List.copyOf(BURSTS);
			Draw draw = new Draw(eye, camera.leftVector(), camera.upVector());
			context.submitNodeCollector().order(2).submitCustomGeometry(context.poseStack(), glowType(),
				(pose, out) -> {
					draw.pose = pose;
					draw.out = out;
					for (Burst b : live) {
						glow(draw, b, (now - b.start) / 1.0e9f);
					}
				});
			boolean cubes = live.stream().anyMatch(b -> b.style == 3);
			if (cubes) {
				context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.debugQuads(),
					(pose, out) -> {
						draw.pose = pose;
						draw.out = out;
						for (Burst b : live) {
							if (b.style == 3) {
								cubes(draw, b, (now - b.start) / 1.0e9f);
							}
						}
					});
			}
		});
	}

	private static boolean enabled() {
		StrayConfig config = StrayConfig.get();
		return config != null && config.killBurst;
	}

	private static void tick() {
		Minecraft client = Minecraft.getInstance();
		if (!enabled() || client.level == null) {
			BURSTS.clear();
			dying.clear();
			HIT.clear();
			BURST.clear();
			return;
		}
		long nanos = System.nanoTime();
		Set<Integer> now = new HashSet<>();
		Set<Integer> present = new HashSet<>();
		for (Entity entity : client.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living) || living instanceof ArmorStand || living == client.player) {
				continue;
			}
			int id = living.getId();
			present.add(id);
			boolean hitNow = living.hurtTime > 0 || nanos - HitFlash.attackedAt(id) < HIT_MEMORY;
			if (hitNow && !living.isDeadOrDying()) {
				HIT.put(id, new Hit(living.position(), living.getBbHeight(), nanos));
			}
			if (!living.isDeadOrDying()) {
				continue;
			}
			now.add(id);
			if (!dying.contains(id) && !BURST.contains(id) && BURSTS.size() < MAX_BURSTS) {
				spawn(living.position(), living.getBbHeight());
				BURST.add(id);
			}
		}
		dying = now;
		// Hit mobs that are gone now: removed on death without an animation.
		var it = HIT.entrySet().iterator();
		while (it.hasNext()) {
			var entry = it.next();
			Hit hit = entry.getValue();
			if (nanos - hit.at > HIT_MEMORY) {
				it.remove();
			} else if (!present.contains(entry.getKey())) {
				if (!BURST.contains(entry.getKey()) && BURSTS.size() < MAX_BURSTS) {
					spawn(hit.pos, hit.height);
				}
				it.remove();
			}
		}
		BURST.retainAll(present);
	}

	private static void spawn(Vec3 feet, float height) {
		StrayConfig config = StrayConfig.get();
		float scale = Math.max(0.5f, Math.min(2f, config.killBurstSize / 100f));
		float size = scale * Math.max(0.6f, Math.min(2.5f, height * 0.6f));
		long seed = Double.doubleToLongBits(feet.x * 31.0 + feet.z) * 0x9E3779B97F4A7C15L ^ System.nanoTime();
		double[] r = new double[PARTS * 6];
		for (int i = 0; i < r.length; i++) {
			r[i] = rand(seed, i);
		}
		Vec3 at = feet.add(0.0, height * 0.5, 0.0);
		int style = Math.floorMod(config.killBurstStyle, STYLES.length);
		int rgb = CombatColors.rgb(config.killBurstAccent, config.killBurstRgb);
		BURSTS.add(new Burst(at, feet.y + 0.02, System.nanoTime(), size, r, style, rgb, 0x3E7A3A));
	}

	private static double rand(long seed, int i) {
		long h = seed + i * 0xBF58476D1CE4E5B9L;
		h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
		h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
		h ^= h >>> 31;
		return (h >>> 11) / (double) (1L << 53);
	}

	// ------------------------------------------------------------------ styles (glow)

	private static void glow(Draw d, Burst b, float age) {
		float t = Math.min(1f, age / LIFE);
		// Every style starts with a flash where the mob was.
		float flash = Math.max(0f, 1f - age / 0.14f);
		if (flash > 0f) {
			d.dot(b.at, b.size * (0.45 + 0.35 * (1f - flash)), mixWhite(b.rgb, 0.5f), 0.9f * flash);
		}
		switch (b.style) {
			case 1 -> shockwave(d, b, age, t);
			case 2 -> sparks(d, b, age, t);
			case 3 -> shatterGlow(d, b, age, t);
			case 4 -> soul(d, b, age, t);
			default -> ringsAndShards(d, b, age, t);
		}
	}

	private static void ringsAndShards(Draw d, Burst b, float age, float t) {
		// Outer ring, then a smaller one that fades faster, both facing you.
		d.ring(b.at, d.left, d.up, b.size * (0.15 + 1.15 * easeOut(t)), b.size * 0.045, b.rgb, 0.9f * (1f - t));
		float ti = Math.min(1f, t * 1.5f);
		d.ring(b.at, d.left, d.up, b.size * (0.08 + 0.65 * easeOut(ti)), b.size * 0.03, b.rgb, 0.5f * (1f - ti));
		for (int i = 0; i < 14; i++) {
			Vec3 dir = dir(b, i);
			double speed = 0.4 + 1.1 * b.r[i * 6 + 3];
			Vec3 head = shardAt(b, dir, speed, age);
			Vec3 tail = shardAt(b, dir, speed, Math.max(0f, age - 0.09f));
			d.line(tail, head, b.size * 0.035, b.rgb, 0.95f * (1f - t), 0.1f * (1f - t));
			d.dot(head, b.size * 0.06, mixWhite(b.rgb, 0.6f), 0.9f * (1f - t));
		}
		// Embers drifting up after the shards.
		for (int i = 0; i < 8; i++) {
			float et = Math.min(1f, age / (LIFE * (0.7f + 0.3f * (float) b.r[i * 6 + 4])));
			Vec3 p = b.at.add(dir(b, i + 8).scale(b.size * 0.5 * easeOut(et))).add(0.0, b.size * 0.6 * et, 0.0);
			d.dot(p, b.size * 0.035, b.rgb, 0.8f * (1f - et) * Math.min(1f, age * 10f));
		}
	}

	private static Vec3 shardAt(Burst b, Vec3 dir, double speed, float age) {
		double dist = b.size * (0.25 + speed) * easeOut(Math.min(1f, age / LIFE));
		return b.at.add(dir.scale(dist)).subtract(0.0, 0.9 * age * age * b.size, 0.0);
	}

	/** Rings running out along the ground, a short pillar of light and dust kicked up. */
	private static void shockwave(Draw d, Burst b, float age, float t) {
		Vec3 feet = new Vec3(b.at.x, b.feet, b.at.z);
		Vec3 x = new Vec3(1, 0, 0);
		Vec3 z = new Vec3(0, 0, 1);
		d.ring(feet, x, z, b.size * (0.2 + 2.2 * easeOut(t)), b.size * 0.08, b.rgb, 0.95f * (1f - t));
		float ti = Math.min(1f, t * 1.35f);
		d.ring(feet, x, z, b.size * (0.1 + 1.3 * easeOut(ti)), b.size * 0.05, b.rgb, 0.55f * (1f - ti));
		float tp = Math.min(1f, age / 0.35f);
		d.line(feet, feet.add(0.0, b.size * (0.6 + 1.6 * easeOut(tp)), 0.0), b.size * 0.22 * (1f - tp * 0.5f), b.rgb, 0.55f * (1f - tp), 0f);
		for (int i = 0; i < PARTS; i++) {
			double a = i / (double) PARTS * Math.PI * 2.0 + b.r[i * 6] * 0.4;
			double rr = b.size * 2.2 * easeOut(t) * (0.75 + 0.25 * b.r[i * 6 + 1]);
			double up = b.size * (0.15 + 0.5 * b.r[i * 6 + 2]) * Math.sin(Math.min(1f, t * 1.2f) * Math.PI);
			Vec3 p = feet.add(Math.cos(a) * rr, up, Math.sin(a) * rr);
			d.dot(p, b.size * 0.05, b.rgb, 0.7f * (1f - t));
		}
	}

	/** White-hot sparks flying out with curved, fading trails. */
	private static void sparks(Draw d, Burst b, float age, float t) {
		int trail = 6;
		for (int i = 0; i < PARTS; i++) {
			Vec3 prev = null;
			for (int k = trail; k >= 0; k--) {
				float at = Math.max(0f, age - k * 0.03f);
				Vec3 p = sparkAt(b, i, at);
				if (prev != null) {
					float f = 1f - k / (float) trail;
					d.line(prev, p, b.size * 0.03 * (0.4f + 0.6f * f), b.rgb, 0.9f * f * (1f - t), 0.9f * f * (1f - t));
				}
				prev = p;
			}
			d.dot(prev, b.size * 0.07, mixWhite(b.rgb, 0.75f), (1f - t));
		}
	}

	private static Vec3 sparkAt(Burst b, int i, float age) {
		double dist = b.size * (0.7 + 1.5 * b.r[i * 6 + 3]) * easeOut(Math.min(1f, age / LIFE));
		return b.at.add(dir(b, i).scale(dist)).subtract(0.0, 1.6 * age * age * b.size, 0.0);
	}

	/** The shatter's glow: a soft burst of light and a glint where each cube lands. */
	private static void shatterGlow(Draw d, Burst b, float age, float t) {
		d.ring(b.at, d.left, d.up, b.size * (0.1 + 0.6 * easeOut(Math.min(1f, t * 1.6f))), b.size * 0.04, b.rgb, 0.6f * (1f - Math.min(1f, t * 1.6f)));
		for (int i = 0; i < 16; i++) {
			Cube c = cube(b, i, age);
			if (c.landedAt > 0f) {
				float since = age - c.landedAt;
				if (since < 0.18f) {
					d.dot(new Vec3(c.x, b.feet + 0.02, c.z), b.size * 0.12, b.rgb, 0.7f * (1f - since / 0.18f));
				}
			}
		}
	}

	/** Wisps spiralling up with trails, small motes rising round them, a ring where it stood. */
	private static void soul(Draw d, Burst b, float age, float t) {
		d.ring(b.at, d.left, d.up, b.size * (0.2 + 0.8 * easeOut(t)), b.size * 0.03, b.rgb, 0.5f * (1f - t));
		for (int i = 0; i < 7; i++) {
			Vec3 prev = null;
			for (int k = 6; k >= 0; k--) {
				float at = Math.max(0f, age - k * 0.035f);
				Vec3 p = wispAt(b, i, at);
				if (prev != null) {
					float f = 1f - k / 6f;
					d.line(prev, p, b.size * 0.05 * f, b.rgb, 0.7f * f * (1f - t), 0.7f * f * (1f - t));
				}
				prev = p;
			}
			d.dot(prev, b.size * 0.14, mixWhite(b.rgb, 0.35f), 0.9f * (1f - t));
		}
		for (int i = 0; i < 12; i++) {
			double a = b.r[i * 6] * Math.PI * 2.0;
			double rr = b.size * (0.2 + 0.5 * b.r[i * 6 + 1]);
			Vec3 p = b.at.add(Math.cos(a) * rr, b.size * (2.0 * b.r[i * 6 + 2] * 0.3 + 1.4 * t), Math.sin(a) * rr);
			d.dot(p, b.size * 0.03, b.rgb, 0.6f * (1f - t));
		}
	}

	private static Vec3 wispAt(Burst b, int i, float age) {
		float t = Math.min(1f, age / LIFE);
		double a = i / 7.0 * Math.PI * 2.0 + age * 5.5;
		double rr = b.size * (0.28 + 0.12 * Math.sin(age * 8.0 + i));
		return b.at.add(Math.cos(a) * rr, b.size * (1.8 * easeOut(t) + i * 0.05 * t), Math.sin(a) * rr);
	}

	// ------------------------------------------------------------------ pixel shatter cubes

	private record Cube(double x, double y, double z, float landedAt, float spin) {
	}

	/** Where cube {@code i} is: thrown out, falling, then lying where it landed. */
	private static Cube cube(Burst b, int i, float age) {
		Vec3 dir = dir(b, i);
		double speed = b.size * (0.9 + 0.9 * b.r[i * 6 + 3]);
		double vy = (Math.abs(dir.y) + 0.8) * speed;
		double g = 6.0;
		double s = b.size * 0.08;
		double floor = b.feet + s;
		double y0 = b.at.y;
		// Time it reaches the floor: y0 + vy t - g/2 t^2 = floor.
		double disc = vy * vy + 2.0 * g * (y0 - floor);
		float land = (float) ((vy + Math.sqrt(Math.max(0.0, disc))) / g);
		float tt = Math.min(age, land);
		double x = b.at.x + dir.x * speed * tt;
		double z = b.at.z + dir.z * speed * tt;
		double y = age >= land ? floor : y0 + vy * tt - 0.5 * g * tt * tt;
		return new Cube(x, y, z, age >= land ? land : -1f, (float) (b.r[i * 6 + 5] * 8.0 + 4.0) * tt);
	}

	private static void cubes(Draw d, Burst b, float age) {
		float t = Math.min(1f, age / LIFE);
		float fade = t < 0.7f ? 1f : 1f - (t - 0.7f) / 0.3f;
		double s = b.size * 0.08;
		for (int i = 0; i < 16; i++) {
			Cube c = cube(b, i, age);
			int rgb = i % 3 == 0 ? b.bodyRgb : b.rgb;
			d.cube(new Vec3(c.x, c.y, c.z), s, c.spin, rgb, 0.95f * fade);
		}
	}

	// ------------------------------------------------------------------ drawing

	/** One frame's drawing: camera-relative quads with UV -1..1 for the glow shader. */
	static final class Draw {
		final Vec3 eye;
		final Vec3 left;
		final Vec3 up;
		PoseStack.Pose pose;
		VertexConsumer out;

		Draw(Vec3 eye, Vector3fc left, Vector3fc up) {
			this.eye = eye;
			this.left = new Vec3(left.x(), left.y(), left.z());
			this.up = new Vec3(up.x(), up.y(), up.z());
		}

		/** A soft glowing dot facing you. */
		void dot(Vec3 c, double r, int rgb, float alpha) {
			if (alpha <= 0.004f || c == null) {
				return;
			}
			int color = color(rgb, alpha);
			Vec3 l = left.scale(r);
			Vec3 u = up.scale(r);
			vertex(c.subtract(l).subtract(u), -1f, -1f, color);
			vertex(c.add(l).subtract(u), 1f, -1f, color);
			vertex(c.add(l).add(u), 1f, 1f, color);
			vertex(c.subtract(l).add(u), -1f, 1f, color);
		}

		/** A glowing line from a to b, turned to face you, brightness a to b. */
		void line(Vec3 a, Vec3 b, double width, int rgb, float alphaA, float alphaB) {
			if (alphaA <= 0.004f && alphaB <= 0.004f) {
				return;
			}
			Vec3 along = b.subtract(a);
			Vec3 mid = a.add(b).scale(0.5).subtract(eye);
			Vec3 side = along.cross(mid);
			double len = side.length();
			if (len < 1.0e-6) {
				return;
			}
			side = side.scale(width / len);
			int ca = color(rgb, alphaA);
			int cb = color(rgb, alphaB);
			vertex(a.subtract(side), 0f, -1f, ca);
			vertex(b.subtract(side), 0f, -1f, cb);
			vertex(b.add(side), 0f, 1f, cb);
			vertex(a.add(side), 0f, 1f, ca);
		}

		/** A glowing ring of radius r in the plane of x and y. */
		void ring(Vec3 c, Vec3 x, Vec3 y, double r, double width, int rgb, float alpha) {
			if (alpha <= 0.004f) {
				return;
			}
			Vec3 prev = null;
			for (int i = 0; i <= RING; i++) {
				double a = i / (double) RING * Math.PI * 2.0;
				Vec3 p = c.add(x.scale(Math.cos(a) * r)).add(y.scale(Math.sin(a) * r));
				if (prev != null) {
					line(prev, p, width, rgb, alpha, alpha);
				}
				prev = p;
			}
		}

		/** A small solid cube turned by {@code spin}, its faces shaded like a lit block. */
		void cube(Vec3 c, double s, float spin, int rgb, float alpha) {
			if (alpha <= 0.004f) {
				return;
			}
			float cs = (float) Math.cos(spin);
			float sn = (float) Math.sin(spin);
			float c2 = (float) Math.cos(spin * 0.7f);
			float s2 = (float) Math.sin(spin * 0.7f);
			float[][] faces = {
				{0, 1, 0, 1.0f}, {0, -1, 0, 0.5f}, {1, 0, 0, 0.8f}, {-1, 0, 0, 0.8f}, {0, 0, 1, 0.65f}, {0, 0, -1, 0.65f}
			};
			for (float[] f : faces) {
				Vector3f n = new Vector3f(f[0], f[1], f[2]);
				Vector3f u = Math.abs(n.y) > 0.5f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
				Vector3f v = new Vector3f(n).cross(u);
				int shaded = shade(rgb, f[3]);
				int color = color(shaded, alpha);
				float[][] corners = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
				for (float[] k : corners) {
					float px = (n.x + u.x * k[0] + v.x * k[1]) * (float) s;
					float py = (n.y + u.y * k[0] + v.y * k[1]) * (float) s;
					float pz = (n.z + u.z * k[0] + v.z * k[1]) * (float) s;
					// Turn round two axes so tumbling cubes don't all face the same way.
					float rx = px * cs - pz * sn;
					float rz = px * sn + pz * cs;
					float ry = py * c2 - rz * s2;
					rz = py * s2 + rz * c2;
					out.addVertex(pose, (float) (c.x - eye.x + rx), (float) (c.y - eye.y + ry), (float) (c.z - eye.z + rz)).setColor(color);
				}
			}
		}

		private void vertex(Vec3 p, float u, float v, int color) {
			out.addVertex(pose, (float) (p.x - eye.x), (float) (p.y - eye.y), (float) (p.z - eye.z)).setUv(u, v).setColor(color);
		}
	}

	private static int color(int rgb, float alpha) {
		return (Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f) << 24) | (rgb & 0xFFFFFF);
	}

	private static int shade(int rgb, float k) {
		int r = Math.round(((rgb >> 16) & 0xFF) * k);
		int g = Math.round(((rgb >> 8) & 0xFF) * k);
		int b = Math.round((rgb & 0xFF) * k);
		return (r << 16) | (g << 8) | b;
	}

	private static Vec3 dir(Burst b, int i) {
		int k = (i % PARTS) * 6;
		double a = ((i % PARTS) + b.r[k] * 0.6) / PARTS * Math.PI * 2.0;
		double up = (b.r[k + 1] - 0.35) * 1.4;
		double len = Math.sqrt(1.0 + up * up);
		return new Vec3(Math.cos(a) / len, up / len, Math.sin(a) / len);
	}

	static int mixWhite(int rgb, float k) {
		int r = ((rgb >> 16) & 0xFF);
		int g = ((rgb >> 8) & 0xFF);
		int b = (rgb & 0xFF);
		r += Math.round((255 - r) * k);
		g += Math.round((255 - g) * k);
		b += Math.round((255 - b) * k);
		return (r << 16) | (g << 8) | b;
	}

	private static float easeOut(float t) {
		float u = 1f - Math.max(0f, Math.min(1f, t));
		return 1f - u * u * u;
	}

	static synchronized RenderType glowType() {
		if (glowType == null) {
			RenderPipeline pipeline = RenderPipelinesInvoker.stray$register(RenderPipeline.builder()
				.withLocation(Stray.id("pipeline/burst_glow"))
				.withVertexShader(Stray.id("core/space_roof"))
				.withFragmentShader(Stray.id("core/burst_glow"))
				.withBindGroupLayout(BindGroupLayouts.GLOBALS)
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
				.withPrimitiveTopology(PrimitiveTopology.QUADS)
				// Hidden behind blocks, glows additively, doesn't hide what's behind it.
				.withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false))
				.withColorTargetState(new ColorTargetState(BlendFunction.ADDITIVE))
				.withCull(false)
				.build());
			glowType = RenderTypeAccessor.stray$create("stray_burst_glow", RenderSetup.builder(pipeline).createRenderSetup());
		}
		return glowType;
	}
}

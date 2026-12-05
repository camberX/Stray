package dev.stray.client.visual.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.SignatureLook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Swing trail: a ribbon in the accent colour fading behind the held item while your first
 * person swing plays. It only watches where the item is drawn and draws a ribbon there: the
 * swing itself (and what is sent for it) is the game's own and is never touched.
 *
 * <p>The ribbon's top edge is the item's highest opaque pixel (read from its sprite), its body
 * reaches halfway down toward the lowest one. Those points are put through the item's
 * first-person transform on top of the pose the game draws it with, kept for a short while,
 * and drawn as a smooth curve (Catmull-Rom between the frames' samples) whose older parts fade.
 */
public final class SwingTrail {
	/** How long a point of the trail lasts, as a share of the swing's length, at 100 % length. */
	private static final float LIFE = 0.55f;
	private static final int MAX_POINTS = 64;
	/** Curve steps between two samples. */
	private static final int STEPS = 4;
	private static final float DEG = (float) (Math.PI / 180.0);
	/** A sword's tip and blade middle, for items whose sprite can't be read. */
	private static final float[] FALLBACK = {0.44f, 0.44f, 0.0f, 0.0f};

	private record Point(Vector3f tip, Vector3f mid, long at) {
	}

	private static final Deque<Point> POINTS = new ArrayDeque<>();
	/** Tip and middle (x, y each, in the item's -0.5..0.5 box) per item look. */
	private static final Map<String, float[]> SHAPES = new LinkedHashMap<>(64, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, float[]> eldest) {
			return size() > 64;
		}
	};
	private static final ItemStackRenderState SCRATCH = new ItemStackRenderState();

	/** The main-hand item that is about to be drawn, set right before its submit; null otherwise. */
	private record Pending(SubmitNodeCollector collector, float swing, boolean leftHand, ItemStack stack, long at) {
	}

	private static Pending pending;
	/** The last swings' length in seconds, measured from how fast the swing progress moves. */
	private static float swingSeconds = 0.3f;
	private static float lastProgress;
	private static long swingStart;

	/** Cross-section of the ribbon: from the top edge (0) to its bottom (1), with alpha. */
	private static final float[] ROWS = {0f, 0.06f, 0.25f, 0.55f, 1f};
	private static final float[] ROW_ALPHA = {0.85f, 0.6f, 0.32f, 0.12f, 0f};

	private SwingTrail() {
	}

	/** The main hand's item is next to be drawn (from the hand renderer). */
	public static void expect(SubmitNodeCollector collector, float swing, boolean leftHand, ItemStack stack) {
		pending = new Pending(collector, swing, leftHand, stack, System.nanoTime());
	}

	/**
	 * The start of an item's submit. If it is the main-hand item announced just before, its pose
	 * now has every change other mods made (NoammAddons' item position, rotation and scale).
	 */
	public static void onItemSubmit(PoseStack pose) {
		Pending p = pending;
		if (p == null) {
			return;
		}
		pending = null;
		if (System.nanoTime() - p.at > 50_000_000L) {
			return;
		}
		onHeldItem(pose, p.collector, p.swing, p.leftHand, p.stack);
	}

	/**
	 * Keeps the swing's real length (NoammAddons' swing speed, Haste and so on change it):
	 * the time from when the progress started to the point it reached, scaled up.
	 */
	private static void measure(float progress, long now) {
		if (progress <= 0f || progress >= 1f) {
			lastProgress = 0f;
			return;
		}
		if (lastProgress == 0f || progress < lastProgress) {
			swingStart = now;
		} else if (progress > 0.35f) {
			float seconds = (now - swingStart) / 1.0e9f / progress;
			if (seconds > 0.03f && seconds < 2f) {
				swingSeconds += (seconds - swingSeconds) * 0.3f;
			}
		}
		lastProgress = progress;
	}

	private static boolean enabled() {
		StrayConfig config = StrayConfig.get();
		return config != null && config.swingTrail;
	}

	/**
	 * Called right before the main hand's item is drawn in first person, with its pose. Adds a
	 * point while a swing plays and draws the ribbon.
	 */
	private static void onHeldItem(PoseStack pose, SubmitNodeCollector collector, float swingProgress, boolean leftHand, ItemStack stack) {
		if (!enabled() || pose == null || collector == null) {
			POINTS.clear();
			return;
		}
		long now = System.nanoTime();
		measure(swingProgress, now);
		float life = LIFE * swingSeconds * Math.max(0.5f, Math.min(2f, StrayConfig.get().swingTrailLength / 100f));
		if (swingProgress > 0f && swingProgress < 1f) {
			float[] shape = shape(stack);
			Matrix4f m = new Matrix4f(pose.last().pose());
			// The first-person transform of handheld and flat items (vanilla's item models).
			float side = leftHand ? -1f : 1f;
			m.translate(side * 1.13f / 16f, 3.2f / 16f, 1.13f / 16f);
			m.rotateXYZ(0f, side * -90f * DEG, side * 25f * DEG);
			m.scale(0.68f);
			Vector3f tip = m.transformPosition(new Vector3f(shape[0], shape[1], 0f));
			Vector3f mid = m.transformPosition(new Vector3f(shape[2], shape[3], 0f));
			POINTS.addLast(new Point(tip, mid, now));
			while (POINTS.size() > MAX_POINTS) {
				POINTS.removeFirst();
			}
		}
		long cutoff = now - (long) (life * 1.0e9f);
		while (!POINTS.isEmpty() && POINTS.peekFirst().at < cutoff) {
			POINTS.removeFirst();
		}
		if (POINTS.size() < 2) {
			return;
		}
		Point[] pts = POINTS.toArray(new Point[0]);
		int accent = CombatColors.rgb(StrayConfig.get().swingTrailAccent, StrayConfig.get().swingTrailRgb);
		float lifeNanos = life * 1.0e9f;
		collector.submitCustomGeometry(new PoseStack(), RenderTypes.debugQuads(), (p, out) -> draw(p, out, pts, now, lifeNanos, accent, 1f));
		if (StrayConfig.get().swingTrailGlow) {
			// The same ribbon again, added on top of what is behind it: it glows, no bigger.
			collector.submitCustomGeometry(new PoseStack(), RenderTypes.lightning(), (p, out) -> draw(p, out, pts, now, lifeNanos, accent, 0.55f));
		}
	}

	private static void draw(PoseStack.Pose p, VertexConsumer out, Point[] pts, long now, float lifeNanos, int accent, float strength) {
		int n = (pts.length - 1) * STEPS + 1;
		Vector3f[] tips = new Vector3f[n];
		Vector3f[] mids = new Vector3f[n];
		float[] fade = new float[n];
		for (int i = 0; i < pts.length - 1; i++) {
			Point a = pts[Math.max(0, i - 1)];
			Point b = pts[i];
			Point c = pts[i + 1];
			Point d = pts[Math.min(pts.length - 1, i + 2)];
			for (int s = 0; s < STEPS; s++) {
				float t = s / (float) STEPS;
				int k = i * STEPS + s;
				tips[k] = spline(a.tip, b.tip, c.tip, d.tip, t);
				mids[k] = spline(a.mid, b.mid, c.mid, d.mid, t);
				float at = b.at + (c.at - b.at) * t;
				fade[k] = life(now, at, lifeNanos);
			}
		}
		Point last = pts[pts.length - 1];
		tips[n - 1] = new Vector3f(last.tip);
		mids[n - 1] = new Vector3f(last.mid);
		fade[n - 1] = life(now, last.at, lifeNanos);
		// One strip, five rows across from the top edge to nothing at the bottom: no overlapping
		// pieces, so no seams in the gradient.
		for (int k = 1; k < n; k++) {
			float fa = fade[k - 1] * strength;
			float fb = fade[k] * strength;
			if (fa <= 0f && fb <= 0f) {
				continue;
			}
			for (int r = 1; r < ROWS.length; r++) {
				Vector3f a0 = lerp(tips[k - 1], mids[k - 1], ROWS[r - 1]);
				Vector3f b0 = lerp(tips[k], mids[k], ROWS[r - 1]);
				Vector3f b1 = lerp(tips[k], mids[k], ROWS[r]);
				Vector3f a1 = lerp(tips[k - 1], mids[k - 1], ROWS[r]);
				quad(out, p, a0, b0, b1, a1,
					color(accent, ROW_ALPHA[r - 1] * fa), color(accent, ROW_ALPHA[r - 1] * fb),
					color(accent, ROW_ALPHA[r] * fb), color(accent, ROW_ALPHA[r] * fa));
			}
		}
	}

	/** 1 for a fresh point, easing to 0 at the end of its life. */
	private static float life(long now, float at, float lifeNanos) {
		float t = 1f - (now - at) / lifeNanos;
		t = Math.max(0f, Math.min(1f, t));
		return t * t;
	}

	private static void quad(VertexConsumer out, PoseStack.Pose p, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int ca, int cb, int cc, int cd) {
		out.addVertex(p, a.x, a.y, a.z).setColor(ca);
		out.addVertex(p, b.x, b.y, b.z).setColor(cb);
		out.addVertex(p, c.x, c.y, c.z).setColor(cc);
		out.addVertex(p, d.x, d.y, d.z).setColor(cd);
	}

	private static int color(int rgb, float alpha) {
		return (Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f) << 24) | rgb;
	}

	private static Vector3f lerp(Vector3f a, Vector3f b, float t) {
		return new Vector3f(a).lerp(b, t);
	}

	/** Catmull-Rom between b and c. */
	private static Vector3f spline(Vector3f a, Vector3f b, Vector3f c, Vector3f d, float t) {
		float t2 = t * t;
		float t3 = t2 * t;
		return new Vector3f(
			0.5f * (2f * b.x + (c.x - a.x) * t + (2f * a.x - 5f * b.x + 4f * c.x - d.x) * t2 + (3f * b.x - a.x - 3f * c.x + d.x) * t3),
			0.5f * (2f * b.y + (c.y - a.y) * t + (2f * a.y - 5f * b.y + 4f * c.y - d.y) * t2 + (3f * b.y - a.y - 3f * c.y + d.y) * t3),
			0.5f * (2f * b.z + (c.z - a.z) * t + (2f * a.z - 5f * b.z + 4f * c.z - d.z) * t2 + (3f * b.z - a.z - 3f * c.z + d.z) * t3));
	}

	/**
	 * Where the held item's highest opaque pixel is (the ribbon's top) and the point halfway to
	 * its lowest one (the ribbon's bottom), from the item's sprite. Cached per item look.
	 */
	private static float[] shape(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return FALLBACK;
		}
		String key = stack.getItem() + "|" + stack.get(DataComponents.ITEM_MODEL) + "|" + stack.get(DataComponents.CUSTOM_MODEL_DATA);
		float[] cached = SHAPES.get(key);
		if (cached != null) {
			return cached;
		}
		float[] shape = FALLBACK;
		try {
			Minecraft client = Minecraft.getInstance();
			client.getItemModelResolver().updateForTopItem(SCRATCH, stack, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, client.level, client.player, 0);
			var material = SCRATCH.isEmpty() ? null : SCRATCH.pickParticleMaterial(RandomSource.create(0L));
			if (material != null && material.sprite() != null) {
				shape = fromSprite(material.sprite().contents());
			}
		} catch (RuntimeException ignored) {
			shape = FALLBACK;
		}
		SHAPES.put(key, shape);
		return shape;
	}

	private static float[] fromSprite(SpriteContents sprite) {
		int w = sprite.width();
		int h = sprite.height();
		if (w <= 0 || h <= 0) {
			return FALLBACK;
		}
		int top = -1;
		int bottom = -1;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				if (!sprite.isTransparent(0, x, y)) {
					if (top < 0) {
						top = y;
					}
					bottom = y;
					break;
				}
			}
		}
		if (top < 0) {
			return FALLBACK;
		}
		float topX = rowCentre(sprite, w, top);
		float bottomX = rowCentre(sprite, w, bottom);
		// Texture rows go down, the model's y goes up; the top edge of the top pixel.
		float tipX = topX / w - 0.5f;
		float tipY = 0.5f - top / (float) h;
		float baseX = bottomX / w - 0.5f;
		float baseY = 0.5f - (bottom + 1) / (float) h;
		return new float[] {tipX, tipY, tipX + (baseX - tipX) * 0.5f, tipY + (baseY - tipY) * 0.5f};
	}

	/** The middle of the opaque pixels in a row, in pixels from the left. */
	private static float rowCentre(SpriteContents sprite, int w, int y) {
		float sum = 0f;
		int count = 0;
		for (int x = 0; x < w; x++) {
			if (!sprite.isTransparent(0, x, y)) {
				sum += x + 0.5f;
				count++;
			}
		}
		return count == 0 ? w * 0.5f : sum / count;
	}
}

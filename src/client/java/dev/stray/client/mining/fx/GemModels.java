package dev.stray.client.mining.fx;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

/**
 * Ported from Kamie's GlassAddons (MIT, see assets/stray/mining_fx/LICENSE-GlassAddons.txt).
 *
 * Little 3D models drawn from flat polygons (gizmo quads): faceted gemstones in each tier's cut, and a round coin.
 * Each face is lit from a fixed light (ambient + diffuse + a white glint), faces turned away from the camera are
 * skipped, and gems get thin bright facet edges.
 */
public final class GemModels {
	private GemModels() {}

	/** Gem cuts, smallest to biggest. */
	public static final int ROUGH = 0, FLAWED = 1, FINE = 2, FLAWLESS = 3, PERFECT = 4;
	public static final String[] TIER_NAMES = {"Rough", "Flawed", "Fine", "Flawless", "Perfect"};

	public static final String[] GEM_TYPES = {"Ruby", "Amber", "Sapphire", "Jade", "Amethyst", "Topaz", "Jasper",
			"Opal", "Onyx", "Aquamarine", "Citrine", "Peridot"};

	/** Color of each gemstone type. */
	public static int gemColor(String type) {
		return switch (type == null ? "" : type.toLowerCase(Locale.ROOT)) {
			case "ruby" -> 0xE0284A;
			case "amber" -> 0xF59E1B;
			case "sapphire" -> 0x2F6BFF;
			case "jade" -> 0x3CC45A;
			case "topaz" -> 0xF7E64A;
			case "jasper" -> 0xE84FA0;
			case "opal" -> 0xF2F2FA;
			case "onyx" -> 0x3A3A44;
			case "aquamarine" -> 0x3ED6E0;
			case "citrine" -> 0xE8A33A;
			case "peridot" -> 0x9AD23C;
			default -> 0xA555E8; // amethyst
		};
	}

	/** A face: its corners in local model space (3 or 4), plus a shade multiplier (1 = normal). */
	private record Face(Vec3[] pts, Vec3 normal, double shade) {}

	private static final List<Face>[] GEMS = buildGems();
	private static final List<Face> COIN = buildCoin(16);

	@SuppressWarnings("unchecked")
	private static List<Face>[] buildGems() {
		List<Face>[] g = new List[5];
		g[ROUGH] = rough();
		g[FLAWED] = bipyramid(6, 0.75, 0.95);
		g[FINE] = brilliant(8, 0.55, 0.32, 0.95);
		g[FLAWLESS] = brilliant(10, 0.6, 0.3, 1.0);
		g[PERFECT] = brilliant(12, 0.62, 0.34, 1.05);
		return g;
	}

	// ---------------------------------------------------------------- meshes

	private static Face face(double shade, Vec3... p) {
		Vec3 n = p[1].subtract(p[0]).cross(p[2].subtract(p[0])).normalize();
		// Make every normal point away from the model center, so winding never matters.
		Vec3 c = Vec3.ZERO;
		for (Vec3 v : p) c = c.add(v);
		c = c.scale(1.0 / p.length);
		if (n.dot(c) < 0) n = n.scale(-1);
		return new Face(p, n, shade);
	}

	/** Raw, chunky crystal: an uneven octahedron. */
	private static List<Face> rough() {
		Vec3 top = new Vec3(0.08, 0.95, -0.05), bot = new Vec3(-0.06, -0.8, 0.07);
		Vec3[] ring = {new Vec3(0.85, 0.1, 0.05), new Vec3(0.1, -0.05, 0.7), new Vec3(-0.75, 0.12, 0.1),
				new Vec3(-0.05, -0.08, -0.8)};
		List<Face> f = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			Vec3 a = ring[i], b = ring[(i + 1) % 4];
			f.add(face(1, top, a, b));
			f.add(face(0.85, bot, a, b));
		}
		return f;
	}

	/** Two pyramids glued at a ring: a simple pointy crystal. */
	private static List<Face> bipyramid(int sides, double r, double h) {
		Vec3 top = new Vec3(0, h, 0), bot = new Vec3(0, -h, 0);
		List<Face> f = new ArrayList<>();
		for (int i = 0; i < sides; i++) {
			Vec3 a = ring(i, sides, r, 0, 0), b = ring(i + 1, sides, r, 0, 0);
			f.add(face(1, top, a, b));
			f.add(face(0.85, bot, a, b));
		}
		return f;
	}

	/** A round brilliant cut: flat table on top, crown, girdle, pointed pavilion below. */
	private static List<Face> brilliant(int sides, double tableR, double crownH, double pavilionH) {
		List<Face> f = new ArrayList<>();
		Vec3 tableC = new Vec3(0, crownH, 0), culet = new Vec3(0, -pavilionH, 0);
		double half = 0.5;
		for (int i = 0; i < sides; i++) {
			Vec3 t0 = ring(i, sides, tableR, crownH, half), t1 = ring(i + 1, sides, tableR, crownH, half);
			Vec3 g0 = ring(i, sides, 1, 0, 0), g1 = ring(i + 1, sides, 1, 0, 0);
			Vec3 gm = ring(i + 0.5, sides, 1, 0, 0);
			f.add(face(1.15, tableC, t0, t1)); // table
			// crown: a kite between table and girdle, split into two triangles for that sparkly look
			f.add(face(1.0, t0, g0, gm));
			f.add(face(0.95, t0, gm, t1));
			f.add(face(1.0, t1, gm, g1));
			// pavilion
			f.add(face(0.8, culet, g0, gm));
			f.add(face(0.72, culet, gm, g1));
		}
		return f;
	}

	/** Point on a horizontal ring. step may be fractional, offset rotates the ring by that many half steps. */
	private static Vec3 ring(double step, int sides, double r, double y, double offset) {
		double a = (step + offset) * Math.PI * 2 / sides;
		return new Vec3(Math.cos(a) * r, y, Math.sin(a) * r);
	}

	/** Coin: two flat faces (fan of triangles) and a rim. Lies in the XY plane, facing +Z. */
	private static List<Face> buildCoin(int sides) {
		List<Face> f = new ArrayList<>();
		double th = 0.12;
		Vec3 front = new Vec3(0, 0, th), back = new Vec3(0, 0, -th);
		for (int i = 0; i < sides; i++) {
			double a0 = i * Math.PI * 2 / sides, a1 = (i + 1) * Math.PI * 2 / sides;
			Vec3 p0 = new Vec3(Math.cos(a0), Math.sin(a0), th), p1 = new Vec3(Math.cos(a1), Math.sin(a1), th);
			Vec3 q0 = new Vec3(p0.x, p0.y, -th), q1 = new Vec3(p1.x, p1.y, -th);
			f.add(new Face(new Vec3[] {front, p0, p1}, new Vec3(0, 0, 1), 1));
			f.add(new Face(new Vec3[] {back, q1, q0}, new Vec3(0, 0, -1), 1));
			f.add(face(0.7, p0, q0, q1, p1));
		}
		return f;
	}

	// ---------------------------------------------------------------- drawing

	private static final Vec3 LIGHT = new Vec3(0.35, 0.85, 0.4).normalize();

	/**
	 * Draws a gem.
	 *
	 * @param yaw spin around the vertical axis, radians
	 * @param tip tilt, radians
	 * @param alpha 0..255
	 */
	public static void drawGem(int tier, Vec3 pos, double size, double yaw, double tip, int rgb, int alpha, Vec3 cam) {
		List<Face> mesh = GEMS[Math.clamp(tier, 0, 4)];
		int edge = lerp(rgb, 0xFFFFFF, 0.65);
		draw(mesh, pos, size, size, yaw, tip, rgb, alpha, cam, (Math.min(255, alpha + 40) << 24) | edge, 0.9f, 28);
	}

	/** Draws a round coin, spinning on its vertical axis. */
	public static void drawCoin(Vec3 pos, double size, double yaw, double tip, int face, int rim, int alpha, Vec3 cam) {
		draw(COIN, pos, size, size, yaw, tip, face, alpha, cam, (alpha << 24) | rim, 1.0f, 18);
	}

	private static void draw(List<Face> mesh, Vec3 pos, double size, double sy, double yaw, double tip, int rgb,
			int alpha, Vec3 cam, int stroke, float strokeW, double shininess) {
		if (alpha <= 4) return;
		double cy = Math.cos(yaw), syw = Math.sin(yaw), ct = Math.cos(tip), st = Math.sin(tip);
		Vec3 view = cam.subtract(pos).normalize();
		for (Face f : mesh) {
			Vec3 n = rotate(f.normal, cy, syw, ct, st);
			if (n.dot(view) <= 0.02) continue; // facing away
			Vec3[] w = new Vec3[4];
			for (int i = 0; i < f.pts.length; i++) {
				Vec3 l = f.pts[i];
				w[i] = pos.add(rotate(new Vec3(l.x * size, l.y * sy, l.z * size), cy, syw, ct, st));
			}
			if (f.pts.length == 3) w[3] = w[2];
			double diff = Math.max(0, n.dot(LIGHT));
			Vec3 refl = n.scale(2 * n.dot(LIGHT)).subtract(LIGHT);
			double spec = Math.pow(Math.max(0, refl.dot(view)), shininess);
			double k = (0.42 + 0.68 * diff) * f.shade;
			int col = scale(rgb, k);
			col = lerp(col, 0xFFFFFF, Math.min(1, spec * 0.9));
			GizmoStyle style = strokeW > 0
					? GizmoStyle.strokeAndFill(stroke, strokeW, (alpha << 24) | col)
					: GizmoStyle.fill((alpha << 24) | col);
			Gizmos.rect(w[0], w[1], w[2], w[3], style);
		}
	}

	/** Tip around X, then yaw around Y. */
	private static Vec3 rotate(Vec3 v, double cy, double sy, double ct, double st) {
		double y = v.y * ct - v.z * st, z = v.y * st + v.z * ct;
		double x = v.x;
		return new Vec3(x * cy + z * sy, y, -x * sy + z * cy);
	}

	static int scale(int rgb, double k) {
		int r = (int) Math.min(255, ((rgb >> 16) & 0xFF) * k);
		int g = (int) Math.min(255, ((rgb >> 8) & 0xFF) * k);
		int b = (int) Math.min(255, (rgb & 0xFF) * k);
		return (r << 16) | (g << 8) | b;
	}

	static int lerp(int a, int b, double f) {
		f = Math.clamp(f, 0, 1);
		int r = (int) (((a >> 16) & 0xFF) * (1 - f) + ((b >> 16) & 0xFF) * f);
		int g = (int) (((a >> 8) & 0xFF) * (1 - f) + ((b >> 8) & 0xFF) * f);
		int bl = (int) ((a & 0xFF) * (1 - f) + (b & 0xFF) * f);
		return (r << 16) | (g << 8) | bl;
	}

	/** Shifts a color's hue by degrees. */
	public static int hueShift(int rgb, int degrees) {
		if (degrees % 360 == 0) return rgb;
		float[] hsb = java.awt.Color.RGBtoHSB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, null);
		float h = hsb[0] + degrees / 360f;
		return java.awt.Color.HSBtoRGB(h - (float) Math.floor(h), hsb[1], hsb[2]) & 0xFFFFFF;
	}
}

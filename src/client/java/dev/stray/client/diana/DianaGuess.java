package dev.stray.client.diana;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.ItemIds;
import dev.stray.client.location.SkyblockLocation;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Diana burrow guess and warp, ported from SBO (SkyblockOverhaul/SBO-Kotlin, Apache-2.0; licence
 * in licenses/sbo): PreciseGuessBurrow, SpadeTrailExtrapolation and the warp choice of its
 * WaypointManager.
 *
 * <p>Using a Diana spade in the Hub shows a trail of dripping lava particles toward the burrow.
 * From the second particle on, the trail is solved as SBO's {@link SpadeCurve}: the one block it
 * can end on. Full trails without an exact fit fall back to a cubic fit of the trail, extrapolated
 * to its end. The guess is drawn, and the warp key (or Auto warp) uses the hub warp closest to it
 * when warping there beats flying.
 */
public final class DianaGuess {
	private static final String[] SPADES = {"ANCESTRAL_SPADE", "ARCHAIC_SPADE", "DEIFIC_SPADE"};
	private static final long SPADE_WINDOW_MS = 3000L;
	private static final long POINT_GAP_MS = 300L;
	private static final long DOUBLE_CLICK_MS = 300L;
	private static final int FULL_TRAIL = 10;
	private static final double EYE_ERROR = 0.001;
	/** SBO's Hub bounds: burrows are inside. */
	private static final AABB HUB = new AABB(-282.0, 70.0, -207.0, 204.0, 101.0, 193.0);

	private static final List<Vec3> particles = new ArrayList<>();
	private static long lastLava;
	private static long lastPoint;
	private static long lastUse;
	private static List<Vec3> throwLooks = List.of();
	private static Vec3 sentLook;
	private static Vec3 throwEye;
	private static SpadeCurve curve;
	private static BlockPos guess;
	private static boolean guessFits;
	private static long guessAt;
	private static ClientLevel lastLevel;

	private DianaGuess() {
	}

	public static void init() {
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
	}

	private static boolean on() {
		StrayConfig config = StrayConfig.get();
		return config.diana && config.dianaGuess && inHub();
	}

	static boolean inHub() {
		String area = SkyblockLocation.area == null ? "" : SkyblockLocation.area.trim().toLowerCase(Locale.ROOT);
		return SkyblockLocation.inSkyblock && area.equals("hub");
	}

	public static BlockPos guess() {
		return guess;
	}

	// ------------------------------------------------------------------ events

	public static void tick(Minecraft client) {
		if (client.level != lastLevel) {
			lastLevel = client.level;
			particles.clear();
			guess = null;
			curve = null;
		}
		if (client.player != null) {
			sentLook = lookOf(client.player.getYRot(), client.player.getXRot());
		}
		// Reached, or old: the guess goes away.
		if (guess != null && client.player != null) {
			Vec3 top = Vec3.atBottomCenterOf(guess).add(0, 1, 0);
			if (client.player.position().distanceToSqr(top) < 3.5 * 3.5 || System.currentTimeMillis() - guessAt > 180_000L) {
				guess = null;
			}
		}
		DianaWarp.tick(client);
	}

	/** The player used (or used on a block) the held item. */
	public static void onUse() {
		if (!on()) {
			return;
		}
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || !isSpade(ItemIds.skyblockId(player.getMainHandItem()))) {
			return;
		}
		long now = System.currentTimeMillis();
		if (now - lastLava < 200L) {
			return;
		}
		if (particles.isEmpty() && now - lastUse < DOUBLE_CLICK_MS) {
			return;
		}
		particles.clear();
		lastUse = now;
		List<Vec3> looks = new ArrayList<>();
		looks.add(lookOf(player.getYRot(), player.getXRot()));
		if (sentLook != null) {
			looks.add(sentLook);
		}
		throwLooks = looks;
		throwEye = player.getEyePosition();
		guessFits = false;
		curve = null;
	}

	/** A particle from the server (client thread). */
	public static void onParticle(ParticleType<?> type, double x, double y, double z, int count, float maxSpeed) {
		if (type != ParticleTypes.DRIPPING_LAVA || count != 2 || maxSpeed != -0.5f || !on()) {
			return;
		}
		Vec3 at = new Vec3(x, y, z);
		long now = System.currentTimeMillis();
		lastLava = now;
		if (now - lastUse > SPADE_WINDOW_MS) {
			return;
		}
		if (!particles.isEmpty()) {
			double dist = particles.get(particles.size() - 1).distanceTo(at);
			if (dist > 3 || dist == 0.0 || now - lastPoint > POINT_GAP_MS) {
				return;
			}
		}
		particles.add(at);
		lastPoint = now;
		if (particles.size() < 2) {
			return;
		}
		Vec3 block = particles.size() < FULL_TRAIL ? earlyGuess() : guess == null || !guessFits ? fullTrailGuess() : null;
		if (block != null) {
			BlockPos pos = BlockPos.containing(block.x, block.y, block.z);
			if (!pos.equals(guess)) {
				guess = pos;
				guessAt = now;
				DianaWarp.onNewGuess();
			}
		}
	}

	// ------------------------------------------------------------------ the guess

	private static Vec3 earlyGuess() {
		SpadeCurve known = curve;
		if (known != null && guess != null && known.fits(particles, Vec3.atLowerCornerOf(guess))) {
			return Vec3.atLowerCornerOf(guess);
		}
		SpadeCurve.Solution best = null;
		List<SpadeCurve> curves = new ArrayList<>();
		if (known != null && guessFits) {
			curves.add(known);
		} else {
			for (Vec3 look : looks()) {
				curves.add(new SpadeCurve(particles.get(0), look));
			}
		}
		for (SpadeCurve tried : curves) {
			SpadeCurve.Solution solution = tried.solve(particles, DianaGuess::canHold);
			if (solution == null || best != null && best.error() <= solution.error()) {
				continue;
			}
			best = solution;
			curve = tried;
		}
		guessFits = best != null && best.error() <= SpadeCurve.MAX_ERROR;
		return best == null ? null : best.block();
	}

	/** The looks the server may have used: the first particle is 1 block out from the eyes along it. */
	private static List<Vec3> looks() {
		Vec3 p0 = particles.get(0);
		if (throwEye != null && Math.abs(p0.distanceTo(throwEye) - 1.0) < EYE_ERROR) {
			return List.of(p0.subtract(throwEye).normalize());
		}
		return throwLooks;
	}

	/** 10+ particles: the cubic fit's block, or the closest block next to it a burrow can be on. */
	private static Vec3 fullTrailGuess() {
		Vec3 end = extrapolate();
		if (end == null) {
			return null;
		}
		Vec3 block = new Vec3(Math.floor(end.x), Math.floor(end.y - 0.5), Math.floor(end.z));
		if (canHold(block)) {
			return block;
		}
		Vec3 best = null;
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				for (int dy = -1; dy <= 1; dy++) {
					Vec3 b = block.add(dx, dy, dz);
					if (!canHold(b)) {
						continue;
					}
					if (best == null || b.add(0.5, 1.0, 0.5).distanceToSqr(end) < best.add(0.5, 1.0, 0.5).distanceToSqr(end)) {
						best = b;
					}
				}
			}
		}
		return best != null ? best : block;
	}

	/** A burrow can be on the block: grass with air above in the Hub (unloaded counts). */
	private static boolean canHold(Vec3 block) {
		if (!(block.x > HUB.minX && block.x <= HUB.maxX && block.y > HUB.minY && block.y <= HUB.maxY && block.z > HUB.minZ && block.z <= HUB.maxZ)) {
			return false;
		}
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return true;
		}
		BlockPos pos = BlockPos.containing(block.x, block.y, block.z);
		if (!level.hasChunkAt(pos)) {
			return true;
		}
		return level.getBlockState(pos).is(Blocks.GRASS_BLOCK) && level.getBlockState(pos.above()).isAir();
	}

	/** SBO's SpadeTrailExtrapolation: cubic fits of x, y, z by particle index, followed out to the trail's end. */
	private static Vec3 extrapolate() {
		if (particles.size() < 4) {
			return null;
		}
		double[][] c = new double[3][];
		for (int axis = 0; axis < 3; axis++) {
			double[] values = new double[particles.size()];
			for (int i = 0; i < particles.size(); i++) {
				Vec3 p = particles.get(i);
				values[i] = axis == 0 ? p.x : axis == 1 ? p.y : p.z;
			}
			c[axis] = fitCubic(values);
			if (c[axis] == null) {
				return null;
			}
		}
		double dx = c[0][1];
		double dy = c[1][1];
		double dz = c[2][1];
		double pitch = pitchFromDerivative(dx, dy, dz);
		double controlPointDistance = Math.sqrt(24 * Math.sin(pitch - Math.PI) + 25);
		double t = 3 * controlPointDistance / Math.sqrt(dx * dx + dy * dy + dz * dz);
		return new Vec3(poly(c[0], t), poly(c[1], t), poly(c[2], t));
	}

	private static double pitchFromDerivative(double x, double y, double z) {
		double pitchRadians = -Math.atan2(y, Math.sqrt(x * x + z * z));
		double guessPitch = pitchRadians;
		double min = -Math.PI / 2;
		double max = Math.PI / 2;
		for (int i = 0; i < 100; i++) {
			double result = Math.atan2(Math.sin(guessPitch) - 0.75, Math.cos(guessPitch));
			if (result == pitchRadians) {
				return guessPitch;
			}
			if (result < pitchRadians) {
				min = guessPitch;
			} else {
				max = guessPitch;
			}
			guessPitch = (min + max) / 2;
		}
		return guessPitch;
	}

	private static double poly(double[] c, double t) {
		double r = 0;
		for (int i = c.length - 1; i >= 0; i--) {
			r = r * t + c[i];
		}
		return r;
	}

	/** Least squares cubic through (i, values[i]): coefficients c0..c3. */
	private static double[] fitCubic(double[] values) {
		int n = 4;
		double[][] a = new double[n][n + 1];
		for (int i = 0; i < values.length; i++) {
			double[] pow = {1, i, (double) i * i, (double) i * i * i};
			for (int r = 0; r < n; r++) {
				for (int col = 0; col < n; col++) {
					a[r][col] += pow[r] * pow[col];
				}
				a[r][n] += pow[r] * values[i];
			}
		}
		for (int col = 0; col < n; col++) {
			int pivot = col;
			for (int r = col + 1; r < n; r++) {
				if (Math.abs(a[r][col]) > Math.abs(a[pivot][col])) {
					pivot = r;
				}
			}
			if (Math.abs(a[pivot][col]) < 1e-12) {
				return null;
			}
			double[] tmp = a[col];
			a[col] = a[pivot];
			a[pivot] = tmp;
			for (int r = 0; r < n; r++) {
				if (r == col) {
					continue;
				}
				double f = a[r][col] / a[col][col];
				for (int k = col; k <= n; k++) {
					a[r][k] -= f * a[col][k];
				}
			}
		}
		double[] out = new double[n];
		for (int i = 0; i < n; i++) {
			out[i] = a[i][n] / a[i][i];
		}
		return out;
	}

	private static Vec3 lookOf(float yaw, float pitch) {
		double y = Math.toRadians(yaw);
		double p = Math.toRadians(pitch);
		return new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
	}

	static boolean isSpade(String id) {
		if (id == null) {
			return false;
		}
		for (String spade : SPADES) {
			if (spade.equals(id)) {
				return true;
			}
		}
		return false;
	}

	// ------------------------------------------------------------------ drawing

	private static void draw() {
		Minecraft client = Minecraft.getInstance();
		if (guess == null || client.player == null || !on()) {
			return;
		}
		boolean onTop = !dev.stray.Edition.LEGIT;
		int rgb = 0xFFAA00;
		AABB box = new AABB(guess.getX(), guess.getY(), guess.getZ(), guess.getX() + 1, guess.getY() + 1, guess.getZ() + 1);
		top(Gizmos.cuboid(box, GizmoStyle.strokeAndFill(0xFF000000 | rgb, 2f, 0x40000000 | rgb)), onTop);
		Vec3 eye = client.player.getEyePosition(client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
		Vec3 centre = Vec3.atCenterOf(guess);
		// A beam up so it's seen from far away, and a line from you when that's on.
		top(Gizmos.line(centre, centre.add(0, 40, 0), 0xC0000000 | rgb, 3f), onTop);
		if (StrayConfig.get().dianaGuessLine) {
			Vec3 look = client.player.getViewVector(client.getDeltaTracker().getGameTimeDeltaPartialTick(true));
			top(Gizmos.line(eye.add(look.scale(0.6)), centre, 0xFF000000 | rgb, 2f), onTop);
		}
		double dist = eye.distanceTo(centre);
		String warp = DianaWarp.warpName();
		String text = "Guess " + String.format(Locale.ROOT, "%.0fm", dist) + (warp == null ? "" : "  warp " + warp);
		Vec3 label = centre.add(0, 1.6, 0);
		float scale = TextGizmo.Style.DEFAULT_SCALE * (float) Math.max(1.0, eye.distanceTo(label) / 10.0);
		top(Gizmos.billboardText(text, label, TextGizmo.Style.forColorAndCentered(0xFFFFFFFF).withScale(scale)), onTop);
	}

	private static void top(GizmoProperties gizmo, boolean onTop) {
		if (onTop) {
			gizmo.setAlwaysOnTop();
		}
	}

	static void tell(String text) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null) {
			client.player.sendSystemMessage(Component.literal("§bStray §7» §f" + text));
		}
	}
}

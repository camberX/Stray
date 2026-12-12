package dev.stray.client.diana;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The spade's dripping lava trail as a cubic Bézier curve, ported from SBO's SpadeCurve
 * (SkyblockOverhaul/SBO-Kotlin, Apache-2.0; licence in licenses/sbo):
 * <ul>
 *   <li>P0 is the first particle, 1 block out from the eyes along the look</li>
 *   <li>P1 is P0 + 4 × look + 3 blocks up</li>
 *   <li>P2 is P3 + 3 blocks up</li>
 *   <li>P3 is the top centre of the burrow</li>
 * </ul>
 * Particle i is at t = i / n, with n the curve's length / {@link #STEP_LENGTH}. So the burrow is
 * the only unknown, and from the second particle on a block either fits or it doesn't.
 */
final class SpadeCurve {
	/** The particles are off by the rounding to floats, at most 0.00005 was measured. */
	static final double MAX_ERROR = 0.0001;

	private static final double STEP_LENGTH = 1.8875;
	private static final int PIECES = 19;
	private static final double PIECE_T = 0.05;
	private static final int PICK_SIDE = 3;
	private static final int PICK_UP = 2;
	private static final double BOUND_COORDINATE_LIMIT = 1e9;
	private static final double BOUND_ROUNDING_ALLOWANCE = 0.002;
	private static final double N_MIN = 1.0;
	private static final double N_STEP = 0.02;
	private static final int N_COUNT = 12951;
	private static final double N_SLACK = 0.1;

	private final Vec3 p0;
	private final Vec3 p1;
	private final double[] pieceX = new double[PIECES];
	private final double[] pieceY = new double[PIECES];
	private final double[] pieceZ = new double[PIECES];
	private final double[] pieceEnd = new double[PIECES];
	private final double distanceToSteps;
	private final double lengthBoundSlack;

	/** Base x, y, z and the weight of P3 for a point on the curve. */
	private record Weights(double x, double y, double z, double end) {
	}

	record Solution(Vec3 block, double error) {
	}

	SpadeCurve(Vec3 p0, Vec3 look) {
		this.p0 = p0;
		this.p1 = p0.add(look.scale(4.0)).add(0.0, 3.0, 0.0);
		Weights last = null;
		for (int i = 0; i <= PIECES; i++) {
			Weights w = weigh(i * PIECE_T);
			if (last != null) {
				pieceX[i - 1] = w.x - last.x;
				pieceY[i - 1] = w.y - last.y;
				pieceZ[i - 1] = w.z - last.z;
				pieceEnd[i - 1] = w.end - last.end;
			}
			last = w;
		}
		double endSum = 0;
		for (double e : pieceEnd) {
			endSum += e;
		}
		distanceToSteps = endSum / STEP_LENGTH;
		lengthBoundSlack = withinBoundRange(p0.x, p0.y, p0.z) && withinBoundRange(p1.x, p1.y, p1.z)
			? stepCount(p0.x, p0.y, p0.z) + N_SLACK + BOUND_ROUNDING_ALLOWANCE
			: Double.POSITIVE_INFINITY;
	}

	/** The block that fits the particles best; a block canHold accepts unless only another fits within MAX_ERROR. */
	Solution solve(List<Vec3> points, Predicate<Vec3> canHold) {
		Solution best = null;
		Solution bestOfAny = null;
		for (Vec3 end : ends(points)) {
			double cx = Math.floor(end.x);
			double cy = Math.round(end.y - 1);
			double cz = Math.floor(end.z);
			for (int dx = -PICK_SIDE; dx <= PICK_SIDE; dx++) {
				for (int dz = -PICK_SIDE; dz <= PICK_SIDE; dz++) {
					for (int dy = -PICK_UP; dy <= PICK_UP; dy++) {
						Vec3 block = new Vec3(cx + dx, cy + dy, cz + dz);
						double error = error(points, block);
						if (bestOfAny == null || error < bestOfAny.error) {
							bestOfAny = new Solution(block, error);
						}
						if ((best == null || error < best.error) && canHold.test(block)) {
							best = new Solution(block, error);
						}
					}
				}
			}
		}
		if (best != null && best.error <= MAX_ERROR) {
			return best;
		}
		return bestOfAny != null && bestOfAny.error <= MAX_ERROR ? bestOfAny : best;
	}

	boolean fits(List<Vec3> points, Vec3 block) {
		return error(points, block) <= MAX_ERROR;
	}

	private double error(List<Vec3> points, Vec3 block) {
		double x = block.x + 0.5;
		double y = block.y + 1;
		double z = block.z + 0.5;
		double n = stepCount(x, y, z);
		if (n < points.size() - 1) {
			return Double.MAX_VALUE;
		}
		double worst = 0.0;
		for (int i = 1; i < points.size(); i++) {
			Weights w = weigh(i / n);
			Vec3 particle = points.get(i);
			double dx = w.x + w.end * x - particle.x;
			double dy = w.y + w.end * y - particle.y;
			double dz = w.z + w.end * z - particle.z;
			worst = Math.max(worst, dx * dx + dy * dy + dz * dz);
		}
		return Math.sqrt(worst);
	}

	/** For every step count the end is linear in the particles: solve each, keep those closest to their count. */
	private List<Vec3> ends(List<Vec3> points) {
		List<Vec3> ends = new ArrayList<>();
		Vec3 end = Vec3.ZERO;
		double off = Double.MAX_VALUE;
		double offBefore = Double.MAX_VALUE;
		int size = points.size();
		int first = (int) Math.ceil((Math.max(N_MIN, size - 1.0) - N_MIN) / N_STEP);
		for (int k = first; k < N_COUNT; k++) {
			double n = N_MIN + k * N_STEP;
			double x = 0;
			double y = 0;
			double z = 0;
			double weight = 0;
			for (int i = 1; i < size; i++) {
				Weights w = weigh(i / n);
				Vec3 particle = points.get(i);
				x += w.end * (particle.x - w.x);
				y += w.end * (particle.y - w.y);
				z += w.end * (particle.z - w.z);
				weight += w.end * w.end;
			}
			x /= weight;
			y /= weight;
			z /= weight;
			double offNow = stepCountError(x, y, z, n);
			if (off < N_SLACK && off <= offBefore && off <= offNow) {
				ends.add(end);
			}
			offBefore = off;
			off = offNow;
			if (off < N_SLACK) {
				end = new Vec3(x, y, z);
			}
		}
		if (off < N_SLACK && off <= offBefore) {
			ends.add(end);
		}
		return ends;
	}

	private double stepCountError(double x, double y, double z, double n) {
		double dx = x - p0.x;
		double dy = y - p0.y;
		double dz = z - p0.z;
		double straightSteps = Math.sqrt(dx * dx + dy * dy + dz * dz) * distanceToSteps;
		if (Math.abs(straightSteps - n) > lengthBoundSlack && withinBoundRange(x, y, z)) {
			return Double.POSITIVE_INFINITY;
		}
		return Math.abs(stepCount(x, y, z) - n);
	}

	private static boolean withinBoundRange(double x, double y, double z) {
		return Math.abs(x) <= BOUND_COORDINATE_LIMIT && Math.abs(y) <= BOUND_COORDINATE_LIMIT && Math.abs(z) <= BOUND_COORDINATE_LIMIT;
	}

	private double stepCount(double x, double y, double z) {
		double length = 0.0;
		for (int i = 0; i < PIECES; i++) {
			double dx = pieceX[i] + pieceEnd[i] * x;
			double dy = pieceY[i] + pieceEnd[i] * y;
			double dz = pieceZ[i] + pieceEnd[i] * z;
			length += Math.sqrt(dx * dx + dy * dy + dz * dz);
		}
		return length / STEP_LENGTH;
	}

	/** The curve's point at t is the base coordinates plus the end weight times P3. */
	private Weights weigh(double t) {
		double u = 1 - t;
		double a = u * u * u;
		double b = 3 * u * u * t;
		double c = 3 * u * t * t;
		return new Weights(a * p0.x + b * p1.x, a * p0.y + b * p1.y + 3 * c, a * p0.z + b * p1.z, c + t * t * t);
	}
}

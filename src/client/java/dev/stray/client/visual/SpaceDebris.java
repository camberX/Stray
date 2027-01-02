package dev.stray.client.visual;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.editor.GhostBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Random;
import java.util.stream.Stream;

/**
 * Space Roof's rising debris: a few small stone pieces near the sky drift slowly up into it,
 * turning, with edges glowing in its colour, and shrink away as they reach it. Client-side only.
 */
final class SpaceDebris {
	private static final int MAX = 28;
	/** Pieces started per tick (when there's sky near you to rise into). */
	private static final float RATE = 0.06f;
	private static final double RADIUS = 20.0;
	/** Shrinks away over this last stretch under the sky. */
	private static final double ABSORB = 0.8;

	private static final class Piece {
		double x;
		double y;
		double z;
		double lastY;
		float speed;
		float size;
		float spin;
		final Vector3f axis = new Vector3f();
		int top;
		int age;
	}

	/** The pool: the first {@link #count} are in the air. */
	private static final Piece[] PIECES = Stream.generate(Piece::new).limit(MAX).toArray(Piece[]::new);
	private static int count;
	private static float budget;
	private static final Random RANDOM = new Random();
	private static RenderType type;

	/** Cube faces: normal, then two edge directions; shade per face like vanilla blocks. */
	private static final float[][] FACE = {
		{0, 1, 0, 1, 0, 0, 0, 0, 1}, {0, -1, 0, 1, 0, 0, 0, 0, -1},
		{1, 0, 0, 0, 0, 1, 0, 1, 0}, {-1, 0, 0, 0, 0, -1, 0, 1, 0},
		{0, 0, 1, -1, 0, 0, 0, 1, 0}, {0, 0, -1, 1, 0, 0, 0, 1, 0}
	};
	private static final float[] SHADE = {1.0f, 0.5f, 0.6f, 0.6f, 0.8f, 0.8f};

	private SpaceDebris() {
	}

	static boolean any() {
		return count > 0;
	}

	/** Writes this frame's quads (camera-relative) into {@code sink}. */
	static void emit(SpaceRoofGpu.Sink sink, Vec3 eye) {
		Minecraft client = Minecraft.getInstance();
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		int tint = StrayConfig.get().spaceRoofRgb & 0xFFFFFF;
		Quaternionf turn = new Quaternionf();
		Vector3f a = new Vector3f();
		Vector3f b = new Vector3f();
		Vector3f c = new Vector3f();
		for (int i = 0; i < count; i++) {
			Piece p = PIECES[i];
			double y = p.lastY + (p.y - p.lastY) * partial;
			double left = p.top - y;
			float s = p.size * (float) Math.clamp(left / ABSORB, 0.0, 1.0) * Math.min(1f, (p.age + partial) / 20f);
			if (s <= 0.002f) {
				continue;
			}
			turn.identity().rotateAxis((p.age + partial) * p.spin, p.axis.x, p.axis.y, p.axis.z);
			float cx = (float) (p.x - eye.x);
			float cy = (float) (y - eye.y);
			float cz = (float) (p.z - eye.z);
			for (int f = 0; f < 6; f++) {
				float[] d = FACE[f];
				turn.transform(a.set(d[0], d[1], d[2]).mul(s));
				turn.transform(b.set(d[3], d[4], d[5]).mul(s));
				turn.transform(c.set(d[6], d[7], d[8]).mul(s));
				int argb = (int) (SHADE[f] * 255f) << 24 | tint;
				sink.vertex(cx + a.x - b.x - c.x, cy + a.y - b.y - c.y, cz + a.z - b.z - c.z, 0f, 0f, argb);
				sink.vertex(cx + a.x + b.x - c.x, cy + a.y + b.y - c.y, cz + a.z + b.z - c.z, 1f, 0f, argb);
				sink.vertex(cx + a.x + b.x + c.x, cy + a.y + b.y + c.y, cz + a.z + b.z + c.z, 1f, 1f, argb);
				sink.vertex(cx + a.x - b.x + c.x, cy + a.y - b.y + c.y, cz + a.z - b.z + c.z, 0f, 1f, argb);
			}
		}
	}

	static void clear() {
		count = 0;
		budget = 0f;
	}

	/** Client tick: rises the pieces and starts new ones in the air a few blocks under the sky near you. */
	static void tick(Minecraft client) {
		if (!StrayConfig.get().spaceRoofDebris || client.level == null) {
			clear();
			return;
		}
		ClientLevel level = client.level;
		Vec3 eye = client.gameRenderer.mainCamera().position();
		for (int i = 0; i < count; i++) {
			Piece p = PIECES[i];
			p.lastY = p.y;
			p.age++;
			p.y += p.speed;
			double dx = p.x - eye.x;
			double dz = p.z - eye.z;
			if (p.y >= p.top || dx * dx + dz * dz > (RADIUS + 16) * (RADIUS + 16)) {
				PIECES[i--] = PIECES[--count];
				PIECES[count] = p;
			}
		}
		budget = Math.min(budget + RATE, 2f);
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		float fade = Math.max(2f, StrayConfig.get().spaceRoofFade);
		for (int tries = 0; tries < 4 && budget >= 1f && count < MAX; tries++) {
			double angle = RANDOM.nextDouble() * Math.PI * 2.0;
			double r = RADIUS * Math.sqrt(RANDOM.nextDouble());
			double x = eye.x + Math.cos(angle) * r;
			double z = eye.z + Math.sin(angle) * r;
			int top = SpaceRoof.skyAbove((int) Math.floor(x), eye.y - 6.0, (int) Math.floor(z));
			if (top == Integer.MIN_VALUE || top > eye.y + 32) {
				continue;
			}
			budget -= 1f;
			double y = top - 1.2 - RANDOM.nextDouble() * (fade + 2.0);
			BlockState there = GhostBlocks.shown(at.set(Math.floor(x), Math.floor(y), Math.floor(z)), level.getBlockState(at));
			if (!there.isAir() && !SpaceRoof.invisible(there)) {
				continue;
			}
			Piece p = PIECES[count++];
			p.x = x;
			p.y = p.lastY = y;
			p.z = z;
			p.top = top;
			p.speed = 0.008f + RANDOM.nextFloat() * 0.012f;
			p.size = 0.05f + RANDOM.nextFloat() * 0.07f;
			p.spin = (0.01f + RANDOM.nextFloat() * 0.03f) * (RANDOM.nextBoolean() ? 1f : -1f);
			p.axis.set(RANDOM.nextFloat() - 0.5f, RANDOM.nextFloat() - 0.5f, RANDOM.nextFloat() - 0.5f);
			if (p.axis.lengthSquared() < 1e-4f) {
				p.axis.set(0f, 1f, 0f);
			}
			p.axis.normalize();
			p.age = 0;
		}
	}

	static synchronized RenderType renderType() {
		if (type == null) {
			// Solid little blocks: depth written like vanilla.
			type = SpaceRoof.create("space_debris", SpaceRoof.pipeline("space_debris", "space_debris", true)
				.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)));
		}
		return type;
	}
}

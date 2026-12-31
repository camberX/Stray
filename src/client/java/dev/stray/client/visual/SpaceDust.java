package dev.stray.client.visual;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import dev.stray.client.config.StrayConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3fc;

import java.util.Random;
import java.util.stream.Stream;

/**
 * Space Roof's falling stardust: small glowing specks in the sky's colour that come out of the
 * sky layers near you, drift down slowly with a little sway, twinkle, and fade out on the floor
 * or on the way. Client-side only, a fixed pool, one draw call.
 */
final class SpaceDust {
	private static final int MAX = 220;
	/** Specks started per tick under a fully covered sky around you. */
	private static final float RATE = 0.9f;
	/** Spawn area: blocks around the camera, and how far below the camera a layer may be. */
	private static final double RADIUS = 22.0;
	private static final double BELOW = 6.0;
	private static final double ABOVE = 32.0;
	private static final int FADE_IN = 14;
	private static final int FADE_OUT = 40;
	private static final int LANDED_FADE = 16;

	private static final class Speck {
		double x;
		double y;
		double z;
		double lastX;
		double lastY;
		double lastZ;
		float speed;
		float seed;
		float size;
		/** How much of the sky's colour (the rest is white). */
		float tint;
		int age;
		int life;
		boolean landed;
	}

	/** The pool: the first {@link #count} are in the air. */
	private static final Speck[] SPECKS = Stream.generate(Speck::new).limit(MAX).toArray(Speck[]::new);
	private static int count;
	private static float budget;
	private static final Random RANDOM = new Random();

	private static RenderType type;

	private SpaceDust() {
	}

	static boolean any() {
		return count > 0;
	}

	/** Writes this frame's quads (camera-relative) into {@code sink}. */
	static void emit(SpaceRoofGpu.Sink sink, Vec3 eye) {
		Minecraft client = Minecraft.getInstance();
		Camera camera = client.gameRenderer.mainCamera();
		Vector3fc left = camera.leftVector();
		Vector3fc up = camera.upVector();
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		int rgb = StrayConfig.get().spaceRoofRgb & 0xFFFFFF;
		float tr = (rgb >> 16 & 0xFF) / 255f;
		float tg = (rgb >> 8 & 0xFF) / 255f;
		float tb = (rgb & 0xFF) / 255f;
		for (int i = 0; i < count; i++) {
			Speck p = SPECKS[i];
			float alpha = alpha(p, partial);
			if (alpha <= 0.01f) {
				continue;
			}
			float x = (float) (p.lastX + (p.x - p.lastX) * partial - eye.x);
			float y = (float) (p.lastY + (p.y - p.lastY) * partial - eye.y);
			float z = (float) (p.lastZ + (p.z - p.lastZ) * partial - eye.z);
			float s = p.size;
			float t = p.tint;
			int color = (int) (alpha * 255f) << 24
				| (int) ((1f - t + tr * t) * 255f) << 16
				| (int) ((1f - t + tg * t) * 255f) << 8
				| (int) ((1f - t + tb * t) * 255f);
			float lx = left.x() * s;
			float ly = left.y() * s;
			float lz = left.z() * s;
			float ux = up.x() * s;
			float uy = up.y() * s;
			float uz = up.z() * s;
			sink.vertex(x + lx + ux, y + ly + uy, z + lz + uz, -1f, 1f, color);
			sink.vertex(x - lx + ux, y - ly + uy, z - lz + uz, 1f, 1f, color);
			sink.vertex(x - lx - ux, y - ly - uy, z - lz - uz, 1f, -1f, color);
			sink.vertex(x + lx - ux, y + ly - uy, z + lz - uz, -1f, -1f, color);
		}
	}

	/** Fades in, twinkles, fades out at the end of its life (fast once it has landed). */
	private static float alpha(Speck p, float partial) {
		float age = p.age + partial;
		float a = Math.min(1f, age / FADE_IN);
		float left = p.life - age;
		a *= Math.clamp(left / (p.landed ? LANDED_FADE : FADE_OUT), 0f, 1f);
		float twinkle = 0.72f + 0.28f * (float) Math.sin(age * (0.18f + 0.22f * p.seed) + p.seed * 40f);
		return a * twinkle;
	}

	static void clear() {
		count = 0;
		budget = 0f;
	}

	/** Client tick (only while Space Roof is on): moves the specks and starts new ones under the sky near you. */
	static void tick(Minecraft client) {
		if (!StrayConfig.get().spaceRoofStardust || client.level == null) {
			clear();
			return;
		}
		ClientLevel level = client.level;
		Vec3 eye = client.gameRenderer.mainCamera().position();
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int i = 0; i < count; i++) {
			Speck p = SPECKS[i];
			p.lastX = p.x;
			p.lastY = p.y;
			p.lastZ = p.z;
			p.age++;
			double dx = p.x - eye.x;
			double dz = p.z - eye.z;
			if (p.age >= p.life || dx * dx + dz * dz > (RADIUS + 16) * (RADIUS + 16)) {
				SPECKS[i--] = SPECKS[--count];
				SPECKS[count] = p;
				continue;
			}
			if (p.landed) {
				continue;
			}
			float age = p.age;
			double nx = p.x + Math.sin(age * 0.045 + p.seed * 6.283) * 0.012;
			double ny = p.y - p.speed;
			double nz = p.z + Math.cos(age * 0.037 + p.seed * 3.1) * 0.012;
			if (solid(level, at, nx, ny, nz)) {
				// Settles where it touched and fades out there.
				p.landed = true;
				p.life = Math.min(p.life, p.age + LANDED_FADE);
				continue;
			}
			p.x = nx;
			p.y = ny;
			p.z = nz;
		}
		budget = Math.min(budget + RATE, 4f);
		for (int tries = 0; tries < 8 && budget >= 1f && count < MAX; tries++) {
			double angle = RANDOM.nextDouble() * Math.PI * 2.0;
			double r = RADIUS * Math.sqrt(RANDOM.nextDouble());
			double x = eye.x + Math.cos(angle) * r;
			double z = eye.z + Math.sin(angle) * r;
			int top = SpaceRoof.skyAbove((int) Math.floor(x), eye.y - BELOW, (int) Math.floor(z));
			if (top == Integer.MIN_VALUE || top > eye.y + ABOVE) {
				continue;
			}
			budget -= 1f;
			double y = top - 0.15 - RANDOM.nextDouble() * 0.5;
			if (solid(level, at, x, y, z)) {
				continue;
			}
			Speck p = SPECKS[count++];
			p.x = p.lastX = x;
			p.y = p.lastY = y;
			p.z = p.lastZ = z;
			p.speed = 0.022f + RANDOM.nextFloat() * 0.03f;
			p.seed = RANDOM.nextFloat();
			boolean star = RANDOM.nextFloat() < 0.15f;
			p.size = star ? 0.16f + RANDOM.nextFloat() * 0.06f : 0.08f + RANDOM.nextFloat() * 0.06f;
			p.tint = star ? 0.15f : 0.4f + RANDOM.nextFloat() * 0.45f;
			p.age = 0;
			p.life = 180 + RANDOM.nextInt(200);
			p.landed = false;
		}
	}

	/** Inside a block's collision shape (not air or barriers; glass counts as solid so specks land on it). */
	private static boolean solid(ClientLevel level, BlockPos.MutableBlockPos at, double x, double y, double z) {
		at.set(Math.floor(x), Math.floor(y), Math.floor(z));
		BlockState state = dev.stray.client.editor.GhostBlocks.shown(at, level.getBlockState(at));
		if (state.isAir() || SpaceRoof.invisible(state)) {
			return false;
		}
		VoxelShape shape = state.getCollisionShape(level, at);
		if (shape.isEmpty()) {
			return false;
		}
		double lx = x - at.getX();
		double ly = y - at.getY();
		double lz = z - at.getZ();
		for (AABB box : shape.toAabbs()) {
			if (lx >= box.minX && lx <= box.maxX && ly >= box.minY && ly <= box.maxY && lz >= box.minZ && lz <= box.maxZ) {
				return true;
			}
		}
		return false;
	}

	static synchronized RenderType renderType() {
		if (type == null) {
			// Glows additively and doesn't hide what's behind it.
			type = SpaceRoof.create("space_dust", SpaceRoof.pipeline("space_dust", "space_dust", false)
				.withColorTargetState(new ColorTargetState(BlendFunction.ADDITIVE)));
		}
		return type;
	}
}

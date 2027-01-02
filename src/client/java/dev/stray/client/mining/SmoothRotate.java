package dev.stray.client.mining;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Timed ease-in-out look, same path as Noamm9 {@code rotateSmoothly}:
 * cubic ease, shortest-path yaw, lerp pitch, then a GCD snap like mouse steps.
 */
public final class SmoothRotate {
	public record Rotation(float yaw, float pitch) {
	}

	private SmoothRotate() {
	}

	public static float normalizeYaw(float yaw) {
		return Mth.wrapDegrees(yaw);
	}

	public static float normalizePitch(float pitch) {
		return Mth.clamp(pitch, -90f, 90f);
	}

	public static Rotation to(Vec3 from, Vec3 target) {
		double dx = target.x - from.x;
		double dy = target.y - from.y;
		double dz = target.z - from.z;
		double horiz = Math.sqrt(dx * dx + dz * dz);
		float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
		float pitch = (float) (-(Mth.atan2(dy, horiz) * Mth.RAD_TO_DEG));
		return new Rotation(normalizeYaw(yaw), normalizePitch(pitch));
	}

	public static void apply(LocalPlayer player, float yaw, float pitch) {
		float lastYaw = player.getYRot();
		float lastPitch = player.getXRot();
		double factor = Minecraft.getInstance().options.sensitivity().get() * 0.6 + 0.2;
		double gcd = Math.max(1.0E-4, factor * factor * factor * 1.2);
		float dyaw = normalizeYaw(lastYaw + normalizeYaw(yaw - lastYaw) - lastYaw);
		float dpitch = lastPitch + normalizePitch(pitch - lastPitch) - lastPitch;
		dyaw -= (float) (dyaw % gcd);
		dpitch -= (float) (dpitch % gcd);
		yaw = lastYaw + dyaw;
		pitch = normalizePitch(lastPitch + dpitch);
		player.setYRot(yaw);
		player.setXRot(pitch);
		player.setYHeadRot(yaw);
		player.setYBodyRot(yaw);
		player.forceSetRotation(yaw, false, pitch, false);
	}
}

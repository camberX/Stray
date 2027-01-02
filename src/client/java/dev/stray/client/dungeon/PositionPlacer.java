package dev.stray.client.dungeon;

import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.editor.WorldEditor;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.movement.Freecam;
import dev.stray.client.ui.PositionsScreen;
import dev.stray.client.visual.SkyEditor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Places a position in the world: fly with freecam, left click two corners, scroll sets how high
 * the box is. Started from the Positions menu, which opens again when the box is done.
 */
public final class PositionPlacer {
	private static final int MAX_HEIGHT = 40;

	private static boolean active;
	private static boolean hadFreecam;
	private static ClientLevel level;
	/** The position getting a new box, or null for a new one. */
	private static PositionAlerts.Area target;
	private static BlockPos first;
	private static BlockPos aim;
	/** Blocks the box goes above its higher corner. */
	private static int height;
	private static boolean leftWas;
	private static boolean rightWas;
	private static int hudTicks;

	private PositionPlacer() {
	}

	public static boolean active() {
		return active;
	}

	/** Why placing can't start, or null once it has. */
	public static String start(PositionAlerts.Area area) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.level == null) {
			return "Join a world first.";
		}
		if (dev.stray.Edition.LEGIT && SkyblockLocation.inDungeon) {
			return "Not in a run: use \"Add here\", or place it outside a dungeon.";
		}
		if (WorldEditor.active() || SkyEditor.active()) {
			return "Close the other editor first.";
		}
		client.gui.setScreen(null);
		hadFreecam = Freecam.active();
		if (!hadFreecam) {
			Freecam.enable();
		}
		if (!Freecam.active()) {
			return "Freecam couldn't start here.";
		}
		active = true;
		level = client.level;
		target = area;
		first = null;
		aim = null;
		height = 2;
		// The click on the menu's button must not count as the first corner.
		leftWas = true;
		rightWas = true;
		hudTicks = 0;
		return null;
	}

	private static void stop(Minecraft client) {
		active = false;
		level = null;
		target = null;
		first = null;
		aim = null;
		if (!hadFreecam && Freecam.active()) {
			Freecam.disable();
		}
		client.gui.hud.setOverlayMessage(Component.empty(), false);
	}

	/** Scroll after the first corner: the height. Before it, freecam keeps it for the flight speed. */
	public static boolean scroll(double amount) {
		if (!active || first == null || amount == 0) {
			return false;
		}
		height = Math.clamp(height + (amount > 0 ? 1 : -1), 0, MAX_HEIGHT);
		hudTicks = 0;
		return true;
	}

	/** World changes and freecam being turned off end it. */
	public static void tick(Minecraft client) {
		if (active && (client.level != level || client.player == null || !Freecam.active())) {
			stop(client);
		}
	}

	/** Freecam's key pass, with the clicks already taken from the player. */
	public static void onInput(Minecraft client) {
		if (!active) {
			return;
		}
		boolean left = MouseButtons.down(InputConstants.MOUSE_BUTTON_LEFT);
		boolean right = MouseButtons.down(InputConstants.MOUSE_BUTTON_RIGHT);
		boolean leftPress = left && !leftWas;
		boolean rightPress = right && !rightWas;
		leftWas = left;
		rightWas = right;
		if (client.gui.screen() != null) {
			return;
		}
		BlockHitResult hit = SkyEditor.aimed(client);
		// The free block in front of the face you aim at: on a floor that's where feet are.
		aim = hit == null ? null : hit.getBlockPos().relative(hit.getDirection());
		if (rightPress) {
			if (first != null) {
				first = null;
				hudTicks = 0;
			} else {
				PositionAlerts.Area area = target;
				stop(client);
				client.gui.setScreen(area == null ? new PositionsScreen(null) : PositionsScreen.edit(area));
				return;
			}
		}
		if (leftPress && aim != null) {
			if (first == null) {
				first = aim;
				hudTicks = 0;
			} else {
				finish(client);
				return;
			}
		}
		if (hudTicks-- <= 0) {
			hudTicks = 10;
			String step = aim == null ? "§caim at a block" : first == null ? "§fleft click the first corner §7· right click: back"
				: "§fleft click the opposite corner §7· scroll: height §f" + boxHeight() + " §7· right click: redo";
			client.gui.hud.setOverlayMessage(Component.literal("§ePosition §7· " + step), false);
		}
	}

	private static int boxHeight() {
		return aim == null || first == null ? height + 1 : Math.abs(aim.getY() - first.getY()) + height + 1;
	}

	private static void finish(Minecraft client) {
		PositionAlerts.Area area = target;
		if (area == null) {
			area = new PositionAlerts.Area();
			area.floor = PositionAlerts.floor();
			StrayConfig.get().positionAreas.add(area);
		}
		area.from = text(first.getX(), Math.min(first.getY(), aim.getY()), first.getZ());
		area.to = text(aim.getX(), Math.max(first.getY(), aim.getY()) + height, aim.getZ());
		StrayConfig.get().save();
		stop(client);
		client.gui.setScreen(PositionsScreen.edit(area));
	}

	static String text(int x, int y, int z) {
		return x + " " + y + " " + z;
	}

	/** The box being marked (called with the other areas' drawing). */
	static void draw() {
		if (!active || aim == null) {
			return;
		}
		BlockPos a = first == null ? aim : first;
		int top = first == null ? 0 : height;
		AABB box = new AABB(Math.min(a.getX(), aim.getX()), Math.min(a.getY(), aim.getY()), Math.min(a.getZ(), aim.getZ()),
			Math.max(a.getX(), aim.getX()) + 1, Math.max(a.getY(), aim.getY()) + top + 1, Math.max(a.getZ(), aim.getZ()) + 1).inflate(0.01);
		Gizmos.cuboid(box, GizmoStyle.strokeAndFill(0xFFFFFFFF, 2.5f, 0x40FFFFFF));
	}
}

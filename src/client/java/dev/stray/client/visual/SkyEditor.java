package dev.stray.client.visual;

import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.editor.WorldEditor;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.movement.Freecam;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;

/**
 * Sky painter for Space Roof ({@code /stray debug dev roof edit}): fly with freecam and aim at
 * a ceiling. The sky layer goes at the height of what you aim at (scroll moves it up or down a
 * block) over the whole floor plan of the room you aim into; its outline shows before you
 * click. Left click places it, right click removes the layer under the crosshair, middle click
 * resets the height shift, Z undoes.
 *
 * <p>C switches to carving: two left clicks on blocks mark the corners of a box where no sky
 * goes (scroll stretches it up or down from the second corner), right click removes the carved
 * box you aim into.
 */
public final class SkyEditor {
	private static final double REACH = 96.0;
	private static final int MAX_SHIFT = 12;
	private static final int UNDO_MAX = 64;

	/** Carving mode (C), its first corner and that corner's room, and what's drawn: the room's carved boxes and the one being marked. */
	private static boolean carving;
	private static BlockPos carveStart;
	private static String carveRoom;
	private static List<int[]> shownCarves = List.of();
	private static int[] previewCarve;

	private static boolean active;
	/** Freecam was already on when the painter started (then it stays on afterwards). */
	private static boolean hadFreecam;
	private static ClientLevel level;
	/** Blocks added to the aimed height. */
	private static int shift;
	private static final Deque<Runnable> UNDO = new ArrayDeque<>();
	private static final Key LEFT = new Key();
	private static final Key RIGHT = new Key();
	private static final Key MIDDLE = new Key();
	private static final Key UNDO_KEY = new Key();
	private static final Key CARVE = new Key();
	private static int hudTicks;

	/** The previewed fill: its start, height and cells, and the edge cells drawn as its outline. */
	private static int previewX = Integer.MIN_VALUE;
	private static int previewZ;
	private static int previewY;
	private static Set<Long> preview = Set.of();
	private static List<Long> previewEdge = List.of();

	/** A button or key, to notice when it goes down. */
	private static final class Key {
		private boolean was;

		boolean pressed(boolean down) {
			boolean press = down && !was;
			was = down;
			return press;
		}
	}

	private SkyEditor() {
	}

	public static void init() {
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
			if (!active) {
				return;
			}
			GizmoStyle carved = GizmoStyle.strokeAndFill(carving ? 0xFFFF5A6E : 0x80FF5A6E, 1.5f, carving ? 0x24FF5A6E : 0x10FF5A6E);
			for (int[] b : shownCarves) {
				cuboid(b, 0.02, carved);
			}
			if (previewCarve != null) {
				cuboid(previewCarve, 0.03, GizmoStyle.strokeAndFill(0xFFFF8A9A, 2f, 0x40FF5A6E));
			}
			if (carving || previewEdge.isEmpty()) {
				return;
			}
			GizmoStyle style = GizmoStyle.strokeAndFill(0xFFB9A8FF, 1.5f, 0x30B9A8FF);
			double y = previewY;
			for (long cell : previewEdge) {
				int x = SpaceRoof.x(cell);
				int z = SpaceRoof.z(cell);
				Gizmos.cuboid(new AABB(x, y - 0.03, z, x + 1, y - 0.01, z + 1), style);
			}
		});
	}

	/** A box of blocks, drawn {@code grow} bigger all round. */
	private static void cuboid(int[] b, double grow, GizmoStyle style) {
		double end = 1 + grow;
		Gizmos.cuboid(new AABB(b[0] - grow, b[1] - grow, b[2] - grow, b[3] + end, b[4] + end, b[5] + end), style);
	}

	public static boolean active() {
		return active;
	}

	/** {@code /stray debug dev roof edit}. */
	public static String toggle(Minecraft client) {
		if (active) {
			stop(client);
			return "sky painter off.";
		}
		if (client.player == null || client.level == null) {
			return "not in a world.";
		}
		if (WorldEditor.active()) {
			return "close the World editor first.";
		}
		SpaceRoof.turnOn();
		hadFreecam = Freecam.active();
		if (!hadFreecam) {
			Freecam.enable();
		}
		if (!Freecam.active()) {
			return "freecam couldn't start here.";
		}
		active = true;
		level = client.level;
		shift = 0;
		carving = false;
		UNDO.clear();
		clearShown();
		hudTicks = 0;
		return "sky painter on. Aim at a ceiling: left click places the sky there, right click removes it, scroll moves the height, Z undo, C carves out boxes with no sky. Run it again to stop.";
	}

	private static void stop(Minecraft client) {
		active = false;
		clearShown();
		if (!hadFreecam && Freecam.active()) {
			Freecam.disable();
		}
		if (client.gui != null) {
			client.gui.hud.setOverlayMessage(Component.empty(), false);
		}
	}

	private static void clearShown() {
		clearPreview();
		carveStart = null;
		previewCarve = null;
		shownCarves = List.of();
	}

	private static void clearPreview() {
		previewX = Integer.MIN_VALUE;
		preview = Set.of();
		previewEdge = List.of();
	}

	/** Scroll while painting: the layer's height. */
	public static boolean scroll(double amount) {
		if (!active || amount == 0) {
			return false;
		}
		shift = Math.clamp(shift + (amount > 0 ? 1 : -1), -MAX_SHIFT, MAX_SHIFT);
		hudTicks = 0;
		return true;
	}

	/** Freecam's key pass (tick start): preview, place, remove and undo from the real mouse and keys. */
	public static void onInput(Minecraft client, int picks) {
		if (!active) {
			return;
		}
		if (client.level != level || client.player == null || !Freecam.active()) {
			stop(client);
			return;
		}
		boolean leftPress = LEFT.pressed(MouseButtons.down(InputConstants.MOUSE_BUTTON_LEFT));
		boolean rightPress = RIGHT.pressed(MouseButtons.down(InputConstants.MOUSE_BUTTON_RIGHT));
		boolean middlePress = MIDDLE.pressed(MouseButtons.down(InputConstants.MOUSE_BUTTON_MIDDLE) || picks > 0);
		boolean undoPress = UNDO_KEY.pressed(InputConstants.isKeyDown(InputConstants.KEY_Z));
		boolean carvePress = CARVE.pressed(InputConstants.isKeyDown(InputConstants.KEY_C));
		if (client.gui.screen() != null) {
			return;
		}
		if (carvePress) {
			carving = !carving;
			carveStart = null;
			shift = 0;
			hudTicks = 0;
		}
		BlockHitResult hit = aimed(client);
		String room = null;
		int x = 0;
		int z = 0;
		int y = 0;
		if (hit != null) {
			BlockPos pos = hit.getBlockPos();
			// Aiming at an underside: the layer goes right under it. Anything else: on top of it.
			y = (hit.getDirection() == Direction.DOWN ? pos.getY() : pos.getY() + 1) + shift;
			BlockPos air = hit.getDirection() == Direction.DOWN || hit.getDirection() == Direction.UP ? pos : pos.relative(hit.getDirection());
			x = air.getX();
			z = air.getZ();
			// The boss room part you aim into (on F7 its phase or P3 section, by the block under the layer).
			room = carving ? SpaceRoof.bossRoom(pos.getX(), pos.getY() + shift, pos.getZ()) : SpaceRoof.bossRoom(x, y - 1, z);
			shownCarves = room == null ? List.of() : SpaceRoof.carves(room);
			if (!carving && (x != previewX || z != previewZ || y != previewY)) {
				previewX = x;
				previewZ = z;
				previewY = y;
				preview = room == null ? Set.of() : SpaceRoof.fill(client.level, room, x, z, y);
				previewEdge = edge(preview);
			}
		} else {
			clearPreview();
		}
		if (carving) {
			carve(client, hit, room, leftPress, rightPress, middlePress);
		} else {
			previewCarve = null;
		}
		if (middlePress) {
			shift = 0;
			hudTicks = 0;
		}
		if (carving) {
			if (undoPress) {
				undo();
			}
			return;
		}
		if (room != null && leftPress && !preview.isEmpty()) {
			String into = room;
			SpaceRoof.Sheet added = SpaceRoof.add(room, y, preview);
			push(() -> SpaceRoof.remove(into, added));
		}
		if (room != null && rightPress && hit != null) {
			// The nearest layer under the crosshair, whichever part it belongs to.
			SpaceRoof.Owned under = SpaceRoof.layerAt(x, z, y);
			if (under != null) {
				SpaceRoof.remove(under.room(), under.sheet());
				push(() -> SpaceRoof.restore(under.room(), List.of(under.sheet())));
				client.gui.hud.setOverlayMessage(Component.literal("§bSky painter §7· removed a layer at height §f" + under.sheet().y() + " §7from §f" + under.room()), false);
				hudTicks = 40;
			}
		}
		if (undoPress) {
			undo();
		}
		if (hudTicks-- <= 0) {
			hudTicks = 10;
			String where = hit == null ? "§7aim at a ceiling" : room == null ? "§cnot in the boss room or Dungeon Hub (/stray debug dev roof boss 7 or hub)" : "§f" + room;
			client.gui.hud.setOverlayMessage(Component.literal("§bSky painter §7· " + where + " §7· height §f" + y + (shift != 0 ? " §7(" + (shift > 0 ? "+" : "") + shift + ")" : "")
				+ " §7· left place · right remove · scroll height · Z undo · C carve"), false);
		}
	}

	private static void undo() {
		Runnable last = UNDO.poll();
		if (last != null) {
			last.run();
		}
	}

	/**
	 * Carving: the aimed block is a corner (moved up or down by scroll). First left click fixes
	 * the first corner, the second carves the box; right click removes the carved box aimed into.
	 */
	private static void carve(Minecraft client, BlockHitResult hit, String room, boolean leftPress, boolean rightPress, boolean middlePress) {
		if (middlePress) {
			carveStart = null;
		}
		if (hit == null) {
			previewCarve = carveStart == null ? null : SpaceRoof.box(carveStart, carveStart);
		} else {
			BlockPos corner = hit.getBlockPos().offset(0, shift, 0);
			previewCarve = SpaceRoof.box(carveStart == null ? corner : carveStart, corner);
			if (leftPress) {
				if (carveStart == null) {
					if (room != null) {
						carveStart = corner;
						carveRoom = room;
						shift = 0;
					}
				} else {
					String into = carveRoom;
					int[] added = SpaceRoof.addCarve(into, carveStart, corner);
					push(() -> SpaceRoof.removeCarve(into, added));
					carveStart = null;
					shift = 0;
				}
			}
			if (rightPress && room != null && carveStart == null) {
				BlockPos pos = hit.getBlockPos();
				int[] aimed = SpaceRoof.carveAt(room, pos);
				int[] found = aimed != null ? aimed : SpaceRoof.carveAt(room, pos.relative(hit.getDirection()));
				if (found != null) {
					SpaceRoof.removeCarve(room, found);
					push(() -> SpaceRoof.restoreCarve(room, found));
				}
			}
		}
		if (hudTicks-- <= 0) {
			hudTicks = 10;
			String where = room == null ? "§cnot in the boss room or Dungeon Hub" : "§f" + room;
			String step = carveStart == null ? "left first corner" : "left second corner · middle cancel";
			client.gui.hud.setOverlayMessage(Component.literal("§cCarving §7· " + where + " §7· " + step + " · right remove box · scroll up/down"
				+ (shift != 0 ? " §f(" + (shift > 0 ? "+" : "") + shift + ")" : "") + " §7· Z undo · C back to sky"), false);
		}
	}

	private static void push(Runnable undo) {
		UNDO.push(undo);
		while (UNDO.size() > UNDO_MAX) {
			UNDO.removeLast();
		}
	}

	/** The fill's border cells (a neighbour outside it), as its outline. */
	private static List<Long> edge(Set<Long> cells) {
		List<Long> out = new ArrayList<>();
		for (long cell : cells) {
			int x = SpaceRoof.x(cell);
			int z = SpaceRoof.z(cell);
			if (!cells.contains(SpaceRoof.key(x + 1, z)) || !cells.contains(SpaceRoof.key(x - 1, z))
				|| !cells.contains(SpaceRoof.key(x, z + 1)) || !cells.contains(SpaceRoof.key(x, z - 1))) {
				out.add(cell);
			}
		}
		return out;
	}

	/** The block under the crosshair, from the freecam; passes through barriers and other invisible blocks. */
	public static BlockHitResult aimed(Minecraft client) {
		Vec3 look = Freecam.look();
		Vec3 from = Freecam.position(1.0f);
		Vec3 to = from.add(look.scale(REACH));
		for (int tries = 0; tries < 64; tries++) {
			BlockHitResult hit = client.level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, CollisionContext.empty()));
			if (hit.getType() != HitResult.Type.BLOCK) {
				return null;
			}
			if (!SpaceRoof.invisible(client.level.getBlockState(hit.getBlockPos()))) {
				return hit;
			}
			// Carry on from just past the invisible block.
			from = hit.getLocation().add(look.scale(0.02));
			while (BlockPos.containing(from).equals(hit.getBlockPos())) {
				from = from.add(look.scale(0.05));
			}
		}
		return null;
	}
}

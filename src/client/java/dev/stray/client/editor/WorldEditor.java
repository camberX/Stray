package dev.stray.client.editor;

import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.mixin.CameraAccessor;
import dev.stray.client.mixin.ProjectionAccessor;
import dev.stray.client.movement.Freecam;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Vector3fc;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * World editor: a Blender-style workspace around a free-flying camera. Everything it does goes
 * through {@link GhostBlocks}, so it only ever exists on your screen.
 *
 * <p>Controls (the cursor stays free, like in Blender's viewport):
 * <ul>
 * <li>hold right mouse in the viewport to look around; WASD / Space / Shift fly at any time;</li>
 * <li>left mouse uses the active tool on the block under the cursor, Ctrl+left does the
 * opposite (remove / erase), middle mouse picks a block into the palette;</li>
 * <li>B Build, V Select, P Paint, G Replace all; 1-9 palette; Ctrl+Z / Ctrl+Y undo / redo.</li>
 * </ul>
 */
public final class WorldEditor {
	public enum Tool {
		BUILD("Build", "B", InputConstants.KEY_B,
			"LMB place · Ctrl LMB remove · MMB pick · RMB look · WASD fly · Ctrl Z undo",
			null,
			"Place", "LMB", "Remove", "Ctrl LMB", "Delete hovered", "X", "Pick block", "MMB"),
		SWAP("Replace", "E", InputConstants.KEY_E,
			"LMB replace hovered block · Ctrl LMB show the real block · hold to drag · MMB pick",
			"The block under the cursor becomes the palette block. Hold to drag across blocks.",
			"Replace block", "LMB", "Show real block", "Ctrl LMB", "Pick block", "MMB"),
		SELECT("Select", "V", InputConstants.KEY_V,
			"LMB drag select · F fill · R replace · X delete · Alt X restore · C deselect",
			null,
			"Drag a box", "LMB", "Extend", "Shift LMB", "Deselect", "C"),
		WAND("Magic wand", "M", InputConstants.KEY_M,
			"LMB connected blocks · Ctrl LMB every block of that type · Shift adds · F fill · R replace · X delete",
			"Selects blocks of the clicked type. Then Fill, Replace or Delete them.",
			"Connected", "LMB", "Every one", "Ctrl LMB", "Add to it", "Shift LMB"),
		PAINT("Paint", "P", InputConstants.KEY_P,
			"LMB paint · Ctrl LMB erase · [ ] brush · RMB look · WASD fly",
			null,
			"Paint", "LMB", "Erase", "Ctrl LMB", "Size", "[ ]"),
		REPLACE("Replace all", "G", InputConstants.KEY_G,
			"LMB replace every block of that type · Ctrl LMB undo it · RMB look",
			"Every block of the clicked type becomes the palette block, also in chunks that load later.",
			"Replace type", "LMB", "Undo a rule", "Ctrl LMB");

		final String label;
		final String keyLabel;
		final int key;
		/** The status bar line. */
		final String hint;
		/** What the tool does, shown under its keys, or null when they say enough. */
		final String help;
		/** Pairs of an action and its key or button. */
		final String[] keys;

		Tool(String label, String keyLabel, int key, String hint, String help, String... keys) {
			this.label = label;
			this.keyLabel = keyLabel;
			this.key = key;
			this.hint = hint;
			this.help = help;
			this.keys = keys;
		}
	}

	public static final int SLOTS = 9;
	/** Biggest number of blocks one fill / replace / clear may touch. */
	public static final int MAX_OP = 262_144;
	public static final int MAX_BRUSH = 8;
	private static final double REACH = 192.0;
	private static final int HISTORY = 64;
	private static final BlockState AIR = Blocks.AIR.defaultBlockState();
	private static final String[] DEFAULT_PALETTE = {
		"minecraft:stone", "minecraft:stone_bricks", "minecraft:oak_planks", "minecraft:glass", "minecraft:white_concrete",
		"minecraft:black_concrete", "minecraft:grass_block", "minecraft:sea_lantern", "minecraft:air"
	};

	private static boolean active;
	private static Tool tool = Tool.BUILD;
	private static int slot;
	private static final BlockState[] PALETTE = new BlockState[SLOTS];
	private static boolean paletteLoaded;
	private static BlockPos cornerA;
	private static BlockPos cornerB;
	/** Magic wand selection: exact positions (instead of the box). */
	private static LongOpenHashSet mask;
	/** The wand selection's outline: joined outside faces and edges. */
	private static SelectionMesh maskMesh = new SelectionMesh();
	private static BlockHitResult hover;
	private static final Deque<Op> UNDO = new ArrayDeque<>();
	private static final Deque<Op> REDO = new ArrayDeque<>();
	/** The edit a held mouse button is adding to, so a whole stroke undoes at once. */
	private static Op stroke;
	private static int holdTicks;
	private static String status = "";
	private static long statusUntil;

	/** Right mouse held: the mouse is grabbed and turns the camera, the workspace is hidden from input. */
	private static boolean looking;
	/** Left mouse held in the viewport, and whether Ctrl was down when it was pressed. */
	private static boolean leftHeld;
	private static boolean leftCtrl;
	private static boolean selectDragging;
	private static boolean overViewport;

	private WorldEditor() {
	}

	public static void init() {
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> emitGizmos());
		// Survival bits (hotbar, hearts, xp, effects, scoreboard...) would poke out between the
		// workspace windows; hidden while editing.
		for (Identifier id : List.of(
			VanillaHudElements.HOTBAR,
			VanillaHudElements.ARMOR_BAR,
			VanillaHudElements.HEALTH_BAR,
			VanillaHudElements.FOOD_BAR,
			VanillaHudElements.AIR_BAR,
			VanillaHudElements.MOUNT_HEALTH,
			VanillaHudElements.INFO_BAR,
			VanillaHudElements.EXPERIENCE_LEVEL,
			VanillaHudElements.HELD_ITEM_TOOLTIP,
			VanillaHudElements.MOB_EFFECTS,
			VanillaHudElements.SCOREBOARD,
			VanillaHudElements.OVERLAY_MESSAGE,
			VanillaHudElements.CROSSHAIR
		)) {
			HudElementRegistry.replaceElement(id, original -> (graphics, delta) -> {
				// The cursor aims in the workspace; the crosshair only matters while looking around.
				if (!active || looking && id == VanillaHudElements.CROSSHAIR) {
					original.extractRenderState(graphics, delta);
				}
			});
		}
	}

	public static boolean active() {
		return active;
	}

	public static boolean looking() {
		return looking;
	}

	public static void toggle() {
		if (active) {
			disable();
		} else {
			enable();
		}
	}

	public static void enable() {
		Minecraft client = Minecraft.getInstance();
		if (active || client.player == null || client.level == null) {
			return;
		}
		loadPalette();
		Freecam.enable();
		if (!Freecam.active()) {
			return;
		}
		active = true;
		openWorkspace();
		say(GhostBlocks.ready() ? "Hold right mouse to look around · WASD to fly" : "Finding out where you are...");
	}

	public static void disable() {
		if (!active) {
			return;
		}
		active = false;
		looking = false;
		leftHeld = false;
		finishStroke();
		hover = null;
		GhostBlocks.saveNow();
		Minecraft client = Minecraft.getInstance();
		if (client.gui.screen() instanceof EditorScreen) {
			client.gui.setScreen(null);
		}
		Freecam.disable();
	}

	private static void openWorkspace() {
		Minecraft client = Minecraft.getInstance();
		if (!(client.gui.screen() instanceof EditorScreen)) {
			client.gui.setScreen(EditorScreen.get());
		}
	}

	// ------------------------------------------------------------------ input from the workspace

	/** Whether the cursor is over the viewport, set whenever it moved. */
	public static void overViewport(boolean over) {
		overViewport = over;
	}

	/** A mouse button went down over the viewport. */
	public static void viewportPress(int which, boolean ctrl, boolean shift) {
		if (!active) {
			return;
		}
		if (which == 1) {
			beginLook();
			return;
		}
		updateHover(Minecraft.getInstance(), 1.0f);
		if (which == 2) {
			pick();
			return;
		}
		if (!ready()) {
			return;
		}
		leftHeld = true;
		leftCtrl = ctrl;
		holdTicks = 0;
		finishStroke();
		if (hover == null) {
			return;
		}
		switch (tool) {
			case BUILD -> build();
			case SWAP -> swap();
			case PAINT -> paint();
			case REPLACE -> replaceAll();
			case WAND -> wand(shift);
			case SELECT -> {
				mask = null;
				cornerB = hover.getBlockPos();
				if (!shift || cornerA == null) {
					cornerA = cornerB;
				}
				selectDragging = true;
			}
		}
	}

	/** False, with a message, while the place isn't known yet. */
	private static boolean ready() {
		if (!GhostBlocks.ready()) {
			say("Still finding out where you are...");
		}
		return GhostBlocks.ready();
	}

	/**
	 * The workspace closed (to look around) or another action took over: a selection drag keeps
	 * going while the left button is held, so you can turn and fly mid-drag (the far corner then
	 * follows the crosshair). Anything else lets go.
	 */
	public static void viewportPause() {
		if (!selectDragging || !leftHeld) {
			viewportRelease();
		}
	}

	public static void viewportRelease() {
		if (!leftHeld) {
			return;
		}
		leftHeld = false;
		finishStroke();
		if (selectDragging) {
			selectDragging = false;
			if (hasSelection()) {
				say("Selected " + selectionText());
			}
		}
	}

	/** Hold right mouse: grab the mouse so it turns the camera, until the button is let go. */
	private static void beginLook() {
		looking = true;
		viewportPause();
		Minecraft.getInstance().mouseHandler.grabMouse();
	}

	/** Every frame while the editor is on. */
	public static void frame(Minecraft client) {
		if (active && looking && !MouseButtons.down(InputConstants.MOUSE_BUTTON_RIGHT)) {
			looking = false;
			if (client.gui.screen() == null) {
				openWorkspace();
			}
		}
	}

	/** Inventory and hotbar keys vanilla would handle while looking around: kept from it. */
	public static void onInput(Options options) {
		Freecam.swallow(options.keyInventory);
		Freecam.swallow(options.keyDrop);
		Freecam.swallow(options.keySwapOffhand);
		Freecam.swallow(options.keySocialInteractions);
		Freecam.swallow(options.keySaveHotbarActivator);
		Freecam.swallow(options.keyLoadHotbarActivator);
		for (int i = 0; i < options.keyHotbarSlots.length; i++) {
			if (Freecam.drain(options.keyHotbarSlots[i]) > 0) {
				slot = i;
			}
		}
	}

	/** A key pressed in the workspace (not in a text field). */
	public static void key(int key, boolean ctrl, boolean shift, boolean alt) {
		if (ctrl) {
			if (key == InputConstants.KEY_Y || key == InputConstants.KEY_Z && shift) {
				redo();
			} else if (key == InputConstants.KEY_Z) {
				undo();
			}
			return;
		}
		for (Tool each : Tool.values()) {
			if (key == each.key) {
				setTool(each);
				return;
			}
		}
		if (key >= InputConstants.KEY_1 && key <= InputConstants.KEY_9) {
			slot = key - InputConstants.KEY_1;
			return;
		}
		Minecraft client = Minecraft.getInstance();
		switch (key) {
			case InputConstants.KEY_LBRACKET -> brush(-1);
			case InputConstants.KEY_RBRACKET -> brush(1);
			case InputConstants.KEY_H -> {
				GhostBlocks.setShown(!StrayConfig.get().editorShowEdits);
				say(StrayConfig.get().editorShowEdits ? "Edits shown" : "Edits hidden");
			}
			case InputConstants.KEY_T -> client.gui.openChatScreen(ChatComponent.ChatMethod.MESSAGE);
			case InputConstants.KEY_SLASH -> client.gui.openChatScreen(ChatComponent.ChatMethod.COMMAND);
			case InputConstants.KEY_F -> fillSelection(palette());
			case InputConstants.KEY_R -> replaceInSelection();
			case InputConstants.KEY_X, InputConstants.KEY_DELETE -> {
				if (alt) {
					fillSelection(null);
				} else if (tool == Tool.SELECT || hasSelection() && tool != Tool.BUILD) {
					fillSelection(AIR);
				} else if (hover != null && GhostBlocks.ready()) {
					finishStroke();
					apply(strokeOp(), hover.getBlockPos(), AIR);
					finishStroke();
				}
			}
			case InputConstants.KEY_A, InputConstants.KEY_C -> {
				if (alt || key == InputConstants.KEY_C) {
					clearSelection();
					say("Deselected");
				}
			}
			default -> {
			}
		}
	}

	/** End of client tick: keeps the workspace open, repeats held clicks. */
	public static void tick(Minecraft client) {
		if (!active) {
			return;
		}
		if (!Freecam.active() || client.player == null || client.level == null) {
			disable();
			return;
		}
		if (!looking && client.gui.screen() == null) {
			// Back from chat or the pause menu.
			openWorkspace();
		}
		if (leftHeld && !MouseButtons.down(InputConstants.MOUSE_BUTTON_LEFT)) {
			viewportRelease();
		}
		if (leftHeld && client.gui.screen() instanceof EditorScreen && ++holdTicks > 5 && holdTicks % 2 == 0) {
			updateHover(client, 1.0f);
			if (hover == null) {
				return;
			}
			switch (tool) {
				case BUILD -> build();
				case SWAP -> swap();
				case PAINT -> paint();
				default -> {
				}
			}
		}
	}

	/** Mouse wheel over the viewport: move the camera along the view (Ctrl: brush size). */
	public static void viewportScroll(double amount, boolean ctrl) {
		if (ctrl) {
			brush(amount > 0 ? 1 : -1);
			return;
		}
		Freecam.glide(Freecam.look().scale(Math.signum(amount) * Math.max(1.0, Freecam.speed() * 3.0)));
	}

	/** Scroll while looking around (no workspace): palette slot. */
	public static boolean scroll(double amount) {
		if (!active) {
			return false;
		}
		slot = Math.floorMod(slot + (amount > 0 ? -1 : 1), SLOTS);
		return true;
	}

	/** Removes the replace rule for {@code from} (undoable). */
	public static void removeRule(Block from) {
		List<GhostBlocks.Rule> before = List.copyOf(GhostBlocks.rules());
		GhostBlocks.removeRule(from);
		push(new Op().rules(before));
	}

	// ------------------------------------------------------------------ sharing

	/** Reads a build in the background (block configs can be tens of megabytes), then adds it to this place. */
	public static void importBuild(Supplier<GhostBlocks.Build> read, String from) {
		if (!ready()) {
			return;
		}
		String area = GhostBlocks.areaKey();
		say("Reading " + from + "...");
		CompletableFuture.supplyAsync(read).whenCompleteAsync((build, error) -> {
			if (!area.equals(GhostBlocks.areaKey())) {
				say("You changed places, nothing was imported");
				return;
			}
			importBuild(error == null ? build : null, from);
		}, Minecraft.getInstance());
	}

	/** Adds a shared build's blocks and rules to this place (one undo step). */
	public static void importBuild(GhostBlocks.Build build, String from) {
		if (build == null) {
			say("That isn't a Stray build or a block config");
			return;
		}
		if (!ready()) {
			return;
		}
		finishStroke();
		Op op = new Op();
		GhostBlocks.bulk(() -> {
			for (var entry : build.placed().long2ObjectEntrySet()) {
				apply(op, BlockPos.of(entry.getLongKey()), entry.getValue());
			}
		});
		List<GhostBlocks.Rule> before = List.copyOf(GhostBlocks.rules());
		boolean changed = false;
		for (GhostBlocks.Rule rule : build.rules()) {
			GhostBlocks.Rule current = GhostBlocks.ruleFor(rule.from);
			if (current == null || current.to != rule.to) {
				changed |= GhostBlocks.addRule(rule.from, rule.to);
			}
		}
		if (changed) {
			op.rules(before);
		}
		push(op);
		String origin = build.area().isEmpty() || build.area().equals(GhostBlocks.areaKey())
			? "" : " (made in " + EditArea.label(build.area()) + ")";
		say("Imported " + build.placed().size() + " blocks, " + build.rules().size() + " rules" + (from == null ? "" : " from " + from) + origin
			+ (build.skipped() == 0 ? "" : ", skipped " + build.skipped() + " unknown"));
	}

	public static void exportBuild() {
		Path file = GhostBlocks.exportFile();
		if (file == null) {
			say("Nothing to export here yet");
			return;
		}
		String code = GhostBlocks.shareCode();
		if (code != null) {
			Minecraft.getInstance().keyboardHandler.setClipboard(code);
		}
		say("Saved " + file.getFileName() + (code != null ? " · share code copied" : " (too big for a share code)"));
	}

	// ------------------------------------------------------------------ tools

	private static void build() {
		if (leftCtrl) {
			apply(strokeOp(), hover.getBlockPos(), AIR);
		} else {
			apply(strokeOp(), hover.getBlockPos().relative(hover.getDirection()), orient(palette(), hover));
		}
	}

	/** Replace: the hovered block becomes the palette block (Ctrl: shows the real block again). */
	private static void swap() {
		BlockPos pos = hover.getBlockPos();
		if (leftCtrl) {
			if (GhostBlocks.placedAt(pos) != null) {
				apply(strokeOp(), pos, null);
			}
			return;
		}
		BlockState shown = GhostBlocks.shown(pos);
		BlockState paint = palette();
		if (shown != paint) {
			apply(strokeOp(), pos, GhostBlocks.reshape(shown, paint));
		}
	}

	private static void paint() {
		BlockState paint = palette();
		int r = brushSize();
		BlockPos center = hover.getBlockPos();
		Op op = strokeOp();
		for (int dx = -r; dx <= r; dx++) {
			for (int dy = -r; dy <= r; dy++) {
				for (int dz = -r; dz <= r; dz++) {
					if (dx * dx + dy * dy + dz * dz > r * r + r) {
						continue;
					}
					BlockPos pos = center.offset(dx, dy, dz);
					BlockState shown = GhostBlocks.shown(pos);
					if (!shown.isAir() && (leftCtrl || shown != paint)) {
						apply(op, pos, leftCtrl ? AIR : GhostBlocks.reshape(shown, paint));
					}
				}
			}
		}
	}

	private static void replaceAll() {
		BlockState looked = GhostBlocks.shown(hover.getBlockPos());
		if (looked.isAir()) {
			return;
		}
		Block from = looked.getBlock();
		// Clicking a block that's already the result of a rule edits that rule instead.
		for (GhostBlocks.Rule rule : GhostBlocks.rules()) {
			if (rule.to.getBlock() == from) {
				from = rule.from;
				break;
			}
		}
		List<GhostBlocks.Rule> before = List.copyOf(GhostBlocks.rules());
		if (leftCtrl) {
			if (GhostBlocks.ruleFor(from) == null) {
				say("No replace rule for " + name(from.defaultBlockState()));
				return;
			}
			GhostBlocks.removeRule(from);
			push(new Op().rules(before));
			say(name(from.defaultBlockState()) + " is back to normal");
			return;
		}
		BlockState to = palette();
		if (from == to.getBlock()) {
			say("Pick a different block in the palette first");
			return;
		}
		if (!GhostBlocks.addRule(from, to)) {
			say("That's the most replace rules one place can have");
			return;
		}
		push(new Op().rules(before));
		say("Every " + name(from.defaultBlockState()) + " is now " + name(to));
	}

	// ------------------------------------------------------------------ selection actions

	public static boolean hasSelection() {
		return mask != null || cornerA != null;
	}

	public static long selectionVolume() {
		if (mask != null) {
			return mask.size();
		}
		if (cornerA == null) {
			return 0;
		}
		BoundingBox box = selectionBox();
		return (long) box.getXSpan() * box.getYSpan() * box.getZSpan();
	}

	private static BoundingBox selectionBox() {
		return BoundingBox.fromCorners(cornerA, cornerB);
	}

	public static void clearSelection() {
		cornerA = null;
		cornerB = null;
		mask = null;
	}

	// ------------------------------------------------------------------ magic wand

	/** Selects the clicked block's connected blocks of the same type (Ctrl: every one around). Shift adds. */
	private static void wand(boolean add) {
		Block target = GhostBlocks.shown(hover.getBlockPos()).getBlock();
		if (target == Blocks.AIR) {
			return;
		}
		LongOpenHashSet found = leftCtrl ? allOfType(target) : connected(hover.getBlockPos(), target);
		boolean capped = found.size() >= MAX_OP;
		if (add && mask != null) {
			mask.addAll(found);
		} else {
			mask = found;
		}
		cornerA = null;
		cornerB = null;
		maskMesh = SelectionMesh.build(mask);
		if (mask.isEmpty()) {
			mask = null;
		}
		say((leftCtrl ? "Selected every " : "Selected ") + found.size() + " " + name(target.defaultBlockState())
			+ (capped ? " (limit reached)" : "") + (add ? " · " + mask.size() + " in total" : ""));
	}

	private static LongOpenHashSet connected(BlockPos start, Block target) {
		LongOpenHashSet seen = new LongOpenHashSet();
		LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
		seen.add(start.asLong());
		queue.enqueue(start.asLong());
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		Direction[] directions = Direction.values();
		while (!queue.isEmpty() && seen.size() < MAX_OP) {
			long pos = queue.dequeueLong();
			for (Direction direction : directions) {
				long next = BlockPos.offset(pos, direction);
				if (!seen.contains(next) && GhostBlocks.shown(cursor.set(next)).getBlock() == target) {
					seen.add(next);
					queue.enqueue(next);
					if (seen.size() >= MAX_OP) {
						break;
					}
				}
			}
		}
		return seen;
	}

	private static LongOpenHashSet allOfType(Block target) {
		LongOpenHashSet out = new LongOpenHashSet();
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		GhostBlocks.forEachLoaded(chunk -> {
			if (out.size() >= MAX_OP) {
				return;
			}
			var sections = chunk.getSections();
			int bx = chunk.getPos().x() << 4;
			int bz = chunk.getPos().z() << 4;
			for (int i = 0; i < sections.length && out.size() < MAX_OP; i++) {
				var section = sections[i];
				if (section == null || !section.maybeHas(state -> GhostBlocks.ruled(state.getBlock()) == target)) {
					continue;
				}
				int by = chunk.getSectionYFromSectionIndex(i) << 4;
				for (int y = 0; y < 16; y++) {
					for (int z = 0; z < 16; z++) {
						for (int x = 0; x < 16; x++) {
							BlockState real = section.getBlockState(x, y, z);
							if (GhostBlocks.ruled(real.getBlock()) != target) {
								continue;
							}
							cursor.set(bx + x, by + y, bz + z);
							if (GhostBlocks.shown(cursor, real).getBlock() == target && out.size() < MAX_OP) {
								out.add(cursor.asLong());
							}
						}
					}
				}
			}
		});
		// Placed blocks of that type (wherever the world has something else).
		GhostBlocks.forEachPlaced((pos, state) -> {
			if (state.getBlock() == target && out.size() < MAX_OP) {
				out.add(pos);
			}
		});
		return out;
	}

	/** Every block of the selection becomes {@code state}; null brings the server's blocks back. */
	public static void fillSelection(BlockState state) {
		if (!checkSelection()) {
			return;
		}
		Op op = new Op();
		forSelection(pos -> apply(op, pos, state));
		push(op);
		say((state == null ? "Restored " : state.isAir() ? "Cleared " : "Filled ") + op.size() + " blocks");
	}

	/** In the selection, the looked-at block's type (or every solid block) becomes the palette block. */
	public static void replaceInSelection() {
		if (!checkSelection()) {
			return;
		}
		BlockState looked = hover == null ? null : GhostBlocks.shown(hover.getBlockPos());
		Block target = looked == null || looked.isAir() ? null : looked.getBlock();
		BlockState paint = palette();
		Op op = new Op();
		forSelection(pos -> {
			BlockState shown = GhostBlocks.shown(pos);
			if (!shown.isAir() && (target == null || shown.getBlock() == target) && shown != paint) {
				apply(op, pos, GhostBlocks.reshape(shown, paint));
			}
		});
		push(op);
		say("Replaced " + op.size() + (target == null ? " blocks" : " " + name(target.defaultBlockState())));
	}

	private static boolean checkSelection() {
		if (!ready()) {
			return false;
		}
		if (!hasSelection()) {
			say("Select something first: drag with Select, or click with the Magic wand");
			return false;
		}
		if (selectionVolume() > MAX_OP) {
			say("Selection is too big (" + selectionVolume() + " blocks, max " + MAX_OP + ")");
			return false;
		}
		return true;
	}

	private static void forSelection(Consumer<BlockPos> action) {
		if (mask != null) {
			for (long pos : mask.toLongArray()) {
				action.accept(BlockPos.of(pos));
			}
			return;
		}
		BoundingBox box = selectionBox();
		for (int y = box.minY(); y <= box.maxY(); y++) {
			for (int z = box.minZ(); z <= box.maxZ(); z++) {
				for (int x = box.minX(); x <= box.maxX(); x++) {
					action.accept(new BlockPos(x, y, z));
				}
			}
		}
	}

	// ------------------------------------------------------------------ edits and history

	private static Op strokeOp() {
		if (stroke == null) {
			stroke = new Op();
		}
		return stroke;
	}

	private static void finishStroke() {
		if (stroke != null) {
			push(stroke);
			stroke = null;
		}
	}

	private static void apply(Op op, BlockPos pos, BlockState state) {
		BlockState before = GhostBlocks.placedAt(pos);
		if (before == state) {
			return;
		}
		if (!GhostBlocks.set(pos, state)) {
			say("This place is full: undo or restore some edits first");
			return;
		}
		op.record(pos.asLong(), before, state);
	}

	private static void push(Op op) {
		if (op.empty()) {
			return;
		}
		UNDO.push(op);
		while (UNDO.size() > HISTORY) {
			UNDO.removeLast();
		}
		REDO.clear();
	}

	public static void undo() {
		finishStroke();
		step(UNDO, REDO, false);
	}

	public static void redo() {
		step(REDO, UNDO, true);
	}

	private static void step(Deque<Op> from, Deque<Op> to, boolean redo) {
		Op op = from.poll();
		if (op == null) {
			say(redo ? "Nothing to redo" : "Nothing to undo");
			return;
		}
		GhostBlocks.bulk(() -> op.show(redo));
		to.push(op);
		say((redo ? "Redid " : "Undid ") + op.describe());
	}

	public static boolean canUndo() {
		return !UNDO.isEmpty() || stroke != null;
	}

	public static boolean canRedo() {
		return !REDO.isEmpty();
	}

	/** History belongs to one place; it's dropped when the edits switch to another. */
	public static void forgetHistory() {
		UNDO.clear();
		REDO.clear();
		stroke = null;
	}

	/** One undo step: block changes, or a change to the replace rules. */
	private static final class Op {
		private final Long2ObjectLinkedOpenHashMap<BlockState[]> blocks = new Long2ObjectLinkedOpenHashMap<>();
		private List<GhostBlocks.Rule> rulesBefore;
		private List<GhostBlocks.Rule> rulesAfter;

		/** Adds the rule change since {@code before}. */
		Op rules(List<GhostBlocks.Rule> before) {
			rulesBefore = before;
			rulesAfter = List.copyOf(GhostBlocks.rules());
			return this;
		}

		void record(long pos, BlockState before, BlockState after) {
			blocks.computeIfAbsent(pos, k -> new BlockState[] {before, after})[1] = after;
		}

		int size() {
			return blocks.size();
		}

		boolean empty() {
			return blocks.isEmpty() && rulesBefore == null;
		}

		/** Puts the state before or after this step back. */
		void show(boolean after) {
			List<GhostBlocks.Rule> rules = after ? rulesAfter : rulesBefore;
			if (rules != null) {
				GhostBlocks.replaceRules(rules);
			}
			for (var entry : blocks.long2ObjectEntrySet()) {
				GhostBlocks.set(BlockPos.of(entry.getLongKey()), entry.getValue()[after ? 1 : 0]);
			}
		}

		String describe() {
			if (rulesBefore != null) {
				return "replace rule change";
			}
			return blocks.size() == 1 ? "1 block" : blocks.size() + " blocks";
		}
	}

	// ------------------------------------------------------------------ palette

	private static void loadPalette() {
		if (paletteLoaded) {
			return;
		}
		paletteLoaded = true;
		List<String> saved = StrayConfig.get().editorPalette;
		for (int i = 0; i < SLOTS; i++) {
			BlockState state = saved != null && i < saved.size() ? GhostBlocks.parseState(saved.get(i)) : null;
			if (state == null) {
				state = GhostBlocks.parseState(DEFAULT_PALETTE[i]);
			}
			PALETTE[i] = state == null ? Blocks.STONE.defaultBlockState() : state;
		}
	}

	public static BlockState palette() {
		return paletteAt(slot);
	}

	public static BlockState paletteAt(int index) {
		loadPalette();
		return PALETTE[Math.floorMod(index, SLOTS)];
	}

	public static void setPalette(int index, BlockState state) {
		loadPalette();
		PALETTE[Math.floorMod(index, SLOTS)] = state;
		StrayConfig config = StrayConfig.get();
		List<String> out = new ArrayList<>();
		for (BlockState each : PALETTE) {
			out.add(GhostBlocks.describe(each));
		}
		config.editorPalette = out;
		config.save();
	}

	public static int slot() {
		return slot;
	}

	public static void setSlot(int index) {
		slot = Math.floorMod(index, SLOTS);
	}

	private static void pick() {
		if (hover == null) {
			return;
		}
		BlockState state = GhostBlocks.shown(hover.getBlockPos());
		if (state.isAir()) {
			return;
		}
		setPalette(slot, state);
		say("Picked " + name(state));
	}

	public static Tool tool() {
		return tool;
	}

	public static void setTool(Tool next) {
		if (next == tool) {
			return;
		}
		finishStroke();
		tool = next;
		say(next.label);
	}

	public static int brushSize() {
		return Math.max(0, Math.min(MAX_BRUSH, StrayConfig.get().editorBrush));
	}

	public static void brush(int delta) {
		StrayConfig config = StrayConfig.get();
		config.editorBrush = Math.max(0, Math.min(MAX_BRUSH, config.editorBrush + delta));
		config.save();
		say("Brush size " + (config.editorBrush * 2 + 1));
	}

	// ------------------------------------------------------------------ orienting placed blocks

	private static BlockState orient(BlockState state, BlockHitResult hit) {
		Direction face = hit.getDirection();
		if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
			state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.fromYRot(Freecam.yaw()).getOpposite());
		} else if (state.hasProperty(BlockStateProperties.FACING)) {
			state = state.setValue(BlockStateProperties.FACING, face);
		}
		if (state.hasProperty(BlockStateProperties.AXIS)) {
			state = state.setValue(BlockStateProperties.AXIS, face.getAxis());
		}
		boolean top = face == Direction.DOWN || face != Direction.UP && hit.getLocation().y - hit.getBlockPos().getY() > 0.5;
		if (state.hasProperty(BlockStateProperties.SLAB_TYPE) && state.getValue(BlockStateProperties.SLAB_TYPE) != SlabType.DOUBLE) {
			state = state.setValue(BlockStateProperties.SLAB_TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
		}
		if (state.hasProperty(BlockStateProperties.HALF)) {
			state = state.setValue(BlockStateProperties.HALF, top ? Half.TOP : Half.BOTTOM);
		}
		return state;
	}

	// ------------------------------------------------------------------ aiming and drawing

	/** Ray from the camera through the cursor (or the middle of the screen while looking around). */
	private static void updateHover(Minecraft client, float partial) {
		hover = null;
		if (client.level == null || !looking && !(overViewport && client.gui.screen() instanceof EditorScreen)) {
			return;
		}
		Camera camera = client.gameRenderer.mainCamera();
		Vec3 from = Freecam.position(partial);
		Vec3 dir = Freecam.look();
		if (!looking) {
			Vector3fc f = camera.forwardVector();
			Vector3fc u = camera.upVector();
			Vector3fc l = camera.leftVector();
			// The projection the world is really drawn with (Stray's aspect ratio option changes it).
			var projection = (ProjectionAccessor) ((CameraAccessor) camera).stray$projection();
			var window = client.getWindow();
			double fov = projection.stray$fov() > 0 ? projection.stray$fov() : camera.getFov();
			double aspect = projection.stray$height() > 0
				? projection.stray$width() / projection.stray$height()
				: window.getWidth() / (double) Math.max(1, window.getHeight());
			double t = Math.tan(Math.toRadians(fov) / 2.0);
			// Exact cursor position in the window (GUI coordinates are rounded to the GUI scale).
			double mx = client.mouseHandler.xpos() / Math.max(1, window.getScreenWidth());
			double my = client.mouseHandler.ypos() / Math.max(1, window.getScreenHeight());
			double sx = (2.0 * mx - 1.0) * t * aspect;
			double sy = (1.0 - 2.0 * my) * t;
			dir = new Vec3(
				f.x() - l.x() * sx + u.x() * sy,
				f.y() - l.y() * sx + u.y() * sy,
				f.z() - l.z() * sx + u.z() * sy
			).normalize();
		}
		Vec3 to = from.add(dir.scale(REACH));
		BlockHitResult hit = new GhostView(client.level).clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, CollisionContext.empty()));
		if (hit.getType() == HitResult.Type.BLOCK) {
			hover = hit.withPosition(hit.getBlockPos().immutable());
			if (selectDragging && leftHeld) {
				cornerB = hover.getBlockPos();
			}
		}
	}

	private static void emitGizmos() {
		Minecraft client = Minecraft.getInstance();
		if (!active || client.level == null) {
			return;
		}
		updateHover(client, client.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		if (mask != null) {
			for (int i = 0; i < Math.min(40_000, maskMesh.quads.size()); i++) {
				SelectionMesh.Quad quad = maskMesh.quads.get(i);
				Gizmos.rect(quad.a(), quad.b(), quad.c(), quad.d(), GizmoStyle.fill(0x2EF0A030)).setAlwaysOnTop();
			}
			for (int i = 0; i < Math.min(40_000, maskMesh.lines.size()); i++) {
				SelectionMesh.Line line = maskMesh.lines.get(i);
				Gizmos.line(line.from(), line.to(), 0xFFF0A030, 2.0f).setAlwaysOnTop();
			}
		} else if (hasSelection()) {
			box(AABB.of(selectionBox()).inflate(0.02), 0xFFF0A030, 2.4f, 0x18F0A030);
			cube(cornerA, 0xFFFFFFFF, 0x30FFFFFF);
			cube(cornerB, 0xFFFFD27A, 0x30FFD27A);
		}
		if (hover == null || looking) {
			return;
		}
		BlockPos at = hover.getBlockPos();
		boolean ctrl = EditorScreen.ctrlDown();
		switch (tool) {
			case BUILD -> {
				if (ctrl) {
					cube(at, 0xFFFF5A5A, 0x40FF5A5A);
				} else {
					cube(at, 0x90FFFFFF, 0x0CFFFFFF);
					cube(at.relative(hover.getDirection()), 0xFF6FA8FF, 0x336FA8FF);
				}
			}
			case PAINT -> {
				int color = ctrl ? 0xFFFF5A5A : 0xFFFFC857;
				box(new AABB(at).inflate(brushSize()), color, 1.8f, (color & 0xFFFFFF) | 0x14000000);
			}
			case REPLACE -> cube(at, ctrl ? 0xFFFF5A5A : 0xFFE070FF, ctrl ? 0x30FF5A5A : 0x30E070FF);
			case SELECT -> cube(at, 0xC0FFFFFF, 0x14FFFFFF);
			case WAND -> cube(at, 0xFFF0A030, 0x30F0A030);
			case SWAP -> cube(at, ctrl ? 0xFFFF5A5A : 0xFF6FA8FF, ctrl ? 0x30FF5A5A : 0x406FA8FF);
		}
	}

	private static void cube(BlockPos pos, int line, int fill) {
		box(new AABB(pos).inflate(0.01), line, 2.0f, fill);
	}

	private static void box(AABB box, int line, float width, int fill) {
		Gizmos.cuboid(box, GizmoStyle.strokeAndFill(line, width, fill)).setAlwaysOnTop();
	}

	public static BlockHitResult hover() {
		return hover;
	}

	// ------------------------------------------------------------------ text

	public static String status() {
		return System.currentTimeMillis() < statusUntil ? status : "";
	}

	public static void say(String text) {
		status = text;
		statusUntil = System.currentTimeMillis() + 2600;
	}

	public static String selectionText() {
		if (mask != null) {
			return mask.size() + " blocks";
		}
		if (cornerA == null) {
			return "none";
		}
		BoundingBox box = selectionBox();
		return box.getXSpan() + "×" + box.getYSpan() + "×" + box.getZSpan() + " (" + selectionVolume() + ")";
	}

	public static String name(BlockState state) {
		return state.getBlock().getName().getString();
	}

	/** Lowercase id path, e.g. "oak_planks". */
	public static String id(Block block) {
		return BuiltInRegistries.BLOCK.getKey(block).getPath();
	}
}

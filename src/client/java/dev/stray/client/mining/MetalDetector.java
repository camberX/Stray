package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.hud.StrayTitle;
import dev.stray.client.item.ItemIds;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.render.BoxWaypoints;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mines of Divan metal detector solver, after SoopyV2: the quartz stairs under a barrier give
 * the origin of the structure, then the TREASURE distance in the action bar is matched against
 * the known chest spots while you stand still. Only reads and draws.
 */
public final class MetalDetector {
	private static final Pattern TREASURE = Pattern.compile("TREASURE:\\s*([\\d.,]+)\\s*m", Pattern.CASE_INSENSITIVE);
	private static final Pattern FOUND = Pattern.compile("You found .*with your .*Metal Detector", Pattern.CASE_INSENSITIVE);
	private static final Pattern TOOL = Pattern.compile("Scavenged ([A-Za-z ]+?)(?:\\s+with your|$)");
	private static final String DETECTOR = "DWARVEN_METAL_DETECTOR";
	private static final String[] TOOLS = {
		"DWARVEN_LAPIS_SWORD",
		"DWARVEN_DIAMOND_AXE",
		"DWARVEN_EMERALD_HAMMER",
		"DWARVEN_GOLD_HAMMER"
	};
	/** Relative offsets from SoopyV2 {@code features/mining/coords.json}. */
	private static final int[][] CHESTS = {
		{-7, 26, -2},
		{-15, 26, 31},
		{-17, 26, 19},
		{47, 25, 33},
		{36, 26, 45},
		{48, 27, 45},
		{45, 27, -13},
		{-38, 26, 21},
		{42, 26, 27},
		{29, 27, -7},
		{22, 26, -15},
		{-7, 27, -26},
		{-2, 26, -6},
		{43, 27, -21},
		{10, 26, -11},
		{17, 26, 49},
		{19, 26, -17},
		{-35, 27, 35},
		{25, 27, 5},
		{-37, 24, 46},
		{-24, 26, 49},
		{-7, 26, 48},
		{-14, 27, -24},
		{-18, 27, 44},
		{-1, 26, -23},
		{41, 25, -37},
		{19, 26, -38},
		{-7, 27, 27},
		{42, 26, 19},
		{-33, 27, 31},
		{6, 27, 25},
		{-2, 26, -17},
		{-15, 27, 5},
		{-20, 27, -12},
		{-25, 26, 30},
		{28, 27, -35},
		{-19, 27, -22},
		{4, 26, -15},
		{36, 26, 17}
	};
	private static final int SURE = 0x55FF55;
	private static final int MAYBE = 0xFFAA00;
	/** Ticks without moving before a distance counts: the server measured it from this spot. */
	private static final int STILL_TICKS = 10;
	private static final long SCAN_PAUSE_MS = 15_000L;

	private static List<BlockPos> predictions = List.of();
	private static BlockPos base;
	/** The chest just dug up; the action bar can show its distance once more after that. */
	private static BlockPos dugUp;
	private static double lastDistance;
	private static double dugUpDistance;
	private static Vec3 lastPos = Vec3.ZERO;
	private static int still;
	private static long lastBaseScanMs;
	private static long lastTreasureMs;
	private static boolean allToolsShown;
	private static boolean inDivan;

	private MetalDetector() {
	}

	public static void tick(Minecraft client) {
		StrayConfig config = StrayConfig.get();
		boolean here = config.metalDetectorSolver && client.player != null && client.level != null && inDivanNow(client.player);
		if (!here) {
			if (inDivan) {
				reset();
			}
			return;
		}
		inDivan = true;
		Vec3 pos = client.player.position();
		still = pos.equals(lastPos) ? still + 1 : 0;
		lastPos = pos;

		boolean all = config.metalDetectorToolTitle && holdingDetector(client.player) && hasAllTools(client.player);
		if (all && !allToolsShown) {
			title(client, "ALL TOOLS", "Take them to the Keepers", 1.0f);
		}
		allToolsShown = all;
	}

	/** Every action bar text the server sends, on the client thread. */
	public static void onActionBar(Component message) {
		if (!StrayConfig.get().metalDetectorSolver || !SkyblockLocation.inSkyblock) {
			return;
		}
		Matcher matcher = TREASURE.matcher(Text.strip(message.getString()));
		if (!matcher.find()) {
			return;
		}
		try {
			solve(Double.parseDouble(matcher.group(1).replace(",", "")));
		} catch (NumberFormatException ignored) {
			// Not a distance.
		}
	}

	public static void onMessage(Component message, boolean overlay) {
		StrayConfig config = StrayConfig.get();
		if (message == null || overlay || !inDivan || !config.metalDetectorSolver) {
			return;
		}
		String text = Text.strip(message.getString()).trim();
		if (!FOUND.matcher(text).find()) {
			return;
		}
		dugUp = predictions.size() == 1 ? predictions.getFirst() : null;
		dugUpDistance = lastDistance;
		predictions = List.of();
		// Nucleus alerts > Divan tools shows its own title for these.
		if (config.metalDetectorToolTitle && !config.nucleusAlertTools) {
			Matcher tool = TOOL.matcher(text);
			if (tool.find()) {
				title(Minecraft.getInstance(), "SCAVENGED", tool.group(1).trim().toUpperCase(Locale.ROOT), 1.2f);
			}
		}
	}

	public static void reset() {
		predictions = List.of();
		base = null;
		dugUp = null;
		still = 0;
		lastBaseScanMs = 0L;
		lastTreasureMs = 0L;
		allToolsShown = false;
		inDivan = false;
	}

	/** Name and distance over each possible chest. */
	public static void extract(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (predictions.isEmpty() || client.player == null || client.gui.hud.isHidden()) {
			return;
		}
		boolean sure = predictions.size() == 1;
		for (BlockPos pos : predictions) {
			CrystalHollowsRenderer.drawTag(graphics, client, Vec3.atCenterOf(pos).add(0, 1.2, 0), sure ? "Treasure" : "Possible", sure ? SURE : MAYBE);
		}
	}

	static void emitBoxes() {
		Minecraft client = Minecraft.getInstance();
		if (predictions.isEmpty() || client.player == null) {
			return;
		}
		boolean sure = predictions.size() == 1;
		// From just in front of the camera, so the line neither jitters nor clips at the crosshair.
		var camera = client.gameRenderer.mainCamera();
		var forward = camera.forwardVector();
		Vec3 from = camera.position().add(forward.x() * 0.5, forward.y() * 0.5, forward.z() * 0.5);
		for (BlockPos pos : predictions) {
			BoxWaypoints.styled(pos, sure ? SURE : MAYBE, true);
			Gizmos.line(from, Vec3.atCenterOf(pos), 0xC0000000 | (sure ? SURE : MAYBE), 2.4f).setAlwaysOnTop();
		}
	}

	private static void solve(double distance) {
		lastTreasureMs = System.currentTimeMillis();
		lastDistance = distance;
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null || client.level == null || still < STILL_TICKS) {
			return;
		}
		if (base == null) {
			base = findBase(client.level, player.blockPosition());
			if (base == null) {
				return;
			}
		}
		if (distance != dugUpDistance) {
			dugUp = null;
		}
		List<BlockPos> matches = new ArrayList<>();
		for (int[] offset : CHESTS) {
			BlockPos chest = base.offset(-offset[0], -offset[1], -offset[2]);
			if (chest.equals(dugUp)) {
				continue;
			}
			double dx = player.getX() - chest.getX();
			double dy = player.getY() - (chest.getY() + 1);
			double dz = player.getZ() - chest.getZ();
			if (round1(Math.sqrt(dx * dx + dy * dy + dz * dz)) == distance) {
				matches.add(chest);
			}
		}
		// The treasure stays put until it is dug up, so a second spot narrows down the first one.
		List<BlockPos> both = matches.stream().filter(predictions::contains).toList();
		boolean first = predictions.isEmpty();
		predictions = both.isEmpty() ? List.copyOf(matches) : both;
		if (first && !predictions.isEmpty()) {
			client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 2.0f, 1.0f));
		}
	}

	/** The structure's origin from a quartz stair with a barrier 13 blocks above it, or null. */
	private static BlockPos findBase(ClientLevel level, BlockPos around) {
		if (System.currentTimeMillis() - lastBaseScanMs < SCAN_PAUSE_MS) {
			return null;
		}
		lastBaseScanMs = System.currentTimeMillis();
		int x0 = around.getX() - 50;
		int y0 = around.getY() - 30;
		int z0 = around.getZ() - 50;
		int cx0 = x0 >> 4;
		int cy0 = y0 >> 4;
		int cz0 = z0 >> 4;
		// Most sections have no quartz stairs at all; their palette says so without reading blocks.
		boolean[][][] stairs = new boolean[8][5][8];
		for (int cx = 0; cx < 8; cx++) {
			for (int cz = 0; cz < 8; cz++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(cx0 + cx, cz0 + cz);
				for (int cy = 0; chunk != null && cy < 5; cy++) {
					int index = level.getSectionIndexFromSectionY(cy0 + cy);
					stairs[cx][cy][cz] = index >= 0 && index < chunk.getSectionsCount()
						&& chunk.getSection(index).maybeHas(state -> state.is(Blocks.QUARTZ_STAIRS));
				}
			}
		}
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		for (int x = x0; x < x0 + 100; x++) {
			for (int y = y0 + 60; y >= y0; y--) {
				for (int z = z0; z < z0 + 100; z++) {
					if (stairs[SectionPos.blockToSectionCoord(x) - cx0][SectionPos.blockToSectionCoord(y) - cy0][SectionPos.blockToSectionCoord(z) - cz0]
						&& level.getBlockState(cursor.set(x, y, z)).is(Blocks.QUARTZ_STAIRS)
						&& level.getBlockState(cursor.set(x, y + 13, z)).is(Blocks.BARRIER)) {
						return walkBarrier(level, x, y + 13, z);
					}
				}
			}
		}
		return null;
	}

	private static BlockPos walkBarrier(ClientLevel level, int x, int y, int z) {
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(x, y, z);
		if (!level.getBlockState(cursor).is(Blocks.BARRIER)) {
			return cursor.immutable();
		}
		boolean moving = true;
		while (moving) {
			moving = false;
			if (level.getBlockState(cursor.set(x + 1, y, z)).is(Blocks.BARRIER)) {
				x++;
				moving = true;
			}
			if (level.getBlockState(cursor.set(x, y - 1, z)).is(Blocks.BARRIER)) {
				y--;
				moving = true;
			}
			if (level.getBlockState(cursor.set(x, y, z + 1)).is(Blocks.BARRIER)) {
				z++;
				moving = true;
			}
		}
		return new BlockPos(x, y, z);
	}

	private static boolean inDivanNow(LocalPlayer player) {
		return SkyblockLocation.inMinesOfDivan()
			|| SkyblockLocation.inCrystalHollows() && (System.currentTimeMillis() - lastTreasureMs < 20_000L || holdingDetector(player));
	}

	private static void title(Minecraft client, String main, String sub, float pitch) {
		StrayTitle.show(Component.literal(main).withColor(SURE), Component.literal(sub), 60 * 50);
		client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), pitch, 1.0f));
	}

	private static boolean holdingDetector(LocalPlayer player) {
		return DETECTOR.equals(ItemIds.skyblockId(player.getMainHandItem()))
			|| DETECTOR.equals(ItemIds.skyblockId(player.getOffhandItem()));
	}

	private static boolean hasAllTools(LocalPlayer player) {
		boolean[] have = new boolean[TOOLS.length];
		Inventory inventory = player.getInventory();
		int size = inventory.getContainerSize();
		for (int i = 0; i < size; i++) {
			markTool(inventory.getItem(i), have);
		}
		for (boolean found : have) {
			if (!found) {
				return false;
			}
		}
		return true;
	}

	private static void markTool(ItemStack stack, boolean[] have) {
		String id = ItemIds.skyblockId(stack);
		if (id == null) {
			return;
		}
		for (int i = 0; i < TOOLS.length; i++) {
			if (TOOLS[i].equals(id)) {
				have[i] = true;
			}
		}
	}

	private static double round1(double value) {
		return Math.round(value * 10.0) / 10.0;
	}
}

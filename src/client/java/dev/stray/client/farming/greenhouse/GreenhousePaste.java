package dev.stray.client.farming.greenhouse;

import com.google.common.collect.ImmutableMultimap;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.stray.Stray;
import dev.stray.client.farming.PestEsp;
import dev.stray.client.item.ItemAppearance;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.Chat;
import dev.stray.client.util.SafeFiles;
import dev.stray.client.util.Text;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntBinaryOperator;

/**
 * Pastes a SkyMutations or SkyShards greenhouse layout and draws each missing
 * crop on the 10×10 grid.
 */
public final class GreenhousePaste {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path PRESETS = FabricLoader.getInstance().getConfigDir().resolve("stray-greenhouse.json");
	private static final Set<String> IGNORE = Set.of("PlantboyRoots", "godseedPillar");
	private static final int FULL_BRIGHT = 15728880;
	private static final Map<String, String> SAVED = new LinkedHashMap<>();
	private static final Map<Integer, ItemStack> STACKS = new HashMap<>();

	private static final int[][] CURRENT = new int[10][10];
	private static int[][] target = GreenhouseLayout.empty();
	private static BlockPos corner;
	private static ClientLevel world;
	private static int scanDelay;

	private GreenhousePaste() {
	}

	public static void init() {
		load();
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> save());
		ClientTickEvents.END_CLIENT_TICK.register(GreenhousePaste::tick);
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> boxes());
		LevelRenderEvents.COLLECT_SUBMITS.register(GreenhousePaste::pictures);
	}

	public static LiteralArgumentBuilder<FabricClientCommandSource> command() {
		return ClientCommands.literal("greenhouse")
			.then(ClientCommands.literal("paste")
				.executes(context -> paste(null))
				.then(ClientCommands.argument("preset", StringArgumentType.greedyString())
					.suggests((context, builder) -> SharedSuggestionProvider.suggest(SAVED.keySet(), builder))
					.executes(context -> paste(StringArgumentType.getString(context, "preset")))))
			.then(ClientCommands.literal("endPaste").executes(context -> clear()))
			.then(ClientCommands.literal("clear").executes(context -> clear()))
			.then(ClientCommands.literal("rotate")
				.then(ClientCommands.literal("left").executes(context -> relay((x, z) -> target[9 - z][x], "Rotated the layout left.")))
				.then(ClientCommands.literal("right").executes(context -> relay((x, z) -> target[z][9 - x], "Rotated the layout right."))))
			.then(ClientCommands.literal("mirror").executes(context -> relay((x, z) -> target[9 - x][z], "Mirrored the layout.")))
			.then(ClientCommands.literal("save")
				.then(ClientCommands.argument("name", StringArgumentType.greedyString())
					.executes(context -> savePreset(StringArgumentType.getString(context, "name")))))
			.then(ClientCommands.literal("presets").executes(context -> listPresets()));
	}

	private static void tick(Minecraft client) {
		if (client.level != world) {
			world = client.level;
			corner = null;
		}
		if (!GreenhouseLayout.occupied(target) || client.player == null || client.level == null
			|| !SkyblockLocation.inGarden() || --scanDelay > 0) {
			return;
		}
		scanDelay = 10;
		if (corner == null) {
			if (inGreenhouse(client)) {
				locate(client);
			}
		} else if (near(client)) {
			scan(client);
		}
	}

	private static int paste(String preset) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return Command.SINGLE_SUCCESS;
		}
		if (!SkyblockLocation.inGarden()) {
			return tell("Stand in your garden first.", true);
		}
		if (!inGreenhouse(client)) {
			return tell("Stand in the greenhouse first.", true);
		}
		String link = linkFor(preset, client);
		if (link == null || link.isBlank()) {
			return tell("Copy a SkyMutations or SkyShards Greenhouse link first.", true);
		}
		int[][] laid = GreenhouseLayout.decode(link);
		if (laid == null) {
			return tell("Couldn't read that greenhouse layout.", true);
		}
		target = laid;
		locate(client);
		return tell("Pasted the greenhouse layout.", false);
	}

	private static String linkFor(String preset, Minecraft client) {
		if (preset == null || preset.isBlank()) {
			return client.keyboardHandler.getClipboard();
		}
		if (SAVED.containsKey(preset)) {
			return SAVED.get(preset);
		}
		for (Map.Entry<String, String> entry : SAVED.entrySet()) {
			if (entry.getKey().equalsIgnoreCase(preset)) {
				return entry.getValue();
			}
		}
		return preset;
	}

	private static int clear() {
		target = GreenhouseLayout.empty();
		corner = null;
		for (int[] row : CURRENT) {
			Arrays.fill(row, 0);
		}
		return tell("Cleared the greenhouse preview.", false);
	}

	/** Lays the pasted layout out anew, each cell taken from where {@code source} finds it now. */
	private static int relay(IntBinaryOperator source, String done) {
		if (!GreenhouseLayout.occupied(target)) {
			return tell("Paste a layout first.", true);
		}
		int[][] next = new int[10][10];
		for (int x = 0; x < 10; x++) {
			for (int z = 0; z < 10; z++) {
				next[x][z] = source.applyAsInt(x, z);
			}
		}
		target = next;
		return tell(done, false);
	}

	private static int savePreset(String name) {
		String trimmed = name.strip();
		if (trimmed.isEmpty()) {
			return tell("Name the preset.", true);
		}
		String link = Minecraft.getInstance().keyboardHandler.getClipboard();
		if (link == null || link.isBlank()) {
			return tell("Copy a layout link first.", true);
		}
		SAVED.put(trimmed, link.strip());
		save();
		return tell("Saved greenhouse preset " + trimmed + ".", false);
	}

	private static int listPresets() {
		return tell(SAVED.isEmpty()
			? "No greenhouse presets saved."
			: "Greenhouse presets: " + String.join(", ", SAVED.keySet()), false);
	}

	private static boolean inGreenhouse(Minecraft client) {
		BlockPos plot = plotCorner(client.player.blockPosition());
		AABB box = new AABB(plot.getX(), 60, plot.getZ(), plot.getX() + 96, 90, plot.getZ() + 96);
		for (Entity entity : client.level.getEntities(client.player, box, entity -> true)) {
			Component custom = entity.getCustomName();
			if (custom != null && custom.getString().contains("Carpenter")) {
				return true;
			}
		}
		return false;
	}

	private static void locate(Minecraft client) {
		corner = plotCorner(client.player.blockPosition()).offset(43, 0, 43);
		scan(client);
	}

	private static BlockPos plotCorner(BlockPos player) {
		int x = ((int) ((player.getX() + 240) / 96.0)) * 96 - 240;
		int z = ((int) ((player.getZ() + 240) / 96.0)) * 96 - 240;
		return new BlockPos(x, 73, z);
	}

	private static void scan(Minecraft client) {
		for (int x = 0; x < 10; x++) {
			for (int z = 0; z < 10; z++) {
				CURRENT[x][z] = cropAt(client, corner.offset(x, 0, z));
			}
		}
		for (int x = 0; x < 9; x++) {
			for (int z = 0; z < 9; z++) {
				switch (CURRENT[x][z]) {
					case 23 -> fill(x - 1, z - 2, 3, 23);
					case 26 -> spreadPlantboy(client, corner.offset(x, 0, z));
					case 37 -> fill(x - 1, z - 1, 3, 37);
					default -> {
					}
				}
			}
		}
	}

	/** The armor stands on a cell that wear a head. */
	private static List<Entity> stands(Minecraft client, BlockPos pos) {
		AABB box = new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 6, pos.getZ() + 1);
		return client.level.getEntities(client.player, box, entity ->
			entity instanceof ArmorStand stand && !stand.getItemBySlot(EquipmentSlot.HEAD).isEmpty());
	}

	private static int cropAt(Minecraft client, BlockPos pos) {
		GreenhouseCrops.Crop found = null;
		int score = -1;
		boolean prior = ItemAppearance.suppress();
		try {
			for (Entity entity : stands(client, pos)) {
				ItemStack head = ((ArmorStand) entity).getItemBySlot(EquipmentSlot.HEAD);
				String name = Text.strip(head.getHoverName().getString());
				if (IGNORE.contains(name)) {
					continue;
				}
				for (GreenhouseCrops.Crop crop : GreenhouseCrops.all()) {
					String stand = crop.standName();
					int next = stand.length() + (name.contains(stand) ? 100 : 0);
					if (next > score && name.toLowerCase(Locale.ROOT).contains(stand.toLowerCase(Locale.ROOT))) {
						found = crop;
						score = next;
					}
				}
				if (found == null) {
					found = GreenhouseCrops.byTextureHash(PestEsp.textureHash(PestEsp.headTexture(head)));
				}
			}
		} finally {
			ItemAppearance.resume(prior);
		}
		if (found != null) {
			return found.id();
		}
		BlockState state = client.level.getBlockState(pos.above());
		String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
		for (GreenhouseCrops.Crop crop : GreenhouseCrops.all()) {
			if (id.equals(crop.block())) {
				return crop.id();
			}
		}
		return 0;
	}

	private static void spreadPlantboy(Minecraft client, BlockPos pos) {
		for (Entity entity : stands(client, pos)) {
			ItemStack head = ((ArmorStand) entity).getItemBySlot(EquipmentSlot.HEAD);
			String name = Text.strip(head.getHoverName().getString()).toLowerCase(Locale.ROOT);
			if (name.contains("plantboy") && !name.contains("advance")) {
				int x = (int) Math.floor(entity.getX() - 0.2) - corner.getX();
				int z = (int) Math.floor(entity.getZ() - 0.2) - corner.getZ();
				fill(x, z, 2, 26);
				return;
			}
		}
	}

	private static void fill(int fromX, int fromZ, int size, int id) {
		for (int x = Math.max(0, fromX); x < Math.min(10, fromX + size); x++) {
			for (int z = Math.max(0, fromZ); z < Math.min(10, fromZ + size); z++) {
				CURRENT[x][z] = id;
			}
		}
	}

	private static void boxes() {
		if (!showing(Minecraft.getInstance())) {
			return;
		}
		for (int x = 0; x < 10; x++) {
			for (int z = 0; z < 10; z++) {
				int want = target[x][z];
				if (want != -1 && CURRENT[x][z] != 0 && !matches(CURRENT[x][z], want)) {
					AABB box = new AABB(corner.offset(x, 1, z));
					Gizmos.cuboid(box, GizmoStyle.strokeAndFill(0xF2EF4444, 2.0f, 0x73EF4444)).setAlwaysOnTop();
				}
			}
		}
	}

	private static void pictures(LevelRenderContext context) {
		Minecraft client = Minecraft.getInstance();
		if (!showing(client) || context.poseStack() == null) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		PoseStack pose = context.poseStack();
		SubmitNodeCollector collector = context.submitNodeCollector();
		for (int x = 0; x < 10; x++) {
			for (int z = 0; z < 10; z++) {
				int want = target[x][z];
				if (want <= 0 || CURRENT[x][z] != 0) {
					continue;
				}
				BlockPos pos = corner.offset(x, 1, z);
				pose.pushPose();
				pose.translate(pos.getX() - camera.x + 0.5, pos.getY() - camera.y + 0.5, pos.getZ() - camera.z + 0.5);
				submitItem(client, collector, pose, stack(GreenhouseCrops.byId(want)), want);
				pose.popPose();
			}
		}
	}

	private static void submitItem(Minecraft client, SubmitNodeCollector collector, PoseStack pose, ItemStack stack, int seed) {
		if (stack.isEmpty()) {
			return;
		}
		var state = new ItemStackRenderState();
		client.getItemModelResolver().updateForTopItem(
			state,
			stack,
			ItemDisplayContext.FIXED,
			client.level,
			null,
			seed
		);
		state.submit(pose, collector, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
	}

	private static ItemStack stack(GreenhouseCrops.Crop crop) {
		ItemStack cached = STACKS.get(crop.id());
		if (cached != null) {
			return cached;
		}
		ItemStack stack;
		if (crop.head()) {
			stack = new ItemStack(Items.PLAYER_HEAD);
			stack.set(DataComponents.PROFILE, profile(crop));
		} else {
			Item item = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(crop.block())).asItem();
			stack = new ItemStack("fire".equals(crop.block()) ? Items.FIRE_CHARGE : item);
		}
		STACKS.put(crop.id(), stack);
		return stack;
	}

	private static ResolvableProfile profile(GreenhouseCrops.Crop crop) {
		PropertyMap properties = new PropertyMap(ImmutableMultimap.of(
			"textures",
			new Property("textures", crop.texture())
		));
		UUID uuid = UUID.nameUUIDFromBytes(crop.texture().getBytes(StandardCharsets.UTF_8));
		return ResolvableProfile.createResolved(new GameProfile(uuid, "Stray", properties));
	}

	private static boolean showing(Minecraft client) {
		return GreenhouseLayout.occupied(target)
			&& corner != null
			&& client.player != null
			&& client.level != null
			&& SkyblockLocation.inGarden()
			&& near(client);
	}

	private static boolean near(Minecraft client) {
		double x = client.player.getX();
		double z = client.player.getZ();
		return x >= corner.getX() - 43 && x <= corner.getX() + 53
			&& z >= corner.getZ() - 43 && z <= corner.getZ() + 53;
	}

	/** The two mushrooms count as the same crop. */
	private static boolean matches(int current, int want) {
		return current == want || (current == 48 || current == 49) && (want == 48 || want == 49);
	}

	private static void load() {
		if (!Files.isRegularFile(PRESETS)) {
			return;
		}
		try (Reader reader = Files.newBufferedReader(PRESETS)) {
			JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
			JsonObject presets = root.has("presets") ? root.getAsJsonObject("presets") : root;
			for (String name : presets.keySet()) {
				if (presets.get(name).isJsonPrimitive()) {
					SAVED.put(name, presets.get(name).getAsString());
				}
			}
		} catch (Exception exception) {
			Stray.LOGGER.warn("Could not read stray-greenhouse.json", exception);
		}
	}

	private static void save() {
		JsonObject root = new JsonObject();
		root.add("presets", GSON.toJsonTree(SAVED));
		try {
			SafeFiles.write(PRESETS, GSON.toJson(root));
		} catch (Exception exception) {
			Stray.LOGGER.warn("Could not write stray-greenhouse.json", exception);
		}
	}

	private static int tell(String text, boolean problem) {
		int color = (problem ? 0xFB7185 : Theme.TEXT) & 0xFFFFFF;
		Chat.tell(Chat.line("Greenhouse", Component.literal(text).withColor(color)));
		return Command.SINGLE_SUCCESS;
	}
}

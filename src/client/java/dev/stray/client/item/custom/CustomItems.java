package dev.stray.client.item.custom;

import com.google.common.collect.ImmutableMultimap;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import dev.stray.Stray;
import dev.stray.client.item.ItemIds;
import dev.stray.client.util.SafeFiles;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.util.StringUtil;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;

import java.awt.Color;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.StringJoiner;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.regex.Pattern;

/**
 * Per-item cosmetic overrides: name, dye color (hex, gradient, SkyBlock dye,
 * animated dye), armor trim, head skin and enchant glint. Client side only;
 * nothing is sent to the server.
 *
 * Ported from SkyOcean's item customization (https://github.com/meowdding/SkyOcean,
 * MIT, Copyright (c) 2026 meowdding). Dye and animated skull data come from
 * meowdding-repo (MIT). See assets/stray/customization/NOTICE.txt.
 */
public final class CustomItems {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Map<String, Data> ITEMS = new LinkedHashMap<>();
	/**
	 * Keys that must stick to a stack for its whole life (inherited or shared looks). Small: only
	 * the local player's re-sent items and other Stray users' worn pieces.
	 */
	private static final Map<ItemStack, Info> PINNED = Collections.synchronizedMap(new WeakHashMap<>());
	/**
	 * What every other stack was read as, kept for one client tick. Drawing copies stacks every
	 * frame; caching those in a WeakHashMap made it grow huge, and clearing the dead entries froze
	 * the game for up to 0.7 s after a garbage collection.
	 *
	 * <p>The generation before is kept too: a copy of a shared piece knows its look only from here,
	 * so dropping everything between copying and drawing it showed the piece's own colour for a frame.
	 */
	private static Map<ItemStack, Info> infoNow = new IdentityHashMap<>();
	private static Map<ItemStack, Info> infoBefore = new IdentityHashMap<>();
	private static final Object INFO_LOCK = new Object();
	private static long infoTick = Long.MIN_VALUE;

	private static Info cached(ItemStack stack) {
		Info pinned = PINNED.isEmpty() ? null : PINNED.get(stack);
		if (pinned != null) {
			return pinned;
		}
		synchronized (INFO_LOCK) {
			rotateInfo();
			Info info = infoNow.get(stack);
			return info != null ? info : infoBefore.get(stack);
		}
	}

	private static void rotateInfo() {
		if (infoTick != ticks || infoNow.size() > 4096) {
			infoTick = ticks;
			Map<ItemStack, Info> oldest = infoBefore;
			infoBefore = infoNow;
			infoNow = oldest;
			infoNow.clear();
		}
	}

	private static void remember(ItemStack stack, Info info) {
		synchronized (INFO_LOCK) {
			rotateInfo();
			infoNow.put(stack, info);
		}
	}
	private static boolean loaded;
	private static long ticks;

	/** Static SkyBlock dyes (incl. vanilla dyes), id -> rgb. */
	private static final Map<String, Integer> STATIC_DYES = new LinkedHashMap<>();
	/** Animated SkyBlock dyes, id -> frames. */
	private static final Map<String, int[]> ANIMATED_DYES = new LinkedHashMap<>();
	/** Animated skulls, SkyBlock id -> frame textures and ticks per frame. */
	private static final Map<String, Skull> SKULLS = new LinkedHashMap<>();
	private static boolean dataLoaded;

	private static final Map<Integer, DyedItemColor> DYE_CACHE = new HashMap<>();
	private static final Map<String, ResolvableProfile> PROFILE_CACHE = new HashMap<>();
	private static final Map<String, ArmorTrim> TRIM_CACHE = new HashMap<>();

	private CustomItems() {
	}

	// ------------------------------------------------------------------ model

	/** One item's overrides. Null fields mean "leave as is". */
	public static final class Data {
		public String name;
		public ColorSpec color;
		/** Recolors the whole item (ItemTint). Armor uses {@link #color} instead. */
		public ColorSpec tint;
		public String trimMaterial;
		public String trimPattern;
		public SkinSpec skin;
		public Boolean glint;
		/** Minecraft item id whose model the item is drawn with, e.g. minecraft:diamond_sword. */
		public String model;
		/**
		 * What the customized item is (its SkyBlock id and Minecraft item), remembered so the look
		 * can be shared with other Stray users before the item is worn. Not an override.
		 */
		public String sbId;
		public String item;

		boolean empty() {
			return (name == null || name.isEmpty()) && color == null && tint == null && trimPattern == null && skin == null && glint == null
				&& (model == null || model.isEmpty());
		}
	}

	/** type: "static" (rgb), "gradient" (colors + time), "dye" or "animated" (id). */
	public static final class ColorSpec {
		public String type;
		public int rgb;
		public List<Integer> colors;
		public int time = 40;
		public String id;
		transient int[] frames;

		public static ColorSpec hex(int rgb) {
			ColorSpec spec = new ColorSpec();
			spec.type = "static";
			spec.rgb = rgb & 0xFFFFFF;
			return spec;
		}

		/** The colour of another armor piece; the id only remembers which one was picked. */
		public static ColorSpec armor(ArmorColor piece) {
			ColorSpec spec = hex(piece.rgb());
			spec.id = piece.id();
			return spec;
		}

		/** A copied armor colour rather than a typed hex one. */
		public boolean fromArmor() {
			return "static".equals(type) && id != null;
		}

		public static ColorSpec gradient(List<Integer> colors, int time) {
			ColorSpec spec = new ColorSpec();
			spec.type = "gradient";
			spec.colors = new ArrayList<>(colors);
			spec.time = Math.max(colors.size(), time);
			return spec;
		}

		public static ColorSpec dye(String id, boolean animated) {
			ColorSpec spec = new ColorSpec();
			spec.type = animated ? "animated" : "dye";
			spec.id = id.toUpperCase(Locale.ROOT);
			return spec;
		}
	}

	/** type: "animated" (SkyBlock id with frames), "skyblock" (SkyBlock item id) or "texture" (base64). */
	public static final class SkinSpec {
		public String type;
		public String value;

		public static SkinSpec of(String type, String value) {
			SkinSpec spec = new SkinSpec();
			spec.type = type;
			spec.value = value;
			return spec;
		}
	}

	private record Info(String key, String vanillaDye, String vanillaSkin, boolean inherited) {
	}

	private record Skull(int ticks, String[] textures) {
	}

	// ---------------------------------------------------------------- keys

	/**
	 * Stable key for an item: its SkyBlock UUID, else id + creation time, else
	 * the SkyBlock id (which then applies to every copy of that item).
	 */
	public static String keyOf(ItemStack stack) {
		Info info = info(stack);
		return info == null ? null : info.key;
	}

	/** True when the key is shared by every item with that id. */
	public static boolean sharedKey(String key) {
		return key != null && key.startsWith("i:");
	}

	private static Info info(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return null;
		}
		Info cached = cached(stack);
		if (cached != null) {
			return cached.key == null ? null : cached;
		}
		Info made = readInfo(stack);
		remember(stack, made == null ? new Info(null, null, null, false) : made);
		return made;
	}

	/** Stands in for the data of an item that has none; never written to. */
	private static final CompoundTag NO_DATA = new CompoundTag();

	private static Info readInfo(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		CompoundTag tag = data == null || data.isEmpty() ? NO_DATA : data.copyTag();
		CompoundTag extra = tag.getCompoundOrEmpty("ExtraAttributes");
		if (extra.isEmpty()) {
			extra = tag;
		}
		String uuid = ItemIds.uuidOf(stack);
		String id = ItemIds.skyblockId(stack);
		if (uuid == null && id == null) {
			return null;
		}
		String key = uuid != null ? "u:" + uuid
			: extra.contains("timestamp") ? "t:" + id + ":" + extra.getLongOr("timestamp", 0L) : "i:" + id;
		return new Info(key, upper(extra.getStringOr("dye_item", null)), upper(extra.getStringOr("skin", null)), false);
	}

	/** The id as the tables below have it, null for null. */
	private static String upper(String id) {
		return id == null ? null : id.toUpperCase(Locale.ROOT);
	}

	/**
	 * Hypixel animates dyes by re-sending the item, and some re-sent copies come without the
	 * item's UUID, so they no longer match the customized item and show Hypixel's color. When a
	 * slot of the local player gets the same item without a UUID, the new stack keeps the old
	 * one's key.
	 */
	public static void inherit(ItemStack previous, ItemStack next) {
		if (previous == null || next == null || previous.isEmpty() || next.isEmpty() || previous.getItem() != next.getItem()) {
			return;
		}
		Info old = info(previous);
		if (old == null) {
			return;
		}
		Info now = info(next);
		// Only when the new copy has no UUID of its own (a different item with a UUID keeps its own look).
		if (now != null && (now.key.equals(old.key) || now.key.startsWith("u:"))) {
			return;
		}
		PINNED.put(next, new Info(old.key, old.vanillaDye, old.vanillaSkin, true));
		anyInherited = true;
	}

	private static volatile boolean anyInherited;

	/** A copy of a stack that inherited a key keeps it (render states copy worn armor every frame). */
	public static void copied(ItemStack source, ItemStack copy) {
		if (!anyInherited || copy == null || copy == source || copy.isEmpty()) {
			return;
		}
		Info cached = cached(source);
		if (cached != null && cached.inherited) {
			// Copies only live for the frame they are drawn in: no need to pin them.
			remember(copy, cached);
		}
	}

	// ------------------------------------------------------------- storage

	public static Data get(ItemStack stack) {
		load();
		String key = keyOf(stack);
		if (key != null && key.startsWith("s:")) {
			return SharedCustomize.data(key);
		}
		Data data = key == null ? null : ITEMS.get(key);
		if (data != null && data.item == null) {
			// Customized before items remembered what they are: learn it now, once.
			identify(data, stack);
			save();
		}
		return data;
	}

	private static void identify(Data data, ItemStack stack) {
		data.sbId = ItemIds.skyblockId(stack);
		data.item = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
	}

	/** Your customized items with a dye or head skin (newest last), for sharing; at most {@code max}. */
	public static List<Map.Entry<String, Data>> shareable(int max) {
		load();
		List<Map.Entry<String, Data>> out = new ArrayList<>();
		for (Map.Entry<String, Data> entry : ITEMS.entrySet()) {
			Data data = entry.getValue();
			if ((data.color != null || data.skin != null) && data.item != null) {
				out.add(entry);
			}
		}
		return out.size() <= max ? out : out.subList(out.size() - max, out.size());
	}

	/**
	 * Another Stray user's worn piece with a shared look: the stack (and the copies made of it
	 * for drawing) reads its dye and head skin from {@link SharedCustomize} under this key.
	 */
	public static void tagShared(ItemStack stack, String key) {
		if (stack == null || stack.isEmpty()) {
			return;
		}
		Info base = readInfo(stack);
		PINNED.put(stack, new Info(key, base == null ? null : base.vanillaDye, base == null ? null : base.vanillaSkin, true));
		anyInherited = true;
	}

	/** Forget what a stack was tagged as, so it is read again from the item. */
	public static void untag(ItemStack stack) {
		if (stack != null) {
			PINNED.remove(stack);
			synchronized (INFO_LOCK) {
				infoNow.remove(stack);
				infoBefore.remove(stack);
			}
		}
	}

	public static Data getOrCreate(ItemStack stack) {
		load();
		String key = keyOf(stack);
		if (key == null || key.startsWith("s:")) {
			return null;
		}
		Data data = ITEMS.computeIfAbsent(key, k -> new Data());
		identify(data, stack);
		return data;
	}

	public static boolean reset(ItemStack stack) {
		load();
		String key = keyOf(stack);
		boolean removed = key != null && ITEMS.remove(key) != null;
		if (removed) {
			save();
		}
		return removed;
	}

	public static void save() {
		ITEMS.values().removeIf(Data::empty);
		try {
			SafeFiles.write(file(), GSON.toJson(ITEMS));
		} catch (Exception exception) {
			Stray.LOGGER.warn("Could not save custom items", exception);
		}
	}

	private static void load() {
		if (loaded) {
			return;
		}
		loaded = true;
		try {
			Path file = file();
			if (Files.isRegularFile(file)) {
				Map<String, Data> read = GSON.fromJson(Files.readString(file), new TypeToken<LinkedHashMap<String, Data>>() { }.getType());
				if (read != null) {
					ITEMS.putAll(read);
				}
			}
		} catch (Exception exception) {
			Stray.LOGGER.warn("Could not read custom items", exception);
		}
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("stray").resolve("custom_items.json");
	}

	/** Advances animations; call once per client tick. */
	public static void tick() {
		ticks++;
		if (DYE_CACHE.size() > 512) {
			DYE_CACHE.clear();
		}
		if (PROFILE_CACHE.size() > 256) {
			PROFILE_CACHE.clear();
		}
	}

	// ---------------------------------------------------------- replacement

	/**
	 * The value to use instead of {@code type} on this stack, or null to keep
	 * the item's own. Mixins wrap {@code ItemStack.get} with this.
	 */
	@SuppressWarnings("unchecked")
	public static <T> T replacement(ItemStack stack, DataComponentType<T> type) {
		if (stack == null || stack.isEmpty()) {
			return null;
		}
		Data data = get(stack);
		if (type == DataComponents.DYED_COLOR) {
			Integer rgb = color(stack, data);
			return rgb == null ? null : (T) dyed(rgb);
		}
		if (type == DataComponents.PROFILE) {
			return (T) profile(stack, data);
		}
		if (data == null) {
			return null;
		}
		if (type == DataComponents.CUSTOM_NAME) {
			return (T) nameOf(data);
		}
		if (type == DataComponents.ENCHANTMENT_GLINT_OVERRIDE) {
			return (T) data.glint;
		}
		if (type == DataComponents.TRIM) {
			return (T) trim(data);
		}
		if (type == DataComponents.ITEM_MODEL) {
			return (T) model(data.model);
		}
		return null;
	}

	/**
	 * Worn armor look: if the customized model is another armor item, draw that item's armor
	 * texture instead (e.g. leather helmet shown as diamond). Keeps the piece's own slot and
	 * everything else; only the equipment asset changes. Visual only.
	 */
	public static Equippable wornArmor(ItemStack stack, Equippable original) {
		if (original == null || stack == null || stack.isEmpty()) {
			return original;
		}
		Data data = get(stack);
		Item item = data == null ? null : item(data.model);
		Equippable other = item == null ? null : item.components().get(DataComponents.EQUIPPABLE);
		if (other == null || other.assetId().isEmpty() || other.assetId().equals(original.assetId())) {
			return original;
		}
		return new Equippable(original.slot(), original.equipSound(), other.assetId(), original.cameraOverlay(),
			original.allowedEntities(), original.dispensable(), original.swappable(), original.damageOnHurt(),
			original.equipOnInteract(), original.canBeSheared(), original.shearingSound());
	}

	/** The item model id of a Minecraft item, or null if the id isn't an item. */
	public static Identifier model(String raw) {
		Item item = item(raw);
		return item == null ? null : item.components().get(DataComponents.ITEM_MODEL);
	}

	/** The Minecraft item for an id like "diamond_sword" or "minecraft:diamond_sword". */
	public static Item item(String raw) {
		Identifier id = raw == null ? null : Identifier.tryParse(raw.trim().toLowerCase(Locale.ROOT));
		if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
			return null;
		}
		Item item = BuiltInRegistries.ITEM.getValue(id);
		return item == Items.AIR ? null : item;
	}

	/** Every Minecraft item id, for the model picker. */
	public static List<String> itemIds() {
		return BuiltInRegistries.ITEM.keySet().stream().map(Identifier::toString).filter(id -> !id.equals("minecraft:air")).sorted().toList();
	}

	/** Dye or skull id as a name: DYE_PURE_BLACK -> Pure Black. */
	public static String displayName(String id) {
		if (id == null) {
			return "";
		}
		String raw = id.startsWith("DYE_") ? id.substring(4) : id;
		StringJoiner out = new StringJoiner(" ");
		for (String word : raw.substring(raw.indexOf(':') + 1).toLowerCase(Locale.ROOT).split("[_\\s-]+")) {
			if (!word.isEmpty()) {
				out.add(Character.toUpperCase(word.charAt(0)) + word.substring(1));
			}
		}
		return out.toString();
	}

	/** A head item showing an animated skull's current frame, for list icons. */
	public static ItemStack skullIcon(String id) {
		loadData();
		Skull skull = SKULLS.get(upper(id));
		if (skull == null) {
			return ItemStack.EMPTY;
		}
		ItemStack icon = new ItemStack(Items.PLAYER_HEAD);
		icon.set(DataComponents.PROFILE, headTexture(skull.textures[0]));
		return icon;
	}

	/** Custom name for tooltips and the held-item name, or null. */
	public static Component customName(ItemStack stack) {
		return nameOf(get(stack));
	}

	private static Component nameOf(Data data) {
		return data == null || data.name == null || data.name.isEmpty() ? null : name(data.name);
	}

	/** Hypixel's dye mark in front of a dyed item's name. */
	private static final char DYE_MARK = '\u273F';

	/**
	 * The name to show instead of {@code original}, or null to keep it: the custom name if one is
	 * set, and with a custom dye the ✿ mark in that dye's colour (added in front when missing).
	 */
	public static Component displayName(ItemStack stack, Component original) {
		Data data = get(stack);
		if (data == null) {
			return null;
		}
		Component custom = nameOf(data);
		TextColor mark = markColor(data.color);
		Component base = custom != null ? custom : original;
		return mark == null || base == null ? custom : withDyeMark(base, mark);
	}

	/** Each SkyBlock dye's ✿ colour (its name colour) and name, by id. */
	private record DyeMark(ChatFormatting format, String name) {
	}

	private static final Map<String, DyeMark> DYE_MARKS = new HashMap<>();
	private static boolean marksLoaded;

	/**
	 * The ✿ colour for a custom dye: SkyBlock dyes use their own fixed colour (also animated
	 * ones, which do not cycle it); a hex colour or gradient uses that colour (a gradient's
	 * first). Vanilla dyes and unknown ids get none, so the name stays as it is.
	 */
	private static TextColor markColor(ColorSpec spec) {
		if (spec == null || spec.type == null) {
			return null;
		}
		return switch (spec.type) {
			// An armor piece's own colour is not a dye: no mark.
			case "static" -> spec.fromArmor() ? null : TextColor.fromRgb(spec.rgb & 0xFFFFFF);
			case "gradient" -> spec.colors == null || spec.colors.isEmpty() ? null : TextColor.fromRgb(spec.colors.get(0) & 0xFFFFFF);
			case "dye", "animated" -> {
				DyeMark mark = dyeMark(spec);
				yield mark == null ? null : TextColor.fromLegacyFormat(mark.format);
			}
			default -> null;
		};
	}

	private static synchronized void loadMarks() {
		if (marksLoaded) {
			return;
		}
		marksLoaded = true;
		for (Map.Entry<String, JsonElement> entry : readJson("dye_marks").entrySet()) {
			JsonObject mark = entry.getValue().getAsJsonObject();
			ChatFormatting format = ChatFormatting.getByCode(mark.get("color").getAsString().charAt(0));
			if (TextColor.fromLegacyFormat(format) != null) {
				DYE_MARKS.put(upper(entry.getKey()), new DyeMark(format, mark.get("name").getAsString()));
			}
		}
	}

	private static DyeMark dyeMark(ColorSpec spec) {
		if (spec.id == null || !("dye".equals(spec.type) || "animated".equals(spec.type))) {
			return null;
		}
		loadMarks();
		return DYE_MARKS.get(upper(spec.id));
	}

	private static final Pattern DYED_LINE = Pattern.compile("^\\u273F .+ Dyed$");
	private static final Pattern RARITY_LINE = Pattern.compile(
		"^(?:. )?(?:COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL|VERY SPECIAL|ULTIMATE|ADMIN)\\b.*");

	/**
	 * Tooltip lines with the "✿ <Dye> Dyed" line matching the custom dye: recoloured and renamed,
	 * or added right above the rarity line when the item has none. A hex colour or gradient only
	 * recolours an existing line. Null when nothing changes.
	 */
	public static List<Component> withDyeLore(ItemStack stack, List<Component> lines) {
		if (lines == null || lines.isEmpty()) {
			return null;
		}
		Data data = get(stack);
		TextColor color = data == null ? null : markColor(data.color);
		if (color == null) {
			return null;
		}
		DyeMark mark = dyeMark(data.color);
		String dyed = mark == null ? null : DYE_MARK + " " + mark.name + " Dyed";
		Style style = Style.EMPTY.withColor(color).withItalic(false);
		List<Component> out = new ArrayList<>(lines);
		for (int i = 0; i < out.size(); i++) {
			String plain = StringUtil.stripColor(out.get(i).getString()).trim();
			if (DYED_LINE.matcher(plain).matches()) {
				out.set(i, Component.literal(dyed != null ? dyed : plain).setStyle(style));
				return out;
			}
		}
		if (dyed == null) {
			return null;
		}
		Component line = Component.literal(dyed).setStyle(style);
		for (int i = out.size() - 1; i > 0; i--) {
			String plain = StringUtil.stripColor(out.get(i).getString()).trim();
			if (RARITY_LINE.matcher(plain).matches()) {
				out.add(i, line);
				return out;
			}
		}
		out.add(line);
		return out;
	}

	private static Component withDyeMark(Component base, TextColor mark) {
		MutableComponent out = Component.empty();
		boolean[] found = {false};
		base.visit((style, text) -> {
			int start = 0;
			for (int i = 0; i < text.length(); i++) {
				if (text.charAt(i) == DYE_MARK) {
					if (i > start) {
						out.append(Component.literal(text.substring(start, i)).setStyle(style));
					}
					out.append(Component.literal(String.valueOf(DYE_MARK)).setStyle(style.withColor(mark)));
					found[0] = true;
					start = i + 1;
				}
			}
			if (start < text.length()) {
				out.append(Component.literal(text.substring(start)).setStyle(style));
			}
			return Optional.empty();
		}, Style.EMPTY);
		if (!found[0]) {
			// Hypixel puts the mark in front of the name.
			return Component.empty()
				.append(Component.literal(DYE_MARK + " ").setStyle(Style.EMPTY.withItalic(false).withBold(false).withColor(mark)))
				.append(out);
		}
		return out;
	}

	/**
	 * Builds the custom name from & codes: &0-&f colors, &l &o &n &m &k
	 * formats, &r reset and &#RRGGBB hex. Not italic unless &o asks for it,
	 * and white unless a color is given.
	 */
	public static Component name(String raw) {
		Style base = Style.EMPTY.withItalic(false).withColor(ChatFormatting.WHITE);
		MutableComponent out = Component.empty().setStyle(base);
		Style style = base;
		StringBuilder run = new StringBuilder();
		String text = raw.replace('\u00A7', '&');
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c == '&' && i + 7 < text.length() + 1 && text.charAt(i + 1) == '#') {
				Integer rgb = hex(text.substring(i + 2, i + 8));
				if (rgb != null) {
					flush(out, run, style);
					style = base.withColor(TextColor.fromRgb(rgb));
					i += 7;
					continue;
				}
			}
			if (c == '&' && i + 1 < text.length()) {
				ChatFormatting format = ChatFormatting.getByCode(Character.toLowerCase(text.charAt(i + 1)));
				if (format != null) {
					flush(out, run, style);
					if (format == ChatFormatting.RESET) {
						style = base;
					} else if (format.ordinal() <= ChatFormatting.WHITE.ordinal()) {
						// A color starts fresh, like vanilla: formats before it are cleared.
						style = base.withColor(format);
					} else {
						style = style.applyFormat(format);
					}
					i++;
					continue;
				}
			}
			run.append(c);
		}
		flush(out, run, style);
		return out;
	}

	private static void flush(MutableComponent out, StringBuilder run, Style style) {
		if (run.length() > 0) {
			out.append(Component.literal(run.toString()).setStyle(style));
			run.setLength(0);
		}
	}

	/** Put first in an item's tint list to say "tint every quad with the next value" (ItemFeatureRendererMixin). */
	public static final int TINT_ALL = 0x005A7A11;

	/**
	 * The color for armor that has no dyeable layer of its own (chainmail, iron, gold, diamond,
	 * netherite...), as ARGB, or null. Leather keeps the vanilla dye path, heads their skin.
	 */
	public static Integer anyArmorTint(ItemStack stack) {
		if (stack == null || stack.isEmpty() || stack.is(Items.PLAYER_HEAD)
			|| stack.is(Items.LEATHER_HELMET) || stack.is(Items.LEATHER_CHESTPLATE) || stack.is(Items.LEATHER_LEGGINGS) || stack.is(Items.LEATHER_BOOTS)) {
			return null;
		}
		Data data = get(stack);
		if (data == null || data.color == null) {
			return null;
		}
		Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
		if (equippable == null || equippable.slot().getType() != EquipmentSlot.Type.HUMANOID_ARMOR) {
			return null;
		}
		Integer rgb = color(stack, data);
		return rgb == null ? null : 0xFF000000 | rgb;
	}

	/** The color the whole item is redrawn in, as ARGB, or null. */
	public static Integer tint(ItemStack stack) {
		Data data = stack == null || stack.isEmpty() ? null : get(stack);
		Integer rgb = data == null || data.tint == null ? null : color(stack, data.tint);
		return rgb == null ? null : 0xFF000000 | rgb;
	}

	/** The rgb an item shows right now, or null for its own color. */
	public static Integer color(ItemStack stack, Data data) {
		ColorSpec spec = data == null ? null : data.color;
		if (spec == null) {
			// Vanilla integration: animate an applied animated SkyBlock dye.
			Info info = info(stack);
			if (info == null || info.vanillaDye == null) {
				return null;
			}
			loadData();
			return frame(ANIMATED_DYES.get(info.vanillaDye), ticks / 2 + offset(stack));
		}
		return color(stack, spec);
	}

	private static Integer color(ItemStack stack, ColorSpec spec) {
		loadData();
		return switch (spec.type == null ? "" : spec.type) {
			case "static" -> spec.rgb;
			case "dye" -> STATIC_DYES.get(spec.id);
			case "animated" -> frame(ANIMATED_DYES.get(spec.id), ticks / 2 + offset(stack));
			case "gradient" -> frame(gradientFrames(spec), ticks + offset(stack));
			default -> null;
		};
	}

	/** The colour of a looping animation at a step, null when there is none. */
	private static Integer frame(int[] frames, long step) {
		return frames == null || frames.length == 0 ? null : frames[(int) (step % frames.length)];
	}

	/** Armor pieces run a few ticks apart so a full set ripples. */
	private static int offset(ItemStack stack) {
		Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
		return equippable == null ? 0 : Math.clamp((equippable.slot().ordinal() - 2) * 5, 0, 20);
	}

	/** Blends the gradient in HSB, one color per tick, looping. */
	private static int[] gradientFrames(ColorSpec spec) {
		if (spec.frames != null) {
			return spec.frames;
		}
		List<Integer> stops = spec.colors == null ? List.of() : spec.colors;
		if (stops.isEmpty()) {
			return spec.frames = new int[0];
		}
		int each = Math.max(spec.time, stops.size()) / stops.size();
		List<float[]> hsb = new ArrayList<>();
		for (int rgb : stops) {
			hsb.add(Color.RGBtoHSB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, null));
		}
		hsb.add(hsb.get(0));
		int[] out = new int[each * stops.size()];
		for (int i = 0; i < out.length; i++) {
			int current = i / each;
			float t = (i % each) / (float) each;
			float[] a = hsb.get(current);
			float[] b = hsb.get(current + 1);
			out[i] = Color.HSBtoRGB(Mth.lerp(t, a[0], b[0]), Mth.lerp(t, a[1], b[1]), Mth.lerp(t, a[2], b[2])) & 0xFFFFFF;
		}
		return spec.frames = out;
	}

	private static DyedItemColor dyed(int rgb) {
		return DYE_CACHE.computeIfAbsent(rgb & 0xFFFFFF, DyedItemColor::new);
	}

	private static ResolvableProfile profile(ItemStack stack, Data data) {
		SkinSpec skin = data == null ? null : data.skin;
		if (skin == null) {
			// Vanilla integration: animate an applied animated helmet skin.
			Info info = info(stack);
			if (info == null || info.vanillaSkin == null) {
				return null;
			}
			return animatedSkin(info.vanillaSkin);
		}
		if (skin.value == null || skin.value.isBlank()) {
			return null;
		}
		return switch (skin.type == null ? "" : skin.type) {
			case "animated" -> animatedSkin(skin.value);
			case "skyblock" -> {
				ItemStack item = ItemIds.resolve("sb:" + skin.value).stack();
				yield item.isEmpty() ? null : item.get(DataComponents.PROFILE);
			}
			case "texture" -> headTexture(skin.value.trim());
			default -> null;
		};
	}

	/** The head profile for a base64 texture value. */
	public static ResolvableProfile headTexture(String base64) {
		return PROFILE_CACHE.computeIfAbsent(base64, value -> {
			PropertyMap properties = new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", value)));
			UUID uuid = UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8));
			return ResolvableProfile.createResolved(new GameProfile(uuid, "Stray", properties));
		});
	}

	private static ArmorTrim trim(Data data) {
		if (data.trimPattern == null || data.trimMaterial == null) {
			return null;
		}
		String cacheKey = data.trimMaterial + "|" + data.trimPattern;
		ArmorTrim cached = TRIM_CACHE.get(cacheKey);
		if (cached != null) {
			return cached;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return null;
		}
		var access = client.level.registryAccess();
		Optional<? extends Holder<TrimMaterial>> material = access.lookupOrThrow(Registries.TRIM_MATERIAL)
			.get(ResourceKey.create(Registries.TRIM_MATERIAL, Identifier.parse(data.trimMaterial)));
		Optional<? extends Holder<TrimPattern>> pattern = access.lookupOrThrow(Registries.TRIM_PATTERN)
			.get(ResourceKey.create(Registries.TRIM_PATTERN, Identifier.parse(data.trimPattern)));
		if (material.isEmpty() || pattern.isEmpty()) {
			return null;
		}
		ArmorTrim trim = new ArmorTrim(material.get(), pattern.get());
		TRIM_CACHE.put(cacheKey, trim);
		return trim;
	}

	/** Trim registries change per world; drop cached trims when it changes. */
	public static void clearWorldCaches() {
		TRIM_CACHE.clear();
	}

	// ----------------------------------------------------------------- data

	public static List<String> staticDyes() {
		loadData();
		return new ArrayList<>(STATIC_DYES.keySet());
	}

	public static List<String> animatedDyes() {
		loadData();
		return new ArrayList<>(ANIMATED_DYES.keySet());
	}

	public static List<String> animatedSkulls() {
		loadData();
		return new ArrayList<>(SKULLS.keySet());
	}

	/** A SkyBlock armor piece with its own leather colour (Hypixel's item list). */
	public record ArmorColor(String id, String name, EquipmentSlot slot, int rgb) {
		/** WISE_WITHER for WISE_WITHER_BOOTS, or null when the id doesn't end in its slot. */
		String set() {
			return setOf(id, slot);
		}
	}

	private static final Map<String, ArmorColor> ARMOR_COLORS = new LinkedHashMap<>();
	private static boolean armorLoaded;

	private static String setOf(String id, EquipmentSlot slot) {
		String suffix = switch (slot) {
			case HEAD -> "_HELMET";
			case CHEST -> "_CHESTPLATE";
			case LEGS -> "_LEGGINGS";
			case FEET -> "_BOOTS";
			default -> null;
		};
		return id == null || suffix == null || !id.endsWith(suffix) ? null : id.substring(0, id.length() - suffix.length());
	}

	private static synchronized void loadArmorColors() {
		if (armorLoaded) {
			return;
		}
		armorLoaded = true;
		Map<String, EquipmentSlot> slots = Map.of("HELMET", EquipmentSlot.HEAD, "CHESTPLATE", EquipmentSlot.CHEST,
			"LEGGINGS", EquipmentSlot.LEGS, "BOOTS", EquipmentSlot.FEET);
		for (Map.Entry<String, JsonElement> entry : readJson("armor_colors").entrySet()) {
			EquipmentSlot slot = slots.get(entry.getKey());
			if (slot == null) {
				continue;
			}
			for (JsonElement element : entry.getValue().getAsJsonArray()) {
				JsonObject piece = element.getAsJsonObject();
				Integer rgb = hex(piece.get("rgb").getAsString());
				if (rgb != null) {
					String id = piece.get("id").getAsString();
					ARMOR_COLORS.put(id, new ArmorColor(id, piece.get("name").getAsString(), slot, rgb));
				}
			}
		}
	}

	/** Ids of every armor piece with a colour: the ones for this slot first. */
	public static List<String> armorColors(EquipmentSlot slot) {
		loadArmorColors();
		return ARMOR_COLORS.values().stream().sorted(Comparator.comparing(piece -> piece.slot != slot)).map(ArmorColor::id).toList();
	}

	public static ArmorColor armorColor(String id) {
		loadArmorColors();
		return ARMOR_COLORS.get(id);
	}

	/**
	 * Gives every piece of this item's set that you wear or carry the colour of the matching piece
	 * of another set (Storm in Goldor's shades). Returns how many pieces were changed.
	 */
	public static int applyArmorSet(ItemStack item, EquipmentSlot itemSlot, String pieceId) {
		ArmorColor picked = armorColor(pieceId);
		String from = picked == null ? null : picked.set();
		String mine = setOf(ItemIds.skyblockId(item), itemSlot);
		Minecraft client = Minecraft.getInstance();
		if (from == null || mine == null || client.player == null) {
			return 0;
		}
		Map<EquipmentSlot, ArmorColor> shades = new HashMap<>();
		for (ArmorColor piece : ARMOR_COLORS.values()) {
			if (from.equals(piece.set())) {
				shades.put(piece.slot(), piece);
			}
		}
		int changed = 0;
		var inventory = client.player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.getItem(i);
			Equippable equippable = stack.isEmpty() ? null : stack.get(DataComponents.EQUIPPABLE);
			ArmorColor shade = equippable == null || stack.is(Items.PLAYER_HEAD) ? null : shades.get(equippable.slot());
			if (shade == null || !mine.equals(setOf(ItemIds.skyblockId(stack), equippable.slot()))) {
				continue;
			}
			Data data = getOrCreate(stack);
			if (data != null) {
				data.color = ColorSpec.armor(shade);
				changed++;
			}
		}
		return changed;
	}

	public static Integer staticDye(String id) {
		loadData();
		return STATIC_DYES.get(upper(id));
	}

	/** An animated dye's colour right now, for swatches. */
	public static Integer animatedDyePreview(String id) {
		return animatedDye(id, 0);
	}

	/** An animated dye's colour right now for armor in {@code slot}, or null when the dye isn't animated. */
	public static Integer animatedDye(String id, int slot) {
		loadData();
		return frame(ANIMATED_DYES.get(upper(id)), ticks / 2 + slot * 5L);
	}

	/** An animated head or pet skin's texture right now, or null when the skin isn't animated. */
	public static ResolvableProfile animatedSkin(String id) {
		loadData();
		Skull skull = SKULLS.get(upper(id));
		return skull == null ? null : headTexture(skull.textures[(int) ((ticks / skull.ticks) % skull.textures.length)]);
	}

	private static synchronized void loadData() {
		if (dataLoaded) {
			return;
		}
		dataLoaded = true;
		JsonObject dyes = readJson("dyes");
		for (String group : new String[]{"static", "vanilla"}) {
			for (Map.Entry<String, JsonElement> entry : dyes.getAsJsonObject(group).entrySet()) {
				STATIC_DYES.put(upper(entry.getKey()), hex(entry.getValue().getAsString()));
			}
		}
		for (Map.Entry<String, JsonElement> entry : dyes.getAsJsonObject("animated").entrySet()) {
			JsonArray list = entry.getValue().getAsJsonArray();
			int[] frames = new int[list.size()];
			for (int i = 0; i < frames.length; i++) {
				frames[i] = hex(list.get(i).getAsString());
			}
			ANIMATED_DYES.put(upper(entry.getKey()), frames);
		}
		for (Map.Entry<String, JsonElement> entry : readJson("skulls").entrySet()) {
			JsonObject skull = entry.getValue().getAsJsonObject();
			JsonArray list = skull.getAsJsonArray("textures");
			String[] textures = new String[list.size()];
			for (int i = 0; i < textures.length; i++) {
				String raw = list.get(i).getAsString();
				textures[i] = raw.substring(raw.indexOf(':') + 1);
			}
			SKULLS.put(upper(entry.getKey()), new Skull(skull.has("ticks") ? skull.get("ticks").getAsInt() : 2, textures));
		}
	}

	/** One of the tables that come with the mod; empty when it can't be read. */
	private static JsonObject readJson(String name) {
		try (InputStream in = CustomItems.class.getResourceAsStream("/assets/stray/customization/" + name + ".json")) {
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (Exception exception) {
			Stray.LOGGER.warn("Could not read {}", name, exception);
			return new JsonObject();
		}
	}

	/** The colour of "#RRGGBB" or "RRGGBB", null for anything else. */
	public static Integer hex(String raw) {
		String value = raw == null ? "" : raw.trim();
		if (value.startsWith("#")) {
			value = value.substring(1);
		}
		try {
			return value.length() == 6 ? Integer.valueOf(value, 16) : null;
		} catch (NumberFormatException ignored) {
			return null;
		}
	}
}

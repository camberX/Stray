package dev.stray.client.item;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.stray.Stray;
import dev.stray.client.util.Json;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.TagParser;
import net.minecraft.util.Util;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pulls Ender Chest, backpack, and sack counts from
 * {@code https://hypixel.odtheking.com/get/(uuid)}. Fetches when you join a
 * server and when {@code /st rawmats} runs. Live inventory stays client-side
 * so a profile refresh cannot wipe what you are holding.
 * <p>
 * The API lags behind the game, so its counts are only where a session starts:
 * after that {@link ItemStorage} follows the chat and the menus, and a lobby
 * swap keeps those. Another profile or account, or {@code /st rawmats refresh},
 * reads the API again.
 */
public final class SkyblockProfileApi {
	private static final String ENDPOINT = "https://hypixel.odtheking.com/get/";
	private static final HttpClient HTTP = HttpClient.newBuilder()
		.followRedirects(HttpClient.Redirect.NORMAL)
		.connectTimeout(Duration.ofSeconds(10))
		.build();

	public enum Status {
		IDLE, LOADING, READY, ERROR
	}

	private static final Pattern PROFILE = Pattern.compile("^\\s*Profile ID: ([0-9a-fA-F-]{32,36})");

	private static final List<String> SACK_AMOUNTS = List.of("stored", "amount", "count", "current", "qty", "quantity");
	private static final List<String> ITEM_COUNTS = List.of("Count", "count", "stackSize", "amount");
	private static final Set<String> SACK_SKIPPED = Set.of("data", "type", "success", "value", "bytes", "item_bytes", "nbt", "contents");

	private static final AtomicBoolean IN_FLIGHT = new AtomicBoolean(false);
	/** The account whose counts are loaded, and the id of its profile. Game thread only. */
	private static UUID loaded;
	private static String loadedProfile = "";
	/** The profile being played, from chat. Empty until Hypixel says it. */
	private static volatile String playing = "";
	private static volatile boolean force;
	private static volatile Status status = Status.IDLE;

	private SkyblockProfileApi() {
	}

	public static Status status() {
		return status;
	}

	/** Reads the counts unless this account's are there already: those are newer than the API's. */
	public static void load() {
		UUID uuid = uuidOf(Minecraft.getInstance());
		if (uuid == null || uuid.equals(loaded)) {
			return;
		}
		if (loaded != null) {
			playing = "";
			forget();
		}
		refresh();
	}

	/** Hypixel says the profile's id on joining SkyBlock: another profile has other storage. */
	public static void onChat(String plain) {
		Matcher matcher = PROFILE.matcher(plain);
		if (!matcher.find()) {
			return;
		}
		playing = strip(matcher.group(1));
		if (loaded != null && !playing.equals(loadedProfile)) {
			forget();
			refresh();
		}
	}

	private static void forget() {
		loaded = null;
		loadedProfile = "";
		ItemStorage.forget();
	}

	public static void refresh() {
		force = true;
		tick(Minecraft.getInstance());
	}

	public static void tick(Minecraft client) {
		UUID uuid = force ? uuidOf(client) : null;
		if (uuid != null && IN_FLIGHT.compareAndSet(false, true)) {
			force = false;
			status = Status.LOADING;
			Util.nonCriticalIoPool().execute(() -> fetch(uuid));
		}
	}

	private static void fetch(UUID uuid) {
		try {
			HttpRequest request = HttpRequest.newBuilder(URI.create(ENDPOINT + uuid))
				.timeout(Duration.ofSeconds(20))
				.header("User-Agent", "Stray/" + Stray.MOD_ID)
				.GET()
				.build();
			HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() < 200 || response.statusCode() >= 300) {
				fail();
				return;
			}
			JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
			if (root.has("success") && root.get("success").isJsonPrimitive() && !root.get("success").getAsBoolean()) {
				fail();
				return;
			}
			String wanted = playing;
			JsonObject profile = profileOf(root, uuid, wanted);
			JsonObject member = memberIn(profile, strip(uuid.toString()));
			Runnable apply = member == null ? null : applyMember(member);
			if (apply == null) {
				fail(); // no SkyBlock profile, or its inventory is hidden
				return;
			}
			String id = strip(Json.string(profile, "profile_id"));
			Minecraft.getInstance().execute(() -> {
				if (!wanted.equals(playing) && !id.equals(playing)) {
					refresh(); // the profile changed while this was loading
					return;
				}
				apply.run();
				loaded = uuid;
				loadedProfile = id;
				status = Status.READY;
			});
		} catch (Exception exception) {
			fail();
			Stray.LOGGER.warn("Skyblock storage lookup failed", exception);
		} finally {
			IN_FLIGHT.set(false);
		}
	}

	/** Reads the counts now; running the result puts them in place. Null when there are none. */
	private static Runnable applyMember(JsonObject member) {
		Map<String, Long> ender = new HashMap<>();
		Map<String, Long> bags = new HashMap<>();
		JsonObject inventory = Json.object(member, "inventory");
		// Whether there is an ender chest and whether there are backpacks.
		boolean[] found = {
			ingestStorage(inventory, ender, true) || ingestStorage(member, ender, true),
			ingestStorage(inventory, bags, false) || ingestStorage(member, bags, false)
		};
		// What an object holds is counted twice; an inventory that is only the encoded data, once.
		for (JsonElement parent : new JsonElement[]{inventory, inventory, member, member, inventory == null ? member.get("inventory") : null}) {
			CompoundTag tag = readNbt(Json.data(parent));
			if (tag != null) {
				walkStorageNbt(tag, ender, bags, found);
			}
		}
		Map<String, Long> sacks = new HashMap<>();
		boolean sawSacks = ingestSacks(member, inventory, sacks);
		if (!found[0] && !found[1] && !sawSacks) {
			return null;
		}
		Stray.LOGGER.info(
			"Skyblock storage: {} ender item ids, {} backpack item ids, {} sack item ids",
			ender.size(),
			bags.size(),
			sacks.size()
		);
		return () -> ItemStorage.applyApi(found[0] ? ender : null, found[1] ? bags : null, sawSacks ? sacks : null);
	}

	private static boolean ingestSacks(JsonObject member, JsonObject inventory, Map<String, Long> dest) {
		boolean saw = false;
		for (JsonObject root : new JsonObject[]{inventory, member}) {
			saw |= ingestSackObject(Json.object(root, "sacks_counts"), dest);
			JsonObject sacks = Json.object(root, "sacks");
			if (sacks == null) {
				continue;
			}
			JsonObject counts = Json.object(sacks, "counts");
			saw |= ingestSackObject(counts, dest);
			for (Map.Entry<String, JsonElement> entry : sacks.entrySet()) {
				if (counts == null || !"counts".equalsIgnoreCase(entry.getKey())) {
					saw |= ingestSackEntry(entry.getKey(), entry.getValue(), dest);
				}
			}
		}
		return saw;
	}

	private static boolean ingestSackObject(JsonObject object, Map<String, Long> dest) {
		if (object == null) {
			return false;
		}
		boolean saw = false;
		for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
			saw |= ingestSackEntry(entry.getKey(), entry.getValue(), dest);
		}
		return saw;
	}

	private static boolean ingestSackEntry(String key, JsonElement value, Map<String, Long> dest) {
		if (skipSackKey(key)) {
			return false;
		}
		if (value.isJsonPrimitive()) {
			return value.getAsJsonPrimitive().isNumber() && addSacked(key, value.getAsLong(), dest);
		}
		boolean saw = false;
		if (value.isJsonArray()) {
			for (JsonElement child : value.getAsJsonArray()) {
				saw |= ingestSackEntry(key, child, dest);
			}
		} else if (value.isJsonObject()) {
			JsonObject object = value.getAsJsonObject();
			saw = addSacked(key, number(object, SACK_AMOUNTS, 0L), dest);
			for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
				if (!SACK_AMOUNTS.contains(entry.getKey().toLowerCase(Locale.ROOT))) {
					saw |= ingestSackEntry(entry.getKey(), entry.getValue(), dest);
				}
			}
		}
		return saw;
	}

	private static boolean addSacked(String key, long count, Map<String, Long> dest) {
		String id = SkyblockRecipes.normalize(key);
		if (count <= 0L || id.length() > 64 || !id.matches("[A-Z][A-Z0-9_]*(:[0-9]*)?")) {
			return false;
		}
		dest.merge(id, count, Long::sum);
		return true;
	}

	private static boolean skipSackKey(String key) {
		String lower = key.toLowerCase(Locale.ROOT);
		return lower.isBlank()
			|| lower.contains("icon")
			|| lower.contains("unlock")
			|| lower.endsWith("_time")
			|| SACK_SKIPPED.contains(lower);
	}

	/** The first of these keys that has a number, at least 0. */
	private static long number(JsonObject object, List<String> keys, long missing) {
		for (String key : keys) {
			JsonElement value = object.get(key);
			if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
				return Math.max(0L, value.getAsLong());
			}
		}
		return missing;
	}

	private static boolean ingestStorage(JsonObject parent, Map<String, Long> dest, boolean ender) {
		boolean saw = false;
		if (parent != null) {
			for (String key : parent.keySet()) {
				if (ender ? enderKey(key) : backpackKey(key)) {
					saw |= countPayload(parent.get(key), dest);
				}
			}
		}
		return saw;
	}

	private static void walkStorageNbt(CompoundTag tag, Map<String, Long> ender, Map<String, Long> bags, boolean[] found) {
		for (String key : tag.keySet()) {
			if (enderKey(key)) {
				ItemStorage.addCounts(tag.get(key), ender, true);
				found[0] = true;
			} else if (backpackKey(key)) {
				ItemStorage.addCounts(tag.get(key), bags, true);
				found[1] = true;
			} else if (tag.get(key) instanceof CompoundTag child) {
				walkStorageNbt(child, ender, bags, found);
			}
		}
	}

	private static boolean countPayload(JsonElement element, Map<String, Long> dest) {
		CompoundTag tag = readNbt(Json.data(element));
		boolean saw = tag != null;
		if (saw) {
			ItemStorage.addCounts(tag, dest, true);
		}
		if (element.isJsonArray()) {
			for (JsonElement child : element.getAsJsonArray()) {
				saw |= countPayload(child, dest);
			}
		} else if (element.isJsonObject()) {
			JsonObject object = element.getAsJsonObject();
			String id = jsonItemId(object);
			if (id != null) {
				long count = number(object, ITEM_COUNTS, 1L);
				if (count > 0L) {
					dest.merge(id, count, Long::sum);
				}
				return true;
			}
			for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
				String key = entry.getKey().toLowerCase(Locale.ROOT);
				if (!key.contains("icon") && !key.equals("data") && !key.equals("value") && !key.equals("type") && !key.equals("success")) {
					saw |= countPayload(entry.getValue(), dest);
				}
			}
		}
		return saw;
	}

	private static String jsonItemId(JsonObject object) {
		JsonObject extra = Json.object(Json.object(object, "tag"), "ExtraAttributes");
		if (extra == null) {
			extra = Json.object(object, "ExtraAttributes");
		}
		if (extra == null) {
			extra = Json.object(Json.object(object, "components"), "minecraft:custom_data");
		}
		String id = skyblockId(extra, "id");
		for (String key : new String[]{"skyblock_id", "item_id", "itemId", "id", "item"}) {
			if (id == null) {
				id = skyblockId(object, key);
			}
		}
		return id;
	}

	private static String skyblockId(JsonObject object, String key) {
		String raw = Json.string(object, key);
		return raw.isBlank() || raw.contains(":") ? null : SkyblockRecipes.normalize(raw);
	}

	private static boolean enderKey(String key) {
		String lower = key.toLowerCase(Locale.ROOT);
		return lower.contains("ender_chest") || lower.contains("enderchest");
	}

	private static boolean backpackKey(String key) {
		String lower = key.toLowerCase(Locale.ROOT);
		return !lower.contains("icon") && (lower.equals("backpacks") || lower.contains("backpack") && lower.contains("content"));
	}

	private static CompoundTag readNbt(String data) {
		if (data.isBlank()) {
			return null;
		}
		String trimmed = data.trim();
		if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
			try {
				return TagParser.parseCompoundFully(trimmed);
			} catch (Exception ignored) {
			}
		}
		byte[] raw = decodeBase64(trimmed);
		try {
			return NbtIo.readCompressed(new ByteArrayInputStream(raw), NbtAccounter.unlimitedHeap());
		} catch (Exception ignored) {
		}
		try {
			return NbtIo.read(new DataInputStream(new ByteArrayInputStream(raw)), NbtAccounter.unlimitedHeap());
		} catch (Exception ignored) {
			return null;
		}
	}

	private static byte[] decodeBase64(String data) {
		String cleaned = data.replaceAll("\\s+", "");
		for (Base64.Decoder decoder : List.of(Base64.getDecoder(), Base64.getUrlDecoder(), Base64.getMimeDecoder())) {
			try {
				return decoder.decode(cleaned);
			} catch (IllegalArgumentException ignored) {
			}
		}
		return new byte[0];
	}

	/** The profile with the id {@code wanted}, or the selected one while that isn't known. */
	private static JsonObject profileOf(JsonObject root, UUID uuid, String wanted) {
		JsonArray profiles = Json.array(root, "profiles");
		if (profiles == null) {
			return null;
		}
		JsonObject first = null;
		for (JsonElement element : profiles) {
			JsonObject profile = element.isJsonObject() ? element.getAsJsonObject() : null;
			if (memberIn(profile, strip(uuid.toString())) == null) {
				continue;
			}
			if (wanted.isEmpty() ? Json.bool(profile, "selected") : strip(Json.string(profile, "profile_id")).equals(wanted)) {
				return profile;
			}
			if (first == null) {
				first = profile;
			}
		}
		return wanted.isEmpty() ? first : null;
	}

	private static JsonObject memberIn(JsonObject profile, String uuid) {
		JsonObject members = Json.object(profile, "members");
		if (members == null) {
			return null;
		}
		JsonObject direct = Json.object(members, uuid);
		if (direct != null) {
			return direct;
		}
		for (Map.Entry<String, JsonElement> entry : members.entrySet()) {
			if (strip(entry.getKey()).equals(uuid) && entry.getValue().isJsonObject()) {
				return entry.getValue().getAsJsonObject();
			}
		}
		return null;
	}

	/** An account's or profile's id without dashes. */
	private static String strip(String id) {
		return id.replace("-", "").toLowerCase(Locale.ROOT);
	}

	private static UUID uuidOf(Minecraft client) {
		return client.player != null ? client.player.getUUID() : client.getUser().getProfileId();
	}

	private static void fail() {
		status = ItemStorage.hasApiStorage() ? Status.READY : Status.ERROR;
	}
}

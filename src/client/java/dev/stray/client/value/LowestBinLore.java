package dev.stray.client.value;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.combat.OdinClicks;
import dev.stray.client.ui.PastSalesScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import com.google.gson.JsonParser;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lowest BIN in the lore: the cheapest BIN on the auction house for the hovered item, matched on
 * what moves its price (enchantments, stars, skins, recombobulator, gemstones, pet level and so
 * on). The matching is Coflnet's (the endpoint their own mod uses): it returns the item's key, the
 * key of the BIN it found and that of its median sale. When the BIN's key isn't the item's, there's
 * no exact one on the auction house, so the average of recent sales is shown instead: Coflnet's if it
 * has one for the same item, else what {@link PastSales} finds among the past week's auctions.
 *
 * <p>Look only: it reads the item's own data and asks Coflnet over HTTP, never anything in game.
 * The item's uuid and timestamp are left out of what's sent.
 */
public final class LowestBinLore {
	private static final String URL = "https://sky.coflnet.com/api/price/nbt";
	private static final long FRESH_MS = 5 * 60_000L;
	private static final long RETRY_MS = 30_000L;
	private static final long SPACING_MS = 300L;
	private static final long RATE_LIMIT_MS = 60_000L;
	private static final int CACHE_MAX = 1000;
	/** How long after its tooltip was drawn an item still counts as hovered. */
	private static final long HOVER_MS = 250L;
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	/** {@code <enchants> <reforge> <[attr, value],...> <TIER> <count>...}, as Coflnet writes its keys. */
	private static final Pattern KEY = Pattern.compile(
		"^(\\S*) (\\S+) (.*?) ?(COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL|VERY_SPECIAL|ULTIMATE|ADMIN|UNKNOWN) (\\d+)");
	private static final Pattern ATTR = Pattern.compile("\\[([^,\\]]+), ?([^\\]]*)\\]");

	private enum State {
		PENDING,
		DONE,
		NONE,
		FAILED
	}

	private record Entry(State state, long lbin, long median, boolean exact, boolean medianExact, long at) {
		static Entry of(State state) {
			return new Entry(state, 0L, 0L, false, false, System.currentTimeMillis());
		}
	}

	private static final Map<String, Entry> CACHE = new ConcurrentHashMap<>();
	/** The item waiting for its request: only the latest hover, so a sweep over a chest is one request. */
	private static volatile Wanted wanted;
	private static volatile boolean inFlight;
	private static volatile long nextAt;

	private record Wanted(String key, String body) {
	}

	private LowestBinLore() {
	}

	/** The lore with the price lines at the bottom, or null to leave it as it is. */
	public static List<Component> withPrice(ItemStack stack, List<Component> lines) {
		if (!StrayConfig.get().lowestBinLore || !SkyblockLocation.inSkyblock || stack == null || stack.isEmpty() || lines == null) {
			return null;
		}
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null || data.isEmpty()) {
			return null;
		}
		CompoundTag extra = data.copyTag();
		if (extra.getString("id").orElse("").isEmpty()) {
			return null;
		}
		hovered = stack;
		hoveredAt = System.currentTimeMillis();
		extra.remove("uuid");
		extra.remove("timestamp");
		String key = extra + "#" + stack.getCount();
		Entry entry = CACHE.get(key);
		long now = System.currentTimeMillis();
		boolean stale = entry == null
			|| (entry.state == State.FAILED && now - entry.at > RETRY_MS)
			|| (entry.state != State.PENDING && entry.state != State.FAILED && now - entry.at > FRESH_MS);
		if (stale) {
			want(key, stack, extra);
			pump();
		}
		if (entry == null || entry.state == State.PENDING) {
			return withLines(lines, List.of(grey("Lowest BIN: checking...")));
		}
		if (entry.state != State.DONE) {
			// Not an auction house item (Bazaar items, most books), or Coflnet didn't answer.
			return null;
		}
		List<Component> add = new ArrayList<>();
		if (entry.exact && entry.lbin > 0) {
			add.add(Component.literal("Lowest BIN: ").withStyle(ChatFormatting.GOLD)
				.append(Component.literal(coins(entry.lbin)).withStyle(ChatFormatting.YELLOW)));
		} else if (entry.medianExact && entry.median > 0) {
			add.add(Component.literal("Avg sold: ").withStyle(ChatFormatting.GOLD)
				.append(Component.literal(coins(entry.median)).withStyle(ChatFormatting.YELLOW))
				.append(Component.literal(" (no exact BIN)").withStyle(ChatFormatting.DARK_GRAY)));
		} else {
			// Coflnet's "closest match" can be a cheaper build (a 1.3B Hyperion for a 3B one), so the
			// past week's sales are compared here, and without any the item's parts are added up.
			Estimate estimate = estimate(key, stack, data);
			if (estimate == null) {
				add.add(grey("Est. value: checking past sales..."));
			} else if (estimate.value <= 0) {
				add.add(grey("Lowest BIN: no exact match or recent sales"));
			} else {
				String sales = estimate.sales + (estimate.exact ? " matching" : " similar") + (estimate.sales == 1 ? " sale" : " sales") + " this week";
				add.add(Component.literal(estimate.exact ? "Avg sold: " : "Est. value: ").withStyle(ChatFormatting.GOLD)
					.append(Component.literal(coins(Math.round(estimate.value))).withStyle(ChatFormatting.YELLOW))
					.append(Component.literal(estimate.sales > 0 ? " (" + sales + ")"
						: estimate.from.failed() ? " (from its parts)" : " (no sales like it, from its parts)").withStyle(ChatFormatting.DARK_GRAY)));
			}
		}
		InputConstants.Key bound = OdinClicks.parseKey(StrayConfig.get().pastSalesKey);
		if (bound != InputConstants.UNKNOWN) {
			add.add(grey("[" + OdinClicks.keyLabel(bound) + "] past sales"));
		}
		return withLines(lines, add);
	}

	/** The item whose tooltip was last drawn, and when: the one under the mouse, in any menu. */
	private static ItemStack hovered = ItemStack.EMPTY;
	private static long hoveredAt;

	/** The past sales key over an item in a container opens its past sales; true when it did. */
	public static boolean openSales(Screen screen, InputConstants.Key pressed) {
		if (!StrayConfig.get().lowestBinLore || pressed == InputConstants.UNKNOWN || !pressed.equals(OdinClicks.parseKey(StrayConfig.get().pastSalesKey))
			|| hovered.isEmpty() || System.currentTimeMillis() - hoveredAt > HOVER_MS) {
			return false;
		}
		Minecraft.getInstance().gui.setScreen(new PastSalesScreen(screen, hovered.copy()));
		return true;
	}

	/** {@code sales} is 0 when it's only the sum of the item's parts. */
	private record Estimate(ItemValue.Data prices, String tag, PastSales.Sales from, double value, int sales, boolean exact) {
	}

	private static final Map<String, Estimate> ESTIMATES = new ConcurrentHashMap<>();

	/**
	 * What the item sells for going by the past week's auctions, else its value from its parts (base
	 * item, enchants, stars, gems, scrolls, skins...), the way Container value works it out. Null
	 * while prices or sales load, value 0 when it can't be priced. Kept until either refreshes.
	 */
	private static Estimate estimate(String key, ItemStack stack, CustomData data) {
		ItemValue.Data prices = ItemPrices.get();
		if (prices == null) {
			return null;
		}
		Estimate cached = ESTIMATES.get(key);
		if (cached != null && cached.prices == prices && (cached.tag == null || PastSales.get(cached.tag, prices) == cached.from)) {
			return cached;
		}
		double value = 0;
		int count = 0;
		boolean exact = false;
		String tag = null;
		PastSales.Sales sales = PastSales.NONE;
		try {
			JsonElement json = new Dynamic<>(NbtOps.INSTANCE, data.copyTag()).convert(JsonOps.INSTANCE).getValue();
			if (json.isJsonObject()) {
				JsonObject extra = json.getAsJsonObject();
				tag = PastSales.tag(extra);
				if (tag != null) {
					sales = PastSales.get(tag, prices);
					if (sales == null) {
						return null;
					}
					PastSales.Item item = PastSales.item(extra, sales.prices());
					PastSales.Estimate sold = item == null ? null : PastSales.estimate(item, sales.list());
					if (sold != null) {
						value = sold.value() * stack.getCount();
						count = sold.sales();
						exact = sold.exact();
					}
				}
				if (count == 0) {
					value = fromParts(extra, stack, prices);
				}
			}
		} catch (RuntimeException e) {
			value = 0;
		}
		if (ESTIMATES.size() > CACHE_MAX) {
			ESTIMATES.clear();
		}
		Estimate estimate = new Estimate(prices, tag, sales, value, count, exact);
		ESTIMATES.put(key, estimate);
		return estimate;
	}

	private static double fromParts(JsonObject extra, ItemStack stack, ItemValue.Data prices) {
		String last = "";
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore != null) {
			for (Component line : lore.lines()) {
				String text = line.getString().replaceAll("\u00A7.", "").trim();
				if (!text.isEmpty()) {
					last = text;
				}
			}
		}
		String name = stack.getHoverName().getString().replaceAll("\u00A7.", "").trim();
		ItemValue.Result result = ItemValue.of(prices, extra, name, last, stack.getCount(), ItemValue.RESALE, true);
		return result == null ? 0 : result.total();
	}

	private static List<Component> withLines(List<Component> lines, List<Component> add) {
		List<Component> out = new ArrayList<>(lines.size() + add.size() + 1);
		out.addAll(lines);
		out.add(Component.empty());
		out.addAll(add);
		return out;
	}

	private static Component grey(String text) {
		return Component.literal(text).withStyle(ChatFormatting.DARK_GRAY);
	}

	// ------------------------------------------------------------------ requests

	/** Builds the request for this item (Coflnet reads the 1.8 inventory layout) and makes it the next one. */
	private static void want(String key, ItemStack stack, CompoundTag extra) {
		Wanted current = wanted;
		if (current != null && current.key.equals(key)) {
			return;
		}
		try {
			CompoundTag display = new CompoundTag();
			display.putString("Name", stack.getHoverName().getString());
			ListTag lore = new ListTag();
			ItemLore itemLore = stack.get(DataComponents.LORE);
			if (itemLore != null) {
				for (Component line : itemLore.lines()) {
					lore.add(StringTag.valueOf(line.getString()));
				}
			}
			display.put("Lore", lore);
			CompoundTag tag = new CompoundTag();
			tag.put("ExtraAttributes", extra);
			tag.put("display", display);
			CompoundTag item = new CompoundTag();
			item.put("id", ShortTag.valueOf((short) 1));
			item.put("Count", ByteTag.valueOf((byte) Math.min(127, stack.getCount())));
			item.put("Damage", ShortTag.valueOf((short) 0));
			item.put("tag", tag);
			ListTag items = new ListTag();
			items.add(item);
			CompoundTag root = new CompoundTag();
			root.put("i", items);
			ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			NbtIo.writeCompressed(root, bytes);
			JsonObject body = new JsonObject();
			body.addProperty("chestName", "Tooltip");
			body.addProperty("fullInventoryNbt", Base64.getEncoder().encodeToString(bytes.toByteArray()));
			wanted = new Wanted(key, body.toString());
		} catch (Exception e) {
			CACHE.put(key, Entry.of(State.FAILED));
		}
	}

	/** Sends the waiting request if none is out and the spacing (or a rate limit) allows. */
	private static void pump() {
		Wanted next = wanted;
		if (next == null || inFlight || System.currentTimeMillis() < nextAt) {
			return;
		}
		wanted = null;
		inFlight = true;
		if (CACHE.size() > CACHE_MAX) {
			CACHE.clear();
		}
		CACHE.put(next.key, Entry.of(State.PENDING));
		HttpRequest request = HttpRequest.newBuilder(URI.create(URL))
			.timeout(Duration.ofSeconds(10))
			.header("Content-Type", "application/json")
			.header("User-Agent", "Stray")
			.POST(HttpRequest.BodyPublishers.ofString(next.body))
			.build();
		HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).whenComplete((response, error) -> {
			long now = System.currentTimeMillis();
			nextAt = now + SPACING_MS;
			if (error != null || response == null) {
				CACHE.put(next.key, Entry.of(State.FAILED));
			} else if (response.statusCode() == 429) {
				nextAt = now + RATE_LIMIT_MS;
				CACHE.put(next.key, Entry.of(State.FAILED));
			} else if (response.statusCode() != 200) {
				CACHE.put(next.key, Entry.of(State.FAILED));
			} else {
				CACHE.put(next.key, parse(response.body()));
			}
			inFlight = false;
		});
	}

	private static Entry parse(String body) {
		try {
			JsonElement root = JsonParser.parseString(body);
			if (!root.isJsonArray()) {
				return Entry.of(State.NONE);
			}
			JsonArray array = root.getAsJsonArray();
			if (array.isEmpty() || !array.get(0).isJsonObject()) {
				return Entry.of(State.NONE);
			}
			JsonObject price = array.get(0).getAsJsonObject();
			long lbin = number(price, "lbin");
			long median = number(price, "median");
			if (lbin <= 0 && median <= 0) {
				return Entry.of(State.NONE);
			}
			String itemKey = text(price, "itemKey");
			boolean exact = sameItem(itemKey, text(price, "lbinKey"));
			boolean medianExact = sameItem(itemKey, text(price, "medianKey"));
			return new Entry(State.DONE, lbin, median, exact, medianExact, System.currentTimeMillis());
		} catch (Exception e) {
			return Entry.of(State.FAILED);
		}
	}

	/** Two Coflnet keys for the same item: same enchantments, reforge, attributes and tier. */
	static boolean sameItem(String a, String b) {
		Matcher ma = KEY.matcher(a == null ? "" : a);
		Matcher mb = KEY.matcher(b == null ? "" : b);
		if (!ma.find() || !mb.find()) {
			return a != null && a.equals(b);
		}
		return split(ma.group(1)).equals(split(mb.group(1)))
			&& ma.group(2).equals(mb.group(2))
			&& attrs(ma.group(3)).equals(attrs(mb.group(3)))
			&& ma.group(4).equals(mb.group(4));
	}

	private static Set<String> split(String list) {
		Set<String> out = new TreeSet<>();
		for (String part : list.split(",")) {
			if (!part.isBlank()) {
				out.add(part.trim());
			}
		}
		return out;
	}

	private static Set<String> attrs(String list) {
		Set<String> out = new TreeSet<>();
		Matcher m = ATTR.matcher(list);
		while (m.find()) {
			out.add(m.group(1).trim() + "=" + m.group(2).trim());
		}
		return out;
	}

	private static long number(JsonObject object, String name) {
		JsonElement value = object.get(name);
		return value == null || value.isJsonNull() ? 0L : value.getAsLong();
	}

	private static String text(JsonObject object, String name) {
		JsonElement value = object.get(name);
		return value == null || value.isJsonNull() ? null : value.getAsString();
	}

	static String coins(long value) {
		if (value >= 1_000_000_000L) {
			return String.format(java.util.Locale.ROOT, "%.2fB", value / 1e9);
		}
		if (value >= 1_000_000L) {
			return String.format(java.util.Locale.ROOT, "%.2fM", value / 1e6);
		}
		if (value >= 10_000L) {
			return String.format(java.util.Locale.ROOT, "%.1fk", value / 1e3);
		}
		return String.format(java.util.Locale.ROOT, "%,d", value);
	}
}

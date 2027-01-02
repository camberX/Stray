package dev.stray.client.value;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.List;

/** The past week's sales of one item, each set against it: what the past sales menu shows. */
public final class SalesView {
	/** One sale; {@code price} is for one item, {@code like} that it's close enough to compare. */
	public record Row(double price, String name, long end, boolean bin, int count, boolean like, List<String> differences) {
	}

	private final JsonObject extra;
	private final String tag;
	private PastSales.Sales from;
	private List<Row> rows;

	public SalesView(ItemStack stack) {
		JsonObject read = null;
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data != null && !data.isEmpty()) {
			JsonElement json = new Dynamic<>(NbtOps.INSTANCE, data.copyTag()).convert(JsonOps.INSTANCE).getValue();
			read = json.isJsonObject() ? json.getAsJsonObject() : null;
		}
		extra = read;
		tag = read == null ? null : PastSales.tag(read);
	}

	/** False for kinds with too many variants to list (enchanted books, potions, attribute shards). */
	public boolean listed() {
		return tag != null;
	}

	/** Coflnet didn't answer; asked again by itself. */
	public boolean failed() {
		return from != null && from.failed();
	}

	/** Newest first, or null while they load. */
	public List<Row> rows() {
		ItemValue.Data prices = ItemPrices.get();
		PastSales.Sales sales = tag == null || prices == null ? null : PastSales.get(tag, prices);
		if (sales != null && sales != from) {
			from = sales;
			rows = compare(sales);
		}
		return rows;
	}

	private List<Row> compare(PastSales.Sales sales) {
		PastSales.Item item = null;
		try {
			item = sales.prices() == null ? null : PastSales.item(extra, sales.prices());
		} catch (RuntimeException odd) {
			// Can't be split into parts: the sales are still worth a look.
		}
		List<Row> out = new ArrayList<>(sales.list().size());
		for (PastSales.Sale sale : sales.list()) {
			out.add(new Row(sale.price(), sale.name(), sale.end(), sale.bin(), sale.count(), item != null && PastSales.like(item, sale),
				item == null ? List.of() : PastSales.differences(item, sale.item())));
		}
		return out;
	}

	/** The middle price of these sales. */
	public static double median(List<Row> rows) {
		return rows.isEmpty() ? 0 : PastSales.median(rows.stream().mapToDouble(Row::price).toArray());
	}
}

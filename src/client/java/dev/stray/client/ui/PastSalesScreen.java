package dev.stray.client.ui;

import dev.stray.client.render.GuiDraw;
import dev.stray.client.value.SalesView;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * What an item sold for in the past week: the sales like it, or all of them, with what each had
 * that yours doesn't. Opened with the Lowest BIN key over an item; closing it goes back to the menu
 * it was opened from, which stays open on the server meanwhile.
 */
public final class PastSalesScreen extends SubScreen {
	private static final float ROW_H = 24f;
	private static final int ROWS = 9;
	private static final int PRICE = 0xFFFFAA00;
	private static final int MORE = 0xFF6FCF7C;
	private static final int LESS = 0xFFE07A7A;

	private final ItemStack stack;
	private final SalesView sales;
	private List<SalesView.Row> all;
	private List<SalesView.Row> like = List.of();
	/** Null until picked: then sales like this one when there are any, else all. */
	private Boolean onlyLike;

	public PastSalesScreen(Screen parent, ItemStack stack) {
		super("Past sales", parent, 430f);
		this.stack = stack;
		this.sales = new SalesView(stack);
	}

	@Override
	public void onClose() {
		// The server closed or changed the menu in the meantime: nothing to go back to.
		if (parent instanceof AbstractContainerScreen<?> menu && (minecraft.player == null || minecraft.player.containerMenu != menu.getMenu())) {
			minecraft.gui.setScreen(null);
			return;
		}
		super.onClose();
	}

	@Override
	protected float body(float x, float y, float w) {
		List<SalesView.Row> now = sales.rows();
		if (now != all) {
			all = now;
			like = now == null ? List.of() : now.stream().filter(SalesView.Row::like).toList();
		}
		boolean narrow = onlyLike == null ? !like.isEmpty() : onlyLike;
		List<SalesView.Row> shown = all == null ? List.of() : narrow ? like : all;

		graphics.item(stack, Math.round(x), Math.round(y + 2f));
		float chips = 0f;
		if (all != null && !all.isEmpty()) {
			String one = "Like yours " + like.size();
			String every = "All " + all.size();
			chips = chipWidth(one) + 5f + chipWidth(every);
			float cx = x + w - chips;
			cx += chip(one, cx, y + 1f, narrow, () -> onlyLike = true) + 5f;
			chip(every, cx, y + 1f, !narrow, () -> onlyLike = false);
		}
		GuiDraw.text(graphics, font, cut(styled(stack.getHoverName()), w - 22f - chips - 8f), x + 22f, Math.round(GuiDraw.middle(y, ROW)), TEXT, false);
		y += ROW + 8f;

		if (!shown.isEmpty()) {
			double low = shown.stream().mapToDouble(SalesView.Row::price).min().orElse(0);
			double high = shown.stream().mapToDouble(SalesView.Row::price).max().orElse(0);
			float each = (w - 2 * GAP) / 3f;
			fact("Typical", SalesView.median(shown), x, y, each);
			fact("Lowest", low, x + each + GAP, y, each);
			fact("Highest", high, x + 2 * (each + GAP), y, each);
			y += 30f + 8f;
		}
		float h = listHeight(y, 0f, ROW_H, ROWS, 3);
		List<SalesView.Row> rows = shown;
		return list(narrow ? "like" : "all", rows.size(), ROW_H, x, y, w, h, empty(narrow), (i, rx, ry, rw, rh, hot) -> row(rows.get(i), rx, ry, rw, hot));
	}

	private String empty(boolean narrow) {
		if (!sales.listed()) {
			return "Sales of this kind of item can't be looked up";
		}
		if (all == null) {
			return "Loading the past week's sales...";
		}
		if (sales.failed() && all.isEmpty()) {
			return "Coflnet didn't answer, trying again in a minute";
		}
		return narrow && !all.isEmpty() ? "None like yours sold this week" : "None sold on the auction house this week";
	}

	private void fact(String label, double price, float x, float y, float w) {
		card(x, y, w, 30f, false, false);
		GuiDraw.small(graphics, font, label, x + 8f, y + 4f, ink(MUTED));
		text(MarketSearchScreen.coins(price), x + 8f, y + 12f, 16f, PRICE);
	}

	private void row(SalesView.Row sale, float x, float y, float w, boolean hot) {
		String price = MarketSearchScreen.coins(sale.price());
		text(price, x + 8f, y, ROW_H, PRICE);
		float left = x + 8f + Math.max(52f, textWidth(price) + 10f);
		String when = ago(sale.end()) + (sale.bin() ? "" : ", bid");
		float right = x + w - 8f - textWidth(when);
		text(when, right, y, ROW_H, MUTED);
		if (sale.count() > 1) {
			String count = "each of " + sale.count();
			text(count, left, y, ROW_H, MUTED);
			left += textWidth(count) + 8f;
		}
		float room = right - 10f - left;
		List<String> parts = sale.differences();
		if (parts.isEmpty()) {
			text(fit(sale.like() ? "Same as yours" : sale.name(), room), left, y, ROW_H, TEXT);
			return;
		}
		// As many as fit, the rest counted; all of them in the tooltip.
		float end = left + room;
		for (int i = 0; i < parts.size(); i++) {
			String part = parts.get(i);
			String rest = "+" + (parts.size() - i) + " more";
			float need = textWidth(part) + (i + 1 < parts.size() ? 8f + textWidth("+" + (parts.size() - i - 1) + " more") : 0f);
			if (left + need > end) {
				text(i == 0 ? fit(part, room) : rest, left, y, ROW_H, i == 0 ? color(part) : MUTED);
				break;
			}
			text(part, left, y, ROW_H, color(part));
			left += textWidth(part) + 8f;
		}
		if (hot) {
			List<Component> lines = new ArrayList<>();
			lines.add(Component.literal(sale.name()));
			lines.add(Component.literal("Compared to yours:").withStyle(ChatFormatting.GRAY));
			for (String part : parts) {
				lines.add(Component.literal(part).withStyle(part.startsWith("+") ? ChatFormatting.GREEN : ChatFormatting.RED));
			}
			graphics.setComponentTooltipForNextFrame(Minecraft.getInstance().font, lines, mouseX, mouseY);
		}
	}

	private static int color(String part) {
		return part.startsWith("+") ? MORE : LESS;
	}

	/** A styled name cut to {@code max} wide, its colours kept. */
	private Component cut(Component name, float max) {
		if (font.width(name) <= max) {
			return name;
		}
		net.minecraft.network.chat.MutableComponent out = Component.empty();
		{
			font.substrByWidth(name, Math.max(10, (int) max - 8)).visit((style, text) -> {
				out.append(Component.literal(text).setStyle(style));
				return java.util.Optional.empty();
			}, net.minecraft.network.chat.Style.EMPTY);
		}
		return out.append(MenuFont.shadow("..."));
	}

	private static String ago(long end) {
		if (end <= 0L) {
			return "";
		}
		long minutes = Math.max(0L, (System.currentTimeMillis() - end) / 60_000L);
		return minutes < 60 ? minutes + "m ago" : minutes < 48 * 60 ? minutes / 60 + "h ago" : minutes / 1440 + "d ago";
	}
}

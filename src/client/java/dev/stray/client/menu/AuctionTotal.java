package dev.stray.client.menu;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.mixin.AbstractContainerScreenAccessor;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.slayer.SlayerMayor;
import dev.stray.client.ui.ContainerChrome;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Auction total: beside your own auctions ("Manage Auctions"), the coins you'd claim if every one of
 * them sold, after the claim tax. Look only: it reads the lore on screen and never clicks.
 */
public final class AuctionTotal {
	private static final Pattern TITLE = Pattern.compile("(?:\\(\\d+/\\d+\\) )?Manage Auctions(?: \\(\\d+/\\d+\\))?");
	private static final Pattern PRICE = Pattern.compile("(Sold for|Buy it now|Top bid|Highest bid|Starting bid): ([\\d,.]+)([kKmMbB]?)(?: coins?)?");
	private static final Pattern SELLER = Pattern.compile("Seller: (?:\\[[^]]+] ?)?(\\w{1,16}).*");
	private static final int WIDTH = 150;
	private static final int MIN_WIDTH = 84;
	private static final int PAD = 6;
	private static final int ROW = 11;
	private static final long CHECK_MS = 200;
	/** Sales up to this much are claimed without tax, and the tax never takes a sale below it. */
	private static final double TAX_FREE = 1_000_000d;
	private static final double TAX = 0.01d;

	enum State {
		LISTED,
		SOLD,
		EXPIRED
	}

	/** One auction as its lore shows it. {@code noBids}: a bid auction counted at its starting bid. */
	record Auction(State state, double price, boolean noBids, String seller) {
	}

	/** What the panel shows. {@code claim} is your own total after tax. */
	private record Total(int count, double claim, double ready, double listed, double tax, double coop, int coopCount, int expired, int noBids) {
	}

	private static AbstractContainerScreen<?> shown;
	private static Total total;
	private static long nextCheck;
	private static boolean pressed;
	private static int x, y, w, h;

	private AuctionTotal() {
	}

	private static boolean applies(AbstractContainerScreen<?> screen) {
		return StrayConfig.get().auctionTotal && SkyblockLocation.inSkyblock && screen instanceof ContainerScreen
			&& TITLE.matcher(plain(screen.getTitle().getString())).matches();
	}

	private static String plain(String text) {
		return text.replaceAll("\u00A7.", "").trim();
	}

	/** Reads one auction from its plain lore lines, or null when the item isn't an auction (a menu button). */
	static Auction read(List<String> lore) {
		String kind = null;
		double price = 0;
		String seller = "";
		String status = "";
		for (String line : lore) {
			Matcher m = PRICE.matcher(line);
			if (m.matches()) {
				if (kind == null || !m.group(1).equals("Starting bid")) {
					kind = m.group(1);
					price = number(m.group(2), m.group(3));
				}
				continue;
			}
			Matcher by = SELLER.matcher(line);
			if (by.matches()) {
				seller = by.group(1);
			} else if (line.startsWith("Status:")) {
				status = line.substring(7).toLowerCase(Locale.ROOT);
			}
		}
		if (kind == null || price <= 0) {
			return null;
		}
		boolean noBids = kind.equals("Starting bid");
		State state = status.contains("sold") ? State.SOLD
			: status.contains("expired") ? State.EXPIRED
			: status.contains("ended") ? (kind.equals("Top bid") || kind.equals("Highest bid") ? State.SOLD : State.EXPIRED)
			: State.LISTED;
		return new Auction(state, price, noBids, seller);
	}

	private static double number(String digits, String unit) {
		try {
			double value = Double.parseDouble(digits.replace(",", ""));
			return switch (unit.toLowerCase(Locale.ROOT)) {
				case "k" -> value * 1e3;
				case "m" -> value * 1e6;
				case "b" -> value * 1e9;
				default -> value;
			};
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	/** What claiming a sale of {@code price} costs. */
	static double tax(double price, double multiplier) {
		return Math.max(0, Math.min(price * TAX * multiplier, price - TAX_FREE));
	}

	private static void update(AbstractContainerScreen<?> screen) {
		long now = System.currentTimeMillis();
		if (screen != shown) {
			shown = screen;
			total = null;
			nextCheck = 0;
		}
		if (now < nextCheck) {
			return;
		}
		nextCheck = now + CHECK_MS;
		List<Auction> auctions = new ArrayList<>();
		for (Slot slot : screen.getMenu().slots) {
			ItemLore lore = slot.container instanceof Inventory ? null : slot.getItem().get(DataComponents.LORE);
			if (lore == null) {
				continue;
			}
			List<String> lines = new ArrayList<>();
			for (Component line : lore.lines()) {
				lines.add(plain(line.getString()));
			}
			Auction auction = read(lines);
			if (auction != null) {
				auctions.add(auction);
			}
		}
		total = sum(auctions, Minecraft.getInstance().getUser().getName(), SlayerMayor.get().taxes());
	}

	private static Total sum(List<Auction> auctions, String own, double taxes) {
		int count = 0;
		int coopCount = 0;
		int expired = 0;
		int noBids = 0;
		double ready = 0;
		double listed = 0;
		double tax = 0;
		double coop = 0;
		for (Auction auction : auctions) {
			boolean mine = auction.seller.isEmpty() || auction.seller.equalsIgnoreCase(own);
			if (auction.state == State.EXPIRED) {
				expired += mine ? 1 : 0;
				continue;
			}
			double cut = tax(auction.price, taxes);
			if (!mine) {
				coopCount++;
				coop += auction.price - cut;
				continue;
			}
			count++;
			tax += cut;
			noBids += auction.noBids ? 1 : 0;
			if (auction.state == State.SOLD) {
				ready += auction.price;
			} else {
				listed += auction.price;
			}
		}
		return new Total(count, ready + listed - tax, ready, listed, tax, coop, coopCount, expired, noBids);
	}

	/** Draws the panel; called while the screen draws, after its slots. */
	public static void extract(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics) {
		w = 0;
		if (!applies(screen)) {
			return;
		}
		update(screen);
		AbstractContainerScreenAccessor box = (AbstractContainerScreenAccessor) screen;
		int left = box.stray$leftPos() + box.stray$imageWidth() + ContainerChrome.margin(screen) + 4;
		int room = screen.width - left - 4;
		if (total == null || room < MIN_WIDTH) {
			return; // no space beside the menu at this GUI scale
		}
		Theme.refresh();
		Font font = Minecraft.getInstance().font;
		Total now = total;
		List<String[]> rows = new ArrayList<>();
		rows.add(new String[]{"Ready to claim", ContainerValue.coins(now.ready)});
		rows.add(new String[]{"Still listed", ContainerValue.coins(now.listed)});
		if (now.tax > 0) {
			rows.add(new String[]{"Claim tax", "-" + ContainerValue.coins(now.tax)});
		}
		if (now.coopCount > 0) {
			rows.add(new String[]{"Co-op (" + now.coopCount + ")", ContainerValue.coins(now.coop)});
		}
		List<String> notes = new ArrayList<>();
		if (now.noBids > 0) {
			notes.add(now.noBids + " without bids, at starting bid");
		}
		if (now.expired > 0) {
			notes.add(now.expired + " expired, not counted");
		}
		x = left;
		y = box.stray$topPos();
		w = Math.min(WIDTH, room);
		h = 36 + rows.size() * ROW + (notes.isEmpty() ? 0 : 3 + notes.size() * 10) + 3;
		int inner = w - PAD * 2;
		GuiDraw.panel(graphics, x, y, w, h, 5, Theme.HUD_WINDOW, Theme.HUD_LINE, Theme.ACCENT);
		String count = String.valueOf(now.count);
		int countW = GuiDraw.smallWidth(font, count);
		GuiDraw.small(graphics, font, ContainerValue.fit(font, "If everything sells", inner - countW - 4), x + PAD, y + 5, Theme.ACCENT);
		GuiDraw.small(graphics, font, count, x + PAD + inner - countW, y + 5, Theme.MUTED);
		String exact = String.format(Locale.ROOT, "%,d coins", Math.round(now.claim));
		if (GuiDraw.smallWidth(font, exact) > inner) {
			exact = ContainerValue.coins(now.claim) + " coins";
		}
		GuiDraw.small(graphics, font, exact, x + PAD, y + 18, Theme.TEXT);
		GuiDraw.fill(graphics, x + PAD, y + 30, inner, 0.5f, Theme.HUD_LINE);
		float rowY = y + 35;
		for (String[] row : rows) {
			int valueW = GuiDraw.smallWidth(font, row[1]);
			GuiDraw.small(graphics, font, ContainerValue.fit(font, row[0], inner - valueW - 4), x + PAD, rowY, Theme.MUTED);
			GuiDraw.small(graphics, font, row[1], x + PAD + inner - valueW, rowY, Theme.TEXT);
			rowY += ROW;
		}
		rowY += 2;
		for (String note : notes) {
			GuiDraw.small(graphics, font, ContainerValue.fit(font, note, inner), x + PAD, rowY, Theme.MUTED);
			rowY += 10;
		}
	}

	/** The panel lies outside the menu: without this, a click on it would throw the held item. */
	public static boolean mouseClicked(AbstractContainerScreen<?> screen, double mouseX, double mouseY) {
		pressed = w > 0 && screen == shown && applies(screen) && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
		return pressed;
	}

	public static boolean mouseReleased() {
		boolean ours = pressed;
		pressed = false;
		return ours;
	}
}

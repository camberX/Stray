package dev.stray.client.dungeon;

import dev.stray.client.dungeon.PartyFinderStats.ArmorSet;
import dev.stray.client.dungeon.PartyFinderStats.Data;
import dev.stray.client.dungeon.PartyFinderStats.Floor;
import dev.stray.client.dungeon.PartyFinderStats.Pet;
import dev.stray.client.dungeon.PartyFinderStats.Shard;
import dev.stray.client.dungeon.PartyFinderStats.Stat;
import dev.stray.client.mixin.ChatComponentAccessor;
import dev.stray.client.profile.ProfileViewer;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Party stats as a banner in chat: lines that fade in the accent colour, the player's head and
 * name in the middle, two columns of stats and buttons at the bottom. Only you see it.
 */
final class PartyStatsChat {
	static final int WHITE = 0xF4F7FB;
	static final int DIM = 0x8B93A7;
	static final int DOT = 0x6A6F7D;
	static final int RED = 0xFF5555;
	static final int GREEN = 0x3DDC84;
	static final int GOLD = 0xFFAA00;
	static final int PURPLE = 0xC77DFF;
	static final int BLUE = 0x2FB5FF;
	/** The far ends of the lines: almost the chat's own black. */
	private static final int EDGE = 0x1E1F24;
	private static final int SPACE = 4;
	private static final int MAX_WIDTH = 316;
	private static final int INDENT = SPACE * 2;

	private PartyStatsChat() {
	}

	/** The two ends of every fade: the accent colour, lighter at the start. */
	static int[] fade() {
		Theme.refresh();
		int accent = bright(Theme.ACCENT);
		return new int[] {Theme.mix(accent, 0xFFFFFF, 0.4f) & 0xFFFFFF, accent};
	}

	/** The same colour, but never too dark to read on the chat's black. */
	private static int bright(int rgb) {
		int r = rgb >> 16 & 0xFF;
		int g = rgb >> 8 & 0xFF;
		int b = rgb & 0xFF;
		int max = Math.max(1, Math.max(r, Math.max(g, b)));
		float up = Math.max(1f, 235f / max);
		return Math.min(255, Math.round(r * up)) << 16 | Math.min(255, Math.round(g * up)) << 8 | Math.min(255, Math.round(b * up));
	}

	/** The banner. On the render thread: it measures text to line things up. */
	static List<Component> lines(Data data) {
		Minecraft client = Minecraft.getInstance();
		Font font = client.font;
		ChatComponentAccessor chat = (ChatComponentAccessor) client.gui.hud.getChat();
		int width = Math.min(MAX_WIDTH, (int) (chat.stray$chatWidth() / Math.max(0.1, chat.stray$chatScale())) - 4);
		int[] fade = fade();

		List<Component> out = new ArrayList<>();
		MutableComponent title = Component.empty().append(head(data)).append(" ").append(gradient(data.shownName(), fade[0], fade[1], true));
		out.add(ruled(font, title, width, fade[1]));

		MutableComponent about = Component.empty();
		if (!data.role().isBlank()) {
			about.append(text(data.role(), fade[0]));
		}
		if (Stat.CATA.on()) {
			dot(about).append(text("Cata ", DIM)).append(bold(String.valueOf(data.cata()), WHITE));
		}
		if (Stat.AVERAGE.on()) {
			dot(about).append(text("Avg ", DIM)).append(bold(String.format(Locale.ROOT, "%.1f", data.average()), WHITE));
		}
		if (!about.getSiblings().isEmpty()) {
			out.add(Component.empty().append(spaces(Math.max(0, (width - font.width(about)) / 2))).append(about));
		}

		grid(out, font, cells(data, font, width - INDENT), width);

		MutableComponent actions = Component.empty().append(button("[Profile]", fade[0], "/stray pv " + data.name(), "Opens the profile viewer"));
		if (data.joined()) {
			actions.append("  ").append(button("[Kick]", RED, "/party kick " + data.name(), "Kicks them from the party"));
		}
		out.add(ruled(font, actions, width, fade[1]));
		return out;
	}

	private static List<Component> cells(Data data, Font font, int room) {
		List<Component> cells = new ArrayList<>();
		if (Stat.MP.on()) {
			cells.add(data.mp() < 0 ? icon("✦", PURPLE).append(text("API off", RED)) : icon("✦", PURPLE).append(bold(comma(data.mp()), WHITE)).append(text(" MP", DIM)));
		}
		if (Stat.SECRETS.on()) {
			MutableComponent cell = icon("✧", GREEN).append(bold(compact(data.secrets()), WHITE)).append(text(" secrets", DIM));
			if (data.runs() > 0) {
				cell.append(text(String.format(Locale.ROOT, "  %.1f a run", data.secrets() / (double) data.runs()), GREEN));
			}
			cells.add(hover(cell, text(comma(data.secrets()) + " secrets in " + comma(data.runs()) + " runs", WHITE)));
		}
		if (Stat.FLOORS.on()) {
			cells.add(floor(data.master(), "No Master Mode", RED));
			cells.add(floor(data.normal(), "No Catacombs", GREEN));
		}
		if (Stat.BLOOD.on()) {
			cells.add(icon("☠", RED).append(bold(data.blood() == null ? "?" : compact(data.blood()), WHITE)).append(text(" blood mobs", DIM)));
		}
		if (Stat.POWER.on()) {
			cells.add(icon("✹", BLUE).append(text(data.power().isBlank() ? "No power stone" : data.power(), data.power().isBlank() ? DIM : WHITE)));
		}
		if (Stat.ARROW.on()) {
			cells.add(icon("➶", GOLD).append(text(data.arrow().isBlank() ? "Arrow unknown" : data.arrow(), data.arrow().isBlank() ? DIM : WHITE)));
		}
		if (Stat.PETS.on()) {
			cells.addAll(pets(data, font, room));
		}
		if (Stat.ARMOR.on()) {
			cells.add(armor(data));
		}
		if (Stat.SHARDS.on()) {
			cells.addAll(shards(data, font, room));
		}
		return cells;
	}

	// ------------------------------------------------------------------ cells

	private static Component floor(List<Floor> floors, String none, int color) {
		Floor best = PartyFinderStats.best(floors);
		if (best == null) {
			return icon("☠", color).append(text(none, DIM));
		}
		MutableComponent all = Component.empty();
		for (Floor floor : floors) {
			if (!all.getSiblings().isEmpty()) {
				all.append("\n");
			}
			all.append(bold(floor.name(), color));
			all.append(floor.completions() <= 0 ? text("  never done", DIM)
				: text("  " + PartyFinderStats.clock(floor.sPlus()), WHITE).append(text("  x" + comma(floor.completions()), DIM)));
		}
		return hover(icon("☠", color).append(bold(best.name() + " ", color)).append(bold(PartyFinderStats.clock(best.sPlus()), WHITE))
			.append(text(" x" + comma(best.completions()), DIM)), all);
	}

	private static List<Component> pets(Data data, Font font, int room) {
		MutableComponent icon = icon("❤", GOLD);
		if (data.pets() == null) {
			return List.of(icon.append(text("Pets hidden", DIM)));
		}
		List<Component> pieces = new ArrayList<>();
		for (Pet pet : PartyFinderStats.shownPets(data)) {
			String name = PartyFinderStats.shortPet(pet.type());
			pieces.add(pet.tier().isEmpty() ? hover(text("✘ " + name, RED), text("They don't have this pet", RED))
				: hover(Component.literal(name).setStyle(Style.EMPTY.withColor(PartyFinderStats.petRgb(pet.tier())).withUnderlined(pet.active())),
					text(PartyFinderStats.pretty(pet.tier()) + (pet.active() ? ", equipped" : ""), WHITE)));
		}
		return pieces.isEmpty() ? List.of(icon.append(text("No dungeon pets", DIM))) : flow(icon, pieces, font, room);
	}

	/** The pieces behind an icon with dots between them, on as many lines as they need. */
	private static List<Component> flow(MutableComponent icon, List<Component> pieces, Font font, int room) {
		List<Component> lines = new ArrayList<>();
		int start = font.width(icon);
		MutableComponent line = icon;
		boolean first = true;
		for (Component piece : pieces) {
			Component dot = text(" · ", DOT);
			if (!first && font.width(line) + font.width(dot) + font.width(piece) > room) {
				lines.add(line);
				line = Component.empty().append(spaces(start));
				first = true;
			}
			if (!first) {
				line.append(dot);
			}
			line.append(piece);
			first = false;
		}
		lines.add(line);
		return lines;
	}

	private static Component armor(Data data) {
		MutableComponent cell = icon("⛨", PURPLE);
		if (data.armor().isEmpty()) {
			return cell.append(data.apiOff() ? text("API off", RED) : text("No armor", DIM));
		}
		boolean first = true;
		for (ArmorSet set : data.armor()) {
			if (!first) {
				cell.append(text(" · ", DOT));
			}
			first = false;
			// The name shows the first piece's tooltip, each piece has its own behind it.
			ProfileViewer.SlotItem lead = set.pieces().getFirst();
			cell.append(hover(text(set.name(), PartyFinderStats.rarity(lead)), tooltip(lead)));
			if (set.stars() > 0) {
				cell.append(text(" " + "✪".repeat(Math.min(5, set.stars())), GOLD));
				if (set.stars() > 5) {
					cell.append(text(String.valueOf((char) ('➊' + Math.min(5, set.stars() - 5) - 1)), RED));
				}
			}
			for (int i = 1; i < set.pieces().size(); i++) {
				ProfileViewer.SlotItem piece = set.pieces().get(i);
				cell.append(hover(text((i == 1 ? " " : "") + "▪", PartyFinderStats.rarity(piece)), tooltip(piece)));
			}
		}
		return cell;
	}

	private static List<Component> shards(Data data, Font font, int room) {
		MutableComponent icon = icon("⬢", BLUE);
		if (data.shards() == null) {
			return List.of(icon.append(text("Shards hidden", DIM)));
		}
		List<Component> pieces = new ArrayList<>();
		for (Shard shard : data.shards()) {
			pieces.add(text(shard.name() + " ", shardColor(shard)).append(text(String.valueOf(shard.level()), shard.level() > 0 ? WHITE : DIM)));
		}
		return flow(icon, pieces, font, room);
	}

	/** Each shard has its own colour, grey when they have none of it. */
	static int shardColor(Shard shard) {
		return shard.level() > 0 ? shard.color() : DIM;
	}

	private static Component tooltip(ProfileViewer.SlotItem piece) {
		MutableComponent out = PartyFinderStats.legacy(piece.name() == null || piece.name().isBlank() ? PartyFinderStats.pretty(piece.id()) : piece.name(), null);
		if (piece.lore() != null) {
			for (String row : piece.lore()) {
				out.append("\n").append(PartyFinderStats.legacy(row, null));
			}
		}
		return out;
	}

	// ------------------------------------------------------------------ layout

	/** Two columns; a cell too wide for one takes a line of its own. */
	private static void grid(List<Component> out, Font font, List<Component> cells, int width) {
		int column = width / 2;
		for (int i = 0; i < cells.size(); i++) {
			Component left = cells.get(i);
			MutableComponent line = Component.empty().append(spaces(INDENT)).append(left);
			int used = INDENT + font.width(left);
			Component right = i + 1 < cells.size() ? cells.get(i + 1) : null;
			if (right != null && used + SPACE * 2 <= column && column + font.width(right) <= width) {
				line.append(spaces(column - used)).append(right);
				i++;
			}
			out.add(line);
		}
	}

	/** {@code middle} with a line fading out to both sides of it, {@code width} wide in all. */
	private static Component ruled(Font font, Component middle, int width, int color) {
		int side = Math.max(2, (width - font.width(middle) - SPACE * 4) / 2 / SPACE);
		MutableComponent out = Component.empty();
		for (int i = 0; i < side; i++) {
			out.append(rule(Theme.mix(EDGE, color, (i + 1f) / side)));
		}
		out.append("  ").append(middle).append("  ");
		for (int i = 0; i < side; i++) {
			out.append(rule(Theme.mix(color, EDGE, (i + 1f) / side)));
		}
		return out;
	}

	/** One space struck through: a solid piece of line. */
	private static Component rule(int color) {
		return Component.literal(" ").setStyle(Style.EMPTY.withColor(color & 0xFFFFFF).withStrikethrough(true));
	}

	/** Blank space as wide as asked, to the pixel from 12 on: a bold space is one wider than a plain one. */
	private static Component spaces(int px) {
		int bold = px >= SPACE * (SPACE - 1) ? px % SPACE : 0;
		int plain = Math.max(0, (px - bold * (SPACE + 1)) / SPACE);
		return Component.literal(" ".repeat(plain)).append(Component.literal(" ".repeat(bold)).setStyle(Style.EMPTY.withBold(true)));
	}

	// ------------------------------------------------------------------ pieces

	/** The player's head, as big as a letter. */
	static Component head(Data data) {
		ResolvableProfile profile = data.uuid() == null ? ResolvableProfile.createUnresolved(data.name()) : ResolvableProfile.createUnresolved(data.uuid());
		return Component.object(new PlayerSprite(profile, true));
	}

	private static MutableComponent gradient(String value, int from, int to, boolean bold) {
		MutableComponent out = Component.empty();
		for (int i = 0; i < value.length(); i++) {
			int rgb = Theme.mix(from, to, i / (float) Math.max(1, value.length() - 1)) & 0xFFFFFF;
			out.append(Component.literal(value.substring(i, i + 1)).setStyle(Style.EMPTY.withColor(rgb).withBold(bold)));
		}
		return out;
	}

	private static MutableComponent dot(MutableComponent line) {
		return line.getSiblings().isEmpty() ? line : line.append(text("  ◆  ", DOT));
	}

	private static MutableComponent icon(String icon, int color) {
		return Component.empty().append(text(icon + " ", color));
	}

	private static MutableComponent text(String value, int color) {
		return Component.literal(value).setStyle(Style.EMPTY.withColor(color));
	}

	private static MutableComponent bold(String value, int color) {
		return Component.literal(value).setStyle(Style.EMPTY.withColor(color).withBold(true));
	}

	private static MutableComponent hover(MutableComponent value, Component tip) {
		return value.withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(tip)));
	}

	private static Component button(String label, int color, String command, String tip) {
		return hover(text(label, color), text(tip, WHITE)).withStyle(style -> style.withClickEvent(new ClickEvent.RunCommand(command)));
	}

	static String comma(int value) {
		return String.format(Locale.ROOT, "%,d", value);
	}

	static String compact(int value) {
		return value < 10_000 ? comma(value) : String.format(Locale.ROOT, "%.1fk", value / 1000d);
	}
}

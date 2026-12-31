package dev.stray.client.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.stray.client.admin.OwnerApi;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.util.Json;
import dev.stray.client.visual.DevTag;
import dev.stray.client.visual.NickHider;
import dev.stray.client.visual.ShopCape;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The desk of stray.gay in the game: who is online, the listed players and what they have, chips
 * and shared routes. Asks for the desk's password once per start (see {@link OwnerApi}).
 */
public final class AdminScreen extends SubScreen {
	private static final String[] TABS = {"Online", "Players", "Chips", "Routes"};
	private static final String[] WINGS = {"", "angel", "demon", "fairy", "phoenix", "butterfly"};
	private static final String[] WING_NAMES = {"None", "Angel", "Demon", "Fairy", "Phoenix", "Butterfly"};
	private static final String[] EARS = {"", "cat", "fluffy", "floppy"};
	private static final String[] EAR_NAMES = {"None", "Cat", "Fluffy", "Floppy"};
	private static final long ONLINE_MS = 30_000L;
	private static final long CONFIRM_MS = 3_000L;
	private static final float AREA_H = 232f;

	private record Player(String uuid, String name, boolean cape, String tag, String wings, int wingsRgb, String ears, boolean chest, boolean bypass, int retryIn, String note) {
	}

	private record Chips(String name, long balance) {
	}

	private record Route(String id, String name, String author, int rooms, int points) {
	}

	private final Input password = input("admin-password", 128, "Admin password");
	private final Input search = input("admin-search", 36, "Search, or a new username");
	private final Input tag = input("admin-tag", 256, "&bVIP or &#3DDC84VIP");
	private final Input note = input("admin-note", 160, "Only you see this");
	private final Input chipsPlayer = input("admin-chips", 36, "Username");
	private final Input chipsAmount = input("admin-amount", 13, "Amount");
	/** What to do once unlocked, when another screen sent you here for the password. */
	private final Runnable unlocked;

	private int tab;
	private int busy;
	private List<String> online;
	private long onlineAt;
	private List<Player> players;
	private Player open;
	private int wingsRgb;
	/** The colour "Add colour" puts into the head tag. */
	private int tagRgb = 0x3DDC84;
	private List<Chips> chips;
	private List<Route> routes;
	private String confirming = "";
	private long confirmAt;

	public AdminScreen(Screen parent) {
		this(parent, null);
	}

	public AdminScreen(Screen parent, Runnable unlocked) {
		super("Admin", parent, 480);
		this.unlocked = unlocked;
		password.display = value -> "•".repeat(value.length());
		password.clean = TextKeys::singleLine;
		if (OwnerApi.unlocked()) {
			search.focus();
		}
	}

	// ------------------------------------------------------------------ drawing

	@Override
	protected float body(float x, float y, float w) {
		if (!DevTag.admin()) {
			text("Your account can't open this panel.", x, y, ROW, MUTED);
			return y + ROW;
		}
		if (!OwnerApi.unlocked()) {
			return login(x, y, w);
		}
		float cx = x;
		for (int i = 0; i < TABS.length; i++) {
			int at = i;
			String label = i == 0 && online != null ? "Online " + online.size() : i == 1 && players != null ? "Players " + players.size() : TABS[i];
			cx += chip(label, cx, y, tab == i, () -> show(at)) + 3f;
		}
		if (DevTag.mine()) {
			String edit = "Edit my tag";
			chip(edit, x + w - chipWidth(edit), y, false, () -> minecraft.gui.setScreen(new DevTagScreen(this)));
		}
		y += 18f + GAP;
		float h = Math.max(120f, Math.min(AREA_H, room(y, 16f)));
		switch (tab) {
			case 0 -> online(x, y, w, h);
			case 1 -> players(x, y, w, h);
			case 2 -> chips(x, y, w, h);
			default -> routes(x, y, w, h);
		}
		y += h + 4f;
		return hint(status.isEmpty() ? busy > 0 ? "Loading…" : " " : status, x, y, w, failed);
	}

	private float login(float x, float y, float w) {
		y = field(password, x, y, w) + GAP;
		y = hint("Asked once per game start. It is never saved.", x, y, w, false) + 2f;
		y = buttons(x, y, w, List.of(), secondary("Cancel", this::onClose),
			primary(busy > 0 ? "Checking…" : "Unlock", busy > 0 || password.get().isEmpty() ? null : this::submit));
		return status.isEmpty() ? y : hint(status, x, y + 6f, w, failed);
	}

	private void online(float x, float y, float w, float h) {
		if ((online == null || System.currentTimeMillis() - onlineAt > ONLINE_MS) && busy == 0) {
			loadOnline();
		}
		List<String> names = online == null ? List.of() : online;
		list("online", names.size(), 20f, x, y, w, h, online == null ? "Loading…" : "Nobody is online", (i, rx, ry, rw, rh, hot) -> {
			String name = names.get(i);
			card(rx, ry, rw, rh, hot, false);
			text(name, rx + 8f, ry, rh, TEXT);
			if (find(name) != null) {
				String listed = "Listed";
				tag(listed, rx + rw - 8f - tagWidth(listed), ry, rh, MUTED);
			}
			hit(rx, ry, rw, rh, () -> {
				show(1);
				search.set(name);
				Player player = find(name);
				if (player != null) {
					open(player);
				}
			});
		});
	}

	private void players(float x, float y, float w, float h) {
		if (open != null) {
			scrollArea("player", x, y, w, h, this::player);
			return;
		}
		float bw = buttonWidth("Add");
		field(search, x, y, w - bw - GAP);
		String typed = search.get().trim();
		button("Add", x + w - bw, y, bw, Style.PRIMARY, typed.isEmpty() || find(typed) != null ? null
			: () -> edit("POST", "/api/whitelist", with("name", typed), "Added " + typed + "."));
		float ly = y + FIELD + GAP;
		String needle = typed.toLowerCase(Locale.ROOT);
		List<Player> shown = new ArrayList<>();
		for (Player player : players == null ? List.<Player>of() : players) {
			if (needle.isEmpty() || player.name.toLowerCase(Locale.ROOT).contains(needle) || player.uuid.contains(needle)) {
				shown.add(player);
			}
		}
		String empty = players == null ? "Loading…" : needle.isEmpty() ? "No players yet" : "Not listed. Add puts them on the list";
		list("players", shown.size(), 22f, x, ly, w, y + h - ly, empty, (i, rx, ry, rw, rh, hot) -> {
			Player player = shown.get(i);
			card(rx, ry, rw, rh, hot, false);
			float right = rx + rw - 8f;
			String[] marks = {player.bypass ? "Bypass" : null, player.chest ? "Chest" : null, player.wings.isEmpty() ? null : "Wings",
				player.ears.isEmpty() ? null : "Ears",
				player.tag.isEmpty() ? null : "Tag", player.cape ? "Cape" : null};
			for (String mark : marks) {
				if (mark != null) {
					right -= tagWidth(mark);
					tag(mark, right, ry, rh, TEXT);
					right -= 3f;
				}
			}
			float nameW = Math.min(textWidth(player.name), 120f);
			text(fit(player.name, 120f), rx + 8f, ry, rh, TEXT);
			if (!player.note.isEmpty()) {
				text(fit(player.note, right - rx - nameW - 24f), rx + 16f + nameW, ry, rh, FAINT);
			}
			hit(rx, ry, rw, rh, () -> open(player));
		});
	}

	/** One listed player and everything the desk can set for them. */
	private float player(float x, float y, float w) {
		Player player = open;
		button("Back", x, y, Style.SECONDARY, () -> {
			open = null;
			search.focus();
		});
		text(player.name, x + buttonWidth("Back") + 10f, y, BUTTON, TEXT);
		String copy = "Copy UUID";
		button(copy, x + w - buttonWidth(copy), y, Style.SECONDARY, () -> {
			minecraft.keyboardHandler.setClipboard(player.uuid);
			say("Copied.", false);
		});
		y += BUTTON + GAP + 2f;

		float save = buttonWidth("Save");
		float label = labelColumn("Head tag", "Note");
		field(tag, "Head tag", label, x, y, w - save - GAP);
		button("Save", x + w - save, y, save, Style.PRIMARY, tag.get().trim().equals(player.tag) ? null
			: () -> edit("PUT", "/api/tag", with("tag", tag.get().trim()), "Tag saved."));
		y += FIELD + 3f;
		if (!tag.get().isBlank()) {
			Component preview = MenuFont.vanilla(NickHider.parseLegacy(tag.get()));
			float pw = font.width(preview);
			GuiDraw.fill(graphics, x + (w - pw) * 0.5f - 3f, y + 1f, pw + 6f, 12f, 0x80000000);
			GuiDraw.text(graphics, font, preview, x + (w - pw) * 0.5f, y + 3f, 0xFFFFFFFF, false);
			y += 16f;
		}
		String addColour = "Add colour";
		float add = buttonWidth(addColour);
		button(addColour, x + w - add, y, add, Style.SECONDARY, () -> {
			tag.insert("&#" + DevTag.hex(tagRgb));
			tag.focusHere();
		});
		y = Math.max(y + BUTTON, colorPicker("tag", "Tag colour", tagRgb, 255, x, y, w - add - GAP, rgb -> tagRgb = rgb, null)) + 3f;
		field(note, "Note", label, x, y, w - save - GAP);
		button("Save", x + w - save, y, save, Style.PRIMARY, note.get().trim().equals(player.note) ? null
			: () -> edit("PUT", "/api/note", with("note", note.get().trim()), "Note saved."));
		y += FIELD + GAP;

		y = section("Wings", x, y);
		float cx = x;
		for (int i = 0; i < WINGS.length; i++) {
			String style = WINGS[i];
			cx += chip(WING_NAMES[i], cx, y, player.wings.equals(style), () -> {
				// A new style starts in its own colour, which the server picks.
				edit("PUT", "/api/wings", with("style", style), "Wings saved.");
			}) + 3f;
		}
		y += 18f + 3f;
		if (!player.wings.isEmpty()) {
			y = colorPicker("wings", "Wing colour", wingsRgb, 255, x, y, w, rgb -> wingsRgb = rgb, null);
			if (wingsRgb != player.wingsRgb) {
				button("Save colour", x, y, Style.PRIMARY, () -> {
					JsonObject body = with("style", player.wings);
					body.addProperty("rgb", DevTag.hex(wingsRgb));
					edit("PUT", "/api/wings", body, "Wings saved.");
				});
				y += BUTTON + GAP;
			}
		}
		y = section("Cat ears", x, y);
		cx = x;
		for (int i = 0; i < EARS.length; i++) {
			String style = EARS[i];
			cx += chip(EAR_NAMES[i], cx, y, player.ears.equals(style), () -> edit("PUT", "/api/ears", with("style", style), "Cat ears saved.")) + 3f;
		}
		y += 18f + 3f;
		y = toggleRow("Chest cosmetic", player.chest, x + 4f, y, w - 8f, on -> edit("PUT", "/api/chest", with("chest", on), "Saved."));
		y = toggleRow("Skip the cape cooldown", player.bypass, x + 4f, y, w - 8f, on -> edit("PUT", "/api/bypass", with("bypass", on), "Saved."));
		y += GAP;

		cx = x;
		cx += button(player.retryIn > 0 ? "Reset cooldown" : "No cooldown", cx, y, Style.SECONDARY, player.retryIn > 0
			? () -> edit("DELETE", "/api/cooldown", with(null, null), "Cooldown reset.") : null) + GAP;
		cx += confirm("Remove cape", cx, y, player.cape ? () -> {
			String uuid = player.uuid;
			run("DELETE", "/api/cape", null, uuid, "Cape removed.", body -> {
				ShopCape.reload(UUID.fromString(uuid));
				loadPlayers();
			});
		} : null) + GAP;
		confirm("Remove skin", cx, y, () -> run("DELETE", "/api/skin", with(null, null), null, "Mod skin removed.", null));
		String kick = "Take off the list";
		confirm(kick, x + w - buttonWidth(kick), y, () -> {
			edit("DELETE", "/api/whitelist", with(null, null), player.name + " is off the list.");
			open = null;
		});
		return y + BUTTON + 2f;
	}

	private void chips(float x, float y, float w, float h) {
		if (chips == null && busy == 0) {
			loadChips();
		}
		float add = buttonWidth("Give");
		float set = buttonWidth("Set to");
		float amountW = 100f;
		field(chipsPlayer, x, y, w - add - set - amountW - GAP * 3f);
		field(chipsAmount, x + w - add - set - amountW - GAP * 2f, y, amountW);
		boolean ready = !chipsPlayer.get().isBlank() && chipsAmount.get().trim().matches("-?\\d{1,12}");
		button("Give", x + w - add - set - GAP, y, add, Style.PRIMARY, ready ? () -> adjust("add") : null);
		button("Set to", x + w - set, y, set, Style.SECONDARY, ready ? () -> adjust("set") : null);
		float ly = y + FIELD + GAP;
		List<Chips> rows = chips == null ? List.of() : chips;
		list("chips", rows.size(), 20f, x, ly, w, y + h - ly, chips == null || busy > 0 ? "Loading…" : "No players yet", (i, rx, ry, rw, rh, hot) -> {
			Chips row = rows.get(i);
			card(rx, ry, rw, rh, hot, false);
			text(row.name, rx + 8f, ry, rh, TEXT);
			String balance = String.format(Locale.ROOT, "%,d", row.balance);
			text(balance, rx + rw - 8f - textWidth(balance), ry, rh, MUTED);
			hit(rx, ry, rw, rh, () -> {
				chipsPlayer.set(row.name);
				chipsAmount.focus();
			});
		});
	}

	private void routes(float x, float y, float w, float h) {
		if (routes == null && busy == 0) {
			loadRoutes(null);
		}
		List<Route> rows = routes == null ? List.of() : routes;
		list("routes", rows.size(), 22f, x, y, w, h, routes == null || busy > 0 ? "Loading…" : "No shared routes", (i, rx, ry, rw, rh, hot) -> {
			Route route = rows.get(i);
			card(rx, ry, rw, rh, hot, false);
			boolean sure = asked(route.id);
			String info = sure ? "Click again to remove" : route.author + " · " + route.rooms + " rooms · " + route.points + " points";
			float left = rowDelete(rx + rw - 5f, ry, rh, () -> {
				if (ask(route.id)) {
					loadRoutes(route.id);
				}
			});
			float iw = textWidth(info);
			text(info, left - 6f - iw, ry, rh, sure ? DANGER : MUTED);
			text(fit(route.name, left - iw - 20f - rx), rx + 8f, ry, rh, TEXT);
		});
	}

	// ------------------------------------------------------------------ asking twice

	/** A red button that has to be clicked twice. Returns its width. */
	private float confirm(String label, float x, float y, Runnable click) {
		String key = label + (open == null ? "" : open.uuid);
		return button(asked(key) ? "Sure?" : label, x, y, buttonWidth(label), Style.DANGER, click == null ? null : () -> {
			if (ask(key)) {
				click.run();
			}
		});
	}

	private boolean asked(String key) {
		return key.equals(confirming) && System.currentTimeMillis() - confirmAt < CONFIRM_MS;
	}

	/** True on the second click within a few seconds. */
	private boolean ask(String key) {
		if (asked(key)) {
			confirming = "";
			return true;
		}
		confirming = key;
		confirmAt = System.currentTimeMillis();
		return false;
	}

	// ------------------------------------------------------------------ input

	@Override
	protected void submit() {
		if (!OwnerApi.unlocked()) {
			if (busy > 0 || password.get().isEmpty() || !DevTag.admin()) {
				return;
			}
			busy++;
			say("", false);
			String typed = password.get();
			password.set("");
			OwnerApi.unlock(typed, result -> {
				busy--;
				say(result.ok() ? "" : result.error(), true);
				if (!result.ok()) {
					return;
				}
				if (unlocked != null) {
					onClose();
					unlocked.run();
				} else {
					show(0);
				}
			});
			return;
		}
		Player found = find(search.get().trim());
		if (tab == 1 && open == null && found != null) {
			open(found);
		}
	}

	/** The password can't be copied out of its field. */
	@Override
	protected boolean keyFirst(KeyEvent event) {
		return password.focused() && (event.isCopy() || event.isCut());
	}

	@Override
	public void onClose() {
		password.set("");
		super.onClose();
	}

	private void show(int next) {
		tab = next;
		open = null;
		say("", false);
		(next == 2 ? chipsPlayer : search).focus();
		if (players == null) {
			loadPlayers();
		}
	}

	private void open(Player player) {
		open = player;
		tag.set(player.tag);
		note.set(player.note);
		wingsRgb = player.wingsRgb;
		tag.focus();
		say("", false);
	}

	private Player find(String nameOrId) {
		for (Player player : players == null ? List.<Player>of() : players) {
			if (player.name.equalsIgnoreCase(nameOrId) || player.uuid.equalsIgnoreCase(nameOrId)) {
				return player;
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ stray.gay

	/** A body about the open player, with one more value. */
	private JsonObject with(String key, Object value) {
		JsonObject body = new JsonObject();
		if (open != null) {
			body.addProperty("uuid", open.uuid);
		}
		if (value instanceof Boolean on) {
			body.addProperty(key, on);
		} else if (value != null) {
			body.addProperty(key, value.toString());
		}
		return body;
	}

	private void run(String method, String path, JsonObject body, String player, String done, Consumer<JsonObject> then) {
		busy++;
		OwnerApi.call(method, path, body, player, result -> {
			busy--;
			if (!result.ok()) {
				say(result.error(), true);
				if (!OwnerApi.unlocked()) {
					password.focus();
				}
				return;
			}
			if (done != null) {
				say(done, false);
			}
			if (then != null) {
				then.accept(result.body());
			}
		});
	}

	/** A change that answers with the whole player list. */
	private void edit(String method, String path, JsonObject body, String done) {
		String uuid = open == null ? null : open.uuid;
		run(method, path, body, null, done, json -> {
			readPlayers(json);
			if (uuid != null) {
				ShopCape.reload(UUID.fromString(uuid));
			}
		});
	}

	private void loadOnline() {
		onlineAt = System.currentTimeMillis();
		run("POST", "/api/online", null, null, null, json -> online = rows(json, "names", JsonElement::getAsString));
	}

	private void loadPlayers() {
		run("GET", "/api/whitelist", null, null, null, this::readPlayers);
	}

	private void readPlayers(JsonObject json) {
		List<Player> next = rows(json, "players", element -> {
			JsonObject p = element.getAsJsonObject();
			JsonObject wings = Json.object(p, "wings");
			String uuid = Json.string(p, "uuid");
			return new Player(uuid, nameOf(p), Json.bool(p, "cape"), Json.string(p, "tag"), Json.string(wings, "style"),
				Math.max(0, DevTag.rgb(Json.string(wings, "rgb"))), Json.string(Json.object(p, "ears"), "style"), Json.bool(p, "chest"), Json.bool(p, "bypass"), (int) number(p, "retryIn"), Json.string(p, "note"));
		});
		next.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
		players = next;
		if (open != null) {
			Player now = find(open.uuid);
			if (now != null && (!now.wings.equals(open.wings) || now.wingsRgb != open.wingsRgb)) {
				wingsRgb = now.wingsRgb;
			}
			open = now;
		}
	}

	private void loadChips() {
		chips = List.of();
		run("POST", "/api/casino/admin/list", null, null, null, json -> {
			chips = rows(json, "players", element -> {
				JsonObject p = element.getAsJsonObject();
				return new Chips(nameOf(p), number(p, "balance"));
			});
		});
	}

	private void adjust(String mode) {
		JsonObject body = new JsonObject();
		body.addProperty("player", chipsPlayer.get().trim());
		body.addProperty("amount", Long.parseLong(chipsAmount.get().trim()));
		body.addProperty("mode", mode);
		run("POST", "/api/casino/admin", body, null, null, json -> {
			say(Json.string(json, "name") + " now has " + String.format(Locale.ROOT, "%,d", number(json, "balance")) + " chips.", false);
			loadChips();
		});
	}

	/** Loads the shared routes, removing {@code remove} first when given. */
	private void loadRoutes(String remove) {
		JsonObject body = new JsonObject();
		if (remove != null) {
			body.addProperty("remove", remove);
		}
		if (routes == null) {
			routes = List.of();
		}
		run("POST", "/api/routes/admin", body, null, remove == null ? null : "Route removed.", json -> {
			routes = rows(json, "routes", element -> {
				JsonObject r = element.getAsJsonObject();
				return new Route(Json.string(r, "id"), Json.string(r, "name"), Json.string(r, "author"), (int) number(r, "rooms"), (int) number(r, "points"));
			});
		});
	}

	private static <T> List<T> rows(JsonObject json, String key, Function<JsonElement, T> read) {
		List<T> out = new ArrayList<>();
		JsonArray array = Json.array(json, key);
		if (array != null) {
			for (JsonElement element : array) {
				out.add(read.apply(element));
			}
		}
		return out;
	}

	private static String nameOf(JsonObject player) {
		String name = Json.string(player, "name");
		return name.isEmpty() ? Json.string(player, "uuid") : name;
	}

	private static long number(JsonObject json, String key) {
		return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsLong() : 0L;
	}
}

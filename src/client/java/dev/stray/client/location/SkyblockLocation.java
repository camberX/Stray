package dev.stray.client.location;

import dev.stray.client.util.TabList;
import dev.stray.client.util.Text;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hypixel / Skyblock / island flags. Tab and scoreboard are walked at most a
 * few times a second, and each walk stops as soon as it has what it needs.
 */
public final class SkyblockLocation {
	private static final String AREA_PREFIX = "Area: ";
	private static final String DUNGEON_PREFIX = "Dungeon: ";
	private static final int REFRESH_TICKS = 5;
	private static final long LOCRAW_MS = 15_000L;
	private static final Pattern SERVER_LINE = Pattern.compile(
		"(?i)^server:\\s*([A-Za-z0-9_\\-]{1,32})(?:\\s.*)?$"
	);
	private static final Pattern LOBBY_ID = Pattern.compile("^[A-Za-z0-9_\\-]{1,32}$");
	private static final Comparator<PlayerInfo> TAB_ORDER = Comparator
		.comparingInt((PlayerInfo info) -> -info.getTabListOrder())
		.thenComparingInt(info -> info.getGameMode() == GameType.SPECTATOR ? 1 : 0)
		.thenComparing(info -> {
			PlayerTeam team = info.getTeam();
			return team == null ? "" : team.getName();
		})
		.thenComparing(info -> info.getProfile().name(), String.CASE_INSENSITIVE_ORDER);

	/** Places in the Crystal Hollows, as part of the area or point of interest in lower case. */
	private static final String[] CRYSTAL_PLACES = {
		"crystal hollow", "precursor", "goblin holdout", "mithril deposit", "magma field", "mines of divan",
		"crystal nucleus", "fairy grotto", "khazad", "jungle temple", "goblin queen"
	};

	public static boolean onHypixel;
	public static boolean inSkyblock;
	public static boolean inDungeon;
	public static boolean inBoss;
	public static int dungeonFloor;
	/** Master Mode Catacombs (the sidebar shows "(M7)" instead of "(F7)"). */
	public static boolean dungeonMaster;
	public static String area = "";
	public static String poi = "";
	public static String server = "";
	public static String locrawServer = "";
	public static String serverBrand = "";

	private static int lastTick = Integer.MIN_VALUE;
	private static ClientLevel lastLevel;
	private static boolean locrawPending;
	private static long lastLocrawAt;

	private SkyblockLocation() {
	}

	public static void tick(Minecraft client) {
		if (client.player == null || client.level == null) {
			reset();
			return;
		}

		if (client.level != lastLevel) {
			// Another server: the last floor and island say nothing about this one. Going from one run
			// straight into the next, the tab list still says "dungeon" before the sidebar names the floor.
			lastLevel = client.level;
			dungeonFloor = 0;
			dungeonMaster = false;
			inBoss = false;
			area = "";
			lastTick = Integer.MIN_VALUE;
		}

		int t = client.player.tickCount;
		if (lastTick != Integer.MIN_VALUE && t - lastTick < REFRESH_TICKS && t >= lastTick) {
			return;
		}
		lastTick = t;

		ClientPacketListener connection = client.player.connection;
		String brand = connection.serverBrand();
		serverBrand = brand == null ? "" : brand;
		onHypixel = serverBrand.toLowerCase().contains("hypixel");

		Sidebar sidebar = readSidebar(client);
		area = readArea(connection, sidebar);
		poi = sidebar.poi;
		String tabServer = readServer(connection);
		if (!tabServer.isEmpty() && !locrawServer.isEmpty() && !tabServer.equalsIgnoreCase(locrawServer)) {
			locrawServer = "";
		}
		if (!locrawServer.isEmpty()) {
			server = locrawServer;
		} else if (!tabServer.isEmpty()) {
			server = tabServer;
		}
		if (onHypixel && server.isEmpty()) {
			requestLocraw(client);
		}
		inSkyblock = onHypixel && (sidebar.skyblock || !area.isEmpty() || !poi.isEmpty());
		inDungeon = onHypixel && (sidebar.dungeon || dungeonTab(connection));
		if (sidebar.floor > 0) {
			dungeonFloor = sidebar.floor;
			dungeonMaster = sidebar.master;
		}
		if (!inDungeon) {
			dungeonFloor = 0;
			dungeonMaster = false;
			inBoss = false;
		} else {
			inBoss = dungeonFloor > 0 && BOSS_ROOMS[dungeonFloor - 1].contains(client.player.position());
		}
	}

	public static void reset() {
		lastLevel = null;
		onHypixel = false;
		inSkyblock = false;
		inDungeon = false;
		inBoss = false;
		dungeonFloor = 0;
		dungeonMaster = false;
		area = "";
		poi = "";
		server = "";
		locrawServer = "";
		serverBrand = "";
		lastTick = Integer.MIN_VALUE;
		locrawPending = false;
		lastLocrawAt = 0L;
	}

	/** On the Dungeon Hub island (the area or point of interest says so). */
	public static boolean inDungeonHub() {
		return at("dungeon hub");
	}

	public static boolean inGarden() {
		return at("garden");
	}

	public static boolean inCrystalHollows() {
		return inSkyblock && (crystalName(area) || crystalName(poi));
	}

	/** In a Glacite Mineshaft (tab list "Area: Mineshaft"). */
	public static boolean inMineshaft() {
		return inSkyblock && area.toLowerCase().contains("mineshaft");
	}

	public static boolean inMinesOfDivan() {
		return at("divan");
	}

	/** Whether the area or the point of interest has {@code part} (lower case) in its name. */
	private static boolean at(String part) {
		return inSkyblock && (area.toLowerCase().contains(part) || poi.toLowerCase().contains(part));
	}

	private static boolean crystalName(String name) {
		String place = name.toLowerCase();
		for (String part : CRYSTAL_PLACES) {
			if (place.contains(part)) {
				return true;
			}
		}
		return place.equals("jungle");
	}

	private static String readServer(ClientPacketListener connection) {
		LinkedHashSet<PlayerInfo> unique = new LinkedHashSet<>(connection.getListedOnlinePlayers());
		unique.addAll(connection.getOnlinePlayers());
		List<PlayerInfo> infos = new ArrayList<>(unique);
		infos.sort(TAB_ORDER);
		List<String> lines = new ArrayList<>(infos.size());
		for (PlayerInfo info : infos) {
			String text = plain(TabList.displayName(info)).trim();
			if (!text.isEmpty()) {
				lines.add(text);
			}
		}
		return parseTabServer(lines);
	}

	/** The lobby id in the (trimmed, not empty) lines of the tab list, "" when there is none. */
	private static String parseTabServer(List<String> lines) {
		for (int i = 0; i < lines.size(); i++) {
			String line = lines.get(i);
			Matcher labeled = SERVER_LINE.matcher(line);
			String id = labeled.matches() ? lobbyId(labeled.group(1)) : "";
			if (id.isEmpty() && i + 1 < lines.size() && (line.equalsIgnoreCase("server") || line.equalsIgnoreCase("server:"))) {
				id = lobbyId(lines.get(i + 1));
			}
			if (id.isEmpty() && line.regionMatches(true, 0, "server ", 0, 7)) {
				id = lobbyId(line.substring(7).trim());
			}
			if (!id.isEmpty()) {
				return id;
			}
		}
		return "";
	}

	private static String lobbyId(String value) {
		boolean id = LOBBY_ID.matcher(value).matches()
			&& (value.equalsIgnoreCase("limbo") || value.chars().anyMatch(c -> c >= '0' && c <= '9'));
		return id ? value : "";
	}

	public static void requestLocraw(Minecraft client) {
		long now = System.currentTimeMillis();
		if (client.player == null || locrawPending && now - lastLocrawAt < LOCRAW_MS) {
			return;
		}
		locrawPending = true;
		lastLocrawAt = now;
		client.player.connection.sendCommand("locraw");
	}

	/** Parse Hypixel /locraw JSON. Returns true when the line should stay hidden. */
	public static boolean takeLocraw(String text) {
		if (text == null) {
			return false;
		}
		String raw = text.trim();
		if (!raw.startsWith("{") || !raw.endsWith("}") || !raw.contains("\"server\"")) {
			return false;
		}
		try {
			JsonObject json = JsonParser.parseString(raw).getAsJsonObject();
			if (!json.has("server") || !json.get("server").isJsonPrimitive()) {
				return false;
			}
			String id = lobbyId(json.get("server").getAsString().trim());
			if (!id.isEmpty()) {
				locrawServer = id;
				server = id;
			}
			boolean hide = locrawPending;
			locrawPending = false;
			return hide;
		} catch (RuntimeException ignored) {
			return false;
		}
	}

	private static String readArea(ClientPacketListener connection, Sidebar sidebar) {
		for (PlayerInfo info : connection.getListedOnlinePlayers()) {
			String text = plain(info.getTabListDisplayName());
			if (text.startsWith(AREA_PREFIX)) {
				return text.substring(AREA_PREFIX.length()).trim();
			}
			if (text.startsWith(DUNGEON_PREFIX)) {
				return text.substring(DUNGEON_PREFIX.length()).trim();
			}
		}
		return sidebar.end ? "The End" : area;
	}

	private static boolean dungeonTab(ClientPacketListener connection) {
		for (PlayerInfo info : connection.getListedOnlinePlayers()) {
			if (plain(info.getTabListDisplayName()).startsWith(DUNGEON_PREFIX)) {
				return true;
			}
		}
		return false;
	}

	private static Sidebar readSidebar(Minecraft client) {
		Scoreboard scoreboard = client.level.getScoreboard();
		Objective sidebar = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
		if (sidebar == null) {
			return Sidebar.EMPTY;
		}
		String title = plain(sidebar.getDisplayName());
		boolean skyblock = "SBScoreboard".equals(sidebar.getName()) || title.toUpperCase().contains("SKYBLOCK");
		boolean end = title.contains("The End");
		boolean dungeon = catacombsLine(title);
		int floor = catacombsFloor(title);
		boolean master = title.contains("(M");
		String poi = "";
		for (var score : scoreboard.listPlayerScores(sidebar)) {
			Component line = PlayerTeam.formatNameForTeam(
				scoreboard.getPlayersTeam(score.owner()),
				Component.literal(score.owner())
			);
			String text = plain(line);
			skyblock = skyblock || text.toUpperCase().contains("SKYBLOCK");
			end = end || text.contains("The End") || text.contains("End Island");
			if (catacombsLine(text)) {
				dungeon = true;
				int lineFloor = catacombsFloor(text);
				if (lineFloor > 0) {
					floor = lineFloor;
					master = text.contains("(M");
				}
			}
			int mark = text.indexOf('⏣');
			if (mark >= 0) {
				String place = text.substring(mark + 1).trim();
				if (!place.isEmpty()) {
					poi = place;
				}
			}
		}
		return new Sidebar(skyblock, end, dungeon, floor, master, poi);
	}

	private static boolean catacombsLine(String text) {
		return text.contains("The Catacombs (") && !text.contains("Queue");
	}

	private static int catacombsFloor(String text) {
		if (!catacombsLine(text)) {
			return 0;
		}
		int open = text.lastIndexOf('(');
		for (int i = text.lastIndexOf(')') - 1; i > open; i--) {
			char c = text.charAt(i);
			if (c >= '1' && c <= '7') {
				return c - '0';
			}
		}
		return 0;
	}

	private static String plain(Component component) {
		return component == null ? "" : Text.strip(component.getString());
	}

	private record Sidebar(boolean skyblock, boolean end, boolean dungeon, int floor, boolean master, String poi) {
		private static final Sidebar EMPTY = new Sidebar(false, false, false, 0, false, "");
	}

	/** NoammAddons boss-room AABBs, floors 1–7. */
	private static final AABB[] BOSS_ROOMS = {
		new AABB(-14, 55, 49, -72, 146, -40),
		new AABB(-40, 99, -40, 24, 54, 59),
		new AABB(-40, 118, -40, 42, 64, 37),
		new AABB(-40, 112, -40, 50, 53, 47),
		new AABB(-40, 112, -8, 50, 53, 118),
		new AABB(-40, 51, -8, 22, 110, 134),
		new AABB(-8, 0, -8, 134, 254, 147)
	};
}

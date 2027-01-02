package dev.stray.client.mining;

import dev.stray.client.util.Text;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.util.Chat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class CrystalHollows {
	private static final Pattern COORDS = Pattern.compile("\\Dx?(\\d{3})(?=[, ]),? ?y?(\\d{2,3})(?=[, ]),? ?z?(\\d{3})\\D?(?!\\d)");
	private static final int UNKNOWN_CLEAR = 50;
	private static final int SNAP_MIN = 8;
	private static final Map<CrystalStructure, BlockPos> WAYPOINTS = new EnumMap<>(CrystalStructure.class);
	private static final Set<CrystalStructure> LOCKED = EnumSet.noneOf(CrystalStructure.class);
	private static final List<Mark> NUCLEUS = List.of(
		new Mark("Precursor Remnants", new BlockPos(551, 116, 551), 0x55FFFF, true),
		new Mark("Mithril Deposits", new BlockPos(551, 116, 475), 0x55FF55, true),
		new Mark("Goblin Holdout", new BlockPos(475, 116, 551), 0xFFAA00, true),
		new Mark("Jungle", new BlockPos(475, 116, 475), 0xAA00AA, true),
		new Mark("Nucleus", new BlockPos(513, 106, 524), 0xFF5555, true)
	);
	private static boolean inHollows;
	private static String lastServer = "";

	private CrystalHollows() {
	}

	public static boolean active() {
		return StrayConfig.get().crystalHollowsWaypoints && SkyblockLocation.inCrystalHollows();
	}

	public static boolean tracking() {
		return enabled() && SkyblockLocation.inCrystalHollows();
	}

	/** Whether the waypoints or the map need this. */
	static boolean enabled() {
		StrayConfig config = StrayConfig.get();
		return config.crystalHollowsWaypoints || config.chMapOn();
	}

	public static void tick(Minecraft client) {
		if (!enabled()) {
			if (inHollows) {
				reset();
			}
			return;
		}
		boolean here = SkyblockLocation.inCrystalHollows();
		if (here && !inHollows) {
			enter(client);
		} else if (!here && inHollows) {
			reset();
		}
		if (!here || client.player == null) {
			return;
		}
		String server = SkyblockLocation.server;
		if (!server.isBlank()) {
			if (!server.equals(lastServer)) {
				forget();
				lastServer = server;
			}
			CrystalHollowsSocket.tick(server);
		}
		WAYPOINTS.entrySet().removeIf(entry -> {
			if (!CrystalHollowsScanner.nucleus(entry.getValue().getX(), entry.getValue().getZ())) {
				return false;
			}
			LOCKED.remove(entry.getKey());
			return true;
		});
		CrystalHollowsScanner.tick(client);
		CrystalStructure spot = CrystalStructure.fromLabel(SkyblockLocation.poi);
		if (spot == null) {
			spot = CrystalStructure.fromLabel(SkyblockLocation.area);
		}
		if (spot != null) {
			addNew(spot, client.player.blockPosition());
		}
	}

	public static boolean allowChat(Component message, boolean overlay) {
		if (overlay || message == null) {
			return true;
		}
		String text = Text.strip(message.getString());
		if (SkyblockLocation.takeLocraw(text)) {
			return false;
		}
		if (!tracking()) {
			return true;
		}
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null) {
			for (CrystalStructure structure : CrystalStructure.values()) {
				if (structure.matchesChat(text)) {
					refine(structure, player.blockPosition());
				}
			}
		}
		if (StrayConfig.get().crystalHollowsFindChat) {
			readCoords(text);
		}
		return true;
	}

	public static void acceptSocket(List<CrystalHollowsSocket.Incoming> incoming) {
		if (enabled()) {
			incoming.forEach(item -> addNew(item.structure(), item.pos()));
		}
	}

	public static List<Mark> marks() {
		return active() ? mapMarks() : List.of();
	}

	public static List<Mark> mapMarks() {
		List<Mark> out = new ArrayList<>();
		if (StrayConfig.get().crystalHollowsEntrances) {
			out.addAll(NUCLEUS);
		}
		for (Map.Entry<CrystalStructure, BlockPos> entry : WAYPOINTS.entrySet()) {
			out.add(new Mark(entry.getKey().label, entry.getValue(), entry.getKey().rgb, false));
		}
		return out;
	}

	public static void dumpChat() {
		Chat.tell(Chat.line("Crystal Hollows waypoints:"));
		if (WAYPOINTS.isEmpty()) {
			Chat.tell(Component.literal("None stored.").withStyle(ChatFormatting.GRAY));
		}
		WAYPOINTS.forEach((structure, pos) -> Chat.tell(Component.literal(
			structure.label + "  " + pos.getX() + " " + pos.getY() + " " + pos.getZ()).withColor(structure.rgb)));
	}

	public static void onWorldChange() {
		reset();
	}

	public static void reset() {
		forget();
		inHollows = false;
		lastServer = "";
		CrystalHollowsSocket.disconnect();
		CrystalHollowsMap.reset();
	}

	private static void forget() {
		WAYPOINTS.clear();
		LOCKED.clear();
		CrystalHollowsScanner.reset();
	}

	private static void enter(Minecraft client) {
		forget();
		lastServer = "";
		inHollows = true;
		SkyblockLocation.locrawServer = "";
		SkyblockLocation.server = "";
		CrystalHollowsMap.reset();
		SkyblockLocation.requestLocraw(client);
	}

	private static void readCoords(String text) {
		if (!text.contains(":")) {
			return;
		}
		String user = text.split(":", 2)[1];
		Matcher matcher = COORDS.matcher(user);
		if (!matcher.find()) {
			return;
		}
		BlockPos pos = new BlockPos(
			Integer.parseInt(matcher.group(1)),
			Integer.parseInt(matcher.group(2)),
			Integer.parseInt(matcher.group(3))
		);
		if (!inside(pos)) {
			return;
		}
		String lower = user.toLowerCase(Locale.ROOT);
		CrystalStructure named = CrystalStructure.UNKNOWN;
		for (CrystalStructure structure : CrystalStructure.values()) {
			if (named == CrystalStructure.UNKNOWN && structure != CrystalStructure.UNKNOWN && named(structure, lower)) {
				named = structure;
			}
		}
		addNew(named, pos);
	}

	/** Whether the text has one of the longer words of the structure's name. */
	private static boolean named(CrystalStructure structure, String lower) {
		for (String word : structure.label.toLowerCase(Locale.ROOT).split(" ")) {
			if (word.length() > 2 && lower.contains(word)) {
				return true;
			}
		}
		return false;
	}

	/** Puts the waypoint where the structure was really found, for good. */
	static void refine(CrystalStructure structure, BlockPos pos) {
		if (!allowed(structure, pos)) {
			return;
		}
		BlockPos current = WAYPOINTS.get(structure);
		if (current == null || current.distManhattan(pos) >= SNAP_MIN) {
			add(structure, pos);
		}
		LOCKED.add(structure);
	}

	static boolean locked(CrystalStructure structure) {
		return LOCKED.contains(structure);
	}

	private static boolean allowed(CrystalStructure structure, BlockPos pos) {
		return (structure == CrystalStructure.UNKNOWN || inside(pos)) && !CrystalHollowsScanner.nucleus(pos.getX(), pos.getZ());
	}

	private static void addNew(CrystalStructure structure, BlockPos pos) {
		if (!locked(structure) && !WAYPOINTS.containsKey(structure)) {
			add(structure, pos);
		}
	}

	private static void add(CrystalStructure structure, BlockPos pos) {
		if (!allowed(structure, pos)) {
			return;
		}
		if (structure != CrystalStructure.UNKNOWN) {
			BlockPos unknown = WAYPOINTS.get(CrystalStructure.UNKNOWN);
			if (unknown != null && Vec3.atCenterOf(unknown).distanceTo(Vec3.atCenterOf(pos)) < UNKNOWN_CLEAR) {
				WAYPOINTS.remove(CrystalStructure.UNKNOWN);
			}
		}
		WAYPOINTS.put(structure, pos);
	}

	static boolean inside(BlockPos pos) {
		return pos.getX() >= 202 && pos.getX() <= 823
			&& pos.getZ() >= 202 && pos.getZ() <= 823
			&& pos.getY() >= 31 && pos.getY() <= 188;
	}

	public record Mark(String label, BlockPos pos, int rgb, boolean nucleus) {
	}
}

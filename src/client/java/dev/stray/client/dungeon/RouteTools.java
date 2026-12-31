package dev.stray.client.dungeon;

import com.google.gson.*;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.stray.client.combat.OdinClicks;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.map.*;
import dev.stray.client.dungeon.map.Scanner;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.net.ServerTicks;
import dev.stray.client.net.SlotGuard;
import dev.stray.client.render.PovCapture;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Keys, undo, fix notes, smart start and the room checklist for etherwarp routes. */
public final class RouteTools {
	public static final int EDIT = 0, UNDO = 1, FIX = 2, SKIP = 3, BREAK = 4, RECORD = 5, ROULETTE = 6;
	public static final String[] LABELS = {"Edit point", "Undo", "Fix this", "Skip pause", "Mark break", "Record", "Room roulette"};
	private static final String[] IDS = {"edit", "undo", "fix", "skip", "break", "record", "roulette"};
	private static final String[] KEYS = {"", "key.keyboard.u", "key.keyboard.k", "key.keyboard.o", "key.keyboard.b", "key.keyboard.j", ""};
	private static final InputConstants.Key[] BOUND = new InputConstants.Key[KEYS.length];
	private static final boolean[] DOWN = new boolean[KEYS.length];
	private static final BlockPos START = new BlockPos(0, -1000, 0);
	private static final int MAX_UNDO = 200;
	private static final int WARP_LAG = 20; // ticks between sneaking and landing, for ping
	private static final Set<String> RECORDED = new HashSet<>(), SEALED = new HashSet<>();
	private static final Map<BlockPos, Integer> MINING = new HashMap<>(); // blocks being mined -> last tick looked at
	private static boolean recording;
	private static Vec3 lastPos;
	private static String lastKey;
	private static int recordTick, sneakTick = -100, etherTick = -100;
	private static final Deque<Undo> UNDOS = new ArrayDeque<>();
	private static Map<String, Map<BlockPos, BlockPos>> breaks;
	private static int breakStyle = -1, breakRgb = 0xFF8C1A, breakAlpha = 80;
	private static boolean swapTool = true, keepNext = true, planner = true, preAim = true, splits = true, swapDue;
	private static int swapPoint = -2;
	private static long minedAt = -1;
	private static int minedWait;
	private static boolean showBreaks = true, pointsGlow, pause = true, smart = true, wayOut = true, waitClear, hidden, loaded;
	private static final Set<String> SHOWN = new HashSet<>(); // rooms opened by a route key before they were cleared

	/** breaks is null unless the step replaced them too. */
	private record Undo(String key, List<BlockPos> points, Map<BlockPos, BlockPos> breaks) {}

	public record Row(String room, int points, int covered, int secrets, boolean scanned) {
		public boolean todo() {
			return covered < secrets;
		}
	}

	private RouteTools() {}

	// ---- settings

	static Path file(String name) {
		return FabricLoader.getInstance().getConfigDir().resolve("stray").resolve(name);
	}

	private static void load() {
		if (loaded) return;
		loaded = true;
		try {
			Path f = file("route-tools.json");
			if (Files.exists(f)) {
				JsonObject o = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
				if (o.has("pause")) pause = o.get("pause").getAsBoolean();
				if (o.has("wayOut")) wayOut = o.get("wayOut").getAsBoolean();
				if (o.has("waitForClear")) waitClear = o.get("waitForClear").getAsBoolean();
				if (o.has("smartStart")) smart = o.get("smartStart").getAsBoolean();
				if (o.has("swapTool")) swapTool = o.get("swapTool").getAsBoolean();
				if (o.has("keepNext")) keepNext = o.get("keepNext").getAsBoolean();
				if (o.has("planner")) planner = o.get("planner").getAsBoolean();
				if (o.has("preAim")) preAim = o.get("preAim").getAsBoolean();
				if (o.has("splits")) splits = o.get("splits").getAsBoolean();
				if (o.has("showBreaks")) showBreaks = o.get("showBreaks").getAsBoolean();
				if (o.has("breakStyle")) breakStyle = Math.clamp(o.get("breakStyle").getAsInt(), -1, 3);
				if (o.has("breakRgb")) breakRgb = o.get("breakRgb").getAsInt();
				if (o.has("breakAlpha")) breakAlpha = o.get("breakAlpha").getAsInt();
				for (int i = 0; i < KEYS.length; i++) if (o.has(IDS[i])) KEYS[i] = o.get(IDS[i]).getAsString();
			}
		} catch (Exception e) {
			System.err.println("[Stray] route-tools.json could not be read, using defaults: " + e);
		}
		for (int i = 0; i < KEYS.length; i++) BOUND[i] = OdinClicks.parseKey(KEYS[i]);
		AttackBlockCallback.EVENT.register((player, level, hand, block, face) -> keeps(player, block) ? InteractionResult.FAIL : InteractionResult.PASS);
	}

	/** A Dungeonbreaker held a moment too long must not take out the block to warp to next, unless that one is marked to be mined from here. */
	private static boolean keeps(Object player, BlockPos block) {
		LocalPlayer p = Minecraft.getInstance().player;
		int next = EtherwarpAim.next;
		return keepNext && p != null && player == p && StrayConfig.get().etherwarpAim && !StrayConfig.get().etherwarpAimEdit && !recording
				&& next >= 0 && next < EtherwarpAim.live.size() && EtherwarpAim.live.get(next).equals(block)
				&& isBreaker(p.getMainHandItem()) && !dueBreaks().contains(block);
	}

	private static void store() {
		JsonObject o = new JsonObject();
		o.addProperty("pause", pause);
		o.addProperty("wayOut", wayOut);
		o.addProperty("waitForClear", waitClear);
		o.addProperty("smartStart", smart);
		o.addProperty("swapTool", swapTool);
		o.addProperty("keepNext", keepNext);
		o.addProperty("planner", planner);
		o.addProperty("preAim", preAim);
		o.addProperty("splits", splits);
		o.addProperty("showBreaks", showBreaks);
		o.addProperty("breakStyle", breakStyle);
		o.addProperty("breakRgb", breakRgb);
		o.addProperty("breakAlpha", breakAlpha);
		for (int i = 0; i < KEYS.length; i++) o.addProperty(IDS[i], KEYS[i]);
		try {
			Files.writeString(file("route-tools.json"), o.toString());
		} catch (Exception e) {
			EtherwarpAim.chat("\u00a7cCould not save the route settings: " + e.getMessage());
		}
	}

	public static boolean pause() {
		load();
		return pause;
	}

	public static boolean smart() {
		load();
		return smart;
	}

	public static boolean wayOut() {
		load();
		return wayOut;
	}

	public static void setWayOut(boolean on) {
		load();
		wayOut = on;
		store();
	}

	/** Stray's "hide when done", but not while the warps shown lead out of a finished room. */
	public static boolean hideDone(boolean on) {
		return on && !WayOut.active();
	}

	public static boolean waitClear() {
		load();
		return waitClear;
	}

	public static void setWaitClear(boolean on) {
		load();
		waitClear = on;
		store();
	}

	/** No route in the current room yet: its mobs are still alive. */
	static boolean hidden() {
		return hidden;
	}

	/** Keeps the map read, not drawn, while the clear check needs it. */
	public static boolean readMap(boolean enabled) {
		return enabled || waitClear();
	}

	static void noRoom() {
		hidden = false;
	}

	/** The saved points, or null while the room is not cleared. Without a map that ticks rooms off nothing is known, so they show. */
	static Set<BlockPos> whenCleared(Set<BlockPos> points, DungeonRooms.Room room) {
		Set<BlockPos> leave = WayOut.route(room);
		if (leave != null) {
			hidden = false;
			return leave;
		}
		hidden = waitClear() && !recording && room != null && points != null && !points.isEmpty() && !SHOWN.contains(room.name())
			&& SkyblockLocation.inDungeon && MapUtils.calibrated && !cleared(room.name()) && marks();
		return hidden ? null : WayIn.route(points, room);
	}

	/** Some servers never draw checkmarks; one anywhere on this run's map proves this one does. */
	private static boolean marks() {
		for (String room : Scanner.UNIQUE_ROOMS.keySet()) if (cleared(room)) return true;
		return false;
	}

	private static boolean cleared(String room) {
		UniqueRoom r = Scanner.UNIQUE_ROOMS.get(room);
		if (r == null) return false;
		for (RoomTile t : r.tiles) // the checkmark is on one tile of a big room
			if (t.state() == RoomState.CLEARED || t.state() == RoomState.GREEN || t.state() == RoomState.FAILED) return true;
		return false;
	}

	public static void setPause(boolean on) {
		load();
		pause = on;
		store();
	}

	public static void setSmart(boolean on) {
		load();
		smart = on;
		store();
	}

	public static boolean planner() {
		load();
		return planner;
	}

	public static void setPlanner(boolean on) {
		load();
		planner = on;
		store();
	}

	public static boolean preAim() {
		load();
		return preAim;
	}

	public static void setPreAim(boolean on) {
		load();
		preAim = on;
		store();
	}

	/** Whether the route of a room not entered yet would still be hidden there. */
	static boolean waitsForClear(String room) {
		return waitClear() && !cleared(room) && marks();
	}

	public static boolean keepNext() {
		load();
		return keepNext;
	}

	public static void setKeepNext(boolean on) {
		load();
		keepNext = on;
		store();
	}

	public static boolean swapTool() {
		load();
		return swapTool;
	}

	public static void setSwapTool(boolean on) {
		load();
		swapTool = on;
		store();
	}

	public static boolean splits() {
		load();
		return splits;
	}

	public static void setSplits(boolean on) {
		load();
		splits = on;
		store();
	}

	public static String keyLabel(int i) {
		load();
		return OdinClicks.keyLabel(BOUND[i]);
	}

	/** An empty name leaves the action without a key. */
	public static void setKey(int i, String name) {
		load();
		KEYS[i] = name;
		BOUND[i] = OdinClicks.parseKey(name);
		DOWN[i] = true; // still held from the settings page
		store();
	}

	// ---- keys

	public static void frame(Minecraft mc) {
		load();
		boolean idle = mc.player != null && mc.level != null && mc.gui.screen() == null;
		for (int i = 0; i < BOUND.length; i++) {
			boolean down = OdinClicks.isPressed(BOUND[i]);
			boolean pressed = down && !DOWN[i] && idle;
			DOWN[i] = down;
			if (!pressed) continue;
			if (hidden && i != ROULETTE && DungeonRooms.current() != null) { // editing or asking for the route shows it
				SHOWN.add(DungeonRooms.current().name());
				if (i == SKIP) continue;
			}
			switch (i) {
				case EDIT -> EtherwarpAim.onPick(mc);
				case UNDO -> undo(mc);
				case FIX -> note(mc);
				case BREAK -> markBreak(mc);
				case RECORD -> toggleRecording();
				case ROULETTE -> Roulette.spin();
				default -> WaitPoints.skip();
			}
		}
	}

	// ---- editing

	/** Remembers this room's points as they are now. */
	public static void snapshot() {
		String key = EtherwarpAim.key(DungeonRooms.current());
		if (key == null) return;
		push(new Undo(key, saved(key), null));
	}

	private static void push(Undo u) {
		UNDOS.push(u);
		if (UNDOS.size() > MAX_UNDO) UNDOS.removeLast();
	}

	/** Stands in for Set.add in onPick: adds after the point being stood on, or at the end. */
	static boolean add(Set<BlockPos> points, BlockPos point) {
		snapshot();
		int on = standing(EtherwarpAim.live);
		if (points.contains(point)) return false;
		if (on < 0 || on >= points.size() - 1) return points.add(point);
		List<BlockPos> order = new ArrayList<>(points);
		order.add(on + 1, point);
		points.clear();
		points.addAll(order);
		EtherwarpAim.chat("\u00a77Placed after point " + (on + 1) + ": it is now point \u00a7f" + (on + 2) + "\u00a77, and later points moved down one.");
		return true;
	}

	private static void undo(Minecraft mc) {
		if (!StrayConfig.get().etherwarpAimEdit && !recording) return;
		if (UNDOS.isEmpty()) {
			EtherwarpAim.chat("\u00a77Nothing to undo.");
			return;
		}
		Undo u = UNDOS.pop();
		if (u.points.isEmpty()) EtherwarpAim.SAVED.remove(u.key);
		else EtherwarpAim.SAVED.put(u.key, new LinkedHashSet<>(u.points));
		if (u.breaks != null) {
			if (u.breaks.isEmpty()) breaks().remove(u.key);
			else breaks().put(u.key, u.breaks);
			saveBreaks();
			RECORDED.remove(u.key);
		}
		EtherwarpAim.save();
		EtherwarpAim.tick(mc);
		EtherwarpAim.chat("\u00a77Undone: " + u.key + " has " + u.points.size() + " points again.");
	}

	// ---- break markers

	/** Block to mine -> the route point it belongs to: START for before point 1, or null when not known. */
	static Map<String, Map<BlockPos, BlockPos>> breaks() {
		if (breaks != null) return breaks;
		breaks = new HashMap<>();
		Path f = file("etherwarp-breaks.json");
		if (!Files.exists(f)) return breaks;
		try {
			JsonObject o = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
			for (String room : o.keySet()) {
				Map<BlockPos, BlockPos> blocks = new LinkedHashMap<>();
				for (JsonElement e : o.getAsJsonArray(room)) {
					JsonArray a = e.getAsJsonArray();
					blocks.put(pos(a, 0), owner(a));
				}
				breaks.put(room, blocks);
			}
		} catch (Exception e) {
			breaks.clear();
			System.err.println("[Stray] etherwarp-breaks.json could not be read, kept as etherwarp-breaks.bad.json: " + e);
			try {
				Files.move(f, file("etherwarp-breaks.bad.json"), StandardCopyOption.REPLACE_EXISTING);
			} catch (Exception again) {
				System.err.println("[Stray] " + again);
			}
		}
		return breaks;
	}

	static BlockPos owner(JsonArray a) {
		return a.size() == 6 ? pos(a, 3) : a.size() == 4 ? START : null;
	}

	static JsonArray breakList(Map<BlockPos, BlockPos> all) {
		JsonArray list = new JsonArray();
		all.forEach((block, owner) -> {
			JsonArray a = pos(block);
			if (owner == START) a.add(0);
			else if (owner != null) a.addAll(pos(owner));
			list.add(a);
		});
		return list;
	}

	static BlockPos pos(JsonArray a, int from) {
		return new BlockPos(a.get(from).getAsInt(), a.get(from + 1).getAsInt(), a.get(from + 2).getAsInt());
	}

	private static List<BlockPos> saved(String key) {
		return new ArrayList<>(EtherwarpAim.SAVED.getOrDefault(key, Set.of()));
	}

	private static void markBreak(Minecraft mc) {
		if (!StrayConfig.get().etherwarpAim || !StrayConfig.get().etherwarpAimEdit) return;
		DungeonRooms.Room room = DungeonRooms.current();
		String key = EtherwarpAim.key(room);
		BlockHitResult hit = EtherwarpAim.ray(mc, mc.player, mc.player.getViewVector(1f));
		if (key == null || hit.getType() != HitResult.Type.BLOCK) {
			EtherwarpAim.chat("\u00a77Look at a block inside a known room to mark it.");
			return;
		}
		BlockPos p = inRoom(room, hit.getBlockPos());
		Map<BlockPos, BlockPos> blocks = breaks().computeIfAbsent(key, k -> new LinkedHashMap<>());
		List<BlockPos> route = saved(key);
		int at = WaitPoints.at();
		boolean added = !blocks.containsKey(p);
		if (added) blocks.put(p, at < 0 ? START : at < route.size() ? route.get(at) : null);
		else blocks.remove(p);
		if (blocks.isEmpty()) breaks.remove(key);
		if (!saveBreaks()) return;
		String when = route.isEmpty() ? "always shows here" : at < 0 ? "shows before your first point" : "shows at point " + (at + 1);
		EtherwarpAim.chat(added ? "\u00a77Break marker added: \u00a7f" + when + "\u00a77." : "\u00a77Break marker removed.");
	}

	static boolean saveBreaks() {
		JsonObject o = new JsonObject();
		breaks().forEach((name, all) -> o.add(name, breakList(all)));
		try {
			Files.writeString(file("etherwarp-breaks.json"), o.toString());
			return true;
		} catch (Exception e) {
			EtherwarpAim.chat("\u00a7cCould not save the break markers: " + e.getMessage());
			return false;
		}
	}

	/** World positions of the marked blocks for the last point landed on that are still standing. */
	private static List<BlockPos> dueBreaks() {
		Minecraft mc = Minecraft.getInstance();
		load();
		if (!showBreaks || !StrayConfig.get().etherwarpAim || mc.level == null) return List.of();
		if (WayOut.active()) {
			List<BlockPos> hole = new ArrayList<>();
			for (BlockPos p : WayOut.mine()) if (!mc.level.getBlockState(p).isAir()) hole.add(p);
			return hole;
		}
		DungeonRooms.Room room = DungeonRooms.current();
		String key = EtherwarpAim.key(room);
		Map<BlockPos, BlockPos> blocks = key == null ? null : breaks().get(key);
		if (blocks == null) return List.of();
		List<BlockPos> route = saved(key), due = new ArrayList<>();
		if (!route.isEmpty() && EtherwarpAim.live.isEmpty()) return due; // room finished, points hidden too
		blocks.forEach((block, owner) -> {
			if (!route.isEmpty()) {
				int point = owner == START ? -1 : route.contains(owner) ? route.indexOf(owner) : nearest(route, block);
				if (point != WayIn.savedIndex(WaitPoints.at())) return;
			}
			BlockPos world = room == null ? block : room.toWorld(block);
			if (world != null && !mc.level.getBlockState(world).isAir()) due.add(world);
		});
		return due;
	}

	/** Only with a Dungeonbreaker in the hotbar, so nobody without one gets stuck. */
	static boolean breaksInReach() {
		LocalPlayer p = Minecraft.getInstance().player;
		if (p == null || breakerSlot(p) < 0) return false;
		if (minedAt >= 0 && WaitPoints.at() == swapPoint) return true; // not confirmed yet
		Vec3 eye = p.getEyePosition();
		for (BlockPos b : dueBreaks()) {
			double x = b.getX() + 0.5 - eye.x, y = b.getY() + 0.5 - eye.y, z = b.getZ() + 0.5 - eye.z;
			if (x * x + y * y + z * z < 36) return true;
		}
		return false;
	}

	private static int nearest(List<BlockPos> route, BlockPos b) {
		int best = -1;
		double least = Double.MAX_VALUE;
		for (int i = 0; i < route.size(); i++) {
			BlockPos p = route.get(i);
			double x = p.getX() - b.getX(), y = p.getY() + 1 - b.getY(), z = p.getZ() - b.getZ(), d = x * x + y * y + z * z;
			if (d < least) {
				least = d;
				best = i;
			}
		}
		return best;
	}

	public static boolean showBreaks() {
		load();
		return showBreaks;
	}

	public static void setShowBreaks(boolean on) {
		load();
		showBreaks = on;
		store();
	}

	/** Same numbers as the points' own style; starts out matching it. */
	public static int breakStyle() {
		load();
		return breakStyle < 0 ? StrayConfig.get().etherwarpAimStyle : breakStyle;
	}

	public static void setBreakStyle(int style) {
		load();
		breakStyle = style;
		store();
	}

	public static int breakRgb() {
		load();
		return breakRgb;
	}

	public static void setBreakRgb(int rgb) {
		load();
		breakRgb = rgb == 0 ? 0x010101 : rgb; // as the points do: pure black draws nothing when glowing
		store();
	}

	public static int breakAlpha() {
		load();
		return breakAlpha;
	}

	public static void setBreakAlpha(int alpha) {
		load();
		breakAlpha = alpha;
		store();
	}

	/** Outline and fill; the glow is drawn by glowBreaks. */
	public static void drawBreaks() {
		int style = breakStyle(), rgb = breakRgb & 0xFFFFFF, alpha = Math.clamp(breakAlpha, 0, 255);
		if (style == 3) return;
		int line = Math.min(255, alpha * 2 + 50) << 24 | rgb, fill = alpha << 24 | rgb;
		for (BlockPos p : dueBreaks()) {
			GizmoStyle look = style == 0 ? GizmoStyle.strokeAndFill(line, 3f, fill) : style == 1 ? GizmoStyle.stroke(line, 3f) : GizmoStyle.fill(fill);
			Gizmos.cuboid(new AABB(p).inflate(0.01), look).setAlwaysOnTop();
		}
	}

	/** Warp item to Dungeonbreaker when a point has blocks to mine, and back once they are all gone. */
	public static void swap(Minecraft mc) {
		LocalPlayer p = mc.player;
		if (p == null || mc.gui.screen() != null) return;
		boolean due = !dueBreaks().isEmpty();
		int at = WaitPoints.at();
		if (due || at != swapPoint) minedAt = -1;
		if (at == swapPoint && due == swapDue) return;
		if (due && pause && WaitPoints.holdingHere()) return; // the secret first
		boolean cleared = !due && swapDue && at == swapPoint;
		if (cleared && !confirmed(mc)) return;
		int slot = -1;
		if (swapTool && due && EtherwarpAim.holdingEther(p)) slot = breakerSlot(p);
		else if (swapTool && cleared && isBreaker(p.getMainHandItem()) && !digsOn(at)) slot = EtherwarpAim.etherSlot(p);
		if (slot >= 0 && !SlotGuard.canSwap()) return; // one swap a tick: try again on the next
		swapPoint = at;
		swapDue = due;
		if (slot < 0) return;
		p.getInventory().setSelectedSlot(slot);
		SlotGuard.markSwapped();
	}

	/** The next point is right below and has blocks to mine too: one long dig, the tool stays out. */
	private static boolean digsOn(int at) {
		List<BlockPos> live = EtherwarpAim.live;
		DungeonRooms.Room room = DungeonRooms.current();
		if (room == null || at < 0 || at + 1 >= live.size()) return false;
		BlockPos a = live.get(at), b = live.get(at + 1);
		return a.getY() - b.getY() > 2 && Math.abs(a.getX() - b.getX()) < 2 && Math.abs(a.getZ() - b.getZ()) < 2 && hasBreaks(EtherwarpAim.key(room), room.toRoom(b));
	}

	/**
	 * Blocks vanish here before the server has broken them. Counted in server ticks, which stop when it lags: the ones
	 * already on the way, plus one sent after it saw the last block go. A block it puts back starts this over.
	 */
	private static boolean confirmed(Minecraft mc) {
		if (minedAt < 0) {
			minedAt = ServerTicks.seen();
			minedWait = 0;
		}
		PlayerInfo me = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
		int ping = me == null || me.getLatency() <= 0 ? 100 : me.getLatency();
		if (ServerTicks.seen() - minedAt <= (ping + 49) / 50 && ++minedWait < 100) return false; // 5 s at most
		minedAt = -1;
		return true;
	}

	private static int breakerSlot(LocalPlayer p) {
		for (int i = 0; i < 9; i++) if (isBreaker(p.getInventory().getItem(i))) return i;
		return -1;
	}

	private static boolean isBreaker(ItemStack s) {
		return !s.isEmpty() && ("DUNGEONBREAKER".equals(OdinClicks.itemId(s)) || s.getHoverName().getString().toLowerCase(Locale.ROOT).contains("dungeonbreaker"));
	}

	/** Wraps EtherwarpAim.glowing: the glow pass also has to run for breaks alone. */
	public static boolean glow(boolean points) {
		pointsGlow = points;
		return points || breakStyle() >= 2 && !PovCapture.capturing() && !dueBreaks().isEmpty();
	}

	/** The points for the glow pass: none when it only runs for breaks. */
	public static List<BlockPos> glowPoints(List<BlockPos> live) {
		return pointsGlow ? live : List.of();
	}

	public static void glowBreaks(Vec3 camera, PoseStack.Pose pose, VertexConsumer out) {
		if (breakStyle() < 2) return;
		int argb = Math.clamp(breakAlpha * 2 + 50, 38, 229) << 24 | breakRgb & 0xFFFFFF;
		for (BlockPos p : dueBreaks()) {
			float x = (float) (p.getX() - camera.x), y = (float) (p.getY() - camera.y), z = (float) (p.getZ() - camera.z);
			EtherwarpAim.box(out, pose, argb, x, y, z, x + 1f, y + 1f, z + 1f);
		}
	}

	// ---- recording: a normal run becomes the room's route

	static boolean recording() {
		return recording;
	}

	private static void toggleRecording() {
		if (recording) {
			if (lastKey != null && RECORDED.contains(lastKey) && !SEALED.contains(lastKey)) summary(lastKey);
			stopRecording();
			EtherwarpAim.chat("\u00a77Recording off.");
			return;
		}
		recording = true;
		String had = lastKey == null || saved(lastKey).isEmpty() ? "" : " This room's old route is replaced at your first warp; \u00a7f" + keyLabel(UNDO) + "\u00a77 brings it back.";
		EtherwarpAim.chat("\u00a7cRecording. \u00a77Run the room: each warp becomes a point, each block you mine a break." + had);
	}

	private static void stopRecording() {
		recording = false;
		RECORDED.clear();
		SEALED.clear();
		MINING.clear();
	}

	/** A new world or a restarted room: a good recording must not be recorded over by the next run. */
	static void worldChanged() {
		lastPos = null;
		lastKey = null;
		hidden = false;
		minedAt = -1;
		SHOWN.clear();
		stopRecording();
		importRoutes();
	}

	private static String news; // for chat, once there is a player
	private static final String BUNDLED = "stray-routes-1.json"; // a new number hands them out again

	/** stray/new-routes/*.json: {"Room": [[x,y,z] points, breaks as in etherwarp-breaks.json]}. Replaces those rooms; the old ones are kept as .old and for undo. */
	private static void importRoutes() {
		Path dir = file("new-routes");
		unpack(dir);
		if (!Files.isDirectory(dir)) return;
		try (DirectoryStream<Path> found = Files.newDirectoryStream(dir, "*.json")) {
			for (Path f : found) importRoute(f);
		} catch (Exception e) {
			System.err.println("[Stray] new-routes could not be read: " + e);
		}
	}

	/** Once: hands over the routes that come with Stray, for rooms with no points yet. */
	private static void unpack(Path dir) {
		Path f = dir.resolve(BUNDLED);
		if (Files.exists(f.resolveSibling(BUNDLED + ".done")) || Files.exists(f.resolveSibling(BUNDLED + ".bad"))) return;
		try {
			JsonObject all = bundled();
			EtherwarpAim.savedRooms(); // loads the saved points first
			all.keySet().removeIf(room -> !saved(room).isEmpty());
			Files.createDirectories(dir);
			Files.writeString(f, all.toString());
		} catch (Exception e) {
			System.err.println("[Stray] the bundled routes were not unpacked: " + e);
		}
	}

	/** {"Room": [points, breaks as in etherwarp-breaks.json]} */
	static JsonObject bundled() throws java.io.IOException {
		try (InputStream in = RouteTools.class.getResourceAsStream("/assets/stray/etherwarp/routes.json")) {
			return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	private static void importRoute(Path f) {
		String name = f.getFileName().toString();
		try {
			JsonObject in = JsonParser.parseString(Files.readString(f)).getAsJsonObject(), old = new JsonObject();
			Map<String, Map<BlockPos, BlockPos>> marks = new HashMap<>();
			EtherwarpAim.savedRooms(); // makes Stray load its own points first
			for (String room : in.keySet()) {
				Map<BlockPos, BlockPos> blocks = new LinkedHashMap<>();
				boolean points = false;
				for (JsonElement e : in.getAsJsonArray(room)) {
					JsonArray a = e.getAsJsonArray();
					BlockPos p = pos(a, 0);
					if (a.size() == 3) points = true;
					else blocks.put(p, owner(a));
				}
				if (!points) throw new IllegalArgumentException("no points for " + room);
				marks.put(room, blocks);
				JsonArray had = breakList(breaks().getOrDefault(room, Map.of()));
				for (BlockPos p : saved(room)) had.add(pos(p));
				if (!had.isEmpty()) old.add(room, had);
			}
			if (old.size() > 0) {
				Path keep = f.resolveSibling(name + ".old");
				for (int i = 2; Files.exists(keep); i++) keep = f.resolveSibling(name + ".old" + i);
				Files.writeString(keep, old.toString());
			}
			Files.move(f, f.resolveSibling(name + ".done"), StandardCopyOption.REPLACE_EXISTING);
			marks.forEach((room, blocks) -> {
				if (marks.size() == 1) push(new Undo(room, saved(room), new LinkedHashMap<>(breaks().getOrDefault(room, Map.of())))); // a pack would bury the undo of your own edits
				if (blocks.isEmpty()) breaks().remove(room);
				else breaks().put(room, blocks);
			});
			EtherwarpAim.importRooms(in); // skips the breaks: they are not three numbers long
			saveBreaks();
			if (!marks.isEmpty()) news = "\u00a7aNew routes for " + marks.size() + (marks.size() == 1 ? " room" : " rooms") + "\u00a77, the old ones are kept in config/stray/new-routes.";
		} catch (Exception e) {
			System.err.println("[Stray] new-routes/" + name + " was not imported: " + e);
			try {
				Files.move(f, f.resolveSibling(name + ".bad"), StandardCopyOption.REPLACE_EXISTING);
			} catch (Exception again) {
				System.err.println("[Stray] " + again);
			}
		}
	}

	/** The last secret was counted: warps after it are the way out, not the route. */
	static void roomDone() {
		if (!recording || lastKey == null || !RECORDED.contains(lastKey) || !SEALED.add(lastKey)) return;
		summary(lastKey);
	}

	static void record(String key) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer p = mc.player;
		if (p == null || mc.level == null) return;
		if (news != null) EtherwarpAim.chat(news);
		news = null;
		recordTick++;
		if (p.isShiftKeyDown()) sneakTick = recordTick;
		if (EtherwarpAim.holdingEther(p)) etherTick = recordTick;
		Vec3 v = p.position(), from = lastPos;
		lastPos = v;
		lastKey = key;
		if (!recording || key == null || SEALED.contains(key)) {
			MINING.clear();
			return;
		}
		DungeonRooms.Room room = DungeonRooms.current();
		watchMining(mc, p, room, key);
		// an etherwarp puts the player dead centre on a block, some way off, shortly after sneaking with the item
		if (from == null || recordTick - sneakTick > WARP_LAG || recordTick - etherTick > WARP_LAG) return;
		double x = v.x - from.x, y = v.y - from.y, z = v.z - from.z;
		if (x * x + y * y + z * z < 4 || !centred(v.x) || !centred(v.z)) return;
		BlockPos on = inRoom(room, new BlockPos((int) Math.floor(v.x), (int) Math.floor(v.y - 0.5), (int) Math.floor(v.z)));
		boolean first = begin(key);
		Set<BlockPos> points = EtherwarpAim.SAVED.computeIfAbsent(key, k -> new LinkedHashSet<>());
		if (points.contains(on)) return; // a room holds each block once
		if (!first) snapshot();
		points.add(on);
		EtherwarpAim.save();
	}

	private static boolean centred(double c) {
		return Math.abs(c - Math.floor(c) - 0.5) < 0.02;
	}

	/** Clears the room for a fresh recording, once, with everything kept for undo. */
	private static boolean begin(String key) {
		if (!RECORDED.add(key)) return false;
		push(new Undo(key, saved(key), new LinkedHashMap<>(breaks().getOrDefault(key, Map.of()))));
		EtherwarpAim.SAVED.remove(key);
		if (breaks().remove(key) != null) saveBreaks();
		return true;
	}

	private static void watchMining(Minecraft mc, LocalPlayer p, DungeonRooms.Room room, String key) {
		boolean mined = false;
		for (Iterator<Map.Entry<BlockPos, Integer>> it = MINING.entrySet().iterator(); it.hasNext();) {
			Map.Entry<BlockPos, Integer> e = it.next();
			if (mc.level.getBlockState(e.getKey()).isAir()) {
				begin(key);
				List<BlockPos> route = saved(key);
				int at = WaitPoints.at();
				breaks().computeIfAbsent(key, k -> new LinkedHashMap<>()).put(inRoom(room, e.getKey()), route.isEmpty() || at < 0 ? START : route.get(Math.min(at, route.size() - 1)));
				mined = true;
				it.remove();
			} else if (recordTick - e.getValue() > 20) {
				it.remove();
			}
		}
		if (mined) saveBreaks();
		if (!isBreaker(p.getMainHandItem())) return;
		BlockHitResult hit = EtherwarpAim.ray(mc, p, p.getViewVector(1f));
		if (hit.getType() != HitResult.Type.BLOCK) return;
		BlockPos b = hit.getBlockPos();
		Vec3 eye = p.getEyePosition();
		double x = b.getX() + 0.5 - eye.x, y = b.getY() + 0.5 - eye.y, z = b.getZ() + 0.5 - eye.z;
		if (x * x + y * y + z * z < 36) MINING.put(new BlockPos(b.getX(), b.getY(), b.getZ()), recordTick);
	}

	private static void summary(String key) {
		List<BlockPos> route = saved(key);
		List<int[]> secrets = WaitPoints.all().getOrDefault(key, List.of()), covered = new ArrayList<>();
		for (int i = 0; i < route.size(); i++) covered.addAll(WaitPoints.at(i, route, secrets, key));
		StringBuilder missing = new StringBuilder();
		for (int[] s : secrets) if (!covered.contains(s)) missing.append(missing.isEmpty() ? "" : ", ").append(s[3] == 2 ? "item " : s[3] == 1 ? "bat " : "secret ").append(s[0]).append(' ').append(s[1]).append(' ').append(s[2]);
		EtherwarpAim.chat("\u00a7aRecorded " + key + "\u00a77: " + route.size() + " points, " + breaks().getOrDefault(key, Map.of()).size() + " breaks, " + covered.size() + "/" + secrets.size() + " secrets covered." + (missing.isEmpty() ? "" : " No point near: \u00a7f" + missing));
	}

	/** The recording line for the screen, or null. */
	static String recordingText() {
		if (!recording) return null;
		if (lastKey == null) return "REC   waiting for the room";
		if (SEALED.contains(lastKey)) return "REC   " + lastKey + " saved";
		return "REC   " + lastKey + "   " + (RECORDED.contains(lastKey) ? saved(lastKey).size() + " points, " + breaks().getOrDefault(lastKey, Map.of()).size() + " breaks" : "warp to start");
	}

	// ---- fix notes

	private static void note(Minecraft mc) {
		DungeonRooms.Room room = DungeonRooms.current();
		String key = EtherwarpAim.key(room);
		if (key == null) {
			EtherwarpAim.chat("\u00a77Can't note this: the room isn't known yet.");
			return;
		}
		LocalPlayer p = mc.player;
		Vec3 at = p.position();
		int next = EtherwarpAim.next;
		JsonObject o = new JsonObject();
		o.addProperty("time", LocalDateTime.now().withNano(0).toString());
		o.addProperty("room", key);
		o.addProperty("lastPoint", Math.max(0, WayIn.savedIndex(WaitPoints.at()) + 1));
		o.addProperty("nextPoint", next < EtherwarpAim.live.size() ? WayIn.savedIndex(next) + 1 : 0);
		o.add("standingOn", pos(inRoom(room, p.getOnPos())));
		o.addProperty("feetY", at.y);
		BlockHitResult hit = EtherwarpAim.ray(mc, p, p.getViewVector(1f));
		if (hit.getType() == HitResult.Type.BLOCK) o.add("lookingAt", pos(inRoom(room, hit.getBlockPos())));
		o.addProperty("sneaking", p.isShiftKeyDown());
		o.addProperty("paused", WaitPoints.holding());
		o.addProperty("secrets", WaitPoints.count());
		JsonArray route = new JsonArray();
		for (BlockPos q : EtherwarpAim.SAVED.getOrDefault(key, Set.of())) route.add(pos(q));
		o.add("route", route);
		try {
			Files.writeString(file("etherwarp-fixes.txt"), o + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
			EtherwarpAim.chat("\u00a77Noted for fixing: \u00a7f" + key + "\u00a77, after point " + (Math.max(0, WayIn.savedIndex(WaitPoints.at()) + 1)) + ".");
		} catch (Exception e) {
			EtherwarpAim.chat("\u00a7cCould not save the note: " + e.getMessage());
		}
	}

	static BlockPos inRoom(DungeonRooms.Room room, BlockPos p) {
		return room == null ? p : room.toRoom(p);
	}

	static JsonArray pos(BlockPos p) {
		JsonArray a = new JsonArray();
		a.add(p.getX());
		a.add(p.getY());
		a.add(p.getZ());
		return a;
	}

	// ---- smart start

	/** The route point being stood on, by the same rule EtherwarpAim.tick uses, or -1. */
	static int standing(List<BlockPos> live) {
		LocalPlayer p = Minecraft.getInstance().player;
		if (p == null) return -1;
		Vec3 v = p.position();
		BlockPos on = p.getOnPos();
		int found = -1;
		for (int i = 0; i < live.size(); i++) {
			BlockPos b = live.get(i);
			double x = v.x - (b.getX() + 0.5), z = v.z - (b.getZ() + 0.5), y = v.y - (b.getY() + 1);
			if (b.equals(on) || x * x + z * z < 1 && y > -1.05 && y < 1.5) found = i;
		}
		return found;
	}

	/** Whether the floor under or right beside the point is mined, to drop down there. */
	static boolean dug(String key, BlockPos point) {
		for (var e : breaks().getOrDefault(key, Map.of()).entrySet()) {
			BlockPos b = e.getKey();
			if (point.equals(e.getValue()) && b.getY() == point.getY() && Math.abs(b.getX() - point.getX()) + Math.abs(b.getZ() - point.getZ()) < 2) return true;
		}
		return false;
	}

	static boolean hasBreaks(String key, BlockPos point) {
		return breaks().getOrDefault(key, Map.of()).containsValue(point);
	}

	static boolean inView(BlockPos b) {
		Minecraft mc = Minecraft.getInstance();
		Vec3 eye = mc.player.getEyePosition();
		double[][] spots = {{0.5, 0.95, 0.5}, {0.5, 0.5, 0.05}, {0.5, 0.5, 0.95}, {0.05, 0.5, 0.5}, {0.95, 0.5, 0.5}};
		for (double[] s : spots) {
			double x = b.getX() + s[0] - eye.x, y = b.getY() + s[1] - eye.y, z = b.getZ() + s[2] - eye.z;
			double far = Math.sqrt(x * x + y * y + z * z);
			if (far > 61 || far < 0.01) continue;
			BlockHitResult hit = EtherwarpAim.ray(mc, mc.player, new Vec3(x / far, y / far, z / far));
			if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(b)) return true;
		}
		return false;
	}

	// ---- checklist

	/** Every known room, unfinished ones first. */
	public static List<Row> rooms() {
		EtherwarpAim.savedRooms(); // loads the saved routes
		List<Row> rows = new ArrayList<>();
		for (Map.Entry<String, List<int[]>> e : WaitPoints.all().entrySet()) {
			List<BlockPos> points = new ArrayList<>(EtherwarpAim.SAVED.getOrDefault(e.getKey(), Set.of()));
			int covered = 0;
			for (int i = 0; i < points.size(); i++) covered += WaitPoints.at(i, points, e.getValue(), e.getKey()).size();
			rows.add(new Row(e.getKey(), points.size(), covered, e.getValue().size(), Files.exists(file("rooms").resolve(e.getKey() + ".json.gz"))));
		}
		rows.sort(Comparator.comparing((Row r) -> !r.todo()).thenComparing(r -> r.points() > 0).thenComparing(Row::room));
		return rows;
	}
}

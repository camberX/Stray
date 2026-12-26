package dev.stray.client.item;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import dev.stray.Stray;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.autoleap.AutoRag;
import dev.stray.client.location.SkyblockLocation;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Auto loadout: a chat message you pick (the trigger) swaps to a SkyBlock loadout through
 * /loadouts, with the same menu job as Auto Rag. Loadouts go by number; their names and icons
 * are read whenever you have the loadouts menu open.
 *
 * <p>Kept in {@code config/stray/autoloadout.json}. Not in Stray Legit.
 */
public final class AutoLoadout {
	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
	public static final int PER_PAGE = 12;
	private static final int MAX_PAGES = 9;
	/** The page must look the same this many ticks before it's read (it can fill in late). */
	private static final int SETTLED = 3;
	private static final int RETURN_TICKS = 10;

	public static final class Loadout {
		public String name = "";
		public JsonElement icon;
	}

	public static final class Setup {
		public List<ChatTrigger> triggers = new ArrayList<>();
		/** Loadout number (from 1) → how it looks in the menu. */
		public Map<Integer, Loadout> loadouts = new TreeMap<>();
		public int pages = 1;
	}

	private static Setup setup;
	private static final Map<Integer, ItemStack> ICONS = new HashMap<>();

	private static int pending;
	private static long pendingAt;
	private static ClientLevel lastLevel;

	private static int lastPrint;
	private static int settled;
	private static int readPrint;
	/** Opened from the setup screen: go back to it once the menu closes. */
	private static boolean returning;
	private static boolean sawMenu;
	private static int closedTicks;

	private AutoLoadout() {
	}

	// ---------------------------------------------------------------- setup

	public static Setup setup() {
		if (setup == null) {
			load();
		}
		return setup;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("stray").resolve("autoloadout.json");
	}

	private static void load() {
		setup = new Setup();
		Path path = file();
		if (!Files.isRegularFile(path)) {
			return;
		}
		try {
			Setup read = GSON.fromJson(Files.readString(path), Setup.class);
			if (read == null) {
				return;
			}
			setup.triggers = ChatTrigger.valid(read.triggers);
			setup.pages = Math.clamp(read.pages, 1, MAX_PAGES);
			if (read.loadouts != null) {
				read.loadouts.forEach((number, loadout) -> {
					if (number != null && loadout != null && loadout.name != null) {
						setup.loadouts.put(number, loadout);
					}
				});
			}
		} catch (Exception exception) {
			Stray.LOGGER.warn("Could not read the auto loadout setup", exception);
		}
	}

	public static void save() {
		if (setup == null) {
			return;
		}
		try {
			dev.stray.client.util.SafeFiles.write(file(), GSON.toJson(setup));
		} catch (IOException exception) {
			Stray.LOGGER.warn("Could not save the auto loadout setup", exception);
		}
	}

	/** "Loadout 3", with its name in the menu when that says more. */
	public static String label(int number) {
		Loadout loadout = setup().loadouts.get(number);
		String plain = "Loadout " + number;
		return loadout == null || loadout.name.isBlank() || loadout.name.equalsIgnoreCase(plain) ? plain : plain + " · " + loadout.name;
	}

	/** The item to draw for a loadout; empty when the menu hasn't been read yet. */
	public static ItemStack icon(int number) {
		ItemStack cached = ICONS.get(number);
		if (cached != null) {
			return cached;
		}
		Loadout loadout = setup().loadouts.get(number);
		if (loadout == null || loadout.icon == null || Minecraft.getInstance().level == null) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = AutoPet.decode(loadout.icon);
		ICONS.put(number, stack);
		return stack;
	}

	/** The number a trigger's pick stands for; 0 when none is picked. */
	public static int number(String pick) {
		try {
			return pick == null || pick.isEmpty() ? 0 : Math.max(0, Integer.parseInt(pick));
		} catch (NumberFormatException ignored) {
			return 0;
		}
	}

	// ---------------------------------------------------------------- reading the menu

	/** From the setup screen's button: opens the loadouts menu and comes back when you close it. */
	public static void openLoadoutsMenu() {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return;
		}
		client.gui.setScreen(null);
		returning = true;
		sawMenu = false;
		closedTicks = 0;
		dev.stray.client.ui.LoadoutsScreen.allowReopen();
		client.player.connection.sendCommand("loadouts");
	}

	/** END_CLIENT_TICK: reads the loadouts menu while it's open. Only looks, never clicks. */
	public static void tick(Minecraft client) {
		LocalPlayer player = client.player;
		if (player == null) {
			returning = false;
			return;
		}
		if (client.gui.screen() == null || player.containerMenu == player.inventoryMenu || !SkyblockLocation.inSkyblock
			|| !LoadoutsMenus.matches(player.containerMenu, client.gui.screen().getTitle())) {
			settled = 0;
			readPrint = 0;
			comeBack(client);
			return;
		}
		sawMenu = true;
		closedTicks = 0;
		int print = AutoPet.print(player.containerMenu);
		settled = print == lastPrint ? settled + 1 : 0;
		lastPrint = print;
		if (settled < SETTLED || print == readPrint) {
			return;
		}
		readPrint = print;
		read(LoadoutsMenus.read(player.containerMenu, client.gui.screen().getTitle()));
	}

	private static void comeBack(Minecraft client) {
		if (!returning) {
			return;
		}
		if (client.gui.screen() != null) {
			// Something else was opened instead.
			returning = false;
			return;
		}
		if (++closedTicks >= (sawMenu ? RETURN_TICKS : 100)) {
			returning = false;
			if (sawMenu) {
				client.gui.setScreen(new dev.stray.client.ui.AutoLoadoutScreen(null));
			} else {
				message("§cAuto Loadout: the loadouts menu didn't open.");
			}
		}
	}

	private static void read(LoadoutsMenus.Snapshot snap) {
		String[] label = snap.page().split("/");
		int page = label.length == 2 ? number(label[0].trim()) : 1;
		int pages = label.length == 2 ? number(label[1].trim()) : 1;
		if (page < 1 || page > MAX_PAGES || !snap.hasItems()) {
			return;
		}
		Setup setup = setup();
		setup.pages = Math.clamp(pages, page, MAX_PAGES);
		for (int i = 0; i < snap.loadouts().size() && i < PER_PAGE; i++) {
			int number = (page - 1) * PER_PAGE + i + 1;
			LoadoutsMenus.Piece piece = snap.loadouts().get(i);
			ICONS.remove(number);
			if (LoadoutsMenus.isFiller(piece.stack())) {
				setup.loadouts.remove(number);
				continue;
			}
			Loadout loadout = new Loadout();
			loadout.name = piece.name().replace("✔", "").replace("✓", "").trim();
			loadout.icon = AutoPet.encode(AutoPet.iconOf(piece.stack()));
			setup.loadouts.put(number, loadout);
		}
		save();
	}

	// ---------------------------------------------------------------- swapping

	/** A chat line, colours removed. */
	public static void onChat(String plain) {
		if (!StrayConfig.get().autoLoadout || !SkyblockLocation.inSkyblock) {
			return;
		}
		int number = number(ChatTrigger.match(setup().triggers, plain));
		if (number > 0) {
			// After the set delay; a newer swap replaces one that hasn't started.
			pending = number;
			pendingAt = System.currentTimeMillis() + delay();
		}
	}

	/** A swap is about to start: Auto Pet goes after it, as the loadout brings its own pet. */
	static boolean waiting() {
		return pending > 0;
	}

	/** Tick start: hands a due swap to the menu job. */
	public static void step(Minecraft client) {
		if (client.level != lastLevel) {
			lastLevel = client.level;
			pending = 0;
		}
		if (pending == 0 || client.player == null || System.currentTimeMillis() < pendingAt || AutoHotbar.midSwap()) {
			return;
		}
		int number = pending;
		pending = 0;
		AutoRag.queueChatLoadout(number);
	}

	public static long delay() {
		return AutoPet.delay(StrayConfig.get().autoLoadoutDelay, StrayConfig.get().autoLoadoutJitter);
	}

	private static void message(String text) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null) {
			player.sendSystemMessage(Component.literal("§bStray §7» " + text));
		}
	}
}

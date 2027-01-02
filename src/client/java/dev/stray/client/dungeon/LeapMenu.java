package dev.stray.client.dungeon;

import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.Edition;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.DungeonParty.DungeonClass;
import dev.stray.client.dungeon.DungeonParty.Member;
import dev.stray.client.dungeon.autoleap.InstantLeap;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.net.PacketDebug;
import dev.stray.client.util.Chat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static dev.stray.client.dungeon.DungeonParty.DungeonClass.ARCHER;
import static dev.stray.client.dungeon.DungeonParty.DungeonClass.BERSERK;
import static dev.stray.client.dungeon.DungeonParty.DungeonClass.HEALER;
import static dev.stray.client.dungeon.DungeonParty.DungeonClass.MAGE;
import static dev.stray.client.dungeon.DungeonParty.DungeonClass.TANK;

/**
 * Custom Spirit Leap / "Teleport to Player" menu. The leap logic is NoammAddons'
 * LeapMenu (CC0), ported as-is: the heads are read from the real menu, and a leap
 * is the same single left click on that player's head slot, followed by the same
 * close. Only the drawing ({@link LeapMenuView}) is Stray's own.
 */
public final class LeapMenu {
	public static final String[] SORTING = {"A-Z Class", "A-Z Name", "Odin Sorting", "No Sorting", "Custom"};
	/** Custom order ({@link StrayConfig#leapOrder}), after Odin's "Custom sorting". */
	public static final int CUSTOM = 4;

	public record Entry(int slotIndex, Member player) {
	}

	private static final Pattern HEAD_NAME = Pattern.compile("(?:\\[.+?] )?(\\w+)");
	private static volatile boolean testMode;
	private static final List<Member> TEST_TEAM = new ArrayList<>();
	private static final Entry[] PLAYERS = new Entry[4];
	private static boolean clicked;
	/** The menu's items haven't arrived yet: nothing to say "No players found" about. */
	private static boolean loading;

	private LeapMenu() {
	}

	public static Entry[] players() {
		return PLAYERS;
	}

	public static boolean loading() {
		return loading;
	}

	public static boolean testMode() {
		return testMode;
	}

	/**
	 * Test mode: any chest or container you open is shown as the leap menu with four
	 * made-up teammates on fixed slots, so the click and close can be compared with a
	 * click by hand anywhere, without a dungeon. Clicking a panel sends the same click
	 * a real leap would, on that slot.
	 */
	public static void setTestMode(boolean on) {
		testMode = on;
		TEST_TEAM.clear();
	}

	public static boolean isLeapMenu(Screen screen) {
		if (!Edition.LEGIT && InstantLeap.isScreen(screen)) {
			return true;
		}
		if (testMode && screen instanceof AbstractContainerScreen<?>
			&& !(screen instanceof InventoryScreen)
			&& !(screen instanceof CreativeModeInventoryScreen)) {
			return true;
		}
		if (!(screen instanceof AbstractContainerScreen<?>) || !StrayConfig.get().leapMenuEnabled || !SkyblockLocation.inDungeon) {
			return false;
		}
		String title = screen.getTitle().getString().toLowerCase(Locale.ROOT);
		return title.contains("spirit leap") || title.contains("teleport to player");
	}

	public static boolean active() {
		return isLeapMenu(Minecraft.getInstance().gui.screen());
	}

	public static void updateLeapMenu() {
		Arrays.fill(PLAYERS, null);
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) {
			return;
		}
		AbstractContainerMenu menu = client.player.containerMenu;
		loading = false;
		if (testMode) {
			fillTest(client, menu);
			return;
		}
		Map<String, Integer> loadedHeads = new HashMap<>();
		// No leap menu from the server yet (the instant menu): your own inventory is not it.
		int size = menu == client.player.inventoryMenu ? 0 : menu.slots.size() - 36;
		boolean empty = true;
		for (int i = 0; i < size && empty; i++) {
			empty = menu.slots.get(i).getItem().isEmpty();
		}
		loading = empty;
		// Instant leap menu: until the heads arrive, every teammate gets a placeholder (slot -1)
		// and a click on it is queued (Noamm's change). Not in Stray Legit.
		boolean awaiting = empty && !Edition.LEGIT && InstantLeap.enabled();
		for (int i = 0; i < size; i++) {
			ItemStack stack = menu.slots.get(i).getItem();
			if (!stack.is(Items.PLAYER_HEAD)) {
				continue;
			}
			Matcher m = HEAD_NAME.matcher(stack.getHoverName().getString());
			if (m.find()) {
				loadedHeads.put(m.group(1), i);
			}
		}
		List<Member> sorted = sortTeammates(DungeonParty.others());
		for (int i = 0; i < Math.min(4, sorted.size()); i++) {
			Member player = sorted.get(i);
			Integer slotIndex = loadedHeads.get(player.name);
			if (slotIndex == null && awaiting) {
				slotIndex = -1;
			}
			if (slotIndex != null) {
				PLAYERS[i] = new Entry(slotIndex, player);
			}
		}
	}

	private static void fillTest(Minecraft client, AbstractContainerMenu menu) {
		if (TEST_TEAM.isEmpty()) {
			for (DungeonClass clazz : List.of(MAGE, ARCHER, HEALER, TANK)) {
				TEST_TEAM.add(DungeonParty.testMember("Test" + clazz.label, clazz, client.player.getSkin()));
			}
		}
		for (Member member : TEST_TEAM) {
			member.entity = client.player;
		}
		int size = menu.slots.size() - 36;
		int[] slots = size >= 27 ? new int[] {11, 12, 14, 15} : new int[] {0, 1, 2, 3};
		for (int i = 0; i < 4; i++) {
			if (slots[i] < size) {
				PLAYERS[i] = new Entry(slots[i], TEST_TEAM.get(i));
			}
		}
	}

	public static List<Member> sortTeammates(List<Member> teammates) {
		List<Member> out = new ArrayList<>(teammates);
		switch (StrayConfig.get().leapSorting) {
			case 0 -> out.sort(Comparator.<Member>comparingInt(m -> m.clazz.ordinal()).thenComparing(m -> m.name));
			case 1 -> out.sort(Comparator.comparing(m -> m.name));
			case 2 -> {
				return odinSorting(out);
			}
			case CUSTOM -> {
				List<String> order = customOrder();
				// Listed teammates in that order; everyone else after them, as they were.
				out.sort(Comparator.comparingInt(m -> {
					int at = order.indexOf(m.name.toLowerCase(Locale.ROOT));
					return at < 0 ? Integer.MAX_VALUE : at;
				}));
			}
		}
		return out;
	}

	/** The names of the Custom order, lower case. */
	public static List<String> customOrder() {
		List<String> order = StrayConfig.get().leapOrder;
		return order == null ? List.of() : order;
	}

	/** Sets the Custom order: blanks and repeated names are dropped. Doesn't save the config. */
	public static void setCustomOrder(List<String> names) {
		List<String> order = new ArrayList<>();
		for (String name : names) {
			String clean = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
			if (!clean.isEmpty() && !order.contains(clean) && order.size() < PLAYERS.length) {
				order.add(clean);
			}
		}
		StrayConfig.get().leapOrder = order;
	}

	private static final Map<DungeonClass, List<DungeonClass>> ODIN = Map.of(
		ARCHER, List.of(MAGE, BERSERK, HEALER, TANK),
		MAGE, List.of(ARCHER, BERSERK, HEALER, TANK),
		BERSERK, List.of(ARCHER, MAGE, HEALER, TANK),
		HEALER, List.of(ARCHER, BERSERK, MAGE, TANK),
		TANK, List.of(ARCHER, BERSERK, HEALER, MAGE)
	);

	private static List<Member> odinSorting(List<Member> teammates) {
		Member self = DungeonParty.self();
		List<DungeonClass> needed = self == null ? null : ODIN.get(self.clazz);
		if (needed == null) {
			return teammates;
		}
		Member[] quadrants = new Member[4];
		List<Member> secondRound = new ArrayList<>();
		for (Member player : teammates) {
			int preferred = needed.indexOf(player.clazz);
			if (preferred != -1 && quadrants[preferred] == null) {
				quadrants[preferred] = player;
			} else {
				secondRound.add(player);
			}
		}
		List<Member> out = new ArrayList<>();
		for (Member member : quadrants) {
			if (member != null) {
				out.add(member);
			} else if (!secondRound.isEmpty()) {
				out.add(secondRound.remove(0));
			}
		}
		out.addAll(secondRound);
		return out;
	}

	/** Mouse click on the leap menu. Returns true when the click is consumed. */
	public static boolean mouseClicked(int button) {
		if (button != InputConstants.MOUSE_BUTTON_LEFT && StrayConfig.get().leapLeftClickOnly) {
			return true;
		}
		Integer i = LeapMenuView.hoveredIndex();
		if (i == null) {
			return false;
		}
		triggerLeap(i);
		return true;
	}

	/** Key press on the leap menu. Returns true when the key is consumed. */
	public static boolean keyPressed(int key) {
		Minecraft client = Minecraft.getInstance();
		if (clicked) {
			clicked = false;
			if (client.player != null) {
				client.player.closeContainer();
			}
		}
		int index = key - InputConstants.KEY_1;
		if (!StrayConfig.get().leapKeybinds || index < 0 || index >= PLAYERS.length) {
			return false;
		}
		triggerLeap(index);
		return true;
	}

	private static void triggerLeap(int index) {
		Entry entry = PLAYERS[index];
		Minecraft client = Minecraft.getInstance();
		if (entry == null || client.player == null || client.gameMode == null) {
			return;
		}
		if (entry.player().dead) {
			client.player.sendSystemMessage(Chat.line("Leap menu", "§c" + entry.player().name + " is dead!"));
			return;
		}
		PacketDebug.note("§b[leap] §7panel " + (index + 1) + " → slot " + entry.slotIndex());
		client.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.25f, 1f);
		if (entry.slotIndex() < 0) {
			// A placeholder: the leap goes through once the server's menu and heads arrive.
			if (!Edition.LEGIT) {
				InstantLeap.queue(entry);
			}
			return;
		}
		if (!Edition.LEGIT) {
			InstantLeap.onLeap();
		}
		int containerId = client.player.containerMenu.containerId;
		client.gameMode.handleContainerInput(containerId, entry.slotIndex(), 0, ContainerInput.PICKUP, client.player);
		if (!Edition.LEGIT) {
			client.player.closeContainer();
		} else {
			clicked = true;
		}
	}

	/** "You have teleported to X!" announces the leap in party chat when that is on. */
	public static void onChat(String plain) {
		if (plain == null || !plain.endsWith("!") || !plain.startsWith("You have teleported to ")) {
			return;
		}
		String name = plain.substring("You have teleported to ".length(), plain.length() - 1);
		if (!Edition.LEGIT) {
			InstantLeap.onLeap();
		}
		StrayConfig config = StrayConfig.get();
		// Like the original, only with someone to tell: in a party of more than one.
		if (config.leapAnnounce && config.leapMenuEnabled && !DungeonParty.others().isEmpty()) {
			String message = (config.leapMessage == null ? "" : config.leapMessage).replace("{name}", name);
			Minecraft client = Minecraft.getInstance();
			if (!message.isBlank() && client.player != null) {
				client.player.connection.sendCommand("pc " + message);
			}
		}
	}

	/** Any container close resets the pending close, like the original. */
	public static void onContainerClosed() {
		clicked = false;
	}
}

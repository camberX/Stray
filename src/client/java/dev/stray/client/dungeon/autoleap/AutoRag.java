package dev.stray.client.dungeon.autoleap;

import dev.stray.client.combat.OdinClicks;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.DevMode;
import dev.stray.client.item.AutoHotbar;
import dev.stray.client.item.AutoLoadout;
import dev.stray.client.item.AutoPet;
import dev.stray.client.item.ItemAppearance;
import dev.stray.client.item.ItemIds;
import dev.stray.client.item.LoadoutsMenus;
import dev.stray.client.item.WardrobeMenus;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.net.ServerTicks;
import dev.stray.client.net.SlotGuard;
import dev.stray.client.ui.LoadoutSwap;
import dev.stray.client.ui.LoadoutsScreen;
import dev.stray.client.ui.WardrobeScreen;
import dev.stray.client.util.Chat;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Auto Rag (M7 P5): once the relic you carried is placed, pick your Ragnarock in the hotbar
 * and right click it with the normal use key, as soon as your crosshair isn't on an entity or
 * a block you can use (else that would take the click). Until the action bar says CASTING (or
 * CANCELLED), your own hotbar keys and scrolling are ignored so you can't cancel the cast by
 * swapping. Mouse look is never touched.
 *
 * Pets: after the right click, Golden Dragon from /pets, then the wardrobe set; after
 * CASTING, Ender Dragon. Loadout mode: no wardrobe, and after CASTING the loadout instead of
 * Ender Dragon (it has its own pet).
 *
 * Placed is quoi's relic check the other way round: a relic was in the last hotbar slot and
 * now isn't.
 */
public final class AutoRag {
	private static final String RAGNAROCK = "RAGNAROCK_AXE";
	/** Menu job for wardrobe set N: "wardrobe:N". Anything else is a pet name. */
	private static final String WARDROBE = "wardrobe:";
	/** Menu job for loadout N: "loadout:N". */
	private static final String LOADOUT = "loadout:";
	/** The same for Auto Loadout, with its own delay and queueing: "loadout:chat:N". */
	private static final String CHAT_LOADOUT = LOADOUT + "chat:";
	/** Menu job for Auto Pet's exact pet: "pet:key". */
	private static final String PET = "pet:";
	/** Settings dropdowns. */
	public static final String[] MODES = {"Wardrobe", "Loadout"};
	public static final String[] WARDROBE_SETS = numbered("Set ", 18);
	public static final String[] LOADOUTS = numbered("Loadout ", 12);
	private static final int LOADOUTS_PER_PAGE = 12;

	private static String[] numbered(String prefix, int count) {
		String[] names = new String[count + 1];
		names[0] = "Off";
		for (int i = 1; i < names.length; i++) {
			names[i] = prefix + i;
		}
		return names;
	}

	/** Auto Crit: equip wardrobe set {@code set} through the same menu job as Auto Rag. */
	public static void queueWardrobe(String owner, int set) {
		Pets.owner = owner;
		Pets.queue(WARDROBE + set);
	}

	/** Auto Crit: equip loadout {@code number} through the same menu job as Auto Rag. */
	public static void queueLoadout(String owner, int number) {
		Pets.owner = owner;
		Pets.queue(LOADOUT + number);
	}

	/** Auto Pet: swap to one exact pet ({@link dev.stray.client.item.AutoPet#keyOf}). */
	public static void queuePet(String key) {
		Pets.queue(PET + key);
	}

	/** Auto Loadout: swap to loadout {@code number}. */
	public static void queueChatLoadout(int number) {
		Pets.queue(CHAT_LOADOUT + number);
	}

	/** A menu for a pet, wardrobe or loadout swap was asked for or is open. */
	public static boolean menuJob() {
		return Pets.pstep != Pets.PStep.IDLE && Pets.pstep != Pets.PStep.OPEN;
	}

	/** Auto Pet's or Auto Loadout's menu was asked for or is open. */
	static boolean chatMenu() {
		return menuJob() && Pets.chatJob();
	}

	/** Another feature that uses the menu job is on. */
	private static boolean othersOn() {
		StrayConfig config = StrayConfig.get();
		return config.autoCrit || config.autoPet || config.autoLoadout || config.kuudraAutoRend;
	}

	private static boolean loadoutMode() {
		StrayConfig config = StrayConfig.get();
		return config.autoRagMode == 1 && config.autoRagLoadout > 0;
	}
	/** No "CASTING IN" after the click (cooldown, no mana, click didn't land): stop blocking. */
	private static final int START_TIMEOUT = 20;
	/** The same in client ticks, in case server ticks aren't counted (so it always ends). */
	private static final int START_CAP = 100;
	/** Never block longer than this after the click, whatever the action bar says. */
	private static final int MAX_BLOCK = 100;
	private static final int BLOCK_CAP = 200;
	/**
	 * After the block ends without CASTING or CANCELLED (lag): keep listening this long after
	 * the click, so a late countdown blocks again and a late CASTING still swaps back.
	 */
	private static final int LISTEN = 200;
	private static final int LISTEN_CAP = 400;

	private enum Step { IDLE, SWAP, CLICK, BLOCK }

	private static Step step = Step.IDLE;
	private static boolean hadRelic;
	private static boolean started;
	private static int ticks;
	/** Server tick count at the click. */
	private static long clickMark;
	private static boolean listening;
	private static ClientLevel lastLevel;

	private AutoRag() {
	}

	/** /stray debug dev rag: act as if you just placed your relic (anywhere, any floor). */
	public static void simulate() {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		if (!config.autoRag) {
			config.autoRag = true;
			config.save();
		}
		reset();
		// Commands run outside tick start: the swap and click wait for the next tick start.
		relicPlaced(false);
	}

	/** Hotbar keys and scrolling are ignored right now. */
	public static boolean blocking() {
		return step != Step.IDLE;
	}

	/** handleKeybinds HEAD (tick start, before vanilla reads the hotbar keys and use key). */
	public static void beforeKeybinds(Minecraft client) {
		LocalPlayer player = client.player;
		if (client.level != lastLevel) {
			lastLevel = client.level;
			reset();
		}
		if (player == null || !StrayConfig.get().autoRag) {
			stop();
			if (player == null || !othersOn()) {
				Pets.clear();
			}
			return;
		}
		if (listening && step != Step.BLOCK) {
			ticks++;
			if (ServerTicks.seen() - clickMark > LISTEN || ticks > LISTEN_CAP) {
				listening = false;
			}
		}
		switch (step) {
			case IDLE -> watchRelic(player);
			case SWAP -> swap(client, player);
			case CLICK -> click(client, player);
			case BLOCK -> {
				drainHotbarKeys(client);
				ticks++;
				long server = ServerTicks.seen() - clickMark;
				if (!started && (server > START_TIMEOUT || ticks > START_CAP) || server > MAX_BLOCK || ticks > BLOCK_CAP) {
					step = Step.IDLE;
					listening = true;
				}
			}
		}
	}

	private static void watchRelic(LocalPlayer player) {
		if (!DevMode.on() && !(F7Phase.inF7Boss() && SkyblockLocation.dungeonMaster)) {
			hadRelic = false;
			return;
		}
		boolean relic = AutoLeap.hasRelic(player);
		if (hadRelic && !relic && player.isAlive()) {
			relicPlaced(true);
		}
		hadRelic = relic;
	}

	/** Swap and click from the next step on (this tick when called from tick start). */
	private static void relicPlaced(boolean now) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null || ragSlot(player) < 0) {
			LeapRunner.tell("§cAuto Rag: no Ragnarock in your hotbar.");
			return;
		}
		step = Step.SWAP;
		if (now) {
			swap(Minecraft.getInstance(), player);
		}
	}

	private static void swap(Minecraft client, LocalPlayer player) {
		int slot = ragSlot(player);
		if (slot < 0) {
			LeapRunner.tell("§cAuto Rag: no Ragnarock in your hotbar.");
			step = Step.IDLE;
			return;
		}
		// Your own number keys this tick would be a second slot change: dropped.
		drainHotbarKeys(client);
		if (player.getInventory().getSelectedSlot() != slot) {
			// A menu is open, or another feature (the leap swapping back) is mid swap: wait.
			if (client.gui.screen() != null || LeapRunner.busy() || !SlotGuard.canSwap()) {
				return;
			}
			LeapRunner.select(player, slot);
		}
		step = Step.CLICK;
		click(client, player);
	}

	private static void click(Minecraft client, LocalPlayer player) {
		drainHotbarKeys(client);
		int slot = ragSlot(player);
		if (slot < 0 || player.getInventory().getSelectedSlot() != slot) {
			step = Step.SWAP;
			return;
		}
		// Queued: wait until menus are closed and the crosshair is free.
		if (client.gui.screen() != null || LeapRunner.busy() || !crosshairFree(client)) {
			return;
		}
		// The normal use key, handled by vanilla right after this in the same tick, after the
		// new slot goes out: like pressing the number key and right clicking in one tick.
		OdinClicks.rightClick();
		block();
		started = false;
		Pets.owner = "Auto Rag";
		Pets.queue("Golden Dragon");
		// The armor swap right after, still during the cast's countdown (wardrobe mode).
		int set = StrayConfig.get().autoRagWardrobe;
		if (StrayConfig.get().autoRagMode == 0 && set > 0) {
			Pets.queue(WARDROBE + set);
		}
	}

	private static void block() {
		step = Step.BLOCK;
		listening = false;
		ticks = 0;
		clickMark = ServerTicks.seen();
	}

	/** Not on an entity, and not on a block that does something when used (it'd take the click). */
	private static boolean crosshairFree(Minecraft client) {
		HitResult hit = client.hitResult;
		if (hit == null || hit.getType() == HitResult.Type.MISS) {
			return true;
		}
		if (hit.getType() == HitResult.Type.ENTITY || client.level == null) {
			return false;
		}
		return !usable(client.level.getBlockState(((BlockHitResult) hit).getBlockPos()).getBlock());
	}

	private static final Map<Class<?>, Boolean> USABLE = new ConcurrentHashMap<>();

	/** The block's class (or a parent below BlockBehaviour) has its own use code or a menu. */
	private static boolean usable(Block block) {
		return USABLE.computeIfAbsent(block.getClass(), type -> {
			for (Class<?> c = type; c != null && c != BlockBehaviour.class && c != Block.class; c = c.getSuperclass()) {
				for (Method method : c.getDeclaredMethods()) {
					String name = method.getName();
					if (name.equals("useWithoutItem") || name.equals("useItemOn") || name.equals("getMenuProvider")) {
						return true;
					}
				}
			}
			return false;
		});
	}

	/** Action bar text (packet or overlay chat). */
	public static void onActionBar(Component message) {
		if (step != Step.BLOCK && !listening || message == null) {
			return;
		}
		String text = OdinClicks.noControlCodes(message.getString()).toUpperCase(Locale.ROOT);
		if (text.contains("CANCELLED")) {
			step = Step.IDLE;
			listening = false;
		} else if (text.contains("CASTING IN")) {
			if (step != Step.BLOCK) {
				// The countdown came late: block your hotbar again, timed from now.
				block();
			}
			started = true;
		} else if (text.contains("CASTING")) {
			step = Step.IDLE;
			listening = false;
			// Loadout mode: the loadout brings its own pet (and armor) back.
			if (loadoutMode()) {
				Pets.owner = "Auto Rag";
				Pets.queue(LOADOUT + StrayConfig.get().autoRagLoadout);
			} else {
				Pets.queue("Ender Dragon");
			}
		}
	}

	/** Tick start, also with a screen open (after Gui.tick): the pet swaps. */
	public static void screenStep(Minecraft client) {
		if (client.player == null || !StrayConfig.get().autoRag && !othersOn()) {
			Pets.clear();
			return;
		}
		Pets.tick(client, client.player);
	}

	private static int ragSlot(LocalPlayer player) {
		return LeapRunner.hotbarSlot(player, stack -> RAGNAROCK.equals(ItemIds.skyblockId(stack)));
	}

	/** Drops your own presses of the hotbar keys. */
	public static void drainHotbarKeys(Minecraft client) {
		for (KeyMapping key : client.options.keyHotbarSlots) {
			while (key.consumeClick()) {
				// ignored
			}
		}
	}

	private static void reset() {
		stop();
		Pets.clear();
	}

	private static void stop() {
		step = Step.IDLE;
		hadRelic = false;
		started = false;
		listening = false;
		ticks = 0;
	}

	/**
	 * Pet swaps through /pets: open it, find the pet (next pages too), click it, close the menu
	 * if Hypixel didn't. Wardrobe sets the same way through /wardrobe. One at a time, in order;
	 * waits while you have another menu open.
	 */
	private static final class Pets {
		/**
		 * Waits count server ticks (they stretch with lag and stop while the server freezes),
		 * each with a cap in client ticks so it always ends.
		 */
		private static final int OPEN_TIMEOUT = 60;
		private static final int OPEN_CAP = 400;
		/** After a page turn: wait for the new page; past this, look anyway. */
		private static final int PAGE_WAIT = 40;
		private static final int PAGE_CAP = 100;
		/** After the click: close the menu if Hypixel didn't (the click is already sent). */
		private static final int CLOSE_WAIT = 2;
		/**
		 * Hypixel fills some items in a moment after the menu shows: keep looking this long
		 * before calling a loadout, set or page arrow missing.
		 */
		private static final int MISSING_WAIT = 20;
		private static final int MISSING_CAP = 100;
		private static final int MAX_PAGES = 6;
		/**
		 * Auto Loadout: after the click, how long to wait for the menu Hypixel sends again.
		 * Dropping it sends a close, which would also close a menu opened in the meantime.
		 */
		private static final int SETTLE_WAIT = 10;
		private static final int SETTLE_CAP = 30;
		/** Chat jobs: give up when another menu stays open this long (client ticks). */
		private static final int PET_WAIT = 200;

		private enum PStep { IDLE, OPEN, WAIT, SCAN, CLOSE, SETTLE }

		private static final ArrayDeque<String> QUEUE = new ArrayDeque<>();
		/** The feature named in this job's chat messages. */
		static String owner = "Auto Rag";
		private static PStep pstep = PStep.IDLE;
		private static String target;
		private static int waited;
		private static int pages;
		/** A page turn was clicked: wait for the new page before looking. */
		private static boolean turned;
		/** Server tick count when {@link #waited} was reset. */
		private static long mark;
		/** The page before the turn: container, title, items, page label. */
		private static int turnId;
		private static String turnTitle;
		private static int turnPrint;
		private static String turnPage;
		/** {@link dev.stray.client.ui.LoadoutsScreen#dropped} at the click. */
		private static int droppedBefore;
		/** A chat job's delay: no click on this page before then. */
		private static long clickAt;

		private static void restart() {
			waited = 0;
			mark = ServerTicks.seen();
		}

		/** This many server ticks since {@link #restart}, or the client tick cap. */
		private static boolean over(int server, int cap) {
			return ServerTicks.seen() - mark >= server || waited >= cap;
		}

		/** Remember the page, right as its turn is clicked. */
		private static void turning(Minecraft client, LocalPlayer player, String page) {
			turned = true;
			turnId = player.containerMenu.containerId;
			turnTitle = title(client);
			turnPrint = print(player.containerMenu);
			turnPage = page;
			pages++;
			restart();
		}

		/**
		 * The page turn arrived (wardrobe and loadouts: the page label changed; pets: the menu,
		 * title or items changed), or it's been long enough to look anyway.
		 */
		private static boolean turnDone(Minecraft client, LocalPlayer player, String pageNow) {
			if (!turned) {
				return true;
			}
			boolean arrived;
			if (turnPage != null) {
				arrived = !turnPage.equals(pageNow);
			} else {
				arrived = player.containerMenu.containerId != turnId || !title(client).equals(turnTitle) || print(player.containerMenu) != turnPrint;
			}
			if (arrived || over(PAGE_WAIT, PAGE_CAP)) {
				turned = false;
				clickAt = clickTime();
				restart();
				return true;
			}
			return false;
		}

		private static String title(Minecraft client) {
			return client.gui.screen() == null ? "" : client.gui.screen().getTitle().getString();
		}

		private static int print(AbstractContainerMenu menu) {
			int hash = 1;
			for (int i = 0; i < menu.slots.size() - 36; i++) {
				ItemStack stack = menu.slots.get(i).getItem();
				hash = hash * 31 + (stack.isEmpty() ? 0 : name(stack).hashCode());
			}
			return hash;
		}

		static void queue(String pet) {
			// Already being done (a second Death Bow shot right after the first): once is enough.
			if (pstep == PStep.IDLE || !pet.equals(target)) {
				QUEUE.remove(pet);
				QUEUE.add(pet);
			}
		}

		static void clear() {
			QUEUE.clear();
			pstep = PStep.IDLE;
			target = null;
		}

		static void tick(Minecraft client, LocalPlayer player) {
			if (pstep != PStep.IDLE) {
				waited++;
			}
			switch (pstep) {
				case IDLE -> {
					if (!QUEUE.isEmpty()) {
						target = QUEUE.poll();
						if (chatJob()) {
							owner = exactPet() ? "Auto Pet" : "Auto Loadout";
						}
						pstep = PStep.OPEN;
						restart();
						open(client, player);
					}
				}
				case OPEN -> open(client, player);
				case WAIT -> {
					if (filledIn(client, player)) {
						// Loaded: click in this same tick.
						pstep = PStep.SCAN;
						restart();
						pages = 0;
						turned = false;
						clickAt = clickTime();
						scan(client, player);
					} else if (over(OPEN_TIMEOUT, OPEN_CAP)) {
						message("the " + (wardrobe() ? "wardrobe" : loadout() ? "loadouts menu" : "pets menu") + " didn't open.");
						pstep = PStep.IDLE;
					}
				}
				case SCAN -> {
					// Closed (by you or the server): done. Open but not filled in yet (a page
					// turn under lag): wait.
					if (client.gui.screen() == null) {
						pstep = PStep.IDLE;
						return;
					}
					if (!filledIn(client, player)) {
						if (over(OPEN_TIMEOUT, OPEN_CAP)) {
							pstep = PStep.IDLE;
						}
					} else if (turnDone(client, player, wardrobe() ? wardrobe(client, player).page() : loadout() ? loadouts(client, player).page() : null)) {
						scan(client, player);
					}
				}
				case CLOSE -> {
					// Hypixel closes the menu after summoning; if it's still open, close it.
					boolean open = jobMenuOpen(client, player);
					if (open && waited >= CLOSE_WAIT) {
						player.closeContainer();
					}
					if (!open || waited >= CLOSE_WAIT) {
						pstep = PStep.IDLE;
					}
				}
				case SETTLE -> {
					if (LoadoutsScreen.dropped() != droppedBefore || over(SETTLE_WAIT, SETTLE_CAP)) {
						pstep = PStep.IDLE;
					}
				}
			}
		}

		private static void open(Minecraft client, LocalPlayer player) {
			// Your own menu is open, or a leap is running: wait.
			// Chat jobs also let a queued leap and Auto Hotbar's swaps go first.
			if (client.gui.screen() != null || LeapRunner.busy()
				|| chatJob() && (LeapRunner.wanted() || LoadoutSwap.busy() || AutoHotbar.midSwap())) {
				if (chatJob() && waited > PET_WAIT) {
					message("skipped, something else was in the way for too long.");
					pstep = PStep.IDLE;
				}
				return;
			}
			// This open is wanted: lift the reopen block a previous swap left behind.
			if (wardrobe()) {
				WardrobeScreen.allowReopen();
			} else if (loadout()) {
				LoadoutsScreen.allowReopen();
			}
			player.connection.sendCommand(wardrobe() ? "wardrobe" : loadout() ? "loadouts" : "pets");
			pstep = PStep.WAIT;
			restart();
		}

		/** Looks for the job's pet, set or loadout on this page and clicks it, once the delay is over. */
		private static void scan(Minecraft client, LocalPlayer player) {
			if (System.currentTimeMillis() < clickAt) {
				return;
			}
			if (wardrobe()) {
				scanWardrobe(client, player);
			} else if (loadout()) {
				scanLoadouts(client, player);
			} else {
				scanPets(client, player, player.containerMenu);
			}
		}

		private static void message(String text) {
			LeapRunner.tell("§c" + owner + ": " + text);
		}

		/** The job is over: close its menu. */
		private static void close(LocalPlayer player) {
			player.closeContainer();
			pstep = PStep.IDLE;
		}

		/** What the job looks for isn't here: say so and close, once Hypixel had time to fill it in. */
		private static void missing(LocalPlayer player, String what) {
			if (over(MISSING_WAIT, MISSING_CAP)) {
				message(what);
				close(player);
			}
		}

		/**
		 * Turns to page {@code want} when another one is open; {@code next} and {@code prev} are the
		 * slots of the arrows, -1 for none. False when the wanted page is the open one.
		 */
		private static boolean turnPage(Minecraft client, LocalPlayer player, String label, int want, int next, int prev, String missing) {
			int page = 1;
			String[] parts = label.split("/");
			if (parts.length == 2) {
				try {
					page = Integer.parseInt(parts[0].trim());
				} catch (NumberFormatException ignored) {
					// page 1
				}
			}
			if (page == want) {
				return false;
			}
			int turn = page < want ? next : prev;
			if (turn < 0) {
				missing(player, missing);
			} else if (pages >= MAX_PAGES) {
				message(missing);
				close(player);
			} else {
				OdinClicks.guiClick(player.containerMenu.containerId, turn, 0, ContainerInput.PICKUP);
				turning(client, player, label);
			}
			return true;
		}

		private static void scanPets(Minecraft client, LocalPlayer player, AbstractContainerMenu menu) {
			List<Slot> slots = menu.slots;
			int size = slots.size() - 36;
			int next = -1;
			String key = exactPet() ? target.substring(PET.length()) : null;
			for (int i = 0; i < size; i++) {
				ItemStack stack = slots.get(i).getItem();
				if (stack.isEmpty()) {
					continue;
				}
				String name = name(stack);
				if (key != null ? key.equals(AutoPet.keyOf(stack)) : name.contains(target)) {
					if (active(stack)) {
						// Already your active pet: clicking would despawn it.
						close(player);
						return;
					}
					OdinClicks.guiClick(menu.containerId, i, 0, ContainerInput.PICKUP);
					pstep = PStep.CLOSE;
					restart();
					return;
				}
				if (name.equals("Next Page")) {
					next = i;
				}
			}
			if (next >= 0 && pages < MAX_PAGES) {
				OdinClicks.guiClick(menu.containerId, next, 0, ContainerInput.PICKUP);
				turning(client, player, null);
			} else if (next >= 0 || over(MISSING_WAIT, MISSING_CAP)) {
				message((key != null ? "couldn't find " + AutoPet.label(key) : "no " + target) + " in your pets menu.");
				close(player);
			}
		}

		private static boolean wardrobe() {
			return target != null && target.startsWith(WARDROBE);
		}

		/** The open menu read as the wardrobe; only with a screen open. */
		private static WardrobeMenus.Snapshot wardrobe(Minecraft client, LocalPlayer player) {
			return WardrobeMenus.read(player.containerMenu, client.gui.screen().getTitle());
		}

		/** The open menu read as the loadouts; only with a screen open. */
		private static LoadoutsMenus.Snapshot loadouts(Minecraft client, LocalPlayer player) {
			return LoadoutsMenus.read(player.containerMenu, client.gui.screen().getTitle());
		}

		private static boolean exactPet() {
			return target != null && target.startsWith(PET);
		}

		/** Started by a chat message: Auto Pet or Auto Loadout. */
		private static boolean chatJob() {
			return exactPet() || target != null && target.startsWith(CHAT_LOADOUT);
		}

		private static long clickTime() {
			return !chatJob() ? 0L : System.currentTimeMillis()
				+ (exactPet() ? AutoPet.delay() : AutoLoadout.delay());
		}

		private static boolean loadout() {
			return target != null && target.startsWith(LOADOUT);
		}

		private static void scanLoadouts(Minecraft client, LocalPlayer player) {
			int number = Integer.parseInt(target.substring(target.lastIndexOf(':') + 1));
			String missing = "loadout " + number + " isn't there.";
			LoadoutsMenus.Snapshot snap = loadouts(client, player);
			if (turnPage(client, player, snap.page(), (number - 1) / LOADOUTS_PER_PAGE + 1,
				snap.next() == null ? -1 : snap.next().slot(), snap.prev() == null ? -1 : snap.prev().slot(), missing)) {
				return;
			}
			int index = (number - 1) % LOADOUTS_PER_PAGE;
			if (index >= snap.loadouts().size() || snap.loadouts().get(index).stack().isEmpty()) {
				missing(player, missing);
				return;
			}
			LoadoutsMenus.Piece piece = snap.loadouts().get(index);
			if (piece.selected()) {
				// Already your loadout.
				close(player);
				return;
			}
			OdinClicks.guiClick(player.containerMenu.containerId, piece.slot(), 0, ContainerInput.PICKUP);
			// Like the loadouts menu does: close right after the click, and drop the menu
			// Hypixel sends again a moment later, so it doesn't pop open a second time.
			player.closeContainer();
			LoadoutsScreen.blockReopen();
			pstep = chatJob() ? PStep.SETTLE : PStep.IDLE;
			droppedBefore = LoadoutsScreen.dropped();
			restart();
		}

		/**
		 * The menu this job works in is the server's open container (Stray's own Wardrobe screen may
		 * be shown over it, with the same title); the wardrobe and the loadouts with their items in.
		 */
		private static boolean jobMenuOpen(Minecraft client, LocalPlayer player) {
			if (client.gui.screen() == null || player.containerMenu == player.inventoryMenu) {
				return false;
			}
			if (wardrobe()) {
				// Hypixel sends all items at once: any item means the menu is filled in.
				return wardrobe(client, player).hasSets() && hasItems(player.containerMenu);
			}
			if (loadout()) {
				LoadoutsMenus.Snapshot snap = loadouts(client, player);
				return snap.hasLoadouts() && snap.hasItems();
			}
			// "Pets", "Pets (1/2)", "(1/2) Pets"
			return PETS_TITLE.matcher(OdinClicks.noControlCodes(title(client))).find();
		}

		private static boolean filledIn(Minecraft client, LocalPlayer player) {
			return jobMenuOpen(client, player) && (wardrobe() || loadout() || hasItems(player.containerMenu));
		}

		private static void scanWardrobe(Minecraft client, LocalPlayer player) {
			int set = Integer.parseInt(target.substring(WARDROBE.length()));
			String missing = "wardrobe set " + set + " isn't there.";
			WardrobeMenus.Snapshot snap = wardrobe(client, player);
			if (turnPage(client, player, snap.page(), (set - 1) / 9 + 1,
				snap.next() == null ? -1 : snap.next().slot(), snap.prev() == null ? -1 : snap.prev().slot(), missing)) {
				return;
			}
			for (WardrobeMenus.ArmorSet armor : snap.sets()) {
				if (armor.index() != (set - 1) % 9) {
					continue;
				}
				if (armor.locked()) {
					message("wardrobe set " + set + " is locked.");
				} else if (!armor.selected()) {
					// Not already worn (clicking a worn set takes it off).
					OdinClicks.guiClick(player.containerMenu.containerId, armor.slot(), 0, ContainerInput.PICKUP);
					// Close right away and drop Hypixel's late resend, like the wardrobe menu does.
					player.closeContainer();
					WardrobeScreen.blockReopen();
					pstep = PStep.IDLE;
					return;
				}
				close(player);
				return;
			}
			missing(player, missing);
		}

		private static final Pattern PETS_TITLE = Pattern.compile("\\bPets\\b");

		private static boolean hasItems(AbstractContainerMenu menu) {
			List<Slot> slots = menu.slots;
			for (int i = 0; i < slots.size() - 36; i++) {
				if (!slots.get(i).getItem().isEmpty()) {
					return true;
				}
			}
			return false;
		}

		private static String name(ItemStack stack) {
			boolean prior = ItemAppearance.suppress();
			try {
				return OdinClicks.noControlCodes(stack.getHoverName().getString());
			} finally {
				ItemAppearance.resume(prior);
			}
		}

		/** A pet that is out: its lore says a click despawns it. */
		private static boolean active(ItemStack stack) {
			boolean prior = ItemAppearance.suppress();
			try {
				ItemLore lore = stack.get(DataComponents.LORE);
				return lore != null && lore.lines().stream()
					.anyMatch(line -> OdinClicks.noControlCodes(line.getString()).toLowerCase(Locale.ROOT).contains("click to despawn"));
			} finally {
				ItemAppearance.resume(prior);
			}
		}
	}
}

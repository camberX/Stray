package dev.stray.client.ui;

/** What changed in each version; the newest entry is the release text the build publishes. */
public final class ReleaseNotes {
	public record Entry(String version, String[] lines) {
	}

	public static final Entry[] ENTRIES = {
		new Entry("1.6.28", new String[]{
			"Customize item: a Tint that recolors any item, with a hex colour, a gradient or SkyBlock dyes. Heads are tinted while you wear them too.",
			"Corpse profit: shows what each Glacite Mineshaft corpse was worth after its key, in chat and as a running total on your HUD.",
			"Mining HUD: pick which parts the panel leaves out, like finished commissions, forge slots or Sky Mall.",
			"Menu: features are in the categories they belong to. Gemstone, Commission and Corpse ESP are in Mining, star mobs, withers and secrets in Dungeons, and arrow and hit effects in Combat. Your settings and pins stay as they were."
		}),
		new Entry("1.6.27", new String[]{
			"Profile viewer: a level calculator in Dungeons. Enter a Catacombs or class level and it shows how many runs are left, with a box for event XP boosts.",
			"Profile viewer: a player's loadouts are in Gear. Copper is under Mining, collection maximums are right, missing pet and item icons are back, and heads are no longer cut off.",
			"Positions: position alerts and position messages are one module now, with a menu to place the boxes. You can place them outside a run too.",
			"Lowest BIN: press H over an item to see its past sales. The key can be changed.",
			"Themed chat: the typing bar grows as you type. New settings for its width, how fast messages slide in, and a tint.",
			"World editor: a new look, and a Configs section that also imports cb block configs. Placed blocks cost almost no FPS, and the space roof follows your edits.",
			"Dungeons: going from one floor straight into another no longer loads the last floor's setup, like M7 edits in M5.",
			"P3 start timer: a new look, with your own label, time format, colours and a tick in the last second.",
			"Terminal GUI: Numbers has ten slots, and there are sliders for the slot gap and padding (full edition).",
			"CS2 knives: every sword has its own knife, also when you own two of the same sword.",
			"Loading and connecting screens match the main menu layout you picked. The Molten layout moves, and Look has a main menu animation choice.",
			"Customize item: dye any armor, not just leather, and pick from 455 more skin variants.",
			"Forge: real forge times instead of estimates, when an item is done on your clock, and the part still in your drill is counted.",
			"Experiment solver: matches the menus, and hovering a card it remembers shows what the item is (full edition).",
			"Chess: fixed legal moves that could not be made, and there is a button back to the casino.",
			"Held item shader: enchanted blocks and heads no longer break in your hand.",
			"Typing pv in chat without a slash no longer opens the profile viewer."
		}),
		new Entry("1.6.26", new String[]{
			"Chess: play other Stray users for fun or for chips, or bots in several strengths. Ratings, clocks, premoves and a review after the game. Open it with /stray chess or from the casino.",
			"Main menu: two new layouts, Molten and Cards, and two new backgrounds, Molten haze and Panorama. Pick them in Look.",
			"The esc menu, options, worlds, servers and resource packs now match the main menu layout you picked, and follow the glass slider.",
			"Music: Share in party chat sends each new song to your party. Off until you turn it on.",
			"Lowest BIN: when nothing on the auction house matches your item, the price is worked out from past sales of matching items.",
			"Casino and cosmetics: fixed logins that failed with \"Could not verify your account\".",
			"IRC: messages no longer show up several times.",
			"HUD editor: picture in picture no longer shows while it is off."
		}),
		new Entry("1.6.25", new String[]{
			"Scoreboard (HUD): the Box style has a Hide list. Pick what it leaves out: the title, the website link, empty lines, dates, location, purse, bits, objective, slayer quest and the dungeon lines."
		}),
		new Entry("1.6.24", new String[]{
			"Cat ears: a new cosmetic in three styles, Cat, Fluffy and Floppy. They match your hair or take your own colours, and they flick, bob and fold back. If you have them, set them up under Cosmetics.",
			"Capes can be animated GIFs now. Other people with Stray see them move too.",
			"Loadouts (full edition): keys and swap slots for loadouts 10 to 12, on 0, - and = by default. /stray loadout goes up to 12.",
			"Etherwarp aim (full edition): optional route tools, with break markers, pauses at secrets, split times and a room checklist. All off until you turn them on.",
			"Storage overlay: enchanted items no longer flicker."
		}),
		new Entry("1.6.23", new String[]{
			"Click GUI: the background no longer flickers when Gnetum is installed (OneClient has it, for example).",
			"ESP has a category of its own, with one short settings page per ESP. Players, mobs and star mobs can be filled with a blurry haze and an outline in its own colour and width (haze: full edition).",
			"Wither ESP: shows Maxor, Storm, Goldor and Necron in the floor 7 boss fight.",
			"Gemstone ESP and Commission ESP: a new haze look with a thin outline. Gemstones always show in their own colour, and Gemstone ESP can show only the ones your commission needs.",
			"HotM optimizer (Mining): pick what you want to do, and the Heart of the Mountain menu shows which level to go for on each perk with the powder you have.",
			"Pristine procs and Proc tracker (Mining): coins and gems burst out of the block on a proc, and a HUD counts procs and what they were worth. From Kamie's GlassAddons.",
			"Forge recipes (Mining): shows how many of each ingredient you have.",
			"Auction and bazaar search (Menus): a search window with suggestions and prices in place of the sign, with stars and max level pets. Also /stray ah and /stray bz.",
			"Pets menu (full edition): your pets as cards. Loadouts and Wardrobe (full edition) are now a compact bar at the bottom of the screen.",
			"Dungeon speed (Menus): your speed at the start of a dungeon and with blessings, beside the Thaumaturgy and Stats Tuning menus.",
			"Collection tracker: /stray collection <name> [goal] shows a collection live on your HUD.",
			"Block archer ultimate (Dungeons): the drop key can't waste your ultimate before Storm's first lightning.",
			"Auto Pet, Auto Loadout and Auto Hotbar triggers (full edition) can be limited to the classes you pick.",
			"Tooltips: a Stray style with the accent outline and the menu's glass blur. Custom tooltips now show on menu buttons too.",
			"Far less lag with themed inventories and the storage overlay, and no more thin lines around letters in the Minecraft HUD font."
		}),
		new Entry("1.6.22", new String[]{
			"Profile viewer: a new look on every tab. Home shows level, networth, Catacombs and skill average at a glance, skills and slayers have progress bars, and profiles are picked from a dropdown.",
			"Profile viewer, Mining: the Heart of the Mountain is drawn as a connected tree, with buttons for every saved tree. Powder counts no longer add spent powder twice.",
			"Powder Mining: an optional HUD with your powder per hour and how much is left until powder stops giving SkyBlock XP.",
			"Metal detector (Mining) is back: it marks the treasure in the Mines of Divan. Stand still for a moment; a second spot narrows it down.",
			"Party stats (Dungeons): a new card and chat message for whoever joins from the party finder. Pick which stats and pets show, and how long the card stays.",
			"Trajectories (full edition): an outline width, and a blurry haze inside the boxes with its own colour.",
			"Glass now blurs behind the submenus, leap cards and the wardrobe and loadout screens too.",
			"Nametags drawn by Stray keep the icons other mods add to names, such as NoammAddons badges.",
			"/stray debug opens a menu that explains what each tool does.",
			"Raw mats keeps its live count when you swap lobbies. The Top strip scoreboard shortens coins and bits and leaves out the SkyBlock date and time."
		}),
		new Entry("1.6.21", new String[]{
			"Player HUD (HUD): health, defense, mana, overflow, vitality, effective HP, speed, armor stacks and skill XP as single elements with your own colours. It can hide the vanilla hearts, absorption hearts, armor, food and air.",
			"Scoreboard: a new Top strip style, a slim bar at the top of the screen. In a dungeon it shows your team.",
			"Custom crosshair (HUD): draw your own, with size, opacity, outline and an invert option. Also /stray crosshair.",
			"HUD: a customizable HUD glow, Glass now blurs behind HUD elements too, and a HUD font setting (Stray or Minecraft). In the HUD editor the bottom bar hides while you drag, and hex codes can be copied.",
			"Wither door ESP and Secret waypoints (Dungeons): boxes with the world blurred inside them, with your own colours and a slow molten haze. Secret waypoints follow the shape of the chest or lever.",
			"Star mobs: a Haze that fills only the model. Through walls and Radius of the glow save again.",
			"Dungeon map: optional info under the map with secrets, crypts, bats, score, deaths and mimic.",
			"Auto I4 (Dungeons): shoots the F7 fourth device for you, swaps rod and mask, then leaps.",
			"Auto pet and Auto loadout: a chat message you pick swaps to a pet or loadout, with presets for the boss lines. They take turns with Auto leap and Auto hotbar.",
			"Leap menu: a Custom order (/stray leaporder). Terminal highlight: a Stand hitbox style.",
			"Slayer: a Level progress HUD with the bosses left to your next level, mayor bonus included. A Sven Packmaster V helper, and Cleanup hides other people's Voidgloom lasers and heads.",
			"Talisman guide (Menus): missing accessories and upgrades beside your accessory bag, with the lowest BIN and best value first. No API needed. Auction total shows the coins you'd claim if all your auctions sold.",
			"Storage overlay: matches the themed GUIs, can show the open page big in the middle, and has the storage menu's own slots to put backpacks in.",
			"Themed GUIs: item tooltips in nine frame styles, or one per rarity, and a border in your theme's colour.",
			"Visual words (Player): your own text in place of any text in the game. Also /stray words.",
			"Auto excavator (Mining): solves the Fossil Excavator, and Keep digging runs it until you are out of Suspicious Scrap.",
			"Mining: Gemstone and Commission ESP have in range, visible and behind walls colours, and Gemstone ESP is much faster. The Pickaxe ability timer follows server ticks.",
			"Raw mats: shows and remembers how many you've made, and counts gemstones right. Sums like 5*64 or 1.5m work in number inputs and commands, and /stray calc works one out.",
			"Kuudra: Kuudra GFS refills arrow poison when the ballista is built, plus Build and Supply triggerbots.",
			"Profile viewer: the player's real dyes, skins and NoammAddons cosmetics, and a Dungeon priority tab on Shards.",
			"Customize: colour armor like any other SkyBlock piece or a whole set. Shared dyes no longer flicker for other players. Head tags take hex colours (&#RRGGBB).",
			"Menu: slimmer top and bottom bars. Every Stray chat message has the same prefix in your accent colour."
		}),
		new Entry("1.6.20", new String[]{
			"Click GUI: a new List layout (Look, Layout) with a panel per category that you can drag and fold, and settings in their own window.",
			"Click GUI: Themes, Corners and Density, plus a Glass slider for see-through windows over a frosted world. Even top and bottom bars, a narrow category rail, sliders of one length, and you can drag the window (double click its top bar to centre it). Text is sharp at every GUI scale.",
			"Terminal GUI in the Stray look, with your Glass setting. Its bottom bar hides when the terminal name is off.",
			"Lowest BIN (Menus): the cheapest BIN on the auction house at the bottom of an item's lore, matched on enchants, stars, skins, gems, recombs and pet level. With no exact match it shows recent sales of the same item, or a value from the item's parts.",
			"Container value (Menus): what everything in a chest, storage page or bag is worth, in a list beside it that scrolls. Hover a row for its breakdown.",
			"Profile viewer: a Shards tab with the attributes left to max and what they cost on the Bazaar (left click one to search it with /bz), and a Kuudra tab with clears and best wave per tier, faction reputation, Dojo scores and recent minibosses.",
			"Profile viewer: sharper, bigger text, and it opens on the tab and scroll you left it at.",
			"Chest cosmetic: a First person option shows your own chest when you look down. Only you see it.",
			"Compact chat (Chat): Stack messages (repeats become one line with a counter), Stash pickups, NPC chat and Chest loot in one module. Chest loot can hide junk chests.",
			"Chat filter (Chat): hides chat messages that match your regexes.",
			"HOTM helper (Mining): record perk presets while you scroll the tree, then see which perks differ and a to-do list beside the menu. It never clicks.",
			"Corpse ESP for Glacite Mineshafts, a Worm alert in the Scatha timer, powders as their own HUD element, and forge timers that count down in real time. Gemstone and Commission ESP do less work per frame.",
			"Recent lobby: a chat message when you join a server you were just on. Storage overlay pages can be renamed. Shortcuts and command keys are always on and searchable. Every alert uses one title style.",
			"Smoother frames: fonts, custom items and run splits do less work. Fixed mouse buttons on 26.3 (storage overlay, terminals, Fast Leap) and a crash on launch from the mining HUD.",
			"Removed: Metal detector, Route miner, Greenhouse growth, Footstep ripples, the Break progress ticks HUD, the Foraging features, Sack recipe, Keep break progress and the garden HUDs except Composter and Crop fever. Edge jump left the menu (use /stray edge)."
		}),
		new Entry("1.6.19", new String[]{
			"Storage overlay (Menus): opening storage, an ender chest page or a backpack shows every page at once in one window. The open page works like the normal menu and clicking another page opens it.",
			"Themed boss bar (HUD): boss bars in Stray's style, in your accent colour or the boss's own.",
			"Gemstone ESP (Mining): each gemstone on its own with a range, real block shapes, fill/outline styles, opacity, and separate colours for visible and behind walls. Gems are cached per lobby, so it's light to run.",
			"Commission ESP also shows the gemstones your Crystal Hollows commissions ask for.",
			"Mining HUD: one compact panel with powders, forges (on every mining island), Star Cult, Sky Mall and colours per state. Drill fuel, Crystals (NEU style) and a new Pickaxe ability timer are their own HUD elements.",
			"Break progress (Mining): how far the block you're mining is broken, in its middle, plus a ticks HUD (3/9) from your mining speed.",
			"Position alerts (Dungeons): name an area and get a title or chat message when a teammate enters it, with the area drawn in the world. Set corners to your position, or use /posalert.",
			"Auto Leap: P3 sections can wait for a teammate to reach a position.",
			"Auto crit (Dungeons): in M7 P2, a Death Bow shot swaps to your wither blade and your Monster Hunter wardrobe or loadout.",
			"Waypoints: every waypoint uses the Waypoints module's style. /stray waypoints load with a built-in Crystal Hollows Ruby route.",
			"Menu search finds modules by their setting names too. Text fields have a caret you move with the arrow keys, Home and End.",
			"Wardrobe and loadout swaps no longer flash Hypixel's resent menu.",
			"macOS: Cmd works for the menu and editor shortcuts. The cosmetics preview sits inside its box at every menu size.",
			"Stray won't load next to adm or engineerclient."
		})
	};

	private ReleaseNotes() {
	}
}

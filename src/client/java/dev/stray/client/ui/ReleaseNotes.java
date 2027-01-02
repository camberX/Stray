package dev.stray.client.ui;

import net.minecraft.client.gui.Font;

import java.util.ArrayList;
import java.util.List;

public final class ReleaseNotes {
	public record Entry(String version, String[] lines) {
	}

	public static final int VISIBLE = 10;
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
		}),
		new Entry("1.6.18", new String[]{
			"Hotfix: far fewer requests to stray.gay. Players who had no cape, tag or cosmetics aren't looked up again for a day, lookups go out together in one request, and once stray.gay sends who's online only Stray users are looked up.",
			"Capes and cosmetics look the same as before. A player you saw with nothing who gets a cape shows it as soon as they change it, or press Refresh capes."
		}),
		new Entry("1.6.17", new String[]{
			"Diana (new Combat category): using a Diana spade in the Hub shows where the burrow is from the lava trail, as a box with a beam and a line to it.",
			"Diana warp: a Warp key that uses the hub warp closest to the burrow when that beats flying, a title when a warp is worth it, Auto warp, and a choice of which warps to use.",
			"Sphinx solver (Diana): the right answer is green and clickable, with optional Auto answer and an Answer delay setting. It picks the answer to the question that was asked, so it no longer answers wrong.",
			"Auto harp (Menus): plays Melody's Harp and Personal Harps for you, with a timing offset.",
			"Forge planner: /forgecraft add, remove, list and clear, with a panel of everything you still need and every forge step. 'Own recipe only' lists earlier forge items as one material.",
			"Mining HUDs: every mining HUD is one module now, with its own switch for each part, plus a new Crystals overlay for the Crystal Hollows.",
			"Mining HUD: commissions and HOTM XP per hour with playtime that pauses when you stop.",
			"Hide boss bar (HUD): only shows the boss bar in a dungeon boss fight.",
			"No cursor reset works on 26.2 again.",
			"The live connection no longer sends your lobby or server, and leftovers from removed features are gone."
		}),
		new Entry("1.6.16", new String[]{
			"The Holy debloat update.",
			"Stray is the only theme now. Minecraft, Modern, Skeet and Windows 98 are gone.",
			"The accent line at the top of the menu has the same thickness in fullscreen and windowed.",
			"Removed: Mask timers, Lever triggerbot, Nodes, Node ESP, Top down, Ambience, Fairy souls, Block marks, Paths, Array list, Lobby pings, Book combine and Disabled potions.",
			"Fewer, bigger modules: Star mobs (glow and box), Players and Mobs (the whole Entities tab), Garden HUD, Pests, Nucleus alerts, Compact messages, Hotbar, 1.8 animations, Slayer HUD and Boss helpers. Each part has its own switch inside.",
			"Hide other names is in Nick hider now, and Lasso is in Foraging.",
			"Configs (new category): save your whole setup under a name and load it back in one click. Copy one to share it, import one from the clipboard. Logins, file paths and your nick are never saved in a config.",
			"Menu spacing: the category icons are centred, list headers line up with the cards, and gaps are even top and bottom.",
			"Every Stray screen now looks like the menu: submenus, profile viewer, wardrobe, loadouts, item customize, HUD editor, casino, CS2 knife, world editor, leap menu, chests and the title screen.",
			"GUI scale has 85 % and 90 % now, and 85 % is the default for new installs.",
			"Outlines are a clean 1 pixel on every side at any menu size, and scrolling in the menu glides instead of jumping.",
			"Title screen: an animated background in your accent colour, light rain with glowing tips or a horizon grid (Client > Look).",
			"Client: Main menu and Button textures switches, to go back to Minecraft's title screen or buttons. Both are on by default.",
			"Player size (Player): make players wider, taller, deeper or upside down, for you, everyone, or everyone but you. Client side.",
			"Lag tracker (Dungeons): tells your party when the server stops for longer than you pick, with your own message, and how much time the run lost to lag when it ends.",
			"Hit flash and Kill burst (Entities): hit mobs flash in your accent and fade back smoothly, and dying mobs burst into rings and shards.",
			"Swing trail (Player): a ribbon in your accent colour follows your held item when you swing, in first person, no higher than the item's top pixel.",
			"Trajectories (Player): outlines the mobs your arrows would hit, all three for the Terminator, every mob your mage beam would pass through, or the mob in reach with a melee weapon.",
			"Hide vanilla glow (Entities): hides the server's glowing outlines; Stray's own glow still shows.",
			"Leap menu: Order is a dropdown now.",
			"Salvation beam (Player): a beam when the Terminator's Salvation goes off, to the first wall. Styles: Salvation, Simple line, Laser, Helix and Pulse, with a thickness slider. /stray beam shows it.",
			"Arrow hit sounds (Player): a clean bubble pop, a soft click, a chime, a muted thud, or your own .wav and .mp3 files from config/stray/hitsounds.",
			"Kill burst has five styles now: rings and shards, shockwave, sparks, pixel shatter and soul.",
			"Every new visual can use your accent colour or its own colour."
		}),
		new Entry("1.6.15", new String[]{
			"Menus: every Stray menu is sized by your window height instead of the GUI scale, so it looks the same on 1080p, 1440p and 4K. A GUI scale option (50 % to 200 %) in the Look card makes them all bigger or smaller.",
			"Windows 98: the menu is no longer tiny and cut off at 1080p.",
			"Experiment solver (Menus): shows the next clicks in Chronomatron and Ultrasequencer, remembers Superpairs cards, can block wrong clicks and warns at the max clicks. It never clicks for you.",
			"Space roof: costs less FPS (faster noise, and only parts that changed are uploaded again).",
			"Auto hotbar: a trigger works again when another trigger has the same message (Bers Boss Enter).",
			"Space roof: Northern lights style.",
			"Profile viewer: Garden and Fishing tabs. The search field shows Ctrl+A, and keys no longer close the viewer while you type a name.",
			"Routes: ordered waypoints per island with one active route, and /stray route import [name] from the clipboard (SkyHanni, Coleweight, Skyblocker, Skytils or x y z lines).",
			"Pest alert: a title and a sound you pick when pests spawn (Farming > Pest alert)."
		}),
		new Entry("1.6.14", new String[]{
			"Space roof: a Style setting with three new looks: Aurora (flowing curtains of light), Under the sea (moving caustics, light shafts and bubbles) and Storm (rolling clouds and lightning).",
			"Space roof: works with Improved Transparency (Transparency: shader) turned on.",
			"Space roof: fills in completely after you enter a boss room, even when its chunks arrive late.",
			"Space roof: only the sky of the phase you're in is drawn, so it costs less FPS."
		}),
		new Entry("1.6.13", new String[]{
			"Space roof: every dungeon boss room has the night sky now, F1 to F6 as well as F7, each with its own height slider.",
			"Space roof: the F7 sky is placed again for every phase and P3 section, right under each ceiling.",
			"Space roof: the sky no longer breaks at the edges after joining or switching worlds, and follows blocks that change (gates opening and the like).",
			"Capes: a cape set in the cosmetics menu no longer disappears when you leave the Stray menu."
		}),
		new Entry("1.6.12", new String[]{
			"Space roof: the Dungeon Hub gets the night sky too.",
			"Space roof: a height slider for every roof piece (each F7 phase and P3 section, and the Dungeon Hub) moves its sky up or down.",
			"Starlit floor: a Reflection strength slider, from a hint to a strong mirror. Polished stone still shines more than carpet."
		}),
		new Entry("1.6.11", new String[]{
			"Hotfix.",
			"Space roof: the gaps in the F7 sky are filled, where the ceiling had barriers or thick bridges and ledges under it.",
			"Space roof: the P2 sky sits right under its ceiling now, and P1, the third P3 section and P4 got an updated sky."
		}),
		new Entry("1.6.10", new String[]{
			"The Space Update.",
			"Space roof (World): the Floor 7 boss ceilings open up into a night sky in your colour, with nebula clouds, twinkling stars and a soft fade back to the bricks down the walls (Wall fade). Every phase and P3 section is set up and ships with Stray. Only the look changes: the ceiling is still there.",
			"Space roof extras, each one a toggle: shooting stars, falling stardust, nebula light on the walls, glowing seams, space cracks where the sky ends, stone bits rising into the sky, a starlit floor that mirrors the sky (polished stone more, carpet not at all) and a cosmic haze in the sky's colour.",
			"Built to be light: the sky sits on your graphics card and is drawn in one go, and works on OpenGL and Vulkan.",
			"Footstep ripples (World): a soft ring of light in your colour spreads from every step you and other players take.",
			"Auto rag (full edition): after the relic is placed in M7 P5, swaps to your Ragnarock and casts it, then swaps to Golden Dragon and your wardrobe set or loadout. Off by default.",
			"F7 phase detection no longer drops out for a moment when the sidebar flickers between phases.",
			"World editor: a selection drag keeps going while you turn around."
		}),
		new Entry("1.6.9", new String[]{
			"The Schizophrenia Update.",
			"Schizophrenia (World): players near you stare at you. By default they look away the moment your crosshair is on them, and stare again once it's gone. Or pick Always stare, or Late notice (they ignore you, then all turn together).",
			"Optional head tilt, the body turning along, and mobs staring too.",
			"Episodes, each one a toggle: whispers (footsteps walking up behind you, a chest or door, breathing, a cave sound), a nearby nametag showing your name, a fake chat ping with your name that is gone a second later, and shadow people in the corners of your screen that vanish when you look.",
			"Intensity (Mild, Bad day, Full episode) sets how often. Have an episode now tries each one.",
			"All of it is on your screen only: nothing is sent and nothing is added to the world."
		}),
		new Entry("1.6.8", new String[]{
			"F7 titles work again and have a new look: crystals, boss lines, the lightning countdown, terminals, devices, levers and the gate. A No backgrounds option draws just the text.",
			"Leaped (F7 titles): your teammates' heads and names. Grey until they leap to you, then in colour with a white name.",
			"Monochrome: Whole screen also turns items, the GUI and texture pack textures black and white. The contrast is applied only once.",
			"Schizophrenia (World): other players near you turn their heads to stare at you. Only on your screen.",
			"The dungeon map window (streamproof) no longer costs half your FPS: it redraws only when something changes, at most at your monitor's refresh rate.",
			"Leap menu: Instant open also works when you right click a block, and shows placeholders instead of \"No players found\" before the heads load.",
			"/f1 to /f7 and /m1 to /m7 join that dungeon floor. /stray hud opens the HUD editor.",
			"Windows 98 menu: left click toggles a module, right click opens its Properties. Picture in picture picks the window from a dropdown, and dropdowns list their choices from the start."
		}),
		new Entry("1.6.7", new String[]{
			"New theme: Stray. One window with numbered categories, the features in the middle and the picked one's settings beside them, search on top. Near-black, hairlines and one accent colour you pick (orange by default). The window rises in, the category marker glides, rows come in one after another and switches spring. The HUD, hotbar and vanilla screens match. Reduce motion turns the motion off.",
			"Monochrome (World): blocks in black and white. Things in the splash colour, usable blocks (levers, buttons, doors, stations) and your own block list stay in the accent colour, keeping their texture and lighting.",
			"Waypoints (World): boxes placed at your feet with your own width, height, outline thickness and colours. Saved per island; also /stray waypoint add, restyle, remove, clear.",
			"Leap menu: Instant open shows the leap menu the moment you use the leap, before the server's menu arrives (full edition, off by default). No chest panel or empty slots behind the cards.",
			"Settings that stepped through values on click are dropdowns in the Stray menu.",
			"Rounded outlines: the corners are as thick as the straight sides now, in every theme."
		}),
		new Entry("1.6.6", new String[]{
			"Leap: swaps to the leap and uses it in the same tick, clicks the head the moment the menu loads, and uses a leap menu you opened yourself. Never two slot changes in one tick.",
			"Double leaps: alternates Spirit Leap and InfiniLeap with their own cooldowns, like quoi. Fast leap no longer waits 250 ms between clicks.",
			"Auto/Fast leap: every dungeon class keeps its own leap profile, loaded by itself from the tab list.",
			"Hand-only view bobbing: the hand bobs, the screen stays still.",
			"Run splits: Blade Addons' design.",
			"M4 Features: one module for the Thorn fight. Item name, boss bar, effects, pickup log and skill progress were removed.",
			"Customize: worn armor shows the armor of the item id you picked.",
			"Saves can no longer be wiped by a crash; a file that can't be read is kept as .bad.",
			"No more freezes from the launch update check or the media buttons; motion blur frees its video memory when turned off; fewer texture leaks.",
			"Fixes: the updater only deletes Stray's own jars, Stray Legit slayer boxes don't show through walls, casino colours, and a launch crash with a config copied from another OS."
		}),
		new Entry("1.6.5", new String[]{
			"Themes are now Minecraft (chat-black panels, the game's own font and widgets), Modern (grey panels with every category side by side, right click for settings), Skeet and Windows 98. Shadow and Expressive were removed; a config that used them opens as Minecraft.",
			"Windows 98 is back: the Win98 click GUI with its Start menu and dark mode, and a matching HUD with bevelled panels, a taskbar watermark and a Start-menu array list.",
			"Run splits: F7/M7 splits like NoammAddons', with server-tick time and lag for every row, an Estimated time from optimal splits, and picking up a run already in progress.",
			"Sword block: a purely visual 1.7 blocking pose while right click is held with a sword. Nothing is sent to the server.",
			"Accounts: change the Minecraft username of the account you're on.",
			"Dungeon map: teammates' markers are numbered in tab-list order."
		}),
		new Entry("1.6.4", new String[]{
			"New dungeon map, ported from NoammAddons with noamm's permission: rooms, doors, checkmarks or room names and secrets, teammates' heads, guesses for unopened puzzle, trap and miniboss rooms, every colour adjustable, and a Stray or NoammAddons look.",
			"Show unopened rooms (not in Stray Legit) shows the whole dungeon from the start, read from the loaded world.",
			"Streamproof (not in Stray Legit): the dungeon map and a new Star mob box can draw in a separate see-through layer over the game, so recording the game window (OBS, gpu-screen-recorder) leaves them out. On Windows they are also left out of full screen recordings. Works on OpenGL and Vulkan, on Windows, X11 and Wayland (placed over the game window on Hyprland); hidden while a menu is open.",
			"uid? menu style: a second click GUI next to Shadow, in the look of a classic cheat menu, with tabs, group boxes, its own checkboxes, sliders and dropdowns, sharp desktop-style text, a DPI scale, a menu colour, a fade in and out (Menu animation) and resizing from the bottom-right corner. Switched-off modules only show their switch.",
			"Hitboxes (not in Stray Legit): bigger lever, button, secret skull and mushroom hitboxes in dungeons, with expanded, normal or only-on-the-block outlines.",
			"Auto leap (not in Stray Legit): Show leap menu opens the leap menu as the normal screen, a client side swing when leaping (nothing is sent), and a Wait in menu slider.",
			"Etherwarp aim (not in Stray Legit): a range circle around the crosshair that follows your FOV, a real-size preview, points stay visible with the item put away, and /stray etherwarp edit.",
			"/stray edge (not in Stray Legit): jumps once at the next block edge."
		}),
		new Entry("1.6.3", new String[]{
			"Etherwarp aim (not in Stray Legit): set etherwarp points per dungeon room in edit mode (middle click a block). Points are saved relative to the room, so they follow its rotation, and they form a numbered route with the next point in its own colour.",
			"Sneaking with an Ether Transmission item, the crosshair is pulled to the free part of the next point's open face and it right clicks once it is on it. Speed, range (up to 180°) and click delay are adjustable, with a preview of the range on your screen.",
			"Auto swap picks up your etherwarp item from the hotbar for the click and can swap back after a set number of ticks.",
			"Outline, fill and glow styles, colour pickers with opacity, numbers on or off, only the next two points, and rooms with every secret found are hidden.",
			"Route browser: share your points on stray.gay and use other players' routes; the eye shows which rooms a route has. /stray etherwarp reset starts a room's route over."
		}),
		new Entry("1.6.2", new String[]{
			"/stray loadout <1-9> (not in Stray Legit): swaps to that SkyBlock loadout silently, the same way the pest cooldown's auto loadout does. It starts once chat is closed."
		}),
		new Entry("1.6.1", new String[]{
			"New look for the older menus: Auto hotbar, Command keys, Shortcuts, Titles, Block marks, Item look, Accounts, Cosmetics and the Cape creator now share the Shadow style, with centered text and no extra help lines. The HUD editor, CS2 knife and Customize windows got the same window style.",
			"Click GUI: the switch beside a feature's name in its settings is gone (the feature card already turns it on and off), and so are the repeated Glow ESP and Robot parts switches.",
			"Auto leap and Fast leap (not in Stray Legit): the leap now goes through exactly the way quoi does it, so it no longer waits for a right click after a terminal.",
			"Shared customize: every customized piece is shared up front, so other Stray users see your armor straight away when you swap sets."
		}),
		new Entry("1.6.0", new String[]{
			"Shared customize: /st customize has a Share button (off by default). With it on, other Stray users see the custom dyes and head skins of the armor you wear.",
			"Hide other names: names the scoreboard cuts short (UltraCharge0) are hidden too, and Hypixel's NPCs, dungeon room names and M7 dragons are no longer treated as player names. /stray debug dev othername why <word> tells you why a word is swapped.",
			"/pv and /profile: tab completes player names (you, your party, players nearby and the tab list); with no name they open your own profile.",
			"World editor: /stray editor as f7 (or m7) saves your edits on your own server with the boss map to that floor, so they show there on Hypixel. /stray editor as off goes back.",
			"Smoother HUD: the ArrayList, watermark, name hiding and pickup log do less work every frame, and the code was tidied up behind the scenes."
		}),
		new Entry("1.5.99", new String[]{
			"Auto leap and Fast leap (Dungeons, not in Stray Legit), ported from quoi by jcnlk with permission: on F7/M7 boss moments (crushes, Storm, P3 sections, I4, Necron, relic, door opener) Auto leap uses your Spirit Leap on the teammate you set, by class or name; Fast leap does it on left click while you hold the leap. The leap menu stays hidden, every step happens at the start of a tick with normal clicks, and you can save and load presets. Test it anywhere with /stray debug dev leap <player>.",
			"Leap menu: Teammate POV keeps the last picture, greyed with \"Out of range\", when a teammate leaves the server's range. Outside the boss there are no panel frames, just the cards. Card size goes up to 300%, and there is a Background opacity slider.",
			"Hide other names (Player): replaces every other player's name with a made-up one in tab, nametags, chat, titles, the scoreboard, the leap menu and other mods' world text (like NoammAddons' teammate ESP).",
			"Hide lobby ID (HUD): hides the lobby ID next to the date on the SkyBlock scoreboard, with or without the custom scoreboard.",
			"Align triggerbot (not in Stray Legit): the first item frame you click stops one turn short and the rest are solved; after Goldor's first line it finishes that last turn. No sneaking needed.",
			"Capes from the cape creator can be up to 4x sharper (the picture sets how sharp). Make your cape again in the creator to get it."
		}),
		new Entry("1.5.98", new String[]{
			"Smooth hotbar (HUD): when you change slot, the hotbar selection box glides to the new slot instead of snapping, faster the further it has to go. Only the selection moves; the hotbar, hearts and XP bar stay vanilla. Speed setting.",
			"Customize: with a custom SkyBlock dye, the \"✿ <Dye> Dyed\" lore line follows it (renamed and coloured like the ✿ in the name, or added when the item has none).",
			"/stray just opens the menu; the version message is only shown by /stray version."
		}),
		new Entry("1.5.97", new String[]{
			"Auto hotbar: new Swap without inventory mode that works like NoammAddons did (no screen open, movement and clicks held while it swaps, keys you still hold work again right after).",
			"Auto hotbar: Close inventory when done closes the inventory you opened yourself after the swaps. With the inventory open it no longer waits for you to stop moving.",
			"Auto hotbar: /stray debug autohotbar says in chat why a trigger did or did not run, and shows the text when a message almost matches."
		}),
		new Entry("1.5.96", new String[]{
			"Auto hotbar sees its trigger messages the way NoammAddons did: straight from the server, including action bar messages and messages another mod hides."
		}),
		new Entry("1.5.95", new String[]{
			"Greenhouse growth (Farming): a Garden HUD pill with the time until the next Greenhouse growth stage, and a ping when it is ready. Open the Crop Diagnostics menu in the Greenhouse once to start it. Move it in the HUD editor."
		}),
		new Entry("1.5.94", new String[]{
			"Auto hotbar (Player, not in Stray Legit), from NoammAddons: a chat message you pick moves the items you mapped into their hotbar slots. It only swaps while your inventory is open and tells you to open it; turn on Open inventory automatically to have it open and close the inventory for you. Set it up with /stray autohotbar: add a trigger, then click an item and the hotbar slot it goes to."
		}),
		new Entry("1.5.93", new String[]{
			"Themed GUIs: the black glass panes Hypixel fills menus with can no longer be clicked (they were already hidden)."
		}),
		new Entry("1.5.92", new String[]{
			"Keep break progress really keeps it now: while you break the same block with the same SkyBlock tool, Hypixel re-sending that tool no longer makes the game cancel and restart the break. Your inventory is no longer held back. /stray debug break says in chat when a break was kept or restarted.",
			"Mob highlight: Trans Thorn is removed. Thorn gets the plain white box (red during the damage flash)."
		}),
		new Entry("1.5.91", new String[]{
			"New M4 category with BirdAddon's M4 (Thorn) features: Spirit Bear timer, splits and personal bests, mob highlight, bear spawn / bow / class waypoints (/m4wp), boss timer, stun timer and helper, overkill, mob counter, decoy and cave spots, Tac timer, rabbit hutches and countdown, trajectories, custom titles, hide messages, extra stats (/bearstats), muted sounds and a render optimizer. Every HUD text moves on its own in the HUD editor. BirdAddon's waypoints and PBs are picked up the first time.",
			"Keep break progress (Mining, not in Stray Legit): block breaking no longer restarts when Hypixel re-sends your held tool. Updates to the held item wait until you stop breaking.",
			"Hide tree blocks works again: it now recognises Galatea (Moonglade Marsh in the tab list) and also works in Torrhus Canyon."
		}),
		new Entry("1.5.90", new String[]{
			"Mask timers (Dungeons): Bonzo Mask, Spirit Mask and Phoenix Pet cooldowns from NoammAddons, in the Zyryon style. Every mask is always listed, with a green arrow while you wear it (or have Phoenix out) and Ready when it is off cooldown. Bonzo's cooldown comes from your helmet's lore. Optional: dungeons only, invulnerability timer, proc and ready titles, party message on proc. Move it in the HUD editor."
		}),
		new Entry("1.5.89", new String[]{
			"Fixed a crash on joining a world with Sodium 0.9.3-beta.3: Sodium changed its terrain shader and Stray's edit to it no longer lined up. If Sodium changes it again, the affected Stray effects switch off instead of crashing.",
			"Custom dyes stay on animated-dye armor: Hypixel re-sends those items every few ticks, sometimes without the item's UUID, and they used to fall back to Hypixel's colour.",
			"The dye mark (✿) in the item name takes your custom dye's colour, using the dye's own fixed colour (no more cycling). Hex dyes use that colour and gradients their first colour. When the item has no mark, one is added in front of the name like Hypixel's."
		}),
		new Entry("1.5.88", new String[]{
			"Shadow is now the only style: the other click GUI, HUD, GUI, chat and watermark styles are gone. One Opacity slider and one Blur toggle (Client > Accent) apply to every Shadow panel, the HUD included. Categories are regrouped, with a new Foraging category (hide tree blocks, compact sweep, compact tree gift).",
			"Everything is off by default on a fresh install.",
			"Dungeon map: NoammAddons' map in the Shadow look, with player heads, room names and secrets, scanned as rooms load.",
			"F7: short boss titles (crystals, wither phases, Storm's lightning timer, who did which terminal), and Terminal highlight: a coloured glow on every terminal in your section that is not done yet, with its number and optional Shadow labels that replace Hypixel's terminal and device nametags (only your section, size slider). The legit build shows none of it through walls.",
			"Terminal GUI (not in Stray Legit): Shadow solver windows for every terminal, colour options, glow, and a Hide title option. Align and lever triggerbots (not in Stray Legit).",
			"Array list is a Shadow HUD element you can place in the HUD editor. The dock to top option, movement rings and the duplicate Cape button are removed.",
			"Smoother text: Google Sans Flex Medium everywhere, anti-aliased at any GUI scale; bigger text in the profile viewer.",
			"Rounded corners are as thin as the straight edges, drop shadows follow each panel's corners, and the title screen no longer flashes black or the old background on start.",
			"Item customization: custom dyes no longer get replaced by Hypixel's animated dyes on worn armor.",
			"Storage preview is saved per Minecraft account (UUID) instead of per SkyBlock profile, so it shows right away without waiting for the tab list. Pages saved by older builds are carried over.",
			"Music HUD on Windows reads the media session directly, without PowerShell."
		}),
		new Entry("1.5.87", new String[]{
			"Fixed a crash on start with Remove Reloading Screen (and similar mods): menus drawn before loading finished no longer need Stray's shaders yet."
		}),
		new Entry("1.5.86", new String[]{
			"Shadow style, after the profile viewer: see-through black with a soft shadow and the Google Sans Flex font. Pick it per surface: click GUI (an island bar with the categories and the modules as chips; left click toggles, right click opens settings), HUD and scoreboard, themed GUIs, themed chat and the watermark.",
			"Leap menu (Combat > Leap menu): Spirit Leap as four big panels with head, class and level. The leap itself is NoammAddons' logic, unchanged. Optional Teammate POV shows what each teammate sees, in the boss room. /stray leaptest and /stray packets let you check what a leap sends on any server.",
			"Wardrobe and loadouts: a new dark see-through window with the model wearing the set (helmet included), lore on every piece and all 9 slots in a dock.",
			"Profile viewer: new look with animations, a Gear tab (worn armor, equipment, the full wardrobe and equipment wardrobe), more bags (accessories with magical power, vault, quiver, potions, fishing), rank colours and a clearer Dungeons tab.",
			"Dungeon class colours: Archer red, Berserk gold."
		}),
		new Entry("1.5.85", new String[]{
			"Stray Legit: a separate build with no automation and no ESP through walls. Left out: auto clicker, auto experiments, book combine, auto DNA, farm keys, the empty vacuum key, pest auto loadout, loadouts and wardrobe menus, command rings, movement rings, path walking, the freecam key and lasso auto-reel. ESP only shows what you can see. Download it from stray.gay; it only updates to Stray Legit builds.",
			"Windows 98 style for the click GUI and the whole HUD (Menus > Click GUI / HUD > Style), with a dark mode under View. The watermark has its own Windows 98 style too.",
			"Chat draws under the action bar, so it no longer covers it.",
			"The updater no longer ships a helper .exe: on Windows the old jar is emptied when Minecraft closes and deleted on the next launch."
		}),
		new Entry("1.5.84", new String[]{
			"Command keys and the world editor are now in every menu style (Hyprland and ImGui Keys tab, click GUI Keys column): toggle, Edit command keys, Open world editor."
		}),
		new Entry("1.5.83", new String[]{
			"World editor: replacing stairs keeps their direction and shape (upside down, corners). Picking a full block like stone gives the matching stairs (stone stairs). Slabs stay slabs the same way."
		}),
		new Entry("1.5.82", new String[]{
			"World editor (/stray editor): a Hyprland-style workspace to build, fill, paint and replace blocks from a free camera. Tools: Build, Replace, Select, Magic wand, Paint and Replace all. Hold right mouse to look around, WASD to fly.",
			"World editor blocks are purely visual and walk-through. They are saved per island, dungeon floor and Kuudra tier, and Replace all also changes chunks that load later.",
			"World editor builds can be shared: export to a file or a share code, then paste or import them.",
			"Freecam (/stray freecam, bindable in Keys).",
			"Command keys: bind any key to a command (Keys tab, or /stray keys).",
			"No cursor reset leaves Spirit Leap and Teleport to Player menus alone (toggle: Skip leap menus)."
		}),
		new Entry("1.5.81", new String[]{
			"Cape creator: picking an image opens the creator again for big photos and JPEGs (they used to be refused without a word). Images up to 40 MB are scaled down for cropping.",
			"Cape creator problems now show in chat instead of doing nothing."
		}),
		new Entry("1.5.80", new String[]{
			"Casino: you can keep betting into debt, down to -5,000 chips. A negative balance shows in red. Sending chips still needs chips you have.",
			"CS2 knife: the blade shader and the normal blade texture no longer fight over which one shows."
		}),
		new Entry("1.5.79", new String[]{
			"Customize no longer crashes on armor: the armor stand preview works on 26.3 again.",
			"CS2 knife: with the blade shader on, the blade shows only the shader instead of flickering with the normal blade texture."
		}),
		new Entry("1.5.78", new String[]{
			"New mod description: The most vibecoded professional mod ever."
		}),
		new Entry("1.5.77", new String[]{
			"Fixed a crash on joining a world with Sodium Extra on 26.3: both mods added shader outputs at the same slot in Sodium's terrain shader."
		}),
		new Entry("1.5.76", new String[]{
			"Removed: Pingless break, Auto rogue sword, Hitsound (with the hitmarker and mage beam hits), and Powder Mining's Chest Aim and chest triggerbot. Chest ESP stays.",
			"Text fields: Ctrl+A selects everything (typing or pasting replaces it), Ctrl+C copies, Ctrl+X cuts, Ctrl+V pastes and Ctrl+Backspace deletes the last word. The shortcuts follow your keyboard layout.",
			"The Combat tab now holds Party stats and the Auto clicker."
		}),
		new Entry("1.5.75", new String[]{
			"Typing works again in Stray's text fields on 26.3 (nick hider, hex colour, search, cape URL and the other menus).",
			"The watermark fits your name again, and its pills animate when the numbers change width.",
			"Auto clicker: with block breaking on, letting go of the key stops breaking instead of holding attack until your next click."
		}),
		new Entry("1.5.74", new String[]{
			"Stray now runs on Minecraft 26.2 and 26.3, with one jar per version. 26.1.2 is no longer updated.",
			"Works on both the OpenGL and Vulkan backends.",
			"Lighter HUD: rounded boxes, the watermark and the music bar do less work every frame, and the frosted glass is blurred at half resolution.",
			"The triggerbot is removed."
		}),
		new Entry("1.5.73", new String[]{
			"Jeff, Sam, Pesthunter Phillip, Pesthunter Pamela, and the Spooky Festival ghosts show on the shopping list. Their items appear before you open the offer, as have/?, and switch to have/need once the offer is open."
		}),
		new Entry("1.5.72", new String[]{
			"Greenhouse paste: /st garden greenhouse paste reads a SkyMutations or SkyShards Greenhouse link from your clipboard and draws each crop on the 10×10 greenhouse. Wrong cells get a red box, and the mutation slot stays green. Rotate, mirror, and presets use the same command."
		}),
		new Entry("1.5.70", new String[]{
			"CS2 knife swings play faster and keep up with mining. Spam clicking alternates between the two swings on every click, with a short minimum gap so it never turns into a blur"
		}),
		new Entry("1.5.69", new String[]{
			"CS2 knives keep swinging while you hold left click on a block, until you let go"
		}),
		new Entry("1.5.68", new String[]{
			"The knife blade shader has its own style, color, strength and detail in the knife menu's new Blade tab, separate from the held item shader",
			"New View tab in the knife menu moves your arm and knife together: left/right, up/down and distance",
			"The inspect key can be changed: click the key chip in the top right of the knife menu, then press a key or mouse button",
			"Wear tier and Apply to labels are centered"
		}),
		new Entry("1.5.67", new String[]{
			"The CS2 knife menu no longer lists the plain default knives or the Shadow Daggers",
			"Text in the knife menu is centered in its rows, tabs, pills and fields"
		}),
		new Entry("1.5.66", new String[]{
			"The Hyprland Mobs tab lists every mob. The fade no longer hides the ones past the first screen, and a search bar in the bar's style filters the list.",
			"Triggerbot has a CPS slider, from 1 to 20. Right click Triggerbot in the click GUI for Players, Humanize and CPS.",
			"CS2 knives (Visuals > CS2 knife): every CS2 knife with all its finishes, real pattern seeds and float, held in your own Minecraft arm. Press G to inspect with CS2's animations. Knife data downloads once on first use.",
			"The knife menu has search, finish tiles, a live 3D preview, a float slider with wear tiers, and a Grip tab to move the knife in your hand. Held item shaders can go on the blade."
		}),
		new Entry("1.5.65", new String[]{
			"Every HUD element has a Background switch in the HUD editor",
			"Fixed the click GUI and HUD breaking (square corners, missing blur) with SkyHanni installed"
		}),
		new Entry("1.5.64", new String[]{
			"Item customization: /stray customize (or Player > Customize item) edits the held item",
			"Dyes with previews, animated and gradient dyes, hex colors and armor trims for armor",
			"Skull skins, enchant glint on or off and a custom item model for any item",
			"Custom names support & color codes and &#RRGGBB hex and are no longer italic"
		}),
		new Entry("1.5.63", new String[]{
			"Hotfix: the party stats card also shows Mimic (Faker) and Folf (Catacombs Cap) next to Murkbat and Prince, as the attribute level."
		}),
		new Entry("1.5.62", new String[]{
			"New Hyprland style, themed after illogical-impulse. The click GUI is a top bar with icon categories and two tiled windows, modules on the left and settings on the right, over the blurred game. The window under the mouse gets the focused border. Drag the gap between the windows to resize them. Turn on Floating window to move and resize the whole menu.",
			"Colors are Material You roles built from your accent, and text uses Google Sans Flex. Corners, outlines and text are drawn to stay smooth at any GUI or HUD scale.",
			"Hyprland styles for themed GUIs, chat, the HUD and the watermark. The music HUD has a Bar layout that joins the Hyprland watermark as one bar.",
			"HUD elements can dock to the top from the HUD editor. Docked elements line up left, centered or right and slide into place.",
			"Color pickers have a hex field. Style settings are dropdowns. Only the Click and Hyprland styles remain, and the click GUI is always the menu.",
			"Storage preview no longer lags chest pages on every click."
		}),
		new Entry("1.5.61", new String[]{
			"Empty bag only runs while you hold a farming tool."
		}),
		new Entry("1.5.60", new String[]{
			"Auto loadout Swap at is a clock. Type 2:48 and the spawn set equips when the pest cooldown timer reaches that time."
		}),
		new Entry("1.5.59", new String[]{
			"The pest cooldown timer hides while a screen is open."
		}),
		new Entry("1.5.58", new String[]{
			"The Ready timer counts up only while you hold a farming tool. It stops on the pest spawn chat message, and that chat time is what gets reported with the session average."
		}),
		new Entry("1.5.57", new String[]{
			"When the pest cooldown hits Ready, the timer counts up until pests spawn, then freezes. The next tab update sets that time. Chat shows how long the spawn took and the average since Minecraft opened."
		}),
		new Entry("1.5.56", new String[]{
			"Auto loadout swaps farming sets around a pest wave. Swap B equips a few seconds before the reduced cooldown hits zero. The reduction is how far the tab timer drops off a 5:00 cooldown, and Time left is how many seconds before that zero. With TriSwap off, Swap A equips when pests spawn and stays until they are gone. With TriSwap on, Swap C equips a second or two after they spawn, then Swap A when they are dead.",
			"/stray debug pest shows the next loadout and a countdown. /stray prints the build you are running.",
			"Top down sits the camera 5 blocks above you and hides full blocks from two blocks above your feet.",
			"The Scatha timer counts 30 seconds of server ticks after the approach message. The last 10 seconds are solid. Pest plot warps to a plot the pests widget lists. Another press goes to the next infested plot."
		}),
		new Entry("1.5.55", new String[]{
			"The main menu background is the liquid marble loop. Veins and splashes use the accent color. The teal stone stays."
		}),
		new Entry("1.5.54", new String[]{
			"ProggyClean is drawn on Dear ImGui's 13px pixel grid, one glyph pixel per GUI pixel, instead of a downscaled blur."
		}),
		new Entry("1.5.53", new String[]{
			"The ImGui window is smaller, and ProggyClean is drawn sharp instead of as a blurry pixel font."
		}),
		new Entry("1.5.52", new String[]{
			"ImGui is one window with a menu bar. Each category drops down, a check marks what is on, and an arrow opens that module's settings."
		}),
		new Entry("1.5.51", new String[]{
			"ImGui is a Click GUI style and a GUI style. Menus use Dear ImGui's dark colors, square checkboxes, and ProggyClean."
		}),
		new Entry("1.5.50", new String[]{
			"Pingless break removes the wait before a block you can instamine disappears. It uses your Mining Speed and Breaking Power, and it still sends the same dig packets vanilla would. A block that was not ready comes back."
		}),
		new Entry("1.5.49", new String[]{
			"Pingless break is under Mining. The pause between blocks is skipped, so the next block starts immediately. Break speed and dig packets stay vanilla."
		}),
		new Entry("1.5.48", new String[]{
			"Powder Mining is under Mining. Chest ESP is in there, and Chest triggerbot is the option that right-clicks chests while you mine."
		}),
		new Entry("1.5.47", new String[]{
			"Great Explorer blocks left click within half a block of a chest it is opening, so looking at the edge does not start breaking it. Stone farther than that still mines."
		}),
		new Entry("1.5.46", new String[]{
			"Great Explorer leaves left click off while you are still looking at a chest it opened, so the chest is not mined. Looking at stone mines again if you are still holding left click."
		}),
		new Entry("1.5.45", new String[]{
			"/stray debug explorer makes Great Explorer right-click any chest, including ones already in the world, and it works outside the Crystal Hollows."
		}),
		new Entry("1.5.44", new String[]{
			"Great Explorer right-clicks the chest and goes straight back to mining. The chest does not open a screen."
		}),
		new Entry("1.5.43", new String[]{
			"Great Explorer is under Mining. A chest that spawns while you mine in the Crystal Hollows lets go of left click, right-clicks the chest, and holds left click again if you are still pressing it.",
			"The Scatha timer counts 30 seconds of server ticks after the approach message. The last 10 seconds are solid.",
			"Pest plot warps to a plot the pests widget lists. Another press goes to the next infested plot.",
			"Empty bag keeps farm keys held through /call Philip and lets go when the Pesthunter menu opens."
		}),
		new Entry("1.5.42", new String[]{
			"Route miner marks the Crystal Hollows route, including the Magma Fields ruby route. Waypoints stay up while you prepare it. Regenerated Waypoints hides a spot once the gemstone glass is mined and brings it back when the vein respawns. Focus mode colors the selected gemstone.",
			"Liquid glass is a style. Click GUI style is under Menus, HUD style adds Glass, and Themed GUIs has a GUI style for inventories, chests, and the other custom screens. The control menu uses the same glass. Right click a category header to close that column. Keys is its own column again.",
			"Glass-style inventory slots stay square and no longer warp. The pane behind them keeps the distortion. Click GUI labels use Anonymous Pro Bold.",
			"Book combine is under Menus. In the anvil, Enter starts it and Enter stops it. It only pairs single-enchant books of the same type and level, and it uses the experiment click. Feather Falling and Infinite Quiver pair from VI up to X.",
			"Crop Fever shows a countdown on the garden HUD.",
			"A custom title fires when chat contains your text. You edit that list the same way as shortcuts.",
			"Empty bag waits 1-10 ticks, then pauses breaking and walking for the click.",
			"Raw mats skips materials for a drill you already own and credits intermediates you already have.",
			"Pest ESP shows one box and nametag per earthworm. The pickaxe ability cooldown uses the real timer.",
			"Inventory HUD Minimal leaves the slots unfilled and the outline neutral. Adjacent block marks share a beam."
		}),
		new Entry("1.5.41", new String[]{
			"Empty bag keybind runs /call Philip, waits for the Pesthunter menu, and clicks the hopper minecart named Empty Vacuum Bag once."
		}),
		new Entry("1.5.40", new String[]{
			"Pest ESP nametags can be turned off. Their size follows the player nametag: larger up close, smaller far away, then the Size slider."
		}),
		new Entry("1.5.39", new String[]{
			"Lasso shows the pull bar while you hold one. The first time it says REEL, it right-clicks once."
		}),
		new Entry("1.5.38", new String[]{
			"The array list uses Cozette, same as the click GUI."
		}),
		new Entry("1.5.37", new String[]{
			"Click GUI Cozette is a little thicker."
		}),
		new Entry("1.5.36", new String[]{
			"Click GUI Cozette is smaller, and the labels have a text shadow."
		}),
		new Entry("1.5.35", new String[]{
			"Click GUI labels and subsettings use Cozette."
		}),
		new Entry("1.5.34", new String[]{
			"Click GUI Departure Mono is a little thicker, without the bold smear."
		}),
		new Entry("1.5.33", new String[]{
			"Click GUI labels and subsettings use bold Departure Mono."
		}),
		new Entry("1.5.32", new String[]{
			"Click GUI column headers, feature names, and mob names use Departure Mono."
		}),
		new Entry("1.5.31", new String[]{
			"Click GUI feature cards sit a little closer to the column edges."
		}),
		new Entry("1.5.30", new String[]{
			"Click GUI feature cards have a little more side padding, and the feature names are slightly smaller."
		}),
		new Entry("1.5.29", new String[]{
			"Pest ESP puts the pest's name above it. The skull texture decides Beetle, Cricket, and the rest."
		}),
		new Entry("1.5.28", new String[]{
			"Pest cooldown follows the tab timer. A set that reduces pest spawn time shortens the countdown, and a minutes-only tab value counts as a minute that just rolled over."
		}),
		new Entry("1.5.27", new String[]{
			"The account list is stored in AppData (Roaming/Stray/accounts.json), shared across instances. A copy left in the instance config is moved there."
		}),
		new Entry("1.5.26", new String[]{
			"Hide default menu only skips drawing the loadouts chest. Grabbing the mouse no longer closes that chest before the swap click."
		}),
		new Entry("1.5.25", new String[]{
			"Loadouts has a Hide default menu option. On, the swap key also hides Hypixel's loadouts chest and keeps the mouse grabbed."
		}),
		new Entry("1.5.24", new String[]{
			"Swap loadouts clicks the other slot after the chest opens. Key handling stops while that screen is up, so the click now runs at the start of the tick."
		}),
		new Entry("1.5.23", new String[]{
			"Swap loadouts stays hidden. With farm keys on, breaking and movement release for the click and come back a tick later, before the movement packet, so it does not flag post."
		}),
		new Entry("1.5.22", new String[]{
			"Pest cooldown counts the 3:29 reduced timer and tells you to swap armor at 3:24. The 2:00 tab alert is gone."
		}),
		new Entry("1.5.21", new String[]{
			"Click GUI feature cards are accent fill with a black outline again. Black fill and an accent outline stay on the screens outside that menu."
		}),
		new Entry("1.5.20", new String[]{
			"Menus keep a black fill. The accent color is only the outline."
		}),
		new Entry("1.5.19", new String[]{
			"Top down only hides blocks above your head. Settings buttons keep a black fill with an accent outline. Shortcuts, movement rings, and nucleus settings are in the click GUI."
		}),
		new Entry("1.5.18", new String[]{
			"Top down keeps a round 6-block hole. Chests use a transparent black fill with an accent outline when that option is on."
		}),
		new Entry("1.5.17", new String[]{
			"The game draws again. The top-down cut no longer rewrites the text, item, and entity shaders."
		}),
		new Entry("1.5.16", new String[]{
			"Starting the game no longer goes black. The top-down cut stays on terrain shaders only."
		}),
		new Entry("1.5.15", new String[]{
			"Top down hides the farm layer above you. Sodium's chunk shader drops those blocks inside 6 blocks."
		}),
		new Entry("1.5.14", new String[]{
			"Top down now drops the layer above you. The cut is applied on the block shader itself, inside 6 blocks."
		}),
		new Entry("1.5.13", new String[]{
			"Top down drops the farm layers above you within 6 blocks. The layer you are standing on stays."
		}),
		new Entry("1.5.12", new String[]{
			"Chests and the inventory use the click GUI boxes. The mob list shows eight rows at a time and still scrolls through every mob."
		}),
		new Entry("1.5.11", new String[]{
			"Top down hides every block above you within 6 blocks, so a layered farm stays visible. Roofs farther out stay."
		}),
		new Entry("1.5.10", new String[]{
			"Click GUI has a Mobs column for mob ESP. Search sits at the top of that column."
		}),
		new Entry("1.5.9", new String[]{
			"Top down clips every block between you and the camera, across the whole window."
		}),
		new Entry("1.5.8", new String[]{
			"Options, sliders, and the other vanilla menu buttons use the click GUI boxes instead of the rounded pills."
		}),
		new Entry("1.5.7", new String[]{
			"The main menu, custom screens, and stray.gay use the click GUI boxes. The title screen keeps its backdrop. Click GUI stays the default menu."
		}),
		new Entry("1.5.6", new String[]{
			"Top down uses your normal field of view. Ceilings are cut out only within 6 blocks of you, you stay visible, and block-outline shaders are left alone."
		}),
		new Entry("1.5.5", new String[]{
			"Top down is a real overhead camera in the movable window, not a block map. Blocks above you are clipped, and height is how high that camera sits."
		}),
		new Entry("1.5.4", new String[]{
			"Top down is a small window you can move in the HUD editor. It shows while you hold a farming tool, and it skips blocks above you. Height sets how far the window looks."
		}),
		new Entry("1.5.3", new String[]{
			"Top down no longer crashes on startup. Blocks above you are still cut out of that view."
		}),
		new Entry("1.5.2", new String[]{
			"Holding a farming tool can switch to a top-down view. Blocks above you are hidden, and the height slider sets how far up the camera sits."
		}),
		new Entry("1.5.1", new String[]{
			"Middle click in a sack opens the recipe. Supercrafting an item removes it from the raw mats list."
		}),
		new Entry("1.5.0", new String[]{
			"/stray update stays open when you are already up to date or the check fails. Auto close still exits after a newer jar is installed."
		}),
		new Entry("1.4.99", new String[]{
			"Click GUI search hides modules that do not match. The results list is gone."
		}),
		new Entry("1.4.98", new String[]{
			"The click GUI has a search bar at the bottom center. Click a result to open that module."
		}),
		new Entry("1.4.97", new String[]{
			"Auto-update can see the new jar again. The download file is published on GitHub without the rest of the site."
		}),
		new Entry("1.4.96", new String[]{
			"The pest cooldown title and subtitle can be edited under Pest cooldown."
		}),
		new Entry("1.4.95", new String[]{
			"Sack recipe lore no longer crashes when you hover an item in a sack."
		}),
		new Entry("1.4.94", new String[]{
			"Middle click a sack item to open its recipe, with a lore line while Sack recipe is on. Crop milestone, visitors, hoe level, and next contest are in the click GUI."
		}),
		new Entry("1.4.93", new String[]{
			"Update checks run at launch, on close, and from /stray update. Update notify hides the update card when it is off."
		}),
		new Entry("1.4.92", new String[]{
			"Pest cooldown shows only the time. It hides when the cooldown is ready."
		}),
		new Entry("1.4.91", new String[]{
			"Shopping list counts the item the visitor named. Enchanted Melon is the melon block in the sack, not your enchanted slices."
		}),
		new Entry("1.4.90", new String[]{
			"Command rings only fire when you are on the same height as the ring. Show rings turns the drawing off without disabling the trigger. /stray cmd remove deletes the nearest ring."
		}),
		new Entry("1.4.89", new String[]{
			"Array list boxes drop the black line where two modules touch."
		}),
		new Entry("1.4.88", new String[]{
			"Party stats pets are only the dungeon ones. The arrow line uses the equipped arrow."
		}),
		new Entry("1.4.87", new String[]{
			"Murkbat and Prince on the party stats card show the attribute level, not how many shards were syphoned."
		}),
		new Entry("1.4.86", new String[]{
			"Party finder joins print a stats card, including Murkbat and Prince shard levels. /stray pf <name> shows the same card."
		}),
		new Entry("1.4.85", new String[]{
			"Click GUI subsettings are nested. Toggles use a switch, so they do not look like modules."
		}),
		new Entry("1.4.84", new String[]{
			"Accent outlines stay on HUD boxes only. Click GUI and the array list keep black outlines."
		}),
		new Entry("1.4.83", new String[]{
			"Click HUD style also draws chat as the same boxes. Accent outlines replaces those black outlines with the accent color."
		}),
		new Entry("1.4.82", new String[]{
			"Theme has a HUD module. Right click it for HUD stars, HUD style, and a button that opens the HUD editor."
		}),
		new Entry("1.4.81", new String[]{
			"Client watermark Beta is smaller and a lighter gold."
		}),
		new Entry("1.4.80", new String[]{
			"The client watermark has a small gold Beta under it."
		}),
		new Entry("1.4.79", new String[]{
			"Array list outlines are half a pixel. The black fill is more transparent, and the names are slightly smaller."
		}),
		new Entry("1.4.78", new String[]{
			"Array list names use the same color as their swatch. With accent color on, the names are the accent color too."
		}),
		new Entry("1.4.77", new String[]{
			"Array list rows are transparent black with a 1 pixel outline and a color swatch on the right. Each box is only as wide as that name, longest at the top. Right click Array list to choose which features show, or use the accent color instead of random colors."
		}),
		new Entry("1.4.76", new String[]{
			"Click GUI switches are smaller, with a half-pixel outline and the same transparent black as modules that are off. Theme hides settings that do not affect the click GUI. HUD style adds Click, which draws the HUD as those same boxes."
		}),
		new Entry("1.4.75", new String[]{
			"Click GUI no longer repeats itself when you right click it. Theme is its own column. Nick hider and cape open their settings on right click."
		}),
		new Entry("1.4.74", new String[]{
			"Client watermark tray is larger and sits closer to the S. Both letters share the same bottom edge, including the shadow."
		}),
		new Entry("1.4.73", new String[]{
			"Client watermark lines the bottom of tray up with the bottom of the big S."
		}),
		new Entry("1.4.72", new String[]{
			"Right click a click GUI module to slide its settings open under it. Experiments is in Menus. Names use a capital on each word. Off modules are more transparent. Click GUI stays on until you right click it and pick Stray Menu."
		}),
		new Entry("1.4.71", new String[]{
			"Client watermark version text is smaller. The bottom of S and tray line up."
		}),
		new Entry("1.4.70", new String[]{
			"Client watermark is a large S, the version beside it at the top, and tray under the version."
		}),
		new Entry("1.4.69", new String[]{
			"Watermark has a Client style. Stray is drawn large in the accent color, with the version in smaller white text beside it and no panel. Right click Watermark and set Style."
		}),
		new Entry("1.4.68", new String[]{
			"Enabled click GUI features use a slightly more transparent accent fill."
		}),
		new Entry("1.4.67", new String[]{
			"Click GUI module boxes have 2px of space on the left and right."
		}),
		new Entry("1.4.66", new String[]{
			"Click GUI category and feature boxes are a little shorter. Features that are off use a darker transparent black than the column behind them."
		}),
		new Entry("1.4.65", new String[]{
			"Click GUI outlines are a half pixel. Feature boxes sit 1px in from the column sides, with 2px between them."
		}),
		new Entry("1.4.64", new String[]{
			"Click GUI accent fill is only inside a module box while that feature is on. Off features keep the black outline on the transparent panel."
		}),
		new Entry("1.4.63", new String[]{
			"Click GUI columns use a transparent black panel. Each feature is its own box: a black outline, transparent accent fill when it is on, 3px side padding, and 4px between boxes. Category headers have a 1px black outline."
		}),
		new Entry("1.4.62", new String[]{
			"Click GUI columns match the tight list layout. Headers and module names are centered, rows are one font step tall, and enabled rows use the accent color."
		}),
		new Entry("1.4.61", new String[]{
			"Right click Click GUI and pick Stray menu to switch back. Theme settings has the same Menu option."
		}),
		new Entry("1.4.60", new String[]{
			"Click GUI is a column menu. Left click toggles a feature, right click opens its settings, and you can drag a column by its header. Array list sits on the right, one color per feature. Both are on the Menus tab."
		}),
		new Entry("1.4.59", new String[]{
			"Pest cooldown reads the Garden pests tab widget. The 2 minute title, under that card, flashes when the cooldown counts down through 2:00."
		}),
		new Entry("1.4.58", new String[]{
			"No cursor reset keeps the pointer where it was when a chest menu is replaced by the next one. Unhook timeout on the Menus tab is how long that lasts after the previous menu closes."
		}),
		new Entry("1.4.57", new String[]{
			"Custom fog start and end now move the fog on Sodium, and Density 100% fills that span instead of leaving a faint tint."
		}),
		new Entry("1.4.56", new String[]{
			"Titanium ESP has an All areas toggle. It marks every titanium vein in range, with no commission and outside the named job zone."
		}),
		new Entry("1.4.55", new String[]{
			"Custom fog was invisible because a missing density saved as 0, and that value is the fog strength. It now starts at full strength. Drag Density down if you want it thinner."
		}),
		new Entry("1.4.54", new String[]{
			"Auto rogue sword swaps, right-clicks, and swaps back on three separate tick starts. The slot packet is sent once, so Grim no longer sees a duplicate slot change during the click."
		}),
		new Entry("1.4.53", new String[]{
			"/stray debug rogue skips the dungeon-start check. It swaps to a golden sword wherever you are until you turn the flag off."
		}),
		new Entry("1.4.52", new String[]{
			"/stray debug rogue makes Auto rogue sword swap to a golden sword instead of an item named rogue. Run it again to go back."
		}),
		new Entry("1.4.51", new String[]{
			"Auto rogue sword, off by default in Assist. Once Mort gives the dungeon map, it swaps to a hotbar item named rogue, right-clicks, and swaps back. It repeats 30 seconds after each click until you change world. The swap and click run on tick start, before movement."
		}),
		new Entry("1.4.50", new String[]{
			"/stray update schedules the update for the next launch and leaves the current jar in place. Auto close, next to Auto update, chooses whether that command closes Minecraft."
		}),
		new Entry("1.4.49", new String[]{
			"Version bump."
		}),
		new Entry("1.4.48", new String[]{
			"/stray update downloads the newest jar and closes Minecraft, whether Auto update is on or off. Launch again to load it."
		}),
		new Entry("1.4.47", new String[]{
			"Swap loadouts closes the loadouts menu after it equips the other slot."
		}),
		new Entry("1.4.46", new String[]{
			"Swap loadouts keeps the loadouts menu open after it equips the other slot."
		}),
		new Entry("1.4.45", new String[]{
			"A Swap loadouts bind toggles between two slots you pick under Loadouts menu. Press it in-game to equip the other one."
		}),
		new Entry("1.4.44", new String[]{
			"Shopping list has a /recipe and /bz option in Garden settings. Clicking an item runs the one you pick."
		}),
		new Entry("1.4.43", new String[]{
			"Crop milestone overlay reads Harvest/Total from the Crop Milestones chest and Garden tab percents, and draws on top of that menu."
		}),
		new Entry("1.4.42", new String[]{
			"Shopping list keeps the have/need count and puts a green C next to items you can craft."
		}),
		new Entry("1.4.41", new String[]{
			"Crop milestone overlay treats the chest as open only when the title is Crop Milestones."
		}),
		new Entry("1.4.40", new String[]{
			"Crop milestone overlay updates from the Crop Milestones chest. Hover a crop in that menu to switch the overlay to it."
		}),
		new Entry("1.4.39", new String[]{
			"Shopping list shows Craftable! in green when you can make the rest from items you already have."
		}),
		new Entry("1.4.38", new String[]{
			"Shopping list HUD no longer has a /recipe and /bz switch. Clicking an item always runs /recipe."
		}),
		new Entry("1.4.37", new String[]{
			"Crop milestone HUD reads the Crop Milestones chest and the Garden tab widget, then keeps counting from the held tool after you close the menu."
		}),
		new Entry("1.4.36", new String[]{
			"Raw mats can show remaining counts instead of the percentage. Percent is still there; switch Display on the overlay or in Overlay settings."
		}),
		new Entry("1.4.35", new String[]{
			"Shopping list has a /recipe and /bz switch on the overlay and in Garden settings. Click an item to run the selected command."
		}),
		new Entry("1.4.34", new String[]{
			"Visitor shopping list keeps offers from NPCs whose tab name has NEW!, like Spaceman. Opening the GUI no longer loses the items after the name is tagged new."
		}),
		new Entry("1.4.33", new String[]{
			"Account switcher paints the selected row green when that account is logged in and red if sign-in failed."
		}),
		new Entry("1.4.32", new String[]{
			"Account switcher: double-click a row to sign in. Star an account to pin it at the top of the list."
		}),
		new Entry("1.4.31", new String[]{
			"Jacob contest HUD shows how far you are over or under your current medal and an ETA for the next one, from live tab cutoffs and your crop rate."
		}),
		new Entry("1.4.30", new String[]{
			"Composter HUD keeps the Organic/Fuel cap from the machine GUI after you close it. Tab and old upgrade levels no longer snap 220k back to 160k."
		}),
		new Entry("1.4.29", new String[]{
			"Lobby ping markers use the menu accent color and sit a bit smaller on the look-at point."
		}),
		new Entry("1.4.28", new String[]{
			"Lobby pings look like Rainbow Six: a yellow diamond on the exact spot you are aiming at, a downward chevron, and distance. No more block box, beam, or camera tracer."
		}),
		new Entry("1.4.27", new String[]{
			"/irc users shows how many Stray users are on the live socket."
		}),
		new Entry("1.4.26", new String[]{
			"Lobby pings mark the block you are looking at, like Rainbow Six. Aim at your ping and press the bind again to clear it, or wait 30 seconds for it to despawn."
		}),
		new Entry("1.4.25", new String[]{
			"Lobby pings work on every server and in singleplayer. Hypixel still groups by lobby id; other servers use the address; a local world keeps its own marks even if the live socket is down."
		}),
		new Entry("1.4.24", new String[]{
			"Lobby pings read Hypixel's tab Server widget (including the padded two-line form) and /locraw, so /st ping works while Status already shows Hypixel and Skyblock."
		}),
		new Entry("1.4.23", new String[]{
			"Global IRC and lobby pings on stray.gay. /irc talks to every Stray user. /st ping (or the Lobby ping bind) marks a spot in your Hypixel lobby that other Stray users there can see."
		}),
		new Entry("1.4.22", new String[]{
			"Composter overlay uses 20k Organic Matter Cap per level (40k base) and 30k Fuel Cap per level (100k base). Opening upgrades no longer inflates the organic max."
		}),
		new Entry("1.4.21", new String[]{
			"Cleaner NPC chat turns [NPC] Name: message into [Name] message. Yellow Hypixel brackets stay, and the NPC name keeps its color. Off by default in Menus."
		}),
		new Entry("1.4.20", new String[]{
			"Metal Detector HUD no longer crashes when treasure predictions update while the overlay is drawing."
		}),
		new Entry("1.4.19", new String[]{
			"Command shortcuts register as normal client commands. Aliases are not red in chat and no longer appear in unrelated suggestion lists."
		}),
		new Entry("1.4.18", new String[]{
			"Music HUD layouts: Card, Compact, Poster, and Dock. Cycle them in Music settings.",
			"/st rawmats sb:mithril_plate 2 tracks materials for two crafts, not one."
		}),
		new Entry("1.4.17", new String[]{
			"Auto DNA clicks each swap pair once. Slot updates no longer reset the first click, so it does not hammer the same DNA strand."
		}),
		new Entry("1.4.16", new String[]{
			"Auto DNA treats Crop Analyzer titles as the mutation name plus DNA, like Ashwreath DNA, including the open-screen packet title."
		}),
		new Entry("1.4.15", new String[]{
			"Auto DNA recognizes Greenhouse menus titled (mutation) DNA, waits for the board to fill, and clicks the next swap."
		}),
		new Entry("1.4.14", new String[]{
			"Opening a sack caches its Stored counts for the visitor shopping list. You don't need Raw Mats running, and it still doesn't fetch sacks from the API."
		}),
		new Entry("1.4.13", new String[]{
			"Vanilla HUD style is SkyHanni-like text only: no panel, gold titles, and shadowed Minecraft text. Stray still uses the glass panels."
		}),
		new Entry("1.4.12", new String[]{
			"Theme has a HUD style switch. Stray keeps the current glass panels; Vanilla uses Minecraft tooltip chrome, gold titles, and shadowed text."
		}),
		new Entry("1.4.11", new String[]{
			"Garden visitor HUD lists each visitor with crop previews next to the name. Shopping list drops visitor names and shows a /recipe hover. Farming overlays use the panel instead of leaving empty rows."
		}),
		new Entry("1.4.10", new String[]{
			"Profile viewer Collections are grouped by Farming, Mining, Combat, Foraging, Fishing, and Rift. Maxed collections use gold text."
		}),
		new Entry("1.4.9", new String[]{
			"Profile viewer Collections no longer overlap the search bar and profile chips while scrolling."
		}),
		new Entry("1.4.8", new String[]{
			"Profile viewer Collections replaces the Farm tab. It lists Skyblock collection counts instead of Garden milestones."
		}),
		new Entry("1.4.7", new String[]{
			"Profile viewer skulls are the 3D head item again instead of a flat face."
		}),
		new Entry("1.4.6", new String[]{
			"Profile viewer other-player skins apply again, networth comes from SkyHelper after the window opens, and skulls sit on the face texture instead of a shifted 3D head."
		}),
		new Entry("1.4.5", new String[]{
			"Profile viewer uses the same cached Hypixel API as skyblock-pv, so a first-time /pv gets stats and bags from one request instead of waiting on Soopy."
		}),
		new Entry("1.4.4", new String[]{
			"Profile viewer opens a new name from Soopy first. The Hypixel dump is not started until stats are on screen, so a first-time /pv is not starved by inventory download."
		}),
		new Entry("1.4.3", new String[]{
			"Profile viewer keeps the last lookup for ten minutes and never waits on the Hypixel dump before opening. A later Soopy miss no longer hangs on Loading."
		}),
		new Entry("1.4.2", new String[]{
			"Profile viewer opens from Soopy instead of waiting on the Hypixel dump. Inventory, Ender Chest, and backpacks still load, but they fill in after the rest of the window is up."
		}),
		new Entry("1.4.1", new String[]{
			"Visitor shopping list uses SkyHanni's tab and NPC detection. It shows how many you have, including sacks you've opened, with no price. Click an item to run /recipe."
		}),
		new Entry("1.4.0", new String[]{
			"1.4.0. Garden overlays: next contest, visitors, hoe level, crop milestone, and shopping list."
		}),
		new Entry("1.3.54", new String[]{
			"Garden overlays: next Jacob contest, visitor timer, hoe level, crop milestone, and visitor shopping list. Off by default on the Garden tab; drag them in the HUD editor."
		}),
		new Entry("1.3.53", new String[]{
			"Butterfly wings sit on the upper back instead of around the head."
		}),
		new Entry("1.3.52", new String[]{
			"Butterfly wings are smaller and painted with veins, a bright upper sheen, and spots on the lower lobe."
		}),
		new Entry("1.3.51", new String[]{
			"Butterfly wings. The shop desk can grant a Morpho-style pair traced from the reference: two lobes per side, pixel cutout, tinted to the desk color."
		}),
		new Entry("1.3.50", new String[]{
			"Wings are no longer upside down. The long primaries sit at the top; the short coverts hang at the bottom."
		}),
		new Entry("1.3.49", new String[]{
			"Every wing style is longest at the top, not the middle. Smaller coverts sit between the primaries."
		}),
		new Entry("1.3.48", new String[]{
			"Wing feathers lengthen toward the top. The bottom coverts are short; the top primaries are the longest."
		}),
		new Entry("1.3.47", new String[]{
			"The right wing is no longer a blunt rectangle: both sides share the same feather mesh, mirrored in the pose. Tapping W no longer twitches the flap."
		}),
		new Entry("1.3.46", new String[]{
			"Wings sweep behind the back on both sides and are lit the same left and right. The left wing was folding into the chest."
		}),
		new Entry("1.3.45", new String[]{
			"Wings cosmetic. The shop desk can give a player Angel, Demon, Fairy, or Phoenix wings in any color; every Stray user sees them flap on the player's back."
		}),
		new Entry("1.3.44", new String[]{
			"The menu head is clipped to a circle in the shader. No more square corners showing through the pane."
		}),
		new Entry("1.3.43", new String[]{
			"/stray path <x> <y> <z> walks you there. A* over walkable blocks with jumps and drops, straightened waypoints, and a spring-damped look that overshoots and settles like a mouse. Movement is keys only. /stray path stop cancels."
		}),
		new Entry("1.3.42", new String[]{
			"The title screen marble stays still. The drifting backdrop and fade-in are gone."
		}),
		new Entry("1.3.41", new String[]{
			"Picture in picture no longer draws a title bar over the capture."
		}),
		new Entry("1.3.40", new String[]{
			"Picture in picture no longer swaps red and blue."
		}),
		new Entry("1.3.39", new String[]{
			"Picture in picture captures at 60 FPS. The grab reuses GDI buffers and no longer stalls on a 20ms sleep cap."
		}),
		new Entry("1.3.38", new String[]{
			"Picture in picture on the HUD tab. Pick a desktop window; capture runs off-thread at a low FPS so the game stay smooth. Move it in the HUD editor."
		}),
		new Entry("1.3.37", new String[]{
			"Compact stash chat also eats the blank spacer Hypixel sends above the pickup line."
		}),
		new Entry("1.3.36", new String[]{
			"Chat no longer draws the server/system tag bar next to messages."
		}),
		new Entry("1.3.35", new String[]{
			"Compact stash chat drops the blank lines around pickup spam, and the click label is PICK UP."
		}),
		new Entry("1.3.34", new String[]{
			"Compact stash chat folds Hypixel pickup spam into one line. Click still runs the original stash pickup. Off by default in Menus."
		}),
		new Entry("1.3.33", new String[]{
			"Chat peek in Keys. Hold the bind to show the focused chat history without opening the box; the wheel scrolls while it is down."
		}),
		new Entry("1.3.32", new String[]{
			"Movement rings are marked WORK IN PROGRESS / DO NOT USE."
		}),
		new Entry("1.3.31", new String[]{
			"Movement ring replay no longer teleports or writes motion on servers, so Grim Simulation/SprintE stops from the tape. Position lock is singleplayer-only. Tiny rings also count if your hitbox overlaps them."
		}),
		new Entry("1.3.30", new String[]{
			"Movement ring replay now follows the recorded position every tick, not just keys. Re-record a ring once; after that the path matches the tape."
		}),
		new Entry("1.3.29", new String[]{
			"Movement ring replay snaps you to the recorded start and clears leftover speed before the tape runs, so walk-in no longer starts from a random edge."
		}),
		new Entry("1.3.28", new String[]{
			"Movement rings only start replay when you are on the ground. Jumping through one stays armed until you land."
		}),
		new Entry("1.3.27", new String[]{
			"Movement rings can be as small as 0.1m. /stray move 0.1 plants a tight stand-in so walk-in replay starts more consistently."
		}),
		new Entry("1.3.26", new String[]{
			"Movement ring replay look is back on the smooth tape clock. WASD follows that same clock so keys and camera stay together without delaying the turns."
		}),
		new Entry("1.3.25", new String[]{
			"Movement ring replay releases WASD on the same tick as the recording. Look no longer runs a tick ahead of the keys, and healthy ~20 TPS no longer adds extra hold from measurement noise."
		}),
		new Entry("1.3.24", new String[]{
			"Movement ring replay look lerps between recorded poses every display frame, including 120 FPS, instead of easing to a stop on each tick."
		}),
		new Entry("1.3.23", new String[]{
			"Movement ring camera samples the recorded look every render frame instead of once per tick, so turns stay 1:1 without 20 Hz faceting."
		}),
		new Entry("1.3.22", new String[]{
			"Movement ring replay look is a monotone cubic through every recorded sample. It stays 1:1 at each tick and only curves between them, with no lag or overshoot."
		}),
		new Entry("1.3.21", new String[]{
			"Movement ring replay look follows the recorded yaw and pitch again. Extra smoothing was lagging behind the tape."
		}),
		new Entry("1.3.20", new String[]{
			"Movement rings have an Aim speed slider for the turn onto the recording's first look.",
			"Singleplayer AOTV sim: a diamond shovel right-click teleports 8 blocks onto the block center. Sneak right-click etherwarps onto the aimed block up to 72 blocks if you fit. Off on servers."
		}),
		new Entry("1.3.19", new String[]{
			"Movement ring replay shows Playing Recording in the accent color above the crosshair. Camera turns follow the tape more smoothly."
		}),
		new Entry("1.3.18", new String[]{
			"Movement ring replay turns to the recording's first look before it starts walking, and camera turns are interpolated so they don't snap tick to tick."
		}),
		new Entry("1.3.17", new String[]{
			"Movement recorder rings. /stray move 2 plants a ring; stand in it, press the record key to capture look, WASD, clicks, and hotbar, press again to save. Walking in plays it back. Record and replay follow server TPS, so lag stretches the tape instead of running ahead."
		}),
		new Entry("1.3.16", new String[]{
			"Prism import only retries Session accounts and adds names that are not already saved. Microsoft entries are left alone."
		}),
		new Entry("1.3.15", new String[]{
			"Command shortcuts autocomplete in chat. Tab and the suggestion list include your aliases while you type the first word."
		}),
		new Entry("1.3.14", new String[]{
			"Command shortcuts in Keys. Add aliases in the Edit menu, and Pass arguments keeps extra chat words on the expanded command."
		}),
		new Entry("1.3.13", new String[]{
			"Chest menus skip black stained glass panes. The filler items no longer cover the glass; those slots stay empty and translucent."
		}),
		new Entry("1.3.12", new String[]{
			"The title screen drops Realms. Accounts sits in that slot under Multiplayer."
		}),
		new Entry("1.3.11", new String[]{
			"Prism import matches each account's Microsoft app id. Tokens from the official launcher were being refreshed as Prism's app, which Microsoft rejects."
		}),
		new Entry("1.3.10", new String[]{
			"Prism import was dropping most accounts. It now refreshes against Microsoft consumers, retries rate limits, and keeps Prism's Minecraft token if refresh fails."
		}),
		new Entry("1.3.9", new String[]{
			"Accounts can import every Microsoft account Prism has saved. Prism reads accounts.json next to the instance or from the usual Prism data folder."
		}),
		new Entry("1.3.8", new String[]{
			"Accounts has space under Switch/Remove. Restore and login status sits under the title instead of on the buttons."
		}),
		new Entry("1.3.7", new String[]{
			"Title Accounts manager. Microsoft device-code login, saved accounts, session tokens, and switch without leaving the menu."
		}),
		new Entry("1.3.6", new String[]{
			"/stray farmkeys turns off when you change worlds, restoring Attack/Destroy, Jump, and sensitivity."
		}),
		new Entry("1.3.5", new String[]{
			"Jacob contest HUD only shows while Jacob's Contest is on the scoreboard, not from the tab widget alone."
		}),
		new Entry("1.3.3", new String[]{
			"The title marble actually drifts now. The last build warped in a shader that never got the clock, so it looked still."
		}),
		new Entry("1.3.2", new String[]{
			"The title marble slowly flows. Accent tint stays, and the surface keeps a small liquid warp."
		}),
		new Entry("1.3.1", new String[]{
			"The title screen uses the liquid marble backdrop. It tints to the accent color instead of staying pink."
		}),
		new Entry("1.3.0", new String[]{
			"Version numbering rolls over every 100 patches. 1.2.320 is now 1.3.0; the next hundred lands on 1.4.0."
		}),
		new Entry("1.2.320", new String[]{
			"Optional accent outlines. Theme can paint GUI and HUD panel rims in the accent color. Off by default."
		}),
		new Entry("1.2.319", new String[]{
			"Optional backwards-walk rotation from Animatium. Bodies turn sideways when walking back, like 1.11. Off by default under Camera."
		}),
		new Entry("1.2.318", new String[]{
			"Fixed the launch crash from 1.8 skull hold. 26.1.2 still calls renderArmWithItem, not 26.2's submitArmWithItem."
		}),
		new Entry("1.2.317", new String[]{
			"Optional 1.8 skull hold. First-person heads use Animatium's 1.8 pose. Off by default under Camera."
		}),
		new Entry("1.2.316", new String[]{
			"HUD render time trimmed. Composter, effects, boss bar, held item, and scoreboard text is formatted once per tick instead of every frame.",
			"Motion blur skips its velocity passes while the camera is still. Command rings are culled past 96 blocks and use fewer segments far away."
		}),
		new Entry("1.2.315", new String[]{
			"Themed chat lines pop off instead of fading. Vanilla's fade was still showing after the glass dropped the row."
		}),
		new Entry("1.2.314", new String[]{
			"Themed chat drops a fading line in a few ticks. The glass no longer holds the row through vanilla's long fade."
		}),
		new Entry("1.2.313", new String[]{
			"Themed chat uses LiquidBounce-style slide-in. A single message keeps a real outline instead of a crushed ring."
		}),
		new Entry("1.2.312", new String[]{
			"Themed chat glass fades with the messages instead of lingering. Command usage sits above the input, and typed text sits a bit lower in the bar."
		}),
		new Entry("1.2.311", new String[]{
			"Themed chat no longer crashes when HUD chat draws. Keep only one Stray jar in mods."
		}),
		new Entry("1.2.310", new String[]{
			"Themed chat types inside the glass input. The vanilla field was sitting through the bottom of the box."
		}),
		new Entry("1.2.309", new String[]{
			"Themed chat slides new messages up and eases fading ones out with the glass, instead of popping in and vanishing."
		}),
		new Entry("1.2.308", new String[]{
			"Themed chat while the screen is closed uses Theme frost. The slider at 0 leaves it clear; turning it up blurs the world under incoming messages."
		}),
		new Entry("1.2.307", new String[]{
			"Themed chat outline is accent. The scrollbar is gone; mouse wheel still scrolls."
		}),
		new Entry("1.2.306", new String[]{
			"Themed chat covers incoming HUD messages and uses a lighter glass while chat is closed. It was sizing the pane from the oldest lines, so new messages often had no chrome."
		}),
		new Entry("1.2.305", new String[]{
			"Themed chat hides vanilla's black message bars. Those fills happen in a chat lambda, so the old skip never ran."
		}),
		new Entry("1.2.304", new String[]{
			"Mage beam starts a new volley on each left-click, so a quick shot on the next mob still plays. Hypixel's duplicate packet is ignored only for that same click."
		}),
		new Entry("1.2.303", new String[]{
			"Mage beam hits use the full spark line, so a beam through a mob is not a coin flip. One left-click still plays once; a later shot on the same mob can play again."
		}),
		new Entry("1.2.302", new String[]{
			"Mage beam still plays once per left-click. A second shot on the same high-HP mob plays again."
		}),
		new Entry("1.2.301", new String[]{
			"Mage beam scores each spark segment once against living mobs, so extra sparks and nametag entities no longer play three more hits after the first."
		}),
		new Entry("1.2.300", new String[]{
			"Mage beam ignores firework sparks that fall off the line, so those no longer count as a second hit."
		}),
		new Entry("1.2.299", new String[]{
			"Mage beam hits use a larger mob box, so a beam that clips the model still counts."
		}),
		new Entry("1.2.298", new String[]{
			"Mage beam hits chain sparks across a few ticks and ignore Hypixel's duplicate send, so a line through a mob hitbox actually registers."
		}),
		new Entry("1.2.297", new String[]{
			"Mage beam hits follow Hypixel's firework chain (~0.5 apart, often sent twice) instead of look direction. The spark line through a mob hitbox counts; sheep still do not."
		}),
		new Entry("1.2.296", new String[]{
			"Mage beam hits freeze aim on the click, test the real hitbox, and no longer wait for attack-speed delay, so a beam through a mob is consistent."
		}),
		new Entry("1.2.295", new String[]{
			"Mage beam hits use the firework line against the mob box again, so a direct hit registers even when sparks skip the model. Sheep are ignored."
		}),
		new Entry("1.2.294", new String[]{
			"Mage beam hitsound only fires when a firework spark is on the mob, not when the beam merely passes nearby."
		}),
		new Entry("1.2.293", new String[]{
			"Hitsound Mage beam (off by default) treats dungeon staff firework sparks as hits. Mobs in or at the end of your left-click beam play the sound and hitmarker."
		}),
		new Entry("1.2.292", new String[]{
			"Themed chat (off by default, Misc → Menus) puts chat on Stray glass instead of vanilla black bars, and the input row matches when chat is open."
		}),
		new Entry("1.2.291", new String[]{
			"Launch always asks stray.gay for a newer jar after config loads. PreLaunch no longer pretends it already checked when it never hit the network."
		}),
		new Entry("1.2.290", new String[]{
			"Auto-update always checks stray.gay on launch when the toggle is on, even if Fabric does not expose a .jar origin. The log says when it is off."
		}),
		new Entry("1.2.289", new String[]{
			"Auto-update checks for a new jar while the game is open, not only at launch. A jar already sitting in mods is kept instead of being swept."
		}),
		new Entry("1.2.288", new String[]{
			"Themed GUI slots use cheap wells again. Rounded corners on every slot were dropping FPS from hundreds to ~100."
		}),
		new Entry("1.2.287", new String[]{
			"Themed GUI slots are inset rounded wells like the rest of Stray, with a gap of glass between them and an accent outline on hover."
		}),
		new Entry("1.2.286", new String[]{
			"Themed GUI panes are a bit tighter around chests and inventories."
		}),
		new Entry("1.2.285", new String[]{
			"Themed GUIs grow the pane around the vanilla layout so rounded corners miss the helmet slot. The player stays where Minecraft puts it."
		}),
		new Entry("1.2.284", new String[]{
			"Themed inventory player is larger and sits clear of the helmet slot. The pane outline is one gray instead of a mixed rim."
		}),
		new Entry("1.2.283", new String[]{
			"Themed GUIs skip the vanilla inventory texture so corners stay clean, frost the pane, and keep the 3D player in survival inventory."
		}),
		new Entry("1.2.282", new String[]{
			"Themed GUIs (off by default, Misc → Menus) restyles chests and inventories to Stray. Hovered slots outline in accent instead of the vanilla white overlay."
		}),
		new Entry("1.2.281", new String[]{
			"Slot keybinds sit under Loadouts menu and Wardrobe menu on the Menus tab."
		}),
		new Entry("1.2.280", new String[]{
			"Loadout and wardrobe slots can use custom keys. Defaults stay 1-9; remap them under each menu on Misc → Menus."
		}),
		new Entry("1.2.279", new String[]{
			"Skill progress HUD starts with the action-bar gain (+9.2), then the skill item and current/needed XP, and stays on while enabled."
		}),
		new Entry("1.2.278", new String[]{
			"Skill progress HUD reads the live action bar, including percent pings like +9.2 Farming (22.49%), and turns them into current/needed XP from the wiki tables."
		}),
		new Entry("1.2.277", new String[]{
			"Overlay Skill progress reads XP from the action bar and shows the skill item plus current/needed XP (hoe for Farming, sword for Combat, and so on)."
		}),
		new Entry("1.2.276", new String[]{
			"Paths, block marks, and command rings save per Skyblock island. Hub setups come back when you warp home; Hollows stays in the Hollows."
		}),
		new Entry("1.2.275", new String[]{
			"Command rings, path recorder, and block marks live under Misc → Tools."
		}),
		new Entry("1.2.274", new String[]{
			"Command rings have a translucent fill so the disk is easy to see, a bit stronger when you are standing in it."
		}),
		new Entry("1.2.273", new String[]{
			"Command rings: /stray cmd \"warp hub\" 2 plants a ring at your feet. Walk in to run the command once; leave and re-enter to run it again. Assist tab toggle."
		}),
		new Entry("1.2.272", new String[]{
			"Dungeon health bars move as hologram HP drops. Plates are often 2.1M❤ with no max, so the bar used to stay full; it now tracks the highest HP seen on that mob."
		}),
		new Entry("1.2.271", new String[]{
			"Health bars show on dungeon star mobs. Those mobs have 0 client HP, so the old dead check hid the bar even when the hologram had a reading."
		}),
		new Entry("1.2.270", new String[]{
			"Nick steal matches chat level and rank tags by bracket structure instead of exact colors, and logs any line it could not match to latest.log."
		}),
		new Entry("1.2.269", new String[]{
			"Nametag backgrounds size to the stolen or nicked name. Width was measured on the real name before the text swap, so the box stayed as wide as your real username."
		}),
		new Entry("1.2.268", new String[]{
			"Nick steal rank and level tags tolerate Hypixel's resets and repeated colors between chat segments. /st steal debug prints the last chat line with your name so odd formats can be reported."
		}),
		new Entry("1.2.267", new String[]{
			"Nick steal: type a username in the Nick card (or /st steal <name>) to wear their skin, cape, name, Hypixel rank, and Skyblock level. Chat, tab, and nametags swap the level and rank tags so the rank color follows. /st steal off stops."
		}),
		new Entry("1.2.266", new String[]{
			"Metal detector uses SoopyV2's solver: lock the quartz-stair / barrier origin, then match TREASURE distance to the known chest offsets while you stand still."
		}),
		new Entry("1.2.265", new String[]{
			"Health bars use the same grown 2D box height as ESP, so the bar matches the outline instead of sitting on the collision hitbox."
		}),
		new Entry("1.2.264", new String[]{
			"Raw Mats treats [Sacks] +N, −N compact lines as a craft, not new loot. Enchanted coal from a Mining Sack no longer jumps the bar past Stored."
		}),
		new Entry("1.2.263", new String[]{
			"Raw Mats no longer double-counts [Sacks] Last 2s batches. Compacting applies both hover + and - (coal out, enchanted in) and skips the +N items summary."
		}),
		new Entry("1.2.262", new String[]{
			"Raw Mats reads the [Sacks] hover: +345 Coal (Mining Sack, …). The chat line is only +N items, so the old parser skipped it."
		}),
		new Entry("1.2.261", new String[]{
			"Raw Mats reads Stored: 171/20.2k from an open sack, so compacting coal into Enchanted Coal updates the bar. Sack chat also matches Sacks » lines."
		}),
		new Entry("1.2.260", new String[]{
			"2D box ESP is a bit wider and taller so the outline sits around the player or mob instead of inside the model."
		}),
		new Entry("1.2.259", new String[]{
			"Raw Mats updates sack counts live from [Sacks] chat. Items that skip the inventory are added as soon as Hypixel announces them."
		}),
		new Entry("1.2.258", new String[]{
			"Raw Mats counts sacks from the same Skyblock profile API as Ender Chest and backpacks. Opening a sack still updates the snapshot if you pull items out."
		}),
		new Entry("1.2.257", new String[]{
			"Ambience Snowy now draws snow. The old extract hook zeroed rain intensity, so the weather renderer skipped snow columns too."
		}),
		new Entry("1.2.256", new String[]{
			"Ambience no longer crashes on 26.1.2. Time uses the new client clock, and snow/rain hooks the weather renderer that actually exists."
		}),
		new Entry("1.2.255", new String[]{
			"World has an Ambience pill for client weather and time: sunny, rain, snow, thunder, and clock presets, plus a precipitation gradient."
		}),
		new Entry("1.2.254", new String[]{
			"Jacob contest HUD remaining time comes from the scoreboard (Melon Slice 15m36s), which keeps seconds for the whole 20-minute contest."
		}),
		new Entry("1.2.253", new String[]{
			"Turning a feature off hides its settings and shrinks the card to the title pill."
		}),
		new Entry("1.2.252", new String[]{
			"Mobs and Stars have their own Shader cards now, same controls as Players. Star glow no longer stacks Color on top of Highlight bats."
		}),
		new Entry("1.2.251", new String[]{
			"Visuals are split into Players, Mobs, and Stars. Each tab has its own Glow, Nametags, Health bar, and 2D box. The mob list stays on Mobs."
		}),
		new Entry("1.2.250", new String[]{
			"Health bars have a Width slider, 1 to 6, next to Range on the ESP tab."
		}),
		new Entry("1.2.249", new String[]{
			"2D box ESP Line is real screen pixels. 1 no longer draws as a fat GUI-scale strip, so far boxes stay thin."
		}),
		new Entry("1.2.248", new String[]{
			"2D box ESP corners are no longer brighter than the sides. The four outline strips used to overlap, so alpha stacked at each corner."
		}),
		new Entry("1.2.247", new String[]{
			"Auto-update skips a download that is not the version it asked for and tries the next mirror, so a stale shop jar cannot block an update."
		}),
		new Entry("1.2.246", new String[]{
			"Health bars and 2D box ESP keep the smoother subpixel outlines they had while the click GUI was open, instead of snapping to the GUI pixel grid in-game."
		}),
		new Entry("1.2.245", new String[]{
			"2D box ESP has a Line slider for outline width, 1 to 6 pixels."
		}),
		new Entry("1.2.244", new String[]{
			"2D box ESP uses the same screen-space scaling as the health bar, so the outline hugs the mob the same way. Players, through walls, range, fill, and color are on the ESP tab."
		}),
		new Entry("1.2.243", new String[]{
			"Health bars have Full and Empty color pickers. The fill lerps between them as HP drops, on both Stray and CS:GO styles."
		}),
		new Entry("1.2.242", new String[]{
			"Health bar has a CS:GO style: square corners and an opaque black track. Style is on the Health bar card; Stray stays the rounded one."
		}),
		new Entry("1.2.241", new String[]{
			"Auto-update reads every version mirror and keeps the newest one, and it no longer treats the first cached latest.json as gospel. That is why 1.2.240 sat on GitHub while the launcher still said 1.2.239 was current."
		}),
		new Entry("1.2.240", new String[]{
			"CH structure scanner ignores the Nucleus. Bedrock and stone in the core were matching temple/city/queen sequences and dragging every waypoint into the middle. Marks already snapped there are dropped so they can be found again."
		}),
		new Entry("1.2.239", new String[]{
			"CH structure scanner is the Odin WorldScanner now: it matches the confirmed vertical block sequences on each loaded chunk and snaps the waypoint with that structure's offset (temple, Divan, city, queen, king, Bal, Corleone, Odawa, Xalx, Pete, key-guardian spots, dragon nest, fairy grotto)."
		}),
		new Entry("1.2.238", new String[]{
			"CH waypoints scan loaded chunks and NPC names and move a mark onto the real structure when the first coordinate was only an entrance, a compass guess, or a shared spot. Scan structures is on with waypoints; a lock stops the websocket from pulling a snapped mark back."
		}),
		new Entry("1.2.237", new String[]{
			"Metal detector uses the NotEnoughUpdates solver now: stand still for two matching TREASURE readings, search y 65-75, then narrow with later spots and the known chest list once you walk up to a Keeper. The old quartz-stair offset list was guessing the wrong blocks."
		}),
		new Entry("1.2.236", new String[]{
			"Paths: record where you walk and draw it as a line in the world. Recordings save per island (Crystal Hollows routes never show in the Hub), each one can be shown or hidden, and there is a Record key. /stray path start|stop|list|rename|delete|toggle|showall|hideall.",
			"Nucleus alerts: a title and ping when an Automaton part or a Divan scavenged tool lands in your inventory, and a level-up chime when you hold all six parts or all four tools.",
			"Block marks: look at a mark and press Enter (rebindable) to give it a name and an item icon. Tracers start just in front of the camera so they no longer jitter or clip at the crosshair."
		}),
		new Entry("1.2.235", new String[]{
			"Block marks: with the toggle on, middle-click any block to mark it. Marks draw through walls with a distance tag and an optional tracer; middle-click again to drop one. Clear button and color in the ESP tab. Marks reset when you change worlds."
		}),
		new Entry("1.2.234", new String[]{
			"Metal detector predictions read Hypixel's TREASURE action-bar packet again. The old chat hook never saw that line, so the waypoint never appeared. It also keeps solving if you are in the Hollows with the detector out."
		}),
		new Entry("1.2.233", new String[]{
			"Storage preview actually shows on hover in /storage. It reads the Ender Chest / backpack name on the slot, caches the page while it is open, and no longer waits for Shift. If you have not opened that page yet it says so instead of doing nothing."
		}),
		new Entry("1.2.232", new String[]{
			"Storage preview: open an Ender Chest page or backpack once, then hover it in /storage and hold Shift to see the last contents. Uses Stray HUD chrome instead of the vanilla chest texture. Optional Preview needs Shift toggle."
		}),
		new Entry("1.2.231", new String[]{
			"Auto Superpairs has a Skip Guardian pet toggle. Guardian pets rank just under Titanic bottles when not skipped."
		}),
		new Entry("1.2.230", new String[]{
			"Auto Superpairs has Skip books, Skip Titanic, Skip XP dyes, and Skip bottles toggles. Skipped rewards are never paired, so no clicks go to them, and exploring prefers cards you still want."
		}),
		new Entry("1.2.229", new String[]{
			"Auto experiments has a Superpairs toggle. It flips unknown cards, remembers every reveal, and pairs a card the moment its twin shows up. Enchanted books first (higher tier wins), then Titanic bottles, then the biggest Enchanting XP dye. Same click delay and delay variety as the other experiments. Off by default."
		}),
		new Entry("1.2.228", new String[]{
			"End sky no longer pulses. The black hole frame cross-fade is an exact linear mix now instead of alpha-blending one frame over the other, which brightened the glow every few ticks."
		}),
		new Entry("1.2.227", new String[]{
			"Auto-update accepts jars up to 96 MB. The 12 MB cap silently rejected the texture-sized 1.2.225+ jars, which is why 1.2.226 never installed. It also logs why a download was rejected."
		}),
		new Entry("1.2.226", new String[]{
			"Fixes the crash on first End sky frame in 1.2.225 (sky textures were uploaded inside an open render pass)."
		}),
		new Entry("1.2.225", new String[]{
			"End sky is pure textures now: six pre-rendered 1024px sky faces plus eight 1536px black hole frames that cross-fade for the disk motion. No custom shader runs at all, so it costs the same as any skybox."
		}),
		new Entry("1.2.224", new String[]{
			"End sky is an animated sky texture now: the galaxy and Gargantua bake into six 1280px faces, only the faces the black hole touches re-bake every few frames, and each frame just draws six textured quads. Full resolution, near-zero per-frame cost."
		}),
		new Entry("1.2.223", new String[]{
			"End sky is much cheaper: it renders at half resolution and upscales, uses fewer noise octaves, and skips the geodesic march for rays that miss the disk. Gargantua is twice as big again with more bloom that just kisses the rim of the shadow."
		}),
		new Entry("1.2.222", new String[]{
			"The lensing around the End sky black hole eases in smoothly instead of starting at a visible circle."
		}),
		new Entry("1.2.221", new String[]{
			"End sky Gargantua is about twice as big and runs warmer orange. The sky fills in with teal and magenta nebula clouds, denser stars, a few giant stars, a distant galaxy, and a shaded planet with a moon."
		}),
		new Entry("1.2.220", new String[]{
			"End sky Gargantua is rebuilt with a real geodesic ray march: pitch-black shadow, disk wrapped over and under the hole, Doppler-bright left side, and heavy movie-style bloom."
		}),
		new Entry("1.2.219", new String[]{
			"The End sky black hole stays high in the sky and no longer smears extra rings across the horizon."
		}),
		new Entry("1.2.218", new String[]{
			"The End sky black hole is Gargantua-style: edge-on disk, white-hot inner ring, Doppler glow, and the far side bent over the top."
		}),
		new Entry("1.2.217", new String[]{
			"End sky has a black hole in the galaxy band: event horizon, photon ring, and a spinning accretion disk that lenses the stars around it."
		}),
		new Entry("1.2.216", new String[]{
			"End sky galaxy is a real nebula and starfield shader now, not stretched GUI circles."
		}),
		new Entry("1.2.215", new String[]{
			"End sky now paints its own stars and galaxy clouds. Vanilla star overlay was invisible on the End texture."
		}),
		new Entry("1.2.214", new String[]{
			"End sky has a slow-spinning starfield over the panorama."
		}),
		new Entry("1.2.213", new String[]{
			"Skybox has an End sky toggle that swaps in the End panorama. Color and Strength tint that texture instead of covering it."
		}),
		new Entry("1.2.212", new String[]{
			"Skyblock health bars read HP from the hologram armor stand inside the mob. No health in that name means no bar. Menu scroll no longer sticks to the Mobs list after you leave that tab."
		}),
		new Entry("1.2.211", new String[]{
			"Health bar thickness scales with the mob's on-screen height so it stays slim at range."
		}),
		new Entry("1.2.210", new String[]{
			"Health bar color is a saturated green at full and a normal red when low."
		}),
		new Entry("1.2.209", new String[]{
			"Health bars match the mob's on-screen height and sit beside the hitbox, not on the body."
		}),
		new Entry("1.2.208", new String[]{
			"Visuals has a Health bar for mobs. It sits left or right of the entity, eases as health changes, and turns yellow then red as they drop. Players is a separate toggle. Size uses the same distance scale as nametags."
		}),
		new Entry("1.2.207", new String[]{
			"Jacob contest HUD shows for the whole 20-minute contest. Tab times like 19m (no seconds) used to be ignored until the last 6 minutes."
		}),
		new Entry("1.2.206", new String[]{
			"Player fill is Player shader. Shader star mobs lives with it, not under Glow. Held item and Player shader have a Silhouette toggle for the outline."
		}),
		new Entry("1.2.205", new String[]{
			"Inventory HUD has Minimal (no INVENTORY title or top padding) and Blur toggles for the frosted panel."
		}),
		new Entry("1.2.204", new String[]{
			"The click GUI sorts features into clearer tabs and sections: Atmosphere/Camera, Visuals ESP/Players/Mobs, Combat Hitsound/Assist, HUD Widgets/Media/Vanilla, Mining Dwarven/Hollows/Nodes, Farming HUD/Garden/DNA, and Misc Menus/Keys/Status."
		}),
		new Entry("1.2.203", new String[]{
			"When a newer GitHub release is out, an update card slides in at the bottom-right. It slides away on its own, or as soon as you click it. Update notify stays on by default."
		}),
		new Entry("1.2.202", new String[]{
			"The Crystal Hollows map is just the map: no title, no padding, and the vanilla map player arrow. Motion blur no longer crashes when you turn it on (it was mapping a GPU buffer that is not writable)."
		}),
		new Entry("1.2.201", new String[]{
			"Menus Disabled potions highlights slots with DISABLED in lore in Toggle Potion Effects. Lore is read only when that slot updates."
		}),
		new Entry("1.2.200", new String[]{
			"Farming Pest ESP marks Garden pests the same way Skyblocker does (armor-stand pest heads). Holding a vacuum (lore contains VACUUM) draws tracers to them. Off by default."
		}),
		new Entry("1.2.199", new String[]{
			"The Crystal Hollows map fills the whole island instead of a speck around you. Unloaded areas use a shaded cave basemap; loaded chunks stamp real terrain under the roof."
		}),
		new Entry("1.2.198", new String[]{
			"The Crystal Hollows map is a stone cave sheet with a light zone wash, not four solid slabs. 1-pixel walls mark Jungle, Goblin, Mithril, Precursor, and the Nucleus ring. Waypoint names no longer smear."
		}),
		new Entry("1.2.197", new String[]{
			"Mining has a Crystal Hollows map. It paints the cave under the hardstone roof like a vanilla map, washes the four zones and Nucleus on top, and drops the waypoints you grab onto it."
		}),
		new Entry("1.2.196", new String[]{
			"Mining has SkyHanni's Mines of Divan metal detector solver. It marks treasure chests from the TREASURE action-bar distance. Tool title shows a title when you dig up a scavenged tool, and ALL TOOLS when you are holding the detector with all four."
		}),
		new Entry("1.2.195", new String[]{
			"Crystal Hollows waypoints clear and re-check on each lobby enter, so the last lobby's finds do not stick."
		}),
		new Entry("1.2.194", new String[]{
			"CH waypoint Dump lists stored structures only, not Nucleus zone doors."
		}),
		new Entry("1.2.193", new String[]{
			"CH waypoints has a Dump button that prints every stored structure and zone coordinate in client chat."
		}),
		new Entry("1.2.192", new String[]{
			"Garden plots show pest plot numbers in red, have hover tooltips, and sit under inventory tooltips. CH waypoints has an Entrance zones toggle for the Nucleus zone doors."
		}),
		new Entry("1.2.191", new String[]{
			"Farming has Skyblocker's Garden plots widget on the inventory, only while you are in the Garden. Open Configure Plots once to fill the grid. Crystal Hollows waypoints now mark structures such as Jungle Temple, Lost Precursor City, Goblin Queen's Den, and Odawa instead of the Nucleus zone doors."
		}),
		new Entry("1.2.190", new String[]{
			"Crystal Hollows waypoint names use the same screen-space distance scale as nametags: larger up close, smaller far away."
		}),
		new Entry("1.2.189", new String[]{
			"Custom hotbar, health, food, XP, and mount bars are gone. Mining has Crystal Hollows structure waypoints that listen for Skyblocker shares and never send your finds."
		}),
		new Entry("1.2.188", new String[]{
			"World / Camera has Motion blur from Natural Motion Blur: Velocity, Blend, Hybrid, and Accumulation, with strength and refresh-rate scaling."
		}),
		new Entry("1.2.187", new String[]{
			"Farming Auto DNA solves Greenhouse DNA analyzer boards the same way SkyHanni does, highlights the next swap, and clicks it. Off by default."
		}),
		new Entry("1.2.186", new String[]{
			"Portal and Galaxy take the Fill color picker as a tint, not only the opacity slider."
		}),
		new Entry("1.2.185", new String[]{
			"Portal and Galaxy on Player fill and Held item honor the Fill opacity slider."
		}),
		new Entry("1.2.184", new String[]{
			"Portal style on Player fill and Held item is the vanilla End portal shader. A Galaxy style adds dense star clusters, a Milky Way band, and a black hole."
		}),
		new Entry("1.2.183", new String[]{
			"Player fill and Held item shader have a Portal style that uses the End portal look. Cycle Style to Portal."
		}),
		new Entry("1.2.182", new String[]{
			"Hub fairy souls stay on in Village, Mountain, Wilderness, and the other Hub spots. The catalog is 80/80; /stray fairysouls shows how many are left on this island."
		}),
		new Entry("1.2.181", new String[]{
			"Fairy soul paths go around walls and through doors into buildings instead of giving up when the soul is behind a wall."
		}),
		new Entry("1.2.180", new String[]{
			"Fairy soul pathfinding no longer reruns every tick, so it should not tank FPS while the line is up."
		}),
		new Entry("1.2.179", new String[]{
			"Fairy soul path starts at 10 blocks horizontally (height is ignored), stays locked until that soul is found, redraws as you move, rounds corners, and does not clip through walls. Already-found chat also hides the nearest soul."
		}),
		new Entry("1.2.178", new String[]{
			"Chat SOUL! You found a Fairy Soul! marks the nearest unfound soul as done and hides its ESP."
		}),
		new Entry("1.2.177", new String[]{
			"Visuals has Fairy souls ESP for the island you are on (wiki coords). Clicking one saves it to stray-fairy-souls.json and hides it. /stray fairysouls reset shows them all again. Within 5 blocks a path line walks the short route to that soul."
		}),
		new Entry("1.2.176", new String[]{
			"Farming HUD pills (Jacob contest HUD and Composter overlay) no longer overlap."
		}),
		new Entry("1.2.175", new String[]{
			"Composter overlay shows how long it stays busy on the leftover organic matter and fuel, and how much compost that remaining fill will produce."
		}),
		new Entry("1.2.174", new String[]{
			"Composter overlay reads Organic Matter and Fuel caps from the Composter pane lore (67,464/100k). /stray debug composter dumps chest slots 2 and 7 in chat.",
			"HUD still draws as one layer after the vanilla bars (1.2.155–1.2.159), so overlays are not billed as Fabric chat/hotbar wraps."
		}),
		new Entry("1.2.173", new String[]{
			"Player fill silhouette draws when Through walls is off. The outline follows the visible player and no longer needs that toggle."
		}),
		new Entry("1.2.172", new String[]{
			"Theme has an Update notify toggle (on by default). When a newer jar is on stray.gay, chat shows a clickable line once per session."
		}),
		new Entry("1.2.171", new String[]{
			"Pets tab loads skull textures from the current item repo, so newer pets like Hermit Crab and Rose Dragon show their real heads instead of a blank cube."
		}),
		new Entry("1.2.170", new String[]{
			"Farm now loads Garden harvests, Garden level, and unique visitors from the Garden API, then applies the wiki milestone tables."
		}),
		new Entry("1.2.169", new String[]{
			"Farm crop milestones use the current Garden wiki tables (46 per crop, different amounts per crop) and Garden harvests only, not island collection."
		}),
		new Entry("1.2.168", new String[]{
			"Feature toggles start off. Inner options like Animations, Through walls, Spotify, and the custom HUD pieces are no longer on until you turn them on."
		}),
		new Entry("1.2.167", new String[]{
			"Classic GUI is gone. Control is the only menu. Defaults are Glass #181818 at 64% and Pills #808080 at 17%. The menu uses the Minecraft font only."
		}),
		new Entry("1.2.166", new String[]{
			"Search for Auto update, menu scale, fonts, and the rest of Theme opens the Theme tab instead of Overlay."
		}),
		new Entry("1.2.165", new String[]{
			"Music HUD Song chat is labeled Song Notification."
		}),
		new Entry("1.2.164", new String[]{
			"Song chat (the NOW PLAYING line when a track changes) defaults off. Turn it on in the Music card if you want those messages."
		}),
		new Entry("1.2.163", new String[]{
			"Music HUD has a Song chat toggle for the NOW PLAYING line when the track changes. Existing configs keep it on."
		}),
		new Entry("1.2.162", new String[]{
			"Control tabs go World, Visuals, Combat. Feature cards sit under category names. Star fill lives on Star mobs with its own Glow ESP toggle, so fill still tracks starred mobs when glow is off."
		}),
		new Entry("1.2.161", new String[]{
			"Player fill keeps mob/star glow instead of replacing the outline pass. Fill star mobs is a separate toggle from Fill ESP mobs."
		}),
		new Entry("1.2.160", new String[]{
			"Player fill skips Hypixel NPCs (UUID version 2, same as nametags). The silhouette outline only draws when Through walls is on, so it no longer shows through blocks when that toggle is off."
		}),
		new Entry("1.2.159", new String[]{
			"Stray HUD is one layer after the vanilla bars instead of hanging off chat, hotbar, and scoreboard. Fabric's wrappers for those vanilla extracts no longer include Music, Watermark, and the rest of the overlay pass."
		}),
		new Entry("1.2.158", new String[]{
			"The Mobs catalog is tall enough to show more than one name again after Player fill and Nametags were added above it. Control cards skip per-frame rim slices, and the color picker no longer draws a blit per pixel."
		}),
		new Entry("1.2.157", new String[]{
			"Control frost covers the whole rounded pane again, including the watermark. Vanilla hotbar and scoreboard are no longer wrapped by Stray when those custom HUD pieces are off."
		}),
		new Entry("1.2.156", new String[]{
			"HUD extract and item-model mixins are cheaper: item skins cache NBT and inventory ownership, Ghost/Fill skip mask work when they are off, and short Control HUD bars no longer frost."
		}),
		new Entry("1.2.155", new String[]{
			"Control HUD glass (Music, Watermark, and the rest of the HUD) draws frost as one rounded blit instead of dozens of corner slices, which was the main HUD FPS cost."
		}),
		new Entry("1.2.154", new String[]{
			"Held item and Player fill each have their own outline color picker. Existing configs keep the previous fill-derived outline color until you change it."
		}),
		new Entry("1.2.153", new String[]{
			"Player fill tints the player again instead of replacing the skin. Stars and smoke stay round in screen space and no longer stretch down the body."
		}),
		new Entry("1.2.152", new String[]{
			"Player fill stars and smoke no longer stretch with the skin texture. The pattern stays in screen space on the silhouette."
		}),
		new Entry("1.2.151", new String[]{
			"Farming has a movable Composter overlay based on SkyHanni's composter data: organic matter, fuel, stored compost, next cycle, cycles left, production rate, and estimated empty time.",
			"Open Composter Upgrades once so Stray can read your five upgrade levels and calculate capacities, costs, speed, and Multi Drop."
		}),
		new Entry("1.2.150", new String[]{
			"Player fill stars are denser and the pattern scales with distance, so player models keep visible texture up close and far away."
		}),
		new Entry("1.2.149", new String[]{
			"Player fill has an outline slider and uses world lighting, so faces and caves shade instead of staying fullbright."
		}),
		new Entry("1.2.148", new String[]{
			"Player fill uses the same silhouette outline as the held item shader. The click GUI scrollbar stays inside the rounded window corners."
		}),
		new Entry("1.2.147", new String[]{
			"Profile viewer uses more of the window: bigger chips, icons, HOTM nodes, item slots, and pet cells."
		}),
		new Entry("1.2.146", new String[]{
			"/pv and /pv name always open Stray's profile viewer, even if another mod also uses that command."
		}),
		new Entry("1.2.145", new String[]{
			"HOTM perks use emerald when unlocked and diamond when maxed, like the Skyblock chest."
		}),
		new Entry("1.2.144", new String[]{
			"HOTM perk levels are drawn as text instead of item stack counts, so levels above 99 show correctly."
		}),
		new Entry("1.2.143", new String[]{
			"Profile viewer HOTM reads the selected skill-tree loadout, so unlocked perks and their levels match the in-game tree."
		}),
		new Entry("1.2.142", new String[]{
			"Profile viewer skills use the real XP table and overflow past the cap, Catacombs can show 50+, slayers use cumulative XP, and HOTM no longer jumps a tier just because you have gemstone powder. The tree uses the Skyblock chest items."
		}),
		new Entry("1.2.141", new String[]{
			"Profile viewer networth uses SkyHelper market value, HOTM reads powder when Hypixel omits the tree, other players use their real skin, and the nametag uses rank color plus Skyblock level color."
		}),
		new Entry("1.2.140", new String[]{
			"Profile viewer fills pet stats instead of {STRENGTH} placeholders, reads HOTM 10 and the maxed tree from the real XP table, and prices items from live BIN lists so networth is no longer just purse and bank."
		}),
		new Entry("1.2.139", new String[]{
			"Profile viewer HOTM matches the Skyblock chest tree, with glass connectors and the same perk items. Item and pet hovers use the real lore. Other players show their skin and armor. Networth counts equipment, wardrobe, accessories, sacks, and essence."
		}),
		new Entry("1.2.138", new String[]{
			"Profile viewer is a bit shorter. Home has a larger player, level in the nametag, and the Ironman icon on the window and profile chips. Networth includes item worth. Dungeons use boss heads, typed class names, Catacombs and class bars, and secret average. Pets and HOTM use Skyblock icons."
		}),
		new Entry("1.2.137", new String[]{
			"Profile viewer drops the extra Skills tab. Combat is Dungeons with floors and classes. Mining shows the HOTM tree, Farm shows crop milestones, and Pets is a preview plus grid. Item slots use the menu theme."
		}),
		new Entry("1.2.136", new String[]{
			"Profile viewer uses the same menu size and scale as the other screens. It no longer stretches across the whole game window."
		}),
		new Entry("1.2.135", new String[]{
			"Profile viewer Home uses item icons for level, purse, bank, networth, skills, and slayers. The Items grid fills the pane instead of sitting in the corner."
		}),
		new Entry("1.2.134", new String[]{
			"Profile viewer tabs have icons. Items is the second tab and draws inventory, Ender Chest, and backpacks as slot grids. Skills also sit on Home."
		}),
		new Entry("1.2.133", new String[]{
			"Stray has its own Skyblock profile viewer. /pv or /pv name opens it."
		}),
		new Entry("1.2.132", new String[]{
			"Loadouts and wardrobe models face forward and no longer spin."
		}),
		new Entry("1.2.131", new String[]{
			"The click GUI player faces forward instead of spinning. Menu scale starts at 75%."
		}),
		new Entry("1.2.130", new String[]{
			"Loadouts and wardrobe stay closed after E or 1-9. Late Hypixel chest packets no longer flash the menu."
		}),
		new Entry("1.2.129", new String[]{
			"Wardrobe 1-9 queues the equip click like loadouts, then flushes it on the real chest. Equip uses the Slot 1-9 row."
		}),
		new Entry("1.2.128", new String[]{
			"1-9 on loadouts and wardrobe sends the click first, then closes. Wardrobe clicks the whole set card, not a tiny spot."
		}),
		new Entry("1.2.127", new String[]{
			"Wardrobe armor sets sit in one row. 1-9 still equips a set and closes. Loadouts and wardrobe have a Vanilla button for this chest."
		}),
		new Entry("1.2.126", new String[]{
			"Player fill color, style, and through-walls apply on their own. Duplicate Through walls switches no longer share one animation."
		}),
		new Entry("1.2.125", new String[]{
			"Hotkeys stay off inside chests and inventories. Player fill has its own color, style, and through-walls."
		}),
		new Entry("1.2.124", new String[]{
			"Star mobs have their own glow color, radius, and through-walls. Tabs scroll when cards run off the window."
		}),
		new Entry("1.2.123", new String[]{
			"Star mob ESP glows starred dungeon mobs with the same outline as Mob glow."
		}),
		new Entry("1.2.122", new String[]{
			"The mods-menu icon is the cat with the can."
		}),
		new Entry("1.2.121", new String[]{
			"The Control rail shows a cat above the version."
		}),
		new Entry("1.2.120", new String[]{
			"The client is now called Stray. Capes and updates use https://stray.gay."
		}),
		new Entry("1.2.119", new String[]{
			"Fake boosting bans are gone."
		}),
		new Entry("1.2.118", new String[]{
			"Held item shader sits in Visuals. The ESP category is now called Visuals."
		}),
		new Entry("1.2.117", new String[]{
			"Menu, loadouts, wardrobe, and chest-aim binds are set in Stray instead of vanilla Controls."
		}),
		new Entry("1.2.116", new String[]{
			"Loadouts outline the equipped slot, and 1-9 moves that outline when you pick a loadout."
		}),
		new Entry("1.2.115", new String[]{
			"Auto clicker binds show [ Button 5 ] in accent, and [ ... ] while listening.",
			"Switching categories now slides the page and the selected rail mark."
		}),
		new Entry("1.2.114", new String[]{
			"Auto clicker and Player fill stay inside the menu instead of running off the bottom."
		}),
		new Entry("1.2.113", new String[]{
			"Auto experiments lives in Misc. Auto clicker settings sit on the Combat card."
		}),
		new Entry("1.2.112", new String[]{
			"Launch no longer crashes. Experiment mouse-block uses the same Fabric screen events as OdinClient."
		}),
		new Entry("1.2.111", new String[]{
			"Auto clicker and Auto experiments match OdinClient, including Terminator CPS and experiment slot order."
		}),
		new Entry("1.2.110", new String[]{
			"Player fill ESP covers armor again, without breaking backpacks or glint layers."
		}),
		new Entry("1.2.109", new String[]{
			"Player fill ESP no longer distorts armor, backpacks, or extra model layers."
		}),
		new Entry("1.2.108", new String[]{
			"Mob glow still outlines the body when Player fill is on, not just the held item."
		}),
		new Entry("1.2.107", new String[]{
			"Player fill ESP smoke and stars shrink with distance so they stay visible far away.",
			"Empty second-skin and armor pixels no longer turn the fill black."
		}),
		new Entry("1.2.106", new String[]{
			"Player fill ESP keeps a solid outer shell while still showing through walls."
		}),
		new Entry("1.2.105", new String[]{
			"Player fill ESP shows the outside of the model instead of the hollow inside."
		}),
		new Entry("1.2.104", new String[]{
			"Player fill ESP goes through walls, covers armor, and also fills selected ESP mobs."
		}),
		new Entry("1.2.103", new String[]{
			"Player fill ESP paints other players and their held items with the held-item fill, without the outline."
		}),
		new Entry("1.2.102", new String[]{
			"HUD and bell icons sit in the center of their buttons.",
			"What's new only lists the last 10 updates, as bullets."
		}),
		new Entry("1.2.101", new String[]{
			"Combat is a sword again, and World is back on the globe."
		}),
		new Entry("1.2.100", new String[]{
			"The Control rail now shows the ♲ mark and version at the bottom in the accent color. Sliders and toggles follow the accent, and the search bar and selected category are a bit lighter."
		}),
		new Entry("1.2.99", new String[]{
			"Triggerbot skips entities whose nametag includes CLICK, including hologram plates above them."
		}),
		new Entry("1.2.98", new String[]{
			"Bars sit in HUD, Nodes in Mining, and Menus with Status in Misc. Combat is a sword, farming is wheat, and HUD uses a dashboard. Category names under the rail icons are a bit larger."
		}),
		new Entry("1.2.97", new String[]{
			"Each Control category now has a small name under its rail icon.",
			"Opacity lives on the color picker. Duplicate Opacity sliders next to those colors are gone."
		}),
		new Entry("1.2.96", new String[]{
			"Pills have their own opacity slider, and every color picker now sets opacity as well as hue."
		}),
		new Entry("1.2.95", new String[]{
			"Category icons are a bit smaller than the last build."
		}),
		new Entry("1.2.94", new String[]{
			"Category icons on the click-GUI rail are larger."
		}),
		new Entry("1.2.93", new String[]{
			"Aspect ratio now uses that FOV to cull the world, so terrain and entities outside it are not drawn. The black bars are gone."
		}),
		new Entry("1.2.92", new String[]{
			"A narrower aspect ratio now cuts the world to what you can see and fills the sides with black bars.",
			"The Music HUD is much cheaper: album art no longer rebuilds a huge key every frame, and the glass no longer paints hundreds of frost slices and stars."
		}),
		new Entry("1.2.91", new String[]{
			"Category icons match the page: landscape, bolt, eye, widgets, bars, pin, diamond, tractor, hanger, speed, and palette."
		}),
		new Entry("1.2.90", new String[]{
			"The click GUI has a category for each page — World, Combat, ESP, HUD, Bars, Nodes, Mining, Farming, Menus, Status, and Theme — so the rail is no longer four sparse icons."
		}),
		new Entry("1.2.89", new String[]{
			"The selected Control category is more transparent, so it no longer sits as a solid block on the rail."
		}),
		new Entry("1.2.88", new String[]{
			"The bright dots at rounded-outline joins are gone. Sides and corners no longer overlap, so that pixel is not drawn twice."
		}),
		new Entry("1.2.87", new String[]{
			"Rounded outlines keep one thickness all the way around. Sides and corners now come from the same ring, so the rim no longer steps or thins out at the join."
		}),
		new Entry("1.2.86", new String[]{
			"Menu and HUD corners use the circle textures again. The last two builds tried a custom GUI shader that Minecraft never actually ran, so corners showed filled circles and then the missing-texture tile."
		}),
		new Entry("1.2.85", new String[]{
			"Rounded rims are a one-pixel outline again. The last build recovered GUI scale from the wrong matrix, so every corner drew as a filled circle."
		}),
		new Entry("1.2.84", new String[]{
			"Rounded corners, rims, and frost edges are drawn by an analytic shader instead of scaled circle textures and scanline fills, so they stay smooth at any radius or GUI scale.",
			"Outlines are a consistent one-pixel rim everywhere; the frost under glass uses four quads instead of hundreds of row blits."
		}),
		new Entry("1.2.83", new String[]{
			"Held item shader outline now costs a fraction of before: the full-screen 625-sample search became two exact separable passes bounded by the outline radius. Same pixels, far fewer reads.",
			"Control frost no longer copies, blurs, and restores the whole frame; it blurs straight into its own target and, on the HUD, only under the panes that are actually drawn.",
			"ESP name matching, ESP occlusion raycasts, nametag occlusion, titanium ESP meshing, chest ESP sorting, and shop cape skins are cached per frame or per tick instead of recomputed for every entity."
		}),
		new Entry("1.2.82", new String[]{
			"Control HUD panes use the menu glass color and the same frost strength as the click GUI."
		}),
		new Entry("1.2.81", new String[]{
			"The custom title screen and HUD panes use the same glass, pills, and accent as the GUI theme you pick."
		}),
		new Entry("1.2.80", new String[]{
			"HUD panes, the title screen, and vanilla menus follow the GUI style you pick."
		}),
		new Entry("1.2.79", new String[]{
			"Control feature rows sit a little higher, and the menu corners use a smoother frost clip and matching rim."
		}),
		new Entry("1.2.78", new String[]{
			"Control feature pills use the same inset at the top as the bottom."
		}),
		new Entry("1.2.77", new String[]{
			"Control selected category and search are darker, frost can go stronger, and the first row in a feature pill matches the spacing of the ones after it."
		}),
		new Entry("1.2.76", new String[]{
			"The selected Control category is darker than the pane and uses the same gradient outline."
		}),
		new Entry("1.2.75", new String[]{
			"Control keeps the gradient glass rims. The dotted corner strokes are gone so the curves stay smooth."
		}),
		new Entry("1.2.74", new String[]{
			"Control chrome has a light gradient rim. The category pill is even, selected icons match the pane, search is darker, corners frost, and feature settings sit in the card instead of behind a cog."
		}),
		new Entry("1.2.73", new String[]{
			"The Control category pill sits in a matching inset from the menu and follows the window's left corners."
		}),
		new Entry("1.2.72", new String[]{
			"Control frost is an opaque world blur under the pane only. The last build's framebuffer alpha made every card and control glow."
		}),
		new Entry("1.2.71", new String[]{
			"Theme has a Pills color picker for Control category highlights and feature cards, separate from the glass color."
		}),
		new Entry("1.2.70", new String[]{
			"Control frost blurs the world under the menu only. The slider is blur strength again, not a second opacity layer."
		}),
		new Entry("1.2.69", new String[]{
			"Control frost stays on the menu glass. The world around it is no longer blurred. Feature cards are only a little lighter than the pane."
		}),
		new Entry("1.2.68", new String[]{
			"Rounded glass uses the smooth circle texture again. The last build's slice corners were the dark square bites on every panel."
		}),
		new Entry("1.2.67", new String[]{
			"Frost now blurs the world behind Control, not the glass opacity. Feature cards and the category pill sit lighter than the menu pane. Corners are smooth scanline arcs, and the player head is clipped to a circle."
		}),
		new Entry("1.2.66", new String[]{
			"Control no longer whites out the world. Accent presets stay inside their card instead of stacking over Scale."
		}),
		new Entry("1.2.65", new String[]{
			"Opening the Control GUI no longer crashes. Frost still uses the vanilla blur once, then a glass veil on top."
		}),
		new Entry("1.2.64", new String[]{
			"Control GUI is lighter and much more frosted. Feature gears open a Theme-style page instead of a dropdown, the player head is a real circle that opens capes, the HUD editor sits in the header, and you can pick the glass color."
		}),
		new Entry("1.2.63", new String[]{
			"Control GUI frost is heavier. The menu outline is softer, tab underlines sit under the text, cards have more padding, and the player head is round."
		}),
		new Entry("1.2.62", new String[]{
			"Theme can switch the click GUI between Stray and a frosted Control Center layout with iOS toggles and a blurred background."
		}),
		new Entry("1.2.61", new String[]{
			"Ghost smoke is soft drifting clouds again, not thin scribble lines on the item."
		}),
		new Entry("1.2.60", new String[]{
			"The game no longer goes black after the last Ghost hand change. Style can be Smoke or a drifting starry sky on the item and hand."
		}),
		new Entry("1.2.59", new String[]{
			"Ghost now tints the first-person hand as well as the held item. Smoke is larger moving wisps instead of TV static."
		}),
		new Entry("1.2.58", new String[]{
			"Ghost smoke is much smaller. The wisps are sized on screen so they no longer cover the whole item."
		}),
		new Entry("1.2.57", new String[]{
			"Ghost smoke is smaller and brighter. You see thin moving wisps on the item instead of a large shade change."
		}),
		new Entry("1.2.56", new String[]{
			"Ghost no longer crashes when the silhouette is drawn. The outline uniforms are written before the render pass opens."
		}),
		new Entry("1.2.55", new String[]{
			"Ghost's outline slider changes how thick the silhouette is. The fill slider tints the item instead of fading it, and the smoke is easier to see."
		}),
		new Entry("1.2.54", new String[]{
			"Ghost tints the held item instead of replacing it. The outline sits on the item and uses a lighter version of the color you pick."
		}),
		new Entry("1.2.53", new String[]{
			"Ghost's white silhouette is back. It traces the held item on screen around the transparent fill and smoke."
		}),
		new Entry("1.2.52", new String[]{
			"Ghost outlines the held item as you see it on screen, not each 3D face or texture pixel."
		}),
		new Entry("1.2.51", new String[]{
			"Ghost outlines the held item as a mesh, not each texture pixel. One white rim around the item, fill and smoke inside."
		}),
		new Entry("1.2.50", new String[]{
			"Ghost is one held item again. The white rim is painted on the sprite edges, not extra copies stacked in your FOV."
		}),
		new Entry("1.2.49", new String[]{
			"Ghost keeps its color in caves and fog. World lighting no longer tints the held item, and the outline fade is softer on the corners."
		}),
		new Entry("1.2.48", new String[]{
			"Ghost no longer draws a 3x3 of held items. The white outline stays a tight sticker rim around the one item in your hand."
		}),
		new Entry("1.2.47", new String[]{
			"Ghost's white outline follows the item's pixel edges like a sticker, sitting behind the transparent fill."
		}),
		new Entry("1.2.46", new String[]{
			"The game no longer goes black after the Mojang logo. Ghost still has a separate outline around the held item."
		}),
		new Entry("1.2.45", new String[]{
			"Ghost has a real outline around the held item. The outline slider changes that rim, not the fill color."
		}),
		new Entry("1.2.44", new String[]{
			"Ghost outlines the held item as a whole instead of tracing each texture pixel."
		}),
		new Entry("1.2.43", new String[]{
			"The held item shader is saved as Ghost: a thin white outline and a transparent fill with enchantment-glint smoke moving through it."
		}),
		new Entry("1.2.42", new String[]{
			"The held item shader no longer crashes on launch."
		}),
		new Entry("1.2.41", new String[]{
			"Combat has a Held item shader: a glowing outline, a transparent fill, and a smoke animation through the item you are holding. It stays off until you enable it."
		}),
		new Entry("1.2.40", new String[]{
			"Triggerbot skips dead mobs (death animation, and vanilla health). Skyblock still allows 0-health hologram mobs."
		}),
		new Entry("1.2.39", new String[]{
			"Triggerbot has a Humanize slider: a short reaction wait when a target appears, a little extra delay after hits, and occasional one-tick hesitation."
		}),
		new Entry("1.2.38", new String[]{
			"Triggerbot no longer hits armor stands or mannequins."
		}),
		new Entry("1.2.37", new String[]{
			"Triggerbot left-clicks at the same point in the tick as a normal attack, so moving while it hits no longer sends the attack after movement."
		}),
		new Entry("1.2.36", new String[]{
			"Triggerbot waits for vanilla weapon charge between swings. Skyblock still uses tab Attack Speed."
		}),
		new Entry("1.2.35", new String[]{
			"Triggerbot no longer swings every tick on Skyblock. It waits for tab Attack Speed, and vanilla worlds wait for the real weapon charge."
		}),
		new Entry("1.2.34", new String[]{
			"Triggerbot waits for vanilla attack cooldown, and on Skyblock it waits for tab Attack Speed."
		}),
		new Entry("1.2.33", new String[]{
			"Auto update closes Minecraft after it replaces the jar, so the next launch is the new version."
		}),
		new Entry("1.2.32", new String[]{
			"Combat Triggerbot hits the crosshair entity with a vanilla attack when it is in reach. Players stay off unless you turn that toggle on."
		}),
		new Entry("1.2.31", new String[]{
			"ESP no longer crashes when nametag matching runs while another copy of the same mob is learned."
		}),
		new Entry("1.2.30", new String[]{
			"Stray now uses https://stray.gay for updates, capes, and the download site."
		}),
		new Entry("1.2.29", new String[]{
			"Stray is now Stray. Existing settings and the legacy /stray command keep working.",
			"Auto update installs the new jar and exits cleanly for a normal launcher start; automatic relaunch has been removed."
		}),
		new Entry("1.2.28", new String[]{
			"Auto update can recover the full Java launch command from Windows process data, Linux /proc, or raw process data when the launcher hides ProcessHandle arguments."
		}),
		new Entry("1.2.27", new String[]{
			"Test release for verifying that auto-update installs the new jar and relaunches Minecraft."
		}),
		new Entry("1.2.26", new String[]{
			"Auto update starts the same Minecraft launch again after installing a new jar. If a launcher hides its command, Stray exits with the update installed for a manual start."
		}),
		new Entry("1.2.25", new String[]{
			"Jacob's Contest HUD predicts your finishing bracket and crop total from live tab data, with average crops per second and per score update."
		}),
		new Entry("1.2.24", new String[]{
			"Pickup log now uses actual inventory gains, so direct rewards count, ground pickups count once, slot moves do not count, and quantities are correct."
		}),
		new Entry("1.2.23", new String[]{
			"On Skyblock, hitsound and hitmarker wait follow tab Attack Speed: melee rounds 10 / (1 + AS/100) ticks per mob. Off Skyblock the wait stays 1 tick."
		}),
		new Entry("1.2.22", new String[]{
			"Hitsound and hitmarker delays are per mob. Hitting one no longer silences the rest."
		}),
		new Entry("1.2.21", new String[]{
			"Melee hitsound and hitmarker wait 1 tick between hits on the same target and no longer wait for hurt-time."
		}),
		new Entry("1.2.20", new String[]{
			"The hitmarker is a smooth stroke on the vanilla crosshair center instead of stepped squares."
		}),
		new Entry("1.2.19", new String[]{
			"Melee hitsound and hitmarker wait 3 ticks between hits on the same target."
		}),
		new Entry("1.2.18", new String[]{
			"The hitmarker X is thinner.",
			"Melee hitsound and hitmarker use the 1.8 10-tick hit delay instead of the 1.9 weapon charge."
		}),
		new Entry("1.2.17", new String[]{
			"Pickup log shows recently collected items and quantities in a movable HUD list, then fades them after five seconds."
		}),
		new Entry("1.2.16", new String[]{
			"Chest Aim no longer wipes the next lock after a ding. A newly spawned box is aimed even if it sits near the last one."
		}),
		new Entry("1.2.15", new String[]{
			"Chest Aim forgets finished lock spots when that chest despawns, so the next chest is not treated as already done."
		}),
		new Entry("1.2.14", new String[]{
			"Chest Aim is a hold bind again: it aims only while the key is held and stops when you let go."
		}),
		new Entry("1.2.13", new String[]{
			"Chest Aim keeps turning to a newly spawned lock box instead of freezing after a missed ding or a lagged pile."
		}),
		new Entry("1.2.12", new String[]{
			"Chest Aim ignores lagged extra boxes: it stays on the current lock until the ding, then waits for a fresh mark instead of chasing the pile."
		}),
		new Entry("1.2.11", new String[]{
			"Chest Aim still turns when lock boxes are close together, and finished boxes disappear instead of lingering."
		}),
		new Entry("1.2.10", new String[]{
			"Chest Aim starts when your crosshair is near the first lock box. No keybind."
		}),
		new Entry("1.2.9", new String[]{
			"Chest Aim never looks at a lock box it already went to."
		}),
		new Entry("1.2.8", new String[]{
			"Chest Aim listens for Experience Gained the same way subtitles do, follows the current lock, then looks at the newest next particles."
		}),
		new Entry("1.2.7", new String[]{
			"Chest Aim hears Experience Gained even inside packet bundles, and only then looks at the next lock."
		}),
		new Entry("1.2.6", new String[]{
			"Chest Aim holds on a lock until Hypixel's ding plays, then turns to the next particles."
		}),
		new Entry("1.2.5", new String[]{
			"Chest Aim stays on the current crit cluster until those particles are gone, so lag no longer flicks between two boxes."
		}),
		new Entry("1.2.4", new String[]{
			"Chest ESP keeps chests you already found after you walk out of the 5-block detect range. They drop only when the chest is gone."
		}),
		new Entry("1.2.3", new String[]{
			"Chest Aim no longer freezes on the first crit. It dwells briefly, then turns to the next distinct particle on the chest."
		}),
		new Entry("1.2.2", new String[]{
			"Chest ESP only marks crit particles within 0.3 blocks of a chest, so stray hits are ignored."
		}),
		new Entry("1.2.1", new String[]{
			"Chest Aim tracks each distinct crit box and only turns after that box jumps or vanishes, instead of locking onto the chest block."
		}),
		new Entry("1.2.0", new String[]{
			"Stray 1.2.0 release."
		}),
		new Entry("1.1.223", new String[]{
			"Chest ESP has a Speed slider for how fast Chest Aim turns."
		}),
		new Entry("1.1.222", new String[]{
			"Chest Aim uses a timed ease-in-out look: shortest-path yaw, lerp pitch, then a mouse-step snap."
		}),
		new Entry("1.1.221", new String[]{
			"Chest Aim (Controls) smoothly looks at each crit box on a nearby chest, waits for it to move, then goes to the next. Five locks is one pass; if the chest is still there it keeps going."
		}),
		new Entry("1.1.220", new String[]{
			"Chest ESP marks newly spawned chests within 5 blocks in Dwarven Mines and Crystal Hollows from packets, with tracers and crit-particle boxes even if Sodium hides particles."
		}),
		new Entry("1.1.219", new String[]{
			"Block outline glow is back. Looking at a block uses a small blur instead of the full ESP kernel, so world FPS stays up."
		}),
		new Entry("1.1.218", new String[]{
			"Farm keys uses STRAY chat prefixes, sets sensitivity to minimum, and restores your exact sensitivity when disabled."
		}),
		new Entry("1.1.217", new String[]{
			"/vm farmkeys or /vm fk swaps Attack/Destroy with Jump and makes Attack/Destroy toggle. Run it again to restore your original bindings."
		}),
		new Entry("1.1.216", new String[]{
			"Wardrobe empty slots hide the armor chips, only real locked slots say Locked, and only the equipped set is outlined."
		}),
		new Entry("1.1.215", new String[]{
			"The Music HUD reads Spotify progress from the live SMTC track every frame, the same way ForageKit does. YouTube Music is unchanged."
		}),
		new Entry("1.1.214", new String[]{
			"Spotify now-playing uses the same SMTC helper and wall-clock bar as ForageKit. YouTube Music is unchanged."
		}),
		new Entry("1.1.213", new String[]{
			"Spotify progress uses the first SMTC timestamp as an anchor and adds wall-clock time, so the bar moves every frame."
		}),
		new Entry("1.1.212", new String[]{
			"Spotify on the Music HUD reads the Windows media session. No Spotify login. YouTube Music is unchanged."
		}),
		new Entry("1.1.211", new String[]{
			"If Spotify login works but the bar does not move, the developer app is still in development mode. Add that account under User Management."
		}),
		new Entry("1.1.210", new String[]{
			"Spotify Connected still shows the HUD from the desktop window when the API has no active player, instead of hiding as idle."
		}),
		new Entry("1.1.209", new String[]{
			"Spotify progress keeps moving from the API clock. A brief empty poll no longer swaps in the window title, which has no time."
		}),
		new Entry("1.1.208", new String[]{
			"Spotify Connect ships the shared app ID in the jar, so Connect opens the browser login instead of Need Client ID."
		}),
		new Entry("1.1.207", new String[]{
			"Spotify Connect loads the shared client ID from GitHub instead of the shop worker, so friends are not stuck on Need Client ID when /api/spotify is missing."
		}),
		new Entry("1.1.206", new String[]{
			"Music HUD can read Spotify through the official API. Overlay → Music → Spotify API connects once, then title, artist, album art, and skip controls come from Spotify."
		}),
		new Entry("1.1.205", new String[]{
			"Loadouts and wardrobe verify the menu title before saving a cache."
		}),
		new Entry("1.1.204", new String[]{
			"Picking a local cape no longer freezes Minecraft while the folder dialog is open."
		}),
		new Entry("1.1.203", new String[]{
			"Auto-update removes the old jar from mods. If Windows has it locked, it is moved out of the way and deleted on the next launch."
		}),
		new Entry("1.1.202", new String[]{
			"Only the equipped loadout and wardrobe set are outlined. Wardrobe shows helmet, chest, legs, and boots under each model. New installs start with every optional feature off."
		}),
		new Entry("1.1.201", new String[]{
			"Closing loadouts with the hotkey keeps the last snapshot, so the next open still comes from cache instead of a blank wait."
		}),
		new Entry("1.1.200", new String[]{
			"Switching click-GUI tabs only slides the sidebar pill. Icons and labels stay on their own rows."
		}),
		new Entry("1.1.199", new String[]{
			"Farming tab: Yaw / Pitch sits next to the crosshair while you hold an item whose lore includes FARMING TOOL."
		}),
		new Entry("1.1.198", new String[]{
			"World FPS is back: looking at a block no longer runs the glow shader, and combat no longer scans every nearby entity each tick for the hitmarker."
		}),
		new Entry("1.1.197", new String[]{
			"Shop bump so auto-update can pull the latest build."
		}),
		new Entry("1.1.196", new String[]{
			"The hitmarker is white with a black outline again, like CoD. It still fades out without shifting color."
		}),
		new Entry("1.1.195", new String[]{
			"Hitmarker size is a slider on Combat → Mix. The X stays white and only fades out."
		}),
		new Entry("1.1.194", new String[]{
			"Wardrobe and loadouts no longer flash a lime green plate behind 3D models. Equipped slots use the accent rim instead."
		}),
		new Entry("1.1.193", new String[]{
			"Melee hitsounds wait for the weapon hit delay, not every click on a mob. A CoD-style hitmarker flashes on the crosshair when a hit lands."
		}),
		new Entry("1.1.192", new String[]{
			"The wardrobe menu is a grid of 3D armor models, one per slot, instead of a copy of the loadouts layout."
		}),
		new Entry("1.1.191", new String[]{
			"Auto update replaces the jar and stops this launch so the next start loads the new code."
		}),
		new Entry("1.1.190", new String[]{
			"Shop bump so auto-update can pull the swap-and-continue updater."
		}),
		new Entry("1.1.189", new String[]{
			"Auto update writes the new jar and keeps this launch going. Fabric already loaded the current jar, so the new code is on the next start."
		}),
		new Entry("1.1.188", new String[]{
			"Shop bump so auto-update can pull the relaunch fix."
		}),
		new Entry("1.1.187", new String[]{
			"Auto update actually relaunches Minecraft after it swaps the jar. The last build exited cleanly and never started the new process."
		}),
		new Entry("1.1.186", new String[]{
			"Theme has a Menu stars toggle. Turn it off to hide the drifting stars in the click GUI, loadouts, and wardrobe."
		}),
		new Entry("1.1.185", new String[]{
			"Auto update replaces the jar and relaunches Minecraft on its own, so you do not have to open the launcher again."
		}),
		new Entry("1.1.184", new String[]{
			"The vanilla black block outline stays off while Stray's glow outline is on, so you only see the custom rim."
		}),
		new Entry("1.1.183", new String[]{
			"The click GUI has more sidebar tabs: Combat, Menus, and Status sit next to World, ESP, Overlay, Bars, Nodes, and Mining so the list fills the pane."
		}),
		new Entry("1.1.182", new String[]{
			"Auto update is off by default. Turn it on in the theme settings and the next launch waits for stray.gay: if a newer jar is there it replaces the one in mods and Minecraft closes so you can relaunch."
		}),
		new Entry("1.1.181", new String[]{
			"Hypixel wardrobe ((1/3) Armor Sets) opens a Stray menu with a 3D armor preview and the set slots on the right. Pets and extra gear are left out. Clicks go through the real chest."
		}),
		new Entry("1.1.180", new String[]{
			"The loadouts gear row only shows armor and equipment that is actually there. Empty placeholder slots to the right are gone."
		}),
		new Entry("1.1.179", new String[]{
			"1-9 no longer flashes the loadouts menu after it closes. Late Hypixel chest packets are dropped until you open it again."
		}),
		new Entry("1.1.178", new String[]{
			"The loadouts menu opens instantly from the last snapshot, so Hypixel lag no longer blanks the UI. Clicks you make while it is loading are sent when the real chest arrives. Open animation has its own toggle under Nodes → Menus."
		}),
		new Entry("1.1.177", new String[]{
			"Loadout slots follow Hypixel's 3-wide grid, so slot 1 and 4 match the vanilla chest. The pet is a floating skull with the item's real name colors."
		}),
		new Entry("1.1.176", new String[]{
			"Loadout slots stay inside the slots pane. Press 1-9 to equip that slot and close. Bind Open Loadouts in Controls to open the menu without typing /loadouts."
		}),
		new Entry("1.1.175", new String[]{
			"The custom loadouts menu actually opens. It looks for Hypixel's (1/3) Loadouts title (any page numbers), which the last build missed because it looked for lowercase loadout."
		}),
		new Entry("1.1.174", new String[]{
			"Hypixel /loadouts opens a Stray menu: 3D armor and pet for the selected loadout, and the eight slots on the right. Clicks go through the real chest so the server sees a normal GUI click."
		}),
		new Entry("1.1.173", new String[]{
			"Melee hitsounds wait for Minecraft's attack cooldown. Spam-clicks before the weapon is charged no longer ding."
		}),
		new Entry("1.1.172", new String[]{
			"Shop download version is 1.1.172 so stray.gay can show the new jar name after a git push."
		}),
		new Entry("1.1.171", new String[]{
			"Shop download version is 1.1.171 so stray.gay can show the new jar name after a git push."
		}),
		new Entry("1.1.170", new String[]{
			"Hitsound uses the agpa2 clip, and only plays when you land the hit. Nearby players punching the same mob no longer trigger it."
		}),
		new Entry("1.1.169", new String[]{
			"Ships a verified hitsound jar. 1.1.168 was a truncated zip for some downloads (zip END header not found); delete that file from mods or Fabric will not launch."
		}),
		new Entry("1.1.168", new String[]{
			"Hitsounds actually play on Hypixel. The first version skipped every mob whose client health was 0 (most Skyblock mobs), used the Players slider, and had no backup when an arrow or hologram click did not collide locally."
		}),
		new Entry("1.1.167", new String[]{
			"Theme Font Minecraft is smaller and sits on the same baseline as Nunito. The last pass still left it high and a bit large in the click GUI rows."
		}),
		new Entry("1.1.166", new String[]{
			"Theme Font Minecraft is drawn at the same body, small, and title sizes as Nunito. It no longer fills the click GUI and HUD like vanilla 8px chat text."
		}),
		new Entry("1.1.165", new String[]{
			"Hitsounds play the instant a melee swing or your arrow overlaps a mob on the client, instead of waiting for Hypixel to confirm the hit. Melee and arrows are separate toggles on the World tab; volume and pitch sit on the cog."
		}),
		new Entry("1.1.164", new String[]{
			"HUD panes no longer show seam lines or darker bands at the rounded corners. Item wells and stars stay on the cheap fill path."
		}),
		new Entry("1.1.163", new String[]{
			"The click GUI, title screen, and other menus use the old smooth fills again. HUD panes keep the cheaper integer path while you are in a world."
		}),
		new Entry("1.1.162", new String[]{
			"HUD panes no longer re-read the tab list, scoreboard, and inventory every frame to decide what to show. Mining commissions update a few times a second, and a pane that is off does not keep scanning."
		}),
		new Entry("1.1.161", new String[]{
			"Click GUI cards no longer show faint vertical seams at the rounded corners. HUD fills stay on the cheap integer path."
		}),
		new Entry("1.1.160", new String[]{
			"HUD chrome is cheaper with every pane on. Item wells are flat instead of rounded, fills no longer break the GUI batch, and raw mats / scoreboard stop rebuilding several times a frame. HUD stars skip the tiny bars."
		}),
		new Entry("1.1.159", new String[]{
			"Only the watermark keeps the accent rail. The other HUD panes are outline and fill."
		}),
		new Entry("1.1.158", new String[]{
			"Theme Font includes Minecraft next to Nunito and your installed fonts. The dropdown rows are spaced like the rest of the menu. Nametag ESP lives only on the ESP tab. Raw mats notes say Used in instead of Uses."
		}),
		new Entry("1.1.157", new String[]{
			"Hypixel nametags keep their colors. Ironman plates no longer show leftover 8 / b / 7 from §8 §b §7."
		}),
		new Entry("1.1.156", new String[]{
			"Raw mats still counts Refined Mithril (and other compact forms) toward Enchanted Mithril, and each row shows Uses plus the ingredient the recipe actually wants."
		}),
		new Entry("1.1.155", new String[]{
			"Glow ESP has a Radius slider for how far the halo reaches. The blur no longer fades to a black vignette at the edge."
		}),
		new Entry("1.1.154", new String[]{
			"ESP lists every /vm esp nametag filter with an x to remove it. You can glow more than one word at once. Player nametags stay on Minecraft's font; Unicode that the Theme font is missing falls back to vanilla so it still draws."
		}),
		new Entry("1.1.153", new String[]{
			"/vm esp seer no longer glows Obsidian Defenders. Nametags bind to the mob under them, not every nearby mob, and a known different plate is never treated as a copy."
		}),
		new Entry("1.1.152", new String[]{
			"/vm esp forgets learned mob looks when you change worlds, so you have to see one named copy again. Samples stay in memory for that world only."
		}),
		new Entry("1.1.151", new String[]{
			"/vm esp remembers the type and armor of the first named mob you see, then glows other copies at render distance before their nametag appears."
		}),
		new Entry("1.1.150", new String[]{
			"/vm esp <text> glows the living mob as soon as Hypixel sends the nametag in entity metadata, even if the hologram plate has not rendered yet."
		}),
		new Entry("1.1.149", new String[]{
			"/vm esp <text> reads Hypixel nametags as soon as they exist on the client, including hidden hologram stands and text displays, instead of waiting until the plate is drawn."
		}),
		new Entry("1.1.148", new String[]{
			"Glow ESP no longer covers slayers and other mobs that already have vanilla glow — they keep Minecraft's outline."
		}),
		new Entry("1.1.147", new String[]{
			"/vm esp <text> glows every mob whose nametag contains that word, including holograms above the real mob. Raw mats reads Ender Chest and backpacks from the profile API again — older inventory layouts, nested backpacks, and 1.21 item components included."
		}),
		new Entry("1.1.146", new String[]{
			"Theme has a Font picker for every menu and HUD label. It lists the TrueType fonts installed on your PC. The watermark STRAY logo and the STRAY Dev nametag stay on Nunito."
		}),
		new Entry("1.1.145", new String[]{
			"/vm edit is a visual reskin again — no lore, no Maxed, no worn armor models. Raw mats only counts the materials you actually have, not cobble locked inside minions and other crafts."
		}),
		new Entry("1.1.144", new String[]{
			"Raw mats no longer double-counts items you pull out of a backpack or Ender Chest after the API snapshot. Storage moves while the bag is open are tracked; armor is counted once."
		}),
		new Entry("1.1.143", new String[]{
			"Chest GUIs like Heart of the Mountain no longer hitch. Item reskins never copy NBT or walk lore on menu stacks — only the items in your own inventory."
		}),
		new Entry("1.1.142", new String[]{
			"Glow ESP renders through walls at full range — entities behind geometry are no longer culled. Music HUD is more compact; hover controls (prev/play/next) are visible again."
		}),
		new Entry("1.1.141", new String[]{
			"Chams and the ESP 3D preview are gone. Vanilla nametag style still uses Stray range, size, opacity, through-walls, distance text, and distance scaling — only the chrome is Minecraft's."
		}),
		new Entry("1.1.140", new String[]{
			"Fresh jar. Replace a truncated 1.1.139 download (zip END header not found) with this build."
		}),
		new Entry("1.1.139", new String[]{
			"ESP has a 3D player preview that live-applies glow and chams. Chams has Fill (solid unlit), Default (solid with lighting), and Tint (color wash over the skin), with through-walls, opacity, and its own color."
		}),
		new Entry("1.1.138", new String[]{
			"The Cape card stays inside the Player tab instead of hanging off the bottom of the menu."
		}),
		new Entry("1.1.137", new String[]{
			"Titanium ESP uses SkyHanni's Dwarven Mines area nodes, so named jobs like Rampart's Quarry Titanium only mark ore in that zone. Neighbouring rooms (Forge, Village, Far Reserve, corridors) no longer steal those veins."
		}),
		new Entry("1.1.136", new String[]{
			"/vm edit has a Maxed toggle: copied lore gets recomb, dungeon stars, master stars, gem slots, hot-potato stats, and max enchants — only the pieces that item already has. Copied armor also uses its worn 3D model, including dragon helmets."
		}),
		new Entry("1.1.135", new String[]{
			"Copied Skyblock lore is no longer forced italic. Hypixel tooltip lines stay upright."
		}),
		new Entry("1.1.134", new String[]{
			"/vm edit: type a Skyblock item name (Hyperion) to reskin and copy that item's Hypixel name and lore, color codes included."
		}),
		new Entry("1.1.133", new String[]{
			"Music controls stay hidden until you hover the HUD with chat open, then slide down. /vm edit can copy a Hypixel item's name and lore, color codes included, and replace the one you are holding."
		}),
		new Entry("1.1.132", new String[]{
			"Cape creator crops photos onto the 10×16 cape face in Stray and on the cape desk. Drag to pan, scroll to zoom, then apply. Vanilla 64×32 templates still skip the cropper."
		}),
		new Entry("1.1.131", new String[]{
			"Nametags cog picks Stray plates or vanilla tags. Menu buttons, fields, list rows, and compact HUD pieces no longer draw a left accent rail. Remaining HUD rails flip to the side closer to the screen edge."
		}),
		new Entry("1.1.130", new String[]{
			"Node ESP sits on the Nodes tab without the extra caption text. Server list and world list no longer have dark bands over the header and footer."
		}),
		new Entry("1.1.129", new String[]{
			"YouTube Music HUD no longer guesses a different song from the window title. Artist, cover, and the progress bar come from the API Server on 26538."
		}),
		new Entry("1.1.128", new String[]{
			"Server list and world list keep a single Stray separator. The extra vanilla bar is gone."
		}),
		new Entry("1.1.127", new String[]{
			"YouTube Music now reads the API Server on 26538, asks for access when the plugin requires it, and uses the album cover and artist the API actually returns."
		}),
		new Entry("1.1.126", new String[]{
			"Fake boosting bans last 360 days instead of 180."
		}),
		new Entry("1.1.125", new String[]{
			"Music HUD no longer launches an external Windows shell. Now-playing on Windows uses the player window and local companion apps."
		}),
		new Entry("1.1.124", new String[]{
			"Fake ban Retry also fakes Encrypting before Joining world."
		}),
		new Entry("1.1.123", new String[]{
			"Fake ban Retry never opens a real connection. Vanilla Connecting then Joining world are faked, then the kick."
		}),
		new Entry("1.1.122", new String[]{
			"Fake ban reconnects reach Joining world, sit there for half a second, then kick. Retry actually connects again."
		}),
		new Entry("1.1.121", new String[]{
			"Fake ban actually sends /limbo again. Reconnects never load the world — Retry just refreshes the kick screen."
		}),
		new Entry("1.1.120", new String[]{
			"Fake ban has no confirm popup. After 5 seconds you get a red limbo exception line, then 3 seconds in Limbo before the kick."
		}),
		new Entry("1.1.119", new String[]{
			"Fake ban duration is white. Remaining time stays frozen on the kick screen and only updates when you reconnect."
		}),
		new Entry("1.1.118", new String[]{
			"Fake boosting bans match Hypixel: 180d countdown, Boosting detected on one or multiple SkyBlock profiles, and reconnects skip Limbo."
		}),
		new Entry("1.1.117", new String[]{
			"Admin Fake ban sends you to Limbo for 2 seconds, then a 180-day Hypixel Boosting kick with a random Ban ID."
		}),
		new Entry("1.1.116", new String[]{
			"capeServerUrl is gone from stray.json. Capes still use https://stray.gay."
		}),
		new Entry("1.1.115", new String[]{
			"Cape shop is always https://stray.gay. Old workers.dev and localhost URLs are ignored."
		}),
		new Entry("1.1.114", new String[]{
			"Refresh capes can only run once every 5 minutes so the shop cannot be rate-limited from the button."
		}),
		new Entry("1.1.113", new String[]{
			"Refresh capes on the Cape card pulls the latest shop capes and head tags."
		}),
		new Entry("1.1.112", new String[]{
			"Cape changes are once per 24 hours unless the admin checks Upload bypass.",
			"A cape set in the admin list overrides your local cape."
		}),
		new Entry("1.1.111", new String[]{
			"A cape set in the admin list overrides your local cape.",
			"Shop capes and head tags still refresh when you join a world."
		}),
		new Entry("1.1.110", new String[]{
			"Shop capes and head tags refresh when you join a world, not every couple of seconds."
		}),
		new Entry("1.1.109", new String[]{
			"Admin can set a head tag on the cape list. Color codes work, and it shows above their nametag."
		}),
		new Entry("1.1.108", new String[]{
			"Cape shop defaults to the live Cloudflare host. Localhost configs migrate on launch."
		}),
		new Entry("1.1.107", new String[]{
			"Cape settings stay locked until your UUID is on the shop list.",
			"The shop rejects everyone else with uuid not whitelisted."
		}),
		new Entry("1.1.106", new String[]{
			"Shop capes show for every Stray user, not just you.",
			"Changing the cape in the menu updates it for everyone within a couple of seconds."
		}),
		new Entry("1.1.105", new String[]{
			"Own nametag is its own switch on ESP, not inside the Nametags cog."
		}),
		new Entry("1.1.104", new String[]{
			"Own nametag toggle. STRAY Dev only draws with it, and no longer overlaps the name."
		}),
		new Entry("1.1.103", new String[]{
			"STRAY Dev uses vanilla nametag chrome when custom nametags are off."
		}),
		new Entry("1.1.102", new String[]{
			"STRAY Dev and the name share one plate."
		}),
		new Entry("1.1.101", new String[]{
			"STRAY Dev still shows when custom nametags are off."
		}),
		new Entry("1.1.100", new String[]{
			"STRAY Dev uses the menu font and sits on the nametag.",
			"Nametags no longer fade in or out."
		}),
		new Entry("1.1.99", new String[]{
			"Removed the toolbar Reset button.",
			"Adjacent Titanium ESP ores merge into one outline."
		}),
		new Entry("1.1.98", new String[]{
			"Player preview is larger, still inside the You card."
		}),
		new Entry("1.1.97", new String[]{
			"Player preview uses inventory scale so it no longer fills the You card."
		}),
		new Entry("1.1.96", new String[]{
			"Player preview fits inside the You card instead of clipping the head."
		}),
		new Entry("1.1.95", new String[]{
			"Titanium ESP stays inside the named commission area instead of a huge radius around the emissary."
		}),
		new Entry("1.1.94", new String[]{
			"Titanium ESP follows the commission area; Titanium Miner still marks every vein.",
			"Commission HUD bars are back, colored with the percent.",
			"Player preview fills the card and hides armor."
		}),
		new Entry("1.1.93", new String[]{
			"Rounded corners no longer show black gaps from the fill fast-path."
		}),
		new Entry("1.1.92", new String[]{
			"Nametags use the default Minecraft font.",
			"HUD opacity is separate from the click-GUI pane.",
			"Player preview is smaller, follows menu scale, and uses a vanilla nametag above the model."
		}),
		new Entry("1.1.91", new String[]{
			"Removed Efficient Miner prediction.",
			"HUD stars and GUI fills cost less while looking the same."
		}),
		new Entry("1.1.90", new String[]{
			"Mining Spread extras include face, edge, and corner diagonals."
		}),
		new Entry("1.1.89", new String[]{
			"Efficient Miner uses Hypixel's spread math in a 3×3×3, not a vein fill."
		}),
		new Entry("1.1.88", new String[]{
			"Titanium ESP while a Titanium commission is active.",
			"Efficient Miner overlay on the extra blocks Mining Spread will break."
		}),
		new Entry("1.1.87", new String[]{
			"3D preview head stays locked to the body.",
			"Nametag pills fit the text. Compact Dev badge.",
			"Nametag opacity plus a fade when you enter range.",
			"Nick applies to your own F5 tag.",
			"Menu scale 100/90/75/50%. Optional HUD stars."
		}),
		new Entry("1.1.86", new String[]{
			"Bell opens versioned release notes.",
			"Settings panes stay more opaque.",
			"Category divider uses the accent.",
			"Skull/name opens a 3D skin preview.",
			"Nametags on ESP. Node HUD on Nodes."
		}),
		new Entry("1.1.85", new String[]{
			"Settings sheets use the pane fill instead of an accent wash.",
			"Block outline glow has its own color and opacity.",
			"Mining HUD sits on the Mining tab only."
		}),
		new Entry("1.1.84", new String[]{
			"Theme and subsetting popovers use a hairline outline."
		}),
		new Entry("1.1.83", new String[]{
			"Pickaxe ready alert uses the pane fill and accent text."
		}),
		new Entry("1.1.82", new String[]{
			"Click GUI recategorized. Feature cogs open subsettings.",
			"Mining HUD is compact with commissions and ability cooldown."
		}),
		new Entry("1.1.80", new String[]{
			"Backpack and Ender Chest counts fetch on join and /vm rawmats.",
			"Commissions read from the tab list."
		}),
		new Entry("1.1.76", new String[]{
			"Block outline glow is a filled-face silhouette, not a wire cage."
		})
	};

	private ReleaseNotes() {
	}

}

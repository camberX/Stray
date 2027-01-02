package dev.stray.client.render;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mining.CrystalHollowsMap;
import dev.stray.client.mining.ScathaTimer;
import dev.stray.client.ui.HudEditorScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class HudLayout {
	public static final float MARGIN = 8f;
	public static final float SNAP = 6f;
	/** Half the hotbar's width, and how far from it still counts as beside it. */
	private static final float HOTBAR_HALF = 91f;
	private static final float BESIDE_HOTBAR = 60f;
	public static final float SCALE_MIN = 0.50f;
	public static final float SCALE_MAX = 2.00f;

	public enum Id {
		WATERMARK("Watermark"),
		INVENTORY("Inventory"),
		MUSIC("Music"),
		PIP("Picture in picture"),
		RAWMATS("Raw mats"),
		MINING("Mining"),
		SCATHA("Scatha"),
		CRYSTAL_MAP("CH map"),
		COMPOSTER("Composter"),
		PEST_COOLDOWN("Pest cooldown"),
		CROP_FEVER("Crop fever"),
		HOTBAR("Hotbar"),
		HEALTH("Health"),
		HUNGER("Hunger"),
		ARMOR("Armor"),
		AIR("Air"),
		EXPERIENCE("Experience"),
		MOUNT("Mount"),
		SCOREBOARD("Scoreboard"),
		SCOREBOARD_STRIP("Scoreboard strip"),
		PLAYER_HEALTH("Health"),
		PLAYER_DEFENSE("Defense"),
		PLAYER_MANA("Mana"),
		PLAYER_OVERFLOW("Overflow"),
		PLAYER_VITALITY("Vitality"),
		PLAYER_EFFECTIVE("Eff. HP"),
		PLAYER_SPEED("Speed"),
		PLAYER_STACKS("Stacks"),
		PLAYER_SKILL("Skill XP"),
		SLAYER("Slayer"),
		SLAYER_PROFIT("Slayer profit"),
		SLAYER_RNG("Slayer RNG meter"),
		SLAYER_KILLS("Slayer kills"),
		SLAYER_DAGGER("Blaze daggers"),
		SLAYER_PILLAR("Fire pillar"),
		SLAYER_FRENZY("Bloodfrenzy"),
		SLAYER_LEVEL("Slayer level"),
		PARTY_STATS("Party stats"),
		DUNGEON_MAP("Dungeon map"),
		F7_TITLE("F7 titles"),
		F7_LIGHTNING("Lightning timer"),
		F7_TERMINAL("Terminal progress"),
		F7_LEAPED("Leaped"),
		RUN_SPLITS("Run splits"),
		P3_START("P3 start timer"),
		FORGE_CRAFT("Forge planner"),
		FUEL("Drill fuel"),
		CRYSTALS("Crystals"),
		POWDERS("Powders"),
		POWDER_MINING("Powder mining"),
		PROC_TRACKER("Proc tracker"),
		COLLECTION("Collection tracker"),
		PICKAXE_ABILITY("Pickaxe ability"),
		AUTO_HOTBAR("Auto hotbar"),
		M4_TIMER("M4 timer"),
		M4_BEAR("Spirit Bear"),
		M4_SPLITS("Bear splits"),
		M4_STUN("Thorn stun"),
		M4_TAC("Tac timer"),
		M4_RABBITS("Rabbit countdown"),
		M4_OVERKILL("M4 overkill"),
		M4_MOBS("M4 mob counter");

		public final String label;

		Id(String label) {
			this.label = label;
		}
	}

	public record Box(Id id, float x, float y, float w, float h) {
		public float cx() {
			return x + w * 0.5f;
		}

		public float cy() {
			return y + h * 0.5f;
		}

		public float right() {
			return x + w;
		}

		public float bottom() {
			return y + h;
		}

		public boolean contains(double mx, double my) {
			return mx >= x && mx <= x + w && my >= y && my <= y + h;
		}
	}

	public record Snap(float x, float y, Float vLine, Float hLine) {
	}

	private HudLayout() {
	}

	public static boolean editorOpen() {
		return Minecraft.getInstance().gui.screen() instanceof HudEditorScreen;
	}

	public static boolean retired(Id id) {
		return id == Id.HOTBAR
			|| id == Id.HEALTH
			|| id == Id.HUNGER
			|| id == Id.ARMOR
			|| id == Id.AIR
			|| id == Id.EXPERIENCE
			|| id == Id.MOUNT;
	}

	public static List<Box> boxes(Font font, int guiW, int guiH) {
		List<Box> out = new ArrayList<>();
		for (Id id : Id.values()) {
			if (retired(id)) {
				continue;
			}
			out.add(box(id, font, guiW, guiH));
		}
		return out;
	}

	private static int boxTick = Integer.MIN_VALUE;
	private static int boxGuiW;
	private static int boxGuiH;
	private static final Box[] BOX = new Box[Id.values().length];

	/** Whether the element draws its background panel (on unless turned off in the HUD editor). */
	public static boolean background(Id id) {
		PlayerHud.Stat stat = PlayerHud.stat(id);
		if (stat != null) {
			return PlayerHud.background(stat);
		}
		List<String> list = StrayConfig.get().hudNoBackground;
		return list == null || !list.contains(id.name());
	}

	public static void setBackground(Id id, boolean on) {
		PlayerHud.Stat stat = PlayerHud.stat(id);
		if (stat != null) {
			PlayerHud.setBackground(stat, on);
			return;
		}
		StrayConfig config = StrayConfig.get();
		if (config.hudNoBackground == null) {
			config.hudNoBackground = new ArrayList<>();
		}
		config.hudNoBackground.remove(id.name());
		if (!on) {
			config.hudNoBackground.add(id.name());
		}
	}

	public static Box box(Id id, Font font, int guiW, int guiH) {
		return targetBox(id, font, guiW, guiH);
	}

	private static Box targetBox(Id id, Font font, int guiW, int guiH) {
		Minecraft client = Minecraft.getInstance();
		int tick = client.player == null ? -1 : client.player.tickCount;
		if (tick == boxTick && guiW == boxGuiW && guiH == boxGuiH) {
			Box cached = BOX[id.ordinal()];
			if (cached != null) {
				return cached;
			}
		} else {
			boxTick = tick;
			boxGuiW = guiW;
			boxGuiH = guiH;
			Arrays.fill(BOX, null);
		}
		Box made = computeBox(id, font, guiW, guiH);
		BOX[id.ordinal()] = made;
		return made;
	}

	private static Box computeBox(Id id, Font font, int guiW, int guiH) {
		float w = width(id, font);
		float h = height(id, font);
		float x;
		float y;
		StrayConfig config = StrayConfig.get();
		StrayConfig.HudSlot slot = slot(id);
		if (slot != null && placed(slot.x) && placed(slot.y)) {
			adopt(id, slot, w, h, guiW, guiH);
			x = slotX(slot, centred(id), w, guiW);
			y = slotY(slot, h, guiH);
		} else {
			switch (id) {
				case WATERMARK -> {
					x = placed(config.hudWatermarkX) ? config.hudWatermarkX : MARGIN;
					y = placed(config.hudWatermarkY) ? config.hudWatermarkY : MARGIN;
				}
				case INVENTORY -> {
					if (placed(config.hudInventoryX) && placed(config.hudInventoryY)) {
						x = config.hudInventoryX;
						y = config.hudInventoryY;
					} else {
						x = InventoryHudRenderer.defaultX(guiW, w, config.inventoryHudAnchor);
						y = InventoryHudRenderer.defaultY(guiH, h, config.inventoryHudAnchor);
					}
				}
				case MUSIC -> {
					x = placed(config.hudMusicX) ? config.hudMusicX : MARGIN;
					y = placed(config.hudMusicY) ? config.hudMusicY : Math.max(MARGIN, guiH - h - 40);
				}
				case PIP -> {
					x = placed(config.hudPipX) ? config.hudPipX : Math.max(MARGIN, guiW - w - MARGIN);
					y = placed(config.hudPipY) ? config.hudPipY : Math.max(MARGIN, guiH - h - 48);
				}
				case RAWMATS -> {
					x = placed(config.hudRawmatsX) ? config.hudRawmatsX : Math.max(MARGIN, guiW - w - MARGIN);
					y = placed(config.hudRawmatsY) ? config.hudRawmatsY : MARGIN;
				}
				case MINING -> {
					x = placed(config.hudMiningX) ? config.hudMiningX : MARGIN;
					float below = WatermarkRenderer.occupiedHeight();
					y = placed(config.hudMiningY) ? config.hudMiningY : MARGIN + below;
				}
				case SCATHA -> {
					x = MARGIN;
					float below = WatermarkRenderer.occupiedHeight();
					if (config.miningHudOn()) {
						below += MiningHudRenderer.drawHeight() * scale(Id.MINING) + 4;
					}
					y = MARGIN + below;
				}
				case CRYSTAL_MAP -> {
					x = placed(config.hudCrystalMapX) ? config.hudCrystalMapX : Math.max(MARGIN, guiW - w - MARGIN);
					y = placed(config.hudCrystalMapY) ? config.hudCrystalMapY : MARGIN;
				}
				case COMPOSTER -> {
					x = placed(config.hudComposterX) ? config.hudComposterX : MARGIN;
					float below = WatermarkRenderer.occupiedHeight();
					if (config.miningHudOn()) {
						below += MiningHudRenderer.drawHeight() * scale(Id.MINING) + 4;
					}
					below += scathaOffset(font);
					y = placed(config.hudComposterY) ? config.hudComposterY : MARGIN + below;
				}
				case PEST_COOLDOWN, CROP_FEVER -> {
					x = MARGIN;
					y = gardenDefaultY(id, config);
				}
				default -> {
					x = defaultX(id, font, guiW, w);
					y = defaultY(id, font, guiH, h);
				}
			}
		}
		x = Mth.clamp(x, 0f, Math.max(0f, guiW - w));
		// A long array list runs off the bottom rather than being pushed up over the scoreboard.
		y = Mth.clamp(y, 0f, Math.max(0f, guiH - h));
		return new Box(id, x, y, w, h);
	}

	public static void apply(GuiGraphicsExtractor graphics, Font font, Id id, Runnable draw) {
		Box box = box(id, font, graphics.guiWidth(), graphics.guiHeight());
		float scale = scale(id);
		HudGlow.draw(graphics, box);
		graphics.pose().pushMatrix();
		graphics.pose().translate(box.x(), box.y());
		if (scale != 1.0f) {
			graphics.pose().scale(scale, scale);
		}
		HudChrome.element(id);
		try {
			draw.run();
		} finally {
			HudChrome.element(null);
			graphics.pose().popMatrix();
		}
	}

	public static void set(Id id, float x, float y) {
		boxTick = Integer.MIN_VALUE;
		StrayConfig config = StrayConfig.get();
		StrayConfig.HudSlot slot = slot(id);
		if (slot != null) {
			Minecraft client = Minecraft.getInstance();
			slot.w = width(id, client.font);
			slot.h = height(id, client.font);
			slot.x = centred(id) ? x + slot.w * 0.5f : x;
			slot.y = y;
			slot.screenW = client.getWindow().getGuiScaledWidth();
			slot.screenH = client.getWindow().getGuiScaledHeight();
			return;
		}
		switch (id) {
			case WATERMARK -> {
				config.hudWatermarkX = x;
				config.hudWatermarkY = y;
			}
			case INVENTORY -> {
				config.hudInventoryX = x;
				config.hudInventoryY = y;
			}
			case MUSIC -> {
				config.hudMusicX = x;
				config.hudMusicY = y;
			}
			case PIP -> {
				config.hudPipX = x;
				config.hudPipY = y;
			}
			case RAWMATS -> {
				config.hudRawmatsX = x;
				config.hudRawmatsY = y;
			}
			case MINING -> {
				config.hudMiningX = x;
				config.hudMiningY = y;
			}
			case CRYSTAL_MAP -> {
				config.hudCrystalMapX = x;
				config.hudCrystalMapY = y;
			}
			case COMPOSTER -> {
				config.hudComposterX = x;
				config.hudComposterY = y;
			}
			default -> {
			}
		}
	}

	public static float scale(Id id) {
		StrayConfig config = StrayConfig.get();
		StrayConfig.HudSlot slot = slot(id);
		if (slot != null) {
			return StrayConfig.clampHudScale(slot.scale);
		}
		return switch (id) {
			case WATERMARK -> StrayConfig.clampHudScale(config.hudWatermarkScale);
			case INVENTORY -> StrayConfig.clampHudScale(config.inventoryHudScale);
			case MUSIC -> StrayConfig.clampHudScale(config.hudMusicScale);
			case PIP -> StrayConfig.clampHudScale(config.hudPipScale);
			case RAWMATS -> StrayConfig.clampHudScale(config.hudRawmatsScale);
			case MINING -> StrayConfig.clampHudScale(config.hudMiningScale);
			case CRYSTAL_MAP -> StrayConfig.clampHudScale(config.hudCrystalMapScale);
			case COMPOSTER -> StrayConfig.clampHudScale(config.hudComposterScale);
			default -> 1.0f;
		};
	}

	public static void setScale(Id id, float scale) {
		boxTick = Integer.MIN_VALUE;
		float value = StrayConfig.clampHudScale(scale);
		StrayConfig config = StrayConfig.get();
		StrayConfig.HudSlot slot = slot(id);
		if (slot != null) {
			slot.scale = value;
			return;
		}
		switch (id) {
			case WATERMARK -> config.hudWatermarkScale = value;
			case INVENTORY -> config.inventoryHudScale = value;
			case MUSIC -> config.hudMusicScale = value;
			case PIP -> config.hudPipScale = value;
			case RAWMATS -> config.hudRawmatsScale = value;
			case MINING -> config.hudMiningScale = value;
			case CRYSTAL_MAP -> config.hudCrystalMapScale = value;
			case COMPOSTER -> config.hudComposterScale = value;
			default -> {
			}
		}
	}

	public static void reset(Id id) {
		boxTick = Integer.MIN_VALUE;
		StrayConfig config = StrayConfig.get();
		StrayConfig.HudSlot slot = slot(id);
		if (slot != null) {
			slot.x = -1f;
			slot.y = -1f;
			return;
		}
		switch (id) {
			case WATERMARK -> {
				config.hudWatermarkX = -1f;
				config.hudWatermarkY = -1f;
			}
			case INVENTORY -> {
				config.hudInventoryX = -1f;
				config.hudInventoryY = -1f;
			}
			case MUSIC -> {
				config.hudMusicX = -1f;
				config.hudMusicY = -1f;
			}
			case PIP -> {
				config.hudPipX = -1f;
				config.hudPipY = -1f;
			}
			case RAWMATS -> {
				config.hudRawmatsX = -1f;
				config.hudRawmatsY = -1f;
			}
			case MINING -> {
				config.hudMiningX = -1f;
				config.hudMiningY = -1f;
			}
			case CRYSTAL_MAP -> {
				config.hudCrystalMapX = -1f;
				config.hudCrystalMapY = -1f;
			}
			case COMPOSTER -> {
				config.hudComposterX = -1f;
				config.hudComposterY = -1f;
			}
			default -> {
			}
		}
	}

	public static boolean enabled(Id id) {
		StrayConfig config = StrayConfig.get();
		return switch (id) {
			case WATERMARK -> config.watermarkEnabled;
			case INVENTORY -> config.inventoryHudEnabled;
			case MUSIC -> config.musicHudEnabled;
			case PIP -> config.pipEnabled;
			case RAWMATS -> config.rawmatsHudEnabled;
			case MINING -> config.miningHudOn();
			case SCATHA -> config.scathaOn();
			case CRYSTAL_MAP -> config.chMapOn();
			case COMPOSTER -> config.composterHudEnabled;
			case PEST_COOLDOWN -> config.pestCooldownHudEnabled;
			case CROP_FEVER -> config.cropFeverHudEnabled;
			case DUNGEON_MAP -> config.dungeonMapEnabled;
			case F7_TITLE -> config.f7TitlesEnabled && (config.f7CrystalTitles || config.f7WitherTitles || config.f7LightningTimer);
			case F7_LIGHTNING -> config.f7TitlesEnabled && config.f7LightningTimer;
			case F7_TERMINAL -> config.f7TitlesEnabled && config.f7TerminalTitles;
			case F7_LEAPED -> config.f7TitlesEnabled && config.f7LeapCounter;
			case RUN_SPLITS -> config.runSplits;
			case P3_START -> config.p3StartTimer;
			case FORGE_CRAFT -> config.forgeOn();
			case FUEL -> config.fuelOn();
			case CRYSTALS -> config.crystalsOn();
			case POWDERS -> config.powdersOn();
			case POWDER_MINING -> config.powderHudOn();
			case PROC_TRACKER -> config.miningFx.trackerHud;
			case COLLECTION -> config.collectionHud;
			case PICKAXE_ABILITY -> config.pickaxeAbilityOn();
			case AUTO_HOTBAR -> !dev.stray.Edition.LEGIT && config.autoHotbar && config.autoHotbarHud;
			case M4_TIMER, M4_BEAR, M4_SPLITS, M4_STUN, M4_TAC, M4_RABBITS, M4_OVERKILL, M4_MOBS -> dev.stray.client.dungeon.m4.M4Hud.enabled(id);
			case HOTBAR, HEALTH, HUNGER, ARMOR, AIR, EXPERIENCE, MOUNT -> false;
			case SCOREBOARD -> config.hudScoreboard && config.scoreboardStyle != 1;
			case SCOREBOARD_STRIP -> config.hudScoreboard && config.scoreboardStyle == 1;
			case PLAYER_HEALTH, PLAYER_DEFENSE, PLAYER_MANA, PLAYER_OVERFLOW, PLAYER_VITALITY, PLAYER_EFFECTIVE, PLAYER_SPEED, PLAYER_STACKS, PLAYER_SKILL -> PlayerHud.enabled(id);
			case SLAYER, SLAYER_PROFIT, SLAYER_RNG, SLAYER_KILLS, SLAYER_DAGGER, SLAYER_PILLAR, SLAYER_FRENZY, SLAYER_LEVEL -> SlayerHudRenderer.configured(id);
			case PARTY_STATS -> config.partyFinderStats && config.partyStatsMode != 1;
		};
	}

	public static Snap snap(float x, float y, float w, float h, Id moving, List<Box> others, int guiW, int guiH, boolean free) {
		x = Mth.clamp(x, 0f, Math.max(0f, guiW - w));
		y = Mth.clamp(y, 0f, Math.max(0f, guiH - h));
		if (free) {
			return new Snap(x, y, null, null);
		}
		List<Guide> vertical = new ArrayList<>();
		List<Guide> horizontal = new ArrayList<>();
		addV(vertical, MARGIN, MARGIN);
		addV(vertical, guiW - w - MARGIN, guiW - MARGIN);
		addV(vertical, (guiW - w) * 0.5f, guiW * 0.5f);
		addH(horizontal, MARGIN, MARGIN);
		addH(horizontal, guiH - h - MARGIN, guiH - MARGIN);
		addH(horizontal, (guiH - h) * 0.5f, guiH * 0.5f);
		for (Box other : others) {
			if (other.id() == moving) {
				continue;
			}
			addV(vertical, other.x(), other.x());
			addV(vertical, other.right() - w, other.right());
			addV(vertical, other.cx() - w * 0.5f, other.cx());
			addV(vertical, other.right(), other.right());
			addV(vertical, other.x() - w, other.x());
			addH(horizontal, other.y(), other.y());
			addH(horizontal, other.bottom() - h, other.bottom());
			addH(horizontal, other.cy() - h * 0.5f, other.cy());
			addH(horizontal, other.bottom(), other.bottom());
			addH(horizontal, other.y() - h, other.y());
		}
		Float vLine = null;
		Float hLine = null;
		Guide bestV = nearest(vertical, x);
		if (bestV != null) {
			x = bestV.value;
			vLine = bestV.line;
		}
		Guide bestH = nearest(horizontal, y);
		if (bestH != null) {
			y = bestH.value;
			hLine = bestH.line;
		}
		x = Mth.clamp(x, 0f, Math.max(0f, guiW - w));
		y = Mth.clamp(y, 0f, Math.max(0f, guiH - h));
		return new Snap(x, y, vLine, hLine);
	}

	private static StrayConfig.HudSlot slot(Id id) {
		StrayConfig config = StrayConfig.get();
		return switch (id) {
			case HOTBAR -> config.slotHotbar;
			case HEALTH -> config.slotHealth;
			case HUNGER -> config.slotHunger;
			case ARMOR -> config.slotArmor;
			case AIR -> config.slotAir;
			case EXPERIENCE -> config.slotExperience;
			case MOUNT -> config.slotMount;
			case SCOREBOARD -> config.slotScoreboard;
			case SCOREBOARD_STRIP -> config.slotScoreboardStrip;
			case PLAYER_HEALTH, PLAYER_DEFENSE, PLAYER_MANA, PLAYER_OVERFLOW, PLAYER_VITALITY, PLAYER_EFFECTIVE, PLAYER_SPEED, PLAYER_STACKS, PLAYER_SKILL -> PlayerHud.slot(id);
			case PEST_COOLDOWN -> config.slotGardenPest;
			case CROP_FEVER -> config.slotGardenFever;
			case SCATHA -> config.slotScatha;
			case DUNGEON_MAP -> config.slotDungeonMap;
			case F7_TITLE -> config.slotF7Title;
			case F7_LIGHTNING -> config.slotF7Lightning;
			case F7_TERMINAL -> config.slotF7Terminal;
			case F7_LEAPED -> config.slotF7Leaped;
			case RUN_SPLITS -> config.slotRunSplits;
			case P3_START -> config.slotP3Start;
			case FORGE_CRAFT -> config.slotForgeCraft;
			case FUEL -> config.slotFuel;
			case CRYSTALS -> config.slotCrystals;
			case POWDERS -> config.slotPowders;
			case POWDER_MINING -> config.slotPowderMining;
			case PROC_TRACKER -> config.slotProcTracker;
			case COLLECTION -> config.slotCollection;
			case PICKAXE_ABILITY -> config.slotPickaxeAbility;
			case AUTO_HOTBAR -> config.slotAutoHotbar;
			case M4_TIMER -> config.slotM4Timer;
			case M4_BEAR -> config.slotM4Bear;
			case M4_SPLITS -> config.slotM4Splits;
			case M4_STUN -> config.slotM4Stun;
			case M4_TAC -> config.slotM4Tac;
			case M4_RABBITS -> config.slotM4Rabbits;
			case M4_OVERKILL -> config.slotM4Overkill;
			case M4_MOBS -> config.slotM4Mobs;
			case SLAYER -> config.slotSlayer;
			case SLAYER_PROFIT -> config.slotSlayerProfit;
			case SLAYER_RNG -> config.slotSlayerRng;
			case SLAYER_KILLS -> config.slotSlayerKills;
			case SLAYER_DAGGER -> config.slotSlayerDagger;
			case SLAYER_PILLAR -> config.slotSlayerPillar;
			case SLAYER_FRENZY -> config.slotSlayerFrenzy;
			case SLAYER_LEVEL -> config.slotSlayerLevel;
			case PARTY_STATS -> config.slotPartyStats;
			default -> null;
		};
	}

	private static float gardenDefaultY(Id id, StrayConfig config) {
		float below = WatermarkRenderer.occupiedHeight();
		if (config.miningHudOn()) {
			below += MiningHudRenderer.drawHeight() * scale(Id.MINING) + 4;
		}
		below += scathaOffset(null);
		if (config.composterHudEnabled) {
			below += ComposterHudRenderer.drawHeight() * scale(Id.COMPOSTER) + 4;
		}
		Id[] order = {Id.PEST_COOLDOWN, Id.CROP_FEVER};
		boolean[] on = {
			config.pestCooldownHudEnabled,
			config.cropFeverHudEnabled
		};
		for (int i = 0; i < order.length; i++) {
			if (order[i] == id) {
				break;
			}
			if (on[i]) {
				below += height(order[i], null) + 4;
			}
		}
		return MARGIN + below;
	}

	private static float defaultX(Id id, Font font, int guiW, float w) {
		return switch (id) {
			case HOTBAR, SCOREBOARD_STRIP -> (guiW - w) * 0.5f;
			case PLAYER_HEALTH, PLAYER_DEFENSE, PLAYER_MANA, PLAYER_OVERFLOW, PLAYER_VITALITY, PLAYER_EFFECTIVE, PLAYER_SPEED, PLAYER_STACKS, PLAYER_SKILL -> PlayerHud.defaultX(id, guiW, w);
			case HEALTH, ARMOR -> guiW * 0.5f - 91;
			case HUNGER, AIR, MOUNT -> guiW * 0.5f + 91 - w;
			case EXPERIENCE -> (guiW - w) * 0.5f;
			case SCOREBOARD, DUNGEON_MAP, RUN_SPLITS -> guiW - w - MARGIN;
			case F7_TITLE, F7_LIGHTNING, F7_TERMINAL, F7_LEAPED, AUTO_HOTBAR, P3_START -> (guiW - w) * 0.5f;
			case SLAYER, SLAYER_PROFIT, SLAYER_RNG, SLAYER_KILLS, SLAYER_LEVEL -> guiW - w - MARGIN;
			case PARTY_STATS -> MARGIN;
			case SLAYER_DAGGER, SLAYER_PILLAR, SLAYER_FRENZY -> (guiW - w) * 0.5f;
			case M4_TIMER, M4_BEAR, M4_SPLITS, M4_STUN, M4_TAC, M4_RABBITS, M4_OVERKILL, M4_MOBS -> dev.stray.client.dungeon.m4.M4Hud.defaultX(id, guiW, w);
			default -> MARGIN;
		};
	}

	private static float defaultY(Id id, Font font, int guiH, float h) {
		float hotbar = guiH - HotbarHudRenderer.HEIGHT - 3;
		float xp = hotbar - 1 - StatusHudRenderer.XP_BOX_H * scale(Id.EXPERIENCE);
		float status = xp - 4 - StatusHudRenderer.BAR_H * scale(Id.HEALTH);
		return switch (id) {
			case HOTBAR -> hotbar;
			case EXPERIENCE -> xp;
			case HEALTH, HUNGER, MOUNT -> status;
			case ARMOR, AIR -> status - 3 - h;
			case SCOREBOARD -> MARGIN;
			case SCOREBOARD_STRIP -> ScoreboardStrip.defaultY(guiH);
			case PLAYER_HEALTH, PLAYER_DEFENSE, PLAYER_MANA, PLAYER_OVERFLOW, PLAYER_VITALITY, PLAYER_EFFECTIVE, PLAYER_SPEED, PLAYER_STACKS, PLAYER_SKILL -> PlayerHud.defaultY(id, guiH, h);
			case DUNGEON_MAP -> guiH * 0.5f - h * 0.5f;
			case RUN_SPLITS -> guiH * 0.3f;
			case P3_START -> guiH * 0.5f - 14f - h;
			case FORGE_CRAFT -> guiH * 0.25f;
			case FUEL -> guiH * 0.5f + 44f;
			case CRYSTALS -> guiH * 0.55f;
			case POWDERS -> guiH * 0.68f;
			case POWDER_MINING -> guiH * 0.79f;
			case PROC_TRACKER -> guiH * 0.584f;
			case COLLECTION -> guiH * 0.30f;
			case PICKAXE_ABILITY -> guiH * 0.40f;
			case AUTO_HOTBAR -> guiH * 0.5f + 30f;
			case M4_TIMER, M4_BEAR, M4_SPLITS, M4_STUN, M4_TAC, M4_RABBITS, M4_OVERKILL, M4_MOBS -> dev.stray.client.dungeon.m4.M4Hud.defaultY(id, guiH);
			case F7_TITLE -> guiH * 0.5f - Math.round(guiH * 0.056f) - 2f;
			case F7_LIGHTNING -> guiH * 0.5f - guiH / 13f - 2f;
			case F7_TERMINAL -> guiH * 0.5f + 30f;
			case F7_LEAPED -> guiH * 0.5f + 56f;
			case SLAYER, SLAYER_PROFIT, SLAYER_RNG, SLAYER_KILLS, SLAYER_LEVEL -> slayerDefaultY(id, font, guiH);
			case PARTY_STATS -> (guiH - h) * 0.22f;
			case SLAYER_DAGGER -> guiH * 0.5f + 18f;
			case SLAYER_FRENZY -> guiH * 0.5f + 62f;
			case SLAYER_PILLAR -> guiH * 0.5f + 18f + (enabled(Id.SLAYER_DAGGER) ? height(Id.SLAYER_DAGGER, font) + 4f : 0f);
			default -> MARGIN;
		};
	}

	private static float slayerDefaultY(Id id, Font font, int guiH) {
		float y = guiH * 0.22f;
		for (Id other : new Id[] {Id.SLAYER, Id.SLAYER_LEVEL, Id.SLAYER_RNG, Id.SLAYER_KILLS, Id.SLAYER_PROFIT}) {
			if (other == id) {
				break;
			}
			if (enabled(other)) {
				y += height(other, font) + 4f;
			}
		}
		return y;
	}

	private static void addV(List<Guide> list, float value, float line) {
		list.add(new Guide(value, line));
	}

	private static void addH(List<Guide> list, float value, float line) {
		list.add(new Guide(value, line));
	}

	private static Guide nearest(List<Guide> guides, float current) {
		Guide best = null;
		float bestDist = SNAP;
		for (Guide guide : guides) {
			float dist = Math.abs(guide.value - current);
			if (dist <= bestDist) {
				bestDist = dist;
				best = guide;
			}
		}
		return best;
	}

	private static float width(Id id, Font font) {
		// Also asked for outside the HUD pass (the HUD editor): measured in the HUD's font all the same.
		boolean before = HudChrome.measure(true);
		try {
			return measuredWidth(id, font);
		} finally {
			HudChrome.measure(before);
		}
	}

	private static float measuredWidth(Id id, Font font) {
		float scale = scale(id);
		return switch (id) {
			case WATERMARK -> WatermarkRenderer.width(font) * scale;
			case INVENTORY -> InventoryHudRenderer.drawWidth() * scale;
			case MUSIC -> MusicHudRenderer.drawWidth() * scale;
			case PIP -> PipHudRenderer.drawWidth() * scale;
			case RAWMATS -> RawmatsHudRenderer.drawWidth() * scale;
			case MINING -> MiningHudRenderer.drawWidth() * scale;
			case SCATHA -> MiningHudRenderer.scathaWidth(font) * scale;
			case CRYSTAL_MAP -> CrystalHollowsMap.drawWidth() * scale;
			case COMPOSTER -> ComposterHudRenderer.drawWidth() * scale;
			case PEST_COOLDOWN -> GardenHudRenderer.pestCooldownWidth(font) * scale;
			case CROP_FEVER -> GardenHudRenderer.cropFeverWidth(font) * scale;
			case DUNGEON_MAP -> dev.stray.client.dungeon.map.MapRenderer.SIZE * scale;
			case F7_TITLE, F7_LIGHTNING, F7_TERMINAL, F7_LEAPED -> dev.stray.client.dungeon.F7Titles.boxWidth(id) * scale;
			case RUN_SPLITS -> dev.stray.client.dungeon.RunSplits.width(font) * scale;
			case P3_START -> dev.stray.client.dungeon.P3StartTimer.width(font) * scale;
			case FORGE_CRAFT -> ForgeCraftHud.drawWidth() * scale;
			case FUEL -> FuelHud.width() * scale;
			case CRYSTALS -> CrystalHud.width() * scale;
			case POWDERS -> PowderHud.width() * scale;
			case POWDER_MINING -> PowderMiningHud.width() * scale;
			case PROC_TRACKER -> dev.stray.client.mining.fx.ProcTracker.size(editorOpen())[0] * scale;
			case COLLECTION -> CollectionHud.width() * scale;
			case PICKAXE_ABILITY -> PickaxeAbilityHud.width() * scale;
			case AUTO_HOTBAR -> dev.stray.Edition.LEGIT ? 0f : dev.stray.client.item.AutoHotbar.width(font) * scale;
			case M4_TIMER, M4_BEAR, M4_SPLITS, M4_STUN, M4_TAC, M4_RABBITS, M4_OVERKILL, M4_MOBS -> dev.stray.client.dungeon.m4.M4Hud.width(id, font) * scale;
			case HOTBAR -> HotbarHudRenderer.drawWidth() * scale;
			case HEALTH, HUNGER, ARMOR, AIR, MOUNT -> StatusHudRenderer.BAR_W * scale;
			case EXPERIENCE -> StatusHudRenderer.xpWidth() * scale;
			case SCOREBOARD -> ScoreboardHudRenderer.drawWidth(font) * scale;
			case SCOREBOARD_STRIP -> ScoreboardStrip.width(font) * scale;
			case PLAYER_HEALTH, PLAYER_DEFENSE, PLAYER_MANA, PLAYER_OVERFLOW, PLAYER_VITALITY, PLAYER_EFFECTIVE, PLAYER_SPEED, PLAYER_STACKS, PLAYER_SKILL -> PlayerHud.width(id, font) * scale;
			case SLAYER, SLAYER_PROFIT, SLAYER_RNG, SLAYER_KILLS, SLAYER_DAGGER, SLAYER_PILLAR, SLAYER_FRENZY, SLAYER_LEVEL -> SlayerHudRenderer.width(id, font) * scale;
			case PARTY_STATS -> dev.stray.client.dungeon.PartyStatsCard.WIDTH * scale;
		};
	}

	private static float height(Id id, Font font) {
		float scale = scale(id);
		return switch (id) {
			case WATERMARK -> WatermarkRenderer.height() * scale;
			case INVENTORY -> InventoryHudRenderer.drawHeight() * scale;
			case MUSIC -> MusicHudRenderer.drawHeight() * scale;
			case PIP -> PipHudRenderer.drawHeight() * scale;
			case RAWMATS -> RawmatsHudRenderer.drawHeight() * scale;
			case MINING -> MiningHudRenderer.drawHeight() * scale;
			case SCATHA -> MiningHudRenderer.scathaHeight() * scale;
			case CRYSTAL_MAP -> CrystalHollowsMap.drawHeight() * scale;
			case COMPOSTER -> ComposterHudRenderer.drawHeight() * scale;
			case PEST_COOLDOWN -> GardenHudRenderer.pestCooldownHeight() * scale;
			case CROP_FEVER -> GardenHudRenderer.cropFeverHeight() * scale;
			case DUNGEON_MAP -> dev.stray.client.dungeon.map.MapRenderer.height() * scale;
			case F7_TITLE, F7_LIGHTNING, F7_TERMINAL, F7_LEAPED -> dev.stray.client.dungeon.F7Titles.boxHeight(id) * scale;
			case RUN_SPLITS -> dev.stray.client.dungeon.RunSplits.height() * scale;
			case P3_START -> dev.stray.client.dungeon.P3StartTimer.height() * scale;
			case FORGE_CRAFT -> ForgeCraftHud.drawHeight() * scale;
			case FUEL -> FuelHud.height() * scale;
			case CRYSTALS -> CrystalHud.height() * scale;
			case POWDERS -> PowderHud.height() * scale;
			case POWDER_MINING -> PowderMiningHud.height() * scale;
			case PROC_TRACKER -> dev.stray.client.mining.fx.ProcTracker.size(editorOpen())[1] * scale;
			case COLLECTION -> CollectionHud.height() * scale;
			case PICKAXE_ABILITY -> PickaxeAbilityHud.height() * scale;
			case AUTO_HOTBAR -> 9f * scale;
			case M4_TIMER, M4_BEAR, M4_SPLITS, M4_STUN, M4_TAC, M4_RABBITS, M4_OVERKILL, M4_MOBS -> dev.stray.client.dungeon.m4.M4Hud.height(id) * scale;
			case HOTBAR -> HotbarHudRenderer.HEIGHT * scale;
			case HEALTH, HUNGER, ARMOR, AIR, MOUNT -> StatusHudRenderer.BAR_H * scale;
			case EXPERIENCE -> StatusHudRenderer.XP_BOX_H * scale;
			case SCOREBOARD -> ScoreboardHudRenderer.drawHeight(font) * scale;
			case SCOREBOARD_STRIP -> ScoreboardStrip.height(font) * scale;
			case PLAYER_HEALTH, PLAYER_DEFENSE, PLAYER_MANA, PLAYER_OVERFLOW, PLAYER_VITALITY, PLAYER_EFFECTIVE, PLAYER_SPEED, PLAYER_STACKS, PLAYER_SKILL -> PlayerHud.height(id) * scale;
			case SLAYER, SLAYER_PROFIT, SLAYER_RNG, SLAYER_KILLS, SLAYER_DAGGER, SLAYER_PILLAR, SLAYER_FRENZY, SLAYER_LEVEL -> SlayerHudRenderer.height(id) * scale;
			case PARTY_STATS -> dev.stray.client.dungeon.PartyStatsCard.height(font) * scale;
		};
	}

	/** Elements whose width changes with what they show keep their middle in place, not their left edge. */
	private static boolean centred(Id id) {
		return id == Id.SCOREBOARD_STRIP || id == Id.PLAYER_SKILL;
	}

	/**
	 * A player HUD position saved without its screen size: the first screen it fits on is taken as
	 * the one it was placed on, so it holds from then on without being dragged again.
	 */
	private static void adopt(Id id, StrayConfig.HudSlot slot, float w, float h, int guiW, int guiH) {
		float left = centred(id) ? slot.x - w * 0.5f : slot.x;
		if (slot.screenW > 0 || PlayerHud.stat(id) == null || left + w > guiW || slot.y + h > guiH) {
			return;
		}
		slot.w = w;
		slot.h = h;
		slot.screenW = guiW;
		slot.screenH = guiH;
		StrayConfig.get().save();
	}

	/**
	 * Where a placed element goes on a screen this wide. It keeps its distance to what it was next
	 * to when it was placed: the left or right edge, or the hotbar in the middle. Beside the hotbar
	 * and on the right it also keeps the edge facing that when its own width changes.
	 */
	private static float slotX(StrayConfig.HudSlot slot, boolean centred, float w, int guiW) {
		float left = centred ? slot.x - slot.w * 0.5f : slot.x;
		if (slot.screenW <= 0) {
			return centred ? slot.x - w * 0.5f : left;
		}
		float right = left + slot.w;
		float rightGap = slot.screenW - right;
		int middle = slot.screenW / 2;
		float hotbarGap = Math.max(0f, Math.max(middle - HOTBAR_HALF - right, left - middle - HOTBAR_HALF));
		boolean besideHotbar = fromBottom(slot) && hotbarGap <= BESIDE_HOTBAR && Math.min(left, rightGap) > MARGIN;
		boolean toMiddle = besideHotbar || hotbarGap <= Math.min(left, rightGap);
		boolean toRight = !toMiddle && rightGap < left;
		int moved = toMiddle ? guiW / 2 - middle : toRight ? guiW - slot.screenW : 0;
		if (centred) {
			return slot.x + moved - w * 0.5f;
		}
		boolean keepRight = toRight || toMiddle && right <= middle - HOTBAR_HALF;
		return (keepRight ? right - w : left) + moved;
	}

	/** The same for the height: the top or bottom edge, or the crosshair for what is right by it. */
	private static float slotY(StrayConfig.HudSlot slot, float h, int guiH) {
		if (slot.screenH <= 0) {
			return slot.y;
		}
		if (byCrosshair(slot)) {
			return slot.y + guiH / 2 - slot.screenH / 2;
		}
		return fromBottom(slot) ? guiH - slot.screenH + slot.y + slot.h - h : slot.y;
	}

	private static boolean byCrosshair(StrayConfig.HudSlot slot) {
		int middle = slot.screenH / 2;
		float gap = Math.max(0f, Math.max(slot.y - middle, middle - slot.y - slot.h));
		return gap * 3f < Math.min(slot.y, slot.screenH - slot.y - slot.h);
	}

	private static boolean fromBottom(StrayConfig.HudSlot slot) {
		return !byCrosshair(slot) && slot.screenH - slot.y - slot.h < slot.y;
	}

	/** Dragged somewhere in the HUD editor (only for elements with their own slot). */
	static boolean moved(Id id) {
		StrayConfig.HudSlot slot = slot(id);
		return slot != null && placed(slot.x) && placed(slot.y);
	}

	private static boolean placed(float value) {
		return value >= 0f;
	}

	private static boolean scathaInColumn() {
		return StrayConfig.get().scathaOn() && (ScathaTimer.active() || editorOpen());
	}

	private static float scathaOffset(Font font) {
		if (!scathaInColumn()) {
			return 0f;
		}
		return height(Id.SCATHA, font) + 4f;
	}

	private record Guide(float value, float line) {
	}
}

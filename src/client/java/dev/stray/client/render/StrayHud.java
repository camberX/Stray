package dev.stray.client.render;

import dev.stray.Edition;
import dev.stray.Stray;
import dev.stray.client.EditionGate;
import dev.stray.client.dungeon.EtherwarpAim;
import dev.stray.client.dungeon.F7Titles;
import dev.stray.client.dungeon.P3StartTimer;
import dev.stray.client.dungeon.PartyStatsCard;
import dev.stray.client.dungeon.RunSplits;
import dev.stray.client.dungeon.TerminalHighlight;
import dev.stray.client.dungeon.autoleap.LeapToasts;
import dev.stray.client.dungeon.m4.M4Hud;
import dev.stray.client.dungeon.map.DungeonMapHud;
import dev.stray.client.editor.EditorHud;
import dev.stray.client.farming.FarmingHud;
import dev.stray.client.hud.StrayTitle;
import dev.stray.client.hunting.LassoReel;
import dev.stray.client.item.AutoHotbar;
import dev.stray.client.mining.CrystalHollowsMap;
import dev.stray.client.mining.CrystalHollowsRenderer;
import dev.stray.client.mining.MetalDetector;
import dev.stray.client.mining.fx.MiningFx;
import dev.stray.client.movement.CommandRings;
import dev.stray.client.slayer.SlayerWorld;
import dev.stray.client.ui.SignatureMenu;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;

/**
 * One HUD layer after the vanilla bars / boss bar. Attaching a layer to chat,
 * hotbar, or scoreboard made Fabric wrap those vanilla extracts and Spark
 * billed Stray's overlays (and empty before-hooks) as fabric-rendering-v1.
 */
public final class StrayHud {
	private StrayHud() {
	}

	/** Vanilla's chat renderer, moved so it draws before (under) the action bar. */
	private static HudElement chat;

	public static void init() {
		// The chat draws after the action bar in vanilla, so long chat covered it. Move it in
		// front of the action bar instead: same renderer, drawn first.
		HudElementRegistry.replaceElement(VanillaHudElements.CHAT, original -> {
			chat = original;
			return (graphics, delta) -> {
			};
		});
		HudElementRegistry.attachElementBefore(VanillaHudElements.OVERLAY_MESSAGE, Stray.id("chat_under_action_bar"), (graphics, delta) -> {
			// The world editor hides chat lines, until chat is opened.
			if (chat != null && (!EditionGate.editorActive() || Minecraft.getInstance().gui.screen() instanceof ChatScreen)) {
				chat.extractRenderState(graphics, delta);
			}
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, Stray.id("hud"), StrayHud::extract);
	}

	private static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		if (EditionGate.editorActive()) {
			// The editor workspace replaces the HUD while it is open; drawn outside the HUD pass so
			// it keeps the menu font.
			EditorHud.extract(graphics, delta);
			return;
		}
		SignatureMenu.dimUnderHud(graphics);
		HudChrome.beginHud();
		try {
			extractHud(graphics, delta);
		} finally {
			HudChrome.endHud();
		}
	}

	private static void extractHud(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		if (VanillaHud.customScoreboard()) {
			ScoreboardHudRenderer.extract(graphics);
		}
		F7Titles.render(graphics, graphics.guiWidth(), graphics.guiHeight());
		FarmingHud.extract(graphics, delta);
		NametagRenderer.extract(graphics, delta);
		PestEspRenderer.extract(graphics);
		EntityBoxEsp.extract(graphics, delta);
		EntityHealthBars.extract(graphics, delta);
		CrystalHollowsRenderer.extract(graphics, delta);
		CrystalHollowsMap.extract(graphics, delta);
		// The map leaves itself set as the element being drawn.
		HudChrome.element(null);
		MetalDetector.extract(graphics);
		if (!Edition.LEGIT) {
			EtherwarpAim.extract(graphics);
		}
		TerminalHighlight.extract(graphics, delta);
		M4Hud.extract(graphics);
		RunSplits.extract(graphics);
		P3StartTimer.extract(graphics);
		if (!Edition.LEGIT) {
			AutoHotbar.extract(graphics);
			CommandRings.extract(graphics, delta);
			LeapToasts.extract(graphics);
		}
		EditorHud.extract(graphics, delta);
		WatermarkRenderer.extract(graphics);
		MusicHudRenderer.extract(graphics, delta);
		PipHudRenderer.extract(graphics);
		DungeonMapHud.extract(graphics, delta);
		RawmatsHudRenderer.extract(graphics);
		ForgeCraftHud.extract(graphics);
		FuelHud.extract(graphics);
		CrystalHud.extract(graphics);
		PowderHud.extract(graphics);
		PowderMiningHud.extract(graphics);
		CollectionHud.extract(graphics);
		CorpseProfitHud.extract(graphics);
		PickaxeAbilityHud.extract(graphics);
		MiningFx.extract(graphics);
		InventoryHudRenderer.extract(graphics);
		PlayerHud.extract(graphics);
		MiningHudRenderer.extract(graphics);
		ComposterHudRenderer.extract(graphics);
		GardenHudRenderer.extract(graphics);
		LassoReel.extract(graphics);
		SlayerHudRenderer.extract(graphics);
		PartyStatsCard.extract(graphics);
		SlayerWorld.extract(graphics);
		StrayTitle.extract(graphics);
	}
}

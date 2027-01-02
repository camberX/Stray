package dev.stray.client.hunting;

import dev.stray.Edition;
import dev.stray.client.combat.OdinClicks;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.ItemAppearance;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.visual.NickHider;
import dev.stray.client.visual.NickSteal;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;

/**
 * While a lasso is held, mirror the pull bar above the leashed creature.
 * The first tick that bar says REEL sends one right click.
 */
public final class LassoReel {
	private static final int REARM_TICKS = 8;
	private static final String REEL = "§e§lREEL";
	private static String line = "";
	private static boolean reel;
	private static boolean pulled;
	private static int quiet;

	private LassoReel() {
	}

	public static void tick(Minecraft client) {
		boolean menu = client.gui.screen() != null;
		if (!StrayConfig.get().lassoDisplay || client.player == null || client.level == null
			|| !menu && !isLasso(client.player.getMainHandItem())) {
			reset();
			return;
		}
		if (menu) {
			return;
		}
		line = pullBar(client);
		reel = line.equals(REEL);
		if (reel) {
			quiet = 0;
			if (!pulled) {
				pulled = true;
				if (!Edition.LEGIT) {
					// Reeling for you is automation; Stray Legit only shows when to reel.
					OdinClicks.rightClick();
				}
			}
		} else if (pulled && ++quiet >= REARM_TICKS) {
			pulled = false;
			quiet = 0;
		}
	}

	/** The pull bar above a creature on your lasso, {@link #REEL} once one says so, "" without one. */
	private static String pullBar(Minecraft client) {
		String bar = "";
		for (Leashable leashed : Leashable.leashableLeashedTo(client.player)) {
			if (!(leashed instanceof Entity creature)) {
				continue;
			}
			Vec3 above = new Vec3(creature.getX(), creature.getY() + 2.0, creature.getZ());
			AABB area = new AABB(above, above).inflate(2.0);
			for (ArmorStand stand : client.level.getEntitiesOfClass(ArmorStand.class, area)) {
				Component name = stand.getCustomName();
				if (name == null) {
					continue;
				}
				String legacy = NickSteal.toLegacy(name);
				if ("REEL".equalsIgnoreCase(ChatFormatting.stripFormatting(legacy).trim())) {
					return REEL;
				}
				if (legacy.contains("§m") && bar.isEmpty()) {
					bar = legacy;
				}
			}
		}
		return bar;
	}

	public static void reset() {
		line = "";
		reel = false;
		pulled = false;
		quiet = 0;
	}

	public static void extract(GuiGraphicsExtractor graphics) {
		if (line.isEmpty() || !StrayConfig.get().lassoDisplay) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		Component text = NickHider.parseLegacy(line);
		float scale = reel ? 2f : 1f;
		int width = client.font.width(text);
		float x = (graphics.guiWidth() - width * scale) * 0.5f;
		float y = graphics.guiHeight() * 0.36f;
		GuiDraw.text(graphics, client.font, text, x, y, scale, 0xFFFFFF, true);
	}

	private static boolean isLasso(ItemStack stack) {
		if (OdinClicks.itemId(stack).toUpperCase(Locale.ROOT).contains("LASSO")) {
			return true;
		}
		boolean prior = ItemAppearance.suppress();
		try {
			ItemLore lore = stack.get(DataComponents.LORE);
			return lore != null && (hasLassoLine(lore.lines()) || hasLassoLine(lore.styledLines()));
		} finally {
			ItemAppearance.resume(prior);
		}
	}

	private static boolean hasLassoLine(List<Component> rows) {
		for (Component row : rows) {
			String plain = ChatFormatting.stripFormatting(row.getString()).trim().toUpperCase(Locale.ROOT);
			if (plain.equals("LASSO") || plain.endsWith(" LASSO")) {
				return true;
			}
		}
		return false;
	}
}

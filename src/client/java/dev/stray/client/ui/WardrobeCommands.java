package dev.stray.client.ui;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.stray.client.item.WardrobeMenus;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;

public final class WardrobeCommands {
	private WardrobeCommands() {
	}

	public static LiteralArgumentBuilder<FabricClientCommandSource> command() {
		return ClientCommands.literal("wardrobe").executes(context -> open());
	}

	public static int open() {
		if (!LoadoutsCommands.send("wardrobe")) {
			return 0;
		}
		WardrobeScreen.allowReopen();
		Minecraft client = Minecraft.getInstance();
		if (WardrobeMenus.enabled()
			&& WardrobeScreen.hasCache()
			&& !(client.gui.screen() instanceof WardrobeScreen)) {
			client.gui.setScreen(WardrobeScreen.fromCache());
		}
		return Command.SINGLE_SUCCESS;
	}
}

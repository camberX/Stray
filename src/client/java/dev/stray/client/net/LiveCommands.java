package dev.stray.client.net;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** {@code /st irc} and {@code /st ping} on the Stray live websocket. */
public final class LiveCommands {
	private LiveCommands() {
	}

	public static LiteralArgumentBuilder<FabricClientCommandSource> irc() {
		return ClientCommands.literal("irc")
			.then(ClientCommands.literal("users")
				.executes(context -> {
					StrayLive.requestUsers();
					return Command.SINGLE_SUCCESS;
				}))
			.then(ClientCommands.argument("message", StringArgumentType.greedyString())
				.executes(context -> {
					StrayLive.sendIrc(StringArgumentType.getString(context, "message"));
					return Command.SINGLE_SUCCESS;
				}));
	}

}

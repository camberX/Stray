package dev.stray.client.item;

import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.Chat;
import dev.stray.client.util.MathText;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/** Sums in /gfs and /getfromsacks ({@code /gfs wheat 5*64}), as SkyHanni has them. */
public final class SackMath {
	private SackMath() {
	}

	/** The command to send to Hypixel: with the amount worked out, or unchanged. */
	public static String apply(String command) {
		if (command == null || !SkyblockLocation.inSkyblock) {
			return command;
		}
		String result = MathText.sackCommand(command);
		if (!result.equals(command)) {
			Chat.tell(Component.literal("/" + result).withStyle(Style.EMPTY.withColor(Theme.MUTED & 0xFFFFFF)));
		}
		return result;
	}
}

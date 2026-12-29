package dev.stray.client.util;

import dev.stray.client.ui.SignatureLook;
import dev.stray.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * Messages Stray shows in your own chat (never sent to the server). They all start the same way:
 * a bold "Stray" fading from the accent colour to a darker shade of it, then an arrow.
 */
public final class Chat {
	private static final String NAME = "Stray";
	/** How far towards black the last letter of the name goes. */
	private static final float FADE = 0.42f;
	private static final int ARROW = 0x5A5A66;
	private static final int TAG = 0xE8E8F0;

	private Chat() {
	}

	/** "Stray » ". What is appended to it doesn't inherit its bold or colours. */
	public static MutableComponent prefix() {
		int accent = SignatureLook.accent() & 0xFFFFFF;
		MutableComponent out = Component.empty();
		for (int i = 0; i < NAME.length(); i++) {
			int rgb = Theme.mix(accent, 0x000000, FADE * i / (NAME.length() - 1)) & 0xFFFFFF;
			out.append(Component.literal(NAME.substring(i, i + 1)).withStyle(Style.EMPTY.withColor(rgb).withBold(true)));
		}
		return out.append(Component.literal(" » ").withColor(ARROW));
	}

	/** The prefix and a message: grey unless its § codes say otherwise. */
	public static MutableComponent line(String text) {
		return prefix().append(Component.literal("§7" + text));
	}

	public static MutableComponent line(Component text) {
		return prefix().append(text);
	}

	/** A message of one feature: "Stray » Slayer | text". */
	public static MutableComponent line(String feature, String text) {
		return line(feature, Component.literal("§7" + text));
	}

	public static MutableComponent line(String feature, Component text) {
		return tag(feature).append(text);
	}

	/** "Stray » Slayer | ", to build the rest of a line on. */
	public static MutableComponent tag(String feature) {
		return prefix().append(Component.literal(feature).withColor(TAG)).append(Component.literal(" | ").withColor(ARROW));
	}

	/** Shows a message in your own chat. */
	public static void tell(Component message) {
		Minecraft client = Minecraft.getInstance();
		if (client.gui != null) {
			client.gui.hud.getChat().addClientSystemMessage(message);
		}
	}
}

package dev.stray.client.farming;

import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.ui.Theme;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import dev.stray.client.input.MouseButtons;
import dev.stray.client.util.Chat;

/**
 * Temporary farming controls: swap Attack/Destroy with Jump and latch the
 * swapped Attack/Destroy binding until it is pressed again.
 */
public final class FarmKeys {
	private static InputConstants.Key attackKey;
	private static InputConstants.Key jumpKey;
	private static double sensitivity;
	private static boolean enabled;
	private static boolean attackLatched;
	private static boolean physicalWasDown;

	private FarmKeys() {
	}

	public static boolean enabled() {
		return enabled;
	}

	public static boolean breaking() {
		return enabled && attackLatched;
	}

	public static int toggle() {
		Minecraft client = Minecraft.getInstance();
		if (enabled) {
			disable(client, "Farm keys disabled · controls and sensitivity restored");
		} else {
			enable(client.options);
		}
		return 1;
	}

	public static void tick(Minecraft client) {
		if (!enabled) {
			return;
		}
		boolean physicalDown = physicalDown(jumpKey);
		if (client.gui.screen() == null && physicalDown && !physicalWasDown) {
			attackLatched = !attackLatched;
		}
		physicalWasDown = physicalDown;
		client.options.keyAttack.setDown(attackLatched);
	}

	public static void restore() {
		if (enabled) {
			disable(Minecraft.getInstance(), null);
		}
	}

	public static void onWorldChange() {
		if (enabled) {
			disable(Minecraft.getInstance(), "Farm keys disabled · world change");
		}
	}

	private static void enable(Options options) {
		attackKey = InputConstants.getKey(options.keyAttack.saveString());
		jumpKey = InputConstants.getKey(options.keyJump.saveString());
		sensitivity = options.sensitivity().get();
		attackLatched = false;
		physicalWasDown = physicalDown(jumpKey);
		bind(options, jumpKey, attackKey, 0.0);
		enabled = true;
		message("Farm keys enabled · controls swapped · attack toggles · sensitivity minimum");
	}

	private static void bind(Options options, InputConstants.Key attack, InputConstants.Key jump, double sensitivity) {
		options.keyAttack.setDown(false);
		options.keyJump.setDown(false);
		options.keyAttack.setKey(attack);
		options.keyJump.setKey(jump);
		options.sensitivity().set(sensitivity);
		KeyMapping.resetMapping();
	}

	private static void disable(Minecraft client, String chat) {
		bind(client.options, attackKey, jumpKey, sensitivity);
		client.options.save();

		enabled = false;
		attackLatched = false;
		physicalWasDown = false;
		attackKey = null;
		jumpKey = null;
		if (chat != null) {
			message(chat);
		}
	}

	static boolean physicalDown(InputConstants.Key key) {
		if (key.equals(InputConstants.UNKNOWN)) {
			return false;
		}
		return switch (key.getType()) {
			case KEYBOARD -> InputConstants.isKeyDown(key.getValue());
			case MOUSE -> MouseButtons.down(key.getValue());
			default -> false;
		};
	}

	private static void message(String text) {
		Chat.tell(Chat.line(Component.literal(text).withColor(Theme.TEXT & 0xFFFFFF)));
	}
}

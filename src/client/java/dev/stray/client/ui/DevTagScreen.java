package dev.stray.client.ui;

import com.google.gson.JsonObject;
import dev.stray.client.admin.OwnerApi;
import dev.stray.client.render.GuiDraw;
import dev.stray.client.visual.DevTag;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Edits the owner's title: text with any symbol or emoji, font, colours, animation, and an icon or
 * symbol on each side. The preview is drawn by the same code as the real one; saving sends it to
 * every Stray user.
 */
public final class DevTagScreen extends SubScreen {
	private static final String[] SYMBOLS = {
		"★", "✦", "✧", "✪", "✯", "❖", "◆", "●", "■", "▲", "♥", "❤", "☠", "⚔", "⚡", "☄", "❄", "☀", "☾", "☯", "✿", "❀", "☘", "♛", "♕",
		"♪", "♫", "∞", "➤", "»", "«", "✓", "✗", "⚙", "⚠", "☕", "✈", "⚓", "🐈", "🐱", "🐾", "🔥", "💀", "👑", "💎", "🚀", "✨", "🌙", "👻", "🎲",
		"🎮", "💻", "🔧", "🔮", "🍕", "🎯", "🏆", "🐛", "👾", "🤖"
	};
	private static final float PREVIEW_H = 58f;
	private static final float AREA_H = 230f;
	private static final float CELL = 18f;

	private final Input words = input("devtag-text", DevTag.MAX_TEXT, "Your title");
	private final Input colors = input("devtag-colors", 64, "#E6D4FF #9466FF");
	private final Input left = input("devtag-left", 8, "Nothing");
	private final Input right = input("devtag-right", 8, "Nothing");
	private DevTag.Look look;
	private String status = "";
	private boolean failed;
	private boolean saving;

	public DevTagScreen(Screen parent) {
		super("Dev tag", parent, 480);
		load(DevTag.saved().copy());
	}

	private void load(DevTag.Look next) {
		look = next;
		words.set(look.text);
		left.set(DevTag.iconOf(look.left) == null ? look.left : "");
		right.set(DevTag.iconOf(look.right) == null ? look.right : "");
		writeColors();
	}

	private boolean changed() {
		return !look.write().equals(DevTag.saved().write());
	}

	// ------------------------------------------------------------------ drawing

	@Override
	protected float body(float x, float y, float w) {
		if (!DevTag.mine()) {
			text("Only the owner has this tag.", x, y, ROW, MUTED);
			return y + ROW;
		}
		preview(x, y, w);
		y += PREVIEW_H + GAP;
		float h = Math.max(90f, Math.min(AREA_H, room(y, BUTTON + 6f + 14f + GAP)));
		y = scrollArea("devtag", x, y, w, h, this::settings) + GAP;
		y = buttons(x, y, w, new Object[][] {
			{"Standard tag", Style.SECONDARY, (Runnable) () -> load(new DevTag.Look())}
		}, new Object[][] {
			{"Undo", Style.SECONDARY, changed() ? (Runnable) () -> load(DevTag.saved().copy()) : null},
			{saving ? "Saving…" : "Save", Style.PRIMARY, saving || !changed() || look.text.isBlank() ? null : (Runnable) this::send}
		});
		String line = !status.isEmpty() ? status : look.text.isBlank() ? "The tag needs some text." : changed() ? "Not saved yet." : "This is what everyone with Stray sees.";
		return hint(line, x, y + 6f, w, failed);
	}

	/** Day and night behind it, as it has to be readable on both. */
	private void preview(float x, float y, float w) {
		GuiDraw.roundedFine(graphics, x, y, w, PREVIEW_H, SignatureLook.CONTROL_R, 0xFF10131C);
		GuiDraw.fill(graphics, x + w * 0.5f, y + 1f, w * 0.5f - 1f, PREVIEW_H - 2f, 0xFF7FA8E8);
		GuiDraw.hairline(graphics, x, y, w, PREVIEW_H, SignatureLook.CONTROL_R, SignatureLook.LINE);
		Component name = MenuFont.vanilla(minecraft.getUser().getName());
		float half = w * 0.5f;
		float tagW = Math.max(1f, DevTag.width(font, look));
		float scale = Math.min(1.7f, (half - 16f) / (tagW + 6f));
		for (int side = 0; side < 2; side++) {
			graphics.pose().pushMatrix();
			graphics.pose().translate(x + half * (side + 0.5f), y + PREVIEW_H * 0.5f);
			graphics.pose().scale(scale, scale);
			GuiDraw.fill(graphics, -tagW * 0.5f - 3f, -12f, tagW + 6f, 11f, 0xA0101014);
			DevTag.draw(graphics, font, look, -tagW * 0.5f, -6.5f, 1f);
			float nw = font.width(name);
			GuiDraw.fill(graphics, -nw * 0.5f - 1f, 0f, nw + 2f, 10f, 0x40000000);
			graphics.text(font, name, Math.round(-nw * 0.5f), 1, 0xFFFFFFFF, false);
			graphics.pose().popMatrix();
		}
	}

	private float settings(float x, float y, float w) {
		y = field(words, "Text", labelColumn("Text"), x, y, w) + 4f;
		y = grid(SYMBOLS, x, y, w, null, symbol -> {
			words.focus();
			insert(words, symbol);
		}) + GAP;

		y = section("Font", x, y);
		y = choices(DevTag.FONTS, look.font, x, y, w, id -> look.font = id) + GAP;

		y = section("Animation", x, y);
		y = choices(DevTag.ANIMS, look.anim, x, y, w, id -> look.anim = id) + 3f;
		if (!"none".equals(look.anim)) {
			y = slider("Speed", String.format(Locale.ROOT, "%.2fx", look.speed), (look.speed - 0.25f) / 2.75f, x, y, w,
				speed) + GAP;
		}

		y = section("rainbow".equals(look.anim) ? "Colours (Rainbow uses its own)" : "Colours, left to right", x, y);
		y = field(colors, "Hex", labelColumn("Hex"), x, y, w) + 3f;
		for (int i = 0; i < look.colors.size(); i++) {
			int at = i;
			float cw = look.colors.size() > 1 ? w - 20f : w;
			if (look.colors.size() > 1) {
				rowDelete(x + w, y, 20f, () -> {
					look.colors.remove(at);
					writeColors();
				});
			}
			y = colorPicker("color" + i, "Colour " + (i + 1), look.colors.get(i), 255, x, y, cw, rgb -> {
				if (at < look.colors.size()) {
					look.colors.set(at, rgb);
					writeColors();
				}
			}, null);
		}
		if (look.colors.size() < DevTag.MAX_COLORS) {
			chip("+ Colour", x, y, false, () -> {
				look.colors.add(look.colors.get(look.colors.size() - 1));
				writeColors();
			});
			y += 18f;
		}
		y += GAP;
		y = side("Left symbol", "left", left, look.left, look.leftRgb, x, y, w, id -> look.left = id, rgb -> look.leftRgb = rgb) + GAP;
		return side("Right symbol", "right", right, look.right, look.rightRgb, x, y, w, id -> look.right = id, rgb -> look.rightRgb = rgb) + 2f;
	}

	/** Kept, not made anew every frame: dragging goes on with the same setter. */
	private final java.util.function.DoubleConsumer speed = t -> look.speed = Math.round((0.25f + (float) t * 2.75f) * 20f) / 20f;

	private float side(String title, String id, Input own, String value, int rgb, float x, float y, float w, Consumer<String> set, IntConsumer setRgb) {
		y = section(title, x, y);
		String[] icons = DevTag.ICONS.keySet().stream().map(name -> ":" + name + ":").toArray(String[]::new);
		y = grid(icons, x, y, w, value, icon -> {
			own.set("");
			set.accept(icon.equals(value) ? "" : icon);
		}) + 4f;
		y = field(own, "Or type one", labelColumn("Or type one"), x, y, w) + 3f;
		if (value.isEmpty()) {
			return y;
		}
		y = toggleRow("Own colour", rgb != DevTag.SAME, x + 4f, y, w - 8f, on -> setRgb.accept(on ? look.colors.get(0) : DevTag.SAME));
		return rgb == DevTag.SAME ? y : colorPicker(id, "Colour", rgb, 255, x + 4f, y, w - 8f, setRgb, null);
	}

	/** Chips for each choice, wrapping to the next line. */
	private float choices(Map<String, String> all, String picked, float x, float y, float w, Consumer<String> set) {
		float cx = x;
		for (Map.Entry<String, String> choice : all.entrySet()) {
			float cw = chipWidth(choice.getValue());
			if (cx > x && cx + cw > x + w) {
				cx = x;
				y += 18f + 3f;
			}
			chip(choice.getValue(), cx, y, choice.getKey().equals(picked), () -> set.accept(choice.getKey()));
			cx += cw + 3f;
		}
		return y + 18f;
	}

	/** Small buttons with a symbol or a :named: icon each. */
	private float grid(String[] symbols, float x, float y, float w, String picked, Consumer<String> click) {
		int columns = Math.max(1, (int) ((w + 2f) / (CELL + 2f)));
		for (int i = 0; i < symbols.length; i++) {
			String symbol = symbols[i];
			float cx = x + i % columns * (CELL + 2f);
			float cy = y + i / columns * (CELL + 2f);
			boolean on = symbol.equals(picked);
			boolean hot = hovered(cx, cy, CELL, CELL);
			SignatureLook.control(graphics, cx, cy, CELL, CELL, hot, on);
			String icon = DevTag.iconOf(symbol);
			int color = on || hot ? TEXT : MUTED;
			if (icon != null) {
				icon(icon, cx + (CELL - 8f) * 0.5f, cy, CELL, color);
			} else {
				Component glyph = MenuFont.vanilla(symbol);
				GuiDraw.text(graphics, font, glyph, cx + (CELL - font.width(glyph)) * 0.5f, cy + (CELL - 8f) * 0.5f, color, false);
			}
			hit(cx, cy, CELL, CELL, () -> click.accept(symbol));
		}
		return y + ((symbols.length + columns - 1) / columns) * (CELL + 2f) - 2f;
	}

	// ------------------------------------------------------------------ changes

	@Override
	protected void changed(Input input) {
		status = "";
		if (input == words) {
			look.text = words.get();
		} else if (input == left) {
			look.left = left.get().trim();
		} else if (input == right) {
			look.right = right.get().trim();
		} else if (input == colors) {
			java.util.List<Integer> typed = new java.util.ArrayList<>();
			for (String part : colors.get().split("[,;\\s]+")) {
				int rgb = DevTag.rgb(part);
				if (rgb != DevTag.SAME && typed.size() < DevTag.MAX_COLORS) {
					typed.add(rgb);
				}
			}
			if (!typed.isEmpty()) {
				look.colors = typed;
			}
		}
	}

	private void writeColors() {
		StringBuilder out = new StringBuilder();
		for (int rgb : look.colors) {
			out.append(out.isEmpty() ? "" : " ").append('#').append(DevTag.hex(rgb));
		}
		colors.set(out.toString());
	}

	private void send() {
		if (!OwnerApi.unlocked()) {
			// Comes back here and saves once the password was right.
			minecraft.gui.setScreen(new AdminScreen(this, this::send));
			return;
		}
		saving = true;
		status = "";
		failed = false;
		OwnerApi.call("PUT", "/api/devtag", look.write(), result -> {
			saving = false;
			failed = !result.ok();
			if (failed) {
				status = result.error();
				return;
			}
			JsonObject now = result.body().has("devTag") && result.body().get("devTag").isJsonObject() ? result.body().getAsJsonObject("devTag") : null;
			DevTag.set(now);
			load(DevTag.saved().copy());
			status = "Saved. Everyone with this Stray version sees it now.";
		});
	}

	@Override
	protected void submit() {
		if (DevTag.mine() && !saving && changed() && !look.text.isBlank()) {
			send();
		}
	}
}

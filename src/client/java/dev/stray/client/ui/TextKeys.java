package dev.stray.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.stray.client.render.GuiDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;

import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Editing keys for Stray's hand-drawn text fields. The focused field has a caret: Left / Right
 * move it (Ctrl or Alt by word), Home / End jump to the ends, typing and pasting insert at it,
 * Backspace / Delete remove around it. The only selection is the whole text: Ctrl+A selects it,
 * and the next key acts on it (typing or pasting replaces it, Backspace clears it). Ctrl+C /
 * Ctrl+X copy the whole text, Ctrl+V pastes, and Ctrl+Backspace deletes the word before the caret. The shortcuts use vanilla's
 * isSelectAll / isCopy / ... checks, so they follow the keyboard layout (and Cmd on macOS).
 */
public final class TextKeys {
	private static final int SELECTION = 0x55FFFFFF;

	/** Key of the field whose whole text is selected, or null. */
	private static String selected;
	/** Field the caret belongs to; any other field's caret is at its end. */
	private static String caretKey;
	/** Caret position (chars from the start) in {@link #caretKey}. */
	private static int caretPos;

	private TextKeys() {
	}

	/**
	 * One text field.
	 *
	 * @param key   stable name, used to remember which field is selected
	 * @param clean turns typed or pasted text into what the field accepts (filtering, case)
	 */
	public record Field(String key, Supplier<String> get, Consumer<String> set, int max, UnaryOperator<String> clean) {
		public Field(String key, Supplier<String> get, Consumer<String> set, int max) {
			this(key, get, set, max, TextKeys::singleLine);
		}

		String value() {
			String value = get.get();
			return value == null ? "" : value;
		}
	}

	/** Handles an editing key for {@code field}. Returns false for keys it does not handle. */
	public static boolean key(KeyEvent event, Field field) {
		if (field == null) {
			return false;
		}
		Minecraft client = Minecraft.getInstance();
		if (event.isSelectAll()) {
			select(field);
			return true;
		}
		if (event.isCopy()) {
			copy(client, field.value());
			return true;
		}
		if (event.isCut()) {
			copy(client, field.value());
			field.set().accept("");
			selected = null;
			return true;
		}
		if (event.isPaste()) {
			String clip = client.keyboardHandler.getClipboard();
			insert(field, clip == null ? "" : clip);
			return true;
		}
		if (event.key() == InputConstants.KEY_BACKSPACE || event.key() == InputConstants.KEY_DELETE) {
			String value = field.value();
			int at = caret(field.key(), value);
			// Ctrl+Delete, or Cmd+Backspace on macOS (where the Cmd check differs from Ctrl), clears the text.
			boolean clearAll = event.key() == InputConstants.KEY_DELETE && event.hasControlDown()
				|| event.key() == InputConstants.KEY_BACKSPACE && event.hasControlDownWithQuirk() && !event.hasControlDown();
			if (isSelected(field.key()) || clearAll) {
				field.set().accept("");
				moveCaret(field.key(), 0);
			} else if (event.key() == InputConstants.KEY_BACKSPACE && at > 0) {
				int from = event.hasControlDown() || event.hasAltDown() ? wordLeft(value, at) : value.offsetByCodePoints(at, -1);
				field.set().accept(value.substring(0, from) + value.substring(at));
				moveCaret(field.key(), from);
			} else if (event.key() == InputConstants.KEY_DELETE && at < value.length()) {
				int to = event.hasAltDown() ? wordRight(value, at) : value.offsetByCodePoints(at, 1);
				field.set().accept(value.substring(0, at) + value.substring(to));
				moveCaret(field.key(), at);
			}
			selected = null;
			return true;
		}
		int arrow = event.key();
		if (arrow == InputConstants.KEY_LEFT || arrow == InputConstants.KEY_RIGHT || arrow == InputConstants.KEY_HOME || arrow == InputConstants.KEY_END) {
			String value = field.value();
			int at = caret(field.key(), value);
			boolean word = event.hasControlDown() || event.hasAltDown();
			if (isSelected(field.key())) {
				// Left / Home from a full selection go to the start, Right / End to the end.
				at = arrow == InputConstants.KEY_LEFT || arrow == InputConstants.KEY_HOME ? 0 : value.length();
			} else if (arrow == InputConstants.KEY_HOME || arrow == InputConstants.KEY_LEFT && event.hasControlDownWithQuirk() && !event.hasControlDown()) {
				at = 0;
			} else if (arrow == InputConstants.KEY_END || arrow == InputConstants.KEY_RIGHT && event.hasControlDownWithQuirk() && !event.hasControlDown()) {
				at = value.length();
			} else if (arrow == InputConstants.KEY_LEFT) {
				at = at <= 0 ? 0 : word ? wordLeft(value, at) : value.offsetByCodePoints(at, -1);
			} else {
				at = at >= value.length() ? value.length() : word ? wordRight(value, at) : value.offsetByCodePoints(at, 1);
			}
			selected = null;
			moveCaret(field.key(), at);
			return true;
		}
		if (movesCaret(event.key())) {
			selected = null;
		}
		return false;
	}

	/** Where the caret is in {@code key}'s text: its end unless it was moved there. */
	public static int caret(String key, String value) {
		String text = value == null ? "" : value;
		if (key == null || !key.equals(caretKey)) {
			return text.length();
		}
		int at = Math.max(0, Math.min(caretPos, text.length()));
		// Never between the two halves of a surrogate pair.
		if (at > 0 && at < text.length() && Character.isLowSurrogate(text.charAt(at)) && Character.isHighSurrogate(text.charAt(at - 1))) {
			at--;
		}
		return at;
	}

	private static void moveCaret(String key, int at) {
		caretKey = key;
		caretPos = at;
	}

	/** The field's text with "|" at the caret (nothing while the whole text is selected). */
	public static String withCaret(Field field, String value) {
		String text = value == null ? "" : value;
		if (field == null || isSelected(field.key())) {
			return text;
		}
		int at = caret(field.key(), text);
		return text.substring(0, at) + "|" + text.substring(at);
	}

	/** Typed characters: replaces the text when it is all selected, otherwise appends. */
	public static boolean type(String typed, Field field) {
		if (field == null) {
			return false;
		}
		insert(field, typed == null ? "" : typed);
		return true;
	}

	/**
	 * For fields that keep their own caret. Handles Ctrl+A, Ctrl+C and Ctrl+X, and Backspace /
	 * Delete on an all-selected text (calling {@code clear}). A paste on a selected text calls
	 * {@code clear} first and returns false so the screen still inserts the clipboard. Arrow,
	 * Home/End, Tab, Enter and Escape drop the selection and return false.
	 */
	public static boolean caretKey(KeyEvent event, String key, String value, Runnable clear) {
		Minecraft client = Minecraft.getInstance();
		String text = value == null ? "" : value;
		if (event.isSelectAll()) {
			selected = text.isEmpty() ? null : key;
			return true;
		}
		if (event.isCopy()) {
			copy(client, text);
			return true;
		}
		if (event.isCut()) {
			copy(client, text);
			clear.run();
			selected = null;
			return true;
		}
		boolean wasSelected = isSelected(key);
		if (wasSelected && (event.key() == InputConstants.KEY_BACKSPACE || event.key() == InputConstants.KEY_DELETE)) {
			clear.run();
			selected = null;
			return true;
		}
		if (wasSelected && event.isPaste()) {
			clear.run();
			selected = null;
			return false;
		}
		if (movesCaret(event.key())) {
			selected = null;
		}
		return false;
	}

	/**
	 * Call before inserting a typed character into a caret field: true when the whole text was
	 * selected, in which case the caller empties the field first.
	 */
	public static boolean takeSelection(String key) {
		if (!isSelected(key)) {
			return false;
		}
		selected = null;
		return true;
	}

	/**
	 * Keys that move or leave the caret end the selection. Letters do not: their key press
	 * arrives before the typed character, which has to replace the selected text.
	 */
	private static boolean movesCaret(int key) {
		return key == InputConstants.KEY_LEFT || key == InputConstants.KEY_RIGHT
			|| key == InputConstants.KEY_UP || key == InputConstants.KEY_DOWN
			|| key == InputConstants.KEY_HOME || key == InputConstants.KEY_END
			|| key == InputConstants.KEY_TAB || key == InputConstants.KEY_RETURN
			|| key == InputConstants.KEY_NUMPADENTER || key == InputConstants.KEY_ESCAPE;
	}

	public static boolean isSelected(String key) {
		return key != null && key.equals(selected);
	}

	/** Selects the field's whole text, as Ctrl+A does. */
	public static void select(Field field) {
		selected = field.value().isEmpty() ? null : field.key();
	}

	/** Forget the selection, e.g. when focus moves. */
	public static void clear() {
		selected = null;
		caretKey = null;
	}

	/**
	 * Tints a field's box while its whole text is selected. Call it after the box background
	 * and before the text, with the box's bounds.
	 */
	public static void mark(GuiGraphicsExtractor graphics, String key, float x, float y, float w, float h) {
		if (!isSelected(key) || w <= 4f || h <= 4f) {
			return;
		}
		GuiDraw.rounded(graphics, x + 2f, y + 2f, w - 4f, h - 4f, 2f, SELECTION);
	}

	/** The text a field shows: the caret only while focused and nothing is selected. */
	public static String shown(String key, String value, boolean focused) {
		String text = value == null ? "" : value;
		if (!focused || isSelected(key)) {
			return text;
		}
		int at = caret(key, text);
		return text.substring(0, at) + "|" + text.substring(at);
	}

	private static void insert(Field field, String raw) {
		String add = field.clean().apply(raw);
		boolean replace = isSelected(field.key());
		String base = replace ? "" : field.value();
		int at = replace ? 0 : caret(field.key(), base);
		selected = null;
		if (add == null || add.isEmpty()) {
			if (!base.equals(field.value())) {
				field.set().accept(base);
				moveCaret(field.key(), 0);
			}
			return;
		}
		int room = Math.max(0, field.max() - base.length());
		if (add.length() > room) {
			add = add.substring(0, room);
			if (!add.isEmpty() && Character.isHighSurrogate(add.charAt(add.length() - 1))) {
				add = add.substring(0, add.length() - 1);
			}
		}
		field.set().accept(base.substring(0, at) + add + base.substring(at));
		moveCaret(field.key(), at + add.length());
	}

	private static void copy(Minecraft client, String value) {
		if (!value.isEmpty()) {
			client.keyboardHandler.setClipboard(value);
		}
	}

	/** Start of the word before {@code at} (skipping spaces first). */
	private static int wordLeft(String value, int at) {
		int end = at;
		while (end > 0 && Character.isWhitespace(value.charAt(end - 1))) {
			end--;
		}
		while (end > 0 && !Character.isWhitespace(value.charAt(end - 1))) {
			end--;
		}
		return end;
	}

	/** End of the word after {@code at} (skipping spaces first). */
	private static int wordRight(String value, int at) {
		int end = at;
		while (end < value.length() && Character.isWhitespace(value.charAt(end))) {
			end++;
		}
		while (end < value.length() && !Character.isWhitespace(value.charAt(end))) {
			end++;
		}
		return end;
	}

	/** Line breaks and other control characters are dropped; tabs become spaces. */
	public static String singleLine(String text) {
		if (text == null) {
			return "";
		}
		StringBuilder out = new StringBuilder(text.length());
		text.codePoints().forEach(c -> {
			if (c == '\t') {
				out.append(' ');
			} else if (c >= 32 && c != 127 && c != '§') {
				out.appendCodePoint(c);
			}
		});
		return out.toString();
	}
}

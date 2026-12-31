package dev.stray.client.util;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.OptionalDouble;

/**
 * Works out sums typed where Stray wants a number: {@code 5*64}, {@code (3+2)x160}, {@code 1.5k/4}.
 * Knows + - * / ^ and brackets, x or × for times, commas between digits, and after a number
 * s (a stack, 64), e (enchanted, 160), k, m, b and t.
 */
public final class MathText {
	private static final int MAX_LENGTH = 128;
	/** Sums like 0.29*100 come out a hair below the whole number they mean. */
	private static final double HAIR = 1e-9;

	private final String text;
	private final boolean suffixes;
	private int at;

	private MathText(String text, boolean suffixes) {
		this.text = text;
		this.suffixes = suffixes;
	}

	/** The result, or empty when the text isn't a complete sum. */
	public static OptionalDouble eval(String text) {
		return eval(text, true);
	}

	public static OptionalDouble eval(String text, boolean suffixes) {
		if (text == null || text.isBlank() || text.length() > MAX_LENGTH) {
			return OptionalDouble.empty();
		}
		MathText sum = new MathText(text.toLowerCase(Locale.ROOT), suffixes);
		try {
			double value = sum.plusMinus();
			sum.space();
			return sum.at == sum.text.length() && Double.isFinite(value) ? OptionalDouble.of(value) : OptionalDouble.empty();
		} catch (IllegalArgumentException e) {
			return OptionalDouble.empty();
		}
	}

	/** The result as a whole number, rounded down; {@code fallback} when it isn't a complete sum. */
	public static long whole(String text, boolean suffixes, long fallback) {
		OptionalDouble value = eval(text, suffixes);
		return value.isPresent() ? floor(value.getAsDouble()) : fallback;
	}

	private static long floor(double value) {
		return (long) Math.floor(value + HAIR * Math.max(1, Math.abs(value)));
	}

	/** An item and how many: {@code sum} is the amount as typed. */
	public record Amount(String item, String sum, long count) {
	}

	/** Splits "refined mithril 5*64", "refined mithril x3" or "refined mithril 2 + 1"; null without an amount. */
	public static Amount amount(String text) {
		String trimmed = text == null ? "" : text.trim();
		for (int i = 1; i < trimmed.length(); i++) {
			if (!Character.isWhitespace(trimmed.charAt(i - 1)) || Character.isWhitespace(trimmed.charAt(i))) {
				continue;
			}
			String sum = trimmed.substring(i);
			char first = sum.charAt(0);
			if (first == 'x' || first == 'X' || first == '×' || first == '*') {
				sum = sum.substring(1).trim();
			}
			if (sum.isEmpty() || !Character.isDigit(sum.charAt(0)) && sum.charAt(0) != '(' && sum.charAt(0) != '.') {
				continue;
			}
			OptionalDouble value = eval(sum);
			if (value.isPresent()) {
				return new Amount(trimmed.substring(0, i).trim(), sum, floor(value.getAsDouble()));
			}
		}
		return null;
	}

	/** {@code /gfs wheat 5*64}: the command Hypixel understands, or the same one when there is nothing to work out. */
	public static String sackCommand(String command) {
		String[] parts = command.split("\\s+", 2);
		String name = parts[0].toLowerCase(Locale.ROOT);
		if (parts.length < 2 || !name.equals("gfs") && !name.equals("getfromsacks")) {
			return command;
		}
		Amount amount = amount(parts[1]);
		if (amount == null || amount.count() < 1 || parts[1].trim().equals(amount.item() + " " + amount.count())) {
			return command;
		}
		return parts[0] + " " + amount.item() + " " + amount.count();
	}

	/** A result for chat: whole numbers with commas, others with up to four decimals. */
	public static String format(double value) {
		return new DecimalFormat("#,##0.####", DecimalFormatSymbols.getInstance(Locale.ROOT)).format(value);
	}

	private void space() {
		while (at < text.length() && Character.isWhitespace(text.charAt(at))) {
			at++;
		}
	}

	private boolean eat(String any) {
		space();
		if (at < text.length() && any.indexOf(text.charAt(at)) >= 0) {
			at++;
			return true;
		}
		return false;
	}

	private double plusMinus() {
		double value = timesOver();
		while (true) {
			if (eat("+")) {
				value += timesOver();
			} else if (eat("-")) {
				value -= timesOver();
			} else {
				return value;
			}
		}
	}

	private double timesOver() {
		double value = signed();
		while (true) {
			if (eat("*x×")) {
				value *= signed();
			} else if (eat("/÷")) {
				value /= signed();
			} else {
				return value;
			}
		}
	}

	private double signed() {
		if (eat("-")) {
			return -signed();
		}
		double value = eat("(") ? bracket() : number();
		return eat("^") ? Math.pow(value, signed()) : value;
	}

	private double bracket() {
		double value = plusMinus();
		if (!eat(")")) {
			throw new IllegalArgumentException("bracket not closed");
		}
		return value;
	}

	private double number() {
		space();
		int start = at;
		while (at < text.length() && (digit(at) || text.charAt(at) == '.' || text.charAt(at) == ',' && at > start && digit(at + 1))) {
			at++;
		}
		double value = Double.parseDouble(text.substring(start, at).replace(",", ""));
		if (!suffixes || at >= text.length()) {
			return value;
		}
		double times = switch (text.charAt(at)) {
			case 's' -> 64;
			case 'e' -> 160;
			case 'k' -> 1e3;
			case 'm' -> 1e6;
			case 'b' -> 1e9;
			case 't' -> 1e12;
			default -> 0;
		};
		if (times == 0) {
			return value;
		}
		at++;
		return value * times;
	}

	private boolean digit(int i) {
		return i < text.length() && text.charAt(i) >= '0' && text.charAt(i) <= '9';
	}
}

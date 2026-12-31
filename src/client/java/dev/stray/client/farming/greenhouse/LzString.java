package dev.stray.client.farming.greenhouse;

/*
 * LZString4Java By Rufus Huang
 * https://github.com/rufushuang/lz-string4java
 * MIT License
 *
 * Port from original JavaScript version by pieroxy
 * https://github.com/pieroxy/lz-string
 */

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The decoder half of lz-string, for text packed with {@code compressToEncodedURIComponent}. */
public final class LzString {
	private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+-$";
	private static final int TOP_BIT = 32;

	private final String input;
	private int value;
	private int position = TOP_BIT;
	private int index;

	private LzString(String input) {
		this.input = input;
		readValue();
	}

	/** The packed text, "" when the input is cut off or unreadable. Throws when it runs out or has a foreign character. */
	public static String decompressFromEncodedURIComponent(String input) {
		return new LzString(input.replace(' ', '+')).decompress();
	}

	private void readValue() {
		value = ALPHABET.indexOf(input.charAt(index++));
		if (value < 0) {
			throw new IllegalArgumentException("Not an lz-string character");
		}
	}

	private int bits(int count) {
		int bits = 0;
		for (int i = 0; i < count; i++) {
			bits |= (value & position) != 0 ? 1 << i : 0;
			position >>= 1;
			if (position == 0) {
				position = TOP_BIT;
				readValue();
			}
		}
		return bits;
	}

	/** A character spelled out in the stream: code 0 is an 8 bit one, code 1 a 16 bit one. */
	private String character(int code) {
		return String.valueOf((char) bits(code == 0 ? 8 : 16));
	}

	private String decompress() {
		int code = bits(2);
		if (code > 1) {
			return "";
		}
		String word = character(code);
		// Codes 0 to 2 are control codes
		List<String> dictionary = new ArrayList<>(Arrays.asList(null, null, null, word));
		StringBuilder result = new StringBuilder(word);
		int enlargeIn = 4;
		int numBits = 3;
		while (index <= input.length()) {
			code = bits(numBits);
			if (code == 2) {
				return result.toString();
			}
			if (code < 2) {
				dictionary.add(character(code));
				code = dictionary.size() - 1;
				enlargeIn--;
			}
			if (enlargeIn == 0) {
				enlargeIn = 1 << numBits;
				numBits++;
			}
			if (code > dictionary.size()) {
				return "";
			}
			String entry = code < dictionary.size() ? dictionary.get(code) : word + word.charAt(0);
			result.append(entry);
			dictionary.add(word + entry.charAt(0));
			enlargeIn--;
			if (enlargeIn == 0) {
				enlargeIn = 1 << numBits;
				numBits++;
			}
			word = entry;
		}
		return "";
	}
}

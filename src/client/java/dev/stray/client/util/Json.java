package dev.stray.client.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * Null-safe reads from Gson objects, as used for the Hypixel API, stray.gay and saved files:
 * a missing key or a value of the wrong kind gives the empty value instead of throwing.
 */
public final class Json {
	private Json() {
	}

	/** The number under {@code key}, 0 when missing or not a number. */
	public static double num(JsonObject object, String key) {
		try {
			return get(object, key) instanceof JsonPrimitive value ? value.getAsDouble() : 0d;
		} catch (Exception ignored) {
			return 0d;
		}
	}

	/** The string under {@code key}, "" when missing or not a primitive. */
	public static String string(JsonObject object, String key) {
		return get(object, key) instanceof JsonPrimitive value ? value.getAsString() : "";
	}

	/** The object under {@code key}, null when missing or not an object. */
	public static JsonObject object(JsonObject parent, String key) {
		return get(parent, key) instanceof JsonObject value ? value : null;
	}

	/** The array under {@code key}, null when missing or not an array. */
	public static JsonArray array(JsonObject parent, String key) {
		return get(parent, key) instanceof JsonArray value ? value : null;
	}

	/** The boolean under {@code key}, false when missing. */
	public static boolean bool(JsonObject object, String key) {
		return get(object, key) instanceof JsonPrimitive value && value.getAsBoolean();
	}

	private static JsonElement get(JsonObject object, String key) {
		return object == null || key == null ? null : object.get(key);
	}

	/** The encoded item data of a Hypixel API inventory field, which comes as a string or as an object holding it under one of several keys. */
	public static String data(JsonElement element) {
		if (element instanceof JsonPrimitive primitive) {
			return primitive.isString() ? primitive.getAsString() : "";
		}
		if (!(element instanceof JsonObject object)) {
			return "";
		}
		for (String key : new String[]{"data", "value", "contents", "nbt", "bytes", "item_bytes"}) {
			if (object.get(key) instanceof JsonPrimitive value && value.isString() && !value.getAsString().isBlank()) {
				return value.getAsString();
			}
		}
		return "";
	}
}

package dev.stray.client.util;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Collection;
import java.util.List;
import java.util.OptionalDouble;
import net.minecraft.network.chat.Component;

/** A number in one of Stray's own commands, which can be a sum without spaces: {@code 12}, {@code 100+5}. */
public final class MathArgument implements ArgumentType<Double> {
	private static final SimpleCommandExceptionType NOT_A_NUMBER = new SimpleCommandExceptionType(Component.literal("Expected a number or a sum like 5*64"));

	private final double min;
	private final double max;

	private MathArgument(double min, double max) {
		this.min = min;
		this.max = max;
	}

	public static MathArgument number() {
		return new MathArgument(-Double.MAX_VALUE, Double.MAX_VALUE);
	}

	public static MathArgument between(double min, double max) {
		return new MathArgument(min, max);
	}

	@Override
	public Double parse(StringReader reader) throws CommandSyntaxException {
		int start = reader.getCursor();
		while (reader.canRead() && reader.peek() != ' ') {
			reader.skip();
		}
		OptionalDouble value = MathText.eval(reader.getString().substring(start, reader.getCursor()), false);
		if (value.isEmpty()) {
			reader.setCursor(start);
			throw NOT_A_NUMBER.createWithContext(reader);
		}
		double number = value.getAsDouble();
		if (number < min || number > max) {
			reader.setCursor(start);
			throw new SimpleCommandExceptionType(Component.literal("Must be between " + MathText.format(min) + " and " + MathText.format(max))).createWithContext(reader);
		}
		return number;
	}

	@Override
	public Collection<String> getExamples() {
		return List.of("5", "2.5", "100+5");
	}
}

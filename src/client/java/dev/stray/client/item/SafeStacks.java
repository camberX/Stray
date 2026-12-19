package dev.stray.client.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.function.Supplier;

/**
 * Item stacks for icons. A stack can't be built until the item's components are bound (during
 * the game's loading), and building one earlier — say in a static field of a class that loads
 * while the mod starts — crashes the game. Use {@link #lazy} for icon constants: it gives
 * {@link ItemStack#EMPTY} (draws nothing) until the item is ready, then builds the stack once.
 */
public final class SafeStacks {
	private SafeStacks() {
	}

	/** A stack of {@code item}, or empty if its components aren't bound yet. */
	public static ItemStack of(Item item) {
		return item.builtInRegistryHolder().areComponentsBound() ? new ItemStack(item) : ItemStack.EMPTY;
	}

	/** A stack built on first use once the item is ready, then reused. */
	public static Supplier<ItemStack> lazy(Supplier<Item> item) {
		return new Supplier<>() {
			private ItemStack stack;

			@Override
			public ItemStack get() {
				if (stack == null) {
					ItemStack made = of(item.get());
					if (made.isEmpty()) {
						return made;
					}
					stack = made;
				}
				return stack;
			}
		};
	}
}

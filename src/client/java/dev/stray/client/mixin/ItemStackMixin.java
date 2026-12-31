package dev.stray.client.mixin;

import dev.stray.client.item.ForgeOwned;
import dev.stray.client.item.custom.CustomItems;
import dev.stray.client.value.LowestBinLore;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(ItemStack.class)
public class ItemStackMixin {
	@Inject(method = "copy", at = @At("RETURN"), require = 0)
	private void stray$copyCustomKey(CallbackInfoReturnable<ItemStack> cir) {
		CustomItems.copied((ItemStack) (Object) this, cir.getReturnValue());
	}

	/** Item customization: the custom name wins over the item's own (SkyOcean port). */
	@Inject(method = {"getStyledHoverName", "getHoverName"}, at = @At("RETURN"), cancellable = true, require = 0)
	private void stray$customizedName(CallbackInfoReturnable<Component> cir) {
		Component custom = CustomItems.displayName((ItemStack) (Object) this, cir.getReturnValue());
		if (custom != null) {
			cir.setReturnValue(custom);
		}
	}

	@Inject(method = "getTooltipLines", at = @At("RETURN"), cancellable = true)
	private void stray$extraLore(
		Item.TooltipContext context,
		Player player,
		TooltipFlag flag,
		CallbackInfoReturnable<List<Component>> cir
	) {
		List<Component> dyed = CustomItems.withDyeLore((ItemStack) (Object) this, cir.getReturnValue());
		if (dyed != null) {
			cir.setReturnValue(dyed);
		}
		List<Component> owned = ForgeOwned.withOwned((ItemStack) (Object) this, cir.getReturnValue());
		if (owned != null) {
			cir.setReturnValue(owned);
		}
		List<Component> priced = LowestBinLore.withPrice((ItemStack) (Object) this, cir.getReturnValue());
		if (priced != null) {
			cir.setReturnValue(priced);
		}
	}
}

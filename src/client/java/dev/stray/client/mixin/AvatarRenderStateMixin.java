package dev.stray.client.mixin;

import dev.stray.client.visual.ChestHolder;
import dev.stray.client.visual.EarsHolder;
import dev.stray.client.visual.NoammCosmetics;
import dev.stray.client.visual.NoammHolder;
import dev.stray.client.visual.PlayerSizeHolder;
import dev.stray.client.visual.ShopChest;
import dev.stray.client.visual.ShopWings;
import dev.stray.client.visual.WingsHolder;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AvatarRenderState.class)
public abstract class AvatarRenderStateMixin implements WingsHolder, ChestHolder, EarsHolder, PlayerSizeHolder, NoammHolder {
	@Unique
	private NoammCosmetics.Look stray$noamm;

	@Override
	public NoammCosmetics.Look stray$noamm() {
		return this.stray$noamm;
	}

	@Override
	public void stray$setNoamm(NoammCosmetics.Look look) {
		this.stray$noamm = look;
	}

	@Unique
	private dev.stray.client.visual.ShopEars.Ears stray$ears;

	@Override
	public dev.stray.client.visual.ShopEars.Ears stray$ears() {
		return this.stray$ears;
	}

	@Override
	public void stray$setEars(dev.stray.client.visual.ShopEars.Ears ears) {
		this.stray$ears = ears;
	}

	@Unique
	private float[] stray$size;

	@Override
	public float[] stray$size() {
		return this.stray$size;
	}

	@Override
	public void stray$setSize(float[] size) {
		this.stray$size = size;
	}

	@Unique
	private boolean stray$chest;

	@Unique
	private ShopChest.Chest stray$chestLook;

	@Override
	public ShopChest.Chest stray$chestLook() {
		return this.stray$chestLook;
	}

	@Override
	public void stray$setChestLook(ShopChest.Chest look) {
		this.stray$chestLook = look;
	}

	@Unique
	private ShopWings.Wings stray$wings;

	@Override
	public ShopWings.Wings stray$wings() {
		return this.stray$wings;
	}

	@Override
	public void stray$setWings(ShopWings.Wings wings) {
		this.stray$wings = wings;
	}

	@Override
	public boolean stray$chest() {
		return this.stray$chest;
	}

	@Override
	public void stray$setChest(boolean chest) {
		this.stray$chest = chest;
	}
}

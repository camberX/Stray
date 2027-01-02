package dev.stray.client.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.stray.client.ui.MenuFont;
import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;
import java.util.function.Supplier;

/**
 * Remembers the glyph atlases of Stray's fonts so {@link GlyphRenderStateMixin} can smooth them, and
 * empties them first: vanilla never clears the 1 px gaps between glyphs, and smoothing reaches into
 * them, so leftover video memory showed up as thin lines around letters and spaces.
 */
@Mixin(FontTexture.class)
public abstract class FontTextureMixin extends AbstractTexture {
	@Inject(method = "<init>", at = @At("RETURN"))
	private void stray$smooth(Supplier<String> label, GlyphRenderTypes renderTypes, boolean colored, CallbackInfo ci) {
		String name = label.get();
		if (name != null && name.startsWith("stray:") && this.textureView != null) {
			stray$clear();
			MenuFont.SMOOTH_ATLASES.add(this.textureView);
		}
	}

	@Unique
	private void stray$clear() {
		int width = this.texture.getWidth(0);
		int height = this.texture.getHeight(0);
		ByteBuffer empty = MemoryUtil.memCalloc(width * height * this.texture.getFormat().blockSize());
		try {
			RenderSystem.getDevice().createCommandEncoder().writeToTexture(this.texture, empty, 0, 0, 0, 0, width, height);
		} finally {
			MemoryUtil.memFree(empty);
		}
	}
}

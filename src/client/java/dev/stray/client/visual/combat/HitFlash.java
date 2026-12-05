package dev.stray.client.visual.combat;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.mixin.OverlayTextureAccessor;
import dev.stray.client.ui.SignatureLook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;

/**
 * Hit flash: a hit mob flashes in the accent colour and eases back, instead of vanilla's red
 * tint that is just on or off.
 *
 * <p>Entities are tinted through the game's overlay texture: its hurt rows are red in every
 * column. Here those rows are recoloured to the accent, with the strength going up column by
 * column, and each hit mob picks the column for how far its flash has faded (from its hurt
 * time and the partial tick, so it fades every frame). Nothing extra is drawn.
 */
public final class HitFlash {
	/** Vanilla's hurt red, put back when the flash is off. */
	private static final int VANILLA_RED = 0xB2FF0000;
	private static final int RED_V = 3;
	private static final int PLAIN_V = 10;
	/** What the overlay texture is coloured for: accent and strength, or -1 for vanilla. */
	private static long painted = -1L;

	/** When you last hit each entity yourself (nanoTime), so it flashes even without the server's hurt animation. */
	private static final java.util.Map<Integer, Long> ATTACKED = new java.util.concurrent.ConcurrentHashMap<>();
	private static final long ATTACK_FLASH = 450_000_000L;

	private HitFlash() {
	}

	/** You hit {@code target} (your own attack, read only). */
	public static void onAttack(net.minecraft.world.entity.Entity target) {
		if (target == null) {
			return;
		}
		if (ATTACKED.size() > 256) {
			ATTACKED.clear();
		}
		ATTACKED.put(target.getId(), System.nanoTime());
	}

	/** When you last hit this entity yourself, 0 for never. */
	public static long attackedAt(int id) {
		Long at = ATTACKED.get(id);
		return at == null ? 0L : at;
	}

	public static boolean enabled() {
		StrayConfig config = StrayConfig.get();
		return config != null && config.hitFlash;
	}

	/** The flash for this frame: 1 on the hit, eased out to 0 over the hurt time. */
	public static void extract(LivingEntity entity, LivingEntityRenderState state, float partialTick) {
		if (!(state instanceof HitFlashHolder holder)) {
			return;
		}
		if (!enabled() || entity.isDeadOrDying()) {
			holder.stray$setHitFlash(0f);
			return;
		}
		// From the server's hurt animation, or your own hit when the server sends none.
		float hurt = entity.hurtTime > 0 ? Math.max(0f, Math.min(1f, (entity.hurtTime - partialTick) / 10f)) : 0f;
		long since = System.nanoTime() - attackedAt(entity.getId());
		float own = since >= 0 && since < ATTACK_FLASH ? 1f - since / (float) ATTACK_FLASH : 0f;
		float t = Math.max(hurt, own);
		holder.stray$setHitFlash(t * t);
	}

	/** Overlay coords with the flash: the accent column for its strength, or no red at all. */
	public static int overlay(LivingEntityRenderState state, float whiteProgress) {
		float flash = state instanceof HitFlashHolder holder ? holder.stray$hitFlash() : 0f;
		if (flash > 0.001f) {
			return OverlayTexture.pack(OverlayTexture.u(flash), RED_V);
		}
		return OverlayTexture.pack(OverlayTexture.u(whiteProgress), PLAIN_V);
	}

	/** Recolours the overlay texture's hurt rows when the setting or the accent changes. Render thread. */
	public static void tick() {
		Minecraft client = Minecraft.getInstance();
		if (client.gameRenderer == null) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		int strength = config == null ? 70 : Math.max(20, Math.min(100, config.hitFlashStrength));
		int accent = CombatColors.rgb(config == null || config.hitFlashAccent, config == null ? 0 : config.hitFlashRgb);
		long want = enabled() ? ((long) accent << 8) | strength : -2L;
		if (want == painted) {
			return;
		}
		DynamicTexture texture = ((OverlayTextureAccessor) client.gameRenderer.overlayTexture()).stray$texture();
		if (texture == null || texture.getPixels() == null) {
			return;
		}
		var pixels = texture.getPixels();
		for (int y = 0; y < 8; y++) {
			for (int x = 0; x < 16; x++) {
				int color;
				if (want == -2L) {
					color = VANILLA_RED;
				} else {
					// Alpha is how much of the model's own colour stays: column 0 keeps it all.
					float k = x / 15f * strength / 100f * 0.8f;
					color = (Math.round((1f - k) * 255f) << 24) | accent;
				}
				pixels.setPixel(x, y, color);
			}
		}
		texture.upload();
		painted = want;
	}
}

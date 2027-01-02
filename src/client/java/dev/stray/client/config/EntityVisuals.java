package dev.stray.client.config;

import dev.stray.Edition;
import dev.stray.client.render.GlowBlurRadius;

import static dev.stray.client.config.StrayConfig.positive;
import static dev.stray.client.config.StrayConfig.rgb;

public final class EntityVisuals {
	/** The ways to show an entity, as bits: usually one of them, but any number can be on. */
	public static final int GLOW = 1;
	public static final int HAZE = 2;
	public static final int PATTERN = 4;
	public static final int BOX = 8;
	public static final int[] STYLES = {GLOW, HAZE, PATTERN, BOX};

	/** What switching the ESP back on brings back. */
	public int lastStyles = GLOW;
	/** The model filled with a blur and molten haze (full edition). */
	public boolean hazeEnabled = false;
	public boolean hazeThroughWalls = false;
	/** Colour in the haze, by its opacity. */
	public int hazeColor = 0x592FB5FF;
	/** The line around the model; no opacity, no line. */
	public int hazeOutline = 0xFF2FB5FF;
	/** Width of that line on a 1080p screen, in pixels. */
	public float hazeWidth = 2f;
	public float hazeBlur = 0.4f;
	public float hazeAmount = 0.5f;
	public boolean glowEnabled = false;
	public boolean glowThroughWalls = false;
	public float glowRadius = GlowBlurRadius.DEFAULT;
	public float glowOpacity = 0.58f;
	public int glowRgb = 0x2FB5FF;
	public boolean nametagsEnabled = false;
	public boolean nametagThroughWalls = false;
	public boolean nametagDistance = false;
	public String nametagStyle = "custom";
	public int nametagRange = 128;
	public float nametagScale = 1.0f;
	public float nametagOpacity = 1.0f;
	public boolean healthEnabled = false;
	public boolean healthThroughWalls = false;
	public String healthSide = "right";
	public String healthStyle = "stray";
	public int healthFullRgb = 0x17EB17;
	public int healthEmptyRgb = 0xEB1717;
	public int healthRange = 48;
	public float healthWidth = 3f;
	public boolean boxEnabled = false;
	public boolean boxThroughWalls = false;
	/** Star mobs, full edition: drawn in the streamproof overlay instead of the game frame. */
	public boolean boxStreamproof = false;
	public int boxRange = 48;
	public int boxRgb = 0x2FB5FF;
	public float boxOpacity = 0.90f;
	public float boxFill = 0.12f;
	public float boxWidth = 2f;
	/** Streamproof star mob boxes: 0 full outline, 1 corners only. */
	public int boxStyle = 0;
	/** Streamproof: a thin dark edge either side of the line, so it reads on bright scenes. */
	public boolean boxOutline = false;
	/** Streamproof: the mob's nameplate (name and health) above the box. */
	public boolean boxName = false;
	/** Streamproof: distance in blocks under the box. */
	public boolean boxDistance = false;
	/** Streamproof: a line from the bottom of the screen to the box. */
	public boolean boxTracer = false;
	public boolean shaderEnabled = false;
	public boolean shaderThroughWalls = false;
	public boolean shaderSilhouette = true;
	public int shaderRgb = 0x4FD6EA;
	public int shaderOutlineRgb = 0x7FEFFF;
	public float shaderFill = 0.32f;
	public float shaderOutline = 0.90f;
	public float shaderSmoke = 0.55f;
	public String shaderStyle = "smoke";

	/** The styles that are on. */
	public int styles() {
		return (glowEnabled ? GLOW : 0) | (hazed() ? HAZE : 0) | (shaderEnabled ? PATTERN : 0) | (boxEnabled ? BOX : 0);
	}

	public void setStyles(int styles) {
		if (styles == 0 && styles() != 0) {
			lastStyles = styles();
		}
		glowEnabled = (styles & GLOW) != 0;
		hazeEnabled = (styles & HAZE) != 0;
		shaderEnabled = (styles & PATTERN) != 0;
		boxEnabled = (styles & BOX) != 0;
	}

	/** On with the styles it had last, or off. */
	public void setOn(boolean on) {
		setStyles(on ? lastStyles : 0);
		if (on && styles() == 0) {
			setStyles(GLOW);
		}
	}

	public boolean hazed() {
		return hazeEnabled && !Edition.LEGIT;
	}

	/** Whether the entity goes into the outline buffer: for a glow, the haze or both. */
	public boolean outlined() {
		return glowEnabled || hazed();
	}

	/** One switch for every style that is on. */
	public boolean throughWalls() {
		return glowEnabled && glowThroughWalls || hazed() && hazeThroughWalls
			|| shaderEnabled && shaderThroughWalls || boxEnabled && boxThroughWalls;
	}

	public void setThroughWalls(boolean through) {
		glowThroughWalls = through;
		hazeThroughWalls = through;
		shaderThroughWalls = through;
		boxThroughWalls = through;
	}

	/** A colour with its opacity, by the name the colour picker uses. */
	int color(String name) {
		return switch (name) {
			case "glow" -> argb(glowRgb, glowOpacity);
			case "box" -> argb(boxRgb, boxOpacity);
			case "pattern" -> argb(shaderRgb, shaderFill);
			case "patternOutline" -> argb(shaderOutlineRgb, 1f);
			case "haze" -> hazeColor;
			default -> hazeOutline;
		};
	}

	void setColor(String name, int argb) {
		float opacity = (argb >>> 24) / 255f;
		switch (name) {
			case "glow" -> {
				glowRgb = argb & 0xFFFFFF;
				glowOpacity = StrayConfig.clamp(opacity, 0.15f, 0.90f);
			}
			case "box" -> {
				boxRgb = argb & 0xFFFFFF;
				boxOpacity = StrayConfig.clamp(opacity, 0.15f, 1f);
			}
			case "pattern" -> {
				shaderRgb = argb & 0xFFFFFF;
				shaderFill = StrayConfig.clamp(opacity, 0.08f, 0.85f);
			}
			case "patternOutline" -> shaderOutlineRgb = argb & 0xFFFFFF;
			case "haze" -> hazeColor = argb;
			default -> hazeOutline = argb;
		}
	}

	private static int argb(int rgb, float opacity) {
		return Math.round(opacity * 255f) << 24 | rgb & 0xFFFFFF;
	}

	public void clamp() {
		hazeWidth = StrayConfig.clamp(hazeWidth, 1f, 8f);
		hazeBlur = StrayConfig.clamp(hazeBlur, 0f, 1f);
		hazeAmount = StrayConfig.clamp(hazeAmount, 0f, 1f);
		boxStyle = boxStyle == 1 ? 1 : 0;
		glowRadius = positive(glowRadius, GlowBlurRadius.DEFAULT, GlowBlurRadius.MIN, GlowBlurRadius.MAX);
		glowOpacity = positive(glowOpacity, 0.58f, 0.15f, 0.90f);
		glowRgb = rgb(glowRgb, 0x2FB5FF);
		nametagStyle = nametagCustom() ? "custom" : "vanilla";
		nametagRange = positive(nametagRange, 128, 64, 256);
		nametagScale = positive(nametagScale, 1f, 0.50f, 2.00f);
		nametagOpacity = positive(nametagOpacity, 1f, 0.15f, 1f);
		healthSide = StrayConfig.normalizeHealthBarSide(healthSide);
		healthStyle = StrayConfig.normalizeHealthBarStyle(healthStyle);
		healthFullRgb = rgb(healthFullRgb, 0x17EB17);
		healthEmptyRgb = rgb(healthEmptyRgb, 0xEB1717);
		healthRange = positive(healthRange, 48, 16, 96);
		healthWidth = positive(healthWidth, 3f, 1f, 6f);
		boxRange = positive(boxRange, 48, 16, 96);
		boxRgb = rgb(boxRgb, 0x2FB5FF);
		boxOpacity = positive(boxOpacity, 0.90f, 0.15f, 1f);
		boxFill = StrayConfig.clamp(boxFill < 0f ? 0.12f : boxFill, 0f, 0.55f);
		boxWidth = positive(boxWidth, 2f, 1f, 6f);
		shaderRgb = rgb(shaderRgb, 0x4FD6EA);
		shaderOutlineRgb = rgb(shaderOutlineRgb, StrayConfig.liftedOutlineRgb(shaderRgb));
		shaderFill = positive(shaderFill, 0.32f, 0.08f, 0.85f);
		shaderOutline = positive(shaderOutline, 0.90f, 0.15f, 1.50f);
		shaderSmoke = positive(shaderSmoke, 0.55f, 0.10f, 1.50f);
		shaderStyle = StrayConfig.normalizeHeldItemShaderStyle(shaderStyle);
	}

	public boolean nametagCustom() {
		return !"vanilla".equalsIgnoreCase(nametagStyle);
	}

	public String nametagStyleLabel() {
		return nametagCustom() ? "Stray" : "Vanilla";
	}

	public void cycleNametagStyle() {
		nametagStyle = nametagCustom() ? "vanilla" : "custom";
	}

	public boolean healthRight() {
		return !"left".equalsIgnoreCase(healthSide);
	}

	public String healthSideLabel() {
		return healthRight() ? "Right" : "Left";
	}

	public void cycleHealthSide() {
		healthSide = healthRight() ? "left" : "right";
	}

	public boolean healthCsgo() {
		return "csgo".equalsIgnoreCase(healthStyle);
	}

	public String healthStyleLabel() {
		return healthCsgo() ? "CS:GO" : "Stray";
	}

	public void cycleHealthStyle() {
		healthStyle = healthCsgo() ? "stray" : "csgo";
	}

	public float shaderStyleIndex() {
		return StrayConfig.shaderStyleIndex(shaderStyle);
	}

	public boolean anyEnabled() {
		return outlined() || nametagsEnabled || healthEnabled || boxEnabled || shaderEnabled;
	}
}

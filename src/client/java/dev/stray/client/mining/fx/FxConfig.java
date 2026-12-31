package dev.stray.client.mining.fx;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;

/**
 * Settings of the mining effects (pristine procs, proc tracker), kept inside
 * {@link StrayConfig}. Counts and learned values are in {@link FxStats}.
 *
 * <p>Defaults and ranges from Kamie's GlassAddons (MIT, see assets/stray/mining_fx/LICENSE-GlassAddons.txt).
 */
public final class FxConfig {
	// ---- the modules
	public boolean funPristine = false;
	public boolean trackerHud = false;

	// ---- pristine procs
	public boolean funSounds = true;
	public boolean funText = true;
	/** Percent. */
	public int funVolume = 100;
	/** Each proc in a row plays its sounds higher. */
	public boolean procPitch = true;
	/** Pitch added per consecutive proc, and the most it adds, in percent. */
	public int procPitchStep = 8;
	public int procPitchMax = 70;
	public int procPitchWindow = 20;
	/** What counts as "in a row": 0 = within the window (seconds), 1 = back-to-back gemstones. */
	public int procPitchMode = 1;
	/** Back-to-back: gemstones without a proc allowed between two procs. */
	public int procPitchMisses = 0;
	/** Index into {@link PristineFx#SOUND_PROFILES}. */
	public int funSoundProfile = 4;
	/** Index into {@link PristineFx#LOOKS}. */
	public int funLook = 3;
	/** Index into {@link PristineFx#COIN_STYLES}. */
	public int funCoinStyle = 1;
	/** Degrees, 0 = gold. */
	public int funCoinHue = 0;
	public int funCoinOpacity = 100;
	public int funCoinSize = 100;
	public int funGemOpacity = 90;
	/** Replace the sound of gemstones breaking near you with the style's own. */
	public boolean funBreakSound = true;
	/** Never play Minecraft's own glass break sound. */
	public boolean muteGlassBreak = false;
	public int funTextHue = 0;
	public int funTextSize = 130;
	public int funTextDuration = 130;
	/** Index into {@link PristineFx#RAINBOW_MODES}. */
	public int funRainbow = 0;
	public int funRainbowSpeed = 100;
	public int funRainbowSpread = 100;

	// ---- your own files (folder names, empty = built in)
	public String funSoundPack = "";
	public String texturePack = "";
	/** Pictures are shrunk to this many pixels. */
	public int textureDetail = 16;

	// ---- proc tracker
	public boolean trackerAlways = false;

	public static FxConfig get() {
		return StrayConfig.get().miningFx;
	}

	/** Whether anything here is on, and you're in SkyBlock. */
	public boolean on() {
		return (funPristine || trackerHud) && SkyblockLocation.inSkyblock;
	}

	/** After loading: every value back in its range. */
	public void clamp() {
		funVolume = Math.clamp(funVolume, 0, 100);
		procPitchStep = Math.clamp(procPitchStep, 1, 25);
		procPitchMax = Math.clamp(procPitchMax, 5, 100);
		procPitchWindow = Math.clamp(procPitchWindow, 2, 120);
		procPitchMode = Math.clamp(procPitchMode, 0, 1);
		procPitchMisses = Math.clamp(procPitchMisses, 0, 10);
		funLook = Math.clamp(funLook, 0, PristineFx.LOOKS.length - 1);
		funCoinStyle = Math.clamp(funCoinStyle, 0, PristineFx.COIN_STYLES.length - 1);
		funCoinHue = Math.floorMod(funCoinHue, 360);
		funCoinOpacity = Math.clamp(funCoinOpacity, 10, 100);
		funCoinSize = Math.clamp(funCoinSize, 50, 200);
		funGemOpacity = Math.clamp(funGemOpacity, 20, 100);
		funSoundProfile = Math.clamp(funSoundProfile, 0, PristineFx.SOUND_PROFILES.length - 1);
		funTextHue = Math.clamp(funTextHue, 0, 360);
		funTextSize = Math.clamp(funTextSize, 50, 250);
		funTextDuration = Math.clamp(funTextDuration, 50, 300);
		funRainbow = Math.clamp(funRainbow, 0, PristineFx.RAINBOW_MODES.length - 1);
		funRainbowSpeed = Math.clamp(funRainbowSpeed, 10, 400);
		funRainbowSpread = Math.clamp(funRainbowSpread, 0, 300);
		funSoundPack = text(funSoundPack);
		texturePack = text(texturePack);
		textureDetail = Math.clamp(textureDetail, 8, 32);
	}

	private static String text(String value) {
		return value == null ? "" : value;
	}
}

package dev.stray.client.dungeon;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;

/** The withers of the floor 7 boss fight: Maxor, Storm, Goldor and Necron. */
public final class WitherEsp {
	/** The Wither King's room (M7) is below this; its withers are not bosses. */
	private static final double LAST_ROOM = 45;
	/** The invisible withers that only hold a boss bar never leave this. */
	private static final int BOSS_BAR = 800;

	/** Debug: any wither in a singleplayer world. */
	private static boolean anywhere;

	private WitherEsp() {
	}

	public static boolean anywhere() {
		return anywhere;
	}

	public static void setAnywhere(boolean value) {
		anywhere = value;
	}

	public static boolean marked(Entity entity) {
		if (!(entity instanceof WitherBoss wither) || StrayConfig.get().witherVisuals.styles() == 0) {
			return false;
		}
		Minecraft client = Minecraft.getInstance();
		if (anywhere && client.hasSingleplayerServer()) {
			return true;
		}
		if (wither.isInvisible() || wither.getInvulnerableTicks() == BOSS_BAR) {
			return false;
		}
		return DevMode.on() || SkyblockLocation.inDungeon && SkyblockLocation.inBoss && SkyblockLocation.dungeonFloor == 7
			&& client.player != null && client.player.getY() > LAST_ROOM;
	}
}

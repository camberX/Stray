package dev.stray.client.slayer;

import dev.stray.client.config.SlayerSettings;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.location.SkyblockLocation;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.player.Player;

/**
 * Slayer cleanup for Voidgloom crowds: which laser guardians (Broken Heart Radiation) and
 * Nukekubi skulls belong to other people's bosses. Yours hurt, so whenever it isn't certain
 * whose they are, they stay visible.
 */
public final class SlayerSeraph {
	private static final Pattern SPAWNED_BY = Pattern.compile("Spawned by: (\\w+)");
	/** The laser guardians sit in the boss (Skytils uses the same distance). */
	private static final double LASER_RANGE = 3.5;
	/** A skull keeps what it was judged as after this many ticks, however people move about. */
	private static final int SETTLE_TICKS = 10;

	private static IntOpenHashSet hidden = new IntOpenHashSet();
	/** Skulls in sight: ticks seen, negative once settled as someone else's, 1000 and up as yours. */
	private static final Int2IntOpenHashMap SKULLS = new Int2IntOpenHashMap();
	private static final int YOURS = 1000;

	private SlayerSeraph() {
	}

	/** Someone else's laser or skull, not to be drawn. */
	public static boolean hidden(Entity entity) {
		return !hidden.isEmpty() && hidden.contains(entity.getId());
	}

	static boolean hidesAny() {
		return !hidden.isEmpty();
	}

	public static void tick(Minecraft client) {
		SlayerSettings s = StrayConfig.get().slayer;
		if (client.player == null || client.level == null || !SkyblockLocation.inSkyblock || !s.cleanup || !s.hideOthersLasers && !s.hideOthersSkulls
			|| !"The End".equalsIgnoreCase(SkyblockLocation.area)) {
			clear();
			return;
		}
		LivingEntity mine = SlayerApi.ownBoss();
		boolean fighting = SlayerApi.inBossFight() || SlayerApi.state() == SlayerApi.State.COCOONED || SlayerApi.boss() != null;
		if (fighting && mine == null) {
			clear(); // your boss is up but can't be told apart: hide nothing
			return;
		}
		List<Entity> others = null;
		IntOpenHashSet next = new IntOpenHashSet();
		IntOpenHashSet seen = new IntOpenHashSet();
		for (Entity entity : client.level.entitiesForRendering()) {
			boolean laser = s.hideOthersLasers && entity instanceof Guardian;
			boolean skull = !laser && s.hideOthersSkulls && entity instanceof ArmorStand stand
				&& !stand.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && SlayerWorld.nukekubi(stand);
			if (!laser && !skull) {
				continue;
			}
			if (mine == null) {
				next.add(entity.getId()); // no boss of yours, so none of these are
				continue;
			}
			if (others == null) {
				others = others(client, mine);
			}
			if (laser) {
				double toMine = entity.distanceToSqr(mine);
				if (toMine > LASER_RANGE * LASER_RANGE) {
					next.add(entity.getId());
				}
				continue;
			}
			int id = entity.getId();
			seen.add(id);
			int state = SKULLS.getOrDefault(id, 0);
			boolean theirs = state < 0;
			if (state >= 0 && state < YOURS) {
				double toMine = Math.min(entity.distanceToSqr(client.player), entity.distanceToSqr(mine));
				theirs = false;
				for (Entity other : others) {
					theirs |= entity.distanceToSqr(other) < toMine;
				}
				SKULLS.put(id, state + 1 < SETTLE_TICKS ? state + 1 : theirs ? -1 : YOURS);
			}
			if (theirs) {
				next.add(id);
			}
		}
		SKULLS.keySet().removeIf((int id) -> !seen.contains(id));
		hidden = next;
	}

	/** Other people's bosses and the people they belong to. */
	private static List<Entity> others(Minecraft client, LivingEntity mine) {
		List<Entity> out = new ArrayList<>();
		String me = SlayerApi.playerName();
		for (SlayerTags.Tag tag : SlayerTags.all()) {
			for (String line : tag.lines()) {
				Matcher m = SPAWNED_BY.matcher(line);
				if (!m.find() || m.group(1).equalsIgnoreCase(me)) {
					continue;
				}
				out.add(tag.owner() != null && tag.owner() != mine ? tag.owner() : tag.entity());
				for (Player player : client.level.players()) {
					if (player != client.player && player.getGameProfile().name().equalsIgnoreCase(m.group(1))) {
						out.add(player);
					}
				}
			}
		}
		return out;
	}

	private static void clear() {
		if (!hidden.isEmpty()) {
			hidden = new IntOpenHashSet();
		}
		SKULLS.clear();
	}
}

package dev.stray.client.mining;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.item.ItemText;
import dev.stray.client.location.SkyblockLocation;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.scores.PlayerTeam;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Break ticks: how many ticks the block you're mining takes with your Mining Speed (SkyBlock
 * formula: strength x 30 / speed, at least 4, or 1 when it instamines), and how many ticks
 * you've been breaking it.
 */
public final class BreakTicks {
	private static final Pattern SPEED = Pattern.compile(
		"(?i)mining speed\\s*:?\\s*(?:[^\\p{L}\\d\\s]{1,4}\\s*)?(\\d[\\d,]*)"
	);
	private static final Pattern POWER = Pattern.compile(
		"(?i)breaking power\\s*:?\\s*(?:[^\\p{L}\\d\\s]{1,4}\\s*)?(\\d+)"
	);
	/** Hypixel's floor for a block that doesn't instamine. */
	private static final int MIN_TICKS = 4;

	private static BlockPos breakingPos;
	private static int broken;
	/** Needed ticks for the block (-1 unknown, 0 too weak to break). */
	private static int needed = -1;
	private static int cachedTick = Integer.MIN_VALUE;
	private static int cachedSpeed;
	private static int cachedPower;

	private BreakTicks() {
	}

	/** Ticks broken so far on the current block; 0 when not breaking. */
	public static int broken() {
		return broken;
	}

	/** Ticks the current block takes: -1 unknown block or speed, 0 not enough Breaking Power. */
	public static int needed() {
		return needed;
	}

	/** End of each client tick. */
	public static void tick(Minecraft client) {
		if (!StrayConfig.get().breakProgress || !StrayConfig.get().breakTicksHud || client.player == null || client.gui.screen() != null
			|| !client.options.keyAttack.isDown() || client.hitResult == null || client.hitResult.getType() != HitResult.Type.BLOCK
			|| !(client.hitResult instanceof BlockHitResult hit) || client.level == null) {
			breakingPos = null;
			broken = 0;
			return;
		}
		BlockPos pos = hit.getBlockPos();
		if (!pos.equals(breakingPos)) {
			breakingPos = pos.immutable();
			broken = 0;
			needed = needed(client, client.level.getBlockState(pos).getBlock());
		}
		broken++;
	}

	private static int needed(Minecraft client, Block block) {
		Profile profile = profile(block);
		if (profile == null) {
			return -1;
		}
		int[] stats = stats(client);
		int speed = stats[0];
		if (speed <= 0) {
			return -1;
		}
		if (stats[1] > 0 && stats[1] < profile.power()) {
			return 0;
		}
		if (speed > (long) profile.strength() * (profile.ore() ? 60L : 30L)) {
			return 1;
		}
		return Math.max(MIN_TICKS, Math.round(profile.strength() * 30f / speed));
	}

	private static Profile profile(Block block) {
		if (block == null || !SkyblockLocation.inSkyblock) {
			return null;
		}
		if (block == Blocks.STONE) {
			if (hardStoneIsland()) {
				return new Profile(50, 4, false);
			}
			if (goldOrCaverns()) {
				return new Profile(15, 1, false);
			}
			return null;
		}
		if (block == Blocks.COBBLESTONE) {
			if (glaciteArea()) {
				return new Profile(5600, 9, true);
			}
			if (goldOrCaverns()) {
				return new Profile(20, 1, false);
			}
			return null;
		}
		if (block == Blocks.NETHERRACK && crimson()) {
			return new Profile(8, 1, false);
		}
		if (block == Blocks.OBSIDIAN && miningIsland()) {
			return new Profile(500, 4, true);
		}
		if (block == Blocks.POLISHED_DIORITE && (dwarven() || glaciteArea())) {
			return new Profile(2000, 5, true);
		}
		if (mithrilIsland()) {
			if (block == Blocks.WOOL.pick(DyeColor.GRAY) || block == Blocks.DYED_TERRACOTTA.pick(DyeColor.CYAN)) {
				return new Profile(500, 4, true);
			}
			if (block == Blocks.PRISMARINE || block == Blocks.PRISMARINE_BRICKS || block == Blocks.DARK_PRISMARINE) {
				return new Profile(800, 4, true);
			}
		}
		if (glaciteArea()) {
			if (block == Blocks.SMOOTH_RED_SANDSTONE || block == Blocks.TERRACOTTA || block == Blocks.DYED_TERRACOTTA.pick(DyeColor.BROWN)) {
				return new Profile(5600, 9, true);
			}
			if (block == Blocks.CLAY) {
				return new Profile(5600, 9, true);
			}
		}
		Profile gem = gemstone(block);
		if (gem != null && gemstoneIsland()) {
			return gem;
		}
		Profile ore = ore(block, mithrilIsland());
		if (ore != null && (mithrilIsland() || goldOrCaverns())) {
			return ore;
		}
		if (block == Blocks.NETHER_QUARTZ_ORE && (goldOrCaverns() || crimson())) {
			return new Profile(30, 1, true);
		}
		return null;
	}

	private static Profile gemstone(Block block) {
		if (block == Blocks.STAINED_GLASS.pick(DyeColor.RED)) {
			return new Profile(2300, 6, true);
		}
		if (block == Blocks.STAINED_GLASS.pick(DyeColor.ORANGE)
			|| block == Blocks.STAINED_GLASS.pick(DyeColor.PURPLE)
			|| block == Blocks.STAINED_GLASS.pick(DyeColor.LIME)
			|| block == Blocks.STAINED_GLASS.pick(DyeColor.WHITE)
			|| block == Blocks.STAINED_GLASS.pick(DyeColor.LIGHT_BLUE)) {
			return new Profile(3000, 7, true);
		}
		if (block == Blocks.STAINED_GLASS.pick(DyeColor.YELLOW)) {
			return new Profile(3800, 8, true);
		}
		if (block == Blocks.STAINED_GLASS.pick(DyeColor.MAGENTA)) {
			return new Profile(4800, 9, true);
		}
		if (block == Blocks.STAINED_GLASS.pick(DyeColor.BLUE)
			|| block == Blocks.STAINED_GLASS.pick(DyeColor.GREEN)
			|| block == Blocks.STAINED_GLASS.pick(DyeColor.BROWN)
			|| block == Blocks.STAINED_GLASS.pick(DyeColor.BLACK)) {
			return new Profile(5200, 9, true);
		}
		return null;
	}

	private static Profile ore(Block block, boolean pure) {
		if (block == Blocks.COAL_ORE || block == Blocks.DEEPSLATE_COAL_ORE) {
			return pure ? new Profile(600, 3, true) : new Profile(30, 1, true);
		}
		if (block == Blocks.IRON_ORE || block == Blocks.DEEPSLATE_IRON_ORE
			|| block == Blocks.LAPIS_ORE || block == Blocks.DEEPSLATE_LAPIS_ORE) {
			return pure ? new Profile(600, 3, true) : new Profile(30, 2, true);
		}
		if (block == Blocks.GOLD_ORE || block == Blocks.DEEPSLATE_GOLD_ORE
			|| block == Blocks.DIAMOND_ORE || block == Blocks.DEEPSLATE_DIAMOND_ORE
			|| block == Blocks.EMERALD_ORE || block == Blocks.DEEPSLATE_EMERALD_ORE
			|| block == Blocks.REDSTONE_ORE || block == Blocks.DEEPSLATE_REDSTONE_ORE) {
			return pure ? new Profile(600, 3, true) : new Profile(30, 3, true);
		}
		return null;
	}

	private static boolean miningIsland() {
		return hardStoneIsland() || dwarven() || glaciteArea() || goldOrCaverns() || crimson();
	}

	private static boolean hardStoneIsland() {
		return SkyblockLocation.inCrystalHollows() || glaciteArea();
	}

	private static boolean gemstoneIsland() {
		return SkyblockLocation.inCrystalHollows() || SkyblockLocation.inMinesOfDivan();
	}

	private static boolean mithrilIsland() {
		return SkyblockLocation.inCrystalHollows() || dwarven() || glaciteArea();
	}

	private static boolean dwarven() {
		return place().contains("dwarven");
	}

	private static boolean glaciteArea() {
		String place = place();
		return place.contains("glacite") || place.contains("mineshaft");
	}

	private static boolean goldOrCaverns() {
		String place = place();
		return place.contains("gold mine") || place.contains("deep cavern");
	}

	private static boolean crimson() {
		return place().contains("crimson");
	}

	private static String place() {
		String area = SkyblockLocation.area == null ? "" : SkyblockLocation.area;
		String poi = SkyblockLocation.poi == null ? "" : SkyblockLocation.poi;
		return (area + " " + poi).toLowerCase(Locale.ROOT);
	}

	private static int[] stats(Minecraft client) {
		int tick = client.player == null ? -1 : client.player.tickCount;
		if (tick == cachedTick) {
			return new int[]{cachedSpeed, cachedPower};
		}
		int speed = 0;
		int power = 0;
		if (client.player != null) {
			int[] held = fromText(client.player.getMainHandItem());
			speed = held[0];
			power = held[1];
			ClientPacketListener connection = client.player.connection;
			if (connection != null) {
				for (PlayerInfo info : connection.getListedOnlinePlayers()) {
					String line = plain(tabName(info));
					speed = Math.max(speed, first(SPEED, line));
					power = Math.max(power, first(POWER, line));
				}
			}
		}
		cachedTick = tick;
		cachedSpeed = speed;
		cachedPower = power;
		return new int[]{speed, power};
	}

	private static int[] fromText(ItemStack stack) {
		int speed = 0;
		int power = 0;
		ItemText text = ItemText.capture(stack);
		if (text.lore() == null) {
			return new int[]{0, 0};
		}
		for (Component line : text.lore().lines()) {
			String plain = plain(line);
			speed = Math.max(speed, first(SPEED, plain));
			power = Math.max(power, first(POWER, plain));
		}
		return new int[]{speed, power};
	}

	private static Component tabName(PlayerInfo info) {
		Component display = info.getTabListDisplayName();
		if (display != null) {
			return display;
		}
		return PlayerTeam.formatNameForTeam(info.getTeam(), Component.literal(info.getProfile().name()));
	}

	private static int first(Pattern pattern, String line) {
		if (line == null || line.isEmpty()) {
			return 0;
		}
		Matcher matcher = pattern.matcher(line);
		if (!matcher.find()) {
			return 0;
		}
		String digits = matcher.group(1).replace(",", "");
		if (digits.isEmpty() || digits.length() > 9) {
			return 0;
		}
		try {
			int value = Integer.parseInt(digits);
			return value > 0 ? value : 0;
		} catch (NumberFormatException ignored) {
			return 0;
		}
	}

	private static String plain(Component component) {
		if (component == null) {
			return "";
		}
		return Text.strip(component.getString()).replace('\u00A0', ' ').trim();
	}

	private record Profile(int strength, int power, boolean ore) {
	}
}

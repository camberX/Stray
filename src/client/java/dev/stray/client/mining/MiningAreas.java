package dev.stray.client.mining;

import net.minecraft.core.BlockPos;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Hypixel {@code [Area] Titanium} commissions only count ore inside that
 * named Dwarven Mines region. Markers are SkyHanni island-graph nodes with
 * {@code area} / {@code small_area} tags from {@code DWARVEN_MINES.json}.
 * A block belongs to the nearest marker within {@link #MAX_DIST}; other
 * named rooms (Forge, Village, Palace, {@code no_area} corridors) sit as
 * blockers so an adjacent job cannot claim them.
 */
public final class MiningAreas {
	private static final int MAX_DIST = 32;
	private static final int MAX_DIST_SQ = MAX_DIST * MAX_DIST;

	private MiningAreas() {
	}

	public enum Region {
		LAVA_SPRINGS("Lava Springs", "lava springs"),
		CLIFFSIDE_VEINS("Cliffside Veins", "cliffside"),
		RAMPARTS_QUARRY("Rampart's Quarry", "rampart"),
		UPPER_MINES("Upper Mines", "upper mines"),
		ROYAL_MINES("Royal Mines", "royal mines"),
		FAR_RESERVE("Far Reserve", "far reserve"),
		GOBLIN_BURROWS("Goblin Burrows", "goblin burrow"),
		GREAT_ICE_WALL("Great Ice Wall", "ice wall"),
		DWARVEN_VILLAGE("Dwarven Village", "dwarven village"),
		THE_MIST("The Mist", "mist"),
		FORGE_BASIN("Forge Basin", "forge basin");

		private final String label;
		private final String token;

		Region(String label, String token) {
			this.label = label;
			this.token = token;
		}
	}

	private static Region of(int x, int y, int z) {
		Marker best = null;
		long bestDist = Long.MAX_VALUE;
		for (Marker marker : MARKERS) {
			long dist = marker.distSq(x, y, z);
			if (dist < bestDist) {
				bestDist = dist;
				best = marker;
			}
		}
		return bestDist > MAX_DIST_SQ ? null : best.region;
	}

	public static TitaniumFilter filter(List<MiningTracker.Commission> commissions) {
		EnumSet<Region> areas = EnumSet.noneOf(Region.class);
		for (MiningTracker.Commission commission : commissions) {
			String key = normalize(commission.name());
			if (commission.done() || !key.contains("titanium")) {
				continue;
			}
			if (key.equals("titanium") || key.contains("titanium miner")) {
				return TitaniumFilter.ALL;
			}
			Region region = match(key);
			if (region != null) {
				areas.add(region);
			}
		}
		return areas.isEmpty() ? TitaniumFilter.NONE : new TitaniumFilter(true, false, Set.copyOf(areas));
	}

	private static Region match(String key) {
		Region best = null;
		for (Region region : Region.values()) {
			if (key.contains(region.token) && (best == null || region.token.length() > best.token.length())) {
				best = region;
			}
		}
		return best;
	}

	private static String normalize(String name) {
		return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
	}

	public record TitaniumFilter(boolean active, boolean unrestricted, Set<Region> regions) {
		public static final TitaniumFilter NONE = new TitaniumFilter(false, false, Set.of());
		public static final TitaniumFilter ALL = new TitaniumFilter(true, true, Set.of());

		public boolean allows(int x, int y, int z) {
			if (!active || unrestricted) {
				return active;
			}
			Region region = of(x, y, z);
			return region != null && regions.contains(region);
		}

		public boolean allows(BlockPos pos) {
			return allows(pos.getX(), pos.getY(), pos.getZ());
		}
	}

	private record Marker(Region region, int x, int y, int z) {
		long distSq(int bx, int by, int bz) {
			long dx = bx - x;
			long dy = by - y;
			long dz = bz - z;
			return dx * dx + dy * dy + dz * dz;
		}
	}

	private static Stream<Marker> markers(Region region, int... xyz) {
		return IntStream.range(0, xyz.length / 3)
			.mapToObj(i -> new Marker(region, xyz[i * 3], xyz[i * 3 + 1], xyz[i * 3 + 2]));
	}

	/** x, y, z of every marker, region by region. The markers without one are the blockers. */
	private static final Marker[] MARKERS = Stream.of(
		markers(Region.LAVA_SPRINGS,
			8, 191, 2,  28, 192, 6,  30, 195, -9,  82, 195, -20),
		markers(Region.CLIFFSIDE_VEINS,
			-33, 132, 36,  -30, 132, 33,  -18, 129, 58,  -4, 129, 60,  0, 129, 47,  4, 129, 60,
			32, 140, 7,  33, 135, 22,  37, 129, 48,  85, 139, 50,  97, 150, 40),
		markers(Region.RAMPARTS_QUARRY,
			-124, 178, -54,  -124, 201, -35,  -123, 203, -44,  -122, 201, -27,  -122, 206, -55,  -122, 217, -29,
			-121, 205, -49,  -121, 207, -61,  -121, 217, -24,  -120, 149, 16,  -120, 204, -20,  -113, 150, 19,
			-110, 168, -68,  -109, 187, -62,  -108, 222, -60,  -104, 187, -61,  -100, 207, -68,  -98, 217, -41,
			-97, 177, 30,  -97, 192, -39,  -97, 222, -60,  -95, 160, 23,  -94, 188, -61,  -94, 222, -41,
			-93, 222, -60,  -91, 197, 24,  -82, 188, -63,  -80, 195, 25,  -74, 207, -62,  -69, 208, -41,
			-65, 207, -62,  -63, 208, -70,  -63, 208, -41,  -61, 163, -35,  -55, 139, 16,  -53, 213, -55,
			-52, 139, -5,  -50, 166, -34,  -35, 133, 29,  -32, 168, -28,  -31, 143, -21,  -30, 146, 0,
			-30, 176, -32,  -28, 175, -55,  -27, 143, -15),
		markers(Region.UPPER_MINES,
			-155, 165, -13,  -149, 166, -8,  -135, 174, -61,  -129, 175, -56,  -129, 175, -52,  -129, 202, -34,
			-128, 203, -43,  -127, 176, -48,  -127, 202, -37,  -127, 203, -26,  -127, 206, -54,  -126, 217, -20,
			-114, 170, -71,  -110, 168, -71,  -104, 222, -67,  -101, 187, -67,  -97, 222, -67,  -96, 188, -67,
			-94, 222, -69,  -92, 203, -72,  -88, 188, -68,  -83, 188, -69,  -69, 207, -67,  -68, 211, -84,
			-63, 208, -73),
		markers(Region.ROYAL_MINES,
			92, 110, 116,  94, 117, 132,  100, 152, 40,  101, 132, 135,  107, 103, 154,  108, 103, 97,
			114, 168, 29,  118, 146, 61,  118, 150, 97,  120, 168, 29,  125, 134, 51,  129, 150, 98,
			136, 128, 78,  146, 162, 97,  148, 110, 116,  156, 151, 39),
		markers(Region.FAR_RESERVE,
			-157, 150, 5,  -156, 161, 100,  -150, 150, 5,  -141, 152, 89,  -132, 150, 17,  -127, 165, 131,
			-126, 143, 114,  -123, 177, 61,  -112, 172, 60,  -105, 143, 126,  -103, 151, 77,  -98, 143, 108,
			-98, 143, 114,  -95, 160, 114),
		markers(Region.GOBLIN_BURROWS,
			-159, 160, 101,  -144, 152, 91,  -131, 143, 116,  -124, 166, 136,  -106, 145, 134,  -88, 162, 120,
			-57, 136, 155),
		markers(Region.GREAT_ICE_WALL,
			-29, 129, 159,  -4, 129, 145,  4, 129, 145,  38, 131, 167,  67, 165, 135,  71, 141, 148,
			71, 165, 132,  74, 165, 130,  75, 148, 151,  84, 152, 138),
		markers(Region.DWARVEN_VILLAGE,
			-45, 201, -122,  -39, 224, -106,  -3, 203, -68,  25, 203, -134,  39, 202, -92,  64, 201, -103),
		markers(Region.THE_MIST,
			-19, 87, 62,  18, 85, 129,  39, 84, 54,  51, 93, 119,  54, 92, 54,  124, 83, 73,
			128, 83, 59),
		markers(Region.FORGE_BASIN,
			-23, 145, -25,  -21, 145, -17,  -16, 146, 5,  -6, 146, -22,  -4, 148, -32,  0, 146, 24,
			4, 148, -32,  17, 145, -4,  18, 164, -26,  25, 172, -13,  26, 144, -1),
		markers(null,
			-184, 162, 1,  -183, 163, 4,  -182, 162, -37,  -179, 160, -39,  -162, 179, 39,  -161, 177, 60,
			-160, 208, 87,  -157, 152, 3,  -157, 164, -9,  -150, 165, -4,  -146, 150, -30,  -146, 150, -28,
			-137, 174, -61,  -137, 179, 39,  -135, 179, 44,  -128, 150, 17,  -125, 178, 64,  -124, 150, 17,
			-124, 215, -30,  -123, 207, -62,  -121, 178, 64,  -109, 176, 27,  -108, 177, 60,  -106, 144, 130,
			-104, 176, 70,  -100, 178, 30,  -100, 208, 88,  -97, 177, 20,  -94, 202, -34,  -93, 143, 108,
			-93, 143, 115,  -92, 195, 20,  -80, 195, 22,  -73, 201, -122,  -70, 201, -122,  -69, 208, -27,
			-68, 216, -95,  -68, 222, -106,  -63, 208, -27,  -61, 207, -15,  -61, 207, 17,  -60, 206, -41,
			-60, 206, -27,  -59, 163, -33,  -52, 135, 156,  -50, 164, -32,  -49, 211, -55,  -47, 201, -122,
			-43, 222, -119,  -43, 222, -109,  -33, 131, 159,  -30, 161, -25,  -30, 161, 9,  -28, 163, -30,
			-27, 182, -31,  -27, 208, -56,  -27, 208, -50,  -26, 163, -27,  -25, 182, -27,  -25, 199, 41,
			-24, 161, 7,  -24, 183, -31,  -23, 176, -55,  -19, 98, 63,  -18, 126, 61,  -18, 178, -55,
			-15, 208, -59,  -13, 179, -55,  -5, 181, -27,  -5, 183, -30,  -4, 129, 63,  -4, 129, 136,
			-4, 148, -36,  -3, 173, 43,  -2, 147, 28,  0, 149, -34,  2, 147, 28,  4, 129, 63,
			4, 129, 136,  4, 148, -36,  4, 182, 18,  5, 186, 2,  16, 128, 132,  17, 123, 129,
			18, 98, 129,  18, 182, -28,  18, 183, -30,  21, 173, 8,  22, 174, 13,  25, 182, -12,
			26, 203, -139,  28, 193, -10,  29, 142, 3,  32, 159, 17,  38, 119, 53,  38, 126, 51,
			39, 93, 54,  39, 202, -89,  40, 190, -55,  42, 132, 171,  42, 191, -55,  56, 94, 53,
			56, 158, 122,  64, 172, 132,  67, 158, 19,  68, 199, -97,  70, 176, 127,  70, 188, 122,
			71, 188, 116,  71, 200, -102,  74, 187, 153,  74, 200, -105,  75, 141, 148,  75, 188, 113,
			76, 187, 129,  78, 189, 129,  78, 189, 153,  81, 188, 129,  82, 136, 50,  85, 188, 160,
			86, 188, 56,  86, 189, 54,  86, 195, -22,  88, 110, 116,  88, 188, 160,  89, 152, 138,
			91, 117, 132,  96, 197, 157,  96, 197, 181,  97, 132, 137,  98, 195, -21,  99, 195, -24,
			99, 197, 157,  99, 197, 181,  102, 195, -21,  107, 103, 92,  108, 197, 203,  108, 197, 208,
			108, 197, 213,  110, 104, 159,  115, 168, 24,  115, 187, 17,  115, 187, 23,  120, 188, 97,
			121, 141, 60,  122, 189, 97,  124, 122, 60,  127, 95, 59,  129, 152, 104,  129, 188, 107,
			129, 188, 111,  129, 188, 115,  142, 187, 96,  143, 187, 99,  143, 188, 16,  145, 162, 100,
			145, 187, 100,  149, 197, 201,  150, 110, 116,  150, 197, 213,  151, 197, 206,  156, 149, 41,
			159, 197, 181,  163, 197, 181)
	).flatMap(Function.identity()).toArray(Marker[]::new);
}

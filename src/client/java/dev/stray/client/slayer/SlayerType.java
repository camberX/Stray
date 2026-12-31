package dev.stray.client.slayer;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Set;

/** The six slayer bosses, with the names Hypixel uses for them and their mini-bosses. */
public enum SlayerType {
	REVENANT("Revenant Horror", "Zombie", List.of("Atoned Horror"),
		Set.of("Revenant Sycophant", "Revenant Champion", "Deformed Revenant", "Atoned Champion", "Atoned Revenant")),
	TARANTULA("Tarantula Broodfather", "Spider", List.of("Conjoined Brood"),
		Set.of("Tarantula Vermin", "Tarantula Beast", "Mutant Tarantula", "Primordial Jockey", "Primordial Viscount")),
	SVEN("Sven Packmaster", "Wolf", List.of("Packmaster Soul"),
		Set.of("Pack Enforcer", "Sven Follower", "Sven Alpha", "Follower Soul", "Primal Soul")),
	VOID("Voidgloom Seraph", "Enderman", List.of(),
		Set.of("Voidling Devotee", "Voidling Radical", "Voidcrazed Maniac")),
	INFERNO("Inferno Demonlord", "Blaze", List.of(),
		Set.of("Flare Demon", "Kindleheart Demon", "Burningsoul Demon")),
	VAMPIRE("Bloodfiend", "Vampire", List.of("Riftstalker Bloodfiend"), Set.of());

	/** Name shown in the scoreboard quest line and on the boss. */
	public final String displayName;
	/** The mob it is named after in level messages ("Zombie Slayer LVL 5") and profiles. */
	public final String mob;
	private final List<String> otherNames;
	public final Set<String> miniBosses;

	SlayerType(String displayName, String mob, List<String> otherNames, Set<String> miniBosses) {
		this.displayName = displayName;
		this.mob = mob;
		this.otherNames = otherNames;
		this.miniBosses = miniBosses;
	}

	/** The type named in a line like "Voidgloom Seraph IV" (or null). */
	public static SlayerType byName(String line) {
		for (SlayerType type : values()) {
			if (type.named(line)) {
				return type;
			}
		}
		return null;
	}

	/** Whether a line has one of this boss's names in it. */
	boolean named(String line) {
		if (line.contains(displayName)) {
			return true;
		}
		for (String other : otherNames) {
			if (line.contains(other)) {
				return true;
			}
		}
		return false;
	}

	/** Whether an entity is of the kind this boss (and its grind mobs) are. */
	public boolean matches(Entity entity) {
		return switch (this) {
			case REVENANT -> entity instanceof Zombie;
			case TARANTULA -> entity instanceof Spider;
			case SVEN -> entity instanceof Wolf;
			case VOID -> entity instanceof Enderman;
			case INFERNO -> entity instanceof Blaze;
			case VAMPIRE -> entity instanceof Player;
		};
	}

	/** The slayer type that is fought in a sub-area of an island (scoreboard location line). */
	public static SlayerType forArea(String island, String poi) {
		String area = poi == null ? "" : poi;
		String isle = island == null ? "" : island;
		switch (area) {
			case "Graveyard":
				return isle.equalsIgnoreCase("Hub") ? REVENANT : null;
			case "Revenant Cave", "Crypts":
				return REVENANT;
			case "Spider Mound", "Arachne's Burrow", "Arachne's Sanctuary", "Burning Desert":
				return TARANTULA;
			case "Ruins", "Howling Cave", "Soul Cave", "Spirit Cave":
				return SVEN;
			case "Void Sepulture", "Zealot Bruiser Hideout":
				return VOID;
			case "Stronghold", "The Wasteland", "Smoldering Tomb":
				return INFERNO;
			case "Stillgore Château", "Stillgore Chateau", "Oubliette":
				return VAMPIRE;
			case "Dragon's Nest", "Void Slate", "The End":
				return isle.equalsIgnoreCase("The End") ? VOID : null;
			default:
				if (area.contains("Stillgore")) {
					return VAMPIRE;
				}
				if (isle.equalsIgnoreCase("Spider's Den") && !area.equals("Spider's Den Entrance")) {
					return TARANTULA;
				}
				return isle.equalsIgnoreCase("The End") && area.isEmpty() ? VOID : null;
		}
	}
}

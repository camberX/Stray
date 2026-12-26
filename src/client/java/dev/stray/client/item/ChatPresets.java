package dev.stray.client.item;

import java.util.List;

/**
 * Dungeon boss lines to pick as a trigger's chat message, by floor. The text is what the game
 * sends, letter for letter: a trigger only fires on the exact line. Where the boss says one of
 * several lines for the same moment, all of them are listed (see {@link ChatTrigger#matches}).
 */
public final class ChatPresets {
	/** {@code name} is the moment, {@code message} the line that announces it. */
	public record Preset(String name, String message) {
	}

	public record Group(String name, List<Preset> presets) {
	}

	/** The floor shown first. */
	public static final String FIRST = "F7";

	public static final List<Group> GROUPS = List.of(
		new Group("Blood", List.of(
			watcher("Watcher moves", "Let's see how you can handle this."),
			watcher("Blood done", "You have proven yourself. You may pass."))),
		new Group("F1", List.of(
			boss("Bonzo", "start", "Gratz for making it this far, but I'm basically unbeatable."),
			boss("Bonzo", "first kill", "Oh noes, you got me.. what ever will I do?!"),
			boss("Bonzo", "dead", "Alright, maybe I'm just weak after all.."))),
		new Group("F2", List.of(
			boss("Scarf", "start", "This is where the journey ends for you, Adventurers."),
			boss("Scarf", "undeads spawn", "ARISE, MY CREATIONS!"),
			boss("Scarf", "phase 2", "Those toys are not strong enough I see."),
			boss("Scarf", "dead", "Whatever..."))),
		new Group("F3", List.of(
			boss("The Professor", "start", "I was burdened with terrible news recently..."),
			boss("The Professor", "guardians down", "Oh? You found my Guardians' one weakness?"),
			boss("The Professor", "fights you", "This time I'll be your opponent!"),
			boss("The Professor", "final phase", "I see. You have forced me to use my ultimate technique."),
			boss("The Professor", "dead", "What?! My Guardian power is unbeatable!"))),
		new Group("F4", List.of(
			boss("Thorn", "start", "Welcome Adventurers! I am Thorn, the Spirit! And host of the Vegan Trials!"),
			boss("Thorn", "fight begins", "Dance! Dance with my Spirit animals! And may you perish in a delightful way!"),
			boss("Thorn", "dead", "This is it... where shall I go now?"))),
		new Group("F5", List.of(
			boss("Livid", "start", "Welcome, you've arrived right on time. I am Livid, the Master of Shadows."),
			boss("Livid", "fight begins", "I respect you for making it to here, but I'll be your undoing."))),
		new Group("F6", List.of(
			boss("Sadan", "start", "So you made it all the way here... Now you wish to defy me? Sadan?!"),
			boss("Sadan", "terracottas", "I am the bridge between this realm and the world below! You shall not pass!"),
			boss("Sadan", "terracottas done", "ENOUGH!"),
			boss("Sadan", "giants", "My giants! Unleashed!"),
			boss("Sadan", "giants done", "You did it. I understand now, you have earned my respect."),
			boss("Sadan", "final fight", "I'm sorry, but I need to concentrate. I wish it didn't have to come to this."),
			boss("Sadan", "dead", "NOOOOOOOOO!!! THIS IS IMPOSSIBLE!!"))),
		new Group("F7", List.of(
			boss("Maxor", "start", "WELL! WELL! WELL! LOOK WHO'S HERE!"),
			boss("Maxor", "stunned", "YOU TRICKED ME!", "THAT BEAM! IT HURTS! IT HURTS!!"),
			boss("Storm", "start", "Pathetic Maxor, just like expected."),
			boss("Storm", "lightning soon", "I'd be happy to show you what that's like!"),
			boss("Storm", "lightning", "ENERGY HEED MY CALL!", "THUNDER LET ME BE YOUR CATALYST!"),
			boss("Storm", "crushed", "Oof", "Ouch, that hurt!"),
			boss("Storm", "dead", "I should have known that I stood no chance."),
			boss("Goldor", "start", "Who dares trespass into my domain?"),
			new Preset("Core opening", "The Core entrance is opening!"),
			boss("Goldor", "in the core", "You have done it, you destroyed the factory..."),
			boss("Goldor", "fight begins", "YOU ARE FACE TO FACE WITH GOLDOR!"),
			boss("Necron", "start", "You went further than any human before, congratulations."),
			boss("Necron", "fight begins", "That's a very impressive trick. I guess I'll have to handle this myself."),
			boss("Necron", "nuke", "WITNESS MY RAW NUCLEAR POWER!",
				"Sometimes when you have a problem, you just need to destroy it all and start again."),
			boss("Necron", "nuke over", "ARGH!"),
			boss("Necron", "clears the platform", "Let's make some space!"))),
		new Group("M7", List.of(
			boss("Wither King", "start", "You... again?"),
			boss("Wither King", "fight begins", "We will decide it all, here, now."),
			boss("Wither King", "first dragons", "My enemies are now my strongest allies!"),
			boss("Wither King", "statue broken", "Oh, this one hurts!", "My soul is disposable.", "I have more of those."),
			boss("Wither King", "dead", "Incredible. You did what I couldn't do myself."))));

	private ChatPresets() {
	}

	private static Preset watcher(String name, String line) {
		return new Preset(name, "[BOSS] The Watcher: " + line);
	}

	private static Preset boss(String boss, String moment, String... lines) {
		StringBuilder message = new StringBuilder();
		for (String line : lines) {
			message.append(message.isEmpty() ? "" : ChatTrigger.OR).append("[BOSS] ").append(boss).append(": ").append(line);
		}
		return new Preset((boss.startsWith("The ") ? boss.substring(4) : boss) + " " + moment, message.toString());
	}

	/** True when {@code name} came from a preset, with or without a number after it. */
	public static boolean isPresetName(String name) {
		String plain = name.replaceFirst(" \\d+$", "");
		for (Group group : GROUPS) {
			for (Preset preset : group.presets()) {
				if (preset.name().equals(plain)) {
					return true;
				}
			}
		}
		return false;
	}
}

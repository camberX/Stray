package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.PartyFinderStats;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;

/** Party stats settings: where they show, which stats, and which pets always get listed. */
public final class PartyStatsScreen extends SubScreen {
	private final StrayConfig config = StrayConfig.get();
	// Kept, not made anew every frame: dragging goes on with the same setter.
	private final DoubleConsumer seconds = t -> config.partyStatsSeconds = 3 + (int) Math.round(t * 27);

	public PartyStatsScreen(Screen parent) {
		super("Party stats", parent, 420);
		if (config.partyStatsHidden == null) {
			config.partyStatsHidden = new ArrayList<>();
		}
		if (config.partyStatsPets == null) {
			config.partyStatsPets = new ArrayList<>();
		}
	}

	@Override
	protected void save() {
		config.save();
	}

	@Override
	protected float body(float x, float y, float w) {
		y = toggleRow("Show stats when someone joins", config.partyFinderStats, x, y, w, on -> config.partyFinderStats = on);
		y = divider(x, y, w);
		float h = Math.max(100f, Math.min(290f, room(y, GAP + BUTTON + 18f)));
		y = scrollArea("party-stats", x, y, w, h, this::settings) + GAP;
		y = buttons(x, y, w, List.of(), secondary("Preview", () -> {
			onClose();
			minecraft.gui.setScreen(null);
			PartyFinderStats.present(PartyFinderStats.sample());
		}), primary("Done", this::onClose));
		return hint("Look anyone up with /stray pf <name>. Move the card in the HUD editor.", x, y + 6f, w, false);
	}

	private float settings(float x, float y, float w) {
		y = section("Show as", x, y);
		startChips(x, y, w);
		for (int i = 0; i < PartyFinderStats.MODES.length; i++) {
			int mode = i;
			flowChip(PartyFinderStats.MODES[i], config.partyStatsMode == i, () -> config.partyStatsMode = mode);
		}
		y = chipY + CHIP + GAP;
		if (config.partyStatsMode != 1) {
			y = slider("Card stays", config.partyStatsSeconds + " s", (config.partyStatsSeconds - 3) / 27f, x, y, w, seconds) + GAP;
		}

		y = section("Stats", x, y + 2f);
		startChips(x, y, w);
		for (PartyFinderStats.Stat stat : PartyFinderStats.Stat.values()) {
			flowChip(stat.label, stat.on(), () -> flip(config.partyStatsHidden, stat.name()));
		}
		y = chipY + CHIP + GAP;

		if (PartyFinderStats.Stat.PETS.on()) {
			y = section("Important pets", x, y + 2f);
			y = hint("Always listed, in red when they don't have it.", x, y - 2f, w, false) + 3f;
			startChips(x, y, w);
			for (String type : PartyFinderStats.DUNGEON_PETS) {
				flowChip(PartyFinderStats.shortPet(type), config.partyStatsPets.contains(type), () -> flip(config.partyStatsPets, type));
			}
			y = chipY + CHIP + GAP;
			y = toggleRow("Also list their other dungeon pets", config.partyStatsOtherPets, x, y, w, on -> config.partyStatsOtherPets = on);
		}
		return y;
	}

	private static void flip(List<String> list, String value) {
		if (!list.remove(value)) {
			list.add(value);
		}
	}
}

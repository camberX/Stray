package dev.stray.client.ui;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.DungeonParty;
import dev.stray.client.dungeon.LeapMenu;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

/** The leap menu's Custom order: four names, laid out like the menu's four panels. */
public class LeapOrderScreen extends SubScreen {
	private static final String[] CORNERS = {"Top left", "Top right", "Bottom left", "Bottom right"};
	private final Input[] names = new Input[CORNERS.length];

	public LeapOrderScreen(Screen parent) {
		super("Leap order", parent, 420);
		for (int i = 0; i < names.length; i++) {
			names[i] = input("leap-order-" + i, 16, "Name");
		}
		fill(LeapMenu.customOrder());
	}

	private void fill(List<String> order) {
		for (int i = 0; i < names.length; i++) {
			names[i].set(i < order.size() ? order.get(i) : "");
		}
	}

	@Override
	protected void save() {
		List<String> order = new ArrayList<>();
		for (Input name : names) {
			order.add(name.get());
		}
		LeapMenu.setCustomOrder(order);
		StrayConfig.get().save();
	}

	@Override
	protected void submit() {
		onClose();
	}

	@Override
	protected float body(float x, float y, float w) {
		y = section("Order", x, y);
		float half = (w - GAP) * 0.5f;
		float labelW = labelColumn(CORNERS);
		for (int i = 0; i < names.length; i += 2) {
			field(names[i], CORNERS[i], labelW, x, y, half);
			y = field(names[i + 1], CORNERS[i + 1], labelW, x + half + GAP, y, half) + GAP;
		}
		y = hint("Someone not in the run is skipped and the next name moves up. Others come last.", x, y + 2f, w, false);
		List<DungeonParty.Member> team = DungeonParty.others();
		if (!team.isEmpty()) {
			y = section("Your team: click to put in the selected box", x, y + 6f);
			float cx = x;
			for (DungeonParty.Member member : team) {
				if (cx > x && cx + chipWidth(member.name) > x + w) {
					cx = x;
					y += 18f + 4f;
				}
				cx += chip(member.name, cx, y, isListed(member.name), () -> put(member.name)) + 4f;
			}
			y += 18f;
		}
		return buttons(x, y + 10f, w,
			new Object[][] {{"Clear", Style.SECONDARY, (Runnable) () -> fill(List.of())}},
			new Object[][] {{"Done", Style.PRIMARY, (Runnable) this::onClose}});
	}

	private boolean isListed(String player) {
		for (Input name : names) {
			if (name.get().trim().equalsIgnoreCase(player)) {
				return true;
			}
		}
		return false;
	}

	/** Puts a teammate in the selected box (out of any other) and selects the next one. */
	private void put(String player) {
		for (int i = 0; i < names.length; i++) {
			if (!names[i].focused()) {
				continue;
			}
			for (Input name : names) {
				if (name.get().trim().equalsIgnoreCase(player)) {
					name.set("");
				}
			}
			names[i].set(player);
			names[(i + 1) % names.length].focus();
			return;
		}
	}
}

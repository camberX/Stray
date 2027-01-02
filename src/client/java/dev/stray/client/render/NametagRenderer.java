package dev.stray.client.render;

import dev.stray.client.config.EntityKind;
import dev.stray.client.config.EntityVisuals;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.dungeon.TerminalHighlight;
import dev.stray.client.ui.Anim;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.Sight;
import dev.stray.client.visual.DevTag;
import dev.stray.client.visual.NickHider;
import dev.stray.client.visual.ShopCape;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Stray-styled player nametags that keep drawing past vanilla's 64-block cutoff.
 * Tags scale with camera distance, then by the Size slider. Style picks Stray
 * plates or vanilla chrome; both use the same range, opacity, through-walls, and
 * scaling. UUID v2 entities are treated as NPCs and skipped; only v4 (and the
 * local player) get a plate.
 */
public final class NametagRenderer {
	private static final float TAG_H = 14f;
	private static final float BADGE_H = 13f;
	private static final float PAD_X = 8f;
	private static final String BADGE_BRAND = "STRAY";
	private static final String BADGE_ROLE = "Dev";
	private static final UUID DEV_UUID = UUID.fromString("f1b21931-667f-4be2-91bb-a06074978e0e");
	private static final int NPC_UUID_VERSION = 2;
	private static final int PLAYER_UUID_VERSION = 4;

	private NametagRenderer() {
	}

	public static boolean hidingVanilla(Entity entity) {
		StrayConfig config = StrayConfig.get();
		if (entity instanceof Avatar) {
			// Your own vanilla name stays hidden; Stray draws it with the head tag when that's on.
			return entity == Minecraft.getInstance().player && !config.nametagSelf
				|| config.playerVisuals.nametagsEnabled || hasBadge(entity.getUUID());
		}
		if (entity instanceof ArmorStand) {
			return TerminalHighlight.hidesStand(entity);
		}
		return entity instanceof LivingEntity && config.visuals(EntityKind.of(entity)).nametagsEnabled && EntityKind.overlay(entity);
	}

	/** Own nametag: your own vanilla name above your head, only while the camera is in third person. */
	public static boolean showOwnVanilla(Entity entity) {
		Minecraft client = Minecraft.getInstance();
		return StrayConfig.get().nametagSelf
			&& client.player != null
			&& entity == client.player
			&& !client.options.getCameraType().isFirstPerson()
			&& !client.gui.hud.isHidden()
			&& !entity.isInvisibleTo(client.player);
	}

	public static boolean hidingVanillaState(EntityRenderState state) {
		return (state.entityType == EntityTypes.PLAYER || state.entityType == EntityTypes.MANNEQUIN)
			&& StrayConfig.get().playerVisuals.nametagsEnabled;
	}

	static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft client = Minecraft.getInstance();
		if (HudLayout.hudOff() || client.level == null) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		EntityVisuals players = config.playerVisuals;
		boolean enabled = players.nametagsEnabled;
		boolean plates = enabled && players.nametagCustom();
		float partial = deltaTracker.getGameTimeDeltaPartialTick(true);
		Camera camera = client.gameRenderer.mainCamera();
		if (!camera.isInitialized()) {
			return;
		}
		double maxRange = enabled ? StrayConfig.clamp(players.nametagRange, 64, 256) : 64;
		double maxSq = maxRange * maxRange;
		Vec3 camPos = camera.position();
		Vector3fc forward = camera.forwardVector();
		boolean through = enabled && players.nametagThroughWalls;
		List<Tag> tags = new ArrayList<>();
		for (AbstractClientPlayer player : client.level.players()) {
			boolean self = player == client.player;
			Component title = titleFor(player.getUUID());
			boolean titled = !title.getString().isBlank();
			boolean branded = isDev(player.getUUID()) && !titled;
			boolean ownTag = self && config.ownHeadTag && (titled || branded);
			if (self && (!config.nametagSelf && !ownTag || client.options.getCameraType().isFirstPerson())) {
				continue;
			}
			if ((enabled || branded || titled) && includePlayer(client, player, through, maxSq, camPos)) {
				collect(tags, client, player, camPos, forward, through, partial, graphics, label(player), self, branded, title, plates);
			}
		}
		collectLiving(tags, client, config, camPos, forward, partial, graphics);
		tags.sort(Comparator.comparingDouble((Tag tag) -> tag.dist).reversed());
		for (Tag tag : tags) {
			drawStack(graphics, client.font, tag);
		}
	}

	private static void collectLiving(List<Tag> tags, Minecraft client, StrayConfig config, Vec3 camPos, Vector3fc forward, float partial, GuiGraphicsExtractor graphics) {
		for (Entity entity : client.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living) || living instanceof ArmorStand) {
				continue;
			}
			EntityKind kind = EntityKind.of(living);
			if (kind == EntityKind.PLAYER) {
				continue;
			}
			EntityVisuals visuals = config.visuals(kind);
			if (visuals.nametagsEnabled && EntityKind.overlay(living)
				&& !living.isInvisibleTo(client.player) && !living.isRemoved() && !living.isDeadOrDying()
				&& living.distanceToSqr(camPos) <= visuals.nametagRange * (double) visuals.nametagRange) {
				collect(tags, client, living, camPos, forward, visuals.nametagThroughWalls, partial, graphics, livingName(living),
					false, false, Component.empty(), visuals.nametagCustom());
			}
		}
	}

	private static void collect(List<Tag> tags, Minecraft client, LivingEntity living, Vec3 camPos, Vector3fc forward, boolean through, float partial,
		GuiGraphicsExtractor graphics, Component name, boolean self, boolean branded, Component title, boolean plates) {
		Vec3 head = living.getPosition(partial).add(0.0, living.getBbHeight() + 0.28, 0.0);
		Vec3 rel = head.subtract(camPos);
		double facing = rel.x * forward.x() + rel.y * forward.y() + rel.z * forward.z();
		if (facing <= 0.12 || !through && occludedThisTick(client, living, camPos, head)) {
			return;
		}
		Vec3 ndc = client.gameRenderer.projectPointToScreen(head);
		if (ndc.x < -1.2 || ndc.x > 1.2 || ndc.y < -1.2 || ndc.y > 1.2) {
			return;
		}
		float x = (float) ((ndc.x * 0.5 + 0.5) * graphics.guiWidth());
		float y = (float) ((-ndc.y * 0.5 + 0.5) * graphics.guiHeight());
		EntityVisuals visuals = StrayConfig.get().visuals(EntityKind.of(living));
		boolean styled = visuals.nametagsEnabled;
		tags.add(new Tag(name, Math.sqrt(living.distanceToSqr(camPos)), x, y, branded, title, plates,
			styled ? StrayConfig.clampHudScale(visuals.nametagScale) : 1f,
			styled ? StrayConfig.clamp(visuals.nametagOpacity, 0.15f, 1f) : 1f,
			styled && visuals.nametagDistance && !self));
	}

	private static Component livingName(LivingEntity living) {
		Component custom = living.getCustomName();
		if (custom != null && !custom.getString().isBlank()) {
			return custom;
		}
		Component display = living.getDisplayName();
		return display == null ? Component.literal(living.getName().getString()) : display;
	}

	private static boolean includePlayer(Minecraft client, AbstractClientPlayer player, boolean throughWalls, double maxSq, Vec3 camPos) {
		if (player.isInvisibleTo(client.player) || !realAccount(player)) {
			return false;
		}
		double distSq = player.distanceToSqr(camPos);
		return distSq <= maxSq && (!player.isDiscrete() || throughWalls || distSq <= 32.0 * 32.0);
	}

	/** Hypixel NPCs use UUID version 2. Real accounts use version 4. */
	public static boolean realAccount(Entity entity) {
		if (entity == null) {
			return false;
		}
		int version = entity.getUUID().version();
		if (version == NPC_UUID_VERSION) {
			return false;
		}
		Minecraft client = Minecraft.getInstance();
		return entity == client.player || version == PLAYER_UUID_VERSION;
	}

	/**
	 * One block raycast per player per tick instead of per frame. Lobbies hold
	 * dozens of players, and a 50 ms occlusion refresh is not visible.
	 */
	private static boolean occludedThisTick(Minecraft client, LivingEntity player, Vec3 from, Vec3 to) {
		int tick = client.player == null ? 0 : client.player.tickCount;
		if (tick != occlusionTick) {
			occlusionTick = tick;
			OCCLUSION.clear();
		}
		UUID id = player.getUUID();
		Boolean cached = OCCLUSION.get(id);
		if (cached != null) {
			return cached;
		}
		boolean value = Sight.occluded(client, from, to);
		OCCLUSION.put(id, value);
		return value;
	}

	private static int occlusionTick = Integer.MIN_VALUE;
	private static final Map<UUID, Boolean> OCCLUSION = new HashMap<>();

	/** A player's name as the game had it, and as it was once other mods were done with it. */
	private record Finished(String plain, Component name) {
	}

	private static final Map<UUID, Finished> FINISHED = new HashMap<>();

	/** Remembers the finished vanilla nametag of a player whose name Stray draws. */
	public static void takeName(Entity entity, Component name) {
		if (FINISHED.size() > 512) {
			FINISHED.clear();
		}
		Component plain = entity.getDisplayName();
		if (name == null || plain == null) {
			FINISHED.remove(entity.getUUID());
		} else {
			FINISHED.put(entity.getUUID(), new Finished(plain.getString(), name));
		}
	}

	/** The player's name with what other mods add to it (badges); a changed name waits for the next one taken. */
	private static Component finishedName(AbstractClientPlayer player) {
		Component name = player.getDisplayName();
		Finished finished = FINISHED.get(player.getUUID());
		return finished != null && name != null && finished.plain().equals(name.getString()) ? finished.name() : name;
	}

	private static Component label(AbstractClientPlayer player) {
		Component name = finishedName(player);
		if (player == Minecraft.getInstance().player) {
			// Only the name is swapped, so Hypixel's level, rank and emblem around it stay.
			Component rewritten = NickHider.rewrite(name);
			if (rewritten == name && StrayConfig.get().nickEnabled && name != null
				&& !name.getString().contains(NickHider.realName())) {
				Component nick = NickHider.formattedNick();
				if (nick != null && !nick.getString().isBlank()) {
					rewritten = nick;
				}
			}
			name = rewritten;
		}
		return name == null ? Component.literal(player.getScoreboardName()) : name;
	}

	private static void drawStack(GuiGraphicsExtractor graphics, Font font, Tag tag) {
		float alpha = tag.opacity;
		float scale = distanceScale(tag.dist) * tag.scale;
		graphics.pose().pushMatrix();
		graphics.pose().translate(tag.x, tag.y);
		if (scale != 1.0f) {
			graphics.pose().scale(scale, scale);
		}
		if (tag.plates) {
			boolean titled = tag.titled();
			boolean badge = titled || tag.branded;
			Component name = MenuFont.vanillaName(tag.name);
			float nameW = PAD_X * 2f + nameWidth(font, name, tag);
			float w = badge ? Math.max(nameW, badgeWidth(font, tag)) : nameW;
			float badgeH = badge ? BADGE_H : 0f;
			float h = TAG_H + badgeH;
			float x = -w * 0.5f;
			float y = -2f - h;
			GuiDraw.roundedFine(graphics, x, y, w, h, 5, Anim.fade(Theme.WINDOW, alpha));
			if (titled) {
				drawTitleText(graphics, font, tag.title, x, y, w, alpha);
			} else if (badge) {
				drawBadgeText(graphics, font, x, y, w, alpha);
			}
			drawNameText(graphics, font, name, tag, x, y + badgeH, w, badge);
		} else {
			drawVanillaStack(graphics, font, tag);
		}
		graphics.pose().popMatrix();
	}

	private static void drawNameText(GuiGraphicsExtractor graphics, Font font, Component name, Tag tag, float x, float y, float w, boolean center) {
		float tx = center ? x + (w - nameWidth(font, name, tag)) * 0.5f : x + PAD_X;
		float textY = GuiDraw.middle(y, TAG_H);
		GuiDraw.text(graphics, font, name, tx, textY, Anim.fade(0xFFFFFFFF, tag.opacity), false);
		if (tag.showDistance) {
			GuiDraw.text(graphics, font, distance(tag), tx + font.width(name) + 5f, textY, Anim.fade(Theme.MUTED, tag.opacity), false);
		}
	}

	/** The name's width with the distance after it. */
	private static int nameWidth(Font font, Component name, Tag tag) {
		int distW = tag.showDistance ? font.width(distance(tag)) : 0;
		return font.width(name) + (distW > 0 ? 5 + distW : 0);
	}

	private static Component distance(Tag tag) {
		return MenuFont.vanilla(GuiDraw.meters(tag.dist));
	}

	private static void drawBadgeText(GuiGraphicsExtractor graphics, Font font, float x, float y, float w, float alpha) {
		float brandW = GuiDraw.brandWidth(font, BADGE_BRAND);
		float roleW = GuiDraw.brandWidth(font, BADGE_ROLE);
		float inner = brandW + 3f + roleW;
		float cx = x + (w - inner) * 0.5f;
		float textY = GuiDraw.middle(y, BADGE_H);
		GuiDraw.brand(graphics, font, BADGE_BRAND, cx, textY, Anim.fade(Theme.ACCENT, alpha));
		GuiDraw.brand(graphics, font, BADGE_ROLE, cx + brandW + 3f, textY, Anim.fade(Theme.WARN, alpha));
	}

	private static void drawTitleText(GuiGraphicsExtractor graphics, Font font, Component title, float x, float y, float w, float alpha) {
		if (DevTag.is(title)) {
			DevTag.draw(graphics, font, DevTag.saved(), x + (w - titleWidth(font, title)) * 0.5f, y + BADGE_H * 0.5f, alpha);
			return;
		}
		Component styled = MenuFont.vanilla(title);
		GuiDraw.text(graphics, font, styled, x + (w - font.width(styled)) * 0.5f, GuiDraw.middle(y, BADGE_H), Anim.fade(0xFFFFFFFF, alpha), false);
	}

	private static float badgeWidth(Font font, Tag tag) {
		if (tag.titled()) {
			return PAD_X + titleWidth(font, tag.title) + PAD_X;
		}
		return PAD_X + GuiDraw.brandWidth(font, BADGE_BRAND) + 3f + GuiDraw.brandWidth(font, BADGE_ROLE) + PAD_X;
	}

	/**
	 * Vanilla nametag chrome for the name (and optional distance), with the Dev
	 * or shop title stacked above on a 1px gap so it never sits on the name.
	 */
	private static void drawVanillaStack(GuiGraphicsExtractor graphics, Font font, Tag tag) {
		float alpha = tag.opacity;
		int bg = Anim.fade(Minecraft.getInstance().options.getBackgroundColor(0.25f), alpha);
		int white = Anim.fade(0xFFFFFFFF, alpha);
		Component name = MenuFont.vanillaName(tag.name);
		int inner = nameWidth(font, name, tag);
		int nx = Math.round(-inner * 0.5f);
		int nameTop = tag.badge() ? -22 : -11;
		graphics.fill(nx - 1, nameTop - 1, nx + inner + 1, nameTop + 9, bg);
		GuiDraw.text(graphics, font, name, nx, nameTop, white, false);
		if (tag.showDistance) {
			GuiDraw.text(graphics, font, distance(tag), nx + font.width(name) + 5, nameTop, Anim.fade(0xFFAAAAAA, alpha), false);
		}
		if (!tag.badge()) {
			return;
		}
		int badgeTop = nameTop - 11;
		if (DevTag.is(tag.title)) {
			int titleW = Math.round(titleWidth(font, tag.title));
			int bx = Math.round(-titleW * 0.5f);
			// A darker box than vanilla's, so the light colours stay readable against the sky.
			graphics.fill(bx - 3, badgeTop - 2, bx + titleW + 3, badgeTop + 9, Anim.fade(0xA0101014, alpha));
			DevTag.draw(graphics, font, DevTag.saved(), bx, badgeTop + 3.5f, alpha);
			return;
		}
		if (tag.titled()) {
			Component title = MenuFont.vanilla(tag.title);
			int titleW = font.width(title);
			int bx = Math.round(-titleW * 0.5f);
			graphics.fill(bx - 1, badgeTop - 1, bx + titleW + 1, badgeTop + 9, bg);
			GuiDraw.text(graphics, font, title, bx, badgeTop, white, false);
			return;
		}
		float brandW = GuiDraw.brandWidth(font, BADGE_BRAND);
		float gap = 4f;
		int badgeW = Math.max(1, Math.round(brandW + gap + GuiDraw.brandWidth(font, BADGE_ROLE)));
		int bx = Math.round(-badgeW * 0.5f);
		graphics.fill(bx - 1, badgeTop - 1, bx + badgeW + 1, badgeTop + 9, bg);
		GuiDraw.text(graphics, font, MenuFont.brand(BADGE_BRAND), bx, badgeTop, Anim.fade(Theme.ACCENT, alpha), false);
		GuiDraw.text(graphics, font, MenuFont.brand(BADGE_ROLE), bx + brandW + gap, badgeTop, Anim.fade(Theme.WARN, alpha), false);
	}

	/** Vanilla nametag: default font, option background, white text, centered. */
	public static void drawVanilla(GuiGraphicsExtractor graphics, Font font, float cx, float y, Component name) {
		if (name == null || name.getString().isBlank()) {
			return;
		}
		Component styled = MenuFont.vanilla(name);
		int w = font.width(styled);
		int x = Math.round(cx - w * 0.5f);
		int top = Math.round(y);
		int bg = Minecraft.getInstance().options.getBackgroundColor(0.25f);
		graphics.fill(x - 1, top - 1, x + w + 1, top + 9, bg);
		graphics.text(font, styled, x, top, 0xFFFFFFFF, false);
	}

	public static boolean isDev(UUID uuid) {
		return DEV_UUID.equals(uuid);
	}

	public static boolean hasBadge(UUID uuid) {
		return isDev(uuid) || DevTag.OWNER.equals(uuid) || ShopCape.hasTag(uuid);
	}

	/** The head tag line above a player's name, empty for none. */
	public static Component titleFor(UUID uuid) {
		if (DevTag.OWNER.equals(uuid)) {
			// Asks stray.gay for the saved title when it hasn't yet.
			ShopCape.tag(uuid);
			return DevTag.title();
		}
		String raw = ShopCape.tag(uuid);
		return raw == null || raw.isBlank() ? Component.empty() : NickHider.parseLegacy(raw);
	}

	private static float titleWidth(Font font, Component title) {
		return DevTag.is(title) ? DevTag.width(font, DevTag.saved()) : font.width(MenuFont.vanilla(title));
	}

	/** Larger up close, smaller far away. Anchored so ~12m reads as 1.0 before the Size slider. */
	public static float distanceScale(double dist) {
		return Mth.clamp(24f / (12f + (float) dist), 0.52f, 1.35f);
	}

	private record Tag(Component name, double dist, float x, float y, boolean branded, Component title, boolean plates,
		float scale, float opacity, boolean showDistance) {
		boolean titled() {
			return !title.getString().isBlank();
		}

		boolean badge() {
			return branded || titled();
		}
	}
}

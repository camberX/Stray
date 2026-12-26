package dev.stray.client.render;

import dev.stray.client.config.EntityKind;
import dev.stray.client.config.EntityVisuals;
import dev.stray.client.config.StrayConfig;
import dev.stray.client.ui.Anim;
import dev.stray.client.ui.MenuFont;
import dev.stray.client.ui.Theme;
import dev.stray.client.util.Sight;
import dev.stray.client.visual.NickHider;
import dev.stray.client.visual.ShopCape;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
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
	/** tolecat: gets a "Stray - Dev" title of their own, between two symbols, with a shine passing over it. */
	private static final UUID TOLECAT_UUID = UUID.fromString("dcaa8cce-51f1-4bda-a20e-3da8211c74ca");
	/** Lilac to violet, spread over the whole line. */
	private static final int DEV_FROM = 0xE6D4FF;
	private static final int DEV_TO = 0x9466FF;
	/** The cat's own colour, a warm orange against the violet. */
	private static final int DEV_CAT = 0xFFA24D;
	/** A stray cat in front of the title, a code sign behind it. */
	private static final String DEV_ICON_LEFT = MenuFont.CAT;
	private static final String DEV_ICON_RIGHT = "\uE86F";
	private static final float DEV_ICON = 10f;
	private static final float DEV_ICON_GAP = 3f;
	/** Stray's bold smooth font; its glyphs are smaller than the pixel font's, so it is drawn larger. */
	private static final int DEV_FONT = 16;
	private static final float DEV_SCALE = 1.4f;
	private static final int NPC_UUID_VERSION = 2;
	private static final int PLAYER_UUID_VERSION = 4;

	private NametagRenderer() {
	}

	public static void init() {
	}

	public static boolean hidingVanilla(Entity entity) {
		StrayConfig config = StrayConfig.get();
		Minecraft client = Minecraft.getInstance();
		if (entity instanceof Avatar) {
			boolean self = client.player != null && entity == client.player;
			if (self && !config.nametagSelf) {
				// Your own vanilla name stays hidden; Stray draws it with the head tag when that's on.
				return true;
			}
			if (config.playerVisuals.nametagsEnabled) {
				return true;
			}
			return hasBadge(entity.getUUID()) && (!self || config.nametagSelf);
		}
		if (entity instanceof ArmorStand && dev.stray.client.dungeon.TerminalHighlight.hidesStand(entity)) {
			return true;
		}
		if (!(entity instanceof LivingEntity) || entity instanceof ArmorStand) {
			return false;
		}
		EntityKind kind = EntityKind.of(entity);
		EntityVisuals visuals = config.visuals(kind);
		return visuals.nametagsEnabled && EntityKind.overlay(entity);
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
		if (state.entityType == null) {
			return false;
		}
		if (state.entityType != EntityTypes.PLAYER && state.entityType != EntityTypes.MANNEQUIN) {
			return false;
		}
		return StrayConfig.get().playerVisuals.nametagsEnabled;
	}

	static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.level == null || client.gui.hud.isHidden()) {
			return;
		}
		StrayConfig config = StrayConfig.get();
		EntityVisuals players = config.playerVisuals;
		boolean enabled = players.nametagsEnabled;
		boolean plates = players.nametagsEnabled && players.nametagCustom();
		boolean own = config.nametagSelf;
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
			if (self && (!own && !ownTag || client.options.getCameraType().isFirstPerson())) {
				continue;
			}
			if (!enabled && !branded && !titled) {
				continue;
			}
			if (!includePlayer(client, player, through, maxSq, camPos)) {
				continue;
			}
			collect(tags, client, player, camPos, forward, through, partial, graphics, label(player), self, branded, title, plates);
		}
		collectLiving(tags, client, config, camPos, forward, partial, graphics);
		tags.sort(Comparator.comparingDouble((Tag tag) -> tag.dist).reversed());
		Font font = client.font;
		for (Tag tag : tags) {
			drawStack(graphics, font, tag, tag.showDistance, tag.scale, tag.opacity);
		}
	}

	private static void collectLiving(
		List<Tag> tags,
		Minecraft client,
		StrayConfig config,
		Vec3 camPos,
		Vector3fc forward,
		float partial,
		GuiGraphicsExtractor graphics
	) {
		for (Entity entity : client.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living) || living instanceof ArmorStand) {
				continue;
			}
			EntityKind kind = EntityKind.of(living);
			if (kind == EntityKind.PLAYER) {
				continue;
			}
			EntityVisuals visuals = config.visuals(kind);
			if (!visuals.nametagsEnabled || !EntityKind.overlay(living)) {
				continue;
			}
			if (living.isInvisibleTo(client.player) || living.isRemoved() || living.isDeadOrDying()) {
				continue;
			}
			double maxSq = visuals.nametagRange * (double) visuals.nametagRange;
			if (living.distanceToSqr(camPos) > maxSq) {
				continue;
			}
			collect(
				tags,
				client,
				living,
				camPos,
				forward,
				visuals.nametagThroughWalls,
				partial,
				graphics,
				livingName(living),
				false,
				false,
				Component.empty(),
				visuals.nametagCustom()
			);
		}
	}

	private static void collect(
		List<Tag> tags,
		Minecraft client,
		LivingEntity living,
		Vec3 camPos,
		Vector3fc forward,
		boolean through,
		float partial,
		GuiGraphicsExtractor graphics,
		Component name,
		boolean self,
		boolean branded,
		Component title,
		boolean plates
	) {
		Vec3 head = living.getPosition(partial).add(0.0, living.getBbHeight() + 0.28, 0.0);
		Vec3 rel = head.subtract(camPos);
		double facing = rel.x * forward.x() + rel.y * forward.y() + rel.z * forward.z();
		if (facing <= 0.12) {
			return;
		}
		if (!through && occludedThisTick(client, living, camPos, head)) {
			return;
		}
		Vec3 ndc = client.gameRenderer.projectPointToScreen(head);
		if (ndc.x < -1.2 || ndc.x > 1.2 || ndc.y < -1.2 || ndc.y > 1.2) {
			return;
		}
		float x = (float) ((ndc.x * 0.5 + 0.5) * graphics.guiWidth());
		float y = (float) ((-ndc.y * 0.5 + 0.5) * graphics.guiHeight());
		double dist = Math.sqrt(living.distanceToSqr(camPos));
		StrayConfig config = StrayConfig.get();
		EntityVisuals visuals = config.visuals(EntityKind.of(living));
		tags.add(new Tag(
			name,
			dist,
			x,
			y,
			self,
			branded,
			title,
			plates,
			visuals.nametagsEnabled ? StrayConfig.clampHudScale(visuals.nametagScale) : 1f,
			visuals.nametagsEnabled ? StrayConfig.clamp(visuals.nametagOpacity, 0.15f, 1f) : 1f,
			visuals.nametagsEnabled && visuals.nametagDistance
		));
	}

	private static Component livingName(LivingEntity living) {
		Component custom = living.getCustomName();
		if (custom != null && !custom.getString().isBlank()) {
			return custom;
		}
		Component display = living.getDisplayName();
		return display == null ? Component.literal(living.getName().getString()) : display;
	}

	private static boolean includePlayer(
		Minecraft client,
		AbstractClientPlayer player,
		boolean throughWalls,
		double maxSq,
		Vec3 camPos
	) {
		LocalPlayer self = client.player;
		if (player.isInvisibleTo(self)) {
			return false;
		}
		if (!realPlayer(player, self)) {
			return false;
		}
		if (player == self && client.options.getCameraType().isFirstPerson()) {
			return false;
		}
		double distSq = player.distanceToSqr(camPos);
		if (distSq > maxSq) {
			return false;
		}
		return !(player.isDiscrete() && !throughWalls && distSq > 32.0 * 32.0);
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

	private static boolean realPlayer(AbstractClientPlayer player, LocalPlayer self) {
		return realAccount(player);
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

	private static Component label(AbstractClientPlayer player) {
		Component name = player.getDisplayName();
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

	private static void drawStack(GuiGraphicsExtractor graphics, Font font, Tag tag, boolean showDistance, float userScale, float alpha) {
		if (alpha < 0.02f) {
			return;
		}
		float scale = distanceScale(tag.dist) * userScale;
		graphics.pose().pushMatrix();
		graphics.pose().translate(tag.x, tag.y);
		if (scale != 1.0f) {
			graphics.pose().scale(scale, scale);
		}
		int pane = Anim.fade(Theme.WINDOW, alpha);
		int line = Anim.fade(Theme.LINE, alpha);
		if (tag.plates) {
			boolean showDist = showDistance && !tag.self;
			boolean badge = tag.badge();
			Component name = MenuFont.vanilla(tag.name);
			float nameW = pillWidth(font.width(name), showDist ? distWidth(font, tag.dist) : 0f);
			float badgeW = badge ? badgeWidth(font, tag) : 0f;
			float w = Math.max(nameW, badgeW);
			float h = TAG_H + (badge ? BADGE_H : 0f);
			float x = -w * 0.5f;
			float y = -2f - h;
			GuiDraw.panel(graphics, x, y, w, h, 5, pane, line);
			if (tag.titled()) {
				drawTitleText(graphics, font, tag.title, x, y, w, alpha);
				drawNameText(graphics, font, name, tag, x, y + BADGE_H, w, showDist, true, alpha);
			} else if (tag.branded) {
				drawBadgeText(graphics, font, x, y, w, alpha);
				drawNameText(graphics, font, name, tag, x, y + BADGE_H, w, showDist, true, alpha);
			} else {
				drawNameText(graphics, font, name, tag, x, y, w, showDist, false, alpha);
			}
		} else {
			drawVanillaStack(graphics, font, tag, showDistance, alpha);
		}
		graphics.pose().popMatrix();
	}

	private static void drawNameText(
		GuiGraphicsExtractor graphics,
		Font font,
		Component name,
		Tag tag,
		float x,
		float y,
		float w,
		boolean showDist,
		boolean center,
		float alpha
	) {
		float nameW = font.width(name);
		float distW = showDist ? distWidth(font, tag.dist) : 0f;
		float inner = nameW + (distW > 0f ? 5f + distW : 0f);
		float tx = center ? x + (w - inner) * 0.5f : x + PAD_X;
		GuiDraw.text(graphics, font, name, tx, GuiDraw.middle(y, TAG_H), Anim.fade(0xFFFFFFFF, alpha), false);
		if (showDist) {
			GuiDraw.text(
				graphics,
				font,
				MenuFont.vanilla(GuiDraw.meters(tag.dist)),
				tx + nameW + 5f,
				GuiDraw.middle(y, TAG_H),
				Anim.fade(Theme.MUTED, alpha),
				false
			);
		}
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
		if (ownFont(title)) {
			drawOwnFont(graphics, font, title, x + (w - titleWidth(font, title)) * 0.5f, y + BADGE_H * 0.5f, alpha);
			return;
		}
		Component styled = MenuFont.vanilla(title);
		float titleW = font.width(styled);
		float tx = x + (w - titleW) * 0.5f;
		GuiDraw.text(graphics, font, styled, tx, GuiDraw.middle(y, BADGE_H), Anim.fade(0xFFFFFFFF, alpha), false);
	}

	private static float pillWidth(float nameW, float distW) {
		return PAD_X + nameW + (distW > 0f ? 5f + distW : 0f) + PAD_X;
	}

	private static float distWidth(Font font, double dist) {
		return font.width(MenuFont.vanilla(GuiDraw.meters(dist)));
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
	private static void drawVanillaStack(GuiGraphicsExtractor graphics, Font font, Tag tag, boolean showDistance, float alpha) {
		int bg = Anim.fade(Minecraft.getInstance().options.getBackgroundColor(0.25f), alpha);
		int white = Anim.fade(0xFFFFFFFF, alpha);
		int muted = Anim.fade(0xFFAAAAAA, alpha);
		int accent = Anim.fade(Theme.ACCENT, alpha);
		int warn = Anim.fade(Theme.WARN, alpha);
		boolean showDist = showDistance && !tag.self;
		int nameW = font.width(MenuFont.vanilla(tag.name));
		int distW = showDist ? Math.round(distWidth(font, tag.dist)) : 0;
		int inner = nameW + (distW > 0 ? 5 + distW : 0);
		int nx = Math.round(-inner * 0.5f);
		int nameTop = tag.badge() ? -22 : -11;
		graphics.fill(nx - 1, nameTop - 1, nx + inner + 1, nameTop + 9, bg);
		GuiDraw.text(graphics, font, MenuFont.vanilla(tag.name), nx, nameTop, white, false);
		if (showDist) {
			GuiDraw.text(graphics, font, MenuFont.vanilla(GuiDraw.meters(tag.dist)), nx + nameW + 5, nameTop, muted, false);
		}
		if (!tag.badge()) {
			return;
		}
		int badgeTop = nameTop - 11;
		if (tag.titled() && ownFont(tag.title)) {
			int titleW = Math.round(titleWidth(font, tag.title));
			int bx = Math.round(-titleW * 0.5f);
			// A darker box than vanilla's, so the light colours stay readable against the sky.
			graphics.fill(bx - 3, badgeTop - 2, bx + titleW + 3, badgeTop + 9, Anim.fade(0xA0101014, alpha));
			drawOwnFont(graphics, font, tag.title, bx, badgeTop + 3.5f, alpha);
			return;
		}
		if (tag.titled()) {
			int titleW = font.width(MenuFont.vanilla(tag.title));
			int bx = Math.round(-titleW * 0.5f);
			graphics.fill(bx - 1, badgeTop - 1, bx + titleW + 1, badgeTop + 9, bg);
			GuiDraw.text(graphics, font, MenuFont.vanilla(tag.title), bx, badgeTop, white, false);
			return;
		}
		float brandW = GuiDraw.brandWidth(font, BADGE_BRAND);
		float gap = 4f;
		int badgeW = Math.max(1, Math.round(brandW + gap + GuiDraw.brandWidth(font, BADGE_ROLE)));
		int bx = Math.round(-badgeW * 0.5f);
		graphics.fill(bx - 1, badgeTop - 1, bx + badgeW + 1, badgeTop + 9, bg);
		GuiDraw.text(graphics, font, MenuFont.brand(BADGE_BRAND), bx, badgeTop, accent, false);
		GuiDraw.text(graphics, font, MenuFont.brand(BADGE_ROLE), bx + brandW + gap, badgeTop, warn, false);
	}

	/** Vanilla nametag: default font, option background, white text, centered. */
	public static void drawVanilla(GuiGraphicsExtractor graphics, Font font, float cx, float y, Component name) {
		if (name == null || name.getString().isBlank()) {
			return;
		}
		int w = font.width(MenuFont.vanilla(name));
		int x = Math.round(cx - w * 0.5f);
		int top = Math.round(y);
		int bg = Minecraft.getInstance().options.getBackgroundColor(0.25f);
		graphics.fill(x - 1, top - 1, x + w + 1, top + 9, bg);
		graphics.text(font, MenuFont.vanilla(name), x, top, 0xFFFFFFFF, false);
	}

	public static boolean isDev(UUID uuid) {
		return uuid != null && DEV_UUID.equals(uuid);
	}

	public static boolean hasBadge(UUID uuid) {
		return isDev(uuid) || TOLECAT_UUID.equals(uuid) || ShopCape.hasTag(uuid);
	}

	/** The head tag line above a player's name, empty for none. */
	public static Component titleFor(UUID uuid) {
		if (TOLECAT_UUID.equals(uuid)) {
			return devTitle();
		}
		String raw = ShopCape.tag(uuid);
		if (raw == null || raw.isBlank()) {
			return Component.empty();
		}
		return NickHider.parseLegacy(raw);
	}

	private static Component devTitle() {
		String text = "Stray - Dev";
		MutableComponent out = Component.empty().withStyle(MenuFont.hyprStyle(DEV_FONT));
		for (int i = 0; i < text.length(); i++) {
			int rgb = devColor((i + 1.5f) / (text.length() + 2f));
			out.append(Component.literal(text.substring(i, i + 1)).withStyle(style -> style.withColor(rgb)));
		}
		return out;
	}

	/** The colour at 0 (left symbol) to 1 (right symbol); a white shine crosses every 3 seconds. */
	private static int devColor(float at) {
		return shine(mix(DEV_FROM, DEV_TO, at), at);
	}

	private static int shine(int rgb, float at) {
		float shine = (System.currentTimeMillis() % 3000L) / 3000f * 2.6f - 0.3f;
		float glow = Math.max(0f, 1f - Math.abs(at - shine) / 0.22f);
		return mix(rgb, 0xFFFFFF, glow * 0.85f);
	}

	/** The dev title keeps its own font; every other title is in the game's. */
	private static boolean ownFont(Component title) {
		return !FontDescription.DEFAULT.equals(title.getStyle().getFont());
	}

	private static float titleWidth(Font font, Component title) {
		return ownFont(title)
			? font.getSplitter().stringWidth(title) * DEV_SCALE + 2f * (DEV_ICON + DEV_ICON_GAP)
			: font.width(MenuFont.vanilla(title));
	}

	/** Draws the dev title and its symbols with the middle of its capitals at {@code midY}. */
	private static void drawOwnFont(GuiGraphicsExtractor graphics, Font font, Component title, float x, float midY, float alpha) {
		float top = midY - TextMetrics.capMiddle(font, title.getStyle()) * DEV_SCALE;
		GuiDraw.text(graphics, font, title, x + DEV_ICON + DEV_ICON_GAP, top, DEV_SCALE, Anim.fade(0xFFFFFFFF, alpha), false);
		drawDevIcon(graphics, font, DEV_ICON_LEFT, x, midY, Anim.fade(0xFF000000 | shine(DEV_CAT, 0f), alpha));
		drawDevIcon(graphics, font, DEV_ICON_RIGHT, x + titleWidth(font, title) - DEV_ICON, midY + 0.8f, Anim.fade(0xFF000000 | devColor(1f), alpha));
	}

	private static void drawDevIcon(GuiGraphicsExtractor graphics, Font font, String glyph, float x, float midY, int color) {
		// Icon glyphs are 8 units square, from the top of the line down.
		GuiDraw.text(graphics, font, MenuFont.icon(glyph), x, midY - DEV_ICON * 0.5f, DEV_ICON / 8f, color, false);
	}

	private static int mix(int a, int b, float t) {
		int red = Math.round(Mth.lerp(t, a >> 16 & 0xFF, b >> 16 & 0xFF));
		int green = Math.round(Mth.lerp(t, a >> 8 & 0xFF, b >> 8 & 0xFF));
		int blue = Math.round(Mth.lerp(t, a & 0xFF, b & 0xFF));
		return red << 16 | green << 8 | blue;
	}

	/** Larger up close, smaller far away. Anchored so ~12m reads as 1.0 before the Size slider. */
	public static float distanceScale(double dist) {
		return Mth.clamp(24f / (12f + (float) dist), 0.52f, 1.35f);
	}

	private static final class Tag {
		final Component name;
		final double dist;
		final float x;
		final float y;
		final boolean self;
		final boolean branded;
		final Component title;
		final boolean plates;
		float scale;
		float opacity;
		boolean showDistance;

		Tag(
			Component name,
			double dist,
			float x,
			float y,
			boolean self,
			boolean branded,
			Component title,
			boolean plates,
			float scale,
			float opacity,
			boolean showDistance
		) {
			this.name = name;
			this.dist = dist;
			this.x = x;
			this.y = y;
			this.self = self;
			this.branded = branded;
			this.title = title;
			this.plates = plates;
			this.scale = scale;
			this.opacity = opacity;
			this.showDistance = showDistance;
		}

		boolean titled() {
			return title != null && !title.getString().isBlank();
		}

		boolean badge() {
			return branded || titled();
		}
	}
}

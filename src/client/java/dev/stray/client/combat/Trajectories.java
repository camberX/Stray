package dev.stray.client.combat;

import dev.stray.client.config.StrayConfig;
import dev.stray.client.render.GlowBox;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Trajectories (full edition): as Mage in a dungeon with a sword, the mage beam's line (straight
 * to the first block, through every mob on the way) is traced and those mobs outlined. With a bow in hand, the arrow's flight is worked out each tick
 * with vanilla's arrow physics (speed 3 x power, x0.99 drag a tick, x0.6 in water, 0.05
 * gravity, mobs hit within 0.3 of their box), and the mobs it would hit are outlined. A
 * Terminator fires three arrows 5 degrees apart, so all three are traced; shortbows always
 * fire at full power, other bows at the power they are drawn to. With anything else in hand,
 * the mob under the crosshair in reach is outlined. Only draws; nothing is aimed or sent.
 */
public final class Trajectories {
	private static final int MAX_TICKS = 120;
	private static final double SPREAD = 5.0;

	private static final Set<Entity> TARGETS = new LinkedHashSet<>();
	/** The arrows traced this tick: yaw offset, power and how many ticks each flies (for the lines). */
	private record Shot(double offset, float power, int ticks, double lastStep) {
	}

	private static final List<Shot> SHOTS = new ArrayList<>();
	/** The mage beam traced this tick: how far it reaches (0 for none). */
	private static double beamLength;

	private Trajectories() {
	}

	public static void init() {
		ClientTickEvents.START_CLIENT_TICK.register(client -> tick());
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> emit());
		GlowBox.registerMoving(Trajectories::hazed);
	}

	private static boolean enabled() {
		StrayConfig config = StrayConfig.get();
		return config != null && config.trajectories;
	}

	private static void tick() {
		TARGETS.clear();
		SHOTS.clear();
		beamLength = 0.0;
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (!enabled() || player == null || client.level == null) {
			return;
		}
		ItemStack held = player.getMainHandItem();
		if (held.is(Items.BOW)) {
			boolean shortbow = isShortbow(held);
			float power = 1f;
			if (!shortbow && player.isUsingItem() && player.getUseItem() == held) {
				power = BowItem.getPowerForTime(player.getTicksUsingItem());
			}
			if (power < 0.1f) {
				return;
			}
			boolean terminator = "TERMINATOR".equals(OdinClicks.itemId(held));
			double[] offsets = terminator ? new double[] {-SPREAD, 0.0, SPREAD} : new double[] {0.0};
			for (double offset : offsets) {
				trace(client, player, offset, power);
			}
			return;
		}
		if (StrayConfig.get().trajectoriesMageBeam && mageBeam(player, held)) {
			traceBeam(client, player);
			return;
		}
		if (StrayConfig.get().trajectoriesMelee && client.hitResult instanceof EntityHitResult hit && valid(hit.getEntity(), player)) {
			TARGETS.add(hit.getEntity());
		}
	}

	private static Vec3 launch(double yaw, double pitch, float power) {
		double yr = Math.toRadians(yaw);
		double pr = Math.toRadians(pitch);
		return new Vec3(-Math.sin(yr) * Math.cos(pr), -Math.sin(pr), Math.cos(yr) * Math.cos(pr)).scale(power * 3.0);
	}

	/** In a dungeon as Mage with a sword: a left click shoots the mage beam. */
	private static boolean mageBeam(LocalPlayer player, ItemStack held) {
		if (!dev.stray.client.location.SkyblockLocation.inDungeon || !held.is(net.minecraft.tags.ItemTags.SWORDS)) {
			return false;
		}
		var self = dev.stray.client.dungeon.DungeonParty.self();
		return self != null && self.clazz == dev.stray.client.dungeon.DungeonParty.DungeonClass.MAGE;
	}

	/**
	 * The mage beam: straight from your eyes along your view to the first block (at most the
	 * range you set), through every mob on the way.
	 */
	private static void traceBeam(Minecraft client, LocalPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getViewVector(1f);
		double range = Math.max(5, Math.min(60, StrayConfig.get().trajectoriesMageRange));
		Vec3 end = eye.add(look.scale(range));
		BlockHitResult block = client.level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		if (block.getType() != HitResult.Type.MISS) {
			end = block.getLocation();
		}
		AABB sweep = new AABB(eye, end).inflate(1.0);
		// Not the sheep mage abilities leave around (arrows and fireballs aren't mobs, so they never count).
		for (Entity entity : client.level.getEntities(player, sweep, e -> valid(e, player) && !(e instanceof net.minecraft.world.entity.animal.sheep.Sheep))) {
			if (entity.getBoundingBox().inflate(0.3).clip(eye, end).isPresent()) {
				TARGETS.add(entity);
			}
		}
		beamLength = eye.distanceTo(end);
	}

	/** One arrow from the eyes, as vanilla's bow shoots it (without the random spread). */
	private static void trace(Minecraft client, LocalPlayer player, double offset, float power) {
		Vec3 velocity = launch(player.getYRot() + offset, player.getXRot(), power);
		Vec3 pos = player.getEyePosition().subtract(0.0, 0.1, 0.0);
		int ticks = MAX_TICKS;
		double lastStep = 1.0;
		for (int tick = 0; tick < MAX_TICKS; tick++) {
			Vec3 next = pos.add(velocity);
			BlockHitResult block = client.level.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
			Vec3 end = block.getType() == HitResult.Type.MISS ? next : block.getLocation();
			Entity hit = firstEntity(client, player, pos, end);
			if (hit != null) {
				TARGETS.add(hit);
				ticks = tick + 1;
				lastStep = Math.min(1.0, Math.sqrt(pos.distanceToSqr(hit.getBoundingBox().getCenter())) / Math.max(1.0e-6, velocity.length()));
				break;
			}
			if (block.getType() != HitResult.Type.MISS) {
				ticks = tick + 1;
				lastStep = Math.min(1.0, pos.distanceTo(end) / Math.max(1.0e-6, velocity.length()));
				break;
			}
			pos = next;
			boolean water = !client.level.getFluidState(net.minecraft.core.BlockPos.containing(pos)).isEmpty();
			velocity = velocity.scale(water ? 0.6 : 0.99).subtract(0.0, 0.05, 0.0);
			if (pos.y < client.level.getMinY() - 16) {
				ticks = tick + 1;
				break;
			}
		}
		SHOTS.add(new Shot(offset, power, ticks, lastStep));
	}

	/** The nearest mob along from..to, within 0.3 of its box like vanilla's projectile check. */
	private static Entity firstEntity(Minecraft client, LocalPlayer player, Vec3 from, Vec3 to) {
		AABB sweep = new AABB(from, to).inflate(1.0);
		Entity best = null;
		double bestDist = Double.MAX_VALUE;
		for (Entity entity : client.level.getEntities(player, sweep, e -> valid(e, player))) {
			var clip = entity.getBoundingBox().inflate(0.3).clip(from, to);
			if (clip.isPresent()) {
				double d = from.distanceToSqr(clip.get());
				if (d < bestDist) {
					bestDist = d;
					best = entity;
				}
			}
		}
		return best;
	}

	/** Real secret bats have one of these max healths; other bats (the ones a wither door drops) don't. */
	private static final java.util.Set<Float> BAT_HEALTHS = java.util.Set.of(100f, 200f, 400f, 800f);

	/**
	 * Mobs only: not you, real players, armour stands or the dead, and none of the fake ones
	 * (NoammAddons' checks): withers that are invisible, frozen at 800 invulnerable ticks or far
	 * smaller than a real one (the Wither armour's little wither), and bats that aren't secret bats.
	 */
	private static boolean valid(Entity entity, LocalPlayer player) {
		if (!(entity instanceof LivingEntity living) || entity == player || entity instanceof ArmorStand
			|| !living.isAlive() || living.isDeadOrDying()) {
			return false;
		}
		// Players only when they are dungeon mobs (Shadow Assassins, Lost Adventurers, ...): those
		// are made up by the server with a version 2 UUID, real players have version 4 (NoammAddons).
		if (entity instanceof Player && (entity.getUUID().version() != 2 || entity.isInvisible())) {
			return false;
		}
		if (entity instanceof net.minecraft.world.entity.boss.wither.WitherBoss wither
			&& (wither.isInvisible() || wither.getInvulnerableTicks() == 800 || wither.getBbHeight() < 2.0f)) {
			return false;
		}
		if (entity instanceof net.minecraft.world.entity.ambient.Bat bat && !BAT_HEALTHS.contains(bat.getMaxHealth())) {
			return false;
		}
		return true;
	}

	/** SkyBlock shortbows (Terminator, Juju, ...) say "Shortbow: Instantly shoots!" in their lore. */
	private static boolean isShortbow(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) {
			return false;
		}
		for (Component line : lore.lines()) {
			if (line.getString().contains("Shortbow: Instantly shoots")) {
				return true;
			}
		}
		return false;
	}

	/** Where a mob's box is drawn this frame. */
	private static AABB drawnBox(Entity entity, float partial) {
		return entity.getBoundingBox().move(entity.getPosition(partial).subtract(entity.position()));
	}

	/** With the haze on the boxes are blurred inside, their outline keeping its own colour. */
	private static void hazed(List<GlowBox.Box> out) {
		StrayConfig config = StrayConfig.get();
		if (TARGETS.isEmpty() || !enabled() || !config.trajectoriesHaze) {
			return;
		}
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		int outline = 0xE6000000 | dev.stray.client.visual.combat.CombatColors.rgb(config.trajectoriesAccent, config.trajectoriesRgb);
		for (Entity entity : TARGETS) {
			if (!entity.isRemoved()) {
				out.add(new GlowBox.Box(drawnBox(entity, partial), outline, config.trajectoriesHazeColor, 0,
					config.trajectoriesHazeBlur, config.trajectoriesHazeAmount, config.trajectoriesWidth, false));
			}
		}
	}

	private static void emit() {
		if (TARGETS.isEmpty() && SHOTS.isEmpty() && beamLength <= 0.0) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		int accent = dev.stray.client.visual.combat.CombatColors.rgb(StrayConfig.get().trajectoriesAccent, StrayConfig.get().trajectoriesRgb);
		float width = StrayConfig.get().trajectoriesWidth;
		GizmoStyle style = width > 0f ? GizmoStyle.strokeAndFill(0xE6000000 | accent, width, 0x26000000 | accent) : GizmoStyle.fill(0x26000000 | accent);
		for (Entity entity : TARGETS) {
			if (!entity.isRemoved() && !StrayConfig.get().trajectoriesHaze) {
				Gizmos.cuboid(drawnBox(entity, partial), style);
			}
		}
		LocalPlayer player = client.player;
		if (StrayConfig.get().trajectoriesPath && player != null) {
			// Redrawn every frame from where your eyes and view are this frame, so the lines stay
			// put on your screen as you turn. How far each flies comes from this tick's trace.
			Vec3 eye = player.getEyePosition(partial).subtract(0.0, 0.1, 0.0);
			float yaw = player.getViewYRot(partial);
			float pitch = player.getViewXRot(partial);
			if (beamLength > 0.0) {
				// The mage beam: one straight line from where you look this frame.
				Vec3 look = player.getViewVector(partial);
				Gizmos.line(eye.add(look.scale(0.5)), eye.add(look.scale(beamLength)), 0xB3000000 | accent, 1.5f);
			}
			for (Shot shot : SHOTS) {
				Vec3 pos = eye;
				Vec3 velocity = launch(yaw + shot.offset, pitch, shot.power);
				for (int tick = 0; tick < shot.ticks; tick++) {
					boolean last = tick == shot.ticks - 1;
					Vec3 next = pos.add(velocity.scale(last ? shot.lastStep : 1.0));
					float t = tick / (float) Math.max(1, shot.ticks);
					int alpha = Math.round((0.75f - 0.35f * t) * 255f);
					Gizmos.line(pos, next, (alpha << 24) | accent, 1.5f);
					pos = next;
					velocity = velocity.scale(0.99).subtract(0.0, 0.05, 0.0);
				}
			}
		}
	}
}

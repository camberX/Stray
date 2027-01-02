package dev.stray.client.render;

import dev.stray.client.visual.ChestHolder;
import dev.stray.client.visual.NoammCosmetics;
import dev.stray.client.visual.NoammHolder;
import dev.stray.client.visual.PlayerSizeHolder;
import dev.stray.client.visual.ShopChest;
import dev.stray.client.visual.ShopWings;
import dev.stray.client.visual.WingsHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//? if <26.3 {
/*import net.minecraft.world.item.SwingAnimationType;*///?}
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.SkullBlock;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.UUID;

/**
 * Inventory-style player in the click GUI. {@code graphics.entity} scale is
 * pixels per block (vanilla inventory uses 30), and the clip box is only as
 * large as the model. Both are mapped through the menu scale because the PiP
 * pass ignores the 2D pose. Armor and held items are stripped from the
 * extracted state only — in-world rendering is unchanged.
 */
public final class PlayerPreview {
	private static final float NAME_PAD = 20f;
	private static final float HINT_PAD = 16f;
	/** A standing player's height in blocks. */
	private static final float BODY = 1.8f;
	/** What a worn head and the hat layer reach over that, so the clip box leaves room for them. */
	private static final float HEAD = 0.2f;

	private PlayerPreview() {
	}

	public record View(float scale, float cx, float cy, float lift) {
		int sx(float local) {
			return Math.round((local - cx) * scale + cx);
		}

		int sy(float local) {
			return Math.round((local - cy) * scale + cy + lift);
		}
	}

	public record Drawn(float nameX, float nameY) {
	}

	public record Gear(ItemStack head, ItemStack chest, ItemStack legs, ItemStack feet) {
		public static Gear none() {
			return new Gear(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
		}
	}

	public static Drawn draw(
		GuiGraphicsExtractor graphics,
		float x,
		float y,
		float w,
		float h,
		float yaw,
		float pitch,
		View view
	) {
		return draw(graphics, x, y, w, h, yaw, pitch, view, Gear.none(), true);
	}

	public static Drawn drawEquipped(
		GuiGraphicsExtractor graphics,
		float x,
		float y,
		float w,
		float h,
		float yaw,
		float pitch,
		View view,
		Gear gear
	) {
		return drawEquipped(graphics, x, y, w, h, yaw, pitch, view, gear, 62f, null);
	}

	public static Drawn drawEquipped(
		GuiGraphicsExtractor graphics,
		float x,
		float y,
		float w,
		float h,
		float yaw,
		float pitch,
		View view,
		Gear gear,
		float maxSize
	) {
		return drawEquipped(graphics, x, y, w, h, yaw, pitch, view, gear, maxSize, null);
	}

	/** Your own model in that skin, with your own cosmetics. */
	public static Drawn drawEquipped(
		GuiGraphicsExtractor graphics,
		float x,
		float y,
		float w,
		float h,
		float yaw,
		float pitch,
		View view,
		Gear gear,
		float maxSize,
		PlayerSkin skin
	) {
		return drawEquipped(graphics, x, y, w, h, yaw, pitch, view, gear, maxSize, skin, null);
	}

	/** The player {@code who}, wearing their cosmetics instead of yours. */

	public static Drawn drawEquipped(
		GuiGraphicsExtractor graphics,
		float x,
		float y,
		float w,
		float h,
		float yaw,
		float pitch,
		View view,
		Gear gear,
		float maxSize,
		PlayerSkin skin,
		UUID who
	) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null || view == null) {
			return null;
		}
		float scale = Math.max(0.35f, view.scale);
		if (w < 24f || h < 40f) {
			return null;
		}
		EntityRenderDispatcher dispatcher = client.getEntityRenderDispatcher();
		EntityRenderState state = dispatcher.extractEntity(player, 1f);
		state.shadowPieces.clear();
		state.outlineColor = 0;
		state.nameTag = null;
		freeze(state, yaw, pitch, gear == null ? Gear.none() : gear, false);
		if (state instanceof AvatarRenderState avatar) {
			if (skin != null) {
				avatar.skin = skin;
			}
			avatar.showHat = true;
			avatar.showJacket = true;
			avatar.showLeftPants = true;
			avatar.showRightPants = true;
			avatar.showLeftSleeve = true;
			avatar.showRightSleeve = true;
			avatar.isSpectator = false;
			if (who != null) {
				dress(avatar, who, who.equals(player.getUUID()));
				Fit fit = fit(who, w, maxSize);
				avatar.boundingBoxHeight = fit.height;
				return paint(graphics, state, x, y, w, h, yaw, pitch, view, scale, 0.3f, fit.size, 16f, 10f, w, 7f);
			}
		}
		return paint(graphics, state, x, y, w, h, yaw, pitch, view, scale, BODY + HEAD, maxSize, 16f, 10f, 44f, 4.5f);
	}

	/** Swaps your cosmetics on the model for the ones {@code who} has. */
	private static void dress(AvatarRenderState state, UUID who, boolean self) {
		NoammCosmetics.Look noamm = NoammCosmetics.get(who);
		NoammCosmetics.detach(state);
		if (state instanceof NoammHolder holder) {
			holder.stray$setNoamm(noamm);
		}
		if (state instanceof PlayerSizeHolder holder) {
			holder.stray$setSize(noamm == null ? null : noamm.size());
		}
		if (self) {
			return;
		}
		if (state instanceof WingsHolder holder) {
			holder.stray$setWings(ShopWings.get(who));
		}
		if (state instanceof dev.stray.client.visual.EarsHolder holder) {
			holder.stray$setEars(dev.stray.client.visual.ShopEars.get(who));
		}
		if (state instanceof ChestHolder holder) {
			holder.stray$setChest(ShopChest.has(who));
			holder.stray$setChestLook(ShopChest.get(who));
		}
		state.showCape = true;
		state.isInvisible = false;
		state.isInvisibleToPlayer = false;
		state.arrowCount = 0;
		state.stingerCount = 0;
		state.parrotOnLeftShoulder = null;
		state.parrotOnRightShoulder = null;
		clearHands(state);
	}

	/** How tall the model is in blocks and the biggest size it still fits the column at. */
	private record Fit(float height, float size) {
	}

	private static Fit fit(UUID who, float w, float maxSize) {
		NoammCosmetics.Look noamm = NoammCosmetics.get(who);
		if (noamm == null) {
			return new Fit(BODY + HEAD, maxSize);
		}
		float[] size = noamm.size();
		float tall = size == null ? 1f : Math.abs(size[1]);
		float wide = size == null ? 1f : Math.max(Math.abs(size[0]), Math.abs(size[2]) * 0.6f);
		float height = (BODY + (noamm.halo() == null ? HEAD : 0.4f)) * tall;
		float span = (noamm.wings() == null ? 1.1f : 2.2f) * wide;
		return new Fit(height, Math.min(maxSize, (w - 4f) / span));
	}

	public static Drawn draw(
		GuiGraphicsExtractor graphics,
		float x,
		float y,
		float w,
		float h,
		float yaw,
		float pitch,
		View view,
		Gear gear,
		boolean strip
	) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		if (player == null || view == null) {
			return null;
		}
		float scale = Math.max(0.35f, view.scale);
		if (w < 24f || h < 40f) {
			return null;
		}
		EntityRenderDispatcher dispatcher = client.getEntityRenderDispatcher();
		EntityRenderState state = dispatcher.extractEntity(player, 1f);
		state.shadowPieces.clear();
		state.outlineColor = 0;
		state.nameTag = null;
		freeze(state, yaw, pitch, strip ? Gear.none() : gear, strip);
		return paint(graphics, state, x, y, w, h, yaw, pitch, view, scale, 1.5f, 62f, 20f, 16f, 44f, 4.5f);
	}

	public static Drawn drawEntity(
		GuiGraphicsExtractor graphics,
		EntityRenderState state,
		float x,
		float y,
		float w,
		float h,
		float yaw,
		float pitch,
		View view,
		float minBody
	) {
		if (state == null || view == null || w < 16f || h < 24f) {
			return null;
		}
		state.shadowPieces.clear();
		state.outlineColor = 0;
		state.nameTag = null;
		freeze(state, yaw, pitch, Gear.none(), true);
		return paint(graphics, state, x, y, w, h, yaw, pitch, view, Math.max(0.35f, view.scale), minBody, 48f, NAME_PAD, HINT_PAD, 44f, 4.5f);
	}

	/**
	 * Where the feet of a standing player drawn by {@link #drawEquipped} land, so a
	 * floor shadow can be painted under them before the model.
	 */
	public static float equippedFeet(float y, float h, float maxSize) {
		return feet(y, h, maxSize, BODY + HEAD);
	}

	/** The same for the player {@code who}, whose cosmetics can change their size. */
	public static float equippedFeet(float y, float w, float h, float maxSize, UUID who) {
		Fit fit = fit(who, w, maxSize);
		return feet(y, h, fit.size, fit.height);
	}

	private static float feet(float y, float h, float maxSize, float body) {
		float namePad = 16f;
		float hintPad = 10f;
		float size = Math.min(maxSize, Math.max(16f, h * 0.34f));
		float visH = size * body;
		float boxH = visH + 12f;
		if (boxH > h - namePad - hintPad) {
			boxH = Math.max(20f, h - namePad - hintPad);
			size = (boxH - 12f) / body;
			visH = size * body;
		}
		float boxY = y + namePad + Math.max(0f, (h - namePad - hintPad - boxH) * 0.45f);
		return boxY + boxH * 0.5f + visH * 0.5f;
	}

	private static Drawn paint(
		GuiGraphicsExtractor graphics,
		EntityRenderState state,
		float x,
		float y,
		float w,
		float h,
		float yaw,
		float pitch,
		View view,
		float scale,
		float minBody,
		float maxSize,
		float namePad,
		float hintPad,
		float minBoxW,
		float maxBody
	) {
		float body = Math.max(minBody, Math.min(maxBody, state.boundingBoxHeight));
		float size = Math.min(maxSize, Math.max(16f, h * 0.34f));
		float visH = size * body;
		float boxW = Math.min(w - 4f, Math.max(minBoxW, size * 1.2f));
		float boxH = visH + 12f;
		if (boxH > h - namePad - hintPad) {
			boxH = Math.max(20f, h - namePad - hintPad);
			size = (boxH - 12f) / body;
			visH = size * body;
		}
		float boxX = x + (w - boxW) * 0.5f;
		float boxY = y + namePad + Math.max(0f, (h - namePad - hintPad - boxH) * 0.45f);
		int x0 = view.sx(boxX);
		int y0 = view.sy(boxY);
		int x1 = view.sx(boxX + boxW);
		int y1 = view.sy(boxY + boxH);
		if (x1 <= x0 || y1 <= y0) {
			return null;
		}
		Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI);
		Quaternionf camera = new Quaternionf().rotateX(pitch * ((float) Math.PI / 180f) * 0.35f);
		Vector3f translation = new Vector3f(0f, body * 0.5f, 0f);
		graphics.entity(state, size * scale, translation, pose, camera, x0, y0, x1, y1);
		float headX = boxX + boxW * 0.5f;
		float headTop = boxY + boxH * 0.5f - visH * 0.5f;
		return new Drawn(headX, headTop - 13f);
	}

	/**
	 * Head yaw is applied on top of body yaw in the humanoid model. Keep
	 * {@code yRot} at 0 so the skull turns with the body instead of 2×.
	 */
	private static void freeze(EntityRenderState state, float yaw, float pitch, Gear gear, boolean stripHands) {
		if (state instanceof LivingEntityRenderState living) {
			living.pose = Pose.STANDING;
			living.bodyRot = 180f + yaw;
			living.yRot = 0f;
			living.xRot = pitch;
			living.scale = 1f;
			living.walkAnimationPos = 0f;
			living.walkAnimationSpeed = 0f;
			living.isAutoSpinAttack = false;
			living.hasRedOverlay = false;
			applyWornHead(living, gear, stripHands);
		}
		if (state instanceof ArmedEntityRenderState armed && stripHands) {
			clearHands(armed);
		}
		if (state instanceof HumanoidRenderState humanoid) {
			humanoid.isCrouching = false;
			humanoid.isFallFlying = false;
			humanoid.isVisuallySwimming = false;
			humanoid.isPassenger = false;
			humanoid.isUsingItem = false;
			humanoid.ticksUsingItem = 0f;
			humanoid.swimAmount = 0f;
			humanoid.elytraRotX = 0f;
			humanoid.elytraRotY = 0f;
			humanoid.elytraRotZ = 0f;
			if (gear == null) {
				humanoid.headEquipment = ItemStack.EMPTY;
				humanoid.chestEquipment = ItemStack.EMPTY;
				humanoid.legsEquipment = ItemStack.EMPTY;
				humanoid.feetEquipment = ItemStack.EMPTY;
			} else {
				humanoid.headEquipment = skullHead(gear.head) ? ItemStack.EMPTY : empty(gear.head);
				humanoid.chestEquipment = empty(gear.chest);
				humanoid.legsEquipment = empty(gear.legs);
				humanoid.feetEquipment = empty(gear.feet);
			}
		}
		if (state instanceof AvatarRenderState avatar) {
			avatar.shouldApplyFlyingYRot = false;
			avatar.flyingYRot = 0f;
			avatar.isSpectator = false;
			avatar.heldOnHead.clear();
		}
	}

	private static void clearHands(ArmedEntityRenderState armed) {
		armed.rightHandItemStack = ItemStack.EMPTY;
		armed.leftHandItemStack = ItemStack.EMPTY;
		armed.rightHandItemState.clear();
		armed.leftHandItemState.clear();
		armed.rightArmPose = HumanoidModel.ArmPose.EMPTY;
		armed.leftArmPose = HumanoidModel.ArmPose.EMPTY;
		//? if >=26.3 {
		armed.swingAnimation = 0f;
		armed.currentSwing = null;
		//?} else {
		/*armed.attackTime = 0f;
		armed.swingAnimationType = SwingAnimationType.NONE;*///?}
	}

	private static void applyWornHead(LivingEntityRenderState living, Gear gear, boolean stripHands) {
		living.headItem.clear();
		if (stripHands || gear == null || !skullHead(gear.head)) {
			living.wornHeadType = null;
			living.wornHeadProfile = null;
			return;
		}
		living.wornHeadType = SkullBlock.Types.PLAYER;
		ResolvableProfile profile = gear.head.get(DataComponents.PROFILE);
		living.wornHeadProfile = profile;
	}

	private static boolean skullHead(ItemStack stack) {
		return stack != null && !stack.isEmpty() && stack.is(Items.PLAYER_HEAD);
	}

	private static ItemStack empty(ItemStack stack) {
		return stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack;
	}
}

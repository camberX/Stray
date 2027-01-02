package dev.stray.client.mixin;

import dev.stray.Edition;
import dev.stray.client.dungeon.SecretWaypoints;
import dev.stray.client.dungeon.autoleap.AutoRag;
import dev.stray.client.dungeon.m4.M4;
import dev.stray.client.dungeon.m4.M4Titles;
import dev.stray.client.dungeon.map.DungeonScore;
import dev.stray.client.item.SackLive;
import dev.stray.client.item.SackMath;
import dev.stray.client.mining.MetalDetector;
import dev.stray.client.mining.fx.MiningFx;
import dev.stray.client.slayer.SlayerWolf;
import dev.stray.client.ui.CommandShortcuts;
import dev.stray.client.ui.ProfileCommands;
import dev.stray.client.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.world.entity.EntityEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientPacketListener.class, priority = 2000)
public class ClientPacketListenerMixin {
	@Inject(method = "sendCommand", at = @At("HEAD"), cancellable = true)
	private void stray$stealProfileCommand(String command, CallbackInfo ci) {
		if (ProfileCommands.handleTyped(command) || CommandShortcuts.handleTyped(command)) {
			ci.cancel();
		}
	}

	/** Sums in /gfs: Hypixel gets the result. */
	@ModifyVariable(method = "sendCommand", at = @At("HEAD"), argsOnly = true)
	private String stray$sackMath(String command) {
		return SackMath.apply(command);
	}

	@Inject(method = "handleSystemChat", at = @At("HEAD"))
	private void stray$fairySoulChat(ClientboundSystemChatPacket packet, CallbackInfo ci) {
		SackLive.onChat(packet.content());
		if (packet.overlay()) {
			stray$detector(packet.content());
			if (!Edition.LEGIT) {
				AutoRag.onActionBar(packet.content());
			}
		} else {
			MiningFx.onChat(packet.content());
		}
	}

	/** Metal detector: the distance in the action bar. */
	@Unique
	private static void stray$detector(Component text) {
		if (Minecraft.getInstance().isSameThread()) {
			MetalDetector.onActionBar(text);
		}
	}

	/** M4 Titles (BirdAddon): Hypixel's titles in the Thorn fight, hidden at the packet like BirdAddon does. */
	@Inject(method = "setTitleText", at = @At("HEAD"), cancellable = true)
	private void stray$m4Title(ClientboundSetTitleTextPacket packet, CallbackInfo ci) {
		if (Minecraft.getInstance().isSameThread() && !M4Titles.allowServer()) {
			ci.cancel();
		}
	}

	@Inject(method = "setSubtitleText", at = @At("HEAD"), cancellable = true)
	private void stray$m4Subtitle(ClientboundSetSubtitleTextPacket packet, CallbackInfo ci) {
		if (Minecraft.getInstance().isSameThread()
			&& !M4.onSubtitle(Text.strip(packet.text().getString()))) {
			ci.cancel();
		}
	}

	@Inject(method = "setTitlesAnimation", at = @At("HEAD"), cancellable = true)
	private void stray$m4TitleTimes(ClientboundSetTitlesAnimationPacket packet, CallbackInfo ci) {
		if (Minecraft.getInstance().isSameThread() && !M4Titles.allowServer()) {
			ci.cancel();
		}
	}

	/** Sven helper: mutes the Wolf Repellent. */
	@Inject(method = "handleSoundEvent", at = @At("HEAD"), cancellable = true)
	private void stray$muteRepellent(ClientboundSoundPacket packet, CallbackInfo ci) {
		if (Minecraft.getInstance().isSameThread()
			&& SlayerWolf.mutes(packet.getSound().value(), packet.getPitch())) {
			ci.cancel();
		}
	}

	/** Secret waypoints: bats and items taken. */
	@Inject(method = "handleSoundEvent", at = @At("HEAD"))
	private void stray$secretBat(ClientboundSoundPacket packet, CallbackInfo ci) {
		if (!Edition.LEGIT && Minecraft.getInstance().isSameThread()) {
			SecretWaypoints.onSound(packet.getSound().value(), packet.getX(), packet.getY(), packet.getZ());
		}
	}

	@Inject(method = "handleTakeItemEntity", at = @At("HEAD"))
	private void stray$secretItem(ClientboundTakeItemEntityPacket packet, CallbackInfo ci) {
		if (!Edition.LEGIT && Minecraft.getInstance().isSameThread()) {
			SecretWaypoints.onItemGone(packet.getItemId());
		}
	}

	@Inject(method = "handleRemoveEntities", at = @At("HEAD"))
	private void stray$secretItems(ClientboundRemoveEntitiesPacket packet, CallbackInfo ci) {
		if (!Edition.LEGIT && Minecraft.getInstance().isSameThread()) {
			//? if >=26.3 {
			packet.entityIds().forEach(SecretWaypoints::onItemGone);
			//?} else {
			/*packet.getEntityIds().forEach((int id) -> dev.stray.client.dungeon.SecretWaypoints.onItemGone(id));*///?}
		}
	}

	/** Dungeon score: the mimic died. */
	@Inject(method = "handleEntityEvent", at = @At("HEAD"))
	private void stray$mimicDeath(ClientboundEntityEventPacket packet, CallbackInfo ci) {
		Minecraft client = Minecraft.getInstance();
		if (client.isSameThread() && client.level != null && packet.getEventId() == EntityEvent.DEATH) {
			DungeonScore.onDeath(packet.getEntity(client.level));
		}
	}

	@Inject(method = "setActionBarText", at = @At("HEAD"))
	private void stray$actionBar(ClientboundSetActionBarTextPacket packet, CallbackInfo ci) {
		stray$detector(packet.text());
		if (!Edition.LEGIT) {
			AutoRag.onActionBar(packet.text());
		}
	}
}

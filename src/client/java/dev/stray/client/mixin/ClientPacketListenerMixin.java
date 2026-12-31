package dev.stray.client.mixin;

import dev.stray.client.item.SackLive;
import dev.stray.client.ui.CommandShortcuts;
import dev.stray.client.ui.ProfileCommands;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import org.spongepowered.asm.mixin.Mixin;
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
		return dev.stray.client.item.SackMath.apply(command);
	}

	@Inject(method = "handleSystemChat", at = @At("HEAD"))
	private void stray$fairySoulChat(ClientboundSystemChatPacket packet, CallbackInfo ci) {
		if (packet != null) {
			SackLive.onChat(packet.content());
			if (!packet.overlay()) {
				dev.stray.client.mining.fx.MiningFx.onChat(packet.content());
			}
			if (packet.overlay()) {
				stray$detector(packet.content());
				if (!dev.stray.Edition.LEGIT) {
					dev.stray.client.dungeon.autoleap.AutoRag.onActionBar(packet.content());
				}
			}
		}
	}

	/** Metal detector: the distance in the action bar. */
	@org.spongepowered.asm.mixin.Unique
	private static void stray$detector(net.minecraft.network.chat.Component text) {
		if (net.minecraft.client.Minecraft.getInstance().isSameThread()) {
			dev.stray.client.mining.MetalDetector.onActionBar(text);
		}
	}

	/** M4 Titles (BirdAddon): Hypixel's titles in the Thorn fight, hidden at the packet like BirdAddon does. */
	@Inject(method = "setTitleText", at = @At("HEAD"), cancellable = true)
	private void stray$m4Title(net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket packet, CallbackInfo ci) {
		if (net.minecraft.client.Minecraft.getInstance().isSameThread() && !dev.stray.client.dungeon.m4.M4Titles.allowServer()) {
			ci.cancel();
		}
	}

	@Inject(method = "setSubtitleText", at = @At("HEAD"), cancellable = true)
	private void stray$m4Subtitle(net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket packet, CallbackInfo ci) {
		if (packet != null && net.minecraft.client.Minecraft.getInstance().isSameThread()
			&& !dev.stray.client.dungeon.m4.M4.onSubtitle(dev.stray.client.util.Text.strip(packet.text().getString()))) {
			ci.cancel();
		}
	}

	@Inject(method = "setTitlesAnimation", at = @At("HEAD"), cancellable = true)
	private void stray$m4TitleTimes(net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket packet, CallbackInfo ci) {
		if (net.minecraft.client.Minecraft.getInstance().isSameThread() && !dev.stray.client.dungeon.m4.M4Titles.allowServer()) {
			ci.cancel();
		}
	}

	/** Sven helper: mutes the Wolf Repellent. */
	@Inject(method = "handleSoundEvent", at = @At("HEAD"), cancellable = true)
	private void stray$muteRepellent(net.minecraft.network.protocol.game.ClientboundSoundPacket packet, CallbackInfo ci) {
		if (net.minecraft.client.Minecraft.getInstance().isSameThread()
			&& dev.stray.client.slayer.SlayerWolf.mutes(packet.getSound().value(), packet.getPitch())) {
			ci.cancel();
		}
	}

	/** Secret waypoints: bats and items taken. */
	@Inject(method = "handleSoundEvent", at = @At("HEAD"))
	private void stray$secretBat(net.minecraft.network.protocol.game.ClientboundSoundPacket packet, CallbackInfo ci) {
		if (!dev.stray.Edition.LEGIT && net.minecraft.client.Minecraft.getInstance().isSameThread()) {
			dev.stray.client.dungeon.SecretWaypoints.onSound(packet.getSound().value(), packet.getX(), packet.getY(), packet.getZ());
		}
	}

	@Inject(method = "handleTakeItemEntity", at = @At("HEAD"))
	private void stray$secretItem(net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket packet, CallbackInfo ci) {
		if (!dev.stray.Edition.LEGIT && net.minecraft.client.Minecraft.getInstance().isSameThread()) {
			dev.stray.client.dungeon.SecretWaypoints.onItemGone(packet.getItemId());
		}
	}

	@Inject(method = "handleRemoveEntities", at = @At("HEAD"))
	private void stray$secretItems(net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket packet, CallbackInfo ci) {
		if (!dev.stray.Edition.LEGIT && net.minecraft.client.Minecraft.getInstance().isSameThread()) {
			//? if >=26.3 {
			packet.entityIds().forEach(dev.stray.client.dungeon.SecretWaypoints::onItemGone);
			//?} else {
			/*packet.getEntityIds().forEach((int id) -> dev.stray.client.dungeon.SecretWaypoints.onItemGone(id));*///?}
		}
	}

	/** Dungeon score: the mimic died. */
	@Inject(method = "handleEntityEvent", at = @At("HEAD"))
	private void stray$mimicDeath(net.minecraft.network.protocol.game.ClientboundEntityEventPacket packet, CallbackInfo ci) {
		net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
		if (client.isSameThread() && client.level != null && packet.getEventId() == net.minecraft.world.entity.EntityEvent.DEATH) {
			dev.stray.client.dungeon.map.DungeonScore.onDeath(packet.getEntity(client.level));
		}
	}

	@Inject(method = "setActionBarText", at = @At("HEAD"))
	private void stray$actionBar(ClientboundSetActionBarTextPacket packet, CallbackInfo ci) {
		if (packet != null) {
			stray$detector(packet.text());
			if (!dev.stray.Edition.LEGIT) {
				dev.stray.client.dungeon.autoleap.AutoRag.onActionBar(packet.text());
			}
		}
	}
}

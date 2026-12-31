package dev.stray.client.mixin;

import dev.stray.Edition;
import dev.stray.client.dungeon.autoleap.InstantLeap;
import dev.stray.client.dungeon.autoleap.LeapRunner;
import dev.stray.client.dungeon.autoleap.SwingCheck;
import dev.stray.client.dungeon.m4.M4Features;
import dev.stray.client.dungeon.terminal.TerminalSession;
import dev.stray.client.net.ClientPackets;
import dev.stray.client.net.PacketDebug;
import dev.stray.client.net.SlotGuard;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
public class ConnectionMixin {
	@Inject(
		method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/network/Connection;genericsFtw(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;)V"
		)
	)
	private void stray$onPacket(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
		ClientPackets.onReceived(packet);
	}

	@Inject(
		method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V",
		at = @At("HEAD")
	)
	private void stray$printSent(Packet<?> packet, ChannelFutureListener listener, boolean flush, CallbackInfo ci) {
		PacketDebug.onSend(packet);
		if (!Edition.LEGIT) {
			SwingCheck.onSend(packet);
			if (packet instanceof ServerboundSetCarriedItemPacket) {
				// Looks only: Stray never swaps twice in one tick.
				SlotGuard.onSlotSent();
			}
		}
		if (packet instanceof ServerboundUseItemPacket) {
			// M4 Tac timer (BirdAddon): looks only.
			ClientPackets.onClient(M4Features::onUseItem);
			if (!Edition.LEGIT) {
				// Instant leap menu: open Stray's leap menu before the server's arrives.
				ClientPackets.onClient(InstantLeap::onUseItem);
			}
		}
		if (!Edition.LEGIT && packet instanceof ServerboundUseItemOnPacket useOn) {
			// Instant leap menu: a right click on a block uses the leap too, unless the block takes it.
			//? if >=26.3 {
			BlockPos pos = useOn.hitResult().getBlockPos();
			//?} else {
			/*net.minecraft.core.BlockPos pos = useOn.getHitResult().getBlockPos();
			*///?}
			ClientPackets.onClient(() -> InstantLeap.onUseItemOn(pos));
		}
		if (!Edition.LEGIT && packet instanceof ServerboundContainerClickPacket click) {
			// Only looks: lets the terminal GUI follow clicks other mods send (NoammAddons' auto terminals).
			TerminalSession.onClickSent(click.containerId(), click.slotNum(), click.buttonNum(), click.containerInput());
			// Double leaps: the leap's cooldown starts here (looks only).
			ClientPackets.onClient(() -> LeapRunner.onClickSent(click.containerId(), click.slotNum(), click.containerInput()));
		}
	}
}

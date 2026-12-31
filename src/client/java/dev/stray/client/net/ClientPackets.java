package dev.stray.client.net;

import dev.stray.Edition;
import dev.stray.client.combat.AutoExperiments;
import dev.stray.client.diana.DianaGuess;
import dev.stray.client.dungeon.AutoI4;
import dev.stray.client.dungeon.LagTracker;
import dev.stray.client.dungeon.P3StartTimer;
import dev.stray.client.dungeon.RunSplits;
import dev.stray.client.dungeon.UltimateBlock;
import dev.stray.client.dungeon.m4.M4;
import dev.stray.client.farming.AutoDna;
import dev.stray.client.item.AutoHotbar;
import dev.stray.client.item.AutoLoadout;
import dev.stray.client.item.AutoPet;
import dev.stray.client.media.MusicPartyShare;
import dev.stray.client.menu.AutoHarp;
import dev.stray.client.mining.BreakProgress;
import dev.stray.client.mining.ChestEsp;
import dev.stray.client.mining.GemstoneTracker;
import dev.stray.client.mining.MiningTracker;
import dev.stray.client.slayer.SlayerWolf;
import dev.stray.client.util.Text;
import dev.stray.client.visual.SpaceRoof;
import dev.stray.client.visual.combat.SalvationBeam;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.ping.ClientboundPongResponsePacket;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class ClientPackets {
	private ClientPackets() {
	}

	/**
	 * M4 (BirdAddon). Queued onto the render thread here, which runs before vanilla's own
	 * handling of the same packet, so a block update still sees the old block.
	 */
	private static void m4(Packet<?> packet) {
		Minecraft client = Minecraft.getInstance();
		// Server ticks for M4 and run splits come from ServerTicks (top-level packets only).
		if (packet instanceof ClientboundEntityEventPacket event && event.getEventId() == 3) {
			client.execute(() -> {
				if (client.level != null) {
					M4.onEntityDeath(event.getEntity(client.level));
				}
			});
		} else if (packet instanceof ClientboundHurtAnimationPacket hurt) {
			client.execute(() -> {
				if (client.level != null) {
					M4.onHurt(client.level.getEntity(hurt.id()));
				}
			});
		} else if (packet instanceof ClientboundBlockUpdatePacket update) {
			client.execute(() -> {
				if (client.level != null) {
					blockChanged(client, update.getPos(), update.getBlockState());
				}
			});
		} else if (packet instanceof ClientboundSectionBlocksUpdatePacket section) {
			client.execute(() -> {
				if (client.level != null) {
					section.runUpdates((pos, state) -> blockChanged(client, pos.immutable(), state));
				}
			});
		}
	}

	/** The server changes a block; the level still has the old one. */
	private static void blockChanged(Minecraft client, BlockPos pos, BlockState after) {
		BlockState before = client.level.getBlockState(pos);
		M4.onBlockUpdate(pos, before, after);
		if (!Edition.LEGIT) {
			AutoI4.onBlockUpdate(pos, before, after);
		}
		titaniumBroken(client, pos, before, after);
		SpaceRoof.onBlockChanged(pos);
		GemstoneTracker.get().onBlockChanged(pos, after);
	}

	/**
	 * Mining HUD: the titanium ore (polished diorite) you are mining turned into something else,
	 * before vanilla applies the change. You were looking at it with attack held.
	 */
	private static void titaniumBroken(Minecraft client, BlockPos pos,
		BlockState before, BlockState after) {
		if (before.is(Blocks.POLISHED_DIORITE) && !after.is(Blocks.POLISHED_DIORITE)
			&& client.options.keyAttack.isDown() && client.hitResult instanceof BlockHitResult hit
			&& hit.getBlockPos().equals(pos) && MiningTracker.inMiningIsland()) {
			MiningTracker.onTitaniumBroken(pos);
		}
	}

	/** Runs {@code task} right away on the client thread, as soon as possible from another one. */
	public static void onClient(Runnable task) {
		Minecraft client = Minecraft.getInstance();
		if (client.isSameThread()) {
			task.run();
		} else {
			client.execute(task);
		}
	}

	/** Every packet as it arrives (from {@code Connection.channelRead0}). */
	public static void onReceived(Packet<?> packet) {
		// Server ticks see the packet as it arrived, like NoammAddons: a ping inside a bundle is
		// not a tick of its own.
		ServerTicks.onPacket(packet);
		dispatch(packet);
	}

	private static void dispatch(Packet<?> packet) {
		if (packet instanceof BundlePacket<?> bundle) {
			for (Packet<?> inner : bundle.subPackets()) {
				dispatch(inner);
			}
			return;
		}
		if (packet instanceof ClientboundPongResponsePacket pong) {
			ConnectionPing.onPong(pong.time());
			if (!Edition.LEGIT) {
				Minecraft.getInstance().execute(AutoHarp::onPong);
			}
			return;
		}
		if (packet instanceof ClientboundBlockDestructionPacket destruction) {
			BlockPos pos = destruction.getPos();
			int stage = destruction.getProgress();
			Minecraft.getInstance().execute(() -> BreakProgress.onDestruction(pos, stage));
			return;
		}
		if (packet instanceof ClientboundKeepAlivePacket keepAlive) {
			ConnectionPing.onKeepAlive(keepAlive.getId());
			return;
		}
		if (packet instanceof ClientboundLevelParticlesPacket particles) {
			//? if >=26.3 {
			ParticleOptions options = particles.particle();
			double x = particles.x();
			double y = particles.y();
			double z = particles.z();
			int count = particles.count();
			float maxSpeed = particles.xMaxSpeed();
			//?} else {
			/*ParticleOptions options = particles.getParticle();
			double x = particles.getX();
			double y = particles.getY();
			double z = particles.getZ();
			int count = particles.getCount();
			float maxSpeed = particles.getMaxSpeed();*///?}
			var type = options.getType();
			Minecraft.getInstance().execute(() -> {
				M4.onParticle(options, x, y, z);
				SalvationBeam.onParticle(type, x, y, z);
				DianaGuess.onParticle(type, x, y, z, count, maxSpeed);
				SlayerWolf.onParticle(type, x, y, z, count);
			});
		}
		m4(packet);
		if (packet instanceof ClientboundSystemChatPacket line && !line.overlay()) {
			// Run splits: read as it arrives, before any mod can hide the line.
			String text = Text.strip(line.content().getString());
			Minecraft.getInstance().execute(() -> {
				RunSplits.onChat(text);
				P3StartTimer.onChat(text);
				UltimateBlock.onChat(text);
				LagTracker.onChat(text);
				MusicPartyShare.onChat(text);
			});
		} else if (packet instanceof ClientboundSoundPacket sound) {
			var event = sound.getSound().value();
			float volume = sound.getVolume();
			float pitch = sound.getPitch();
			double soundX = sound.getX();
			double soundY = sound.getY();
			double soundZ = sound.getZ();
			Minecraft.getInstance().execute(() -> {
				RunSplits.onSound(event, volume, pitch);
				P3StartTimer.onSound(event, volume, pitch);
				SlayerWolf.onSound(event, soundX, soundY, soundZ);
			});
		}
		if (!Edition.LEGIT && packet instanceof ClientboundSystemChatPacket chat) {
			// Auto hotbar, as NoammAddons did it: every system chat packet (action bar too), read here
			// before any mod can hide it, with § and & codes removed.
			String text = AutoHotbar.removeFormatting(chat.content().getString());
			Minecraft.getInstance().execute(() -> AutoHotbar.onChat(text));
			if (!chat.overlay()) {
				Minecraft.getInstance().execute(() -> {
					AutoLoadout.onChat(text);
					AutoPet.onChat(text);
				});
			}
		}
		ChestEsp.onPacket(packet);
		EspNamePackets.onPacket(packet);
		if (!Edition.LEGIT) {
			AutoExperiments.onPacket(packet);
			AutoDna.onPacket(packet);
		}
	}
}

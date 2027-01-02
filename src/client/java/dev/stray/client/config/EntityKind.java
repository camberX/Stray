package dev.stray.client.config;

import dev.stray.client.dungeon.WitherEsp;
import dev.stray.client.render.MobGlowRenderer;
import dev.stray.client.render.NametagRenderer;
import dev.stray.client.render.StarMobEsp;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

public enum EntityKind {
	PLAYER,
	MOB,
	STAR,
	WITHER;

	public static EntityKind of(Entity entity) {
		if (entity != null && StarMobEsp.marked(entity)) {
			return STAR;
		}
		if (entity != null && WitherEsp.marked(entity)) {
			return WITHER;
		}
		return entity instanceof Player && NametagRenderer.realAccount(entity) ? PLAYER : MOB;
	}

	public static boolean overlay(Entity entity) {
		return entity instanceof LivingEntity && !(entity instanceof ArmorStand)
			&& (of(entity) != MOB || MobGlowRenderer.catalogOrNametag(entity));
	}
}

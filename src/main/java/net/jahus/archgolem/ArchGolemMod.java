package net.jahus.archgolem;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


public class ArchGolemMod implements ModInitializer {
	public static final String MOD_ID = "archgolem";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static ModConfig CONFIG;

	@Override
	public void onInitialize() {
		CONFIG = ModConfig.load();
		KillTracker.init();

		ServerLivingEntityEvents.AFTER_DEATH.register(ArchGolemMod::onLivingDeath);
		CommandRegistrationCallback.EVENT.register(ArchGolemCommands::register);
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> KillTracker.onLogin(handler.player));

		LOGGER.info("Arch Golem mod loaded (threshold={}, chance={})", CONFIG.killThreshold, CONFIG.spawnChance);
	}

	private static void onLivingDeath(LivingEntity entity, DamageSource source) {
		if (!(entity instanceof Villager)) {
			return;
		}
		if (!(entity.level() instanceof ServerLevel level)) {
			return;
		}
		if (!level.dimension().equals(ServerLevel.OVERWORLD)) {
			return;
		}

		Player killer = resolveKiller(entity);
		if (!(killer instanceof ServerPlayer player)) {
			return;
		}

		int kills = KillTracker.addKill(player);
		if (kills < CONFIG.killThreshold) {
			return;
		}
		if (level.getRandom().nextDouble() >= CONFIG.spawnChance) {
			return;
		}
		if (GolemSpawner.trySpawn(level, player)) {
			KillTracker.reset(player);
		}
	}

	private static Player resolveKiller(LivingEntity victim) {
		var credit = victim.getKillCredit();
		if (credit instanceof Player player) {
			return player;
		}
		if (credit instanceof TamableAnimal pet && pet.isTame()) {
			var owner = pet.getOwner();
			if (owner instanceof Player player) {
				return player;
			}
		}
		var last = victim.getLastHurtByMob();
		if (last instanceof Player player) {
			return player;
		}
		return null;
	}
}

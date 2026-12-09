package net.jahus.archgolem;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

public final class GolemSpawner {
	private GolemSpawner() {
	}

	public static boolean trySpawn(ServerLevel level, ServerPlayer player) {
		BlockPos pos = findSpawnPos(level, player.blockPosition(), ArchGolemMod.CONFIG.searchRadius);
		if (pos == null) {
			return false;
		}

		IronGolem golem = createGolem(level);
		if (golem == null) {
			return false;
		}

		golem.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
		golem.setPlayerCreated(false);
		golem.setPersistenceRequired();
		golem.setCustomName(Component.literal(ArchGolemMod.CONFIG.golemName));
		golem.setCustomNameVisible(true);

		applyAttributes(golem);
		applyScale(golem);

		golem.setTarget(player);
		golem.setPersistentAngerTarget(EntityReference.of(player));
		golem.startPersistentAngerTimer();

		golem.addTag("archgolem");

		if (!level.addFreshEntity(golem)) {
			return false;
		}

		RandomSource random = level.getRandom();
		double x = pos.getX() + 0.5;
		double y = pos.getY() + 1.0;
		double z = pos.getZ() + 0.5;

		level.playSound(null, pos, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER,
				10000.0F, 0.8F + random.nextFloat() * 0.2F);
		level.playSound(null, pos, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.WEATHER,
				2.0F, 0.5F + random.nextFloat() * 0.2F);

		level.sendParticles(ParticleTypes.EXPLOSION, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, y + 0.2, z, 40, 0.6, 1.0, 0.6, 0.15);
		level.sendParticles(ParticleTypes.CLOUD, x, pos.getY() + 0.5, z, 20, 0.5, 0.3, 0.5, 0.02);

		if (ArchGolemMod.CONFIG.nauseaTicks > 0) {
			player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, ArchGolemMod.CONFIG.nauseaTicks, 0));
		}

		broadcastSpawnMessage(level, player);

		ArchGolemMod.LOGGER.info("Spawned {} at {} for {}",
				ArchGolemMod.CONFIG.golemName, pos, player.getScoreboardName());
		return true;
	}

	private static void broadcastSpawnMessage(ServerLevel level, ServerPlayer player) {
		String template = ArchGolemMod.CONFIG.spawnMessage;
		if (template == null || template.isBlank()) {
			return;
		}
		String text = template.replace("%player%", player.getScoreboardName());
		Component message = Component.literal(text).withStyle(ChatFormatting.DARK_RED);
		level.getServer().getPlayerList().broadcastSystemMessage(message, false);
	}

	private static void applyScale(IronGolem golem) {
		double scale = ModConfig.clampScale(ArchGolemMod.CONFIG.scale);
		// Prefer the scale attribute when present (1.20.5+ / 26.x)
		var holder = BuiltInRegistries.ATTRIBUTE.get(Identifier.withDefaultNamespace("scale"));
		if (holder.isPresent()) {
			AttributeInstance instance = golem.getAttribute(holder.get());
			if (instance != null) {
				instance.setBaseValue(scale);
				return;
			}
		}
		// Fallback: Attributes.SCALE if mapped as a constant
		try {
			AttributeInstance instance = golem.getAttribute(Attributes.SCALE);
			if (instance != null) {
				instance.setBaseValue(scale);
			}
		} catch (Throwable ignored) {
			ArchGolemMod.LOGGER.warn("Could not apply scale={}", scale);
		}
	}

	private static IronGolem createGolem(ServerLevel level) {
		EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("iron_golem"));
		if (type == null) {
			ArchGolemMod.LOGGER.error("minecraft:iron_golem missing from registry");
			return null;
		}
		var entity = type.create(level, EntitySpawnReason.TRIGGERED);
		if (entity instanceof IronGolem golem) {
			return golem;
		}
		ArchGolemMod.LOGGER.error("iron_golem registry entry is not IronGolem ({})", entity);
		return null;
	}

	private static void applyAttributes(IronGolem golem) {
		var attrs = ArchGolemMod.CONFIG.attributes;
		apply(golem, Attributes.MAX_HEALTH, attrs.get("max_health"));
		AttributeInstance maxHealth = golem.getAttribute(Attributes.MAX_HEALTH);
		if (maxHealth != null) {
			golem.setHealth((float) maxHealth.getValue());
		}
		apply(golem, Attributes.ATTACK_DAMAGE, attrs.get("attack_damage"));
		apply(golem, Attributes.MOVEMENT_SPEED, attrs.get("movement_speed"));
		apply(golem, Attributes.KNOCKBACK_RESISTANCE, attrs.get("knockback_resistance"));
		apply(golem, Attributes.ARMOR, attrs.get("armor"));
		apply(golem, Attributes.STEP_HEIGHT, attrs.get("step_height"));
		applyById(golem, "minecraft:entity_interaction_range", attrs.get("entity_interaction_range"));
		applyById(golem, "minecraft:attack_range", attrs.get("attack_range"));
	}

	private static void apply(IronGolem golem,
			net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
			String spec) {
		if (spec == null) {
			return;
		}
		AttributeInstance instance = golem.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		instance.setBaseValue(ModConfig.resolveAttribute(spec, instance.getBaseValue()));
	}

	private static void applyById(IronGolem golem, String id, String spec) {
		if (spec == null) {
			return;
		}
		var holder = BuiltInRegistries.ATTRIBUTE.get(Identifier.parse(id));
		if (holder.isEmpty()) {
			return;
		}
		AttributeInstance instance = golem.getAttribute(holder.get());
		if (instance == null) {
			return;
		}
		instance.setBaseValue(ModConfig.resolveAttribute(spec, instance.getBaseValue()));
	}

	public static @Nullable BlockPos findSpawnPos(ServerLevel level, BlockPos origin, int radius) {
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		RandomSource random = level.getRandom();

		for (int attempt = 0; attempt < 48; attempt++) {
			int dx = random.nextInt(radius * 2 + 1) - radius;
			int dz = random.nextInt(radius * 2 + 1) - radius;
			int x = origin.getX() + dx;
			int z = origin.getZ() + dz;
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			cursor.set(x, y, z);

			if (!level.canSeeSky(cursor)) {
				continue;
			}
			if (!isStandable(level, cursor)) {
				continue;
			}
			return cursor.immutable();
		}

		cursor.set(origin.getX(),
				level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, origin.getX(), origin.getZ()),
				origin.getZ());
		if (level.canSeeSky(cursor) && isStandable(level, cursor)) {
			return cursor.immutable();
		}
		return null;
	}

	private static boolean isStandable(ServerLevel level, BlockPos feet) {
		BlockState below = level.getBlockState(feet.below());
		if (below.getCollisionShape(level, feet.below()).isEmpty()) {
			return false;
		}
		return level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
				&& level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty();
	}
}

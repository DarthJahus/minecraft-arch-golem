package net.jahus.archgolem.mixin;

import net.jahus.archgolem.GolemSpawner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

@Mixin(IronGolem.class)
public abstract class IronGolemMixin extends AbstractGolem implements NeutralMob {

    @Unique
    private ServerBossEvent archgolem$bar;

    @Unique
    private int archgolem$stuckTicks;

    protected IronGolemMixin(EntityType<? extends AbstractGolem> type, Level level) {
        super(type, level);
    }

    @Unique
    private boolean archgolem$isBoss() {
        return this.entityTags().contains("archgolem");
    }

    @Unique
    private ServerBossEvent archgolem$bar() {
        if (archgolem$bar == null) {
            archgolem$bar = new ServerBossEvent(
                    UUID.randomUUID(),
                    this.getDisplayName(),
                    BossEvent.BossBarColor.WHITE,
                    BossEvent.BossBarOverlay.NOTCHED_10);
        }
        return archgolem$bar;
    }

    @Unique
    private boolean archgolem$canGrief(ServerLevel level) {
        return level.getGameRules().get(GameRules.MOB_GRIEFING);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (archgolem$isBoss()) archgolem$bar().addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        if (archgolem$bar != null) archgolem$bar.removePlayer(player);
    }

    @Inject(method = "aiStep", at = @At("TAIL"))
    private void archgolem$aiStepTail(CallbackInfo ci) {
        if (archgolem$bar != null) {
            archgolem$bar.setProgress(this.getHealth() / this.getMaxHealth());
        }

        if (!archgolem$isBoss() || !(this.level() instanceof ServerLevel level)) {
            return;
        }

        LivingEntity target = this.getTarget();
        if (target == null) {
            archgolem$stuckTicks = 0;
            return;
        }

        if (this.isInWater()) {
            this.getJumpControl().jump();
        }

        boolean stalled = this.distanceToSqr(target) > 9.0
                && (this.getNavigation().isDone() || this.horizontalCollision);
        archgolem$stuckTicks = stalled ? archgolem$stuckTicks + 1 : 0;

        if (stalled && archgolem$stuckTicks % 10 == 0 && archgolem$canGrief(level)) {
            AABB box = this.getBoundingBox().inflate(1.0, 0.0, 1.0);
            for (BlockPos p : BlockPos.betweenClosed(
                    Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ),
                    Mth.floor(box.maxX - 1.0E-4), Mth.floor(box.maxY - 1.0E-4), Mth.floor(box.maxZ - 1.0E-4))) {
                BlockState s = level.getBlockState(p);
                if (!s.isAir() && s.getDestroySpeed(level, p) >= 0 && !s.is(BlockTags.WITHER_IMMUNE)) {
                    level.destroyBlock(p, true, this);
                }
            }
        }

        if (archgolem$stuckTicks > 60) {
            BlockPos pos = GolemSpawner.findSpawnPos(level, target.blockPosition(), 6);
            if (pos != null) {
                this.getNavigation().stop();
                this.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                level.playSound(null, pos, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 1.0F, 0.6F);
            }
            archgolem$stuckTicks = 0;
        }
    }

    @Override
    public void stopBeingAngry() {
        if (archgolem$isBoss() && this.level().getDifficulty() != Difficulty.PEACEFUL) return;
        NeutralMob.super.stopBeingAngry();
    }

    @Override
    protected void dropFromLootTable(ServerLevel level, DamageSource source, boolean playerKilled) {
        if (archgolem$isBoss()) {
            this.dropFromLootTable(
                    level, source, playerKilled,
                    ResourceKey.create(
                            Registries.LOOT_TABLE,
                            Identifier.fromNamespaceAndPath("archgolem", "entities/arch_golem")
                    )
            );
            return;
        }
        super.dropFromLootTable(level, source, playerKilled);
    }
}

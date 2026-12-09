package net.jahus.archgolem.mixin;

import net.jahus.archgolem.ArchGolemMod;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

@Mixin(IronGolem.class)
public abstract class IronGolemMixin extends AbstractGolem implements NeutralMob {

    @Unique
    private static final int ARCHGOLEM$SAMPLE_INTERVAL = 10;

    @Unique
    private static final int ARCHGOLEM$WINDUP_TICKS = 10;

    @Unique
    private ServerBossEvent archgolem$bar;

    @Unique
    private int archgolem$stuckTicks;

    @Unique
    private int archgolem$sampleTicks;

    @Unique
    private Vec3 archgolem$lastPos = Vec3.ZERO;

    @Unique
    private int archgolem$breakWindup;

    @Unique
    private BlockPos archgolem$breakFocus;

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

    /**
     * Active target, or the persistent anger target when the active one was lost
     * (out of range, out of sight): the golem is still angry at that player.
     */
    @Unique
    private LivingEntity archgolem$findTarget(ServerLevel level) {
        LivingEntity target = this.getTarget();
        if (target == null) {
            target = EntityReference.getLivingEntity(this.getPersistentAngerTarget(), level);
        }
        return (target != null && target.isAlive()) ? target : null;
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

        LivingEntity target = archgolem$findTarget(level);
        if (target == null) {
            archgolem$stuckTicks = 0;
            archgolem$sampleTicks = 0;
            archgolem$breakWindup = 0;
            return;
        }

        if (ArchGolemMod.CONFIG.waterJump && this.isInWater()
                && this.getRandom().nextDouble() < ArchGolemMod.CONFIG.waterJumpChance) {
            this.getJumpControl().jump();
        }

        if (archgolem$breakWindup > 0) {
            if (archgolem$breakFocus != null) {
                archgolem$faceBlock(archgolem$breakFocus);
            }
            if (--archgolem$breakWindup == 0) {
                if (ArchGolemMod.CONFIG.breakBlocks && archgolem$canGrief(level)) {
                    archgolem$breakAround(level);
                }
                archgolem$breakFocus = null;
            }
            return;
        }

        if (++archgolem$sampleTicks < ARCHGOLEM$SAMPLE_INTERVAL) {
            return;
        }
        archgolem$sampleTicks = 0;

        boolean far = this.distanceToSqr(target) > 9.0;
        boolean noProgress = this.position().distanceToSqr(archgolem$lastPos) < 0.25;
        archgolem$lastPos = this.position();

        if (!(far && noProgress)) {
            archgolem$stuckTicks = 0;
            return;
        }
        archgolem$stuckTicks += ARCHGOLEM$SAMPLE_INTERVAL;

        if (ArchGolemMod.CONFIG.teleport && archgolem$stuckTicks >= ArchGolemMod.CONFIG.teleportAfterTicks) {
            Vec3 spot = archgolem$findTeleportSpot(level, target);
            if (spot != null) {
                archgolem$teleportTo(level, spot);
                archgolem$stuckTicks = 0;
                archgolem$breakWindup = 0;
                archgolem$breakFocus = null;
                return;
            }
        }

        if (ArchGolemMod.CONFIG.breakBlocks && archgolem$canGrief(level)) {
            BlockPos focus = archgolem$findBreakable(level);
            if (focus != null) {
                archgolem$breakFocus = focus;
                archgolem$breakWindup = ARCHGOLEM$WINDUP_TICKS;
            }
        }
    }

    @Unique
    private BlockPos archgolem$findBreakable(ServerLevel level) {
        AABB box = this.getBoundingBox().inflate(1.0, 0.0, 1.0);
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(
                Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ),
                Mth.floor(box.maxX - 1.0E-4), Mth.floor(box.maxY - 1.0E-4), Mth.floor(box.maxZ - 1.0E-4))) {
            BlockState s = level.getBlockState(p);
            if (s.isAir() || s.getDestroySpeed(level, p) < 0 || s.is(BlockTags.WITHER_IMMUNE)) continue;
            double d = p.distToCenterSqr(this.getX(), this.getEyeY(), this.getZ());
            if (d < bestDist) {
                bestDist = d;
                best = p.immutable();
            }
        }
        return best;
    }

    @Unique
    private void archgolem$faceBlock(BlockPos pos) {
        this.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(pos));
        this.setYHeadRot(this.getYRot());
        this.setYBodyRot(this.getYRot());
    }

    @Unique
    private void archgolem$breakAround(ServerLevel level) {
        AABB box = this.getBoundingBox().inflate(1.0, 0.0, 1.0);
        for (BlockPos p : BlockPos.betweenClosed(
                Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ),
                Mth.floor(box.maxX - 1.0E-4), Mth.floor(box.maxY - 1.0E-4), Mth.floor(box.maxZ - 1.0E-4))) {
            BlockState s = level.getBlockState(p);
            if (!s.isAir() && s.getDestroySpeed(level, p) >= 0 && !s.is(BlockTags.WITHER_IMMUNE)) {
                level.destroyBlock(p, true, this);
            }
        }
        level.broadcastEntityEvent(this, (byte) 4);
    }

    /**
     * Finds a free spot 3-7 blocks around the target. Unlike the spawn logic this does not
     * require sky access, so it works in caves and under roofs. The golem's real (scaled)
     * bounding box must fit without collision and without liquid.
     */
    @Unique
    private Vec3 archgolem$findTeleportSpot(ServerLevel level, LivingEntity target) {
        RandomSource random = level.getRandom();
        int baseY = target.blockPosition().getY();

        for (int attempt = 0; attempt < 40; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double dist = 3.0 + random.nextDouble() * 4.0;
            int x = Mth.floor(target.getX() + Math.cos(angle) * dist);
            int z = Mth.floor(target.getZ() + Math.sin(angle) * dist);

            for (int y = baseY + 3; y >= baseY - 4; y--) {
                BlockPos feet = new BlockPos(x, y, z);
                BlockPos below = feet.below();
                if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) {
                    continue;
                }
                Vec3 spot = new Vec3(x + 0.5, y, z + 0.5);
                AABB box = this.getBoundingBox().move(spot.subtract(this.position()));
                if (level.noCollision(this, box) && !level.containsAnyLiquid(box)) {
                    return spot;
                }
            }
        }
        return null;
    }

    @Unique
    private void archgolem$teleportTo(ServerLevel level, Vec3 spot) {
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.TRIDENT_THUNDER, SoundSource.HOSTILE, 1.5F, 0.7F);
        level.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.5, this.getZ(),
                40, 0.5, 1.0, 0.5, 0.1);

        this.getNavigation().stop();
        this.setPos(spot.x, spot.y, spot.z);
        this.setDeltaMovement(Vec3.ZERO);
        this.resetFallDistance();

        level.playSound(null, spot.x, spot.y, spot.z, SoundEvents.TRIDENT_THUNDER, SoundSource.HOSTILE, 1.5F, 0.7F);
        level.sendParticles(ParticleTypes.PORTAL, spot.x, spot.y + 1.5, spot.z, 40, 0.5, 1.0, 0.5, 0.1);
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

package net.jahus.archgolem.mixin;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.Difficulty;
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
    private void archgolem$updateBar(CallbackInfo ci) {
        if (archgolem$bar != null) {
            archgolem$bar.setProgress(this.getHealth() / this.getMaxHealth());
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
package vao211.somethingsaddons.util;

import net.minecraft.entity.EntityStatuses;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ShieldItem;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import vao211.somethingsaddons.config.SomethingsAddonsConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;

public final class BossStrongAttackHelper {
    private BossStrongAttackHelper() {}

    public enum StrongAttackEffect {
        SHIELD_BREAKER(() -> SomethingsAddonsConfig.shieldBreakerWeight),
        STUN(() -> SomethingsAddonsConfig.stunWeight),
        KNOCKBACK(() -> SomethingsAddonsConfig.knockbackWeight),
        ARMOR_BREAKER(() -> SomethingsAddonsConfig.armorBreakerWeight),
        WEAKNESS(() -> SomethingsAddonsConfig.weaknessWeight),
        EXHAUSTED(() -> SomethingsAddonsConfig.exhaustedWeight),
        STRONG_FORCE(() -> SomethingsAddonsConfig.strongForceWeight);

        private final IntSupplier weightSupplier;

        StrongAttackEffect(IntSupplier weightSupplier) {
            this.weightSupplier = weightSupplier;
        }

        public int getWeight() {
            return Math.max(0, this.weightSupplier.getAsInt());
        }
    }

    public static float rollAndApplyStrongAttack(ServerPlayerEntity player, LivingEntity boss, DamageSource source, float amount) {
        if (!SomethingsAddonsConfig.enableBossStrongAttack || player == null || boss == null || source == null) {
            return amount;
        }
        if (boss.getMaxHealth() < SomethingsAddonsConfig.minHpForStrongAttack) {
            return amount;
        }

        Random random = player.getRandom();
        if (random == null || random.nextDouble() >= SomethingsAddonsConfig.strongAttackChance) {
            return amount;
        }

        List<StrongAttackEffect> pool = new ArrayList<>();
        for (StrongAttackEffect effect : StrongAttackEffect.values()) {
            if (effect.getWeight() > 0) {
                pool.add(effect);
            }
        }
        if (pool.isEmpty()) {
            return amount;
        }

        int minEffects = Math.max(1, SomethingsAddonsConfig.minStrongAttackEffect);
        int maxEffects = Math.max(minEffects, SomethingsAddonsConfig.maxStrongAttackEffect);
        int targetCount = minEffects + random.nextInt(maxEffects - minEffects + 1);
        targetCount = Math.min(targetCount, pool.size());

        List<StrongAttackEffect> chosen = new ArrayList<>(targetCount);
        for (int i = 0; i < targetCount; i++) {
            int totalWeight = 0;
            for (StrongAttackEffect effect : pool) {
                totalWeight += effect.getWeight();
            }
            if (totalWeight <= 0) break;

            int roll = random.nextInt(totalWeight);
            int cumulative = 0;
            StrongAttackEffect picked = pool.get(0);
            for (StrongAttackEffect effect : pool) {
                cumulative += effect.getWeight();
                if (roll < cumulative) {
                    picked = effect;
                    break;
                }
            }
            chosen.add(picked);
            pool.remove(picked);
        }

        float resultDamage = amount;
        for (StrongAttackEffect effect : chosen) {
            switch (effect) {
                case SHIELD_BREAKER -> applyShieldBreaker(player, source, random);
                case STUN -> applyStun(player, random);
                case KNOCKBACK -> applyKnockback(player, boss);
                case ARMOR_BREAKER -> applyArmorBreaker(player, random);
                case WEAKNESS -> applyWeakness(player, random);
                case EXHAUSTED -> applyExhausted(player, random);
                case STRONG_FORCE -> {
                    resultDamage *= 2.0f;
                    applyStrongForce(player, random);
                }
            }
        }

        return resultDamage;
    }

    private static void applyShieldBreaker(ServerPlayerEntity player, DamageSource source, Random random) {
        if (!player.isBlocking() || !player.blockedByShield(source)) {
            return;
        }

        ItemStack activeItem = player.getActiveItem();
        if (activeItem == null || activeItem.isEmpty() || !(activeItem.getItem() instanceof ShieldItem)) {
            return;
        }

        if (activeItem.isDamageable()) {
            int durabilityLoss = Math.max(1, Math.round(activeItem.getMaxDamage() * 0.05f));
            EquipmentSlot slot = player.getActiveHand() == Hand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
            activeItem.damage(durabilityLoss, player, slot);
        }

        int disableTicks = (5 + random.nextInt(16)) * 20; // 5-20s
        if (player.getItemCooldownManager() != null) {
            player.getItemCooldownManager().set(Items.SHIELD, disableTicks);
        }
        player.clearActiveItem();
        if (player.getWorld() != null) {
            player.getWorld().sendEntityStatus(player, EntityStatuses.BREAK_SHIELD);
        }
    }

    private static void applyStun(ServerPlayerEntity player, Random random) {
        if (player == null || random == null) return;
        int stunTicks = (2 + random.nextInt(4)) * 20; // 2-5s
        if (player instanceof CombatDebuffAccessor debuff) {
            debuff.somethingsaddons$setStunTicks(Math.max(debuff.somethingsaddons$getStunTicks(), stunTicks));
        }
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, stunTicks, 10, false, true, true));
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.MINING_FATIGUE, stunTicks, 10, false, true, true));
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.JUMP_BOOST, stunTicks, 128, false, false, false));
    }

    private static void applyKnockback(ServerPlayerEntity player, LivingEntity boss) {
        double dx = boss.getX() - player.getX();
        double dz = boss.getZ() - player.getZ();
        if (dx == 0.0 && dz == 0.0) {
            dx = player.getRandom().nextDouble() - 0.5;
            dz = player.getRandom().nextDouble() - 0.5;
        }
        player.takeKnockback(1.4, dx, dz);
        player.velocityModified = true;
    }

    private static void applyArmorBreaker(ServerPlayerEntity player, Random random) {
        EquipmentSlot[] armorSlots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (EquipmentSlot slot : armorSlots) {
            ItemStack armor = player.getEquippedStack(slot);
            if (armor != null && !armor.isEmpty() && armor.isDamageable()) {
                int durabilityLoss = Math.max(1, Math.round(armor.getMaxDamage() * 0.05f));
                armor.damage(durabilityLoss, player, slot);
            }
        }

        int breakTicks = (5 + random.nextInt(6)) * 20; // 5-10s
        if (player instanceof CombatDebuffAccessor debuff) {
            debuff.somethingsaddons$setArmorBreakTicks(Math.max(debuff.somethingsaddons$getArmorBreakTicks(), breakTicks));
        }
    }

    private static void applyWeakness(ServerPlayerEntity player, Random random) {
        int ticks = (3 + random.nextInt(5)) * 20; // 3-7s
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, ticks, 1));
    }

    private static void applyExhausted(ServerPlayerEntity player, Random random) {
        int ticks = (3 + random.nextInt(5)) * 20; // 3-7s
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.MINING_FATIGUE, ticks, 1));
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, ticks, 1));
    }

    private static void applyStrongForce(ServerPlayerEntity player, Random random) {
        if (player.getWorld() instanceof ServerWorld serverWorld) {
            serverWorld.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, player.getX(), player.getY() + 0.5, player.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
            serverWorld.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 1.0f, 1.0f);
        }

        // Upward velocity for ~4 to 6 blocks height
        double launchY = 0.79 + random.nextDouble() * 0.21;
        Vec3d currentVel = player.getVelocity();
        double vx = currentVel != null ? currentVel.x : 0.0;
        double vy = currentVel != null ? Math.max(currentVel.y, launchY) : launchY;
        double vz = currentVel != null ? currentVel.z : 0.0;
        player.setVelocity(vx, vy, vz);
        player.velocityModified = true;
    }
}

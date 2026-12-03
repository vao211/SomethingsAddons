package vao211.somethingsaddons.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vao211.somethingsaddons.config.SomethingsAddonsConfig;
import vao211.somethingsaddons.util.BossStrongAttackHelper;
import vao211.somethingsaddons.util.CombatDebuffAccessor;

@Mixin(LivingEntity.class)
public abstract class CombatMechanicsMixin implements CombatDebuffAccessor {

    @Unique
    private int somethingsaddons$stunTicks = 0;

    @Unique
    private int somethingsaddons$armorBreakTicks = 0;

    @Override
    public int somethingsaddons$getStunTicks() {
        return this.somethingsaddons$stunTicks;
    }

    @Override
    public void somethingsaddons$setStunTicks(int ticks) {
        this.somethingsaddons$stunTicks = Math.max(0, ticks);
    }

    @Override
    public int somethingsaddons$getArmorBreakTicks() {
        return this.somethingsaddons$armorBreakTicks;
    }

    @Override
    public void somethingsaddons$setArmorBreakTicks(int ticks) {
        this.somethingsaddons$armorBreakTicks = Math.max(0, ticks);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void somethingsaddons$tickCombatDebuffs(CallbackInfo ci) {
        if (this.somethingsaddons$stunTicks > 0) {
            this.somethingsaddons$stunTicks--;
        }
        if (this.somethingsaddons$armorBreakTicks > 0) {
            this.somethingsaddons$armorBreakTicks--;
        }
    }

    @Inject(method = "getAttributeValue", at = @At("RETURN"), cancellable = true)
    private void somethingsaddons$applyCombatDebuffAttributes(RegistryEntry<?> attribute, CallbackInfoReturnable<Double> cir) {
        if (attribute == null) return;

        if (this.somethingsaddons$armorBreakTicks > 0 &&
                (attribute.equals(EntityAttributes.GENERIC_ARMOR) || attribute.equals(EntityAttributes.GENERIC_ARMOR_TOUGHNESS))) {
            cir.setReturnValue(Math.max(0.0, cir.getReturnValue() * 0.65));
        } else if (this.somethingsaddons$stunTicks > 0 && attribute.equals(EntityAttributes.GENERIC_MOVEMENT_SPEED)) {
            cir.setReturnValue(0.0);
        }
    }

    @Inject(method = "damage", at = @At("HEAD"), cancellable = true)
    private void somethingsaddons$cancelStunnedAttack(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (source != null && source.getAttacker() instanceof CombatDebuffAccessor debuff && debuff.somethingsaddons$getStunTicks() > 0) {
            cir.setReturnValue(false);
        }
    }

    @ModifyVariable(method = "damage", at = @At("HEAD"), argsOnly = true)
    private float somethingsaddons$modifyCombatDamage(float amount, DamageSource source) {
        LivingEntity target = (LivingEntity) (Object) this;
        if (target.getWorld() == null || target.getWorld().isClient() || source == null || amount <= 0.0f) {
            return amount;
        }

        // New Attack Speed mechanic: > 1.6 attack speed gives 50% chance for normal melee hits to scale by 1.6 / attackSpeed
        if (SomethingsAddonsConfig.enableNewAttackSpeedMechanic
                && source.isOf(DamageTypes.PLAYER_ATTACK)
                && source.getAttacker() instanceof PlayerEntity attacker) {
            double attackSpeed = attacker.getAttributeValue(EntityAttributes.GENERIC_ATTACK_SPEED);
            if (attackSpeed > 1.6 && attacker.getRandom() != null && attacker.getRandom().nextFloat() < 0.5f) {
                amount = (float) (amount * 1.6 / attackSpeed);
            }
        }

        // Boss Strong Attack mechanic
        if (SomethingsAddonsConfig.enableBossStrongAttack
                && target instanceof ServerPlayerEntity player
                && !player.isDead()
                && !player.isCreative()
                && !player.isInvulnerableTo(source)
                && source.getAttacker() instanceof LivingEntity boss) {
            amount = BossStrongAttackHelper.rollAndApplyStrongAttack(player, boss, source, amount);
        }

        return amount;
    }
}

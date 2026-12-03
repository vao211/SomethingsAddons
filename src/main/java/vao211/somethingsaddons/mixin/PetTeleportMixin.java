package vao211.somethingsaddons.mixin;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vao211.somethingsaddons.config.SomethingsAddonsConfig;
import vao211.somethingsaddons.util.PetTeleportHelper;
import java.util.UUID;

@Mixin(MobEntity.class)
public abstract class PetTeleportMixin extends LivingEntity {

    protected PetTeleportMixin(EntityType<? extends LivingEntity> entityType, World world) {
        super(entityType, world);
    }

    @Unique
    private int somethingsaddons$lostTimer = 0;

    @Inject(method = "mobTick", at = @At("HEAD"))
    private void somethingsaddons$checkLostPet(CallbackInfo ci) {
        if (!SomethingsAddonsConfig.enablePetReturnToSpawn) return;

        MobEntity pet = (MobEntity) (Object) this;
        if (pet.getWorld().isClient() || pet.age % 20 != 0) return; // 1 per sec

        UUID ownerUuid = PetTeleportHelper.getActiveTamedOwnerUuid(pet);
        if (ownerUuid == null) {
            this.somethingsaddons$lostTimer = 0;
            return;
        }

        MinecraftServer server = pet.getServer();
        if (server == null) return;

        ServerPlayerEntity owner = server.getPlayerManager().getPlayer(ownerUuid);
        if (PetTeleportHelper.isPetLost(pet, owner)) {
            this.somethingsaddons$lostTimer++;
            if (this.somethingsaddons$lostTimer >= SomethingsAddonsConfig.petReturnLostTimer) {
                this.somethingsaddons$lostTimer = 0;
                PetTeleportHelper.teleportToOwnerSpawn(pet, server, owner);
            }
        } else {
            this.somethingsaddons$lostTimer = 0;
        }
    }
}
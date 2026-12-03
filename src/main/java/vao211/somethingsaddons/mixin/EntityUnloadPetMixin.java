package vao211.somethingsaddons.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vao211.somethingsaddons.config.SomethingsAddonsConfig;
import vao211.somethingsaddons.util.PetTeleportHelper;

import java.util.UUID;

@Mixin(Entity.class)
public abstract class EntityUnloadPetMixin {

    @Inject(method = "setRemoved", at = @At("HEAD"), cancellable = true)
    private void somethingsaddons$teleportOnChunkUnload(Entity.RemovalReason reason, CallbackInfo ci) {
        if (reason != Entity.RemovalReason.UNLOADED_TO_CHUNK) return;
        if (!SomethingsAddonsConfig.enablePetReturnToSpawn) return;
        if (!((Object) this instanceof MobEntity pet)) return;
        if (pet.getWorld().isClient()) return;

        MinecraftServer server = pet.getServer();
        if (server == null || !server.isRunning()) return;

        UUID ownerUuid = PetTeleportHelper.getActiveTamedOwnerUuid(pet);
        if (ownerUuid == null) return;

        ServerPlayerEntity owner = server.getPlayerManager().getPlayer(ownerUuid);
        if (!PetTeleportHelper.isPetLost(pet, owner)) return;

        PetTeleportHelper.teleportToOwnerSpawn(pet, server, owner);
        ci.cancel();
    }
}

package vao211.somethingsaddons.util;

import net.minecraft.entity.Tameable;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import vao211.somethingsaddons.config.SomethingsAddonsConfig;

import java.util.Collections;
import java.util.UUID;

public final class PetTeleportHelper {
    private PetTeleportHelper() {}

    /**
     * Returns the owner UUID if {@code pet} is a tamed, non-sitting {@link Tameable} mob; otherwise {@code null}.
     */
    public static UUID getActiveTamedOwnerUuid(MobEntity pet) {
        if (!(pet instanceof Tameable tameable)) return null;

        UUID ownerUuid = tameable.getOwnerUuid();
        if (ownerUuid == null) return null;

        if (pet instanceof TameableEntity tameableEntity) {
            if (!tameableEntity.isTamed() || tameableEntity.isSitting()) return null;
        } else if (pet instanceof AbstractHorseEntity horse && !horse.isTame()) {
            return null;
        }

        return ownerUuid;
    }

    public static boolean isPetLost(MobEntity pet, ServerPlayerEntity owner) {
        if (owner == null) return true;
        double radius = SomethingsAddonsConfig.petLostRadius;
        return owner.getWorld() != pet.getWorld() || pet.squaredDistanceTo(owner) > (radius * radius);
    }

    public static void teleportToOwnerSpawn(MobEntity pet, MinecraftServer server, ServerPlayerEntity owner) {
        ServerWorld targetWorld = null;
        BlockPos targetPos = null;

        if (owner != null) {
            targetPos = owner.getSpawnPointPosition();
            if (targetPos != null) {
                targetWorld = server.getWorld(owner.getSpawnPointDimension());
            }
        }

        if (targetPos == null || targetWorld == null) {
            targetWorld = server.getWorld(World.OVERWORLD);
            if (targetWorld != null) {
                targetPos = targetWorld.getSpawnPos();
            }
        }

        if (targetWorld != null && targetPos != null) {
            pet.teleport(targetWorld, targetPos.getX() + 0.5, targetPos.getY() + 1.0, targetPos.getZ() + 0.5, Collections.emptySet(), pet.getYaw(), pet.getPitch());
            pet.setVelocity(0, 0, 0);
            pet.fallDistance = 0.0f;
        }
    }
}

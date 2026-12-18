package com.fabriccolonies.api;

import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonistJob;
import com.fabriccolonies.entity.ColonistEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Pure Java extension hook API for standalone Fabric Colonies.
 * Addon mods (such as MCA Origins Colonies) can register listeners here without
 * requiring any mixins or adding any hard dependencies to Fabric Colonies itself.
 */
public final class ColonyIntegrationApi {
    private ColonyIntegrationApi() {}

    public interface ColonyHook {
        /** Called right after a new ColonistEntity is recruited into a colony. */
        default void onColonistRecruited(ServerLevel world, ColonyData colony, ColonistEntity colonist) {}

        /** Called every 20 ticks on server for each living ColonistEntity. */
        default void onColonistTick(ServerLevel world, ColonistEntity colonist) {}

        /** Return true to cancel incoming damage (e.g. fire immunity for Blazeborn colonists). */
        default boolean shouldCancelColonistDamage(ColonistEntity colonist, DamageSource source, float amount) {
            return false;
        }

        /** Called when a Guard colonist hits a target entity (e.g. Blazeborn igniting enemies). */
        default void onColonistAttack(ColonistEntity colonist, LivingEntity target) {}

        /** Multiplier for work interval cooldown (< 1.0 = faster, e.g. 0.65 = 35% faster). */
        default float getWorkSpeedMultiplier(ColonistEntity colonist, ColonistJob job) {
            return 1.0f;
        }

        /** Extra yield bonus count (0, 1, 2...) for resource gathering jobs. */
        default int getBonusYield(ServerLevel world, ColonistEntity colonist, ColonistJob job) {
            return 0;
        }

        /** Return true if the colonist prefers working at night (e.g. Phantom). */
        default boolean worksAtNight(ColonistEntity colonist) {
            return false;
        }

        /** Return true if the colonist can teleport to work targets (e.g. Enderian). */
        default boolean canTeleportToWork(ColonistEntity colonist, BlockPos targetPos) {
            return false;
        }

        /** Return true if a hut's assigned worker UUID belongs to an external entity (e.g. an MCA Villager). */
        default boolean isValidExternalWorker(ServerLevel world, ColonyData colony, UUID workerUuid) {
            Entity e = world.getEntity(workerUuid);
            return e != null && e.isAlive();
        }
    }

    private static final List<ColonyHook> HOOKS = new CopyOnWriteArrayList<>();

    public static void registerHook(ColonyHook hook) {
        if (hook != null && !HOOKS.contains(hook)) {
            HOOKS.add(hook);
        }
    }

    public static List<ColonyHook> getHooks() {
        return HOOKS;
    }

    public static void fireColonistRecruited(ServerLevel world, ColonyData colony, ColonistEntity colonist) {
        for (ColonyHook hook : HOOKS) {
            hook.onColonistRecruited(world, colony, colonist);
        }
    }

    public static void fireColonistTick(ServerLevel world, ColonistEntity colonist) {
        for (ColonyHook hook : HOOKS) {
            hook.onColonistTick(world, colonist);
        }
    }

    public static boolean shouldCancelDamage(ColonistEntity colonist, DamageSource source, float amount) {
        for (ColonyHook hook : HOOKS) {
            if (hook.shouldCancelColonistDamage(colonist, source, amount)) {
                return true;
            }
        }
        return false;
    }

    public static void fireColonistAttack(ColonistEntity colonist, LivingEntity target) {
        for (ColonyHook hook : HOOKS) {
            hook.onColonistAttack(colonist, target);
        }
    }

    public static float getWorkSpeedMultiplier(ColonistEntity colonist, ColonistJob job) {
        float mult = 1.0f;
        for (ColonyHook hook : HOOKS) {
            mult *= hook.getWorkSpeedMultiplier(colonist, job);
        }
        return Math.max(0.25f, Math.min(2.0f, mult));
    }

    public static int getBonusYield(ServerLevel world, ColonistEntity colonist, ColonistJob job) {
        int bonus = 0;
        for (ColonyHook hook : HOOKS) {
            bonus += hook.getBonusYield(world, colonist, job);
        }
        return Math.max(0, bonus);
    }

    public static boolean worksAtNight(ColonistEntity colonist) {
        for (ColonyHook hook : HOOKS) {
            if (hook.worksAtNight(colonist)) {
                return true;
            }
        }
        return false;
    }

    public static boolean canTeleportToWork(ColonistEntity colonist, BlockPos targetPos) {
        for (ColonyHook hook : HOOKS) {
            if (hook.canTeleportToWork(colonist, targetPos)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isExternalWorkerValid(ServerLevel world, ColonyData colony, UUID workerUuid) {
        for (ColonyHook hook : HOOKS) {
            if (hook.isValidExternalWorker(world, colony, workerUuid)) {
                return true;
            }
        }
        return false;
    }
}

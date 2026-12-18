package com.fabriccolonies.entity.ai;

import com.fabriccolonies.block.HutBlockEntity;
import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.ColonistJob;
import com.fabriccolonies.colony.HutRecord;
import com.fabriccolonies.entity.ColonistEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

public class GuardPatrolGoal extends Goal {
    private final ColonistEntity colonist;
    private int patrolCooldown = 0;

    public GuardPatrolGoal(ColonistEntity colonist) {
        this.colonist = colonist;
        this.setControls(EnumSet.of(Control.MOVE));
    }

    @Override
    public boolean canStart() {
        return colonist.getJob() == ColonistJob.GUARD
                && colonist.getTarget() == null
                && colonist.getWorld() instanceof ServerWorld;
    }

    @Override
    public boolean shouldContinue() {
        return canStart();
    }

    @Override
    public void tick() {
        if (patrolCooldown > 0) {
            patrolCooldown--;
            return;
        }
        patrolCooldown = 20;

        BlockPos rally = colonist.getRallyPos();
        if (rally != null) {
            colonist.setActivityKey("status.fabriccolonies.patrolling");
            if (colonist.getBlockPos().getSquaredDistance(rally) > 16.0) {
                colonist.getNavigation().startMovingTo(rally.getX() + 0.5, rally.getY(), rally.getZ() + 0.5, 1.15);
            }
            return;
        }

        if (!(colonist.getWorld() instanceof ServerWorld sw)) return;
        ColonyData colony = ColonyManager.get(sw).getColony(colonist.getColonyId());

        // 0) Deposit collected mob loot into Guard Tower chest when bag has >= 4 loot stacks (or nearly full)
        BlockPos towerPos = colonist.getWorkHutPos();
        if (towerPos != null && shouldGuardDepositLoot()) {
            colonist.setActivityKey("status.fabriccolonies.depositing");
            if (colonist.getBlockPos().getSquaredDistance(towerPos) > 25.0) {
                HutRecord towerRec = colony != null ? colony.getHut(towerPos) : null;
                BlockPos door = towerRec != null ? towerRec.getFrontPos(2) : towerPos;
                colonist.getNavigation().startMovingTo(door.getX() + 0.5, door.getY(), door.getZ() + 0.5, 1.05);
                return;
            }
            if (sw.getBlockEntity(towerPos) instanceof HutBlockEntity towerBe) {
                int moved = colonist.depositLootToHut(towerBe, st -> false);
                if (moved > 0) {
                    colonist.swingHand(Hand.MAIN_HAND);
                    sw.playSound(null, towerPos, SoundEvents.BLOCK_BARREL_CLOSE, SoundCategory.BLOCKS, 0.5f, 1.0f);
                }
            }
            return;
        }

        // 1) Individual per-Guard assignment (e.g., "Guard Elif -> protect Miner Zeynep" or "Guard Emre -> protect Lumberjack")
        UUID protectUuid = colonist.getProtectTargetUuid();
        if (protectUuid != null) {
            Entity e = sw.getEntity(protectUuid);
            if (e instanceof ColonistEntity vip && vip.isAlive()) {
                escortColonist(sw, vip);
                return;
            } else if (e != null && !e.isAlive()) {
                // Protected colonist died -> automatically revert to default Patrol
                colonist.setProtectTargetUuid(null);
            }
        }

        // 2) Fallback: legacy tower-level escort flag if enabled
        BlockPos anchor = colonist.getWorkHutPos();
        if (colony != null && anchor != null) {
            HutRecord guardHut = colony.getHut(anchor);
            if (guardHut != null && guardHut.isEscortMiner()) {
                ColonistEntity miner = findActiveMiner(sw, colony);
                if (miner != null) {
                    escortColonist(sw, miner);
                    return;
                }
            }
        }

        // 3) Default mode: Colony Patrol
        patrolCooldown = 55;
        colonist.setActivityKey("status.fabriccolonies.patrolling");

        if (colony != null && !colony.getHuts().isEmpty() && colonist.getRandom().nextFloat() < 0.65f) {
            List<HutRecord> huts = new ArrayList<>(colony.getHuts().values());
            HutRecord pick = huts.get(colonist.getRandom().nextInt(huts.size()));
            BlockPos front = pick.getFrontPos(4);
            BlockPos top = sw.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, front);
            colonist.getNavigation().startMovingTo(top.getX() + 0.5, top.getY(), top.getZ() + 0.5, 0.95);
            return;
        }

        if (anchor == null && colony != null) {
            anchor = colony.getTownHallPos();
        }
        if (anchor == null) return;

        int dx = colonist.getRandom().nextBetween(-14, 14);
        int dz = colonist.getRandom().nextBetween(-14, 14);
        BlockPos target = sw.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, anchor.add(dx, 0, dz));
        colonist.getNavigation().startMovingTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 0.9);
    }

    private boolean shouldGuardDepositLoot() {
        if (colonist.isBackpackNearlyFull()) return true;
        int lootSlots = 0;
        var bag = colonist.getBackpack();
        for (int i = 0; i < bag.size(); i++) {
            var st = bag.getStack(i);
            if (!st.isEmpty() && !ColonistEntity.isReadyToEatMeal(st)) {
                lootSlots++;
            }
        }
        // If escorting a worker, only return when bag has >= 8 loot stacks; when patrolling, deposit at >= 4 stacks!
        int threshold = colonist.getProtectTargetUuid() != null ? 8 : 4;
        return lootSlots >= threshold;
    }

    private void escortColonist(ServerWorld sw, ColonistEntity vip) {
        colonist.setActivityKey("status.fabriccolonies.escorting");
        List<HostileEntity> threats = sw.getEntitiesByClass(
                HostileEntity.class,
                vip.getBoundingBox().expand(12.0, 5.0, 12.0),
                m -> m.isAlive() && !(m instanceof CreeperEntity) && !(m instanceof EndermanEntity)
        );
        if (!threats.isEmpty()) {
            colonist.setTarget(threats.get(0));
            return;
        }
        double distSq = colonist.getBlockPos().getSquaredDistance(vip.getBlockPos());
        if (distSq > 10.0) {
            colonist.getNavigation().startMovingTo(vip, 1.15);
        }
    }

    private static ColonistEntity findActiveMiner(ServerWorld sw, ColonyData colony) {
        for (UUID uuid : colony.getColonistUuids()) {
            Entity e = sw.getEntity(uuid);
            if (e instanceof ColonistEntity c && c.isAlive() && c.getJob() == ColonistJob.MINER) {
                return c;
            }
        }
        return null;
    }
}

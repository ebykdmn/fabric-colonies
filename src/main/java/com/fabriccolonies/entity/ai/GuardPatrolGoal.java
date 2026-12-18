package com.fabriccolonies.entity.ai;

import com.fabriccolonies.block.HutBlockEntity;
import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.ColonistJob;
import com.fabriccolonies.colony.HutRecord;
import com.fabriccolonies.entity.ColonistEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

public class GuardPatrolGoal extends Goal {
    private final ColonistEntity colonist;
    private int patrolCooldown = 0;

    public GuardPatrolGoal(ColonistEntity colonist) {
        this.colonist = colonist;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return colonist.getJob() == ColonistJob.GUARD
                && colonist.getTarget() == null
                && colonist.level() instanceof ServerLevel;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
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
            if (colonist.blockPosition().distSqr(rally) > 16.0) {
                colonist.getNavigation().moveTo(rally.getX() + 0.5, rally.getY(), rally.getZ() + 0.5, 1.15);
            }
            return;
        }

        if (!(colonist.level() instanceof ServerLevel sw)) return;
        ColonyData colony = ColonyManager.get(sw).getColony(colonist.getColonyId());

        // 0) Deposit collected mob loot into Guard Tower chest when bag has >= 4 loot stacks (or nearly full)
        BlockPos towerPos = colonist.getWorkHutPos();
        if (towerPos != null && shouldGuardDepositLoot()) {
            colonist.setActivityKey("status.fabriccolonies.depositing");
            if (colonist.blockPosition().distSqr(towerPos) > 25.0) {
                HutRecord towerRec = colony != null ? colony.getHut(towerPos) : null;
                BlockPos door = towerRec != null ? towerRec.getFrontPos(2) : towerPos;
                colonist.getNavigation().moveTo(door.getX() + 0.5, door.getY(), door.getZ() + 0.5, 1.05);
                return;
            }
            if (sw.getBlockEntity(towerPos) instanceof HutBlockEntity towerBe) {
                int moved = colonist.depositLootToHut(towerBe, st -> false);
                if (moved > 0) {
                    colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                    sw.playSound(null, towerPos, SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.5f, 1.0f);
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
            BlockPos top = sw.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, front);
            colonist.getNavigation().moveTo(top.getX() + 0.5, top.getY(), top.getZ() + 0.5, 0.95);
            return;
        }

        if (anchor == null && colony != null) {
            anchor = colony.getTownHallPos();
        }
        if (anchor == null) return;

        int dx = colonist.getRandom().nextIntBetweenInclusive(-14, 14);
        int dz = colonist.getRandom().nextIntBetweenInclusive(-14, 14);
        BlockPos target = sw.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, anchor.offset(dx, 0, dz));
        colonist.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 0.9);
    }

    private boolean shouldGuardDepositLoot() {
        if (colonist.isBackpackNearlyFull()) return true;
        int lootSlots = 0;
        var bag = colonist.getBackpack();
        for (int i = 0; i < bag.getContainerSize(); i++) {
            var st = bag.getItem(i);
            if (!st.isEmpty() && !ColonistEntity.isReadyToEatMeal(st)) {
                lootSlots++;
            }
        }
        // If escorting a worker, only return when bag has >= 8 loot stacks; when patrolling, deposit at >= 4 stacks!
        int threshold = colonist.getProtectTargetUuid() != null ? 8 : 4;
        return lootSlots >= threshold;
    }

    private void escortColonist(ServerLevel sw, ColonistEntity vip) {
        colonist.setActivityKey("status.fabriccolonies.escorting");
        List<Monster> threats = sw.getEntitiesOfClass(
                Monster.class,
                vip.getBoundingBox().inflate(12.0, 5.0, 12.0),
                m -> m.isAlive() && !(m instanceof Creeper) && !(m instanceof Enderman)
        );
        if (!threats.isEmpty()) {
            colonist.setTarget(threats.get(0));
            return;
        }
        double distSq = colonist.blockPosition().distSqr(vip.blockPosition());
        if (distSq > 10.0) {
            colonist.getNavigation().moveTo(vip, 1.15);
        }
    }

    private static ColonistEntity findActiveMiner(ServerLevel sw, ColonyData colony) {
        for (UUID uuid : colony.getColonistUuids()) {
            Entity e = sw.getEntity(uuid);
            if (e instanceof ColonistEntity c && c.isAlive() && c.getJob() == ColonistJob.MINER) {
                return c;
            }
        }
        return null;
    }
}

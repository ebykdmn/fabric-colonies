package com.fabriccolonies.entity.ai;

import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.ColonistJob;
import com.fabriccolonies.entity.ColonistEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.EnumSet;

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
        patrolCooldown = 60;

        BlockPos rally = colonist.getRallyPos();
        if (rally != null) {
            if (colonist.getBlockPos().getSquaredDistance(rally) > 16.0) {
                colonist.getNavigation().startMovingTo(rally.getX() + 0.5, rally.getY(), rally.getZ() + 0.5, 1.15);
            }
            return;
        }

        BlockPos anchor = colonist.getWorkHutPos();
        if (anchor == null && colonist.getWorld() instanceof ServerWorld sw) {
            ColonyData colony = ColonyManager.get(sw).getColony(colonist.getColonyId());
            if (colony != null) {
                anchor = colony.getTownHallPos();
            }
        }
        if (anchor == null) return;

        // Patrol around guard tower within 14 blocks
        int dx = colonist.getRandom().nextBetween(-14, 14);
        int dz = colonist.getRandom().nextBetween(-14, 14);
        BlockPos target = anchor.add(dx, 0, dz);
        colonist.getNavigation().startMovingTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 0.9);
    }
}

package com.fabriccolonies.entity.ai;

import com.fabriccolonies.api.ColonyIntegrationApi;
import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.ColonistJob;
import com.fabriccolonies.colony.HutRecord;
import com.fabriccolonies.colony.HutType;
import com.fabriccolonies.entity.ColonistEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.EnumSet;
import java.util.List;

public class ColonistRestAtNightGoal extends Goal {
    private final ColonistEntity colonist;
    private int moveCooldown = 0;

    public ColonistRestAtNightGoal(ColonistEntity colonist) {
        this.colonist = colonist;
        this.setControls(EnumSet.of(Control.MOVE));
    }

    @Override
    public boolean canStart() {
        return colonist.getJob() != ColonistJob.GUARD
                && !ColonyIntegrationApi.worksAtNight(colonist)
                && colonist.getWorld() instanceof ServerWorld sw
                && sw.isNight()
                && colonist.getColonyId() > 0;
    }

    @Override
    public boolean shouldContinue() {
        return canStart();
    }

    @Override
    public void tick() {
        if (!(colonist.getWorld() instanceof ServerWorld sw)) return;
        colonist.setActivityKey("status.fabriccolonies.resting");
        if (moveCooldown > 0) {
            moveCooldown--;
            return;
        }
        moveCooldown = 40;

        ColonyData colony = ColonyManager.get(sw).getColony(colonist.getColonyId());
        if (colony == null) return;

        BlockPos home = colony.getTownHallPos();
        List<HutRecord> houses = colony.getHutsByType(HutType.CITIZEN_HOUSE);
        if (!houses.isEmpty()) {
            int idx = Math.abs(colonist.getUuid().hashCode()) % houses.size();
            home = houses.get(idx).getPos();
        }

        if (colonist.getBlockPos().getSquaredDistance(home) > 9.0) {
            colonist.getNavigation().startMovingTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 0.9);
        } else {
            colonist.getNavigation().stop();
        }
    }
}

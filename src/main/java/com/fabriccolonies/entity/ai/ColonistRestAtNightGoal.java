package com.fabriccolonies.entity.ai;

import com.fabriccolonies.api.ColonyIntegrationApi;
import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.ColonistJob;
import com.fabriccolonies.colony.HutRecord;
import com.fabriccolonies.colony.HutType;
import com.fabriccolonies.entity.ColonistEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;

import java.util.EnumSet;
import java.util.List;

public class ColonistRestAtNightGoal extends Goal {
    private final ColonistEntity colonist;
    private int moveCooldown = 0;

    public ColonistRestAtNightGoal(ColonistEntity colonist) {
        this.colonist = colonist;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return colonist.getJob() != ColonistJob.GUARD
                && !ColonyIntegrationApi.worksAtNight(colonist)
                && colonist.level() instanceof ServerLevel sw
                && sw.isDarkOutside()
                && colonist.getColonyId() > 0;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void tick() {
        if (!(colonist.level() instanceof ServerLevel sw)) return;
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
            int idx = Math.abs(colonist.getUUID().hashCode()) % houses.size();
            home = houses.get(idx).getPos();
        }

        if (colonist.blockPosition().distSqr(home) > 9.0) {
            colonist.getNavigation().moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 0.9);
        } else {
            colonist.getNavigation().stop();
        }
    }
}

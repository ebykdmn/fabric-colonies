package com.fabriccolonies.blueprint;

import com.fabriccolonies.colony.HutType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.Item;
import net.minecraft.core.BlockPos;

import java.util.Collections;
import java.util.List;
import java.util.Map;

public class ColonyBlueprint {
    public record BlockPlacement(BlockPos offset, BlockState state) {}

    private final HutType hutType;
    private final int level;
    private final List<BlockPlacement> placements;
    private final Map<Item, Integer> materialCost;

    public ColonyBlueprint(HutType hutType, int level, List<BlockPlacement> placements, Map<Item, Integer> materialCost) {
        this.hutType = hutType;
        this.level = level;
        this.placements = Collections.unmodifiableList(placements);
        this.materialCost = Collections.unmodifiableMap(materialCost);
    }

    public HutType getHutType() {
        return hutType;
    }

    public int getLevel() {
        return level;
    }

    public List<BlockPlacement> getPlacements() {
        return placements;
    }

    public Map<Item, Integer> getMaterialCost() {
        return materialCost;
    }
}

package com.fabriccolonies.item;

import com.fabriccolonies.blueprint.BlueprintGenerator;
import com.fabriccolonies.block.HutBlock;
import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.HutRecord;
import com.fabriccolonies.colony.HutType;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.List;
import java.util.Map;

public class BuildToolItem extends Item {
    public BuildToolItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        World world = context.getWorld();
        BlockPos pos = context.getBlockPos();
        PlayerEntity player = context.getPlayer();
        if (player == null) return ActionResult.PASS;

        BlockState state = world.getBlockState(pos);
        if (state.getBlock() instanceof HutBlock hutBlock) {
            if (world instanceof ServerWorld sw) {
                HutType type = hutBlock.getHutType();
                int half = type.getFootprintSize() / 2;
                // Render footprint outline particles
                for (int x = -half; x <= half; x++) {
                    for (int z = -half; z <= half; z++) {
                        if (Math.abs(x) == half || Math.abs(z) == half) {
                            sw.spawnParticles(ParticleTypes.END_ROD,
                                    pos.getX() + x + 0.5, pos.getY() + 0.5, pos.getZ() + z + 0.5,
                                    1, 0, 0, 0, 0);
                        }
                    }
                }
                ColonyData colony = ColonyManager.get(sw).findColonyAt(pos);
                int currentLevel = 0;
                if (colony != null) {
                    HutRecord rec = colony.getHut(pos);
                    if (rec != null) currentLevel = rec.getLevel();
                }
                int nextLevel = Math.min(type.getMaxLevel(), currentLevel + 1);
                Map<Item, Integer> cost = BlueprintGenerator.getMaterialCost(type, nextLevel);
                StringBuilder sb = new StringBuilder();
                for (Map.Entry<Item, Integer> e : cost.entrySet()) {
                    if (!sb.isEmpty()) sb.append(", ");
                    sb.append(e.getValue()).append("x ").append(e.getKey().getName().getString());
                }
                player.sendMessage(Text.translatable(
                        "message.fabriccolonies.build_tool_hut",
                        type.getDisplayName(),
                        type.getFootprintSize(),
                        type.getFootprintSize(),
                        currentLevel,
                        nextLevel,
                        sb.toString()
                ).formatted(Formatting.AQUA), false);
            }
            return ActionResult.SUCCESS;
        }
        return ActionResult.PASS;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world instanceof ServerWorld sw) {
            ColonyData colony = ColonyManager.get(sw).findColonyAt(user.getBlockPos());
            if (colony == null) {
                user.sendMessage(Text.translatable("message.fabriccolonies.not_in_colony").formatted(Formatting.YELLOW), true);
            } else {
                user.sendMessage(Text.translatable(
                        "message.fabriccolonies.colony_status_bar",
                        colony.getName(),
                        colony.getColonistUuids().size(),
                        colony.getCitizenCap(),
                        colony.getHuts().size(),
                        colony.getRadius()
                ).formatted(Formatting.GOLD), true);
            }
        }
        return TypedActionResult.success(stack, world.isClient());
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("tooltip.fabriccolonies.build_tool").formatted(Formatting.GRAY));
    }
}

package com.fabriccolonies.item;

import com.fabriccolonies.blueprint.BlueprintGenerator;
import com.fabriccolonies.block.HutBlock;
import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.HutRecord;
import com.fabriccolonies.colony.HutType;
import com.fabriccolonies.network.ModNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

public class BuildToolItem extends Item {
    public BuildToolItem(Settings settings) {
        super(settings);
    }

    @Nullable
    public static BlockPos getBoundHutPos(ItemStack stack) {
        NbtComponent comp = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (comp == null) return null;
        NbtCompound nbt = comp.copyNbt();
        if (nbt.contains("BoundHutPos")) {
            return BlockPos.fromLong(nbt.getLong("BoundHutPos"));
        }
        return null;
    }

    @Nullable
    public static HutType getBoundHutType(ItemStack stack) {
        NbtComponent comp = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (comp == null) return null;
        NbtCompound nbt = comp.copyNbt();
        if (nbt.contains("BoundHutType")) {
            return HutType.byId(nbt.getString("BoundHutType"));
        }
        return null;
    }

    public static void setBoundHut(ItemStack stack, BlockPos hutPos, HutType type) {
        NbtCompound nbt = new NbtCompound();
        nbt.putLong("BoundHutPos", hutPos.asLong());
        nbt.putString("BoundHutType", type.getBlockId());
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
    }

    public static void clearBoundHut(ItemStack stack) {
        stack.remove(DataComponentTypes.CUSTOM_DATA);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        World world = context.getWorld();
        BlockPos pos = context.getBlockPos();
        PlayerEntity player = context.getPlayer();
        ItemStack stack = context.getStack();
        if (player == null) return ActionResult.PASS;

        BlockState state = world.getBlockState(pos);

        // 1) If clicking a Miner or Lumberjack Hut -> bind Build Tool to assign its square Work Area!
        if (state.getBlock() instanceof HutBlock hutBlock) {
            HutType type = hutBlock.getHutType();
            if (world instanceof ServerWorld sw) {
                if (type == HutType.MINER || type == HutType.LUMBERJACK) {
                    setBoundHut(stack, pos, type);
                    sw.playSound(null, pos, SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), SoundCategory.PLAYERS, 0.8f, 1.2f);
                    player.sendMessage(Text.translatable("message.fabriccolonies.work_area_select_start", type.getDisplayName())
                            .formatted(Formatting.AQUA), false);
                    return ActionResult.SUCCESS;
                }

                // For other huts, show footprint outline particles & next-level upgrade cost
                int half = type.getFootprintSize() / 2;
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

        // 2) If Build Tool is bound to a Miner/Lumberjack Hut -> assign the clicked ground block as its Work Area!
        BlockPos boundPos = getBoundHutPos(stack);
        if (boundPos != null) {
            if (world instanceof ServerWorld sw) {
                ColonyManager manager = ColonyManager.get(sw);
                ColonyData colony = manager.findColonyAt(boundPos);
                if (colony != null) {
                    HutRecord hut = colony.getHut(boundPos);
                    if (hut != null && (hut.getType() == HutType.MINER || hut.getType() == HutType.LUMBERJACK)) {
                        BlockPos areaCenter = pos.up();
                        int r = (hut.getType() == HutType.LUMBERJACK) ? 7 : 4;
                        hut.setWorkAreaPos(areaCenter);
                        hut.setWorkAreaRadius(r);
                        manager.markDirty();
                        ModNetworking.syncColoniesToWorld(sw);
                        clearBoundHut(stack);

                        for (int dx = -r; dx <= r; dx++) {
                            for (int dz = -r; dz <= r; dz++) {
                                if (Math.abs(dx) == r || Math.abs(dz) == r) {
                                    sw.spawnParticles(ParticleTypes.HAPPY_VILLAGER,
                                            areaCenter.getX() + dx + 0.5, areaCenter.getY() + 0.4, areaCenter.getZ() + dz + 0.5,
                                            1, 0, 0, 0, 0);
                                }
                            }
                        }
                        sw.playSound(null, areaCenter, SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.8f, 1.1f);
                        int size = r * 2 + 1;
                        player.sendMessage(Text.translatable("message.fabriccolonies.work_area_set",
                                hut.getType().getDisplayName(), size, size, areaCenter.toShortString())
                                .formatted(Formatting.GREEN), false);
                        return ActionResult.SUCCESS;
                    }
                }
                clearBoundHut(stack);
            }
            return ActionResult.SUCCESS;
        }

        return ActionResult.PASS;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (user.isSneaking() && getBoundHutPos(stack) != null) {
            if (!world.isClient) {
                clearBoundHut(stack);
                user.sendMessage(Text.translatable("message.fabriccolonies.work_area_cancelled").formatted(Formatting.GRAY), true);
            }
            return TypedActionResult.success(stack, world.isClient());
        }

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
        tooltip.add(Text.translatable("tooltip.fabriccolonies.build_tool_zone").formatted(Formatting.AQUA));
    }
}

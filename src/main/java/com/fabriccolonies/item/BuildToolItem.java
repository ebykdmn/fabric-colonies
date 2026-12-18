package com.fabriccolonies.item;

import com.fabriccolonies.blueprint.BlueprintGenerator;
import com.fabriccolonies.block.HutBlock;
import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.HutRecord;
import com.fabriccolonies.colony.HutType;
import com.fabriccolonies.network.ModNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.function.Consumer;

public class BuildToolItem extends Item {
    public BuildToolItem(Properties properties) {
        super(properties);
    }

    @Nullable
    public static BlockPos getBoundHutPos(ItemStack stack) {
        CustomData comp = stack.get(DataComponents.CUSTOM_DATA);
        if (comp == null) return null;
        CompoundTag nbt = comp.copyTag();
        long packed = nbt.getLongOr("BoundHutPos", Long.MIN_VALUE);
        return packed != Long.MIN_VALUE ? BlockPos.of(packed) : null;
    }

    @Nullable
    public static HutType getBoundHutType(ItemStack stack) {
        CustomData comp = stack.get(DataComponents.CUSTOM_DATA);
        if (comp == null) return null;
        CompoundTag nbt = comp.copyTag();
        String id = nbt.getStringOr("BoundHutType", "");
        return !id.isEmpty() ? HutType.byId(id) : null;
    }

    public static void setBoundHut(ItemStack stack, BlockPos hutPos, HutType type) {
        CompoundTag nbt = new CompoundTag();
        nbt.putLong("BoundHutPos", hutPos.asLong());
        nbt.putString("BoundHutType", type.getBlockId());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(nbt));
    }

    public static void clearBoundHut(ItemStack stack) {
        stack.remove(DataComponents.CUSTOM_DATA);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();
        if (player == null) return InteractionResult.PASS;

        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof HutBlock hutBlock) {
            HutType type = hutBlock.getHutType();
            if (level instanceof ServerLevel sl) {
                if (type == HutType.MINER || type == HutType.LUMBERJACK) {
                    setBoundHut(stack, pos, type);
                    sl.playSound(null, pos, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.8f, 1.2f);
                    player.sendSystemMessage(Component.translatable("message.fabriccolonies.work_area_select_start", type.getDisplayName())
                            .withStyle(ChatFormatting.AQUA));
                    return InteractionResult.SUCCESS;
                }

                int half = type.getFootprintSize() / 2;
                for (int x = -half; x <= half; x++) {
                    for (int z = -half; z <= half; z++) {
                        if (Math.abs(x) == half || Math.abs(z) == half) {
                            sl.sendParticles(ParticleTypes.END_ROD,
                                    pos.getX() + x + 0.5, pos.getY() + 0.5, pos.getZ() + z + 0.5,
                                    1, 0, 0, 0, 0);
                        }
                    }
                }
                ColonyData colony = ColonyManager.get(sl).findColonyAt(pos);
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
                    sb.append(e.getValue()).append("x ").append(e.getKey().getName(e.getKey().getDefaultInstance()).getString());
                }
                player.sendSystemMessage(Component.translatable(
                        "message.fabriccolonies.build_tool_hut",
                        type.getDisplayName(),
                        type.getFootprintSize(),
                        type.getFootprintSize(),
                        currentLevel,
                        nextLevel,
                        sb.toString()
                ).withStyle(ChatFormatting.AQUA));
            }
            return InteractionResult.SUCCESS;
        }

        BlockPos boundPos = getBoundHutPos(stack);
        if (boundPos != null) {
            if (level instanceof ServerLevel sl) {
                ColonyManager manager = ColonyManager.get(sl);
                ColonyData colony = manager.findColonyAt(boundPos);
                if (colony != null) {
                    HutRecord hut = colony.getHut(boundPos);
                    if (hut != null && (hut.getType() == HutType.MINER || hut.getType() == HutType.LUMBERJACK)) {
                        BlockPos areaCenter = pos.above();
                        int r = (hut.getType() == HutType.LUMBERJACK) ? 7 : 4;
                        hut.setWorkAreaPos(areaCenter);
                        hut.setWorkAreaRadius(r);
                        manager.setDirty();
                        ModNetworking.syncColoniesToWorld(sl);
                        clearBoundHut(stack);

                        for (int dx = -r; dx <= r; dx++) {
                            for (int dz = -r; dz <= r; dz++) {
                                if (Math.abs(dx) == r || Math.abs(dz) == r) {
                                    sl.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                                            areaCenter.getX() + dx + 0.5, areaCenter.getY() + 0.4, areaCenter.getZ() + dz + 0.5,
                                            1, 0, 0, 0, 0);
                                }
                            }
                        }
                        sl.playSound(null, areaCenter, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8f, 1.1f);
                        int size = r * 2 + 1;
                        player.sendSystemMessage(Component.translatable("message.fabriccolonies.work_area_set",
                                hut.getType().getDisplayName(), size, size, areaCenter.toShortString())
                                .withStyle(ChatFormatting.GREEN));
                        return InteractionResult.SUCCESS;
                    }
                }
                clearBoundHut(stack);
            }
            return InteractionResult.SUCCESS;
        }

        return InteractionResult.PASS;
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (user.isShiftKeyDown() && getBoundHutPos(stack) != null) {
            if (!level.isClientSide()) {
                clearBoundHut(stack);
                user.sendOverlayMessage(Component.translatable("message.fabriccolonies.work_area_cancelled").withStyle(ChatFormatting.GRAY));
            }
            return InteractionResult.SUCCESS;
        }

        if (level instanceof ServerLevel sl) {
            ColonyData colony = ColonyManager.get(sl).findColonyAt(user.blockPosition());
            if (colony == null) {
                user.sendOverlayMessage(Component.translatable("message.fabriccolonies.not_in_colony").withStyle(ChatFormatting.YELLOW));
            } else {
                user.sendOverlayMessage(Component.translatable(
                        "message.fabriccolonies.colony_status_bar",
                        colony.getName(),
                        colony.getColonistUuids().size(),
                        colony.getCitizenCap(),
                        colony.getHuts().size(),
                        colony.getRadius()
                ).withStyle(ChatFormatting.GOLD));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.fabriccolonies.build_tool").withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.fabriccolonies.build_tool_zone").withStyle(ChatFormatting.AQUA));
    }
}

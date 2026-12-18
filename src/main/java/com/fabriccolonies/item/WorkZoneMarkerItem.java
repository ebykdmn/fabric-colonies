package com.fabriccolonies.item;

import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.HutRecord;
import com.fabriccolonies.colony.WorkZone;
import com.fabriccolonies.network.ModNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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

import java.util.function.Consumer;

public class WorkZoneMarkerItem extends Item {
    private final String zoneKind;
    private final int defaultRadius;

    public WorkZoneMarkerItem(String zoneKind, int defaultRadius, Properties properties) {
        super(properties);
        this.zoneKind = zoneKind;
        this.defaultRadius = defaultRadius;
    }

    public String getZoneKind() { return zoneKind; }
    public int getDefaultRadius() { return defaultRadius; }

    public static int getMarkerMode(ItemStack stack) {
        CustomData comp = stack.get(DataComponents.CUSTOM_DATA);
        if (comp == null) return WorkZone.MINE_MODE_TUNNEL;
        return Math.floorMod(comp.copyTag().getIntOr("MineMode", 0), WorkZone.MINE_MODE_COUNT);
    }

    public static int cycleMarkerMode(ItemStack stack) {
        int next = (getMarkerMode(stack) + 1) % WorkZone.MINE_MODE_COUNT;
        CustomData comp = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = comp.copyTag();
        tag.putInt("MineMode", next);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return next;
    }

    public static String modeTranslationKey(int mode) {
        return switch (mode) {
            case WorkZone.MINE_MODE_ROOM -> "gui.fabriccolonies.mine_mode_room";
            case WorkZone.MINE_MODE_FLAT -> "gui.fabriccolonies.mine_mode_flat";
            case WorkZone.MINE_MODE_STAIRS -> "gui.fabriccolonies.mine_mode_stairs";
            case WorkZone.MINE_MODE_QUARRY -> "gui.fabriccolonies.mine_mode_quarry";
            default -> "gui.fabriccolonies.mine_mode_tunnel";
        };
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (WorkZone.KIND_MINE.equals(zoneKind) && user.isShiftKeyDown()) {
            if (!level.isClientSide()) {
                int next = cycleMarkerMode(stack);
                level.playSound(null, user.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.7f, 1.2f);
                user.sendOverlayMessage(Component.translatable("hud.fabriccolonies.marker_mode_switched",
                        Component.translatable(modeTranslationKey(next))).withStyle(ChatFormatting.GOLD));
            }
            return InteractionResult.SUCCESS;
        }
        return super.use(level, user, hand);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;

        if (WorkZone.KIND_MINE.equals(zoneKind) && player.isShiftKeyDown()) {
            if (!level.isClientSide()) {
                int next = cycleMarkerMode(context.getItemInHand());
                level.playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.7f, 1.2f);
                player.sendOverlayMessage(Component.translatable("hud.fabriccolonies.marker_mode_switched",
                        Component.translatable(modeTranslationKey(next))).withStyle(ChatFormatting.GOLD));
            }
            return InteractionResult.SUCCESS;
        }

        if (level instanceof ServerLevel sl) {
            ColonyManager manager = ColonyManager.get(sl);
            ColonyData colony = manager.findColonyAt(pos);
            if (colony == null) {
                var owned = manager.findColoniesByOwner(player.getUUID());
                if (!owned.isEmpty() && owned.get(0).getTownHallPos().distSqr(pos) <= 200.0 * 200.0) {
                    colony = owned.get(0);
                }
            }
            if (colony == null) {
                player.sendSystemMessage(Component.translatable("message.fabriccolonies.no_colony_here").withStyle(ChatFormatting.RED));
                return InteractionResult.FAIL;
            }

            int mineMode = WorkZone.KIND_MINE.equals(zoneKind) ? getMarkerMode(context.getItemInHand()) : WorkZone.MINE_MODE_TUNNEL;
            Direction hitSide = context.getClickedFace();
            boolean vertical3x3 = WorkZone.KIND_MINE.equals(zoneKind)
                    && mineMode == WorkZone.MINE_MODE_TUNNEL
                    && (hitSide == Direction.UP || hitSide == Direction.DOWN);

            BlockPos center = (WorkZone.KIND_MINE.equals(zoneKind) && mineMode == WorkZone.MINE_MODE_TUNNEL)
                    ? pos.immutable()
                    : pos.above();

            Direction mineFacing = player.getDirection();
            if (WorkZone.KIND_MINE.equals(zoneKind) && mineMode == WorkZone.MINE_MODE_TUNNEL && !vertical3x3) {
                mineFacing = hitSide.getOpposite();
            }

            int checkRadius = defaultRadius;
            if (WorkZone.KIND_MINE.equals(zoneKind)) {
                checkRadius = switch (mineMode) {
                    case WorkZone.MINE_MODE_TUNNEL -> 1;
                    case WorkZone.MINE_MODE_FLAT -> 5;
                    case WorkZone.MINE_MODE_STAIRS -> 2;
                    default -> 4;
                };
            }

            if (WorkZone.KIND_MINE.equals(zoneKind) || WorkZone.KIND_POND.equals(zoneKind)) {
                HutRecord overlap = colony.findOverlappingHutForZone(center, checkRadius);
                if (overlap != null) {
                    sl.playSound(null, center, SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.9f, 1.0f);
                    player.sendSystemMessage(Component.translatable("message.fabriccolonies.zone_overlaps_building",
                            overlap.getType().getDisplayName()).withStyle(ChatFormatting.RED));
                    return InteractionResult.FAIL;
                }
            }

            WorkZone zone = colony.addWorkZone(zoneKind, center, Math.max(2, checkRadius));
            if (zone.isMine()) {
                zone.setMineMode(mineMode);
                zone.setMineVertical(vertical3x3);
                zone.setFacing(mineFacing);
                zone.setMineDepth(mineMode == WorkZone.MINE_MODE_STAIRS ? 32 : (mineMode == WorkZone.MINE_MODE_QUARRY ? 8 : 16));
            }
            manager.setDirty();
            ModNetworking.syncColoniesToWorld(sl);

            for (int dx = -checkRadius; dx <= checkRadius; dx++) {
                for (int dz = -checkRadius; dz <= checkRadius; dz++) {
                    if (Math.abs(dx) == checkRadius || Math.abs(dz) == checkRadius) {
                        sl.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                                center.getX() + dx + 0.5, center.getY() + 0.5, center.getZ() + dz + 0.5,
                                1, 0, 0, 0, 0);
                    }
                }
            }
            sl.playSound(null, center, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.85f, 1.15f);

            int size = checkRadius * 2 + 1;
            if (zone.isMine()) {
                player.sendSystemMessage(Component.translatable("message.fabriccolonies.mine_zone_created_mode",
                        zone.getDisplayNumber(), Component.translatable(modeTranslationKey(mineMode)), center.toShortString())
                        .withStyle(ChatFormatting.GREEN));
            } else {
                String msgKey = zone.isPond() ? "message.fabriccolonies.pond_zone_created"
                        : (zone.isPasture() ? "message.fabriccolonies.pasture_zone_created" : "message.fabriccolonies.lumber_zone_created");
                player.sendSystemMessage(Component.translatable(msgKey, zone.getDisplayNumber(), size, size, center.toShortString())
                        .withStyle(ChatFormatting.GREEN));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        String key = WorkZone.KIND_MINE.equals(zoneKind)
                ? "tooltip.fabriccolonies.mine_marker"
                : (WorkZone.KIND_POND.equals(zoneKind)
                    ? "tooltip.fabriccolonies.pond_marker"
                    : (WorkZone.KIND_PASTURE.equals(zoneKind)
                        ? "tooltip.fabriccolonies.pasture_marker"
                        : "tooltip.fabriccolonies.lumber_marker"));
        tooltip.accept(Component.translatable(key).withStyle(ChatFormatting.AQUA));
    }
}

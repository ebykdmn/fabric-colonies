package com.fabriccolonies.item;

import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.HutRecord;
import com.fabriccolonies.colony.WorkZone;
import com.fabriccolonies.network.ModNetworking;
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
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.List;

/**
 * Dedicated marker item (Mine Stairs Marker / Lumber Zone Marker / Pond Marker).
 * Prevents overlapping any existing building footprint so workers never dig into houses!
 */
public class WorkZoneMarkerItem extends Item {
    private final String zoneKind;
    private final int defaultRadius;

    public WorkZoneMarkerItem(String zoneKind, int defaultRadius, Settings settings) {
        super(settings);
        this.zoneKind = zoneKind;
        this.defaultRadius = defaultRadius;
    }

    public String getZoneKind() {
        return zoneKind;
    }

    public int getDefaultRadius() {
        return defaultRadius;
    }

    /** Reads the live selected Mine excavation mode (0..4) stored on a Mine Marker ItemStack. */
    public static int getMarkerMode(ItemStack stack) {
        NbtComponent comp = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (comp == null) return WorkZone.MINE_MODE_TUNNEL;
        return Math.floorMod(comp.copyNbt().getInt("MineMode"), WorkZone.MINE_MODE_COUNT);
    }

    public static int cycleMarkerMode(ItemStack stack) {
        int next = (getMarkerMode(stack) + 1) % WorkZone.MINE_MODE_COUNT;
        NbtComponent comp = stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT);
        NbtCompound tag = comp.copyNbt();
        tag.putInt("MineMode", next);
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(tag));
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
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (WorkZone.KIND_MINE.equals(zoneKind) && user.isSneaking()) {
            if (!world.isClient) {
                int next = cycleMarkerMode(stack);
                world.playSound(null, user.getBlockPos(), SoundEvents.UI_BUTTON_CLICK.value(), SoundCategory.PLAYERS, 0.7f, 1.2f);
                user.sendMessage(Text.translatable("hud.fabriccolonies.marker_mode_switched",
                        Text.translatable(modeTranslationKey(next))).formatted(Formatting.GOLD), true);
            }
            return TypedActionResult.success(stack, world.isClient);
        }
        return super.use(world, user, hand);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        World world = context.getWorld();
        BlockPos pos = context.getBlockPos();
        PlayerEntity player = context.getPlayer();
        if (player == null) return ActionResult.PASS;

        // Sneak + Right-Click with Mine Marker switches the excavation mode & live 3D wireframe preview!
        if (WorkZone.KIND_MINE.equals(zoneKind) && player.isSneaking()) {
            if (!world.isClient) {
                int next = cycleMarkerMode(context.getStack());
                world.playSound(null, player.getBlockPos(), SoundEvents.UI_BUTTON_CLICK.value(), SoundCategory.PLAYERS, 0.7f, 1.2f);
                player.sendMessage(Text.translatable("hud.fabriccolonies.marker_mode_switched",
                        Text.translatable(modeTranslationKey(next))).formatted(Formatting.GOLD), true);
            }
            return ActionResult.SUCCESS;
        }

        if (world instanceof ServerWorld sw) {
            ColonyManager manager = ColonyManager.get(sw);
            ColonyData colony = manager.findColonyAt(pos);
            if (colony == null) {
                var owned = manager.findColoniesByOwner(player.getUuid());
                if (!owned.isEmpty() && owned.get(0).getTownHallPos().getSquaredDistance(pos) <= 200.0 * 200.0) {
                    colony = owned.get(0);
                }
            }
            if (colony == null) {
                player.sendMessage(Text.translatable("message.fabriccolonies.no_colony_here").formatted(Formatting.RED), false);
                return ActionResult.FAIL;
            }

            int mineMode = WorkZone.KIND_MINE.equals(zoneKind) ? getMarkerMode(context.getStack()) : WorkZone.MINE_MODE_TUNNEL;
            Direction hitSide = context.getSide();
            boolean vertical3x3 = WorkZone.KIND_MINE.equals(zoneKind)
                    && mineMode == WorkZone.MINE_MODE_TUNNEL
                    && (hitSide == Direction.UP || hitSide == Direction.DOWN);

            // For 3x3 Tunnel/Shaft, center IS the exact clicked block (wall center or ground center)!
            BlockPos center = (WorkZone.KIND_MINE.equals(zoneKind) && mineMode == WorkZone.MINE_MODE_TUNNEL)
                    ? pos.toImmutable()
                    : pos.up();

            Direction mineFacing = player.getHorizontalFacing();
            if (WorkZone.KIND_MINE.equals(zoneKind) && mineMode == WorkZone.MINE_MODE_TUNNEL && !vertical3x3) {
                mineFacing = hitSide.getOpposite(); // Dig straight INTO the clicked wall face!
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

            // Block Mine or Pond zones from overlapping any building footprint!
            if (WorkZone.KIND_MINE.equals(zoneKind) || WorkZone.KIND_POND.equals(zoneKind)) {
                HutRecord overlap = colony.findOverlappingHutForZone(center, checkRadius);
                if (overlap != null) {
                    sw.playSound(null, center, SoundEvents.ENTITY_VILLAGER_NO, SoundCategory.PLAYERS, 0.9f, 1.0f);
                    player.sendMessage(Text.translatable("message.fabriccolonies.zone_overlaps_building",
                            overlap.getType().getDisplayName()).formatted(Formatting.RED), false);
                    return ActionResult.FAIL;
                }
            }

            WorkZone zone = colony.addWorkZone(zoneKind, center, Math.max(2, checkRadius));
            if (zone.isMine()) {
                zone.setMineMode(mineMode);
                zone.setMineVertical(vertical3x3);
                zone.setFacing(mineFacing);
                zone.setMineDepth(mineMode == WorkZone.MINE_MODE_STAIRS ? 32 : (mineMode == WorkZone.MINE_MODE_QUARRY ? 8 : 16));
            }
            manager.markDirty();
            ModNetworking.syncColoniesToWorld(sw);

            for (int dx = -checkRadius; dx <= checkRadius; dx++) {
                for (int dz = -checkRadius; dz <= checkRadius; dz++) {
                    if (Math.abs(dx) == checkRadius || Math.abs(dz) == checkRadius) {
                        sw.spawnParticles(ParticleTypes.HAPPY_VILLAGER,
                                center.getX() + dx + 0.5, center.getY() + 0.5, center.getZ() + dz + 0.5,
                                1, 0, 0, 0, 0);
                    }
                }
            }
            sw.playSound(null, center, SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.85f, 1.15f);

            int size = checkRadius * 2 + 1;
            if (zone.isMine()) {
                player.sendMessage(Text.translatable("message.fabriccolonies.mine_zone_created_mode",
                        zone.getDisplayNumber(), Text.translatable(modeTranslationKey(mineMode)), center.toShortString())
                        .formatted(Formatting.GREEN), false);
            } else {
                String msgKey = zone.isPond() ? "message.fabriccolonies.pond_zone_created"
                        : (zone.isPasture() ? "message.fabriccolonies.pasture_zone_created" : "message.fabriccolonies.lumber_zone_created");
                player.sendMessage(Text.translatable(msgKey, zone.getDisplayNumber(), size, size, center.toShortString())
                        .formatted(Formatting.GREEN), false);
            }
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        String key = WorkZone.KIND_MINE.equals(zoneKind)
                ? "tooltip.fabriccolonies.mine_marker"
                : (WorkZone.KIND_POND.equals(zoneKind)
                    ? "tooltip.fabriccolonies.pond_marker"
                    : (WorkZone.KIND_PASTURE.equals(zoneKind)
                        ? "tooltip.fabriccolonies.pasture_marker"
                        : "tooltip.fabriccolonies.lumber_marker"));
        tooltip.add(Text.translatable(key).formatted(Formatting.AQUA));
    }
}

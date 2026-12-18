package com.fabriccolonies.client.render;

import com.fabriccolonies.block.HutBlock;
import com.fabriccolonies.client.ClientColonyCache;
import com.fabriccolonies.colony.HutType;
import com.fabriccolonies.colony.WorkZone;
import com.fabriccolonies.item.BuildToolItem;
import com.fabriccolonies.item.WorkZoneMarkerItem;
import com.fabriccolonies.network.ColonySyncPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Native MC 26.4 3D wireframe preview renderer using Mojang's Gizmos API!
 * Draws crisp 3D outlines for Hut footprints, Work Zones, and all 5 Mine Marker modes.
 */
public final class HutPlacementPreviewRenderer {
    private static int hudTickCounter = 0;

    private HutPlacementPreviewRenderer() {}

    public static void register() {
        LevelRenderEvents.BEFORE_GIZMOS.register(HutPlacementPreviewRenderer::render);
        ClientTickEvents.END_CLIENT_TICK.register(HutPlacementPreviewRenderer::tickHudHint);
    }

    private static HutBlock getHeldHutBlock(Player player) {
        ItemStack main = player.getMainHandItem();
        if (main.getItem() instanceof BlockItem bi && bi.getBlock() instanceof HutBlock hb) return hb;
        ItemStack off = player.getOffhandItem();
        if (off.getItem() instanceof BlockItem bi && bi.getBlock() instanceof HutBlock hb) return hb;
        return null;
    }

    private static ItemStack getHeldBuildTool(Player player) {
        if (player.getMainHandItem().getItem() instanceof BuildToolItem) return player.getMainHandItem();
        if (player.getOffhandItem().getItem() instanceof BuildToolItem) return player.getOffhandItem();
        return ItemStack.EMPTY;
    }

    private static ItemStack getHeldMarkerStack(Player player) {
        if (player.getMainHandItem().getItem() instanceof WorkZoneMarkerItem) return player.getMainHandItem();
        if (player.getOffhandItem().getItem() instanceof WorkZoneMarkerItem) return player.getOffhandItem();
        return ItemStack.EMPTY;
    }

    private static void tickHudHint(Minecraft client) {
        hudTickCounter++;
        if (hudTickCounter % 6 != 0) return;
        Player player = client.player;
        if (player == null || client.level == null || client.gui.screen() != null) return;

        ItemStack markerStack = getHeldMarkerStack(player);
        if (!markerStack.isEmpty() && markerStack.getItem() instanceof WorkZoneMarkerItem marker) {
            if (WorkZone.KIND_MINE.equals(marker.getZoneKind())) {
                int mode = WorkZoneMarkerItem.getMarkerMode(markerStack);
                int checkR = switch (mode) {
                    case WorkZone.MINE_MODE_TUNNEL -> 1;
                    case WorkZone.MINE_MODE_FLAT -> 5;
                    case WorkZone.MINE_MODE_STAIRS -> 2;
                    default -> 4;
                };
                if (client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                    BlockPos c = (mode == WorkZone.MINE_MODE_TUNNEL) ? hit.getBlockPos() : hit.getBlockPos().above();
                    ColonySyncPayload.HutEntry ov = ClientColonyCache.findOverlappingHutForZone(c, checkR);
                    if (ov != null) {
                        player.sendOverlayMessage(Component.translatable("hud.fabriccolonies.zone_overlap",
                                HutType.byId(ov.hutTypeId()).getDisplayName()).withStyle(ChatFormatting.RED));
                        return;
                    }
                    if (mode == WorkZone.MINE_MODE_TUNNEL) {
                        boolean vert = (hit.getDirection() == Direction.UP || hit.getDirection() == Direction.DOWN);
                        Component orient = vert
                                ? Component.translatable("hud.fabriccolonies.orient_vertical")
                                : Component.translatable("hud.fabriccolonies.orient_horizontal",
                                    Component.translatable("direction.fabriccolonies." + hit.getDirection().getOpposite().getName()));
                        player.sendOverlayMessage(Component.translatable("hud.fabriccolonies.mine_marker_3x3",
                                orient).withStyle(ChatFormatting.WHITE));
                        return;
                    }
                }
                player.sendOverlayMessage(Component.translatable("hud.fabriccolonies.mine_marker_hud",
                        Component.translatable(WorkZoneMarkerItem.modeTranslationKey(mode))).withStyle(ChatFormatting.WHITE));
                return;
            }

            int size = marker.getDefaultRadius() * 2 + 1;
            if (WorkZone.KIND_POND.equals(marker.getZoneKind())
                    && client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                ColonySyncPayload.HutEntry ov = ClientColonyCache.findOverlappingHutForZone(hit.getBlockPos().above(), marker.getDefaultRadius());
                if (ov != null) {
                    player.sendOverlayMessage(Component.translatable("hud.fabriccolonies.zone_overlap",
                            HutType.byId(ov.hutTypeId()).getDisplayName()).withStyle(ChatFormatting.RED));
                    return;
                }
            }
            String key = WorkZone.KIND_POND.equals(marker.getZoneKind())
                    ? "hud.fabriccolonies.place_pond_marker"
                    : (WorkZone.KIND_PASTURE.equals(marker.getZoneKind())
                        ? "hud.fabriccolonies.place_pasture_marker"
                        : "hud.fabriccolonies.place_lumber_marker");
            player.sendOverlayMessage(Component.translatable(key, size, size).withStyle(ChatFormatting.AQUA));
            return;
        }

        ItemStack tool = getHeldBuildTool(player);
        if (!tool.isEmpty()) {
            HutType bound = BuildToolItem.getBoundHutType(tool);
            if (bound != null) {
                int size = (bound == HutType.LUMBERJACK ? 7 : 4) * 2 + 1;
                player.sendOverlayMessage(Component.translatable("hud.fabriccolonies.select_work_area",
                        bound.getDisplayName(), size, size).withStyle(ChatFormatting.AQUA));
                return;
            }
        }

        HutBlock hutBlock = getHeldHutBlock(player);
        if (hutBlock == null) return;
        if (!(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;

        BlockPos target = hit.getBlockPos().relative(hit.getDirection());
        HutType type = hutBlock.getHutType();
        Direction facing = player.getDirection().getOpposite();
        Component dirText = Component.translatable("direction.fabriccolonies." + facing.getName());

        if (type == HutType.TOWN_HALL) {
            if (ClientColonyCache.isTooCloseToExistingColony(target)) {
                player.sendOverlayMessage(Component.translatable("hud.fabriccolonies.preview_colony_too_close").withStyle(ChatFormatting.RED));
            } else {
                player.sendOverlayMessage(Component.translatable("hud.fabriccolonies.preview_ok", dirText).withStyle(ChatFormatting.GREEN));
            }
        } else {
            if (!ClientColonyCache.isInsideAnyColony(target)) {
                player.sendOverlayMessage(Component.translatable("hud.fabriccolonies.preview_no_colony").withStyle(ChatFormatting.RED));
            } else {
                ColonySyncPayload.HutEntry overlap = ClientColonyCache.findOverlappingHut(target, type);
                if (overlap != null) {
                    player.sendOverlayMessage(Component.translatable("hud.fabriccolonies.preview_overlap",
                            HutType.byId(overlap.hutTypeId()).getDisplayName()).withStyle(ChatFormatting.RED));
                } else {
                    player.sendOverlayMessage(Component.translatable("hud.fabriccolonies.preview_ok", dirText).withStyle(ChatFormatting.GREEN));
                }
            }
        }
    }

    private static int argb(float r, float g, float b, float a) {
        int ia = Math.max(0, Math.min(255, Math.round(a * 255f)));
        int ir = Math.max(0, Math.min(255, Math.round(r * 255f)));
        int ig = Math.max(0, Math.min(255, Math.round(g * 255f)));
        int ib = Math.max(0, Math.min(255, Math.round(b * 255f)));
        return (ia << 24) | (ir << 16) | (ig << 8) | ib;
    }

    private static void drawBox(double x1, double y1, double z1, double x2, double y2, double z2,
                                float r, float g, float b, float a) {
        Gizmos.cuboid(new AABB(x1, y1, z1, x2, y2, z2), GizmoStyle.stroke(argb(r, g, b, a), 2.0f)).setAlwaysOnTop();
    }

    private static void drawBlockSpanBox(BlockPos p1, BlockPos p2, float r, float g, float b, float a) {
        int minX = Math.min(p1.getX(), p2.getX());
        int minY = Math.min(p1.getY(), p2.getY());
        int minZ = Math.min(p1.getZ(), p2.getZ());
        int maxX = Math.max(p1.getX(), p2.getX()) + 1;
        int maxY = Math.max(p1.getY(), p2.getY()) + 1;
        int maxZ = Math.max(p1.getZ(), p2.getZ()) + 1;
        drawBox(minX, minY, minZ, maxX, maxY, maxZ, r, g, b, a);
    }

    private static void render(LevelSubmitContext context) {
        Minecraft client = Minecraft.getInstance();
        Player player = client.player;
        if (player == null || client.level == null) return;

        ItemStack markerStack = getHeldMarkerStack(player);
        WorkZoneMarkerItem marker = (!markerStack.isEmpty() && markerStack.getItem() instanceof WorkZoneMarkerItem m) ? m : null;
        ItemStack buildTool = getHeldBuildTool(player);
        HutBlock hutBlock = getHeldHutBlock(player);
        if (marker == null && buildTool.isEmpty() && hutBlock == null) return;

        try (var ignored = context.levelRenderer().collectPerFrameRenderThreadGizmos()) {
            // A) Existing zones
            if (marker != null || !buildTool.isEmpty()) {
                for (ColonySyncPayload.WorkZoneEntry zone : ClientColonyCache.getWorkZones()) {
                    BlockPos c = zone.center();
                    int r = zone.radius();
                    boolean isLumber = HutType.byId(zone.hutTypeId()) == HutType.LUMBERJACK;
                    drawBox(c.getX() - r, c.getY(), c.getZ() - r,
                            c.getX() + r + 1, c.getY() + 1.5, c.getZ() + r + 1,
                            isLumber ? 0.3f : 0.2f, isLumber ? 0.95f : 0.65f, isLumber ? 0.3f : 1.0f, 0.7f);
                }
            }

            // B) Live Marker 3D preview
            if (marker != null && client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                if (WorkZone.KIND_MINE.equals(marker.getZoneKind())) {
                    renderMineMarkerWhitePreview(player, hit, WorkZoneMarkerItem.getMarkerMode(markerStack));
                } else {
                    BlockPos c = hit.getBlockPos().above();
                    int r = marker.getDefaultRadius();
                    boolean isLumber = WorkZone.KIND_LUMBER.equals(marker.getZoneKind());
                    boolean isPond = WorkZone.KIND_POND.equals(marker.getZoneKind());
                    boolean blocked = (!isLumber && ClientColonyCache.findOverlappingHutForZone(c, r) != null);
                    float cr = blocked ? 1.0f : (isLumber ? 0.35f : 0.1f);
                    float cg = blocked ? 0.15f : (isLumber ? 1.0f : (isPond ? 0.75f : 0.85f));
                    float cb = blocked ? 0.15f : (isLumber ? 0.25f : 1.0f);
                    drawBox(c.getX() - r, c.getY(), c.getZ() - r,
                            c.getX() + r + 1, c.getY() + 2.0, c.getZ() + r + 1,
                            cr, cg, cb, 1.0f);
                    drawBox(c.getX() + 0.15, c.getY(), c.getZ() + 0.15,
                            c.getX() + 0.85, c.getY() + 2.5, c.getZ() + 0.85,
                            1.0f, blocked ? 0.15f : 0.85f, blocked ? 0.15f : 0.1f, 1.0f);
                }
            }

            // C) Bound BuildTool preview
            if (!buildTool.isEmpty()) {
                HutType bound = BuildToolItem.getBoundHutType(buildTool);
                if (bound != null && client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                    BlockPos c = hit.getBlockPos().above();
                    int r = (bound == HutType.LUMBERJACK) ? 7 : 4;
                    boolean isLumber = bound == HutType.LUMBERJACK;
                    drawBox(c.getX() - r, c.getY(), c.getZ() - r,
                            c.getX() + r + 1, c.getY() + 2.0, c.getZ() + r + 1,
                            isLumber ? 0.4f : 0.1f, isLumber ? 1.0f : 0.85f, isLumber ? 0.2f : 1.0f, 1.0f);
                }
            }

            // D) Hut Block placement preview
            if (hutBlock != null && client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                BlockPos target = hit.getBlockPos().relative(hit.getDirection());
                HutType type = hutBlock.getHutType();
                Direction facing = player.getDirection().getOpposite();

                boolean valid;
                ColonySyncPayload.HutEntry overlap = null;
                if (type == HutType.TOWN_HALL) {
                    valid = !ClientColonyCache.isTooCloseToExistingColony(target);
                } else {
                    overlap = ClientColonyCache.findOverlappingHut(target, type);
                    valid = ClientColonyCache.isInsideAnyColony(target) && overlap == null;
                }

                int half = type.getFootprintSize() / 2;
                int roofHalf = half + 1;
                float r = valid ? 0.15f : 1.0f;
                float g = valid ? 0.95f : 0.2f;
                float b = valid ? 0.30f : 0.2f;

                drawBox(target.getX() - half, target.getY(), target.getZ() - half,
                        target.getX() + half + 1, target.getY() + 4, target.getZ() + half + 1,
                        r, g, b, 0.95f);
                drawBox(target.getX() - roofHalf, target.getY() + 0.02, target.getZ() - roofHalf,
                        target.getX() + roofHalf + 1, target.getY() + 0.35, target.getZ() + roofHalf + 1,
                        valid ? 0.25f : 1.0f, valid ? 0.85f : 0.15f, valid ? 1.0f : 0.15f, 0.8f);

                BlockPos doorPos = target.relative(facing, half);
                drawBox(doorPos.getX() + 0.05, doorPos.getY(), doorPos.getZ() + 0.05,
                        doorPos.getX() + 0.95, doorPos.getY() + 2.0, doorPos.getZ() + 0.95,
                        1.0f, 0.85f, 0.1f, 1.0f);

                BlockPos entryStep = target.relative(facing, half + 1);
                drawBox(entryStep.getX() + 0.15, entryStep.getY() - 0.1, entryStep.getZ() + 0.15,
                        entryStep.getX() + 0.85, entryStep.getY() + 0.25, entryStep.getZ() + 0.85,
                        1.0f, 0.85f, 0.1f, 0.95f);

                if (overlap != null) {
                    int oHalf = overlap.footprintSize() / 2 + 1;
                    BlockPos op = overlap.pos();
                    drawBox(op.getX() - oHalf, op.getY(), op.getZ() - oHalf,
                            op.getX() + oHalf + 1, op.getY() + 1.0, op.getZ() + oHalf + 1,
                            1.0f, 0.15f, 0.15f, 0.9f);
                }
            }
        }
    }

    private static void renderMineMarkerWhitePreview(Player player, BlockHitResult hit, int mode) {
        BlockPos hitPos = hit.getBlockPos();
        Direction hitSide = hit.getDirection();
        int checkR = switch (mode) {
            case WorkZone.MINE_MODE_TUNNEL -> 1;
            case WorkZone.MINE_MODE_FLAT -> 5;
            case WorkZone.MINE_MODE_STAIRS -> 2;
            default -> 4;
        };
        BlockPos center = (mode == WorkZone.MINE_MODE_TUNNEL) ? hitPos : hitPos.above();
        boolean blocked = ClientColonyCache.findOverlappingHutForZone(center, checkR) != null;

        float wr = 1.0f;
        float wg = blocked ? 0.2f : 1.0f;
        float wb = blocked ? 0.2f : 1.0f;

        if (mode == WorkZone.MINE_MODE_TUNNEL) {
            boolean vertical = (hitSide == Direction.UP || hitSide == Direction.DOWN);
            if (vertical) {
                drawBox(hitPos.getX() - 1, hitPos.getY(), hitPos.getZ() - 1,
                        hitPos.getX() + 2, hitPos.getY() + 1.02, hitPos.getZ() + 2,
                        wr, wg, wb, 1.0f);
                drawBox(hitPos.getX() - 1, hitPos.getY() - 7, hitPos.getZ() - 1,
                        hitPos.getX() + 2, hitPos.getY() + 1, hitPos.getZ() + 2,
                        wr, wg, wb, 0.55f);
            } else {
                Direction fwd = hitSide.getOpposite();
                Direction side = fwd.getClockWise();
                BlockPos a = hitPos.relative(side, -1).below(1);
                BlockPos b = hitPos.relative(side, 1).above(1);
                drawBlockSpanBox(a, b, wr, wg, wb, 1.0f);
                drawBlockSpanBox(a, b.relative(fwd, 7), wr, wg, wb, 0.55f);
            }
            drawBox(hitPos.getX() + 0.05, hitPos.getY() + 0.05, hitPos.getZ() + 0.05,
                    hitPos.getX() + 0.95, hitPos.getY() + 0.95, hitPos.getZ() + 0.95,
                    blocked ? 1.0f : 0.2f, blocked ? 0.2f : 0.95f, blocked ? 0.2f : 1.0f, 1.0f);
        } else if (mode == WorkZone.MINE_MODE_ROOM) {
            drawBox(center.getX() - 4, center.getY(), center.getZ() - 4,
                    center.getX() + 4, center.getY() + 3, center.getZ() + 4,
                    wr, wg, wb, 1.0f);
            drawBox(center.getX() + 0.1, center.getY(), center.getZ() + 0.1,
                    center.getX() + 0.9, center.getY() + 0.35, center.getZ() + 0.9,
                    blocked ? 1.0f : 0.2f, blocked ? 0.2f : 0.95f, blocked ? 0.2f : 1.0f, 1.0f);
        } else if (mode == WorkZone.MINE_MODE_FLAT) {
            drawBox(center.getX() - 5, center.getY(), center.getZ() - 5,
                    center.getX() + 6, center.getY() + 0.15, center.getZ() + 6,
                    wr, wg, wb, 1.0f);
            drawBox(center.getX() - 5, center.getY(), center.getZ() - 5,
                    center.getX() + 6, center.getY() + 4.0, center.getZ() + 6,
                    wr, wg, wb, 0.5f);
            drawBox(center.getX() + 0.1, center.getY(), center.getZ() + 0.1,
                    center.getX() + 0.9, center.getY() + 1.0, center.getZ() + 0.9,
                    blocked ? 1.0f : 0.2f, blocked ? 0.2f : 0.95f, blocked ? 0.2f : 1.0f, 1.0f);
        } else if (mode == WorkZone.MINE_MODE_STAIRS) {
            Direction fwd = player.getDirection();
            Direction side = fwd.getClockWise();
            for (int step = 0; step < 8; step++) {
                BlockPos base = center.relative(fwd, step).below(step);
                BlockPos s1 = base.relative(side, -1);
                BlockPos s2 = base.relative(side, 1).above(3);
                drawBlockSpanBox(s1, s2, wr, wg, wb, step == 0 ? 1.0f : 0.65f);
            }
            drawBox(center.getX() + 0.1, center.getY(), center.getZ() + 0.1,
                    center.getX() + 0.9, center.getY() + 1.0, center.getZ() + 0.9,
                    blocked ? 1.0f : 0.2f, blocked ? 0.2f : 0.95f, blocked ? 0.2f : 1.0f, 1.0f);
        } else {
            drawBox(center.getX() - 4, center.getY() - 4, center.getZ() - 4,
                    center.getX() + 5, center.getY() + 0.15, center.getZ() + 5,
                    wr, wg, wb, 0.95f);
            drawBox(center.getX() - 3, center.getY() - 4, center.getZ() - 3,
                    center.getX() + 4, center.getY(), center.getZ() + 4,
                    wr, wg, wb, 0.55f);
        }
    }
}

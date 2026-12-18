package com.fabriccolonies.client.render;

import com.fabriccolonies.block.HutBlock;
import com.fabriccolonies.client.ClientColonyCache;
import com.fabriccolonies.colony.HutType;
import com.fabriccolonies.colony.WorkZone;
import com.fabriccolonies.item.BuildToolItem;
import com.fabriccolonies.item.WorkZoneMarkerItem;
import com.fabriccolonies.network.ColonySyncPayload;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * Renders clean 3D wireframe previews when holding:
 * 1) Any HutBlock -> Green/Red building footprint + Roof boundary + Gold door direction marker
 * 2) Mine Stairs Marker / Lumber Zone Marker -> Live square preview + all existing numbered zones!
 * 3) BuildToolItem -> Existing work zones + live square preview when bound
 */
public final class HutPlacementPreviewRenderer {
    private static int hudTickCounter = 0;

    private HutPlacementPreviewRenderer() {}

    public static void register() {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(HutPlacementPreviewRenderer::render);
        ClientTickEvents.END_CLIENT_TICK.register(HutPlacementPreviewRenderer::tickHudHint);
    }

    private static HutBlock getHeldHutBlock(PlayerEntity player) {
        ItemStack main = player.getMainHandStack();
        if (main.getItem() instanceof BlockItem bi && bi.getBlock() instanceof HutBlock hb) return hb;
        ItemStack off = player.getOffHandStack();
        if (off.getItem() instanceof BlockItem bi && bi.getBlock() instanceof HutBlock hb) return hb;
        return null;
    }

    private static ItemStack getHeldBuildTool(PlayerEntity player) {
        if (player.getMainHandStack().getItem() instanceof BuildToolItem) return player.getMainHandStack();
        if (player.getOffHandStack().getItem() instanceof BuildToolItem) return player.getOffHandStack();
        return ItemStack.EMPTY;
    }

    private static ItemStack getHeldMarkerStack(PlayerEntity player) {
        if (player.getMainHandStack().getItem() instanceof WorkZoneMarkerItem) return player.getMainHandStack();
        if (player.getOffHandStack().getItem() instanceof WorkZoneMarkerItem) return player.getOffHandStack();
        return ItemStack.EMPTY;
    }

    private static void tickHudHint(MinecraftClient client) {
        hudTickCounter++;
        if (hudTickCounter % 6 != 0) return;
        PlayerEntity player = client.player;
        if (player == null || client.world == null || client.currentScreen != null) return;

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
                if (client.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                    BlockPos c = (mode == WorkZone.MINE_MODE_TUNNEL) ? hit.getBlockPos() : hit.getBlockPos().up();
                    ColonySyncPayload.HutEntry ov = ClientColonyCache.findOverlappingHutForZone(c, checkR);
                    if (ov != null) {
                        player.sendMessage(Text.translatable("hud.fabriccolonies.zone_overlap",
                                HutType.byId(ov.hutTypeId()).getDisplayName()).formatted(Formatting.RED), true);
                        return;
                    }
                    if (mode == WorkZone.MINE_MODE_TUNNEL) {
                        boolean vert = (hit.getSide() == Direction.UP || hit.getSide() == Direction.DOWN);
                        Text orient = vert
                                ? Text.translatable("hud.fabriccolonies.orient_vertical")
                                : Text.translatable("hud.fabriccolonies.orient_horizontal",
                                    Text.translatable("direction.fabriccolonies." + hit.getSide().getOpposite().getName()));
                        player.sendMessage(Text.translatable("hud.fabriccolonies.mine_marker_3x3",
                                orient).formatted(Formatting.WHITE), true);
                        return;
                    }
                }
                player.sendMessage(Text.translatable("hud.fabriccolonies.mine_marker_hud",
                        Text.translatable(WorkZoneMarkerItem.modeTranslationKey(mode))).formatted(Formatting.WHITE), true);
                return;
            }

            int size = marker.getDefaultRadius() * 2 + 1;
            if (WorkZone.KIND_POND.equals(marker.getZoneKind())
                    && client.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                ColonySyncPayload.HutEntry ov = ClientColonyCache.findOverlappingHutForZone(hit.getBlockPos().up(), marker.getDefaultRadius());
                if (ov != null) {
                    player.sendMessage(Text.translatable("hud.fabriccolonies.zone_overlap",
                            HutType.byId(ov.hutTypeId()).getDisplayName()).formatted(Formatting.RED), true);
                    return;
                }
            }
            String key = WorkZone.KIND_POND.equals(marker.getZoneKind())
                    ? "hud.fabriccolonies.place_pond_marker"
                    : (WorkZone.KIND_PASTURE.equals(marker.getZoneKind())
                        ? "hud.fabriccolonies.place_pasture_marker"
                        : "hud.fabriccolonies.place_lumber_marker");
            player.sendMessage(Text.translatable(key, size, size).formatted(Formatting.AQUA), true);
            return;
        }

        ItemStack tool = getHeldBuildTool(player);
        if (!tool.isEmpty()) {
            HutType bound = BuildToolItem.getBoundHutType(tool);
            if (bound != null) {
                int size = (bound == HutType.LUMBERJACK ? 7 : 4) * 2 + 1;
                player.sendMessage(Text.translatable("hud.fabriccolonies.select_work_area",
                        bound.getDisplayName(), size, size).formatted(Formatting.AQUA), true);
                return;
            }
        }

        HutBlock hutBlock = getHeldHutBlock(player);
        if (hutBlock == null) return;
        if (!(client.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;

        BlockPos target = hit.getBlockPos().offset(hit.getSide());
        HutType type = hutBlock.getHutType();
        Direction facing = player.getHorizontalFacing().getOpposite();
        Text dirText = Text.translatable("direction.fabriccolonies." + facing.getName());

        if (type == HutType.TOWN_HALL) {
            if (ClientColonyCache.isTooCloseToExistingColony(target)) {
                player.sendMessage(Text.translatable("hud.fabriccolonies.preview_colony_too_close").formatted(Formatting.RED), true);
            } else {
                player.sendMessage(Text.translatable("hud.fabriccolonies.preview_ok", dirText).formatted(Formatting.GREEN), true);
            }
        } else {
            if (!ClientColonyCache.isInsideAnyColony(target)) {
                player.sendMessage(Text.translatable("hud.fabriccolonies.preview_no_colony").formatted(Formatting.RED), true);
            } else {
                ColonySyncPayload.HutEntry overlap = ClientColonyCache.findOverlappingHut(target, type);
                if (overlap != null) {
                    player.sendMessage(Text.translatable("hud.fabriccolonies.preview_overlap",
                            HutType.byId(overlap.hutTypeId()).getDisplayName()).formatted(Formatting.RED), true);
                } else {
                    player.sendMessage(Text.translatable("hud.fabriccolonies.preview_ok", dirText).formatted(Formatting.GREEN), true);
                }
            }
        }
    }

    private static void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        PlayerEntity player = client.player;
        if (player == null || client.world == null) return;

        MatrixStack matrices = context.matrixStack();
        VertexConsumerProvider consumers = context.consumers();
        if (matrices == null || consumers == null) return;

        ItemStack markerStack = getHeldMarkerStack(player);
        WorkZoneMarkerItem marker = (!markerStack.isEmpty() && markerStack.getItem() instanceof WorkZoneMarkerItem m) ? m : null;
        ItemStack buildTool = getHeldBuildTool(player);
        HutBlock hutBlock = getHeldHutBlock(player);
        if (marker == null && buildTool.isEmpty() && hutBlock == null) return;

        Vec3d cam = context.camera().getPos();
        matrices.push();
        matrices.translate(-cam.x, -cam.y, -cam.z);
        RenderSystem.disableDepthTest();
        VertexConsumer lines = consumers.getBuffer(RenderLayer.getLines());

        // A) Draw all existing numbered Mine & Lumber zones whenever holding a Marker or BuildTool
        if (marker != null || !buildTool.isEmpty()) {
            for (ColonySyncPayload.WorkZoneEntry zone : ClientColonyCache.getWorkZones()) {
                BlockPos c = zone.center();
                int r = zone.radius();
                boolean isLumber = HutType.byId(zone.hutTypeId()) == HutType.LUMBERJACK;
                WorldRenderer.drawBox(matrices, lines,
                        c.getX() - r, c.getY(), c.getZ() - r,
                        c.getX() + r + 1, c.getY() + 1.5, c.getZ() + r + 1,
                        isLumber ? 0.3f : 0.2f, isLumber ? 0.95f : 0.65f, isLumber ? 0.3f : 1.0f, 0.7f);
            }
        }

        // B) Live Marker 3D preview right where the player's crosshair is aiming!
        if (marker != null && client.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            if (WorkZone.KIND_MINE.equals(marker.getZoneKind())) {
                renderMineMarkerWhitePreview(matrices, lines, player, hit, WorkZoneMarkerItem.getMarkerMode(markerStack));
            } else {
                BlockPos c = hit.getBlockPos().up();
                int r = marker.getDefaultRadius();
                boolean isLumber = WorkZone.KIND_LUMBER.equals(marker.getZoneKind());
                boolean isPond = WorkZone.KIND_POND.equals(marker.getZoneKind());
                boolean blocked = (!isLumber && ClientColonyCache.findOverlappingHutForZone(c, r) != null);
                float cr = blocked ? 1.0f : (isLumber ? 0.35f : (isPond ? 0.1f : 0.1f));
                float cg = blocked ? 0.15f : (isLumber ? 1.0f : (isPond ? 0.75f : 0.85f));
                float cb = blocked ? 0.15f : (isLumber ? 0.25f : 1.0f);
                WorldRenderer.drawBox(matrices, lines,
                        c.getX() - r, c.getY(), c.getZ() - r,
                        c.getX() + r + 1, c.getY() + 2.0, c.getZ() + r + 1,
                        cr, cg, cb, 1.0f);
                WorldRenderer.drawBox(matrices, lines,
                        c.getX() + 0.15, c.getY(), c.getZ() + 0.15,
                        c.getX() + 0.85, c.getY() + 2.5, c.getZ() + 0.85,
                        1.0f, blocked ? 0.15f : 0.85f, blocked ? 0.15f : 0.1f, 1.0f);
            }
        }

        // C) Bound BuildTool preview
        if (!buildTool.isEmpty()) {
            HutType bound = BuildToolItem.getBoundHutType(buildTool);
            if (bound != null && client.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                BlockPos c = hit.getBlockPos().up();
                int r = (bound == HutType.LUMBERJACK) ? 7 : 4;
                boolean isLumber = bound == HutType.LUMBERJACK;
                WorldRenderer.drawBox(matrices, lines,
                        c.getX() - r, c.getY(), c.getZ() - r,
                        c.getX() + r + 1, c.getY() + 2.0, c.getZ() + r + 1,
                        isLumber ? 0.4f : 0.1f, isLumber ? 1.0f : 0.85f, isLumber ? 0.2f : 1.0f, 1.0f);
            }
        }

        // D) Hut Block placement preview
        if (hutBlock != null && client.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos target = hit.getBlockPos().offset(hit.getSide());
            HutType type = hutBlock.getHutType();
            Direction facing = player.getHorizontalFacing().getOpposite();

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

            WorldRenderer.drawBox(matrices, lines,
                    target.getX() - half, target.getY(), target.getZ() - half,
                    target.getX() + half + 1, target.getY() + 4, target.getZ() + half + 1,
                    r, g, b, 0.95f);

            WorldRenderer.drawBox(matrices, lines,
                    target.getX() - roofHalf, target.getY() + 0.02, target.getZ() - roofHalf,
                    target.getX() + roofHalf + 1, target.getY() + 0.35, target.getZ() + roofHalf + 1,
                    valid ? 0.25f : 1.0f, valid ? 0.85f : 0.15f, valid ? 1.0f : 0.15f, 0.8f);

            BlockPos doorPos = target.offset(facing, half);
            WorldRenderer.drawBox(matrices, lines,
                    doorPos.getX() + 0.05, doorPos.getY(), doorPos.getZ() + 0.05,
                    doorPos.getX() + 0.95, doorPos.getY() + 2.0, doorPos.getZ() + 0.95,
                    1.0f, 0.85f, 0.1f, 1.0f);

            BlockPos entryStep = target.offset(facing, half + 1);
            WorldRenderer.drawBox(matrices, lines,
                    entryStep.getX() + 0.15, entryStep.getY() - 0.1, entryStep.getZ() + 0.15,
                    entryStep.getX() + 0.85, entryStep.getY() + 0.25, entryStep.getZ() + 0.85,
                    1.0f, 0.85f, 0.1f, 0.95f);

            if (overlap != null) {
                int oHalf = overlap.footprintSize() / 2 + 1;
                BlockPos op = overlap.pos();
                WorldRenderer.drawBox(matrices, lines,
                        op.getX() - oHalf, op.getY(), op.getZ() - oHalf,
                        op.getX() + oHalf + 1, op.getY() + 1.0, op.getZ() + oHalf + 1,
                        1.0f, 0.15f, 0.15f, 0.9f);
            }
        }

        RenderSystem.enableDepthTest();
        matrices.pop();
    }

    /**
     * Draws a crisp 3D WHITE wireframe excavation preview centered on the player's crosshair block!
     * - Mode 0 (3x3): aims at ground -> vertical 3x3 shaft; aims at wall -> horizontal 3x3 tunnel!
     * - Mode 1 (8x8x3 Room): centered 3D 8x8x3 chamber wireframe!
     * - Mode 2 (11x11 Flatten): centered 11x11 ground frame + vertical level guides!
     * - Mode 3 (3x4 Straight Stairs): 8 descending 3-wide x 4-high stepped frames!
     * - Mode 4 (9x9 Quarry): 9x9 outer frame + 7x7 inner pit preview!
     */
    private static void renderMineMarkerWhitePreview(MatrixStack matrices, VertexConsumer lines,
                                                     PlayerEntity player, BlockHitResult hit, int mode) {
        BlockPos hitPos = hit.getBlockPos();
        Direction hitSide = hit.getSide();
        int checkR = switch (mode) {
            case WorkZone.MINE_MODE_TUNNEL -> 1;
            case WorkZone.MINE_MODE_FLAT -> 5;
            case WorkZone.MINE_MODE_STAIRS -> 2;
            default -> 4;
        };
        BlockPos center = (mode == WorkZone.MINE_MODE_TUNNEL) ? hitPos : hitPos.up();
        boolean blocked = ClientColonyCache.findOverlappingHutForZone(center, checkR) != null;

        float wr = 1.0f;
        float wg = blocked ? 0.2f : 1.0f;
        float wb = blocked ? 0.2f : 1.0f;

        if (mode == WorkZone.MINE_MODE_TUNNEL) {
            boolean vertical = (hitSide == Direction.UP || hitSide == Direction.DOWN);
            if (vertical) {
                // Vertical 3x3 shaft centered on aimed ground block!
                WorldRenderer.drawBox(matrices, lines,
                        hitPos.getX() - 1, hitPos.getY(), hitPos.getZ() - 1,
                        hitPos.getX() + 2, hitPos.getY() + 1.02, hitPos.getZ() + 2,
                        wr, wg, wb, 1.0f);
                WorldRenderer.drawBox(matrices, lines,
                        hitPos.getX() - 1, hitPos.getY() - 7, hitPos.getZ() - 1,
                        hitPos.getX() + 2, hitPos.getY() + 1, hitPos.getZ() + 2,
                        wr, wg, wb, 0.55f);
            } else {
                // Horizontal 3x3 tunnel centered on aimed wall block, going straight INTO the wall!
                Direction fwd = hitSide.getOpposite();
                Direction side = fwd.rotateYClockwise();
                BlockPos a = hitPos.offset(side, -1).down(1);
                BlockPos b = hitPos.offset(side, 1).up(1);
                // Entrance 3x3 face right on the wall
                drawBlockSpanBox(matrices, lines, a, b, wr, wg, wb, 1.0f);
                // 3D tunnel tube extending 8 blocks into the wall
                BlockPos bDeep = b.offset(fwd, 7);
                drawBlockSpanBox(matrices, lines, a, bDeep, wr, wg, wb, 0.55f);
            }
            // Highlight aimed center block in bright gold/cyan
            WorldRenderer.drawBox(matrices, lines,
                    hitPos.getX() + 0.05, hitPos.getY() + 0.05, hitPos.getZ() + 0.05,
                    hitPos.getX() + 0.95, hitPos.getY() + 0.95, hitPos.getZ() + 0.95,
                    blocked ? 1.0f : 0.2f, blocked ? 0.2f : 0.95f, blocked ? 0.2f : 1.0f, 1.0f);
        } else if (mode == WorkZone.MINE_MODE_ROOM) {
            // Centered 8x8x3 3D room wireframe!
            WorldRenderer.drawBox(matrices, lines,
                    center.getX() - 4, center.getY(), center.getZ() - 4,
                    center.getX() + 4, center.getY() + 3, center.getZ() + 4,
                    wr, wg, wb, 1.0f);
            WorldRenderer.drawBox(matrices, lines,
                    center.getX() + 0.1, center.getY(), center.getZ() + 0.1,
                    center.getX() + 0.9, center.getY() + 0.35, center.getZ() + 0.9,
                    blocked ? 1.0f : 0.2f, blocked ? 0.2f : 0.95f, blocked ? 0.2f : 1.0f, 1.0f);
        } else if (mode == WorkZone.MINE_MODE_FLAT) {
            // Centered 11x11 ground level frame + 4-block vertical shaving guide!
            WorldRenderer.drawBox(matrices, lines,
                    center.getX() - 5, center.getY(), center.getZ() - 5,
                    center.getX() + 6, center.getY() + 0.15, center.getZ() + 6,
                    wr, wg, wb, 1.0f);
            WorldRenderer.drawBox(matrices, lines,
                    center.getX() - 5, center.getY(), center.getZ() - 5,
                    center.getX() + 6, center.getY() + 4.0, center.getZ() + 6,
                    wr, wg, wb, 0.5f);
            WorldRenderer.drawBox(matrices, lines,
                    center.getX() + 0.1, center.getY(), center.getZ() + 0.1,
                    center.getX() + 0.9, center.getY() + 1.0, center.getZ() + 0.9,
                    blocked ? 1.0f : 0.2f, blocked ? 0.2f : 0.95f, blocked ? 0.2f : 1.0f, 1.0f);
        } else if (mode == WorkZone.MINE_MODE_STAIRS) {
            // 3-wide x 4-high straight descending staircase (8-step live wireframe preview!)
            Direction fwd = player.getHorizontalFacing();
            Direction side = fwd.rotateYClockwise();
            for (int step = 0; step < 8; step++) {
                BlockPos base = center.offset(fwd, step).down(step);
                BlockPos s1 = base.offset(side, -1);
                BlockPos s2 = base.offset(side, 1).up(3);
                float alpha = (step == 0) ? 1.0f : 0.65f;
                drawBlockSpanBox(matrices, lines, s1, s2, wr, wg, wb, alpha);
            }
            WorldRenderer.drawBox(matrices, lines,
                    center.getX() + 0.1, center.getY(), center.getZ() + 0.1,
                    center.getX() + 0.9, center.getY() + 1.0, center.getZ() + 0.9,
                    blocked ? 1.0f : 0.2f, blocked ? 0.2f : 0.95f, blocked ? 0.2f : 1.0f, 1.0f);
        } else {
            // 9x9 Quarry outer frame + 7x7 pit wireframe
            WorldRenderer.drawBox(matrices, lines,
                    center.getX() - 4, center.getY() - 4, center.getZ() - 4,
                    center.getX() + 5, center.getY() + 0.15, center.getZ() + 5,
                    wr, wg, wb, 0.95f);
            WorldRenderer.drawBox(matrices, lines,
                    center.getX() - 3, center.getY() - 4, center.getZ() - 3,
                    center.getX() + 4, center.getY(), center.getZ() + 4,
                    wr, wg, wb, 0.55f);
        }
    }

    private static void drawBlockSpanBox(MatrixStack matrices, VertexConsumer lines,
                                         BlockPos p1, BlockPos p2, float r, float g, float b, float a) {
        int minX = Math.min(p1.getX(), p2.getX());
        int minY = Math.min(p1.getY(), p2.getY());
        int minZ = Math.min(p1.getZ(), p2.getZ());
        int maxX = Math.max(p1.getX(), p2.getX()) + 1;
        int maxY = Math.max(p1.getY(), p2.getY()) + 1;
        int maxZ = Math.max(p1.getZ(), p2.getZ()) + 1;
        WorldRenderer.drawBox(matrices, lines, minX, minY, minZ, maxX, maxY, maxZ, r, g, b, a);
    }
}

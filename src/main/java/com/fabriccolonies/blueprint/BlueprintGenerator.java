package com.fabriccolonies.blueprint;

import com.fabriccolonies.colony.HutType;
import net.minecraft.block.*;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.DoorHinge;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Generates cozy, medieval cottage-style multi-level structures around each Hut Block.
 * - Hut Block at (0, 0, 0) is NEVER overwritten.
 * - Uses horizontal log beams (Axis.X on North/South walls, Axis.Z on East/West walls) and vertical corner pillars.
 * - Uses connected Glass Panes on all side/back windows AND an attic gable window from Level 1 onward.
 * - Features a real Oak Door in the South entrance flanked by properly wall-mounted torches.
 * - Builds a stepped, wrapped stair roof (or crenellated stone watchtower for Guard Towers).
 * - Terraces a clean foundation (y = -2) so huts sit cleanly on gentle slopes.
 */
public final class BlueprintGenerator {
    private BlueprintGenerator() {}

    public static ColonyBlueprint generate(HutType type, int rawLevel) {
        int level = Math.max(1, Math.min(type.getMaxLevel(), rawLevel));
        List<ColonyBlueprint.BlockPlacement> list = new ArrayList<>();

        int half = type.getFootprintSize() / 2; // 2 for 5x5, 3 for 7x7
        int wallHeight = switch (type) {
            case GUARD_TOWER -> 4 + level; // 5..9 blocks tall watchtower
            case TOWN_HALL -> 4 + (level >= 3 ? 1 : 0);
            case WAREHOUSE -> 4;
            default -> 3 + (level >= 4 ? 1 : 0);
        };

        BlockState supportStone = Blocks.COBBLESTONE.getDefaultState();
        BlockState floor = getFloorBlock(type, level);
        BlockState pillarVertical = getPillarBlock(type, level, Direction.Axis.Y);
        BlockState beamX = getPillarBlock(type, level, Direction.Axis.X);
        BlockState beamZ = getPillarBlock(type, level, Direction.Axis.Z);
        BlockState wall = getWallBlock(type, level);
        BlockState baseTrim = getAccentBlock(type, level);
        BlockState roofStair = getRoofStairBlock(type, level);
        BlockState roofPlank = getRoofPlankBlock(type, level);
        BlockState roofSlab = getRoofSlabBlock(type, level);
        BlockState glassEW = Blocks.GLASS_PANE.getDefaultState()
                .with(HorizontalConnectingBlock.EAST, true)
                .with(HorizontalConnectingBlock.WEST, true);
        BlockState glassNS = Blocks.GLASS_PANE.getDefaultState()
                .with(HorizontalConnectingBlock.NORTH, true)
                .with(HorizontalConnectingBlock.SOUTH, true);

        // 1. Sub-foundation (y = -2) & gentle perimeter terrace so huts sit neatly on slopes
        for (int x = -half - 1; x <= half + 1; x++) {
            for (int z = -half - 1; z <= half + 1; z++) {
                boolean inside = Math.abs(x) <= half && Math.abs(z) <= half;
                add(list, x, -2, z, inside ? supportStone : Blocks.DIRT.getDefaultState());
            }
        }

        // 2. Main Floor (y = -1) + neat stone entry landing in front of the door
        for (int x = -half; x <= half; x++) {
            for (int z = -half; z <= half; z++) {
                boolean isBorder = Math.abs(x) == half || Math.abs(z) == half;
                add(list, x, -1, z, isBorder ? baseTrim : floor);
            }
        }
        add(list, -1, -1, half + 1, baseTrim);
        add(list, 0, -1, half + 1, baseTrim);
        add(list, 1, -1, half + 1, baseTrim);

        // 3. Clear interior & roof envelope air cleanly
        int clearTop = wallHeight + half + 4;
        for (int y = 0; y <= clearTop; y++) {
            for (int x = -half - 1; x <= half + 1; x++) {
                for (int z = -half - 1; z <= half + 1; z++) {
                    if (x == 0 && y == 0 && z == 0) continue; // preserve Hut Block!
                    add(list, x, y, z, Blocks.AIR.getDefaultState());
                }
            }
        }

        // 4. Walls, vertical corner pillars, horizontal top beams, and Glass Pane windows
        for (int y = 0; y < wallHeight; y++) {
            for (int x = -half; x <= half; x++) {
                for (int z = -half; z <= half; z++) {
                    if (x == 0 && y == 0 && z == 0) continue;
                    boolean onXEdge = Math.abs(x) == half;
                    boolean onZEdge = Math.abs(z) == half;
                    if (!onXEdge && !onZEdge) continue;

                    // Front doorway opening on South wall (z == half, x == 0, y == 0..1) — Oak Door placed after walls
                    if (z == half && x == 0 && (y == 0 || y == 1)) {
                        continue;
                    }

                    // Corner vertical pillars
                    if (onXEdge && onZEdge) {
                        add(list, x, y, z, pillarVertical);
                        continue;
                    }

                    // Top horizontal cross-beam (Axis.X on North/South walls, Axis.Z on East/West walls!)
                    if (y == wallHeight - 1) {
                        add(list, x, y, z, onZEdge ? beamX : beamZ);
                        continue;
                    }

                    // Framed Glass Pane windows at y == 1 (and upper slits on guard towers)
                    boolean isWindowHeight = (y == 1) || (type == HutType.GUARD_TOWER && y == wallHeight - 2);
                    boolean isSideWindow = onXEdge && (z == 0 || (half >= 3 && Math.abs(z) == 2));
                    boolean isBackWindow = onZEdge && z == -half && (x == 0 || (half >= 3 && Math.abs(x) == 2));

                    if (isWindowHeight && (isSideWindow || isBackWindow)) {
                        add(list, x, y, z, isBackWindow ? glassEW : glassNS);
                    } else if (y == 0) {
                        add(list, x, y, z, baseTrim);
                    } else {
                        add(list, x, y, z, wall);
                    }
                }
            }
        }

        // 5. Roof: Crenellated Watchtower for Guard Tower, Stepped Cottage Roof with Attic Glass Window for all others!
        if (type == HutType.GUARD_TOWER) {
            buildGuardTowerTop(list, half, wallHeight, baseTrim, pillarVertical, level);
        } else {
            buildCottageRoof(list, half, wallHeight, roofStair, roofPlank, roofSlab, wall, baseTrim, glassEW, level);
        }

        // 6. Real Oak Door in the South entrance (placed after floor & wall frame!)
        BlockState doorBase = Blocks.OAK_DOOR.getDefaultState()
                .with(DoorBlock.FACING, Direction.NORTH)
                .with(DoorBlock.HINGE, DoorHinge.LEFT)
                .with(DoorBlock.OPEN, false);
        add(list, 0, 0, half, doorBase.with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        add(list, 0, 1, half, doorBase.with(DoorBlock.HALF, DoubleBlockHalf.UPPER));

        // 7. Wall-mounted torches flanking the doorway (attached to solid South wall at (-1,1,half) & (1,1,half))
        BlockState southWallTorch = Blocks.WALL_TORCH.getDefaultState().with(WallTorchBlock.FACING, Direction.SOUTH);
        add(list, -1, 1, half + 1, southWallTorch);
        add(list, 1, 1, half + 1, southWallTorch);

        // Interior floor-mounted lanterns/torches on solid floor blocks
        BlockState interiorLight = level >= 2
                ? Blocks.LANTERN.getDefaultState()
                : Blocks.TORCH.getDefaultState();
        add(list, -half + 1, 0, -half + 1, interiorLight);
        add(list, half - 1, 0, -half + 1, interiorLight);

        // 8. Signature job furniture
        addSignatureFurniture(list, type, level, half);

        return new ColonyBlueprint(type, level, list, getMaterialCost(type, level));
    }

    /**
     * Builds a clean 4-sided hipped pyramid roof made purely of matching stairs
     * with a single matching slab capping the peak (0, wallHeight + overhang, 0).
     */
    private static void buildCottageRoof(List<ColonyBlueprint.BlockPlacement> list, int half, int wallHeight,
                                         BlockState roofStair, BlockState roofPlank, BlockState roofSlab,
                                         BlockState wall, BlockState ridgeAccent, BlockState glassEW, int level) {
        int overhang = half + 1;

        for (int step = 0; step < overhang; step++) {
            int y = wallHeight + step;
            int r = overhang - step;

            // Place West & East slopes (including corners) FIRST, then North & South slopes SECOND
            // so Minecraft's native neighbor updates snap all 4 corners into smooth outer corner stairs!
            for (int z = -r; z <= r; z++) {
                add(list, -r, y, z, roofStair.with(StairsBlock.FACING, Direction.EAST).with(StairsBlock.HALF, BlockHalf.BOTTOM));
                add(list, r, y, z, roofStair.with(StairsBlock.FACING, Direction.WEST).with(StairsBlock.HALF, BlockHalf.BOTTOM));
            }
            for (int x = -r + 1; x <= r - 1; x++) {
                add(list, x, y, -r, roofStair.with(StairsBlock.FACING, Direction.SOUTH).with(StairsBlock.HALF, BlockHalf.BOTTOM));
                add(list, x, y, r, roofStair.with(StairsBlock.FACING, Direction.NORTH).with(StairsBlock.HALF, BlockHalf.BOTTOM));
            }
        }

        // Single matching bottom slab right at the apex
        add(list, 0, wallHeight + overhang, 0, roofSlab.with(SlabBlock.TYPE, SlabType.BOTTOM));
    }

    private static void buildGuardTowerTop(List<ColonyBlueprint.BlockPlacement> list, int half, int wallHeight,
                                           BlockState baseTrim, BlockState pillar, int level) {
        for (int x = -half - 1; x <= half + 1; x++) {
            for (int z = -half - 1; z <= half + 1; z++) {
                boolean isCorner = Math.abs(x) == half + 1 && Math.abs(z) == half + 1;
                if (isCorner) continue;
                add(list, x, wallHeight, z, baseTrim);
            }
        }
        for (int x = -half; x <= half; x++) {
            for (int z = -half; z <= half; z++) {
                boolean onEdge = Math.abs(x) == half || Math.abs(z) == half;
                if (!onEdge) continue;
                if ((Math.abs(x) + Math.abs(z)) % 2 == 0) {
                    add(list, x, wallHeight + 1, z, pillar);
                } else {
                    add(list, x, wallHeight + 1, z, Blocks.COBBLESTONE_WALL.getDefaultState());
                }
            }
        }
        BlockState lantern = Blocks.LANTERN.getDefaultState();
        add(list, -half, wallHeight + 2, -half, lantern);
        add(list, half, wallHeight + 2, -half, lantern);
        add(list, -half, wallHeight + 2, half, lantern);
        add(list, half, wallHeight + 2, half, lantern);

        if (level >= 4) {
            BlockState fence = Blocks.SPRUCE_FENCE.getDefaultState();
            add(list, -half, wallHeight + 2, 0, fence);
            add(list, half, wallHeight + 2, 0, fence);
        }
    }

    private static void addSignatureFurniture(List<ColonyBlueprint.BlockPlacement> list, HutType type,
                                              int level, int half) {
        switch (type) {
            case TOWN_HALL -> {
                add(list, -half + 1, 0, 0, Blocks.BOOKSHELF.getDefaultState());
                add(list, half - 1, 0, 0, Blocks.BOOKSHELF.getDefaultState());
                add(list, 0, 0, -half + 1, Blocks.LECTERN.getDefaultState());
                if (level >= 2) {
                    add(list, -half + 1, 1, 0, Blocks.BOOKSHELF.getDefaultState());
                    add(list, half - 1, 1, 0, Blocks.BOOKSHELF.getDefaultState());
                }
                if (level >= 4) {
                    add(list, 0, 0, -half + 2, Blocks.GOLD_BLOCK.getDefaultState());
                }
            }
            case BUILDER -> {
                add(list, -half + 1, 0, 0, Blocks.CRAFTING_TABLE.getDefaultState());
                add(list, half - 1, 0, 0, Blocks.STONECUTTER.getDefaultState());
                add(list, 0, 0, -half + 1, Blocks.BARREL.getDefaultState());
            }
            case LUMBERJACK -> {
                add(list, -half + 1, 0, 0, Blocks.CRAFTING_TABLE.getDefaultState());
                add(list, half - 1, 0, 0, Blocks.OAK_LOG.getDefaultState());
                add(list, 0, 0, -half + 1, Blocks.BARREL.getDefaultState());
                if (level >= 2) {
                    add(list, half - 1, 1, 0, Blocks.OAK_LOG.getDefaultState());
                }
            }
            case MINER -> {
                add(list, -half + 1, 0, 0, Blocks.FURNACE.getDefaultState());
                add(list, half - 1, 0, 0, Blocks.BLAST_FURNACE.getDefaultState());
                add(list, 0, 0, -half + 1, Blocks.BARREL.getDefaultState());
                if (level >= 3) {
                    add(list, -half + 1, 1, 0, Blocks.ANVIL.getDefaultState());
                }
            }
            case FARMER -> {
                add(list, -half + 1, 0, 0, Blocks.COMPOSTER.getDefaultState());
                add(list, half - 1, 0, 0, Blocks.HAY_BLOCK.getDefaultState());
                add(list, 0, 0, -half + 1, Blocks.BARREL.getDefaultState());
                if (level >= 2) {
                    add(list, half - 1, 1, 0, Blocks.HAY_BLOCK.getDefaultState());
                }
            }
            case GUARD_TOWER -> {
                add(list, -half + 1, 0, 0, Blocks.SMITHING_TABLE.getDefaultState());
                add(list, half - 1, 0, 0, Blocks.BARREL.getDefaultState());
                add(list, 0, 0, -half + 1, Blocks.GRINDSTONE.getDefaultState());
            }
            case CITIZEN_HOUSE -> {
                add(list, -half + 1, 0, 0, Blocks.CRAFTING_TABLE.getDefaultState());
                add(list, half - 1, 0, 0, Blocks.BOOKSHELF.getDefaultState());
                add(list, 0, 0, -half + 1, Blocks.BARREL.getDefaultState());
                if (level >= 2) {
                    add(list, half - 1, 1, 0, Blocks.FLOWER_POT.getDefaultState());
                }
            }
            case WAREHOUSE -> {
                for (int dx = -half + 1; dx <= half - 1; dx += 2) {
                    if (dx == 0) continue;
                    add(list, dx, 0, -half + 1, Blocks.BARREL.getDefaultState());
                    add(list, dx, 1, -half + 1, Blocks.BARREL.getDefaultState());
                    if (level >= 2) {
                        add(list, dx, 0, 0, Blocks.BARREL.getDefaultState());
                    }
                    if (level >= 3) {
                        add(list, dx, 1, 0, Blocks.BARREL.getDefaultState());
                    }
                }
            }
        }
    }

    public static Map<Item, Integer> getMaterialCost(HutType type, int level) {
        Map<Item, Integer> cost = new LinkedHashMap<>();
        int scale = type.getFootprintSize() == 7 ? 2 : 1;
        int planks = (12 + level * 6) * scale;
        int cobble = (8 + level * 6) * scale;

        cost.put(Items.OAK_PLANKS, planks);
        cost.put(Items.COBBLESTONE, cobble);

        if (level >= 2) {
            cost.put(Items.OAK_LOG, 4 * scale);
        }
        if (level >= 3) {
            cost.put(Items.IRON_INGOT, 2 * level);
        }
        if (level >= 5) {
            cost.put(Items.GOLD_INGOT, 4);
        }
        return cost;
    }

    private static BlockState getFloorBlock(HutType type, int level) {
        if (level >= 4) return Blocks.STONE_BRICKS.getDefaultState();
        if (type == HutType.MINER || type == HutType.GUARD_TOWER) return Blocks.COBBLESTONE.getDefaultState();
        return level >= 2 ? Blocks.SPRUCE_PLANKS.getDefaultState() : Blocks.OAK_PLANKS.getDefaultState();
    }

    private static BlockState getPillarBlock(HutType type, int level, Direction.Axis axis) {
        if (level >= 4) return Blocks.POLISHED_DEEPSLATE.getDefaultState();
        if (type == HutType.GUARD_TOWER || type == HutType.MINER) return Blocks.STONE_BRICKS.getDefaultState();
        BlockState log = level >= 3 ? Blocks.SPRUCE_LOG.getDefaultState() : Blocks.OAK_LOG.getDefaultState();
        return log.with(PillarBlock.AXIS, axis);
    }

    private static BlockState getWallBlock(HutType type, int level) {
        if (type == HutType.GUARD_TOWER) {
            return level >= 3 ? Blocks.STONE_BRICKS.getDefaultState() : Blocks.COBBLESTONE.getDefaultState();
        }
        if (type == HutType.MINER) {
            return level >= 2 ? Blocks.STONE_BRICKS.getDefaultState() : Blocks.COBBLESTONE.getDefaultState();
        }
        if (level >= 4) return Blocks.SMOOTH_STONE.getDefaultState();
        if (level >= 3) return Blocks.BIRCH_PLANKS.getDefaultState();
        return Blocks.OAK_PLANKS.getDefaultState();
    }

    private static BlockState getAccentBlock(HutType type, int level) {
        if (level >= 3) return Blocks.STONE_BRICKS.getDefaultState();
        return Blocks.COBBLESTONE.getDefaultState();
    }

    private static BlockState getRoofStairBlock(HutType type, int level) {
        if (level >= 4) return Blocks.DEEPSLATE_TILE_STAIRS.getDefaultState();
        if (type == HutType.MINER) return Blocks.COBBLESTONE_STAIRS.getDefaultState();
        if (level >= 2) return Blocks.SPRUCE_STAIRS.getDefaultState();
        return Blocks.OAK_STAIRS.getDefaultState();
    }

    private static BlockState getRoofPlankBlock(HutType type, int level) {
        if (level >= 4) return Blocks.DEEPSLATE_TILES.getDefaultState();
        if (type == HutType.MINER) return Blocks.STONE_BRICKS.getDefaultState();
        if (level >= 2) return Blocks.SPRUCE_PLANKS.getDefaultState();
        return Blocks.OAK_PLANKS.getDefaultState();
    }

    private static BlockState getRoofSlabBlock(HutType type, int level) {
        if (level >= 4) return Blocks.DEEPSLATE_TILE_SLAB.getDefaultState();
        if (type == HutType.MINER) return Blocks.STONE_BRICK_SLAB.getDefaultState();
        if (level >= 2) return Blocks.SPRUCE_SLAB.getDefaultState();
        return Blocks.OAK_SLAB.getDefaultState();
    }

    private static void add(List<ColonyBlueprint.BlockPlacement> list, int x, int y, int z, BlockState state) {
        list.add(new ColonyBlueprint.BlockPlacement(new BlockPos(x, y, z), state));
    }
}

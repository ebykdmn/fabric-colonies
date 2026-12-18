package com.fabriccolonies.blueprint;

import com.fabriccolonies.colony.ColonyTheme;
import com.fabriccolonies.colony.HutType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Generates compact, cozy, 100% pure-vanilla multi-level structures around each Hut Block.
 * Supports 5 vanilla architectural themes (Oak, Spruce, Birch, Stone, Desert) and 4 horizontal orientations.
 */
public final class BlueprintGenerator {
    private BlueprintGenerator() {}

    public static ColonyBlueprint generate(HutType type, int rawLevel) {
        return generate(type, rawLevel, ColonyTheme.OAK, Direction.SOUTH);
    }

    public static ColonyBlueprint generate(HutType type, int rawLevel, ColonyTheme theme, Direction facing) {
        ColonyTheme activeTheme = theme != null ? theme : ColonyTheme.OAK;
        Direction activeFacing = (facing != null && facing.getAxis().isHorizontal()) ? facing : Direction.SOUTH;

        int level = Math.max(1, Math.min(type.getMaxLevel(), rawLevel));
        List<ColonyBlueprint.BlockPlacement> list = new ArrayList<>();

        int half = type.getFootprintSize() / 2; // 2 for 5x5, 3 for 7x7
        int wallHeight = switch (type) {
            case GUARD_TOWER -> 4 + level; // 5..9 blocks tall watchtower
            case TOWN_HALL -> 4 + (level >= 3 ? 1 : 0);
            case WAREHOUSE -> 4;
            default -> 3 + (level >= 4 ? 1 : 0);
        };

        BlockState floor = getFloorBlock(type, level, activeTheme);
        BlockState pillarVertical = getPillarBlock(type, level, activeTheme, Direction.Axis.Y);
        BlockState beamX = getPillarBlock(type, level, activeTheme, Direction.Axis.X);
        BlockState beamZ = getPillarBlock(type, level, activeTheme, Direction.Axis.Z);
        BlockState wall = getWallBlock(type, level, activeTheme);
        BlockState baseTrim = getAccentBlock(type, level, activeTheme);
        BlockState roofStair = getRoofStairBlock(type, level, activeTheme);
        BlockState roofSlab = getRoofSlabBlock(type, level, activeTheme);
        BlockState doorBlock = getDoorBlock(activeTheme);
        BlockState glassEW = Blocks.GLASS_PANE.defaultBlockState()
                .setValue(CrossCollisionBlock.EAST, true)
                .setValue(CrossCollisionBlock.WEST, true);
        BlockState glassNS = Blocks.GLASS_PANE.defaultBlockState()
                .setValue(CrossCollisionBlock.NORTH, true)
                .setValue(CrossCollisionBlock.SOUTH, true);

        // 1. Main Floor (y = -1) + neat stone entry landing in front of the door
        for (int x = -half; x <= half; x++) {
            for (int z = -half; z <= half; z++) {
                boolean isBorder = Math.abs(x) == half || Math.abs(z) == half;
                add(list, x, -1, z, isBorder ? baseTrim : floor);
            }
        }
        add(list, -1, -1, half + 1, baseTrim);
        add(list, 0, -1, half + 1, baseTrim);
        add(list, 1, -1, half + 1, baseTrim);

        // 2. Clear interior & roof envelope air cleanly
        int clearTop = wallHeight + half + 4;
        for (int y = 0; y <= clearTop; y++) {
            for (int x = -half - 1; x <= half + 1; x++) {
                for (int z = -half - 1; z <= half + 1; z++) {
                    if (x == 0 && y == 0 && z == 0) continue; // preserve Hut Block!
                    add(list, x, y, z, Blocks.AIR.defaultBlockState());
                }
            }
        }

        // 3. Walls, vertical corner pillars, horizontal top beams, and Glass Pane windows
        for (int y = 0; y < wallHeight; y++) {
            for (int x = -half; x <= half; x++) {
                for (int z = -half; z <= half; z++) {
                    if (x == 0 && y == 0 && z == 0) continue;
                    boolean onXEdge = Math.abs(x) == half;
                    boolean onZEdge = Math.abs(z) == half;
                    if (!onXEdge && !onZEdge) continue;

                    // Front doorway opening on South wall (z == half, x == 0, y == 0..1)
                    if (z == half && x == 0 && (y == 0 || y == 1)) {
                        continue;
                    }

                    // Corner vertical pillars
                    if (onXEdge && onZEdge) {
                        add(list, x, y, z, pillarVertical);
                        continue;
                    }

                    // Top horizontal cross-beam (Axis.X on North/South walls, Axis.Z on East/West walls)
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

        // 4. Roof: Crenellated Watchtower for Guard Tower, clean 4-sided pyramid stair roof for all others
        if (type == HutType.GUARD_TOWER) {
            buildGuardTowerTop(list, half, wallHeight, baseTrim, pillarVertical, activeTheme, level);
        } else {
            buildCottageRoof(list, half, wallHeight, roofStair, roofSlab);
        }

        // 5. Real themed Door in the South entrance
        BlockState doorBase = doorBlock
                .setValue(DoorBlock.FACING, Direction.NORTH)
                .setValue(DoorBlock.HINGE, DoorHingeSide.LEFT)
                .setValue(DoorBlock.OPEN, false);
        add(list, 0, 0, half, doorBase.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        add(list, 0, 1, half, doorBase.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));

        // 6. Wall-mounted torches flanking the doorway
        BlockState southWallTorch = Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.SOUTH);
        add(list, -1, 1, half + 1, southWallTorch);
        add(list, 1, 1, half + 1, southWallTorch);

        // Interior floor-mounted lanterns/torches
        BlockState interiorLight = level >= 2
                ? Blocks.LANTERN.defaultBlockState()
                : Blocks.TORCH.defaultBlockState();
        add(list, -half + 1, 0, -half + 1, interiorLight);
        add(list, half - 1, 0, -half + 1, interiorLight);

        // 7. Signature job furniture
        addSignatureFurniture(list, type, level, half);

        // 8. Rotate entire blueprint from canonical SOUTH orientation to actual Hut facing
        Rotation rotation = rotationForFacing(activeFacing);
        if (rotation != Rotation.NONE) {
            List<ColonyBlueprint.BlockPlacement> rotated = new ArrayList<>(list.size());
            for (ColonyBlueprint.BlockPlacement bp : list) {
                rotated.add(new ColonyBlueprint.BlockPlacement(
                        bp.offset().rotate(rotation),
                        bp.state().rotate(rotation)
                ));
            }
            list = rotated;
        }

        return new ColonyBlueprint(type, level, list, getMaterialCost(type, level));
    }

    public static Rotation rotationForFacing(Direction facing) {
        if (facing == null) return Rotation.NONE;
        return switch (facing) {
            case WEST -> Rotation.CLOCKWISE_90;
            case NORTH -> Rotation.CLOCKWISE_180;
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE; // SOUTH is canonical
        };
    }

    private static void buildCottageRoof(List<ColonyBlueprint.BlockPlacement> list, int half, int wallHeight,
                                         BlockState roofStair, BlockState roofSlab) {
        int overhang = half + 1;

        for (int step = 0; step < overhang; step++) {
            int y = wallHeight + step;
            int r = overhang - step;

            for (int z = -r; z <= r; z++) {
                add(list, -r, y, z, roofStair.setValue(StairBlock.FACING, Direction.EAST).setValue(StairBlock.HALF, Half.BOTTOM));
                add(list, r, y, z, roofStair.setValue(StairBlock.FACING, Direction.WEST).setValue(StairBlock.HALF, Half.BOTTOM));
            }
            for (int x = -r + 1; x <= r - 1; x++) {
                add(list, x, y, -r, roofStair.setValue(StairBlock.FACING, Direction.SOUTH).setValue(StairBlock.HALF, Half.BOTTOM));
                add(list, x, y, r, roofStair.setValue(StairBlock.FACING, Direction.NORTH).setValue(StairBlock.HALF, Half.BOTTOM));
            }
        }

        add(list, 0, wallHeight + overhang, 0, roofSlab.setValue(SlabBlock.TYPE, SlabType.BOTTOM));
    }

    private static void buildGuardTowerTop(List<ColonyBlueprint.BlockPlacement> list, int half, int wallHeight,
                                           BlockState baseTrim, BlockState pillar, ColonyTheme theme, int level) {
        BlockState battlementWall = theme == ColonyTheme.DESERT
                ? Blocks.SANDSTONE_WALL.defaultBlockState()
                : Blocks.COBBLESTONE_WALL.defaultBlockState();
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
                    add(list, x, wallHeight + 1, z, battlementWall);
                }
            }
        }
        BlockState lantern = Blocks.LANTERN.defaultBlockState();
        add(list, -half, wallHeight + 2, -half, lantern);
        add(list, half, wallHeight + 2, -half, lantern);
        add(list, -half, wallHeight + 2, half, lantern);
        add(list, half, wallHeight + 2, half, lantern);

        if (level >= 4) {
            BlockState fence = Blocks.SPRUCE_FENCE.defaultBlockState();
            add(list, -half, wallHeight + 2, 0, fence);
            add(list, half, wallHeight + 2, 0, fence);
        }
    }

    private static void addSignatureFurniture(List<ColonyBlueprint.BlockPlacement> list, HutType type,
                                              int level, int half) {
        switch (type) {
            case TOWN_HALL -> {
                add(list, -half + 1, 0, 0, Blocks.BOOKSHELF.defaultBlockState());
                add(list, half - 1, 0, 0, Blocks.BOOKSHELF.defaultBlockState());
                add(list, 0, 0, -half + 1, Blocks.LECTERN.defaultBlockState());
                if (level >= 2) {
                    add(list, -half + 1, 1, 0, Blocks.BOOKSHELF.defaultBlockState());
                    add(list, half - 1, 1, 0, Blocks.BOOKSHELF.defaultBlockState());
                }
                if (level >= 4) {
                    add(list, 0, 0, -half + 2, Blocks.GOLD_BLOCK.defaultBlockState());
                }
            }
            case BUILDER -> {
                add(list, -half + 1, 0, 0, Blocks.CRAFTING_TABLE.defaultBlockState());
                add(list, half - 1, 0, 0, Blocks.STONECUTTER.defaultBlockState());
                add(list, 0, 0, -half + 1, Blocks.BARREL.defaultBlockState());
            }
            case LUMBERJACK -> {
                add(list, -half + 1, 0, 0, Blocks.CRAFTING_TABLE.defaultBlockState());
                add(list, half - 1, 0, 0, Blocks.OAK_LOG.defaultBlockState());
                add(list, 0, 0, -half + 1, Blocks.BARREL.defaultBlockState());
                if (level >= 2) {
                    add(list, half - 1, 1, 0, Blocks.OAK_LOG.defaultBlockState());
                }
            }
            case MINER -> {
                add(list, -half + 1, 0, 0, Blocks.FURNACE.defaultBlockState());
                add(list, half - 1, 0, 0, Blocks.BLAST_FURNACE.defaultBlockState());
                add(list, 0, 0, -half + 1, Blocks.BARREL.defaultBlockState());
                if (level >= 3) {
                    add(list, -half + 1, 1, 0, Blocks.ANVIL.defaultBlockState());
                }
            }
            case FARMER -> {
                add(list, -half + 1, 0, 0, Blocks.COMPOSTER.defaultBlockState());
                add(list, half - 1, 0, 0, Blocks.HAY_BLOCK.defaultBlockState());
                add(list, 0, 0, -half + 1, Blocks.BARREL.defaultBlockState());
                if (level >= 2) {
                    add(list, half - 1, 1, 0, Blocks.HAY_BLOCK.defaultBlockState());
                }
            }
            case GUARD_TOWER -> {
                add(list, -half + 1, 0, 0, Blocks.SMITHING_TABLE.defaultBlockState());
                add(list, half - 1, 0, 0, Blocks.BARREL.defaultBlockState());
                add(list, 0, 0, -half + 1, Blocks.GRINDSTONE.defaultBlockState());
            }
            case CITIZEN_HOUSE -> {
                add(list, -half + 1, 0, 0, Blocks.CRAFTING_TABLE.defaultBlockState());
                add(list, half - 1, 0, 0, Blocks.BOOKSHELF.defaultBlockState());
                add(list, 0, 0, -half + 1, Blocks.BARREL.defaultBlockState());
                if (level >= 2) {
                    add(list, half - 1, 1, 0, Blocks.FLOWER_POT.defaultBlockState());
                }
            }
            case WAREHOUSE -> {
                for (int dx = -half + 1; dx <= half - 1; dx += 2) {
                    if (dx == 0) continue;
                    add(list, dx, 0, -half + 1, Blocks.BARREL.defaultBlockState());
                    add(list, dx, 1, -half + 1, Blocks.BARREL.defaultBlockState());
                    if (level >= 2) {
                        add(list, dx, 0, 0, Blocks.BARREL.defaultBlockState());
                    }
                    if (level >= 3) {
                        add(list, dx, 1, 0, Blocks.BARREL.defaultBlockState());
                    }
                }
            }
            case FISHERMAN -> {
                add(list, -half + 1, 0, 0, Blocks.BARREL.defaultBlockState());
                add(list, half - 1, 0, 0, Blocks.CRAFTING_TABLE.defaultBlockState());
                add(list, 0, 0, -half + 1, Blocks.BARREL.defaultBlockState());
                if (level >= 2) {
                    add(list, -half + 1, 1, 0, Blocks.LANTERN.defaultBlockState());
                }
            }
            case COOK -> {
                add(list, -half + 1, 0, 0, Blocks.SMOKER.defaultBlockState());
                add(list, half - 1, 0, 0, Blocks.FURNACE.defaultBlockState());
                add(list, 0, 0, -half + 1, Blocks.BARREL.defaultBlockState());
                if (level >= 2) {
                    add(list, -half + 1, 1, 0, Blocks.CAKE.defaultBlockState());
                }
            }
            case HERDER -> {
                add(list, -half + 1, 0, 0, Blocks.HAY_BLOCK.defaultBlockState());
                add(list, half - 1, 0, 0, Blocks.COMPOSTER.defaultBlockState());
                add(list, 0, 0, -half + 1, Blocks.BARREL.defaultBlockState());
                if (level >= 2) {
                    add(list, -half + 1, 1, 0, Blocks.HAY_BLOCK.defaultBlockState());
                }
            }
            case BLACKSMITH -> {
                add(list, -half + 1, 0, 0, Blocks.BLAST_FURNACE.defaultBlockState());
                add(list, half - 1, 0, 0, Blocks.ANVIL.defaultBlockState());
                add(list, 0, 0, -half + 1, Blocks.GRINDSTONE.defaultBlockState());
                if (level >= 2) {
                    add(list, -half + 1, 1, 0, Blocks.SMITHING_TABLE.defaultBlockState());
                }
            }
        }
    }

    public static Map<Item, Integer> getMaterialCost(HutType type, int level) {
        Map<Item, Integer> cost = new LinkedHashMap<>();
        int scale = type.getFootprintSize() == 7 ? 2 : 1;
        int logs = (10 + level * 4) * scale;
        int cobble = (12 + level * 6) * scale;
        int glass = Math.max(1, 2 * scale);
        int coal = Math.max(1, scale);

        cost.put(Items.OAK_LOG, logs);
        cost.put(Items.COBBLESTONE, cobble);
        cost.put(Items.GLASS, glass);
        cost.put(Items.COAL, coal);

        if (level >= 2) {
            cost.put(Items.IRON_INGOT, 2 * level);
        }
        if (level >= 5) {
            cost.put(Items.GOLD_INGOT, 4);
        }
        return cost;
    }

    private static BlockState getDoorBlock(ColonyTheme theme) {
        return switch (theme) {
            case SPRUCE -> Blocks.SPRUCE_DOOR.defaultBlockState();
            case BIRCH -> Blocks.BIRCH_DOOR.defaultBlockState();
            case STONE -> Blocks.DARK_OAK_DOOR.defaultBlockState();
            case DESERT -> Blocks.ACACIA_DOOR.defaultBlockState();
            default -> Blocks.OAK_DOOR.defaultBlockState();
        };
    }

    private static BlockState getFloorBlock(HutType type, int level, ColonyTheme theme) {
        if (theme == ColonyTheme.DESERT) {
            return level >= 3 ? Blocks.SMOOTH_SANDSTONE.defaultBlockState() : Blocks.SANDSTONE.defaultBlockState();
        }
        if (theme == ColonyTheme.STONE || level >= 4) {
            return Blocks.STONE_BRICKS.defaultBlockState();
        }
        if (type == HutType.MINER || type == HutType.GUARD_TOWER || type == HutType.BLACKSMITH) {
            return Blocks.COBBLESTONE.defaultBlockState();
        }
        return switch (theme) {
            case SPRUCE -> Blocks.SPRUCE_PLANKS.defaultBlockState();
            case BIRCH -> Blocks.BIRCH_PLANKS.defaultBlockState();
            default -> level >= 2 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState();
        };
    }

    private static BlockState getPillarBlock(HutType type, int level, ColonyTheme theme, Direction.Axis axis) {
        if (theme == ColonyTheme.DESERT) {
            return level >= 3 ? Blocks.CHISELED_SANDSTONE.defaultBlockState() : Blocks.CUT_SANDSTONE.defaultBlockState();
        }
        if (theme == ColonyTheme.STONE || level >= 4) {
            return Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        }
        if (type == HutType.GUARD_TOWER || type == HutType.MINER || type == HutType.BLACKSMITH) {
            return Blocks.STONE_BRICKS.defaultBlockState();
        }
        BlockState log = switch (theme) {
            case SPRUCE -> Blocks.SPRUCE_LOG.defaultBlockState();
            case BIRCH -> Blocks.BIRCH_LOG.defaultBlockState();
            default -> level >= 3 ? Blocks.SPRUCE_LOG.defaultBlockState() : Blocks.OAK_LOG.defaultBlockState();
        };
        return log.setValue(RotatedPillarBlock.AXIS, axis);
    }

    private static BlockState getWallBlock(HutType type, int level, ColonyTheme theme) {
        if (theme == ColonyTheme.DESERT) {
            return level >= 3 ? Blocks.SMOOTH_SANDSTONE.defaultBlockState() : Blocks.SANDSTONE.defaultBlockState();
        }
        if (theme == ColonyTheme.STONE) {
            return level >= 3 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
        }
        if (type == HutType.GUARD_TOWER || type == HutType.MINER || type == HutType.BLACKSMITH) {
            return level >= 2 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
        }
        if (level >= 4) return Blocks.SMOOTH_STONE.defaultBlockState();
        return switch (theme) {
            case SPRUCE -> Blocks.SPRUCE_PLANKS.defaultBlockState();
            case BIRCH -> Blocks.BIRCH_PLANKS.defaultBlockState();
            default -> level >= 3 ? Blocks.BIRCH_PLANKS.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState();
        };
    }

    private static BlockState getAccentBlock(HutType type, int level, ColonyTheme theme) {
        if (theme == ColonyTheme.DESERT) {
            return level >= 3 ? Blocks.CHISELED_SANDSTONE.defaultBlockState() : Blocks.CUT_SANDSTONE.defaultBlockState();
        }
        if (theme == ColonyTheme.BIRCH && level < 3) {
            return Blocks.POLISHED_DIORITE.defaultBlockState();
        }
        if (level >= 3 || theme == ColonyTheme.STONE) {
            return Blocks.STONE_BRICKS.defaultBlockState();
        }
        return Blocks.COBBLESTONE.defaultBlockState();
    }

    private static BlockState getRoofStairBlock(HutType type, int level, ColonyTheme theme) {
        if (theme == ColonyTheme.DESERT) {
            return level >= 3 ? Blocks.SMOOTH_SANDSTONE_STAIRS.defaultBlockState() : Blocks.SANDSTONE_STAIRS.defaultBlockState();
        }
        if (theme == ColonyTheme.STONE || level >= 4) {
            return Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState();
        }
        if (type == HutType.MINER || type == HutType.BLACKSMITH) {
            return Blocks.COBBLESTONE_STAIRS.defaultBlockState();
        }
        return switch (theme) {
            case SPRUCE -> Blocks.SPRUCE_STAIRS.defaultBlockState();
            case BIRCH -> Blocks.BIRCH_STAIRS.defaultBlockState();
            default -> level >= 2 ? Blocks.SPRUCE_STAIRS.defaultBlockState() : Blocks.OAK_STAIRS.defaultBlockState();
        };
    }

    private static BlockState getRoofSlabBlock(HutType type, int level, ColonyTheme theme) {
        if (theme == ColonyTheme.DESERT) {
            return level >= 3 ? Blocks.SMOOTH_SANDSTONE_SLAB.defaultBlockState() : Blocks.SANDSTONE_SLAB.defaultBlockState();
        }
        if (theme == ColonyTheme.STONE || level >= 4) {
            return Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState();
        }
        if (type == HutType.MINER || type == HutType.BLACKSMITH) {
            return Blocks.STONE_BRICK_SLAB.defaultBlockState();
        }
        return switch (theme) {
            case SPRUCE -> Blocks.SPRUCE_SLAB.defaultBlockState();
            case BIRCH -> Blocks.BIRCH_SLAB.defaultBlockState();
            default -> level >= 2 ? Blocks.SPRUCE_SLAB.defaultBlockState() : Blocks.OAK_SLAB.defaultBlockState();
        };
    }

    private static void add(List<ColonyBlueprint.BlockPlacement> list, int x, int y, int z, BlockState state) {
        list.add(new ColonyBlueprint.BlockPlacement(new BlockPos(x, y, z), state));
    }
}

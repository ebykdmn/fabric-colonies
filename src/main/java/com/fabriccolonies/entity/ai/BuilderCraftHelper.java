package com.fabriccolonies.entity.ai;

import com.fabriccolonies.blueprint.ColonyBlueprint;
import com.fabriccolonies.block.HutBlockEntity;
import com.fabriccolonies.block.PostboxBlockEntity;
import com.fabriccolonies.entity.ColonistEntity;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;

import java.util.*;
import java.util.function.Predicate;

/**
 * Smart per-block material resolution & crafting engine for the Builder (4x9 backpack!).
 * - Zero conjuring: every placed block (including Glass Panes, Torches, Doors, Lanterns, Furniture)
 *   requires real materials.
 * - Smart crafting: Builder automatically crafts Planks, Stairs, Slabs, Doors, Fences, Sticks,
 *   Torches, Glass Panes, Stone Bricks, Furnaces, Barrels, etc. from raw materials (Logs, Cobble,
 *   Glass, Coal, Iron Ingots) right inside its 36-slot backpack!
 * - Clean Town Hall requests: rolls derived items into raw materials (Logs, Cobblestone, Glass,
 *   Coal) so the player never has to hand-craft stairs/slabs/planks/sticks!
 */
public final class BuilderCraftHelper {
    private BuilderCraftHelper() {}

    public static final Predicate<ItemStack> IS_LOGS = st -> st.is(ItemTags.LOGS);
    public static final Predicate<ItemStack> IS_PLANKS = st -> st.is(ItemTags.PLANKS);
    public static final Predicate<ItemStack> IS_STONE_BASE = st ->
            st.is(Items.COBBLESTONE) || st.is(Items.COBBLED_DEEPSLATE) || st.is(Items.STONE) || st.is(Items.DIORITE);
    public static final Predicate<ItemStack> IS_SANDSTONE_BASE = st ->
            st.is(Items.SANDSTONE) || st.is(Items.CUT_SANDSTONE) || st.is(Items.SMOOTH_SANDSTONE);
    public static final Predicate<ItemStack> IS_COAL = st ->
            st.is(Items.COAL) || st.is(Items.CHARCOAL);
    public static final Predicate<ItemStack> IS_GLASS_OR_PANE = st ->
            st.is(Items.GLASS) || st.is(Items.GLASS_PANE);
    public static final Predicate<ItemStack> IS_TORCH_OR_COAL = st ->
            st.is(Items.TORCH) || st.is(Items.COAL) || st.is(Items.CHARCOAL);

    /** Returns true if placing this state does NOT cost a separate item (Air or upper half of a 2-tall Door). */
    public static boolean isFreePlacement(BlockState state) {
        if (state.isAir()) return true;
        if (state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) return true;
        return false;
    }

    /** Maps a BlockState to its primary item (handling wall torches -> torch). */
    public static Item primaryItemForState(BlockState state) {
        Block b = state.getBlock();
        if (b == Blocks.WALL_TORCH || b == Blocks.TORCH) return Items.TORCH;
        return b.asItem();
    }

    // ==================== IN-BACKPACK CRAFTING & CONSUMPTION ====================

    /** Non-destructive check: can `colonist`'s 36-slot backpack currently place/craft `state` without restocking? */
    public static boolean canSatisfyFromBackpack(ColonistEntity colonist, BlockState state) {
        if (isFreePlacement(state)) return true;
        Item direct = primaryItemForState(state);
        if (direct != Items.AIR && colonist.countInBackpack(direct) >= 1) return true;
        Block b = state.getBlock();
        if (state.is(BlockTags.LOGS)) return colonist.hasInBackpack(IS_LOGS);
        if (state.is(BlockTags.PLANKS)) return hasPlanksOrLogs(colonist, 1);
        if (state.is(BlockTags.WOODEN_STAIRS) || state.is(BlockTags.WOODEN_DOORS) || state.is(BlockTags.WOODEN_FENCES)) return hasPlanksOrLogs(colonist, 2);
        if (state.is(BlockTags.WOODEN_SLABS)) return hasPlanksOrLogs(colonist, 1);
        if (b == Blocks.CRAFTING_TABLE || b == Blocks.COMPOSTER) return hasPlanksOrLogs(colonist, 4);
        if (b == Blocks.BARREL) return hasPlanksOrLogs(colonist, 7);
        if (b == Blocks.GRINDSTONE) return hasPlanksOrLogs(colonist, 4) && colonist.hasInBackpack(IS_STONE_BASE);
        if (b == Blocks.TORCH || b == Blocks.WALL_TORCH) return canProduceTorch(colonist);
        if (b == Blocks.LANTERN) return colonist.countInBackpack(Items.IRON_INGOT) >= 1 && canProduceTorch(colonist);
        if (b == Blocks.GLASS_PANE) return colonist.countInBackpack(Items.GLASS) >= 1;
        if (isSandstoneBlock(b)) {
            int need = (b instanceof StairBlock) ? 2 : 1;
            return colonist.countInBackpack(IS_SANDSTONE_BASE) + colonist.countInBackpack(Items.SAND) / 4 >= need;
        }
        if (isStoneFamilyBlock(b)) {
            int need = (b instanceof StairBlock) ? 2 : 1;
            return colonist.countInBackpack(IS_STONE_BASE) >= need;
        }
        if (b == Blocks.FURNACE) return colonist.countInBackpack(IS_STONE_BASE) >= 8;
        if (b == Blocks.STONECUTTER) return colonist.countInBackpack(IS_STONE_BASE) >= 3 && colonist.countInBackpack(Items.IRON_INGOT) >= 1;
        if (b == Blocks.SMOKER) return colonist.countInBackpack(IS_LOGS) >= 4 && (colonist.countInBackpack(Items.FURNACE) >= 1 || colonist.countInBackpack(IS_STONE_BASE) >= 8);
        if (b == Blocks.BLAST_FURNACE) return colonist.countInBackpack(Items.IRON_INGOT) >= 5 && (colonist.countInBackpack(Items.FURNACE) >= 1 || colonist.countInBackpack(IS_STONE_BASE) >= 8);
        if (b == Blocks.SMITHING_TABLE) return colonist.countInBackpack(Items.IRON_INGOT) >= 2 && hasPlanksOrLogs(colonist, 4);
        if (b == Blocks.ANVIL) return colonist.countInBackpack(Items.IRON_INGOT) >= 9;
        if (b == Blocks.HAY_BLOCK) return colonist.countInBackpack(Items.WHEAT) >= 9;
        if (b == Blocks.GOLD_BLOCK) return colonist.countInBackpack(Items.GOLD_INGOT) >= 9;
        if (b == Blocks.BOOKSHELF) return colonist.countInBackpack(Items.BOOK) >= 3 && hasPlanksOrLogs(colonist, 6);
        if (b == Blocks.LECTERN) return colonist.countInBackpack(Items.BOOKSHELF) >= 1 && hasPlanksOrLogs(colonist, 4);
        return false;
    }

    /**
     * Attempts to consume 1 unit for placing `state` using ONLY items currently in `colonist`'s 36-slot backpack,
     * automatically crafting derived items (Planks, Stairs, Slabs, Doors, Torches, Glass Panes, etc.) from raw materials
     * and storing any leftover craft yield back into the backpack!
     */
    public static boolean tryConsumeOrCraftFromBackpack(ColonistEntity colonist, BlockState state) {
        if (isFreePlacement(state)) return true;

        Item direct = primaryItemForState(state);
        if (direct != Items.AIR && colonist.consumeFromBackpack(direct, 1)) {
            return true;
        }

        Block block = state.getBlock();

        // 1. Logs (any log works for pillar/beam)
        if (state.is(BlockTags.LOGS)) {
            return !colonist.consumeOneMatchingFromBackpack(IS_LOGS).isEmpty();
        }

        // 2. Planks (any planks, or 1 Log -> 4 Planks)
        if (state.is(BlockTags.PLANKS)) {
            return ensureAndConsumePlanks(colonist, 1);
        }

        // 3. Wood Stairs (6 Planks -> 4 Stairs, or 2 Planks -> 1 Stair for final pieces)
        if (state.is(BlockTags.WOODEN_STAIRS)) {
            if (ensureAndConsumePlanks(colonist, 6)) {
                colonist.addToBackpack(new ItemStack(direct, 3));
                return true;
            }
            return ensureAndConsumePlanks(colonist, 2);
        }

        // 4. Wood Slabs (3 Planks -> 6 Slabs, or 1 Plank -> 2 Slabs)
        if (state.is(BlockTags.WOODEN_SLABS)) {
            if (ensureAndConsumePlanks(colonist, 3)) {
                colonist.addToBackpack(new ItemStack(direct, 5));
                return true;
            }
            if (ensureAndConsumePlanks(colonist, 1)) {
                colonist.addToBackpack(new ItemStack(direct, 1));
                return true;
            }
            return false;
        }

        // 5. Wood Doors (6 Planks -> 3 Doors, or 2 Planks -> 1 Door)
        if (state.is(BlockTags.WOODEN_DOORS)) {
            if (ensureAndConsumePlanks(colonist, 6)) {
                colonist.addToBackpack(new ItemStack(direct, 2));
                return true;
            }
            return ensureAndConsumePlanks(colonist, 2);
        }

        // 6. Wood Fences (5 Planks -> 3 Fences, or 2 Planks -> 1 Fence)
        if (state.is(BlockTags.WOODEN_FENCES)) {
            if (ensureAndConsumePlanks(colonist, 5)) {
                colonist.addToBackpack(new ItemStack(direct, 2));
                return true;
            }
            return ensureAndConsumePlanks(colonist, 2);
        }

        // 7. Wood Furniture (Crafting Table, Barrel, Composter, Grindstone)
        if (block == Blocks.CRAFTING_TABLE) return ensureAndConsumePlanks(colonist, 4);
        if (block == Blocks.BARREL) return ensureAndConsumePlanks(colonist, 7);
        if (block == Blocks.COMPOSTER) return ensureAndConsumePlanks(colonist, 4);
        if (block == Blocks.GRINDSTONE) {
            if (hasPlanksOrLogs(colonist, 4) && colonist.hasInBackpack(IS_STONE_BASE)) {
                ensureAndConsumePlanks(colonist, 4);
                colonist.consumeOneMatchingFromBackpack(IS_STONE_BASE);
                return true;
            }
            return false;
        }

        // 8. Torches (1 Coal/Charcoal + 1 Stick [auto-crafted from Planks/Logs] -> 4 Torches)
        if (block == Blocks.TORCH || block == Blocks.WALL_TORCH) {
            return ensureAndConsumeTorch(colonist);
        }

        // 9. Lantern (1 Torch/Coal+Wood + 1 Iron Ingot -> 1 Lantern)
        if (block == Blocks.LANTERN) {
            if (colonist.countInBackpack(Items.IRON_INGOT) >= 1 && canProduceTorch(colonist)) {
                if (ensureAndConsumeTorch(colonist)) {
                    colonist.consumeFromBackpack(Items.IRON_INGOT, 1);
                    return true;
                }
            }
            return false;
        }

        // 10. Glass Pane (6 Glass -> 16 Panes, or 1 Glass -> 2 Panes)
        if (block == Blocks.GLASS_PANE) {
            if (colonist.countInBackpack(Items.GLASS) >= 6) {
                colonist.consumeFromBackpack(Items.GLASS, 6);
                colonist.addToBackpack(new ItemStack(Items.GLASS_PANE, 15));
                return true;
            }
            if (colonist.consumeFromBackpack(Items.GLASS, 1)) {
                colonist.addToBackpack(new ItemStack(Items.GLASS_PANE, 1));
                return true;
            }
            return false;
        }

        // 11. Sandstone Family (Desert Theme: Sandstone or 4 Sand -> 1 Sandstone)
        if (isSandstoneBlock(block)) {
            if (block instanceof StairBlock) {
                if (ensureAndConsumeSandstone(colonist, 6)) {
                    colonist.addToBackpack(new ItemStack(direct, 3));
                    return true;
                }
                return ensureAndConsumeSandstone(colonist, 2);
            }
            if (block instanceof SlabBlock) {
                if (ensureAndConsumeSandstone(colonist, 3)) {
                    colonist.addToBackpack(new ItemStack(direct, 5));
                    return true;
                }
                if (ensureAndConsumeSandstone(colonist, 1)) {
                    colonist.addToBackpack(new ItemStack(direct, 1));
                    return true;
                }
                return false;
            }
            if (block instanceof WallBlock) {
                if (ensureAndConsumeSandstone(colonist, 6)) {
                    colonist.addToBackpack(new ItemStack(direct, 5));
                    return true;
                }
                return ensureAndConsumeSandstone(colonist, 1);
            }
            return ensureAndConsumeSandstone(colonist, 1);
        }

        // 12. Stone / Cobble / Brick / Deepslate Family
        if (isStoneFamilyBlock(block)) {
            if (block instanceof StairBlock) {
                if (consumeMultipleMatching(colonist, IS_STONE_BASE, 6)) {
                    colonist.addToBackpack(new ItemStack(direct, 3));
                    return true;
                }
                return consumeMultipleMatching(colonist, IS_STONE_BASE, 2);
            }
            if (block instanceof SlabBlock) {
                if (consumeMultipleMatching(colonist, IS_STONE_BASE, 3)) {
                    colonist.addToBackpack(new ItemStack(direct, 5));
                    return true;
                }
                if (!colonist.consumeOneMatchingFromBackpack(IS_STONE_BASE).isEmpty()) {
                    colonist.addToBackpack(new ItemStack(direct, 1));
                    return true;
                }
                return false;
            }
            if (block instanceof WallBlock) {
                if (consumeMultipleMatching(colonist, IS_STONE_BASE, 6)) {
                    colonist.addToBackpack(new ItemStack(direct, 5));
                    return true;
                }
                return !colonist.consumeOneMatchingFromBackpack(IS_STONE_BASE).isEmpty();
            }
            return !colonist.consumeOneMatchingFromBackpack(IS_STONE_BASE).isEmpty();
        }

        // 13. Stone/Iron Workstation Crafts
        if (block == Blocks.FURNACE) return consumeMultipleMatching(colonist, IS_STONE_BASE, 8);
        if (block == Blocks.STONECUTTER) {
            if (colonist.countInBackpack(IS_STONE_BASE) >= 3 && colonist.countInBackpack(Items.IRON_INGOT) >= 1) {
                consumeMultipleMatching(colonist, IS_STONE_BASE, 3);
                colonist.consumeFromBackpack(Items.IRON_INGOT, 1);
                return true;
            }
            return false;
        }
        if (block == Blocks.SMOKER) {
            if (colonist.countInBackpack(IS_LOGS) >= 4 && (colonist.countInBackpack(Items.FURNACE) >= 1 || colonist.countInBackpack(IS_STONE_BASE) >= 8)) {
                if (!colonist.consumeFromBackpack(Items.FURNACE, 1)) consumeMultipleMatching(colonist, IS_STONE_BASE, 8);
                consumeMultipleMatching(colonist, IS_LOGS, 4);
                return true;
            }
            return false;
        }
        if (block == Blocks.BLAST_FURNACE) {
            if (colonist.countInBackpack(Items.IRON_INGOT) >= 5 && (colonist.countInBackpack(Items.FURNACE) >= 1 || colonist.countInBackpack(IS_STONE_BASE) >= 8)) {
                if (!colonist.consumeFromBackpack(Items.FURNACE, 1)) consumeMultipleMatching(colonist, IS_STONE_BASE, 8);
                colonist.consumeFromBackpack(Items.IRON_INGOT, 5);
                return true;
            }
            return false;
        }
        if (block == Blocks.SMITHING_TABLE) {
            if (colonist.countInBackpack(Items.IRON_INGOT) >= 2 && hasPlanksOrLogs(colonist, 4)) {
                ensureAndConsumePlanks(colonist, 4);
                colonist.consumeFromBackpack(Items.IRON_INGOT, 2);
                return true;
            }
            return false;
        }
        if (block == Blocks.ANVIL) {
            return colonist.consumeFromBackpack(Items.IRON_INGOT, 9);
        }
        if (block == Blocks.HAY_BLOCK) {
            return colonist.consumeFromBackpack(Items.WHEAT, 9);
        }
        if (block == Blocks.GOLD_BLOCK) {
            return colonist.consumeFromBackpack(Items.GOLD_INGOT, 9);
        }
        if (block == Blocks.BOOKSHELF) {
            if (colonist.countInBackpack(Items.BOOK) >= 3 && hasPlanksOrLogs(colonist, 6)) {
                ensureAndConsumePlanks(colonist, 6);
                colonist.consumeFromBackpack(Items.BOOK, 3);
                return true;
            }
            return false;
        }
        if (block == Blocks.LECTERN) {
            if (colonist.countInBackpack(Items.BOOKSHELF) >= 1 && hasPlanksOrLogs(colonist, 4)) {
                ensureAndConsumePlanks(colonist, 4);
                colonist.consumeFromBackpack(Items.BOOKSHELF, 1);
                return true;
            }
            return false;
        }

        return false;
    }

    private static boolean hasPlanksOrLogs(ColonistEntity colonist, int planksNeeded) {
        return colonist.countInBackpack(IS_PLANKS) + colonist.countInBackpack(IS_LOGS) * 4 >= planksNeeded;
    }

    private static boolean ensureAndConsumePlanks(ColonistEntity colonist, int planksNeeded) {
        if (!hasPlanksOrLogs(colonist, planksNeeded)) return false;
        while (colonist.countInBackpack(IS_PLANKS) < planksNeeded) {
            ItemStack log = colonist.consumeOneMatchingFromBackpack(IS_LOGS);
            if (log.isEmpty()) return false;
            colonist.addToBackpack(new ItemStack(Items.OAK_PLANKS, 4));
        }
        return consumeMultipleMatching(colonist, IS_PLANKS, planksNeeded);
    }

    private static boolean ensureAndConsumeStick(ColonistEntity colonist) {
        if (colonist.consumeFromBackpack(Items.STICK, 1)) return true;
        if (ensureAndConsumePlanks(colonist, 2)) {
            colonist.addToBackpack(new ItemStack(Items.STICK, 3));
            return true;
        }
        return false;
    }

    private static boolean canProduceTorch(ColonistEntity colonist) {
        if (colonist.countInBackpack(Items.TORCH) >= 1) return true;
        return colonist.hasInBackpack(IS_COAL) && (colonist.countInBackpack(Items.STICK) >= 1 || hasPlanksOrLogs(colonist, 2));
    }

    private static boolean ensureAndConsumeTorch(ColonistEntity colonist) {
        if (colonist.consumeFromBackpack(Items.TORCH, 1)) return true;
        if (!colonist.hasInBackpack(IS_COAL)) return false;
        if (!ensureAndConsumeStick(colonist)) return false;
        colonist.consumeOneMatchingFromBackpack(IS_COAL);
        colonist.addToBackpack(new ItemStack(Items.TORCH, 3));
        return true;
    }

    private static boolean ensureAndConsumeSandstone(ColonistEntity colonist, int needed) {
        int have = colonist.countInBackpack(IS_SANDSTONE_BASE) + colonist.countInBackpack(Items.SAND) / 4;
        if (have < needed) return false;
        while (colonist.countInBackpack(IS_SANDSTONE_BASE) < needed) {
            if (!colonist.consumeFromBackpack(Items.SAND, 4)) return false;
            colonist.addToBackpack(new ItemStack(Items.SANDSTONE, 1));
        }
        return consumeMultipleMatching(colonist, IS_SANDSTONE_BASE, needed);
    }

    private static boolean consumeMultipleMatching(ColonistEntity colonist, Predicate<ItemStack> pred, int count) {
        if (colonist.countInBackpack(pred) < count) return false;
        for (int i = 0; i < count; i++) {
            if (colonist.consumeOneMatchingFromBackpack(pred).isEmpty()) return false;
        }
        return true;
    }

    public static boolean isSandstoneBlock(Block b) {
        return b == Blocks.SANDSTONE || b == Blocks.CUT_SANDSTONE || b == Blocks.SMOOTH_SANDSTONE
                || b == Blocks.CHISELED_SANDSTONE || b == Blocks.SANDSTONE_STAIRS || b == Blocks.SMOOTH_SANDSTONE_STAIRS
                || b == Blocks.SANDSTONE_SLAB || b == Blocks.SMOOTH_SANDSTONE_SLAB || b == Blocks.SANDSTONE_WALL;
    }

    public static boolean isStoneFamilyBlock(Block b) {
        return b == Blocks.COBBLESTONE || b == Blocks.STONE || b == Blocks.STONE_BRICKS || b == Blocks.SMOOTH_STONE
                || b == Blocks.POLISHED_DIORITE || b == Blocks.POLISHED_DEEPSLATE || b == Blocks.COBBLED_DEEPSLATE
                || b == Blocks.COBBLESTONE_STAIRS || b == Blocks.STONE_BRICK_STAIRS || b == Blocks.DEEPSLATE_TILE_STAIRS
                || b == Blocks.COBBLESTONE_SLAB || b == Blocks.STONE_BRICK_SLAB || b == Blocks.DEEPSLATE_TILE_SLAB
                || b == Blocks.COBBLESTONE_WALL;
    }

    // ==================== REMAINING RAW MATERIAL SUMMARY & RESTOCK ====================

    /**
     * Scans remaining unplaced blueprint blocks and rolls derived blocks into raw base materials
     * (Logs, Cobblestone/Sandstone, Glass, Coal, Iron Ingots, plus any uncraftable special blocks),
     * subtracting what is ALREADY in `colonist`'s backpack and optional supply chests.
     */
    public static Map<Item, Integer> computeRemainingBaseNeeds(
            ServerLevel world, BlockPos sitePos, List<ColonyBlueprint.BlockPlacement> placements, int fromStep,
            ColonistEntity colonist, List<HutBlockEntity> hutChests, List<PostboxBlockEntity> postboxes) {
        int rawLogs = 0;
        int rawPlanks = 0;
        int rawStone = 0;
        int rawSandstone = 0;
        int rawTorches = 0;
        int rawGlassPanes = 0;
        int rawIron = 0;
        Map<Item, Integer> specials = new LinkedHashMap<>();

        for (int i = fromStep; i < placements.size(); i++) {
            ColonyBlueprint.BlockPlacement bp = placements.get(i);
            BlockPos wp = sitePos.offset(bp.offset());
            if (wp.equals(sitePos)) continue;
            if (isFreePlacement(bp.state())) continue;
            BlockState existing = world.getBlockState(wp);
            if (existing.is(Blocks.BEDROCK) || existing.getBlock() instanceof com.fabriccolonies.block.HutBlock) continue;
            if (existing.equals(bp.state())) continue;

            Block b = bp.state().getBlock();
            Item direct = primaryItemForState(bp.state());

            if (bp.state().is(BlockTags.LOGS)) rawLogs++;
            else if (bp.state().is(BlockTags.PLANKS)) rawPlanks++;
            else if (bp.state().is(BlockTags.WOODEN_STAIRS)) rawPlanks += 2;
            else if (bp.state().is(BlockTags.WOODEN_SLABS)) rawPlanks += 1;
            else if (bp.state().is(BlockTags.WOODEN_DOORS)) rawPlanks += 2;
            else if (bp.state().is(BlockTags.WOODEN_FENCES)) rawPlanks += 2;
            else if (b == Blocks.CRAFTING_TABLE || b == Blocks.COMPOSTER) rawPlanks += 4;
            else if (b == Blocks.BARREL) rawPlanks += 7;
            else if (b == Blocks.GRINDSTONE) { rawPlanks += 4; rawStone += 1; }
            else if (b == Blocks.TORCH || b == Blocks.WALL_TORCH) rawTorches++;
            else if (b == Blocks.LANTERN) { rawTorches++; rawIron++; }
            else if (b == Blocks.GLASS_PANE) rawGlassPanes++;
            else if (isSandstoneBlock(b)) rawSandstone += (b instanceof StairBlock ? 2 : 1);
            else if (isStoneFamilyBlock(b)) rawStone += (b instanceof StairBlock ? 2 : 1);
            else if (b == Blocks.FURNACE) rawStone += 8;
            else if (b == Blocks.STONECUTTER) { rawStone += 3; rawIron += 1; }
            else if (b == Blocks.SMOKER) { rawStone += 8; rawLogs += 4; }
            else if (b == Blocks.BLAST_FURNACE) { rawStone += 8; rawIron += 5; }
            else if (b == Blocks.SMITHING_TABLE) { rawPlanks += 4; rawIron += 2; }
            else if (b == Blocks.ANVIL) rawIron += 9;
            else if (direct != Items.AIR) specials.merge(direct, 1, Integer::sum);
        }

        // Subtract what we already have in backpack + chests!
        int havePlanks = countAcross(colonist, hutChests, postboxes, IS_PLANKS);
        int haveLogs = countAcross(colonist, hutChests, postboxes, IS_LOGS);
        int haveStone = countAcross(colonist, hutChests, postboxes, IS_STONE_BASE);
        int haveSandstone = countAcross(colonist, hutChests, postboxes, IS_SANDSTONE_BASE)
                + countAcross(colonist, hutChests, postboxes, st -> st.is(Items.SAND)) / 4;
        int haveTorches = countAcross(colonist, hutChests, postboxes, st -> st.is(Items.TORCH));
        int haveCoal = countAcross(colonist, hutChests, postboxes, IS_COAL);
        int havePanes = countAcross(colonist, hutChests, postboxes, st -> st.is(Items.GLASS_PANE));
        int haveGlass = countAcross(colonist, hutChests, postboxes, st -> st.is(Items.GLASS));
        int haveIron = countAcross(colonist, hutChests, postboxes, st -> st.is(Items.IRON_INGOT));

        Map<Item, Integer> missing = new LinkedHashMap<>();

        // Convert remaining planks needed into Logs (4 planks per log!)
        int remPlanks = Math.max(0, rawPlanks - havePlanks);
        int totalLogsNeeded = rawLogs + (remPlanks + 3) / 4;
        // Also need sticks for torches if crafting torches from coal
        int remTorchesAfterDirect = Math.max(0, rawTorches - haveTorches);
        int coalNeeded = (remTorchesAfterDirect + 3) / 4;
        if (remTorchesAfterDirect > 0 && totalLogsNeeded == 0 && havePlanks < 2 && haveLogs == 0) {
            totalLogsNeeded += 1; // 1 log for sticks
        }
        int missingLogs = Math.max(0, totalLogsNeeded - haveLogs);
        if (missingLogs > 0) missing.put(Items.OAK_LOG, missingLogs);

        int missingStone = Math.max(0, rawStone - haveStone);
        if (missingStone > 0) missing.put(Items.COBBLESTONE, missingStone);

        int missingSandstone = Math.max(0, rawSandstone - haveSandstone);
        if (missingSandstone > 0) missing.put(Items.SANDSTONE, missingSandstone);

        int missingPanes = Math.max(0, rawGlassPanes - havePanes);
        int glassNeeded = missingPanes == 0 ? 0 : Math.max(1, (missingPanes * 6 + 15) / 16);
        int missingGlass = Math.max(0, glassNeeded - haveGlass);
        if (missingGlass > 0) missing.put(Items.GLASS, missingGlass);

        int missingCoal = Math.max(0, coalNeeded - haveCoal);
        if (missingCoal > 0) missing.put(Items.COAL, missingCoal);

        int missingIron = Math.max(0, rawIron - haveIron);
        if (missingIron > 0) missing.put(Items.IRON_INGOT, missingIron);

        for (Map.Entry<Item, Integer> e : specials.entrySet()) {
            Item item = e.getKey();
            int have = countAcross(colonist, hutChests, postboxes, st -> st.is(item));
            if (item == Items.HAY_BLOCK) have += countAcross(colonist, hutChests, postboxes, st -> st.is(Items.WHEAT)) / 9;
            if (item == Items.GOLD_BLOCK) have += countAcross(colonist, hutChests, postboxes, st -> st.is(Items.GOLD_INGOT)) / 9;
            int miss = Math.max(0, e.getValue() - have);
            if (miss > 0) missing.put(item, miss);
        }

        return missing;
    }

    /**
     * Pulls materials from a HutBlockEntity into `colonist`'s 36-slot backpack:
     * 1) ALWAYS checks for the EXACT direct item first (e.g. Stonecutter in slot 22 BEFORE Cobblestone in slot 1!).
     * 2) For multi-ingredient crafts (Stonecutter, Torch, Lantern, etc.), pulls ONLY the specific missing ingredient(s)
     *    so the Builder NEVER fills its backpack with 36 stacks of Cobblestone!
     * 3) If backpack is nearly full, deposits excess unneeded items back into the Hut chest to make room!
     */
    public static int pullBuildSuppliesFromHut(ColonistEntity colonist, HutBlockEntity chest, BlockState neededState,
                                               Map<Item, Integer> allRemainingRaw) {
        if (chest == null) return 0;
        if (colonist.isBackpackNearlyFull()) {
            freeBackpackSpaceToHut(colonist, chest, neededState);
        }
        int movedStacks = pullExactOrMissingIngredientsForState(colonist, neededState,
                (pred, max) -> chest.extractMatching(pred, max),
                chest::insertStack);

        // Top up remaining raw materials ONLY if we have plenty of free slots left (leave at least 6 free slots!)
        for (Map.Entry<Item, Integer> entry : allRemainingRaw.entrySet()) {
            if (colonist.countBackpackOccupiedSlots() >= ColonistEntity.BACKPACK_SIZE - 6) break;
            Predicate<ItemStack> pred = supplyPredicateForRawItem(entry.getKey());
            if (colonist.countInBackpack(pred) >= Math.min(64, entry.getValue())) continue;
            int pullAmt = Math.min(32, Math.max(4, entry.getValue()));
            ItemStack pulled = chest.extractMatching(pred, pullAmt);
            if (!pulled.isEmpty()) {
                ItemStack rem = colonist.addToBackpack(pulled);
                if (!rem.isEmpty()) chest.insertStack(rem);
                movedStacks++;
            }
        }
        return movedStacks;
    }

    public static int pullBuildSuppliesFromPostbox(ColonistEntity colonist, PostboxBlockEntity postbox, BlockState neededState,
                                                   Map<Item, Integer> allRemainingRaw) {
        if (postbox == null) return 0;
        if (colonist.isBackpackNearlyFull()) {
            freeBackpackSpaceToPostbox(colonist, postbox, neededState);
        }
        int movedStacks = pullExactOrMissingIngredientsForState(colonist, neededState,
                (pred, max) -> postbox.extractMatching(pred, max),
                postbox::insertStack);

        for (Map.Entry<Item, Integer> entry : allRemainingRaw.entrySet()) {
            if (colonist.countBackpackOccupiedSlots() >= ColonistEntity.BACKPACK_SIZE - 6) break;
            Predicate<ItemStack> pred = supplyPredicateForRawItem(entry.getKey());
            if (colonist.countInBackpack(pred) >= Math.min(64, entry.getValue())) continue;
            int pullAmt = Math.min(32, Math.max(4, entry.getValue()));
            ItemStack pulled = postbox.extractMatching(pred, pullAmt);
            if (!pulled.isEmpty()) {
                ItemStack rem = colonist.addToBackpack(pulled);
                if (!rem.isEmpty()) postbox.insertStack(rem);
                movedStacks++;
            }
        }
        return movedStacks;
    }

    @FunctionalInterface
    private interface StackExtractor {
        ItemStack extract(Predicate<ItemStack> pred, int maxCount);
    }

    @FunctionalInterface
    private interface StackReturner {
        ItemStack putBack(ItemStack stack);
    }

    private static int pullExactOrMissingIngredientsForState(ColonistEntity colonist, BlockState neededState,
                                                             StackExtractor extractor, StackReturner returner) {
        if (isFreePlacement(neededState)) return 0;
        int moved = 0;
        Item direct = primaryItemForState(neededState);

        // 1) ALWAYS try the exact direct block item FIRST (e.g. Stonecutter, Glass Pane, Torch, Lantern, Oak Stairs...)!
        if (direct != Items.AIR) {
            ItemStack exact = extractor.extract(st -> st.is(direct), 16);
            if (!exact.isEmpty()) {
                ItemStack rem = colonist.addToBackpack(exact);
                if (!rem.isEmpty()) returner.putBack(rem);
                if (rem.getCount() < exact.getCount()) moved++;
                if (canSatisfyFromBackpack(colonist, neededState)) return moved;
            }
        }

        // 2) For multi-ingredient crafts, pull ONLY the ingredient(s) we actually lack!
        Block b = neededState.getBlock();
        if (b == Blocks.STONECUTTER) {
            if (colonist.countInBackpack(Items.IRON_INGOT) < 1) moved += pullOne(colonist, extractor, returner, st -> st.is(Items.IRON_INGOT), 8);
            if (colonist.countInBackpack(IS_STONE_BASE) < 3) moved += pullOne(colonist, extractor, returner, IS_STONE_BASE, 16);
            return moved;
        }
        if (b == Blocks.BLAST_FURNACE) {
            if (colonist.countInBackpack(Items.IRON_INGOT) < 5) moved += pullOne(colonist, extractor, returner, st -> st.is(Items.IRON_INGOT), 8);
            if (colonist.countInBackpack(Items.FURNACE) < 1 && colonist.countInBackpack(IS_STONE_BASE) < 8) {
                moved += pullOne(colonist, extractor, returner, st -> st.is(Items.FURNACE) || IS_STONE_BASE.test(st), 16);
            }
            return moved;
        }
        if (b == Blocks.SMOKER) {
            if (colonist.countInBackpack(IS_LOGS) < 4) moved += pullOne(colonist, extractor, returner, IS_LOGS, 8);
            if (colonist.countInBackpack(Items.FURNACE) < 1 && colonist.countInBackpack(IS_STONE_BASE) < 8) {
                moved += pullOne(colonist, extractor, returner, st -> st.is(Items.FURNACE) || IS_STONE_BASE.test(st), 16);
            }
            return moved;
        }
        if (b == Blocks.SMITHING_TABLE) {
            if (colonist.countInBackpack(Items.IRON_INGOT) < 2) moved += pullOne(colonist, extractor, returner, st -> st.is(Items.IRON_INGOT), 8);
            if (!hasPlanksOrLogs(colonist, 4)) moved += pullOne(colonist, extractor, returner, st -> IS_PLANKS.test(st) || IS_LOGS.test(st), 16);
            return moved;
        }
        if (b == Blocks.TORCH || b == Blocks.WALL_TORCH) {
            if (!colonist.hasInBackpack(IS_COAL)) moved += pullOne(colonist, extractor, returner, IS_COAL, 16);
            if (colonist.countInBackpack(Items.STICK) < 1 && !hasPlanksOrLogs(colonist, 2)) {
                moved += pullOne(colonist, extractor, returner, st -> st.is(Items.STICK) || IS_PLANKS.test(st) || IS_LOGS.test(st), 16);
            }
            return moved;
        }
        if (b == Blocks.LANTERN) {
            if (colonist.countInBackpack(Items.IRON_INGOT) < 1) moved += pullOne(colonist, extractor, returner, st -> st.is(Items.IRON_INGOT), 8);
            if (!canProduceTorch(colonist)) {
                moved += pullOne(colonist, extractor, returner, IS_TORCH_OR_COAL, 16);
                if (colonist.countInBackpack(Items.STICK) < 1 && !hasPlanksOrLogs(colonist, 2)) {
                    moved += pullOne(colonist, extractor, returner, st -> st.is(Items.STICK) || IS_PLANKS.test(st) || IS_LOGS.test(st), 16);
                }
            }
            return moved;
        }
        if (b == Blocks.GRINDSTONE) {
            if (!colonist.hasInBackpack(IS_STONE_BASE)) moved += pullOne(colonist, extractor, returner, IS_STONE_BASE, 8);
            if (!hasPlanksOrLogs(colonist, 4)) moved += pullOne(colonist, extractor, returner, st -> IS_PLANKS.test(st) || IS_LOGS.test(st), 16);
            return moved;
        }
        if (b == Blocks.BOOKSHELF) {
            if (colonist.countInBackpack(Items.BOOK) < 3) moved += pullOne(colonist, extractor, returner, st -> st.is(Items.BOOK), 8);
            if (!hasPlanksOrLogs(colonist, 6)) moved += pullOne(colonist, extractor, returner, st -> IS_PLANKS.test(st) || IS_LOGS.test(st), 16);
            return moved;
        }
        if (b == Blocks.LECTERN) {
            if (colonist.countInBackpack(Items.BOOKSHELF) < 1) moved += pullOne(colonist, extractor, returner, st -> st.is(Items.BOOKSHELF), 4);
            if (!hasPlanksOrLogs(colonist, 4)) moved += pullOne(colonist, extractor, returner, st -> IS_PLANKS.test(st) || IS_LOGS.test(st), 16);
            return moved;
        }

        if (b == Blocks.ANVIL) {
            if (colonist.countInBackpack(Items.IRON_INGOT) < 9) moved += pullOne(colonist, extractor, returner, st -> st.is(Items.IRON_INGOT), 16);
            return moved;
        }
        if (b == Blocks.HAY_BLOCK) {
            if (colonist.countInBackpack(Items.WHEAT) < 9) moved += pullOne(colonist, extractor, returner, st -> st.is(Items.WHEAT), 18);
            return moved;
        }
        if (b == Blocks.GOLD_BLOCK) {
            if (colonist.countInBackpack(Items.GOLD_INGOT) < 9) moved += pullOne(colonist, extractor, returner, st -> st.is(Items.GOLD_INGOT), 18);
            return moved;
        }

        // 3) Single-family craft fallback (Logs/Planks, Cobblestone, Sandstone, Glass, etc.)
        Predicate<ItemStack> immediatePred = supplyPredicateForState(neededState);
        if (immediatePred != null) {
            moved += pullOne(colonist, extractor, returner, immediatePred, 32);
        }
        return moved;
    }

    private static int pullOne(ColonistEntity colonist, StackExtractor extractor, StackReturner returner,
                               Predicate<ItemStack> pred, int count) {
        ItemStack pulled = extractor.extract(pred, count);
        if (pulled.isEmpty()) return 0;
        ItemStack rem = colonist.addToBackpack(pulled);
        // Swap-in-place fallback: if backpack is 36/36 full AND chest was full, swap 1 unneeded slot directly!
        if (rem.getCount() == pulled.getCount()) {
            var bag = colonist.getBackpack();
            for (int i = 0; i < bag.getContainerSize(); i++) {
                ItemStack existing = bag.getItem(i);
                if (!existing.isEmpty() && !ColonistEntity.isReadyToEatMeal(existing) && !pred.test(existing)) {
                    ItemStack putBackRem = returner.putBack(existing.copy());
                    if (putBackRem.isEmpty()) {
                        bag.setItem(i, pulled.copy());
                        return 1;
                    }
                }
            }
        }
        if (!rem.isEmpty()) returner.putBack(rem);
        return rem.getCount() < pulled.getCount() ? 1 : 0;
    }

    /** Frees space in a clogged Builder backpack by returning excess stacks to Builder's Hut! */
    private static void freeBackpackSpaceToHut(ColonistEntity colonist, HutBlockEntity hut, BlockState neededState) {
        Predicate<ItemStack> needed = supplyPredicateForState(neededState);
        var bag = colonist.getBackpack();
        int freed = 0;
        for (int i = 0; i < bag.getContainerSize() && freed < 8; i++) {
            ItemStack st = bag.getItem(i);
            if (st.isEmpty() || ColonistEntity.isReadyToEatMeal(st)) continue;
            if (needed != null && needed.test(st) && colonist.countInBackpack(st.getItem()) <= 64) continue;
            ItemStack rem = hut.insertStack(st);
            if (rem.getCount() < st.getCount()) {
                bag.setItem(i, rem);
                freed++;
            }
        }
    }

    private static void freeBackpackSpaceToPostbox(ColonistEntity colonist, PostboxBlockEntity pb, BlockState neededState) {
        Predicate<ItemStack> needed = supplyPredicateForState(neededState);
        var bag = colonist.getBackpack();
        int freed = 0;
        for (int i = 0; i < bag.getContainerSize() && freed < 8; i++) {
            ItemStack st = bag.getItem(i);
            if (st.isEmpty() || ColonistEntity.isReadyToEatMeal(st)) continue;
            if (needed != null && needed.test(st) && colonist.countInBackpack(st.getItem()) <= 64) continue;
            ItemStack rem = pb.insertStack(st);
            if (rem.getCount() < st.getCount()) {
                bag.setItem(i, rem);
                freed++;
            }
        }
    }

    /** Returns true ONLY if `chest` contains the direct item OR an ingredient that `colonist` is ACTUALLY still missing! */
    public static boolean chestHasUsefulSupplyForState(ColonistEntity colonist, java.util.function.Predicate<Predicate<ItemStack>> chestHas, BlockState neededState) {
        if (isFreePlacement(neededState)) return false;
        Item direct = primaryItemForState(neededState);
        if (direct != Items.AIR && chestHas.test(st -> st.is(direct))) return true;
        Block b = neededState.getBlock();
        if (b == Blocks.STONECUTTER) {
            return (colonist.countInBackpack(Items.IRON_INGOT) < 1 && chestHas.test(st -> st.is(Items.IRON_INGOT)))
                    || (colonist.countInBackpack(IS_STONE_BASE) < 3 && chestHas.test(IS_STONE_BASE));
        }
        if (b == Blocks.BLAST_FURNACE) {
            return (colonist.countInBackpack(Items.IRON_INGOT) < 5 && chestHas.test(st -> st.is(Items.IRON_INGOT)))
                    || (colonist.countInBackpack(Items.FURNACE) < 1 && colonist.countInBackpack(IS_STONE_BASE) < 8
                        && chestHas.test(st -> st.is(Items.FURNACE) || IS_STONE_BASE.test(st)));
        }
        if (b == Blocks.SMOKER) {
            return (colonist.countInBackpack(IS_LOGS) < 4 && chestHas.test(IS_LOGS))
                    || (colonist.countInBackpack(Items.FURNACE) < 1 && colonist.countInBackpack(IS_STONE_BASE) < 8
                        && chestHas.test(st -> st.is(Items.FURNACE) || IS_STONE_BASE.test(st)));
        }
        if (b == Blocks.SMITHING_TABLE) {
            return (colonist.countInBackpack(Items.IRON_INGOT) < 2 && chestHas.test(st -> st.is(Items.IRON_INGOT)))
                    || (!hasPlanksOrLogs(colonist, 4) && chestHas.test(st -> IS_PLANKS.test(st) || IS_LOGS.test(st)));
        }
        if (b == Blocks.TORCH || b == Blocks.WALL_TORCH) {
            return (!colonist.hasInBackpack(IS_COAL) && chestHas.test(IS_COAL))
                    || (colonist.countInBackpack(Items.STICK) < 1 && !hasPlanksOrLogs(colonist, 2)
                        && chestHas.test(st -> st.is(Items.STICK) || IS_PLANKS.test(st) || IS_LOGS.test(st)));
        }
        if (b == Blocks.LANTERN) {
            return (colonist.countInBackpack(Items.IRON_INGOT) < 1 && chestHas.test(st -> st.is(Items.IRON_INGOT)))
                    || (!canProduceTorch(colonist) && chestHas.test(st -> IS_TORCH_OR_COAL.test(st) || st.is(Items.STICK) || IS_PLANKS.test(st) || IS_LOGS.test(st)));
        }
        if (b == Blocks.GRINDSTONE) {
            return (!colonist.hasInBackpack(IS_STONE_BASE) && chestHas.test(IS_STONE_BASE))
                    || (!hasPlanksOrLogs(colonist, 4) && chestHas.test(st -> IS_PLANKS.test(st) || IS_LOGS.test(st)));
        }
        if (b == Blocks.BOOKSHELF) {
            return (colonist.countInBackpack(Items.BOOK) < 3 && chestHas.test(st -> st.is(Items.BOOK)))
                    || (!hasPlanksOrLogs(colonist, 6) && chestHas.test(st -> IS_PLANKS.test(st) || IS_LOGS.test(st)));
        }
        if (b == Blocks.LECTERN) {
            return (colonist.countInBackpack(Items.BOOKSHELF) < 1 && chestHas.test(st -> st.is(Items.BOOKSHELF)))
                    || (!hasPlanksOrLogs(colonist, 4) && chestHas.test(st -> IS_PLANKS.test(st) || IS_LOGS.test(st)));
        }
        if (b == Blocks.ANVIL) {
            return colonist.countInBackpack(Items.IRON_INGOT) < 9 && chestHas.test(st -> st.is(Items.IRON_INGOT));
        }
        if (b == Blocks.HAY_BLOCK) {
            return colonist.countInBackpack(Items.WHEAT) < 9 && chestHas.test(st -> st.is(Items.WHEAT));
        }
        if (b == Blocks.GOLD_BLOCK) {
            return colonist.countInBackpack(Items.GOLD_INGOT) < 9 && chestHas.test(st -> st.is(Items.GOLD_INGOT));
        }
        Predicate<ItemStack> pred = supplyPredicateForState(neededState);
        return pred != null && chestHas.test(pred);
    }

    /** Matches either the exact item or any raw material that crafts into `state`. */
    public static Predicate<ItemStack> supplyPredicateForState(BlockState state) {
        if (isFreePlacement(state)) return null;
        Item direct = primaryItemForState(state);
        Block b = state.getBlock();
        if (state.is(BlockTags.LOGS)) return IS_LOGS;
        if (state.is(BlockTags.PLANKS) || state.is(BlockTags.WOODEN_STAIRS) || state.is(BlockTags.WOODEN_SLABS)
                || state.is(BlockTags.WOODEN_DOORS) || state.is(BlockTags.WOODEN_FENCES)
                || b == Blocks.CRAFTING_TABLE || b == Blocks.BARREL || b == Blocks.COMPOSTER) {
            return st -> st.is(direct) || IS_PLANKS.test(st) || IS_LOGS.test(st);
        }
        if (b == Blocks.TORCH || b == Blocks.WALL_TORCH) {
            return st -> IS_TORCH_OR_COAL.test(st) || st.is(Items.STICK) || IS_PLANKS.test(st) || IS_LOGS.test(st);
        }
        if (b == Blocks.LANTERN) {
            return st -> st.is(Items.LANTERN) || st.is(Items.IRON_INGOT) || IS_TORCH_OR_COAL.test(st);
        }
        if (b == Blocks.GLASS_PANE) return IS_GLASS_OR_PANE;
        if (isSandstoneBlock(b)) return st -> st.is(direct) || IS_SANDSTONE_BASE.test(st) || st.is(Items.SAND);
        if (isStoneFamilyBlock(b) || b == Blocks.FURNACE) return st -> st.is(direct) || IS_STONE_BASE.test(st);
        if (b == Blocks.STONECUTTER) return st -> st.is(direct) || st.is(Items.IRON_INGOT) || IS_STONE_BASE.test(st);
        if (b == Blocks.BLAST_FURNACE) return st -> st.is(direct) || st.is(Items.IRON_INGOT) || st.is(Items.FURNACE) || IS_STONE_BASE.test(st);
        if (b == Blocks.SMITHING_TABLE) return st -> st.is(direct) || st.is(Items.IRON_INGOT) || IS_PLANKS.test(st) || IS_LOGS.test(st);
        if (b == Blocks.ANVIL) return st -> st.is(direct) || st.is(Items.IRON_INGOT);
        if (b == Blocks.SMOKER) return st -> st.is(direct) || st.is(Items.FURNACE) || IS_STONE_BASE.test(st) || IS_LOGS.test(st);
        if (b == Blocks.HAY_BLOCK) return st -> st.is(Items.HAY_BLOCK) || st.is(Items.WHEAT);
        if (b == Blocks.GOLD_BLOCK) return st -> st.is(Items.GOLD_BLOCK) || st.is(Items.GOLD_INGOT);
        if (b == Blocks.BOOKSHELF) return st -> st.is(Items.BOOKSHELF) || st.is(Items.BOOK) || IS_PLANKS.test(st) || IS_LOGS.test(st);
        if (b == Blocks.LECTERN) return st -> st.is(Items.LECTERN) || st.is(Items.BOOKSHELF) || IS_PLANKS.test(st) || IS_LOGS.test(st);
        return st -> st.is(direct);
    }

    /** Matches a raw request item (used by Courier & restock!). */
    public static Predicate<ItemStack> supplyPredicateForRawItem(Item rawItem) {
        if (rawItem == Items.OAK_LOG) return st -> IS_LOGS.test(st) || IS_PLANKS.test(st);
        if (rawItem == Items.COBBLESTONE) return IS_STONE_BASE;
        if (rawItem == Items.SANDSTONE) return st -> IS_SANDSTONE_BASE.test(st) || st.is(Items.SAND);
        if (rawItem == Items.GLASS) return IS_GLASS_OR_PANE;
        if (rawItem == Items.COAL) return IS_TORCH_OR_COAL;
        if (rawItem == Items.HAY_BLOCK) return st -> st.is(Items.HAY_BLOCK) || st.is(Items.WHEAT);
        if (rawItem == Items.GOLD_BLOCK) return st -> st.is(Items.GOLD_BLOCK) || st.is(Items.GOLD_INGOT);
        return st -> st.is(rawItem);
    }

    public static String formatMissingSummary(Map<Item, Integer> missing) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Item, Integer> e : missing.entrySet()) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(e.getValue()).append("x ").append(e.getKey().getName(e.getKey().getDefaultInstance()).getString());
        }
        return sb.toString();
    }

    /** Machine-readable item list (`items:minecraft:oak_log=14;minecraft:sandstone=12`) so the Request UI renders icons & alternatives! */
    public static String encodeMissingItems(Map<Item, Integer> missing) {
        if (missing == null || missing.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("items:");
        boolean first = true;
        for (Map.Entry<Item, Integer> e : missing.entrySet()) {
            if (!first) sb.append(';');
            first = false;
            net.minecraft.resources.Identifier id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.getKey());
            sb.append(id).append('=').append(e.getValue());
        }
        return sb.toString();
    }

    /** Decodes `items:id=cnt;...` into a clean localized text summary for chat messages & collapsed rows. */
    public static String decodeItemsToHumanText(String detail) {
        if (detail == null || !detail.startsWith("items:")) return detail != null ? detail : "";
        String body = detail.substring("items:".length());
        StringBuilder sb = new StringBuilder();
        for (String part : body.split(";")) {
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            net.minecraft.resources.Identifier id = net.minecraft.resources.Identifier.tryParse(part.substring(0, eq));
            if (id == null) continue;
            Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(id);
            String qty = part.substring(eq + 1);
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(qty).append("x ").append(item.getName(item.getDefaultInstance()).getString());
        }
        return sb.toString();
    }

    private static int countAcross(ColonistEntity colonist, List<HutBlockEntity> huts, List<PostboxBlockEntity> postboxes, Predicate<ItemStack> pred) {
        int total = colonist != null ? colonist.countInBackpack(pred) : 0;
        if (huts != null) {
            for (HutBlockEntity be : huts) {
                for (ItemStack st : be.getItems()) {
                    if (!st.isEmpty() && pred.test(st)) total += st.getCount();
                }
            }
        }
        if (postboxes != null) {
            for (PostboxBlockEntity pb : postboxes) {
                total += pb.countMatching(pred);
            }
        }
        return total;
    }
}

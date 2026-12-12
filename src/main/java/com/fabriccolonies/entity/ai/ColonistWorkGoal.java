package com.fabriccolonies.entity.ai;

import com.fabriccolonies.api.ColonyIntegrationApi;
import com.fabriccolonies.blueprint.BlueprintGenerator;
import com.fabriccolonies.blueprint.ColonyBlueprint;
import com.fabriccolonies.block.HutBlockEntity;
import com.fabriccolonies.colony.*;
import com.fabriccolonies.config.ColonyConfig;
import com.fabriccolonies.entity.ColonistEntity;
import net.minecraft.block.*;
import net.minecraft.block.enums.SlabType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;

public class ColonistWorkGoal extends Goal {
    private final ColonistEntity colonist;
    private int workTickCooldown = 20;
    private BlockPos activeTargetPos = null;
    private ItemStack courierCargo = ItemStack.EMPTY;

    public ColonistWorkGoal(ColonistEntity colonist) {
        this.colonist = colonist;
        this.setControls(EnumSet.of(Control.MOVE, Control.LOOK));
    }

    @Override
    public boolean canStart() {
        ColonistJob job = colonist.getJob();
        if (job == ColonistJob.UNEMPLOYED || job == ColonistJob.GUARD) {
            return false;
        }
        return colonist.getWorld() instanceof ServerWorld sw
                && (!sw.isNight() || ColonyIntegrationApi.worksAtNight(colonist))
                && colonist.getColonyId() > 0
                && colonist.getWorkHutPos() != null;
    }

    @Override
    public boolean shouldContinue() {
        return canStart();
    }

    @Override
    public void tick() {
        if (!(colonist.getWorld() instanceof ServerWorld world)) return;
        if (workTickCooldown > 0) {
            workTickCooldown--;
            return;
        }

        ColonyManager manager = ColonyManager.get(world);
        ColonyData colony = manager.getColony(colonist.getColonyId());
        BlockPos hutPos = colonist.getWorkHutPos();
        if (colony == null || hutPos == null) {
            workTickCooldown = 40;
            return;
        }

        HutRecord hutRecord = colony.getHut(hutPos);
        int hutLevel = hutRecord != null ? Math.max(1, hutRecord.getLevel()) : 1;

        switch (colonist.getJob()) {
            case BUILDER -> tickBuilder(world, manager, colony, hutPos);
            case LUMBERJACK -> tickLumberjack(world, colony, hutPos, hutLevel);
            case MINER -> tickMiner(world, hutPos, hutLevel);
            case FARMER -> tickFarmer(world, hutPos, hutLevel);
            case COURIER -> tickCourier(world, colony, hutPos);
            default -> workTickCooldown = 40;
        }
    }

    // ==================== BUILDER ====================
    private void tickBuilder(ServerWorld world, ColonyManager manager, ColonyData colony, BlockPos builderHutPos) {
        if (colony.getBuildQueue().isEmpty()) {
            moveNearIfFar(builderHutPos.south(), 4.0, 0.9);
            workTickCooldown = 30;
            return;
        }

        BuildOrder order = colony.getBuildQueue().get(0);
        BlockPos sitePos = order.getHutPos();
        int half = order.getHutType().getFootprintSize() / 2;
        BlockPos stagingPos = sitePos.south(half + 2);

        // Keep Builder standing cleanly OUTSIDE the building footprint at the front staging spot
        double distSqToSite = colonist.getBlockPos().getSquaredDistance(sitePos);
        boolean insideFootprint = Math.abs(colonist.getBlockX() - sitePos.getX()) <= half
                && Math.abs(colonist.getBlockZ() - sitePos.getZ()) <= half;

        if (insideFootprint || distSqToSite > 49.0) {
            if (ColonyIntegrationApi.canTeleportToWork(colonist, stagingPos)) {
                teleportColonist(world, stagingPos);
            } else {
                colonist.getNavigation().startMovingTo(stagingPos.getX() + 0.5, stagingPos.getY(), stagingPos.getZ() + 0.5, 1.1);
                workTickCooldown = 12;
                return;
            }
        }

        ColonyBlueprint blueprint = BlueprintGenerator.generate(order.getHutType(), order.getTargetLevel());
        List<ColonyBlueprint.BlockPlacement> placements = blueprint.getPlacements();
        order.setTotalSteps(placements.size());

        // On step 0, verify/consume materials unless Free Build mode is enabled
        if (order.getCurrentStep() == 0 && !colony.isFreeBuildMode()) {
            HutBlockEntity builderBe = getHutBe(world, builderHutPos);
            Map<Item, Integer> cost = blueprint.getMaterialCost();
            boolean paid = false;
            if (builderBe != null && builderBe.consumeAllMaterials(cost)) {
                paid = true;
            } else {
                // Also allow pulling from Warehouse if Builder's Hut doesn't have enough
                for (HutRecord wh : colony.getHutsByType(HutType.WAREHOUSE)) {
                    HutBlockEntity whBe = getHutBe(world, wh.getPos());
                    if (whBe != null && whBe.consumeAllMaterials(cost)) {
                        paid = true;
                        break;
                    }
                }
            }
            if (!paid) {
                if (colonist.canSendMaterialReminder()) {
                    StringBuilder missing = new StringBuilder();
                    for (Map.Entry<Item, Integer> e : cost.entrySet()) {
                        if (!missing.isEmpty()) missing.append(", ");
                        missing.append(e.getValue()).append("x ").append(e.getKey().getName().getString());
                    }
                    ColonyManager.notifyOwner(world, colony, Text.translatable(
                            "message.fabriccolonies.builder_needs_materials",
                            colonist.getColonistName(),
                            order.getHutType().getDisplayName(),
                            missing.toString()
                    ).formatted(Formatting.YELLOW));
                }
                workTickCooldown = 40;
                return;
            }
        }

        // Advance through placements, skipping already-matching blocks to feel snappy
        int step = order.getCurrentStep();
        boolean placedSomething = false;
        while (step < placements.size()) {
            ColonyBlueprint.BlockPlacement placement = placements.get(step);
            BlockPos worldPos = sitePos.add(placement.offset());
            step++;

            // Never overwrite the hut block itself or bedrock
            if (worldPos.equals(sitePos)) continue;
            BlockState existing = world.getBlockState(worldPos);
            if (existing.isOf(Blocks.BEDROCK) || existing.getBlock() instanceof com.fabriccolonies.block.HutBlock) {
                continue;
            }
            if (existing.equals(placement.state())) {
                continue;
            }

            // Safely nudge any non-player entity out of a block BEFORE placing solid material there
            if (!placement.state().isAir() && !placement.state().getCollisionShape(world, worldPos).isEmpty()) {
                evictEntitiesFromPlacement(world, worldPos, stagingPos);
            }

            world.setBlockState(worldPos, placement.state(), Block.NOTIFY_ALL);
            colonist.swingHand(Hand.MAIN_HAND);
            colonist.getLookControl().lookAt(worldPos.getX() + 0.5, worldPos.getY() + 0.5, worldPos.getZ() + 0.5);
            world.playSound(null, worldPos, placement.state().getSoundGroup().getPlaceSound(), SoundCategory.BLOCKS, 0.5f, 1.0f);
            world.spawnParticles(ParticleTypes.CLOUD, worldPos.getX() + 0.5, worldPos.getY() + 0.5, worldPos.getZ() + 0.5, 2, 0.2, 0.2, 0.2, 0.01);
            placedSomething = true;
            break;
        }

        order.setCurrentStep(step);
        manager.markDirty();

        if (order.isComplete()) {
            HutRecord hut = colony.getHut(sitePos);
            if (hut != null) {
                hut.setLevel(order.getTargetLevel());
            }
            colony.getBuildQueue().remove(0);
            colonist.addSkillXp(25);
            manager.markDirty();
            world.playSound(null, sitePos, SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.BLOCKS, 0.7f, 1.2f);
            world.spawnParticles(ParticleTypes.HAPPY_VILLAGER, sitePos.getX() + 0.5, sitePos.getY() + 1.5, sitePos.getZ() + 0.5, 12, 0.8, 0.8, 0.8, 0.05);
            ColonyManager.notifyOwner(world, colony, Text.translatable(
                    "message.fabriccolonies.build_complete",
                    order.getHutType().getDisplayName(),
                    order.getTargetLevel(),
                    colonist.getColonistName()
            ).formatted(Formatting.GOLD));
            workTickCooldown = 20;
        } else {
            int speedBonus = Math.min(4, colonist.getSkillLevel() / 2);
            int baseTicks = placedSomething
                    ? Math.max(2, ColonyConfig.get().builderTicksPerBlock - speedBonus)
                    : 2;
            workTickCooldown = Math.max(2, Math.round(baseTicks * ColonyIntegrationApi.getWorkSpeedMultiplier(colonist, ColonistJob.BUILDER)));
        }
    }

    // ==================== LUMBERJACK ====================
    private void tickLumberjack(ServerWorld world, ColonyData colony, BlockPos hutPos, int hutLevel) {
        if (activeTargetPos == null || !world.getBlockState(activeTargetPos).isIn(BlockTags.LOGS)) {
            activeTargetPos = findNearbyTreeLog(world, colony, hutPos, 14 + hutLevel * 2);
            if (activeTargetPos == null) {
                moveNearIfFar(hutPos.south(), 4.0, 0.85);
                workTickCooldown = ColonyConfig.get().workerActionIntervalTicks;
                return;
            }
        }

        if (colonist.getBlockPos().getSquaredDistance(activeTargetPos) > 12.0) {
            colonist.getNavigation().startMovingTo(activeTargetPos.getX() + 0.5, activeTargetPos.getY(), activeTargetPos.getZ() + 0.5, 1.0);
            workTickCooldown = 15;
            return;
        }

        // Chop up to 6 vertical logs of the tree trunk
        HutBlockEntity hutBe = getHutBe(world, hutPos);
        BlockPos base = activeTargetPos;
        int chopped = 0;
        Block firstLogBlock = world.getBlockState(base).getBlock();

        for (int dy = 0; dy < 7; dy++) {
            BlockPos check = base.up(dy);
            BlockState st = world.getBlockState(check);
            if (st.isIn(BlockTags.LOGS)) {
                Item logItem = st.getBlock().asItem();
                world.breakBlock(check, false);
                if (hutBe != null && logItem != Items.AIR) {
                    hutBe.insertStack(new ItemStack(logItem, 1));
                }
                chopped++;
            } else {
                break;
            }
        }

        if (chopped > 0) {
            colonist.swingHand(Hand.MAIN_HAND);
            colonist.addSkillXp(4 * chopped);
            if (hutBe != null) {
                int bonusLogs = ColonyIntegrationApi.getBonusYield(world, colonist, ColonistJob.LUMBERJACK);
                if (bonusLogs > 0 && firstLogBlock.asItem() != Items.AIR) {
                    hutBe.insertStack(new ItemStack(firstLogBlock.asItem(), bonusLogs));
                }
                if (world.random.nextFloat() < 0.25f) {
                    hutBe.insertStack(new ItemStack(Items.STICK, 2));
                }
                if (world.random.nextFloat() < 0.12f) {
                    hutBe.insertStack(new ItemStack(Items.APPLE, 1));
                }
            }
            // Replant sapling if dirt/grass is below
            BlockState below = world.getBlockState(base.down());
            if (below.isIn(BlockTags.DIRT) && world.getBlockState(base).isAir()) {
                world.setBlockState(base, saplingForLog(firstLogBlock).getDefaultState(), Block.NOTIFY_ALL);
            }
        }

        activeTargetPos = null;
        int baseLumber = Math.max(25, ColonyConfig.get().workerActionIntervalTicks - hutLevel * 5);
        workTickCooldown = Math.max(15, Math.round(baseLumber * ColonyIntegrationApi.getWorkSpeedMultiplier(colonist, ColonistJob.LUMBERJACK)));
    }

    private BlockPos findNearbyTreeLog(ServerWorld world, ColonyData colony, BlockPos hutPos, int radius) {
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (int dx = -radius; dx <= radius; dx += 2) {
            for (int dz = -radius; dz <= radius; dz += 2) {
                for (int dy = -2; dy <= 4; dy++) {
                    BlockPos pos = hutPos.add(dx, dy, dz);
                    if (isInsideAnyHutFootprint(colony, pos)) continue;
                    BlockState state = world.getBlockState(pos);
                    if (state.isIn(BlockTags.LOGS) && world.getBlockState(pos.down()).isIn(BlockTags.DIRT)) {
                        double d = hutPos.getSquaredDistance(pos);
                        if (d < bestDist) {
                            bestDist = d;
                            best = pos;
                        }
                    }
                }
            }
        }
        return best;
    }

    private static boolean isInsideAnyHutFootprint(ColonyData colony, BlockPos pos) {
        for (HutRecord hut : colony.getHuts().values()) {
            int half = hut.getType().getFootprintSize() / 2 + 1;
            BlockPos hp = hut.getPos();
            if (Math.abs(pos.getX() - hp.getX()) <= half && Math.abs(pos.getZ() - hp.getZ()) <= half) {
                return true;
            }
        }
        return false;
    }

    private static Block saplingForLog(Block log) {
        if (log == Blocks.SPRUCE_LOG) return Blocks.SPRUCE_SAPLING;
        if (log == Blocks.BIRCH_LOG) return Blocks.BIRCH_SAPLING;
        if (log == Blocks.JUNGLE_LOG) return Blocks.JUNGLE_SAPLING;
        if (log == Blocks.ACACIA_LOG) return Blocks.ACACIA_SAPLING;
        if (log == Blocks.DARK_OAK_LOG) return Blocks.DARK_OAK_SAPLING;
        if (log == Blocks.CHERRY_LOG) return Blocks.CHERRY_SAPLING;
        return Blocks.OAK_SAPLING;
    }

    // ==================== MINER ====================
    private void tickMiner(ServerWorld world, BlockPos hutPos, int hutLevel) {
        if (colonist.getBlockPos().getSquaredDistance(hutPos) > 16.0) {
            colonist.getNavigation().startMovingTo(hutPos.getX() + 0.5, hutPos.getY(), hutPos.getZ() + 1.5, 0.95);
            workTickCooldown = 20;
            return;
        }

        HutBlockEntity hutBe = getHutBe(world, hutPos);
        if (hutBe != null) {
            colonist.swingHand(Hand.MAIN_HAND);
            world.playSound(null, hutPos, SoundEvents.BLOCK_STONE_BREAK, SoundCategory.BLOCKS, 0.5f, 0.9f);
            world.spawnParticles(ParticleTypes.CRIT, colonist.getX(), colonist.getY() + 1.0, colonist.getZ(), 4, 0.3, 0.3, 0.3, 0.05);

            // Always mine cobblestone/deepslate + level-scaled ore bonus
            hutBe.insertStack(new ItemStack(hutLevel >= 3 ? Items.COBBLED_DEEPSLATE : Items.COBBLESTONE, 2 + hutLevel / 2));

            float roll = world.random.nextFloat();
            ItemStack ore = pickMinerLoot(hutLevel, roll);
            if (!ore.isEmpty()) {
                int bonusOre = ColonyIntegrationApi.getBonusYield(world, colonist, ColonistJob.MINER);
                if (bonusOre > 0) {
                    ore.increment(bonusOre);
                }
                hutBe.insertStack(ore);
            }
            colonist.addSkillXp(5);
        }

        int baseMine = Math.max(30, ColonyConfig.get().workerActionIntervalTicks + 20 - hutLevel * 8);
        workTickCooldown = Math.max(15, Math.round(baseMine * ColonyIntegrationApi.getWorkSpeedMultiplier(colonist, ColonistJob.MINER)));
    }

    public static ItemStack pickMinerLoot(int hutLevel, float roll) {
        if (hutLevel >= 5 && roll < 0.03f) return new ItemStack(Items.ANCIENT_DEBRIS, 1);
        if (hutLevel >= 5 && roll < 0.10f) return new ItemStack(Items.EMERALD, 1);
        if (hutLevel >= 4 && roll < 0.18f) return new ItemStack(Items.DIAMOND, 1);
        if (hutLevel >= 3 && roll < 0.32f) return new ItemStack(Items.RAW_GOLD, 1);
        if (hutLevel >= 3 && roll < 0.45f) return new ItemStack(Items.REDSTONE, 2);
        if (hutLevel >= 3 && roll < 0.55f) return new ItemStack(Items.LAPIS_LAZULI, 2);
        if (hutLevel >= 2 && roll < 0.72f) return new ItemStack(Items.RAW_IRON, 1);
        if (roll < 0.88f) return new ItemStack(Items.COAL, 2);
        return new ItemStack(Items.RAW_COPPER, 2);
    }

    // ==================== FARMER ====================
    private void tickFarmer(ServerWorld world, BlockPos hutPos, int hutLevel) {
        int bonusCrop = ColonyIntegrationApi.getBonusYield(world, colonist, ColonistJob.FARMER);
        int baseCd = runSmartFarmerStep(world, colonist, hutPos, hutLevel, bonusCrop, () -> colonist.addSkillXp(4));
        workTickCooldown = Math.max(10, Math.round(baseCd * ColonyIntegrationApi.getWorkSpeedMultiplier(colonist, ColonistJob.FARMER)));
    }

    /**
     * Shared smart terraforming Farmer logic used by both Colonist Farmers and MCA Villager Farmers:
     * 1) Harvests mature crops and replants
     * 2) Clears grass, tall grass, ferns, flowers, and snow layers cleanly
     * 3) Digs down raised dirt/grass bumps (1-2 blocks above farm level) and stores dirt
     * 4) Fills 1-3 block dips/hollows with dirt to create a flat continuous field
     * 5) Places waterlogged top oak slabs topped with torches for freeze-proof hydration and farm lighting
     * 6) Tills & plants neat striped crop rows (Wheat, Carrots, Potatoes) while keeping a clear front walkway
     */
    public static int runSmartFarmerStep(ServerWorld world, MobEntity worker, BlockPos hutPos,
                                         int hutLevel, int bonusYield, Runnable onHarvestXp) {
        int radius = 5 + hutLevel;
        HutBlockEntity hutBe = getHutBe(world, hutPos);

        BlockPos cropToHarvest = null;
        BlockPos foliageToClear = null;
        BlockPos bumpToDig = null;
        BlockPos dipToFill = null;
        BlockPos groundToReplace = null;
        BlockPos walkwayToPave = null;
        BlockPos waterSpot = null;
        BlockPos soilToPlant = null;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                // Skip inside the 5x5 hut footprint (and 1-block roof margin)
                if (Math.abs(dx) <= 3 && Math.abs(dz) <= 3) continue;

                BlockPos pos = hutPos.add(dx, 0, dz);
                BlockState state = world.getBlockState(pos);
                BlockState above = world.getBlockState(pos.up());
                BlockState below = world.getBlockState(pos.down());

                // Keep a clean walkable 1-block Dirt Path straight out of the South doorway
                if (dx == 0 && dz >= 4) {
                    if (walkwayToPave == null && state.isAir()
                            && !below.isOf(Blocks.DIRT_PATH)
                            && (below.isOf(Blocks.GRASS_BLOCK) || below.isOf(Blocks.DIRT) || isReplaceableFarmGround(world, pos.down(), below))) {
                        walkwayToPave = pos.down();
                    }
                    continue;
                }

                // 1) Mature crop ready to harvest
                if (cropToHarvest == null && state.getBlock() instanceof CropBlock crop && crop.isMature(state)) {
                    cropToHarvest = pos;
                    break;
                }

                // 2) Clear grass/tall grass/flowers/ferns on the farm plot (or atop a 1-block bump)
                if (foliageToClear == null) {
                    if (isClearableFoliage(state)) {
                        foliageToClear = pos;
                    } else if (isTerraformableSoil(state) && isClearableFoliage(above)) {
                        foliageToClear = pos.up();
                    }
                }

                // 3) Dig raised soil/sand/gravel/stone bumps (1-2 blocks above farm surface) to flatten terrain
                if (bumpToDig == null) {
                    if (isTerraformableSoil(above)) {
                        bumpToDig = pos.up();
                    } else if (isTerraformableSoil(state)) {
                        bumpToDig = pos;
                    }
                }

                // 4) Symmetrical irrigation water holes at (±5, -1, ±5):
                //    Waterlogged top oak slab (freeze-proof in cold biomes, flush to walk on) + torch on top
                boolean isIrrigationSlot = (Math.abs(dx) == 5 && Math.abs(dz) == 5);
                if (isIrrigationSlot) {
                    boolean hasWaterloggedTopSlab = below.isOf(Blocks.OAK_SLAB)
                            && below.get(SlabBlock.TYPE) == SlabType.TOP
                            && below.get(SlabBlock.WATERLOGGED);
                    boolean hasTorch = state.isOf(Blocks.TORCH);
                    if (waterSpot == null && (!hasWaterloggedTopSlab || !hasTorch)
                            && (state.isAir() || state.isOf(Blocks.LILY_PAD) || state.isOf(Blocks.TORCH) || isClearableFoliage(state))
                            && !world.getBlockState(pos.down(2)).isAir()) {
                        waterSpot = pos;
                    }
                    continue;
                }

                // 5) Fill 1-3 block hollows/dips under the farm level with dirt
                if (dipToFill == null && (below.isAir() || isClearableFoliage(below))) {
                    if (hasSolidSupportBelow(world, pos.down(), 3)) {
                        dipToFill = pos.down();
                    }
                }

                // 6) Replace non-dirt ground blocks (sand, gravel, stone, clay, etc.) with dirt so the entire plot is farmable!
                if (groundToReplace == null && state.isAir() && isReplaceableFarmGround(world, pos.down(), below)) {
                    groundToReplace = pos.down();
                }

                // 7) Till & plant on leveled dirt/grass/farmland
                if (soilToPlant == null && state.isAir()
                        && (below.isOf(Blocks.FARMLAND) || below.isOf(Blocks.GRASS_BLOCK) || below.isOf(Blocks.DIRT))) {
                    soilToPlant = pos;
                }
            }
            if (cropToHarvest != null) break;
        }

        // Execute highest-priority farm task
        if (cropToHarvest != null) {
            if (!moveCloseEnough(worker, cropToHarvest, 10.0)) return 14;
            Block cropBlock = world.getBlockState(cropToHarvest).getBlock();
            Item yield = cropYieldItem(cropBlock);
            world.setBlockState(cropToHarvest, cropBlock.getDefaultState(), Block.NOTIFY_ALL);
            worker.swingHand(Hand.MAIN_HAND);
            world.playSound(null, cropToHarvest, SoundEvents.BLOCK_CROP_BREAK, SoundCategory.BLOCKS, 0.6f, 1.0f);
            if (hutBe != null) {
                hutBe.insertStack(new ItemStack(yield, 1 + hutLevel / 2 + bonusYield));
                if (yield == Items.WHEAT && world.random.nextFloat() < 0.3f) {
                    hutBe.insertStack(new ItemStack(Items.BREAD, 1));
                }
            }
            if (onHarvestXp != null) onHarvestXp.run();
            return 22;
        }

        if (foliageToClear != null) {
            if (!moveCloseEnough(worker, foliageToClear, 12.0)) return 12;
            world.breakBlock(foliageToClear, false);
            worker.swingHand(Hand.MAIN_HAND);
            return 12;
        }

        if (bumpToDig != null) {
            if (!moveCloseEnough(worker, bumpToDig, 12.0)) return 12;
            if (isClearableFoliage(world.getBlockState(bumpToDig.up()))) {
                world.breakBlock(bumpToDig.up(), false);
            }
            Item dugItem = world.getBlockState(bumpToDig).getBlock().asItem();
            world.setBlockState(bumpToDig, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
            worker.swingHand(Hand.MAIN_HAND);
            world.playSound(null, bumpToDig, SoundEvents.BLOCK_GRASS_BREAK, SoundCategory.BLOCKS, 0.6f, 0.95f);
            if (hutBe != null && dugItem != Items.AIR) {
                hutBe.insertStack(new ItemStack(dugItem == Items.GRASS_BLOCK ? Items.DIRT : dugItem, 1));
            }
            return 14;
        }

        if (dipToFill != null) {
            if (!moveCloseEnough(worker, dipToFill.up(), 12.0)) return 12;
            // Fill support column from bottom up so dirt never floats
            for (int dy = 2; dy >= 0; dy--) {
                BlockPos fillPos = dipToFill.down(dy);
                BlockState fs = world.getBlockState(fillPos);
                if (fs.isAir() || isClearableFoliage(fs)) {
                    world.setBlockState(fillPos, Blocks.DIRT.getDefaultState(), Block.NOTIFY_ALL);
                }
            }
            if (hutBe != null) {
                hutBe.consumeItem(Items.DIRT, 1); // Uses stored dirt when available; otherwise fills freely
            }
            worker.swingHand(Hand.MAIN_HAND);
            world.playSound(null, dipToFill, SoundEvents.BLOCK_GRAVEL_PLACE, SoundCategory.BLOCKS, 0.6f, 0.95f);
            return 14;
        }

        if (groundToReplace != null) {
            if (!moveCloseEnough(worker, groundToReplace.up(), 12.0)) return 12;
            BlockState oldState = world.getBlockState(groundToReplace);
            Item oldItem = oldState.getBlock().asItem();
            world.setBlockState(groundToReplace, Blocks.DIRT.getDefaultState(), Block.NOTIFY_ALL);
            worker.swingHand(Hand.MAIN_HAND);
            world.playSound(null, groundToReplace, oldState.getSoundGroup().getBreakSound(), SoundCategory.BLOCKS, 0.55f, 1.0f);
            if (hutBe != null) {
                if (oldItem != Items.AIR) {
                    hutBe.insertStack(new ItemStack(oldItem, 1));
                }
                hutBe.consumeItem(Items.DIRT, 1);
            }
            return 12;
        }

        if (waterSpot != null) {
            if (!moveCloseEnough(worker, waterSpot, 12.0)) return 12;
            BlockState waterloggedTopSlab = Blocks.OAK_SLAB.getDefaultState()
                    .with(SlabBlock.TYPE, SlabType.TOP)
                    .with(SlabBlock.WATERLOGGED, true);
            world.setBlockState(waterSpot.down(), waterloggedTopSlab, Block.NOTIFY_ALL);
            world.setBlockState(waterSpot, Blocks.TORCH.getDefaultState(), Block.NOTIFY_ALL);
            worker.swingHand(Hand.MAIN_HAND);
            world.playSound(null, waterSpot, SoundEvents.ITEM_BUCKET_EMPTY, SoundCategory.BLOCKS, 0.5f, 1.0f);
            return 20;
        }

        if (soilToPlant != null) {
            if (!moveCloseEnough(worker, soilToPlant, 10.0)) return 14;
            BlockPos belowPos = soilToPlant.down();
            if (!world.getBlockState(belowPos).isOf(Blocks.FARMLAND)) {
                world.setBlockState(belowPos, Blocks.FARMLAND.getDefaultState().with(FarmlandBlock.MOISTURE, 7), Block.NOTIFY_ALL);
            }
            // Neat striped rows by X coordinate
            int stripe = Math.floorMod(soilToPlant.getX() - hutPos.getX(), 3);
            Block cropChoice = switch (stripe) {
                case 0 -> Blocks.WHEAT;
                case 1 -> Blocks.CARROTS;
                default -> Blocks.POTATOES;
            };
            world.setBlockState(soilToPlant, cropChoice.getDefaultState(), Block.NOTIFY_ALL);
            worker.swingHand(Hand.MAIN_HAND);
            world.playSound(null, soilToPlant, SoundEvents.ITEM_HOE_TILL, SoundCategory.BLOCKS, 0.5f, 1.0f);
            return 20;
        }

        if (walkwayToPave != null) {
            if (!moveCloseEnough(worker, walkwayToPave.up(), 12.0)) return 14;
            world.setBlockState(walkwayToPave, Blocks.DIRT_PATH.getDefaultState(), Block.NOTIFY_ALL);
            worker.swingHand(Hand.MAIN_HAND);
            world.playSound(null, walkwayToPave, SoundEvents.ITEM_SHOVEL_FLATTEN, SoundCategory.BLOCKS, 0.5f, 1.0f);
            return 14;
        }

        if (worker.getBlockPos().getSquaredDistance(hutPos.south(4)) > 16.0) {
            worker.getNavigation().startMovingTo(hutPos.getX() + 0.5, hutPos.getY(), hutPos.getZ() + 4.5, 0.85);
        }
        return ColonyConfig.get().workerActionIntervalTicks;
    }

    private static boolean moveCloseEnough(MobEntity worker, BlockPos target, double maxDistSq) {
        if (worker.getBlockPos().getSquaredDistance(target) > maxDistSq) {
            worker.getNavigation().startMovingTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 1.0);
            return false;
        }
        return true;
    }

    public static boolean isClearableFoliage(BlockState state) {
        if (state.isAir()) return false;
        Block b = state.getBlock();
        if (b instanceof CropBlock || b instanceof LilyPadBlock || b instanceof TorchBlock) return false;
        return b instanceof ShortPlantBlock
                || b instanceof TallPlantBlock
                || b instanceof FlowerBlock
                || b instanceof DeadBushBlock
                || b instanceof SnowBlock
                || state.isIn(BlockTags.FLOWERS)
                || (state.isReplaceable() && state.getFluidState().isEmpty());
    }

    public static boolean isTerraformableSoil(BlockState state) {
        return state.isOf(Blocks.GRASS_BLOCK)
                || state.isOf(Blocks.DIRT)
                || state.isOf(Blocks.COARSE_DIRT)
                || state.isOf(Blocks.ROOTED_DIRT)
                || state.isOf(Blocks.PODZOL)
                || state.isOf(Blocks.SAND)
                || state.isOf(Blocks.RED_SAND)
                || state.isOf(Blocks.SANDSTONE)
                || state.isOf(Blocks.GRAVEL)
                || state.isOf(Blocks.CLAY)
                || state.isOf(Blocks.MUD)
                || state.isOf(Blocks.STONE)
                || state.isOf(Blocks.ANDESITE)
                || state.isOf(Blocks.DIORITE)
                || state.isOf(Blocks.GRANITE);
    }

    public static boolean isReplaceableFarmGround(ServerWorld world, BlockPos groundPos, BlockState below) {
        if (below.isAir() || !below.getFluidState().isEmpty()) return false;
        if (below.isOf(Blocks.FARMLAND) || below.isOf(Blocks.DIRT) || below.isOf(Blocks.GRASS_BLOCK)) return false;
        if (below.isOf(Blocks.BEDROCK) || below.getBlock() instanceof com.fabriccolonies.block.HutBlock) return false;
        if (world.getBlockEntity(groundPos) != null) return false;
        // Never replace blocks inside any colony hut's building footprint
        ColonyData colony = ColonyManager.get(world).findColonyAt(groundPos);
        if (colony != null && isInsideAnyHutFootprint(colony, groundPos)) return false;
        float hardness = below.getHardness(world, groundPos);
        return hardness >= 0.0f && hardness <= 6.0f;
    }

    private static boolean hasSolidSupportBelow(ServerWorld world, BlockPos pos, int maxDepth) {
        for (int i = 1; i <= maxDepth; i++) {
            BlockState below = world.getBlockState(pos.down(i));
            if (!below.isAir() && !isClearableFoliage(below) && below.getFluidState().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static Item cropYieldItem(Block cropBlock) {
        if (cropBlock == Blocks.CARROTS) return Items.CARROT;
        if (cropBlock == Blocks.POTATOES) return Items.POTATO;
        if (cropBlock == Blocks.BEETROOTS) return Items.BEETROOT;
        return Items.WHEAT;
    }

    // ==================== COURIER ====================
    private void tickCourier(ServerWorld world, ColonyData colony, BlockPos warehousePos) {
        HutBlockEntity warehouseBe = getHutBe(world, warehousePos);
        if (warehouseBe == null) {
            workTickCooldown = 40;
            return;
        }

        // If carrying cargo, deliver to Warehouse
        if (!courierCargo.isEmpty()) {
            if (colonist.getBlockPos().getSquaredDistance(warehousePos) > 12.0) {
                if (ColonyIntegrationApi.canTeleportToWork(colonist, warehousePos.south())) {
                    teleportColonist(world, warehousePos.south());
                } else {
                    colonist.getNavigation().startMovingTo(warehousePos.getX() + 0.5, warehousePos.getY(), warehousePos.getZ() + 1.5, 1.05);
                    workTickCooldown = 15;
                    return;
                }
            }
            courierCargo = warehouseBe.insertStack(courierCargo);
            colonist.swingHand(Hand.MAIN_HAND);
            colonist.addSkillXp(3);
            workTickCooldown = Math.max(10, Math.round(25 * ColonyIntegrationApi.getWorkSpeedMultiplier(colonist, ColonistJob.COURIER)));
            return;
        }

        // Find a producer hut with items to collect
        for (HutRecord hut : colony.getHuts().values()) {
            HutType t = hut.getType();
            if (t == HutType.LUMBERJACK || t == HutType.MINER || t == HutType.FARMER) {
                HutBlockEntity producerBe = getHutBe(world, hut.getPos());
                if (producerBe != null && !producerBe.isEmpty()) {
                    if (colonist.getBlockPos().getSquaredDistance(hut.getPos()) > 12.0) {
                        if (ColonyIntegrationApi.canTeleportToWork(colonist, hut.getPos().south())) {
                            teleportColonist(world, hut.getPos().south());
                        } else {
                            colonist.getNavigation().startMovingTo(hut.getPos().getX() + 0.5, hut.getPos().getY(), hut.getPos().getZ() + 1.5, 1.05);
                            workTickCooldown = 15;
                            return;
                        }
                    }
                    courierCargo = producerBe.extractAnyStack(32);
                    colonist.swingHand(Hand.MAIN_HAND);
                    workTickCooldown = Math.max(8, Math.round(15 * ColonyIntegrationApi.getWorkSpeedMultiplier(colonist, ColonistJob.COURIER)));
                    return;
                }
            }
        }

        moveNearIfFar(warehousePos.south(), 4.0, 0.85);
        workTickCooldown = 50;
    }

    public static void evictEntitiesFromPlacement(ServerWorld world, BlockPos blockPos, BlockPos safeSpot) {
        Box box = new Box(blockPos).expand(0.15);
        List<LivingEntity> colliding = world.getEntitiesByClass(LivingEntity.class, box,
                e -> e.isAlive() && !(e instanceof PlayerEntity));
        if (colliding.isEmpty()) return;
        BlockPos dest = safeSpot;
        if (!world.getBlockState(dest).isAir() || !world.getBlockState(dest.up()).isAir()) {
            dest = world.getTopPosition(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, safeSpot);
        }
        for (LivingEntity entity : colliding) {
            entity.teleport(dest.getX() + 0.5, dest.getY(), dest.getZ() + 0.5, false);
        }
    }

    private void teleportColonist(ServerWorld world, BlockPos dest) {
        world.spawnParticles(ParticleTypes.PORTAL, colonist.getX(), colonist.getY() + 1.0, colonist.getZ(), 10, 0.3, 0.5, 0.3, 0.1);
        colonist.teleport(dest.getX() + 0.5, dest.getY(), dest.getZ() + 0.5, false);
        world.playSound(null, dest, SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.NEUTRAL, 0.6f, 1.1f);
        world.spawnParticles(ParticleTypes.PORTAL, dest.getX() + 0.5, dest.getY() + 1.0, dest.getZ() + 0.5, 10, 0.3, 0.5, 0.3, 0.1);
    }

    private void moveNearIfFar(BlockPos target, double maxDistSq, double speed) {
        if (colonist.getBlockPos().getSquaredDistance(target) > maxDistSq) {
            colonist.getNavigation().startMovingTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, speed);
        }
    }

    private static HutBlockEntity getHutBe(ServerWorld world, BlockPos pos) {
        return world.getBlockEntity(pos) instanceof HutBlockEntity be ? be : null;
    }
}

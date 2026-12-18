package com.fabriccolonies.entity.ai;

import com.fabriccolonies.api.ColonyIntegrationApi;
import com.fabriccolonies.blueprint.BlueprintGenerator;
import com.fabriccolonies.blueprint.ColonyBlueprint;
import com.fabriccolonies.block.HutBlockEntity;
import com.fabriccolonies.block.PostboxBlockEntity;
import com.fabriccolonies.colony.*;
import com.fabriccolonies.config.ColonyConfig;
import com.fabriccolonies.entity.ColonistEntity;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.*;
import java.util.function.Predicate;

public class ColonistWorkGoal extends Goal {
    private final ColonistEntity colonist;
    private int workTickCooldown = 20;
    private BlockPos activeTargetPos = null;
    private final Deque<BlockPos> pendingTreeLogs = new ArrayDeque<>();
    private final Deque<BlockPos> pendingOreVein = new ArrayDeque<>();
    private final List<BlockPos> placedScaffolds = new ArrayList<>();
    private BlockPos scaffoldBasePos = null;
    private BlockPos activeTreeStump = null;
    private Block activeTreeLogBlock = null;
    private ItemStack courierCargo = ItemStack.EMPTY;
    private BlockPos courierDeliveryTarget = null;
    private boolean returningToDeposit = false;
    private BlockPos lastMoveCheckPos = null;
    private int pathFailCounter = 0;

    private static final Map<Item, Item> COOKING_RECIPES = Map.of(
            Items.WHEAT, Items.BREAD,
            Items.POTATO, Items.BAKED_POTATO,
            Items.BEEF, Items.COOKED_BEEF,
            Items.PORKCHOP, Items.COOKED_PORKCHOP,
            Items.MUTTON, Items.COOKED_MUTTON,
            Items.CHICKEN, Items.COOKED_CHICKEN,
            Items.COD, Items.COOKED_COD,
            Items.SALMON, Items.COOKED_SALMON
    );

    private static final Item[] FORGE_GEAR = {
            Items.IRON_PICKAXE, Items.IRON_AXE, Items.IRON_SHOVEL, Items.IRON_HOE,
            Items.IRON_SWORD, Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.SHIELD
    };

    private static final Predicate<ItemStack> IS_PICKAXE = st -> st.is(ItemTags.PICKAXES);
    private static final Predicate<ItemStack> IS_AXE = st -> st.is(ItemTags.AXES);
    private static final Predicate<ItemStack> IS_HOE = st -> st.is(ItemTags.HOES);
    private static final Predicate<ItemStack> IS_SAPLING = st -> st.is(ItemTags.SAPLINGS);
    private static final Predicate<ItemStack> IS_FISHING_ROD = st -> st.is(Items.FISHING_ROD);
    private static final Predicate<ItemStack> IS_WATER_BUCKET = st -> st.is(Items.WATER_BUCKET);
    private static final Predicate<ItemStack> IS_SHEARS = st -> st.is(Items.SHEARS);
    private static final Predicate<ItemStack> IS_SEED_OR_CROP = st ->
            st.is(Items.WHEAT_SEEDS) || st.is(Items.CARROT) || st.is(Items.POTATO) || st.is(Items.BEETROOT_SEEDS);
    private static final Predicate<ItemStack> IS_DIRT = st -> st.is(Items.DIRT) || st.is(Items.GRASS_BLOCK);
    private static final Predicate<ItemStack> IS_TORCH = st -> st.is(Items.TORCH);
    private static final Predicate<ItemStack> IS_PLANKS = st -> st.is(ItemTags.PLANKS);
    private static final Predicate<ItemStack> IS_LOGS = st -> st.is(ItemTags.LOGS);
    private static final Predicate<ItemStack> IS_COBBLE_OR_DEEP = st ->
            st.is(Items.COBBLESTONE) || st.is(Items.COBBLED_DEEPSLATE);
    private static final Predicate<ItemStack> IS_STONE_FILLER = st ->
            st.is(Items.COBBLESTONE) || st.is(Items.COBBLED_DEEPSLATE) || st.is(Items.STONE) || st.is(Items.DIRT);
    private static final Predicate<ItemStack> IS_ANIMAL_FEED = st ->
            st.is(Items.WHEAT) || st.is(Items.CARROT) || st.is(Items.POTATO) || st.is(Items.WHEAT_SEEDS);
    private static final Predicate<ItemStack> IS_SCAFFOLDING = st -> st.is(Items.SCAFFOLDING);
    private static final Predicate<ItemStack> IS_FENCE_MATERIAL = st ->
            st.is(ItemTags.WOODEN_FENCES) || st.is(ItemTags.WOODEN_FENCES) || st.is(ItemTags.PLANKS) || st.is(ItemTags.LOGS);

    public ColonistWorkGoal(ColonistEntity colonist) {
        this.colonist = colonist;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        ColonistJob job = colonist.getJob();
        if (job == ColonistJob.UNEMPLOYED || job == ColonistJob.GUARD) {
            return false;
        }
        return colonist.level() instanceof ServerLevel sw
                && (!sw.isDarkOutside() || ColonyIntegrationApi.worksAtNight(colonist))
                && colonist.getColonyId() > 0
                && colonist.getWorkHutPos() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void stop() {
        if (!placedScaffolds.isEmpty() && colonist.level() instanceof ServerLevel sw) {
            while (!placedScaffolds.isEmpty()) {
                dismantleTopScaffold(sw);
            }
        }
        super.stop();
    }

    @Override
    public void tick() {
        if (!(colonist.level() instanceof ServerLevel world)) return;
        if (workTickCooldown > 0) {
            workTickCooldown--;
            return;
        }

        ColonyManager manager = ColonyManager.get(world);
        ColonyData colony = manager.getColony(colonist.getColonyId());
        BlockPos hutPos = colonist.getWorkHutPos();
        if (colony == null || hutPos == null) {
            colonist.setActivityKey("status.fabriccolonies.idle");
            workTickCooldown = 40;
            return;
        }

        HutRecord hutRecord = colony.getHut(hutPos);
        int hutLevel = hutRecord != null ? Math.max(1, hutRecord.getLevel()) : 1;
        Direction hutFacing = hutRecord != null ? hutRecord.getFacing() : Direction.SOUTH;
        boolean freeMode = colony.isFreeBuildMode();

        if (colonist.isInWater() && colonist.getAirSupply() < 80 && !world.canSeeSky(colonist.blockPosition().above())) {
            BlockPos front = hutPos.relative(hutFacing, 3);
            colonist.snapTo(front.getX() + 0.5, front.getY(), front.getZ() + 0.5, colonist.getYRot(), colonist.getXRot());
            colonist.getNavigation().stop();
        }

        // Citizen Hunger Gate: if starving (<= 4/20) in Normal Mode, pause work & request food at Town Hall!
        if (!freeMode && colonist.getHunger() <= 4
                && colonist.getJob() != ColonistJob.COURIER
                && colonist.getJob() != ColonistJob.COOK) {
            if (!colonist.tryEatMealFromBackpack(world)) {
                if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing,
                        ColonistEntity::isReadyToEatMeal, 4, "supply.fabriccolonies.food", false)) {
                    return;
                }
                colonist.tryEatMealFromBackpack(world);
            }
        }
        if (freeMode || colonist.getHunger() > 4) {
            markRequestResolved(manager, colony, "supply.fabriccolonies.food");
        }

        switch (colonist.getJob()) {
            case BUILDER -> tickBuilder(world, manager, colony, hutPos, hutFacing);
            case LUMBERJACK -> tickLumberjack(world, manager, colony, hutRecord, hutPos, hutFacing, hutLevel, freeMode);
            case MINER -> tickMiner(world, manager, colony, hutRecord, hutPos, hutFacing, hutLevel, freeMode);
            case FARMER -> tickFarmer(world, manager, colony, hutPos, hutFacing, hutLevel, freeMode);
            case COURIER -> tickCourier(world, manager, colony, hutPos, hutFacing);
            case FISHERMAN -> tickFisherman(world, manager, colony, hutPos, hutFacing, hutLevel, freeMode);
            case COOK -> tickCook(world, manager, colony, hutPos, hutFacing, hutLevel, freeMode);
            case HERDER -> tickHerder(world, manager, colony, hutPos, hutFacing, hutLevel, freeMode);
            case BLACKSMITH -> tickBlacksmith(world, manager, colony, hutPos, hutFacing, hutLevel);
            default -> {
                colonist.setActivityKey("status.fabriccolonies.idle");
                workTickCooldown = 40;
            }
        }
    }

    // ==================== TOWN HALL REQUESTS (NOTIFY ONCE — ZERO CHAT SPAM!) ====================
    private void waitAtTownHallWithRequest(ServerLevel world, ColonyManager manager, ColonyData colony, String requestKey) {
        waitAtTownHallWithRequest(world, manager, colony, requestKey, "");
    }

    private void waitAtTownHallWithRequest(ServerLevel world, ColonyManager manager, ColonyData colony, String requestKey, String detail) {
        boolean isNewlyOpened = colony.openRequest(
                colonist.getUUID(), colonist.getColonistName(), colonist.getJob().getId(), requestKey, detail);
        if (isNewlyOpened) {
            manager.setDirty();
            if (colonist.canSendSupplyReminder()) {
                String humanDetail = BuilderCraftHelper.decodeItemsToHumanText(detail);
                Component reqText = humanDetail.isEmpty()
                        ? Component.translatable(requestKey)
                        : Component.translatable(requestKey).copy().append(Component.literal(" (" + humanDetail + ")"));
                ColonyManager.notifyOwner(world, colony, Component.translatable(
                        "message.fabriccolonies.worker_waiting_th",
                        colonist.getColonistName(),
                        colonist.getJob().getDisplayName(),
                        reqText
                ).withStyle(ChatFormatting.YELLOW));
            }
        }

        colonist.setActivityKey("status.fabriccolonies.waiting_town_hall");

        BlockPos townHall = colony.getTownHallPos();
        HutRecord thRec = colony.getHut(townHall);
        BlockPos waitSpot = thRec != null ? thRec.getFrontPos(1) : townHall;
        if (colonist.blockPosition().distSqr(townHall) > 16.0) {
            if (!stepMinerUpSpiralIfDeep(world, manager, colony, waitSpot)) {
                walkCarefully(world, manager, colony, waitSpot, 1.0, false);
            }
        } else {
            colonist.getNavigation().stop();
        }
        workTickCooldown = 35;
    }

    private void markRequestResolved(ColonyManager manager, ColonyData colony, String requestKey) {
        if (colony.resolveRequest(colonist.getUUID(), requestKey)) {
            manager.setDirty();
        }
    }

    private static boolean hasAssignedGuard(ServerLevel world, ColonyData colony, UUID targetWorkerUuid) {
        for (UUID uuid : colony.getColonistUuids()) {
            Entity e = world.getEntity(uuid);
            if (e instanceof ColonistEntity guard && guard.isAlive()
                    && guard.getJob() == ColonistJob.GUARD
                    && targetWorkerUuid.equals(guard.getProtectTargetUuid())) {
                return true;
            }
        }
        return false;
    }

    // ==================== BACKPACK DEPOSIT / RESTOCK HELPERS ====================
    private boolean handleDepositIfFull(ServerLevel world, ColonyManager manager, ColonyData colony, BlockPos hutPos, Direction hutFacing, Predicate<ItemStack> keepPred) {
        if (!returningToDeposit && colonist.isBackpackNearlyFull()) {
            returningToDeposit = true;
        }
        if (!returningToDeposit) return false;

        colonist.setActivityKey("status.fabriccolonies.depositing");
        BlockPos doorSpot = hutPos.relative(hutFacing, 3);
        if (colonist.blockPosition().distSqr(hutPos) > 36.0) {
            if (!stepMinerUpSpiralIfDeep(world, manager, colony, doorSpot)) {
                walkCarefully(world, manager, colony, doorSpot, 1.05, true);
            }
            workTickCooldown = 12;
            return true;
        }

        markReachedTarget(manager, colony);
        HutBlockEntity hutBe = getHutBe(world, hutPos);
        int moved = 0;
        if (hutBe != null) {
            moved = colonist.depositLootToHut(hutBe, keepPred);
            if (moved > 0) {
                colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                world.playSound(null, hutPos, SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.5f, 1.0f);
            }
        }
        returningToDeposit = false;
        // If backpack is STILL nearly full after trying to deposit, the hut chest itself is full!
        if (moved == 0 && colonist.isBackpackNearlyFull()) {
            waitAtTownHallWithRequest(world, manager, colony, "request.fabriccolonies.chest_full");
            return true;
        }
        markRequestResolved(manager, colony, "request.fabriccolonies.chest_full");
        workTickCooldown = 14;
        return true;
    }

    private boolean ensureSupplyInBackpack(ServerLevel world, ColonyManager manager, ColonyData colony, BlockPos hutPos, Direction hutFacing,
                                           Predicate<ItemStack> pred, int fetchCount, String requestKey, boolean freeMode) {
        if (freeMode || colonist.hasInBackpack(pred)) {
            markRequestResolved(manager, colony, requestKey);
            return true;
        }

        // Check worker's own Hut chest first, then Colony Warehouses, Town Hall, and Postboxes (if no Courier is running yet)
        HutBlockEntity ownHut = getHutBe(world, hutPos);
        boolean inOwnHut = hasMatchingInChest(ownHut, pred);
        BlockPos altSourcePos = null;
        if (!inOwnHut) {
            if (hasMatchingInChest(getHutBe(world, colony.getTownHallPos()), pred)) {
                altSourcePos = colony.getTownHallPos();
            }
            if (altSourcePos == null) {
                for (HutRecord wh : colony.getHutsByType(HutType.WAREHOUSE)) {
                    if (hasMatchingInChest(getHutBe(world, wh.getPos()), pred)) {
                        altSourcePos = wh.getPos();
                        break;
                    }
                }
            }
            if (altSourcePos == null) {
                for (BlockPos pbPos : colony.getPostboxPositions()) {
                    PostboxBlockEntity pb = getPostboxBe(world, pbPos);
                    if (pb != null && pb.hasMatching(pred)) {
                        altSourcePos = pbPos;
                        break;
                    }
                }
            }
        }

        if (!inOwnHut && altSourcePos == null) {
            waitAtTownHallWithRequest(world, manager, colony, requestKey);
            return false;
        }

        // If item is NOT in worker's own hut AND an active Courier exists, let Courier deliver from Postbox/TownHall
        // while still allowing worker to walk to own hut or directly fetch if close / no courier!
        BlockPos pickupTarget = inOwnHut ? hutPos : altSourcePos;
        BlockPos walkSpot = inOwnHut ? hutPos.relative(hutFacing, 3) : pickupTarget;
        if (colonist.blockPosition().distSqr(pickupTarget) > 36.0) {
            colonist.setActivityKey("status.fabriccolonies.restocking");
            if (!stepMinerUpSpiralIfDeep(world, manager, colony, walkSpot)) {
                walkCarefully(world, manager, colony, walkSpot, 1.05, true);
            }
            workTickCooldown = 12;
            return false;
        }

        markReachedTarget(manager, colony);
        // Ensure at least 1 free slot in backpack before pulling requested supply (never discard items!)
        if (colonist.countBackpackOccupiedSlots() >= ColonistEntity.BACKPACK_SIZE && ownHut != null) {
            colonist.depositLootToHut(ownHut, st -> st.isDamageableItem() || pred.test(st));
        }

        ItemStack pulled = ItemStack.EMPTY;
        if (inOwnHut && ownHut != null) {
            pulled = ownHut.extractMatching(pred, fetchCount);
            if (!pulled.isEmpty()) {
                ItemStack rem = colonist.addToBackpack(pulled);
                if (!rem.isEmpty()) ownHut.insertStack(rem);
                if (rem.getCount() < pulled.getCount()) {
                    colonist.refreshEquipment(1);
                    markRequestResolved(manager, colony, requestKey);
                    return true;
                }
            }
        } else if (altSourcePos != null) {
            HutBlockEntity altHut = getHutBe(world, altSourcePos);
            if (altHut != null) {
                pulled = altHut.extractMatching(pred, fetchCount);
                if (!pulled.isEmpty()) {
                    ItemStack rem = colonist.addToBackpack(pulled);
                    if (!rem.isEmpty()) altHut.insertStack(rem);
                    if (rem.getCount() < pulled.getCount()) {
                        colonist.refreshEquipment(1);
                        markRequestResolved(manager, colony, requestKey);
                        return true;
                    }
                }
            } else {
                PostboxBlockEntity pb = getPostboxBe(world, altSourcePos);
                if (pb != null) {
                    pulled = pb.extractMatching(pred, fetchCount);
                    if (!pulled.isEmpty()) {
                        ItemStack rem = colonist.addToBackpack(pulled);
                        if (!rem.isEmpty()) pb.insertStack(rem);
                        if (rem.getCount() < pulled.getCount()) {
                            colonist.refreshEquipment(1);
                            markRequestResolved(manager, colony, requestKey);
                            return true;
                        }
                    }
                }
            }
        }

        waitAtTownHallWithRequest(world, manager, colony, requestKey);
        return false;
    }

    private static boolean hasMatchingInChest(HutBlockEntity be, Predicate<ItemStack> pred) {
        if (be == null) return false;
        for (ItemStack st : be.getItems()) {
            if (!st.isEmpty() && pred.test(st)) return true;
        }
        return false;
    }

    // ==================== BUILDER (Multi-Builder Support: Each Builder Claims a DIFFERENT Building!) ====================
    private BuildOrder claimBuildOrderForSelf(ServerLevel world, ColonyData colony) {
        UUID myUuid = colonist.getUUID();
        // 1) Continue any order already assigned to me
        for (BuildOrder o : colony.getBuildQueue()) {
            if (myUuid.equals(o.getAssignedBuilderUuid())) {
                return o;
            }
        }
        // 2) Claim the first unassigned order (or one whose assigned builder is gone/dead)
        for (BuildOrder o : colony.getBuildQueue()) {
            UUID other = o.getAssignedBuilderUuid();
            if (other == null) {
                o.setAssignedBuilderUuid(myUuid);
                return o;
            }
            Entity e = world.getEntity(other);
            if (!(e instanceof ColonistEntity c) || !c.isAlive() || c.getJob() != ColonistJob.BUILDER) {
                o.setAssignedBuilderUuid(myUuid);
                return o;
            }
        }
        return null;
    }

    private void tickBuilder(ServerLevel world, ColonyManager manager, ColonyData colony, BlockPos builderHutPos, Direction builderFacing) {
        BuildOrder order = claimBuildOrderForSelf(world, colony);
        if (order == null) {
            markRequestResolved(manager, colony, "request.fabriccolonies.build_materials");
            colonist.setActivityKey("status.fabriccolonies.idle");
            moveNearIfFar(builderHutPos.relative(builderFacing, 2), 9.0, 0.9);
            workTickCooldown = 30;
            return;
        }
        BlockPos sitePos = order.getHutPos();
        HutRecord targetHut = colony.getHut(sitePos);
        Direction siteFacing = targetHut != null ? targetHut.getFacing() : Direction.SOUTH;
        int half = order.getHutType().getFootprintSize() / 2;
        BlockPos stagingPos = hutApproachPos(world, colony, sitePos, siteFacing);
        boolean freeMode = colony.isFreeBuildMode();

        ColonyBlueprint blueprint = BlueprintGenerator.generate(order.getHutType(), order.getTargetLevel(), colony.getTheme(), siteFacing);
        List<ColonyBlueprint.BlockPlacement> placements = blueprint.getPlacements();
        order.setTotalSteps(placements.size());

        // Advance step past already-matching / protected / hut-block positions without consuming materials!
        int step = order.getCurrentStep();
        ColonyBlueprint.BlockPlacement nextPlacement = null;
        BlockPos nextWorldPos = null;
        while (step < placements.size()) {
            ColonyBlueprint.BlockPlacement candidate = placements.get(step);
            BlockPos wp = sitePos.offset(candidate.offset());
            if (wp.equals(sitePos)) { step++; continue; }
            BlockState existing = world.getBlockState(wp);
            if (existing.is(Blocks.BEDROCK) || existing.getBlock() instanceof com.fabriccolonies.block.HutBlock) { step++; continue; }
            if (existing.equals(candidate.state())) { step++; continue; }
            nextPlacement = candidate;
            nextWorldPos = wp;
            break;
        }
        order.setCurrentStep(step);

        if (nextPlacement == null) {
            completeBuildOrder(world, manager, colony, order, sitePos);
            return;
        }

        // Normal Mode: ZERO conjuring! Every block (including glass, torches, doors, furniture) is crafted/consumed
        // strictly from Builder's 4x9 backpack; when out, Builder walks to Builder's Hut (or Postbox/TownHall) to restock!
        if (!freeMode && !BuilderCraftHelper.isFreePlacement(nextPlacement.state())) {
            if (!BuilderCraftHelper.canSatisfyFromBackpack(colonist, nextPlacement.state())) {
                HutBlockEntity builderBe = getHutBe(world, builderHutPos);
                Map<Item, Integer> remainingNeeds = BuilderCraftHelper.computeRemainingBaseNeeds(
                        world, sitePos, placements, step, colonist, List.of(), List.of());

                // 1) Check Builder's Hut chest FIRST (only if it holds the exact item or an ingredient Builder actually lacks!)
                if (builderBe != null && BuilderCraftHelper.chestHasUsefulSupplyForState(
                        colonist, p -> hasMatchingInChest(builderBe, p), nextPlacement.state())) {
                    BlockPos hutDoor = hutApproachPos(world, colony, builderHutPos, builderFacing);
                    if (colonist.blockPosition().distSqr(builderHutPos) > 49.0) {
                        colonist.setActivityKey("status.fabriccolonies.restocking");
                        walkCarefully(world, manager, colony, hutDoor, 1.1, true);
                        workTickCooldown = 12;
                        return;
                    }
                    markReachedTarget(manager, colony);
                    int pulled = BuilderCraftHelper.pullBuildSuppliesFromHut(colonist, builderBe, nextPlacement.state(), remainingNeeds);
                    if (pulled > 0) {
                        colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                        world.playSound(null, builderHutPos, SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.5f, 1.0f);
                        workTickCooldown = 6;
                        return;
                    }
                }

                // 2) Also check Colony Postboxes, Warehouses & Town Hall directly so Builder NEVER stalls if item is waiting there!
                BlockPos altPos = null;
                boolean isPostbox = false;
                for (BlockPos pbPos : colony.getPostboxPositions()) {
                    PostboxBlockEntity pb = getPostboxBe(world, pbPos);
                    if (pb != null && BuilderCraftHelper.chestHasUsefulSupplyForState(colonist, pb::hasMatching, nextPlacement.state())) {
                        altPos = pbPos; isPostbox = true; break;
                    }
                }
                if (altPos == null) {
                    HutBlockEntity thBe = getHutBe(world, colony.getTownHallPos());
                    if (thBe != null && BuilderCraftHelper.chestHasUsefulSupplyForState(colonist, p -> hasMatchingInChest(thBe, p), nextPlacement.state())) {
                        altPos = colony.getTownHallPos();
                    }
                }
                if (altPos == null) {
                    for (HutRecord wh : colony.getHutsByType(HutType.WAREHOUSE)) {
                        HutBlockEntity whBe = getHutBe(world, wh.getPos());
                        if (whBe != null && BuilderCraftHelper.chestHasUsefulSupplyForState(colonist, p -> hasMatchingInChest(whBe, p), nextPlacement.state())) {
                            altPos = wh.getPos(); break;
                        }
                    }
                }
                if (altPos != null) {
                    BlockPos altWalk = isPostbox ? findWalkableApproach(world, altPos) : hutApproachPos(world, colony, altPos, Direction.SOUTH);
                    if (colonist.blockPosition().distSqr(altPos) > 49.0) {
                        colonist.setActivityKey("status.fabriccolonies.restocking");
                        walkCarefully(world, manager, colony, altWalk, 1.1, true);
                        workTickCooldown = 12;
                        return;
                    }
                    markReachedTarget(manager, colony);
                    int pulled = isPostbox
                            ? BuilderCraftHelper.pullBuildSuppliesFromPostbox(colonist, getPostboxBe(world, altPos), nextPlacement.state(), remainingNeeds)
                            : BuilderCraftHelper.pullBuildSuppliesFromHut(colonist, getHutBe(world, altPos), nextPlacement.state(), remainingNeeds);
                    if (pulled > 0) {
                        colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                        workTickCooldown = 6;
                        return;
                    }
                }

                // 3) Still missing raw materials -> open clean raw-material request in Town Hall
                List<HutBlockEntity> builderPool = builderBe != null ? List.of(builderBe) : List.of();
                Map<Item, Integer> missing = BuilderCraftHelper.computeRemainingBaseNeeds(
                        world, sitePos, placements, step, colonist, builderPool, List.of());
                if (missing.isEmpty()) {
                    Item direct = BuilderCraftHelper.primaryItemForState(nextPlacement.state());
                    if (direct != Items.AIR) missing.put(direct, 1);
                }
                String detail = BuilderCraftHelper.encodeMissingItems(missing);
                waitAtTownHallWithRequest(world, manager, colony, "request.fabriccolonies.build_materials", detail);
                return;
            }
            markRequestResolved(manager, colony, "request.fabriccolonies.build_materials");
        }

        double distSqToSite = colonist.blockPosition().distSqr(sitePos);
        boolean insideFootprint = Math.abs(colonist.getBlockX() - sitePos.getX()) <= half
                && Math.abs(colonist.getBlockZ() - sitePos.getZ()) <= half;

        if (insideFootprint || distSqToSite > 49.0) {
            colonist.setActivityKey("status.fabriccolonies.building");
            if (ColonyIntegrationApi.canTeleportToWork(colonist, stagingPos)) {
                teleportColonist(world, stagingPos);
            } else {
                walkCarefully(world, manager, colony, stagingPos, 1.1, true);
                workTickCooldown = 12;
                return;
            }
        }

        markReachedTarget(manager, colony);
        colonist.setActivityKey("status.fabriccolonies.building");

        if (!freeMode && !BuilderCraftHelper.tryConsumeOrCraftFromBackpack(colonist, nextPlacement.state())) {
            workTickCooldown = 8;
            return;
        }

        if (!nextPlacement.state().isAir() && !nextPlacement.state().getCollisionShape(world, nextWorldPos).isEmpty()) {
            evictEntitiesFromPlacement(world, nextWorldPos, stagingPos);
        }

        world.setBlock(nextWorldPos, nextPlacement.state(), Block.UPDATE_ALL);
        colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
        colonist.getLookControl().setLookAt(nextWorldPos.getX() + 0.5, nextWorldPos.getY() + 0.5, nextWorldPos.getZ() + 0.5);
        world.playSound(null, nextWorldPos, nextPlacement.state().getSounds(world).placeSound().orElse(Blocks.OAK_PLANKS.defaultBlockState().getSounds(world).placeSound().orElseThrow()).value(), SoundSource.BLOCKS, 0.5f, 1.0f);
        world.sendParticles(ParticleTypes.CLOUD, nextWorldPos.getX() + 0.5, nextWorldPos.getY() + 0.5, nextWorldPos.getZ() + 0.5, 2, 0.2, 0.2, 0.2, 0.01);

        order.setCurrentStep(step + 1);
        manager.setDirty();

        if (order.isComplete()) {
            completeBuildOrder(world, manager, colony, order, sitePos);
        } else {
            int speedBonus = Math.min(4, colonist.getSkillLevel() / 2);
            int baseTicks = Math.max(2, ColonyConfig.get().builderTicksPerBlock - speedBonus);
            workTickCooldown = Math.max(2, Math.round(baseTicks * ColonyIntegrationApi.getWorkSpeedMultiplier(colonist, ColonistJob.BUILDER)));
        }
    }

    private void completeBuildOrder(ServerLevel world, ColonyManager manager, ColonyData colony, BuildOrder order, BlockPos sitePos) {
        HutRecord hut = colony.getHut(sitePos);
        if (hut != null) {
            hut.setLevel(order.getTargetLevel());
            if (hut.getAssignedWorkerUuid() != null) {
                Entity w = world.getEntity(hut.getAssignedWorkerUuid());
                if (w instanceof ColonistEntity worker) {
                    worker.refreshEquipment(hut.getLevel());
                }
            }
        }
        colony.getBuildQueue().remove(order);
        markRequestResolved(manager, colony, "request.fabriccolonies.build_materials");
        colonist.addSkillXp(25);
        manager.setDirty();
        world.playSound(null, sitePos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.7f, 1.2f);
        world.sendParticles(ParticleTypes.HAPPY_VILLAGER, sitePos.getX() + 0.5, sitePos.getY() + 1.5, sitePos.getZ() + 0.5, 12, 0.8, 0.8, 0.8, 0.05);
        ColonyManager.notifyOwner(world, colony, Component.translatable(
                "message.fabriccolonies.build_complete",
                order.getHutType().getDisplayName(),
                order.getTargetLevel(),
                colonist.getColonistName()
        ).withStyle(ChatFormatting.GOLD));
        workTickCooldown = 20;
    }

    // ==================== REAL LUMBERJACK (Tall-Tree Reusable Scaffolding Climbing + Leaf Clearing!) ====================
    private void tickLumberjack(ServerLevel world, ColonyManager manager, ColonyData colony, HutRecord hutRecord,
                                BlockPos hutPos, Direction hutFacing, int hutLevel, boolean freeMode) {
        Predicate<ItemStack> keepItems = st -> IS_AXE.test(st) || IS_SAPLING.test(st) || IS_DIRT.test(st) || IS_SCAFFOLDING.test(st);

        // If we are currently standing on a Scaffolding tower and finished with high logs (or need to leave), dismantle cleanly!
        if (!placedScaffolds.isEmpty() && (pendingTreeLogs.isEmpty() || getHighestPendingLogY() <= activeTreeStump.getY() + 6)) {
            dismantleTopScaffold(world);
            workTickCooldown = 6;
            return;
        }

        if (placedScaffolds.isEmpty() && handleDepositIfFull(world, manager, colony, hutPos, hutFacing, keepItems)) return;

        if (placedScaffolds.isEmpty() && !ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_AXE, 1, "supply.fabriccolonies.axe", freeMode)) {
            return;
        }

        WorkZone assignedZone = colonist.getAssignedZoneId() > 0 ? colony.getWorkZoneById(colonist.getAssignedZoneId()) : null;
        if (assignedZone != null && !assignedZone.isLumber()) assignedZone = null;

        BlockPos searchCenter = assignedZone != null ? assignedZone.getCenter() : hutPos;
        int searchRadius = assignedZone != null ? assignedZone.getRadius() : 36;

        if (!pendingTreeLogs.isEmpty() && activeTreeStump != null) {
            if (needsGuardForDistance(world, colony, hutPos, activeTreeStump)) {
                if (!placedScaffolds.isEmpty()) { dismantleTopScaffold(world); workTickCooldown = 6; return; }
                waitAtTownHallWithRequest(world, manager, colony, "request.fabriccolonies.guard_escort");
                return;
            }
            markRequestResolved(manager, colony, "request.fabriccolonies.guard_escort");

            // Drop any logs already gone
            while (!pendingTreeLogs.isEmpty() && !world.getBlockState(pendingTreeLogs.peekFirst()).is(BlockTags.LOGS)) {
                pendingTreeLogs.pollFirst();
            }
            if (pendingTreeLogs.isEmpty()) {
                if (!placedScaffolds.isEmpty()) { dismantleTopScaffold(world); workTickCooldown = 6; return; }
                finishTreeAndReplant(world, freeMode);
                workTickCooldown = 10;
                return;
            }

            // Walk to a standable ground tile next to the tree stump (NEVER directly into solid trunk!)
            if (placedScaffolds.isEmpty()) {
                BlockPos standSpot = findStandableSpotNearTree(world, activeTreeStump);
                double dx = colonist.getBlockX() - activeTreeStump.getX();
                double dz = colonist.getBlockZ() - activeTreeStump.getZ();
                if (dx * dx + dz * dz > 36.0) {
                    colonist.setActivityKey("status.fabriccolonies.chopping");
                    clearBlockingLeavesNearColonist(world);
                    walkCarefully(world, manager, colony, standSpot, 1.05, true);
                    workTickCooldown = 12;
                    return;
                }
            }
            markReachedTarget(manager, colony);

            // Tall tree? If the highest remaining log is > 6 blocks above Lumberjack, build & climb reusable Scaffolding!
            int highestY = getHighestPendingLogY();
            if (highestY > colonist.getBlockY() + 6) {
                if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_SCAFFOLDING, 16, "supply.fabriccolonies.scaffolding", freeMode)) {
                    // Safely climb down before heading to Town Hall to wait for Scaffolding!
                    if (!placedScaffolds.isEmpty()) dismantleTopScaffold(world);
                    return;
                }
                if (scaffoldBasePos == null) {
                    scaffoldBasePos = findStandableSpotNearTree(world, activeTreeStump);
                }
                int nextScaffY = scaffoldBasePos.getY() + placedScaffolds.size();
                BlockPos scaffPos = new BlockPos(scaffoldBasePos.getX(), nextScaffY, scaffoldBasePos.getZ());
                BlockState existing = world.getBlockState(scaffPos);
                if (existing.is(BlockTags.LEAVES) || isClearableFoliage(existing)) {
                    world.destroyBlock(scaffPos, false);
                }
                if (world.getBlockState(scaffPos).isAir() || world.getBlockState(scaffPos).is(Blocks.SCAFFOLDING)) {
                    if (!world.getBlockState(scaffPos).is(Blocks.SCAFFOLDING)) {
                        if (freeMode || colonist.consumeFromBackpack(Items.SCAFFOLDING, 1)) {
                            world.setBlock(scaffPos, Blocks.SCAFFOLDING.defaultBlockState(), Block.UPDATE_ALL);
                            world.playSound(null, scaffPos, Blocks.SCAFFOLDING.defaultBlockState().getSounds(world).placeSound().orElseThrow().value(), SoundSource.BLOCKS, 0.6f, 1.05f);
                        } else {
                            return;
                        }
                    }
                    placedScaffolds.add(scaffPos.immutable());
                    // Clear 2 blocks of headroom above scaffolding & climb smoothly onto the scaffold!
                    if (world.getBlockState(scaffPos.above()).is(BlockTags.LEAVES)) world.destroyBlock(scaffPos.above(), false);
                    if (world.getBlockState(scaffPos.above(2)).is(BlockTags.LEAVES)) world.destroyBlock(scaffPos.above(2), false);
                    colonist.snapTo(scaffPos.getX() + 0.5, scaffPos.getY() + 1.0, scaffPos.getZ() + 0.5, colonist.getYRot(), colonist.getXRot());
                    colonist.getNavigation().stop();
                    colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                    colonist.setActivityKey("status.fabriccolonies.chopping");
                    workTickCooldown = 7;
                    return;
                }
            }

            // Chop up to 2 logs currently within vertical reach (<= 6 blocks of Lumberjack's current Y!)
            colonist.setActivityKey("status.fabriccolonies.chopping");
            int chopped = 0;
            while (!pendingTreeLogs.isEmpty() && chopped < 2) {
                BlockPos logPos = pendingTreeLogs.peekFirst();
                BlockState st = world.getBlockState(logPos);
                if (!st.is(BlockTags.LOGS)) { pendingTreeLogs.pollFirst(); continue; }
                if (logPos.getY() > colonist.getBlockY() + 6) break; // need another scaffold step first!
                if (!colonist.ensureAndUseTool(IS_AXE, true, freeMode)) break;

                pendingTreeLogs.pollFirst();
                Item logItem = st.getBlock().asItem();
                world.destroyBlock(logPos, false);
                world.playSound(null, logPos, Blocks.OAK_PLANKS.defaultBlockState().getSounds(world).breakSound().orElseThrow().value(), SoundSource.BLOCKS, 0.65f, 1.0f);
                world.sendParticles(ParticleTypes.CLOUD, logPos.getX() + 0.5, logPos.getY() + 0.5, logPos.getZ() + 0.5, 2, 0.25, 0.25, 0.25, 0.01);
                if (logItem != Items.AIR) {
                    ItemStack rem = colonist.addToBackpack(new ItemStack(logItem, 1));
                    if (!rem.isEmpty()) {
                        Containers.dropItemStack(world, logPos.getX() + 0.5, logPos.getY() + 0.5, logPos.getZ() + 0.5, rem);
                    }
                }
                clearAdjacentLeavesToBackpack(world, logPos, activeTreeLogBlock);
                chopped++;
            }

            if (chopped > 0) {
                colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                colonist.getLookControl().setLookAt(activeTreeStump.getX() + 0.5, colonist.getY() + 1.0, activeTreeStump.getZ() + 0.5);
                colonist.addSkillXp(3 * chopped);
            }

            if (pendingTreeLogs.isEmpty()) {
                if (!placedScaffolds.isEmpty()) {
                    dismantleTopScaffold(world);
                } else {
                    finishTreeAndReplant(world, freeMode);
                }
            }

            int baseLumber = Math.max(8, 16 - hutLevel * 2);
            workTickCooldown = Math.max(6, Math.round(baseLumber * ColonyIntegrationApi.getWorkSpeedMultiplier(colonist, ColonistJob.LUMBERJACK)));
            return;
        }

        if (activeTargetPos == null || !world.getBlockState(activeTargetPos).is(BlockTags.LOGS)) {
            activeTargetPos = findNearbyTreeLog(world, colony, searchCenter, searchRadius);
        }

        if (activeTargetPos != null) {
            if (needsGuardForDistance(world, colony, hutPos, activeTargetPos)) {
                waitAtTownHallWithRequest(world, manager, colony, "request.fabriccolonies.guard_escort");
                return;
            }
            markRequestResolved(manager, colony, "request.fabriccolonies.guard_escort");

            colonist.setActivityKey("status.fabriccolonies.chopping");
            BlockPos standSpot = findStandableSpotNearTree(world, activeTargetPos);
            double dx = colonist.getBlockX() - activeTargetPos.getX();
            double dz = colonist.getBlockZ() - activeTargetPos.getZ();
            if (dx * dx + dz * dz > 36.0) {
                clearBlockingLeavesNearColonist(world);
                walkCarefully(world, manager, colony, standSpot, 1.05, true);
                workTickCooldown = 12;
                return;
            }
            markReachedTarget(manager, colony);
            activeTreeStump = activeTargetPos.immutable();
            activeTreeLogBlock = world.getBlockState(activeTreeStump).getBlock();
            scaffoldBasePos = null;
            List<BlockPos> treeLogs = collectTreeLogs(world, colony, activeTreeStump, 96);
            pendingTreeLogs.clear();
            pendingTreeLogs.addAll(treeLogs);
            workTickCooldown = 4;
            return;
        }

        BlockPos plantCenter = assignedZone != null ? assignedZone.getCenter() : hutPos;
        int plantRadius = assignedZone != null ? assignedZone.getRadius() : 12;
        if (needsGuardForDistance(world, colony, hutPos, plantCenter)) {
            waitAtTownHallWithRequest(world, manager, colony, "request.fabriccolonies.guard_escort");
            return;
        }
        markRequestResolved(manager, colony, "request.fabriccolonies.guard_escort");

        BlockPos plantSpot = findSaplingPlantSpot(world, colony, plantCenter, plantRadius);
        if (plantSpot != null) {
            if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_SAPLING, 8, "supply.fabriccolonies.saplings", freeMode)) {
                return;
            }
            BlockState below = world.getBlockState(plantSpot.below());
            boolean needsDirtPatch = !below.is(Blocks.GRASS_BLOCK) && !below.is(Blocks.DIRT) && !below.is(Blocks.PODZOL);
            if (needsDirtPatch && !ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_DIRT, 16, "supply.fabriccolonies.dirt", freeMode)) {
                return;
            }

            colonist.setActivityKey("status.fabriccolonies.planting");
            if (colonist.blockPosition().distSqr(plantSpot) > 16.0) {
                walkCarefully(world, manager, colony, plantSpot, 1.0, true);
                workTickCooldown = 14;
                return;
            }
            markReachedTarget(manager, colony);
            if (needsDirtPatch && (freeMode || colonist.consumeFromBackpack(Items.DIRT, 1))) {
                world.setBlock(plantSpot.below(), Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
            }
            ItemStack sapStack = freeMode
                    ? new ItemStack(Items.OAK_SAPLING)
                    : colonist.consumeOneMatchingFromBackpack(IS_SAPLING);
            if (!sapStack.isEmpty()) {
                Block sapBlock = Block.byItem(sapStack.getItem());
                if (sapBlock == Blocks.AIR) sapBlock = Blocks.OAK_SAPLING;
                world.setBlock(plantSpot, sapBlock.defaultBlockState(), Block.UPDATE_ALL);
                colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                world.playSound(null, plantSpot, Blocks.GRASS_BLOCK.defaultBlockState().getSounds(world).placeSound().orElseThrow().value(), SoundSource.BLOCKS, 0.6f, 1.0f);
                colonist.addSkillXp(2);
            }
            workTickCooldown = 30;
            return;
        }

        // Actively walk over and collect any dropped Saplings, Apples, Sticks, or Logs in the Lumber Zone!
        if (!colonist.isBackpackNearlyFull()) {
            AABB dropBox = new AABB(searchCenter).inflate(searchRadius, 6.0, searchRadius);
            List<net.minecraft.world.entity.item.ItemEntity> drops = world.getEntitiesOfClass(
                    net.minecraft.world.entity.item.ItemEntity.class, dropBox,
                    ie -> ie.isAlive() && !ie.hasPickUpDelay()
                            && (ColonistEntity.isForageableDrop(ie.getItem()) || IS_LOGS.test(ie.getItem())));
            if (!drops.isEmpty()) {
                net.minecraft.world.entity.item.ItemEntity nearest = drops.get(0);
                double bestD = nearest.distanceToSqr(colonist);
                for (int i = 1; i < drops.size(); i++) {
                    double d = drops.get(i).distanceToSqr(colonist);
                    if (d < bestD) { bestD = d; nearest = drops.get(i); }
                }
                colonist.setActivityKey("status.fabriccolonies.chopping");
                if (bestD > 9.0) {
                    walkCarefully(world, manager, colony, nearest.blockPosition(), 1.05, true);
                    workTickCooldown = 10;
                    return;
                }
                ItemStack rem = colonist.addToBackpack(nearest.getItem());
                if (rem.getCount() < nearest.getItem().getCount()) {
                    colonist.playSound(SoundEvents.ITEM_PICKUP, 0.4f, 1.1f);
                    if (rem.isEmpty()) nearest.discard();
                    else nearest.setItem(rem);
                }
                workTickCooldown = 8;
                return;
            }
        }

        if (colonist.hasLootToDeposit(keepItems)) {
            returningToDeposit = true;
            workTickCooldown = 10;
            return;
        }

        colonist.setActivityKey("status.fabriccolonies.idle");
        moveNearIfFar(hutPos.relative(hutFacing, 3), 9.0, 0.85);
        workTickCooldown = 40;
    }

    private int getHighestPendingLogY() {
        int max = Integer.MIN_VALUE;
        for (BlockPos p : pendingTreeLogs) {
            if (p.getY() > max) max = p.getY();
        }
        return max;
    }

    private void dismantleTopScaffold(ServerLevel world) {
        if (placedScaffolds.isEmpty()) return;
        BlockPos top = placedScaffolds.remove(placedScaffolds.size() - 1);
        if (world.getBlockState(top).is(Blocks.SCAFFOLDING)) {
            world.setBlock(top, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            world.playSound(null, top, Blocks.SCAFFOLDING.defaultBlockState().getSounds(world).breakSound().orElseThrow().value(), SoundSource.BLOCKS, 0.6f, 1.0f);
            colonist.addToBackpack(new ItemStack(Items.SCAFFOLDING, 1));
        }
        // Step cleanly down onto the next scaffold (or ground base)
        BlockPos stand = placedScaffolds.isEmpty()
                ? (scaffoldBasePos != null ? scaffoldBasePos : top)
                : placedScaffolds.get(placedScaffolds.size() - 1).above();
        colonist.snapTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, colonist.getYRot(), colonist.getXRot());
        colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
        if (placedScaffolds.isEmpty()) {
            scaffoldBasePos = null;
        }
    }

    private void finishTreeAndReplant(ServerLevel world, boolean freeMode) {
        if (activeTreeStump != null) {
            BlockState below = world.getBlockState(activeTreeStump.below());
            if (below.is(BlockTags.DIRT) && world.getBlockState(activeTreeStump).isAir() && activeTreeLogBlock != null) {
                Block sapBlock = saplingForLog(activeTreeLogBlock);
                if (freeMode || colonist.consumeFromBackpack(sapBlock.asItem(), 1)
                        || !colonist.consumeOneMatchingFromBackpack(IS_SAPLING).isEmpty()) {
                    world.setBlock(activeTreeStump, sapBlock.defaultBlockState(), Block.UPDATE_ALL);
                    world.playSound(null, activeTreeStump, Blocks.GRASS_BLOCK.defaultBlockState().getSounds(world).placeSound().orElseThrow().value(), SoundSource.BLOCKS, 0.6f, 1.1f);
                }
            }
        }
        activeTreeStump = null;
        activeTreeLogBlock = null;
        activeTargetPos = null;
        scaffoldBasePos = null;
    }

    /** Finds a standable ground block right next to a tree trunk so Lumberjack NEVER tries to walk inside solid logs! */
    private static BlockPos findStandableSpotNearTree(ServerLevel world, BlockPos stump) {
        for (int r = 1; r <= 3; r++) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos p = stump.relative(d, r);
                for (int dy = 1; dy >= -2; dy--) {
                    BlockPos c = p.above(dy);
                    if (world.getBlockState(c.below()).isRedstoneConductor(world, c.below())
                            && (world.getBlockState(c).isAir() || world.getBlockState(c).is(BlockTags.LEAVES) || isClearableFoliage(world.getBlockState(c)))
                            && (world.getBlockState(c.above()).isAir() || world.getBlockState(c.above()).is(BlockTags.LEAVES))) {
                        return c;
                    }
                }
            }
        }
        return stump.north();
    }

    /** Clears low hanging leaves around Lumberjack when approaching dense spruce/oak trunks. */
    private void clearBlockingLeavesNearColonist(ServerLevel world) {
        BlockPos cur = colonist.blockPosition();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 0; dy <= 1; dy++) {
                    BlockPos p = cur.offset(dx, dy, dz);
                    if (world.getBlockState(p).is(BlockTags.LEAVES)) {
                        world.destroyBlock(p, false);
                    }
                }
            }
        }
    }

    private boolean needsGuardForDistance(ServerLevel world, ColonyData colony, BlockPos hutPos, BlockPos targetPos) {
        if (colonist.isWorkWithoutGuard()) return false;
        double dxTh = targetPos.getX() - colony.getTownHallPos().getX();
        double dzTh = targetPos.getZ() - colony.getTownHallPos().getZ();
        boolean farFromTownHall = (dxTh * dxTh + dzTh * dzTh) > (48.0 * 48.0);

        double dxHut = targetPos.getX() - hutPos.getX();
        double dzHut = targetPos.getZ() - hutPos.getZ();
        boolean farFromHut = (dxHut * dxHut + dzHut * dzHut) > (24.0 * 24.0);

        return farFromTownHall && farFromHut && !hasAssignedGuard(world, colony, colonist.getUUID());
    }

    // ==================== RELIABLE 5-MODE MINER (3x3 H/V, Room 8x8x3, Flat 11x11, 3x4 Straight Stairs, Quarry 9x9!) ====================
    /**
     * Seals ONLY fluid that is actually INSIDE the carve cell or directly bordering its sides/ceiling
     * (about to pour into the tunnel/staircase). NEVER touches calm lava/water sitting below the floor or behind walls!
     */
    private static BlockPos findIntrusiveFluid(ServerLevel world, BlockPos carveCell, Block fluidBlock) {
        if (world.getBlockState(carveCell).is(fluidBlock)) return carveCell.immutable();
        for (Direction d : new Direction[]{Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            BlockPos adj = carveCell.relative(d);
            if (world.getBlockState(adj).is(fluidBlock)) {
                return adj.immutable();
            }
        }
        return null;
    }

    private boolean stepMinerUpSpiralIfDeep(ServerLevel world, ColonyManager manager, ColonyData colony, BlockPos surfaceTarget) {
        if (colonist.getJob() != ColonistJob.MINER) return false;
        WorkZone mineZone = colonist.getAssignedZoneId() > 0 ? colony.getWorkZoneById(colonist.getAssignedZoneId()) : null;
        if (mineZone == null || !mineZone.isMine()) return false;
        BlockPos origin = mineZone.getCenter();
        int mode = mineZone.getMineMode();

        if (mode == WorkZone.MINE_MODE_STAIRS) {
            // Straight 3x4 ramp: walk cleanly 8 steps at a time straight UP the staircase back to origin!
            if (colonist.getBlockY() >= origin.getY() - 2) return false;
            int curStep = Math.max(0, origin.getY() - colonist.getBlockY());
            int upStep = Math.max(0, curStep - 8);
            Direction fwd = mineZone.getFacing();
            BlockPos wp = origin.relative(fwd, upStep).below(upStep);
            if (upStep == 0) wp = origin.relative(fwd.getOpposite(), 1);
            boolean ok = colonist.getNavigation().moveTo(wp.getX() + 0.5, wp.getY(), wp.getZ() + 0.5, 1.1);
            trackPathProgress(world, manager, colony, ok, surfaceTarget);
            if (pathFailCounter >= 6 && isSafeTunnelStand(world, wp)) {
                colonist.snapTo(wp.getX() + 0.5, wp.getY(), wp.getZ() + 0.5, colonist.getYRot(), colonist.getXRot());
                colonist.getNavigation().stop();
                pathFailCounter = 0;
            }
            return true;
        }
        if (mode == WorkZone.MINE_MODE_TUNNEL && mineZone.isMineVertical()) {
            // Vertical 3x3 shaft: safely step back up to shaft rim when returning to deposit/restock
            if (colonist.getBlockY() >= origin.getY() - 1) return false;
            BlockPos rim = findWalkableApproach(world, origin.above().relative(mineZone.getFacing().getOpposite(), 2));
            colonist.snapTo(rim.getX() + 0.5, rim.getY(), rim.getZ() + 0.5, colonist.getYRot(), colonist.getXRot());
            colonist.getNavigation().stop();
            pathFailCounter = 0;
            return true;
        }
        if (mode == WorkZone.MINE_MODE_QUARRY && colonist.getBlockY() < origin.getY() - 3) {
            List<int[]> rim = HutRecord.buildSquarePerimeter(4);
            int depthHere = Math.max(0, origin.getY() - 1 - colonist.getBlockY());
            int upStep = Math.max(0, depthHere - 3);
            int[] xz = rim.get(upStep % rim.size());
            BlockPos wp = new BlockPos(origin.getX() + xz[0], origin.getY() - upStep, origin.getZ() + xz[1]);
            walkCarefully(world, manager, colony, wp, 1.08, true);
            return true;
        }
        return false;
    }

    private void walkMinerAlongStraightStairs(ServerLevel world, ColonyManager manager, ColonyData colony,
                                              WorkZone mineZone, BlockPos targetStand) {
        BlockPos origin = mineZone.getCenter();
        Direction fwd = mineZone.getFacing();
        BlockPos entry = origin.relative(fwd.getOpposite(), 1);
        BlockPos cur = colonist.blockPosition();

        // First reach the staircase entrance on the surface if still outside!
        if (cur.getY() >= origin.getY() - 1 && targetStand.getY() < origin.getY() - 2 && cur.distSqr(entry) > 16.0) {
            walkCarefully(world, manager, colony, entry, 1.08, true);
            return;
        }
        int curStep = Math.max(0, origin.getY() - cur.getY());
        int targetStep = Math.max(0, origin.getY() - targetStand.getY());
        BlockPos wp;
        if (Math.abs(targetStep - curStep) > 8) {
            int nextStep = targetStep > curStep ? Math.min(targetStep, curStep + 8) : Math.max(targetStep, curStep - 8);
            wp = origin.relative(fwd, nextStep).below(nextStep);
        } else {
            wp = targetStand;
        }
        boolean ok = colonist.getNavigation().moveTo(wp.getX() + 0.5, wp.getY(), wp.getZ() + 0.5, 1.1);
        trackPathProgress(world, manager, colony, ok, targetStand);
        if (pathFailCounter >= 6 && cur.getY() <= origin.getY() + 1) {
            BlockPos safeStep = isSafeTunnelStand(world, wp) ? wp : (isSafeTunnelStand(world, targetStand) ? targetStand : null);
            if (safeStep != null) {
                colonist.snapTo(safeStep.getX() + 0.5, safeStep.getY(), safeStep.getZ() + 0.5, colonist.getYRot(), colonist.getXRot());
                colonist.getNavigation().stop();
                pathFailCounter = 0;
            }
        }
    }

    private static boolean isSafeTunnelStand(ServerLevel world, BlockPos p) {
        return world.getBlockState(p).getCollisionShape(world, p).isEmpty()
                && world.getBlockState(p.above()).getCollisionShape(world, p.above()).isEmpty()
                && !world.getBlockState(p.below()).getCollisionShape(world, p.below()).isEmpty()
                && world.getBlockState(p).getFluidState().isEmpty();
    }

    private static boolean isFlatClearableBlock(ServerLevel world, BlockPos pos, BlockState st) {
        if (st.isAir() || !st.getFluidState().isEmpty()) return false;
        if (st.is(Blocks.BEDROCK) || st.is(Blocks.BARRIER)
                || st.getBlock() instanceof com.fabriccolonies.block.HutBlock
                || st.getBlock() instanceof com.fabriccolonies.block.PostboxBlock) {
            return false;
        }
        return st.getDestroySpeed(world, pos) >= 0.0f && !st.is(BlockTags.FENCES) && !st.is(BlockTags.DOORS);
    }

    private void tickMiner(ServerLevel world, ColonyManager manager, ColonyData colony, HutRecord hutRecord,
                           BlockPos hutPos, Direction hutFacing, int hutLevel, boolean freeMode) {
        if (colonist.getHealth() < colonist.getMaxHealth() * 0.45f) {
            colonist.setActivityKey("status.fabriccolonies.retreating");
            if (!stepMinerUpSpiralIfDeep(world, manager, colony, colony.getTownHallPos())) {
                walkCarefully(world, manager, colony, colony.getTownHallPos(), 1.15, false);
            }
            workTickCooldown = 14;
            return;
        }

        Predicate<ItemStack> keepItems = st -> IS_PICKAXE.test(st) || IS_TORCH.test(st) || st.is(Items.COBBLESTONE) || st.is(Items.COBBLED_DEEPSLATE);
        if (!returningToDeposit && shouldMinerDepositNow(keepItems)) {
            returningToDeposit = true;
        }
        if (handleDepositIfFull(world, manager, colony, hutPos, hutFacing, keepItems)) return;

        WorkZone mineZone = colonist.getAssignedZoneId() > 0 ? colony.getWorkZoneById(colonist.getAssignedZoneId()) : null;
        if (mineZone != null && !mineZone.isMine()) mineZone = null;

        if (mineZone == null) {
            List<WorkZone> mines = colony.getWorkZonesByKind(WorkZone.KIND_MINE);
            for (WorkZone z : mines) {
                if (!isZoneAssignedToAnotherLivingMiner(world, colony, z.getId(), colonist.getUUID())) {
                    mineZone = z;
                    colonist.setAssignedZoneId(z.getId());
                    manager.setDirty();
                    break;
                }
            }
        }

        if (mineZone == null) {
            waitAtTownHallWithRequest(world, manager, colony, "request.fabriccolonies.mine_zone");
            return;
        }
        markRequestResolved(manager, colony, "request.fabriccolonies.mine_zone");

        if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_PICKAXE, 1, "supply.fabriccolonies.pickaxe", freeMode)) {
            return;
        }

        // Priority 0: Mine any exposed wall/ceiling/floor ore vein discovered during excavation!
        while (!pendingOreVein.isEmpty() && !isOreBlock(world.getBlockState(pendingOreVein.peekFirst()))) {
            pendingOreVein.pollFirst();
        }
        if (!pendingOreVein.isEmpty()) {
            BlockPos orePos = pendingOreVein.peekFirst();
            BlockPos oreLava = findIntrusiveFluid(world, orePos, Blocks.LAVA);
            if (oreLava != null) {
                if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_STONE_FILLER, 16, "supply.fabriccolonies.stone", freeMode)) {
                    return;
                }
                ItemStack stone = freeMode ? new ItemStack(Items.COBBLESTONE) : colonist.consumeOneMatchingFromBackpack(IS_STONE_FILLER);
                if (!stone.isEmpty()) {
                    Block pb = Block.byItem(stone.getItem());
                    world.setBlock(oreLava, (pb == Blocks.AIR ? Blocks.COBBLESTONE : pb).defaultBlockState(), Block.UPDATE_ALL);
                    colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                    world.playSound(null, oreLava, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.55f, 1.0f);
                }
                workTickCooldown = 8;
                return;
            }
            colonist.setActivityKey("status.fabriccolonies.mining");
            if (colonist.blockPosition().distSqr(orePos) > 36.0) {
                BlockPos standNearOre = findAdjacentAirStand(world, orePos);
                if (standNearOre == null) {
                    pendingOreVein.pollFirst();
                    workTickCooldown = 4;
                    return;
                }
                if (mineZone.getMineMode() == WorkZone.MINE_MODE_STAIRS) {
                    walkMinerAlongStraightStairs(world, manager, colony, mineZone, standNearOre);
                } else {
                    walkCarefully(world, manager, colony, standNearOre, 1.08, true);
                }
                workTickCooldown = 10;
                return;
            }
            markReachedTarget(manager, colony);
            if (!colonist.ensureAndUseTool(IS_PICKAXE, true, freeMode)) return;
            BlockState oreState = world.getBlockState(orePos);
            pendingOreVein.pollFirst();
            if (isOreBlock(oreState)) {
                ItemStack oreDrop = minerDropStackForBlock(world, oreState);
                world.setBlock(orePos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                colonist.getLookControl().setLookAt(orePos.getX() + 0.5, orePos.getY() + 0.5, orePos.getZ() + 0.5);
                world.playSound(null, orePos, oreState.getSounds(world).breakSound().orElse(Blocks.STONE.defaultBlockState().getSounds(world).breakSound().orElseThrow()).value(), SoundSource.BLOCKS, 0.65f, 1.05f);
                world.sendParticles(ParticleTypes.HAPPY_VILLAGER, orePos.getX() + 0.5, orePos.getY() + 0.5, orePos.getZ() + 0.5, 4, 0.2, 0.2, 0.2, 0.04);
                if (!oreDrop.isEmpty()) colonist.addToBackpack(oreDrop);
                colonist.addSkillXp(5);
            }
            int baseMine = Math.max(7, 16 - hutLevel * 2);
            workTickCooldown = Math.max(5, Math.round(baseMine * ColonyIntegrationApi.getWorkSpeedMultiplier(colonist, ColonistJob.MINER)));
            return;
        }

        BlockPos origin = mineZone.getCenter();
        Direction fwd = mineZone.getFacing();
        Direction side = fwd.getClockWise();
        int mode = mineZone.getMineMode();
        int depth = mineZone.getMineDepth();

        BlockPos digTarget = null;
        BlockPos standPos = null;
        boolean placeFloorBridge = false;
        boolean placeTorch = false;
        boolean sealWater = false;
        boolean sealLava = false;

        if (mode == WorkZone.MINE_MODE_TUNNEL) {
            int maxLen = Math.max(4, Math.min(32, depth));
            if (mineZone.isMineVertical()) {
                // Mode 0B: Vertical 3x3 shaft centered on aimed ground block going straight DOWN!
                vertScan:
                for (int layer = 0; layer < maxLen; layer++) {
                    int y = origin.getY() - layer;
                    if (y <= world.getMinY() + 5) break;
                    BlockPos layerStand = (layer == 0)
                            ? findWalkableApproach(world, origin.above().relative(fwd.getOpposite(), 2))
                            : new BlockPos(origin.getX(), y + 1, origin.getZ());
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            BlockPos b = new BlockPos(origin.getX() + dx, y, origin.getZ() + dz);
                            if (isInsideAnyHutFootprint(colony, b)) continue;
                            BlockPos lava = findIntrusiveFluid(world, b, Blocks.LAVA);
                            if (lava != null) { digTarget = lava; standPos = layerStand; sealLava = true; break vertScan; }
                            BlockPos water = findIntrusiveFluid(world, b, Blocks.WATER);
                            if (water != null) { digTarget = water; standPos = layerStand; sealWater = true; break vertScan; }
                            if (isMinableMineBlock(world, b, world.getBlockState(b))) {
                                digTarget = b; standPos = layerStand; break vertScan;
                            }
                        }
                    }
                }
            } else {
                // Mode 0A: Horizontal 3x3 tunnel centered on aimed wall block going straight INTO the wall!
                BlockPos floorOrigin = origin.below(1);
                tunnelScan:
                for (int d = 0; d < maxLen; d++) {
                    BlockPos sliceStand = (d == 0)
                            ? floorOrigin.relative(fwd.getOpposite(), 1)
                            : floorOrigin.relative(fwd, d - 1);
                    for (int w = -1; w <= 1; w++) {
                        BlockPos base = floorOrigin.relative(fwd, d).relative(side, w);
                        if (isInsideAnyHutFootprint(colony, base)) continue;
                        if (needsFloorBridge(world, base.below())) { digTarget = base.below(); standPos = sliceStand; placeFloorBridge = true; break tunnelScan; }
                        for (int hy = 2; hy >= 0; hy--) {
                            BlockPos b = base.above(hy);
                            BlockPos lava = findIntrusiveFluid(world, b, Blocks.LAVA);
                            if (lava != null) { digTarget = lava; standPos = sliceStand; sealLava = true; break tunnelScan; }
                            BlockPos water = findIntrusiveFluid(world, b, Blocks.WATER);
                            if (water != null) { digTarget = water; standPos = sliceStand; sealWater = true; break tunnelScan; }
                            if (isMinableMineBlock(world, b, world.getBlockState(b))) {
                                digTarget = b; standPos = sliceStand; break tunnelScan;
                            }
                        }
                        if (w == 0 && d > 0 && d % 6 == 0 && world.getBlockState(base).isAir()
                                && !world.getBlockState(base.below()).getCollisionShape(world, base.below()).isEmpty()) {
                            if (freeMode || colonist.hasInBackpack(IS_TORCH)) {
                                digTarget = base; standPos = sliceStand; placeTorch = true; break tunnelScan;
                            } else {
                                ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_TORCH, 16, "supply.fabriccolonies.torches", false);
                                return;
                            }
                        }
                    }
                }
            }
        } else if (mode == WorkZone.MINE_MODE_ROOM) {
            // Mode 1: Centered 8x8x3 underground room (dx = -4..3, dz = -4..3, hy = 0..2), matching white preview 1-to-1!
            List<int[]> roomOffsets = new ArrayList<>();
            for (int dx = -4; dx <= 3; dx++) {
                for (int dz = -4; dz <= 3; dz++) {
                    roomOffsets.add(new int[]{dx, dz});
                }
            }
            roomOffsets.sort(Comparator.comparingInt(a -> a[0] * a[0] + a[1] * a[1]));

            roomScan:
            for (int[] off : roomOffsets) {
                int dx = off[0], dz = off[1];
                BlockPos base = new BlockPos(origin.getX() + dx, origin.getY(), origin.getZ() + dz);
                if (isInsideAnyHutFootprint(colony, base)) continue;
                BlockPos rowStand = findSafeFarmStandSpot(world, origin, base);
                if (needsFloorBridge(world, base.below())) { digTarget = base.below(); standPos = rowStand; placeFloorBridge = true; break roomScan; }
                for (int hy = 2; hy >= 0; hy--) {
                    BlockPos b = base.above(hy);
                    BlockPos lava = findIntrusiveFluid(world, b, Blocks.LAVA);
                    if (lava != null) { digTarget = lava; standPos = rowStand; sealLava = true; break roomScan; }
                    BlockPos water = findIntrusiveFluid(world, b, Blocks.WATER);
                    if (water != null) { digTarget = water; standPos = rowStand; sealWater = true; break roomScan; }
                    if (isMinableMineBlock(world, b, world.getBlockState(b))) {
                        digTarget = b; standPos = rowStand; break roomScan;
                    }
                }
                boolean torchCorner = (dx == -2 || dx == 1) && (dz == -2 || dz == 1);
                if (torchCorner && world.getBlockState(base).isAir()
                        && !world.getBlockState(base.below()).getCollisionShape(world, base.below()).isEmpty()) {
                    if (freeMode || colonist.hasInBackpack(IS_TORCH)) {
                        digTarget = base; standPos = rowStand; placeTorch = true; break roomScan;
                    } else {
                        ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_TORCH, 16, "supply.fabriccolonies.torches", false);
                        return;
                    }
                }
            }
        } else if (mode == WorkZone.MINE_MODE_FLAT) {
            // Mode 2: Flatten 11x11 area top-down to origin.getY() (shaves hills & fills floor gaps!)
            int r = 5;
            BlockPos bestDig = null;
            double bestDist = Double.MAX_VALUE;
            for (int y = origin.getY() + 12; y >= origin.getY(); y--) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        BlockPos p = new BlockPos(origin.getX() + dx, y, origin.getZ() + dz);
                        if (isInsideAnyHutFootprint(colony, p)) continue;
                        if (isFlatClearableBlock(world, p, world.getBlockState(p))) {
                            double dist = p.distSqr(colonist.blockPosition());
                            if (dist < bestDist) { bestDist = dist; bestDig = p; }
                        }
                    }
                }
                if (bestDig != null) break;
            }
            if (bestDig != null) {
                digTarget = bestDig;
                standPos = findSafeFarmStandSpot(world, origin, bestDig);
            } else {
                flatFloor:
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        BlockPos floorPos = new BlockPos(origin.getX() + dx, origin.getY() - 1, origin.getZ() + dz);
                        if (isInsideAnyHutFootprint(colony, floorPos)) continue;
                        if (needsFloorBridge(world, floorPos)) {
                            digTarget = floorPos;
                            standPos = findSafeFarmStandSpot(world, origin, floorPos.above());
                            placeFloorBridge = true;
                            break flatFloor;
                        }
                    }
                }
            }
        } else if (mode == WorkZone.MINE_MODE_STAIRS) {
            // Mode 3: Straight 3-wide x 4-high Downward Staircase along facing! (Zero corners, seals ONLY intrusive fluids!)
            int maxSteps = Math.max(8, Math.min(120, depth));
            int minSafeY = world.getMinY() + 6;
            stairsScan:
            for (int step = 0; step < maxSteps; step++) {
                int y = origin.getY() - step;
                if (y < minSafeY) break;
                BlockPos stepCenter = origin.relative(fwd, step).below(step);
                BlockPos stepStand = (step == 0)
                        ? origin.relative(fwd.getOpposite(), 1)
                        : origin.relative(fwd, step - 1).below(step - 1);

                for (int w = -1; w <= 1; w++) {
                    BlockPos base = stepCenter.relative(side, w);
                    if (isInsideAnyHutFootprint(colony, base)) continue;
                    // Solid step floor under all 3 blocks even across caves!
                    if (needsFloorBridge(world, base.below())) {
                        digTarget = base.below(); standPos = stepStand; placeFloorBridge = true; break stairsScan;
                    }
                    // 4 blocks high headroom (hy = 3, 2, 1, 0) so player can run up & down effortlessly!
                    for (int hy = 3; hy >= 0; hy--) {
                        BlockPos b = base.above(hy);
                        BlockPos lava = findIntrusiveFluid(world, b, Blocks.LAVA);
                        if (lava != null) { digTarget = lava; standPos = stepStand; sealLava = true; break stairsScan; }
                        BlockPos water = findIntrusiveFluid(world, b, Blocks.WATER);
                        if (water != null) { digTarget = water; standPos = stepStand; sealWater = true; break stairsScan; }
                        if (isMinableMineBlock(world, b, world.getBlockState(b))) {
                            digTarget = b; standPos = stepStand; break stairsScan;
                        }
                    }
                    // Warm torch on left edge every 6 steps
                    if (w == -1 && step > 0 && step % 6 == 0 && world.getBlockState(base).isAir()
                            && !world.getBlockState(base.below()).getCollisionShape(world, base.below()).isEmpty()) {
                        if (freeMode || colonist.hasInBackpack(IS_TORCH)) {
                            digTarget = base; standPos = stepStand; placeTorch = true; break stairsScan;
                        } else {
                            ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_TORCH, 16, "supply.fabriccolonies.torches", false);
                            return;
                        }
                    }
                }
            }
        } else {
            // Mode 4: Open-Top Stepped 9x9 Quarry Pit (depth 4..16 layers with built-in walkable perimeter ramp!)
            int maxLayers = Math.max(4, Math.min(16, depth));
            List<int[]> rim = HutRecord.buildSquarePerimeter(4);

            quarryScan:
            for (int layer = 0; layer < maxLayers; layer++) {
                int y = origin.getY() - 1 - layer;
                int[] rimXz = rim.get(layer % rim.size());
                BlockPos rampPos = new BlockPos(origin.getX() + rimXz[0], y, origin.getZ() + rimXz[1]);
                int[] prevRimXz = rim.get(Math.max(0, layer - 1) % rim.size());
                BlockPos rampStand = layer == 0
                        ? origin
                        : new BlockPos(origin.getX() + prevRimXz[0], y + 1, origin.getZ() + prevRimXz[1]);

                if (!isInsideAnyHutFootprint(colony, rampPos)) {
                    for (int hy = 2; hy >= 0; hy--) {
                        BlockPos b = rampPos.above(hy);
                        if (isMinableMineBlock(world, b, world.getBlockState(b))) {
                            digTarget = b; standPos = rampStand; break quarryScan;
                        }
                    }
                    if (needsFloorBridge(world, rampPos.below())) {
                        digTarget = rampPos.below(); standPos = rampStand; placeFloorBridge = true; break quarryScan;
                    }
                }

                BlockPos bestPit = null;
                double bestPitDist = Double.MAX_VALUE;
                for (int dx = -3; dx <= 3; dx++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        BlockPos p = new BlockPos(origin.getX() + dx, y, origin.getZ() + dz);
                        if (isInsideAnyHutFootprint(colony, p)) continue;
                        BlockPos lava = findIntrusiveFluid(world, p, Blocks.LAVA);
                        if (lava != null) { digTarget = lava; standPos = rampPos; sealLava = true; break quarryScan; }
                        BlockPos water = findIntrusiveFluid(world, p, Blocks.WATER);
                        if (water != null) { digTarget = water; standPos = rampPos; sealWater = true; break quarryScan; }
                        if (isMinableMineBlock(world, p, world.getBlockState(p))) {
                            double dist = p.distSqr(colonist.blockPosition());
                            if (dist < bestPitDist) { bestPitDist = dist; bestPit = p; }
                        }
                    }
                }
                if (bestPit != null) {
                    digTarget = bestPit;
                    standPos = isSafeTunnelStand(world, bestPit.above()) ? bestPit.above() : rampPos;
                    break quarryScan;
                }

                if (layer % 4 == 0 && world.getBlockState(rampPos).isAir()
                        && !world.getBlockState(rampPos.below()).getCollisionShape(world, rampPos.below()).isEmpty()) {
                    if (freeMode || colonist.hasInBackpack(IS_TORCH)) {
                        digTarget = rampPos; standPos = rampStand; placeTorch = true; break quarryScan;
                    } else {
                        ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_TORCH, 16, "supply.fabriccolonies.torches", false);
                        return;
                    }
                }
            }
        }

        // Excavation job finished! Deposit final loot & wait at Town Hall asking for a new Mine Zone (or mode change)!
        if (digTarget == null) {
            if (colonist.hasLootToDeposit(keepItems)) {
                returningToDeposit = true;
                workTickCooldown = 10;
                return;
            }
            if (!stepMinerUpSpiralIfDeep(world, manager, colony, colony.getTownHallPos())) {
                waitAtTownHallWithRequest(world, manager, colony, "request.fabriccolonies.mine_exhausted");
            } else {
                workTickCooldown = 12;
            }
            return;
        }
        markRequestResolved(manager, colony, "request.fabriccolonies.mine_exhausted");

        colonist.setActivityKey(sealLava ? "status.fabriccolonies.sealing_lava" : "status.fabriccolonies.mining");
        double reachSq = (mode == WorkZone.MINE_MODE_FLAT || mode == WorkZone.MINE_MODE_QUARRY) ? 49.0 : 36.0;
        if (colonist.blockPosition().distSqr(digTarget) > reachSq
                && colonist.blockPosition().distSqr(standPos) > 25.0) {
            if (mode == WorkZone.MINE_MODE_STAIRS) {
                walkMinerAlongStraightStairs(world, manager, colony, mineZone, standPos);
            } else {
                walkCarefully(world, manager, colony, standPos, 1.08, true);
            }
            workTickCooldown = 10;
            return;
        }

        markReachedTarget(manager, colony);

        if (sealLava || sealWater || placeFloorBridge) {
            if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_STONE_FILLER, 16, "supply.fabriccolonies.stone", freeMode)) {
                return;
            }
            ItemStack stone = freeMode
                    ? new ItemStack(Items.COBBLESTONE)
                    : colonist.consumeOneMatchingFromBackpack(IS_STONE_FILLER);
            if (stone.isEmpty()) {
                waitAtTownHallWithRequest(world, manager, colony, "supply.fabriccolonies.stone");
                return;
            }
            markRequestResolved(manager, colony, "supply.fabriccolonies.stone");
            Block placeBlock = Block.byItem(stone.getItem());
            if (placeBlock == Blocks.AIR) placeBlock = Blocks.COBBLESTONE;
            world.setBlock(digTarget, placeBlock.defaultBlockState(), Block.UPDATE_ALL);
            colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
            world.playSound(null, digTarget, sealLava ? SoundEvents.LAVA_EXTINGUISH : Blocks.STONE.defaultBlockState().getSounds(world).placeSound().orElseThrow().value(),
                    SoundSource.BLOCKS, 0.55f, 1.0f);
            workTickCooldown = 8;
            return;
        }

        if (placeTorch) {
            if (freeMode || colonist.consumeFromBackpack(Items.TORCH, 1)) {
                world.setBlock(digTarget, Blocks.TORCH.defaultBlockState(), Block.UPDATE_ALL);
                colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                world.playSound(null, digTarget, Blocks.OAK_PLANKS.defaultBlockState().getSounds(world).placeSound().orElseThrow().value(), SoundSource.BLOCKS, 0.5f, 1.0f);
            }
            workTickCooldown = 10;
            return;
        }

        if (!colonist.ensureAndUseTool(IS_PICKAXE, true, freeMode)) return;
        BlockState minedState = world.getBlockState(digTarget);
        ItemStack dropStack = minerDropStackForBlock(world, minedState);
        world.setBlock(digTarget, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
        colonist.getLookControl().setLookAt(digTarget.getX() + 0.5, digTarget.getY() + 0.5, digTarget.getZ() + 0.5);
        world.playSound(null, digTarget, minedState.getSounds(world).breakSound().orElse(Blocks.STONE.defaultBlockState().getSounds(world).breakSound().orElseThrow()).value(), SoundSource.BLOCKS, 0.6f, 0.95f);
        world.sendParticles(ParticleTypes.CRIT, digTarget.getX() + 0.5, digTarget.getY() + 0.5, digTarget.getZ() + 0.5, 4, 0.25, 0.25, 0.25, 0.05);

        if (!dropStack.isEmpty()) colonist.addToBackpack(dropStack);
        colonist.addSkillXp(3);

        // Immediately scan exposed walls/floor/ceiling for ore veins (except Flat mode & Straight Stairs which stays clean!)
        if (mode != WorkZone.MINE_MODE_FLAT && mode != WorkZone.MINE_MODE_STAIRS) {
            BlockPos exposedOre = findAdjacentExposedOre(world, digTarget);
            if (exposedOre != null) {
                collectOreVein(world, exposedOre, 16);
            }
        }

        int baseMine = Math.max(7, 18 - hutLevel * 2);
        workTickCooldown = Math.max(5, Math.round(baseMine * ColonyIntegrationApi.getWorkSpeedMultiplier(colonist, ColonistJob.MINER)));
    }

    /** Returns Miner to deposit frequently (~every 4 loot slots, 8+ ores, or 128+ dug stone) so Miner constantly brings items home! */
    private boolean shouldMinerDepositNow(Predicate<ItemStack> keepItems) {
        int lootSlots = 0;
        int oreCount = 0;
        int stoneCount = 0;
        var bag = colonist.getBackpack();
        for (int i = 0; i < bag.getContainerSize(); i++) {
            ItemStack st = bag.getItem(i);
            if (st.isEmpty() || ColonistEntity.isReadyToEatMeal(st)) continue;
            Item it = st.getItem();
            if (it == Items.COAL || it == Items.RAW_IRON || it == Items.RAW_COPPER || it == Items.RAW_GOLD
                    || it == Items.REDSTONE || it == Items.LAPIS_LAZULI || it == Items.DIAMOND || it == Items.EMERALD) {
                oreCount += st.getCount();
                lootSlots++;
            } else if (it == Items.COBBLESTONE || it == Items.COBBLED_DEEPSLATE) {
                stoneCount += st.getCount();
                if (st.getCount() >= 64) lootSlots++;
            } else if (!keepItems.test(st)) {
                lootSlots++;
            }
        }
        return oreCount >= 8 || lootSlots >= 4 || stoneCount >= 128;
    }

    private static boolean isOreBlock(BlockState st) {
        return st.is(Blocks.COAL_ORE) || st.is(Blocks.DEEPSLATE_COAL_ORE)
                || st.is(Blocks.IRON_ORE) || st.is(Blocks.DEEPSLATE_IRON_ORE)
                || st.is(Blocks.COPPER_ORE) || st.is(Blocks.DEEPSLATE_COPPER_ORE)
                || st.is(Blocks.GOLD_ORE) || st.is(Blocks.DEEPSLATE_GOLD_ORE)
                || st.is(Blocks.REDSTONE_ORE) || st.is(Blocks.DEEPSLATE_REDSTONE_ORE)
                || st.is(Blocks.LAPIS_ORE) || st.is(Blocks.DEEPSLATE_LAPIS_ORE)
                || st.is(Blocks.DIAMOND_ORE) || st.is(Blocks.DEEPSLATE_DIAMOND_ORE)
                || st.is(Blocks.EMERALD_ORE) || st.is(Blocks.DEEPSLATE_EMERALD_ORE);
    }

    /** ONLY spots ores that are ACTUALLY exposed to tunnel air (walls, floor, and 3-high ceiling!). */
    private static BlockPos findAdjacentExposedOre(ServerLevel world, BlockPos center) {
        for (int dy = -1; dy <= 3; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos p = center.offset(dx, dy, dz);
                    if (isOreBlock(world.getBlockState(p)) && hasAdjacentAir(world, p)) {
                        return p.immutable();
                    }
                }
            }
        }
        return null;
    }

    private static boolean hasAdjacentAir(ServerLevel world, BlockPos pos) {
        for (Direction d : Direction.values()) {
            BlockPos adj = pos.relative(d);
            if (world.getBlockState(adj).getCollisionShape(world, adj).isEmpty()
                    && world.getBlockState(adj).getFluidState().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static BlockPos findAdjacentAirStand(ServerLevel world, BlockPos target) {
        for (int r = 0; r <= 2; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dy = -3; dy <= 1; dy++) {
                    for (int dz = -r; dz <= r; dz++) {
                        BlockPos p = target.offset(dx, dy, dz);
                        if (isSafeTunnelStand(world, p)) return p;
                    }
                }
            }
        }
        return null;
    }

    private void collectOreVein(ServerLevel world, BlockPos start, int maxBlocks) {
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(start);
        visited.add(start);
        int added = 0;
        while (!q.isEmpty() && added < maxBlocks) {
            BlockPos cur = q.poll();
            if (!isOreBlock(world.getBlockState(cur))) continue;
            if (!pendingOreVein.contains(cur)) {
                pendingOreVein.addLast(cur);
                added++;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        BlockPos next = cur.offset(dx, dy, dz);
                        if (next.distManhattan(start) > 5) continue;
                        if (visited.add(next) && isOreBlock(world.getBlockState(next))) {
                            q.add(next);
                        }
                    }
                }
            }
        }
    }

    private static ItemStack minerDropStackForBlock(ServerLevel world, BlockState st) {
        Item item = minerDropForBlock(st);
        if (item == Items.AIR) return ItemStack.EMPTY;
        int qty = 1;
        if (item == Items.REDSTONE || item == Items.LAPIS_LAZULI) qty = world.getRandom().nextIntBetweenInclusive(4, 6);
        else if (item == Items.RAW_COPPER) qty = world.getRandom().nextIntBetweenInclusive(2, 4);
        return new ItemStack(item, qty);
    }

    private static boolean isZoneAssignedToAnotherLivingMiner(ServerLevel world, ColonyData colony, int zoneId, UUID selfUuid) {
        for (UUID uuid : colony.getColonistUuids()) {
            if (uuid.equals(selfUuid)) continue;
            Entity e = world.getEntity(uuid);
            if (e instanceof ColonistEntity c && c.isAlive() && c.getJob() == ColonistJob.MINER && c.getAssignedZoneId() == zoneId) {
                return true;
            }
        }
        return false;
    }

    // ==================== FISHERMAN (Natural Water OR Pond Marker Artificial 3x3 Pond Builder!) ====================
    private void tickFisherman(ServerLevel world, ColonyManager manager, ColonyData colony, BlockPos hutPos,
                               Direction hutFacing, int hutLevel, boolean freeMode) {
        Predicate<ItemStack> keepItems = st -> IS_FISHING_ROD.test(st) || IS_WATER_BUCKET.test(st);
        if (handleDepositIfFull(world, manager, colony, hutPos, hutFacing, keepItems)) return;

        List<WorkZone> ponds = colony.getWorkZonesByKind(WorkZone.KIND_POND);
        WorkZone pondZone = ponds.isEmpty() ? null : ponds.get(0);

        if (pondZone != null) {
            markRequestResolved(manager, colony, "request.fabriccolonies.pond_zone");
            BlockPos c = pondZone.getCenter();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos basin = c.offset(dx, -1, dz);
                    BlockPos above = c.offset(dx, 0, dz);
                    if (!world.getBlockState(above).isAir() && !world.getBlockState(above).is(Blocks.WATER)) {
                        colonist.setActivityKey("status.fabriccolonies.building_pond");
                        if (colonist.blockPosition().distSqr(c.north(2)) > 20.0) {
                            walkCarefully(world, manager, colony, c.north(2), 1.0, true);
                            workTickCooldown = 12;
                            return;
                        }
                        markReachedTarget(manager, colony);
                        Item drop = world.getBlockState(above).getBlock().asItem();
                        world.setBlock(above, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                        colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                        if (drop != Items.AIR) colonist.addToBackpack(new ItemStack(drop, 1));
                        workTickCooldown = 10;
                        return;
                    }
                    BlockState basinSt = world.getBlockState(basin);
                    if (!basinSt.isAir() && !basinSt.is(Blocks.WATER) && isMinableMineBlock(world, basin, basinSt)) {
                        colonist.setActivityKey("status.fabriccolonies.building_pond");
                        if (colonist.blockPosition().distSqr(c.north(2)) > 20.0) {
                            walkCarefully(world, manager, colony, c.north(2), 1.0, true);
                            workTickCooldown = 12;
                            return;
                        }
                        markReachedTarget(manager, colony);
                        Item drop = basinSt.getBlock().asItem();
                        world.setBlock(basin, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                        colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                        world.playSound(null, basin, basinSt.getSounds(world).breakSound().orElse(Blocks.STONE.defaultBlockState().getSounds(world).breakSound().orElseThrow()).value(), SoundSource.BLOCKS, 0.55f, 1.0f);
                        if (drop != Items.AIR) colonist.addToBackpack(new ItemStack(drop == Items.GRASS_BLOCK ? Items.DIRT : drop, 1));
                        workTickCooldown = 10;
                        return;
                    }
                }
            }

            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos basin = c.offset(dx, -1, dz);
                    if (!world.getBlockState(basin).is(Blocks.WATER)) {
                        if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_WATER_BUCKET, 4, "supply.fabriccolonies.water_buckets", freeMode)) {
                            return;
                        }
                        colonist.setActivityKey("status.fabriccolonies.building_pond");
                        if (colonist.blockPosition().distSqr(c.north(2)) > 20.0) {
                            walkCarefully(world, manager, colony, c.north(2), 1.0, true);
                            workTickCooldown = 12;
                            return;
                        }
                        markReachedTarget(manager, colony);
                        if (freeMode || colonist.consumeFromBackpack(Items.WATER_BUCKET, 1)) {
                            world.setBlock(basin, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
                            if (!freeMode) colonist.addToBackpack(new ItemStack(Items.BUCKET, 1));
                            colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                            world.playSound(null, basin, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.65f, 1.0f);
                        }
                        workTickCooldown = 14;
                        return;
                    }
                }
            }
            markRequestResolved(manager, colony, "supply.fabriccolonies.water_buckets");
            activeTargetPos = c.north(2);
        }

        if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_FISHING_ROD, 1, "supply.fabriccolonies.fishing_rod", freeMode)) {
            return;
        }

        if (activeTargetPos == null || !isShoreNearWater(world, activeTargetPos)) {
            activeTargetPos = findWaterShore(world, hutPos, 16 + hutLevel * 2);
        }

        if (activeTargetPos == null) {
            waitAtTownHallWithRequest(world, manager, colony, "request.fabriccolonies.pond_zone");
            return;
        }
        markRequestResolved(manager, colony, "request.fabriccolonies.pond_zone");

        colonist.setActivityKey("status.fabriccolonies.fishing");
        if (colonist.blockPosition().distSqr(activeTargetPos) > 9.0) {
            walkCarefully(world, manager, colony, activeTargetPos, 1.0, true);
            workTickCooldown = 14;
            return;
        }

        markReachedTarget(manager, colony);
        if (!colonist.ensureAndUseTool(IS_FISHING_ROD, true, freeMode)) return;
        BlockPos waterPos = findAdjacentWater(world, activeTargetPos);
        if (waterPos != null) {
            colonist.getLookControl().setLookAt(waterPos.getX() + 0.5, waterPos.getY() + 0.5, waterPos.getZ() + 0.5);
            world.sendParticles(ParticleTypes.SPLASH, waterPos.getX() + 0.5, waterPos.getY() + 1.0, waterPos.getZ() + 0.5, 8, 0.3, 0.1, 0.3, 0.05);
            world.playSound(null, waterPos, SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.NEUTRAL, 0.6f, 1.0f);
        }
        colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);

        float roll = world.getRandom().nextFloat();
        ItemStack catchItem;
        if (hutLevel >= 3 && roll < 0.08f) {
            Item[] treasures = {Items.NAUTILUS_SHELL, Items.NAME_TAG, Items.SADDLE, Items.BOW, Items.EXPERIENCE_BOTTLE};
            catchItem = new ItemStack(treasures[world.getRandom().nextInt(treasures.length)], 1);
        } else if (roll < 0.52f) {
            catchItem = new ItemStack(Items.COD, 1 + hutLevel / 3);
        } else if (roll < 0.82f) {
            catchItem = new ItemStack(Items.SALMON, 1 + hutLevel / 3);
        } else if (roll < 0.92f) {
            catchItem = new ItemStack(Items.TROPICAL_FISH, 1);
        } else {
            catchItem = new ItemStack(Items.INK_SAC, 1);
        }
        int extra = ColonyIntegrationApi.getBonusYield(world, colonist, ColonistJob.FISHERMAN);
        if (extra > 0) catchItem.grow(extra);
        colonist.addToBackpack(catchItem);
        colonist.addSkillXp(5);

        int baseCd = Math.max(24, 56 - hutLevel * 6);
        workTickCooldown = Math.max(16, Math.round(baseCd * ColonyIntegrationApi.getWorkSpeedMultiplier(colonist, ColonistJob.FISHERMAN)));
    }

    // ==================== FARMER (Outward Air/Water Terraforming + Reliable Town Hall Requests!) ====================
    private void tickFarmer(ServerLevel world, ColonyManager manager, ColonyData colony, BlockPos hutPos,
                            Direction hutFacing, int hutLevel, boolean freeMode) {
        Predicate<ItemStack> keepItems = st -> IS_HOE.test(st) || IS_SEED_OR_CROP.test(st) || IS_DIRT.test(st) || IS_WATER_BUCKET.test(st) || IS_TORCH.test(st);
        if (handleDepositIfFull(world, manager, colony, hutPos, hutFacing, keepItems)) return;

        if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_HOE, 1, "supply.fabriccolonies.hoe", freeMode)) {
            return;
        }

        int bonusCrop = ColonyIntegrationApi.getBonusYield(world, colonist, ColonistJob.FARMER);
        int baseCd = runColonistFarmerStep(world, manager, colony, hutPos, hutFacing, hutLevel, bonusCrop, freeMode);
        workTickCooldown = Math.max(10, Math.round(baseCd * ColonyIntegrationApi.getWorkSpeedMultiplier(colonist, ColonistJob.FARMER)));
    }

    private int runColonistFarmerStep(ServerLevel world, ColonyManager manager, ColonyData colony, BlockPos hutPos,
                                      Direction hutFacing, int hutLevel, int bonusYield, boolean freeMode) {
        int radius = 5 + hutLevel;

        // Sort farm coordinates closest-to-hut first so Farmer builds outward ring by ring even over mid-air or water!
        List<int[]> ringCoords = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (Math.abs(dx) <= 3 && Math.abs(dz) <= 3) continue;
                ringCoords.add(new int[]{dx, dz});
            }
        }
        ringCoords.sort(Comparator.comparingInt(a -> a[0] * a[0] + a[1] * a[1]));

        BlockPos cropToHarvest = null;
        BlockPos foliageToClear = null;
        BlockPos bumpToDig = null;
        BlockPos dipToFill = null;
        BlockPos groundToReplace = null;
        BlockPos walkwayToPave = null;
        BlockPos waterSpot = null;
        BlockPos soilToPlant = null;

        for (int[] off : ringCoords) {
            int dx = off[0];
            int dz = off[1];
            BlockPos pos = hutPos.offset(dx, 0, dz);
            BlockState state = world.getBlockState(pos);
            BlockState below = world.getBlockState(pos.below());

            boolean isFrontWalkway = switch (hutFacing) {
                case NORTH -> (dx == 0 && dz <= -4);
                case EAST -> (dz == 0 && dx >= 4);
                case WEST -> (dz == 0 && dx <= -4);
                default -> (dx == 0 && dz >= 4);
            };

            if (isFrontWalkway) {
                if (bumpToDig == null) {
                    for (int dy = 3; dy >= 0; dy--) {
                        BlockPos check = pos.above(dy);
                        if (isTerraformableSoil(world.getBlockState(check))) { bumpToDig = check; break; }
                    }
                }
                if (foliageToClear == null && isClearableFoliage(state)) foliageToClear = pos;
                if (dipToFill == null && (below.isAir() || !below.getFluidState().isEmpty() || isClearableFoliage(below))) {
                    dipToFill = pos.below();
                }
                if (walkwayToPave == null && state.isAir()
                        && !below.is(Blocks.DIRT_PATH)
                        && (below.is(Blocks.GRASS_BLOCK) || below.is(Blocks.DIRT) || isReplaceableFarmGround(world, pos.below(), below, hutPos))) {
                    walkwayToPave = pos.below();
                }
                continue;
            }

            if (cropToHarvest == null && state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state)) {
                cropToHarvest = pos; break;
            }
            if (foliageToClear == null) {
                for (int dy = 3; dy >= 0; dy--) {
                    BlockPos check = pos.above(dy);
                    BlockState cs = world.getBlockState(check);
                    if (isClearableFoliage(cs) || (dy == 0 && !cs.getFluidState().isEmpty())) {
                        foliageToClear = check; break;
                    }
                }
            }
            if (bumpToDig == null) {
                for (int dy = 3; dy >= 0; dy--) {
                    BlockPos check = pos.above(dy);
                    if (isTerraformableSoil(world.getBlockState(check))) { bumpToDig = check; break; }
                }
            }
            boolean isIrrigationSlot = (Math.abs(dx) == 5 && Math.abs(dz) == 5);
            if (isIrrigationSlot) {
                boolean hasWaterloggedTopSlab = below.is(Blocks.OAK_SLAB)
                        && below.getValue(SlabBlock.TYPE) == SlabType.TOP
                        && below.getValue(SlabBlock.WATERLOGGED);
                boolean hasTorch = state.is(Blocks.TORCH);
                if (waterSpot == null && (!hasWaterloggedTopSlab || !hasTorch)
                        && (state.isAir() || state.is(Blocks.LILY_PAD) || state.is(Blocks.TORCH)
                        || isClearableFoliage(state) || !state.getFluidState().isEmpty())) {
                    waterSpot = pos;
                }
                continue;
            }
            // Fill ANY air, water/fluid, or foliage gap at farm floor level — even in mid-air or over lakes!
            if (dipToFill == null && (below.isAir() || !below.getFluidState().isEmpty() || isClearableFoliage(below))) {
                dipToFill = pos.below();
            }
            if (groundToReplace == null && (state.isAir() || isClearableFoliage(state) || !state.getFluidState().isEmpty())
                    && isReplaceableFarmGround(world, pos.below(), below, hutPos)) {
                groundToReplace = pos.below();
            }
            if (soilToPlant == null && state.isAir()
                    && (below.is(Blocks.FARMLAND) || below.is(Blocks.GRASS_BLOCK) || below.is(Blocks.DIRT))) {
                soilToPlant = pos;
            }
        }

        if (cropToHarvest != null) {
            colonist.setActivityKey("status.fabriccolonies.farming");
            if (!moveCloseEnough(colonist, cropToHarvest, 16.0)) return 14;
            if (!colonist.ensureAndUseTool(IS_HOE, true, freeMode)) return 20;
            Block cropBlock = world.getBlockState(cropToHarvest).getBlock();
            Item yield = cropYieldItem(cropBlock);
            world.setBlock(cropToHarvest, cropBlock.defaultBlockState(), Block.UPDATE_ALL);
            colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
            world.playSound(null, cropToHarvest, SoundEvents.CROP_BREAK.value(), SoundSource.BLOCKS, 0.6f, 1.0f);
            colonist.addToBackpack(new ItemStack(yield, 1 + hutLevel / 2 + bonusYield));
            if (yield == Items.WHEAT) colonist.addToBackpack(new ItemStack(Items.WHEAT_SEEDS, 1));
            colonist.addSkillXp(4);
            return 20;
        }
        if (foliageToClear != null) {
            colonist.setActivityKey("status.fabriccolonies.farming");
            BlockPos stand = findSafeFarmStandSpot(world, hutPos, foliageToClear);
            if (!moveCloseEnough(colonist, stand, 36.0)) return 12;
            BlockState fs = world.getBlockState(foliageToClear);
            if (!fs.getFluidState().isEmpty()) {
                world.setBlock(foliageToClear, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            } else {
                world.destroyBlock(foliageToClear, false);
            }
            colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
            return 8;
        }
        if (bumpToDig != null) {
            colonist.setActivityKey("status.fabriccolonies.farming");
            BlockPos stand = findSafeFarmStandSpot(world, hutPos, bumpToDig);
            if (!moveCloseEnough(colonist, stand, 36.0)) return 12;
            if (isClearableFoliage(world.getBlockState(bumpToDig.above()))) world.destroyBlock(bumpToDig.above(), false);
            BlockState oldSt = world.getBlockState(bumpToDig);
            Item dugItem = oldSt.getBlock().asItem();
            world.setBlock(bumpToDig, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
            world.playSound(null, bumpToDig, oldSt.getSounds(world).breakSound().orElse(Blocks.STONE.defaultBlockState().getSounds(world).breakSound().orElseThrow()).value(), SoundSource.BLOCKS, 0.6f, 0.95f);
            if (dugItem != Items.AIR) colonist.addToBackpack(new ItemStack(dugItem == Items.GRASS_BLOCK ? Items.DIRT : dugItem, 1));
            return 10;
        }
        if (dipToFill != null) {
            if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_DIRT, 32, "supply.fabriccolonies.dirt", freeMode)) {
                return 25;
            }
            colonist.setActivityKey("status.fabriccolonies.farming");
            BlockPos stand = findSafeFarmStandSpot(world, hutPos, dipToFill.above());
            if (!moveCloseEnough(colonist, stand, 36.0)) return 12;
            if (freeMode || colonist.consumeFromBackpack(Items.DIRT, 1)) {
                world.setBlock(dipToFill, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
                if (!world.getBlockState(dipToFill.above()).getFluidState().isEmpty()) {
                    world.setBlock(dipToFill.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
                colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                world.playSound(null, dipToFill, Blocks.GRAVEL.defaultBlockState().getSounds(world).placeSound().orElseThrow().value(), SoundSource.BLOCKS, 0.6f, 0.95f);
            }
            return 10;
        }
        if (groundToReplace != null) {
            if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_DIRT, 32, "supply.fabriccolonies.dirt", freeMode)) {
                return 25;
            }
            colonist.setActivityKey("status.fabriccolonies.farming");
            BlockPos stand = findSafeFarmStandSpot(world, hutPos, groundToReplace.above());
            if (!moveCloseEnough(colonist, stand, 36.0)) return 12;
            if (freeMode || colonist.consumeFromBackpack(Items.DIRT, 1)) {
                BlockState oldState = world.getBlockState(groundToReplace);
                Item oldItem = oldState.getBlock().asItem();
                world.setBlock(groundToReplace, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
                colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                world.playSound(null, groundToReplace, oldState.getSounds(world).breakSound().orElse(Blocks.STONE.defaultBlockState().getSounds(world).breakSound().orElseThrow()).value(), SoundSource.BLOCKS, 0.55f, 1.0f);
                if (oldItem != Items.AIR) colonist.addToBackpack(new ItemStack(oldItem, 1));
            }
            return 10;
        }
        if (walkwayToPave != null) {
            colonist.setActivityKey("status.fabriccolonies.farming");
            BlockPos stand = findSafeFarmStandSpot(world, hutPos, walkwayToPave.above());
            if (!moveCloseEnough(colonist, stand, 25.0)) return 12;
            world.setBlock(walkwayToPave, Blocks.DIRT_PATH.defaultBlockState(), Block.UPDATE_ALL);
            colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
            world.playSound(null, walkwayToPave, SoundEvents.SHOVEL_FLATTEN.value(), SoundSource.BLOCKS, 0.5f, 1.0f);
            return 12;
        }
        if (waterSpot != null) {
            BlockState slabState = world.getBlockState(waterSpot.below());
            boolean hasWaterloggedSlab = slabState.is(Blocks.OAK_SLAB)
                    && slabState.getValue(SlabBlock.TYPE) == SlabType.TOP
                    && slabState.getValue(SlabBlock.WATERLOGGED);

            if (!hasWaterloggedSlab) {
                // Ensure solid dirt beneath the irrigation slab so water never pours out the bottom on floating farms!
                BlockPos underWater = waterSpot.below(2);
                if (world.getBlockState(underWater).isAir() || !world.getBlockState(underWater).getFluidState().isEmpty()) {
                    if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_DIRT, 16, "supply.fabriccolonies.dirt", freeMode)) {
                        return 25;
                    }
                    BlockPos stand = findSafeFarmStandSpot(world, hutPos, waterSpot);
                    if (!moveCloseEnough(colonist, stand, 36.0)) return 12;
                    if (freeMode || colonist.consumeFromBackpack(Items.DIRT, 1)) {
                        world.setBlock(underWater, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
                        colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                    }
                    return 10;
                }

                if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_WATER_BUCKET, 2, "supply.fabriccolonies.water_buckets", freeMode)) {
                    return 25;
                }
                colonist.setActivityKey("status.fabriccolonies.farming");
                BlockPos stand = findSafeFarmStandSpot(world, hutPos, waterSpot);
                if (!moveCloseEnough(colonist, stand, 36.0)) return 12;
                if (freeMode || colonist.consumeFromBackpack(Items.WATER_BUCKET, 1)) {
                    if (!freeMode) colonist.addToBackpack(new ItemStack(Items.BUCKET, 1));
                    BlockState waterloggedTopSlab = Blocks.OAK_SLAB.defaultBlockState()
                            .setValue(SlabBlock.TYPE, SlabType.TOP)
                            .setValue(SlabBlock.WATERLOGGED, true);
                    world.setBlock(waterSpot.below(), waterloggedTopSlab, Block.UPDATE_ALL);
                    colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                    world.playSound(null, waterSpot, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.5f, 1.0f);
                }
                return 14;
            }

            // Place a real Torch right on top of the irrigation slab (requests Torches in Town Hall if missing!)
            if (!world.getBlockState(waterSpot).is(Blocks.TORCH)) {
                if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_TORCH, 8, "supply.fabriccolonies.torches", freeMode)) {
                    return 25;
                }
                colonist.setActivityKey("status.fabriccolonies.farming");
                BlockPos stand = findSafeFarmStandSpot(world, hutPos, waterSpot);
                if (!moveCloseEnough(colonist, stand, 36.0)) return 12;
                if (freeMode || colonist.consumeFromBackpack(Items.TORCH, 1)) {
                    world.setBlock(waterSpot, Blocks.TORCH.defaultBlockState(), Block.UPDATE_ALL);
                    colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                    world.playSound(null, waterSpot, Blocks.OAK_PLANKS.defaultBlockState().getSounds(world).placeSound().orElseThrow().value(), SoundSource.BLOCKS, 0.5f, 1.0f);
                }
                return 14;
            }
        }
        if (soilToPlant != null) {
            if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_SEED_OR_CROP, 16, "supply.fabriccolonies.seeds", freeMode)) {
                return 25;
            }
            colonist.setActivityKey("status.fabriccolonies.farming");
            BlockPos stand = findSafeFarmStandSpot(world, hutPos, soilToPlant);
            if (!moveCloseEnough(colonist, stand, 16.0)) return 14;
            if (!colonist.ensureAndUseTool(IS_HOE, true, freeMode)) return 20;

            BlockPos belowPos = soilToPlant.below();
            if (!world.getBlockState(belowPos).is(Blocks.FARMLAND)) {
                world.setBlock(belowPos, Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7), Block.UPDATE_ALL);
            }
            Block cropChoice;
            if (freeMode) {
                int stripe = Math.floorMod(soilToPlant.getX() - hutPos.getX(), 3);
                cropChoice = switch (stripe) { case 0 -> Blocks.WHEAT; case 1 -> Blocks.CARROTS; default -> Blocks.POTATOES; };
            } else {
                ItemStack seed = colonist.consumeOneMatchingFromBackpack(IS_SEED_OR_CROP);
                if (seed.isEmpty()) return 20;
                cropChoice = cropBlockForSeed(seed.getItem());
            }
            world.setBlock(soilToPlant, cropChoice.defaultBlockState(), Block.UPDATE_ALL);
            colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
            world.playSound(null, soilToPlant, SoundEvents.HOE_TILL.value(), SoundSource.BLOCKS, 0.5f, 1.0f);
            return 16;
        }

        if (colonist.hasLootToDeposit(st -> IS_HOE.test(st) || IS_SEED_OR_CROP.test(st) || IS_DIRT.test(st) || IS_WATER_BUCKET.test(st) || IS_TORCH.test(st))) {
            returningToDeposit = true;
            return 10;
        }

        colonist.setActivityKey("status.fabriccolonies.idle");
        BlockPos idleFront = hutPos.relative(hutFacing, 4);
        if (colonist.blockPosition().distSqr(idleFront) > 16.0) {
            walkCarefully(world, manager, colony, idleFront, 0.85, false);
        }
        return ColonyConfig.get().workerActionIntervalTicks;
    }

    /** Finds a walkable solid tile adjacent to targetPos (or towards hutPos) so Farmer never tries to stand on mid-air or water! */
    private static BlockPos findSafeFarmStandSpot(ServerLevel world, BlockPos hutPos, BlockPos targetPos) {
        if (world.getBlockState(targetPos.below()).isRedstoneConductor(world, targetPos.below()) && world.getBlockState(targetPos).isAir()) {
            return targetPos;
        }
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        for (int r = 1; r <= 3; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos p = targetPos.offset(dx, 0, dz);
                    if (world.getBlockState(p.below()).isRedstoneConductor(world, p.below())
                            && world.getBlockState(p).isAir() && world.getBlockState(p.above()).isAir()) {
                        double score = p.distSqr(targetPos) + p.distSqr(hutPos) * 0.1;
                        if (score < bestScore) { bestScore = score; best = p; }
                    }
                }
            }
            if (best != null) return best;
        }
        return hutPos;
    }

    private static ItemStack getOrPull(ServerLevel world, ColonyData colony, BlockPos hutPos, Predicate<ItemStack> pred, int count) {
        HutBlockEntity be = getHutBe(world, hutPos);
        if (be != null) {
            ItemStack s = be.extractMatching(pred, count);
            if (!s.isEmpty()) return s;
        }
        for (HutRecord wh : colony.getHutsByType(HutType.WAREHOUSE)) {
            HutBlockEntity whBe = getHutBe(world, wh.getPos());
            if (whBe != null) {
                ItemStack s = whBe.extractMatching(pred, count);
                if (!s.isEmpty()) return s;
            }
        }
        return ItemStack.EMPTY;
    }

    /** Backward-compatible 6-arg overload used by external addons (e.g. MCA Origins Colonies). */
    public static int runSmartFarmerStep(ServerLevel world, Mob worker, BlockPos hutPos,
                                         int hutLevel, int bonusYield, Runnable onHarvestXp) {
        Direction facing = Direction.SOUTH;
        ColonyData colony = ColonyManager.get(world).findColonyAt(hutPos);
        if (colony != null) {
            HutRecord rec = colony.getHut(hutPos);
            if (rec != null) facing = rec.getFacing();
        }
        int radius = 5 + hutLevel;
        HutBlockEntity hutBe = getHutBe(world, hutPos);
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (Math.abs(dx) <= 3 && Math.abs(dz) <= 3) continue;
                BlockPos pos = hutPos.offset(dx, 0, dz);
                BlockState state = world.getBlockState(pos);
                if (state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state)) {
                    if (!moveCloseEnough(worker, pos, 10.0)) return 14;
                    Block cropBlock = state.getBlock();
                    world.setBlock(pos, cropBlock.defaultBlockState(), Block.UPDATE_ALL);
                    worker.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                    if (hutBe != null) hutBe.insertStack(new ItemStack(cropYieldItem(cropBlock), 1 + hutLevel / 2 + bonusYield));
                    if (onHarvestXp != null) onHarvestXp.run();
                    return 22;
                }
            }
        }
        BlockPos idleFront = hutPos.relative(facing, 4);
        if (worker.blockPosition().distSqr(idleFront) > 16.0) {
            worker.getNavigation().moveTo(idleFront.getX() + 0.5, idleFront.getY(), idleFront.getZ() + 0.5, 0.85);
        }
        return ColonyConfig.get().workerActionIntervalTicks;
    }

    // ==================== COOK (Real Village Bakery — NEVER Vaporizes Cooked Food!) ====================
    private void tickCook(ServerLevel world, ColonyManager manager, ColonyData colony, BlockPos hutPos,
                          Direction hutFacing, int hutLevel, boolean freeMode) {
        HutBlockEntity cookBe = getHutBe(world, hutPos);
        if (cookBe == null) { workTickCooldown = 40; return; }

        boolean cookedSomething = false;
        List<HutBlockEntity> sources = new ArrayList<>();
        sources.add(cookBe);
        // If colony has no active Courier yet, Cook can also check Farmer/Warehouse/Fisherman/Herder directly
        if (!colony.hasActiveHut(HutType.WAREHOUSE)) {
            for (HutRecord h : colony.getHuts().values()) {
                HutType t = h.getType();
                if (t == HutType.WAREHOUSE || t == HutType.FARMER || t == HutType.FISHERMAN || t == HutType.HERDER) {
                    HutBlockEntity be = getHutBe(world, h.getPos());
                    if (be != null) sources.add(be);
                }
            }
        }

        outer:
        for (HutBlockEntity src : sources) {
            for (Map.Entry<Item, Item> recipe : COOKING_RECIPES.entrySet()) {
                int needed = (recipe.getKey() == Items.WHEAT) ? 2 : 1;
                // Keep at least 8 potatoes in Farmer's Hut so Farmer always has seed potatoes to replant!
                int minReserve = (src != cookBe && recipe.getKey() == Items.POTATO) ? 8 : 0;
                if (src.countItem(recipe.getKey()) >= needed + minReserve) {
                    if (colonist.blockPosition().distSqr(hutPos) > 25.0) {
                        colonist.setActivityKey("status.fabriccolonies.cooking");
                        walkCarefully(world, manager, colony, hutPos.relative(hutFacing, 2), 1.0, true);
                        workTickCooldown = 14;
                        return;
                    }
                    markReachedTarget(manager, colony);
                    src.consumeItem(recipe.getKey(), needed);
                    // Store ALL freshly cooked meals in Cook's Hut chest for Courier to distribute to all Colony Huts!
                    cookBe.insertStack(new ItemStack(recipe.getValue(), 1 + hutLevel / 3));
                    cookedSomething = true;
                    break outer;
                }
            }
        }

        if (!cookedSomething && freeMode && cookBe.countItem(Items.BREAD) < 32) {
            cookBe.insertStack(new ItemStack(Items.BREAD, 2));
            cookedSomething = true;
        }

        if (cookedSomething) {
            markRequestResolved(manager, colony, "supply.fabriccolonies.raw_food");
            colonist.setActivityKey("status.fabriccolonies.cooking");
            colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
            world.playSound(null, hutPos, SoundEvents.SMOKER_SMOKE, SoundSource.BLOCKS, 0.55f, 1.0f);
            world.sendParticles(ParticleTypes.SMOKE, hutPos.getX() + 0.5, hutPos.getY() + 1.2, hutPos.getZ() + 0.5, 5, 0.3, 0.3, 0.3, 0.02);
            colonist.addSkillXp(4);
        } else if (!freeMode) {
            waitAtTownHallWithRequest(world, manager, colony, "supply.fabriccolonies.raw_food");
            return;
        }

        int baseCd = Math.max(25, 55 - hutLevel * 6);
        workTickCooldown = Math.max(16, Math.round(baseCd * ColonyIntegrationApi.getWorkSpeedMultiplier(colonist, ColonistJob.COOK)));
    }

    // ==================== HERDER (Builds Pasture Fence+Gate + Shears Wool + Axe Culling + Per-Species Keep Limits!) ====================
    private void tickHerder(ServerLevel world, ColonyManager manager, ColonyData colony, BlockPos hutPos,
                            Direction hutFacing, int hutLevel, boolean freeMode) {
        Predicate<ItemStack> keepItems = st -> IS_SHEARS.test(st) || IS_AXE.test(st) || IS_ANIMAL_FEED.test(st) || IS_FENCE_MATERIAL.test(st);
        // Immediately resolve tool requests if Herder already carries them or they're waiting in her Hut chest!
        HutBlockEntity herderHut = getHutBe(world, hutPos);
        if (freeMode || colonist.hasInBackpack(IS_SHEARS) || hasMatchingInChest(herderHut, IS_SHEARS)) {
            markRequestResolved(manager, colony, "supply.fabriccolonies.shears");
        }
        if (freeMode || colonist.hasInBackpack(IS_AXE) || hasMatchingInChest(herderHut, IS_AXE)) {
            markRequestResolved(manager, colony, "supply.fabriccolonies.axe");
        }
        if (handleDepositIfFull(world, manager, colony, hutPos, hutFacing, keepItems)) return;

        // Use assigned Pasture Zone (#1, #2...) if available, otherwise auto-pick first Pasture Zone, else behind Herder's Hut
        WorkZone pasture = colonist.getAssignedZoneId() > 0 ? colony.getWorkZoneById(colonist.getAssignedZoneId()) : null;
        if (pasture != null && !pasture.isPasture()) pasture = null;
        if (pasture == null) {
            List<WorkZone> pastures = colony.getWorkZonesByKind(WorkZone.KIND_PASTURE);
            if (!pastures.isEmpty()) {
                pasture = pastures.get(0);
                colonist.setAssignedZoneId(pasture.getId());
                manager.setDirty();
            }
        }

        BlockPos penCenter = pasture != null ? pasture.getCenter() : hutPos.relative(hutFacing.getOpposite(), 6);
        BlockPos penGround = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, penCenter);
        int penRadius = pasture != null ? pasture.getRadius() : 6;

        // Phase 0 + Phase 1: If a Pasture Zone is marked, FIRST lay lush Grass inside + 1-block Dirt safety rim outside
        // (so Herder NEVER falls off cliffs when fencing!), THEN build the Fence + Gate perimeter!
        if (pasture != null) {
            int floorY = penCenter.getY() - 1;
            int outerR = penRadius + 1;

            // Phase 0: Level & floor the Pasture (Grass inside ±penRadius, Dirt safety rim at ±(penRadius+1)), closest-to-center first!
            List<int[]> floorCoords = new ArrayList<>();
            for (int dx = -outerR; dx <= outerR; dx++) {
                for (int dz = -outerR; dz <= outerR; dz++) {
                    floorCoords.add(new int[]{dx, dz});
                }
            }
            floorCoords.sort(Comparator.comparingInt(a -> a[0] * a[0] + a[1] * a[1]));

            BlockPos bumpToClear = null;
            BlockPos floorToFill = null;
            boolean floorIsInside = true;

            for (int[] off : floorCoords) {
                int dx = off[0], dz = off[1];
                BlockPos floorPos = new BlockPos(penCenter.getX() + dx, floorY, penCenter.getZ() + dz);
                if (isInsideAnyHutFootprint(colony, floorPos)) continue;
                boolean inside = (Math.abs(dx) <= penRadius && Math.abs(dz) <= penRadius);

                // Clear low bumps / foliage sitting on top of the floor so fence & animals have flat ground
                if (bumpToClear == null) {
                    for (int dy = 2; dy >= 1; dy--) {
                        BlockPos above = floorPos.above(dy);
                        BlockState as = world.getBlockState(above);
                        if (as.is(BlockTags.FENCES) || as.is(BlockTags.FENCE_GATES)) continue;
                        if (isClearableFoliage(as) || isTerraformableSoil(as)) {
                            bumpToClear = above;
                            break;
                        }
                    }
                }

                if (floorToFill == null) {
                    BlockState fs = world.getBlockState(floorPos);
                    if (inside) {
                        if (!fs.is(Blocks.GRASS_BLOCK)) {
                            floorToFill = floorPos;
                            floorIsInside = true;
                        }
                    } else {
                        // Outer 1-block safety rim: ensure solid Dirt/Grass so Herder never falls off a cliff edge!
                        if (fs.isAir() || !fs.getFluidState().isEmpty() || isClearableFoliage(fs)) {
                            floorToFill = floorPos;
                            floorIsInside = false;
                        }
                    }
                }
                if (bumpToClear != null && floorToFill != null) break;
            }

            if (bumpToClear != null) {
                colonist.setActivityKey("status.fabriccolonies.fencing");
                BlockPos stand = findSafeFarmStandSpot(world, penCenter, bumpToClear);
                if (colonist.blockPosition().distSqr(stand) > 36.0) {
                    walkCarefully(world, manager, colony, stand, 1.05, true);
                    workTickCooldown = 12;
                    return;
                }
                markReachedTarget(manager, colony);
                BlockState oldSt = world.getBlockState(bumpToClear);
                Item dug = oldSt.getBlock().asItem();
                world.setBlock(bumpToClear, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                world.playSound(null, bumpToClear, oldSt.getSounds(world).breakSound().orElse(Blocks.STONE.defaultBlockState().getSounds(world).breakSound().orElseThrow()).value(), SoundSource.BLOCKS, 0.55f, 1.0f);
                if (dug != Items.AIR && !isClearableFoliage(oldSt)) {
                    colonist.addToBackpack(new ItemStack(dug == Items.GRASS_BLOCK ? Items.DIRT : dug, 1));
                }
                workTickCooldown = 8;
                return;
            }

            if (floorToFill != null) {
                BlockState curSt = world.getBlockState(floorToFill);
                boolean freeGrassConvert = floorIsInside && curSt.is(Blocks.DIRT);
                if (!freeMode && !freeGrassConvert) {
                    if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_DIRT, 32, "supply.fabriccolonies.dirt", false)) {
                        return;
                    }
                }
                colonist.setActivityKey("status.fabriccolonies.fencing");
                BlockPos stand = findSafeFarmStandSpot(world, penCenter, floorToFill.above());
                if (colonist.blockPosition().distSqr(stand) > 36.0) {
                    walkCarefully(world, manager, colony, stand, 1.05, true);
                    workTickCooldown = 12;
                    return;
                }
                markReachedTarget(manager, colony);
                if (freeMode || freeGrassConvert || !colonist.consumeOneMatchingFromBackpack(IS_DIRT).isEmpty()) {
                    Block placeBlock = floorIsInside ? Blocks.GRASS_BLOCK : Blocks.DIRT;
                    world.setBlock(floorToFill, placeBlock.defaultBlockState(), Block.UPDATE_ALL);
                    if (!world.getBlockState(floorToFill.above()).getFluidState().isEmpty()) {
                        world.setBlock(floorToFill.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    }
                    colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                    world.playSound(null, floorToFill, Blocks.GRASS_BLOCK.defaultBlockState().getSounds(world).placeSound().orElseThrow().value(), SoundSource.BLOCKS, 0.55f, 1.0f);
                }
                workTickCooldown = 8;
                return;
            }

            // Phase 1: Build Perimeter Fence + Gate right on top of the flat grass edge (floorY + 1)!
            BlockPos fenceSpot = null;
            boolean isGateSpot = false;
            for (int[] off : HutRecord.buildSquarePerimeter(penRadius)) {
                int dx = off[0], dz = off[1];
                BlockPos pos = new BlockPos(penCenter.getX() + dx, floorY + 1, penCenter.getZ() + dz);
                if (isInsideAnyHutFootprint(colony, pos)) continue;
                BlockState at = world.getBlockState(pos);
                if (at.is(BlockTags.FENCES) || at.is(BlockTags.FENCE_GATES) || at.is(BlockTags.WALLS)) {
                    continue;
                }
                if (at.isAir() || isClearableFoliage(at)) {
                    fenceSpot = pos;
                    isGateSpot = (dx == 0 && dz == penRadius);
                    break;
                }
            }
            if (fenceSpot != null) {
                if (!freeMode && !hasFenceOrCraftableWood(colonist)) {
                    if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_FENCE_MATERIAL, 16, "supply.fabriccolonies.fences", false)) {
                        return;
                    }
                }
                colonist.setActivityKey("status.fabriccolonies.fencing");
                BlockPos stand = findSafeFarmStandSpot(world, penCenter, fenceSpot);
                if (colonist.blockPosition().distSqr(stand) > 36.0) {
                    walkCarefully(world, manager, colony, stand, 1.05, true);
                    workTickCooldown = 12;
                    return;
                }
                markReachedTarget(manager, colony);
                if (freeMode || consumeOrCraftFence(colonist)) {
                    if (isClearableFoliage(world.getBlockState(fenceSpot))) world.destroyBlock(fenceSpot, false);
                    BlockState place = isGateSpot ? Blocks.OAK_FENCE_GATE.defaultBlockState() : Blocks.OAK_FENCE.defaultBlockState();
                    world.setBlock(fenceSpot, place, Block.UPDATE_ALL);
                    colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                    world.playSound(null, fenceSpot, Blocks.OAK_PLANKS.defaultBlockState().getSounds(world).placeSound().orElseThrow().value(), SoundSource.BLOCKS, 0.55f, 1.0f);
                }
                workTickCooldown = 10;
                return;
            }
            markRequestResolved(manager, colony, "supply.fabriccolonies.fences");
        }

        AABB searchBox = new AABB(penGround).inflate(penRadius, 5.0, penRadius);
        List<Animal> allAnimals = world.getEntitiesOfClass(Animal.class, searchBox,
                a -> a.isAlive() && (a instanceof Sheep || a instanceof Cow || a instanceof Chicken || a instanceof Pig));

        if (freeMode && allAnimals.size() < Math.min(8, 4 + hutLevel) && world.getRandom().nextFloat() < 0.35f) {
            EntityType<? extends Animal> type = switch (allAnimals.size() % 4) {
                case 0 -> EntityTypes.SHEEP; case 1 -> EntityTypes.COW; case 2 -> EntityTypes.CHICKEN; default -> EntityTypes.PIG;
            };
            Animal spawned = type.create(world, EntitySpawnReason.BREEDING);
            if (spawned != null) {
                spawned.snapTo(penGround.getX() + 0.5, penGround.getY(), penGround.getZ() + 0.5, world.getRandom().nextFloat() * 360f, 0f);
                world.addFreshEntity(spawned);
                allAnimals.add(spawned);
            }
        }

        if (allAnimals.isEmpty()) {
            if (!freeMode) { waitAtTownHallWithRequest(world, manager, colony, "supply.fabriccolonies.animals"); return; }
            colonist.setActivityKey("status.fabriccolonies.idle");
            workTickCooldown = 50;
            return;
        }
        markRequestResolved(manager, colony, "supply.fabriccolonies.animals");

        // Read player-configured keep limits per species from the Pasture Zone (default 2 each; customizable in Herder GUI!)
        int keepCows = pasture != null ? pasture.getKeepCows() : 2;
        int keepSheep = pasture != null ? pasture.getKeepSheep() : 2;
        int keepPigs = pasture != null ? pasture.getKeepPigs() : 2;
        int keepChickens = pasture != null ? pasture.getKeepChickens() : 2;

        List<Sheep> adultSheep = new ArrayList<>();
        List<Cow> adultCows = new ArrayList<>();
        List<Pig> adultPigs = new ArrayList<>();
        List<Chicken> adultChickens = new ArrayList<>();
        int babySheep = 0, babyCows = 0, babyPigs = 0, babyChickens = 0;
        for (Animal a : allAnimals) {
            if (a instanceof Sheep s) { if (s.isBaby()) babySheep++; else adultSheep.add(s); }
            else if (a instanceof Cow c) { if (c.isBaby()) babyCows++; else adultCows.add(c); }
            else if (a instanceof Pig p) { if (p.isBaby()) babyPigs++; else adultPigs.add(p); }
            else if (a instanceof Chicken ch) { if (ch.isBaby()) babyChickens++; else adultChickens.add(ch); }
        }

        // Priority 1: SHEAR un-sheared adult Sheep FIRST so wool is ALWAYS harvested before culling or breeding!
        Sheep unsheared = null;
        for (Sheep s : adultSheep) {
            if (!s.isSheared()) { unsheared = s; break; }
        }
        if (unsheared != null) {
            if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_SHEARS, 1, "supply.fabriccolonies.shears", freeMode)) {
                return;
            }
            colonist.setActivityKey("status.fabriccolonies.herding");
            if (colonist.blockPosition().distSqr(unsheared.blockPosition()) > 25.0) {
                walkCarefully(world, manager, colony, unsheared.blockPosition(), 1.0, true);
                workTickCooldown = 14;
                return;
            }
            markReachedTarget(manager, colony);
            if (!colonist.ensureAndUseTool(IS_SHEARS, true, freeMode)) return;
            unsheared.setSheared(true);
            colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
            colonist.getLookControl().setLookAt(unsheared);
            world.playSound(null, unsheared.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.NEUTRAL, 0.6f, 1.0f);
            colonist.addToBackpack(new ItemStack(Items.WOOL.white(), 2 + ColonyIntegrationApi.getBonusYield(world, colonist, ColonistJob.HERDER)));
            colonist.addSkillXp(4);
            workTickCooldown = 28;
            return;
        }

        // Priority 2: SAFE SURPLUS CULLING (REQUIRES AXE!) — whenever a species has STRICTLY MORE adults than its configured keep limit
        // (e.g. keep=2 & 3 adults -> cull nearest 1 adult; keep=6 & 7 adults -> cull nearest 1; NEVER harms babies!)
        Animal cullTarget = null;
        if (keepCows > 0 && adultCows.size() > keepCows) cullTarget = pickNearest(adultCows, colonist);
        else if (keepSheep > 0 && adultSheep.size() > keepSheep) cullTarget = pickNearest(adultSheep, colonist);
        else if (keepPigs > 0 && adultPigs.size() > keepPigs) cullTarget = pickNearest(adultPigs, colonist);
        else if (keepChickens > 0 && adultChickens.size() > keepChickens) cullTarget = pickNearest(adultChickens, colonist);

        if (cullTarget != null) {
            if (!ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, IS_AXE, 1, "supply.fabriccolonies.axe", freeMode)) {
                return;
            }
            colonist.setActivityKey("status.fabriccolonies.herding");
            if (colonist.blockPosition().distSqr(cullTarget.blockPosition()) > 25.0) {
                walkCarefully(world, manager, colony, cullTarget.blockPosition(), 1.05, true);
                workTickCooldown = 12;
                return;
            }
            markReachedTarget(manager, colony);
            if (!colonist.ensureAndUseTool(IS_AXE, true, freeMode)) return;
            colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
            colonist.getLookControl().setLookAt(cullTarget);
            int bonus = ColonyIntegrationApi.getBonusYield(world, colonist, ColonistJob.HERDER);
            if (cullTarget instanceof Cow) {
                colonist.addToBackpack(new ItemStack(Items.BEEF, 2 + bonus));
                colonist.addToBackpack(new ItemStack(Items.LEATHER, 1));
            } else if (cullTarget instanceof Sheep) {
                colonist.addToBackpack(new ItemStack(Items.MUTTON, 2 + bonus));
                colonist.addToBackpack(new ItemStack(Items.WOOL.white(), 1));
            } else if (cullTarget instanceof Pig) {
                colonist.addToBackpack(new ItemStack(Items.PORKCHOP, 2 + bonus));
            } else if (cullTarget instanceof Chicken) {
                colonist.addToBackpack(new ItemStack(Items.CHICKEN, 1 + bonus));
                colonist.addToBackpack(new ItemStack(Items.FEATHER, 1));
            }
            world.sendParticles(ParticleTypes.CLOUD, cullTarget.getX(), cullTarget.getY() + 0.6, cullTarget.getZ(), 6, 0.3, 0.3, 0.3, 0.03);
            world.playSound(null, cullTarget.blockPosition(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.NEUTRAL, 0.5f, 1.0f);
            cullTarget.discard();
            colonist.addSkillXp(6);
            workTickCooldown = Math.max(25, 55 - hutLevel * 5);
            return;
        }

        // Priority 3: BREED any species with >= 2 adults & adults <= keep limit (so when baby grows -> adults == keep+1 -> culls 1!)
        Animal breedTarget = null;
        Predicate<ItemStack> neededFeed = null;
        if (keepCows >= 2 && adultCows.size() >= 2 && adultCows.size() <= keepCows && babyCows < Math.max(1, keepCows / 2 + 1)) {
            breedTarget = pickNearest(adultCows, colonist); neededFeed = st -> st.is(Items.WHEAT);
        } else if (keepSheep >= 2 && adultSheep.size() >= 2 && adultSheep.size() <= keepSheep && babySheep < Math.max(1, keepSheep / 2 + 1)) {
            breedTarget = pickNearest(adultSheep, colonist); neededFeed = st -> st.is(Items.WHEAT);
        } else if (keepPigs >= 2 && adultPigs.size() >= 2 && adultPigs.size() <= keepPigs && babyPigs < Math.max(1, keepPigs / 2 + 1)) {
            breedTarget = pickNearest(adultPigs, colonist); neededFeed = st -> st.is(Items.CARROT) || st.is(Items.POTATO);
        } else if (keepChickens >= 2 && adultChickens.size() >= 2 && adultChickens.size() <= keepChickens && babyChickens < Math.max(1, keepChickens / 2 + 1)) {
            breedTarget = pickNearest(adultChickens, colonist); neededFeed = st -> st.is(Items.WHEAT_SEEDS);
        }

        if (breedTarget != null && (freeMode || colonist.countInBackpack(neededFeed) >= 2
                || ensureSupplyInBackpack(world, manager, colony, hutPos, hutFacing, neededFeed, 8, "supply.fabriccolonies.animal_feed", false))) {
            colonist.setActivityKey("status.fabriccolonies.herding");
            if (colonist.blockPosition().distSqr(breedTarget.blockPosition()) > 25.0) {
                walkCarefully(world, manager, colony, breedTarget.blockPosition(), 1.0, true);
                workTickCooldown = 14;
                return;
            }
            markReachedTarget(manager, colony);
            if (freeMode || (!colonist.consumeOneMatchingFromBackpack(neededFeed).isEmpty()
                    && !colonist.consumeOneMatchingFromBackpack(neededFeed).isEmpty())) {
                EntityType<?> babyType = breedTarget.getType();
                Entity created = babyType.create(world, EntitySpawnReason.BREEDING);
                if (created instanceof Animal baby) {
                    baby.setBaby(true);
                    baby.snapTo(breedTarget.getX(), breedTarget.getY(), breedTarget.getZ(), world.getRandom().nextFloat() * 360f, 0f);
                    world.addFreshEntity(baby);
                }
                colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                world.sendParticles(ParticleTypes.HEART, breedTarget.getX(), breedTarget.getY() + 1.0, breedTarget.getZ(), 8, 0.4, 0.4, 0.4, 0.03);
                world.playSound(null, breedTarget.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.NEUTRAL, 0.5f, 1.2f);
                colonist.addSkillXp(5);
            }
            workTickCooldown = 50;
            return;
        }

        // Priority 4: Collect Chicken Eggs & regularly deposit collected wool/meat/leather/eggs!
        if (!adultChickens.isEmpty() && world.getRandom().nextFloat() < 0.35f) {
            Chicken ch = adultChickens.get(world.getRandom().nextInt(adultChickens.size()));
            colonist.setActivityKey("status.fabriccolonies.herding");
            if (colonist.blockPosition().distSqr(ch.blockPosition()) > 25.0) {
                walkCarefully(world, manager, colony, ch.blockPosition(), 0.95, true);
                workTickCooldown = 16;
                return;
            }
            markReachedTarget(manager, colony);
            colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
            colonist.addToBackpack(new ItemStack(Items.EGG, 1));
            colonist.addSkillXp(2);
            workTickCooldown = 60;
            return;
        }

        if (colonist.hasLootToDeposit(keepItems)) {
            returningToDeposit = true;
            workTickCooldown = 10;
            return;
        }
        colonist.setActivityKey("status.fabriccolonies.idle");
        moveNearIfFar(penGround, 25.0, 0.85);
        workTickCooldown = 50;
    }

    private static <T extends Animal> T pickNearest(List<T> list, ColonistEntity ref) {
        T best = list.get(0);
        double bestDist = best.distanceToSqr(ref);
        for (int i = 1; i < list.size(); i++) {
            double d = list.get(i).distanceToSqr(ref);
            if (d < bestDist) { bestDist = d; best = list.get(i); }
        }
        return best;
    }

    private static boolean hasFenceOrCraftableWood(ColonistEntity c) {
        return c.hasInBackpack(st -> st.is(ItemTags.WOODEN_FENCES) || st.is(ItemTags.WOODEN_FENCES))
                || c.countInBackpack(IS_PLANKS) + c.countInBackpack(IS_LOGS) * 4 >= 2;
    }

    private static boolean consumeOrCraftFence(ColonistEntity c) {
        if (!c.consumeOneMatchingFromBackpack(st -> st.is(ItemTags.WOODEN_FENCES) || st.is(ItemTags.WOODEN_FENCES)).isEmpty()) {
            return true;
        }
        if (c.countInBackpack(IS_PLANKS) + c.countInBackpack(IS_LOGS) * 4 < 2) return false;
        while (c.countInBackpack(IS_PLANKS) < 5 && c.hasInBackpack(IS_LOGS)) {
            c.consumeOneMatchingFromBackpack(IS_LOGS);
            c.addToBackpack(new ItemStack(Items.OAK_PLANKS, 4));
        }
        int take = Math.min(5, c.countInBackpack(IS_PLANKS));
        if (take < 2) return false;
        for (int i = 0; i < take; i++) c.consumeOneMatchingFromBackpack(IS_PLANKS);
        if (take >= 5) c.addToBackpack(new ItemStack(Items.OAK_FENCE, 2)); // 5 planks -> 3 fences (use 1, keep 2!)
        return true;
    }

    // ==================== SMART DEMAND-DRIVEN BLACKSMITH (Crafts Tools & Torches for Open Colony Requests!) ====================
    private void tickBlacksmith(ServerLevel world, ColonyManager manager, ColonyData colony, BlockPos hutPos, Direction hutFacing, int hutLevel) {
        HutBlockEntity smithBe = getHutBe(world, hutPos);
        if (smithBe == null) { workTickCooldown = 40; return; }

        BlockPos station = hutPos.relative(hutFacing, 2);
        if (colonist.blockPosition().distSqr(hutPos) > 25.0) {
            colonist.setActivityKey("status.fabriccolonies.forging");
            walkCarefully(world, manager, colony, station, 1.0, true);
            workTickCooldown = 14;
            return;
        }
        markReachedTarget(manager, colony);

        // Collect all raw supply sources: Blacksmith's own chest, Postboxes, Warehouse, Miner, Lumberjack, Guard Tower
        List<HutBlockEntity> sources = new ArrayList<>();
        sources.add(smithBe);
        for (HutRecord h : colony.getHuts().values()) {
            HutType t = h.getType();
            if (t == HutType.WAREHOUSE || t == HutType.MINER || t == HutType.LUMBERJACK || t == HutType.GUARD_TOWER || t == HutType.TOWN_HALL) {
                HutBlockEntity be = getHutBe(world, h.getPos());
                if (be != null && !sources.contains(be)) sources.add(be);
            }
        }
        List<PostboxBlockEntity> postboxes = new ArrayList<>();
        for (BlockPos pbPos : colony.getPostboxPositions()) {
            PostboxBlockEntity pb = getPostboxBe(world, pbPos);
            if (pb != null) postboxes.add(pb);
        }

        boolean worked = false;
        String missingSmithDetail = null;

        // Priority 1: Fulfill OPEN Town Hall tool & torch requests so Courier can deliver them to the requesting worker!
        for (ColonyRequest req : colony.getRequests()) {
            if (req.isResolved()) continue;
            String k = req.getRequestKey();
            if ("supply.fabriccolonies.fishing_rod".equals(k)) {
                if (hasMatchingInChest(smithBe, IS_FISHING_ROD)) continue;
                if (countAcross(sources, postboxes, st -> st.is(Items.STRING)) >= 2
                        && countStickEquivalent(sources, postboxes) >= 3) {
                    consumeAcross(sources, postboxes, st -> st.is(Items.STRING), 2);
                    consumeStickEquivalent(sources, postboxes, smithBe, 3);
                    smithBe.insertStack(new ItemStack(Items.FISHING_ROD, 1));
                    worked = true; break;
                } else if (missingSmithDetail == null) {
                    missingSmithDetail = "items:minecraft:string=2;minecraft:oak_log=1";
                }
            } else if ("supply.fabriccolonies.axe".equals(k)) {
                if (hasMatchingInChest(smithBe, IS_AXE)) continue;
                if (countAcross(sources, postboxes, st -> st.is(Items.IRON_INGOT)) >= 3
                        && countStickEquivalent(sources, postboxes) >= 2) {
                    consumeAcross(sources, postboxes, st -> st.is(Items.IRON_INGOT), 3);
                    consumeStickEquivalent(sources, postboxes, smithBe, 2);
                    smithBe.insertStack(new ItemStack(Items.IRON_AXE, 1));
                    worked = true; break;
                } else if (countAcross(sources, postboxes, st -> st.is(Items.COBBLESTONE)) >= 3
                        && countStickEquivalent(sources, postboxes) >= 2) {
                    consumeAcross(sources, postboxes, st -> st.is(Items.COBBLESTONE), 3);
                    consumeStickEquivalent(sources, postboxes, smithBe, 2);
                    smithBe.insertStack(new ItemStack(Items.STONE_AXE, 1));
                    worked = true; break;
                } else if (missingSmithDetail == null) {
                    missingSmithDetail = "items:minecraft:iron_ingot=3;minecraft:oak_log=1";
                }
            } else if ("supply.fabriccolonies.pickaxe".equals(k)) {
                if (hasMatchingInChest(smithBe, IS_PICKAXE)) continue;
                if (countAcross(sources, postboxes, st -> st.is(Items.IRON_INGOT)) >= 3
                        && countStickEquivalent(sources, postboxes) >= 2) {
                    consumeAcross(sources, postboxes, st -> st.is(Items.IRON_INGOT), 3);
                    consumeStickEquivalent(sources, postboxes, smithBe, 2);
                    smithBe.insertStack(new ItemStack(Items.IRON_PICKAXE, 1));
                    worked = true; break;
                } else if (countAcross(sources, postboxes, st -> st.is(Items.COBBLESTONE)) >= 3
                        && countStickEquivalent(sources, postboxes) >= 2) {
                    consumeAcross(sources, postboxes, st -> st.is(Items.COBBLESTONE), 3);
                    consumeStickEquivalent(sources, postboxes, smithBe, 2);
                    smithBe.insertStack(new ItemStack(Items.STONE_PICKAXE, 1));
                    worked = true; break;
                } else if (missingSmithDetail == null) {
                    missingSmithDetail = "items:minecraft:iron_ingot=3;minecraft:oak_log=1";
                }
            } else if ("supply.fabriccolonies.hoe".equals(k)) {
                if (hasMatchingInChest(smithBe, IS_HOE)) continue;
                if (countAcross(sources, postboxes, st -> st.is(Items.IRON_INGOT)) >= 2
                        && countStickEquivalent(sources, postboxes) >= 2) {
                    consumeAcross(sources, postboxes, st -> st.is(Items.IRON_INGOT), 2);
                    consumeStickEquivalent(sources, postboxes, smithBe, 2);
                    smithBe.insertStack(new ItemStack(Items.IRON_HOE, 1));
                    worked = true; break;
                } else if (countAcross(sources, postboxes, st -> st.is(Items.COBBLESTONE)) >= 2
                        && countStickEquivalent(sources, postboxes) >= 2) {
                    consumeAcross(sources, postboxes, st -> st.is(Items.COBBLESTONE), 2);
                    consumeStickEquivalent(sources, postboxes, smithBe, 2);
                    smithBe.insertStack(new ItemStack(Items.STONE_HOE, 1));
                    worked = true; break;
                } else if (missingSmithDetail == null) {
                    missingSmithDetail = "items:minecraft:iron_ingot=2;minecraft:oak_log=1";
                }
            } else if ("supply.fabriccolonies.shears".equals(k)) {
                if (hasMatchingInChest(smithBe, IS_SHEARS)) continue;
                if (countAcross(sources, postboxes, st -> st.is(Items.IRON_INGOT)) >= 2) {
                    consumeAcross(sources, postboxes, st -> st.is(Items.IRON_INGOT), 2);
                    smithBe.insertStack(new ItemStack(Items.SHEARS, 1));
                    worked = true; break;
                } else if (missingSmithDetail == null) {
                    missingSmithDetail = "items:minecraft:iron_ingot=2";
                }
            } else if ("supply.fabriccolonies.torches".equals(k)) {
                if (countMatchingInChest(smithBe, IS_TORCH) >= 16) continue;
                Predicate<ItemStack> isCoal = st -> st.is(Items.COAL) || st.is(Items.CHARCOAL);
                if (countAcross(sources, postboxes, isCoal) >= 1
                        && countStickEquivalent(sources, postboxes) >= 1) {
                    consumeAcross(sources, postboxes, isCoal, 1);
                    consumeStickEquivalent(sources, postboxes, smithBe, 1);
                    smithBe.insertStack(new ItemStack(Items.TORCH, 4));
                    worked = true; break;
                } else if (missingSmithDetail == null) {
                    missingSmithDetail = "items:minecraft:coal=4;minecraft:oak_log=2";
                }
            }
        }

        // Priority 2: Smelt Raw Ores into Ingots!
        if (!worked) {
            for (HutBlockEntity src : sources) {
                if (src.countItem(Items.RAW_IRON) >= 1) { src.consumeItem(Items.RAW_IRON, 1); smithBe.insertStack(new ItemStack(Items.IRON_INGOT, 1 + hutLevel / 4)); worked = true; break; }
                if (src.countItem(Items.RAW_GOLD) >= 1) { src.consumeItem(Items.RAW_GOLD, 1); smithBe.insertStack(new ItemStack(Items.GOLD_INGOT, 1)); worked = true; break; }
                if (src.countItem(Items.RAW_COPPER) >= 1) { src.consumeItem(Items.RAW_COPPER, 1); smithBe.insertStack(new ItemStack(Items.COPPER_INGOT, 1)); worked = true; break; }
            }
        }
        // Priority 3: Proactively keep a small reserve of 16 Torches ready if Coal + Wood available
        if (!worked && countMatchingInChest(smithBe, IS_TORCH) < 16) {
            Predicate<ItemStack> isCoal = st -> st.is(Items.COAL) || st.is(Items.CHARCOAL);
            if (countAcross(sources, postboxes, isCoal) >= 1 && countStickEquivalent(sources, postboxes) >= 1) {
                consumeAcross(sources, postboxes, isCoal, 1);
                consumeStickEquivalent(sources, postboxes, smithBe, 1);
                smithBe.insertStack(new ItemStack(Items.TORCH, 4));
                worked = true;
            }
        }

        if (worked) {
            markRequestResolved(manager, colony, "supply.fabriccolonies.smith_materials");
            colonist.setActivityKey("status.fabriccolonies.forging");
            colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
            world.playSound(null, hutPos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.5f, 1.05f);
            world.sendParticles(ParticleTypes.FLAME, hutPos.getX() + 0.5, hutPos.getY() + 1.0, hutPos.getZ() + 0.5, 5, 0.25, 0.25, 0.25, 0.02);
            colonist.addSkillXp(5);
            for (UUID uuid : colony.getColonistUuids()) {
                Entity e = world.getEntity(uuid);
                if (e instanceof ColonistEntity c && c.isAlive()) {
                    HutRecord rec = colony.findHutForWorker(uuid);
                    c.refreshEquipment(rec != null ? Math.max(1, rec.getLevel()) : 1);
                }
            }
        } else if (missingSmithDetail != null && !colony.isFreeBuildMode()) {
            waitAtTownHallWithRequest(world, manager, colony, "supply.fabriccolonies.smith_materials", missingSmithDetail);
            return;
        } else {
            markRequestResolved(manager, colony, "supply.fabriccolonies.smith_materials");
            colonist.setActivityKey("status.fabriccolonies.idle");
        }

        int baseCd = Math.max(20, 50 - hutLevel * 6);
        workTickCooldown = Math.max(14, Math.round(baseCd * ColonyIntegrationApi.getWorkSpeedMultiplier(colonist, ColonistJob.BLACKSMITH)));
    }

    private static int countAcross(List<HutBlockEntity> huts, List<PostboxBlockEntity> postboxes, Predicate<ItemStack> pred) {
        int total = 0;
        for (HutBlockEntity h : huts) total += countMatchingInChest(h, pred);
        for (PostboxBlockEntity pb : postboxes) {
            for (int i = 0; i < pb.getContainerSize(); i++) {
                ItemStack st = pb.getItem(i);
                if (!st.isEmpty() && pred.test(st)) total += st.getCount();
            }
        }
        return total;
    }

    private static boolean consumeAcross(List<HutBlockEntity> huts, List<PostboxBlockEntity> postboxes, Predicate<ItemStack> pred, int needed) {
        if (countAcross(huts, postboxes, pred) < needed) return false;
        int left = needed;
        for (HutBlockEntity h : huts) {
            if (left <= 0) break;
            ItemStack pulled = h.extractMatching(pred, left);
            left -= pulled.getCount();
        }
        for (PostboxBlockEntity pb : postboxes) {
            if (left <= 0) break;
            ItemStack pulled = pb.extractMatching(pred, left);
            left -= pulled.getCount();
        }
        return left <= 0;
    }

    private static int countStickEquivalent(List<HutBlockEntity> huts, List<PostboxBlockEntity> postboxes) {
        return countAcross(huts, postboxes, st -> st.is(Items.STICK))
                + countAcross(huts, postboxes, IS_PLANKS) * 2
                + countAcross(huts, postboxes, IS_LOGS) * 8;
    }

    private static boolean consumeStickEquivalent(List<HutBlockEntity> huts, List<PostboxBlockEntity> postboxes,
                                                  HutBlockEntity remainderChest, int neededSticks) {
        if (countStickEquivalent(huts, postboxes) < neededSticks) return false;
        int left = neededSticks;
        int directSticks = Math.min(left, countAcross(huts, postboxes, st -> st.is(Items.STICK)));
        if (directSticks > 0) {
            consumeAcross(huts, postboxes, st -> st.is(Items.STICK), directSticks);
            left -= directSticks;
        }
        while (left > 0 && countAcross(huts, postboxes, IS_PLANKS) > 0) {
            consumeAcross(huts, postboxes, IS_PLANKS, 1);
            int produced = 2;
            int used = Math.min(left, produced);
            left -= used;
            if (produced > used) remainderChest.insertStack(new ItemStack(Items.STICK, produced - used));
        }
        while (left > 0 && countAcross(huts, postboxes, IS_LOGS) > 0) {
            consumeAcross(huts, postboxes, IS_LOGS, 1);
            int produced = 8;
            int used = Math.min(left, produced);
            left -= used;
            if (produced > used) remainderChest.insertStack(new ItemStack(Items.STICK, produced - used));
        }
        return left <= 0;
    }

    // ==================== COURIER (Postbox-First Request Delivery + Builder Supply Chain + Warehouse Sweep!) ====================
    private void tickCourier(ServerLevel world, ColonyManager manager, ColonyData colony, BlockPos warehousePos, Direction warehouseFacing) {
        HutBlockEntity warehouseBe = getHutBe(world, warehousePos);
        if (warehouseBe == null) { workTickCooldown = 40; return; }

        if (!courierCargo.isEmpty()) {
            BlockPos destHutPos = (courierDeliveryTarget != null && colony.getHut(courierDeliveryTarget) != null)
                    ? courierDeliveryTarget : warehousePos;
            HutRecord destHut = colony.getHut(destHutPos);
            HutBlockEntity destBe = getHutBe(world, destHutPos);
            if (destBe == null) {
                destBe = warehouseBe;
                destHutPos = warehousePos;
            }

            colonist.setActivityKey("status.fabriccolonies.delivering");
            BlockPos destDoor = hutApproachPos(world, colony, destHutPos, warehouseFacing);
            if (colonist.blockPosition().distSqr(destHutPos) > 49.0) {
                if (ColonyIntegrationApi.canTeleportToWork(colonist, destDoor)) teleportColonist(world, destDoor);
                else { walkCarefully(world, manager, colony, destDoor, 1.1, true); workTickCooldown = 14; return; }
            }
            markReachedTarget(manager, colony);
            courierCargo = destBe.insertStack(courierCargo);
            if (courierCargo.isEmpty()) courierDeliveryTarget = null;
            colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
            colonist.addSkillXp(3);
            workTickCooldown = Math.max(10, Math.round(22 * ColonyIntegrationApi.getWorkSpeedMultiplier(colonist, ColonistJob.COURIER)));
            return;
        }

        // Priority 1: Fulfill ANY open Town Hall request (including Builder's exact missing items + every supply request!)
        for (ColonyRequest req : colony.getRequests()) {
            if (req.isResolved()) continue;
            Entity reqEnt = world.getEntity(req.getColonistUuid());
            if (!(reqEnt instanceof ColonistEntity requester) || !requester.isAlive() || requester.getWorkHutPos() == null) continue;
            BlockPos destHutPos = requester.getWorkHutPos();

            if ("request.fabriccolonies.build_materials".equals(req.getRequestKey()) && req.getDetail().startsWith("items:")) {
                String body = req.getDetail().substring("items:".length());
                for (String part : body.split(";")) {
                    int eq = part.indexOf('=');
                    if (eq <= 0) continue;
                    net.minecraft.resources.Identifier itemId = net.minecraft.resources.Identifier.tryParse(part.substring(0, eq));
                    if (itemId == null) continue;
                    Item reqItem = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(itemId);
                    Predicate<ItemStack> itemPred = BuilderCraftHelper.supplyPredicateForRawItem(reqItem);
                    if (tryCourierPickupFromPostboxesOrHuts(world, manager, colony, destHutPos, itemPred, 64, "status.fabriccolonies.supplying_builder", false)) {
                        return;
                    }
                }
                continue;
            }

            Predicate<ItemStack> reqPred = predicateForRequestKey(req.getRequestKey());
            if (reqPred == null) continue;
            if (tryCourierPickupFromPostboxesOrHuts(world, manager, colony, destHutPos, reqPred, 32, "status.fabriccolonies.delivering", true)) {
                return;
            }
        }

        // Priority 1.5: Village Food Pipeline!
        // A) Deliver raw cookable ingredients (Wheat, Potatoes, Raw Meat, Raw Fish) from Farmer/Fisherman/Herder/Postbox -> Cook's Hut!
        List<HutRecord> cooks = colony.getHutsByType(HutType.COOK);
        if (!cooks.isEmpty()) {
            HutRecord cookHut = cooks.get(0);
            HutBlockEntity cookBe = getHutBe(world, cookHut.getPos());
            if (cookBe != null) {
                Predicate<ItemStack> isRawFood = st -> COOKING_RECIPES.containsKey(st.getItem());
                if (countMatchingInChest(cookBe, isRawFood) < 16) {
                    if (tryCourierPickupFromPostboxesOrHuts(world, manager, colony, cookHut.getPos(), isRawFood, 16, "status.fabriccolonies.delivering", true)) {
                        return;
                    }
                }
                // B) Distribute ready-to-eat meals baked by Cook -> every Colony Hut that has < 4 meals!
                if (countMatchingInChest(cookBe, ColonistEntity::isReadyToEatMeal) >= 4) {
                    for (HutRecord destHut : colony.getHuts().values()) {
                        if (destHut.getType() == HutType.COOK || destHut.getType() == HutType.CITIZEN_HOUSE) continue;
                        HutBlockEntity destBe = getHutBe(world, destHut.getPos());
                        if (destBe == null) continue;
                        if (countMatchingInChest(destBe, ColonistEntity::isReadyToEatMeal) < 4) {
                            colonist.setActivityKey("status.fabriccolonies.delivering");
                            BlockPos cookDoor = hutApproachPos(world, colony, cookHut.getPos(), warehouseFacing);
                            if (colonist.blockPosition().distSqr(cookHut.getPos()) > 49.0) {
                                if (ColonyIntegrationApi.canTeleportToWork(colonist, cookDoor)) teleportColonist(world, cookDoor);
                                else { walkCarefully(world, manager, colony, cookDoor, 1.1, true); workTickCooldown = 14; return; }
                            }
                            markReachedTarget(manager, colony);
                            ItemStack meals = cookBe.extractMatching(ColonistEntity::isReadyToEatMeal, 6);
                            if (!meals.isEmpty()) {
                                courierCargo = meals;
                                courierDeliveryTarget = destHut.getPos();
                                colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                                workTickCooldown = 10;
                                return;
                            }
                        }
                    }
                }
            }
        }

        // Priority 2: Auto-supply Builder's Hut for ALL real missing materials (Logs, Cobble, Glass, Coal, Iron, Furniture...)
        // scanning Colony Postboxes FIRST, then Lumberjack / Miner / Blacksmith / Warehouse / Town Hall!
        if (!colony.getBuildQueue().isEmpty() && !colony.isFreeBuildMode()) {
            List<HutRecord> builders = colony.getHutsByType(HutType.BUILDER);
            if (!builders.isEmpty()) {
                HutRecord builderHut = builders.get(0);
                HutBlockEntity builderBe = getHutBe(world, builderHut.getPos());
                if (builderBe != null) {
                    for (BuildOrder order : colony.getBuildQueue()) {
                        HutRecord targetHut = colony.getHut(order.getHutPos());
                        Direction siteFacing = targetHut != null ? targetHut.getFacing() : Direction.SOUTH;
                        ColonyBlueprint bp = BlueprintGenerator.generate(order.getHutType(), order.getTargetLevel(), colony.getTheme(), siteFacing);

                        ColonistEntity assignedBuilder = null;
                        if (order.getAssignedBuilderUuid() != null && world.getEntity(order.getAssignedBuilderUuid()) instanceof ColonistEntity cb && cb.isAlive()) {
                            assignedBuilder = cb;
                        }
                        Map<Item, Integer> missing = BuilderCraftHelper.computeRemainingBaseNeeds(
                                world, order.getHutPos(), bp.getPlacements(), order.getCurrentStep(),
                                assignedBuilder, List.of(builderBe), List.of());

                        for (Map.Entry<Item, Integer> need : missing.entrySet()) {
                            Predicate<ItemStack> needPred = BuilderCraftHelper.supplyPredicateForRawItem(need.getKey());
                            int fetchAmt = Math.min(64, Math.max(8, need.getValue()));
                            if (tryCourierPickupFromPostboxesOrHuts(world, manager, colony, builderHut.getPos(), needPred, fetchAmt, "status.fabriccolonies.supplying_builder", false)) {
                                return;
                            }
                        }
                    }
                }
            }
        }

        // Priority 3: Sweep surplus produced loot from producer huts & Guard Towers into Warehouse (keep tools/torches/supplies!)
        for (HutRecord hut : colony.getHuts().values()) {
            HutType t = hut.getType();
            if (t == HutType.LUMBERJACK || t == HutType.MINER || t == HutType.FARMER
                    || t == HutType.FISHERMAN || t == HutType.COOK || t == HutType.HERDER
                    || t == HutType.BLACKSMITH || t == HutType.GUARD_TOWER) {
                HutBlockEntity producerBe = getHutBe(world, hut.getPos());
                if (producerBe != null && !producerBe.isEmpty()) {
                    ItemStack taken = producerBe.extractMatching(st ->
                            !st.isDamageableItem() && !IS_TORCH.test(st) && !IS_SEED_OR_CROP.test(st)
                                    && !IS_SAPLING.test(st) && !IS_WATER_BUCKET.test(st)
                                    && !ColonistEntity.isReadyToEatMeal(st)
                                    && !(t == HutType.FARMER && IS_DIRT.test(st)), 32);
                    if (taken.isEmpty()) continue;

                    colonist.setActivityKey("status.fabriccolonies.delivering");
                    BlockPos dest = hutApproachPos(world, colony, hut.getPos(), warehouseFacing);
                    if (colonist.blockPosition().distSqr(hut.getPos()) > 49.0) {
                        producerBe.insertStack(taken);
                        if (ColonyIntegrationApi.canTeleportToWork(colonist, dest)) teleportColonist(world, dest);
                        else { walkCarefully(world, manager, colony, dest, 1.1, true); workTickCooldown = 14; return; }
                    } else {
                        markReachedTarget(manager, colony);
                        courierCargo = taken;
                        courierDeliveryTarget = warehousePos;
                        colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                        workTickCooldown = Math.max(8, Math.round(15 * ColonyIntegrationApi.getWorkSpeedMultiplier(colonist, ColonistJob.COURIER)));
                        return;
                    }
                }
            }
        }

        colonist.setActivityKey("status.fabriccolonies.idle");
        walkCarefully(world, manager, colony, warehousePos.relative(warehouseFacing, 3), 0.9, false);
        workTickCooldown = 50;
    }

    /**
     * Courier pickup helper: checks all Colony Postboxes FIRST (hopper-fed cargo chests!), then colony Huts.
     * Physically walks to the source, loads cargo, and queues delivery to `destHutPos`.
     */
    private boolean tryCourierPickupFromPostboxesOrHuts(ServerLevel world, ColonyManager manager, ColonyData colony,
                                                        BlockPos destHutPos, Predicate<ItemStack> pred, int maxCount,
                                                        String activityKey, boolean allowAllHuts) {
        // 1) Colony Postboxes (54-slot cargo chests) ALWAYS have top priority!
        for (BlockPos pbPos : colony.getPostboxPositions()) {
            PostboxBlockEntity pb = getPostboxBe(world, pbPos);
            if (pb == null || !pb.hasMatching(pred)) continue;

            colonist.setActivityKey(activityKey);
            BlockPos pbStand = findWalkableApproach(world, pbPos);
            if (colonist.blockPosition().distSqr(pbPos) > 36.0) {
                if (ColonyIntegrationApi.canTeleportToWork(colonist, pbStand)) teleportColonist(world, pbStand);
                else { walkCarefully(world, manager, colony, pbStand, 1.1, true); workTickCooldown = 14; return true; }
            }
            markReachedTarget(manager, colony);
            ItemStack pulled = pb.extractMatching(pred, maxCount);
            if (!pulled.isEmpty()) {
                courierCargo = pulled;
                courierDeliveryTarget = destHutPos;
                colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                world.playSound(null, pbPos, SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.5f, 1.0f);
                workTickCooldown = 10;
                return true;
            }
        }

        // 2) Colony Huts (Town Hall, Warehouse, Lumberjack, Miner, Blacksmith, etc.)
        for (HutRecord src : colony.getHuts().values()) {
            if (src.getPos().equals(destHutPos)) continue;
            HutType st = src.getType();
            if (!allowAllHuts && st != HutType.LUMBERJACK && st != HutType.MINER && st != HutType.BLACKSMITH
                    && st != HutType.WAREHOUSE && st != HutType.TOWN_HALL && st != HutType.FARMER) continue;
            HutBlockEntity srcBe = getHutBe(world, src.getPos());
            if (srcBe == null || !hasMatchingInChest(srcBe, pred)) continue;

            colonist.setActivityKey(activityKey);
            BlockPos pickupDoor = hutApproachPos(world, colony, src.getPos(), src.getFacing());
            if (colonist.blockPosition().distSqr(src.getPos()) > 49.0) {
                if (ColonyIntegrationApi.canTeleportToWork(colonist, pickupDoor)) teleportColonist(world, pickupDoor);
                else { walkCarefully(world, manager, colony, pickupDoor, 1.1, true); workTickCooldown = 14; return true; }
            }
            markReachedTarget(manager, colony);
            ItemStack pulled = srcBe.extractMatching(pred, maxCount);
            if (!pulled.isEmpty()) {
                courierCargo = pulled;
                courierDeliveryTarget = destHutPos;
                colonist.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                workTickCooldown = 10;
                return true;
            }
        }
        return false;
    }

    // ==================== ROOF-SAFE & SOLID-SAFE NAVIGATION + "NEED ROAD!" DETECTION ====================
    private static BlockPos hutApproachPos(ServerLevel world, ColonyData colony, BlockPos hutPos, Direction fallbackFacing) {
        HutRecord rec = colony.getHut(hutPos);
        Direction facing = rec != null ? rec.getFacing() : (fallbackFacing != null ? fallbackFacing : Direction.SOUTH);
        int half = rec != null ? rec.getType().getFootprintSize() / 2 : 2;
        return findWalkableApproach(world, hutPos.relative(facing, half + 2));
    }

    /** Resolves any solid target (Postbox, HutBlock, Door, Fence, Tree) to the nearest open walkable ground tile! */
    private static BlockPos findWalkableApproach(ServerLevel world, BlockPos raw) {
        if (isSafeTunnelStand(world, raw)) return raw;
        for (int r = 1; r <= 4; r++) {
            for (int dy : new int[]{0, 1, -1, 2}) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
                        BlockPos c = raw.offset(dx, dy, dz);
                        if (isSafeTunnelStand(world, c)) return c;
                    }
                }
            }
        }
        return world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, raw);
    }

    private void walkCarefully(ServerLevel world, ColonyManager manager, ColonyData colony, BlockPos target, double speed, boolean reportRoadIfStuck) {
        BlockPos cur = colonist.blockPosition();
        BlockPos safeTarget = findWalkableApproach(world, target);
        double distSq = cur.distSqr(safeTarget);
        BlockPos navGoal = safeTarget;

        // Let Minecraft's native 48-block A* pathfinder handle obstacle avoidance directly!
        // ONLY chunk into an intermediate waypoint when target is > 40 blocks away (distSq > 1600).
        if (distSq > 1600.0) {
            double dist = Math.sqrt(distSq);
            double frac = 28.0 / dist;
            int wx = cur.getX() + (int) Math.round((safeTarget.getX() - cur.getX()) * frac);
            int wz = cur.getZ() + (int) Math.round((safeTarget.getZ() - cur.getZ()) * frac);
            BlockPos candidate = new BlockPos(wx, cur.getY(), wz);
            if (isInsideAnyHutFootprint(colony, candidate)) {
                candidate = findNearestNonRoofGround(world, colony, candidate, cur.getY());
            } else {
                candidate = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, candidate);
            }
            navGoal = findWalkableApproach(world, candidate);
        }

        // Only recalculate path when idle or actually stalled — NEVER spam-reset a moving colonist!
        boolean started = true;
        if (colonist.getNavigation().isDone() || pathFailCounter >= 3) {
            started = colonist.getNavigation().moveTo(navGoal.getX() + 0.5, navGoal.getY(), navGoal.getZ() + 0.5, speed);
            // If direct path failed, automatically try angled detour waypoints around buildings/fences!
            if (!started) {
                double dx = safeTarget.getX() - cur.getX();
                double dz = safeTarget.getZ() - cur.getZ();
                double len = Math.max(1.0, Math.sqrt(dx * dx + dz * dz));
                double ux = dx / len, uz = dz / len;
                double[][] angles = {{0.7, 0.7}, {0.7, -0.7}, {0.0, 1.0}, {0.0, -1.0}};
                for (double[] a : angles) {
                    double rx = ux * a[0] - uz * a[1];
                    double rz = ux * a[1] + uz * a[0];
                    BlockPos detour = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                            new BlockPos(cur.getX() + (int) Math.round(rx * 10), cur.getY(), cur.getZ() + (int) Math.round(rz * 10)));
                    detour = findWalkableApproach(world, detour);
                    if (colonist.getNavigation().moveTo(detour.getX() + 0.5, detour.getY(), detour.getZ() + 0.5, speed)) {
                        started = true;
                        break;
                    }
                }
            }
            // Flat-ground direct nudge fallback so colonists NEVER freeze on flat terrain
            if (!started && distSq <= 100.0 && Math.abs(navGoal.getY() - cur.getY()) <= 2) {
                colonist.getMoveControl().setWantedPosition(navGoal.getX() + 0.5, navGoal.getY(), navGoal.getZ() + 0.5, speed);
            }
        }
        if (reportRoadIfStuck) {
            trackPathProgress(world, manager, colony, started, target);
        }
    }

    private void trackPathProgress(ServerLevel world, ColonyManager manager, ColonyData colony, boolean startedPath) {
        trackPathProgress(world, manager, colony, startedPath, colonist.blockPosition());
    }

    private void trackPathProgress(ServerLevel world, ColonyManager manager, ColonyData colony, boolean startedPath, BlockPos targetPos) {
        BlockPos cur = colonist.blockPosition();
        if (lastMoveCheckPos != null && cur.distSqr(lastMoveCheckPos) < 2.25) {
            pathFailCounter += startedPath ? 1 : 2;
        } else {
            pathFailCounter = 0;
            lastMoveCheckPos = cur.immutable();
        }
        // Only ask for a road after genuinely stuck for ~30+ seconds (32 checks), WITH exact destination building name!
        if (pathFailCounter >= 32) {
            String destLabel = describeTargetLocation(colony, targetPos);
            boolean isNew = colony.openRequest(
                    colonist.getUUID(), colonist.getColonistName(), colonist.getJob().getId(), "request.fabriccolonies.need_road", destLabel);
            if (isNew) {
                manager.setDirty();
                ColonyManager.notifyOwner(world, colony, Component.translatable(
                        "message.fabriccolonies.worker_needs_road_dest",
                        colonist.getColonistName(),
                        colonist.getJob().getDisplayName(),
                        destLabel
                ).withStyle(ChatFormatting.GOLD));
            }
            colonist.setActivityKey("status.fabriccolonies.need_road");
            pathFailCounter = 0;
        }
    }

    private static String describeTargetLocation(ColonyData colony, BlockPos targetPos) {
        String coords = "(" + targetPos.getX() + ", " + targetPos.getY() + ", " + targetPos.getZ() + ")";
        if (colony != null) {
            // Check nearest Hut within 10 blocks of targetPos
            HutRecord nearestHut = null;
            double bestSq = 100.0;
            for (HutRecord h : colony.getHuts().values()) {
                double d = h.getPos().distSqr(targetPos);
                if (d < bestSq) { bestSq = d; nearestHut = h; }
            }
            if (nearestHut != null) {
                return nearestHut.getType().getDisplayName().getString() + " " + coords;
            }
            for (BlockPos pb : colony.getPostboxPositions()) {
                if (pb.distSqr(targetPos) <= 36.0) {
                    return Component.translatable("block.fabriccolonies.postbox").getString() + " " + coords;
                }
            }
        }
        return coords;
    }

    private static Predicate<ItemStack> predicateForRequestKey(String key) {
        if (key == null) return null;
        return switch (key) {
            case "supply.fabriccolonies.pickaxe" -> IS_PICKAXE;
            case "supply.fabriccolonies.axe" -> IS_AXE;
            case "supply.fabriccolonies.hoe" -> IS_HOE;
            case "supply.fabriccolonies.seeds" -> IS_SEED_OR_CROP;
            case "supply.fabriccolonies.dirt" -> IS_DIRT;
            case "supply.fabriccolonies.saplings" -> IS_SAPLING;
            case "supply.fabriccolonies.torches" -> IS_TORCH;
            case "supply.fabriccolonies.stone" -> IS_STONE_FILLER;
            case "supply.fabriccolonies.fishing_rod" -> IS_FISHING_ROD;
            case "supply.fabriccolonies.water_buckets" -> IS_WATER_BUCKET;
            case "supply.fabriccolonies.shears" -> IS_SHEARS;
            case "supply.fabriccolonies.animal_feed" -> IS_ANIMAL_FEED;
            case "supply.fabriccolonies.fences" -> IS_FENCE_MATERIAL;
            case "supply.fabriccolonies.scaffolding" -> IS_SCAFFOLDING;
            case "supply.fabriccolonies.raw_food" -> st -> COOKING_RECIPES.containsKey(st.getItem());
            case "supply.fabriccolonies.food" -> ColonistEntity::isReadyToEatMeal;
            case "supply.fabriccolonies.smith_materials" -> st -> st.is(Items.COAL) || st.is(Items.CHARCOAL)
                    || st.is(Items.IRON_INGOT) || st.is(Items.RAW_IRON) || st.is(Items.STRING)
                    || st.is(Items.STICK) || IS_LOGS.test(st) || IS_PLANKS.test(st);
            default -> null;
        };
    }

    private void markReachedTarget(ColonyManager manager, ColonyData colony) {
        pathFailCounter = 0;
        markRequestResolved(manager, colony, "request.fabriccolonies.need_road");
    }

    private static BlockPos findNearestNonRoofGround(ServerLevel world, ColonyData colony, BlockPos pos, int refY) {
        for (int r = 4; r <= 12; r += 2) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos test = pos.relative(d, r);
                if (!isInsideAnyHutFootprint(colony, test)) {
                    return world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(test.getX(), refY, test.getZ()));
                }
            }
        }
        return pos;
    }

    private BlockPos findNearbyTreeLog(ServerLevel world, ColonyData colony, BlockPos center, int radius) {
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                BlockPos colPos = center.offset(dx, 0, dz);
                if (isInsideAnyHutFootprint(colony, colPos)) continue;
                int topY = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, colPos.getX(), colPos.getZ());
                // Scan 24 blocks down from topY so tall/big oak, spruce, and dark oak bases on dirt are ALWAYS found!
                for (int y = topY + 2; y >= topY - 24; y--) {
                    BlockPos pos = new BlockPos(colPos.getX(), y, colPos.getZ());
                    BlockState state = world.getBlockState(pos);
                    if (state.is(BlockTags.LOGS) && world.getBlockState(pos.below()).is(BlockTags.DIRT)) {
                        if (isNaturalTreeBase(world, pos)) {
                            double d = center.distSqr(pos);
                            if (d < bestDist) { bestDist = d; best = pos.immutable(); }
                        }
                        break;
                    }
                }
            }
        }
        return best;
    }

    private static boolean isNaturalTreeBase(ServerLevel world, BlockPos base) {
        if (world.getBlockState(base.above()).is(BlockTags.LOGS)) return true;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = 1; dy <= 5; dy++) {
                    if (world.getBlockState(base.offset(dx, dy, dz)).is(BlockTags.LEAVES)) return true;
                }
            }
        }
        return false;
    }

    private static List<BlockPos> collectTreeLogs(ServerLevel world, ColonyData colony, BlockPos stump, int maxLogs) {
        List<BlockPos> found = new ArrayList<>();
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(stump);
        visited.add(stump);

        while (!queue.isEmpty() && found.size() < maxLogs) {
            BlockPos cur = queue.poll();
            if (isInsideAnyHutFootprint(colony, cur)) continue;
            if (!world.getBlockState(cur).is(BlockTags.LOGS)) continue;
            found.add(cur);

            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = 0; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        BlockPos next = cur.offset(dx, dy, dz);
                        if (next.getY() < stump.getY() || next.getY() > stump.getY() + 24) continue;
                        if (Math.abs(next.getX() - stump.getX()) > 6 || Math.abs(next.getZ() - stump.getZ()) > 6) continue;
                        if (visited.add(next) && world.getBlockState(next).is(BlockTags.LOGS)) queue.add(next);
                    }
                }
            }
        }
        found.sort((a, b) -> Integer.compare(b.getY(), a.getY()));
        return found;
    }

    private void clearAdjacentLeavesToBackpack(ServerLevel world, BlockPos logPos, Block logBlock) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = 0; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos p = logPos.offset(dx, dy, dz);
                    BlockState st = world.getBlockState(p);
                    if (st.is(BlockTags.LEAVES)) {
                        world.destroyBlock(p, false);
                        if (world.getRandom().nextFloat() < 0.08f && logBlock != null) {
                            colonist.addToBackpack(new ItemStack(saplingForLog(logBlock).asItem(), 1));
                        }
                        if (world.getRandom().nextFloat() < 0.06f) {
                            colonist.addToBackpack(new ItemStack(Items.STICK, 1));
                        }
                    }
                }
            }
        }
    }

    private static BlockPos findSaplingPlantSpot(ServerLevel world, ColonyData colony, BlockPos center, int radius) {
        for (int attempt = 0; attempt < 24; attempt++) {
            int dx = world.getRandom().nextIntBetweenInclusive(-radius, radius);
            int dz = world.getRandom().nextIntBetweenInclusive(-radius, radius);
            BlockPos top = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, center.offset(dx, 0, dz));
            if (isInsideAnyHutFootprint(colony, top)) continue;
            if (!world.getBlockState(top).isAir()) continue;
            BlockState below = world.getBlockState(top.below());
            if (!below.is(Blocks.GRASS_BLOCK) && !below.is(Blocks.DIRT) && !below.is(Blocks.PODZOL)
                    && !isTerraformableSoil(below)) continue;
            boolean crowded = false;
            for (int ox = -3; ox <= 3 && !crowded; ox++) {
                for (int oz = -3; oz <= 3 && !crowded; oz++) {
                    for (int oy = -1; oy <= 2; oy++) {
                        BlockState check = world.getBlockState(top.offset(ox, oy, oz));
                        if (check.is(BlockTags.SAPLINGS) || check.is(BlockTags.LOGS)) { crowded = true; break; }
                    }
                }
            }
            if (!crowded) return top.immutable();
        }
        return null;
    }

    private static BlockPos findNearbyFluid(ServerLevel world, BlockPos center, int range, Block fluidBlock) {
        for (int dy = -1; dy <= 2; dy++) {
            for (int dx = -range; dx <= range; dx++) {
                for (int dz = -range; dz <= range; dz++) {
                    BlockPos p = center.offset(dx, dy, dz);
                    if (world.getBlockState(p).is(fluidBlock)) return p;
                }
            }
        }
        return null;
    }

    private static boolean needsFloorBridge(ServerLevel world, BlockPos pos) {
        BlockState st = world.getBlockState(pos);
        return st.isAir() || !st.getFluidState().isEmpty() || isClearableFoliage(st);
    }

    private static boolean isMinableMineBlock(ServerLevel world, BlockPos pos, BlockState state) {
        if (state.isAir() || state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH) || state.is(Blocks.LADDER)) return false;
        if (state.is(Blocks.BEDROCK) || state.getBlock() instanceof com.fabriccolonies.block.HutBlock) return false;
        if (world.getBlockEntity(pos) != null) return false;
        if (!state.getFluidState().isEmpty()) return false;
        float h = state.getDestroySpeed(world, pos);
        return h >= 0.0f && h <= 10.0f;
    }

    private static Item minerDropForBlock(BlockState st) {
        if (st.is(Blocks.STONE)) return Items.COBBLESTONE;
        if (st.is(Blocks.DEEPSLATE)) return Items.COBBLED_DEEPSLATE;
        if (st.is(Blocks.GRASS_BLOCK)) return Items.DIRT;
        if (st.is(Blocks.COAL_ORE) || st.is(Blocks.DEEPSLATE_COAL_ORE)) return Items.COAL;
        if (st.is(Blocks.IRON_ORE) || st.is(Blocks.DEEPSLATE_IRON_ORE)) return Items.RAW_IRON;
        if (st.is(Blocks.COPPER_ORE) || st.is(Blocks.DEEPSLATE_COPPER_ORE)) return Items.RAW_COPPER;
        if (st.is(Blocks.GOLD_ORE) || st.is(Blocks.DEEPSLATE_GOLD_ORE)) return Items.RAW_GOLD;
        if (st.is(Blocks.REDSTONE_ORE) || st.is(Blocks.DEEPSLATE_REDSTONE_ORE)) return Items.REDSTONE;
        if (st.is(Blocks.LAPIS_ORE) || st.is(Blocks.DEEPSLATE_LAPIS_ORE)) return Items.LAPIS_LAZULI;
        if (st.is(Blocks.DIAMOND_ORE) || st.is(Blocks.DEEPSLATE_DIAMOND_ORE)) return Items.DIAMOND;
        if (st.is(Blocks.EMERALD_ORE) || st.is(Blocks.DEEPSLATE_EMERALD_ORE)) return Items.EMERALD;
        return st.getBlock().asItem();
    }

    private static BlockPos findWaterShore(ServerLevel world, BlockPos center, int radius) {
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (int dx = -radius; dx <= radius; dx += 2) {
            for (int dz = -radius; dz <= radius; dz += 2) {
                BlockPos top = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, center.offset(dx, 0, dz));
                if (isShoreNearWater(world, top)) {
                    double d = center.distSqr(top);
                    if (d < bestDist) { bestDist = d; best = top.immutable(); }
                }
            }
        }
        return best;
    }

    private static boolean isShoreNearWater(ServerLevel world, BlockPos pos) {
        if (!world.getBlockState(pos).isAir() || !world.getBlockState(pos.above()).isAir()) return false;
        BlockState below = world.getBlockState(pos.below());
        if (below.isAir() || !below.getFluidState().isEmpty()) return false;
        return findAdjacentWater(world, pos) != null;
    }

    private static BlockPos findAdjacentWater(ServerLevel world, BlockPos shore) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos water = shore.below().relative(d);
            if (world.getBlockState(water).is(Blocks.WATER) && world.getBlockState(water.above()).isAir()) return water;
        }
        return null;
    }

    private static boolean isInsideAnyHutFootprint(ColonyData colony, BlockPos pos) {
        for (HutRecord hut : colony.getHuts().values()) {
            int half = hut.getType().getFootprintSize() / 2 + 2;
            BlockPos hp = hut.getPos();
            if (Math.abs(pos.getX() - hp.getX()) <= half && Math.abs(pos.getZ() - hp.getZ()) <= half) return true;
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
        if (log == Blocks.MANGROVE_LOG) return Blocks.MANGROVE_PROPAGULE;
        return Blocks.OAK_SAPLING;
    }

    private static Block cropBlockForSeed(Item seed) {
        if (seed == Items.CARROT) return Blocks.CARROTS;
        if (seed == Items.POTATO) return Blocks.POTATOES;
        if (seed == Items.BEETROOT_SEEDS) return Blocks.BEETROOTS;
        return Blocks.WHEAT;
    }

    private static boolean moveCloseEnough(Mob worker, BlockPos target, double maxDistSq) {
        if (worker.blockPosition().distSqr(target) > maxDistSq) {
            worker.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 1.0);
            return false;
        }
        return true;
    }

    public static boolean isClearableFoliage(BlockState state) {
        if (state.isAir()) return false;
        Block b = state.getBlock();
        if (b instanceof CropBlock || b instanceof LilyPadBlock || b instanceof TorchBlock) return false;
        return b instanceof TallGrassBlock
                || b instanceof DoublePlantBlock
                || b instanceof FlowerBlock
                || b instanceof DryVegetationBlock
                || b instanceof SnowLayerBlock
                || state.is(BlockTags.FLOWERS)
                || (state.canBeReplaced() && state.getFluidState().isEmpty());
    }

    public static boolean isTerraformableSoil(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK)
                || state.is(Blocks.DIRT)
                || state.is(Blocks.COARSE_DIRT)
                || state.is(Blocks.ROOTED_DIRT)
                || state.is(Blocks.PODZOL)
                || state.is(Blocks.SAND)
                || state.is(Blocks.RED_SAND)
                || state.is(Blocks.SANDSTONE)
                || state.is(Blocks.RED_SANDSTONE)
                || state.is(Blocks.GRAVEL)
                || state.is(Blocks.CLAY)
                || state.is(Blocks.MUD)
                || state.is(Blocks.STONE)
                || state.is(Blocks.DEEPSLATE)
                || state.is(Blocks.ANDESITE)
                || state.is(Blocks.DIORITE)
                || state.is(Blocks.GRANITE)
                || state.is(Blocks.CALCITE)
                || state.is(Blocks.TUFF)
                || state.is(BlockTags.TERRACOTTA);
    }

    public static boolean isReplaceableFarmGround(ServerLevel world, BlockPos groundPos, BlockState below) {
        return isReplaceableFarmGround(world, groundPos, below, null);
    }

    public static boolean isReplaceableFarmGround(ServerLevel world, BlockPos groundPos, BlockState below, BlockPos ignoreOwnHutPos) {
        if (below.isAir() || !below.getFluidState().isEmpty()) return false;
        if (below.is(Blocks.FARMLAND) || below.is(Blocks.DIRT) || below.is(Blocks.GRASS_BLOCK)) return false;
        if (below.is(Blocks.BEDROCK) || below.getBlock() instanceof com.fabriccolonies.block.HutBlock) return false;
        if (world.getBlockEntity(groundPos) != null) return false;
        ColonyData colony = ColonyManager.get(world).findColonyAt(groundPos);
        if (colony != null && isInsideOtherHutFootprint(colony, groundPos, ignoreOwnHutPos)) return false;
        float hardness = below.getDestroySpeed(world, groundPos);
        return hardness >= 0.0f && hardness <= 6.0f;
    }

    private static boolean isInsideOtherHutFootprint(ColonyData colony, BlockPos pos, BlockPos ignoreHutPos) {
        for (HutRecord hut : colony.getHuts().values()) {
            if (ignoreHutPos != null && hut.getPos().equals(ignoreHutPos)) continue;
            int half = hut.getType().getFootprintSize() / 2 + 2;
            BlockPos hp = hut.getPos();
            if (Math.abs(pos.getX() - hp.getX()) <= half && Math.abs(pos.getZ() - hp.getZ()) <= half) return true;
        }
        return false;
    }

    private static int countMatchingInChest(HutBlockEntity be, Predicate<ItemStack> pred) {
        if (be == null) return 0;
        int total = 0;
        for (ItemStack st : be.getItems()) {
            if (!st.isEmpty() && pred.test(st)) total += st.getCount();
        }
        return total;
    }

    private static boolean hasSolidSupportBelow(ServerLevel world, BlockPos pos, int maxDepth) {
        for (int i = 1; i <= maxDepth; i++) {
            BlockState below = world.getBlockState(pos.below(i));
            if (!below.isAir() && !isClearableFoliage(below) && below.getFluidState().isEmpty()) return true;
        }
        return false;
    }

    private static Item cropYieldItem(Block cropBlock) {
        if (cropBlock == Blocks.CARROTS) return Items.CARROT;
        if (cropBlock == Blocks.POTATOES) return Items.POTATO;
        if (cropBlock == Blocks.BEETROOTS) return Items.BEETROOT;
        return Items.WHEAT;
    }

    public static void evictEntitiesFromPlacement(ServerLevel world, BlockPos blockPos, BlockPos safeSpot) {
        AABB box = new AABB(blockPos).inflate(0.15);
        List<LivingEntity> colliding = world.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && !(e instanceof Player));
        if (colliding.isEmpty()) return;
        BlockPos dest = safeSpot;
        if (!world.getBlockState(dest).isAir() || !world.getBlockState(dest.above()).isAir()) {
            dest = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, safeSpot);
        }
        for (LivingEntity entity : colliding) {
            entity.teleportTo(dest.getX() + 0.5, dest.getY(), dest.getZ() + 0.5);
        }
    }

    private void teleportColonist(ServerLevel world, BlockPos dest) {
        world.sendParticles(ParticleTypes.PORTAL, colonist.getX(), colonist.getY() + 1.0, colonist.getZ(), 10, 0.3, 0.5, 0.3, 0.1);
        colonist.teleportTo(dest.getX() + 0.5, dest.getY(), dest.getZ() + 0.5);
        world.playSound(null, dest, SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 0.6f, 1.1f);
        world.sendParticles(ParticleTypes.PORTAL, dest.getX() + 0.5, dest.getY() + 1.0, dest.getZ() + 0.5, 10, 0.3, 0.5, 0.3, 0.1);
    }

    private void moveNearIfFar(BlockPos target, double maxDistSq, double speed) {
        if (colonist.blockPosition().distSqr(target) > maxDistSq) {
            colonist.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, speed);
        }
    }

    private static HutBlockEntity getHutBe(ServerLevel world, BlockPos pos) {
        return world.getBlockEntity(pos) instanceof HutBlockEntity be ? be : null;
    }

    private static PostboxBlockEntity getPostboxBe(ServerLevel world, BlockPos pos) {
        return world.getBlockEntity(pos) instanceof PostboxBlockEntity be ? be : null;
    }
}

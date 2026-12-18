package com.fabriccolonies.entity;

import com.fabriccolonies.api.ColonyIntegrationApi;
import com.fabriccolonies.block.HutBlockEntity;
import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.ColonistJob;
import com.fabriccolonies.colony.DeathRecord;
import com.fabriccolonies.colony.HutRecord;
import com.fabriccolonies.colony.HutType;
import com.fabriccolonies.config.ColonyConfig;
import com.fabriccolonies.entity.ai.ColonistRestAtNightGoal;
import com.fabriccolonies.entity.ai.ColonistWorkGoal;
import com.fabriccolonies.entity.ai.GuardPatrolGoal;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.*;
import net.minecraft.entity.ai.pathing.MobNavigation;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.inventory.Inventories;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.util.ItemScatterer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

public class ColonistEntity extends PathAwareEntity {
    public static final int BACKPACK_SIZE = 36; // 4x9 full player-size inventory!

    private static final TrackedData<String> COLONIST_NAME =
            DataTracker.registerData(ColonistEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<String> JOB_ID =
            DataTracker.registerData(ColonistEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<Integer> SKILL_LEVEL =
            DataTracker.registerData(ColonistEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> COLONY_ID =
            DataTracker.registerData(ColonistEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<String> ORIGIN_ID =
            DataTracker.registerData(ColonistEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<String> ORIGIN_LABEL =
            DataTracker.registerData(ColonistEntity.class, TrackedDataHandlerRegistry.STRING);
    private static final TrackedData<String> ACTIVITY_KEY =
            DataTracker.registerData(ColonistEntity.class, TrackedDataHandlerRegistry.STRING);

    private final SimpleInventory backpack = new SimpleInventory(BACKPACK_SIZE);

    @Nullable
    private BlockPos workHutPos;
    @Nullable
    private UUID protectTargetUuid;
    private int assignedZoneId = 0;
    private boolean workWithoutGuard = false;
    private int skillXp = 0;
    @Nullable
    private BlockPos rallyPos;
    private int rallyTicks = 0;
    private int materialReminderCooldown = 0;
    private int supplyReminderCooldown = 0;
    private int hunger = 20; // Gentle citizen hunger (0..20): eats 1 meal roughly every 15-20 mins
    private int hungerTickCounter = 0;

    public ColonistEntity(EntityType<? extends PathAwareEntity> entityType, World world) {
        super(entityType, world);
        if (this.getNavigation() instanceof MobNavigation mobNav) {
            mobNav.setCanPathThroughDoors(true);
            mobNav.setCanEnterOpenDoors(true);
        }
        this.setCanPickUpLoot(false);
    }

    public static DefaultAttributeContainer.Builder createColonistAttributes() {
        return PathAwareEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 24.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.32)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 4.0)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 64.0)
                .add(EntityAttributes.GENERIC_ARMOR, 2.0);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(COLONIST_NAME, "Colonist");
        builder.add(JOB_ID, ColonistJob.UNEMPLOYED.getId());
        builder.add(SKILL_LEVEL, 1);
        builder.add(COLONY_ID, -1);
        builder.add(ORIGIN_ID, "");
        builder.add(ORIGIN_LABEL, "");
        builder.add(ACTIVITY_KEY, "status.fabriccolonies.idle");
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(0, new SwimGoal(this));
        this.goalSelector.add(1, new LongDoorInteractGoal(this, true));
        this.goalSelector.add(2, new MeleeAttackGoal(this, 1.15, true) {
            @Override
            public boolean canStart() {
                return getJob() == ColonistJob.GUARD && super.canStart();
            }

            @Override
            public boolean shouldContinue() {
                return getJob() == ColonistJob.GUARD && super.shouldContinue();
            }
        });
        this.goalSelector.add(3, new GuardPatrolGoal(this));
        this.goalSelector.add(4, new ColonistRestAtNightGoal(this));
        this.goalSelector.add(5, new ColonistWorkGoal(this));
        this.goalSelector.add(6, new WanderAroundFarGoal(this, 0.75));
        this.goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 8.0f));
        this.goalSelector.add(8, new LookAroundGoal(this));

        this.targetSelector.add(1, new RevengeGoal(this) {
            @Override
            public boolean canStart() {
                if (getJob() != ColonistJob.GUARD) return false;
                LivingEntity attacker = getAttacker();
                if (attacker instanceof PlayerEntity || attacker instanceof ColonistEntity
                        || attacker instanceof CreeperEntity || attacker instanceof EndermanEntity) return false;
                return super.canStart();
            }
        });
        this.targetSelector.add(2, new ActiveTargetGoal<>(
                this,
                HostileEntity.class,
                10,
                true,
                false,
                entity -> getJob() == ColonistJob.GUARD && entity.isAlive()
                        && !(entity instanceof CreeperEntity)
                        && !(entity instanceof EndermanEntity)
        ));
    }

    public void initializeForColony(int colonyId, Random random) {
        initializeForColony(colonyId, random, java.util.Set.of());
    }

    public void initializeForColony(int colonyId, Random random, java.util.Set<String> usedNames) {
        this.dataTracker.set(COLONY_ID, colonyId);
        this.dataTracker.set(COLONIST_NAME, com.fabriccolonies.colony.ColonistNames.pickUniqueName(usedNames, random));
        this.dataTracker.set(JOB_ID, ColonistJob.UNEMPLOYED.getId());
        this.dataTracker.set(SKILL_LEVEL, 1);
        updateDisplayName();
        refreshEquipment(1);
    }

    // ==================== REAL BACKPACK INVENTORY ====================
    public SimpleInventory getBackpack() {
        return backpack;
    }

    public ItemStack addToBackpack(ItemStack stack) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        return backpack.addStack(stack.copy());
    }

    public boolean isBackpackNearlyFull() {
        int filled = 0;
        for (int i = 0; i < backpack.size(); i++) {
            if (!backpack.getStack(i).isEmpty()) filled++;
        }
        return filled >= BACKPACK_SIZE - 4;
    }

    public boolean hasLootToDeposit(Predicate<ItemStack> keepPredicate) {
        for (int i = 0; i < backpack.size(); i++) {
            ItemStack st = backpack.getStack(i);
            if (!st.isEmpty() && !keepPredicate.test(st)) {
                return true;
            }
        }
        return false;
    }

    public int countInBackpack(Item item) {
        int total = 0;
        for (int i = 0; i < backpack.size(); i++) {
            ItemStack st = backpack.getStack(i);
            if (!st.isEmpty() && st.isOf(item)) total += st.getCount();
        }
        return total;
    }

    public int countInBackpack(Predicate<ItemStack> pred) {
        int total = 0;
        for (int i = 0; i < backpack.size(); i++) {
            ItemStack st = backpack.getStack(i);
            if (!st.isEmpty() && pred.test(st)) total += st.getCount();
        }
        return total;
    }

    public boolean hasInBackpack(Predicate<ItemStack> pred) {
        for (int i = 0; i < backpack.size(); i++) {
            ItemStack st = backpack.getStack(i);
            if (!st.isEmpty() && pred.test(st)) return true;
        }
        return false;
    }

    public boolean consumeFromBackpack(Item item, int count) {
        if (countInBackpack(item) < count) return false;
        int left = count;
        for (int i = 0; i < backpack.size() && left > 0; i++) {
            ItemStack st = backpack.getStack(i);
            if (!st.isEmpty() && st.isOf(item)) {
                int take = Math.min(left, st.getCount());
                st.decrement(take);
                if (st.isEmpty()) backpack.setStack(i, ItemStack.EMPTY);
                left -= take;
            }
        }
        return true;
    }

    public ItemStack consumeOneMatchingFromBackpack(Predicate<ItemStack> pred) {
        for (int i = 0; i < backpack.size(); i++) {
            ItemStack st = backpack.getStack(i);
            if (!st.isEmpty() && pred.test(st)) {
                ItemStack one = st.split(1);
                if (st.isEmpty()) backpack.setStack(i, ItemStack.EMPTY);
                return one;
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * Checks whether the colonist has a matching tool in backpack (and equips it visibly in main hand).
     * If damageTool is true and not in free mode, applies 1 durability damage and breaks when depleted.
     */
    public boolean ensureAndUseTool(Predicate<ItemStack> toolPred, boolean damageTool, boolean freeMode) {
        for (int i = 0; i < backpack.size(); i++) {
            ItemStack st = backpack.getStack(i);
            if (!st.isEmpty() && toolPred.test(st)) {
                equipStack(EquipmentSlot.MAINHAND, st.copy());
                if (damageTool && !freeMode && st.isDamageable()) {
                    int nextDmg = st.getDamage() + 1;
                    if (nextDmg >= st.getMaxDamage()) {
                        backpack.setStack(i, ItemStack.EMPTY);
                        equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                        playSound(SoundEvents.ENTITY_ITEM_BREAK, 0.8f, 1.0f);
                    } else {
                        st.setDamage(nextDmg);
                    }
                }
                return true;
            }
        }
        if (freeMode) {
            Item def = getJob().getDefaultTool();
            equipStack(EquipmentSlot.MAINHAND, def == Items.AIR ? ItemStack.EMPTY : new ItemStack(def));
            return true;
        }
        equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        return false;
    }

    /**
     * Deposits surplus loot from backpack into the hut chest while keeping ONLY a small reserve of
     * essential tools & supplies (max 1 tool, max 32 dirt, max 16 seeds/crops, max 16 saplings,
     * max 64 cobble/deepslate, max 32 torches, max 4 water buckets) so workers NEVER deadlock with a full bag!
     */
    public int depositLootToHut(HutBlockEntity hutBe, Predicate<ItemStack> keepPredicate) {
        if (hutBe == null) return 0;
        int moved = 0;
        java.util.Set<Class<?>> keptToolClasses = new java.util.HashSet<>();
        int keptStone = 0;
        int keptTorches = 0;
        int keptDirt = 0;
        int keptSeeds = 0;
        int keptSaplings = 0;
        int keptBuckets = 0;
        int keptFood = 0;
        int keptScaffolding = 0;

        for (int i = 0; i < backpack.size(); i++) {
            ItemStack st = backpack.getStack(i);
            if (st.isEmpty()) continue;

            // Every colonist keeps up to 4 ready-to-eat meals in their 4x9 backpack for lunch!
            if (isReadyToEatMeal(st) && keptFood < 4) {
                int keep = Math.min(st.getCount(), 4 - keptFood);
                keptFood += keep;
                if (keep == st.getCount()) continue;
                ItemStack surplus = st.split(st.getCount() - keep);
                ItemStack rem = hutBe.insertStack(surplus);
                if (!rem.isEmpty()) st.increment(rem.getCount());
                else moved++;
                continue;
            }

            if (keepPredicate.test(st)) {
                if (st.isDamageable()) {
                    // Keep 1 of each distinct tool type (e.g. Herder keeps BOTH 1 Axe AND 1 Shears!)
                    if (keptToolClasses.add(st.getItem().getClass())) { continue; }
                } else if (st.isOf(Items.COBBLESTONE) || st.isOf(Items.COBBLED_DEEPSLATE)) {
                    if (keptStone < 32) {
                        int keep = Math.min(st.getCount(), 32 - keptStone);
                        keptStone += keep;
                        if (keep == st.getCount()) continue;
                        ItemStack surplus = st.split(st.getCount() - keep);
                        ItemStack rem = hutBe.insertStack(surplus);
                        if (!rem.isEmpty()) st.increment(rem.getCount());
                        else moved++;
                        continue;
                    }
                } else if (st.isOf(Items.TORCH)) {
                    if (keptTorches < 32) {
                        int keep = Math.min(st.getCount(), 32 - keptTorches);
                        keptTorches += keep;
                        if (keep == st.getCount()) continue;
                        ItemStack surplus = st.split(st.getCount() - keep);
                        ItemStack rem = hutBe.insertStack(surplus);
                        if (!rem.isEmpty()) st.increment(rem.getCount());
                        else moved++;
                        continue;
                    }
                } else if (st.isOf(Items.DIRT)) {
                    if (keptDirt < 32) {
                        int keep = Math.min(st.getCount(), 32 - keptDirt);
                        keptDirt += keep;
                        if (keep == st.getCount()) continue;
                        ItemStack surplus = st.split(st.getCount() - keep);
                        ItemStack rem = hutBe.insertStack(surplus);
                        if (!rem.isEmpty()) st.increment(rem.getCount());
                        else moved++;
                        continue;
                    }
                } else if (st.isOf(Items.WHEAT_SEEDS) || st.isOf(Items.CARROT) || st.isOf(Items.POTATO) || st.isOf(Items.BEETROOT_SEEDS)) {
                    if (keptSeeds < 16) {
                        int keep = Math.min(st.getCount(), 16 - keptSeeds);
                        keptSeeds += keep;
                        if (keep == st.getCount()) continue;
                        ItemStack surplus = st.split(st.getCount() - keep);
                        ItemStack rem = hutBe.insertStack(surplus);
                        if (!rem.isEmpty()) st.increment(rem.getCount());
                        else moved++;
                        continue;
                    }
                } else if (st.isOf(Items.WATER_BUCKET)) {
                    if (keptBuckets < 4) { keptBuckets++; continue; }
                } else if (st.isOf(Items.SCAFFOLDING)) {
                    if (keptScaffolding < 32) {
                        int keep = Math.min(st.getCount(), 32 - keptScaffolding);
                        keptScaffolding += keep;
                        if (keep == st.getCount()) continue;
                        ItemStack surplus = st.split(st.getCount() - keep);
                        ItemStack rem = hutBe.insertStack(surplus);
                        if (!rem.isEmpty()) st.increment(rem.getCount());
                        else moved++;
                        continue;
                    }
                } else if (st.isIn(net.minecraft.registry.tag.ItemTags.SAPLINGS)) {
                    if (keptSaplings < 16) {
                        int keep = Math.min(st.getCount(), 16 - keptSaplings);
                        keptSaplings += keep;
                        if (keep == st.getCount()) continue;
                        ItemStack surplus = st.split(st.getCount() - keep);
                        ItemStack rem = hutBe.insertStack(surplus);
                        if (!rem.isEmpty()) st.increment(rem.getCount());
                        else moved++;
                        continue;
                    }
                }
            }

            ItemStack leftover = hutBe.insertStack(st);
            if (leftover.getCount() != st.getCount()) {
                backpack.setStack(i, leftover);
                moved++;
            }
        }
        return moved;
    }

    public int countBackpackOccupiedSlots() {
        int c = 0;
        for (int i = 0; i < backpack.size(); i++) {
            if (!backpack.getStack(i).isEmpty()) c++;
        }
        return c;
    }

    // ==================== GETTERS / SETTERS ====================
    public String getColonistName() {
        return this.dataTracker.get(COLONIST_NAME);
    }

    public void setColonistName(String name) {
        this.dataTracker.set(COLONIST_NAME, name);
        updateDisplayName();
    }

    public ColonistJob getJob() {
        return ColonistJob.byId(this.dataTracker.get(JOB_ID));
    }

    public void setJob(ColonistJob job, @Nullable BlockPos hutPos) {
        this.dataTracker.set(JOB_ID, job.getId());
        this.workHutPos = hutPos != null ? hutPos.toImmutable() : null;
        updateDisplayName();
        refreshEquipment(getHutLevelOrDefault());
    }

    public int getSkillLevel() {
        return this.dataTracker.get(SKILL_LEVEL);
    }

    public int getColonyId() {
        return this.dataTracker.get(COLONY_ID);
    }

    public String getOriginId() {
        return this.dataTracker.get(ORIGIN_ID);
    }

    public String getOriginLabel() {
        return this.dataTracker.get(ORIGIN_LABEL);
    }

    public void setOrigin(String originId, String originLabel) {
        this.dataTracker.set(ORIGIN_ID, originId != null ? originId : "");
        this.dataTracker.set(ORIGIN_LABEL, originLabel != null ? originLabel : "");
        updateDisplayName();
    }

    public String getActivityKey() {
        return this.dataTracker.get(ACTIVITY_KEY);
    }

    public void setActivityKey(String key) {
        String safe = (key == null || key.isBlank()) ? "status.fabriccolonies.idle" : key;
        if (!safe.equals(this.dataTracker.get(ACTIVITY_KEY))) {
            this.dataTracker.set(ACTIVITY_KEY, safe);
            updateDisplayName();
        }
    }

    @Nullable
    public BlockPos getWorkHutPos() {
        return workHutPos;
    }

    @Nullable
    public UUID getProtectTargetUuid() {
        return protectTargetUuid;
    }

    public void setProtectTargetUuid(@Nullable UUID protectTargetUuid) {
        this.protectTargetUuid = protectTargetUuid;
    }

    public int getAssignedZoneId() {
        return assignedZoneId;
    }

    public void setAssignedZoneId(int assignedZoneId) {
        this.assignedZoneId = Math.max(0, assignedZoneId);
    }

    public boolean isWorkWithoutGuard() {
        return workWithoutGuard;
    }

    public void setWorkWithoutGuard(boolean workWithoutGuard) {
        this.workWithoutGuard = workWithoutGuard;
    }

    @Nullable
    public BlockPos getRallyPos() {
        return rallyTicks > 0 ? rallyPos : null;
    }

    public void setRallyPos(BlockPos pos, int durationTicks) {
        this.rallyPos = pos.toImmutable();
        this.rallyTicks = durationTicks;
    }

    public boolean canSendMaterialReminder() {
        if (materialReminderCooldown <= 0) {
            materialReminderCooldown = 600; // 30s cooldown
            return true;
        }
        return false;
    }

    public boolean canSendSupplyReminder() {
        if (supplyReminderCooldown <= 0) {
            supplyReminderCooldown = 900; // 45s cooldown so chat stays clean
            return true;
        }
        return false;
    }

    public void addSkillXp(int amount) {
        this.skillXp += Math.max(1, amount);
        int level = getSkillLevel();
        int needed = level * 40;
        if (this.skillXp >= needed && level < 10) {
            this.skillXp -= needed;
            int newLevel = level + 1;
            this.dataTracker.set(SKILL_LEVEL, newLevel);
            updateDisplayName();
            if (getWorld() instanceof ServerWorld sw) {
                sw.spawnParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 1.5, getZ(), 8, 0.4, 0.4, 0.4, 0.05);
            }
            refreshEquipment(getHutLevelOrDefault());
        }
    }

    private int getHutLevelOrDefault() {
        if (getWorld() instanceof ServerWorld sw && getColonyId() > 0 && workHutPos != null) {
            ColonyData colony = ColonyManager.get(sw).getColony(getColonyId());
            if (colony != null) {
                HutRecord hut = colony.getHut(workHutPos);
                if (hut != null) return Math.max(1, hut.getLevel());
            }
        }
        return 1;
    }

    public void refreshEquipment(int hutLevel) {
        ColonistJob job = getJob();
        int skill = getSkillLevel();

        equipStack(EquipmentSlot.HEAD, ItemStack.EMPTY);
        equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
        equipStack(EquipmentSlot.LEGS, ItemStack.EMPTY);
        equipStack(EquipmentSlot.FEET, ItemStack.EMPTY);

        boolean hasBlacksmith = false;
        boolean freeMode = true;
        if (getWorld() instanceof ServerWorld sw && getColonyId() > 0) {
            ColonyData colony = ColonyManager.get(sw).getColony(getColonyId());
            if (colony != null) {
                hasBlacksmith = colony.hasActiveHut(HutType.BLACKSMITH);
                freeMode = colony.isFreeBuildMode();
            }
        }

        if (job == ColonistJob.GUARD) {
            int tier = Math.min(4, Math.max(1, hutLevel + (hasBlacksmith ? 1 : 0)));
            ItemStack sword = switch (tier) {
                case 1 -> new ItemStack(Items.STONE_SWORD);
                case 2, 3 -> new ItemStack(Items.IRON_SWORD);
                default -> new ItemStack(Items.DIAMOND_SWORD);
            };
            equipStack(EquipmentSlot.MAINHAND, sword);

            if (tier == 1) {
                equipStack(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                equipStack(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
            } else if (tier == 2) {
                equipStack(EquipmentSlot.HEAD, new ItemStack(Items.CHAINMAIL_HELMET));
                equipStack(EquipmentSlot.CHEST, new ItemStack(Items.CHAINMAIL_CHESTPLATE));
                equipStack(EquipmentSlot.LEGS, new ItemStack(Items.CHAINMAIL_LEGGINGS));
            } else if (tier == 3) {
                equipStack(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                equipStack(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                equipStack(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                equipStack(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
            } else {
                equipStack(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
                equipStack(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                equipStack(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
                equipStack(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
            }

            double guardHealth = 28.0 + tier * 4.0 + skill * 1.5;
            double guardDamage = 4.0 + tier * 1.5 + skill * 0.5;
            if (getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH) != null) {
                getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(guardHealth);
                if (getHealth() < getMaxHealth()) setHealth((float) guardHealth);
            }
            if (getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE) != null) {
                getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(guardDamage);
            }
        } else if (freeMode) {
            Item tool = job.getDefaultTool();
            if (hasBlacksmith) {
                if (tool == Items.IRON_AXE) tool = Items.DIAMOND_AXE;
                else if (tool == Items.IRON_PICKAXE) tool = Items.DIAMOND_PICKAXE;
                else if (tool == Items.IRON_SHOVEL) tool = Items.DIAMOND_SHOVEL;
                else if (tool == Items.IRON_HOE) tool = Items.DIAMOND_HOE;
            }
            equipStack(EquipmentSlot.MAINHAND, tool == Items.AIR ? ItemStack.EMPTY : new ItemStack(tool));
        } else {
            // In Normal Mode, display whatever real tool is in their backpack (if any)
            equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            for (int i = 0; i < backpack.size(); i++) {
                ItemStack st = backpack.getStack(i);
                if (!st.isEmpty() && st.isDamageable()) {
                    equipStack(EquipmentSlot.MAINHAND, st.copy());
                    break;
                }
            }
        }
    }

    public void updateDisplayName() {
        String originLabel = getOriginLabel();
        String activity = getActivityKey();
        var badge = Text.literal(getColonistName() + " [")
                .append(getJob().getDisplayName())
                .append(Text.literal(" Lv." + getSkillLevel()));
        if (originLabel != null && !originLabel.isBlank()) {
            badge.append(Text.literal(" \u2022 " + originLabel));
        }
        if (activity != null && !activity.isBlank() && !activity.equals("status.fabriccolonies.idle")) {
            badge.append(Text.literal(" \u2022 ")).append(Text.translatable(activity));
        }
        badge.append(Text.literal("]"));
        this.setCustomName(badge);
        this.setCustomNameVisible(true);
    }

    public int getHunger() {
        return hunger;
    }

    public void setHunger(int hunger) {
        this.hunger = Math.max(0, Math.min(20, hunger));
    }

    /** True for ready-to-eat foods (Bread, Apple, Baked Potato, Cooked Meat/Fish, Golden Carrot, Berry, etc.; NOT raw meat/fish!). */
    public static boolean isReadyToEatMeal(ItemStack st) {
        if (st.isEmpty() || st.get(DataComponentTypes.FOOD) == null) return false;
        Item it = st.getItem();
        if (it == Items.BEEF || it == Items.PORKCHOP || it == Items.MUTTON || it == Items.CHICKEN
                || it == Items.RABBIT || it == Items.COD || it == Items.SALMON
                || it == Items.ROTTEN_FLESH || it == Items.SPIDER_EYE || it == Items.PUFFERFISH
                || it == Items.POISONOUS_POTATO || it == Items.POTATO) {
            return false;
        }
        return true;
    }

    public boolean tryEatMealFromBackpack(ServerWorld sw) {
        ItemStack meal = consumeOneMatchingFromBackpack(ColonistEntity::isReadyToEatMeal);
        if (meal.isEmpty()) return false;
        this.hunger = Math.min(20, this.hunger + 8);
        this.heal(6.0f);
        this.playSound(SoundEvents.ENTITY_GENERIC_EAT, 0.7f, 1.0f);
        sw.spawnParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 1.5, getZ(), 4, 0.25, 0.25, 0.25, 0.03);
        return true;
    }

    public String buildHungerBarVisual() {
        int filled = Math.max(0, Math.min(10, (hunger + 1) / 2));
        return "\u2588".repeat(filled) + "\u2591".repeat(10 - filled);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) {
            if (rallyTicks > 0) rallyTicks--;
            if (materialReminderCooldown > 0) materialReminderCooldown--;
            if (supplyReminderCooldown > 0) supplyReminderCooldown--;

            // Gentle hunger drain: ~1 point every 3200 ticks (~2.6 mins) -> eats 1 meal every ~15-20 mins!
            hungerTickCounter++;
            if (hungerTickCounter >= 3200) {
                hungerTickCounter = 0;
                if (hunger > 0) hunger--;
            }

            if (age % 100 == 0 && hunger >= 14 && getHealth() < getMaxHealth()) {
                heal(1.0f);
            }
            if (age % 20 == 0 && getWorld() instanceof ServerWorld sw) {
                if (hunger <= 12 || (getHealth() < getMaxHealth() - 4.0f && hunger <= 18)) {
                    if (!tryEatMealFromBackpack(sw) && workHutPos != null
                            && this.getBlockPos().getSquaredDistance(workHutPos) <= 36.0
                            && sw.getBlockEntity(workHutPos) instanceof HutBlockEntity hutBe) {
                        ItemStack pulled = hutBe.extractMatching(ColonistEntity::isReadyToEatMeal, 4);
                        if (!pulled.isEmpty()) {
                            addToBackpack(pulled);
                            tryEatMealFromBackpack(sw);
                        }
                    }
                }
                if (getJob() == ColonistJob.GUARD && getTarget() != null && getTarget().isAlive()) {
                    setActivityKey("status.fabriccolonies.fighting");
                }

                // Vanilla Villager-like mob hostility: Zombies (Zombie/Husk/Drowned) & Illagers (Pillager/Vindicator/Evoker)
                // can target colonists, while Creepers NEVER target or explode on colonists!
                Box threatBox = this.getBoundingBox().expand(14.0, 6.0, 14.0);
                List<MobEntity> mobs = sw.getEntitiesByClass(MobEntity.class, threatBox,
                        m -> m.isAlive()
                                && m.getTarget() == null
                                && (m instanceof ZombieEntity || m instanceof RaiderEntity)
                                && m.canSee(this));
                for (MobEntity mob : mobs) {
                    mob.setTarget(this);
                }

                // Endermen NEVER aggro onto colonists
                List<EndermanEntity> endermen = sw.getEntitiesByClass(EndermanEntity.class, threatBox,
                        em -> em.isAlive() && em.getTarget() == this);
                for (EndermanEntity em : endermen) {
                    em.setTarget(null);
                }

                // Lumberjacks & Couriers pick up dropped Saplings, Apples, and Sticks from the ground!
                if ((getJob() == ColonistJob.LUMBERJACK || getJob() == ColonistJob.COURIER) && !isBackpackNearlyFull()) {
                    Box pickupBox = this.getBoundingBox().expand(5.5, 2.5, 5.5);
                    List<ItemEntity> drops = sw.getEntitiesByClass(ItemEntity.class, pickupBox,
                            ie -> ie.isAlive() && !ie.cannotPickup() && isForageableDrop(ie.getStack()));
                    for (ItemEntity ie : drops) {
                        if (isBackpackNearlyFull()) break;
                        ItemStack stack = ie.getStack();
                        ItemStack rem = addToBackpack(stack);
                        if (rem.getCount() < stack.getCount()) {
                            playSound(SoundEvents.ENTITY_ITEM_PICKUP, 0.35f, 1.1f);
                            if (rem.isEmpty()) ie.discard();
                            else ie.setStack(rem);
                        }
                    }
                }

                // Guards collect mob drops (Rotten Flesh, Bones, Arrows, String, Gunpowder, etc.) & deposit to Guard Tower!
                if (getJob() == ColonistJob.GUARD && !isBackpackNearlyFull()) {
                    Box lootBox = this.getBoundingBox().expand(6.5, 3.0, 6.5);
                    List<ItemEntity> drops = sw.getEntitiesByClass(ItemEntity.class, lootBox,
                            ie -> ie.isAlive() && !ie.cannotPickup() && isGuardMobLoot(ie.getStack()));
                    for (ItemEntity ie : drops) {
                        if (isBackpackNearlyFull()) break;
                        ItemStack stack = ie.getStack();
                        ItemStack rem = addToBackpack(stack);
                        if (rem.getCount() < stack.getCount()) {
                            playSound(SoundEvents.ENTITY_ITEM_PICKUP, 0.35f, 1.1f);
                            if (rem.isEmpty()) ie.discard();
                            else ie.setStack(rem);
                        }
                    }
                }

                ColonyIntegrationApi.fireColonistTick(sw, this);
            }
        }
    }

    @Override
    public boolean tryAttack(net.minecraft.entity.Entity target) {
        boolean hit = super.tryAttack(target);
        if (hit && target instanceof LivingEntity living) {
            ColonyIntegrationApi.fireColonistAttack(this, living);
        }
        return hit;
    }

    public static boolean isForageableDrop(ItemStack st) {
        return !st.isEmpty() && (st.isIn(net.minecraft.registry.tag.ItemTags.SAPLINGS)
                || st.isOf(Items.APPLE)
                || st.isOf(Items.STICK));
    }

    public static boolean isGuardMobLoot(ItemStack st) {
        if (st.isEmpty()) return false;
        Item it = st.getItem();
        return it == Items.ROTTEN_FLESH || it == Items.BONE || it == Items.ARROW || it == Items.STRING
                || it == Items.GUNPOWDER || it == Items.SPIDER_EYE || it == Items.SLIME_BALL
                || it == Items.ENDER_PEARL || it == Items.EMERALD || it == Items.IRON_INGOT
                || it == Items.IRON_NUGGET || it == Items.GOLD_NUGGET || it == Items.PHANTOM_MEMBRANE
                || it == Items.GLASS_BOTTLE || it == Items.REDSTONE || it == Items.GLOWSTONE_DUST
                || it == Items.FEATHER || it == Items.LEATHER || it == Items.SUGAR || it == Items.STICK;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (!ColonyConfig.get().allowFriendlyFireOnColonists && source.getAttacker() instanceof PlayerEntity) {
            return false;
        }
        // Endermen never attack colonists
        if (source.getAttacker() instanceof EndermanEntity) {
            return false;
        }
        // Safe descent from Lumberjack's own Scaffolding tower
        if (source.isOf(DamageTypes.FALL) && getJob() == ColonistJob.LUMBERJACK) {
            return false;
        }
        // Only rescue from actual inside-block suffocation (never teleport to roofs!)
        if (source.isOf(DamageTypes.IN_WALL) && getWorld() instanceof ServerWorld sw) {
            BlockPos cur = getBlockPos();
            for (int dy = 1; dy <= 3; dy++) {
                BlockPos up = cur.up(dy);
                if (sw.getBlockState(up).isAir() && sw.getBlockState(up.up()).isAir()) {
                    this.refreshPositionAndAngles(up.getX() + 0.5, up.getY(), up.getZ() + 0.5, getYaw(), getPitch());
                    return false;
                }
            }
            return false;
        }
        if (ColonyIntegrationApi.shouldCancelDamage(this, source, amount)) {
            return false;
        }
        return super.damage(source, amount);
    }

    @Override
    public void onDeath(DamageSource damageSource) {
        if (!getWorld().isClient && getWorld() instanceof ServerWorld sw && getColonyId() > 0) {
            ColonyManager manager = ColonyManager.get(sw);
            ColonyData colony = manager.getColony(getColonyId());
            if (colony != null) {
                String cause;
                if (damageSource.getAttacker() != null) {
                    cause = damageSource.getAttacker().getDisplayName().getString();
                } else if (damageSource.getSource() != null) {
                    cause = damageSource.getSource().getDisplayName().getString();
                } else {
                    cause = damageSource.getName();
                }
                long day = sw.getTimeOfDay() / 24000L;
                BlockPos dp = getBlockPos().toImmutable();
                colony.addDeathRecord(new DeathRecord(
                        getColonistName(), getJob().getId(), getSkillLevel(), dp, cause, day));
                colony.resolveAllRequestsFor(getUuid());
                manager.markDirty();

                ColonyManager.notifyOwner(sw, colony, Text.translatable(
                        "message.fabriccolonies.colonist_died",
                        getColonistName(),
                        getJob().getDisplayName(),
                        cause,
                        dp.getX(), dp.getY(), dp.getZ()
                ).formatted(Formatting.RED));
            }
            // Drop real backpack items so player never loses tools or mined ores!
            ItemScatterer.spawn(sw, getBlockPos(), backpack);
            backpack.clear();
        }
        super.onDeath(damageSource);
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        if (!getWorld().isClient) {
            if (!stack.isEmpty() && stack.get(DataComponentTypes.FOOD) != null) {
                if (!player.getAbilities().creativeMode) {
                    stack.decrement(1);
                }
                this.hunger = Math.min(20, this.hunger + 8);
                heal(8.0f);
                playSound(SoundEvents.ENTITY_GENERIC_EAT, 0.8f, 1.0f);
                if (getWorld() instanceof ServerWorld sw) {
                    sw.spawnParticles(ParticleTypes.HEART, getX(), getY() + 1.6, getZ(), 5, 0.3, 0.3, 0.3, 0.05);
                    if (getColonyId() > 0 && this.hunger > 4) {
                        ColonyManager mgr = ColonyManager.get(sw);
                        ColonyData col = mgr.getColony(getColonyId());
                        if (col != null && col.resolveRequest(getUuid(), "supply.fabriccolonies.food")) {
                            mgr.markDirty();
                        }
                    }
                }
                player.sendMessage(Text.translatable("message.fabriccolonies.colonist_fed_hunger",
                        getColonistName(), this.hunger).formatted(Formatting.GREEN), true);
                return ActionResult.SUCCESS;
            }

            if (player.isSneaking()) {
                String hutInfo = workHutPos != null ? workHutPos.toShortString() : "-";
                player.sendMessage(Text.translatable(
                        "message.fabriccolonies.colonist_info_bag",
                        getColonistName(),
                        getJob().getDisplayName(),
                        getSkillLevel(),
                        Math.round(getHealth()),
                        Math.round(getMaxHealth()),
                        countBackpackOccupiedSlots(),
                        BACKPACK_SIZE,
                        hutInfo
                ).formatted(Formatting.AQUA), false);
                return ActionResult.SUCCESS;
            }

            // Open the colonist's 4x9 (36-slot) inventory with their live Hunger Bar right in the header!
            Text invTitle = Text.literal(getColonistName() + " (")
                    .append(getJob().getDisplayName())
                    .append(Text.literal(") [" + buildHungerBarVisual() + " " + hunger + "/20]"));
            player.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                    (syncId, playerInventory, p) -> new GenericContainerScreenHandler(
                            ScreenHandlerType.GENERIC_9X4, syncId, playerInventory, this.backpack, 4),
                    invTitle
            ));
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public boolean cannotDespawn() {
        return true;
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putString("ColonistName", getColonistName());
        nbt.putString("JobId", getJob().getId());
        nbt.putInt("SkillLevel", getSkillLevel());
        nbt.putInt("SkillXp", skillXp);
        nbt.putInt("ColonyId", getColonyId());
        if (!getOriginId().isEmpty()) {
            nbt.putString("OriginId", getOriginId());
            nbt.putString("OriginLabel", getOriginLabel());
        }
        if (workHutPos != null) {
            nbt.putLong("WorkHutPos", workHutPos.asLong());
        }
        if (protectTargetUuid != null) {
            nbt.putUuid("ProtectTargetUuid", protectTargetUuid);
        }
        nbt.putInt("AssignedZoneId", assignedZoneId);
        nbt.putBoolean("WorkWithoutGuard", workWithoutGuard);
        nbt.putInt("Hunger", hunger);
        NbtCompound bagNbt = new NbtCompound();
        DefaultedList<ItemStack> items = DefaultedList.ofSize(BACKPACK_SIZE, ItemStack.EMPTY);
        for (int i = 0; i < BACKPACK_SIZE; i++) {
            items.set(i, backpack.getStack(i));
        }
        Inventories.writeNbt(bagNbt, items, getRegistryManager());
        nbt.put("Backpack", bagNbt);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("ColonistName")) {
            this.dataTracker.set(COLONIST_NAME, nbt.getString("ColonistName"));
        }
        if (nbt.contains("JobId")) {
            this.dataTracker.set(JOB_ID, nbt.getString("JobId"));
        }
        if (nbt.contains("SkillLevel")) {
            this.dataTracker.set(SKILL_LEVEL, Math.max(1, nbt.getInt("SkillLevel")));
        }
        this.skillXp = nbt.getInt("SkillXp");
        if (nbt.contains("ColonyId")) {
            this.dataTracker.set(COLONY_ID, nbt.getInt("ColonyId"));
        }
        if (nbt.contains("OriginId")) {
            this.dataTracker.set(ORIGIN_ID, nbt.getString("OriginId"));
        }
        if (nbt.contains("OriginLabel")) {
            this.dataTracker.set(ORIGIN_LABEL, nbt.getString("OriginLabel"));
        }
        this.workHutPos = nbt.contains("WorkHutPos") ? BlockPos.fromLong(nbt.getLong("WorkHutPos")) : null;
        this.protectTargetUuid = nbt.containsUuid("ProtectTargetUuid") ? nbt.getUuid("ProtectTargetUuid") : null;
        this.assignedZoneId = Math.max(0, nbt.getInt("AssignedZoneId"));
        this.workWithoutGuard = nbt.getBoolean("WorkWithoutGuard");
        this.hunger = nbt.contains("Hunger") ? Math.max(0, Math.min(20, nbt.getInt("Hunger"))) : 20;
        if (nbt.contains("Backpack")) {
            DefaultedList<ItemStack> items = DefaultedList.ofSize(BACKPACK_SIZE, ItemStack.EMPTY);
            Inventories.readNbt(nbt.getCompound("Backpack"), items, getRegistryManager());
            for (int i = 0; i < BACKPACK_SIZE; i++) {
                backpack.setStack(i, items.get(i));
            }
        }
        updateDisplayName();
    }
}

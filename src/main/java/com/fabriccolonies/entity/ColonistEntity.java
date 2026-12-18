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
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.*;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.Containers;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.ChatFormatting;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.NonNullList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

public class ColonistEntity extends PathfinderMob {
    public static final int BACKPACK_SIZE = 36; // 4x9 full player-size inventory!

    private static final EntityDataAccessor<String> COLONIST_NAME =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> JOB_ID =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> SKILL_LEVEL =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> COLONY_ID =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> ORIGIN_ID =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> ORIGIN_LABEL =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> ACTIVITY_KEY =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.STRING);

    private final SimpleContainer backpack = new SimpleContainer(BACKPACK_SIZE);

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

    public ColonistEntity(EntityType<? extends PathfinderMob> entityType, Level world) {
        super(entityType, world);
        if (this.getNavigation() instanceof GroundPathNavigation mobNav) {
            mobNav.setCanOpenDoors(true);
        }
        this.setCanPickUpLoot(false);
    }

    public static AttributeSupplier.Builder createColonistAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 24.0)
                .add(Attributes.MOVEMENT_SPEED, 0.32)
                .add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.FOLLOW_RANGE, 64.0)
                .add(Attributes.ARMOR, 2.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(COLONIST_NAME, "Colonist");
        builder.define(JOB_ID, ColonistJob.UNEMPLOYED.getId());
        builder.define(SKILL_LEVEL, 1);
        builder.define(COLONY_ID, -1);
        builder.define(ORIGIN_ID, "");
        builder.define(ORIGIN_LABEL, "");
        builder.define(ACTIVITY_KEY, "status.fabriccolonies.idle");
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true) {
            @Override
            public boolean canUse() {
                return getJob() == ColonistJob.GUARD && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return getJob() == ColonistJob.GUARD && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(3, new GuardPatrolGoal(this));
        this.goalSelector.addGoal(4, new ColonistRestAtNightGoal(this));
        this.goalSelector.addGoal(5, new ColonistWorkGoal(this));
        this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.75));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0f));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                if (getJob() != ColonistJob.GUARD) return false;
                LivingEntity attacker = getLastHurtByMob();
                if (attacker instanceof Player || attacker instanceof ColonistEntity
                        || attacker instanceof Creeper || attacker instanceof Enderman) return false;
                return super.canUse();
            }
        });
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(
                this,
                Monster.class,
                10,
                true,
                false,
                (entity, sl) -> getJob() == ColonistJob.GUARD && entity.isAlive()
                        && !(entity instanceof Creeper)
                        && !(entity instanceof Enderman)
        ));
    }

    public void initializeForColony(int colonyId, RandomSource random) {
        initializeForColony(colonyId, random, java.util.Set.of());
    }

    public void initializeForColony(int colonyId, RandomSource random, java.util.Set<String> usedNames) {
        this.entityData.set(COLONY_ID, colonyId);
        this.entityData.set(COLONIST_NAME, com.fabriccolonies.colony.ColonistNames.pickUniqueName(usedNames, random));
        this.entityData.set(JOB_ID, ColonistJob.UNEMPLOYED.getId());
        this.entityData.set(SKILL_LEVEL, 1);
        updateDisplayName();
        refreshEquipment(1);
    }

    // ==================== REAL BACKPACK INVENTORY ====================
    public SimpleContainer getBackpack() {
        return backpack;
    }

    public ItemStack addToBackpack(ItemStack stack) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        return backpack.addItem(stack.copy());
    }

    public boolean isBackpackNearlyFull() {
        int filled = 0;
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            if (!backpack.getItem(i).isEmpty()) filled++;
        }
        return filled >= BACKPACK_SIZE - 4;
    }

    public boolean hasLootToDeposit(Predicate<ItemStack> keepPredicate) {
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            ItemStack st = backpack.getItem(i);
            if (!st.isEmpty() && !keepPredicate.test(st)) {
                return true;
            }
        }
        return false;
    }

    public int countInBackpack(Item item) {
        int total = 0;
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            ItemStack st = backpack.getItem(i);
            if (!st.isEmpty() && st.is(item)) total += st.getCount();
        }
        return total;
    }

    public int countInBackpack(Predicate<ItemStack> pred) {
        int total = 0;
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            ItemStack st = backpack.getItem(i);
            if (!st.isEmpty() && pred.test(st)) total += st.getCount();
        }
        return total;
    }

    public boolean hasInBackpack(Predicate<ItemStack> pred) {
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            ItemStack st = backpack.getItem(i);
            if (!st.isEmpty() && pred.test(st)) return true;
        }
        return false;
    }

    public boolean consumeFromBackpack(Item item, int count) {
        if (countInBackpack(item) < count) return false;
        int left = count;
        for (int i = 0; i < backpack.getContainerSize() && left > 0; i++) {
            ItemStack st = backpack.getItem(i);
            if (!st.isEmpty() && st.is(item)) {
                int take = Math.min(left, st.getCount());
                st.shrink(take);
                if (st.isEmpty()) backpack.setItem(i, ItemStack.EMPTY);
                left -= take;
            }
        }
        return true;
    }

    public ItemStack consumeOneMatchingFromBackpack(Predicate<ItemStack> pred) {
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            ItemStack st = backpack.getItem(i);
            if (!st.isEmpty() && pred.test(st)) {
                ItemStack one = st.split(1);
                if (st.isEmpty()) backpack.setItem(i, ItemStack.EMPTY);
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
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            ItemStack st = backpack.getItem(i);
            if (!st.isEmpty() && toolPred.test(st)) {
                setItemSlot(EquipmentSlot.MAINHAND, st.copy());
                if (damageTool && !freeMode && st.isDamageableItem()) {
                    int nextDmg = st.getDamageValue() + 1;
                    if (nextDmg >= st.getMaxDamage()) {
                        backpack.setItem(i, ItemStack.EMPTY);
                        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                        playSound(SoundEvents.ITEM_BREAK.value(), 0.8f, 1.0f);
                    } else {
                        st.setDamageValue(nextDmg);
                    }
                }
                return true;
            }
        }
        if (freeMode) {
            Item def = getJob().getDefaultTool();
            setItemSlot(EquipmentSlot.MAINHAND, def == Items.AIR ? ItemStack.EMPTY : new ItemStack(def));
            return true;
        }
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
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

        for (int i = 0; i < backpack.getContainerSize(); i++) {
            ItemStack st = backpack.getItem(i);
            if (st.isEmpty()) continue;

            // Every colonist keeps up to 4 ready-to-eat meals in their 4x9 backpack for lunch!
            if (isReadyToEatMeal(st) && keptFood < 4) {
                int keep = Math.min(st.getCount(), 4 - keptFood);
                keptFood += keep;
                if (keep == st.getCount()) continue;
                ItemStack surplus = st.split(st.getCount() - keep);
                ItemStack rem = hutBe.insertStack(surplus);
                if (!rem.isEmpty()) st.grow(rem.getCount());
                else moved++;
                continue;
            }

            if (keepPredicate.test(st)) {
                if (st.isDamageableItem()) {
                    // Keep 1 of each distinct tool type (e.g. Herder keeps BOTH 1 Axe AND 1 Shears!)
                    if (keptToolClasses.add(st.getItem().getClass())) { continue; }
                } else if (st.is(Items.COBBLESTONE) || st.is(Items.COBBLED_DEEPSLATE)) {
                    if (keptStone < 32) {
                        int keep = Math.min(st.getCount(), 32 - keptStone);
                        keptStone += keep;
                        if (keep == st.getCount()) continue;
                        ItemStack surplus = st.split(st.getCount() - keep);
                        ItemStack rem = hutBe.insertStack(surplus);
                        if (!rem.isEmpty()) st.grow(rem.getCount());
                        else moved++;
                        continue;
                    }
                } else if (st.is(Items.TORCH)) {
                    if (keptTorches < 32) {
                        int keep = Math.min(st.getCount(), 32 - keptTorches);
                        keptTorches += keep;
                        if (keep == st.getCount()) continue;
                        ItemStack surplus = st.split(st.getCount() - keep);
                        ItemStack rem = hutBe.insertStack(surplus);
                        if (!rem.isEmpty()) st.grow(rem.getCount());
                        else moved++;
                        continue;
                    }
                } else if (st.is(Items.DIRT)) {
                    if (keptDirt < 32) {
                        int keep = Math.min(st.getCount(), 32 - keptDirt);
                        keptDirt += keep;
                        if (keep == st.getCount()) continue;
                        ItemStack surplus = st.split(st.getCount() - keep);
                        ItemStack rem = hutBe.insertStack(surplus);
                        if (!rem.isEmpty()) st.grow(rem.getCount());
                        else moved++;
                        continue;
                    }
                } else if (st.is(Items.WHEAT_SEEDS) || st.is(Items.CARROT) || st.is(Items.POTATO) || st.is(Items.BEETROOT_SEEDS)) {
                    if (keptSeeds < 16) {
                        int keep = Math.min(st.getCount(), 16 - keptSeeds);
                        keptSeeds += keep;
                        if (keep == st.getCount()) continue;
                        ItemStack surplus = st.split(st.getCount() - keep);
                        ItemStack rem = hutBe.insertStack(surplus);
                        if (!rem.isEmpty()) st.grow(rem.getCount());
                        else moved++;
                        continue;
                    }
                } else if (st.is(Items.WATER_BUCKET)) {
                    if (keptBuckets < 4) { keptBuckets++; continue; }
                } else if (st.is(Items.SCAFFOLDING)) {
                    if (keptScaffolding < 32) {
                        int keep = Math.min(st.getCount(), 32 - keptScaffolding);
                        keptScaffolding += keep;
                        if (keep == st.getCount()) continue;
                        ItemStack surplus = st.split(st.getCount() - keep);
                        ItemStack rem = hutBe.insertStack(surplus);
                        if (!rem.isEmpty()) st.grow(rem.getCount());
                        else moved++;
                        continue;
                    }
                } else if (st.is(net.minecraft.tags.ItemTags.SAPLINGS)) {
                    if (keptSaplings < 16) {
                        int keep = Math.min(st.getCount(), 16 - keptSaplings);
                        keptSaplings += keep;
                        if (keep == st.getCount()) continue;
                        ItemStack surplus = st.split(st.getCount() - keep);
                        ItemStack rem = hutBe.insertStack(surplus);
                        if (!rem.isEmpty()) st.grow(rem.getCount());
                        else moved++;
                        continue;
                    }
                }
            }

            ItemStack leftover = hutBe.insertStack(st);
            if (leftover.getCount() != st.getCount()) {
                backpack.setItem(i, leftover);
                moved++;
            }
        }
        return moved;
    }

    public int countBackpackOccupiedSlots() {
        int c = 0;
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            if (!backpack.getItem(i).isEmpty()) c++;
        }
        return c;
    }

    // ==================== GETTERS / SETTERS ====================
    public String getColonistName() {
        return this.entityData.get(COLONIST_NAME);
    }

    public void setColonistName(String name) {
        this.entityData.set(COLONIST_NAME, name);
        updateDisplayName();
    }

    public ColonistJob getJob() {
        return ColonistJob.byId(this.entityData.get(JOB_ID));
    }

    public void setJob(ColonistJob job, @Nullable BlockPos hutPos) {
        this.entityData.set(JOB_ID, job.getId());
        this.workHutPos = hutPos != null ? hutPos.immutable() : null;
        updateDisplayName();
        refreshEquipment(getHutLevelOrDefault());
    }

    public int getSkillLevel() {
        return this.entityData.get(SKILL_LEVEL);
    }

    public int getColonyId() {
        return this.entityData.get(COLONY_ID);
    }

    public String getOriginId() {
        return this.entityData.get(ORIGIN_ID);
    }

    public String getOriginLabel() {
        return this.entityData.get(ORIGIN_LABEL);
    }

    public void setOrigin(String originId, String originLabel) {
        this.entityData.set(ORIGIN_ID, originId != null ? originId : "");
        this.entityData.set(ORIGIN_LABEL, originLabel != null ? originLabel : "");
        updateDisplayName();
    }

    public String getActivityKey() {
        return this.entityData.get(ACTIVITY_KEY);
    }

    public void setActivityKey(String key) {
        String safe = (key == null || key.isBlank()) ? "status.fabriccolonies.idle" : key;
        if (!safe.equals(this.entityData.get(ACTIVITY_KEY))) {
            this.entityData.set(ACTIVITY_KEY, safe);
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
        this.rallyPos = pos.immutable();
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
            this.entityData.set(SKILL_LEVEL, newLevel);
            updateDisplayName();
            if (level() instanceof ServerLevel sw) {
                sw.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 1.5, getZ(), 8, 0.4, 0.4, 0.4, 0.05);
            }
            refreshEquipment(getHutLevelOrDefault());
        }
    }

    private int getHutLevelOrDefault() {
        if (level() instanceof ServerLevel sw && getColonyId() > 0 && workHutPos != null) {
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

        setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
        setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);

        boolean hasBlacksmith = false;
        boolean freeMode = true;
        if (level() instanceof ServerLevel sw && getColonyId() > 0) {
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
            setItemSlot(EquipmentSlot.MAINHAND, sword);

            if (tier == 1) {
                setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
            } else if (tier == 2) {
                setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CHAINMAIL_HELMET));
                setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.CHAINMAIL_CHESTPLATE));
                setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.CHAINMAIL_LEGGINGS));
            } else if (tier == 3) {
                setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
            } else {
                setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
                setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
                setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
            }

            double guardHealth = 28.0 + tier * 4.0 + skill * 1.5;
            double guardDamage = 4.0 + tier * 1.5 + skill * 0.5;
            if (getAttribute(Attributes.MAX_HEALTH) != null) {
                getAttribute(Attributes.MAX_HEALTH).setBaseValue(guardHealth);
                if (getHealth() < getMaxHealth()) setHealth((float) guardHealth);
            }
            if (getAttribute(Attributes.ATTACK_DAMAGE) != null) {
                getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(guardDamage);
            }
        } else if (freeMode) {
            Item tool = job.getDefaultTool();
            if (hasBlacksmith) {
                if (tool == Items.IRON_AXE) tool = Items.DIAMOND_AXE;
                else if (tool == Items.IRON_PICKAXE) tool = Items.DIAMOND_PICKAXE;
                else if (tool == Items.IRON_SHOVEL) tool = Items.DIAMOND_SHOVEL;
                else if (tool == Items.IRON_HOE) tool = Items.DIAMOND_HOE;
            }
            setItemSlot(EquipmentSlot.MAINHAND, tool == Items.AIR ? ItemStack.EMPTY : new ItemStack(tool));
        } else {
            // In Normal Mode, display whatever real tool is in their backpack (if any)
            setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            for (int i = 0; i < backpack.getContainerSize(); i++) {
                ItemStack st = backpack.getItem(i);
                if (!st.isEmpty() && st.isDamageableItem()) {
                    setItemSlot(EquipmentSlot.MAINHAND, st.copy());
                    break;
                }
            }
        }
    }

    public void updateDisplayName() {
        String originLabel = getOriginLabel();
        String activity = getActivityKey();
        var badge = Component.literal(getColonistName() + " [")
                .append(getJob().getDisplayName())
                .append(Component.literal(" Lv." + getSkillLevel()));
        if (originLabel != null && !originLabel.isBlank()) {
            badge.append(Component.literal(" \u2022 " + originLabel));
        }
        if (activity != null && !activity.isBlank() && !activity.equals("status.fabriccolonies.idle")) {
            badge.append(Component.literal(" \u2022 ")).append(Component.translatable(activity));
        }
        badge.append(Component.literal("]"));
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
        if (st.isEmpty() || st.get(DataComponents.FOOD) == null) return false;
        Item it = st.getItem();
        if (it == Items.BEEF || it == Items.PORKCHOP || it == Items.MUTTON || it == Items.CHICKEN
                || it == Items.RABBIT || it == Items.COD || it == Items.SALMON
                || it == Items.ROTTEN_FLESH || it == Items.SPIDER_EYE || it == Items.PUFFERFISH
                || it == Items.POISONOUS_POTATO || it == Items.POTATO) {
            return false;
        }
        return true;
    }

    public boolean tryEatMealFromBackpack(ServerLevel sw) {
        ItemStack meal = consumeOneMatchingFromBackpack(ColonistEntity::isReadyToEatMeal);
        if (meal.isEmpty()) return false;
        this.hunger = Math.min(20, this.hunger + 8);
        this.heal(6.0f);
        this.playSound(SoundEvents.GENERIC_EAT.value(), 0.7f, 1.0f);
        sw.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 1.5, getZ(), 4, 0.25, 0.25, 0.25, 0.03);
        return true;
    }

    public String buildHungerBarVisual() {
        int filled = Math.max(0, Math.min(10, (hunger + 1) / 2));
        return "\u2588".repeat(filled) + "\u2591".repeat(10 - filled);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            if (rallyTicks > 0) rallyTicks--;
            if (materialReminderCooldown > 0) materialReminderCooldown--;
            if (supplyReminderCooldown > 0) supplyReminderCooldown--;

            // Gentle hunger drain: ~1 point every 3200 ticks (~2.6 mins) -> eats 1 meal every ~15-20 mins!
            hungerTickCounter++;
            if (hungerTickCounter >= 3200) {
                hungerTickCounter = 0;
                if (hunger > 0) hunger--;
            }

            if (tickCount % 100 == 0 && hunger >= 14 && getHealth() < getMaxHealth()) {
                heal(1.0f);
            }
            if (tickCount % 20 == 0 && level() instanceof ServerLevel sw) {
                if (hunger <= 12 || (getHealth() < getMaxHealth() - 4.0f && hunger <= 18)) {
                    if (!tryEatMealFromBackpack(sw) && workHutPos != null
                            && this.blockPosition().distSqr(workHutPos) <= 36.0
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
                AABB threatBox = this.getBoundingBox().inflate(14.0, 6.0, 14.0);
                List<Mob> mobs = sw.getEntitiesOfClass(Mob.class, threatBox,
                        m -> m.isAlive()
                                && m.getTarget() == null
                                && (m instanceof Zombie || m instanceof Raider)
                                && m.hasLineOfSight(this));
                for (Mob mob : mobs) {
                    mob.setTarget(this);
                }

                // Endermen NEVER aggro onto colonists
                List<Enderman> endermen = sw.getEntitiesOfClass(Enderman.class, threatBox,
                        em -> em.isAlive() && em.getTarget() == this);
                for (Enderman em : endermen) {
                    em.setTarget(null);
                }

                // Lumberjacks & Couriers pick up dropped Saplings, Apples, and Sticks from the ground!
                if ((getJob() == ColonistJob.LUMBERJACK || getJob() == ColonistJob.COURIER) && !isBackpackNearlyFull()) {
                    AABB pickupBox = this.getBoundingBox().inflate(5.5, 2.5, 5.5);
                    List<ItemEntity> drops = sw.getEntitiesOfClass(ItemEntity.class, pickupBox,
                            ie -> ie.isAlive() && !ie.hasPickUpDelay() && isForageableDrop(ie.getItem()));
                    for (ItemEntity ie : drops) {
                        if (isBackpackNearlyFull()) break;
                        ItemStack stack = ie.getItem();
                        ItemStack rem = addToBackpack(stack);
                        if (rem.getCount() < stack.getCount()) {
                            playSound(SoundEvents.ITEM_PICKUP, 0.35f, 1.1f);
                            if (rem.isEmpty()) ie.discard();
                            else ie.setItem(rem);
                        }
                    }
                }

                // Guards collect mob drops (Rotten Flesh, Bones, Arrows, String, Gunpowder, etc.) & deposit to Guard Tower!
                if (getJob() == ColonistJob.GUARD && !isBackpackNearlyFull()) {
                    AABB lootBox = this.getBoundingBox().inflate(6.5, 3.0, 6.5);
                    List<ItemEntity> drops = sw.getEntitiesOfClass(ItemEntity.class, lootBox,
                            ie -> ie.isAlive() && !ie.hasPickUpDelay() && isGuardMobLoot(ie.getItem()));
                    for (ItemEntity ie : drops) {
                        if (isBackpackNearlyFull()) break;
                        ItemStack stack = ie.getItem();
                        ItemStack rem = addToBackpack(stack);
                        if (rem.getCount() < stack.getCount()) {
                            playSound(SoundEvents.ITEM_PICKUP, 0.35f, 1.1f);
                            if (rem.isEmpty()) ie.discard();
                            else ie.setItem(rem);
                        }
                    }
                }

                ColonyIntegrationApi.fireColonistTick(sw, this);
            }
        }
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, net.minecraft.world.entity.Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit && target instanceof LivingEntity living) {
            ColonyIntegrationApi.fireColonistAttack(this, living);
        }
        return hit;
    }

    public static boolean isForageableDrop(ItemStack st) {
        return !st.isEmpty() && (st.is(net.minecraft.tags.ItemTags.SAPLINGS)
                || st.is(Items.APPLE)
                || st.is(Items.STICK));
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
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (!ColonyConfig.get().allowFriendlyFireOnColonists && source.getEntity() instanceof Player) {
            return false;
        }
        if (source.getEntity() instanceof Enderman) {
            return false;
        }
        if (source.is(DamageTypes.FALL) && getJob() == ColonistJob.LUMBERJACK) {
            return false;
        }
        if (source.is(DamageTypes.IN_WALL)) {
            BlockPos cur = blockPosition();
            for (int dy = 1; dy <= 3; dy++) {
                BlockPos up = cur.above(dy);
                if (level.getBlockState(up).isAir() && level.getBlockState(up.above()).isAir()) {
                    this.snapTo(up.getX() + 0.5, up.getY(), up.getZ() + 0.5, getYRot(), getXRot());
                    return false;
                }
            }
            return false;
        }
        if (ColonyIntegrationApi.shouldCancelDamage(this, source, amount)) {
            return false;
        }
        return super.hurtServer(level, source, amount);
    }

    @Override
    public void die(DamageSource damageSource) {
        if (!level().isClientSide() && level() instanceof ServerLevel sw && getColonyId() > 0) {
            ColonyManager manager = ColonyManager.get(sw);
            ColonyData colony = manager.getColony(getColonyId());
            if (colony != null) {
                String cause;
                if (damageSource.getEntity() != null) {
                    cause = damageSource.getEntity().getDisplayName().getString();
                } else if (damageSource.getDirectEntity() != null) {
                    cause = damageSource.getDirectEntity().getDisplayName().getString();
                } else {
                    cause = damageSource.getMsgId();
                }
                long day = sw.getGameTime() / 24000L;
                BlockPos dp = blockPosition().immutable();
                colony.addDeathRecord(new DeathRecord(
                        getColonistName(), getJob().getId(), getSkillLevel(), dp, cause, day));
                colony.resolveAllRequestsFor(getUUID());
                manager.setDirty();

                ColonyManager.notifyOwner(sw, colony, Component.translatable(
                        "message.fabriccolonies.colonist_died",
                        getColonistName(),
                        getJob().getDisplayName(),
                        cause,
                        dp.getX(), dp.getY(), dp.getZ()
                ).withStyle(ChatFormatting.RED));
            }
            Containers.dropContents(sw, blockPosition(), backpack);
            backpack.clearContent();
        }
        super.die(damageSource);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level().isClientSide()) {
            if (!stack.isEmpty() && stack.get(DataComponents.FOOD) != null) {
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                this.hunger = Math.min(20, this.hunger + 8);
                heal(8.0f);
                playSound(SoundEvents.GENERIC_EAT.value(), 0.8f, 1.0f);
                if (level() instanceof ServerLevel sw) {
                    sw.sendParticles(ParticleTypes.HEART, getX(), getY() + 1.6, getZ(), 5, 0.3, 0.3, 0.3, 0.05);
                    if (getColonyId() > 0 && this.hunger > 4) {
                        ColonyManager mgr = ColonyManager.get(sw);
                        ColonyData col = mgr.getColony(getColonyId());
                        if (col != null && col.resolveRequest(getUUID(), "supply.fabriccolonies.food")) {
                            mgr.setDirty();
                        }
                    }
                }
                player.sendOverlayMessage(Component.translatable("message.fabriccolonies.colonist_fed_hunger",
                        getColonistName(), this.hunger).withStyle(ChatFormatting.GREEN));
                return InteractionResult.SUCCESS;
            }

            if (player.isShiftKeyDown()) {
                String hutInfo = workHutPos != null ? workHutPos.toShortString() : "-";
                player.sendSystemMessage(Component.translatable(
                        "message.fabriccolonies.colonist_info_bag",
                        getColonistName(),
                        getJob().getDisplayName(),
                        getSkillLevel(),
                        Math.round(getHealth()),
                        Math.round(getMaxHealth()),
                        countBackpackOccupiedSlots(),
                        BACKPACK_SIZE,
                        hutInfo
                ).withStyle(ChatFormatting.AQUA));
                return InteractionResult.SUCCESS;
            }

            Component invTitle = Component.literal(getColonistName() + " (")
                    .append(getJob().getDisplayName())
                    .append(Component.literal(") [" + buildHungerBarVisual() + " " + hunger + "/20]"));
            player.openMenu(new SimpleMenuProvider(
                    (syncId, playerInventory, p) -> new ChestMenu(
                            MenuType.GENERIC_9x4, syncId, playerInventory, this.backpack, 4),
                    invTitle
            ));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putString("ColonistName", getColonistName());
        output.putString("JobId", getJob().getId());
        output.putInt("SkillLevel", getSkillLevel());
        output.putInt("SkillXp", skillXp);
        output.putInt("ColonyId", getColonyId());
        if (!getOriginId().isEmpty()) {
            output.putString("OriginId", getOriginId());
            output.putString("OriginLabel", getOriginLabel());
        }
        if (workHutPos != null) {
            output.putLong("WorkHutPos", workHutPos.asLong());
        }
        if (protectTargetUuid != null) {
            output.putString("ProtectTargetUuid", protectTargetUuid.toString());
        }
        output.putInt("AssignedZoneId", assignedZoneId);
        output.putBoolean("WorkWithoutGuard", workWithoutGuard);
        output.putInt("Hunger", hunger);
        NonNullList<ItemStack> items = NonNullList.withSize(BACKPACK_SIZE, ItemStack.EMPTY);
        for (int i = 0; i < BACKPACK_SIZE; i++) {
            items.set(i, backpack.getItem(i));
        }
        ContainerHelper.saveAllItems(output, items);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        String name = input.getStringOr("ColonistName", "");
        if (!name.isEmpty()) this.entityData.set(COLONIST_NAME, name);
        String job = input.getStringOr("JobId", "");
        if (!job.isEmpty()) this.entityData.set(JOB_ID, job);
        this.entityData.set(SKILL_LEVEL, Math.max(1, input.getIntOr("SkillLevel", 1)));
        this.skillXp = input.getIntOr("SkillXp", 0);
        this.entityData.set(COLONY_ID, input.getIntOr("ColonyId", -1));
        this.entityData.set(ORIGIN_ID, input.getStringOr("OriginId", ""));
        this.entityData.set(ORIGIN_LABEL, input.getStringOr("OriginLabel", ""));
        long hp = input.getLongOr("WorkHutPos", Long.MIN_VALUE);
        this.workHutPos = hp != Long.MIN_VALUE ? BlockPos.of(hp) : null;
        this.protectTargetUuid = HutRecord.parseUuidSafe(input.getStringOr("ProtectTargetUuid", ""));
        this.assignedZoneId = Math.max(0, input.getIntOr("AssignedZoneId", 0));
        this.workWithoutGuard = input.getBooleanOr("WorkWithoutGuard", false);
        this.hunger = Math.max(0, Math.min(20, input.getIntOr("Hunger", 20)));
        NonNullList<ItemStack> items = NonNullList.withSize(BACKPACK_SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
        for (int i = 0; i < BACKPACK_SIZE; i++) {
            backpack.setItem(i, items.get(i));
        }
        updateDisplayName();
    }
}

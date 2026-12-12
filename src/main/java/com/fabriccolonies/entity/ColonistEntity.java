package com.fabriccolonies.entity;

import com.fabriccolonies.api.ColonyIntegrationApi;
import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.ColonistJob;
import com.fabriccolonies.colony.HutRecord;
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
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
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
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

public class ColonistEntity extends PathAwareEntity {
    private static final String[] NAMES = {
            "Ahmet", "Zeynep", "Kerem", "Elif", "Emir", "Defne", "Mert", "Selin",
            "Deniz", "Arda", "Ece", "Kaan", "Aylin", "Ozan", "Yusuf", "Lina",
            "Alaric", "Elena", "Rowan", "Clara", "Tarik", "Mira", "Bora", "Nehir"
    };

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

    @Nullable
    private BlockPos workHutPos;
    private int skillXp = 0;
    @Nullable
    private BlockPos rallyPos;
    private int rallyTicks = 0;
    private int materialReminderCooldown = 0;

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
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 28.0)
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

        // Guards protect the colony, players, colonists, and friendly MCA villagers from hostile monsters ONLY.
        this.targetSelector.add(1, new RevengeGoal(this) {
            @Override
            public boolean canStart() {
                if (getJob() != ColonistJob.GUARD) return false;
                LivingEntity attacker = getAttacker();
                if (attacker instanceof PlayerEntity || attacker instanceof ColonistEntity) return false;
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
        ));
    }

    public void initializeForColony(int colonyId, Random random) {
        this.dataTracker.set(COLONY_ID, colonyId);
        this.dataTracker.set(COLONIST_NAME, NAMES[random.nextInt(NAMES.length)]);
        this.dataTracker.set(JOB_ID, ColonistJob.UNEMPLOYED.getId());
        this.dataTracker.set(SKILL_LEVEL, 1);
        updateDisplayName();
        refreshEquipment(1);
    }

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

    @Nullable
    public BlockPos getWorkHutPos() {
        return workHutPos;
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

        // Reset armor first
        equipStack(EquipmentSlot.HEAD, ItemStack.EMPTY);
        equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);
        equipStack(EquipmentSlot.LEGS, ItemStack.EMPTY);
        equipStack(EquipmentSlot.FEET, ItemStack.EMPTY);

        if (job == ColonistJob.GUARD) {
            int tier = Math.min(4, Math.max(1, hutLevel));
            ItemStack sword = switch (tier) {
                case 1 -> new ItemStack(Items.STONE_SWORD);
                case 2 -> new ItemStack(Items.IRON_SWORD);
                case 3 -> new ItemStack(Items.IRON_SWORD);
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
        } else {
            equipStack(EquipmentSlot.MAINHAND, job.getDefaultTool() == Items.AIR
                    ? ItemStack.EMPTY
                    : new ItemStack(job.getDefaultTool()));
        }
    }

    public void updateDisplayName() {
        String originLabel = getOriginLabel();
        var badge = Text.literal(getColonistName() + " [")
                .append(getJob().getDisplayName())
                .append(Text.literal(" Lv." + getSkillLevel()));
        if (originLabel != null && !originLabel.isBlank()) {
            badge.append(Text.literal(" \u2022 " + originLabel));
        }
        badge.append(Text.literal("]"));
        this.setCustomName(badge);
        this.setCustomNameVisible(true);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) {
            if (rallyTicks > 0) rallyTicks--;
            if (materialReminderCooldown > 0) materialReminderCooldown--;

            // Gentle passive regen so colonists recover from minor scrapes
            if (age % 100 == 0 && getHealth() < getMaxHealth()) {
                heal(1.0f);
            }
            if (age % 20 == 0 && getWorld() instanceof ServerWorld sw) {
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

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (!ColonyConfig.get().allowFriendlyFireOnColonists && source.getAttacker() instanceof PlayerEntity) {
            return false;
        }
        // Suffocation safety rescue: never let colonists die stuck inside walls during construction
        if (source.isOf(DamageTypes.IN_WALL) && getWorld() instanceof ServerWorld sw) {
            BlockPos safePos = workHutPos != null ? workHutPos.south(4) : getBlockPos().up(2);
            if (!sw.getBlockState(safePos).isAir() || !sw.getBlockState(safePos.up()).isAir()) {
                safePos = sw.getTopPosition(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, safePos);
            }
            this.teleport(safePos.getX() + 0.5, safePos.getY(), safePos.getZ() + 0.5, false);
            return false;
        }
        if (ColonyIntegrationApi.shouldCancelDamage(this, source, amount)) {
            return false;
        }
        return super.damage(source, amount);
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        if (!getWorld().isClient) {
            if (!stack.isEmpty() && stack.get(DataComponentTypes.FOOD) != null) {
                if (!player.getAbilities().creativeMode) {
                    stack.decrement(1);
                }
                heal(8.0f);
                playSound(SoundEvents.ENTITY_GENERIC_EAT, 0.8f, 1.0f);
                if (getWorld() instanceof ServerWorld sw) {
                    sw.spawnParticles(ParticleTypes.HEART, getX(), getY() + 1.6, getZ(), 5, 0.3, 0.3, 0.3, 0.05);
                }
                player.sendMessage(Text.translatable("message.fabriccolonies.colonist_fed", getColonistName())
                        .formatted(Formatting.GREEN), true);
                return ActionResult.SUCCESS;
            }

            String hutInfo = workHutPos != null ? workHutPos.toShortString() : "-";
            player.sendMessage(Text.translatable(
                    "message.fabriccolonies.colonist_info",
                    getColonistName(),
                    getJob().getDisplayName(),
                    getSkillLevel(),
                    Math.round(getHealth()),
                    Math.round(getMaxHealth()),
                    hutInfo
            ).formatted(Formatting.AQUA), false);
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
        updateDisplayName();
    }
}

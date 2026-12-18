package com.fabriccolonies.block;

import com.fabriccolonies.colony.BuildOrder;
import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.HutRecord;
import com.fabriccolonies.colony.HutType;
import com.fabriccolonies.entity.ColonistEntity;
import com.fabriccolonies.registry.ModBlockEntities;
import com.fabriccolonies.screen.HutScreenData;
import com.fabriccolonies.screen.HutScreenHandler;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventories;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.screen.PropertyDelegate;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

public class HutBlockEntity extends BlockEntity implements ImplementedInventory, ExtendedScreenHandlerFactory<HutScreenData> {
    public static final int INVENTORY_SIZE = 27;
    public static final int PROPERTY_COUNT = 12;

    private final DefaultedList<ItemStack> inventory = DefaultedList.ofSize(INVENTORY_SIZE, ItemStack.EMPTY);
    private int colonyId = -1;

    private final PropertyDelegate propertyDelegate = new PropertyDelegate() {
        @Override
        public int get(int index) {
            if (!(world instanceof ServerWorld serverWorld)) {
                return 0;
            }
            ColonyManager manager = ColonyManager.get(serverWorld);
            ColonyData colony = resolveColony(manager);
            if (colony == null) {
                return index == 3 ? -1 : 0;
            }
            HutRecord hut = colony.getHut(pos);
            BuildOrder order = colony.getBuildOrderFor(pos);
            return switch (index) {
                case 0 -> colony.getId();
                case 1 -> hut != null ? hut.getLevel() : 0;
                case 2 -> getHutType().getMaxLevel();
                case 3 -> order != null ? order.getPercentComplete() : -1;
                case 4 -> colony.getColonistUuids().size();
                case 5 -> colony.getCitizenCap();
                case 6 -> (hut != null && hut.getAssignedWorkerUuid() != null) ? 1 : 0;
                case 7 -> colony.isFreeBuildMode() ? 1 : 0;
                case 8 -> colony.getBuildQueue().size();
                case 9 -> colony.getTheme().ordinal();
                case 10 -> (hut != null && hut.isEscortMiner()) ? 1 : 0;
                case 11 -> colony.countOpenRequests();
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int size() {
            return PROPERTY_COUNT;
        }
    };

    public HutBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.HUT_BLOCK_ENTITY, pos, state);
    }

    public HutType getHutType() {
        if (getCachedState().getBlock() instanceof HutBlock hutBlock) {
            return hutBlock.getHutType();
        }
        return HutType.TOWN_HALL;
    }

    public int getColonyId() {
        return colonyId;
    }

    public void setColonyId(int colonyId) {
        this.colonyId = colonyId;
        markDirty();
    }

    @Nullable
    public ColonyData resolveColony(ColonyManager manager) {
        if (colonyId > 0) {
            ColonyData c = manager.getColony(colonyId);
            if (c != null) return c;
        }
        ColonyData found = manager.findColonyAt(pos);
        if (found != null) {
            this.colonyId = found.getId();
        }
        return found;
    }

    @Override
    public DefaultedList<ItemStack> getItems() {
        return inventory;
    }

    /**
     * Inserts an ItemStack into the hut's internal storage chest, merging into existing stacks first.
     * Returns any leftover stack that did not fit.
     */
    public ItemStack insertStack(ItemStack stack) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack remaining = stack.copy();

        for (int i = 0; i < inventory.size() && !remaining.isEmpty(); i++) {
            ItemStack existing = inventory.get(i);
            if (!existing.isEmpty() && ItemStack.areItemsAndComponentsEqual(existing, remaining)) {
                int space = existing.getMaxCount() - existing.getCount();
                if (space > 0) {
                    int moved = Math.min(space, remaining.getCount());
                    existing.increment(moved);
                    remaining.decrement(moved);
                }
            }
        }
        for (int i = 0; i < inventory.size() && !remaining.isEmpty(); i++) {
            if (inventory.get(i).isEmpty()) {
                inventory.set(i, remaining.copy());
                remaining = ItemStack.EMPTY;
            }
        }
        if (remaining.getCount() != stack.getCount()) {
            markDirty();
        }
        return remaining;
    }

    public int countItem(Item item) {
        int total = 0;
        for (ItemStack stack : inventory) {
            if (!stack.isEmpty() && stack.isOf(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    public boolean hasAllMaterials(Map<Item, Integer> cost) {
        for (Map.Entry<Item, Integer> entry : cost.entrySet()) {
            if (countItem(entry.getKey()) < entry.getValue()) {
                return false;
            }
        }
        return true;
    }

    public boolean consumeItem(Item item, int amount) {
        if (countItem(item) < amount) return false;
        int left = amount;
        for (int i = 0; i < inventory.size() && left > 0; i++) {
            ItemStack stack = inventory.get(i);
            if (!stack.isEmpty() && stack.isOf(item)) {
                int take = Math.min(left, stack.getCount());
                stack.decrement(take);
                if (stack.isEmpty()) {
                    inventory.set(i, ItemStack.EMPTY);
                }
                left -= take;
            }
        }
        markDirty();
        return true;
    }

    public boolean consumeAllMaterials(Map<Item, Integer> cost) {
        if (!hasAllMaterials(cost)) return false;
        for (Map.Entry<Item, Integer> entry : cost.entrySet()) {
            consumeItem(entry.getKey(), entry.getValue());
        }
        return true;
    }

    public ItemStack extractOneFood() {
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.get(i);
            if (!stack.isEmpty() && stack.get(DataComponentTypes.FOOD) != null) {
                ItemStack one = stack.split(1);
                if (stack.isEmpty()) {
                    inventory.set(i, ItemStack.EMPTY);
                }
                markDirty();
                return one;
            }
        }
        return ItemStack.EMPTY;
    }

    public ItemStack extractAnyStack(int maxCount) {
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.get(i);
            if (!stack.isEmpty()) {
                ItemStack taken = stack.split(Math.min(maxCount, stack.getCount()));
                if (stack.isEmpty()) {
                    inventory.set(i, ItemStack.EMPTY);
                }
                markDirty();
                return taken;
            }
        }
        return ItemStack.EMPTY;
    }

    public ItemStack extractMatching(java.util.function.Predicate<ItemStack> predicate, int maxCount) {
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.get(i);
            if (!stack.isEmpty() && predicate.test(stack)) {
                ItemStack taken = stack.split(Math.min(maxCount, stack.getCount()));
                if (stack.isEmpty()) {
                    inventory.set(i, ItemStack.EMPTY);
                }
                markDirty();
                return taken;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.writeNbt(nbt, registryLookup);
        nbt.putInt("ColonyId", colonyId);
        Inventories.writeNbt(nbt, inventory, registryLookup);
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        super.readNbt(nbt, registryLookup);
        this.colonyId = nbt.getInt("ColonyId");
        inventory.clear();
        Inventories.readNbt(nbt, inventory, registryLookup);
    }

    @Override
    public Text getDisplayName() {
        return getHutType().getDisplayName();
    }

    @Override
    public HutScreenData getScreenOpeningData(ServerPlayerEntity player) {
        String colonyName = "-";
        String workerName = "-";
        String workerStatusKey = "status.fabriccolonies.idle";
        if (world instanceof ServerWorld serverWorld) {
            ColonyManager manager = ColonyManager.get(serverWorld);
            ColonyData colony = resolveColony(manager);
            if (colony != null) {
                colonyName = colony.getName();
                HutRecord hut = colony.getHut(pos);
                if (hut != null && hut.getAssignedWorkerUuid() != null) {
                    Entity entity = serverWorld.getEntity(hut.getAssignedWorkerUuid());
                    if (entity instanceof ColonistEntity colonist) {
                        workerName = colonist.getColonistName() + " (Lv." + colonist.getSkillLevel() + ")";
                        workerStatusKey = colonist.getActivityKey();
                    } else if (entity != null) {
                        workerName = entity.getDisplayName().getString();
                    }
                }
            }
        }
        return new HutScreenData(pos, getHutType().getBlockId(), colonyName, workerName, workerStatusKey);
    }

    @Nullable
    @Override
    public ScreenHandler createMenu(int syncId, PlayerInventory playerInventory, PlayerEntity player) {
        return new HutScreenHandler(syncId, playerInventory, this, propertyDelegate,
                new HutScreenData(pos, getHutType().getBlockId(), "-", "-", "status.fabriccolonies.idle"));
    }
}

package com.fabriccolonies.block;

import com.fabriccolonies.colony.BuildOrder;
import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.HutRecord;
import com.fabriccolonies.colony.HutType;
import com.fabriccolonies.entity.ColonistEntity;
import com.fabriccolonies.network.ModNetworking;
import com.fabriccolonies.registry.ModBlockEntities;
import com.fabriccolonies.screen.HutScreenData;
import com.fabriccolonies.screen.HutScreenHandler;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.function.Predicate;

public class HutBlockEntity extends BlockEntity implements ImplementedInventory, ExtendedMenuProvider<HutScreenData> {
    public static final int INVENTORY_SIZE = 27;
    public static final int PROPERTY_COUNT = 12;

    private final NonNullList<ItemStack> inventory = NonNullList.withSize(INVENTORY_SIZE, ItemStack.EMPTY);
    private int colonyId = -1;

    private final ContainerData dataAccess = new ContainerData() {
        @Override
        public int get(int index) {
            if (!(level instanceof ServerLevel serverLevel)) return 0;
            ColonyManager manager = ColonyManager.get(serverLevel);
            ColonyData colony = resolveColony(manager);
            if (colony == null) return index == 3 ? -1 : 0;
            HutRecord hut = colony.getHut(worldPosition);
            BuildOrder order = colony.getBuildOrderFor(worldPosition);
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
        public void set(int index, int value) {}

        @Override
        public int getCount() { return PROPERTY_COUNT; }
    };

    public HutBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.HUT_BLOCK_ENTITY, pos, state);
    }

    public HutType getHutType() {
        if (getBlockState().getBlock() instanceof HutBlock hutBlock) return hutBlock.getHutType();
        return HutType.TOWN_HALL;
    }

    public int getColonyId() { return colonyId; }
    public void setColonyId(int colonyId) { this.colonyId = colonyId; setChanged(); }

    @Nullable
    public ColonyData resolveColony(ColonyManager manager) {
        if (colonyId > 0) {
            ColonyData c = manager.getColony(colonyId);
            if (c != null) return c;
        }
        ColonyData found = manager.findColonyAt(worldPosition);
        if (found != null) this.colonyId = found.getId();
        return found;
    }

    @Override
    public NonNullList<ItemStack> getItems() { return inventory; }

    public ItemStack insertStack(ItemStack stack) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack remaining = stack.copy();
        for (int i = 0; i < inventory.size() && !remaining.isEmpty(); i++) {
            ItemStack existing = inventory.get(i);
            if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, remaining)) {
                int space = existing.getMaxStackSize() - existing.getCount();
                if (space > 0) {
                    int moved = Math.min(space, remaining.getCount());
                    existing.grow(moved);
                    remaining.shrink(moved);
                }
            }
        }
        for (int i = 0; i < inventory.size() && !remaining.isEmpty(); i++) {
            if (inventory.get(i).isEmpty()) {
                inventory.set(i, remaining.copy());
                remaining = ItemStack.EMPTY;
            }
        }
        if (remaining.getCount() != stack.getCount()) setChanged();
        return remaining;
    }

    public int countItem(Item item) {
        int total = 0;
        for (ItemStack stack : inventory) {
            if (!stack.isEmpty() && stack.is(item)) total += stack.getCount();
        }
        return total;
    }

    public boolean hasAllMaterials(Map<Item, Integer> cost) {
        for (Map.Entry<Item, Integer> entry : cost.entrySet()) {
            if (countItem(entry.getKey()) < entry.getValue()) return false;
        }
        return true;
    }

    public boolean consumeItem(Item item, int amount) {
        if (countItem(item) < amount) return false;
        int left = amount;
        for (int i = 0; i < inventory.size() && left > 0; i++) {
            ItemStack stack = inventory.get(i);
            if (!stack.isEmpty() && stack.is(item)) {
                int take = Math.min(left, stack.getCount());
                stack.shrink(take);
                if (stack.isEmpty()) inventory.set(i, ItemStack.EMPTY);
                left -= take;
            }
        }
        setChanged();
        return true;
    }

    public boolean consumeAllMaterials(Map<Item, Integer> cost) {
        if (!hasAllMaterials(cost)) return false;
        for (Map.Entry<Item, Integer> entry : cost.entrySet()) consumeItem(entry.getKey(), entry.getValue());
        return true;
    }

    public ItemStack extractOneFood() {
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.get(i);
            if (!stack.isEmpty() && stack.get(DataComponents.FOOD) != null) {
                ItemStack one = stack.split(1);
                if (stack.isEmpty()) inventory.set(i, ItemStack.EMPTY);
                setChanged();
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
                if (stack.isEmpty()) inventory.set(i, ItemStack.EMPTY);
                setChanged();
                return taken;
            }
        }
        return ItemStack.EMPTY;
    }

    public ItemStack extractMatching(Predicate<ItemStack> predicate, int maxCount) {
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.get(i);
            if (!stack.isEmpty() && predicate.test(stack)) {
                ItemStack taken = stack.split(Math.min(maxCount, stack.getCount()));
                if (stack.isEmpty()) inventory.set(i, ItemStack.EMPTY);
                setChanged();
                return taken;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level != null) {
            Containers.dropContents(level, pos, this);
            if (level instanceof ServerLevel serverLevel) {
                ColonyManager manager = ColonyManager.get(serverLevel);
                ColonyData colony = resolveColony(manager);
                if (colony != null) {
                    manager.unregisterHut(colony, pos);
                    ModNetworking.syncColoniesToWorld(serverLevel);
                }
            }
        }
        super.preRemoveSideEffects(pos, state);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("ColonyId", colonyId);
        ContainerHelper.saveAllItems(output, inventory);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.colonyId = input.getIntOr("ColonyId", -1);
        inventory.clear();
        ContainerHelper.loadAllItems(input, inventory);
    }

    @Override
    public Component getDisplayName() { return getHutType().getDisplayName(); }

    @Override
    public HutScreenData getScreenOpeningData(ServerPlayer player) {
        String colonyName = "-";
        String workerName = "-";
        String workerStatusKey = "status.fabriccolonies.idle";
        if (level instanceof ServerLevel serverLevel) {
            ColonyManager manager = ColonyManager.get(serverLevel);
            ColonyData colony = resolveColony(manager);
            if (colony != null) {
                colonyName = colony.getName();
                HutRecord hut = colony.getHut(worldPosition);
                if (hut != null && hut.getAssignedWorkerUuid() != null) {
                    Entity entity = serverLevel.getEntity(hut.getAssignedWorkerUuid());
                    if (entity instanceof ColonistEntity colonist) {
                        workerName = colonist.getColonistName() + " (Lv." + colonist.getSkillLevel() + ")";
                        workerStatusKey = colonist.getActivityKey();
                    } else if (entity != null) {
                        workerName = entity.getDisplayName().getString();
                    }
                }
            }
        }
        return new HutScreenData(worldPosition, getHutType().getBlockId(), colonyName, workerName, workerStatusKey);
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int syncId, Inventory playerInventory, Player player) {
        return new HutScreenHandler(syncId, playerInventory, this, dataAccess,
                new HutScreenData(worldPosition, getHutType().getBlockId(), "-", "-", "status.fabriccolonies.idle"));
    }
}

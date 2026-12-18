package com.fabriccolonies.block;

import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

public class PostboxBlockEntity extends BlockEntity implements ImplementedInventory, WorldlyContainer, MenuProvider {
    public static final int INVENTORY_SIZE = 54;
    private static final int[] ALL_SLOTS = new int[INVENTORY_SIZE];

    static {
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            ALL_SLOTS[i] = i;
        }
    }

    private final NonNullList<ItemStack> inventory = NonNullList.withSize(INVENTORY_SIZE, ItemStack.EMPTY);
    private int colonyId = -1;

    public PostboxBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.POSTBOX_BLOCK_ENTITY, pos, state);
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
        if (found == null) found = manager.findNearestColony(worldPosition);
        if (found != null) {
            this.colonyId = found.getId();
            found.registerPostbox(worldPosition);
        }
        return found;
    }

    @Override
    public NonNullList<ItemStack> getItems() { return inventory; }

    @Override
    public int[] getSlotsForFace(Direction side) { return ALL_SLOTS; }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction dir) { return true; }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction dir) { return true; }

    public boolean hasMatching(Predicate<ItemStack> predicate) {
        for (ItemStack st : inventory) {
            if (!st.isEmpty() && predicate.test(st)) return true;
        }
        return false;
    }

    public int countMatching(Predicate<ItemStack> predicate) {
        int total = 0;
        for (ItemStack st : inventory) {
            if (!st.isEmpty() && predicate.test(st)) total += st.getCount();
        }
        return total;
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

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level != null) {
            Containers.dropContents(level, pos, this);
            if (level instanceof ServerLevel sl) {
                ColonyManager manager = ColonyManager.get(sl);
                for (ColonyData colony : manager.getAllColonies()) {
                    colony.unregisterPostbox(pos);
                }
                manager.setDirty();
            }
        }
        super.preRemoveSideEffects(pos, state);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.fabriccolonies.postbox");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int syncId, Inventory playerInventory, Player player) {
        return ChestMenu.sixRows(syncId, playerInventory, this);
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
}

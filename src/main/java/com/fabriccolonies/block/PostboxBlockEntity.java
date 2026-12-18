package com.fabriccolonies.block;

import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.registry.ModBlockEntities;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventories;
import net.minecraft.inventory.SidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.NamedScreenHandlerFactory;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.text.Text;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * 54-slot (6x9, double-chest capacity) Colony Postbox / Cargo Chest.
 * Implements SidedInventory so vanilla Hoppers (Huni) can natively pipe items in/out from other chests!
 * Colony Couriers automatically prioritize picking up requested supplies from Postboxes and delivering them to worker Huts.
 */
public class PostboxBlockEntity extends BlockEntity implements ImplementedInventory, SidedInventory, NamedScreenHandlerFactory {
    public static final int INVENTORY_SIZE = 54;
    private static final int[] ALL_SLOTS = new int[INVENTORY_SIZE];

    static {
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            ALL_SLOTS[i] = i;
        }
    }

    private final DefaultedList<ItemStack> inventory = DefaultedList.ofSize(INVENTORY_SIZE, ItemStack.EMPTY);
    private int colonyId = -1;

    public PostboxBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.POSTBOX_BLOCK_ENTITY, pos, state);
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
        if (found == null) found = manager.findNearestColony(pos);
        if (found != null) {
            this.colonyId = found.getId();
            found.registerPostbox(pos);
        }
        return found;
    }

    @Override
    public DefaultedList<ItemStack> getItems() {
        return inventory;
    }

    @Override
    public int[] getAvailableSlots(Direction side) {
        return ALL_SLOTS;
    }

    @Override
    public boolean canInsert(int slot, ItemStack stack, @Nullable Direction dir) {
        return true;
    }

    @Override
    public boolean canExtract(int slot, ItemStack stack, Direction dir) {
        return true;
    }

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
                if (stack.isEmpty()) {
                    inventory.set(i, ItemStack.EMPTY);
                }
                markDirty();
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

    @Override
    public Text getDisplayName() {
        return Text.translatable("block.fabriccolonies.postbox");
    }

    @Nullable
    @Override
    public ScreenHandler createMenu(int syncId, PlayerInventory playerInventory, PlayerEntity player) {
        return GenericContainerScreenHandler.createGeneric9x6(syncId, playerInventory, this);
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
        this.colonyId = nbt.contains("ColonyId") ? nbt.getInt("ColonyId") : -1;
        Inventories.readNbt(nbt, inventory, registryLookup);
    }
}

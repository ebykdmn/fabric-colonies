package com.fabriccolonies.screen;

import com.fabriccolonies.block.HutBlockEntity;
import com.fabriccolonies.colony.ColonyTheme;
import com.fabriccolonies.colony.HutType;
import com.fabriccolonies.registry.ModScreenHandlers;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class HutScreenHandler extends AbstractContainerMenu {
    private final Container container;
    private final ContainerData dataAccess;
    private final HutScreenData data;

    public static final int HUT_SLOTS_Y = 84;
    public static final int PLAYER_INV_Y = 152;
    public static final int HOTBAR_Y = 210;

    public HutScreenHandler(int syncId, Inventory playerInventory, HutScreenData data) {
        this(syncId, playerInventory, new SimpleContainer(HutBlockEntity.INVENTORY_SIZE),
                new SimpleContainerData(HutBlockEntity.PROPERTY_COUNT), data);
    }

    public HutScreenHandler(int syncId, Inventory playerInventory, Container container,
                            ContainerData dataAccess, HutScreenData data) {
        super(ModScreenHandlers.HUT_SCREEN_HANDLER, syncId);
        checkContainerSize(container, HutBlockEntity.INVENTORY_SIZE);
        this.container = container;
        this.dataAccess = dataAccess;
        this.data = data;

        container.startOpen(playerInventory.player);
        addDataSlots(dataAccess);

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(container, col + row * 9, 8 + col * 18, HUT_SLOTS_Y + row * 18, Slot.Section.CONTAINER));
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, PLAYER_INV_Y + row * 18, Slot.Section.INVENTORY));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 8 + col * 18, HOTBAR_Y, Slot.Section.HOTBAR));
        }
    }

    public BlockPos getHutPos() { return data.pos(); }
    public HutType getHutType() { return HutType.byId(data.hutTypeId()); }
    public String getColonyName() { return data.colonyName(); }
    public String getWorkerName() { return data.workerName(); }
    public String getWorkerStatusKey() { return data.workerStatusKey(); }

    public int getColonyId() { return dataAccess.get(0); }
    public int getHutLevel() { return dataAccess.get(1); }
    public int getMaxLevel() { return dataAccess.get(2); }
    public int getBuildPercent() { return dataAccess.get(3); }
    public int getCitizenCount() { return dataAccess.get(4); }
    public int getCitizenCap() { return dataAccess.get(5); }
    public boolean hasWorker() { return dataAccess.get(6) == 1; }
    public boolean isFreeBuildMode() { return dataAccess.get(7) == 1; }
    public int getBuildQueueSize() { return dataAccess.get(8); }
    public ColonyTheme getTheme() { return ColonyTheme.byOrdinal(dataAccess.get(9)); }
    public boolean isEscortMiner() { return dataAccess.get(10) == 1; }
    public int getOpenRequestCount() { return dataAccess.get(11); }

    @Override
    public boolean stillValid(Player player) { return container.stillValid(player); }

    @Override
    public ItemStack quickMoveStack(Player player, int slotIndex) {
        ItemStack newStack = ItemStack.EMPTY;
        Slot slot = this.slots.get(slotIndex);
        if (slot != null && slot.hasItem()) {
            ItemStack original = slot.getItem();
            newStack = original.copy();
            if (slotIndex < HutBlockEntity.INVENTORY_SIZE) {
                if (!this.moveItemStackTo(original, HutBlockEntity.INVENTORY_SIZE, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!this.moveItemStackTo(original, 0, HutBlockEntity.INVENTORY_SIZE, false)) {
                return ItemStack.EMPTY;
            }
            if (original.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();
        }
        return newStack;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        container.stopOpen(player);
    }
}

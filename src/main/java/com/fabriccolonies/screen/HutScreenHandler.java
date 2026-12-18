package com.fabriccolonies.screen;

import com.fabriccolonies.block.HutBlockEntity;
import com.fabriccolonies.colony.ColonyTheme;
import com.fabriccolonies.colony.HutType;
import com.fabriccolonies.registry.ModScreenHandlers;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.screen.ArrayPropertyDelegate;
import net.minecraft.screen.PropertyDelegate;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.math.BlockPos;

public class HutScreenHandler extends ScreenHandler {
    private final Inventory inventory;
    private final PropertyDelegate properties;
    private final HutScreenData data;

    public static final int HUT_SLOTS_Y = 84;
    public static final int PLAYER_INV_Y = 152;
    public static final int HOTBAR_Y = 210;

    public HutScreenHandler(int syncId, PlayerInventory playerInventory, PacketByteBuf buf) {
        this(syncId, playerInventory, HutScreenData.read(buf));
    }

    public HutScreenHandler(int syncId, PlayerInventory playerInventory, HutScreenData data) {
        this(syncId, playerInventory, new SimpleInventory(HutBlockEntity.INVENTORY_SIZE),
                new ArrayPropertyDelegate(HutBlockEntity.PROPERTY_COUNT), data);
    }

    public HutScreenHandler(int syncId, PlayerInventory playerInventory, Inventory inventory,
                            PropertyDelegate properties, HutScreenData data) {
        super(ModScreenHandlers.HUT_SCREEN_HANDLER, syncId);
        checkSize(inventory, HutBlockEntity.INVENTORY_SIZE);
        this.inventory = inventory;
        this.properties = properties;
        this.data = data;

        inventory.onOpen(playerInventory.player);
        addProperties(properties);

        // 3x9 Hut storage chest slots
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + row * 9, 8 + col * 18, HUT_SLOTS_Y + row * 18));
            }
        }

        // Player inventory (3x9)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, PLAYER_INV_Y + row * 18));
            }
        }

        // Player hotbar (1x9)
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 8 + col * 18, HOTBAR_Y));
        }
    }

    public BlockPos getHutPos() {
        return data.pos();
    }

    public HutType getHutType() {
        return HutType.byId(data.hutTypeId());
    }

    public String getColonyName() {
        return data.colonyName();
    }

    public String getWorkerName() {
        return data.workerName();
    }

    public String getWorkerStatusKey() {
        return data.workerStatusKey();
    }

    public int getColonyId() { return properties.get(0); }
    public int getHutLevel() { return properties.get(1); }
    public int getMaxLevel() { return properties.get(2); }
    public int getBuildPercent() { return properties.get(3); }
    public int getCitizenCount() { return properties.get(4); }
    public int getCitizenCap() { return properties.get(5); }
    public boolean hasWorker() { return properties.get(6) == 1; }
    public boolean isFreeBuildMode() { return properties.get(7) == 1; }
    public int getBuildQueueSize() { return properties.get(8); }
    public ColonyTheme getTheme() { return ColonyTheme.byOrdinal(properties.get(9)); }
    public boolean isEscortMiner() { return properties.get(10) == 1; }
    public int getOpenRequestCount() { return properties.get(11); }

    @Override
    public boolean canUse(PlayerEntity player) {
        return inventory.canPlayerUse(player);
    }

    @Override
    public ItemStack quickMove(PlayerEntity player, int slotIndex) {
        ItemStack newStack = ItemStack.EMPTY;
        Slot slot = this.slots.get(slotIndex);
        if (slot != null && slot.hasStack()) {
            ItemStack original = slot.getStack();
            newStack = original.copy();
            if (slotIndex < HutBlockEntity.INVENTORY_SIZE) {
                if (!this.insertItem(original, HutBlockEntity.INVENTORY_SIZE, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!this.insertItem(original, 0, HutBlockEntity.INVENTORY_SIZE, false)) {
                return ItemStack.EMPTY;
            }

            if (original.isEmpty()) {
                slot.setStack(ItemStack.EMPTY);
            } else {
                slot.markDirty();
            }
        }
        return newStack;
    }

    @Override
    public void onClosed(PlayerEntity player) {
        super.onClosed(player);
        inventory.onClose(player);
    }
}

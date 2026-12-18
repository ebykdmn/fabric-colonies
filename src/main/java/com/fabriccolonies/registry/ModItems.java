package com.fabriccolonies.registry;

import com.fabriccolonies.FabricColoniesMod;
import com.fabriccolonies.item.BuildToolItem;
import com.fabriccolonies.item.ColonyGuideItem;
import com.fabriccolonies.item.ColonyHornItem;
import com.fabriccolonies.item.SupplyCampItem;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

public final class ModItems {
    private ModItems() {}

    public static final Item COLONY_GUIDE = register("colony_guide", new ColonyGuideItem(new Item.Settings().maxCount(1)));
    public static final Item SUPPLY_CAMP = register("supply_camp", new SupplyCampItem(new Item.Settings().maxCount(1)));
    public static final Item BUILD_TOOL = register("build_tool", new BuildToolItem(new Item.Settings().maxCount(1)));
    public static final Item COLONY_HORN = register("colony_horn", new ColonyHornItem(new Item.Settings().maxCount(1)));
    public static final Item MINE_MARKER = register("mine_marker",
            new com.fabriccolonies.item.WorkZoneMarkerItem(com.fabriccolonies.colony.WorkZone.KIND_MINE, 4, new Item.Settings().maxCount(1)));
    public static final Item LUMBER_MARKER = register("lumber_marker",
            new com.fabriccolonies.item.WorkZoneMarkerItem(com.fabriccolonies.colony.WorkZone.KIND_LUMBER, 7, new Item.Settings().maxCount(1)));
    public static final Item POND_MARKER = register("pond_marker",
            new com.fabriccolonies.item.WorkZoneMarkerItem(com.fabriccolonies.colony.WorkZone.KIND_POND, 2, new Item.Settings().maxCount(1)));
    public static final Item PASTURE_MARKER = register("pasture_marker",
            new com.fabriccolonies.item.WorkZoneMarkerItem(com.fabriccolonies.colony.WorkZone.KIND_PASTURE, 6, new Item.Settings().maxCount(1)));

    public static final ItemGroup COLONIES_TAB = Registry.register(
            Registries.ITEM_GROUP,
            new Identifier(FabricColoniesMod.MOD_ID, "colonies_tab"),
            FabricItemGroup.builder()
                    .icon(() -> new ItemStack(ModBlocks.TOWN_HALL_HUT))
                    .displayName(Text.translatable("itemGroup.fabriccolonies.colonies_tab"))
                    .entries((context, entries) -> {
                        entries.add(COLONY_GUIDE);
                        entries.add(SUPPLY_CAMP);
                        entries.add(BUILD_TOOL);
                        entries.add(COLONY_HORN);
                        entries.add(MINE_MARKER);
                        entries.add(LUMBER_MARKER);
                        entries.add(POND_MARKER);
                        entries.add(PASTURE_MARKER);
                        entries.add(ModBlocks.TOWN_HALL_HUT);
                        entries.add(ModBlocks.BUILDER_HUT);
                        entries.add(ModBlocks.LUMBERJACK_HUT);
                        entries.add(ModBlocks.MINER_HUT);
                        entries.add(ModBlocks.FARMER_HUT);
                        entries.add(ModBlocks.GUARD_TOWER_HUT);
                        entries.add(ModBlocks.CITIZEN_HOUSE_HUT);
                        entries.add(ModBlocks.WAREHOUSE_HUT);
                        entries.add(ModBlocks.FISHERMAN_HUT);
                        entries.add(ModBlocks.COOK_HUT);
                        entries.add(ModBlocks.HERDER_HUT);
                        entries.add(ModBlocks.BLACKSMITH_HUT);
                        entries.add(ModBlocks.POSTBOX);
                    })
                    .build()
    );

    private static Item register(String name, Item item) {
        return Registry.register(Registries.ITEM, new Identifier(FabricColoniesMod.MOD_ID, name), item);
    }

    public static void register() {
    }
}

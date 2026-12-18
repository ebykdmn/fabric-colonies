package com.fabriccolonies.registry;

import com.fabriccolonies.FabricColoniesMod;
import com.fabriccolonies.colony.WorkZone;
import com.fabriccolonies.item.BuildToolItem;
import com.fabriccolonies.item.ColonyGuideItem;
import com.fabriccolonies.item.ColonyHornItem;
import com.fabriccolonies.item.SupplyCampItem;
import com.fabriccolonies.item.WorkZoneMarkerItem;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.function.Function;

public final class ModItems {
    private ModItems() {}

    public static final Item COLONY_GUIDE = register("colony_guide", props -> new ColonyGuideItem(props.stacksTo(1)));
    public static final Item SUPPLY_CAMP = register("supply_camp", props -> new SupplyCampItem(props.stacksTo(1)));
    public static final Item BUILD_TOOL = register("build_tool", props -> new BuildToolItem(props.stacksTo(1)));
    public static final Item COLONY_HORN = register("colony_horn", props -> new ColonyHornItem(props.stacksTo(1)));
    public static final Item MINE_MARKER = register("mine_marker", props -> new WorkZoneMarkerItem(WorkZone.KIND_MINE, 4, props.stacksTo(1)));
    public static final Item LUMBER_MARKER = register("lumber_marker", props -> new WorkZoneMarkerItem(WorkZone.KIND_LUMBER, 7, props.stacksTo(1)));
    public static final Item POND_MARKER = register("pond_marker", props -> new WorkZoneMarkerItem(WorkZone.KIND_POND, 2, props.stacksTo(1)));
    public static final Item PASTURE_MARKER = register("pasture_marker", props -> new WorkZoneMarkerItem(WorkZone.KIND_PASTURE, 5, props.stacksTo(1)));

    public static final CreativeModeTab COLONIES_TAB = Registry.register(
            BuiltInRegistries.CREATIVE_MODE_TAB,
            Identifier.fromNamespaceAndPath(FabricColoniesMod.MOD_ID, "colonies_tab"),
            FabricCreativeModeTab.builder()
                    .icon(() -> new ItemStack(ModBlocks.TOWN_HALL_HUT))
                    .title(Component.translatable("itemGroup.fabriccolonies.colonies_tab"))
                    .displayItems((context, entries) -> {
                        entries.accept(COLONY_GUIDE);
                        entries.accept(SUPPLY_CAMP);
                        entries.accept(BUILD_TOOL);
                        entries.accept(COLONY_HORN);
                        entries.accept(MINE_MARKER);
                        entries.accept(LUMBER_MARKER);
                        entries.accept(POND_MARKER);
                        entries.accept(PASTURE_MARKER);
                        entries.accept(ModBlocks.POSTBOX);
                        entries.accept(ModBlocks.TOWN_HALL_HUT);
                        entries.accept(ModBlocks.BUILDER_HUT);
                        entries.accept(ModBlocks.LUMBERJACK_HUT);
                        entries.accept(ModBlocks.MINER_HUT);
                        entries.accept(ModBlocks.FARMER_HUT);
                        entries.accept(ModBlocks.GUARD_TOWER_HUT);
                        entries.accept(ModBlocks.CITIZEN_HOUSE_HUT);
                        entries.accept(ModBlocks.WAREHOUSE_HUT);
                        entries.accept(ModBlocks.FISHERMAN_HUT);
                        entries.accept(ModBlocks.COOK_HUT);
                        entries.accept(ModBlocks.HERDER_HUT);
                        entries.accept(ModBlocks.BLACKSMITH_HUT);
                    })
                    .build()
    );

    private static Item register(String name, Function<Item.Properties, Item> factory) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(FabricColoniesMod.MOD_ID, name));
        return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(new Item.Properties().setId(key)));
    }

    public static void register() {}
}

package com.fabriccolonies.registry;

import com.fabriccolonies.FabricColoniesMod;
import com.fabriccolonies.block.HutBlock;
import com.fabriccolonies.block.PostboxBlock;
import com.fabriccolonies.colony.HutType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

public final class ModBlocks {
    private ModBlocks() {}

    public static final Block TOWN_HALL_HUT = registerHut(HutType.TOWN_HALL);
    public static final Block BUILDER_HUT = registerHut(HutType.BUILDER);
    public static final Block LUMBERJACK_HUT = registerHut(HutType.LUMBERJACK);
    public static final Block MINER_HUT = registerHut(HutType.MINER);
    public static final Block FARMER_HUT = registerHut(HutType.FARMER);
    public static final Block GUARD_TOWER_HUT = registerHut(HutType.GUARD_TOWER);
    public static final Block CITIZEN_HOUSE_HUT = registerHut(HutType.CITIZEN_HOUSE);
    public static final Block WAREHOUSE_HUT = registerHut(HutType.WAREHOUSE);
    public static final Block FISHERMAN_HUT = registerHut(HutType.FISHERMAN);
    public static final Block COOK_HUT = registerHut(HutType.COOK);
    public static final Block HERDER_HUT = registerHut(HutType.HERDER);
    public static final Block BLACKSMITH_HUT = registerHut(HutType.BLACKSMITH);

    public static final Block POSTBOX = registerPostbox();

    public static final Block[] ALL_HUTS = {
            TOWN_HALL_HUT,
            BUILDER_HUT,
            LUMBERJACK_HUT,
            MINER_HUT,
            FARMER_HUT,
            GUARD_TOWER_HUT,
            CITIZEN_HOUSE_HUT,
            WAREHOUSE_HUT,
            FISHERMAN_HUT,
            COOK_HUT,
            HERDER_HUT,
            BLACKSMITH_HUT
    };

    private static Block registerPostbox() {
        Identifier id = Identifier.fromNamespaceAndPath(FabricColoniesMod.MOD_ID, "postbox");
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);

        Block block = Registry.register(
                BuiltInRegistries.BLOCK,
                blockKey,
                new PostboxBlock(BlockBehaviour.Properties.of()
                        .setId(blockKey)
                        .mapColor(MapColor.WOOD)
                        .strength(2.5f, 6.0f)
                        .sound(BlockSoundSets.WOOD))
        );
        Registry.register(
                BuiltInRegistries.ITEM,
                itemKey,
                new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix())
        );
        return block;
    }

    private static Block registerHut(HutType type) {
        Identifier id = Identifier.fromNamespaceAndPath(FabricColoniesMod.MOD_ID, type.getBlockId());
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);

        Block block = Registry.register(
                BuiltInRegistries.BLOCK,
                blockKey,
                new HutBlock(type, BlockBehaviour.Properties.of()
                        .setId(blockKey)
                        .mapColor(MapColor.WOOD)
                        .strength(2.5f, 6.0f)
                        .sound(BlockSoundSets.WOOD))
        );
        Registry.register(
                BuiltInRegistries.ITEM,
                itemKey,
                new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix())
        );
        return block;
    }

    public static void register() {}
}

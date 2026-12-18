package com.fabriccolonies.registry;

import com.fabriccolonies.FabricColoniesMod;
import com.fabriccolonies.block.HutBlock;
import com.fabriccolonies.block.PostboxBlock;
import com.fabriccolonies.colony.HutType;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;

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
            TOWN_HALL_HUT, BUILDER_HUT, LUMBERJACK_HUT, MINER_HUT,
            FARMER_HUT, GUARD_TOWER_HUT, CITIZEN_HOUSE_HUT, WAREHOUSE_HUT,
            FISHERMAN_HUT, COOK_HUT, HERDER_HUT, BLACKSMITH_HUT
    };

    private static Block registerHut(HutType type) {
        Identifier id = new Identifier(FabricColoniesMod.MOD_ID, type.getBlockId());
        Block block = Registry.register(
                Registries.BLOCK,
                id,
                new HutBlock(type, AbstractBlock.Settings.create()
                        .mapColor(MapColor.OAK_TAN)
                        .strength(2.5f, 6.0f)
                        .sounds(BlockSoundGroup.WOOD))
        );
        Registry.register(Registries.ITEM, id, new BlockItem(block, new Item.Settings()));
        return block;
    }

    private static Block registerPostbox() {
        Identifier id = new Identifier(FabricColoniesMod.MOD_ID, "postbox");
        Block block = Registry.register(
                Registries.BLOCK,
                id,
                new PostboxBlock(AbstractBlock.Settings.create()
                        .mapColor(MapColor.OAK_TAN)
                        .strength(2.5f, 6.0f)
                        .sounds(BlockSoundGroup.WOOD))
        );
        Registry.register(Registries.ITEM, id, new BlockItem(block, new Item.Settings()));
        return block;
    }

    public static void register() {
        // Static initializer performs registration
    }
}

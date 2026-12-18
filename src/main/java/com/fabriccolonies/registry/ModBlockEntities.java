package com.fabriccolonies.registry;

import com.fabriccolonies.FabricColoniesMod;
import com.fabriccolonies.block.HutBlockEntity;
import com.fabriccolonies.block.PostboxBlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public final class ModBlockEntities {
    private ModBlockEntities() {}

    public static final BlockEntityType<HutBlockEntity> HUT_BLOCK_ENTITY = Registry.register(
            Registries.BLOCK_ENTITY_TYPE,
            new Identifier(FabricColoniesMod.MOD_ID, "hut_block_entity"),
            BlockEntityType.Builder.create(HutBlockEntity::new, ModBlocks.ALL_HUTS).build(null)
    );

    public static final BlockEntityType<PostboxBlockEntity> POSTBOX_BLOCK_ENTITY = Registry.register(
            Registries.BLOCK_ENTITY_TYPE,
            new Identifier(FabricColoniesMod.MOD_ID, "postbox_block_entity"),
            BlockEntityType.Builder.create(PostboxBlockEntity::new, ModBlocks.POSTBOX).build(null)
    );

    public static void register() {
    }
}

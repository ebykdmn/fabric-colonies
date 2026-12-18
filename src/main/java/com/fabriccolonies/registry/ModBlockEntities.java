package com.fabriccolonies.registry;

import com.fabriccolonies.FabricColoniesMod;
import com.fabriccolonies.block.HutBlockEntity;
import com.fabriccolonies.block.PostboxBlockEntity;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ModBlockEntities {
    private ModBlockEntities() {}

    public static final BlockEntityType<HutBlockEntity> HUT_BLOCK_ENTITY = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(FabricColoniesMod.MOD_ID, "hut_block_entity"),
            FabricBlockEntityTypeBuilder.create(HutBlockEntity::new, ModBlocks.ALL_HUTS).build()
    );

    public static final BlockEntityType<PostboxBlockEntity> POSTBOX_BLOCK_ENTITY = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(FabricColoniesMod.MOD_ID, "postbox_block_entity"),
            FabricBlockEntityTypeBuilder.create(PostboxBlockEntity::new, ModBlocks.POSTBOX).build()
    );

    public static void register() {}
}

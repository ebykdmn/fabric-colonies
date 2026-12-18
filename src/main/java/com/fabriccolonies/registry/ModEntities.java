package com.fabriccolonies.registry;

import com.fabriccolonies.FabricColoniesMod;
import com.fabriccolonies.entity.ColonistEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
    private ModEntities() {}

    private static final ResourceKey<EntityType<?>> COLONIST_KEY = ResourceKey.create(
            Registries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(FabricColoniesMod.MOD_ID, "colonist")
    );

    public static final EntityType<ColonistEntity> COLONIST = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            COLONIST_KEY,
            EntityType.Builder.of(ColonistEntity::new, MobCategory.CREATURE)
                    .sized(0.6f, 1.8f)
                    .clientTrackingRange(8)
                    .build(COLONIST_KEY)
    );

    public static void register() {
        FabricDefaultAttributeRegistry.register(COLONIST, ColonistEntity.createColonistAttributes());
    }
}

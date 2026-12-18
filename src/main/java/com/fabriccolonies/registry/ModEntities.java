package com.fabriccolonies.registry;

import com.fabriccolonies.FabricColoniesMod;
import com.fabriccolonies.entity.ColonistEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public final class ModEntities {
    private ModEntities() {}

    public static final EntityType<ColonistEntity> COLONIST = Registry.register(
            Registries.ENTITY_TYPE,
            new Identifier(FabricColoniesMod.MOD_ID, "colonist"),
            EntityType.Builder.create(ColonistEntity::new, SpawnGroup.CREATURE)
                    .setDimensions(0.6f, 1.8f)
                    .maxTrackingRange(8)
                    .build("colonist")
    );

    public static void register() {
        FabricDefaultAttributeRegistry.register(COLONIST, ColonistEntity.createColonistAttributes());
    }
}

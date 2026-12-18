package com.fabriccolonies.client.render;

import com.fabriccolonies.FabricColoniesMod;
import com.fabriccolonies.entity.ColonistEntity;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.util.Identifier;

public class ColonistRenderer extends BipedEntityRenderer<ColonistEntity, BipedEntityModel<ColonistEntity>> {
    public ColonistRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER)), 0.5f);
        this.addFeature(new ArmorFeatureRenderer<>(
                this,
                new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER_INNER_ARMOR)),
                new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER_OUTER_ARMOR)),
                ctx.getModelManager()
        ));
    }

    @Override
    public Identifier getTexture(ColonistEntity entity) {
        return new Identifier(FabricColoniesMod.MOD_ID,
                "textures/entity/colonist/" + entity.getJob().getSkinName() + ".png");
    }
}

package com.fabriccolonies.client.render;

import com.fabriccolonies.FabricColoniesMod;
import com.fabriccolonies.entity.ColonistEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

public class ColonistRenderer extends HumanoidMobRenderer<ColonistEntity, ColonistRenderer.ColonistRenderState, HumanoidModel<ColonistRenderer.ColonistRenderState>> {

    public static class ColonistRenderState extends HumanoidRenderState {
        public String skinName = "citizen";
    }

    public ColonistRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER)), 0.5f);
        this.addLayer(new HumanoidArmorLayer<>(
                this,
                ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, ctx.getModelSet(), HumanoidModel::new),
                ctx.getEquipmentRenderer()
        ));
    }

    @Override
    public ColonistRenderState createRenderState() {
        return new ColonistRenderState();
    }

    @Override
    public void extractRenderState(ColonistEntity entity, ColonistRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.skinName = entity.getJob().getSkinName();
    }

    @Override
    public Identifier getTextureLocation(ColonistRenderState state) {
        return Identifier.fromNamespaceAndPath(FabricColoniesMod.MOD_ID,
                "textures/entity/colonist/" + state.skinName + ".png");
    }
}

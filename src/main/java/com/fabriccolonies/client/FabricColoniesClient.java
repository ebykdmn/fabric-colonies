package com.fabriccolonies.client;

import com.fabriccolonies.client.render.ColonistRenderer;
import com.fabriccolonies.client.screen.HutScreen;
import com.fabriccolonies.registry.ModEntities;
import com.fabriccolonies.registry.ModScreenHandlers;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.gui.screen.ingame.HandledScreens;

public class FabricColoniesClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(ModEntities.COLONIST, ColonistRenderer::new);
        HandledScreens.register(ModScreenHandlers.HUT_SCREEN_HANDLER, HutScreen::new);
    }
}

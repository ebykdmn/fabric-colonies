package com.fabriccolonies.client;

import com.fabriccolonies.client.render.ColonistRenderer;
import com.fabriccolonies.client.render.HutPlacementPreviewRenderer;
import com.fabriccolonies.client.screen.ColonyGuideScreen;
import com.fabriccolonies.client.screen.ColonyManagementScreen;
import com.fabriccolonies.client.screen.HutScreen;
import com.fabriccolonies.item.ColonyGuideItem;
import com.fabriccolonies.network.ColonySyncPayload;
import com.fabriccolonies.network.OpenManagementPayload;
import com.fabriccolonies.registry.ModEntities;
import com.fabriccolonies.registry.ModScreenHandlers;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.core.WritableRegistry;

public class FabricColoniesClient implements ClientModInitializer {
    @Override
    @SuppressWarnings("unchecked")
    public void onInitializeClient() {
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntities.COLONIST, ColonistRenderer::new);
        MenuScreens.register(
                (WritableRegistry<MenuScreens.ScreenConstructor<?, ?>>) BuiltInClientRegistries.MENU_SCREEN,
                ModScreenHandlers.HUT_SCREEN_HANDLER,
                HutScreen::new
        );

        ClientPlayNetworking.registerGlobalReceiver(ColonySyncPayload.TYPE, (payload, context) ->
                context.client().execute(() -> ClientColonyCache.update(payload)));

        ClientPlayNetworking.registerGlobalReceiver(OpenManagementPayload.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    Minecraft client = context.client();
                    if (client.player != null && client.player.containerMenu != client.player.inventoryMenu) {
                        client.player.closeContainer();
                    }
                    if (client.gui.screen() instanceof ColonyManagementScreen existing && existing.getMode() == payload.mode()) {
                        client.gui.setScreen(new ColonyManagementScreen(payload, existing.getSelectedCitizenUuid(), existing.getPage()));
                    } else {
                        client.gui.setScreen(new ColonyManagementScreen(payload));
                    }
                }));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientColonyCache.clear());

        HutPlacementPreviewRenderer.register();
        ColonyGuideItem.clientOpenScreen = () -> Minecraft.getInstance().gui.setScreen(new ColonyGuideScreen());
    }
}

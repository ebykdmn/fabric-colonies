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
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.gui.screen.ingame.HandledScreens;

public class FabricColoniesClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(ModEntities.COLONIST, ColonistRenderer::new);
        HandledScreens.register(ModScreenHandlers.HUT_SCREEN_HANDLER, HutScreen::new);

        ClientPlayNetworking.registerGlobalReceiver(ColonySyncPayload.CHANNEL_ID, (client, handler, buf, responseSender) -> {
            ColonySyncPayload payload = ColonySyncPayload.read(buf);
            client.execute(() -> ClientColonyCache.update(payload));
        });

        ClientPlayNetworking.registerGlobalReceiver(OpenManagementPayload.CHANNEL_ID, (client, handler, buf, responseSender) -> {
            OpenManagementPayload payload = OpenManagementPayload.read(buf);
            client.execute(() -> {
                if (client.player != null && client.player.currentScreenHandler != client.player.playerScreenHandler) {
                    client.player.closeHandledScreen();
                }
                if (client.currentScreen instanceof ColonyManagementScreen existing && existing.getMode() == payload.mode()) {
                    client.setScreen(new ColonyManagementScreen(payload, existing.getSelectedCitizenUuid(), existing.getPage()));
                } else {
                    client.setScreen(new ColonyManagementScreen(payload));
                }
            });
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientColonyCache.clear());

        HutPlacementPreviewRenderer.register();
        ColonyGuideItem.clientOpenScreen = () ->
                net.minecraft.client.MinecraftClient.getInstance().setScreen(new ColonyGuideScreen());
    }
}

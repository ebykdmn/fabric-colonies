package com.fabriccolonies.registry;

import com.fabriccolonies.FabricColoniesMod;
import com.fabriccolonies.screen.HutScreenData;
import com.fabriccolonies.screen.HutScreenHandler;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.util.Identifier;

public final class ModScreenHandlers {
    private ModScreenHandlers() {}

    public static final ScreenHandlerType<HutScreenHandler> HUT_SCREEN_HANDLER = Registry.register(
            Registries.SCREEN_HANDLER,
            Identifier.of(FabricColoniesMod.MOD_ID, "hut_screen"),
            new ExtendedScreenHandlerType<>(HutScreenHandler::new, HutScreenData.CODEC)
    );

    public static void register() {
    }
}

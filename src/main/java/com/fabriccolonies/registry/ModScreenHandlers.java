package com.fabriccolonies.registry;

import com.fabriccolonies.FabricColoniesMod;
import com.fabriccolonies.screen.HutScreenData;
import com.fabriccolonies.screen.HutScreenHandler;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.MenuType;

public final class ModScreenHandlers {
    private ModScreenHandlers() {}

    public static final MenuType<HutScreenHandler> HUT_SCREEN_HANDLER = Registry.register(
            BuiltInRegistries.MENU,
            Identifier.fromNamespaceAndPath(FabricColoniesMod.MOD_ID, "hut_screen"),
            new ExtendedMenuType<>(HutScreenHandler::new, HutScreenData.CODEC)
    );

    public static void register() {}
}

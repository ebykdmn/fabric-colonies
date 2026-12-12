package com.fabriccolonies;

import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.command.ColonyCommand;
import com.fabriccolonies.config.ColonyConfig;
import com.fabriccolonies.network.ModNetworking;
import com.fabriccolonies.registry.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class FabricColoniesMod implements ModInitializer {
    public static final String MOD_ID = "fabriccolonies";
    public static final Logger LOGGER = LoggerFactory.getLogger("Fabric Colonies");

    @Override
    public void onInitialize() {
        ColonyConfig.load();

        ModBlocks.register();
        ModBlockEntities.register();
        ModEntities.register();
        ModItems.register();
        ModScreenHandlers.register();
        ModNetworking.registerServer();

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                ColonyCommand.register(dispatcher));

        ServerTickEvents.END_WORLD_TICK.register(world -> ColonyManager.get(world).tick(world));

        boolean mcaLoaded = FabricLoader.getInstance().isModLoaded("mca");
        boolean originsLoaded = FabricLoader.getInstance().isModLoaded("origins");
        boolean mcaOriginsLoaded = FabricLoader.getInstance().isModLoaded("mca_origins");

        LOGGER.info("Fabric Colonies initialized (conflict-free mode | mca={}, origins={}, mca_origins={})",
                mcaLoaded, originsLoaded, mcaOriginsLoaded);
    }
}

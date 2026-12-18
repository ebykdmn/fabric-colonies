package com.fabriccolonies.command;

import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.ColonyTheme;
import com.fabriccolonies.colony.ColonistJob;
import com.fabriccolonies.entity.ColonistEntity;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.entity.Entity;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.Collection;
import java.util.UUID;

public final class ColonyCommand {
    private ColonyCommand() {}

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("colony")
                .then(CommandManager.literal("info").executes(ctx -> showInfo(ctx.getSource())))
                .then(CommandManager.literal("list").executes(ctx -> listColonies(ctx.getSource())))
                .then(CommandManager.literal("rename")
                        .then(CommandManager.argument("name", StringArgumentType.greedyString())
                                .executes(ctx -> renameColony(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
                .then(CommandManager.literal("recruit").executes(ctx -> recruit(ctx.getSource())))
                .then(CommandManager.literal("freebuild")
                        .then(CommandManager.argument("enabled", BoolArgumentType.bool())
                                .executes(ctx -> setFreeBuild(ctx.getSource(), BoolArgumentType.getBool(ctx, "enabled")))))
                .then(CommandManager.literal("theme")
                        .then(CommandManager.argument("theme", StringArgumentType.word())
                                .executes(ctx -> setTheme(ctx.getSource(), StringArgumentType.getString(ctx, "theme")))))
                .then(CommandManager.literal("rally").executes(ctx -> rallyGuards(ctx.getSource())))
                .then(CommandManager.literal("abandon").executes(ctx -> abandonColony(ctx.getSource())))
        );
    }

    private static ColonyData resolvePlayerColony(ServerCommandSource source) {
        ServerPlayerEntity player = source.getPlayer();
        ServerWorld world = source.getWorld();
        ColonyManager manager = ColonyManager.get(world);
        if (player != null) {
            ColonyData at = manager.findColonyAt(player.getBlockPos());
            if (at != null) return at;
            var owned = manager.findColoniesByOwner(player.getUuid());
            if (!owned.isEmpty()) return owned.get(0);
        }
        return null;
    }

    private static int showInfo(ServerCommandSource source) {
        ColonyData colony = resolvePlayerColony(source);
        if (colony == null) {
            source.sendFeedback(() -> Text.translatable("message.fabriccolonies.not_in_colony").formatted(Formatting.YELLOW), false);
            return 0;
        }
        source.sendFeedback(() -> Text.translatable(
                "message.fabriccolonies.cmd_info",
                colony.getName(),
                colony.getOwnerName(),
                colony.getTownHallLevel(),
                colony.getColonistUuids().size(),
                colony.getCitizenCap(),
                colony.getHuts().size(),
                colony.getBuildQueue().size(),
                colony.getRadius(),
                colony.isFreeBuildMode() ? "ON" : "OFF"
        ).formatted(Formatting.GOLD), false);
        return 1;
    }

    private static int listColonies(ServerCommandSource source) {
        Collection<ColonyData> all = ColonyManager.get(source.getWorld()).getAllColonies();
        if (all.isEmpty()) {
            source.sendFeedback(() -> Text.translatable("message.fabriccolonies.no_colonies_world").formatted(Formatting.GRAY), false);
            return 0;
        }
        for (ColonyData c : all) {
            source.sendFeedback(() -> Text.literal("#" + c.getId() + " " + c.getName()
                    + " (" + c.getOwnerName() + ") - "
                    + c.getColonistUuids().size() + "/" + c.getCitizenCap()
                    + " @ " + c.getTownHallPos().toShortString()).formatted(Formatting.AQUA), false);
        }
        return all.size();
    }

    private static int renameColony(ServerCommandSource source, String newName) {
        ColonyData colony = resolvePlayerColony(source);
        if (colony == null) {
            source.sendFeedback(() -> Text.translatable("message.fabriccolonies.not_in_colony").formatted(Formatting.YELLOW), false);
            return 0;
        }
        colony.setName(newName);
        ColonyManager.get(source.getWorld()).markDirty();
        source.sendFeedback(() -> Text.translatable("message.fabriccolonies.renamed", colony.getName()).formatted(Formatting.GREEN), false);
        return 1;
    }

    private static int recruit(ServerCommandSource source) {
        ColonyData colony = resolvePlayerColony(source);
        if (colony == null) {
            source.sendFeedback(() -> Text.translatable("message.fabriccolonies.not_in_colony").formatted(Formatting.YELLOW), false);
            return 0;
        }
        ColonyManager manager = ColonyManager.get(source.getWorld());
        ColonistEntity spawned = manager.recruitColonist(source.getWorld(), colony);
        if (spawned == null) {
            source.sendFeedback(() -> Text.translatable("message.fabriccolonies.cap_reached", colony.getCitizenCap()).formatted(Formatting.YELLOW), false);
            return 0;
        }
        source.sendFeedback(() -> Text.translatable("message.fabriccolonies.colonist_joined", spawned.getColonistName(), colony.getName()).formatted(Formatting.GREEN), false);
        return 1;
    }

    private static int setFreeBuild(ServerCommandSource source, boolean enabled) {
        ColonyData colony = resolvePlayerColony(source);
        if (colony == null) {
            source.sendFeedback(() -> Text.translatable("message.fabriccolonies.not_in_colony").formatted(Formatting.YELLOW), false);
            return 0;
        }
        colony.setFreeBuildMode(enabled);
        ColonyManager.get(source.getWorld()).markDirty();
        source.sendFeedback(() -> Text.translatable(
                enabled ? "message.fabriccolonies.free_build_on" : "message.fabriccolonies.free_build_off"
        ).formatted(Formatting.AQUA), false);
        return 1;
    }

    private static int setTheme(ServerCommandSource source, String themeName) {
        ColonyData colony = resolvePlayerColony(source);
        if (colony == null) {
            source.sendFeedback(() -> Text.translatable("message.fabriccolonies.not_in_colony").formatted(Formatting.YELLOW), false);
            return 0;
        }
        ColonyTheme theme = ColonyTheme.byId(themeName);
        colony.setTheme(theme);
        ColonyManager.get(source.getWorld()).markDirty();
        source.sendFeedback(() -> Text.translatable("message.fabriccolonies.theme_changed", theme.getDisplayName()).formatted(Formatting.AQUA), false);
        return 1;
    }

    private static int rallyGuards(ServerCommandSource source) {
        ServerPlayerEntity player = source.getPlayer();
        ColonyData colony = resolvePlayerColony(source);
        if (player == null || colony == null) {
            source.sendFeedback(() -> Text.translatable("message.fabriccolonies.not_in_colony").formatted(Formatting.YELLOW), false);
            return 0;
        }
        ServerWorld sw = source.getWorld();
        int count = 0;
        for (UUID uuid : colony.getColonistUuids()) {
            Entity e = sw.getEntity(uuid);
            if (e instanceof ColonistEntity colonist && colonist.isAlive() && colonist.getJob() == ColonistJob.GUARD) {
                colonist.setRallyPos(player.getBlockPos(), 600);
                count++;
            }
        }
        int finalCount = count;
        source.sendFeedback(() -> Text.translatable("message.fabriccolonies.guards_rallied", finalCount).formatted(Formatting.GOLD), false);
        return count;
    }

    private static int abandonColony(ServerCommandSource source) {
        ColonyData colony = resolvePlayerColony(source);
        if (colony == null) {
            source.sendFeedback(() -> Text.translatable("message.fabriccolonies.not_in_colony").formatted(Formatting.YELLOW), false);
            return 0;
        }
        String name = colony.getName();
        ColonyManager.get(source.getWorld()).deleteColony(colony.getId());
        source.sendFeedback(() -> Text.translatable("message.fabriccolonies.abandoned", name).formatted(Formatting.RED), false);
        return 1;
    }
}

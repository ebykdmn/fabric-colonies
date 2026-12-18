package com.fabriccolonies.command;

import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.ColonyTheme;
import com.fabriccolonies.colony.ColonistJob;
import com.fabriccolonies.entity.ColonistEntity;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.Collection;
import java.util.UUID;

public final class ColonyCommand {
    private ColonyCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("colony")
                .then(Commands.literal("info").executes(ctx -> showInfo(ctx.getSource())))
                .then(Commands.literal("list").executes(ctx -> listColonies(ctx.getSource())))
                .then(Commands.literal("rename")
                        .then(Commands.argument("name", StringArgument.greedyString())
                                .executes(ctx -> renameColony(ctx.getSource(), StringArgument.getString(ctx, "name")))))
                .then(Commands.literal("recruit").executes(ctx -> recruit(ctx.getSource())))
                .then(Commands.literal("freebuild")
                        .then(Commands.argument("enabled", BooleanArgument.bool())
                                .executes(ctx -> setFreeBuild(ctx.getSource(), BooleanArgument.getBool(ctx, "enabled")))))
                .then(Commands.literal("theme")
                        .then(Commands.argument("theme", StringArgument.word())
                                .executes(ctx -> setTheme(ctx.getSource(), StringArgument.getString(ctx, "theme")))))
                .then(Commands.literal("rally").executes(ctx -> rallyGuards(ctx.getSource())))
                .then(Commands.literal("abandon").executes(ctx -> abandonColony(ctx.getSource())))
        );
    }

    private static ColonyData resolvePlayerColony(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        ServerLevel level = source.getLevel();
        ColonyManager manager = ColonyManager.get(level);
        if (player != null) {
            ColonyData at = manager.findColonyAt(player.blockPosition());
            if (at != null) return at;
            var owned = manager.findColoniesByOwner(player.getUUID());
            if (!owned.isEmpty()) return owned.get(0);
        }
        return null;
    }

    private static int showInfo(CommandSourceStack source) {
        ColonyData colony = resolvePlayerColony(source);
        if (colony == null) {
            source.sendSuccess(() -> Component.translatable("message.fabriccolonies.not_in_colony").withStyle(ChatFormatting.YELLOW), false);
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(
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
        ).withStyle(ChatFormatting.GOLD), false);
        return 1;
    }

    private static int listColonies(CommandSourceStack source) {
        Collection<ColonyData> all = ColonyManager.get(source.getLevel()).getAllColonies();
        if (all.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("message.fabriccolonies.no_colonies_world").withStyle(ChatFormatting.GRAY), false);
            return 0;
        }
        for (ColonyData c : all) {
            source.sendSuccess(() -> Component.literal("#" + c.getId() + " " + c.getName()
                    + " (" + c.getOwnerName() + ") - "
                    + c.getColonistUuids().size() + "/" + c.getCitizenCap()
                    + " @ " + c.getTownHallPos().toShortString()).withStyle(ChatFormatting.AQUA), false);
        }
        return all.size();
    }

    private static int renameColony(CommandSourceStack source, String newName) {
        ColonyData colony = resolvePlayerColony(source);
        if (colony == null) {
            source.sendSuccess(() -> Component.translatable("message.fabriccolonies.not_in_colony").withStyle(ChatFormatting.YELLOW), false);
            return 0;
        }
        colony.setName(newName);
        ColonyManager.get(source.getLevel()).setDirty();
        source.sendSuccess(() -> Component.translatable("message.fabriccolonies.renamed", colony.getName()).withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    private static int recruit(CommandSourceStack source) {
        ColonyData colony = resolvePlayerColony(source);
        if (colony == null) {
            source.sendSuccess(() -> Component.translatable("message.fabriccolonies.not_in_colony").withStyle(ChatFormatting.YELLOW), false);
            return 0;
        }
        ColonyManager manager = ColonyManager.get(source.getLevel());
        ColonistEntity spawned = manager.recruitColonist(source.getLevel(), colony);
        if (spawned == null) {
            source.sendSuccess(() -> Component.translatable("message.fabriccolonies.cap_reached", colony.getCitizenCap()).withStyle(ChatFormatting.YELLOW), false);
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("message.fabriccolonies.colonist_joined", spawned.getColonistName(), colony.getName()).withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    private static int setFreeBuild(CommandSourceStack source, boolean enabled) {
        ColonyData colony = resolvePlayerColony(source);
        if (colony == null) {
            source.sendSuccess(() -> Component.translatable("message.fabriccolonies.not_in_colony").withStyle(ChatFormatting.YELLOW), false);
            return 0;
        }
        colony.setFreeBuildMode(enabled);
        ColonyManager.get(source.getLevel()).setDirty();
        source.sendSuccess(() -> Component.translatable(
                enabled ? "message.fabriccolonies.free_build_on" : "message.fabriccolonies.free_build_off"
        ).withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    private static int setTheme(CommandSourceStack source, String themeName) {
        ColonyData colony = resolvePlayerColony(source);
        if (colony == null) {
            source.sendSuccess(() -> Component.translatable("message.fabriccolonies.not_in_colony").withStyle(ChatFormatting.YELLOW), false);
            return 0;
        }
        ColonyTheme theme = ColonyTheme.byId(themeName);
        colony.setTheme(theme);
        ColonyManager.get(source.getLevel()).setDirty();
        source.sendSuccess(() -> Component.translatable("message.fabriccolonies.theme_changed", theme.getDisplayName()).withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    private static int rallyGuards(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        ColonyData colony = resolvePlayerColony(source);
        if (player == null || colony == null) {
            source.sendSuccess(() -> Component.translatable("message.fabriccolonies.not_in_colony").withStyle(ChatFormatting.YELLOW), false);
            return 0;
        }
        ServerLevel sl = source.getLevel();
        int count = 0;
        for (UUID uuid : colony.getColonistUuids()) {
            Entity e = sl.getEntity(uuid);
            if (e instanceof ColonistEntity colonist && colonist.isAlive() && colonist.getJob() == ColonistJob.GUARD) {
                colonist.setRallyPos(player.blockPosition(), 600);
                count++;
            }
        }
        int finalCount = count;
        source.sendSuccess(() -> Component.translatable("message.fabriccolonies.guards_rallied", finalCount).withStyle(ChatFormatting.GOLD), false);
        return count;
    }

    private static int abandonColony(CommandSourceStack source) {
        ColonyData colony = resolvePlayerColony(source);
        if (colony == null) {
            source.sendSuccess(() -> Component.translatable("message.fabriccolonies.not_in_colony").withStyle(ChatFormatting.YELLOW), false);
            return 0;
        }
        String name = colony.getName();
        ColonyManager.get(source.getLevel()).deleteColony(colony.getId());
        source.sendSuccess(() -> Component.translatable("message.fabriccolonies.abandoned", name).withStyle(ChatFormatting.RED), false);
        return 1;
    }
}

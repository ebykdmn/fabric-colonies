package com.fabriccolonies.item;

import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.ColonistJob;
import com.fabriccolonies.entity.ColonistEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.UUID;
import java.util.function.Consumer;

public class ColonyHornItem extends Item {
    public ColonyHornItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (level instanceof ServerLevel sl) {
            ColonyData colony = ColonyManager.get(sl).findColonyAt(user.blockPosition());
            if (colony == null) {
                colony = ColonyManager.get(sl).findNearestColony(user.blockPosition());
            }
            if (colony == null) {
                user.sendOverlayMessage(Component.translatable("message.fabriccolonies.not_in_colony").withStyle(ChatFormatting.YELLOW));
                return InteractionResult.PASS;
            }
            int rallied = 0;
            for (UUID uuid : colony.getColonistUuids()) {
                Entity e = sl.getEntity(uuid);
                if (e instanceof ColonistEntity colonist && colonist.isAlive() && colonist.getJob() == ColonistJob.GUARD) {
                    colonist.setRallyPos(user.blockPosition(), 600);
                    rallied++;
                }
            }
            sl.playSound(null, user.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.PLAYERS, 1.0f, 1.1f);
            user.getCooldowns().addCooldown(stack, 60);
            user.sendOverlayMessage(Component.translatable("message.fabriccolonies.guards_rallied", rallied).withStyle(ChatFormatting.GOLD));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.fabriccolonies.colony_horn").withStyle(ChatFormatting.GRAY));
    }
}

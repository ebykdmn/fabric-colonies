package com.fabriccolonies.item;

import com.fabriccolonies.registry.ModBlocks;
import com.fabriccolonies.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

public class SupplyCampItem extends Item {
    public SupplyCampItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!level.isClientSide()) {
            giveOrDrop(level, user, new ItemStack(ModItems.COLONY_GUIDE, 1));
            giveOrDrop(level, user, new ItemStack(ModBlocks.TOWN_HALL_HUT, 1));
            giveOrDrop(level, user, new ItemStack(ModBlocks.BUILDER_HUT, 1));
            giveOrDrop(level, user, new ItemStack(ModItems.BUILD_TOOL, 1));
            giveOrDrop(level, user, new ItemStack(ModItems.COLONY_HORN, 1));
            giveOrDrop(level, user, new ItemStack(Items.OAK_PLANKS, 32));
            giveOrDrop(level, user, new ItemStack(Items.COBBLESTONE, 24));
            giveOrDrop(level, user, new ItemStack(Items.BREAD, 8));

            if (!user.getAbilities().instabuild) {
                stack.shrink(1);
            }
            level.playSound(null, user.blockPosition(), SoundEvents.CHEST_OPEN, SoundSource.PLAYERS, 0.8f, 1.0f);
            user.sendSystemMessage(Component.translatable("message.fabriccolonies.supply_camp_opened").withStyle(ChatFormatting.GOLD));
        }
        return InteractionResult.SUCCESS;
    }

    private static void giveOrDrop(Level level, Player player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            Containers.dropItemStack(level, player.getX(), player.getY(), player.getZ(), stack);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.fabriccolonies.supply_camp").withStyle(ChatFormatting.GRAY));
    }
}

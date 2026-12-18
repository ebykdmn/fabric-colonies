package com.fabriccolonies.item;

import com.fabriccolonies.registry.ModBlocks;
import com.fabriccolonies.registry.ModItems;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class SupplyCampItem extends Item {
    public SupplyCampItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient) {
            giveOrDrop(user, new ItemStack(ModItems.COLONY_GUIDE, 1));
            giveOrDrop(user, new ItemStack(ModBlocks.TOWN_HALL_HUT, 1));
            giveOrDrop(user, new ItemStack(ModBlocks.BUILDER_HUT, 1));
            giveOrDrop(user, new ItemStack(ModItems.BUILD_TOOL, 1));
            giveOrDrop(user, new ItemStack(ModItems.COLONY_HORN, 1));
            giveOrDrop(user, new ItemStack(Items.OAK_PLANKS, 32));
            giveOrDrop(user, new ItemStack(Items.COBBLESTONE, 24));
            giveOrDrop(user, new ItemStack(Items.BREAD, 8));

            if (!user.getAbilities().creativeMode) {
                stack.decrement(1);
            }
            world.playSound(null, user.getBlockPos(), SoundEvents.BLOCK_CHEST_OPEN, SoundCategory.PLAYERS, 0.8f, 1.0f);
            user.sendMessage(Text.translatable("message.fabriccolonies.supply_camp_opened").formatted(Formatting.GOLD), false);
        }
        return TypedActionResult.success(stack, world.isClient());
    }

    private static void giveOrDrop(PlayerEntity player, ItemStack stack) {
        if (!player.getInventory().insertStack(stack)) {
            player.dropItem(stack, false);
        }
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable("tooltip.fabriccolonies.supply_camp").formatted(Formatting.GRAY));
    }
}

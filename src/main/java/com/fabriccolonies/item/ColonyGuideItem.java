package com.fabriccolonies.item;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Interactive 2-page Colony Guide Book ("Koloni Rehberi") with complete mod handbook
 * and built-in visual 3x3 Crafting Recipe viewer (no REI/JEI required!).
 */
public class ColonyGuideItem extends Item {
    public static Runnable clientOpenScreen = () -> {};

    public ColonyGuideItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient) {
            user.playSound(SoundEvents.ITEM_BOOK_PAGE_TURN, 0.8f, 1.0f);
            clientOpenScreen.run();
        }
        return TypedActionResult.success(stack, world.isClient());
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable("tooltip.fabriccolonies.colony_guide").formatted(Formatting.GOLD));
    }
}

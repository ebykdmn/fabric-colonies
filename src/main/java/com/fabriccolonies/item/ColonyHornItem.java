package com.fabriccolonies.item;

import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.ColonistJob;
import com.fabriccolonies.entity.ColonistEntity;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public class ColonyHornItem extends Item {
    public ColonyHornItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world instanceof ServerWorld sw) {
            ColonyData colony = ColonyManager.get(sw).findColonyAt(user.getBlockPos());
            if (colony == null) {
                colony = ColonyManager.get(sw).findNearestColony(user.getBlockPos());
            }
            if (colony == null) {
                user.sendMessage(Text.translatable("message.fabriccolonies.not_in_colony").formatted(Formatting.YELLOW), true);
                return TypedActionResult.pass(stack);
            }
            int rallied = 0;
            for (UUID uuid : colony.getColonistUuids()) {
                Entity e = sw.getEntity(uuid);
                if (e instanceof ColonistEntity colonist && colonist.isAlive() && colonist.getJob() == ColonistJob.GUARD) {
                    colonist.setRallyPos(user.getBlockPos(), 600);
                    rallied++;
                }
            }
            sw.playSound(null, user.getBlockPos(), SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.PLAYERS, 1.0f, 1.1f);
            user.getItemCooldownManager().set(this, 60);
            user.sendMessage(Text.translatable("message.fabriccolonies.guards_rallied", rallied).formatted(Formatting.GOLD), true);
        }
        return TypedActionResult.success(stack, world.isClient());
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable("tooltip.fabriccolonies.colony_horn").formatted(Formatting.GRAY));
    }
}

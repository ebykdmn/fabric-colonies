package com.fabriccolonies.client.screen;

import com.fabriccolonies.colony.HutType;
import com.fabriccolonies.network.HutActionPayload;
import com.fabriccolonies.screen.HutScreenHandler;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.text.Text;

public class HutScreen extends HandledScreen<HutScreenHandler> {
    private ButtonWidget buildUpgradeButton;
    private ButtonWidget secondaryButton;

    public HutScreen(HutScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
        this.backgroundWidth = 176;
        this.backgroundHeight = 234;
        this.playerInventoryTitleY = HutScreenHandler.PLAYER_INV_Y - 11;
    }

    @Override
    protected void init() {
        super.init();
        int left = this.x;
        int top = this.y;

        this.buildUpgradeButton = this.addDrawableChild(ButtonWidget.builder(
                Text.translatable("gui.fabriccolonies.build_upgrade"),
                btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_BUILD_OR_UPGRADE))
        ).dimensions(left + 8, top + 56, 78, 18).build());

        HutType type = handler.getHutType();
        if (type == HutType.TOWN_HALL) {
            this.secondaryButton = this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("gui.fabriccolonies.recruit"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_RECRUIT_COLONIST))
            ).dimensions(left + 90, top + 56, 78, 18).build());
        } else if (type == HutType.BUILDER) {
            this.secondaryButton = this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("gui.fabriccolonies.toggle_free_build"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_TOGGLE_FREE_BUILD))
            ).dimensions(left + 90, top + 56, 78, 18).build());
        } else {
            this.secondaryButton = this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("gui.fabriccolonies.recall_worker"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_RECALL_WORKER))
            ).dimensions(left + 90, top + 56, 78, 18).build());
        }
    }

    @Override
    protected void handledScreenTick() {
        super.handledScreenTick();
        if (buildUpgradeButton != null) {
            int lvl = handler.getHutLevel();
            int max = handler.getMaxLevel();
            boolean building = handler.getBuildPercent() >= 0;
            buildUpgradeButton.active = !building && lvl < max && handler.getColonyId() > 0;
            if (building) {
                buildUpgradeButton.setMessage(Text.translatable("gui.fabriccolonies.building_pct", handler.getBuildPercent()));
            } else if (lvl == 0) {
                buildUpgradeButton.setMessage(Text.translatable("gui.fabriccolonies.build_lv1"));
            } else if (lvl < max) {
                buildUpgradeButton.setMessage(Text.translatable("gui.fabriccolonies.upgrade_lv", lvl + 1));
            } else {
                buildUpgradeButton.setMessage(Text.translatable("gui.fabriccolonies.max_level"));
            }
        }
        if (secondaryButton != null && handler.getHutType() == HutType.BUILDER) {
            secondaryButton.setMessage(handler.isFreeBuildMode()
                    ? Text.translatable("gui.fabriccolonies.mode_free")
                    : Text.translatable("gui.fabriccolonies.mode_normal"));
        }
    }

    @Override
    protected void drawBackground(DrawContext context, float delta, int mouseX, int mouseY) {
        int left = this.x;
        int top = this.y;

        // Clean Minecraft-styled wooden/stone panel (no external GUI sheet dependency)
        context.fill(left, top, left + backgroundWidth, top + backgroundHeight, 0xFFC6C6C6);
        context.drawBorder(left, top, backgroundWidth, backgroundHeight, 0xFF373737);
        context.drawBorder(left + 1, top + 1, backgroundWidth - 2, backgroundHeight - 2, 0xFFFFFFFF);

        // Info header box
        context.fill(left + 6, top + 16, left + backgroundWidth - 6, top + 53, 0xFF3A3A3A);
        context.drawBorder(left + 6, top + 16, backgroundWidth - 12, 37, 0xFF1F1F1F);

        // Slot backgrounds: 3x9 hut chest
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlotBg(context, left + 7 + col * 18, top + HutScreenHandler.HUT_SLOTS_Y - 1 + row * 18);
            }
        }
        // Slot backgrounds: player inventory + hotbar
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlotBg(context, left + 7 + col * 18, top + HutScreenHandler.PLAYER_INV_Y - 1 + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawSlotBg(context, left + 7 + col * 18, top + HutScreenHandler.HOTBAR_Y - 1 + 0);
        }
    }

    private static void drawSlotBg(DrawContext context, int sx, int sy) {
        context.fill(sx, sy, sx + 18, sy + 18, 0xFF8B8B8B);
        context.fill(sx, sy, sx + 17, sy + 1, 0xFF373737);
        context.fill(sx, sy, sx + 1, sy + 17, 0xFF373737);
        context.fill(sx + 1, sy + 17, sx + 18, sy + 18, 0xFFFFFFFF);
        context.fill(sx + 17, sy + 1, sx + 18, sy + 18, 0xFFFFFFFF);
    }

    @Override
    protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
        context.drawText(this.textRenderer, this.title, 8, 5, 0x404040, false);

        Text line1 = Text.translatable("gui.fabriccolonies.colony_line",
                handler.getColonyName(), handler.getHutLevel(), handler.getMaxLevel());
        Text line2 = handler.getHutType() == HutType.TOWN_HALL
                ? Text.translatable("gui.fabriccolonies.citizens_line", handler.getCitizenCount(), handler.getCitizenCap(), handler.getBuildQueueSize())
                : Text.translatable("gui.fabriccolonies.worker_line", handler.getWorkerName());
        Text line3 = handler.getBuildPercent() >= 0
                ? Text.translatable("gui.fabriccolonies.progress_line", handler.getBuildPercent())
                : (handler.isFreeBuildMode()
                    ? Text.translatable("gui.fabriccolonies.hint_free")
                    : Text.translatable("gui.fabriccolonies.hint_normal"));

        context.drawText(this.textRenderer, line1, 10, 20, 0xFFFFD700, false);
        context.drawText(this.textRenderer, line2, 10, 31, 0xFFE0E0E0, false);
        context.drawText(this.textRenderer, line3, 10, 42, 0xFF90EE90, false);

        context.drawText(this.textRenderer, this.playerInventoryTitle, 8, this.playerInventoryTitleY, 0x404040, false);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context, mouseX, mouseY, delta);
        super.render(context, mouseX, mouseY, delta);
        this.drawMouseoverTooltip(context, mouseX, mouseY);
    }
}

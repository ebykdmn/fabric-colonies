package com.fabriccolonies.client.screen;

import com.fabriccolonies.colony.ColonyTheme;
import com.fabriccolonies.colony.HutType;
import com.fabriccolonies.network.HutActionPayload;
import com.fabriccolonies.screen.HutScreenHandler;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class HutScreen extends AbstractContainerScreen<HutScreenHandler> {
    private Button buildUpgradeButton;
    private Button secondaryButton;
    private Button themeButton;
    private Button requestsButton;
    private Button guideButton;
    private final List<Button> themeDropdownButtons = new ArrayList<>();
    private boolean showGuide = false;
    private boolean showThemeDropdown = false;

    public HutScreen(HutScreenHandler handler, Inventory inventory, Component title) {
        super(handler, inventory, title, 176, 234);
        this.inventoryLabelY = HutScreenHandler.PLAYER_INV_Y - 11;
    }

    @Override
    protected void init() {
        super.init();
        int left = this.leftPos;
        int top = this.topPos;

        HutType type = menu.getHutType();
        if (type == HutType.TOWN_HALL) {
            this.buildUpgradeButton = this.addRenderableWidget(Button.builder(
                    Component.translatable("gui.fabriccolonies.build_upgrade"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_BUILD_OR_UPGRADE))
            ).bounds(left + 7, top + 56, 54, 18).build());

            this.secondaryButton = this.addRenderableWidget(Button.builder(
                    Component.translatable("gui.fabriccolonies.recruit_short"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_RECRUIT_COLONIST))
            ).bounds(left + 63, top + 56, 50, 18).build());

            this.themeButton = this.addRenderableWidget(Button.builder(
                    themeLabel(menu.getTheme()),
                    btn -> toggleThemeDropdown()
            ).bounds(left + 115, top + 56, 54, 18).build());

            // Dropdown list showing ALL 5 colony themes at once (hidden until clicked!)
            themeDropdownButtons.clear();
            ColonyTheme[] allThemes = ColonyTheme.values();
            for (int i = 0; i < allThemes.length; i++) {
                ColonyTheme t = allThemes[i];
                int ord = t.ordinal();
                Button opt = this.addRenderableWidget(Button.builder(
                        t.getDisplayName(),
                        btn -> {
                            ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_SET_THEME_BASE + ord));
                            showThemeDropdown = false;
                            updateDropdownVisibility();
                        }
                ).bounds(left + 101, top + 75 + i * 17, 68, 16).build());
                opt.setVisible(false);
                themeDropdownButtons.add(opt);
            }

            // Top bar: 'Talep(N)' + 'Halk' (Citizen Control Center) + 'Kayıp' (Stats) + '?' Guide
            this.requestsButton = this.addRenderableWidget(Button.builder(
                    Component.translatable("gui.fabriccolonies.requests_btn", menu.getOpenRequestCount()),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_OPEN_REQUESTS))
            ).bounds(left + 54, top + 2, 44, 13).build());

            this.addRenderableWidget(Button.builder(
                    Component.translatable("gui.fabriccolonies.citizens_btn"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_OPEN_CITIZENS))
            ).bounds(left + 99, top + 2, 30, 13).build());

            this.addRenderableWidget(Button.builder(
                    Component.translatable("gui.fabriccolonies.stats_btn"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_OPEN_STATS))
            ).bounds(left + 130, top + 2, 29, 13).build());

            this.guideButton = this.addRenderableWidget(Button.builder(
                    Component.literal("?"),
                    btn -> showGuide = !showGuide
            ).bounds(left + 160, top + 2, 12, 13).build());
        } else if (type == HutType.GUARD_TOWER) {
            this.buildUpgradeButton = this.addRenderableWidget(Button.builder(
                    Component.translatable("gui.fabriccolonies.build_upgrade"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_BUILD_OR_UPGRADE))
            ).bounds(left + 7, top + 56, 50, 18).build());

            this.addRenderableWidget(Button.builder(
                    Component.translatable("gui.fabriccolonies.recruit_guard"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_RECRUIT_FOR_HUT))
            ).bounds(left + 59, top + 56, 52, 18).build());

            this.addRenderableWidget(Button.builder(
                    Component.translatable("gui.fabriccolonies.assign_btn"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_OPEN_ASSIGNMENTS))
            ).bounds(left + 113, top + 56, 56, 18).build());
        } else if (type == HutType.MINER || type == HutType.LUMBERJACK || type == HutType.HERDER) {
            String markerKey = switch (type) {
                case MINER -> "gui.fabriccolonies.give_mine_marker";
                case HERDER -> "gui.fabriccolonies.give_pasture_marker";
                default -> "gui.fabriccolonies.give_lumber_marker";
            };
            String recruitKey = switch (type) {
                case MINER -> "gui.fabriccolonies.recruit_miner";
                case HERDER -> "gui.fabriccolonies.recruit_herder";
                default -> "gui.fabriccolonies.recruit_lumber";
            };
            // Top bar right: Give dedicated Marker Item ('Maden İşareti' / 'Orman İşareti' / 'Otlak İşareti')
            this.addRenderableWidget(Button.builder(
                    Component.translatable(markerKey),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_GIVE_MARKER))
            ).bounds(left + 98, top + 2, 72, 13).build());

            this.buildUpgradeButton = this.addRenderableWidget(Button.builder(
                    Component.translatable("gui.fabriccolonies.build_upgrade"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_BUILD_OR_UPGRADE))
            ).bounds(left + 7, top + 56, 50, 18).build());

            this.addRenderableWidget(Button.builder(
                    Component.translatable(recruitKey),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_RECRUIT_FOR_HUT))
            ).bounds(left + 59, top + 56, 52, 18).build());

            this.addRenderableWidget(Button.builder(
                    Component.translatable("gui.fabriccolonies.assign_btn"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_OPEN_ASSIGNMENTS))
            ).bounds(left + 113, top + 56, 56, 18).build());
        } else if (type == HutType.BUILDER) {
            // Top bar right: Recall Builder(s) right to Builder's Hut so player can follow and inspect any stuck path!
            this.addRenderableWidget(Button.builder(
                    Component.translatable("gui.fabriccolonies.recall_short"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_RECALL_WORKER))
            ).bounds(left + 124, top + 2, 46, 13).build());

            this.buildUpgradeButton = this.addRenderableWidget(Button.builder(
                    Component.translatable("gui.fabriccolonies.build_upgrade"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_BUILD_OR_UPGRADE))
            ).bounds(left + 7, top + 56, 50, 18).build());

            this.addRenderableWidget(Button.builder(
                    Component.translatable("gui.fabriccolonies.recruit_builder"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_RECRUIT_FOR_HUT))
            ).bounds(left + 59, top + 56, 54, 18).build());

            this.secondaryButton = this.addRenderableWidget(Button.builder(
                    Component.translatable("gui.fabriccolonies.toggle_free_build"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_TOGGLE_FREE_BUILD))
            ).bounds(left + 115, top + 56, 54, 18).build());
        } else {
            this.buildUpgradeButton = this.addRenderableWidget(Button.builder(
                    Component.translatable("gui.fabriccolonies.build_upgrade"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_BUILD_OR_UPGRADE))
            ).bounds(left + 8, top + 56, 78, 18).build());

            if (type == HutType.FISHERMAN) {
                this.addRenderableWidget(Button.builder(
                        Component.translatable("gui.fabriccolonies.give_pond_marker"),
                        btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_GIVE_MARKER))
                ).bounds(left + 98, top + 2, 72, 13).build());
            } else if (type == HutType.WAREHOUSE) {
                this.addRenderableWidget(Button.builder(
                        Component.translatable("gui.fabriccolonies.give_postbox"),
                        btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_GIVE_POSTBOX))
                ).bounds(left + 92, top + 2, 78, 13).build());
            }

            this.secondaryButton = this.addRenderableWidget(Button.builder(
                    Component.translatable("gui.fabriccolonies.recall_worker"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(menu.getHutPos(), HutActionPayload.ACTION_RECALL_WORKER))
            ).bounds(left + 90, top + 56, 78, 18).build());
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (buildUpgradeButton != null) {
            int lvl = menu.getHutLevel();
            int max = menu.getMaxLevel();
            boolean building = menu.getBuildPercent() >= 0;
            buildUpgradeButton.active = !building && lvl < max && menu.getColonyId() > 0;
            if (building) {
                buildUpgradeButton.setMessage(Component.translatable("gui.fabriccolonies.building_pct", menu.getBuildPercent()));
            } else if (lvl == 0) {
                buildUpgradeButton.setMessage(Component.translatable("gui.fabriccolonies.build_lv1"));
            } else if (lvl < max) {
                buildUpgradeButton.setMessage(Component.translatable("gui.fabriccolonies.upgrade_lv", lvl + 1));
            } else {
                buildUpgradeButton.setMessage(Component.translatable("gui.fabriccolonies.max_level"));
            }
        }
        if (secondaryButton != null && menu.getHutType() == HutType.BUILDER) {
            secondaryButton.setMessage(menu.isFreeBuildMode()
                    ? Component.translatable("gui.fabriccolonies.mode_free")
                    : Component.translatable("gui.fabriccolonies.mode_normal"));
        }
        if (themeButton != null) {
            themeButton.setMessage(themeLabel(menu.getTheme()));
            updateDropdownVisibility();
        }
        if (requestsButton != null) {
            requestsButton.setMessage(Component.translatable("gui.fabriccolonies.requests_btn", menu.getOpenRequestCount()));
        }
    }

    private Component themeLabel(ColonyTheme theme) {
        return theme.getDisplayName().copy().append(Component.literal(showThemeDropdown ? " \u25B2" : " \u25BC"));
    }

    private void toggleThemeDropdown() {
        showThemeDropdown = !showThemeDropdown;
        if (showThemeDropdown) showGuide = false;
        updateDropdownVisibility();
    }

    private void updateDropdownVisibility() {
        ColonyTheme active = menu.getTheme();
        ColonyTheme[] all = ColonyTheme.values();
        for (int i = 0; i < themeDropdownButtons.size() && i < all.length; i++) {
            Button b = themeDropdownButtons.get(i);
            b.setVisible(showThemeDropdown);
            Component lbl = all[i] == active
                    ? Component.literal("\u2713 ").append(all[i].getDisplayName()).withStyle(net.minecraft.ChatFormatting.GOLD)
                    : all[i].getDisplayName();
            b.setMessage(lbl);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor context) {
        super.extractBackground(context);
        int left = this.leftPos;
        int top = this.topPos;

        context.fill(left, top, left + imageWidth, top + imageHeight, 0xFFC6C6C6);
        context.outline(left, top, imageWidth, imageHeight, 0xFF373737);
        context.outline(left + 1, top + 1, imageWidth - 2, imageHeight - 2, 0xFFFFFFFF);

        context.fill(left + 6, top + 16, left + imageWidth - 6, top + 53, 0xFF3A3A3A);
        context.outline(left + 6, top + 16, imageWidth - 12, 37, 0xFF1F1F1F);

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlotBg(context, left + 7 + col * 18, top + HutScreenHandler.HUT_SLOTS_Y - 1 + row * 18);
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlotBg(context, left + 7 + col * 18, top + HutScreenHandler.PLAYER_INV_Y - 1 + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawSlotBg(context, left + 7 + col * 18, top + HutScreenHandler.HOTBAR_Y - 1);
        }
    }

    private static void drawSlotBg(GuiGraphicsExtractor context, int sx, int sy) {
        context.fill(sx, sy, sx + 18, sy + 18, 0xFF8B8B8B);
        context.fill(sx, sy, sx + 17, sy + 1, 0xFF373737);
        context.fill(sx, sy, sx + 1, sy + 17, 0xFF373737);
        context.fill(sx + 1, sy + 17, sx + 18, sy + 18, 0xFFFFFFFF);
        context.fill(sx + 17, sy + 1, sx + 18, sy + 18, 0xFFFFFFFF);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor context) {
        int titleMaxW = switch (menu.getHutType()) {
            case TOWN_HALL -> 46;
            case MINER, LUMBERJACK, HERDER, FISHERMAN, WAREHOUSE -> 84;
            case BUILDER -> 108;
            default -> 160;
        };
        String trimmedTitle = this.font.plainSubstrByWidth(this.title.getString(), titleMaxW);
        context.text(this.font, trimmedTitle, 6, 5, 0xFF404040, false);

        Component line1 = Component.translatable("gui.fabriccolonies.colony_line",
                menu.getColonyName(), menu.getHutLevel(), menu.getMaxLevel());
        Component line2 = menu.getHutType() == HutType.TOWN_HALL
                ? Component.translatable("gui.fabriccolonies.citizens_line", menu.getCitizenCount(), menu.getCitizenCap(), menu.getBuildQueueSize())
                : Component.translatable("gui.fabriccolonies.worker_line", menu.getWorkerName());
        Component line3;
        if (menu.getBuildPercent() >= 0) {
            line3 = Component.translatable("gui.fabriccolonies.progress_line", menu.getBuildPercent());
        } else if (menu.getHutType() == HutType.TOWN_HALL) {
            line3 = Component.translatable("gui.fabriccolonies.theme_line", menu.getTheme().getDisplayName());
        } else if (menu.hasWorker()) {
            line3 = Component.translatable("gui.fabriccolonies.status_line", Component.translatable(menu.getWorkerStatusKey()));
        } else {
            line3 = menu.isFreeBuildMode()
                    ? Component.translatable("gui.fabriccolonies.hint_free")
                    : Component.translatable("gui.fabriccolonies.hint_normal");
        }

        context.text(this.font, line1, 10, 20, 0xFFFFD700, false);
        context.text(this.font, line2, 10, 31, 0xFFE0E0E0, false);
        context.text(this.font, line3, 10, 42, 0xFF90EE90, false);

        context.text(this.font, this.playerInventoryTitle, 8, this.inventoryLabelY, 0xFF404040, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        super.extractRenderState(context);

        if (showGuide && menu.getHutType() == HutType.TOWN_HALL) {
            int gx = this.leftPos + 6;
            int gy = this.topPos + 78;
            int gw = this.imageWidth - 12;
            int gh = 148;
            context.fill(gx, gy, gx + gw, gy + gh, 0xF0222428);
            context.outline(gx, gy, gw, gh, 0xFFFFD700);

            int cy = gy + 6;
            context.text(this.font, Component.translatable("gui.fabriccolonies.guide_title"), gx + 6, cy, 0xFFFFD700, false);
            cy += 14;

            String[] keys = {
                    "gui.fabriccolonies.guide_1",
                    "gui.fabriccolonies.guide_2",
                    "gui.fabriccolonies.guide_3",
                    "gui.fabriccolonies.guide_4"
            };
            for (String k : keys) {
                List<FormattedCharSequence> wrapped = this.font.split(Component.translatable(k), gw - 12);
                for (FormattedCharSequence line : wrapped) {
                    context.text(this.font, line, gx + 6, cy, 0xFFE8E8E8, false);
                    cy += 10;
                }
                cy += 4;
            }
        }
    }
}

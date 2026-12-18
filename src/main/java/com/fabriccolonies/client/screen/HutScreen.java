package com.fabriccolonies.client.screen;

import com.fabriccolonies.colony.ColonyTheme;
import com.fabriccolonies.colony.HutType;
import com.fabriccolonies.network.HutActionPayload;
import com.fabriccolonies.screen.HutScreenHandler;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

public class HutScreen extends HandledScreen<HutScreenHandler> {
    private ButtonWidget buildUpgradeButton;
    private ButtonWidget secondaryButton;
    private ButtonWidget themeButton;
    private ButtonWidget requestsButton;
    private ButtonWidget guideButton;
    private final List<ButtonWidget> themeDropdownButtons = new ArrayList<>();
    private boolean showGuide = false;
    private boolean showThemeDropdown = false;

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

        HutType type = handler.getHutType();
        if (type == HutType.TOWN_HALL) {
            this.buildUpgradeButton = this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("gui.fabriccolonies.build_upgrade"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_BUILD_OR_UPGRADE))
            ).dimensions(left + 7, top + 56, 54, 18).build());

            this.secondaryButton = this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("gui.fabriccolonies.recruit_short"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_RECRUIT_COLONIST))
            ).dimensions(left + 63, top + 56, 50, 18).build());

            this.themeButton = this.addDrawableChild(ButtonWidget.builder(
                    themeLabel(handler.getTheme()),
                    btn -> toggleThemeDropdown()
            ).dimensions(left + 115, top + 56, 54, 18).build());

            // Dropdown list showing ALL 5 colony themes at once (hidden until clicked!)
            themeDropdownButtons.clear();
            ColonyTheme[] allThemes = ColonyTheme.values();
            for (int i = 0; i < allThemes.length; i++) {
                ColonyTheme t = allThemes[i];
                int ord = t.ordinal();
                ButtonWidget opt = this.addDrawableChild(ButtonWidget.builder(
                        t.getDisplayName(),
                        btn -> {
                            ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_SET_THEME_BASE + ord));
                            showThemeDropdown = false;
                            updateDropdownVisibility();
                        }
                ).dimensions(left + 101, top + 75 + i * 17, 68, 16).build());
                opt.visible = false;
                themeDropdownButtons.add(opt);
            }

            // Top bar: 'Talep(N)' + 'Halk' (Citizen Control Center) + 'Kayıp' (Stats) + '?' Guide
            this.requestsButton = this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("gui.fabriccolonies.requests_btn", handler.getOpenRequestCount()),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_OPEN_REQUESTS))
            ).dimensions(left + 54, top + 2, 44, 13).build());

            this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("gui.fabriccolonies.citizens_btn"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_OPEN_CITIZENS))
            ).dimensions(left + 99, top + 2, 30, 13).build());

            this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("gui.fabriccolonies.stats_btn"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_OPEN_STATS))
            ).dimensions(left + 130, top + 2, 29, 13).build());

            this.guideButton = this.addDrawableChild(ButtonWidget.builder(
                    Text.literal("?"),
                    btn -> showGuide = !showGuide
            ).dimensions(left + 160, top + 2, 12, 13).build());
        } else if (type == HutType.GUARD_TOWER) {
            this.buildUpgradeButton = this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("gui.fabriccolonies.build_upgrade"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_BUILD_OR_UPGRADE))
            ).dimensions(left + 7, top + 56, 50, 18).build());

            this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("gui.fabriccolonies.recruit_guard"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_RECRUIT_FOR_HUT))
            ).dimensions(left + 59, top + 56, 52, 18).build());

            this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("gui.fabriccolonies.assign_btn"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_OPEN_ASSIGNMENTS))
            ).dimensions(left + 113, top + 56, 56, 18).build());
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
            this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable(markerKey),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_GIVE_MARKER))
            ).dimensions(left + 98, top + 2, 72, 13).build());

            this.buildUpgradeButton = this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("gui.fabriccolonies.build_upgrade"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_BUILD_OR_UPGRADE))
            ).dimensions(left + 7, top + 56, 50, 18).build());

            this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable(recruitKey),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_RECRUIT_FOR_HUT))
            ).dimensions(left + 59, top + 56, 52, 18).build());

            this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("gui.fabriccolonies.assign_btn"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_OPEN_ASSIGNMENTS))
            ).dimensions(left + 113, top + 56, 56, 18).build());
        } else if (type == HutType.BUILDER) {
            // Top bar right: Recall Builder(s) right to Builder's Hut so player can follow and inspect any stuck path!
            this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("gui.fabriccolonies.recall_short"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_RECALL_WORKER))
            ).dimensions(left + 124, top + 2, 46, 13).build());

            this.buildUpgradeButton = this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("gui.fabriccolonies.build_upgrade"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_BUILD_OR_UPGRADE))
            ).dimensions(left + 7, top + 56, 50, 18).build());

            this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("gui.fabriccolonies.recruit_builder"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_RECRUIT_FOR_HUT))
            ).dimensions(left + 59, top + 56, 54, 18).build());

            this.secondaryButton = this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("gui.fabriccolonies.toggle_free_build"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_TOGGLE_FREE_BUILD))
            ).dimensions(left + 115, top + 56, 54, 18).build());
        } else {
            this.buildUpgradeButton = this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable("gui.fabriccolonies.build_upgrade"),
                    btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_BUILD_OR_UPGRADE))
            ).dimensions(left + 8, top + 56, 78, 18).build());

            if (type == HutType.FISHERMAN) {
                this.addDrawableChild(ButtonWidget.builder(
                        Text.translatable("gui.fabriccolonies.give_pond_marker"),
                        btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_GIVE_MARKER))
                ).dimensions(left + 98, top + 2, 72, 13).build());
            } else if (type == HutType.WAREHOUSE) {
                this.addDrawableChild(ButtonWidget.builder(
                        Text.translatable("gui.fabriccolonies.give_postbox"),
                        btn -> ClientPlayNetworking.send(new HutActionPayload(handler.getHutPos(), HutActionPayload.ACTION_GIVE_POSTBOX))
                ).dimensions(left + 92, top + 2, 78, 13).build());
            }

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
        if (themeButton != null) {
            themeButton.setMessage(themeLabel(handler.getTheme()));
            updateDropdownVisibility();
        }
        if (requestsButton != null) {
            requestsButton.setMessage(Text.translatable("gui.fabriccolonies.requests_btn", handler.getOpenRequestCount()));
        }
    }

    private Text themeLabel(ColonyTheme theme) {
        return theme.getDisplayName().copy().append(Text.literal(showThemeDropdown ? " \u25B2" : " \u25BC"));
    }

    private void toggleThemeDropdown() {
        showThemeDropdown = !showThemeDropdown;
        if (showThemeDropdown) showGuide = false;
        updateDropdownVisibility();
    }

    private void updateDropdownVisibility() {
        ColonyTheme active = handler.getTheme();
        ColonyTheme[] all = ColonyTheme.values();
        for (int i = 0; i < themeDropdownButtons.size() && i < all.length; i++) {
            ButtonWidget b = themeDropdownButtons.get(i);
            b.visible = showThemeDropdown;
            Text lbl = all[i] == active
                    ? Text.literal("\u2713 ").append(all[i].getDisplayName()).formatted(net.minecraft.util.Formatting.GOLD)
                    : all[i].getDisplayName();
            b.setMessage(lbl);
        }
    }

    @Override
    protected void drawBackground(DrawContext context, float delta, int mouseX, int mouseY) {
        int left = this.x;
        int top = this.y;

        context.fill(left, top, left + backgroundWidth, top + backgroundHeight, 0xFFC6C6C6);
        context.drawBorder(left, top, backgroundWidth, backgroundHeight, 0xFF373737);
        context.drawBorder(left + 1, top + 1, backgroundWidth - 2, backgroundHeight - 2, 0xFFFFFFFF);

        context.fill(left + 6, top + 16, left + backgroundWidth - 6, top + 53, 0xFF3A3A3A);
        context.drawBorder(left + 6, top + 16, backgroundWidth - 12, 37, 0xFF1F1F1F);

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

    private static void drawSlotBg(DrawContext context, int sx, int sy) {
        context.fill(sx, sy, sx + 18, sy + 18, 0xFF8B8B8B);
        context.fill(sx, sy, sx + 17, sy + 1, 0xFF373737);
        context.fill(sx, sy, sx + 1, sy + 17, 0xFF373737);
        context.fill(sx + 1, sy + 17, sx + 18, sy + 18, 0xFFFFFFFF);
        context.fill(sx + 17, sy + 1, sx + 18, sy + 18, 0xFFFFFFFF);
    }

    @Override
    protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
        int titleMaxW = switch (handler.getHutType()) {
            case TOWN_HALL -> 46;
            case MINER, LUMBERJACK, HERDER, FISHERMAN, WAREHOUSE -> 84;
            case BUILDER -> 108;
            default -> 160;
        };
        String trimmedTitle = this.textRenderer.trimToWidth(this.title.getString(), titleMaxW);
        context.drawText(this.textRenderer, trimmedTitle, 6, 5, 0x404040, false);

        Text line1 = Text.translatable("gui.fabriccolonies.colony_line",
                handler.getColonyName(), handler.getHutLevel(), handler.getMaxLevel());
        Text line2 = handler.getHutType() == HutType.TOWN_HALL
                ? Text.translatable("gui.fabriccolonies.citizens_line", handler.getCitizenCount(), handler.getCitizenCap(), handler.getBuildQueueSize())
                : Text.translatable("gui.fabriccolonies.worker_line", handler.getWorkerName());
        Text line3;
        if (handler.getBuildPercent() >= 0) {
            line3 = Text.translatable("gui.fabriccolonies.progress_line", handler.getBuildPercent());
        } else if (handler.getHutType() == HutType.TOWN_HALL) {
            line3 = Text.translatable("gui.fabriccolonies.theme_line", handler.getTheme().getDisplayName());
        } else if (handler.hasWorker()) {
            line3 = Text.translatable("gui.fabriccolonies.status_line", Text.translatable(handler.getWorkerStatusKey()));
        } else {
            line3 = handler.isFreeBuildMode()
                    ? Text.translatable("gui.fabriccolonies.hint_free")
                    : Text.translatable("gui.fabriccolonies.hint_normal");
        }

        context.drawText(this.textRenderer, line1, 10, 20, 0xFFFFD700, false);
        context.drawText(this.textRenderer, line2, 10, 31, 0xFFE0E0E0, false);
        context.drawText(this.textRenderer, line3, 10, 42, 0xFF90EE90, false);

        context.drawText(this.textRenderer, this.playerInventoryTitle, 8, this.playerInventoryTitleY, 0x404040, false);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context, mouseX, mouseY, delta);
        super.render(context, mouseX, mouseY, delta);

        if (showGuide && handler.getHutType() == HutType.TOWN_HALL) {
            int gx = this.x + 6;
            int gy = this.y + 78;
            int gw = this.backgroundWidth - 12;
            int gh = 148;
            context.fill(gx, gy, gx + gw, gy + gh, 0xF0222428);
            context.drawBorder(gx, gy, gw, gh, 0xFFFFD700);

            int cy = gy + 6;
            context.drawText(this.textRenderer, Text.translatable("gui.fabriccolonies.guide_title"), gx + 6, cy, 0xFFFFD700, false);
            cy += 14;

            String[] keys = {
                    "gui.fabriccolonies.guide_1",
                    "gui.fabriccolonies.guide_2",
                    "gui.fabriccolonies.guide_3",
                    "gui.fabriccolonies.guide_4"
            };
            for (String k : keys) {
                List<OrderedText> wrapped = this.textRenderer.wrapLines(Text.translatable(k), gw - 12);
                for (OrderedText line : wrapped) {
                    context.drawText(this.textRenderer, line, gx + 6, cy, 0xFFE8E8E8, false);
                    cy += 10;
                }
                cy += 4;
            }
            return;
        }

        if (!showThemeDropdown) {
            this.drawMouseoverTooltip(context, mouseX, mouseY);
        }
    }
}

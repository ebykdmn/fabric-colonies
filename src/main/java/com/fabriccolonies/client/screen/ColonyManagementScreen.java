package com.fabriccolonies.client.screen;

import com.fabriccolonies.colony.ColonistJob;
import com.fabriccolonies.colony.WorkZone;
import com.fabriccolonies.entity.ai.BuilderCraftHelper;
import com.fabriccolonies.network.AssignColonistPayload;
import com.fabriccolonies.network.OpenManagementPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Unified crystal-clear management window (MC 1.21.1 blur-safe!) for:
 * 1) Town Hall Request Board — click ANY request row to expand ALL needed materials with real 16x16 Item Icons & Accepted Alternatives!
 * 2) Guard Tower Assignment (Patrol or protect a specific worker)
 * 3) Miner's Hut Assignment (Mine #1, #2... + delete misplaced zone 'X')
 * 4) Lumberjack's Hut Assignment (Auto / Lumber #1... + 'Work Solo' toggle)
 * 5) Herder's Hut Assignment (Auto / Pasture #1... + delete zone 'X')
 * 6) Town Hall Stats & Casualty Log (deaths, causes, exact coordinates, day)
 */
public class ColonyManagementScreen extends Screen {
    private static final int PANEL_W = 368;
    private static final int PANEL_H = 236;
    private static final int ROWS_PER_PAGE = 6;
    private static final int CITIZENS_PER_PAGE = 5;
    private static final int MINERS_PER_PAGE = 4;
    private static final int PICKER_PER_PAGE = 10;
    private static final int DETAIL_ROWS_PER_PAGE = 5;

    private record NeedDisplay(ItemStack primary, int count, List<ItemStack> alternatives, Component altLabel) {}

    private final OpenManagementPayload data;
    private int page = 0;
    private UUID selectedCitizenUuid = null;
    private UUID pickingGuardTargetFor = null;
    private UUID pickingMineZoneFor = null;
    private int pickerPage = 0;
    private OpenManagementPayload.RequestEntry expandedRequest = null;
    private int detailPage = 0;
    private final List<NeedDisplay> cachedNeeds = new ArrayList<>();
    private ItemStack hoveredIconStack = ItemStack.EMPTY;

    public ColonyManagementScreen(OpenManagementPayload data) {
        this(data, null, 0);
    }

    public ColonyManagementScreen(OpenManagementPayload data, UUID selectedCitizenUuid, int initialPage) {
        super(titleForMode(data.mode()));
        this.data = data;
        this.selectedCitizenUuid = selectedCitizenUuid;
        this.page = Math.max(0, initialPage);
    }

    public int getMode() {
        return data.mode();
    }

    public UUID getSelectedCitizenUuid() {
        return selectedCitizenUuid;
    }

    public int getPage() {
        return page;
    }

    private static Component titleForMode(int mode) {
        return switch (mode) {
            case OpenManagementPayload.MODE_GUARD_ASSIGN -> Component.translatable("gui.fabriccolonies.mgmt_guards");
            case OpenManagementPayload.MODE_MINE_ASSIGN -> Component.translatable("gui.fabriccolonies.mgmt_miners");
            case OpenManagementPayload.MODE_LUMBER_ASSIGN -> Component.translatable("gui.fabriccolonies.mgmt_lumberjacks");
            case OpenManagementPayload.MODE_HERDER_ASSIGN -> Component.translatable("gui.fabriccolonies.mgmt_herders");
            case OpenManagementPayload.MODE_STATS -> Component.translatable("gui.fabriccolonies.mgmt_stats");
            case OpenManagementPayload.MODE_CITIZENS -> Component.translatable("gui.fabriccolonies.mgmt_citizens");
            default -> Component.translatable("gui.fabriccolonies.mgmt_requests");
        };
    }

    @Override
    protected void init() {
        super.init();
        int left = (this.width - PANEL_W) / 2;
        int top = (this.height - PANEL_H) / 2;

        // Expanded Request Detail View (shows ALL needed items with 16x16 icons & accepted alternatives!)
        if (data.mode() == OpenManagementPayload.MODE_REQUESTS && expandedRequest != null) {
            cachedNeeds.clear();
            cachedNeeds.addAll(parseRequestNeeds(expandedRequest));
            int maxDetailPage = Math.max(0, (cachedNeeds.size() - 1) / DETAIL_ROWS_PER_PAGE);
            if (detailPage > maxDetailPage) detailPage = maxDetailPage;

            this.addRenderableWidget(Button.builder(Component.translatable("gui.fabriccolonies.back_btn"), btn -> {
                expandedRequest = null;
                detailPage = 0;
                rebuildWidgets();
            }).bounds(left + 10, top + PANEL_H - 28, 64, 18).build());

            if (maxDetailPage > 0) {
                Button prev = this.addRenderableWidget(Button.builder(Component.literal("<"), btn -> {
                    if (detailPage > 0) { detailPage--; rebuildWidgets(); }
                }).bounds(left + 84, top + PANEL_H - 28, 24, 18).build());
                prev.active = detailPage > 0;

                Button next = this.addRenderableWidget(Button.builder(Component.literal(">"), btn -> {
                    if (detailPage < maxDetailPage) { detailPage++; rebuildWidgets(); }
                }).bounds(left + 112, top + PANEL_H - 28, 24, 18).build());
                next.active = detailPage < maxDetailPage;
            }

            this.addRenderableWidget(Button.builder(Component.translatable("gui.fabriccolonies.close"), btn -> this.onClose())
                    .bounds(left + PANEL_W - 76, top + PANEL_H - 28, 66, 18).build());
            return;
        }

        // 1-Click Guard Target Picker List (works from BOTH Guard Tower AND Town Hall Citizen Control Center!)
        if (pickingGuardTargetFor != null) {
            OpenManagementPayload.ColonistEntry guard = findColonistByUuid(pickingGuardTargetFor);
            if (guard == null) {
                pickingGuardTargetFor = null;
            } else {
                initGuardTargetPicker(guard, left, top);
                return;
            }
        }

        // 1-Click Mine Zone Picker List (shows EVERY Mine with its Mode & Coords!)
        if (pickingMineZoneFor != null) {
            OpenManagementPayload.ColonistEntry miner = findColonistByUuid(pickingMineZoneFor);
            if (miner == null) {
                pickingMineZoneFor = null;
            } else {
                initMineZonePicker(miner, left, top);
                return;
            }
        }

        // Citizen Control Center — Detail & Control Card for a selected citizen!
        if (data.mode() == OpenManagementPayload.MODE_CITIZENS && selectedCitizenUuid != null) {
            OpenManagementPayload.ColonistEntry sel = findColonistByUuid(selectedCitizenUuid);
            if (sel == null) {
                selectedCitizenUuid = null;
            } else {
                initCitizenDetailControls(sel, left, top);
                return;
            }
        }

        int totalItems = getTotalItemCount();
        int perPage = switch (data.mode()) {
            case OpenManagementPayload.MODE_STATS, OpenManagementPayload.MODE_CITIZENS -> CITIZENS_PER_PAGE;
            case OpenManagementPayload.MODE_MINE_ASSIGN -> MINERS_PER_PAGE;
            case OpenManagementPayload.MODE_HERDER_ASSIGN -> 2;
            default -> ROWS_PER_PAGE;
        };
        int maxPage = Math.max(0, (totalItems - 1) / perPage);
        if (page > maxPage) page = maxPage;

        if (data.mode() == OpenManagementPayload.MODE_CITIZENS) {
            List<OpenManagementPayload.ColonistEntry> all = data.colonists();
            int start = page * CITIZENS_PER_PAGE;
            int end = Math.min(all.size(), start + CITIZENS_PER_PAGE);
            for (int i = start; i < end; i++) {
                OpenManagementPayload.ColonistEntry c = all.get(i);
                int rowY = top + 34 + (i - start) * 32;
                this.addRenderableWidget(Button.builder(Component.translatable("gui.fabriccolonies.manage_btn"), btn -> {
                    selectedCitizenUuid = c.uuid();
                    rebuildWidgets();
                }).bounds(left + PANEL_W - 102, rowY + 4, 48, 20).build());

                this.addRenderableWidget(Button.builder(Component.translatable("gui.fabriccolonies.recall_short"), btn ->
                        ClientPlayNetworking.send(new AssignColonistPayload(
                                data.hutPos(), AssignColonistPayload.OP_RECALL_CITIZEN, data.mode(),
                                c.uuid(), OpenManagementPayload.ZERO_UUID, 0))
                ).bounds(left + PANEL_W - 51, rowY + 4, 43, 20).build());
            }
        } else if (data.mode() == OpenManagementPayload.MODE_REQUESTS) {
            List<OpenManagementPayload.RequestEntry> reqs = data.requests();
            int start = page * ROWS_PER_PAGE;
            int end = Math.min(reqs.size(), start + ROWS_PER_PAGE);
            for (int i = start; i < end; i++) {
                OpenManagementPayload.RequestEntry req = reqs.get(i);
                int rowY = top + 34 + (i - start) * 25;
                this.addRenderableWidget(Button.builder(Component.translatable("gui.fabriccolonies.details_btn"), btn -> {
                    expandedRequest = req;
                    detailPage = 0;
                    rebuildWidgets();
                }).bounds(left + PANEL_W - 60, rowY, 52, 20).build());
            }
        } else if (data.mode() == OpenManagementPayload.MODE_GUARD_ASSIGN) {
            List<OpenManagementPayload.ColonistEntry> guards = filterByJob(ColonistJob.GUARD);
            List<OpenManagementPayload.ColonistEntry> protectables = getProtectableWorkers();
            int start = page * ROWS_PER_PAGE;
            int end = Math.min(guards.size(), start + ROWS_PER_PAGE);
            for (int i = start; i < end; i++) {
                OpenManagementPayload.ColonistEntry guard = guards.get(i);
                int rowY = top + 34 + (i - start) * 24;
                Component btnLabel = describeGuardDuty(guard.protectTargetUuid(), protectables).copy().append(Component.literal(" \u25BC"));
                this.addRenderableWidget(Button.builder(btnLabel, btn -> {
                    pickingGuardTargetFor = guard.uuid();
                    pickerPage = 0;
                    rebuildWidgets();
                }).bounds(left + 104, rowY, PANEL_W - 114, 20).build());
            }
        } else if (data.mode() == OpenManagementPayload.MODE_MINE_ASSIGN) {
            // Redesigned Per-Miner Assignment Cards: EVERY Miner's Mine, Mode, and Depth independently editable!
            List<OpenManagementPayload.ColonistEntry> miners = filterByJob(ColonistJob.MINER);
            List<OpenManagementPayload.ZoneEntry> mines = filterZonesByKind(WorkZone.KIND_MINE);
            int start = page * MINERS_PER_PAGE;
            int end = Math.min(miners.size(), start + MINERS_PER_PAGE);
            for (int i = start; i < end; i++) {
                OpenManagementPayload.ColonistEntry w = miners.get(i);
                int rowY = top + 32 + (i - start) * 41;
                OpenManagementPayload.ZoneEntry z = findZoneById(mines, w.assignedZoneId());

                // Mine Zone Picker button ('Mine #1 (17, 75) ▼')
                Component zoneLabel = (z != null)
                        ? Component.literal("M#" + z.displayNumber() + " (" + z.center().getX() + "," + z.center().getZ() + ") \u25BC")
                        : Component.translatable("gui.fabriccolonies.zone_unassigned").copy().append(Component.literal(" \u25BC"));
                this.addRenderableWidget(Button.builder(zoneLabel, btn -> {
                    pickingMineZoneFor = w.uuid();
                    pickerPage = 0;
                    rebuildWidgets();
                }).bounds(left + 72, rowY + 3, 124, 16).build());

                // Per-Mine Mode Cycle button ('Mod: Oda 8x8x3' / 'Mod: Düz Merdiven 3x4'...)
                Component modeTxt = (z != null) ? mineModeShortLabel(z) : Component.literal("—");
                Button modeBtn = this.addRenderableWidget(Button.builder(modeTxt, btn -> {
                    if (z != null) {
                        ClientPlayNetworking.send(new AssignColonistPayload(
                                data.hutPos(), AssignColonistPayload.OP_CYCLE_MINE_MODE,
                                data.mode(), w.uuid(), OpenManagementPayload.ZERO_UUID, z.id()));
                    }
                }).bounds(left + 199, rowY + 3, 138, 16).build());
                modeBtn.active = (z != null);

                // Delete THIS Mine button ('X')
                Button delBtn = this.addRenderableWidget(Button.builder(Component.literal("X").withStyle(ChatFormatting.RED), btn -> {
                    if (z != null) {
                        ClientPlayNetworking.send(new AssignColonistPayload(
                                data.hutPos(), AssignColonistPayload.OP_DELETE_ZONE, data.mode(),
                                w.uuid(), OpenManagementPayload.ZERO_UUID, z.id()));
                    }
                }).bounds(left + 340, rowY + 3, 18, 16).build());
                delBtn.active = (z != null);

                // Per-Mine Depth [-] / [+] buttons on the bottom half of THIS Miner's card
                if (z != null) {
                    boolean usesDepth = z.mineMode() == WorkZone.MINE_MODE_TUNNEL
                            || z.mineMode() == WorkZone.MINE_MODE_STAIRS
                            || z.mineMode() == WorkZone.MINE_MODE_QUARRY;
                    int minD = z.mineMode() == WorkZone.MINE_MODE_STAIRS ? 8 : 4;
                    int maxD = z.mineMode() == WorkZone.MINE_MODE_STAIRS ? 120 : (z.mineMode() == WorkZone.MINE_MODE_QUARRY ? 16 : 32);

                    Button minusBtn = this.addRenderableWidget(Button.builder(Component.literal("-"), btn ->
                            ClientPlayNetworking.send(new AssignColonistPayload(
                                    data.hutPos(), AssignColonistPayload.OP_MINE_DEPTH_MINUS,
                                    data.mode(), w.uuid(), OpenManagementPayload.ZERO_UUID, z.id()))
                    ).bounds(left + 258, rowY + 21, 18, 14).build());
                    minusBtn.active = usesDepth && z.mineDepth() > minD;

                    Button plusBtn = this.addRenderableWidget(Button.builder(Component.literal("+"), btn ->
                            ClientPlayNetworking.send(new AssignColonistPayload(
                                    data.hutPos(), AssignColonistPayload.OP_MINE_DEPTH_PLUS,
                                    data.mode(), w.uuid(), OpenManagementPayload.ZERO_UUID, z.id()))
                    ).bounds(left + 340, rowY + 21, 18, 14).build());
                    plusBtn.active = usesDepth && z.mineDepth() < maxD;
                }
            }
        } else if (data.mode() == OpenManagementPayload.MODE_HERDER_ASSIGN) {
            List<OpenManagementPayload.ColonistEntry> workers = filterByJob(ColonistJob.HERDER);
            List<OpenManagementPayload.ZoneEntry> zones = filterZonesByKind(WorkZone.KIND_PASTURE);
            int maxRows = 2;
            int start = page * maxRows;
            int end = Math.min(workers.size(), start + maxRows);
            for (int i = start; i < end; i++) {
                OpenManagementPayload.ColonistEntry w = workers.get(i);
                int rowY = top + 34 + (i - start) * 24;
                Component btnLabel = describeZoneAssignment(w.assignedZoneId(), zones, WorkZone.KIND_PASTURE);
                this.addRenderableWidget(Button.builder(btnLabel, btn -> {
                    int nextZoneId = nextZoneId(w.assignedZoneId(), zones);
                    ClientPlayNetworking.send(new AssignColonistPayload(
                            data.hutPos(), AssignColonistPayload.OP_SET_WORKER_ZONE, data.mode(),
                            w.uuid(), OpenManagementPayload.ZERO_UUID, nextZoneId));
                }).bounds(left + 104, rowY, PANEL_W - 138, 20).build());

                Button delBtn = this.addRenderableWidget(Button.builder(Component.literal("X").withStyle(ChatFormatting.RED), btn -> {
                    if (w.assignedZoneId() > 0) {
                        ClientPlayNetworking.send(new AssignColonistPayload(
                                data.hutPos(), AssignColonistPayload.OP_DELETE_ZONE, data.mode(),
                                w.uuid(), OpenManagementPayload.ZERO_UUID, w.assignedZoneId()));
                    }
                }).bounds(left + PANEL_W - 30, rowY, 20, 20).build());
                delBtn.active = w.assignedZoneId() > 0;
            }

            // Pasture Per-Species Adult Keep-Count Controls (Cows, Sheep, Pigs, Chickens: [-] N [+])
            if (!zones.isEmpty()) {
                OpenManagementPayload.ZoneEntry activePasture = findActiveZone(workers, zones);
                if (activePasture != null) {
                    int zId = activePasture.id();
                    for (int sp = 0; sp < 4; sp++) {
                        int speciesIdx = sp;
                        int col = sp % 2;
                        int row = sp / 2;
                        int bx = left + 14 + col * 160;
                        int by = top + 114 + row * 34;

                        this.addRenderableWidget(Button.builder(Component.literal("-"), btn ->
                                ClientPlayNetworking.send(new AssignColonistPayload(
                                        data.hutPos(), AssignColonistPayload.OP_PASTURE_KEEP_BASE + speciesIdx * 2,
                                        data.mode(), OpenManagementPayload.ZERO_UUID, OpenManagementPayload.ZERO_UUID, zId))
                        ).bounds(bx + 86, by, 18, 18).build());

                        this.addRenderableWidget(Button.builder(Component.literal("+"), btn ->
                                ClientPlayNetworking.send(new AssignColonistPayload(
                                        data.hutPos(), AssignColonistPayload.OP_PASTURE_KEEP_BASE + speciesIdx * 2 + 1,
                                        data.mode(), OpenManagementPayload.ZERO_UUID, OpenManagementPayload.ZERO_UUID, zId))
                        ).bounds(bx + 128, by, 18, 18).build());
                    }
                }
            }
        } else if (data.mode() == OpenManagementPayload.MODE_LUMBER_ASSIGN) {
            List<OpenManagementPayload.ColonistEntry> lumbers = filterByJob(ColonistJob.LUMBERJACK);
            List<OpenManagementPayload.ZoneEntry> lumberZones = filterZonesByKind(WorkZone.KIND_LUMBER);
            int start = page * ROWS_PER_PAGE;
            int end = Math.min(lumbers.size(), start + ROWS_PER_PAGE);
            for (int i = start; i < end; i++) {
                OpenManagementPayload.ColonistEntry lumber = lumbers.get(i);
                int rowY = top + 34 + (i - start) * 24;
                Component btnLabel = describeZoneAssignment(lumber.assignedZoneId(), lumberZones, WorkZone.KIND_LUMBER);
                this.addRenderableWidget(Button.builder(btnLabel, btn -> {
                    int nextZoneId = nextZoneId(lumber.assignedZoneId(), lumberZones);
                    ClientPlayNetworking.send(new AssignColonistPayload(
                            data.hutPos(), AssignColonistPayload.OP_SET_WORKER_ZONE, data.mode(),
                            lumber.uuid(), OpenManagementPayload.ZERO_UUID, nextZoneId));
                }).bounds(left + 98, rowY, PANEL_W - 188, 20).build());

                Component soloText = lumber.workWithoutGuard()
                        ? Component.translatable("gui.fabriccolonies.solo_on").withStyle(ChatFormatting.GREEN)
                        : Component.translatable("gui.fabriccolonies.solo_off");
                this.addRenderableWidget(Button.builder(soloText, btn ->
                        ClientPlayNetworking.send(new AssignColonistPayload(
                                data.hutPos(), AssignColonistPayload.OP_TOGGLE_WORK_SOLO, data.mode(),
                                lumber.uuid(), OpenManagementPayload.ZERO_UUID, 0))
                ).bounds(left + PANEL_W - 86, rowY, 76, 20).build());
            }
        }

        if (maxPage > 0) {
            Button prev = this.addRenderableWidget(Button.builder(Component.literal("<"), btn -> {
                if (page > 0) { page--; rebuildWidgets(); }
            }).bounds(left + 10, top + PANEL_H - 28, 24, 18).build());
            prev.active = page > 0;

            Button next = this.addRenderableWidget(Button.builder(Component.literal(">"), btn -> {
                if (page < maxPage) { page++; rebuildWidgets(); }
            }).bounds(left + 38, top + PANEL_H - 28, 24, 18).build());
            next.active = page < maxPage;
        }

        if (data.mode() == OpenManagementPayload.MODE_REQUESTS) {
            this.addRenderableWidget(Button.builder(Component.translatable("gui.fabriccolonies.clear_resolved"), btn ->
                    ClientPlayNetworking.send(new AssignColonistPayload(
                            data.hutPos(), AssignColonistPayload.OP_CLEAR_RESOLVED_REQUESTS, data.mode(),
                            OpenManagementPayload.ZERO_UUID, OpenManagementPayload.ZERO_UUID, 0))
            ).bounds(left + 72, top + PANEL_H - 28, 150, 18).build());
        } else if (data.mode() == OpenManagementPayload.MODE_STATS) {
            this.addRenderableWidget(Button.builder(Component.translatable("gui.fabriccolonies.clear_deaths"), btn ->
                    ClientPlayNetworking.send(new AssignColonistPayload(
                            data.hutPos(), AssignColonistPayload.OP_CLEAR_DEATH_RECORDS, data.mode(),
                            OpenManagementPayload.ZERO_UUID, OpenManagementPayload.ZERO_UUID, 0))
            ).bounds(left + 72, top + PANEL_H - 28, 150, 18).build());
        }

        this.addRenderableWidget(Button.builder(Component.translatable("gui.fabriccolonies.close"), btn -> this.onClose())
                .bounds(left + PANEL_W - 76, top + PANEL_H - 28, 66, 18).build());
    }

    private int getTotalItemCount() {
        return switch (data.mode()) {
            case OpenManagementPayload.MODE_GUARD_ASSIGN -> filterByJob(ColonistJob.GUARD).size();
            case OpenManagementPayload.MODE_MINE_ASSIGN -> filterByJob(ColonistJob.MINER).size();
            case OpenManagementPayload.MODE_LUMBER_ASSIGN -> filterByJob(ColonistJob.LUMBERJACK).size();
            case OpenManagementPayload.MODE_HERDER_ASSIGN -> filterByJob(ColonistJob.HERDER).size();
            case OpenManagementPayload.MODE_STATS -> data.deaths().size();
            case OpenManagementPayload.MODE_CITIZENS -> data.colonists().size();
            default -> data.requests().size();
        };
    }

    private OpenManagementPayload.ColonistEntry findColonistByUuid(UUID uuid) {
        if (uuid == null) return null;
        for (OpenManagementPayload.ColonistEntry c : data.colonists()) {
            if (c.uuid().equals(uuid)) return c;
        }
        return null;
    }

    private void initCitizenDetailControls(OpenManagementPayload.ColonistEntry c, int left, int top) {
        // Recall button in top-right of the info card
        this.addRenderableWidget(Button.builder(Component.translatable("gui.fabriccolonies.recall_short"), btn ->
                ClientPlayNetworking.send(new AssignColonistPayload(
                        data.hutPos(), AssignColonistPayload.OP_RECALL_CITIZEN, data.mode(),
                        c.uuid(), OpenManagementPayload.ZERO_UUID, 0))
        ).bounds(left + PANEL_W - 64, top + 34, 52, 18).build());

        // Middle: Duty / Zone Assignment directly inside Town Hall!
        ColonistJob job = ColonistJob.byId(c.jobId());
        int dutyY = top + 90;
        if (job == ColonistJob.GUARD) {
            List<OpenManagementPayload.ColonistEntry> protectables = getProtectableWorkers();
            Component btnLabel = describeGuardDuty(c.protectTargetUuid(), protectables).copy().append(Component.literal(" \u25BC"));
            this.addRenderableWidget(Button.builder(btnLabel, btn -> {
                pickingGuardTargetFor = c.uuid();
                pickerPage = 0;
                rebuildWidgets();
            }).bounds(left + 12, dutyY, PANEL_W - 24, 18).build());
        } else if (job == ColonistJob.MINER) {
            List<OpenManagementPayload.ZoneEntry> zones = filterZonesByKind(WorkZone.KIND_MINE);
            Component btnLabel = describeZoneAssignment(c.assignedZoneId(), zones, WorkZone.KIND_MINE).copy().append(Component.literal(" \u25BC"));
            this.addRenderableWidget(Button.builder(btnLabel, btn -> {
                pickingMineZoneFor = c.uuid();
                pickerPage = 0;
                rebuildWidgets();
            }).bounds(left + 12, dutyY, PANEL_W - 24, 18).build());
        } else if (job == ColonistJob.HERDER) {
            List<OpenManagementPayload.ZoneEntry> zones = filterZonesByKind(WorkZone.KIND_PASTURE);
            Component btnLabel = describeZoneAssignment(c.assignedZoneId(), zones, WorkZone.KIND_PASTURE);
            this.addRenderableWidget(Button.builder(btnLabel, btn -> {
                int nextZoneId = nextZoneId(c.assignedZoneId(), zones);
                ClientPlayNetworking.send(new AssignColonistPayload(
                        data.hutPos(), AssignColonistPayload.OP_SET_WORKER_ZONE, data.mode(),
                        c.uuid(), OpenManagementPayload.ZERO_UUID, nextZoneId));
            }).bounds(left + 12, dutyY, PANEL_W - 24, 18).build());
        } else if (job == ColonistJob.LUMBERJACK) {
            List<OpenManagementPayload.ZoneEntry> zones = filterZonesByKind(WorkZone.KIND_LUMBER);
            Component btnLabel = describeZoneAssignment(c.assignedZoneId(), zones, WorkZone.KIND_LUMBER);
            this.addRenderableWidget(Button.builder(btnLabel, btn -> {
                int nextZoneId = nextZoneId(c.assignedZoneId(), zones);
                ClientPlayNetworking.send(new AssignColonistPayload(
                        data.hutPos(), AssignColonistPayload.OP_SET_WORKER_ZONE, data.mode(),
                        c.uuid(), OpenManagementPayload.ZERO_UUID, nextZoneId));
            }).bounds(left + 12, dutyY, PANEL_W - 110, 18).build());

            Component soloText = c.workWithoutGuard()
                    ? Component.translatable("gui.fabriccolonies.solo_on").withStyle(ChatFormatting.GREEN)
                    : Component.translatable("gui.fabriccolonies.solo_off");
            this.addRenderableWidget(Button.builder(soloText, btn ->
                    ClientPlayNetworking.send(new AssignColonistPayload(
                            data.hutPos(), AssignColonistPayload.OP_TOGGLE_WORK_SOLO, data.mode(),
                            c.uuid(), OpenManagementPayload.ZERO_UUID, 0))
            ).bounds(left + PANEL_W - 94, dutyY, 82, 18).build());
        }

        // Bottom: Job Change Grid (4 columns x up to 3 rows) showing Unemployed + all professions built in colony
        List<String> avail = data.availableJobIds();
        int cols = 4;
        int btnW = (PANEL_W - 24 - (cols - 1) * 4) / cols;
        int gridTop = top + 130;
        for (int i = 0; i < avail.size() && i < 12; i++) {
            ColonistJob targetJob = ColonistJob.byId(avail.get(i));
            boolean isCurrent = (targetJob == job);
            int col = i % cols;
            int row = i / cols;
            int bx = left + 12 + col * (btnW + 4);
            int by = gridTop + row * 22;
            Component lbl = isCurrent
                    ? Component.literal("\u2713 ").append(targetJob.getDisplayName()).withStyle(ChatFormatting.GOLD)
                    : targetJob.getDisplayName();
            Button jBtn = this.addRenderableWidget(Button.builder(lbl, btn ->
                    ClientPlayNetworking.send(new AssignColonistPayload(
                            data.hutPos(), AssignColonistPayload.OP_CHANGE_JOB, data.mode(),
                            c.uuid(), OpenManagementPayload.ZERO_UUID, targetJob.ordinal()))
            ).bounds(bx, by, btnW, 18).build());
            jBtn.active = !isCurrent;
        }

        this.addRenderableWidget(Button.builder(Component.translatable("gui.fabriccolonies.back_btn"), btn -> {
            selectedCitizenUuid = null;
            rebuildWidgets();
        }).bounds(left + 10, top + PANEL_H - 28, 64, 18).build());

        this.addRenderableWidget(Button.builder(Component.translatable("gui.fabriccolonies.close"), btn -> this.onClose())
                .bounds(left + PANEL_W - 76, top + PANEL_H - 28, 66, 18).build());
    }

    /** 1-Click 2-column paginated Guard Target Picker (Patrol + all protectable workers at a glance!). */
    private void initGuardTargetPicker(OpenManagementPayload.ColonistEntry guard, int left, int top) {
        List<OpenManagementPayload.ColonistEntry> protectables = getProtectableWorkers();
        int totalOpts = 1 + protectables.size(); // index 0 = Patrol, 1..N = workers
        int maxPPage = Math.max(0, (totalOpts - 1) / PICKER_PER_PAGE);
        if (pickerPage > maxPPage) pickerPage = maxPPage;

        int start = pickerPage * PICKER_PER_PAGE;
        int end = Math.min(totalOpts, start + PICKER_PER_PAGE);
        int colW = (PANEL_W - 26) / 2;

        for (int idx = start; idx < end; idx++) {
            int local = idx - start;
            int col = local % 2;
            int row = local / 2;
            int bx = left + 10 + col * (colW + 6);
            int by = top + 54 + row * 28;

            if (idx == 0) {
                boolean active = guard.protectTargetUuid() == null || OpenManagementPayload.ZERO_UUID.equals(guard.protectTargetUuid());
                Component lbl = active
                        ? Component.literal("\u2713 ").append(Component.translatable("gui.fabriccolonies.duty_patrol")).withStyle(ChatFormatting.GOLD)
                        : Component.translatable("gui.fabriccolonies.duty_patrol");
                this.addRenderableWidget(Button.builder(lbl, btn -> {
                    pickingGuardTargetFor = null;
                    ClientPlayNetworking.send(new AssignColonistPayload(
                            data.hutPos(), AssignColonistPayload.OP_SET_GUARD_TARGET, data.mode(),
                            guard.uuid(), OpenManagementPayload.ZERO_UUID, 0));
                }).bounds(bx, by, colW, 22).build());
            } else {
                OpenManagementPayload.ColonistEntry worker = protectables.get(idx - 1);
                boolean active = worker.uuid().equals(guard.protectTargetUuid());
                Component base = Component.literal(worker.name() + " (")
                        .append(ColonistJob.byId(worker.jobId()).getDisplayName())
                        .append(Component.literal(")"));
                Component lbl = active ? Component.literal("\u2713 ").append(base).withStyle(ChatFormatting.GOLD) : base;
                this.addRenderableWidget(Button.builder(lbl, btn -> {
                    pickingGuardTargetFor = null;
                    ClientPlayNetworking.send(new AssignColonistPayload(
                            data.hutPos(), AssignColonistPayload.OP_SET_GUARD_TARGET, data.mode(),
                            guard.uuid(), worker.uuid(), 0));
                }).bounds(bx, by, colW, 22).build());
            }
        }

        addPickerFooter(left, top, maxPPage, () -> { pickingGuardTargetFor = null; rebuildWidgets(); });
    }

    /** 1-Click Mine Zone Picker showing EVERY Mine with its number, mode, depth, and coordinates! */
    private void initMineZonePicker(OpenManagementPayload.ColonistEntry miner, int left, int top) {
        List<OpenManagementPayload.ZoneEntry> mines = filterZonesByKind(WorkZone.KIND_MINE);
        int perPage = 6;
        int totalOpts = 1 + mines.size();
        int maxPPage = Math.max(0, (totalOpts - 1) / perPage);
        if (pickerPage > maxPPage) pickerPage = maxPPage;

        int start = pickerPage * perPage;
        int end = Math.min(totalOpts, start + perPage);
        for (int idx = start; idx < end; idx++) {
            int rowY = top + 54 + (idx - start) * 24;
            if (idx == 0) {
                boolean active = miner.assignedZoneId() <= 0;
                Component lbl = active
                        ? Component.literal("\u2713 ").append(Component.translatable("gui.fabriccolonies.zone_unassigned")).withStyle(ChatFormatting.GOLD)
                        : Component.translatable("gui.fabriccolonies.zone_unassigned");
                this.addRenderableWidget(Button.builder(lbl, btn -> {
                    pickingMineZoneFor = null;
                    ClientPlayNetworking.send(new AssignColonistPayload(
                            data.hutPos(), AssignColonistPayload.OP_SET_WORKER_ZONE, data.mode(),
                            miner.uuid(), OpenManagementPayload.ZERO_UUID, 0));
                }).bounds(left + 10, rowY, PANEL_W - 20, 20).build());
            } else {
                OpenManagementPayload.ZoneEntry z = mines.get(idx - 1);
                boolean active = miner.assignedZoneId() == z.id();
                String summary = "Mine #" + z.displayNumber() + " — " + mineModeShortLabel(z).getString()
                        + " (" + z.center().getX() + ", " + z.center().getY() + ", " + z.center().getZ() + ")";
                Component lbl = active ? Component.literal("\u2713 " + summary).withStyle(ChatFormatting.GOLD) : Component.literal(summary);
                this.addRenderableWidget(Button.builder(lbl, btn -> {
                    pickingMineZoneFor = null;
                    ClientPlayNetworking.send(new AssignColonistPayload(
                            data.hutPos(), AssignColonistPayload.OP_SET_WORKER_ZONE, data.mode(),
                            miner.uuid(), OpenManagementPayload.ZERO_UUID, z.id()));
                }).bounds(left + 10, rowY, PANEL_W - 20, 20).build());
            }
        }

        addPickerFooter(left, top, maxPPage, () -> { pickingMineZoneFor = null; rebuildWidgets(); });
    }

    private void addPickerFooter(int left, int top, int maxPPage, Runnable onBack) {
        this.addRenderableWidget(Button.builder(Component.translatable("gui.fabriccolonies.back_btn"), btn -> onBack.run())
                .bounds(left + 10, top + PANEL_H - 28, 64, 18).build());
        if (maxPPage > 0) {
            Button prev = this.addRenderableWidget(Button.builder(Component.literal("<"), btn -> {
                if (pickerPage > 0) { pickerPage--; rebuildWidgets(); }
            }).bounds(left + 84, top + PANEL_H - 28, 24, 18).build());
            prev.active = pickerPage > 0;

            Button next = this.addRenderableWidget(Button.builder(Component.literal(">"), btn -> {
                if (pickerPage < maxPPage) { pickerPage++; rebuildWidgets(); }
            }).bounds(left + 112, top + PANEL_H - 28, 24, 18).build());
            next.active = pickerPage < maxPPage;
        }
        this.addRenderableWidget(Button.builder(Component.translatable("gui.fabriccolonies.close"), btn -> this.onClose())
                .bounds(left + PANEL_W - 76, top + PANEL_H - 28, 66, 18).build());
    }

    private List<OpenManagementPayload.ColonistEntry> filterByJob(ColonistJob job) {
        List<OpenManagementPayload.ColonistEntry> list = new ArrayList<>();
        for (OpenManagementPayload.ColonistEntry c : data.colonists()) {
            if (ColonistJob.byId(c.jobId()) == job) list.add(c);
        }
        return list;
    }

    private List<OpenManagementPayload.ColonistEntry> getProtectableWorkers() {
        List<OpenManagementPayload.ColonistEntry> list = new ArrayList<>();
        for (OpenManagementPayload.ColonistEntry c : data.colonists()) {
            ColonistJob j = ColonistJob.byId(c.jobId());
            if (j == ColonistJob.MINER || j == ColonistJob.LUMBERJACK || j == ColonistJob.FARMER || j == ColonistJob.BUILDER || j == ColonistJob.HERDER) {
                list.add(c);
            }
        }
        return list;
    }

    private List<OpenManagementPayload.ZoneEntry> filterZonesByKind(String kind) {
        List<OpenManagementPayload.ZoneEntry> list = new ArrayList<>();
        for (OpenManagementPayload.ZoneEntry z : data.zones()) {
            if (kind.equalsIgnoreCase(z.kind())) list.add(z);
        }
        return list;
    }

    private static Component describeGuardDuty(UUID targetUuid, List<OpenManagementPayload.ColonistEntry> protectables) {
        if (targetUuid == null || OpenManagementPayload.ZERO_UUID.equals(targetUuid)) {
            return Component.translatable("gui.fabriccolonies.duty_patrol");
        }
        for (OpenManagementPayload.ColonistEntry w : protectables) {
            if (w.uuid().equals(targetUuid)) {
                return Component.translatable("gui.fabriccolonies.duty_protect",
                        w.name(), ColonistJob.byId(w.jobId()).getDisplayName());
            }
        }
        return Component.translatable("gui.fabriccolonies.duty_patrol");
    }

    private static UUID nextGuardTarget(UUID current, List<OpenManagementPayload.ColonistEntry> protectables) {
        if (protectables.isEmpty()) return OpenManagementPayload.ZERO_UUID;
        if (current == null || OpenManagementPayload.ZERO_UUID.equals(current)) {
            return protectables.get(0).uuid();
        }
        for (int i = 0; i < protectables.size(); i++) {
            if (protectables.get(i).uuid().equals(current)) {
                return (i + 1 < protectables.size()) ? protectables.get(i + 1).uuid() : OpenManagementPayload.ZERO_UUID;
            }
        }
        return OpenManagementPayload.ZERO_UUID;
    }

    private static Component describeZoneAssignment(int zoneId, List<OpenManagementPayload.ZoneEntry> zones, String kind) {
        if (zoneId <= 0) {
            if (WorkZone.KIND_MINE.equals(kind)) return Component.translatable("gui.fabriccolonies.zone_unassigned");
            if (WorkZone.KIND_PASTURE.equals(kind)) return Component.translatable("gui.fabriccolonies.zone_auto_pasture");
            return Component.translatable("gui.fabriccolonies.zone_auto_tree");
        }
        for (OpenManagementPayload.ZoneEntry z : zones) {
            if (z.id() == zoneId) {
                String key = WorkZone.KIND_MINE.equals(kind) ? "gui.fabriccolonies.zone_mine_n"
                        : (WorkZone.KIND_PASTURE.equals(kind) ? "gui.fabriccolonies.zone_pasture_n" : "gui.fabriccolonies.zone_lumber_n");
                return Component.translatable(key, z.displayNumber(), z.center().getX(), z.center().getZ());
            }
        }
        return Component.translatable("gui.fabriccolonies.zone_unassigned");
    }

    private static int nextZoneId(int currentId, List<OpenManagementPayload.ZoneEntry> zones) {
        if (zones.isEmpty()) return 0;
        if (currentId <= 0) return zones.get(0).id();
        for (int i = 0; i < zones.size(); i++) {
            if (zones.get(i).id() == currentId) {
                return (i + 1 < zones.size()) ? zones.get(i + 1).id() : 0;
            }
        }
        return 0;
    }

    /** Parses either `items:id=cnt;...` or a supply key into icon-rich NeedDisplay entries with accepted alternatives! */
    private static List<NeedDisplay> parseRequestNeeds(OpenManagementPayload.RequestEntry req) {
        List<NeedDisplay> list = new ArrayList<>();
        String detail = req.detail() != null ? req.detail() : "";
        if (detail.startsWith("items:")) {
            String body = detail.substring("items:".length());
            for (String part : body.split(";")) {
                int eq = part.indexOf('=');
                if (eq <= 0) continue;
                Identifier id = Identifier.tryParse(part.substring(0, eq));
                if (id == null) continue;
                Item item = BuiltInRegistries.ITEM.getValue(id);
                int count = 1;
                try { count = Integer.parseInt(part.substring(eq + 1)); } catch (NumberFormatException ignored) {}
                list.add(buildNeedWithAlternatives(item, count));
            }
            return list;
        }
        // Standard supply keys -> show primary icon + all accepted alternatives!
        switch (req.requestKey()) {
            case "supply.fabriccolonies.pickaxe" -> list.add(new NeedDisplay(new ItemStack(Items.IRON_PICKAXE), 1,
                    List.of(new ItemStack(Items.WOODEN_PICKAXE), new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.DIAMOND_PICKAXE)),
                    Component.translatable("gui.fabriccolonies.alt_any_pickaxe")));
            case "supply.fabriccolonies.axe" -> list.add(new NeedDisplay(new ItemStack(Items.IRON_AXE), 1,
                    List.of(new ItemStack(Items.WOODEN_AXE), new ItemStack(Items.STONE_AXE), new ItemStack(Items.DIAMOND_AXE)),
                    Component.translatable("gui.fabriccolonies.alt_any_axe")));
            case "supply.fabriccolonies.hoe" -> list.add(new NeedDisplay(new ItemStack(Items.IRON_HOE), 1,
                    List.of(new ItemStack(Items.WOODEN_HOE), new ItemStack(Items.STONE_HOE), new ItemStack(Items.DIAMOND_HOE)),
                    Component.translatable("gui.fabriccolonies.alt_any_hoe")));
            case "supply.fabriccolonies.seeds" -> list.add(new NeedDisplay(new ItemStack(Items.WHEAT_SEEDS), 16,
                    List.of(new ItemStack(Items.CARROT), new ItemStack(Items.POTATO), new ItemStack(Items.BEETROOT_SEEDS)),
                    Component.translatable("gui.fabriccolonies.alt_seeds")));
            case "supply.fabriccolonies.dirt" -> list.add(new NeedDisplay(new ItemStack(Items.DIRT), 32,
                    List.of(), Component.translatable("gui.fabriccolonies.alt_none")));
            case "supply.fabriccolonies.torches" -> list.add(new NeedDisplay(new ItemStack(Items.TORCH), 16,
                    List.of(), Component.translatable("gui.fabriccolonies.alt_none")));
            case "supply.fabriccolonies.stone" -> list.add(new NeedDisplay(new ItemStack(Items.COBBLESTONE), 32,
                    List.of(new ItemStack(Items.COBBLED_DEEPSLATE), new ItemStack(Items.STONE), new ItemStack(Items.DIRT)),
                    Component.translatable("gui.fabriccolonies.alt_stone")));
            case "supply.fabriccolonies.water_buckets" -> list.add(new NeedDisplay(new ItemStack(Items.WATER_BUCKET), 2,
                    List.of(), Component.translatable("gui.fabriccolonies.alt_returns_bucket")));
            case "supply.fabriccolonies.fishing_rod" -> list.add(new NeedDisplay(new ItemStack(Items.FISHING_ROD), 1,
                    List.of(), Component.translatable("gui.fabriccolonies.alt_none")));
            case "supply.fabriccolonies.shears" -> list.add(new NeedDisplay(new ItemStack(Items.SHEARS), 1,
                    List.of(), Component.translatable("gui.fabriccolonies.alt_none")));
            case "supply.fabriccolonies.saplings" -> list.add(new NeedDisplay(new ItemStack(Items.OAK_SAPLING), 8,
                    List.of(new ItemStack(Items.SPRUCE_SAPLING), new ItemStack(Items.BIRCH_SAPLING)),
                    Component.translatable("gui.fabriccolonies.alt_any_sapling")));
            case "supply.fabriccolonies.animal_feed" -> list.add(new NeedDisplay(new ItemStack(Items.WHEAT), 8,
                    List.of(new ItemStack(Items.CARROT), new ItemStack(Items.POTATO), new ItemStack(Items.WHEAT_SEEDS)),
                    Component.translatable("gui.fabriccolonies.alt_animal_feed")));
            case "supply.fabriccolonies.fences" -> list.add(new NeedDisplay(new ItemStack(Items.OAK_FENCE), 16,
                    List.of(new ItemStack(Items.OAK_LOG), new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.OAK_FENCE_GATE)),
                    Component.translatable("gui.fabriccolonies.alt_fences")));
            case "supply.fabriccolonies.scaffolding" -> list.add(new NeedDisplay(new ItemStack(Items.SCAFFOLDING), 16,
                    List.of(), Component.translatable("gui.fabriccolonies.alt_scaffolding")));
            case "supply.fabriccolonies.raw_food" -> list.add(new NeedDisplay(new ItemStack(Items.WHEAT), 8,
                    List.of(new ItemStack(Items.POTATO), new ItemStack(Items.BEEF), new ItemStack(Items.COD)),
                    Component.translatable("gui.fabriccolonies.alt_raw_food")));
            case "supply.fabriccolonies.food" -> list.add(new NeedDisplay(new ItemStack(Items.BREAD), 4,
                    List.of(new ItemStack(Items.APPLE), new ItemStack(Items.COOKED_BEEF), new ItemStack(Items.BAKED_POTATO)),
                    Component.translatable("gui.fabriccolonies.alt_food")));
            case "supply.fabriccolonies.smith_materials" -> list.add(new NeedDisplay(new ItemStack(Items.IRON_INGOT), 4,
                    List.of(new ItemStack(Items.COAL), new ItemStack(Items.OAK_LOG), new ItemStack(Items.STRING)),
                    Component.translatable("gui.fabriccolonies.alt_smith_materials")));
            default -> {}
        }
        return list;
    }

    private static NeedDisplay buildNeedWithAlternatives(Item item, int count) {
        if (item == Items.OAK_LOG) {
            return new NeedDisplay(new ItemStack(Items.OAK_LOG), count,
                    List.of(new ItemStack(Items.SPRUCE_LOG), new ItemStack(Items.BIRCH_LOG), new ItemStack(Items.OAK_PLANKS)),
                    Component.translatable("gui.fabriccolonies.alt_logs"));
        }
        if (item == Items.COBBLESTONE) {
            return new NeedDisplay(new ItemStack(Items.COBBLESTONE), count,
                    List.of(new ItemStack(Items.STONE), new ItemStack(Items.COBBLED_DEEPSLATE), new ItemStack(Items.DIORITE)),
                    Component.translatable("gui.fabriccolonies.alt_stone"));
        }
        if (item == Items.SANDSTONE) {
            return new NeedDisplay(new ItemStack(Items.SANDSTONE), count,
                    List.of(new ItemStack(Items.SAND), new ItemStack(Items.CUT_SANDSTONE), new ItemStack(Items.SMOOTH_SANDSTONE)),
                    Component.translatable("gui.fabriccolonies.alt_sandstone"));
        }
        if (item == Items.GLASS) {
            return new NeedDisplay(new ItemStack(Items.GLASS), count,
                    List.of(new ItemStack(Items.GLASS_PANE)),
                    Component.translatable("gui.fabriccolonies.alt_glass"));
        }
        if (item == Items.COAL) {
            return new NeedDisplay(new ItemStack(Items.COAL), count,
                    List.of(new ItemStack(Items.CHARCOAL), new ItemStack(Items.TORCH)),
                    Component.translatable("gui.fabriccolonies.alt_coal"));
        }
        if (item == Items.HAY_BLOCK) {
            return new NeedDisplay(new ItemStack(Items.HAY_BLOCK), count,
                    List.of(new ItemStack(Items.WHEAT)),
                    Component.translatable("gui.fabriccolonies.alt_hay"));
        }
        if (item == Items.GOLD_BLOCK) {
            return new NeedDisplay(new ItemStack(Items.GOLD_BLOCK), count,
                    List.of(new ItemStack(Items.GOLD_INGOT)),
                    Component.translatable("gui.fabriccolonies.alt_gold_block"));
        }
        return new NeedDisplay(new ItemStack(item), count, List.of(), Component.translatable("gui.fabriccolonies.alt_none"));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor context) {
        super.extractBackground(context);
        int left = (this.width - PANEL_W) / 2;
        int top = (this.height - PANEL_H) / 2;

        context.fill(left, top, left + PANEL_W, top + PANEL_H, 0xF222252A);
        context.outline(left, top, PANEL_W, PANEL_H, 0xFFD4AF37);
        context.fill(left + 1, top + 1, left + PANEL_W - 1, top + 26, 0xFF2D3138);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        hoveredIconStack = ItemStack.EMPTY;
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        super.extractRenderState(context);

        int left = (this.width - PANEL_W) / 2;
        int top = (this.height - PANEL_H) / 2;

        context.text(this.font, this.title, left + 10, top + 9, 0xFFFFD700, false);
        Component colTxt = Component.literal(data.colonyName());
        context.text(this.font, colTxt, left + PANEL_W - this.font.width(colTxt) - 10, top + 9, 0xFFB8C0CC, false);

        if (pickingGuardTargetFor != null) {
            OpenManagementPayload.ColonistEntry g = findColonistByUuid(pickingGuardTargetFor);
            String hdr = g != null
                    ? Component.translatable("gui.fabriccolonies.pick_guard_target", g.name()).getString()
                    : "";
            context.fill(left + 10, top + 30, left + PANEL_W - 10, top + 48, 0xAA2D3440);
            context.outline(left + 10, top + 30, PANEL_W - 20, 18, 0xFFD4AF37);
            context.text(this.font, hdr, left + 16, top + 35, 0xFFFFE57F, false);
        } else if (pickingMineZoneFor != null) {
            OpenManagementPayload.ColonistEntry m = findColonistByUuid(pickingMineZoneFor);
            String hdr = m != null
                    ? Component.translatable("gui.fabriccolonies.pick_mine_zone", m.name()).getString()
                    : "";
            context.fill(left + 10, top + 30, left + PANEL_W - 10, top + 48, 0xAA2D3440);
            context.outline(left + 10, top + 30, PANEL_W - 20, 18, 0xFF5D9CE6);
            context.text(this.font, hdr, left + 16, top + 35, 0xFF87CEFA, false);
        } else if (data.mode() == OpenManagementPayload.MODE_REQUESTS) {
            if (expandedRequest != null) {
                renderExpandedRequestDetail(context, left, top, mouseX, mouseY);
            } else {
                renderRequestRows(context, left, top);
            }
        } else if (data.mode() == OpenManagementPayload.MODE_STATS) {
            renderStatsRows(context, left, top);
        } else if (data.mode() == OpenManagementPayload.MODE_CITIZENS) {
            if (selectedCitizenUuid != null) {
                OpenManagementPayload.ColonistEntry sel = findColonistByUuid(selectedCitizenUuid);
                if (sel != null) {
                    renderCitizenDetail(context, sel, left, top);
                } else {
                    renderCitizenOverviewRows(context, left, top);
                }
            } else {
                renderCitizenOverviewRows(context, left, top);
            }
        } else {
            renderAssignmentLabels(context, left, top);
        }

        if (!hoveredIconStack.isEmpty()) {
            context.setTooltipForNextFrame(this.font, hoveredIconStack, mouseX, mouseY);
        }
    }

    private void renderExpandedRequestDetail(GuiGraphicsExtractor context, int left, int top, int mouseX, int mouseY) {
        OpenManagementPayload.RequestEntry r = expandedRequest;
        String header = r.colonistName() + " (" + ColonistJob.byId(r.jobId()).getDisplayName().getString() + ") — "
                + Component.translatable(r.requestKey()).getString();
        context.fill(left + 8, top + 30, left + PANEL_W - 8, top + 48, r.resolved() ? 0x991C3022 : 0xAA3A2F1C);
        context.outline(left + 8, top + 30, PANEL_W - 16, 18, r.resolved() ? 0xFF3E7A4E : 0xFFD4AF37);
        context.text(this.font, this.font.plainSubstrByWidth(header, PANEL_W - 28), left + 14, top + 35, 0xFFFFE57F, false);

        if (cachedNeeds.isEmpty()) {
            String extra = BuilderCraftHelper.decodeItemsToHumanText(r.detail());
            String msg = extra.isEmpty() ? Component.translatable(r.requestKey()).getString() : extra;
            context.centeredText(this.font, Component.literal(msg), left + PANEL_W / 2, top + 96, 0xFFE8E8E8);
            return;
        }

        int start = detailPage * DETAIL_ROWS_PER_PAGE;
        int end = Math.min(cachedNeeds.size(), start + DETAIL_ROWS_PER_PAGE);
        for (int i = start; i < end; i++) {
            NeedDisplay need = cachedNeeds.get(i);
            int rowY = top + 54 + (i - start) * 28;
            context.fill(left + 8, rowY, left + PANEL_W - 8, rowY + 25, 0xAA2B3038);
            context.outline(left + 8, rowY, PANEL_W - 16, 25, 0xFF4C5564);

            // Primary Item 16x16 Icon
            int iconX = left + 13;
            int iconY = rowY + 4;
            context.item(need.primary(), iconX, iconY);
            if (mouseX >= iconX && mouseX < iconX + 16 && mouseY >= iconY && mouseY < iconY + 16) {
                hoveredIconStack = need.primary();
            }

            // Count + Primary Item Name
            String mainText = need.count() + "x " + need.primary().getHoverName().getString();
            context.text(this.font, Component.literal(this.font.plainSubstrByWidth(mainText, 128)).withStyle(ChatFormatting.YELLOW),
                    left + 34, rowY + 8, 0xFFFFFFFF, false);

            // Accepted Alternatives (Icons + Short Label)
            int altStartX = left + 168;
            if (!need.alternatives().isEmpty()) {
                context.text(this.font, Component.literal("\u2192"), altStartX - 10, rowY + 8, 0xFF90EE90, false);
                int ax = altStartX;
                for (ItemStack alt : need.alternatives()) {
                    context.item(alt, ax, iconY);
                    if (mouseX >= ax && mouseX < ax + 16 && mouseY >= iconY && mouseY < iconY + 16) {
                        hoveredIconStack = alt;
                    }
                    ax += 18;
                }
                int lblX = ax + 3;
                int availW = (left + PANEL_W - 12) - lblX;
                if (availW > 20) {
                    String trimmedAlt = this.font.plainSubstrByWidth(need.altLabel().getString(), availW);
                    context.text(this.font, trimmedAlt, lblX, rowY + 8, 0xFF90EE90, false);
                }
            } else {
                context.text(this.font, need.altLabel(), altStartX, rowY + 8, 0xFFA0A8B4, false);
            }
        }
    }

    private void renderRequestRows(GuiGraphicsExtractor context, int left, int top) {
        List<OpenManagementPayload.RequestEntry> reqs = data.requests();
        if (reqs.isEmpty()) {
            context.centeredText(this.font,
                    Component.translatable("gui.fabriccolonies.no_requests"),
                    left + PANEL_W / 2, top + 95, 0xFF90EE90);
            return;
        }
        int start = page * ROWS_PER_PAGE;
        int end = Math.min(reqs.size(), start + ROWS_PER_PAGE);
        int maxTextWidth = PANEL_W - 82;
        for (int i = start; i < end; i++) {
            OpenManagementPayload.RequestEntry r = reqs.get(i);
            int rowY = top + 34 + (i - start) * 25;
            context.fill(left + 8, rowY, left + PANEL_W - 64, rowY + 20, r.resolved() ? 0x991C3022 : 0xAA3A2F1C);
            context.outline(left + 8, rowY, PANEL_W - 72, 20, r.resolved() ? 0xFF3E7A4E : 0xFF997A2E);

            String baseReq = Component.translatable(r.requestKey()).getString();
            String humanDetail = BuilderCraftHelper.decodeItemsToHumanText(r.detail());
            String fullReq = !humanDetail.isEmpty() ? baseReq + " (" + humanDetail + ")" : baseReq;
            String raw = (r.resolved() ? "\u2713 " : "\u2022 ") + r.colonistName() + " ("
                    + ColonistJob.byId(r.jobId()).getDisplayName().getString() + "): " + fullReq;
            String trimmed = this.font.plainSubstrByWidth(raw, maxTextWidth);
            if (trimmed.length() < raw.length()) trimmed = trimmed + "...";

            Component line = r.resolved()
                    ? Component.literal(trimmed).withStyle(ChatFormatting.STRIKETHROUGH, ChatFormatting.GREEN)
                    : Component.literal(trimmed).withStyle(ChatFormatting.YELLOW);
            context.text(this.font, line, left + 14, rowY + 6, 0xFFFFFFFF, false);
        }
    }

    private void renderCitizenOverviewRows(GuiGraphicsExtractor context, int left, int top) {
        List<OpenManagementPayload.ColonistEntry> all = data.colonists();
        if (all.isEmpty()) {
            context.centeredText(this.font,
                    Component.translatable("gui.fabriccolonies.no_citizens"),
                    left + PANEL_W / 2, top + 100, 0xFFE0E0E0);
            return;
        }
        List<OpenManagementPayload.ColonistEntry> protectables = getProtectableWorkers();
        int start = page * CITIZENS_PER_PAGE;
        int end = Math.min(all.size(), start + CITIZENS_PER_PAGE);
        int infoMaxW = PANEL_W - 122;

        for (int i = start; i < end; i++) {
            OpenManagementPayload.ColonistEntry c = all.get(i);
            int rowY = top + 34 + (i - start) * 32;
            context.fill(left + 8, rowY, left + PANEL_W - 106, rowY + 28, 0xAA2A2F38);
            context.outline(left + 8, rowY, PANEL_W - 114, 28, 0xFF495262);

            ColonistJob job = ColonistJob.byId(c.jobId());
            String line1 = c.name() + " [" + job.getDisplayName().getString() + " Lv." + c.skillLevel() + "]";
            context.text(this.font, this.font.plainSubstrByWidth(line1, infoMaxW - 50), left + 13, rowY + 4, 0xFFFFE57F, false);

            String hpStr = c.hp() + "/" + c.maxHp() + " HP";
            int hpColor = (c.hp() * 2 >= c.maxHp()) ? 0xFF90EE90 : (c.hp() * 4 >= c.maxHp() ? 0xFFFFD580 : 0xFFFF7070);
            context.text(this.font, hpStr, left + PANEL_W - 112 - this.font.width(hpStr), rowY + 4, hpColor, false);

            String actStr = Component.translatable(c.activityKey()).getString();
            String dutyStr = describeCitizenDutyShort(c, job, protectables);
            String line2 = actStr + "  \u2022  " + dutyStr;
            context.text(this.font, this.font.plainSubstrByWidth(line2, infoMaxW), left + 13, rowY + 16, 0xFFB8D4F0, false);
        }
    }

    private String describeCitizenDutyShort(OpenManagementPayload.ColonistEntry c, ColonistJob job,
                                            List<OpenManagementPayload.ColonistEntry> protectables) {
        if (job == ColonistJob.GUARD) {
            return describeGuardDuty(c.protectTargetUuid(), protectables).getString();
        }
        if (job == ColonistJob.MINER) {
            return describeZoneAssignment(c.assignedZoneId(), filterZonesByKind(WorkZone.KIND_MINE), WorkZone.KIND_MINE).getString();
        }
        if (job == ColonistJob.LUMBERJACK) {
            return describeZoneAssignment(c.assignedZoneId(), filterZonesByKind(WorkZone.KIND_LUMBER), WorkZone.KIND_LUMBER).getString();
        }
        if (job == ColonistJob.HERDER) {
            return describeZoneAssignment(c.assignedZoneId(), filterZonesByKind(WorkZone.KIND_PASTURE), WorkZone.KIND_PASTURE).getString();
        }
        return "(" + c.pos().getX() + ", " + c.pos().getY() + ", " + c.pos().getZ() + ")";
    }

    private void renderCitizenDetail(GuiGraphicsExtractor context, OpenManagementPayload.ColonistEntry c, int left, int top) {
        ColonistJob job = ColonistJob.byId(c.jobId());

        // Top Citizen Info Card
        context.fill(left + 8, top + 30, left + PANEL_W - 8, top + 74, 0xAA282E38);
        context.outline(left + 8, top + 30, PANEL_W - 16, 44, 0xFFD4AF37);

        String titleLine = c.name() + "  —  " + job.getDisplayName().getString() + " (Lv." + c.skillLevel() + ")";
        context.text(this.font, this.font.plainSubstrByWidth(titleLine, PANEL_W - 82), left + 14, top + 35, 0xFFFFD700, false);

        Component statsLine = Component.translatable("gui.fabriccolonies.citizen_detail_stats",
                c.hp(), c.maxHp(), c.hunger(), c.bagUsed(),
                c.pos().getX(), c.pos().getY(), c.pos().getZ());
        context.text(this.font, this.font.plainSubstrByWidth(statsLine.getString(), PANEL_W - 82), left + 14, top + 48, 0xFFE0E8F0, false);

        Component actLine = Component.translatable("gui.fabriccolonies.status_line", Component.translatable(c.activityKey()));
        context.text(this.font, actLine, left + 14, top + 60, 0xFF90EE90, false);

        // Middle Section: Duty Assignment
        context.text(this.font, Component.translatable("gui.fabriccolonies.duty_title"), left + 12, top + 79, 0xFF87CEFA, false);
        if (job != ColonistJob.GUARD && job != ColonistJob.MINER && job != ColonistJob.LUMBERJACK && job != ColonistJob.HERDER) {
            context.fill(left + 12, top + 90, left + PANEL_W - 12, top + 108, 0x88242830);
            context.text(this.font, Component.translatable("gui.fabriccolonies.duty_auto_role"), left + 18, top + 95, 0xFFA8B4C4, false);
        }

        // Bottom Section: Change Profession
        context.text(this.font, Component.translatable("gui.fabriccolonies.change_job_title"), left + 12, top + 118, 0xFFFFD580, false);
    }

    private void renderStatsRows(GuiGraphicsExtractor context, int left, int top) {
        Component summary = Component.translatable("gui.fabriccolonies.stats_summary",
                data.colonists().size(), data.deaths().size(), data.postboxCount());
        context.fill(left + 8, top + 30, left + PANEL_W - 8, top + 46, 0xAA252C36);
        context.text(this.font, summary, left + 14, top + 34, 0xFF87CEFA, false);

        List<OpenManagementPayload.DeathEntry> deaths = data.deaths();
        if (deaths.isEmpty()) {
            context.centeredText(this.font,
                    Component.translatable("gui.fabriccolonies.no_deaths"),
                    left + PANEL_W / 2, top + 105, 0xFF90EE90);
            return;
        }
        int perPage = 5;
        int start = page * perPage;
        int end = Math.min(deaths.size(), start + perPage);
        int maxTextWidth = PANEL_W - 28;
        for (int i = start; i < end; i++) {
            OpenManagementPayload.DeathEntry d = deaths.get(i);
            int rowY = top + 52 + (i - start) * 26;
            context.fill(left + 8, rowY, left + PANEL_W - 8, rowY + 22, 0xAA3A1E1E);
            context.outline(left + 8, rowY, PANEL_W - 16, 22, 0xFF8B3A3A);

            String raw = "\u2620 " + d.colonistName() + " (" + ColonistJob.byId(d.jobId()).getDisplayName().getString()
                    + " Lv." + d.skillLevel() + ") - " + d.cause()
                    + " | (" + d.pos().getX() + ", " + d.pos().getY() + ", " + d.pos().getZ() + ")"
                    + " | " + Component.translatable("gui.fabriccolonies.day_n", d.worldDay()).getString();
            String trimmed = this.font.plainSubstrByWidth(raw, maxTextWidth);
            if (trimmed.length() < raw.length()) trimmed = trimmed + "...";
            context.text(this.font, Component.literal(trimmed).withStyle(ChatFormatting.RED), left + 14, rowY + 7, 0xFFFFFFFF, false);
        }
    }

    private void renderAssignmentLabels(GuiGraphicsExtractor context, int left, int top) {
        ColonistJob job = switch (data.mode()) {
            case OpenManagementPayload.MODE_GUARD_ASSIGN -> ColonistJob.GUARD;
            case OpenManagementPayload.MODE_MINE_ASSIGN -> ColonistJob.MINER;
            case OpenManagementPayload.MODE_HERDER_ASSIGN -> ColonistJob.HERDER;
            default -> ColonistJob.LUMBERJACK;
        };
        List<OpenManagementPayload.ColonistEntry> workers = filterByJob(job);
        if (workers.isEmpty()) {
            context.centeredText(this.font,
                    Component.translatable("gui.fabriccolonies.no_workers_for_job", job.getDisplayName()),
                    left + PANEL_W / 2, top + 95, 0xFFE0E0E0);
            return;
        }
        if (data.mode() == OpenManagementPayload.MODE_MINE_ASSIGN) {
            renderPerMinerCards(context, workers, left, top);
            return;
        }

        int maxRows = (data.mode() == OpenManagementPayload.MODE_HERDER_ASSIGN) ? 2 : ROWS_PER_PAGE;
        int start = page * maxRows;
        int end = Math.min(workers.size(), start + maxRows);
        int nameBoxW = (data.mode() == OpenManagementPayload.MODE_LUMBER_ASSIGN) ? 86 : 92;
        for (int i = start; i < end; i++) {
            OpenManagementPayload.ColonistEntry w = workers.get(i);
            int rowY = top + 34 + (i - start) * 24;
            context.fill(left + 8, rowY, left + 8 + nameBoxW, rowY + 20, 0x8830353D);
            context.text(this.font, Component.literal(w.name()), left + 14, rowY + 6, 0xFFFFFFFF, false);
        }

        // Render Pasture Per-Species Keep-Count panel in Herder Assignment screen!
        if (data.mode() == OpenManagementPayload.MODE_HERDER_ASSIGN) {
            List<OpenManagementPayload.ZoneEntry> pastures = filterZonesByKind(WorkZone.KIND_PASTURE);
            OpenManagementPayload.ZoneEntry active = findActiveZone(workers, pastures);
            context.fill(left + 8, top + 88, left + PANEL_W - 8, top + 186, 0xAA252C36);
            context.outline(left + 8, top + 88, PANEL_W - 16, 98, 0xFF4F6B4F);

            if (active == null) {
                context.centeredText(this.font,
                        Component.translatable("gui.fabriccolonies.no_pasture_yet"),
                        left + PANEL_W / 2, top + 132, 0xFFFFD580);
            } else {
                Component hdr = Component.translatable("gui.fabriccolonies.pasture_limits_title", active.displayNumber());
                context.text(this.font, hdr, left + 14, top + 95, 0xFF90EE90, false);

                ItemStack[] icons = {
                        new ItemStack(Items.BEEF), new ItemStack(Items.WOOL.white()),
                        new ItemStack(Items.PORKCHOP), new ItemStack(Items.FEATHER)
                };
                String[] nameKeys = {
                        "gui.fabriccolonies.animal_cow", "gui.fabriccolonies.animal_sheep",
                        "gui.fabriccolonies.animal_pig", "gui.fabriccolonies.animal_chicken"
                };
                int[] counts = { active.keepCows(), active.keepSheep(), active.keepPigs(), active.keepChickens() };

                for (int sp = 0; sp < 4; sp++) {
                    int col = sp % 2;
                    int row = sp / 2;
                    int bx = left + 14 + col * 160;
                    int by = top + 114 + row * 34;
                    context.item(icons[sp], bx, by + 1);
                    context.text(this.font, Component.translatable(nameKeys[sp]), bx + 20, by + 5, 0xFFE8E8E8, false);
                    String cntStr = String.valueOf(counts[sp]);
                    context.text(this.font, cntStr, bx + 116 - this.font.width(cntStr) / 2, by + 5, 0xFFFFD700, false);
                }
            }
        }
    }

    private void renderPerMinerCards(GuiGraphicsExtractor context, List<OpenManagementPayload.ColonistEntry> miners, int left, int top) {
        List<OpenManagementPayload.ZoneEntry> mines = filterZonesByKind(WorkZone.KIND_MINE);
        int start = page * MINERS_PER_PAGE;
        int end = Math.min(miners.size(), start + MINERS_PER_PAGE);
        for (int i = start; i < end; i++) {
            OpenManagementPayload.ColonistEntry w = miners.get(i);
            int rowY = top + 32 + (i - start) * 41;
            OpenManagementPayload.ZoneEntry z = findZoneById(mines, w.assignedZoneId());

            context.fill(left + 8, rowY, left + PANEL_W - 8, rowY + 38, 0xAA272E38);
            context.outline(left + 8, rowY, PANEL_W - 16, 38, z != null ? 0xFF5D7FA3 : 0xFF4B525E);

            context.text(this.font, this.font.plainSubstrByWidth(w.name(), 60), left + 13, rowY + 7, 0xFFFFE57F, false);

            if (z == null) {
                context.text(this.font, Component.translatable("gui.fabriccolonies.no_mine_yet"), left + 13, rowY + 24, 0xFFA0A8B4, false);
            } else {
                String dirStr = Component.translatable("direction.fabriccolonies." + z.facingName()).getString();
                String detail = (z.mineMode() == WorkZone.MINE_MODE_TUNNEL)
                        ? (z.mineVertical()
                            ? Component.translatable("hud.fabriccolonies.orient_vertical").getString()
                            : Component.translatable("hud.fabriccolonies.orient_horizontal", dirStr).getString())
                        : ("Y=" + z.center().getY() + " | " + dirStr);
                context.text(this.font, this.font.plainSubstrByWidth(detail, 236), left + 13, rowY + 24, 0xFFB0CCE8, false);

                boolean usesDepth = z.mineMode() == WorkZone.MINE_MODE_TUNNEL
                        || z.mineMode() == WorkZone.MINE_MODE_STAIRS
                        || z.mineMode() == WorkZone.MINE_MODE_QUARRY;
                int shownDepth = z.mineMode() == WorkZone.MINE_MODE_QUARRY ? Math.min(16, z.mineDepth()) : z.mineDepth();
                Component depthTxt = usesDepth
                        ? Component.translatable("gui.fabriccolonies.mine_depth_val", shownDepth)
                        : Component.literal("—");
                context.centeredText(this.font, depthTxt, left + 308, rowY + 24, 0xFFFFD700);
            }
        }
    }

    private static OpenManagementPayload.ZoneEntry findZoneById(List<OpenManagementPayload.ZoneEntry> zones, int id) {
        if (id <= 0) return null;
        for (OpenManagementPayload.ZoneEntry z : zones) {
            if (z.id() == id) return z;
        }
        return null;
    }

    private static Component mineModeShortLabel(OpenManagementPayload.ZoneEntry z) {
        return switch (z.mineMode()) {
            case WorkZone.MINE_MODE_ROOM -> Component.translatable("gui.fabriccolonies.mine_mode_room");
            case WorkZone.MINE_MODE_FLAT -> Component.translatable("gui.fabriccolonies.mine_mode_flat");
            case WorkZone.MINE_MODE_STAIRS -> Component.translatable("gui.fabriccolonies.mine_mode_stairs");
            case WorkZone.MINE_MODE_QUARRY -> Component.translatable("gui.fabriccolonies.mine_mode_quarry");
            default -> z.mineVertical()
                    ? Component.translatable("gui.fabriccolonies.mine_mode_shaft")
                    : Component.translatable("gui.fabriccolonies.mine_mode_tunnel");
        };
    }

    private static OpenManagementPayload.ZoneEntry findActiveZone(List<OpenManagementPayload.ColonistEntry> workers,
                                                                  List<OpenManagementPayload.ZoneEntry> zones) {
        if (zones.isEmpty()) return null;
        for (OpenManagementPayload.ColonistEntry w : workers) {
            if (w.assignedZoneId() > 0) {
                for (OpenManagementPayload.ZoneEntry z : zones) {
                    if (z.id() == w.assignedZoneId()) return z;
                }
            }
        }
        return zones.get(0);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

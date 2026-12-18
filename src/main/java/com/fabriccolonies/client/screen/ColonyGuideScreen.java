package com.fabriccolonies.client.screen;

import com.fabriccolonies.registry.ModBlocks;
import com.fabriccolonies.registry.ModItems;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * Prominence 2 / Patchouli-inspired 2-Page Open Book GUI for Fabric Colonies ("Koloni Rehberi").
 * Features 4 illustrated handbook chapters + a dedicated REI-style Visual 3x3 Crafting Recipe viewer
 * so players without REI/JEI can see every single mod crafting recipe with live item icons & tooltips!
 */
public class ColonyGuideScreen extends Screen {
    private static final int BOOK_W = 356;
    private static final int BOOK_H = 222;
    private static final int HALF_W = BOOK_W / 2;
    private static final int RECIPES_PER_PAGE = 7;

    private static final Item[] PLANK_CYCLE = {
            Items.OAK_PLANKS, Items.SPRUCE_PLANKS, Items.BIRCH_PLANKS, Items.DARK_OAK_PLANKS, Items.ACACIA_PLANKS
    };

    private record GuideRecipe(ItemStack output, String descKey, boolean shapeless, Object[] grid9) {}

    private final List<GuideRecipe> recipes = new ArrayList<>();
    private int activeChapter = 0; // 0=Start, 1=Huts, 2=Jobs, 3=Cargo, 4=Crafting
    private int selectedRecipeIdx = 0;
    private int recipeListPage = 0;
    private ItemStack hoveredStack = ItemStack.EMPTY;

    public ColonyGuideScreen() {
        super(Text.translatable("item.fabriccolonies.colony_guide"));
        buildRecipes();
    }

    private void buildRecipes() {
        recipes.clear();
        Object P = "PLANKS";
        Item C = Items.CHEST;

        recipes.add(new GuideRecipe(new ItemStack(ModItems.COLONY_GUIDE, 1), "guide.fabriccolonies.r_guide", true,
                new Object[]{ Items.BOOK, Items.STICK, null, null, null, null, null, null, null }));
        recipes.add(new GuideRecipe(new ItemStack(ModItems.SUPPLY_CAMP, 1), "guide.fabriccolonies.r_supply_camp", false,
                new Object[]{ C, C, C, C, Items.CRAFTING_TABLE, C, P, P, P }));
        recipes.add(new GuideRecipe(new ItemStack(ModBlocks.POSTBOX, 2), "guide.fabriccolonies.r_postbox", false,
                new Object[]{ P, Items.IRON_INGOT, P, C, Items.HOPPER, C, P, P, P }));
        recipes.add(new GuideRecipe(new ItemStack(ModItems.BUILD_TOOL, 1), "guide.fabriccolonies.r_build_tool", false,
                new Object[]{ null, null, Items.COBBLESTONE, null, Items.STICK, null, Items.STICK, null, null }));
        recipes.add(new GuideRecipe(new ItemStack(ModItems.COLONY_HORN, 1), "guide.fabriccolonies.r_horn", false,
                new Object[]{ null, Items.GOLD_INGOT, null, Items.IRON_INGOT, null, Items.IRON_INGOT, null, null, Items.IRON_INGOT }));

        // All 12 Huts (matching data/fabriccolonies/recipe/*.json 100%)
        recipes.add(hutRecipe(ModBlocks.TOWN_HALL_HUT, Items.GOLD_INGOT, "guide.fabriccolonies.r_town_hall"));
        recipes.add(hutRecipe(ModBlocks.BUILDER_HUT, Items.WOODEN_PICKAXE, "guide.fabriccolonies.r_builder"));
        recipes.add(hutRecipe(ModBlocks.CITIZEN_HOUSE_HUT, Items.RED_BED, "guide.fabriccolonies.r_house"));
        recipes.add(hutRecipe(ModBlocks.WAREHOUSE_HUT, Items.BARREL, "guide.fabriccolonies.r_warehouse"));
        recipes.add(hutRecipe(ModBlocks.LUMBERJACK_HUT, Items.WOODEN_AXE, "guide.fabriccolonies.r_lumber"));
        recipes.add(hutRecipe(ModBlocks.MINER_HUT, Items.STONE_PICKAXE, "guide.fabriccolonies.r_miner"));
        recipes.add(hutRecipe(ModBlocks.FARMER_HUT, Items.WOODEN_HOE, "guide.fabriccolonies.r_farmer"));
        recipes.add(hutRecipe(ModBlocks.GUARD_TOWER_HUT, Items.STONE_SWORD, "guide.fabriccolonies.r_guard"));
        recipes.add(hutRecipe(ModBlocks.FISHERMAN_HUT, Items.FISHING_ROD, "guide.fabriccolonies.r_fisher"));
        recipes.add(hutRecipe(ModBlocks.COOK_HUT, Items.SMOKER, "guide.fabriccolonies.r_cook"));
        recipes.add(hutRecipe(ModBlocks.HERDER_HUT, Items.SHEARS, "guide.fabriccolonies.r_herder"));
        recipes.add(hutRecipe(ModBlocks.BLACKSMITH_HUT, Items.BLAST_FURNACE, "guide.fabriccolonies.r_smith"));
    }

    private static GuideRecipe hutRecipe(net.minecraft.block.Block block, Item centerItem, String descKey) {
        Object P = "PLANKS";
        Item C = Items.CHEST;
        return new GuideRecipe(new ItemStack(block, 1), descKey, false,
                new Object[]{ P, P, P, P, centerItem, P, P, C, P });
    }

    @Override
    protected void init() {
        super.init();
        int left = (this.width - BOOK_W) / 2;
        int top = (this.height - BOOK_H) / 2;

        // 5 Chapter Tabs cleanly across the top edge of the open book
        String[] tabKeys = {
                "guide.fabriccolonies.tab_start",
                "guide.fabriccolonies.tab_huts",
                "guide.fabriccolonies.tab_jobs",
                "guide.fabriccolonies.tab_cargo",
                "guide.fabriccolonies.tab_crafts"
        };
        int tabW = 66;
        for (int i = 0; i < tabKeys.length; i++) {
            int ch = i;
            ButtonWidget tab = this.addDrawableChild(ButtonWidget.builder(
                    Text.translatable(tabKeys[i]),
                    btn -> {
                        activeChapter = ch;
                        clearAndInit();
                    }
            ).dimensions(left + 8 + i * (tabW + 3), top - 19, tabW, 18).build());
            tab.active = (activeChapter != ch);
        }

        // Chapter 4 (Crafting): Clickable recipe buttons on the Left Page + Page arrows
        if (activeChapter == 4) {
            int maxPage = Math.max(0, (recipes.size() - 1) / RECIPES_PER_PAGE);
            if (recipeListPage > maxPage) recipeListPage = maxPage;
            int start = recipeListPage * RECIPES_PER_PAGE;
            int end = Math.min(recipes.size(), start + RECIPES_PER_PAGE);

            for (int i = start; i < end; i++) {
                int idx = i;
                GuideRecipe rec = recipes.get(i);
                int rowY = top + 30 + (i - start) * 21;
                String name = this.textRenderer.trimToWidth(rec.output().getName().getString(), 118);
                ButtonWidget rBtn = this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("   " + name),
                        btn -> {
                            selectedRecipeIdx = idx;
                            clearAndInit();
                        }
                ).dimensions(left + 14, rowY, 150, 19).build());
                rBtn.active = (selectedRecipeIdx != idx);
            }

            ButtonWidget prev = this.addDrawableChild(ButtonWidget.builder(Text.literal("<"), btn -> {
                if (recipeListPage > 0) { recipeListPage--; clearAndInit(); }
            }).dimensions(left + 14, top + BOOK_H - 28, 24, 18).build());
            prev.active = recipeListPage > 0;

            ButtonWidget next = this.addDrawableChild(ButtonWidget.builder(Text.literal(">"), btn -> {
                if (recipeListPage < maxPage) { recipeListPage++; clearAndInit(); }
            }).dimensions(left + 140, top + BOOK_H - 28, 24, 18).build());
            next.active = recipeListPage < maxPage;
        } else {
            // Left/Right chapter navigation arrows at the bottom corners
            ButtonWidget prevCh = this.addDrawableChild(ButtonWidget.builder(Text.literal("<"), btn -> {
                if (activeChapter > 0) { activeChapter--; clearAndInit(); }
            }).dimensions(left + 14, top + BOOK_H - 28, 24, 18).build());
            prevCh.active = activeChapter > 0;

            ButtonWidget nextCh = this.addDrawableChild(ButtonWidget.builder(Text.literal(">"), btn -> {
                if (activeChapter < 4) { activeChapter++; clearAndInit(); }
            }).dimensions(left + BOOK_W - 38, top + BOOK_H - 28, 24, 18).build());
            nextCh.active = activeChapter < 4;
        }

        // Bottom-center Close button
        this.addDrawableChild(ButtonWidget.builder(Text.translatable("gui.fabriccolonies.close"), btn -> this.close())
                .dimensions(left + BOOK_W - 108, top + BOOK_H - 28, 64, 18).build());
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        int left = (this.width - BOOK_W) / 2;
        int top = (this.height - BOOK_H) / 2;

        // Leather Book Cover Outer Frame
        context.fill(left - 5, top - 4, left + BOOK_W + 5, top + BOOK_H + 5, 0xFF4A2E1B);
        context.drawBorder(left - 5, top - 4, BOOK_W + 10, BOOK_H + 9, 0xFF2B180C);
        context.drawBorder(left - 3, top - 2, BOOK_W + 6, BOOK_H + 5, 0xFFD4AF37);

        // Left & Right Warm Parchment Pages
        context.fill(left, top, left + HALF_W, top + BOOK_H, 0xFFF5E9CE);
        context.fill(left + HALF_W, top, left + BOOK_W, top + BOOK_H, 0xFFF0E2C4);

        // Center Book Spine Shadow
        context.fill(left + HALF_W - 4, top, left + HALF_W, top + BOOK_H, 0x445C4028);
        context.fill(left + HALF_W, top, left + HALF_W + 4, top + BOOK_H, 0x335C4028);
        context.fill(left + HALF_W - 1, top, left + HALF_W + 1, top + BOOK_H, 0x993D2614);

        // Subtle Gold Header Dividers on both pages
        context.fill(left + 12, top + 24, left + HALF_W - 10, top + 25, 0xFFAA8855);
        context.fill(left + HALF_W + 10, top + 24, left + BOOK_W - 12, top + 25, 0xFFAA8855);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        hoveredStack = ItemStack.EMPTY;
        super.render(context, mouseX, mouseY, delta);

        int left = (this.width - BOOK_W) / 2;
        int top = (this.height - BOOK_H) / 2;

        if (activeChapter == 4) {
            renderCraftingChapter(context, left, top, mouseX, mouseY);
        } else {
            renderHandbookChapter(context, left, top, activeChapter);
        }

        if (!hoveredStack.isEmpty()) {
            context.drawItemTooltip(this.textRenderer, hoveredStack, mouseX, mouseY);
        }
    }

    private void renderHandbookChapter(DrawContext context, int left, int top, int ch) {
        String prefix = switch (ch) {
            case 0 -> "start";
            case 1 -> "huts";
            case 2 -> "jobs";
            default -> "cargo";
        };
        int pageW = HALF_W - 24;

        // Left Page
        context.drawText(this.textRenderer, Text.translatable("guide.fabriccolonies." + prefix + "_l_title"),
                left + 14, top + 11, 0xFF4A2511, false);
        drawWrappedLines(context, Text.translatable("guide.fabriccolonies." + prefix + "_l_body"),
                left + 14, top + 30, pageW, 0xFF332214);

        // Right Page
        context.drawText(this.textRenderer, Text.translatable("guide.fabriccolonies." + prefix + "_r_title"),
                left + HALF_W + 12, top + 11, 0xFF4A2511, false);
        drawWrappedLines(context, Text.translatable("guide.fabriccolonies." + prefix + "_r_body"),
                left + HALF_W + 12, top + 30, pageW, 0xFF332214);

        // Page indicator at bottom
        String pgLabel = (ch + 1) + " / 5";
        context.drawText(this.textRenderer, pgLabel, left + HALF_W - this.textRenderer.getWidth(pgLabel) / 2,
                top + BOOK_H - 18, 0xFF6B4C2E, false);
    }

    private void renderCraftingChapter(DrawContext context, int left, int top, int mouseX, int mouseY) {
        // Left page title + icons overlay on each recipe button
        context.drawText(this.textRenderer, Text.translatable("guide.fabriccolonies.crafts_list_title"),
                left + 14, top + 11, 0xFF4A2511, false);

        int start = recipeListPage * RECIPES_PER_PAGE;
        int end = Math.min(recipes.size(), start + RECIPES_PER_PAGE);
        for (int i = start; i < end; i++) {
            int rowY = top + 30 + (i - start) * 21;
            context.drawItem(recipes.get(i).output(), left + 16, rowY + 1);
        }
        int maxPage = Math.max(0, (recipes.size() - 1) / RECIPES_PER_PAGE);
        String listPg = (recipeListPage + 1) + " / " + (maxPage + 1);
        context.drawText(this.textRenderer, listPg, left + 88 - this.textRenderer.getWidth(listPg) / 2,
                top + BOOK_H - 23, 0xFF5A3D22, false);

        // Right Page: Authentic REI / Vanilla 3x3 Crafting Panel!
        GuideRecipe rec = recipes.get(Math.max(0, Math.min(recipes.size() - 1, selectedRecipeIdx)));
        int rLeft = left + HALF_W + 12;

        String titleStr = this.textRenderer.trimToWidth(rec.output().getName().getString(), HALF_W - 22);
        context.drawText(this.textRenderer, titleStr, rLeft, top + 11, 0xFF4A2511, false);

        // REI-style beveled grey crafting container panel
        int boxX = rLeft;
        int boxY = top + 34;
        int boxW = 152;
        int boxH = 74;
        context.fill(boxX, boxY, boxX + boxW, boxY + boxH, 0xFFC6C6C6);
        context.drawBorder(boxX, boxY, boxW, boxH, 0xFF373737);
        context.drawBorder(boxX + 1, boxY + 1, boxW - 2, boxH - 2, 0xFFFFFFFF);

        // 3x3 Crafting Grid (9 recessed slots)
        int gridX = boxX + 10;
        int gridY = boxY + 10;
        int cycleIdx = (int) ((System.currentTimeMillis() / 1200L) % PLANK_CYCLE.length);

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int sx = gridX + col * 18;
                int sy = gridY + row * 18;
                drawSlotBg(context, sx, sy);
                Object ing = rec.grid9()[row * 3 + col];
                ItemStack stack = resolveIngredient(ing, cycleIdx);
                if (!stack.isEmpty()) {
                    context.drawItem(stack, sx + 1, sy + 1);
                    if (mouseX >= sx && mouseX < sx + 18 && mouseY >= sy && mouseY < sy + 18) {
                        hoveredStack = stack;
                    }
                }
            }
        }

        // Crisp Arrow ->
        int arrowX = gridX + 62;
        int arrowY = gridY + 23;
        context.fill(arrowX, arrowY + 2, arrowX + 16, arrowY + 6, 0xFF7B7B7B);
        context.fill(arrowX + 14, arrowY - 1, arrowX + 17, arrowY + 9, 0xFF7B7B7B);
        context.fill(arrowX + 17, arrowY + 1, arrowX + 20, arrowY + 7, 0xFF7B7B7B);
        context.fill(arrowX + 20, arrowY + 3, arrowX + 22, arrowY + 5, 0xFF7B7B7B);

        // Output Slot (24x24 larger REI-style result frame)
        int outX = boxX + 114;
        int outY = boxY + 25;
        context.fill(outX, outY, outX + 24, outY + 24, 0xFF8B8B8B);
        context.fill(outX, outY, outX + 23, outY + 1, 0xFF373737);
        context.fill(outX, outY, outX + 1, outY + 23, 0xFF373737);
        context.fill(outX + 1, outY + 23, outX + 24, outY + 24, 0xFFFFFFFF);
        context.fill(outX + 23, outY + 1, outX + 24, outY + 24, 0xFFFFFFFF);

        context.drawItem(rec.output(), outX + 4, outY + 4);
        if (rec.output().getCount() > 1) {
            context.drawItemInSlot(this.textRenderer, rec.output(), outX + 4, outY + 4);
        }
        if (mouseX >= outX && mouseX < outX + 24 && mouseY >= outY && mouseY < outY + 24) {
            hoveredStack = rec.output();
        }

        // Shaped / Shapeless badge + Description below the crafting panel
        Text modeBadge = Text.translatable(rec.shapeless() ? "guide.fabriccolonies.shapeless" : "guide.fabriccolonies.shaped");
        context.drawText(this.textRenderer, modeBadge, rLeft, boxY + boxH + 6, 0xFF6B4C2E, false);
        drawWrappedLines(context, Text.translatable(rec.descKey()), rLeft, boxY + boxH + 19, HALF_W - 22, 0xFF332214);

        // Tip for free Marker Items at bottom of right page
        drawWrappedLines(context, Text.translatable("guide.fabriccolonies.markers_note"),
                rLeft, top + BOOK_H - 52, HALF_W - 22, 0xFF5A3D22);
    }

    private static ItemStack resolveIngredient(Object ing, int cycleIdx) {
        if (ing == null) return ItemStack.EMPTY;
        if ("PLANKS".equals(ing)) return new ItemStack(PLANK_CYCLE[cycleIdx]);
        if (ing instanceof Item item) return new ItemStack(item);
        return ItemStack.EMPTY;
    }

    private static void drawSlotBg(DrawContext context, int sx, int sy) {
        context.fill(sx, sy, sx + 18, sy + 18, 0xFF8B8B8B);
        context.fill(sx, sy, sx + 17, sy + 1, 0xFF373737);
        context.fill(sx, sy, sx + 1, sy + 17, 0xFF373737);
        context.fill(sx + 1, sy + 17, sx + 18, sy + 18, 0xFFFFFFFF);
        context.fill(sx + 17, sy + 1, sx + 18, sy + 18, 0xFFFFFFFF);
    }

    private void drawWrappedLines(DrawContext context, Text text, int x, int y, int maxWidth, int color) {
        int cy = y;
        List<OrderedText> lines = this.textRenderer.wrapLines(text, maxWidth);
        for (OrderedText line : lines) {
            context.drawText(this.textRenderer, line, x, cy, color, false);
            cy += 10;
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}

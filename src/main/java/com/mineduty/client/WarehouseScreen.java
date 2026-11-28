package com.mineduty.client;

import com.mineduty.network.NetworkHandler;
import com.mineduty.network.WarehouseItemView;
import com.mineduty.network.WarehousePagePacket;
import com.mineduty.network.WarehousePageRequestPacket;
import com.mineduty.network.WarehouseWithdrawPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.List;

@OnlyIn(Dist.CLIENT)
public final class WarehouseScreen extends Screen {
    private static final int WIDTH = 304;
    private static final int HEIGHT = 224;
    private static final int COLUMNS = 8;
    private static final int ROWS = 6;
    private static final int CAPACITY = COLUMNS * ROWS;
    private static final int GRID_X = 14;
    private static final int GRID_Y = 38;
    private static final int CONTROL_X = 166;

    private String warehouseId;
    private String warehouseName;
    private List<String> tags = List.of();
    private int page;
    private int pageCount;
    private int uniqueItems;
    private long totalItems;
    private List<WarehouseItemView> items = List.of();
    private int left;
    private int top;

    public WarehouseScreen(WarehousePagePacket packet) {
        super(Component.literal(packet.warehouseName()));
        apply(packet);
    }

    public String warehouseId() {
        return warehouseId;
    }

    public void apply(WarehousePagePacket packet) {
        warehouseId = packet.warehouseId();
        warehouseName = packet.warehouseName();
        tags = packet.tags();
        page = packet.page();
        pageCount = packet.pageCount();
        uniqueItems = packet.uniqueItems();
        totalItems = packet.totalItems();
        items = packet.items();
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        drawPanel(graphics, left, top, WIDTH, HEIGHT);
        graphics.fill(left + 2, top + 2, left + WIDTH - 2, top + 26, 0xFF8B8B8B);
        graphics.fill(left + 2, top + 24, left + WIDTH - 2, top + 26, 0xFF373737);
        String total = totalItems + " 件";
        int totalWidth = font.width(total);
        String title = font.plainSubstrByWidth(warehouseName,
                Math.max(30, WIDTH - 24 - totalWidth));
        graphics.drawString(font, title, left + 10, top + 8, 0x404040, false);
        graphics.drawString(font, total, left + WIDTH - 10 - totalWidth,
                top + 8, 0x555555, false);

        for (int index = 0; index < CAPACITY; index++) {
            int column = index % COLUMNS;
            int row = index / COLUMNS;
            drawSlot(graphics, left + GRID_X + column * 18, top + GRID_Y + row * 18);
            if (index < items.size()) {
                int x = left + GRID_X + column * 18 + 1;
                int y = top + GRID_Y + row * 18 + 1;
                graphics.renderItem(items.get(index).displayStack(), x, y);
                graphics.renderItemDecorations(font, items.get(index).displayStack(), x, y);
            }
        }

        drawControlButton(graphics, left + CONTROL_X, top + GRID_Y,
                "上一页", new ItemStack(Items.ARROW), page > 0);
        drawControlButton(graphics, left + CONTROL_X, top + GRID_Y + 24,
                "下一页", new ItemStack(Items.SPECTRAL_ARROW), page + 1 < pageCount);
        drawInset(graphics, left + CONTROL_X, top + GRID_Y + 54, 124, 64);
        graphics.drawCenteredString(font, "第 " + (page + 1) + " / " + pageCount + " 页",
                left + CONTROL_X + 62, top + GRID_Y + 62, 0x404040);
        graphics.drawCenteredString(font, uniqueItems + " 种物品",
                left + CONTROL_X + 62, top + GRID_Y + 78, 0x666666);
        String tagsLine = "标签：" + String.join("、", tags);
        graphics.drawCenteredString(font, font.plainSubstrByWidth(tagsLine, 114),
                left + CONTROL_X + 62, top + GRID_Y + 94, 0x557788);
        graphics.drawCenteredString(font, "仅允许标签物品取出",
                left + CONTROL_X + 62, top + GRID_Y + 107, 0x777777);

        String hint = "左键取出 1 件 · Shift 左键取出 16 件";
        graphics.drawCenteredString(font, hint, left + WIDTH / 2,
                top + HEIGHT - 20, 0x666666);
        drawTooltips(graphics, mouseX, mouseY);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void drawControlButton(GuiGraphics graphics, int x, int y, String label,
                                   ItemStack icon, boolean enabled) {
        graphics.fill(x, y, x + 124, y + 20, 0xFF373737);
        graphics.fill(x + 1, y + 1, x + 123, y + 19,
                enabled ? 0xFF8B8B8B : 0xFF9E9E9E);
        graphics.fill(x + 2, y + 2, x + 122, y + 18,
                enabled ? 0xFFC6C6C6 : 0xFFBDBDBD);
        graphics.renderItem(icon, x + 5, y + 2);
        graphics.drawString(font, label, x + 26, y + 6,
                enabled ? 0x404040 : 0x8A8A8A, false);
    }

    private void drawTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        int slot = hovered(mouseX, mouseY);
        if (slot >= 0 && slot < items.size()) {
            WarehouseItemView item = items.get(slot);
            graphics.renderComponentTooltip(font, List.of(
                    item.stack().getHoverName().copy().withStyle(ChatFormatting.WHITE),
                    Component.literal("标签：" + item.tag()).withStyle(ChatFormatting.AQUA),
                    Component.literal("仓库数量：" + item.count()).withStyle(ChatFormatting.GOLD),
                    Component.literal("左键取出 1 个").withStyle(ChatFormatting.DARK_GRAY),
                    Component.literal("Shift + 左键取出 16 个").withStyle(ChatFormatting.DARK_GRAY)
            ), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (within(mouseX, mouseY, left + CONTROL_X, top + GRID_Y, 124, 20)) {
            if (page > 0) {
                playClick();
                requestPage(page - 1);
            }
            return true;
        }
        if (within(mouseX, mouseY, left + CONTROL_X, top + GRID_Y + 24, 124, 20)) {
            if (page + 1 < pageCount) {
                playClick();
                requestPage(page + 1);
            }
            return true;
        }
        int slot = hovered(mouseX, mouseY);
        if (button == 0 && slot >= 0 && slot < items.size()) {
            playClick();
            WarehouseItemView item = items.get(slot);
            int quantity = hasShiftDown() ? 16 : 1;
            NetworkHandler.CHANNEL.sendToServer(new WarehouseWithdrawPacket(
                    warehouseId, item.id(), quantity));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (delta < 0.0D && page + 1 < pageCount) {
            playClick();
            requestPage(page + 1);
            return true;
        }
        if (delta > 0.0D && page > 0) {
            playClick();
            requestPage(page - 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void requestPage(int requestedPage) {
        NetworkHandler.CHANNEL.sendToServer(
                new WarehousePageRequestPacket(warehouseId, requestedPage));
    }

    private int hovered(double mouseX, double mouseY) {
        for (int index = 0; index < CAPACITY; index++) {
            int column = index % COLUMNS;
            int row = index / COLUMNS;
            int x = left + GRID_X + column * 18;
            int y = top + GRID_Y + row * 18;
            if (within(mouseX, mouseY, x, y, 16, 16)) {
                return index;
            }
        }
        return -1;
    }

    private static void drawPanel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, 0xFF373737);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFFFFFFFF);
        graphics.fill(x + 2, y + 2, x + width - 2, y + height - 2, 0xFFC6C6C6);
    }

    private static void drawInset(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, 0xFF373737);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFF8B8B8B);
        graphics.fill(x + 2, y + 2, x + width - 2, y + height - 2, 0xFFC6C6C6);
    }

    private static void drawSlot(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + 18, y + 18, 0xFF373737);
        graphics.fill(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);
        graphics.fill(x + 2, y + 2, x + 16, y + 16, 0xFFA9A9A9);
    }

    private static boolean within(double mouseX, double mouseY, int x, int y,
                                  int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager().play(
                SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }
}

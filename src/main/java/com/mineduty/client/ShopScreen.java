package com.mineduty.client;

import com.mineduty.network.NetworkHandler;
import com.mineduty.network.ShopActionPacket;
import com.mineduty.network.ShopPagePacket;
import com.mineduty.network.ShopPageRequestPacket;
import com.mineduty.network.ShopProductView;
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

import java.util.ArrayList;
import java.util.List;

@OnlyIn(Dist.CLIENT)
public final class ShopScreen extends Screen {
    private static final int WIDTH = 304;
    private static final int HEIGHT = 224;
    private static final int COLUMNS = 8;
    private static final int ROWS = 6;
    private static final int CAPACITY = COLUMNS * ROWS;
    private static final int GRID_X = 14;
    private static final int GRID_Y = 38;
    private static final int CONTROL_X = 166;

    private String storeId;
    private String storeName;
    private String storeType;
    private int page;
    private int pageCount;
    private int productCount;
    private long balance;
    private int recoveryPercent;
    private List<ShopProductView> products = new ArrayList<>();
    private int left;
    private int top;

    public ShopScreen(ShopPagePacket packet) {
        super(Component.literal(packet.storeName()));
        apply(packet);
    }

    public String storeId() {
        return storeId;
    }

    public void apply(ShopPagePacket packet) {
        storeId = packet.storeId();
        storeName = packet.storeName();
        storeType = packet.storeType();
        page = packet.page();
        pageCount = packet.pageCount();
        productCount = packet.productCount();
        balance = packet.balance();
        recoveryPercent = packet.recoveryPercent();
        products = List.copyOf(packet.products());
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
        String balanceText = "余额 " + String.format("%,d", balance) + " Coin";
        int balanceWidth = font.width(balanceText);
        String title = font.plainSubstrByWidth(storeName,
                Math.max(30, WIDTH - 24 - balanceWidth));
        graphics.drawString(font, title, left + 10, top + 8, 0x404040, false);
        graphics.drawString(font, balanceText, left + WIDTH - 10 - balanceWidth,
                top + 8, 0x6B4E12, false);

        for (int index = 0; index < CAPACITY; index++) {
            int column = index % COLUMNS;
            int row = index / COLUMNS;
            drawSlot(graphics, left + GRID_X + column * 18, top + GRID_Y + row * 18);
            if (index < products.size()) {
                ShopProductView product = products.get(index);
                int x = left + GRID_X + column * 18 + 1;
                int y = top + GRID_Y + row * 18 + 1;
                graphics.renderItem(product.stack(), x, y);
                graphics.renderItemDecorations(font, product.stack(), x, y);
                if (!product.unlimited() && product.stock() <= 0L) {
                    graphics.fill(x, y, x + 16, y + 16, 0x99550000);
                }
            }
        }

        drawControlButton(graphics, left + CONTROL_X, top + GRID_Y,
                "上一页", new ItemStack(Items.ARROW), page > 0);
        drawControlButton(graphics, left + CONTROL_X, top + GRID_Y + 24,
                "下一页", new ItemStack(Items.SPECTRAL_ARROW), page + 1 < pageCount);
        drawInset(graphics, left + CONTROL_X, top + GRID_Y + 54, 124, 64);
        graphics.drawCenteredString(font, "第 " + (page + 1) + " / " + pageCount + " 页",
                left + CONTROL_X + 62, top + GRID_Y + 63, 0x404040);
        graphics.drawCenteredString(font, "共 " + productCount + " 件商品",
                left + CONTROL_X + 62, top + GRID_Y + 79, 0x666666);
        graphics.drawCenteredString(font, "回收价 " + recoveryPercent + "%",
                left + CONTROL_X + 62, top + GRID_Y + 95, 0x666666);
        graphics.drawCenteredString(font, storeType,
                left + CONTROL_X + 62, top + GRID_Y + 107, 0x777777);

        String hint = "左键购买 1 件 · 右键回收 1 件 · Shift ×16";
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
        int slot = hoveredProduct(mouseX, mouseY);
        if (slot >= 0 && slot < products.size()) {
            ShopProductView product = products.get(slot);
            List<Component> lines = new ArrayList<>();
            lines.add(product.stack().getHoverName().copy().withStyle(ChatFormatting.WHITE));
            lines.add(Component.literal("仓库标签：" + product.tag())
                    .withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal("持有：" + product.owned())
                    .withStyle(ChatFormatting.GREEN));
            lines.add(Component.translatable("screen.mineduty.buy_price", product.price())
                    .withStyle(ChatFormatting.GOLD));
            lines.add(Component.translatable("screen.mineduty.sell_price", product.sellPrice())
                    .withStyle(ChatFormatting.YELLOW));
            lines.add(product.unlimited()
                    ? Component.translatable("screen.mineduty.stock_unlimited")
                    .withStyle(ChatFormatting.GRAY)
                    : Component.translatable("screen.mineduty.stock", product.stock())
                    .withStyle(product.stock() > 0L ? ChatFormatting.GRAY : ChatFormatting.RED));
            lines.add(Component.translatable("screen.mineduty.left_click")
                    .withStyle(ChatFormatting.DARK_GRAY));
            lines.add(Component.translatable("screen.mineduty.right_click")
                    .withStyle(ChatFormatting.DARK_GRAY));
            lines.add(Component.translatable("screen.mineduty.shift_hint")
                    .withStyle(ChatFormatting.DARK_GRAY));
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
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
        int slot = hoveredProduct(mouseX, mouseY);
        if (slot >= 0 && slot < products.size() && (button == 0 || button == 1)) {
            playClick();
            ShopProductView product = products.get(slot);
            int quantity = hasShiftDown() ? 16 : 1;
            NetworkHandler.CHANNEL.sendToServer(new ShopActionPacket(storeId, product.id(),
                    quantity, button == 1));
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
        NetworkHandler.CHANNEL.sendToServer(new ShopPageRequestPacket(storeId, requestedPage));
    }

    private int hoveredProduct(double mouseX, double mouseY) {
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

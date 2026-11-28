package com.mineduty.client;

import com.mineduty.network.LoadoutEditRequestPacket;
import com.mineduty.network.LoadoutOverviewPacket;
import com.mineduty.network.LoadoutSelectPacket;
import com.mineduty.network.LoadoutSummary;
import com.mineduty.network.NetworkHandler;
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
public final class LoadoutOverviewScreen extends Screen {
    private static final int WIDTH = 292;
    private static final int HEIGHT = 216;
    private static final int CARD_WIDTH = 48;
    private static final int CARD_HEIGHT = 64;
    private static final int CARD_GAP = 6;

    private int selectedIndex;
    private List<LoadoutSummary> loadouts = List.of();
    private int left;
    private int top;

    public LoadoutOverviewScreen(LoadoutOverviewPacket packet) {
        super(Component.literal("武器配置"));
        apply(packet);
    }

    public void apply(LoadoutOverviewPacket packet) {
        selectedIndex = packet.selectedIndex();
        loadouts = packet.loadouts();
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
        graphics.drawString(font, "武器配置", left + 10, top + 8, 0x404040, false);
        String current = "当前：配置 " + (selectedIndex + 1);
        graphics.drawString(font, current, left + WIDTH - 10 - font.width(current),
                top + 8, 0x404040, false);

        int cardsWidth = CARD_WIDTH * 5 + CARD_GAP * 4;
        int startX = left + (WIDTH - cardsWidth) / 2;
        int cardY = top + 36;
        for (int index = 0; index < loadouts.size(); index++) {
            drawConfigCard(graphics, startX + index * (CARD_WIDTH + CARD_GAP), cardY,
                    index, loadouts.get(index));
        }

        int detailsY = top + 108;
        drawInset(graphics, left + 14, detailsY, WIDTH - 28, 64);
        LoadoutSummary selected = selected();
        drawDetailRow(graphics, left + 22, detailsY + 7, "主武器", selected.primary());
        drawDetailRow(graphics, left + 22, detailsY + 27, "副武器", selected.secondary());
        drawDetailRow(graphics, left + 22, detailsY + 47, "投掷物", selected.throwable());

        String hint = "左键应用配置  ·  右键编辑配置";
        graphics.drawCenteredString(font, hint, left + WIDTH / 2,
                top + HEIGHT - 22, 0x555555);
        drawTooltips(graphics, mouseX, mouseY);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void drawConfigCard(GuiGraphics graphics, int x, int y, int index,
                                LoadoutSummary loadout) {
        boolean active = index == selectedIndex;
        graphics.fill(x, y, x + CARD_WIDTH, y + CARD_HEIGHT,
                active ? 0xFF4E7A45 : 0xFF373737);
        graphics.fill(x + 1, y + 1, x + CARD_WIDTH - 1, y + CARD_HEIGHT - 1,
                active ? 0xFFA7C89A : 0xFFB5B5B5);
        graphics.fill(x + 2, y + 2, x + CARD_WIDTH - 2, y + CARD_HEIGHT - 2,
                active ? 0xFFC4D9BB : 0xFFC6C6C6);
        ItemStack icon = loadout.primary().isEmpty()
                ? new ItemStack(Items.CHEST) : loadout.primary();
        graphics.renderItem(icon, x + 16, y + 8);
        graphics.drawCenteredString(font, "配置 " + (index + 1),
                x + CARD_WIDTH / 2, y + 29, 0x404040);
        graphics.drawCenteredString(font, active ? "使用中" : "未应用",
                x + CARD_WIDTH / 2, y + 46, active ? 0x315B2B : 0x707070);
    }

    private void drawDetailRow(GuiGraphics graphics, int x, int y, String label,
                               ItemStack stack) {
        graphics.drawString(font, label, x, y + 4, 0x666666, false);
        if (!stack.isEmpty()) {
            graphics.renderItem(stack, x + 38, y);
            graphics.drawString(font, font.plainSubstrByWidth(
                    stack.getHoverName().getString(), 160), x + 59, y + 4, 0x303030, false);
        } else {
            graphics.drawString(font, "未选择", x + 59, y + 4, 0x8A8A8A, false);
        }
    }

    private void drawTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        int index = hoveredCard(mouseX, mouseY);
        if (index >= 0) {
            graphics.renderComponentTooltip(font, List.of(
                    Component.literal("配置 " + (index + 1)),
                    Component.literal("左键应用"),
                    Component.literal("右键编辑")
            ), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int index = hoveredCard(mouseX, mouseY);
        if (index >= 0 && (button == 0 || button == 1)) {
            playClick();
            if (button == 1) {
                NetworkHandler.CHANNEL.sendToServer(
                        new LoadoutEditRequestPacket(index, 0, 0));
            } else {
                NetworkHandler.CHANNEL.sendToServer(new LoadoutSelectPacket(index));
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int hoveredCard(double mouseX, double mouseY) {
        int cardsWidth = CARD_WIDTH * 5 + CARD_GAP * 4;
        int startX = left + (WIDTH - cardsWidth) / 2;
        int cardY = top + 36;
        for (int index = 0; index < loadouts.size(); index++) {
            int x = startX + index * (CARD_WIDTH + CARD_GAP);
            if (within(mouseX, mouseY, x, cardY, CARD_WIDTH, CARD_HEIGHT)) {
                return index;
            }
        }
        return -1;
    }

    private LoadoutSummary selected() {
        return loadouts.isEmpty() ? new LoadoutSummary(ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY)
                : loadouts.get(Math.max(0, Math.min(selectedIndex, loadouts.size() - 1)));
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

    private static boolean within(double mouseX, double mouseY, int x, int y,
                                  int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager().play(
                SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }
}

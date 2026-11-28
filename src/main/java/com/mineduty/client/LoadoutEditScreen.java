package com.mineduty.client;

import com.mineduty.data.LoadoutSlot;
import com.mineduty.network.LoadoutEditPagePacket;
import com.mineduty.network.LoadoutEditRequestPacket;
import com.mineduty.network.LoadoutSetItemPacket;
import com.mineduty.network.NetworkHandler;
import com.mineduty.network.OpenLoadoutRequestPacket;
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
public final class LoadoutEditScreen extends Screen {
    private static final int WIDTH = 304;
    private static final int HEIGHT = 224;
    private static final int COLUMNS = 8;
    private static final int ROWS = 6;
    private static final int CAPACITY = COLUMNS * ROWS;
    private static final int CONTROL_X = 166;
    private static final int GRID_X = 14;
    private static final int GRID_Y = 38;

    private int loadoutIndex;
    private int slot;
    private int page;
    private int pageCount;
    private List<ItemStack> selected = List.of();
    private List<ItemStack> choices = List.of();
    private int left;
    private int top;

    public LoadoutEditScreen(LoadoutEditPagePacket packet) {
        super(Component.literal("编辑武器配置"));
        apply(packet);
    }

    public int loadoutIndex() {
        return loadoutIndex;
    }

    public int slot() {
        return slot;
    }

    public void apply(LoadoutEditPagePacket packet) {
        loadoutIndex = packet.loadoutIndex();
        slot = packet.slot();
        page = packet.page();
        pageCount = packet.pageCount();
        selected = packet.selected();
        choices = packet.choices();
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
        String title = "配置 " + (loadoutIndex + 1) + "  ·  "
                + LoadoutSlot.values()[slot].displayName();
        graphics.drawString(font, title, left + 10, top + 8, 0x404040, false);
        String pageText = (page + 1) + " / " + pageCount;
        graphics.drawString(font, pageText, left + WIDTH - 10 - font.width(pageText),
                top + 8, 0x555555, false);

        if (choices.isEmpty()) {
            drawInset(graphics, left + GRID_X, top + GRID_Y, 144, 108);
            graphics.drawCenteredString(font, "该分类暂无商品",
                    left + GRID_X + 72, top + 76, 0x777777);
            graphics.drawCenteredString(font, "请将后台商品标签设为 "
                            + LoadoutSlot.values()[slot].displayName(),
                    left + GRID_X + 72, top + 92, 0x777777);
        } else {
            for (int index = 0; index < CAPACITY; index++) {
                int column = index % COLUMNS;
                int row = index / COLUMNS;
                drawSlot(graphics, left + GRID_X + column * 18, top + GRID_Y + row * 18);
                if (index < choices.size()) {
                    int x = left + GRID_X + column * 18 + 1;
                    int y = top + GRID_Y + row * 18 + 1;
                    graphics.renderItem(choices.get(index), x, y);
                    graphics.renderItemDecorations(font, choices.get(index), x, y);
                }
            }
        }

        for (int index = 0; index < LoadoutSlot.values().length; index++) {
            drawControlButton(graphics, left + CONTROL_X, top + GRID_Y + index * 24,
                    LoadoutSlot.values()[index].displayName(), controlIcon(index), index == slot);
        }
        drawControlButton(graphics, left + CONTROL_X, top + GRID_Y + 80,
                "返回列表", new ItemStack(Items.ARROW), false);
        drawSmallButton(graphics, left + CONTROL_X, top + GRID_Y + 110, "上一页", page > 0);
        drawSmallButton(graphics, left + CONTROL_X + 60, top + GRID_Y + 110,
                "下一页", page + 1 < pageCount);

        String hint = "点击物品立即保存 · 右键分类清空";
        graphics.drawCenteredString(font, hint, left + (CONTROL_X - 4) / 2,
                top + HEIGHT - 20, 0x666666);
        drawTooltips(graphics, mouseX, mouseY);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void drawControlButton(GuiGraphics graphics, int x, int y, String label,
                                   ItemStack icon, boolean active) {
        graphics.fill(x, y, x + 124, y + 20, 0xFF373737);
        graphics.fill(x + 1, y + 1, x + 123, y + 19,
                active ? 0xFF4F7A45 : 0xFF8B8B8B);
        graphics.fill(x + 2, y + 2, x + 122, y + 18,
                active ? 0xFFB3D2A8 : 0xFFC6C6C6);
        graphics.renderItem(icon, x + 5, y + 2);
        graphics.drawString(font, font.plainSubstrByWidth(label, 92), x + 26, y + 6,
                active ? 0x203E1A : 0x404040, false);
    }

    private void drawSmallButton(GuiGraphics graphics, int x, int y, String label,
                                 boolean enabled) {
        graphics.fill(x, y, x + 58, y + 20, 0xFF373737);
        graphics.fill(x + 1, y + 1, x + 57, y + 19,
                enabled ? 0xFF8B8B8B : 0xFF9E9E9E);
        graphics.fill(x + 2, y + 2, x + 56, y + 18,
                enabled ? 0xFFC6C6C6 : 0xFFBDBDBD);
        graphics.drawCenteredString(font, label, x + 29, y + 6,
                enabled ? 0x404040 : 0x8A8A8A);
    }

    private void drawTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        int choice = hoveredChoice(mouseX, mouseY);
        if (choice >= 0 && choice < choices.size()) {
            ItemStack stack = choices.get(choice);
            graphics.renderComponentTooltip(font, List.of(
                    stack.getHoverName().copy().withStyle(ChatFormatting.WHITE),
                    Component.literal("点击设为" + LoadoutSlot.values()[slot].displayName())
                            .withStyle(ChatFormatting.GREEN),
                    Component.literal("修改会立即保存").withStyle(ChatFormatting.DARK_GRAY)
            ), mouseX, mouseY);
            return;
        }
        int control = hoveredControl(mouseX, mouseY);
        if (control >= 0 && control < 3) {
            String selectedName = selected.size() > control && !selected.get(control).isEmpty()
                    ? selected.get(control).getHoverName().getString() : "未选择";
            graphics.renderComponentTooltip(font, List.of(
                    LoadoutSlot.values()[control].component(),
                    Component.literal("当前：" + selectedName).withStyle(ChatFormatting.GRAY),
                    Component.literal("左键切换分类，右键清空")
                            .withStyle(ChatFormatting.DARK_GRAY)
            ), mouseX, mouseY);
        } else if (control == 3) {
            graphics.renderTooltip(font, Component.literal("返回配置列表"), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int control = hoveredControl(mouseX, mouseY);
        if (control >= 0 && control < 3) {
            playClick();
            if (button == 1) {
                NetworkHandler.CHANNEL.sendToServer(
                        new LoadoutSetItemPacket(loadoutIndex, control, page, -1));
            } else {
                NetworkHandler.CHANNEL.sendToServer(
                        new LoadoutEditRequestPacket(loadoutIndex, control, 0));
            }
            return true;
        }
        if (control == 3) {
            playClick();
            NetworkHandler.CHANNEL.sendToServer(new OpenLoadoutRequestPacket());
            return true;
        }
        if (within(mouseX, mouseY, left + CONTROL_X, top + GRID_Y + 110, 58, 20)) {
            if (page > 0) {
                playClick();
                NetworkHandler.CHANNEL.sendToServer(
                        new LoadoutEditRequestPacket(loadoutIndex, slot, page - 1));
            }
            return true;
        }
        if (within(mouseX, mouseY, left + CONTROL_X + 60, top + GRID_Y + 110, 58, 20)) {
            if (page + 1 < pageCount) {
                playClick();
                NetworkHandler.CHANNEL.sendToServer(
                        new LoadoutEditRequestPacket(loadoutIndex, slot, page + 1));
            }
            return true;
        }
        int choice = hoveredChoice(mouseX, mouseY);
        if (button == 0 && choice >= 0 && choice < choices.size()) {
            playClick();
            NetworkHandler.CHANNEL.sendToServer(
                    new LoadoutSetItemPacket(loadoutIndex, slot, page, choice));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (delta < 0.0D && page + 1 < pageCount) {
            playClick();
            NetworkHandler.CHANNEL.sendToServer(
                    new LoadoutEditRequestPacket(loadoutIndex, slot, page + 1));
            return true;
        }
        if (delta > 0.0D && page > 0) {
            playClick();
            NetworkHandler.CHANNEL.sendToServer(
                    new LoadoutEditRequestPacket(loadoutIndex, slot, page - 1));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private ItemStack controlIcon(int index) {
        if (selected.size() > index && !selected.get(index).isEmpty()) {
            return selected.get(index);
        }
        return switch (index) {
            case 0 -> new ItemStack(Items.IRON_SWORD);
            case 1 -> new ItemStack(Items.BOW);
            default -> new ItemStack(Items.SNOWBALL);
        };
    }

    private int hoveredChoice(double mouseX, double mouseY) {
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

    private int hoveredControl(double mouseX, double mouseY) {
        for (int index = 0; index < 4; index++) {
            if (within(mouseX, mouseY, left + CONTROL_X, top + GRID_Y + index * 24,
                    124, 20)) {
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

    private static void drawSlot(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + 18, y + 18, 0xFF373737);
        graphics.fill(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);
        graphics.fill(x + 2, y + 2, x + 16, y + 16, 0xFFA9A9A9);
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

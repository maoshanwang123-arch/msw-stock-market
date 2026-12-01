package com.example.stockmarket.client;

import com.example.stockmarket.data.NewsPool;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 平板里的「新闻」应用：每天两条，能往前翻。
 * 只显示标题，不显示任何“这条会让股票涨/跌多少”的提示——那是手册里才写的事。
 */
public class NewsScreen extends Screen {

    private static final int W = 340;
    private static final int H = 260;
    private static final int GOLD = 0xFFE7BC68;
    private static final int TEXT = 0xFFE8EAF0;
    private static final int SUB = 0xFF9AA3AE;
    private static final int MUTE = 0xFF6C7480;
    private static final int SURFACE = 0xFF1B2028;
    private static final int EDGE = 0x22FFFFFF;
    private static final int HAIRLINE = 0x18FFFFFF;

    private final Screen parent;
    private int left;
    private int top;
    /** 往回翻了几页，每页三天。 */
    private int back = 0;

    private final int[] hots = new int[4]; // 0 更早 1 更新 2 返回 3 关闭
    private int hx0, hx1, hx2, hx3;

    public NewsScreen(Screen parent) {
        super(Component.translatable("stockmarket.app.news"));
        this.parent = parent;
    }

    private int day() {
        return StockClientState.snapshot == null ? 0 : Math.max(0, StockClientState.snapshot.day());
    }

    private boolean chinese() {
        String code = Minecraft.getInstance().getLanguageManager().getSelected();
        return code != null && code.startsWith("zh");
    }

    private String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    private String head(int index) {
        return NewsPool.title(index, chinese());
    }

    private void panel(GuiGraphics g, int x, int y, int w, int h, int fill, int edge) {
        g.fill(x, y, x + w, y + h, fill);
        g.fill(x, y, x + w, y + 1, edge);
        g.fill(x, y + h - 1, x + w, y + h, edge);
        g.fill(x, y, x + 1, y + h, edge);
        g.fill(x + w - 1, y, x + w, y + h, edge);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, this.width, this.height, 0xC005070A);
        left = (this.width - W) / 2;
        top = (this.height - H) / 2;
        int x = left;
        int y = top;
        panel(g, x, y, W, H, 0xF206090E, 0x1FFFFFFF);

        int today = day();
        g.drawString(this.font, tr("stockmarket.app.news"), x + 14, y + 10, GOLD, false);
        String dayLine = tr("stockmarket.news.day", today);
        g.drawString(this.font, dayLine, x + W - 14 - this.font.width(dayLine), y + 10, SUB, false);
        g.fill(x + 12, y + 26, x + W - 12, y + 27, HAIRLINE);

        if (today - back < 0) back = Math.max(0, today);

        int startDay = today - back;
        int rows = 6;
        int cardH = 28;
        for (int i = 0; i < rows; i++) {
            int d = startDay - i / 2;
            if (d < 0) break;
            int idx = NewsPool.forDay(d)[i % 2];
            int cy = y + 34 + i * (cardH + 2);
            boolean isToday = d == today;
            g.fill(x + 12, cy, x + W - 12, cy + cardH, isToday ? 0xFF232A33 : SURFACE);
            g.fill(x + 12, cy, x + 13, cy + cardH, isToday ? GOLD : EDGE);
            String tag = tr("stockmarket.news.tag", d);
            g.drawString(this.font, tag, x + 18, cy + 10, isToday ? GOLD : MUTE, false);
            String title = head(idx);
            int room = W - 24 - 18 - 56 - 6;
            g.drawString(this.font, this.font.plainSubstrByWidth(title, room), x + 76, cy + 10,
                    isToday ? TEXT : 0xFFC9CFD8, false);
        }

        // 翻页：一页三天（六条）
        int by = y + 226;
        hx0 = x + 12;
        hx1 = x + 84;
        hx2 = x + 172;
        hx3 = x + 268;
        boolean older = back + 3 <= today;
        boolean newer = back > 0;
        button(g, 9401, hx0, by, 66, 16, tr("stockmarket.news.older"), older, mx, my);
        button(g, 9402, hx1, by, 74, 16, tr("stockmarket.news.newer"), newer, mx, my);
        String page = tr("stockmarket.news.page", (back / 3) + 1, (today / 3) + 1);
        g.drawString(this.font, page, x + W - 14 - this.font.width(page), y + 230, MUTE, false);
        button(g, 9400, hx3, y + 8, 18, 18, "×", true, mx, my);
        g.drawString(this.font, tr("stockmarket.news.footer"), x + 14, y + 246, MUTE, false);
    }

    private void button(GuiGraphics g, int id, int bx, int by, int bw, int bh, String label,
                        boolean enabled, int mx, int my) {
        boolean hover = enabled && mx >= bx && mx <= bx + bw && my >= by && my <= by + bh;
        g.fill(bx, by, bx + bw, by + bh, hover ? 0x33E7BC68 : 0x1BFFFFFF);
        g.fill(bx, by, bx + bw, by + 1, EDGE);
        g.fill(bx, by + bh - 1, bx + bw, by + bh, EDGE);
        int color = !enabled ? MUTE : (hover ? GOLD : SUB);
        g.drawString(this.font, label, bx + (bw - this.font.width(label)) / 2,
                by + (bh - 9) / 2, color, false);
    }

    private boolean inside(int mx, int my, int bx, int by, int bw, int bh) {
        return mx >= bx && mx <= bx + bw && my >= by && my <= by + bh;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x = left;
        int y = top;
        if (inside((int) mx, (int) my, x + 12, y + 226, 66, 16) && back + 3 <= day()) {
            back += 3;
            if (back > day()) back = day();
            return true;
        }
        if (inside((int) mx, (int) my, x + 84, y + 226, 74, 16) && back > 0) {
            back = Math.max(0, back - 3);
            return true;
        }
        if (inside((int) mx, (int) my, x + 268, y + 8, 18, 18)) {
            back(true);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256) { // ESC：回平板桌面
            back(true);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void back(boolean toParent) {
        if (this.minecraft == null) return;
        this.minecraft.setScreen(toParent && parent != null ? parent : null);
    }

    @Override
    public void onClose() {
        back(true);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

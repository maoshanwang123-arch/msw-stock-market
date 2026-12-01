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
    /** 当前六条新闻只在翻页/跨天/切语言时重建，渲染时不再每帧查池子。 */
    private int cachedToday = -1;
    private int cachedBack = -1;
    private boolean cachedZh = false;
    private int rowCount = 0;
    private final int[] rowIdx = new int[6];
    private final int[] rowDay = new int[6];
    private final String[] rowTag = new String[6];
    private final String[] rowTitle = new String[6];

    public NewsScreen(Screen parent) {
        super(Component.translatable("stockmarket.app.news"));
        this.parent = parent;
    }

    /** 能往回翻到的最大天数，永远停在整页（三天）边界。 */
    private int maxBack() {
        return (day() / 3) * 3;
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

    /** 把当前页六条的“日期/池子下标/标签/标题”算好存住，避免每帧重复分配和翻译。 */
    private void ensureRows(int today) {
        boolean zh = chinese();
        if (today == cachedToday && back == cachedBack && zh == cachedZh) return;
        cachedToday = today;
        cachedBack = back;
        cachedZh = zh;
        rowCount = 0;
        int startDay = today - back;
        for (int i = 0; i < 6; i++) {
            int d = startDay - i / 2;
            if (d < 0) break;
            int idx = NewsPool.forDay(d)[i % 2];
            rowIdx[i] = idx;
            rowDay[i] = d;
            rowTag[i] = tr("stockmarket.news.tag", d);
            rowTitle[i] = NewsPool.title(idx, zh);
            rowCount++;
        }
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
        g.drawString(this.font, dayLine, x + W - 36 - this.font.width(dayLine), y + 10, SUB, false);
        g.fill(x + 12, y + 26, x + W - 12, y + 27, HAIRLINE);

        if (back > maxBack()) back = maxBack();

        ensureRows(today);
        int rows = rowCount;
        int cardH = 28;
        int room = W - 24 - 18 - 56 - 6;
        for (int i = 0; i < rows; i++) {
            int d = rowDay[i];
            int cy = y + 34 + i * (cardH + 2);
            boolean isToday = d == today;
            g.fill(x + 12, cy, x + W - 12, cy + cardH, isToday ? 0xFF232A33 : SURFACE);
            g.fill(x + 12, cy, x + 13, cy + cardH, isToday ? GOLD : EDGE);
            g.drawString(this.font, rowTag[i], x + 18, cy + 10, isToday ? GOLD : MUTE, false);
            drawHeadline(g, rowTitle[i], x + 76, cy, room, isToday ? TEXT : 0xFFC9CFD8);
        }

        // 翻页：一页三天（六条）
        int by = y + 226;
        int hx0 = x + 12;
        int hx1 = x + 84;
        int hx3 = x + 306;
        boolean older = back < maxBack();
        boolean newer = back > 0;
        button(g, hx0, by, 66, 16, tr("stockmarket.news.older"), older, mx, my);
        button(g, hx1, by, 74, 16, tr("stockmarket.news.newer"), newer, mx, my);
        String page = tr("stockmarket.news.page", (back / 3) + 1, (maxBack() / 3) + 1);
        g.drawString(this.font, page, x + W - 14 - this.font.width(page), y + 230, MUTE, false);
        button(g, hx3, y + 8, 18, 18, "×", true, mx, my);
        g.drawString(this.font, tr("stockmarket.news.footer"), x + 14, y + 246, MUTE, false);
    }

    /**
     * 标题最多两行：第一行铺满，第二行放剩下的；还放不下才补省略号。
     * 以前只画一行、直接裁掉后半句，看起来像话说了一半。
     */
    private void drawHeadline(GuiGraphics g, String title, int tx, int cy, int room, int color) {
        if (title == null || title.isEmpty()) return;
        String rest = title.trim();
        if (rest.isEmpty()) return;
        if (this.font.width(rest) <= room) {
            g.drawString(this.font, rest, tx, cy + 10, color, false);
            return;
        }
        String line1 = this.font.plainSubstrByWidth(rest, room);
        String tail = rest.substring(line1.length()).trim();
        String line2 = tail;
        if (this.font.width(tail) > room) {
            String dots = "…";
            line2 = this.font.plainSubstrByWidth(tail, Math.max(1, room - this.font.width(dots))) + dots;
        }
        g.drawString(this.font, line1, tx, cy + 5, color, false);
        g.drawString(this.font, line2, tx, cy + 15, color, false);
    }

    private void button(GuiGraphics g, int bx, int by, int bw, int bh, String label,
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
        if (inside((int) mx, (int) my, x + 12, y + 226, 66, 16) && back < maxBack()) {
            back = Math.min(maxBack(), back + 3);
            return true;
        }
        if (inside((int) mx, (int) my, x + 84, y + 226, 74, 16) && back > 0) {
            back = Math.max(0, back - 3);
            return true;
        }
        if (inside((int) mx, (int) my, x + 306, y + 8, 18, 18)) {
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

# Changelog / 更新日志

## 1.3.0 / 0.2.0 — 2026-12-01 (current / 当前发布)

**Re-numbered build, not a rollback / 重新编号，不是回退**

- Stock Market `1.3.0` / `1.3.0+fabric`; MSW Messages & Market `0.2.0` / `0.2.0+fabric`.
- MSW Messages & Market now requires `stockmarket >= 1.3.0` / 猫信依赖 `stockmarket >= 1.3.0`。
- All current features are retained: news pool, guide, loans, chat, emoji, market and tablet apps. Only version labels and build artifacts changed. / 当前功能全部保留：新闻池、手册、贷款、猫信、表情、市场和平板应用；只改了版本号和构建产物。

**UI fixes / 界面修正**

- News headlines wrap to at most two lines: the first fills the row, the second continues, and only extreme lengths get an ellipsis. / 新闻标题最多两行：第一行铺满，第二行接着写，极端长才补省略号。
- Emoji-only chat messages render at 16×16; emoji inside text use 12×12. Group chat and DMs both use this; the picker stays 16×16. / 猫信纯表情消息 16×16，文字里夹的表情 12×12；群聊和私聊同步，表情面板仍 16×16。

## 1.5.0 / 0.3.0 — 2026-12-01

- Added the tablet News app: 2,000 deterministic headlines, two per day, page back three days at a time, with next-day price impact settled at server open. / 新增平板新闻应用：2000 条确定性标题、每天两条、每页往回翻三天，次日开盘结算股价影响。
- The tablet shows headlines and dates only; the ratios and rules live in the Patchouli guide. / 平板只显示标题和日期，比例与规则写在帕秋莉手册里。

## 1.4.0 / 0.3.0 — 2026-12-01

- Added loans with a 1–100 credit score, 10k–1M limit and 0.1%–2% daily interest. / 新增贷款：信用分 1–100、额度 1 万–100 万、日息 0.1%–2%。
- Added MSW Messages & Market credit display, 12 emoji codes, the tablet unread hint, DM jump, and market listing from any backpack slot. / 猫信增加信用分展示、12 个表情短码、平板未读提示、私聊跳转，以及从背包任一格上架。

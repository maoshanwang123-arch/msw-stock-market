# MSW Stock Market / 猫山王的股市

Minecraft 1.21.1 · NeoForge 21.1.268 / Fabric 0.16.14

## Current release / 当前发布

- Stock Market `1.3.0` (NeoForge) / `1.3.0+fabric` (Fabric)
- MSW Messages & Market `0.2.0` / `0.2.0+fabric`

A tablet-based stock market mod: eight tradable stocks (redstone / emerald / nether / end / villager / dragon / MSW Bank / MSW Ltd.), three volatility profiles (STABLE ±12%, BALANCED ±16%, AGGRESSIVE ±22%), K-line charts and a full-server leaderboard on the King Cat Tablet, material exchange at 130% of the sell price, daily bank interest, MSW bank cards (8-digit number + 4-digit PIN, fee 2000, up to 6 cards), three tiers of point tickets and seven decorative cards. Loans with a 1–100 credit score (10k to 1M limit, 0.1%–2% daily) ship in the tablet. Ships with a Patchouli guide (3 categories, 8 entries) and a public API so other mods can add tablet apps.

基于猫王平板的股市模组：八只可交易股票、三档波动档位、平板内 K 线与全服排行、材料双向兑换、银行日结利息、猫山王卡（8 位卡号 + 4 位 PIN）、三档积分票与七档装饰卡，平板内还有贷款应用：信用分 1–100、可借 1 万到 100 万、日息 0.1%–2%。附带 Patchouli 手册与供其他模组接入的对外 API。

## Layout / 目录

- `neoforge/` — NeoForge 1.21.1 工程
- `fabric/` — Fabric 1.21.1 工程（依赖 fabric-api）

Build / 构建：`gradle build`（需 JDK 21）。产物在 `build/libs/`。

## License / 许可

CC BY-NC-SA 4.0 — 允许修改与再分发，必须署名、禁止商用，衍生作品需使用相同协议。详见 `LICENSE`。

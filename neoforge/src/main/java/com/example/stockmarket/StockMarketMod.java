package com.example.stockmarket;

import com.example.stockmarket.block.ModBlocks;
import com.example.stockmarket.data.ModDataComponents;
import com.example.stockmarket.data.PlayerData;
import com.example.stockmarket.data.StockMarketData;
import com.example.stockmarket.item.GuideBook;
import com.example.stockmarket.item.ModItems;
import com.example.stockmarket.item.ModTabs;
import com.example.stockmarket.menu.ModMenus;
import com.example.stockmarket.menu.StockMenu;
import com.example.stockmarket.network.Network;
import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

@Mod(StockMarketMod.MODID)
public class StockMarketMod {
    public static final String MODID = "stockmarket";
    public static final Logger LOGGER = LogUtils.getLogger();

    private static StockMarketData data;
    /** 当前服务器实例：别的模组要走 API 查在线玩家时得用。 */
    private static net.minecraft.server.MinecraftServer server;

    public StockMarketMod(IEventBus modEventBus) {
        ModItems.ITEMS.register(modEventBus);
        ModTabs.TABS.register(modEventBus);
        ModBlocks.BLOCKS.register(modEventBus);
        ModMenus.MENUS.register(modEventBus);
        ModDataComponents.COMPONENTS.register(modEventBus);
    }

    public static StockMarketData data() {
        return data;
    }

    public static net.minecraft.server.MinecraftServer server() {
        return server;
    }

    public static void openScreen(ServerPlayer player) {
        openScreen(player, false);
    }

    /** atm = true 走 ATM 版菜单：只有银行和银行卡两页。 */
    public static void openScreen(ServerPlayer player, boolean atm) {
        player.openMenu(new SimpleMenuProvider(
                (containerId, inv, p) -> new StockMenu(containerId, inv, atm),
                Component.translatable(atm ? "stockmarket.atm.title" : "stockmarket.title")));
        Network.sendSync(player);
    }

    public static void sendSync(ServerPlayer player) {
        Network.sendSync(player);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    @EventBusSubscriber(modid = MODID)
    public static final class ServerEvents {
        @SubscribeEvent
        public static void onServerStarted(ServerStartedEvent event) {
            server = event.getServer();
            data = StockMarketData.loadOrCreate(
                    event.getServer().getWorldPath(LevelResource.ROOT).resolve("stockmarket.json"));
        }

        @SubscribeEvent
        public static void onServerStopping(ServerStoppingEvent event) {
            if (data != null) {
                data.save();
                data = null;
            }
            server = null;
        }

        @SubscribeEvent
        public static void onServerTick(ServerTickEvent.Post event) {
            if (data != null) {
                data.onServerTick(event.getServer());
            }
        }

        @SubscribeEvent
        public static void onRegisterCommands(RegisterCommandsEvent event) {
            event.getDispatcher().register(Commands.literal("stock").executes(ctx -> {
                ServerPlayer player = ctx.getSource().getPlayerOrException();
                openScreen(player);
                return 1;
            }));
        }

        /** 首次进服发一本股市手册；已发过不重复，没装 Patchouli 则在聊天栏提示。 */
        @SubscribeEvent
        public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
            if (!(event.getEntity() instanceof ServerPlayer player) || data == null) {
                return;
            }
            PlayerData pd = data.getOrCreate(player.getUUID());
            ItemStack book = GuideBook.createStack();
            if (book.isEmpty()) {
                // Patchouli 没装或版本不兼容：提醒一次，等装好后再发书
                boolean hasCat = BuiltInRegistries.ITEM
                        .getOptional(ResourceLocation.fromNamespaceAndPath("catmarket", "cat_phone"))
                        .isPresent();
                player.sendSystemMessage(Component.translatable(
                        hasCat ? "stockmarket.guide.need_patchouli.both" : "stockmarket.guide.need_patchouli")
                        .withStyle(ChatFormatting.GOLD));
                return;
            }
            if (pd.gotGuide && pd.guideVer >= 2) {
                return;
            }
            // 老档已经有一本同 id 的旧手册：内容会随新资源更新，不再多发一本
            if (pd.guideVer < 2 && GuideBook.hasBook(player, GuideBook.STOCK_BOOK_ID)) {
                pd.gotGuide = true;
                pd.guideVer = 2;
                data.save();
                return;
            }
            if (!player.getInventory().add(book)) {
                player.drop(book, false);
            }
            pd.gotGuide = true;
            pd.guideVer = 2;
            data.save();
        }
    }
}

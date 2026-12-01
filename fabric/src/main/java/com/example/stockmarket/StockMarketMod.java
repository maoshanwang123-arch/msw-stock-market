package com.example.stockmarket;

import com.example.stockmarket.block.ModBlocks;
import com.example.stockmarket.data.ModDataComponents;
import com.example.stockmarket.data.PlayerData;
import com.example.stockmarket.data.StockMarketData;
import com.example.stockmarket.item.GuideBook;
import com.example.stockmarket.item.ModItems;
import com.example.stockmarket.menu.ModMenus;
import com.example.stockmarket.menu.StockMenu;
import com.example.stockmarket.network.Network;
import com.mojang.logging.LogUtils;
import net.fabricmc.api.ModInitializer;import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;

import java.util.function.Supplier;

/**
 * 股市模组入口（Fabric 版）。注册内容、网络包、服务器生命周期与进服发手册全在这里。
 * 业务逻辑与 NeoForge 版共用同一份代码，只有这层胶水换了实现。
 */
public class StockMarketMod implements ModInitializer {
    public static final String MODID = "stockmarket";
    public static final Logger LOGGER = LogUtils.getLogger();
    /** 本模组的创造模式分类 id，猫山王会往这个分类里追加它的物品。 */
    public static final ResourceLocation CATKING_TAB_ID =
            ResourceLocation.fromNamespaceAndPath(MODID, "catking");

    private static StockMarketData data;
    /** 当前服务器实例：别的模组要走 API 查在线玩家时得用。 */
    private static net.minecraft.server.MinecraftServer server;

    @Override
    public void onInitialize() {
        ModBlocks.register();
        ModItems.register();
        ModDataComponents.register();
        ModMenus.register();
        Network.register();

        // 自己的“猫王”分类：本模组物品都放这里，不再往原版分类塞
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, CATKING_TAB_ID,
                FabricItemGroup.builder()
                        .title(Component.translatable("itemGroup.stockmarket.catking"))
                        .icon(() -> new ItemStack(ModItems.STOCK_TERMINAL.get()))
                        .displayItems((ctx, entries) -> {
                            entries.accept(ModItems.STOCK_TERMINAL.get());
                            entries.accept(ModItems.ATM_ITEM.get());
                            entries.accept(ModItems.MUSANG_CARD.get());
                            for (Supplier<Item> card : ModItems.CARD_ITEMS) {
                                entries.accept(card.get());
                            }
                            for (Supplier<Item> note : ModItems.NOTE_ITEMS) {
                                entries.accept(note.get());
                            }
                        })
                        .build());

        ServerLifecycleEvents.SERVER_STARTED.register(srv -> {
            server = srv;
            data = StockMarketData.loadOrCreate(
                    srv.getWorldPath(LevelResource.ROOT).resolve("stockmarket.json"));
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(srv -> {
            if (data != null) {
                data.save();
                data = null;
            }
            server = null;
        });

        ServerTickEvents.END_SERVER_TICK.register(srv -> {
            if (data != null) {
                data.onServerTick(srv);
            }
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) ->
                dispatcher.register(Commands.literal("stock").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    openScreen(player);
                    return 1;
                })));

        ServerPlayConnectionEvents.JOIN.register((handler, sender, srv) -> onPlayerLogin(handler.getPlayer()));
    }

    /** 首次进服发一本股市手册；已发过不重复，没装 Patchouli 则在聊天栏提示。 */
    private static void onPlayerLogin(ServerPlayer player) {
        if (data == null) {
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
}

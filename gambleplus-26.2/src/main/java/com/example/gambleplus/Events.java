package com.example.gambleplus;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Auctions + giveaways. TRACKING ONLY: reads chat, keeps time, picks winners and tells YOU locally.
 * It never sends chat, drops items, or pays anyone. You do those by hand.
 * Chat patterns are placeholders: edit CHAT / BID to match how DonutSMP formats player chat.
 */
public final class Events {
    private static final Pattern CHAT = Pattern.compile("(\\w{3,16})\\s*[:>»]\\s*(.+)$");
    private static final Pattern BID = Pattern.compile("(?i)^bid\\s+\\$?([\\d.,]+)\\s*([kKmMbB])?\\b");

    // auction
    static boolean auctionOn; static String auctionItem = ""; static long startBid, highBid, auctionEnd; static String highBidder;
    // giveaway
    static boolean giveawayOn; static String keyword = ""; static long giveawayEnd;
    static final Set<String> entrants = new LinkedHashSet<>();

    private static void msg(String s) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.displayClientMessage(Component.literal("§6[Gamble Plus] §f" + s), false);
    }

    public static void onChat(String line) {
        Matcher m = CHAT.matcher(line);
        if (!m.find()) return;
        String name = m.group(1), text = m.group(2).trim();
        if (auctionOn) {
            Matcher b = BID.matcher(text);
            if (b.find()) {
                long amt = ChatParser.parse(b.group(1), b.group(2));
                if (amt > highBid && amt >= startBid) {
                    highBid = amt; highBidder = name;
                    msg("New high bid: §e" + name + " " + Ledger.fmt(amt));
                }
            }
        }
        if (giveawayOn && text.equalsIgnoreCase(keyword) && entrants.add(name)) {
            msg(name + " entered (" + entrants.size() + " total)");
        }
    }

    public static void onTick(ClientTickEvent.Post e) {
        long now = System.currentTimeMillis();
        if (auctionOn && now >= auctionEnd) endAuction();
        if (giveawayOn && now >= giveawayEnd) draw();
    }

    static void endAuction() {
        auctionOn = false;
        if (highBidder == null) msg("Auction for " + auctionItem + " ended with no bids.");
        else msg("SOLD: " + auctionItem + " to §e" + highBidder + "§f for §a" + Ledger.fmt(highBid)
            + "§f. Wait for their /pay, then hand over the item yourself.");
    }

    static void draw() {
        giveawayOn = false;
        if (entrants.isEmpty()) { msg("Giveaway ended with no entries."); return; }
        List<String> l = new ArrayList<>(entrants);
        msg("Giveaway winner: §a" + l.get(new Random().nextInt(l.size())) + "§f (of " + l.size() + " entries)");
    }

    public static void render(GuiGraphics g, Minecraft mc) {
        long now = System.currentTimeMillis();
        int x = 6, y = 56;
        if (auctionOn) {
            g.drawString(mc.font, "Auction: " + auctionItem + " (" + Math.max(0, (auctionEnd - now) / 1000) + "s)", x, y, 0xFFAA00, true);
            g.drawString(mc.font, highBidder == null ? "No bids (min " + Ledger.fmt(startBid) + ")"
                : "High: " + highBidder + " " + Ledger.fmt(highBid), x, y + 11, 0xFFFFFF, true);
            y += 24;
        }
        if (giveawayOn) {
            g.drawString(mc.font, "Giveaway: type '" + keyword + "' (" + Math.max(0, (giveawayEnd - now) / 1000)
                + "s, " + entrants.size() + " in)", x, y, 0x55FFFF, true);
        }
        int n = TwitchChat.LINES.size();
        int ty = g.guiHeight() - 30 - n * 10;
        for (String s : TwitchChat.LINES) {
            g.drawString(mc.font, mc.font.plainSubstrByWidth(s, 260), x, ty, 0xFFFFFF, true);
            ty += 10;
        }
    }

    private static int reply(CommandSourceStack s, String t) {
        s.sendSuccess(() -> Component.literal(t), false);
        return Command.SINGLE_SUCCESS;
    }

    public static void registerCommands(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("gp")
            .then(Commands.literal("auction")
                .then(Commands.literal("start")
                    .then(Commands.argument("seconds", IntegerArgumentType.integer(5, 3600))
                    .then(Commands.argument("startbid", LongArgumentType.longArg(0))
                    .then(Commands.argument("item", StringArgumentType.greedyString()).executes(c -> {
                        auctionItem = StringArgumentType.getString(c, "item");
                        startBid = LongArgumentType.getLong(c, "startbid");
                        auctionEnd = System.currentTimeMillis() + IntegerArgumentType.getInteger(c, "seconds") * 1000L;
                        highBid = 0; highBidder = null; auctionOn = true;
                        return reply(c.getSource(), "Auction started for " + auctionItem + ". Announce it in chat yourself; bids are read from chat as 'bid 5k'.");
                    })))))
                .then(Commands.literal("end").executes(c -> { if (auctionOn) endAuction(); return Command.SINGLE_SUCCESS; }))
                .then(Commands.literal("cancel").executes(c -> { auctionOn = false; return reply(c.getSource(), "Auction cancelled."); })))
            .then(Commands.literal("giveaway")
                .then(Commands.literal("start")
                    .then(Commands.argument("seconds", IntegerArgumentType.integer(5, 3600))
                    .then(Commands.argument("keyword", StringArgumentType.word()).executes(c -> {
                        keyword = StringArgumentType.getString(c, "keyword");
                        giveawayEnd = System.currentTimeMillis() + IntegerArgumentType.getInteger(c, "seconds") * 1000L;
                        entrants.clear(); giveawayOn = true;
                        return reply(c.getSource(), "Giveaway started. Players enter by typing '" + keyword + "' in chat.");
                    }))))
                .then(Commands.literal("draw").executes(c -> { if (giveawayOn) draw(); return Command.SINGLE_SUCCESS; }))
                .then(Commands.literal("cancel").executes(c -> { giveawayOn = false; return reply(c.getSource(), "Giveaway cancelled."); })))
            .then(Commands.literal("twitch")
                .then(Commands.literal("off").executes(c -> { TwitchChat.stop(); return reply(c.getSource(), "Twitch chat off."); }))
                .then(Commands.argument("channel", StringArgumentType.word()).executes(c -> {
                    TwitchChat.start(StringArgumentType.getString(c, "channel"));
                    return reply(c.getSource(), "Connecting to Twitch chat...");
                }))));
    }
}

package com.example.gambleplus;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Auctions + giveaways. TRACKING ONLY: reads chat/payments, keeps time, picks winners and tells YOU locally.
 * It never sends chat, drops items, or pays anyone. You do those by hand.
 * Chat patterns are placeholders: edit CHAT / BID and ChatParser.RECEIVED to match server chat.
 */
public final class Events {
    private static final Pattern CHAT = Pattern.compile("(\\w{3,16})\\s*[:>»]\\s*(.+)$");
    private static final Pattern BID = Pattern.compile("(?i)^bid\\s+\\$?((?:\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.\\d+)?|\\.\\d+)\\s*([kKmMbB])?\\b");
    private static final long PAYMENT_GRACE_MS = 30_000L;

    // auction
    static boolean auctionOn; static String auctionItem = ""; static long startBid, highBid, auctionStart, auctionEnd; static String highBidder;
    static boolean highBidPaid;
    // giveaway
    static boolean giveawayOn; static String keyword = ""; static long giveawayStart, giveawayEnd;
    static final Set<String> entrants = new LinkedHashSet<>();

    private static void msg(String s) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§6[Gamble Plus] §f" + s));
    }

    public static void onChat(String line) {
        Matcher m = CHAT.matcher(line);
        if (!m.find()) return;
        String name = m.group(1), text = m.group(2).trim();
        if (auctionOn && System.currentTimeMillis() < auctionEnd) {
            Matcher b = BID.matcher(text);
            if (b.find()) {
                long amt = ChatParser.parse(b.group(1), b.group(2));
                recordBid(name, amt, false);
            }
        }
        if (giveawayOn && text.equalsIgnoreCase(keyword) && entrants.add(name)) {
            msg(name + " entered (" + entrants.size() + " total)");
        }
    }

    public static void onIncomingPayment(String player, long amount) {
        if (auctionOn && System.currentTimeMillis() < auctionEnd + PAYMENT_GRACE_MS) recordBid(player, amount, true);
    }

    private static void recordBid(String player, long amount, boolean paid) {
        if (amount < startBid) {
            if (paid) msg("Payment from §e" + player + "§f received, but " + Ledger.fmt(amount)
                + " is below this auction's minimum bid of " + Ledger.fmt(startBid) + ".");
            return;
        }
        if (amount == highBid) {
            if (paid && player.equalsIgnoreCase(highBidder)) {
                highBidPaid = true;
                msg("Payment confirmed for high bid: §e" + player + " " + Ledger.fmt(amount));
            }
            return;
        }
        if (amount < highBid) return;
        highBid = amount;
        highBidder = player;
        highBidPaid = paid;
        msg((paid ? "Payment bid received: " : "New high bid: ") + "§e" + player + " " + Ledger.fmt(amount));
    }

    public static void onTick(ClientTickEvent.Post e) {
        long now = System.currentTimeMillis();
        if (auctionOn && now >= auctionEnd + PAYMENT_GRACE_MS) endAuction();
        if (giveawayOn && now >= giveawayEnd) draw();
    }

    static void endAuction() {
        auctionOn = false;
        if (highBidder == null) msg("Auction for " + auctionItem + " ended with no bids.");
        else if (highBidPaid) msg("SOLD: " + auctionItem + " to §e" + highBidder + "§f for §a"
            + Ledger.fmt(highBid) + "§f (payment received). Hand over the item yourself.");
        else msg("Highest bid for " + auctionItem + ": §e" + highBidder + "§f at §a" + Ledger.fmt(highBid)
            + "§f. Confirm payment, then hand over the item yourself.");
    }

    static void draw() {
        giveawayOn = false;
        if (entrants.isEmpty()) { msg("Giveaway ended with no entries."); return; }
        List<String> l = new ArrayList<>(entrants);
        msg("Giveaway winner: §a" + l.get(new Random().nextInt(l.size())) + "§f (of " + l.size() + " entries)");
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc, int top, int xOffset, float opacity) {
        long now = System.currentTimeMillis();
        int x = 8 + xOffset, y = top;
        int width = Math.min(230, Math.max(100, g.guiWidth() - 16));
        if (auctionOn) {
            boolean paymentWindow = now >= auctionEnd;
            long displayEnd = paymentWindow ? auctionEnd + PAYMENT_GRACE_MS : auctionEnd;
            long secondsLeft = Math.max(0, (displayEnd - now + 999) / 1000);
            float pulse = (float) (0.5 + 0.5 * Math.sin(now / 180.0));
            int cardHeight = 58;
            g.fill(x, y, x + width, y + cardHeight, GamblePlus.withOpacity(0xD9101722, opacity));
            g.fill(x, y, x + width, y + 2, GamblePlus.withOpacity(0xFFFFA83D, opacity));
            g.fill(x, y + 2, x + 3, y + cardHeight, GamblePlus.withOpacity(0xFFFFA83D, opacity));
            g.fill(x + 10, y + 7, x + 15 + Math.round(5 * pulse), y + 12,
                    GamblePlus.withOpacity(0xFFFFA83D, opacity));
            g.text(mc.font, paymentWindow ? "PAYMENT WINDOW" : "LIVE AUCTION", x + 19, y + 7,
                    GamblePlus.withOpacity(0xFFFFB45C, opacity), true);
            g.text(mc.font, secondsLeft + "s", x + width - 36, y + 7, GamblePlus.withOpacity(0xFFFFE6C7, opacity), true);
            g.text(mc.font, mc.font.plainSubstrByWidth(auctionItem, width - 20), x + 10, y + 20, GamblePlus.withOpacity(0xFFFFFFFF, opacity), true);
            String bidLine = paymentWindow
                    ? (highBidder == null ? "Bidding closed · waiting for payment" : highBidder + " leads · " + Ledger.fmt(highBid))
                    : (highBidder == null ? "Waiting for bids · min " + Ledger.fmt(startBid) : highBidder + " leads · " + Ledger.fmt(highBid));
            g.text(mc.font, mc.font.plainSubstrByWidth(bidLine, width - 20), x + 10, y + 34, GamblePlus.withOpacity(0xFFE2E8F0, opacity), true);
            drawTimerBar(g, x + 10, y + 49, width - 20, auctionStart, displayEnd, now, 0xFFFFA83D, opacity);
            y += cardHeight + 6;
        }
        if (giveawayOn) {
            long secondsLeft = Math.max(0, (giveawayEnd - now) / 1000);
            float pulse = (float) (0.5 + 0.5 * Math.sin(now / 220.0));
            int cardHeight = 58;
            g.fill(x, y, x + width, y + cardHeight, GamblePlus.withOpacity(0xD9101722, opacity));
            g.fill(x, y, x + width, y + 2, GamblePlus.withOpacity(0xFF46D9CF, opacity));
            g.fill(x, y + 2, x + 3, y + cardHeight, GamblePlus.withOpacity(0xFF46D9CF, opacity));
            g.fill(x + 10, y + 7, x + 15 + Math.round(5 * pulse), y + 12,
                    GamblePlus.withOpacity(0xFF46D9CF, opacity));
            g.text(mc.font, "GIVEAWAY", x + 19, y + 7, GamblePlus.withOpacity(0xFF65E6D8, opacity), true);
            g.text(mc.font, secondsLeft + "s", x + width - 36, y + 7, GamblePlus.withOpacity(0xFFC9FFFA, opacity), true);
            g.text(mc.font, "Type " + keyword + " to enter", x + 10, y + 20, GamblePlus.withOpacity(0xFFFFFFFF, opacity), true);
            g.text(mc.font, entrants.size() + (entrants.size() == 1 ? " entry" : " entries"),
                    x + 10, y + 34, GamblePlus.withOpacity(0xFFE2E8F0, opacity), true);
            drawTimerBar(g, x + 10, y + 49, width - 20, giveawayStart, giveawayEnd, now, 0xFF46D9CF, opacity);
            y += cardHeight + 6;
        }
        int n = TwitchChat.LINES.size();
        if (n > 0) {
            int chatHeight = n * 10 + 20;
            int ty = g.guiHeight() - chatHeight - 8;
            g.fill(x, ty, x + width, ty + chatHeight, GamblePlus.withOpacity(0xC9101722, opacity));
            g.fill(x, ty, x + width, ty + 2, GamblePlus.withOpacity(0xFFB36BFF, opacity));
            g.text(mc.font, "TWITCH CHAT", x + 9, ty + 6, GamblePlus.withOpacity(0xFFD8B4FE, opacity), true);
            ty += 18;
            for (String s : TwitchChat.LINES) {
                g.text(mc.font, mc.font.plainSubstrByWidth(s, width - 18), x + 9, ty,
                        GamblePlus.withOpacity(0xFFFFFFFF, opacity), true);
                ty += 10;
            }
        }
    }

    private static void drawTimerBar(GuiGraphicsExtractor g, int x, int y, int width,
                                     long start, long end, long now, int color, float opacity) {
        long duration = Math.max(1, end - start);
        float remaining = Math.max(0, Math.min(1, (end - now) / (float) duration));
        g.fill(x, y, x + width, y + 3, GamblePlus.withOpacity(0xFF344151, opacity));
        g.fill(x, y, x + Math.round(width * remaining), y + 3, GamblePlus.withOpacity(color, opacity));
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
                        auctionStart = System.currentTimeMillis();
                        auctionEnd = auctionStart + IntegerArgumentType.getInteger(c, "seconds") * 1000L;
                        highBid = 0; highBidder = null; highBidPaid = false; auctionOn = true;
                        return reply(c.getSource(), "Auction started for " + auctionItem
                            + ". Incoming /pay counts during bidding and for 30 seconds after the timer; chat bids stop at zero. Announce it yourself.");
                    })))))
                .then(Commands.literal("end").executes(c -> { if (auctionOn) endAuction(); return Command.SINGLE_SUCCESS; }))
                .then(Commands.literal("cancel").executes(c -> { auctionOn = false; return reply(c.getSource(), "Auction cancelled."); })))
            .then(Commands.literal("giveaway")
                .then(Commands.literal("start")
                    .then(Commands.argument("seconds", IntegerArgumentType.integer(5, 3600))
                    .then(Commands.argument("keyword", StringArgumentType.word()).executes(c -> {
                        keyword = StringArgumentType.getString(c, "keyword");
                        giveawayStart = System.currentTimeMillis();
                        giveawayEnd = giveawayStart + IntegerArgumentType.getInteger(c, "seconds") * 1000L;
                        entrants.clear(); giveawayOn = true;
                        return reply(c.getSource(), "Giveaway started. Players enter by typing '" + keyword + "' in chat.");
                    }))))
                .then(Commands.literal("draw").executes(c -> { if (giveawayOn) draw(); return Command.SINGLE_SUCCESS; }))
                .then(Commands.literal("cancel").executes(c -> { giveawayOn = false; return reply(c.getSource(), "Giveaway cancelled."); })))
            .then(Commands.literal("twitch")
                .then(Commands.literal("off").executes(c -> { TwitchChat.stop(); return reply(c.getSource(), "Twitch chat off."); }))
                .then(Commands.literal("status").executes(c -> reply(c.getSource(), "Twitch chat: " + TwitchChat.status())))
                .then(Commands.argument("channel", StringArgumentType.word()).executes(c -> {
                    TwitchChat.start(StringArgumentType.getString(c, "channel"));
                    return reply(c.getSource(), "Connecting to Twitch chat. Check /gp twitch status for the connection result.");
                }))));
    }
}

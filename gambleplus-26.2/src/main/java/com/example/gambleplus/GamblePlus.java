package com.example.gambleplus;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientChatEvent;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = GamblePlus.MOD_ID, dist = Dist.CLIENT)
public class GamblePlus {
    public static final String MOD_ID = "gambleplus";
    public static final Ledger LEDGER = Ledger.load();
    private static boolean hudVisible = true;
    private static String pendingCommand = null; // /pay waiting for confirmation
    private static boolean bypass = false;

    public GamblePlus(IEventBus modBus) {
        modBus.addListener(this::registerLayers);
        NeoForge.EVENT_BUS.addListener(this::onChat);
        NeoForge.EVENT_BUS.addListener(this::onSend);
        NeoForge.EVENT_BUS.addListener(this::onCommands);
        NeoForge.EVENT_BUS.addListener(Events::onTick);
    }

    private void onChat(ClientChatReceivedEvent e) {
        String line = e.getMessage().getString();
        ChatParser.handleChat(line, LEDGER);
        Events.onChat(line);
    }

    /** Intercepts large /pay commands and asks for confirmation. */
    private void onSend(ClientChatEvent e) {
        if (bypass) return;
        Object[] pay = ChatParser.parsePayCommand(e.getMessage());
        if (pay == null) return;
        long amount = (Long) pay[1];
        if (amount >= LEDGER.confirmThreshold) {
            e.setCanceled(true);
            pendingCommand = e.getMessage().replaceFirst("^/", "");
            msg("§6[Gamble Plus] §fConfirm paying §e" + pay[0] + " " + Ledger.fmt(amount)
                + "§f? Type §a/gp yes§f or §c/gp no");
        }
    }

    private void registerLayers(RegisterGuiLayersEvent e) {
        e.registerAboveAll(ResourceLocation.fromNamespaceAndPath(MOD_ID, "hud"), GamblePlus::renderHud);
    }

    private static void renderHud(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (!hudVisible || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) return;
        Ledger l = LEDGER;
        int x = 6, y = 6;
        long mins = (System.currentTimeMillis() - l.sessionStart) / 60000;
        g.drawString(mc.font, "Gamble Plus (" + mins + "m)", x, y, 0xFFD700, true);
        g.drawString(mc.font, "Session: " + Ledger.fmt(l.sessionNet()), x, y + 11, l.sessionNet() >= 0 ? 0x55FF55 : 0xFF5555, true);
        g.drawString(mc.font, "In " + Ledger.fmt(l.sessionIn) + " / Out " + Ledger.fmt(l.sessionOut), x, y + 22, 0xFFFFFF, true);
        g.drawString(mc.font, "Rakeback: " + Ledger.fmt(l.rakebackOwed()), x, y + 33, 0x55FFFF, true);
        Events.render(g, mc);
    }

    private static void msg(String s) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.displayClientMessage(Component.literal(s), false);
    }

    private static int reply(CommandSourceStack src, String s) {
        src.sendSuccess(() -> Component.literal(s), false);
        return Command.SINGLE_SUCCESS;
    }

    private void onCommands(RegisterClientCommandsEvent e) {
        Ledger l = LEDGER;
        Events.registerCommands(e.getDispatcher());
        e.getDispatcher().register(Commands.literal("gp")
            .then(Commands.literal("stats").executes(c -> reply(c.getSource(), String.format(
                "Session %s (in %s / out %s) | Lifetime %s | Rakeback owed %s",
                Ledger.fmt(l.sessionNet()), Ledger.fmt(l.sessionIn), Ledger.fmt(l.sessionOut),
                Ledger.fmt(l.totalNet()), Ledger.fmt(l.rakebackOwed())))))
            .then(Commands.literal("session").executes(c -> { l.newSession(); return reply(c.getSource(), "New session started."); }))
            .then(Commands.literal("reset").executes(c -> { l.resetAll(); return reply(c.getSource(), "All stats reset."); }))
            .then(Commands.literal("hud").executes(c -> { hudVisible = !hudVisible; return reply(c.getSource(), "HUD " + (hudVisible ? "on" : "off")); }))
            .then(Commands.literal("limit").then(Commands.argument("amount", LongArgumentType.longArg(0)).executes(c -> {
                l.confirmThreshold = LongArgumentType.getLong(c, "amount"); l.save();
                return reply(c.getSource(), "Confirm /pay at or above " + Ledger.fmt(l.confirmThreshold));
            })))
            .then(Commands.literal("rakeback")
                .then(Commands.argument("percent", DoubleArgumentType.doubleArg(0, 100)).executes(c -> {
                    l.rakebackPct = DoubleArgumentType.getDouble(c, "percent"); l.save();
                    return reply(c.getSource(), "Default rakeback " + l.rakebackPct + "%");
                }).then(Commands.argument("player", StringArgumentType.word()).executes(c -> {
                    String p = StringArgumentType.getString(c, "player").toLowerCase();
                    l.rakebackOverride.put(p, DoubleArgumentType.getDouble(c, "percent")); l.save();
                    return reply(c.getSource(), "Rakeback for " + p + " set.");
                }))))
            .then(Commands.literal("yes").executes(c -> {
                if (pendingCommand == null) return reply(c.getSource(), "Nothing to confirm.");
                String cmd = pendingCommand; pendingCommand = null;
                bypass = true;
                try { Minecraft.getInstance().player.connection.sendCommand(cmd); } finally { bypass = false; }
                return Command.SINGLE_SUCCESS;
            }))
            .then(Commands.literal("no").executes(c -> { pendingCommand = null; return reply(c.getSource(), "Cancelled."); })));
    }
}

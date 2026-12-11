package com.example.gambleplus;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Persistent record of /pay traffic, sessions and rakeback. */
public class Ledger {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("gambleplus-neoforge.json");

    public long totalIn, totalOut;                 // lifetime
    public long sessionIn, sessionOut;             // current session
    public long sessionStart = System.currentTimeMillis();
    public long confirmThreshold = 1_000_000L;     // /pay >= this needs /gp yes
    public double rakebackPct = 0;                 // default % of what you SENT
    public Map<String, Double> rakebackOverride = new HashMap<>();
    public Map<String, long[]> players = new HashMap<>(); // name -> {received, sent}

    public static Ledger load() {
        try {
            if (Files.exists(FILE)) {
                Ledger l = GSON.fromJson(Files.readString(FILE), Ledger.class);
                if (l != null) return l;
            }
        } catch (Exception ignored) {}
        return new Ledger();
    }

    public void save() {
        try { Files.writeString(FILE, GSON.toJson(this)); } catch (IOException ignored) {}
    }

    public void received(String player, long amt) {
        totalIn += amt; sessionIn += amt;
        players.computeIfAbsent(player.toLowerCase(), k -> new long[2])[0] += amt;
        save();
    }

    public void sent(String player, long amt) {
        totalOut += amt; sessionOut += amt;
        players.computeIfAbsent(player.toLowerCase(), k -> new long[2])[1] += amt;
        save();
    }

    public long sessionNet() { return sessionIn - sessionOut; }
    public long totalNet() { return totalIn - totalOut; }

    /** Rakeback you are owed: pct of what you sent to each player. */
    public long rakebackOwed() {
        double sum = 0;
        for (Map.Entry<String, long[]> e : players.entrySet()) {
            double pct = rakebackOverride.getOrDefault(e.getKey(), rakebackPct);
            sum += e.getValue()[1] * pct / 100.0;
        }
        return (long) sum;
    }

    public void newSession() { sessionIn = sessionOut = 0; sessionStart = System.currentTimeMillis(); save(); }

    public void resetAll() {
        totalIn = totalOut = sessionIn = sessionOut = 0;
        players.clear(); sessionStart = System.currentTimeMillis(); save();
    }

    public static String fmt(long v) {
        long a = Math.abs(v);
        String s;
        if (a >= 1_000_000_000L) s = String.format("%.2fB", a / 1e9);
        else if (a >= 1_000_000L) s = String.format("%.2fM", a / 1e6);
        else if (a >= 1_000L) s = String.format("%.1fK", a / 1e3);
        else s = Long.toString(a);
        return (v < 0 ? "-$" : "$") + s;
    }
}

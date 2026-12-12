package com.example.gambleplus;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Persistent record of /pay traffic and sessions. */
public class Ledger {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("gambleplus-neoforge.json");

    public long totalIn, totalOut;                 // lifetime
    public long sessionIn, sessionOut;             // current session
    public long sessionStart = System.currentTimeMillis();
    public long confirmThreshold = 1_000_000L;     // /pay >= this needs /gp yes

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

    public void received(long amt) {
        totalIn += amt; sessionIn += amt;
        save();
    }

    public void sent(long amt) {
        totalOut += amt; sessionOut += amt;
        save();
    }

    public long sessionNet() { return sessionIn - sessionOut; }
    public long totalNet() { return totalIn - totalOut; }

    public void newSession() { sessionIn = sessionOut = 0; sessionStart = System.currentTimeMillis(); save(); }

    public void resetAll() {
        totalIn = totalOut = sessionIn = sessionOut = 0;
        sessionStart = System.currentTimeMillis(); save();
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

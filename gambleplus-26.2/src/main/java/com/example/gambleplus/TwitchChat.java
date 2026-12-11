package com.example.gambleplus;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.*;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Deque;
import java.util.concurrent.ConcurrentLinkedDeque;

/** Read-only anonymous Twitch chat (no login/token). Lines show up on the HUD. */
public final class TwitchChat {
    public static final Deque<String> LINES = new ConcurrentLinkedDeque<>();
    private static volatile boolean running;
    private static volatile Thread thread;

    public static void start(String channel) {
        stop();
        running = true;
        String ch = channel.toLowerCase().replace("#", "");
        thread = new Thread(() -> run(ch), "gambleplus-twitch");
        thread.setDaemon(true);
        thread.start();
    }

    public static void stop() {
        running = false;
        LINES.clear();
    }

    public static boolean isRunning() { return running; }

    private static void push(String s) {
        LINES.addLast(s);
        while (LINES.size() > 6) LINES.pollFirst();
    }

    private static void run(String ch) {
        try (SSLSocket sock = (SSLSocket) SSLSocketFactory.getDefault().createSocket("irc.chat.twitch.tv", 6697)) {
            sock.setSoTimeout(3000);
            BufferedReader in = new BufferedReader(new InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
            Writer out = new OutputStreamWriter(sock.getOutputStream(), StandardCharsets.UTF_8);
            out.write("PASS SCHMOOPIIE\r\nNICK justinfan" + (10000 + (int) (Math.random() * 80000))
                + "\r\nJOIN #" + ch + "\r\n");
            out.flush();
            push("§7Connected to #" + ch);
            while (running) {
                String line;
                try { line = in.readLine(); } catch (SocketTimeoutException t) { continue; }
                if (line == null) break;
                if (line.startsWith("PING")) { out.write("PONG :tmi.twitch.tv\r\n"); out.flush(); continue; }
                int p = line.indexOf(" PRIVMSG ");
                if (p > 0 && line.startsWith(":")) {
                    int bang = line.indexOf('!');
                    int colon = line.indexOf(" :", p);
                    if (bang > 0 && colon > 0) push("§d" + line.substring(1, bang) + "§f: " + line.substring(colon + 2));
                }
            }
        } catch (Exception e) {
            push("§cTwitch chat disconnected: " + e.getClass().getSimpleName());
        }
        running = false;
    }
}

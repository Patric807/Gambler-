package com.example.gambleplus;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.*;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Deque;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.ConcurrentLinkedDeque;

/** Read-only anonymous Twitch chat (no login/token). Lines show up on the HUD. */
public final class TwitchChat {
    public static final Deque<String> LINES = new ConcurrentLinkedDeque<>();
    private static final AtomicLong connectionIds = new AtomicLong();
    private static volatile boolean running;
    private static volatile Thread thread;
    private static volatile SSLSocket socket;
    private static volatile String status = "Off";

    public static void start(String channel) {
        stop();
        String ch = channel.toLowerCase().replace("#", "");
        long id = connectionIds.incrementAndGet();
        running = true;
        status = "Connecting to #" + ch + "...";
        push("§7Connecting to #" + ch + "...");
        thread = new Thread(() -> run(ch, id), "gambleplus-twitch");
        thread.setDaemon(true);
        thread.start();
    }

    public static void stop() {
        running = false;
        connectionIds.incrementAndGet();
        SSLSocket currentSocket = socket;
        socket = null;
        if (currentSocket != null) {
            try { currentSocket.close(); } catch (IOException e) { status = "Stopped (socket close failed)"; }
        }
        thread = null;
        status = "Off";
        LINES.clear();
    }

    public static boolean isRunning() { return running; }
    public static String status() { return status; }

    private static void push(String s) {
        LINES.addLast(s);
        while (LINES.size() > 6) LINES.pollFirst();
    }

    private static void run(String ch, long id) {
        try (SSLSocket sock = (SSLSocket) SSLSocketFactory.getDefault().createSocket("irc.chat.twitch.tv", 6697)) {
            if (id != connectionIds.get()) return;
            socket = sock;
            sock.setSoTimeout(3000);
            BufferedReader in = new BufferedReader(new InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
            Writer out = new OutputStreamWriter(sock.getOutputStream(), StandardCharsets.UTF_8);
            out.write("PASS SCHMOOPIIE\r\nNICK justinfan" + (10000 + (int) (Math.random() * 80000))
                + "\r\nJOIN #" + ch + "\r\n");
            out.flush();
            long connectDeadline = System.nanoTime() + 15_000_000_000L;
            while (running && id == connectionIds.get()) {
                String line;
                try {
                    line = in.readLine();
                } catch (SocketTimeoutException t) {
                    if (!status.startsWith("Connected") && System.nanoTime() >= connectDeadline) {
                        status = "No response from Twitch; check network/firewall";
                        push("§cTwitch: " + status);
                        return;
                    }
                    continue;
                }
                if (line == null) {
                    if (id == connectionIds.get()) {
                        status = "Disconnected by Twitch";
                        push("§cTwitch: " + status);
                    }
                    break;
                }
                if (line.startsWith("PING")) { out.write("PONG :tmi.twitch.tv\r\n"); out.flush(); continue; }
                if (line.contains(" 001 ")) {
                    status = "IRC connected; joining #" + ch;
                }
                if (line.contains(" 366 ")) {
                    status = "Connected to #" + ch;
                    push("§7Connected to #" + ch);
                }
                if (line.contains(" NOTICE ")) {
                    String notice = line.substring(line.indexOf(" NOTICE ") + 8);
                    status = "Twitch rejected the connection";
                    push("§cTwitch: " + notice);
                }
                int p = line.indexOf(" PRIVMSG ");
                if (p > 0 && line.startsWith(":")) {
                    int bang = line.indexOf('!');
                    int colon = line.indexOf(" :", p);
                    if (bang > 0 && colon > 0) {
                        status = "Connected to #" + ch;
                        push("§d" + line.substring(1, bang) + "§f: " + line.substring(colon + 2));
                    }
                }
            }
        } catch (Exception e) {
            if (id == connectionIds.get()) {
                status = "Connection failed: " + e.getClass().getSimpleName();
                push("§cTwitch " + status);
            }
        } finally {
            if (id == connectionIds.get()) {
                running = false;
                socket = null;
                thread = null;
            }
        }
    }
}

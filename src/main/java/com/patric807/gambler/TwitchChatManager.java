package com.patric807.gambler;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

public final class TwitchChatManager {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final AtomicReference<Thread> thread = new AtomicReference<>();
    private volatile BufferedWriter writer;
    private volatile boolean running;
    private volatile String auctionPrize = "";
    private volatile long auctionMinimum = 1;
    private volatile String giveawayPrize = "";
    private final Map<String, Long> bids = Collections.synchronizedMap(new LinkedHashMap<>());
    private final Set<String> entrants = ConcurrentHashMap.newKeySet();

    public synchronized void connect() {
        if (running) {
            return;
        }
        running = true;
        Thread worker = new Thread(this::runConnection, "Gambler-Twitch-IRC");
        worker.setDaemon(true);
        thread.set(worker);
        worker.start();
    }

    public synchronized void disconnect() {
        running = false;
        BufferedWriter currentWriter = writer;
        writer = null;
        if (currentWriter != null) {
            try {
                currentWriter.close();
            } catch (IOException ignored) {
            }
        }
        Thread currentThread = thread.get();
        if (currentThread != null) {
            currentThread.interrupt();
        }
        announce("Disconnected from Twitch chat.");
    }

    public boolean isConnected() {
        return running;
    }

    public void startAuction(String prize, long minimum) {
        bids.clear();
        auctionPrize = prize;
        auctionMinimum = Math.max(minimum, GamblerConfig.AUCTION_MINIMUM_BID.get());
        announce("Auction started: " + prize + " — minimum bid " + auctionMinimum);
    }

    public void closeAuction() {
        Map.Entry<String, Long> winner = null;
        synchronized (bids) {
            for (Map.Entry<String, Long> bid : bids.entrySet()) {
                if (winner == null || bid.getValue() > winner.getValue()) {
                    winner = bid;
                }
            }
        }
        if (winner == null) {
            announce("Auction ended with no bids.");
            auctionPrize = "";
            return;
        }
        finishWinner(winner.getKey(), auctionPrize, String.valueOf(winner.getValue()));
        auctionPrize = "";
        bids.clear();
    }

    public void startGiveaway(String prize) {
        entrants.clear();
        giveawayPrize = prize;
        announce("Giveaway started: " + prize + " — Twitch users enter with !enter");
    }

    public void closeGiveaway() {
        if (entrants.isEmpty()) {
            announce("Giveaway ended with no entrants.");
            giveawayPrize = "";
            return;
        }
        String[] names = entrants.toArray(String[]::new);
        finishWinner(names[RANDOM.nextInt(names.length)], giveawayPrize, "");
        entrants.clear();
        giveawayPrize = "";
    }

    private void runConnection() {
        String username = GamblerConfig.TWITCH_USERNAME.get().trim();
        String oauth = GamblerConfig.TWITCH_OAUTH.get().trim();
        String channel = GamblerConfig.TWITCH_CHANNEL.get().trim().toLowerCase();
        if (channel.isEmpty()) {
            running = false;
            announce("Set twitchChannel in the Gambler config before connecting.");
            return;
        }

        try (SSLSocket socket = (SSLSocket) SSLSocketFactory.getDefault().createSocket("irc.chat.twitch.tv", 6697)) {
            socket.setTcpNoDelay(true);
            BufferedWriter out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            writer = out;

            String login = username.isEmpty() ? "justinfan" + (10000 + RANDOM.nextInt(90000)) : username;
            String pass = oauth.isEmpty() ? "SCHMOOPIIE" : oauth.startsWith("oauth:") ? oauth : "oauth:" + oauth;

            out.write("PASS " + pass + "\r\n");
            out.write("NICK " + login + "\r\n");
            out.write("CAP REQ :twitch.tv/tags twitch.tv/commands\r\n");
            out.write("JOIN #" + channel + "\r\n");
            out.flush();
            announce("Connected to Twitch channel #" + channel + ".");

            String line;
            while (running && (line = in.readLine()) != null) {
                if (line.startsWith("PING")) {
                    out.write("PONG " + line.substring(5) + "\r\n");
                    out.flush();
                    continue;
                }
                if (line.contains(" PRIVMSG ")) {
                    handlePrivMsg(line);
                }
            }
        } catch (IOException exception) {
            announce("Twitch connection stopped: " + exception.getMessage());
            GamblerMod.LOGGER.warn("Twitch IRC connection ended", exception);
        } finally {
            running = false;
            writer = null;
        }
    }

    private void handlePrivMsg(String line) {
        int messageMarker = line.indexOf(" :");
        if (messageMarker < 0) {
            return;
        }
        String message = line.substring(messageMarker + 2).trim();
        String displayName = extractTag(line, "display-name=");
        if (displayName == null || displayName.isEmpty()) {
            int bang = line.indexOf('!');
            int colon = line.indexOf(':');
            if (bang > colon && colon >= 0) {
                displayName = line.substring(colon + 1, bang);
            }
        }
        if (displayName == null || displayName.isEmpty()) {
            return;
        }

        String lower = message.toLowerCase();
        if (lower.startsWith("!enter") && !giveawayPrize.isEmpty()) {
            entrants.add(displayName);
            return;
        }
        if (lower.startsWith("!bid") && !auctionPrize.isEmpty()) {
            String[] parts = message.trim().split("\\s+");
            if (parts.length >= 2) {
                try {
                    long amount = Long.parseLong(parts[1].replace(",", "").replace("_", ""));
                    if (amount >= auctionMinimum) {
                        synchronized (bids) {
                            Long current = bids.get(displayName);
                            if (current == null || amount > current) {
                                bids.put(displayName, amount);
                            }
                        }
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
    }

    private String extractTag(String line, String tag) {
        if (!line.startsWith("@")) {
            return null;
        }
        int end = line.indexOf(' ');
        if (end < 0) {
            return null;
        }
        for (String pair : line.substring(1, end).split(";")) {
            if (pair.startsWith(tag)) {
                return pair.substring(tag.length()).replace("\\s", " ");
            }
        }
        return null;
    }

    private void finishWinner(String winner, String prize, String amount) {
        announce("Winner: " + winner + " won " + (prize.isEmpty() ? "the giveaway" : prize)
                + (amount.isEmpty() ? "." : " for " + amount + "!"));

        String template = GamblerConfig.ANNOUNCE_COMMAND.get();
        if (template != null && !template.isBlank() && template.startsWith("/")) {
            String command = template
                    .replace("{winner}", winner)
                    .replace("{prize}", prize)
                    .replace("{amount}", amount);
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.execute(() -> {
                if (minecraft.player != null) {
                    minecraft.player.connection.sendCommand(command.substring(1));
                }
            });
        }
    }

    private void announce(String message) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.player != null) {
                minecraft.player.sendSystemMessage(Component.literal("[Gambler] " + message));
            }
        });
    }
}

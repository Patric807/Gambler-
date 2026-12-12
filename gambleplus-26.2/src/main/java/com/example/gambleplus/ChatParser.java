package com.example.gambleplus;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * PLACEHOLDER patterns: pay once on DonutSMP, read the exact chat text, then edit
 * RECEIVED / SENT so group 1 = player name, group 2 = number, group 3 = optional k/m/b.
 */
public final class ChatParser {
    private static final String AMT = "\\$?((?:\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.\\d+)?|\\.\\d+)\\s*([kKmMbB])?";
    public static final Pattern RECEIVED = Pattern.compile("(?i)(?:^|[^\\w])([\\w]{3,16})\\s+(?:has\\s+)?paid\\s+you\\s+" + AMT);
    public static final Pattern SENT     = Pattern.compile("(?i)^you (?:have )?paid (\\w{3,16}) " + AMT);
    private static final Pattern PAY_CMD = Pattern.compile("(?i)^/?pay\\s+(\\w+)\\s+" + "([\\d.,]+)\\s*([kKmMbB])?\\s*$");

    public static Payment handleChat(String line, Ledger ledger) {
        Matcher r = RECEIVED.matcher(line);
        if (r.find()) {
            long amount = parse(r.group(2), r.group(3));
            ledger.received(amount);
            return new Payment(r.group(1), amount);
        }
        Matcher s = SENT.matcher(line);
        if (s.find()) ledger.sent(parse(s.group(2), s.group(3)));
        return null;
    }

    public record Payment(String player, long amount) {}

    /** Returns {player, amount} if the typed text is a /pay command, else null. */
    public static Object[] parsePayCommand(String typed) {
        Matcher m = PAY_CMD.matcher(typed.trim());
        if (!m.find()) return null;
        return new Object[]{m.group(1), parse(m.group(2), m.group(3))};
    }

    public static long parse(String num, String suffix) {
        double v;
        try { v = Double.parseDouble(num.replace(",", "")); } catch (NumberFormatException e) { return 0; }
        if (suffix != null) {
            switch (Character.toLowerCase(suffix.charAt(0))) {
                case 'k' -> v *= 1_000;
                case 'm' -> v *= 1_000_000;
                case 'b' -> v *= 1_000_000_000;
            }
        }
        return (long) v;
    }
}

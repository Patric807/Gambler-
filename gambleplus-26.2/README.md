# Gamble Plus NeoForge (26.2, client-side)
Tracks /pay sent/received on DonutSMP: sessions, lifetime net, HUD, and a
confirmation prompt on large /pay commands.

Commands: /gp stats | session | reset | hud | limit <amount> | yes | no

The HUD appears in the upper-left while you are in a world, with an animated session panel, active auction and giveaway cards with countdown bars, and a Twitch chat panel. `/gp hud` toggles the overlay; `/gp hud status` reports whether the GUI render hook is running; `/gp stats` prints a separate chat summary and works the same whether the HUD is on or off.

Build: JDK 25, `./gradlew build` -> build/libs/. Test with `./gradlew runClient`.
EDIT the RECEIVED / SENT regexes in ChatParser.java to match DonutSMP's real /pay chat text.
Data is saved to config/gambleplus-neoforge.json.

## Auctions, giveaways, Twitch chat (tracking only, no automation)
/gp auction start <seconds> <startbid> <item...>   chat bids stop at zero; payments count during bidding and for 30s after; /gp auction end|cancel
/gp giveaway start <seconds> <keyword>             entries = players typing the keyword; /gp giveaway draw|cancel
/gp twitch <channel> | status | off                read-only Twitch chat on the HUD; check status/errors with /gp twitch status
The mod never sends chat, drops items or pays. Edit CHAT / BID in Events.java to match server chat format.

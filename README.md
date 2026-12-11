# Gambler Stream Tools

A NeoForge 1.21.1 client mod for Twitch-powered Minecraft giveaways and auctions.

## Commands

- `/gambler twitch connect`
- `/gambler twitch disconnect`
- `/gambler twitch status`
- `/gambler giveaway start <prize>`
- `/gambler giveaway close`
- `/gambler auction start <minimum bid> <prize>`
- `/gambler auction close`

Twitch viewers enter giveaways with `!enter`. They bid in auctions with `!bid <amount>`.

## Configuration

Set `twitchChannel` to your channel name without `#`. A read-only Twitch connection can use an anonymous login.

This mod is a client-side coordinator and does not bypass Donut SMP rules or transfer server items automatically. Configure `announceCommand` to run a server command allowed by Donut SMP after a winner is chosen.

## Build

Requires JDK 21.

```bash
./gradlew build
```
package com.patric807.gambler;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class GamblerConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.ConfigValue<String> TWITCH_USERNAME = BUILDER
            .comment("Your Twitch login name.")
            .define("twitchUsername", "");

    public static final ModConfigSpec.ConfigValue<String> TWITCH_OAUTH = BUILDER
            .comment("Optional Twitch OAuth token.")
            .define("twitchOAuth", "");

    public static final ModConfigSpec.ConfigValue<String> TWITCH_CHANNEL = BUILDER
            .comment("Twitch channel to read, without the #.")
            .define("twitchChannel", "");

    public static final ModConfigSpec.IntValue AUCTION_MINIMUM_BID = BUILDER
            .comment("Lowest accepted Twitch auction bid.")
            .defineInRange("auctionMinimumBid", 1, 1, 2_147_483_647);

    public static final ModConfigSpec.ConfigValue<String> ANNOUNCE_COMMAND = BUILDER
            .comment("Optional Minecraft command run after a winner is chosen. Placeholders: {winner}, {prize}, {amount}.")
            .define("announceCommand", "/say {winner} won {prize} for {amount}");

    public static final ModConfigSpec SPEC = BUILDER.build();

    private GamblerConfig() {
    }
}

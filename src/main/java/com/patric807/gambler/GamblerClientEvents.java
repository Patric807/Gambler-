package com.patric807.gambler;

import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

public final class GamblerClientEvents {
    private static final TwitchChatManager TWITCH = new TwitchChatManager();

    private GamblerClientEvents() {
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("gambler")
                        .then(Commands.literal("twitch")
                                .then(Commands.literal("connect").executes(context -> {
                                    TWITCH.connect();
                                    return 1;
                                }))
                                .then(Commands.literal("disconnect").executes(context -> {
                                    TWITCH.disconnect();
                                    return 1;
                                }))
                                .then(Commands.literal("status").executes(context -> {
                                    context.getSource().sendSuccess(
                                            () -> Component.literal(TWITCH.isConnected()
                                                    ? "Twitch chat is connected."
                                                    : "Twitch chat is disconnected."),
                                            false);
                                    return 1;
                                }))
                        )
                        .then(Commands.literal("auction")
                                .then(Commands.literal("start")
                                        .then(Commands.argument("minimum", LongArgumentType.longArg(1))
                                                .then(Commands.argument("prize", StringArgumentType.greedyString())
                                                        .executes(context -> {
                                                            long minimum = LongArgumentType.getLong(context, "minimum");
                                                            String prize = StringArgumentType.getString(context, "prize");
                                                            TWITCH.startAuction(prize, minimum);
                                                            return 1;
                                                        }))))
                                .then(Commands.literal("close").executes(context -> {
                                    TWITCH.closeAuction();
                                    return 1;
                                }))
                        )
                        .then(Commands.literal("giveaway")
                                .then(Commands.literal("start")
                                        .then(Commands.argument("prize", StringArgumentType.greedyString())
                                                .executes(context -> {
                                                    TWITCH.startGiveaway(StringArgumentType.getString(context, "prize"));
                                                    return 1;
                                                })))
                                .then(Commands.literal("close").executes(context -> {
                                    TWITCH.closeGiveaway();
                                    return 1;
                                }))
                        )
        );
    }
}

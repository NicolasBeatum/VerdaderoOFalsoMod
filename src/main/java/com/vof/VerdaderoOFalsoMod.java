package com.vof;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class VerdaderoOFalsoMod implements ModInitializer {

    public static final String MOD_ID = "verdaderoofalso";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("[VoF] Iniciando VerdaderoOFalso Mod...");
        VofConfig.load();

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                VofCommand.register(dispatcher));

        // Handle player disconnections
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                handleDisconnect(handler.player, server));

        LOGGER.info("[VoF] Listo.");
    }

    private static void handleDisconnect(ServerPlayerEntity player, MinecraftServer server) {
        GameState gs = GameState.getInstance();
        if (!gs.isEventRunning()) return;
        if (!gs.participants.contains(player.getUuid())) return;

        gs.participants.remove(player.getUuid());
        if (gs.bossBar != null) gs.bossBar.removePlayer(player);

        boolean duringQuestion = gs.phase == GameState.Phase.QUESTION
                              || gs.phase == GameState.Phase.AWAITING_ANSWER;

        if (duringQuestion && !gs.eliminated.contains(player.getUuid())) {
            gs.eliminated.add(player.getUuid());
            server.getPlayerManager().broadcast(
                    Text.literal(VofConfig.fmt(VofConfig.get().msg_disconnect_elim,
                            "player", player.getName().getString())), false);
        } else {
            server.getPlayerManager().broadcast(
                    Text.literal(VofConfig.fmt(VofConfig.get().msg_disconnect_left,
                            "player", player.getName().getString(),
                            "count", GameRunner.countActive(gs))), false);
        }

        LOGGER.info("[VoF] {} se desconectó (duringQuestion={})", player.getName().getString(), duringQuestion);

        // Check if only 1 player remains after the disconnect
        GameRunner.checkWinner(server, gs);
    }
}

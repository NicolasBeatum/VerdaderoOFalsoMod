package com.vof;

import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class GameRunner {


    // ─── Iniciar ─────────────────────────────────────────────────────────────

    public static void iniciarEvento(MinecraftServer server) {
        GameState gs = GameState.getInstance();
        gs.fullReset();
        gs.phase = GameState.Phase.OPEN;
        broadcast(server, VofConfig.get().msg_event_started);
        VerdaderoOFalsoMod.LOGGER.info("[VoF] Evento iniciado.");
    }

    // ─── Abierto / Cerrado ────────────────────────────────────────────────────

    public static void abrirUnirse(MinecraftServer server) {
        GameState.getInstance().phase = GameState.Phase.OPEN;
        broadcast(server, VofConfig.get().msg_join_open);
    }

    public static void cerrarUnirse(MinecraftServer server) {
        GameState.getInstance().phase = GameState.Phase.CLOSED;
        broadcast(server, VofConfig.get().msg_join_closed);
    }

    // ─── Unirse ───────────────────────────────────────────────────────────────

    public static String unirseEvento(MinecraftServer server, ServerPlayerEntity player) {
        GameState gs = GameState.getInstance();
        VofConfig cfg = VofConfig.get();

        if (!gs.isEventRunning())  return cfg.msg_no_event;
        if (!gs.isJoinable())      return cfg.msg_joins_closed;
        if (gs.eliminated.contains(player.getUuid())) return cfg.msg_was_eliminated;
        if (gs.participants.contains(player.getUuid())) return cfg.msg_already_joined;

        gs.participants.add(player.getUuid());
        if (gs.bossBar != null) gs.bossBar.addPlayer(player);

        // Teleport to configured start position (correct world)
        if (gs.startPos != null) {
            ServerWorld destWorld = gs.startPos.getWorld(server);
            BlockPos destPos = gs.startPos.toBlockPos();
            player.teleport(destWorld,
                    destPos.getX() + 0.5, destPos.getY(), destPos.getZ() + 0.5,
                    player.getYaw(), player.getPitch());
        }

        broadcast(server, VofConfig.fmt(cfg.msg_player_joined,
                "player", player.getName().getString(),
                "count", countActive(gs)));
        return null;
    }

    // ─── Salir ────────────────────────────────────────────────────────────────

    public static String salirEvento(MinecraftServer server, ServerPlayerEntity player) {
        GameState gs = GameState.getInstance();
        VofConfig cfg = VofConfig.get();

        if (!gs.isEventRunning()) return cfg.msg_no_event;
        if (!gs.participants.contains(player.getUuid()))
            return "§c[VoF] No estás en el evento.";

        gs.participants.remove(player.getUuid());
        if (gs.bossBar != null) gs.bossBar.removePlayer(player);

        broadcast(server, VofConfig.fmt(cfg.msg_player_left,
                "player", player.getName().getString(),
                "count", countActive(gs)));

        checkWinner(server, gs);
        return null;
    }

    // ─── Start Question (/VoF P) ──────────────────────────────────────────────

    public static String startQuestion(MinecraftServer server, String question, int seconds) {
        GameState gs = GameState.getInstance();

        if (!gs.isEventRunning())
            return "§cIniciá el evento con /VoF Iniciar";
        if (gs.zone1Center == null || gs.zone2Center == null)
            return "§cConfigurá /VoF Cristal1 y /VoF Cristal2 primero.";
        if (gs.phase == GameState.Phase.QUESTION || gs.phase == GameState.Phase.AWAITING_ANSWER)
            return "§cYa hay una pregunta activa.";

        gs.question      = question;
        gs.totalTime     = seconds;
        gs.timeLeft      = seconds;
        gs.pendingAnswer = null;
        gs.phase         = GameState.Phase.QUESTION;

        gs.bossBar = new ServerBossBar(
                buildBossTitle(question, seconds), BossBar.Color.YELLOW, BossBar.Style.PROGRESS);
        gs.bossBar.setPercent(1.0f);
        for (UUID uuid : gs.participants) {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(uuid);
            if (p != null) gs.bossBar.addPlayer(p);
        }

        broadcast(server, VofConfig.fmt(VofConfig.get().msg_question,
                "question", question, "time", seconds));
        countdownLoop(server);
        return null;
    }

    // ─── Countdown ────────────────────────────────────────────────────────────

    private static void countdownLoop(MinecraftServer server) {
        new Thread(() -> {
            try { Thread.sleep(1000); } catch (InterruptedException e) { return; }
            server.execute(() -> onTick(server));
        }, "VoF-Timer").start();
    }

    private static void onTick(MinecraftServer server) {
        GameState gs = GameState.getInstance();
        if (gs.phase != GameState.Phase.QUESTION) return;

        gs.timeLeft--;

        if (gs.bossBar != null) {
            float pct = gs.totalTime > 0 ? (float) gs.timeLeft / gs.totalTime : 0f;
            gs.bossBar.setPercent(Math.max(0f, pct));
            gs.bossBar.setName(buildBossTitle(gs.question, gs.timeLeft));
            if      (gs.timeLeft <= 10) gs.bossBar.setColor(BossBar.Color.RED);
            else if (gs.timeLeft <= 20) gs.bossBar.setColor(BossBar.Color.YELLOW);
        }

        if (gs.timeLeft <= 0) {
            if (gs.pendingAnswer != null) {
                resolveQuestion(server);
            } else {
                gs.phase = GameState.Phase.AWAITING_ANSWER;
                if (gs.bossBar != null) {
                    gs.bossBar.setPercent(0f);
                    gs.bossBar.setColor(BossBar.Color.WHITE);
                    gs.bossBar.setName(Text.literal("§f" + gs.question + " §7– esperando admin..."));
                }
                broadcast(server, VofConfig.get().msg_time_up);
            }
        } else {
            countdownLoop(server);
        }
    }

    // ─── Set/Reveal Answer (/VoF R) ───────────────────────────────────────────

    public static String setAnswer(MinecraftServer server, boolean correctIsTrue) {
        GameState gs = GameState.getInstance();
        String label = correctIsTrue ? "VERDADERO" : "FALSO";

        if (gs.phase == GameState.Phase.QUESTION) {
            gs.pendingAnswer = correctIsTrue;
            return VofConfig.fmt(VofConfig.get().msg_answer_saved, "answer", label);
        } else if (gs.phase == GameState.Phase.AWAITING_ANSWER) {
            gs.pendingAnswer = correctIsTrue;
            resolveQuestion(server);
            return null;
        } else {
            return "§cNo hay pregunta activa. Usá /VoF P primero.";
        }
    }

    // ─── Resolve ─────────────────────────────────────────────────────────────

    private static void resolveQuestion(MinecraftServer server) {
        GameState gs = GameState.getInstance();
        boolean correctIsTrue = gs.pendingAnswer;
        gs.phase = GameState.Phase.CLOSED;

        String correctLabel = correctIsTrue ? "§aVERDADERO" : "§cFALSO";
        broadcast(server, VofConfig.fmt(VofConfig.get().msg_answer_reveal, "answer", correctLabel));

        if (gs.bossBar != null) {
            gs.bossBar.setName(Text.literal("§e¡Respuesta: " + correctLabel + "§e!"));
            gs.bossBar.setColor(correctIsTrue ? BossBar.Color.GREEN : BossBar.Color.RED);
            gs.bossBar.setPercent(1.0f);
        }

        // Use the wrong zone's OWN world for block manipulation
        ZoneLocation wrongZoneLoc = correctIsTrue ? gs.zone2Center : gs.zone1Center;
        if (wrongZoneLoc != null) {
            ServerWorld wrongWorld = wrongZoneLoc.getWorld(server);
            ZoneManager.removeWrongZoneFloor(wrongZoneLoc.toBlockPos(), wrongWorld, gs);
        }

        final boolean fc = correctIsTrue;
        final long delayMs = VofConfig.get().tp_delay_seconds * 1000L;
        new Thread(() -> {
            try { Thread.sleep(delayMs); } catch (InterruptedException e) { return; }
            server.execute(() -> finishElimination(server, fc));
        }, "VoF-Elim").start();
    }

    private static void finishElimination(MinecraftServer server, boolean correctIsTrue) {
        GameState gs = GameState.getInstance();
        VofConfig cfg = VofConfig.get();

        ZoneLocation correctZoneLoc = correctIsTrue ? gs.zone1Center : gs.zone2Center;
        ZoneLocation wrongZoneLoc   = correctIsTrue ? gs.zone2Center : gs.zone1Center;

        List<String> loserNames = new ArrayList<>();

        for (UUID uuid : new ArrayList<>(gs.participants)) {
            if (gs.eliminated.contains(uuid)) continue;
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(uuid);
            if (player == null) continue;

            boolean inCorrect = correctZoneLoc != null
                    && ZoneManager.isInZone(player.getBlockPos(), correctZoneLoc.toBlockPos());

            if (!inCorrect) {
                gs.eliminated.add(uuid);
                loserNames.add(player.getName().getString());
                player.sendMessage(Text.literal(cfg.msg_self_elim), false);

                // Teleport to loser zone in its correct world
                if (gs.loserZoneCenter != null) {
                    ServerWorld loserWorld = gs.loserZoneCenter.getWorld(server);
                    BlockPos loserPos = gs.loserZoneCenter.toBlockPos();
                    player.teleport(loserWorld,
                            loserPos.getX() + 0.5, loserPos.getY(), loserPos.getZ() + 0.5,
                            player.getYaw(), player.getPitch());
                }
            }
        }

        if (!loserNames.isEmpty()) {
            broadcast(server, VofConfig.fmt(cfg.msg_eliminated,
                    "players", String.join(", ", loserNames)));
        } else {
            broadcast(server, cfg.msg_none_elim);
        }

        // Restore wrong zone blocks in the correct world
        if (wrongZoneLoc != null) {
            ServerWorld wrongWorld = wrongZoneLoc.getWorld(server);
            ZoneManager.restoreWrongZone(wrongWorld, gs);
        }

        if (gs.bossBar != null) { gs.bossBar.clearPlayers(); gs.bossBar = null; }
        gs.resetQuestion();
        gs.phase = GameState.Phase.CLOSED;

        checkWinner(server, gs);
    }

    // ─── Winner check ─────────────────────────────────────────────────────────

    public static void checkWinner(MinecraftServer server, GameState gs) {
        List<UUID> active = new ArrayList<>();
        for (UUID uuid : gs.participants)
            if (!gs.eliminated.contains(uuid)) active.add(uuid);

        if (active.size() == 1) {
            ServerPlayerEntity winner = server.getPlayerManager().getPlayer(active.get(0));
            String name = winner != null ? winner.getName().getString() : "???";
            broadcast(server, VofConfig.fmt(VofConfig.get().msg_winner, "player", name));
            VerdaderoOFalsoMod.LOGGER.info("[VoF] Ganador: {}", name);
        } else if (active.isEmpty() && !gs.participants.isEmpty()) {
            broadcast(server, VofConfig.get().msg_all_lost);
            VerdaderoOFalsoMod.LOGGER.info("[VoF] Todos los jugadores han perdido.");
        }
    }

    public static int countActive(GameState gs) {
        int count = 0;
        for (UUID uuid : gs.participants)
            if (!gs.eliminated.contains(uuid)) count++;
        return count;
    }

    // ─── Stop ─────────────────────────────────────────────────────────────────

    public static void stopEvento(MinecraftServer server) {
        GameState gs = GameState.getInstance();
        // Restore any removed blocks in whichever world they belong to
        if (gs.zone1Center != null) ZoneManager.restoreWrongZone(gs.zone1Center.getWorld(server), gs);
        if (gs.zone2Center != null) ZoneManager.restoreWrongZone(gs.zone2Center.getWorld(server), gs);
        gs.fullReset();
        broadcast(server, VofConfig.get().msg_cancelled);
    }

    // ─── Helpers ─────────────────────────────────────────────────────────────

    private static void broadcast(MinecraftServer server, String msg) {
        server.getPlayerManager().broadcast(Text.literal(msg), false);
    }

    private static Text buildBossTitle(String question, int timeLeft) {
        return Text.literal("§e" + question + " §7| §f" + timeLeft + "s");
    }
}

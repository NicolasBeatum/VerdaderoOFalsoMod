package com.vof;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import me.lucko.fabric.api.permissions.v0.Permissions;
import net.minecraft.block.Blocks;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.UUID;

/**
 * All /vof commands (lowercase).
 *
 * Permission nodes (configurable in verdaderoofalso.json):
 *   vof.admin  → all admin commands (fallback: OP level 2)
 *   vof.play   → unirse, salir, jugadores (fallback: everyone)
 */
public class VofCommand {

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("vof")

            // ── Zone setup (vof.admin) ────────────────────────────────────────
            .then(CommandManager.literal("cristal1")
                .requires(VofCommand::isAdmin)
                .executes(ctx -> setCristal(ctx, 1)))

            .then(CommandManager.literal("cristal2")
                .requires(VofCommand::isAdmin)
                .executes(ctx -> setCristal(ctx, 2)))

            .then(CommandManager.literal("perdedores")
                .requires(VofCommand::isAdmin)
                .executes(VofCommand::setPerdedores))

            .then(CommandManager.literal("posinicio")
                .requires(VofCommand::isAdmin)
                .executes(VofCommand::setPosInicio))

            // ── Event lifecycle (vof.admin) ───────────────────────────────────
            .then(CommandManager.literal("iniciar")
                .requires(VofCommand::isAdmin)
                .executes(ctx -> {
                    GameRunner.iniciarEvento(ctx.getSource().getServer());
                    feedback(ctx, "§a[VoF] Evento iniciado.");
                    return 1;
                }))

            .then(CommandManager.literal("abierto")
                .requires(VofCommand::isAdmin)
                .executes(ctx -> {
                    if (!requireEvent(ctx)) return 0;
                    GameRunner.abrirUnirse(ctx.getSource().getServer());
                    feedback(ctx, "§a[VoF] Inscripciones abiertas.");
                    return 1;
                }))

            .then(CommandManager.literal("cerrado")
                .requires(VofCommand::isAdmin)
                .executes(ctx -> {
                    if (!requireEvent(ctx)) return 0;
                    GameRunner.cerrarUnirse(ctx.getSource().getServer());
                    feedback(ctx, "§c[VoF] Inscripciones cerradas.");
                    return 1;
                }))

            .then(CommandManager.literal("stop")
                .requires(VofCommand::isAdmin)
                .executes(ctx -> {
                    GameRunner.stopEvento(ctx.getSource().getServer());
                    feedback(ctx, "§7[VoF] Evento detenido.");
                    return 1;
                }))

            // ── Question (vof.admin) ──────────────────────────────────────────
            .then(CommandManager.literal("p")
                .requires(VofCommand::isAdmin)
                .then(CommandManager.argument("segundos", IntegerArgumentType.integer(5, 600))
                    .then(CommandManager.argument("pregunta", StringArgumentType.greedyString())
                        .executes(ctx -> {
                            int seg = IntegerArgumentType.getInteger(ctx, "segundos");
                            String preg = StringArgumentType.getString(ctx, "pregunta");
                            String err = GameRunner.startQuestion(ctx.getSource().getServer(), preg, seg);
                            if (err != null) { ctx.getSource().sendError(Text.literal(err)); return 0; }
                            feedback(ctx, "§a[VoF] Pregunta: §f\"" + preg + "\" §7| §b" + seg + "s");
                            return 1;
                        }))))

            // ── Answer (vof.admin) ────────────────────────────────────────────
            .then(CommandManager.literal("r")
                .requires(VofCommand::isAdmin)
                .then(CommandManager.argument("respuesta", StringArgumentType.word())
                    .executes(ctx -> {
                        String arg = StringArgumentType.getString(ctx, "respuesta").toLowerCase();
                        boolean correct;
                        if      (arg.equals("true")  || arg.equals("v") || arg.equals("verdadero")) correct = true;
                        else if (arg.equals("false") || arg.equals("f") || arg.equals("falso"))     correct = false;
                        else { ctx.getSource().sendError(Text.literal("§cUsá: true/false o v/f")); return 0; }

                        String msg = GameRunner.setAnswer(ctx.getSource().getServer(), correct);
                        if (msg != null) {
                            if (msg.startsWith("§c")) ctx.getSource().sendError(Text.literal(msg));
                            else                       feedback(ctx, msg);
                        }
                        return 1;
                    })))

            // ── Config reload (vof.admin) ─────────────────────────────────────
            .then(CommandManager.literal("configreload")
                .requires(VofCommand::isAdmin)
                .executes(ctx -> {
                    VofConfig.load();
                    feedback(ctx, "§a[VoF] Configuración recargada.");
                    return 1;
                }))

            // ── Info (vof.admin) ──────────────────────────────────────────────
            .then(CommandManager.literal("info")
                .requires(VofCommand::isAdmin)
                .executes(VofCommand::showInfo))

            // ── Unirse (vof.play / everyone) ──────────────────────────────────
            .then(CommandManager.literal("unirse")
                .requires(VofCommand::isPlayer)
                .executes(ctx -> {
                    ServerPlayerEntity player = getPlayer(ctx);
                    if (player == null) return 0;
                    String err = GameRunner.unirseEvento(ctx.getSource().getServer(), player);
                    if (err != null) { player.sendMessage(Text.literal(err), false); return 0; }
                    GameState gs = GameState.getInstance();
                    player.sendMessage(Text.literal(VofConfig.get().msg_joined_self +
                            (gs.startPos != null ? " Siendo teleportado..." : "")), false);
                    return 1;
                }))

            // ── Salir (vof.play / everyone) ───────────────────────────────────
            .then(CommandManager.literal("salir")
                .requires(VofCommand::isPlayer)
                .executes(ctx -> {
                    ServerPlayerEntity player = getPlayer(ctx);
                    if (player == null) return 0;
                    String err = GameRunner.salirEvento(ctx.getSource().getServer(), player);
                    if (err != null) { player.sendMessage(Text.literal(err), false); return 0; }
                    player.sendMessage(Text.literal("§7[VoF] Abandonaste el evento."), false);
                    return 1;
                }))

            // ── Jugadores (vof.play / everyone) ──────────────────────────────
            .then(CommandManager.literal("jugadores")
                .requires(VofCommand::isPlayer)
                .executes(VofCommand::showPlayers))
        );
    }

    // ─── Permission helpers ───────────────────────────────────────────────────

    private static boolean isAdmin(ServerCommandSource source) {
        return Permissions.check(source, VofConfig.get().perm_admin, 2);
    }

    private static boolean isPlayer(ServerCommandSource source) {
        if (source.getPlayer() == null) return false;
        return Permissions.check(source, VofConfig.get().perm_play, 0);
    }

    // ─── Zone setup ──────────────────────────────────────────────────────────

    private static int setCristal(CommandContext<ServerCommandSource> ctx, int num) {
        ServerPlayerEntity player = getPlayer(ctx);
        if (player == null) return 0;
        ZoneLocation loc = new ZoneLocation(player.getBlockPos().down(), player.getServerWorld());
        GameState gs = GameState.getInstance();
        if (num == 1) {
            gs.zone1Center = loc;
            ZoneManager.placeCrystalFloor(loc.toBlockPos(), Blocks.LIME_STAINED_GLASS, player.getServerWorld());
            feedback(ctx, "§a[VoF] Zona §lVERDADERO §r§a(verde) en " + loc);
        } else {
            gs.zone2Center = loc;
            ZoneManager.placeCrystalFloor(loc.toBlockPos(), Blocks.RED_STAINED_GLASS, player.getServerWorld());
            feedback(ctx, "§c[VoF] Zona §lFALSO §r§c(roja) en " + loc);
        }
        VofConfig.save();
        return 1;
    }

    private static int setPerdedores(CommandContext<ServerCommandSource> ctx) {
        ServerPlayerEntity player = getPlayer(ctx);
        if (player == null) return 0;
        ZoneLocation loc = new ZoneLocation(player.getBlockPos(), player.getServerWorld());
        GameState.getInstance().loserZoneCenter = loc;
        VofConfig.save();
        feedback(ctx, "§6[VoF] Zona PERDEDORES en " + loc);
        return 1;
    }

    private static int setPosInicio(CommandContext<ServerCommandSource> ctx) {
        ServerPlayerEntity player = getPlayer(ctx);
        if (player == null) return 0;
        ZoneLocation loc = new ZoneLocation(player.getBlockPos(), player.getServerWorld());
        GameState.getInstance().startPos = loc;
        VofConfig.save();
        feedback(ctx, "§b[VoF] Posición Inicio en " + loc);
        return 1;
    }

    // ─── Jugadores ────────────────────────────────────────────────────────────

    private static int showPlayers(CommandContext<ServerCommandSource> ctx) {
        GameState gs = GameState.getInstance();
        if (!gs.isEventRunning()) {
            ctx.getSource().sendFeedback(() -> Text.literal("§c[VoF] No hay evento activo."), false);
            return 0;
        }
        StringBuilder sb = new StringBuilder();
        sb.append("§e§l[VoF] Jugadores (").append(gs.participants.size()).append("):\n");
        int active = 0;
        for (UUID uuid : gs.participants) {
            boolean elim = gs.eliminated.contains(uuid);
            ServerPlayerEntity p = ctx.getSource().getServer().getPlayerManager().getPlayer(uuid);
            String name = p != null ? p.getName().getString() : uuid.toString().substring(0, 8) + "...";
            if (elim) sb.append("  §c✗ §7").append(name).append(" §8(eliminado)\n");
            else      { sb.append("  §a✓ §f").append(name).append("\n"); active++; }
        }
        sb.append("§7Activos: §f").append(active).append(" §7| Eliminados: §f").append(gs.eliminated.size());
        final String result = sb.toString();
        ctx.getSource().sendFeedback(() -> Text.literal(result), false);
        return 1;
    }

    // ─── Info ─────────────────────────────────────────────────────────────────

    private static int showInfo(CommandContext<ServerCommandSource> ctx) {
        GameState gs = GameState.getInstance();
        String phaseStr = switch (gs.phase) {
            case IDLE            -> "§7IDLE";
            case OPEN            -> "§aABIERTO";
            case CLOSED          -> "§cCERRADO";
            case QUESTION        -> "§ePREGUNTA (" + gs.timeLeft + "s)";
            case AWAITING_ANSWER -> "§6ESPERANDO /vof r";
        };
        ctx.getSource().sendFeedback(() -> Text.literal(
            "§e§l[VoF] Info:\n" +
            "  Fase: " + phaseStr + "\n" +
            "§a  cristal1 (VERDADERO): §f" + zoneTxt(gs.zone1Center) + "\n" +
            "§c  cristal2 (FALSO):     §f" + zoneTxt(gs.zone2Center) + "\n" +
            "§6  perdedores:           §f" + zoneTxt(gs.loserZoneCenter) + "\n" +
            "§b  posinicio:            §f" + zoneTxt(gs.startPos) + "\n" +
            "§7  Jugadores: §f" + gs.participants.size() +
            "  §7Activos: §f" + GameRunner.countActive(gs) +
            "  §7Eliminados: §f" + gs.eliminated.size() +
            (gs.pendingAnswer != null ? "\n§7  Resp guardada: §f" + (gs.pendingAnswer ? "VERDADERO" : "FALSO") : "")
        ), false);
        return 1;
    }

    // ─── Helpers ─────────────────────────────────────────────────────────────

    private static ServerPlayerEntity getPlayer(CommandContext<ServerCommandSource> ctx) {
        try { return ctx.getSource().getPlayerOrThrow(); }
        catch (Exception e) {
            ctx.getSource().sendError(Text.literal("§cSolo jugadores pueden usar este comando."));
            return null;
        }
    }

    private static boolean requireEvent(CommandContext<ServerCommandSource> ctx) {
        if (!GameState.getInstance().isEventRunning()) {
            ctx.getSource().sendError(Text.literal("§cNo hay evento activo. Usá /vof iniciar"));
            return false;
        }
        return true;
    }

    private static void feedback(CommandContext<ServerCommandSource> ctx, String msg) {
        ctx.getSource().sendFeedback(() -> Text.literal(msg), true);
    }

    private static String zoneTxt(ZoneLocation loc) {
        return loc != null ? loc.toString() : "§cNo configurado";
    }
}

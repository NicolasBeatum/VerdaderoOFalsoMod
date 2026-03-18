package com.vof;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * Persistent JSON config for VerdaderoOFalso.
 * File: config/verdaderoofalso.json
 *
 * Now also persists zone locations (world-aware) so they survive server restarts.
 *
 * Placeholders in messages:
 *   {player}   → player name
 *   {count}    → participant count
 *   {question} → current question text
 *   {time}     → seconds
 *   {answer}   → VERDADERO / FALSO
 *   {players}  → comma-separated list (eliminations)
 *
 * Permission nodes (used by fabric-permissions-api):
 *   vof.admin  → all OP commands  (fallback: OP level 2)
 *   vof.play   → Unirse/Salir/Jugadores (fallback: everyone)
 */
public class VofConfig {

    // ── Saved zones (persisted across restarts) ───────────────────────────────
    public ZoneLocation zone1Center     = null;
    public ZoneLocation zone2Center     = null;
    public ZoneLocation loserZoneCenter = null;
    public ZoneLocation startPos        = null;

    // ── Chat messages ─────────────────────────────────────────────────────────
    public String msg_event_started  = "§a§l[VoF] ¡Evento iniciado! §r§eUsá §b/VoF Unirse §epara participar.";
    public String msg_join_open      = "§a[VoF] ¡Las inscripciones están §lABIERTAS§r§a! Usá §b/VoF Unirse";
    public String msg_join_closed    = "§c[VoF] Las inscripciones están §lCERRADAS.";
    public String msg_player_joined  = "§7[VoF] §f{player} §7se unió. §8({count} jugadores activos)";
    public String msg_player_left    = "§7[VoF] §f{player} §7abandonó el evento. §8({count} activos)";
    public String msg_question       = "§e§l[VoF] §r§ePregunta: §f{question}\n§a§lVERDADERO §r§8(zona verde) §8| §c§lFALSO §r§8(zona roja) §8– ¡§b{time}§8 segundos!";
    public String msg_time_up        = "§c§l[VoF] ¡Tiempo! §r§eEsperando la respuesta del admin...";
    public String msg_answer_saved   = "§7[VoF] Respuesta §f{answer} §7guardada. Se revelará al terminar el tiempo.";
    public String msg_answer_reveal  = "§e§l[VoF] ¡La respuesta era {answer}§e§l!";
    public String msg_eliminated     = "§c[VoF] Eliminados: §f{players}";
    public String msg_none_elim      = "§a[VoF] ¡Nadie fue eliminado esta ronda!";
    public String msg_winner         = "§6§l[VoF] 🏆 ¡{player} GANÓ EL EVENTO! 🏆";
    public String msg_all_lost       = "§c§l[VoF] ¡Todos han perdido! No hay ganador esta vez.";
    public String msg_cancelled      = "§7[VoF] Evento cancelado.";
    public String msg_disconnect_elim = "§7[VoF] §f{player} §7se desconectó y fue eliminado.";
    public String msg_disconnect_left = "§7[VoF] §f{player} §7se desconectó y salió del evento. §8({count} activos)";
    public String msg_self_elim      = "§c[VoF] Fuiste eliminado.";
    public String msg_already_joined = "§e[VoF] Ya estás en el evento.";
    public String msg_was_eliminated = "§c[VoF] Ya fuiste eliminado y no podés volver a unirte.";
    public String msg_joins_closed   = "§c[VoF] Las inscripciones están cerradas.";
    public String msg_no_event       = "§c[VoF] No hay ningún evento activo.";
    public String msg_joined_self    = "§a[VoF] ¡Te uniste al evento!";

    // ── Numeric settings ──────────────────────────────────────────────────────
    /** Seconds to wait after wrong zone floor disappears before TP-ing losers to loser zone. */
    public int    tp_delay_seconds      = 3;
    /** Radius (in blocks) of each crystal zone. Zone diameter = radius*2+1. Default 4 → 9×9. */
    public int    zone_radius           = 4;
    /** Default question time (seconds) if not specified in /vof p. */
    public int    default_question_time = 30;

    // ── Permission node names (editable in JSON) ──────────────────────────────
    public String perm_admin = "vof.admin";
    public String perm_play  = "vof.play";

    // ── Singleton ─────────────────────────────────────────────────────────────
    private static VofConfig INSTANCE = null;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static VofConfig get() {
        if (INSTANCE == null) load();
        return INSTANCE;
    }

    // ── Load / Save ───────────────────────────────────────────────────────────

    public static void load() {
        Path configFile = configPath();
        if (configFile.toFile().exists()) {
            try (Reader r = new InputStreamReader(
                    new FileInputStream(configFile.toFile()), StandardCharsets.UTF_8)) {
                INSTANCE = GSON.fromJson(r, VofConfig.class);
                VerdaderoOFalsoMod.LOGGER.info("[VoF] Config cargada desde {}", configFile);
            } catch (IOException e) {
                VerdaderoOFalsoMod.LOGGER.error("[VoF] Error leyendo config, usando defaults.", e);
                INSTANCE = new VofConfig();
            }
        } else {
            INSTANCE = new VofConfig();
            save();
            VerdaderoOFalsoMod.LOGGER.info("[VoF] Config creada con defaults en {}", configFile);
        }
        // Restore zones into GameState
        applyZonesToGameState();
    }

    public static void save() {
        // Mirror GameState zones into config before writing
        GameState gs = GameState.getInstance();
        INSTANCE.zone1Center     = gs.zone1Center;
        INSTANCE.zone2Center     = gs.zone2Center;
        INSTANCE.loserZoneCenter = gs.loserZoneCenter;
        INSTANCE.startPos        = gs.startPos;

        Path configFile = configPath();
        try {
            configFile.getParent().toFile().mkdirs();
            try (Writer w = new OutputStreamWriter(
                    new FileOutputStream(configFile.toFile()), StandardCharsets.UTF_8)) {
                GSON.toJson(INSTANCE, w);
            }
        } catch (IOException e) {
            VerdaderoOFalsoMod.LOGGER.error("[VoF] Error guardando config.", e);
        }
    }

    /** Called after load() to restore persisted zone locations into live GameState. */
    private static void applyZonesToGameState() {
        GameState gs = GameState.getInstance();
        gs.zone1Center     = INSTANCE.zone1Center;
        gs.zone2Center     = INSTANCE.zone2Center;
        gs.loserZoneCenter = INSTANCE.loserZoneCenter;
        gs.startPos        = INSTANCE.startPos;
        VerdaderoOFalsoMod.LOGGER.info("[VoF] Zonas restauradas desde config.");
    }

    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("verdaderoofalso.json");
    }

    // ── Placeholder replacement ───────────────────────────────────────────────

    public static String fmt(String template, Object... pairs) {
        String s = template;
        for (int i = 0; i < pairs.length - 1; i += 2)
            s = s.replace("{" + pairs[i] + "}", String.valueOf(pairs[i + 1]));
        return s;
    }
}

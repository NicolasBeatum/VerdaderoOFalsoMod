package com.vof;

import net.minecraft.block.BlockState;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.util.math.BlockPos;

import java.util.*;

/**
 * Singleton in-memory game state.
 * Zone locations (ZoneLocation) are world-aware and persist in VofConfig.
 */
public class GameState {

    private static final GameState INSTANCE = new GameState();
    public static GameState getInstance() { return INSTANCE; }
    private GameState() {}

    // ── Phases ────────────────────────────────────────────────────────────────
    public enum Phase {
        IDLE, OPEN, CLOSED, QUESTION, AWAITING_ANSWER
    }
    public Phase phase = Phase.IDLE;

    // ── Zone config (world-aware, persisted via VofConfig) ────────────────────
    public ZoneLocation zone1Center    = null;  // VERDADERO (green)
    public ZoneLocation zone2Center    = null;  // FALSO (red)
    public ZoneLocation loserZoneCenter = null; // loser teleport
    public ZoneLocation startPos        = null; // /VoF Unirse tp target

    // ── Per-question state ────────────────────────────────────────────────────
    public String  question  = "";
    public int     totalTime = 30;
    public int     timeLeft  = 30;
    public Boolean pendingAnswer = null;

    public ServerBossBar bossBar = null;

    // ── Player tracking ───────────────────────────────────────────────────────
    public final Set<UUID> participants = new LinkedHashSet<>();
    public final Set<UUID> eliminated   = new LinkedHashSet<>();

    /** Saved blocks for wrong-zone removal (restored after each question). */
    public final Map<BlockPos, BlockState> savedWrongZone = new HashMap<>();

    // ── Helpers ───────────────────────────────────────────────────────────────
    public boolean isEventRunning() { return phase != Phase.IDLE; }
    public boolean isJoinable()     { return phase == Phase.OPEN; }

    public void resetQuestion() {
        question      = "";
        timeLeft      = 0;
        pendingAnswer = null;
        savedWrongZone.clear();
        if (bossBar != null) { bossBar.clearPlayers(); bossBar = null; }
    }

    public void fullReset() {
        resetQuestion();
        participants.clear();
        eliminated.clear();
        phase = Phase.IDLE;
    }
}

package com.vof;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.Map;

/**
 * Handles all block-level zone operations.
 *
 * Crystal floor: 9x9 of colored glass placed at FLOOR level.
 * When wrong answer is revealed:
 *   - Glass layer removed  (layer 0)
 *   - Layer below removed  (layer -1)  → players drop into pit
 *   After 3 seconds the blocks are restored (zones persist for next round).
 */
public class ZoneManager {

    /** Live radius from config. Default 4 → 9×9 zone. */
    private static int r() { return VofConfig.get().zone_radius; }

    // ─── Place crystal floor (permanent zone marker) ──────────────────────────

    public static void placeCrystalFloor(BlockPos center, Block glassBlock, ServerWorld world) {
        int r = r();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                world.setBlockState(center.add(dx, 0, dz),
                        glassBlock.getDefaultState(), Block.NOTIFY_ALL);
            }
        }
    }

    // ─── Remove wrong zone floor (reveal phase) ───────────────────────────────

    /**
     * Saves and removes the glass + the layer below at the wrong zone center.
     * Players standing there fall into the resulting pit.
     */
    public static void removeWrongZoneFloor(BlockPos center, ServerWorld world, GameState state) {
        int r = r();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                saveAndAir(center.add(dx,  0, dz), world, state.savedWrongZone);
                saveAndAir(center.add(dx, -1, dz), world, state.savedWrongZone);
            }
        }
    }

    /**
     * Restores all blocks saved by removeWrongZoneFloor.
     * Called after losers have been teleported.
     */
    public static void restoreWrongZone(ServerWorld world, GameState state) {
        state.savedWrongZone.forEach((pos, savedState) ->
                world.setBlockState(pos, savedState, Block.NOTIFY_ALL));
        state.savedWrongZone.clear();
    }

    // ─── Detection ────────────────────────────────────────────────────────────

    public static boolean isInZone(BlockPos playerPos, BlockPos zoneCenter) {
        int r = r();
        return Math.abs(playerPos.getX() - zoneCenter.getX()) <= r
            && Math.abs(playerPos.getZ() - zoneCenter.getZ()) <= r;
    }

    // ─── Internal helpers ─────────────────────────────────────────────────────

    private static void saveAndAir(BlockPos pos, ServerWorld world, Map<BlockPos, BlockState> map) {
        map.putIfAbsent(pos, world.getBlockState(pos));
        world.setBlockState(pos, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
    }
}

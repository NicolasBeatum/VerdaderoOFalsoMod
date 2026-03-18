package com.vof;

import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * A world-aware position: stores a BlockPos AND the dimension it belongs to.
 * Used for all zone centers and teleport destinations so they work
 * across Overworld, Nether, End, and custom dimensions.
 *
 * GSON-friendly: stored as a simple flat object in the JSON config.
 */
public class ZoneLocation {

    public int    x, y, z;
    /** Dimension identifier, e.g. "minecraft:overworld", "minecraft:the_nether", "minecraft:the_end" */
    public String dimension;

    public ZoneLocation() {}

    public ZoneLocation(BlockPos pos, ServerWorld world) {
        this.x         = pos.getX();
        this.y         = pos.getY();
        this.z         = pos.getZ();
        this.dimension = world.getRegistryKey().getValue().toString();
    }

    /** Returns the BlockPos for this location. */
    public BlockPos toBlockPos() {
        return new BlockPos(x, y, z);
    }

    /**
     * Returns the ServerWorld for this location.
     * Falls back to Overworld if the dimension is not loaded / doesn't exist.
     */
    public ServerWorld getWorld(MinecraftServer server) {
        if (dimension == null) return server.getOverworld();
        RegistryKey<net.minecraft.world.World> key = RegistryKey.of(
                RegistryKeys.WORLD, Identifier.of(dimension));
        ServerWorld world = server.getWorld(key);
        return world != null ? world : server.getOverworld();
    }

    @Override
    public String toString() {
        return "(" + x + ", " + y + ", " + z + ") in " + dimension;
    }
}

package com.emman.immersivepetromachinery.crane;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/** P01 design contract. Pure validation, no world mutation or registry binding. */
public final class ServiceCranePlan {
    public record Cell(int x, int y, int z) {
        private Cell turn() { return new Cell(-z, y, x); }
    }

    public enum Front { SOUTH, WEST, NORTH, EAST }
    public enum Part { HEAVY, STEEL_SCAFFOLD, LIGHT, REDSTONE, AIR, OTHER, UNLOADED }
    public enum Result { READY, WRONG_TOOL, WRONG_FACE, INCOMPLETE, OBSTRUCTED, UNLOADED }

    /** Fixed root in model units. Joint rotations remain relative to the root. */
    public record Mount(String name, double x, double y, double z, int rollX, int yawY) {}
    public static final List<Mount> MOUNTS = List.of(
            new Mount("L1", -32.8, 68, -31.9, 180, 0),
            new Mount("L2", -32.8, 68, 48, 180, 0),
            new Mount("R1", 48.8, 68, -31.9, 180, 180),
            new Mount("R2", 48.8, 68, 48, 180, 180));
    public static final Cell CONSOLE = new Cell(5, 0, 5);
    private final Map<Cell, Part> requirements;

    public ServiceCranePlan() {
        Map<Cell, Part> cells = new LinkedHashMap<>();
        for (int x : new int[]{0, 5}) {
            for (int z : new int[]{1, 4, 7, 10}) {
                cells.put(new Cell(x, 0, z), Part.HEAVY);
                for (int y = 1; y <= 2; y++) cells.put(new Cell(x, y, z), Part.STEEL_SCAFFOLD);
            }
            for (int z = 1; z <= 10; z++) cells.put(new Cell(x, 3, z), Part.LIGHT);
            cells.put(new Cell(x, 4, 9), Part.HEAVY);
        }
        for (int x = 1; x <= 4; x++) {
            for (int z : new int[]{1, 10}) cells.put(new Cell(x, 3, z), Part.LIGHT);
            cells.put(new Cell(x, 4, 9), Part.LIGHT);
        }
        cells.put(CONSOLE, Part.REDSTONE);
        // Conservative rest envelope including overhang, aisle and console approach.
        for (int y = 0; y <= 5; y++)
            for (int z = 0; z <= 11; z++)
                for (int x = -1; x <= 5; x++)
                    cells.putIfAbsent(new Cell(x, y, z), Part.AIR);
        requirements = Map.copyOf(cells);
    }

    public Map<Cell, Part> requirements() { return requirements; }

    public static Cell world(Cell local, Cell trigger, Front front) {
        Cell delta = new Cell(local.x - CONSOLE.x, local.y - CONSOLE.y, local.z - CONSOLE.z);
        for (int i = 0; i < front.ordinal(); i++) delta = delta.turn();
        return new Cell(trigger.x + delta.x, trigger.y + delta.y, trigger.z + delta.z);
    }

    /** The clicked horizontal face determines the only permissible rotation. */
    public Result check(Cell trigger, Front face, boolean engineerHammer, Function<Cell, Part> read) {
        if (!engineerHammer) return Result.WRONG_TOOL;
        if (face == null) return Result.WRONG_FACE;
        Result result = Result.READY;
        for (var entry : requirements.entrySet()) {
            Part actual = Objects.requireNonNull(read.apply(world(entry.getKey(), trigger, face)));
            if (actual == Part.UNLOADED) return Result.UNLOADED;
            if (entry.getValue() == actual) continue;
            if (entry.getValue() != Part.AIR) result = Result.INCOMPLETE;
            else if (result == Result.READY) result = Result.OBSTRUCTED;
        }
        return result;
    }

    /** Consumes the restoration plan once per instance. No item drops or world I/O. */
    public static final class Formation {
        private Map<Cell, Part> original;

        private Formation(Map<Cell, Part> original) { this.original = Map.copyOf(original); }

        public synchronized Map<Cell, Part> dismantle() {
            var restore = original;
            original = Map.of();
            return restore;
        }
    }

    public Formation form(Cell trigger, Front face, boolean engineerHammer, Map<Cell, Part> snapshot) {
        var frozen = Map.copyOf(snapshot);
        var result = check(trigger, face, engineerHammer, p -> frozen.getOrDefault(p, Part.UNLOADED));
        if (result != Result.READY) throw new IllegalArgumentException(result.name());
        var original = new LinkedHashMap<Cell, Part>();
        requirements.forEach((p, part) -> {
            if (part != Part.AIR) original.put(world(p, trigger, face), part);
        });
        return new Formation(original);
    }
}

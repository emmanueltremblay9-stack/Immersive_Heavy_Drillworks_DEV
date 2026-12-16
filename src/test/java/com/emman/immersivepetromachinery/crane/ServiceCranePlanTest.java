package com.emman.immersivepetromachinery.crane;

import static com.emman.immersivepetromachinery.crane.ServiceCranePlan.*;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

public final class ServiceCranePlanTest {
    private static int checks;
    private static void expect(Object expected, Object actual) {
        if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
        checks++;
    }

    public static void main(String[] args) {
        var plan = new ServiceCranePlan();
        var trigger = new Cell(-35, 70, 48);
        var frontCells = new Cell[]{new Cell(-35,70,49), new Cell(-36,70,48),
                new Cell(-35,70,47), new Cell(-34,70,48)};
        var counts = new HashMap<Part, Integer>();
        plan.requirements().values().forEach(p -> counts.merge(p, 1, Integer::sum));
        expect(Map.of(Part.HEAVY, 10, Part.STEEL_SCAFFOLD, 16, Part.LIGHT, 32,
                Part.REDSTONE, 1, Part.AIR, 445), counts);
        expect(4, new HashSet<>(MOUNTS).size());
        expect(Part.REDSTONE, plan.requirements().get(CONSOLE));
        expect(Part.HEAVY, plan.requirements().get(new Cell(5,0,4)));
        var anchors = new HashSet<Cell>();
        for (Mount m : MOUNTS) {
            var cell = new Cell((int)Math.floor((m.x()+40)/16), (int)Math.floor((m.y()-16)/16),
                    (int)Math.floor((m.z()+88)/16));
            anchors.add(cell);
            expect(Part.LIGHT, plan.requirements().get(cell));
            expect(180, m.rollX());
            expect(cell.x() == 0 ? 0 : 180, m.yawY());
        }
        expect(java.util.Set.of(new Cell(0,3,3), new Cell(5,3,3),
                new Cell(0,3,8), new Cell(5,3,8)), anchors);
        for (Front front : Front.values()) {
            Map<Cell, Part> world = new HashMap<>();
            plan.requirements().forEach((p, part) -> world.put(world(p, trigger, front), part));
            expect(504, world.size());
            expect(trigger, world(CONSOLE, trigger, front));
            expect(frontCells[front.ordinal()], world(new Cell(5,0,6), trigger, front));
            expect(Part.AIR, world.get(frontCells[front.ordinal()]));
            expect(Part.AIR, world.get(world(new Cell(5,1,6), trigger, front)));
            expect(Result.READY, plan.check(trigger, front, true, world::get));
            expect(Result.WRONG_TOOL, plan.check(trigger, front, false, world::get));
            expect(Result.WRONG_FACE, plan.check(trigger, null, true, world::get));
            for (Front wrong : Front.values()) {
                if (wrong != front) expect(Result.INCOMPLETE,
                        plan.check(trigger, wrong, true, p -> world.getOrDefault(p, Part.AIR)));
            }
            var original = Map.copyOf(world);
            original.forEach((p, part) -> {
                world.put(p, part == Part.AIR ? Part.OTHER : Part.AIR);
                expect(part == Part.AIR ? Result.OBSTRUCTED : Result.INCOMPLETE,
                        plan.check(trigger, front, true, world::get));
                world.put(p, part);
            });
            world.put(trigger, Part.UNLOADED);
            expect(Result.UNLOADED, plan.check(trigger, front, true, world::get));
            world.put(trigger, Part.REDSTONE);
            expect(original, world);
            var formed = plan.form(trigger, front, true, world);
            world.remove(trigger);
            try {
                plan.form(trigger, front, true, world);
                throw new AssertionError("Missing console accepted");
            } catch (IllegalArgumentException e) {
                expect("UNLOADED", e.getMessage());
            }
            var required = new HashMap<>(original);
            required.values().removeIf(part -> part == Part.AIR);
            expect(required, formed.dismantle());
            expect(Map.of(), formed.dismantle());
        }
        System.out.println(checks + " service crane placement checks passed (pure Java)");
    }
}

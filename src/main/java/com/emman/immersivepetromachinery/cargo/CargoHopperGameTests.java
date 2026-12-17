package com.emman.immersivepetromachinery.cargo;

import blusunrize.immersiveengineering.api.tool.conveyor.ConveyorHandler;
import blusunrize.immersiveengineering.common.blocks.metal.ConveyorBlock;
import blusunrize.immersiveengineering.common.blocks.metal.ConveyorBeltBlockEntity;
import blusunrize.immersiveengineering.common.blocks.metal.conveyors.BasicConveyor;
import com.emman.immersivepetromachinery.ImmersivePetroMachinery;
import com.emman.immersivepetromachinery.registry.IPMBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** GameTest diagnostics; deliberately no Garage, native Digger or IEDCTR dependencies. */
@GameTestHolder(ImmersivePetroMachinery.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CargoHopperGameTests {
    private static final BlockPos MACHINE = new BlockPos(3, 1, 3);

    private CargoHopperGameTests() {
    }

    @GameTest(template = "cargo_lane", timeoutTicks = 100)
    public static void aligned_standard_ie_conveyor_receives_one_item(GameTestHelper helper) {
        CargoHopperBlockEntity hopper = placeHopper(helper, Direction.EAST, 2);
        placeStandardConveyor(helper, Direction.EAST, Direction.EAST);
        helper.assertTrue(hopper.transferOneToAdjacentConveyor(helper.getLevel()), "Aligned IE conveyor should accept");
        helper.assertValueEqual(1, hopper.getBufferForDiagnostics().getStackInSlot(0).getCount(), "Stored remainder");
        helper.assertValueEqual(1, nearbyIron(helper), "One emitted item, no duplication");
        helper.succeed();
    }

    @GameTest(template = "cargo_lane", timeoutTicks = 100)
    public static void blocked_output_holds_buffer_then_resumes(GameTestHelper helper) {
        CargoHopperBlockEntity hopper = placeHopper(helper, Direction.EAST, 2);
        helper.assertFalse(hopper.transferOneToAdjacentConveyor(helper.getLevel()), "Missing belt must block");
        placeStandardConveyor(helper, Direction.EAST, Direction.NORTH);
        helper.assertFalse(hopper.transferOneToAdjacentConveyor(helper.getLevel()), "Wrong direction must block");
        helper.assertValueEqual(2, hopper.getBufferForDiagnostics().getStackInSlot(0).getCount(), "Blocked inventory");
        helper.assertValueEqual(0, nearbyIron(helper), "Blocked emission");
        placeStandardConveyor(helper, Direction.EAST, Direction.EAST);
        helper.assertTrue(hopper.transferOneToAdjacentConveyor(helper.getLevel()), "Restored output must resume");
        helper.assertValueEqual(1, hopper.getBufferForDiagnostics().getStackInSlot(0).getCount(), "After recovery");
        helper.assertValueEqual(1, nearbyIron(helper), "Exactly one item after recovery");
        helper.succeed();
    }

    @GameTest(template = "cargo_lane", timeoutTicks = 100)
    public static void all_four_horizontal_rotations_preserve_alignment(GameTestHelper helper) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            CargoHopperBlockEntity hopper = placeHopper(helper, direction, 1);
            placeStandardConveyor(helper, direction, direction);
            helper.assertTrue(hopper.transferOneToAdjacentConveyor(helper.getLevel()), "Rotation " + direction);
            helper.assertTrue(hopper.getBufferForDiagnostics().getStackInSlot(0).isEmpty(), "Empty after " + direction);
            helper.assertValueEqual(1, nearbyIron(helper), "Output count for " + direction);
            helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                    new AABB(helper.absolutePos(MACHINE)).inflate(3))
                    .forEach(ItemEntity::discard);
            helper.getLevel().removeBlock(helper.absolutePos(MACHINE).relative(direction), false);
        }
        helper.succeed();
    }

    @GameTest(template = "cargo_lane", timeoutTicks = 100)
    public static void ordinary_inventory_nbt_round_trip_is_lossless(GameTestHelper helper) {
        CargoHopperBlockEntity hopper = placeHopper(helper, Direction.SOUTH, 5);
        ServerLevel level = helper.getLevel();
        CompoundTag saved = hopper.saveWithFullMetadata(level.registryAccess());
        CargoHopperBlockEntity reloaded = new CargoHopperBlockEntity(hopper.getBlockPos(), hopper.getBlockState());
        reloaded.loadWithComponents(saved, level.registryAccess());
        helper.assertValueEqual(5, reloaded.getBufferForDiagnostics().getStackInSlot(0).getCount(), "Reload count");
        helper.assertTrue(reloaded.getBufferForDiagnostics().getStackInSlot(0).is(Items.IRON_INGOT), "Reload ID");
        helper.assertValueEqual(0, nearbyIron(helper), "No entity created by save/load");
        helper.succeed();
    }

    @GameTest(template = "cargo_lane", timeoutTicks = 100)
    public static void input_only_side_capability_cannot_bypass_belt(GameTestHelper helper) {
        CargoHopperBlockEntity hopper = placeHopper(helper, Direction.NORTH, 0);
        helper.assertTrue(hopper.inputCapability(Direction.UP) != null, "Top input exists");
        helper.assertTrue(hopper.inputCapability(Direction.NORTH) == null, "Front capability is absent");
        helper.assertTrue(hopper.inputCapability(Direction.DOWN) == null, "Bottom capability is absent");
        var handler = hopper.inputCapability(Direction.UP);
        helper.assertTrue(handler != null, "Input still exists");
        helper.assertTrue(handler.insertItem(0, new ItemStack(Items.IRON_INGOT, 2), false).isEmpty(),
                "Insert two items");
        helper.assertTrue(handler.extractItem(0, 2, false).isEmpty(), "Extraction denied");
        helper.assertValueEqual(2, hopper.getBufferForDiagnostics().getStackInSlot(0).getCount(), "Buffer unchanged");
        helper.succeed();
    }

    /**
     * End-to-end runtime witness: insert through the registered NeoForge
     * capability, leave the output disconnected for several real ticker
     * intervals, then align two actual adjacent IE BasicConveyors.
     *
     * The transfer method is deliberately NEVER called from this test:
     * the block entity ticker must move the item into the first IE belt,
     * and the IE collision transport must carry it onto the second belt.
     */
    @GameTest(template = "cargo_lane", timeoutTicks = 180)
    public static void registered_input_and_real_ticker_hold_then_deliver_to_downstream_ie_belt(GameTestHelper helper) {
        BlockPos machinePos = helper.absolutePos(MACHINE);
        BlockPos firstBeltPos = machinePos.relative(Direction.EAST);
        BlockPos downstreamBeltPos = firstBeltPos.relative(Direction.EAST);
        CargoHopperBlockEntity hopper = placeHopper(helper, Direction.EAST, 0);

        var input = helper.getLevel().getCapability(
                Capabilities.ItemHandler.BLOCK, machinePos, Direction.UP);
        helper.assertTrue(input != null, "Cargo Hopper top input capability must be registered");
        helper.assertTrue(helper.getLevel().getCapability(
                        Capabilities.ItemHandler.BLOCK, machinePos, Direction.EAST) == null,
                "Output face must not expose a bypass inventory");
        ItemStack remainder = input.insertItem(0, new ItemStack(Items.IRON_INGOT), false);
        helper.assertTrue(remainder.isEmpty(), "Registered input should accept the item");
        helper.assertValueEqual(1, hopper.getBufferForDiagnostics().getStackInSlot(0).getCount(),
                "Inserted cargo must reside in the hopper");

        helper.startSequence()
                .thenExecuteAfter(25, () -> {
                    helper.assertValueEqual(1, hopper.getBufferForDiagnostics().getStackInSlot(0).getCount(),
                            "Disconnected output must conserve cargo across at least three transfer ticks");
                    helper.assertValueEqual(0, nearbyIron(helper),
                            "Disconnected output must not release cargo as an item entity");

                    placeStandardConveyor(helper, Direction.EAST, Direction.EAST);
                    helper.getLevel().setBlockAndUpdate(
                            downstreamBeltPos,
                            ConveyorHandler.getBlock(BasicConveyor.TYPE).defaultBlockState()
                                    .setValue(ConveyorBlock.FACING, Direction.EAST));
                    helper.assertTrue(helper.getLevel().getBlockEntity(firstBeltPos)
                                    instanceof ConveyorBeltBlockEntity<?>,
                            "The adjacent receiver must be a real IE conveyor block entity");
                    helper.assertTrue(helper.getLevel().getBlockEntity(downstreamBeltPos)
                                    instanceof ConveyorBeltBlockEntity<?>,
                            "The downstream block must be a second real IE conveyor");
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(hopper.getBufferForDiagnostics().getStackInSlot(0).isEmpty(),
                            "Automatic server ticker did not discharge the buffered cargo");
                    helper.assertTrue(helper.getLevel().getEntitiesOfClass(
                                    ItemEntity.class, new AABB(downstreamBeltPos))
                                    .stream().anyMatch(item -> item.getItem().is(Items.IRON_INGOT)),
                            "The real IE belts have not transported the item onto the downstream belt");
                })
                .thenExecute(() -> {
                    helper.assertValueEqual(0, hopper.getBufferForDiagnostics().getStackInSlot(0).getCount(),
                            "Buffer must be empty following ticker-driven transfer");
                    helper.assertValueEqual(1, nearbyIron(helper),
                            "Exactly one item must exist downstream: no loss or duplication");
                })
                .thenSucceed();
    }

    @GameTest(template = "cargo_lane", timeoutTicks = 150)
    public static void one_uuid_across_stop_resume_seam_and_downstream(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(MACHINE);
        Direction out = Direction.EAST;
        var hopper = placeHopper(helper, out, 1);
        placeStandardConveyor(helper, out, out);
        level.setBlockAndUpdate(origin.relative(out, 2), level.getBlockState(origin.relative(out)));
        ItemEntity[] tracked = new ItemEntity[1];
        double[] frozen = new double[1];
        helper.startSequence().thenWaitUntil(() -> {
            var items = level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(3));
            helper.assertTrue(items.size() == 1 && items.getFirst().getPersistentData().contains(CargoTransit.TAG),
                    "Expected one actual entity inside R61");
            tracked[0] = items.getFirst();
        }).thenExecuteAfter(5, () -> {
            frozen[0] = tracked[0].getX();
            helper.assertTrue(frozen[0] > CargoTransit.point(origin,out,0).x && frozen[0] < origin.getX()+1,
                    "No forward travel inside hopper");
            placeStandardConveyor(helper, out, Direction.NORTH);
        }).thenExecuteAfter(12, () -> {
            helper.assertTrue(Math.abs(tracked[0].getX()-frozen[0]) < 1e-6, "Misaligned belt failed to stop");
            helper.assertValueEqual(1, nearbyIron(helper), "Count during pause");
            placeStandardConveyor(helper, out, out);
        }).thenWaitUntil(() -> helper.assertTrue(tracked[0].getX() >= origin.getX()+1, "No seam crossing"))
          .thenExecute(() -> {
              helper.assertTrue(tracked[0].getX() < origin.getX()+1.13, "Skipped to receiver center");
              helper.assertFalse(tracked[0].getPersistentData().contains(CargoTransit.TAG), "Route still active");
          }).thenWaitUntil(() -> helper.assertTrue(tracked[0].getX() >= origin.getX()+2, "No downstream arrival"))
          .thenExecute(() -> {
              helper.assertTrue(level.getEntity(tracked[0].getUUID()) == tracked[0], "Replaced entity");
              helper.assertValueEqual(1, nearbyIron(helper), "Loss or duplication");
              helper.assertTrue(hopper.getBufferForDiagnostics().getStackInSlot(0).isEmpty(), "Residual cargo");
          }).thenSucceed();
    }

    /** Serialize the real in-flight item, remove it and restore its NBT while disconnected.
     * This checks the save format inside one server, not a whole process restart. */
    @GameTest(template = "cargo_lane", timeoutTicks = 180)
    public static void removed_belt_preserves_saved_transit_until_restored(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Direction out = Direction.SOUTH;
        BlockPos origin = helper.absolutePos(MACHINE);
        var hopper = placeHopper(helper, out, 1);
        placeStandardConveyor(helper, out, out);
        level.setBlockAndUpdate(origin.south(2), level.getBlockState(origin.south()));
        class Witness {
            ItemEntity item;
            CompoundTag nbt = new CompoundTag();
            java.util.UUID id;
            double stopped;
            void check() {
                helper.assertTrue(level.getEntity(id) == item && item.isAlive(), "Missing transit UUID");
                helper.assertValueEqual(1, nearbyIron(helper), "Iron conservation across reload");
                for (int i = 0; i < hopper.getBufferForDiagnostics().getSlots(); ++i)
                    helper.assertTrue(hopper.getBufferForDiagnostics().getStackInSlot(i).isEmpty(), "Duplicate buffer");
            }
        }
        Witness w = new Witness();
        helper.startSequence().thenWaitUntil(() -> {
            var items = level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(3),
                    item -> item.getPersistentData().contains(CargoTransit.TAG));
            helper.assertTrue(items.size() == 1, "No unique transit");
            w.item = items.getFirst();
            w.id = w.item.getUUID();
        }).thenExecuteAfter(7, () -> {
            w.check();
            w.stopped = w.item.getZ();
            helper.assertTrue(w.stopped > CargoTransit.point(origin, out, 0).z &&
                    w.stopped < origin.getZ()+1, "Removal outside active route");
            level.removeBlock(origin.south(), false);
        }).thenExecuteAfter(12, () -> {
            w.check();
            helper.assertTrue(w.item.getZ() == w.stopped, "Movement without a receiver");
            helper.assertTrue(w.item.save(w.nbt), "Could not persist cargo");
            w.item.discard();
        }).thenExecuteAfter(2, () -> {
            helper.assertValueEqual(0, nearbyIron(helper), "Previous entity still present");
            w.item = new ItemEntity(net.minecraft.world.entity.EntityType.ITEM, level);
            w.item.load(w.nbt);
            helper.assertTrue(level.addFreshEntity(w.item), "Could not restore transit");
            w.check();
        }).thenExecuteAfter(12, () -> {
            w.check();
            helper.assertTrue(w.item.getZ() == w.stopped && w.item.getPersistentData().contains(CargoTransit.TAG),
                    "Saved route drifted or detached");
            placeStandardConveyor(helper, out, out);
        }).thenExecuteAfter(1, () -> {
            w.check();
            double delta = w.item.getZ() - w.stopped;
            helper.assertTrue(delta >= 0 && delta <= .116, "Jump on reconnect");
        }).thenWaitUntil(() -> helper.assertTrue(w.item.getZ() >= origin.getZ()+1, "Stuck before seam"))
          .thenExecute(() -> {
              w.check();
              helper.assertTrue(w.item.getZ() < origin.getZ()+1.116 &&
                      !w.item.getPersistentData().contains(CargoTransit.TAG), "Bad seam handoff");
          }).thenWaitUntil(() -> helper.assertTrue(w.item.getZ() >= origin.getZ()+2, "Missing downstream arrival"))
          .thenExecute(w::check).thenSucceed();
    }

    private static CargoHopperBlockEntity placeHopper(GameTestHelper helper, Direction output, int iron) {
        BlockPos pos = helper.absolutePos(MACHINE);
        BlockState state = IPMBlocks.CARGO_HOPPER.get().defaultBlockState()
                .setValue(CargoHopperBlock.FACING, output);
        helper.getLevel().setBlockAndUpdate(pos, state);
        if (!(helper.getLevel().getBlockEntity(pos) instanceof CargoHopperBlockEntity hopper)) {
            throw new IllegalStateException("No R61 Cargo Hopper block entity");
        }
        if (iron > 0) {
            hopper.getBufferForDiagnostics().setStackInSlot(0, new ItemStack(Items.IRON_INGOT, iron));
        }
        return hopper;
    }

    private static void placeStandardConveyor(GameTestHelper helper, Direction output, Direction beltFacing) {
        BlockPos belt = helper.absolutePos(MACHINE).relative(output);
        BlockState standardIeBelt = ConveyorHandler.getBlock(BasicConveyor.TYPE).defaultBlockState()
                .setValue(ConveyorBlock.FACING, beltFacing);
        helper.getLevel().setBlockAndUpdate(belt, standardIeBelt);
    }

    private static int nearbyIron(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(
                ItemEntity.class, new AABB(helper.absolutePos(MACHINE)).inflate(3))
                .stream().filter(item -> item.getItem().is(Items.IRON_INGOT))
                .mapToInt(item -> item.getItem().getCount()).sum();
    }
}

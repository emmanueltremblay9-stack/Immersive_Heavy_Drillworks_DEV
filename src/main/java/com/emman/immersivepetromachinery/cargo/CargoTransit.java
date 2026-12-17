package com.emman.immersivepetromachinery.cargo;

import blusunrize.immersiveengineering.api.tool.conveyor.ConveyorHandler.ConveyorDirection;
import blusunrize.immersiveengineering.common.blocks.metal.ConveyorBeltBlockEntity;
import blusunrize.immersiveengineering.common.blocks.metal.ConveyorBlock;
import blusunrize.immersiveengineering.common.blocks.metal.conveyors.BasicConveyor;
import com.emman.immersivepetromachinery.ImmersivePetroMachinery;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/** One real IE deployment, intercepted synchronously before tracking starts. */
@EventBusSubscriber(modid = ImmersivePetroMachinery.MOD_ID)
public final class CargoTransit {
    static final String TAG = "immersive_petro_machinery:r61_transit";
    // First exposed section past the filter wall, ending at the IE boundary.
    static final double LENGTH = (105.44 - 66.0) / 16;
    private static final ThreadLocal<CargoTransit> ACTIVE = new ThreadLocal<>();
    private final ServerLevel level;
    private final BlockPos origin;
    private final Direction facing;
    private final ItemStack offer;
    private ItemEntity deployed;

    private CargoTransit(ServerLevel level, BlockPos origin, Direction facing, ItemStack offer) {
        this.level = level;
        this.origin = origin;
        this.facing = facing;
        this.offer = offer;
    }

    static boolean ready(ServerLevel level, BlockPos origin, Direction facing) {
        BlockPos pos = origin.relative(facing);
        if (!level.hasChunkAt(pos) || !level.hasChunkAt(origin.relative(facing, -2))) return false;
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ConveyorBlock block) || block.getType() != BasicConveyor.TYPE
                || state.getValue(ConveyorBlock.FACING) != facing
                || !(level.getBlockEntity(pos) instanceof ConveyorBeltBlockEntity<?> belt)) return false;
        var conveyor = belt.getConveyorInstance();
        return conveyor != null && conveyor.getConveyorDirection() == ConveyorDirection.HORIZONTAL
                && conveyor.isActive() && !conveyor.isBlocked() && !conveyor.isOutputBlocked();
    }

    static Vec3 point(BlockPos origin, Direction facing, double progress) {
        return Vec3.atBottomCenterOf(origin).add(0, .125, 0)
                .relative(facing, .5 - LENGTH + progress);
    }

    static boolean entryClear(ServerLevel level, BlockPos origin, Direction facing) {
        Vec3 start = point(origin, facing, 0);
        return ACTIVE.get() == null && level.noCollision(AABB.ofSize(start.add(0,.125,0), .25,.249,.25))
                && level.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(start,.6,.6,.6)).isEmpty();
    }

    static boolean deploy(ServerLevel level, BlockPos pos, Direction facing, IItemHandler receiver,
                          ItemStackHandler buffer, int slot) {
        CargoTransit context = new CargoTransit(level, pos, facing, buffer.extractItem(slot, 1, false));
        ACTIVE.set(context);
        try {
            receiver.insertItem(0, context.offer.copy(), false);
        } finally {
            ACTIVE.remove();
            // IE 194 ignores addFreshEntity's boolean. A cancelled join must roll back.
            if (context.deployed == null || level.getEntity(context.deployed.getUUID()) != context.deployed)
                buffer.insertItem(slot, context.offer, false);
        }
        return context.deployed != null && level.getEntity(context.deployed.getUUID()) == context.deployed;
    }

    @SubscribeEvent
    public static void join(EntityJoinLevelEvent event) {
        CargoTransit c = ACTIVE.get();
        if (c == null || c.deployed != null || event.getLevel() != c.level
                || !(event.getEntity() instanceof ItemEntity item)
                || !ItemStack.matches(c.offer, item.getItem())
                || item.position().distanceToSqr(Vec3.atBottomCenterOf(c.origin.relative(c.facing))
                        .add(0,.1875,0)) > 1e-8) return;
        c.deployed = item;
        CompoundTag route = new CompoundTag();
        route.putLong("Origin", c.origin.asLong());
        route.putInt("Facing", c.facing.get3DDataValue());
        item.getPersistentData().put(TAG, route);
        item.setNeverPickUp();
        item.setNoGravity(true);
        item.setPos(point(c.origin,c.facing,0));
    }

    @SubscribeEvent
    public static void advance(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof ItemEntity item) || !(item.level() instanceof ServerLevel level)
                || !item.getPersistentData().contains(TAG)) return;
        CompoundTag route = item.getPersistentData().getCompound(TAG);
        BlockPos origin = BlockPos.of(route.getLong("Origin"));
        Direction facing = Direction.from3DDataValue(route.getInt("Facing"));
        event.setCanceled(true);
        // The normal item tracker interval can span almost the entire internal belt.
        // Request a position update while moving and once when the route stalls.
        if (item.getDeltaMovement().lengthSqr() > 0) item.hasImpulse = true;
        item.setDeltaMovement(Vec3.ZERO);
        if (!level.hasChunkAt(origin)) return;
        if (!(level.getBlockEntity(origin) instanceof CargoHopperBlockEntity machine)
                || machine.getBlockState().getValue(CargoHopperBlock.FACING) != facing) {
            release(item);
            return;
        }
        if (!ready(level, origin, facing)) return;
        var belt = (ConveyorBeltBlockEntity<?>)level.getBlockEntity(origin.relative(facing));
        Vec3 motion = belt.getConveyorInstance().getDirection(item, false);
        double next = route.getDouble("Travel") + motion.horizontalDistance();
        Vec3 p = point(origin, facing, next);
        if (!level.noCollision(item, AABB.ofSize(p.add(0,.125,0),.25,.249,.25))) return;
        machine.moved(level);
        item.hasImpulse = true;
        item.setDeltaMovement(motion);
        item.setPos(p);
        route.putDouble("Travel", next);
        if (next >= LENGTH) release(item);
    }

    private static void release(ItemEntity item) {
        item.getPersistentData().remove(TAG);
        item.setNoGravity(false);
        item.setNoPickUpDelay();
    }
}

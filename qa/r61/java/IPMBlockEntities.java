package com.emman.immersivepetromachinery.registry;

import com.emman.immersivepetromachinery.ImmersivePetroMachinery;
import com.emman.immersivepetromachinery.cargo.CargoHopperBlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class IPMBlockEntities {
    private IPMBlockEntities() {}
    public static final DeferredRegister<BlockEntityType<?>> TYPES =
            DeferredRegister.create(BuiltInRegistries.BLOCK_ENTITY_TYPE, ImmersivePetroMachinery.MOD_ID);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CargoHopperBlockEntity>> CARGO_HOPPER =
            TYPES.register("cargo_hopper",
                    () -> BlockEntityType.Builder.of(CargoHopperBlockEntity::new, IPMBlocks.CARGO_HOPPER.get()).build(null));
}

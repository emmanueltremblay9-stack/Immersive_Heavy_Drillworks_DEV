package com.emman.immersivepetromachinery.registry;

import com.emman.immersivepetromachinery.ImmersivePetroMachinery;
import com.emman.immersivepetromachinery.cargo.CargoHopperBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class IPMBlocks {
    private IPMBlocks() {}
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ImmersivePetroMachinery.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ImmersivePetroMachinery.MOD_ID);
    public static final DeferredBlock<CargoHopperBlock> CARGO_HOPPER =
            BLOCKS.registerBlock("cargo_hopper", CargoHopperBlock::new,
                    BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                            .requiresCorrectToolForDrops().strength(4.0F, 6.0F).sound(SoundType.METAL));
    static {
        ITEMS.registerSimpleBlockItem(CARGO_HOPPER);
    }
}

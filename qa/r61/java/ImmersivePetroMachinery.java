package com.emman.immersivepetromachinery;

import com.emman.immersivepetromachinery.registry.IPMBlocks;
import com.emman.immersivepetromachinery.registry.IPMBlockEntities;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/** Isolated private profile. Use only in a new world without the full mod. */
@Mod(ImmersivePetroMachinery.MOD_ID)
public final class ImmersivePetroMachinery {
    public static final String MOD_ID = "immersive_petro_machinery";

    public ImmersivePetroMachinery(IEventBus bus) {
        IPMBlocks.BLOCKS.register(bus);
        IPMBlocks.ITEMS.register(bus);
        IPMBlockEntities.TYPES.register(bus);
        bus.addListener(ImmersivePetroMachinery::registerInput);
    }

    private static void registerInput(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,
                IPMBlockEntities.CARGO_HOPPER.get(), (hopper, side) -> hopper.inputCapability(side));
    }
}

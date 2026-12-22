package dev.studworks;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import dev.studworks.network.SWNetwork;
import dev.studworks.registry.SWRegistry;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

/**
 * Studworks: toy building bricks at brick scale, built from imported set instructions step by step (docs/DESIGN.md).
 */
@Mod(Studworks.MODID)
public class Studworks {
    public static final String MODID = "studworks";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Studworks(IEventBus modBus, ModContainer container) {
        SWRegistry.register(modBus);
        dev.studworks.port.transfer.Capabilities.register(modBus);
        SWNetwork.register(modBus);
    }
}

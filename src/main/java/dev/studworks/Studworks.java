package dev.studworks;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import dev.studworks.network.SWNetwork;
import dev.studworks.registry.SWRegistry;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.common.Mod;

/**
 * Studworks: toy building bricks at brick scale, built from imported set instructions step by step (docs/DESIGN.md).
 */
@Mod(Studworks.MODID)
public class Studworks {
    public static final String MODID = "studworks";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Studworks() {
        IEventBus modBus = net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.get().getModEventBus();
        ModContainer container = net.minecraftforge.fml.ModLoadingContext.get().getActiveContainer();
        dev.studworks.legacy.Lifecycle.install(modBus, container);
        SWRegistry.register(modBus);
        dev.studworks.port.transfer.Capabilities.register(modBus);
        SWNetwork.register(modBus);
        net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> new dev.studworks.client.StudworksClient(modBus));
    }
}

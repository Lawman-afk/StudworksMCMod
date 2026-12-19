package dev.studworks.client;

import dev.studworks.Studworks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

/** The client's side of the mod. */
@Mod(value = Studworks.MODID, dist = Dist.CLIENT)
public class StudworksClient {
    public StudworksClient(IEventBus modBus) {
        DevRuns.register();                                     // the dev test runs leave the user's mouse and windows alone
    }
}

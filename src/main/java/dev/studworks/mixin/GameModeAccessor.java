package dev.studworks.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The pause after breaking a block (5 ticks in creative), so taking a piece pauses breaking the same way (client.Placing). */
@Mixin(MultiPlayerGameMode.class)
public interface GameModeAccessor {
    @Accessor("destroyDelay")
    void studworks$setDestroyDelay(int ticks);
}

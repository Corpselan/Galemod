package gale.engine.mixin.accessor;

import net.minecraft.entity.projectile.EntityFishHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whether the bobber is stuck in a block (AutoRodNew reels it in then). */
@Mixin(EntityFishHook.class)
public interface EntityFishHookAccessor {
   @Accessor("inGround") boolean gale$isInGround();
}

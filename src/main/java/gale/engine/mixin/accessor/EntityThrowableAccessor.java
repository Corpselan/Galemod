package gale.engine.mixin.accessor;

import net.minecraft.block.Block;
import net.minecraft.entity.projectile.EntityThrowable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Private EntityThrowable state ProjectileSimulator copies (Augustus added getters for it). */
@Mixin(EntityThrowable.class)
public interface EntityThrowableAccessor {
   @Accessor("xTile") int gale$getXTile();
   @Accessor("yTile") int gale$getYTile();
   @Accessor("zTile") int gale$getZTile();
   @Accessor("inTile") Block gale$getInTile();
   @Accessor("inGround") boolean gale$isInGround();
   @Accessor("ticksInGround") int gale$getTicksInGround();
   @Accessor("ticksInAir") int gale$getTicksInAir();
   @Invoker("getGravityVelocity") float gale$getGravityVelocity();
}

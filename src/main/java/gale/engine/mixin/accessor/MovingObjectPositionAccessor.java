package gale.engine.mixin.accessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import net.minecraft.util.MovingObjectPosition;

/** Private MovingObjectPosition members Augustus's code uses (made public in Augustus's patched vanilla). */
@Mixin(MovingObjectPosition.class)
public interface MovingObjectPositionAccessor {
   @Accessor("blockPos")
   void gale$setBlockPos(net.minecraft.util.BlockPos value);
}

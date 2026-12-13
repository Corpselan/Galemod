package gale.engine.mixin.accessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import net.minecraft.client.entity.EntityOtherPlayerMP;

/** Private EntityOtherPlayerMP members Augustus's code uses (made public in Augustus's patched vanilla). */
@Mixin(EntityOtherPlayerMP.class)
public interface EntityOtherPlayerMPAccessor {
   @Accessor("otherPlayerMPX")
   double gale$getOtherPlayerMPX();

   @Accessor("otherPlayerMPY")
   double gale$getOtherPlayerMPY();

   @Accessor("otherPlayerMPZ")
   double gale$getOtherPlayerMPZ();

   @Accessor("otherPlayerMPPosRotationIncrements")
   int gale$getOtherPlayerMPPosRotationIncrements();

   @Accessor("otherPlayerMPPosRotationIncrements")
   void gale$setOtherPlayerMPPosRotationIncrements(int value);
}

package gale.engine.mixin.accessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import net.minecraft.entity.EntityLivingBase;

/** Private EntityLivingBase members Augustus's code uses (made public in Augustus's patched vanilla). */
@Mixin(EntityLivingBase.class)
public interface EntityLivingBaseAccessor {
   @Accessor("jumpTicks")
   int gale$getJumpTicks();

   @Accessor("jumpTicks")
   void gale$setJumpTicks(int value);

   @Accessor("newPosRotationIncrements")
   int gale$getNewPosRotationIncrements();

   @Accessor("newPosRotationIncrements")
   void gale$setNewPosRotationIncrements(int value);

   @Accessor("newPosX")
   double gale$getNewPosX();

   @Accessor("newPosY")
   double gale$getNewPosY();

   @Accessor("newPosZ")
   double gale$getNewPosZ();

   @Accessor("isJumping")
   boolean gale$getIsJumping();

   @Accessor("isJumping")
   void gale$setIsJumping(boolean value);

   @Invoker("getJumpUpwardsMotion")
   float gale$invokeGetJumpUpwardsMotion();
}

package gale.engine.mixin.accessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import net.minecraft.client.entity.EntityPlayerSP;

/** Private EntityPlayerSP members Augustus's code uses (made public in Augustus's patched vanilla). */
@Mixin(EntityPlayerSP.class)
public interface EntityPlayerSPAccessor {
   @Accessor("lastReportedYaw")
   float gale$getLastReportedYaw();

   @Accessor("lastReportedYaw")
   void gale$setLastReportedYaw(float value);

   @Accessor("lastReportedPitch")
   float gale$getLastReportedPitch();

   @Accessor("lastReportedPitch")
   void gale$setLastReportedPitch(float value);

   @Accessor("lastReportedPosX")
   double gale$getLastReportedPosX();

   @Accessor("lastReportedPosX")
   void gale$setLastReportedPosX(double value);

   @Accessor("lastReportedPosY")
   void gale$setLastReportedPosY(double value);

   @Accessor("lastReportedPosZ")
   void gale$setLastReportedPosZ(double value);

   @Accessor("lastReportedPosY")
   double gale$getLastReportedPosY();

   @Accessor("lastReportedPosZ")
   double gale$getLastReportedPosZ();

   @Accessor("serverSprintState")
   boolean gale$getServerSprintState();

   @Accessor("serverSprintState")
   void gale$setServerSprintState(boolean value);

   @Accessor("serverSneakState")
   boolean gale$getServerSneakState();

   @Accessor("serverSneakState")
   void gale$setServerSneakState(boolean value);

   @Accessor("positionUpdateTicks")
   int gale$getPositionUpdateTicks();

   @Accessor("positionUpdateTicks")
   void gale$setPositionUpdateTicks(int value);
}

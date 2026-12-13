package gale.engine.mixin.accessor;

import net.minecraft.network.play.server.S12PacketEntityVelocity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** S12's motion (private in vanilla; Augustus's Velocity modes change it). */
@Mixin(S12PacketEntityVelocity.class)
public interface S12PacketEntityVelocityAccessor {
   @Accessor("motionX")
   void gale$setMotionX(int value);

   @Accessor("motionY")
   void gale$setMotionY(int value);

   @Accessor("motionZ")
   void gale$setMotionZ(int value);
}

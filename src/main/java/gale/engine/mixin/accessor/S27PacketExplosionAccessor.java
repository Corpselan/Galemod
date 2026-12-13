package gale.engine.mixin.accessor;

import net.minecraft.network.play.server.S27PacketExplosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** S27's knockback (private in vanilla; Augustus's Velocity modes change it). */
@Mixin(S27PacketExplosion.class)
public interface S27PacketExplosionAccessor {
   @Accessor("field_149152_f")
   void gale$setMotionX(float value);

   @Accessor("field_149153_g")
   void gale$setMotionY(float value);

   @Accessor("field_149159_h")
   void gale$setMotionZ(float value);
}

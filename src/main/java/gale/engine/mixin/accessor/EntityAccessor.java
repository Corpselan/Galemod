package gale.engine.mixin.accessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import net.minecraft.entity.Entity;

/** Private Entity members Augustus's code uses (made public in Augustus's patched vanilla). */
@Mixin(Entity.class)
public interface EntityAccessor {
   @Accessor("isInWeb")
   boolean gale$getIsInWeb();

   @Accessor("isInWeb")
   void gale$setIsInWeb(boolean value);

   @Accessor("firstUpdate")
   boolean gale$getFirstUpdate();

   @Accessor("firstUpdate")
   void gale$setFirstUpdate(boolean value);

   @Invoker("getVectorForRotation")
   net.minecraft.util.Vec3 gale$invokeGetVectorForRotation(float pitch, float yaw);
}

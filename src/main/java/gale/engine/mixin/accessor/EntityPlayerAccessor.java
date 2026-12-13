package gale.engine.mixin.accessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import net.minecraft.entity.player.EntityPlayer;

/** Private EntityPlayer members Augustus's code uses (made public in Augustus's patched vanilla). */
@Mixin(EntityPlayer.class)
public interface EntityPlayerAccessor {
   @Accessor("speedInAir")
   float gale$getSpeedInAir();

   @Accessor("speedInAir")
   void gale$setSpeedInAir(float value);

   @Accessor("itemInUseCount")
   int gale$getItemInUseCount();

   @Accessor("itemInUseCount")
   void gale$setItemInUseCount(int value);
}

package gale.engine.mixin.accessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import net.minecraft.client.renderer.entity.RenderManager;

/** Private RenderManager members Augustus's code uses (made public in Augustus's patched vanilla). */
@Mixin(RenderManager.class)
public interface RenderManagerAccessor {
   @Accessor("renderPosX")
   double gale$getRenderPosX();

   @Accessor("renderPosY")
   double gale$getRenderPosY();

   @Accessor("renderPosZ")
   double gale$getRenderPosZ();
}

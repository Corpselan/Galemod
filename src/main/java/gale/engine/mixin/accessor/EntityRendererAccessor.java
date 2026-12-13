package gale.engine.mixin.accessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import net.minecraft.client.renderer.EntityRenderer;

/** Private EntityRenderer members Augustus's code uses (made public in Augustus's patched vanilla). */
@Mixin(EntityRenderer.class)
public interface EntityRendererAccessor {
   @Accessor("pointedEntity")
   net.minecraft.entity.Entity gale$getPointedEntity();

   @Accessor("pointedEntity")
   void gale$setPointedEntity(net.minecraft.entity.Entity value);
}

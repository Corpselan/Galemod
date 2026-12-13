package gale.engine.mixin.accessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import net.minecraft.client.renderer.WorldRenderer;

/** Private WorldRenderer members Augustus's code uses (made public in Augustus's patched vanilla). */
@Mixin(WorldRenderer.class)
public interface WorldRendererAccessor {
   @Accessor("isDrawing")
   boolean gale$getIsDrawing();
}

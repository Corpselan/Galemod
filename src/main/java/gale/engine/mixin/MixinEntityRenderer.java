package gale.engine.mixin;

import gale.engine.hook.EngineHooks;
import net.minecraft.client.renderer.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Augustus's camera (frames are drawn from the camera angles, not the server rotation) and its mouse-move event. */
@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer {
   @Inject(method = "renderWorld", at = @At("HEAD"))
   private void gale$renderWorldStart(float partialTicks, long finishTimeNano, CallbackInfo ci) {
      EngineHooks.onRenderWorldStart();
   }

   @Inject(method = "updateCameraAndRender", at = @At("TAIL"))
   private void gale$frameRendered(float partialTicks, long nanoTime, CallbackInfo ci) {
      EngineHooks.onFrameRendered();
   }

   @Inject(method = "updateCameraAndRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/MouseHelper;mouseXYChange()V", shift = At.Shift.AFTER))
   private void gale$mouseMovePre(float partialTicks, long nanoTime, CallbackInfo ci) {
      EngineHooks.onMouseMovePre(partialTicks);
   }

   @Inject(method = "updateCameraAndRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/EntityPlayerSP;setAngles(FF)V", shift = At.Shift.AFTER))
   private void gale$mouseMovePost(float partialTicks, long nanoTime, CallbackInfo ci) {
      EngineHooks.onMouseMovePost(partialTicks);
   }
}

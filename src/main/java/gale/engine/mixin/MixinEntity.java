package gale.engine.mixin;

import gale.engine.hook.EngineHooks;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The local player's mouse look (camera), strafing (EventMove) and moves (EventMoveEntity), as in Augustus. */
@Mixin(Entity.class)
public abstract class MixinEntity {
   @Inject(method = "setAngles", at = @At("HEAD"), cancellable = true)
   private void gale$setAngles(float yaw, float pitch, CallbackInfo ci) {
      if (EngineHooks.onSetAngles((Entity)(Object)this, yaw, pitch)) {
         ci.cancel();
      }
   }

   @Inject(method = "moveFlying", at = @At("HEAD"), cancellable = true)
   private void gale$moveFlying(float strafe, float forward, float friction, CallbackInfo ci) {
      if (EngineHooks.onMoveFlying((Entity)(Object)this, strafe, forward, friction)) {
         ci.cancel();
      }
   }

   @Inject(method = "moveEntity", at = @At("HEAD"), cancellable = true)
   private void gale$moveEntityPre(double x, double y, double z, CallbackInfo ci) {
      if (EngineHooks.onMoveEntityPre((Entity)(Object)this, x, y, z) != null) {
         ci.cancel();
      }
   }

   @Inject(method = "moveEntity", at = @At("TAIL"))
   private void gale$moveEntityPost(double x, double y, double z, CallbackInfo ci) {
      EngineHooks.onMoveEntityPost((Entity)(Object)this, x, y, z);
   }
}

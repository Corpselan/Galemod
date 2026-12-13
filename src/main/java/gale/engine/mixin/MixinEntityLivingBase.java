package gale.engine.mixin;

import gale.engine.hook.EngineHooks;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Jump direction (EventMove), Augustus's server-position interpolation and histories, its client hurt time. */
@Mixin(EntityLivingBase.class)
public abstract class MixinEntityLivingBase {
   @Inject(method = "jump", at = @At("HEAD"), cancellable = true)
   private void gale$jumpStart(CallbackInfo ci) {
      if (EngineHooks.onJumpStart((EntityLivingBase)(Object)this)) {
         ci.cancel();
      }
   }

   @Inject(method = "jump", at = @At("RETURN"))
   private void gale$jumpEnd(CallbackInfo ci) {
      EngineHooks.onJumpEnd((EntityLivingBase)(Object)this);
   }

   @Inject(method = "onLivingUpdate", at = @At("HEAD"))
   private void gale$serverPos(CallbackInfo ci) {
      EngineHooks.onLivingUpdateServerPos((EntityLivingBase)(Object)this);
   }

   @Inject(method = "onLivingUpdate", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;isMovementBlocked()Z"))
   private void gale$motionSnapshot(CallbackInfo ci) {
      EngineHooks.onLivingMotionSnapshot((EntityLivingBase)(Object)this);
   }

   @Inject(method = "performHurtAnimation", at = @At("TAIL"))
   private void gale$hurtAnimation(CallbackInfo ci) {
      EngineHooks.onHurtAnimation((EntityLivingBase)(Object)this);
   }

   @Inject(method = "handleStatusUpdate", at = @At("HEAD"))
   private void gale$statusUpdate(byte id, CallbackInfo ci) {
      if (id == 2) {
         EngineHooks.onHurtStatus((EntityLivingBase)(Object)this);
      }
   }

   @Inject(method = "onEntityUpdate", at = @At("TAIL"))
   private void gale$entityUpdate(CallbackInfo ci) {
      EngineHooks.onEntityUpdateTick((EntityLivingBase)(Object)this);
   }

   @Inject(method = "onUpdate", at = @At("TAIL"))
   private void gale$updated(CallbackInfo ci) {
      EngineHooks.onPlayerEntityUpdated((EntityLivingBase)(Object)this);
   }
}

package gale.engine.mixin;

import gale.engine.hook.EngineHooks;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Other players have their own onLivingUpdate: Augustus's server-position interpolation and motion history there too. */
@Mixin(EntityOtherPlayerMP.class)
public abstract class MixinEntityOtherPlayerMP {
   @Inject(method = "onLivingUpdate", at = @At("HEAD"))
   private void gale$serverPos(CallbackInfo ci) {
      EngineHooks.onLivingUpdateServerPos((EntityOtherPlayerMP)(Object)this);
   }

   @Inject(method = "onLivingUpdate", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/EntityOtherPlayerMP;updateArmSwingProgress()V"))
   private void gale$motionSnapshot(CallbackInfo ci) {
      EngineHooks.onLivingMotionSnapshot((EntityOtherPlayerMP)(Object)this);
   }
}

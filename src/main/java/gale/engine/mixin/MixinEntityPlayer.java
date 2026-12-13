package gale.engine.mixin;

import gale.engine.hook.EngineHooks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Augustus's attack slowdown (EventAttackSlowdown decides the 0.6 knockback slowdown and the sprint stop). */
@Mixin(EntityPlayer.class)
public abstract class MixinEntityPlayer {
   @ModifyConstant(method = "attackTargetEntityWithCurrentItem", constant = @Constant(doubleValue = 0.6))
   private double gale$slowdownFactor(double vanilla) {
      return EngineHooks.attackSlowdownFactor((Entity)(Object)this, vanilla);
   }

   @Redirect(method = "attackTargetEntityWithCurrentItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/EntityPlayer;setSprinting(Z)V"))
   private void gale$slowdownSprint(EntityPlayer self, boolean sprinting) {
      self.setSprinting(EngineHooks.attackSlowdownSprint(self, sprinting));
   }

   @Inject(method = "attackTargetEntityWithCurrentItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/EntityPlayer;setLastAttacker(Lnet/minecraft/entity/Entity;)V"))
   private void gale$attackLanded(Entity target, CallbackInfo ci) {
      EngineHooks.onAttackLanded((Entity)(Object)this);
   }

   @Inject(method = "getAIMoveSpeed", at = @At("RETURN"), cancellable = true)
   private void gale$moveSpeed(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Float> cir) {
      float speed = cir.getReturnValueF();
      float changed = EngineHooks.onAIMoveSpeed((EntityPlayer)(Object)this, speed);
      if (changed != speed) {
         cir.setReturnValue(changed);
      }
   }

   @Inject(method = "onUpdate", at = @At("HEAD"))
   private void gale$ticked(CallbackInfo ci) {
      EngineHooks.onPlayerTicked((Entity)(Object)this);
   }

   @Inject(method = "updateEntityActionState", at = @At("TAIL"))
   private void gale$headRotation(CallbackInfo ci) {
      EngineHooks.onHeadRotationUpdated((EntityPlayer)(Object)this);
   }
}

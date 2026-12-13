package gale.engine.mixin;

import gale.engine.hook.EngineHooks;
import gale.engine.mixin.accessor.EntityPlayerSPAccessor;
import net.minecraft.client.entity.EntityPlayerSP;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The local player's update (EventUpdate PRE / POST), movement packet (Augustus's onUpdateWalkingPlayer with
 * EventMotion), the POST / POST_JUMP move-input events, the hand sway from the camera and Augustus's bookkeeping.
 */
@Mixin(EntityPlayerSP.class)
public abstract class MixinEntityPlayerSP {
   @Unique
   private float gale$yawBefore;
   @Unique
   private float gale$pitchBefore;

   @Inject(method = "onUpdate", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/AbstractClientPlayer;onUpdate()V"))
   private void gale$updatePre(CallbackInfo ci) {
      EngineHooks.onPlayerUpdatePre((EntityPlayerSP)(Object)this);
   }

   @Inject(method = "onUpdate", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/AbstractClientPlayer;onUpdate()V", shift = At.Shift.AFTER))
   private void gale$updatePost(CallbackInfo ci) {
      EngineHooks.onPlayerUpdatePost((EntityPlayerSP)(Object)this);
   }

   @Inject(method = "onUpdateWalkingPlayer", at = @At("HEAD"), cancellable = true)
   private void gale$walkingPlayer(CallbackInfo ci) {
      EntityPlayerSP self = (EntityPlayerSP)(Object)this;
      if (EngineHooks.onUpdateWalkingPlayer(self)) {
         ci.cancel();
         return;
      }

      this.gale$yawBefore = ((EntityPlayerSPAccessor)self).gale$getLastReportedYaw();
      this.gale$pitchBefore = ((EntityPlayerSPAccessor)self).gale$getLastReportedPitch();
   }

   @Inject(method = "onUpdateWalkingPlayer", at = @At("RETURN"))
   private void gale$walkingPlayerDone(CallbackInfo ci) {
      EngineHooks.afterVanillaWalkingPlayer((EntityPlayerSP)(Object)this, this.gale$yawBefore, this.gale$pitchBefore);
   }

   @Inject(method = "onLivingUpdate", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/EntityPlayerSP;getFoodStats()Lnet/minecraft/util/FoodStats;", ordinal = 0))
   private void gale$moveInputPost(CallbackInfo ci) {
      EngineHooks.onSprintLogicStart((EntityPlayerSP)(Object)this);
      EngineHooks.onMoveInputPost((EntityPlayerSP)(Object)this);
   }

   /** Right after vanilla's sprint logic (the capabilities.allowFlying check that follows it). */
   @Inject(method = "onLivingUpdate", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/player/PlayerCapabilities;allowFlying:Z", opcode = 180, ordinal = 1))
   private void gale$sprintLogicEnd(CallbackInfo ci) {
      EngineHooks.onSprintLogicEnd((EntityPlayerSP)(Object)this);
   }

   @Inject(method = "onLivingUpdate", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/EntityPlayerSP;isRidingHorse()Z"))
   private void gale$moveInputPostJump(CallbackInfo ci) {
      EngineHooks.onMoveInputPostJump((EntityPlayerSP)(Object)this);
   }

   @Inject(method = "onLivingUpdate", at = @At("TAIL"))
   private void gale$tickSnapshot(CallbackInfo ci) {
      EngineHooks.onPlayerTickSnapshot((EntityPlayerSP)(Object)this);
   }

   @Inject(method = "updateEntityActionState", at = @At("TAIL"))
   private void gale$armSway(CallbackInfo ci) {
      EngineHooks.onUpdateArmSway((EntityPlayerSP)(Object)this);
   }

   @Inject(method = "swingItem", at = @At("HEAD"))
   private void gale$swing(CallbackInfo ci) {
      EngineHooks.onSwing((EntityPlayerSP)(Object)this);
   }

   @Inject(method = "setPlayerSPHealth", at = @At(value = "FIELD", target = "Lnet/minecraft/client/entity/EntityPlayerSP;hurtTime:I", opcode = 181))
   private void gale$hurt(float health, CallbackInfo ci) {
      EngineHooks.onHurtAnimation((EntityPlayerSP)(Object)this);
   }
}

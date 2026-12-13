package gale.engine.mixin;

import gale.engine.hook.EngineHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.settings.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Augustus's hook points in Minecraft's game loop and runTick: the tick phases, the rotation tick before the crosshair
 * pick, the ray-cast event after it, the silent slot after the hotbar keys, and its own click handling in place of
 * vanilla's (only while an Aug module is on; see gale.engine.hook.AugHooks).
 */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft {
   @Shadow
   private void sendClickBlockToController(boolean leftClick) {
   }

   @Inject(method = "runGameLoop", at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/profiler/Profiler;startSection(Ljava/lang/String;)V", args = "ldc=tick"))
   private void gale$frameTicksStart(CallbackInfo ci) {
      EngineHooks.onFrameTicksStart();
   }

   @Inject(method = "runGameLoop", at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/profiler/Profiler;endStartSection(Ljava/lang/String;)V", args = "ldc=preRenderErrors"))
   private void gale$frameTicksEnd(CallbackInfo ci) {
      EngineHooks.onFrameTicksEnd();
   }

   @Inject(method = "runTick", at = @At("HEAD"))
   private void gale$runTickHead(CallbackInfo ci) {
      EngineHooks.onRunTickHead();
   }

   @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;getMouseOver(F)V", ordinal = 0))
   private void gale$beforeMouseOver(CallbackInfo ci) {
      EngineHooks.beforeMouseOver();
   }

   @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;getMouseOver(F)V", ordinal = 0, shift = At.Shift.AFTER))
   private void gale$afterMouseOver(CallbackInfo ci) {
      EngineHooks.afterMouseOver();
   }

   @Inject(method = "runTick", at = @At(value = "FIELD", target = "Lnet/minecraft/client/settings/GameSettings;chatVisibility:Lnet/minecraft/entity/player/EntityPlayer$EnumChatVisibility;", opcode = 180, ordinal = 0))
   private void gale$silentSlot(CallbackInfo ci) {
      EngineHooks.onSilentSlot();
   }

   /** The first isUsingItem() of runTick opens vanilla's click section: Augustus's click handling runs here. */
   @Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/EntityPlayerSP;isUsingItem()Z", ordinal = 0))
   private boolean gale$clicks(EntityPlayerSP player) {
      EngineHooks.processClicks();
      return !EngineHooks.areClicksHandled() && player.isUsingItem();
   }

   /** Vanilla's "use key held: right click again" (Augustus handled it already when its clicks ran). */
   @Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/settings/KeyBinding;isKeyDown()Z", ordinal = 1))
   private boolean gale$heldUse(KeyBinding key) {
      return !EngineHooks.areClicksHandled() && key.isKeyDown();
   }

   /** Vanilla's block breaking (Augustus did it already, possibly with a module's own break action). */
   @Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;sendClickBlockToController(Z)V"))
   private void gale$blockBreak(Minecraft self, boolean leftClick) {
      if (!EngineHooks.areClicksHandled()) {
         this.sendClickBlockToController(leftClick);
      }
   }

   @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;updateRenderer()V"))
   private void gale$tickPhase(CallbackInfo ci) {
      EngineHooks.onTickPhase();
   }

   @Inject(method = "runTick", at = @At("TAIL"))
   private void gale$runTickEnd(CallbackInfo ci) {
      EngineHooks.onRunTickEnd();
   }

   @Inject(method = "loadWorld(Lnet/minecraft/client/multiplayer/WorldClient;Ljava/lang/String;)V", at = @At("HEAD"))
   private void gale$loadWorld(WorldClient world, String message, CallbackInfo ci) {
      EngineHooks.onLoadWorld(world);
   }
}

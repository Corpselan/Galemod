package gale.engine.mixin;

import gale.engine.hook.EngineHooks;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.util.MovementInputFromOptions;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Augustus's movement input (the PRE move-input event and MoveFix), while an Aug module is on. */
@Mixin(MovementInputFromOptions.class)
public abstract class MixinMovementInputFromOptions {
   @Shadow
   @Final
   private GameSettings gameSettings;

   @Inject(method = "updatePlayerMoveState", at = @At("HEAD"), cancellable = true)
   private void gale$moveState(CallbackInfo ci) {
      if (EngineHooks.onUpdatePlayerMoveState((MovementInputFromOptions)(Object)this, this.gameSettings)) {
         ci.cancel();
      }
   }
}

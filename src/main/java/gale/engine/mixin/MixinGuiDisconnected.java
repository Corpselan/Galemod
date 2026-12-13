package gale.engine.mixin;

import gale.engine.ui.account.AccountHooks;
import net.minecraft.client.gui.GuiDisconnected;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.IChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Augustus's ban detection: the kick message of a disconnect, as GuiDisconnected is made. */
@Mixin(GuiDisconnected.class)
public abstract class MixinGuiDisconnected {
   @Inject(method = "<init>", at = @At("RETURN"))
   private void gale$disconnected(GuiScreen parent, String reason, IChatComponent message, CallbackInfo ci) {
      try {
         AccountHooks.onDisconnected(message);
      } catch (Throwable t) {
         gale.Gale.LOG.error("[Engine] ban detection failed", t);
      }
   }
}

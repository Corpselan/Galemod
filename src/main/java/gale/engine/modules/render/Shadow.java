package gale.engine.modules.render;

import gale.engine.modules.Module;
import gale.engine.settings.BooleanValue;
import net.minecraft.client.gui.ScaledResolution;

/**
 * Stand-in for Augustus's Shadow, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with Shadow switched off (or, where noted, use Gale's equivalent).
 */
public class Shadow extends Module {
   public final BooleanValue customColor = new BooleanValue("CustomColor", false);

   public void bindShadowMaskFramebuffer() {
   }

   public void unbindShadowMaskFramebuffer() {
   }

   public void renderShadowOverlay(ScaledResolution sr) {
   }

   public Shadow() {
      super("Shadow");
   }

   @Override
   public void onEnable() {
   }

   @Override
   public void onDisable() {
   }

   @Override
   public void updateEventSubscriptions() {
   }
}

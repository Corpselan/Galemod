package gale.engine.modules.render;

import gale.engine.modules.Module;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.DoubleValue;
import gale.engine.settings.StringValue;

/**
 * Stand-in for Augustus's Blur, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with Blur switched off (or, where noted, use Gale's equivalent).
 */
public class Blur extends Module {
   public final BooleanValue inScreens = new BooleanValue("InScreens", false);
   public final StringValue modesNew = new StringValue(this, "ModesNew", "Kawase", new String[]{"Kawase", "Gaussian"});
   public final DoubleValue sigma = new DoubleValue("Sigma", 7.0, 1.0, 20.0, 0);

   public Blur() {
      super("Blur");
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

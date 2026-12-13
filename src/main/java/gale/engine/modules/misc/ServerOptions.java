package gale.engine.modules.misc;

import gale.engine.modules.Module;
import gale.engine.settings.BooleanValue;

/**
 * Stand-in for Augustus's AugustusServer, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with AugustusServer switched off (or, where noted, use Gale's equivalent).
 */
public class ServerOptions extends Module {
   public final BooleanValue useAntialiasedRoundRects = new BooleanValue("UseAntialiasedRoundRects", true);

   public ServerOptions() {
      super("ServerOptions");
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

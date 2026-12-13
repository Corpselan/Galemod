package gale.engine.modules.render;

import gale.engine.modules.Module;

/**
 * Stand-in for Augustus's Scoreboard, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with Scoreboard switched off (or, where noted, use Gale's equivalent).
 */
public class Scoreboard extends Module {

   public Scoreboard() {
      super("Scoreboard");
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

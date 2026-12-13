package gale.engine.modules.combat;

import gale.engine.modules.Module;

/**
 * Stand-in for Augustus's MoveHelper, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with MoveHelper switched off (or, where noted, use Gale's equivalent).
 */
public class MoveHelper extends Module {
   public boolean shouldHitSelect() {
      return false;
   }

   public boolean isPreviousShouldHitSelect() {
      return false;
   }

   public MoveHelper() {
      super("MoveHelper");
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

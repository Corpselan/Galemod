package gale.engine.modules.player;

import gale.engine.modules.Module;

/**
 * Stand-in for Augustus's GuiMove, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with GuiMove switched off (or, where noted, use Gale's equivalent).
 */
public class GuiMove extends Module {
   public boolean canMoveInGui() {
      return false;
   }

   public GuiMove() {
      super("GuiMove");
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

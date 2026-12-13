package gale.engine.modules.movement;

import gale.engine.modules.Module;

/** Stand-in for Augustus's LongJump (not in Gale): Velocity only asks whether it is on, and it never is. */
public class LongJump extends Module {
   public LongJump() {
      super("LongJump");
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

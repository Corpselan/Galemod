package gale.engine.modules.world;

import gale.engine.modules.Module;
import net.minecraft.util.MovingObjectPosition;

/** Stand-in for Augustus's Fucker (bed breaker, not in Gale): AutoTool asks it for a through-wall ray trace; it has none. */
public class Fucker extends Module {
   public Fucker() {
      super("Fucker");
   }

   public MovingObjectPosition overrideRayTraceResult(MovingObjectPosition hit) {
      return hit;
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

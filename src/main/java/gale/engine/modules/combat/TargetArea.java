package gale.engine.modules.combat;

import gale.engine.modules.Module;
import net.minecraft.entity.Entity;

/**
 * Stand-in for Augustus's TargetArea, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with TargetArea switched off (or, where noted, use Gale's equivalent).
 */
public class TargetArea extends Module {
   public boolean isEntityInArea(Entity entity) {
      return true;
   }

   public TargetArea() {
      super("TargetArea");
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

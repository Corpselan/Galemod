package gale.engine.modules.legit;

import gale.engine.modules.Module;
import gale.engine.settings.BooleanValue;
import net.minecraft.entity.EntityLivingBase;

/**
 * Stand-in for Augustus's AutoRod, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with AutoRod switched off (or, where noted, use Gale's equivalent).
 */
public class AutoRod extends Module {
   public final BooleanValue combat = new BooleanValue("Combat", false);

   public EntityLivingBase getTarget() {
      return null;
   }

   public AutoRod() {
      super("AutoRod");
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

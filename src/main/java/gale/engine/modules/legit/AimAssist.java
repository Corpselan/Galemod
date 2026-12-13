package gale.engine.modules.legit;

import gale.engine.modules.Module;
import net.minecraft.entity.EntityLivingBase;

/**
 * Stand-in for Augustus's AimAssist, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with AimAssist switched off (or, where noted, use Gale's equivalent).
 */
public class AimAssist extends Module {
   public EntityLivingBase target;

   public AimAssist() {
      super("AimAssist");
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

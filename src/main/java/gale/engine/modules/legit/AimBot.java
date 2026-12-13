package gale.engine.modules.legit;

import gale.engine.modules.Module;
import net.minecraft.entity.EntityLivingBase;

/**
 * Stand-in for Augustus's AimBot, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with AimBot switched off (or, where noted, use Gale's equivalent).
 */
public class AimBot extends Module {
   public EntityLivingBase target;

   public AimBot() {
      super("AimBot");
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

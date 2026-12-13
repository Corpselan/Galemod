package gale.engine.modules.movement;

import gale.engine.modules.Module;
import net.minecraft.entity.EntityLivingBase;

/**
 * Stand-in for Augustus's TargetStrafe, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with TargetStrafe switched off (or, where noted, use Gale's equivalent).
 */
public class TargetStrafe extends Module {
   public float strafeYaw;
   public EntityLivingBase target;

   public TargetStrafe() {
      super("TargetStrafe");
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

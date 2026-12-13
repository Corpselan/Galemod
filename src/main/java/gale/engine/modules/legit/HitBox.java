package gale.engine.modules.legit;

import gale.engine.modules.Module;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;

/**
 * Stand-in for Augustus's HitBox, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with HitBox switched off (or, where noted, use Gale's equivalent).
 */
public class HitBox extends Module {
   /** HitBox switched off: the vanilla box, grown by the collision border like the server's hit check. */
   public AxisAlignedBB getExpandedBoundingBox(Entity entity, float f) {
      float border = entity.getCollisionBorderSize();
      return entity.getEntityBoundingBox().expand((double)border, (double)border, (double)border);
   }

   public HitBox() {
      super("HitBox");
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

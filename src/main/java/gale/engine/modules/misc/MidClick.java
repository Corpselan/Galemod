package gale.engine.modules.misc;

import gale.engine.modules.Module;
import net.minecraft.entity.Entity;

/**
 * Stand-in for Augustus's MidClick, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with MidClick switched off (or, where noted, use Gale's equivalent).
 */
public class MidClick extends Module {
   public boolean autoUnfriendTriggered;

   /** Gale's friends (/gale friend). */
   public boolean isFriend(Entity entity) {
      return entity != null && gale.util.Friends.is(entity);
   }

   public MidClick() {
      super("MidClick");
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

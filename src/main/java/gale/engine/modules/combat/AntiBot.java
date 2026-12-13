package gale.engine.modules.combat;

import gale.engine.modules.Module;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

/**
 * Stand-in for Augustus's AntiBot, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with AntiBot switched off (or, where noted, use Gale's equivalent).
 */
public class AntiBot extends Module {
   /** Gale's bot check (not in the tab list, Hypixel NPCs, invalid names). */
   public boolean isBot(Entity entity) {
      return entity instanceof EntityPlayer && gale.util.EntityUtil.isBot((EntityPlayer)entity);
   }

   public AntiBot() {
      super("AntiBot");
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

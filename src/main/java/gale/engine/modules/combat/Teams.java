package gale.engine.modules.combat;

import gale.engine.modules.Module;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

/**
 * Stand-in for Augustus's Teams, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with Teams switched off (or, where noted, use Gale's equivalent).
 */
public class Teams extends Module {
   /** Gale's team check (Targets module rules). */
   public boolean isTeammate(Entity entity) {
      return entity instanceof EntityPlayer && gale.util.TeamUtil.isTeammate((EntityPlayer)entity);
   }

   public Teams() {
      super("Teams");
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

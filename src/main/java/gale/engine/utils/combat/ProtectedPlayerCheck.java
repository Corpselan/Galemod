package gale.engine.utils.combat;

import gale.engine.Engine;
import gale.engine.utils.ChatUtil;
import gale.engine.vendor.PlayerEffectEntry;
import gale.engine.vendor.PlayerEffectRegistry;
import java.util.HashSet;
import gale.engine.utils.TimeHelper;
import gale.engine.utils.interfaces.MC;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

public class ProtectedPlayerCheck {
   private static final HashSet PROTECTED_NAMES = new HashSet();
   private static final TimeHelper timeHelper = new TimeHelper();

   public static boolean isProtectedPlayer(Entity entity) {
      Engine.getInstance().getClass();
      if (entity instanceof EntityPlayer) {
         if (PlayerEffectRegistry.getPlayerEffect((EntityPlayer)entity, (byte)1) != null) {
            if (timeHelper.reached2(1000L)) {
               ChatUtil.sendChat3("§4ERROR: This person is in GOD mode. Unable to attack.");
               timeHelper.reset();
            }

            return true;
         }
      }

      return entity instanceof EntityPlayer
         && ((EntityPlayer)entity).getGameProfile() != null
         && PROTECTED_NAMES.contains(((EntityPlayer)entity).getGameProfile().getName())
         && (double)gale.engine.vanilla.VanillaExt.getDistanceToEntityBox(MC.mc.thePlayer, entity) >= 2.55;
   }

}

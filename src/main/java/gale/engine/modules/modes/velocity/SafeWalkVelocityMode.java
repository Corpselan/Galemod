package gale.engine.modules.modes.velocity;

import gale.engine.events.EventSafeWalk;
import gale.engine.events.listeners.SafeWalkListener;
import java.util.function.BiFunction;
import gale.engine.modules.combat.Velocity;
import gale.engine.settings.SettingGroup;
import net.minecraft.block.Block;
import net.minecraft.block.BlockAir;

public class SafeWalkVelocityMode extends VelocityMode implements SafeWalkListener {

   public SafeWalkVelocityMode(Velocity velocity, SettingGroup doubleValue) {
      super(velocity, doubleValue, "SafeWalk");
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)33);
   }

   @Override
   public void onEnable() {
   }

   @Override
   public void onDisable() {
   }

   public static BiFunction factory() {
      return (obj, obj2) -> new SafeWalkVelocityMode((Velocity)obj, (SettingGroup)obj2);
   }

   @Override
   public void onSafeWalk(EventSafeWalk event) {
      if (this.canApplyVelocity()) {
         if (gale.engine.vanilla.VanillaExt.getBlockState(mc.theWorld, mc.thePlayer.posX, mc.thePlayer.posY - 0.2, mc.thePlayer.posZ).getBlock() instanceof BlockAir && mc.thePlayer.hurtTime > 0) {
            event.setSafeWalk(true);
         }
      }
   }

}

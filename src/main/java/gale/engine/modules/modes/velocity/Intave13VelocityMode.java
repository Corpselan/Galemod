package gale.engine.modules.modes.velocity;

import gale.engine.events.listeners.UpdateListener;
import gale.engine.utils.MoveUtil;
import java.util.function.BiFunction;
import gale.engine.modules.combat.Velocity;
import gale.engine.settings.SettingGroup;

public class Intave13VelocityMode extends VelocityMode implements UpdateListener {

   public Intave13VelocityMode(Velocity velocity, SettingGroup doubleValue) {
      super(velocity, doubleValue, "Intave13");
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)43);
   }

   @Override
   public void onEnable() {
   }

   @Override
   public void onDisable() {
   }

   public static BiFunction factory() {
      return (obj, obj2) -> new Intave13VelocityMode((Velocity)obj, (SettingGroup)obj2);
   }

   @Override
   public void onUpdate2() {
      if (this.canApplyVelocity()) {
         if (mc.thePlayer.hurtTime != 0 && mc.thePlayer.fallDistance < 3.0F && mc.thePlayer.isCollidedHorizontally) {
            MoveUtil.setSpeed2(0.195F);
         }
      }
   }

}

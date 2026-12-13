package gale.engine.modules.modes.velocity;

import gale.engine.events.EventMoveInput;
import gale.engine.events.listeners.MoveInputListener;
import gale.engine.utils.MoveUtil;
import java.util.function.BiFunction;
import gale.engine.modules.combat.Velocity;
import gale.engine.settings.SettingGroup;

public class OldMinemenVelocityMode extends VelocityMode implements MoveInputListener {
   private int hurtCounter = 0;

   public OldMinemenVelocityMode(Velocity velocity, SettingGroup doubleValue) {
      super(velocity, doubleValue, "OldMinemen");
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)21);
   }

   @Override
   public void onEnable() {
      this.hurtCounter = 0;
   }

   @Override
   public void onDisable() {
   }

   public static BiFunction factory() {
      return (obj, obj2) -> new OldMinemenVelocityMode((Velocity)obj, (SettingGroup)obj2);
   }

   @Override
   public void onMoveInput3(EventMoveInput event) {
      if (this.canApplyVelocity() && mc.thePlayer != null) {
         if (mc.thePlayer.hurtTime == 9 && this.hurtCounter++ % 4 == 0) {
            MoveUtil.setSpeed2(0.2F);
         }

         if (mc.thePlayer.hurtTime == 5) {
            MoveUtil.setSpeed2(0.1F);
         }
      }
   }

}

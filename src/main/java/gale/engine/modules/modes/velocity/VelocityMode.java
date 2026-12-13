package gale.engine.modules.modes.velocity;

import gale.engine.modules.modes.AbstractSubMode;
import gale.engine.modules.combat.Velocity;
import gale.engine.settings.SettingGroup;

public abstract class VelocityMode extends AbstractSubMode {

   public VelocityMode(Velocity velocity, SettingGroup doubleValue, String str) {
      super(velocity, doubleValue, str);
   }

   public boolean canApplyVelocity() {
      return mc.thePlayer == null
         ? false
         : (!((Velocity)this.parentModule).notWhileSPressed.getValue() || !((Velocity)this.parentModule).movingBackward) && (!mc.thePlayer.isBurning() || !((Velocity)this.parentModule).ignoreFire.getValue());
   }



}

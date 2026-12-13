package gale.engine.modules.modes.clicking;

import net.minecraft.util.MovingObjectPosition;
import gale.engine.events.EventClick;
import gale.engine.modules.modes.AbstractSubMode;
import gale.engine.modules.Module;
import gale.engine.settings.SettingGroup;

public abstract class AbstractClickPatternMode extends AbstractSubMode {

   public AbstractClickPatternMode(Module module, SettingGroup doubleValue, String str) {
      super(module, doubleValue, str);
   }

   public abstract int computeClicks(EventClick event);

   public abstract void onTick2();

   public boolean simulatesMousePress() {
      return false;
   }

   public boolean isNotLookingAtEntity() {
      return mc.objectMouseOver == null || mc.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.ENTITY;
   }

   public Module getParentModule() {
      return this.parentModule;
   }



}

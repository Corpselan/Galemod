package gale.engine.events;

import gale.engine.events.listeners.GuiScaleListener;
import gale.engine.lib.events.AbstractEvent;

public class EventGuiScale extends AbstractEvent {
   public static final int ID = 11;

   @Override
   public void call(Object obj) {
      this.call2((GuiScaleListener)obj);
   }

   public void call2(GuiScaleListener listener) {
      listener.onGuiScale();
   }
}

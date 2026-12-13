package gale.engine.events;

import gale.engine.events.listeners.LeftClickListener;
import gale.engine.lib.events.AbstractEvent;

public class EventLeftClick extends AbstractEvent {
   public static final int ID = 53;

   public void call2(LeftClickListener listener) {
      listener.onLeftClick(this);
   }

   @Override
   public void call(Object obj) {
      this.call2((LeftClickListener)obj);
   }
}

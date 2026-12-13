package gale.engine.events;

import gale.engine.events.listeners.RayCastListener;
import gale.engine.lib.events.AbstractEvent;

public class EventRayCast extends AbstractEvent {
   public static final int ID = 29;

   public void call2(RayCastListener listener) {
      listener.onRayCast();
   }

   @Override
   public void call(Object obj) {
      this.call2((RayCastListener)obj);
   }
}

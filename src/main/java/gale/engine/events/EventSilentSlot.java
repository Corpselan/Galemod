package gale.engine.events;

import gale.engine.events.listeners.SilentSlotListener;
import gale.engine.lib.events.AbstractEvent;
import gale.engine.lib.events.StateTypes;

public class EventSilentSlot extends AbstractEvent {
   private StateTypes state;
   public static final int ID = 34;

   public static StateTypes setState(EventSilentSlot event, StateTypes stateTypes) {
      return event.state = stateTypes;
   }

   public void call2(SilentSlotListener listener) {
      if (this.state == StateTypes.PRE) {
         listener.onSilentSlot2();
      } else {
         listener.onSilentSlot();
      }
   }

   public void call(Object obj) {
      this.call2((SilentSlotListener)obj);
   }
}

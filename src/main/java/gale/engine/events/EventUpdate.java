package gale.engine.events;

import gale.engine.events.listeners.UpdateListener;
import gale.engine.lib.events.CancellableEvent;
import gale.engine.lib.events.StateTypes;

public class EventUpdate extends CancellableEvent {
   public StateTypes state;
   public static final int ID = 43;

   private void reset(StateTypes stateTypes) {
      this.state = stateTypes;
      this.setCancelled(false);
   }

   public void call2(UpdateListener listener) {
      if (this.state == StateTypes.PRE) {
         listener.onUpdate2();
         listener.onUpdate(this);
      } else {
         listener.onUpdate();
         listener.onUpdate2(this);
      }
   }

   public static void reset(EventUpdate event, StateTypes stateTypes) {
      event.reset(stateTypes);
   }

   public void call(Object obj) {
      this.call2((UpdateListener)obj);
   }
}

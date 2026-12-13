package gale.engine.events.listeners;

import gale.engine.events.EventManager;
import gale.engine.events.EventSilentSlot;
import gale.engine.lib.events.StateTypes;

public interface SilentSlotListener {
   EventSilentSlot SILENT_SLOT_EVENT = new EventSilentSlot();

   void onSilentSlot();

   default void onSilentSlot2() {
   }

   static void onSilentSlot(StateTypes stateTypes) {
      EventSilentSlot.setState(SILENT_SLOT_EVENT, stateTypes);
      EventManager.getEventBus().post(34, SILENT_SLOT_EVENT);
   }
}

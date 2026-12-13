package gale.engine.events.listeners;

import gale.engine.events.EventManager;
import gale.engine.events.EventMouseMove;
import gale.engine.lib.events.StateTypes;

public interface MouseMoveListener {
   EventMouseMove MOUSE_MOVE_EVENT = new EventMouseMove();

   void onMouseMove(EventMouseMove event);

   static EventMouseMove onMouseMove(int n, int n2, float f, StateTypes stateTypes) {
      EventMouseMove.reset(MOUSE_MOVE_EVENT, n, n2, f, stateTypes);
      EventManager.getEventBus().post(19, MOUSE_MOVE_EVENT);
      return MOUSE_MOVE_EVENT;
   }

   default void onMouseMove() {
   }
}

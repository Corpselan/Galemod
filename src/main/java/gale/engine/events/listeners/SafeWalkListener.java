package gale.engine.events.listeners;

import gale.engine.events.EventManager;
import gale.engine.events.EventSafeWalk;
import gale.engine.lib.events.StateTypes;

public interface SafeWalkListener {
   EventSafeWalk SAFE_WALK_EVENT = new EventSafeWalk();
   long Q = 65656069758599L;

   void onSafeWalk(EventSafeWalk event);

   static EventSafeWalk onSafeWalk(StateTypes stateTypes, boolean flag) {
      EventSafeWalk.reset(SAFE_WALK_EVENT, stateTypes, flag);
      EventManager.getEventBus().post(33, SAFE_WALK_EVENT);
      return SAFE_WALK_EVENT;
   }

   default void onSafeWalk2(EventSafeWalk event) {
   }
}

package gale.engine.events.listeners;


import gale.engine.events.EventManager;
import gale.engine.events.EventMoveEntity;
import gale.engine.events.MoveEntityPhase;
public interface MoveEntityListener {
   EventMoveEntity MOVE_ENTITY_EVENT = new EventMoveEntity();
   long A = 87130199502273L;

   default void onMoveEntity(EventMoveEntity event) {
   }

   static EventMoveEntity onMoveEntity(double d, double d2, double d3, MoveEntityPhase moveEntityPhase) {
      EventMoveEntity.reset(MOVE_ENTITY_EVENT, d, d2, d3, moveEntityPhase);
      EventManager.getEventBus().post(20, MOVE_ENTITY_EVENT);
      return MOVE_ENTITY_EVENT;
   }

   default void onMoveEntity2(EventMoveEntity event) {
   }
}

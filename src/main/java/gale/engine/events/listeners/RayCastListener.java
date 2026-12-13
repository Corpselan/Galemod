package gale.engine.events.listeners;


import gale.engine.events.EventManager;
import gale.engine.events.EventRayCast;
public interface RayCastListener {
   EventRayCast RAY_CAST_EVENT = new EventRayCast();

   void onRayCast();

   static void onRayCast2() {
      EventManager.getEventBus().post(29, RAY_CAST_EVENT);
   }
}

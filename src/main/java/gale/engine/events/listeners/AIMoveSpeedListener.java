package gale.engine.events.listeners;


import gale.engine.events.EventAIMoveSpeed;
import gale.engine.events.EventManager;
public interface AIMoveSpeedListener {
   EventAIMoveSpeed AI_MOVE_SPEED_EVENT = new EventAIMoveSpeed();

   static EventAIMoveSpeed onAIMoveSpeed2(float f) {
      EventAIMoveSpeed.reset(AI_MOVE_SPEED_EVENT, f);
      EventManager.getEventBus().post(0, AI_MOVE_SPEED_EVENT);
      return AI_MOVE_SPEED_EVENT;
   }

   void onAIMoveSpeed(EventAIMoveSpeed event);
}

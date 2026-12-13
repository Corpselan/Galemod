package gale.engine.events.listeners;


import gale.engine.events.EventGuiScale;
import gale.engine.events.EventManager;
public interface GuiScaleListener {
   EventGuiScale GUI_SCALE_EVENT = new EventGuiScale();

   void onGuiScale();

   static void onGuiScale2() {
      EventManager.getEventBus().post(11, GUI_SCALE_EVENT);
   }
}

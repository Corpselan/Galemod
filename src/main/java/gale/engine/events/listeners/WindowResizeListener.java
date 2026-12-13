package gale.engine.events.listeners;


import gale.engine.events.EventManager;
import gale.engine.events.EventWindowResize;
public interface WindowResizeListener {
   EventWindowResize WINDOW_RESIZE_EVENT = new EventWindowResize();

   static void onWindowResize(int n, int n2) {
      EventWindowResize.reset(WINDOW_RESIZE_EVENT, n, n2);
      EventManager.getEventBus().post(47, WINDOW_RESIZE_EVENT);
   }

   void onWindowResize2(int n, int n2);
}

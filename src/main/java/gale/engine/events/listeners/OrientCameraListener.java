package gale.engine.events.listeners;


import gale.engine.events.EventManager;
import gale.engine.events.EventOrientCamera;
public interface OrientCameraListener {
   EventOrientCamera ORIENT_CAMERA_EVENT = new EventOrientCamera();
   long F = 3655910750373L;

   void onOrientCamera(EventOrientCamera event);

   static EventOrientCamera onOrientCamera(float f, float f2, float f3) {
      EventOrientCamera.reset(ORIENT_CAMERA_EVENT, f, f2, f3);
      EventManager.getEventBus().post(24, ORIENT_CAMERA_EVENT);
      return ORIENT_CAMERA_EVENT;
   }
}

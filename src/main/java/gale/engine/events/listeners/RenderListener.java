package gale.engine.events.listeners;

import gale.engine.events.EventManager;
import gale.engine.events.EventRender;
import gale.engine.events.RenderPassType;
import net.minecraft.client.gui.ScaledResolution;

public interface RenderListener {
   EventRender RENDER_EVENT = new EventRender();
   long P = 52685641112639L;

   default void onRender(float f, ScaledResolution sr) {
   }

   default void onRender(float f) {
   }

   static void onRender(float f, ScaledResolution sr, RenderPassType renderPassType) {
      EventRender.reset(RENDER_EVENT, f, sr, renderPassType);
      EventManager.getEventBus().post(32, RENDER_EVENT);
   }

   default void onRender2(float f, ScaledResolution sr) {
   }
}

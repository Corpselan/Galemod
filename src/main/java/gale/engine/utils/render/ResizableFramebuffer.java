package gale.engine.utils.render;

import gale.engine.events.EventManager;
import gale.engine.events.listeners.WindowResizeListener;
import net.minecraft.client.shader.Framebuffer;

public class ResizableFramebuffer extends Framebuffer implements WindowResizeListener {

   @Override
   public void onWindowResize2(int n, int n2) {
      this.createBindFramebuffer(n, n2);
   }

   public ResizableFramebuffer(int n, int n2, boolean flag) {
      super(n, n2, flag);
      EventManager.getEventBus().subscribe(47, this);
   }



}

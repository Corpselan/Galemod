package gale.engine.utils.render;

import gale.engine.Engine;
import gale.engine.events.EventManager;
import gale.engine.render.GlStateSnapshot;
import gale.engine.render.RenderPassTask;
import java.util.ArrayList;

public class BlurShadowRenderQueue {
   private int queuedCount;
   private final ArrayList snapshots = new ArrayList();

   public void enqueue(RenderPassTask renderPassTask) {
      if (this.queuedCount >= this.snapshots.size()) {
         GlStateSnapshot glStateSnapshot = new GlStateSnapshot();
         glStateSnapshot.capture(renderPassTask);
         this.snapshots.add(glStateSnapshot);
      } else {
         ((GlStateSnapshot)this.snapshots.get(this.queuedCount)).capture(renderPassTask);
      }

      this.queuedCount++;
   }

   public boolean isEmpty() {
      return this.queuedCount <= 0;
   }

   public void flush(ShaderRenderPass shaderRenderPass) {

      try {
         for (int i = 0; i < this.queuedCount; i++) {
            ((GlStateSnapshot)this.snapshots.get(i)).restore(shaderRenderPass);
         }

         this.queuedCount = 0;
      } catch (Throwable e) {
         Engine.getInstance().getClass();
         EventManager.reportException(e);
      }
   }

   public BlurShadowRenderQueue() {
      this.queuedCount = 0;
   }
}

package gale.engine.events;

import gale.engine.events.listeners.SwingListener;
import gale.engine.lib.events.AbstractEvent;

public class EventSwing extends AbstractEvent {
   private boolean cancelClientSwing;
   private boolean cancelServerSwing;
   public static final int ID = 39;

   public void setCancelServerSwing(boolean flag) {
      this.cancelServerSwing = flag;
   }

   @Override
   public void call(Object obj) {
      this.call2((SwingListener)obj);
   }

   public static void reset(EventSwing event) {
      event.reset();
   }

   public boolean cancelClientSwing() {
      return this.cancelClientSwing;
   }

   private void reset() {
      this.cancelClientSwing = false;
      this.cancelServerSwing = false;
   }

   public boolean cancelServerSwing() {
      return this.cancelServerSwing;
   }

   public void call2(SwingListener listener) {
      listener.onSwing(this);
   }

   public void setCancelClientSwing(boolean flag) {
      this.cancelClientSwing = flag;
   }
}

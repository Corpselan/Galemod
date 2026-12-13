package gale.engine.lib.events;

/** Stand-in for DietrichEvents2's cancellable event. Cancelling does not stop the other listeners (as in DietrichEvents2). */
public abstract class CancellableEvent extends AbstractEvent {
   private boolean cancelled;

   public boolean isCancelled() {
      return this.cancelled;
   }

   public void setCancelled(boolean cancelled) {
      this.cancelled = cancelled;
   }

   public void cancel() {
      this.cancelled = true;
   }
}

package gale.engine.lib.events;

import java.util.Arrays;
import java.util.function.Consumer;

/**
 * Stand-in for the DietrichEvents2 bus Augustus uses: listeners subscribe to an event id with a priority and are called
 * in ascending priority order, so a higher number runs later and has the final say (as in Augustus). Subscribing and
 * unsubscribing copy the per-id array, so posting never sees a half-changed list and needs no lock.
 */
public final class DietrichEvents2 {
   private static final Entry[] EMPTY = new Entry[0];
   private volatile Entry[][] listeners;
   private final Consumer<Throwable> errorHandler;

   private static final class Entry {
      final Object listener;
      final int priority;

      Entry(Object listener, int priority) {
         this.listener = listener;
         this.priority = priority;
      }
   }

   public DietrichEvents2(int initialIds, Consumer<Throwable> errorHandler) {
      this.listeners = new Entry[Math.max(1, initialIds)][];
      this.errorHandler = errorHandler;
   }

   private Entry[] get(int id) {
      Entry[][] all = this.listeners;
      return id < all.length && all[id] != null ? all[id] : EMPTY;
   }

   public synchronized void subscribe(int id, Object listener, int priority) {
      Entry[][] all = this.listeners;
      if (id >= all.length) {
         all = Arrays.copyOf(all, id + 8);
      }

      Entry[] current = id < all.length && all[id] != null ? all[id] : EMPTY;
      for (Entry e : current) {
         if (e.listener == listener) {
            return;
         }
      }

      Entry[] next = Arrays.copyOf(current, current.length + 1);
      next[current.length] = new Entry(listener, priority);
      // stable sort: equal priorities keep subscription order
      for (int i = next.length - 1; i > 0 && next[i - 1].priority > next[i].priority; i--) {
         Entry t = next[i - 1];
         next[i - 1] = next[i];
         next[i] = t;
      }

      all[id] = next;
      this.listeners = all;
   }

   public synchronized void subscribe(int id, Object listener) {
      this.subscribe(id, listener, 0);
   }

   public synchronized void unsubscribe(int id, Object listener) {
      Entry[][] all = this.listeners;
      if (id >= all.length || all[id] == null) {
         return;
      }

      Entry[] current = all[id];
      int index = -1;
      for (int i = 0; i < current.length; i++) {
         if (current[i].listener == listener) {
            index = i;
            break;
         }
      }

      if (index < 0) {
         return;
      }

      Entry[] next = new Entry[current.length - 1];
      System.arraycopy(current, 0, next, 0, index);
      System.arraycopy(current, index + 1, next, index, current.length - index - 1);
      all[id] = next;
      this.listeners = all;
   }

   public boolean hasListeners(int id) {
      return this.get(id).length > 0;
   }

   public <E extends AbstractEvent> E post(int id, E event) {
      for (Entry e : this.get(id)) {
         try {
            event.call(e.listener);
         } catch (Throwable t) {
            if (this.errorHandler != null) {
               this.errorHandler.accept(t);
            }
         }
      }

      // Gale scripts hooked on this event: after the engine's modules, so the script has the last word
      if (id >= 0 && id < gale.easy.EngineTap.SIZE && gale.easy.EngineTap.WANTED[id]) {
         gale.easy.EngineTap.post(id, event);
      }

      return event;
   }
}

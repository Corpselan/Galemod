package gale.engine.events;

import gale.engine.events.listeners.LoadWorldListener;
import gale.engine.lib.events.AbstractEvent;
import net.minecraft.world.World;

public class EventLoadWorld extends AbstractEvent {
   public static final int ID = 17;
   private World world;

   public World getWorld() {
      return this.world;
   }

   public static void reset(EventLoadWorld event, World world2) {
      event.setWorld(world2);
   }

   private void setWorld(World world2) {
      this.world = world2;
   }

   @Override
   public void call(Object obj) {
      this.call2((LoadWorldListener)obj);
   }

   public void call2(LoadWorldListener listener) {
      listener.onLoadWorld(this);
   }

   private void clearWorld() {
      this.world = null;
   }

   public static void clearWorld(EventLoadWorld event) {
      event.clearWorld();
   }
}

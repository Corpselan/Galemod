package gale.engine.events.listeners;

import gale.engine.events.EventLoadWorld;
import gale.engine.events.EventManager;
import net.minecraft.world.World;

public interface LoadWorldListener {
   EventLoadWorld LOAD_WORLD_EVENT = new EventLoadWorld();

   static void onLoadWorld2(World world) {
      EventLoadWorld.reset(LOAD_WORLD_EVENT, world);
      EventManager.getEventBus().post(17, LOAD_WORLD_EVENT);
      EventLoadWorld.clearWorld(LOAD_WORLD_EVENT);
   }

   void onLoadWorld(EventLoadWorld event);
}

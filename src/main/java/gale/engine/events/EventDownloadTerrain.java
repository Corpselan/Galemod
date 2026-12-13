package gale.engine.events;

import gale.engine.events.listeners.DownloadTerrainListener;
import gale.engine.lib.events.AbstractEvent;

public class EventDownloadTerrain extends AbstractEvent {
   public static final int ID = 8;

   public void call2(DownloadTerrainListener listener) {
      listener.onDownloadTerrain();
   }

   @Override
   public void call(Object obj) {
      this.call2((DownloadTerrainListener)obj);
   }
}

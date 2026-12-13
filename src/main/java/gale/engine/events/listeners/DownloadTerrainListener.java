package gale.engine.events.listeners;


import gale.engine.events.EventDownloadTerrain;
import gale.engine.events.EventManager;
public interface DownloadTerrainListener {
   EventDownloadTerrain DOWNLOAD_TERRAIN_EVENT = new EventDownloadTerrain();

   void onDownloadTerrain();

   static void onDownloadTerrain2() {
      EventManager.getEventBus().post(8, DOWNLOAD_TERRAIN_EVENT);
   }
}

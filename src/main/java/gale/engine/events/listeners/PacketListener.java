package gale.engine.events.listeners;

import gale.engine.events.EventManager;
import gale.engine.events.EventPacket;
import gale.engine.events.PacketStage;
import net.minecraft.network.Packet;

public interface PacketListener {
   default void onPacket(EventPacket event) {
   }

   default void onPacket2(EventPacket event) {
   }

   default void onPacket3(EventPacket event) {
   }

   default void onPacket4(EventPacket event) {
   }

   default void onPacket5(EventPacket event) {
   }

   static EventPacket onPacket(Packet packet, PacketStage packetStage) {
      EventPacket event = new EventPacket(packet, packetStage);
      EventManager.getEventBus().post(26, event);
      return event;
   }
}

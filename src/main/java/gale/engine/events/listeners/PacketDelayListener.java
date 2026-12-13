package gale.engine.events.listeners;

import gale.engine.events.EventManager;
import gale.engine.events.EventPacketDelay;
import gale.engine.events.PacketDelayDirection;
import java.util.Queue;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.INetHandler;
import net.minecraft.network.Packet;

public interface PacketDelayListener {
   default void onPacketDelay(EventPacketDelay event) {
   }

   static EventPacketDelay onPacketDelay(Packet packet, Queue queue, ReentrantReadWriteLock reentrantReadWriteLock) {
      EventPacketDelay event = new EventPacketDelay(PacketDelayDirection.OUTGOING, packet, queue, reentrantReadWriteLock);
      EventManager.getEventBus().post(25, event);
      return event;
   }

   default void onPacketDelay2(EventPacketDelay event) {
   }

   static EventPacketDelay onPacketDelay2(Packet packet, INetHandler netHandler, EnumPacketDirection enumPacketDirection) {
      EventPacketDelay event = new EventPacketDelay(PacketDelayDirection.INCOMING, packet, netHandler, enumPacketDirection);
      EventManager.getEventBus().post(25, event);
      return event;
   }
}

package gale.engine.utils.network;

import gale.engine.vanilla.EntityData;
import gale.engine.vanilla.VanillaExt;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraft.network.play.server.S18PacketEntityTeleport;
import net.minecraft.util.Vec3;

/**
 * Augustus's ServerEntityPositionTracker: the entities' server positions as the movement packets arrive (network
 * thread), before vanilla applies them. Entities come from Augustus's TRACKED_ENTITIES (filled by MixinWorldClient).
 */
public class ServerEntityPositionTracker {
   public static final ConcurrentHashMap<Integer, Entity> TRACKED_ENTITIES = new ConcurrentHashMap<Integer, Entity>();

   public static void onPacket(Packet packet, EnumPacketDirection direction) {
      if (direction != EnumPacketDirection.CLIENTBOUND) {
         return;
      }

      if (packet instanceof S14PacketEntity) {
         S14PacketEntity move = (S14PacketEntity)packet;
         Entity entity = trackedById(move);
         if (entity instanceof EntityLivingBase) {
            EntityData data = EntityData.of(entity);
            data.realServerPosX = data.realServerPosX + move.func_149062_c();
            data.realServerPosY = data.realServerPosY + move.func_149061_d();
            data.realServerPosZ = data.realServerPosZ + move.func_149064_e();
            updateServerPosition(packet, data);
         }
      } else if (packet instanceof S18PacketEntityTeleport) {
         S18PacketEntityTeleport teleport = (S18PacketEntityTeleport)packet;
         Entity entity = TRACKED_ENTITIES.get(teleport.getEntityId());
         if (entity instanceof EntityLivingBase) {
            EntityData data = EntityData.of(entity);
            data.realServerPosX = teleport.getX();
            data.realServerPosY = teleport.getY();
            data.realServerPosZ = teleport.getZ();
            updateServerPosition(packet, data);
         }
      } else if (packet instanceof S12PacketEntityVelocity) {
         final S12PacketEntityVelocity velocity = (S12PacketEntityVelocity)packet;
         VanillaExt.runOnMainThreadImmediate(() -> {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.theWorld == null) {
               return;
            }

            Entity entity = mc.theWorld.getEntityByID(velocity.getEntityID());
            if (entity instanceof EntityLivingBase) {
               EntityData data = EntityData.of(entity);
               data.lastMotionX = (double)velocity.getMotionX() / 8000.0;
               data.lastMotionY = (double)velocity.getMotionY() / 8000.0;
               data.lastMotionZ = (double)velocity.getMotionZ() / 8000.0;
            }
         });
      }
   }

   /** S14's entity id is private in 1.8.9 (Augustus added a getter); the world lookup needs the game thread, so read it. */
   private static Entity trackedById(S14PacketEntity packet) {
      return TRACKED_ENTITIES.get(((gale.engine.mixin.accessor.S14PacketEntityAccessor)packet).gale$getEntityId());
   }

   @SuppressWarnings("unchecked")
   private static void updateServerPosition(final Packet packet, final EntityData data) {
      data.trackedPosX = data.predictedPosX;
      data.trackedPosY = data.predictedPosY;
      data.trackedPosZ = data.predictedPosZ;
      data.predictedPosX = data.realPosX;
      data.predictedPosY = data.realPosY;
      data.predictedPosZ = data.realPosZ;
      data.realPosX = (double)data.realServerPosX / 32.0;
      data.realPosY = (double)data.realServerPosY / 32.0;
      data.realPosZ = (double)data.realServerPosZ / 32.0;
      final Vec3 position = new Vec3(data.realPosX, data.realPosY, data.realPosZ);
      VanillaExt.runOnMainThreadImmediate(() -> data.packetPositionMap.put(packet, position));
      data.realPosRotationIncrements = 3;
   }
}

package gale.engine.vanilla;

import gale.engine.utils.BoundedHistoryList;
import java.util.HashMap;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;

/**
 * The fields Augustus added to Entity, EntityLivingBase and EntityPlayerSP, kept per entity in an object a mixin hangs
 * on Entity ({@link IAugEntity}). The ported code reads and writes them as {@code AugData.of(entity).realPosX}; the
 * mixins in gale.engine.mixin keep them up to date where Augustus's patched vanilla did (server position tracking,
 * position and motion histories, hurt time, the local player's ground / air ticks and reported rotation...).
 */
public final class EntityData {
   // ---- Entity
   public final BoundedHistoryList positionHistory = new BoundedHistoryList(23);
   public long lastDamageAttackTime;
   // ---- EntityLivingBase
   public final BoundedHistoryList targetPosHistory = new BoundedHistoryList(23);
   public final BoundedHistoryList motionSnapshotHistory = new BoundedHistoryList(23);
   public final BoundedHistoryList tickSnapshotHistory = new BoundedHistoryList(23);
   public final BoundedHistoryList extraSnapshotHistory = new BoundedHistoryList(23);
   public final HashMap packetPositionMap = new HashMap();
   public int clientHurtTime;
   public float rotationPitchHead;
   public float prevRotationPitchHead;
   public int realPosRotationIncrements;
   public double realPosX;
   public double realPosY;
   public double realPosZ;
   public double predictedPosX;
   public double predictedPosY;
   public double predictedPosZ;
   public double trackedPosX;
   public double trackedPosY;
   public double trackedPosZ;
   public int realServerPosX;
   public int realServerPosY;
   public int realServerPosZ;
   public double lastMotionX;
   public double lastMotionY;
   public double lastMotionZ;
   public Vec3 interpolatedServerPos;
   public Vec3 prevInterpolatedServerPos;
   public Vec3 rawServerPos;
   public Vec3 prevRawServerPos;
   public AxisAlignedBB serverBoundingBox;
   // ---- EntityPlayerSP
   public double lastGroundY;
   public int airTicks;
   public int onGroundTicks;
   public int ticksSinceLastSwing;
   public float prevReportedYaw;
   public float prevReportedPitch;
   public Vec3 serverPos = new Vec3(0.0, 0.0, 0.0);
   public Vec3 prevServerPos = new Vec3(0.0, 0.0, 0.0);
   public Vec3 renderServerPos = new Vec3(0.0, 0.0, 0.0);
   public Vec3 prevRenderServerPos = new Vec3(0.0, 0.0, 0.0);

   public EntityData(Entity entity) {
      Vec3 pos = new Vec3(entity.posX, entity.posY, entity.posZ);
      this.interpolatedServerPos = pos;
      this.prevInterpolatedServerPos = pos;
      this.rawServerPos = pos;
      this.prevRawServerPos = pos;
      this.realPosX = this.predictedPosX = this.trackedPosX = entity.posX;
      this.realPosY = this.predictedPosY = this.trackedPosY = entity.posY;
      this.realPosZ = this.predictedPosZ = this.trackedPosZ = entity.posZ;
      this.realServerPosX = entity.serverPosX;
      this.realServerPosY = entity.serverPosY;
      this.realServerPosZ = entity.serverPosZ;
   }

   public static EntityData of(Entity entity) {
      return ((IEngineEntity)entity).gale$data();
   }

   /** EntityLivingBase.setInitialServerPosition: a spawn packet's position, in 1/32 blocks. */
   public void setInitialServerPosition(int x, int y, int z) {
      this.realPosX = this.predictedPosX = this.trackedPosX = (double)x / 32.0;
      this.realPosY = this.predictedPosY = this.trackedPosY = (double)y / 32.0;
      this.realPosZ = this.predictedPosZ = this.trackedPosZ = (double)z / 32.0;
      this.realServerPosX = x;
      this.realServerPosY = y;
      this.realServerPosZ = z;
      this.interpolatedServerPos = new Vec3(this.realPosX, this.realPosY, this.realPosZ);
      this.prevInterpolatedServerPos = this.interpolatedServerPos;
      this.rawServerPos = this.prevInterpolatedServerPos;
      this.prevRawServerPos = this.rawServerPos;
   }

   /** EntityPlayerSP.setServerPos: the position of the last movement packet that really left. */
   public void setServerPos(Vec3 pos) {
      this.prevServerPos = this.serverPos;
      this.serverPos = pos;
   }
}

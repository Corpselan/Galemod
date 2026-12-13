package gale.engine.utils.combat;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

/** Reciprocal attack ray with bounded movement history. Contains no client singleton or rendering calls. */
public final class GuardThreatGeometry {
   private GuardThreatGeometry() { }

   public static boolean threatens(EntityPlayer self, EntityLivingBase attacker, double reach, double lookBackTicks) {
      if (self == null || attacker == null || self.worldObj == null || attacker.worldObj != self.worldObj) return false;
      double dx = self.posX - attacker.posX, dz = self.posZ - attacker.posZ;
      float yaw = (float)(Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
      if (Math.abs(MathHelper.wrapAngleTo180_float(yaw - attacker.rotationYawHead)) > 60.0) return false;
      Vec3 eye = attacker.getPositionEyes(1.0F), look = attacker.getLook(1.0F);
      double length = MathHelper.clamp_double(reach, 0.0, 6.0);
      Vec3 end = eye.addVector(look.xCoord * length, look.yCoord * length, look.zCoord * length);
      AxisAlignedBB box = self.getEntityBoundingBox().expand(0.1, 0.1, 0.1);
      double history = MathHelper.clamp_double(lookBackTicks, 0.0, 2.0);
      box = box.addCoord(MathHelper.clamp_double((self.prevPosX - self.posX) * history, -0.3, 0.3),
         MathHelper.clamp_double((self.prevPosY - self.posY) * history, -0.2, 0.2),
         MathHelper.clamp_double((self.prevPosZ - self.posZ) * history, -0.3, 0.3));
      MovingObjectPosition hit = box.calculateIntercept(eye, end);
      if (hit == null && !box.isVecInside(eye)) return false;
      Vec3 intercept = hit == null ? eye : hit.hitVec;
      double distance = eye.squareDistanceTo(intercept);
      MovingObjectPosition wall = self.worldObj.rayTraceBlocks(eye, intercept, false, true, false);
      if (wall != null && wall.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
            && eye.squareDistanceTo(wall.hitVec) < distance) return false;
      for (Entity other : self.worldObj.getEntitiesWithinAABBExcludingEntity(attacker,
            attacker.getEntityBoundingBox().addCoord(look.xCoord * length, look.yCoord * length, look.zCoord * length).expand(0.2, 0.2, 0.2))) {
         if (other == self || !(other instanceof EntityLivingBase) || other.isDead || !other.canBeCollidedWith()) continue;
         AxisAlignedBB otherBox = other.getEntityBoundingBox().expand(0.1, 0.1, 0.1);
         if (otherBox.isVecInside(eye)) return false;
         MovingObjectPosition obstruction = otherBox.calculateIntercept(eye, end);
         if (obstruction != null && eye.squareDistanceTo(obstruction.hitVec) + 0.01 < distance) return false;
      }
      return true;
   }
}

package gale.engine.vanilla;

import gale.engine.mixin.accessor.C03PacketPlayerAccessor;
import gale.engine.mixin.accessor.EntityAccessor;
import gale.engine.mixin.accessor.EntityLivingBaseAccessor;
import gale.engine.mixin.accessor.MovingObjectPositionAccessor;
import gale.engine.mixin.accessor.RenderManagerAccessor;
import gale.engine.mixin.accessor.WorldRendererAccessor;
import gale.engine.hook.EngineHooks;
import java.util.Collection;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.BlockAnvil;
import net.minecraft.block.BlockBeacon;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockBrewingStand;
import net.minecraft.block.BlockButton;
import net.minecraft.block.BlockCommandBlock;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockEnchantmentTable;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockLever;
import net.minecraft.block.BlockNote;
import net.minecraft.block.BlockRedstoneComparator;
import net.minecraft.block.BlockRedstoneRepeater;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.BlockWorkbench;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

/**
 * Methods Augustus added to vanilla classes, as static helpers taking the vanilla object first (the ported code calls
 * {@code AugVanilla.getInterpolatedPos(entity, pt)} where Augustus had {@code entity.getInterpolatedPos(pt)}). Bodies
 * are Augustus's; where Augustus re-implemented something vanilla already does (its "capped" collision search, its own
 * block ray trace), vanilla's version is used, which gives the same result.
 */
public final class VanillaExt {
   public static final Vec3 VEC3_ZERO = new Vec3(0.0, 0.0, 0.0);
   /** Item.attackCooldownTicks (Augustus's 1.9 cooldown model; 3 for every item). */
   public static final int ATTACK_COOLDOWN_TICKS = 3;

   private VanillaExt() {
   }

   // ---------------------------------------------------------------- Entity

   public static Vec3 getInterpolatedPos(Entity e, float pt) {
      if (pt == 1.0F) {
         return new Vec3(e.posX, e.posY, e.posZ);
      }

      return new Vec3(e.prevPosX + (e.posX - e.prevPosX) * (double)pt, e.prevPosY + (e.posY - e.prevPosY) * (double)pt, e.prevPosZ + (e.posZ - e.prevPosZ) * (double)pt);
   }

   public static float getDistanceToEntityBox(Entity self, Entity entity) {
      Vec3 eyes = self.getPositionEyes(1.0F);
      float border = entity.getCollisionBorderSize();
      AxisAlignedBB box = entity.getEntityBoundingBox().expand((double)border, (double)border, (double)border);
      double x = MathHelper.clamp_double(eyes.xCoord, box.minX, box.maxX);
      double y = MathHelper.clamp_double(eyes.yCoord, box.minY, box.maxY);
      double z = MathHelper.clamp_double(eyes.zCoord, box.minZ, box.maxZ);
      return (float)new Vec3(self.posX, self.posY + (double)self.getEyeHeight(), self.posZ).distanceTo(new Vec3(x, y, z));
   }

   public static EnumFacing getHorizontalFacing(Entity e, float yaw) {
      return EnumFacing.getHorizontal(MathHelper.floor_double((double)(yaw * 4.0F / 360.0F) + 0.5) & 3);
   }

   public static Vec3 getLookCustom2(Entity e, float pt, float yaw, float pitch) {
      if (pt != 1.0F && pt != 2.0F) {
         return VanillaAccess.getVectorForRotation(e, e.prevRotationPitch + (e.rotationPitch - e.prevRotationPitch) * pt, e.prevRotationYaw + (e.rotationYaw - e.prevRotationYaw) * pt);
      }

      return VanillaAccess.getVectorForRotation(e, pitch, yaw);
   }

   public static MovingObjectPosition rayTraceCustom(Entity e, double range, float pt, float yaw, float pitch) {
      Vec3 eyes = e.getPositionEyes(pt);
      Vec3 look = getLookCustom2(e, pt, yaw, pitch);
      Vec3 end = eyes.addVector(look.xCoord * range, look.yCoord * range, look.zCoord * range);
      return e.worldObj.rayTraceBlocks(eyes, end, false, false, true);
   }

   public static MovingObjectPosition rayTraceCustom(Entity e, double range, float pt, float yaw, float pitch, double x, double y, double z) {
      x = pt == 1.0F ? x : e.prevPosX + (e.posX - e.prevPosX) * (double)pt;
      y = pt == 1.0F ? y + (double)e.getEyeHeight() : e.prevPosY + (e.posY - e.prevPosY) * (double)pt + (double)e.getEyeHeight();
      z = pt == 1.0F ? z : e.prevPosZ + (e.posZ - e.prevPosZ) * (double)pt;
      if (pt != 1.0F && pt != 2.0F) {
         pitch = e.prevRotationPitch + (e.rotationPitch - e.prevRotationPitch) * pt;
         yaw = e.prevRotationYaw + (e.rotationYaw - e.prevRotationYaw) * pt;
      }

      float cosYaw = MathHelper.cos(-yaw * 0.017453292F - 3.1415927F);
      float sinYaw = MathHelper.sin(-yaw * 0.017453292F - 3.1415927F);
      float cosPitch = -MathHelper.cos(-pitch * 0.017453292F);
      float sinPitch = MathHelper.sin(-pitch * 0.017453292F);
      double dx = (double)(sinYaw * cosPitch);
      double dy = (double)sinPitch;
      double dz = (double)(cosYaw * cosPitch);
      return e.worldObj.rayTraceBlocks(new Vec3(x, y, z), new Vec3(x + dx * range, y + dy * range, z + dz * range), false, false, true);
   }

   public static boolean isInWeb(Entity e) {
      return ((EntityAccessor)e).gale$getIsInWeb();
   }

   // ---------------------------------------------------------------- EntityLivingBase / players

   /** Augustus's getCurrentHealth: the health data watcher value, i.e. vanilla getHealth(). */
   public static float getCurrentHealth(EntityLivingBase e) {
      return e.getHealth();
   }

   public static int getJumpTicks(EntityLivingBase e) {
      return ((EntityLivingBaseAccessor)e).gale$getJumpTicks();
   }

   public static boolean canEntityBeSeen(EntityLivingBase e, double x, double y, double z) {
      return e.worldObj.rayTraceBlocks(new Vec3(e.posX, e.posY + (double)e.getEyeHeight(), e.posZ), new Vec3(x, y, z)) == null;
   }

   public static float getSpeedInAir(EntityPlayer p) {
      return VanillaAccess.getSpeedInAir(p);
   }

   public static void setSpeedInAir(EntityPlayer p, float value) {
      VanillaAccess.setSpeedInAir(p, value);
   }

   public static void setItemInUseCount(EntityPlayer p, int value) {
      VanillaAccess.setItemInUseCount(p, value);
   }

   public static float getLastReportedYaw(EntityPlayerSP p) {
      return VanillaAccess.getLastReportedYaw(p);
   }

   public static float getLastReportedPitch(EntityPlayerSP p) {
      return VanillaAccess.getLastReportedPitch(p);
   }

   public static Vec3 getServerPos(EntityPlayerSP p) {
      return EntityData.of(p).serverPos;
   }

   public static Vec3 getPrevServerPos(EntityPlayerSP p) {
      return EntityData.of(p).prevServerPos;
   }

   public static Vec3 getRenderServerPos(EntityPlayerSP p) {
      return EntityData.of(p).renderServerPos;
   }

   public static Vec3 getPrevRenderServerPos(EntityPlayerSP p) {
      return EntityData.of(p).prevRenderServerPos;
   }

   public static void resetTicksSinceLastSwing(EntityPlayerSP p) {
      EntityData.of(p).ticksSinceLastSwing = 0;
   }

   /** Sprint-boosted base speed with Speed / Slowness (Augustus's EntityPlayerSP.getBaseMoveSpeed). */
   public static double getBaseMoveSpeed(EntityPlayerSP p) {
      Collection effects = p.getActivePotionEffects();
      double speed = (0.30000001192092896 + 1.0) * (double)0.1F;
      if (effects == null) {
         return speed;
      }

      int slowness = -1;
      int swiftness = -1;
      for (Object o : effects) {
         PotionEffect effect = (PotionEffect)o;
         if (effect.getPotionID() == Potion.moveSpeed.id) {
            swiftness = effect.getAmplifier();
         } else if (effect.getPotionID() == Potion.moveSlowdown.id) {
            slowness = effect.getAmplifier();
         }
      }

      if (swiftness >= 0) {
         speed *= (double)(swiftness + 1) * (double)0.2F + 1.0;
      }

      if (slowness >= 0) {
         speed *= (double)(slowness + 1) * (double)-0.15F + 1.0;
      }

      return speed;
   }

   // ---------------------------------------------------------------- World / blocks

   /** Augustus's capped collision search: vanilla's (the cap of 8000 boxes is never reached by a player-sized box). */
   public static List getCollidingBoundingBoxesCapped(World w, Entity entity, AxisAlignedBB box) {
      return w.getCollidingBoundingBoxes(entity, box);
   }

   public static IBlockState getBlockState2(World w, int x, int y, int z) {
      return w.getBlockState(new BlockPos(x, y, z));
   }

   public static IBlockState getBlockState(World w, double x, double y, double z) {
      return w.getBlockState(new BlockPos(MathHelper.floor_double(x), MathHelper.floor_double(y), MathHelper.floor_double(z)));
   }

   public static boolean isAirBlock(World w, int x, int y, int z) {
      return w.isAirBlock(new BlockPos(x, y, z));
   }

   public static MovingObjectPosition rayTraceBlocks(World w, double x, double y, double z, double x2, double y2, double z2) {
      return w.rayTraceBlocks(new Vec3(x, y, z), new Vec3(x2, y2, z2), false, false, false);
   }

   public static MovingObjectPosition rayTraceBlocks(World w, double x, double y, double z, double x2, double y2, double z2, boolean liquids) {
      return w.rayTraceBlocks(new Vec3(x, y, z), new Vec3(x2, y2, z2), liquids, false, false);
   }

   public static MovingObjectPosition rayTraceBlocks(World w, double x, double y, double z, double x2, double y2, double z2, boolean liquids, boolean ignoreNoBox, boolean lastUncollidable) {
      return w.rayTraceBlocks(new Vec3(x, y, z), new Vec3(x2, y2, z2), liquids, ignoreNoBox, lastUncollidable);
   }

   public static MovingObjectPosition rayTraceBlocksFast(World w, double x, double y, double z, double x2, double y2, double z2) {
      return rayTraceBlocks(w, x, y, z, x2, y2, z2, false, false, false);
   }

   public static MovingObjectPosition rayTraceBlocksFast(World w, double x, double y, double z, double x2, double y2, double z2, boolean liquids, boolean ignoreNoBox, boolean lastUncollidable) {
      return rayTraceBlocks(w, x, y, z, x2, y2, z2, liquids, ignoreNoBox, lastUncollidable);
   }

   public static AxisAlignedBB getCollisionBoundingBox(Block block, World w, IBlockState state, int x, int y, int z) {
      return block.getCollisionBoundingBox(w, new BlockPos(x, y, z), state);
   }

   public static void setBlockBoundsBasedOnState(Block block, IBlockAccess w, int x, int y, int z) {
      block.setBlockBoundsBasedOnState(w, new BlockPos(x, y, z));
   }

   /**
    * Augustus's Block.canBlockBeActivated: whether right-clicking the block does something instead of placing (its
    * subclasses returned true for containers, doors, levers...).
    */
   public static boolean canBlockBeActivated(Block block, World w, BlockPos pos, IBlockState state, EntityPlayer player, EnumFacing side, float hx, float hy, float hz) {
      return block instanceof BlockContainer
         || block instanceof BlockWorkbench
         || block instanceof BlockAnvil
         || block instanceof BlockBed
         || block instanceof BlockDoor && block.getMaterial() != net.minecraft.block.material.Material.iron
         || block instanceof BlockTrapDoor && block.getMaterial() != net.minecraft.block.material.Material.iron
         || block instanceof BlockFenceGate
         || block instanceof BlockButton
         || block instanceof BlockLever
         || block instanceof BlockNote
         || block instanceof BlockRedstoneRepeater
         || block instanceof BlockRedstoneComparator
         || block instanceof BlockBeacon
         || block instanceof BlockBrewingStand
         || block instanceof BlockEnchantmentTable
         || block instanceof BlockCommandBlock;
   }

   // ---------------------------------------------------------------- small vanilla value classes

   public static boolean equalsPos(BlockPos a, BlockPos b) {
      return a.getX() == b.getX() && a.getY() == b.getY() && a.getZ() == b.getZ();
   }

   public static boolean equalsXZ(BlockPos a, BlockPos b) {
      return a.getX() == b.getX() && a.getZ() == b.getZ();
   }

   public static boolean isVecInside(AxisAlignedBB b, double x, double y, double z) {
      return x > b.minX && x < b.maxX && y > b.minY && y < b.maxY && z > b.minZ && z < b.maxZ;
   }

   public static boolean isVecInside(AxisAlignedBB b, Vec3 v) {
      return isVecInside(b, v.xCoord, v.yCoord, v.zCoord);
   }

   public static Vec3 getCenter(AxisAlignedBB b) {
      return new Vec3(b.minX + (b.maxX - b.minX) * 0.5, b.minY + (b.maxY - b.minY) * 0.5, b.minZ + (b.maxZ - b.minZ) * 0.5);
   }

   public static AxisAlignedBB fromCenter(double x, double y, double z, double size) {
      return new AxisAlignedBB(x - size / 2.0, y - size / 2.0, z - size / 2.0, x + size / 2.0, y + size / 2.0, z + size / 2.0);
   }

   public static AxisAlignedBB fromCenter(Vec3 v, double size) {
      return fromCenter(v.xCoord, v.yCoord, v.zCoord, size);
   }

   public static MovingObjectPosition calculateInterceptFast(AxisAlignedBB b, double x, double y, double z, double x2, double y2, double z2) {
      return b.calculateIntercept(new Vec3(x, y, z), new Vec3(x2, y2, z2));
   }

   public static MovingObjectPosition calculateInterceptFast(AxisAlignedBB b, Vec3 from, Vec3 to) {
      return b.calculateIntercept(from, to);
   }

   public static double length(Vec3 v) {
      return Math.sqrt(v.xCoord * v.xCoord + v.yCoord * v.yCoord + v.zCoord * v.zCoord);
   }

   public static double lengthSquared(Vec3 v) {
      return v.xCoord * v.xCoord + v.yCoord * v.yCoord + v.zCoord * v.zCoord;
   }

   public static double horizontalLength(Vec3 v) {
      return Math.sqrt(v.xCoord * v.xCoord + v.zCoord * v.zCoord);
   }

   public static Vec3 lerp(Vec3 a, Vec3 b, double t) {
      return new Vec3(a.xCoord + (b.xCoord - a.xCoord) * t, a.yCoord + (b.yCoord - a.yCoord) * t, a.zCoord + (b.zCoord - a.zCoord) * t);
   }

   public static Vec3 scale(Vec3 v, double d) {
      return new Vec3(v.xCoord * d, v.yCoord * d, v.zCoord * d);
   }

   public static double squareDistanceTo(Vec3 v, double x, double y, double z) {
      double dx = x - v.xCoord;
      double dy = y - v.yCoord;
      double dz = z - v.zCoord;
      return dx * dx + dy * dy + dz * dz;
   }

   public static double squareDistanceTo(Vec3 v, Vec3 o) {
      return squareDistanceTo(v, o.xCoord, o.yCoord, o.zCoord);
   }

   public static double distanceTo(Vec3 v, double x, double y, double z) {
      return (double)MathHelper.sqrt_double(squareDistanceTo(v, x, y, z));
   }

   public static double distanceTo(Vec3 v, Vec3 o) {
      return distanceTo(v, o.xCoord, o.yCoord, o.zCoord);
   }

   public static double distanceToXZ(Vec3 v, Vec3 o) {
      double dx = o.xCoord - v.xCoord;
      double dz = o.zCoord - v.zCoord;
      return (double)MathHelper.sqrt_double(dx * dx + dz * dz);
   }

   public static void setBlockPos(MovingObjectPosition hit, BlockPos pos) {
      ((MovingObjectPositionAccessor)hit).gale$setBlockPos(pos);
   }

   public static void setOnGround(C03PacketPlayer packet, boolean onGround) {
      ((C03PacketPlayerAccessor)packet).gale$setOnGround(onGround);
   }

   // ---------------------------------------------------------------- rendering

   public static double getRenderPosX(RenderManager rm) {
      return ((RenderManagerAccessor)rm).gale$getRenderPosX();
   }

   public static double getRenderPosY(RenderManager rm) {
      return ((RenderManagerAccessor)rm).gale$getRenderPosY();
   }

   public static double getRenderPosZ(RenderManager rm) {
      return ((RenderManagerAccessor)rm).gale$getRenderPosZ();
   }

   public static boolean isDrawing(WorldRenderer wr) {
      return ((WorldRendererAccessor)wr).gale$getIsDrawing();
   }

   /** Augustus's FontRenderer.getStringWidthFloat (its fonts measure in floats; vanilla's widths are whole pixels). */
   public static double getStringWidthFloat(FontRenderer fr, String text) {
      return text == null ? 0.0 : (double)fr.getStringWidth(text);
   }

   public static int drawString2(FontRenderer fr, String text, float x, float y, int color) {
      return fr.drawString(text, x, y, color, false);
   }

   // ---------------------------------------------------------------- network and threads

   /** Sends without the Augustus port's own packet hooks seeing it (Augustus's addToSendQueueUnchecked). */
   public static void addToSendQueueUnchecked(NetHandlerPlayClient handler, Packet packet) {
      EngineHooks.sendUnchecked(handler, packet);
   }

   public static void runOnMainThreadImmediate(Runnable runnable) {
      Minecraft mc = Minecraft.getMinecraft();
      if (mc.isCallingFromMinecraftThread()) {
         runnable.run();
      } else {
         mc.addScheduledTask(runnable);
      }
   }
}

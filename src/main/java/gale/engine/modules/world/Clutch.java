package gale.engine.modules.world;

import java.awt.Color;
import java.util.concurrent.ThreadLocalRandom;
import gale.engine.Engine;
import gale.engine.ClientManagers;
import gale.engine.utils.player.SilentSlotManager;
import gale.engine.events.EventClick;
import gale.engine.events.EventMoveInput;
import gale.engine.events.listeners.ClickListener;
import gale.engine.events.listeners.MoveInputListener;
import gale.engine.events.listeners.TickListener;
import gale.engine.events.listeners.SilentSlotListener;
import gale.engine.utils.world.BlockUtil;
import gale.engine.modules.Categorys;
import gale.engine.modules.Module;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.DoubleValue;
import gale.engine.settings.SettingGroup;
import gale.engine.settings.StringValue;
import gale.rotation.MoveFixMode;
import gale.rotation.Rotation;
import net.minecraft.block.material.Material;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

/**
 * Port of Slinky's "Clutch" (src/modules/world/clutch.cpp): places a block for you when you fall.
 *
 * While falling with at least MinHeight blocks of air below, it searches the nearest Manhattan shell of solid blocks
 * (directly below = top face, otherwise the side face that needs the smallest head turn), turns the silent rotation
 * towards a humanised point on that face (BaseSpeed / Acceleration), right-clicks whenever the crosshair ray hits it
 * (ClickSpeed CPS) and afterwards snaps the rotation back to the camera over SnapbackDuration ticks.
 */
public class Clutch extends Module implements TickListener, ClickListener, MoveInputListener, SilentSlotListener {
   private static final double MAX_PLACE_REACH_SQ = 20.1601;
   private static final int[] RANGE_ENTRY_COUNTS = new int[]{1, 6, 19, 43, 79, 123, 163, 167};
   private static final int[] PACKED_OFFSETS = new int[]{
      0x888, 0x887, 0x878, 0x788, 0x988, 0x889, 0x886, 0x877, 0x787, 0x987, 0x868, 0x778, 0x978, 0x688, 0xa88, 0x879,
      0x789, 0x989, 0x88a, 0x885, 0x876, 0x786, 0x986, 0x867, 0x777, 0x977, 0x687, 0xa87, 0x768, 0x968, 0x678, 0xa78,
      0x588, 0xb88, 0x869, 0x779, 0x979, 0x689, 0xa89, 0x87a, 0x78a, 0x98a, 0x88b, 0x884, 0x875, 0x785, 0x985, 0x866,
      0x776, 0x976, 0x686, 0xa86, 0x767, 0x967, 0x677, 0xa77, 0x587, 0xb87, 0x668, 0xa68, 0x578, 0xb78, 0x488, 0xc88,
      0x769, 0x969, 0x679, 0xa79, 0x589, 0xb89, 0x86a, 0x77a, 0x97a, 0x68a, 0xa8a, 0x87b, 0x78b, 0x98b, 0x88c, 0x874,
      0x784, 0x984, 0x865, 0x775, 0x975, 0x685, 0xa85, 0x766, 0x966, 0x676, 0xa76, 0x586, 0xb86, 0x667, 0xa67, 0x577,
      0xb77, 0x487, 0xc87, 0x568, 0xb68, 0x478, 0xc78, 0x669, 0xa69, 0x579, 0xb79, 0x489, 0xc89, 0x76a, 0x96a, 0x67a,
      0xa7a, 0x58a, 0xb8a, 0x86b, 0x77b, 0x97b, 0x68b, 0xa8b, 0x87c, 0x78c, 0x98c, 0x774, 0x974, 0x684, 0xa84, 0x765,
      0x965, 0x675, 0xa75, 0x585, 0xb85, 0x666, 0xa66, 0x576, 0xb76, 0x486, 0xc86, 0x567, 0xb67, 0x477, 0xc77, 0x569,
      0xb69, 0x479, 0xc79, 0x66a, 0xa6a, 0x57a, 0xb7a, 0x48a, 0xc8a, 0x76b, 0x96b, 0x67b, 0xa7b, 0x58b, 0xb8b, 0x77c,
      0x97c, 0x68c, 0xa8c, 0x575, 0xb75, 0x57b, 0xb7b
   };
   private final SettingGroup main;
   private final DoubleValue range;
   private final DoubleValue fov;
   private final DoubleValue minHeight;
   private final DoubleValue clickSpeed;
   private final DoubleValue randomization;
   private final StringValue selectBlocks;
   private final BooleanValue sidewaysOnly;
   private final SettingGroup aim;
   private final DoubleValue aimSpeed;
   private final DoubleValue aimMult;
   private final DoubleValue aimMultStrength;
   private final BooleanValue aimMultipoint;
   private final SettingGroup snapback;
   private final DoubleValue snapbackDelay;
   private final DoubleValue snapbackDuration;
   private final BooleanValue keepJumpDirection;
   private final BooleanValue disableAfterwards;
   private final SettingGroup conditions;
   private final BooleanValue requireAir;
   private final BooleanValue requireDamage;
   private final BooleanValue requireBackwards;
   private double clickCooldown;
   private boolean clutchActive;
   private BlockPos targetBlock = new BlockPos(0, -1000, 0);
   private boolean placeOnTopFace;
   private EnumFacing targetFace = EnumFacing.UP;
   private int blockSlot = -1;
   private boolean spoofActive;
   private int ticksSinceDamage;
   private int postClutchJumpWindow;
   private int snapbackDelayTicks;
   private int snapbackDurationTicks;
   private boolean pendingAutoDisable;
   private Vec3 aimPoint = new Vec3(0.0, 0.0, 0.0);
   private double jumpSnapYawAccum;
   private Rotation spoof;
   private final Drift edgeInset = new Drift();
   private final Drift sideX = new Drift();
   private final Drift sideZ = new Drift();
   private final Drift topX = new Drift();
   private final Drift topZ = new Drift();
   private final Drift verticalYaw = new Drift();
   private final Drift yawSpeed = new Drift();
   private final Drift pitchSpeed = new Drift();

   public Clutch() {
      super("Clutch", "Clutch", new Color(120, 220, 160), Categorys.WORLD);
      // defaults = the "Clutch" entry of the supplied Slinky config (bind 47 = V)
      this.main = new SettingGroup(this, "Main", true);
      this.range = new DoubleValue(this, "Range", 7.0, 1.0, 7.0, 0, this.main);
      this.fov = new DoubleValue(this, "FOV", 360.0, 50.0, 360.0, 0, this.main);
      this.minHeight = new DoubleValue(this, "MinHeight", 4.0, 0.0, 10.0, 0, this.main);
      this.clickSpeed = new DoubleValue(this, "ClickSpeed", 18.0, 10.0, 20.0, 1, this.main);
      this.randomization = new DoubleValue(this, "Randomization", 0.5, 0.0, 1.0, 2, this.main);
      this.selectBlocks = new StringValue(this, "SelectBlocks", "Always", new String[]{"No", "OnDepletion", "Always"}, this.main);
      this.sidewaysOnly = new BooleanValue(this, "OnlyPlaceSideways", false, this.main);
      this.aim = new SettingGroup(this, "Aim", true);
      this.aimSpeed = new DoubleValue(this, "BaseSpeed", 50.0, 20.0, 180.0, 0, this.aim);
      this.aimMult = new DoubleValue(this, "Acceleration", 1.0, 0.3, 1.0, 3, this.aim);
      this.aimMultStrength = new DoubleValue(this, "AccelerationStrength", 1.0, 0.0, 1.0, 2, this.aim);
      this.aimMultipoint = new BooleanValue(this, "Multipoint", false, this.aim);
      this.snapback = new SettingGroup(this, "SnapBack", true);
      this.snapbackDelay = new DoubleValue(this, "SnapbackDelay", 6.0, 1.0, 10.0, 0, this.snapback);
      this.snapbackDuration = new DoubleValue(this, "SnapbackDuration", 4.0, 1.0, 10.0, 0, this.snapback);
      this.keepJumpDirection = new BooleanValue(this, "KeepJumpDirection", true, this.snapback);
      this.disableAfterwards = new BooleanValue(this, "DisableAfterwards", false, this.snapback);
      this.conditions = new SettingGroup(this, "Conditions", true);
      this.requireAir = new BooleanValue(this, "InAir", true, this.conditions);
      this.requireDamage = new BooleanValue(this, "Damaged", false, this.conditions);
      this.requireBackwards = new BooleanValue(this, "MovingBackwards", false, this.conditions);
      this.setKeyCode(47);
   }

   /** Slowly wandering random value (Slinky's DriftNoise). */
   private static final class Drift {
      private float value;
      private float target;
      private long nextChange;

      float sample(float min, float max, double periodSeconds) {
         long now = System.currentTimeMillis();
         if (now >= this.nextChange) {
            this.target = min + ThreadLocalRandom.current().nextFloat() * (max - min);
            this.nextChange = now + (long)(periodSeconds * 1000.0 * (0.5 + ThreadLocalRandom.current().nextDouble()));
         }

         this.value += (this.target - this.value) * 0.2F;
         return Math.max(min, Math.min(max, this.value));
      }
   }

   @Override
   public void onEnable() {
      this.spoof = null;
      this.blockSlot = -1;
      this.clickCooldown = 0.0;
      this.pendingAutoDisable = false;
      this.targetBlock = new BlockPos(0, -1000, 0);
      this.clutchActive = false;
      this.spoofActive = false;
      this.snapbackDelayTicks = 0;
      this.snapbackDurationTicks = 0;
      this.postClutchJumpWindow = 0;
   }

   @Override
   public void onDisable() {
      this.spoof = null;
      this.blockSlot = -1;
      this.clickCooldown = 0.0;
      this.pendingAutoDisable = false;
      this.targetBlock = new BlockPos(0, -1000, 0);
      this.clutchActive = false;
      this.spoofActive = false;
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)40);
      // late on the click bus so autoclickers etc. cannot re-add attack clicks after we released them
      this.toggleEventSubscription((byte)7, 999999);
      this.toggleEventSubscription((byte)21);
      this.toggleEventSubscription((byte)34);
   }

   private static float[] yawPitch(Vec3 from, Vec3 to) {
      double dx = to.xCoord - from.xCoord;
      double dy = to.yCoord - from.yCoord;
      double dz = to.zCoord - from.zCoord;
      float yaw = (float)(Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
      float pitch = (float)(-Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))));
      return new float[]{yaw, pitch};
   }

   private boolean isSolid(BlockPos pos) {
      return mc.theWorld.getBlockState(pos).getBlock().getMaterial() != Material.air;
   }

   private Rotation currentAim() {
      if (this.spoof == null) {
         Rotation prev = ClientManagers.rotationController.getPreviousRotation();
         this.spoof = new Rotation(prev.yaw, prev.pitch);
      }

      return this.spoof;
   }

   private Rotation cameraRotation() {
      return new Rotation(Engine.getInstance().getYawPitchHelper().realYaw, Engine.getInstance().getYawPitchHelper().realPitch);
   }

   // sub_18006BD70: humanised point on the side face of base+offset and its angular distance from the current aim
   private float evaluateSideAimPoint(Vec3 eye, Rotation cur, Vec3 anchor, BlockPos base, int dx, int dy, int dz, Vec3[] out) {
      float rand = (float)this.randomization.getValue();
      float insetNoise = this.edgeInset.sample(0.0F, 0.05F, 1.0);
      double offsetX = (double)(this.sideX.sample(-0.01F, 0.01F, 0.5) * rand);
      double offsetZ = (double)(this.sideZ.sample(-0.01F, 0.01F, 0.5) * rand);
      if (!this.aimMultipoint.getValue()) {
         double fracX = anchor.xCoord - Math.floor(anchor.xCoord);
         double fracZ = anchor.zCoord - Math.floor(anchor.zCoord);
         double gridX = fracX > 0.5 ? Math.abs(fracX - 1.0) : fracX;
         double gridZ = fracZ > 0.5 ? Math.abs(fracZ - 1.0) : fracZ;
         offsetX += (this.aimPoint.xCoord < anchor.xCoord ? -1.0 : 1.0) * gridX;
         offsetZ += (this.aimPoint.zCoord < anchor.zCoord ? -1.0 : 1.0) * gridZ;
      }

      double faceX = dx < 0 ? 1.0 : 0.0;
      double faceZ = dz < 0 ? 1.0 : 0.0;
      double inset = (double)(rand * insetNoise) + 0.1;
      double minX = inset;
      double maxX = 1.0 - inset;
      double minZ = faceZ;
      double maxZ = faceZ;
      if (Math.abs(dx) > Math.abs(dz)) {
         minX = faceX;
         maxX = faceX;
         minZ = inset;
         maxZ = 1.0 - inset;
      }

      int bx = base.getX() + dx;
      int by = base.getY() + dy;
      int bz = base.getZ() + dz;
      double aimX = MathHelper.clamp_double(anchor.xCoord + offsetX, (double)bx + minX, (double)bx + maxX);
      double aimY = (double)by + 0.25 + MathHelper.clamp_double((double)(Math.abs(dx) + Math.abs(dz)) * 0.25, 0.0, 0.65);
      double aimZ = MathHelper.clamp_double(anchor.zCoord + offsetZ, (double)bz + minZ, (double)bz + maxZ);
      Vec3 point = new Vec3(aimX, aimY, aimZ);
      float[] desired = yawPitch(eye, point);
      out[0] = point;
      return Math.abs(MathHelper.wrapAngleTo180_float(desired[0] - cur.yaw)) + Math.abs(desired[1] - cur.pitch);
   }

   private boolean isUsableBlock(ItemStack stack) {
      return stack != null && stack.stackSize > 0 && BlockUtil.isValidScaffoldBlock(stack);
   }

   private void selectBlockSlot(boolean always) {
      int current = mc.thePlayer.inventory.currentItem;
      ItemStack held = mc.thePlayer.getHeldItem();
      this.blockSlot = this.isUsableBlock(held) ? current : -1;
      // OnDepletion only replaces a block stack, never the user's sword/tool.
      if (this.blockSlot >= 0 || !always && held != null && held.stackSize > 0 && !(held.getItem() instanceof ItemBlock)) {
         return;
      }
      int bestCount = 0;
      for (int i = 0; i < 9; i++) {
         ItemStack stack = mc.thePlayer.inventory.getStackInSlot(i);
         if (this.isUsableBlock(stack) && stack.stackSize > bestCount) {
            this.blockSlot = i;
            bestCount = stack.stackSize;
         }
      }
      if (this.blockSlot >= 0) {
         SilentSlotManager.realHotbarSlot = this.blockSlot;
         mc.thePlayer.inventory.currentItem = this.blockSlot;
      }
   }

   @Override
   public void onSilentSlot() {
      if (this.clutchActive && mc.thePlayer != null && this.blockSlot >= 0) {
         SilentSlotManager.requestSlot(this, -100, this.blockSlot, false);
      }
   }

   private EnumFacing sideFacing(int dx, int dz) {
      return Math.abs(dx) > Math.abs(dz) ? (dx < 0 ? EnumFacing.EAST : EnumFacing.WEST)
         : (dz < 0 ? EnumFacing.SOUTH : EnumFacing.NORTH);
   }

   private boolean validTarget(Vec3 eye, BlockPos pos, EnumFacing face, Vec3 point) {
      if (eye.squareDistanceTo(point) >= Math.min(MAX_PLACE_REACH_SQ,
            Math.pow(mc.playerController.getBlockReachDistance(), 2.0))) {
         return false;
      }
      if (!BlockUtil.hasCollisionBox(pos) || BlockUtil.isInteractableBlock(mc.theWorld.getBlockState(pos).getBlock())) {
         return false;
      }
      BlockPos destination = pos.offset(face);
      if (!mc.theWorld.getBlockState(destination).getBlock().isReplaceable(mc.theWorld, destination)
            || mc.thePlayer.getEntityBoundingBox().intersectsWith(new AxisAlignedBB(destination, destination.add(1, 1, 1)))) {
         return false;
      }
      // Extend just inside the face: an endpoint exactly on a block boundary can miss the raycast.
      Vec3 end = point.addVector(-face.getFrontOffsetX() * 0.001,
         -face.getFrontOffsetY() * 0.001, -face.getFrontOffsetZ() * 0.001);
      MovingObjectPosition ray = mc.theWorld.rayTraceBlocks(eye, end, false, true, false);
      return ray != null && ray.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
         && pos.equals(ray.getBlockPos()) && face == ray.sideHit;
   }

   private void handleInactive() {
      this.clutchActive = false;
      this.blockSlot = -1;
      if (this.snapbackDelayTicks > 0) {
         this.snapbackDelayTicks--;
         this.snapbackDurationTicks = (int)this.snapbackDuration.getValue();
      } else if (this.snapbackDurationTicks > 0) {
         this.applyAimOrSnapback(null);
         this.snapbackDurationTicks--;
         return;
      } else {
         this.spoof = null;
         if (this.pendingAutoDisable) {
            this.pendingAutoDisable = false;
            this.setToggled(false);
         }

         return;
      }

      this.applyAimOrSnapback(null);
   }

   // sub_18006A850 apply_aim_or_snapback
   private void applyAimOrSnapback(Vec3 eye) {
      this.spoofActive = true;
      Rotation cur = this.currentAim();
      if (this.clutchActive) {
         Vec3 look = gale.engine.vanilla.VanillaAccess.getVectorForRotation(mc.thePlayer, cur.pitch, cur.yaw);
         Vec3 end = eye.addVector(look.xCoord * 4.4, look.yCoord * 4.4, look.zCoord * 4.4);
         MovingObjectPosition aimHit = mc.theWorld.rayTraceBlocks(eye, end, false, true, false);
         if (aimHit == null || !this.targetBlock.equals(aimHit.getBlockPos()) || aimHit.sideHit != this.targetFace) {
            float[] desired = yawPitch(eye, this.aimPoint);
            float pitchDiff = desired[1] - cur.pitch;
            float yawDiff = (double)desired[1] <= 89.999
               ? MathHelper.wrapAngleTo180_float(desired[0] - cur.yaw)
               : this.verticalYaw.sample(-20.0F, 20.0F, 0.5) * (float)this.randomization.getValue();
            float minScale = (float)(this.randomization.getValue() * -0.25 + 1.0);
            float maxYawStep = this.yawSpeed.sample(minScale, 1.0F, 0.1) * (float)this.aimSpeed.getValue();
            float maxPitchStep = this.pitchSpeed.sample(minScale, 1.0F, 0.1) * (float)this.aimSpeed.getValue();
            float clampedYaw = MathHelper.clamp_float(yawDiff, -maxYawStep, maxYawStep);
            float clampedPitch = MathHelper.clamp_float(pitchDiff, -maxPitchStep, maxPitchStep);
            float yawMult = (float)this.aimMult.getValue() + (ThreadLocalRandom.current().nextFloat() - 0.5F) * 0.1F;
            float pitchMult = (float)this.aimMult.getValue() + (ThreadLocalRandom.current().nextFloat() - 0.5F) * 0.1F;
            float strength = (float)this.aimMultStrength.getValue();
            float stepYaw = clampedYaw + (yawMult * yawDiff - clampedYaw) * strength;
            float stepPitch = clampedPitch + (pitchMult * pitchDiff - clampedPitch) * strength;
            this.spoof = new Rotation(cur.yaw + stepYaw, MathHelper.clamp_float(cur.pitch + stepPitch, -90.0F, 90.0F));
         }
      } else if (this.snapbackDelayTicks <= 0 && this.snapbackDurationTicks > 0) {
         Rotation camera = this.cameraRotation();
         float dYaw = MathHelper.wrapAngleTo180_float(camera.yaw - cur.yaw);
         float dPitch = camera.pitch - cur.pitch;
         float scale = 1.0F / (float)this.snapbackDurationTicks;
         this.spoof = new Rotation(cur.yaw + dYaw * scale, cur.pitch + dPitch * scale);
      }

      ClientManagers.rotationController.requestRotation(this.spoof, -100, this);
   }

   // sub_18006A850 (runs at the start of the tick here, with last tick's positions)
   @Override
   public void onTick() {
      this.clutchActive = false;
      this.spoofActive = false;
      if (mc.thePlayer == null || mc.theWorld == null || mc.currentScreen != null || !mc.inGameHasFocus) {
         this.onDisable();
         this.snapbackDelayTicks = 0;
         this.snapbackDurationTicks = 0;
         this.postClutchJumpWindow = 0;
         return;
      }

      if (ClientManagers.moduleManager.scaffold.isToggled()) {
         // Scaffold has priority: it already places under you and owns rotation + hotbar slot, so stand down fully
         this.spoof = null;
         this.snapbackDelayTicks = 0;
         this.snapbackDurationTicks = 0;
         this.postClutchJumpWindow = 0;
         return;
      }

      boolean onGround = mc.thePlayer.onGround;
      this.ticksSinceDamage = mc.thePlayer.hurtTime == 0 ? this.ticksSinceDamage + 1 : 0;
      if (this.postClutchJumpWindow > 0) {
         this.postClutchJumpWindow--;
         if (onGround && this.spoof != null && this.keepJumpDirection.getValue() && mc.gameSettings.keyBindJump.isKeyDown()) {
            Rotation camera = this.cameraRotation();
            double sign = this.jumpSnapYawAccum < 0.0 ? 1.0 : -1.0;
            float jitterYaw = (float)((5.0 + ThreadLocalRandom.current().nextDouble() * 10.0) * sign);
            float jitterPitch = (float)((5.0 + ThreadLocalRandom.current().nextDouble() * 10.0) * sign);
            this.jumpSnapYawAccum += (double)jitterYaw;
            float rand = (float)this.randomization.getValue();
            this.spoof = new Rotation(camera.yaw + jitterYaw * rand, MathHelper.clamp_float(camera.pitch + jitterPitch * rand, -90.0F, 90.0F));
            this.spoofActive = true;
            this.snapbackDelayTicks = (int)this.snapbackDelay.getValue();
            ClientManagers.rotationController.requestRotation(this.spoof, -100, this);
            return;
         }
      }

      AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox();
      Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
      Rotation cur = this.currentAim();
      if (onGround && this.requireAir.getValue() || this.ticksSinceDamage >= 11 && this.requireDamage.getValue() || mc.thePlayer.ridingEntity != null) {
         this.handleInactive();
         return;
      }

      if (this.requireBackwards.getValue()) {
         double speed = Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ);
         if (speed == 0.0) {
            this.handleInactive();
            return;
         }

         double backRad = (double)mc.thePlayer.rotationYaw * -Math.PI / 180.0 - Math.PI;
         double cos = (Math.sin(backRad) * mc.thePlayer.motionX + Math.cos(backRad) * mc.thePlayer.motionZ) / speed;
         if (Math.acos(MathHelper.clamp_double(cos, -1.0, 1.0)) >= Math.PI * 0.5) {
            this.handleInactive();
            return;
         }
      }

      this.placeOnTopFace = false;
      double centerX = (box.minX + box.maxX) * 0.5;
      double anchorY = box.minY - 0.99;
      double centerZ = (box.minZ + box.maxZ) * 0.5;
      Vec3 anchor = new Vec3(centerX, anchorY, centerZ);
      BlockPos base = new BlockPos(MathHelper.floor_double(centerX), MathHelper.floor_double(anchorY), MathHelper.floor_double(centerZ));
      if (this.minHeight.getValue() > 0.0) {
         int step = 1;
         int checkY = base.getY();
         while (true) {
            if (this.isSolid(new BlockPos(base.getX(), checkY, base.getZ()))) {
               this.handleInactive();
               return;
            }

            float checked = (float)(step++);
            checkY--;
            if (this.minHeight.getValue() <= (double)checked) {
               break;
            }
         }
      }

      int maxEntries = RANGE_ENTRY_COUNTS[MathHelper.clamp_int((int)this.range.getValue(), 1, 7)];
      float bestAngle = Float.MAX_VALUE;
      Vec3 bestAim = null;
      BlockPos bestBlock = null;
      EnumFacing bestFace = null;
      int nearestShell = Integer.MAX_VALUE;
      Vec3[] out = new Vec3[1];
      for (int i = 0; i < maxEntries; i++) {
         int packed = PACKED_OFFSETS[i];
         int dx = (packed & 15) - 8;
         int dy = (packed >> 4 & 15) - 8;
         int dz = (packed >> 8 & 15) - 8;
         int shell = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
         if (shell > nearestShell) {
            break;
         }
         BlockPos pos = base.add(dx, dy, dz);
         if (!this.isSolid(pos)) {
            continue;
         }
         EnumFacing face;
         Vec3 point;
         float angle;
         if (dx == 0 && dz == 0) {
            if (this.sidewaysOnly.getValue()) {
               continue;
            }
            face = EnumFacing.UP;
            float rand = (float)this.randomization.getValue();
            double inset = this.edgeInset.sample(0.0F, 0.05F, 1.0) * rand + 0.1;
            double aimX = MathHelper.clamp_double(centerX + this.topX.sample(-0.1F, 0.1F, 1.0) * rand,
               pos.getX() + inset, pos.getX() + 1.0 - inset);
            double aimZ = MathHelper.clamp_double(centerZ + this.topZ.sample(-0.1F, 0.1F, 1.0) * rand,
               pos.getZ() + inset, pos.getZ() + 1.0 - inset);
            point = new Vec3(aimX, pos.getY() + 1.0, aimZ);
            float[] desired = yawPitch(eye, point);
            angle = Math.abs(MathHelper.wrapAngleTo180_float(desired[0] - cur.yaw)) + Math.abs(desired[1] - cur.pitch);
         } else {
            face = this.sideFacing(dx, dz);
            angle = this.evaluateSideAimPoint(eye, cur, anchor, base, dx, dy, dz, out);
            point = out[0];
         }
         if (angle > this.fov.getValue() || !this.validTarget(eye, pos, face, point)) {
            continue;
         }
         nearestShell = shell;
         // A small angular preference avoids changing faces every tick while still allowing nearer supports.
         float score = angle - (pos.equals(this.targetBlock) && face == this.targetFace ? 5.0F : 0.0F);
         if (score < bestAngle) {
            bestAngle = score;
            bestAim = point;
            bestBlock = pos;
            bestFace = face;
         }
      }
      if (bestBlock == null) {
         this.handleInactive();
         return;
      }
      this.aimPoint = bestAim;
      this.targetBlock = bestBlock;
      this.targetFace = bestFace;
      this.placeOnTopFace = bestFace == EnumFacing.UP;

      this.blockSlot = this.isUsableBlock(mc.thePlayer.getHeldItem()) ? mc.thePlayer.inventory.currentItem : -1;
      if (this.selectBlocks.getSelectedValue().equals("OnDepletion") || this.selectBlocks.getSelectedValue().equals("Always")) {
         this.selectBlockSlot(this.selectBlocks.getSelectedValue().equals("Always"));
      }

      ItemStack held = mc.thePlayer.getHeldItem();
      this.clutchActive = this.blockSlot >= 0 && this.isUsableBlock(held);
      if (!this.clutchActive) {
         this.handleInactive();
         return;
      }

      float maxDelayScale = (float)(this.randomization.getValue() * 0.5 + 1.0);
      this.snapbackDelayTicks = (int)((1.0 + ThreadLocalRandom.current().nextDouble() * (double)(maxDelayScale - 1.0F)) * this.snapbackDelay.getValue());
      this.postClutchJumpWindow = 10;
      this.pendingAutoDisable = this.disableAfterwards.getValue();
      this.applyAimOrSnapback(eye);
   }

   // sub_18006A6E0: right-click whenever the crosshair ray hits the chosen face, at most ClickSpeed times per second
   @Override
   public void onClick(EventClick event) {
      if (this.clutchActive && mc.currentScreen == null) {
         // holding attack while knocked off started mining the block we aim at, and vanilla refuses to place while
         // hitting a block, so the clutch silently did nothing; release the attack key for the clutch ticks
         event.clearLeftClicks();
         event.setLeftMouseDown(false);
         event.setBreakingBlock(false);
         event.setOverrideBlockBreak(true);
         event.setIgnoreVanillaClicks(true);
         event.setRightMouseDown(false);
         event.addRightClicks(-event.getRightClicks());
         event.setBlockBreakAction(null);
      }

      if (this.clickCooldown > 0.0) {
         this.clickCooldown--;
         if (this.clickCooldown > 0.0) {
            return;
         }
      }

      if (!this.clutchActive || mc.currentScreen != null) {
         return;
      }

      MovingObjectPosition hit = mc.objectMouseOver;
      if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK || !hit.getBlockPos().equals(this.targetBlock)) {
         return;
      }

      ItemStack held = mc.thePlayer.getHeldItem();
      if (hit.sideHit == this.targetFace && this.isUsableBlock(held)
            && this.validTarget(mc.thePlayer.getPositionEyes(1.0F), hit.getBlockPos(), hit.sideHit, hit.hitVec)
            && ((ItemBlock)held.getItem()).canPlaceBlockOnSide(mc.theWorld, hit.getBlockPos(), hit.sideHit, mc.thePlayer, held)) {
         event.setAllowRightClick(true);
         event.addRightClicks(1);
         this.clickCooldown += 20.0 / this.clickSpeed.getValue();
         // Re-scan the actual world next tick; a scheduled click does not prove a block was placed.
      }
   }

   // rotation spoof with WASD move-fix while clutching / snapping back
   @Override
   public void onMoveInput3(EventMoveInput event) {
      if (this.spoofActive) {
         event.setMoveFixMode(MoveFixMode.DEFAULT);
      }
   }

   /** True while a clutch placement is in progress (other slot-switching modules should keep their hands off). */
   public boolean isClutching() {
      return this.isToggled() && this.clutchActive;
   }

   @Override
   public String getDebugStatus() {
      if (this.clutchActive) {
         return "clutching " + this.targetBlock.getX() + "," + this.targetBlock.getY() + "," + this.targetBlock.getZ() + (this.placeOnTopFace ? " top" : " side");
      } else if (this.snapbackDelayTicks > 0 || this.snapbackDurationTicks > 0) {
         return "snap-back";
      } else {
         return "idle";
      }
   }
}

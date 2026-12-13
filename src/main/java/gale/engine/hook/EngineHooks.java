package gale.engine.hook;

import gale.Gale;
import gale.engine.EngineSetup;
import gale.engine.Engine;
import gale.engine.ClientManagers;
import gale.engine.events.AttackSlowdownStage;
import gale.engine.events.ClickButtonType;
import gale.engine.events.EventAttackSlowdown;
import gale.engine.events.EventClick;
import gale.engine.events.EventMotion;
import gale.engine.events.EventMouseMove;
import gale.engine.events.EventMove;
import gale.engine.events.EventMoveEntity;
import gale.engine.events.EventMoveInput;
import gale.engine.events.EventPacket;
import gale.engine.events.EventUpdate;
import gale.engine.events.MoveEntityPhase;
import gale.engine.events.MoveEventType;
import gale.engine.events.MoveInputStage;
import gale.engine.events.PacketStage;
import gale.engine.events.RenderPassType;
import gale.engine.events.TickPhase;
import gale.engine.events.listeners.AttackEntityListener;
import gale.engine.events.listeners.AttackSlowdownListener;
import gale.engine.events.listeners.ClickListener;
import gale.engine.events.listeners.LoadWorldListener;
import gale.engine.events.listeners.MotionListener;
import gale.engine.events.listeners.MouseMoveListener;
import gale.engine.events.listeners.MoveEntityListener;
import gale.engine.events.listeners.MoveInputListener;
import gale.engine.events.listeners.MoveListener;
import gale.engine.events.listeners.PacketListener;
import gale.engine.events.listeners.RayCastListener;
import gale.engine.events.listeners.RenderListener;
import gale.engine.events.listeners.SilentSlotListener;
import gale.engine.events.listeners.TickListener;
import gale.engine.events.listeners.UpdateListener;
import gale.engine.lib.events.StateTypes;
import gale.engine.mixin.accessor.EntityPlayerSPAccessor;
import gale.engine.mixin.accessor.KeyBindingAccessor;
import gale.engine.mixin.accessor.MinecraftAccessor;
import gale.engine.utils.math.DefaultRandomGenerator;
import gale.engine.utils.network.ServerEntityPositionTracker;
import gale.engine.utils.player.SilentSlotManager;
import gale.rotation.MoveFixMode;
import gale.rotation.Rotation;
import gale.rotation.RotationController;
import gale.rotation.YawPitchHelper;
import gale.engine.utils.simulation.EntityMotionSnapshot;
import gale.engine.utils.simulation.PlayerTickSnapshot;
import gale.engine.vanilla.EntityData;
import gale.engine.vanilla.McState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovementInputFromOptions;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * What Augustus's patched vanilla classes did around the events its modules listen to, called from the mixins in
 * gale.engine.mixin. Each gameplay hook runs only while an Aug module is on ({@link AugPort#isActive()}); otherwise
 * vanilla (and Gale, and other clients) run untouched. The bookkeeping hooks (entity server positions, histories,
 * hurt time...) run whenever the port is installed, so the data is ready the moment a module goes on.
 */
public final class EngineHooks {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static volatile boolean installed;
   /** Set while the port sends a packet its own packet hooks must not see (Augustus's addToSendQueueUnchecked). */
   private static final ThreadLocal<Boolean> SENDING_UNCHECKED = ThreadLocal.withInitial(() -> Boolean.FALSE);
   private static int tickIndexInFrame;
   private static int slotAtTickStart = -1;
   private static boolean clicksHandled;
   private static boolean skipMotionThisTick;
   private static boolean cameraActive;
   private static boolean renderAnglesSaved;
   private static float savedYaw;
   private static float savedPitch;
   private static float savedPrevYaw;
   private static float savedPrevPitch;
   /** Augustus's Minecraft.wasLeftClicking: left button held for breaking at the end of last tick. */
   private static boolean wasLeftClicking;
   private static EventAttackSlowdown pendingSlowdown;
   private static long lastErrorLog;

   private EngineHooks() {
   }

   public static void markInstalled() {
      installed = true;
   }

   public static boolean isInstalled() {
      return installed;
   }

   /** Augustus's control pipeline: clicks, camera, movement packet and input, rotations. */
   private static boolean active() {
      return installed && EngineSetup.isActive();
   }

   /** Augustus's events (packets, ticks, rendering) reach its modules: any ported module is on. */
   private static boolean listening() {
      return installed && EngineSetup.isListening();
   }

   private static boolean inGame() {
      return mc.theWorld != null && mc.thePlayer != null;
   }

   private static void error(String where, Throwable t) {
      long now = System.currentTimeMillis();
      if (now - lastErrorLog > 5000L) {
         lastErrorLog = now;
         Gale.LOG.error("[Engine] hook {} threw", where, t);
      }
   }

   private static RotationController rotations() {
      return ClientManagers.rotationController;
   }

   private static YawPitchHelper camera() {
      return Engine.getInstance().getYawPitchHelper();
   }

   // ================================================================== activation and the camera

   /** Called by AugPort when the first Aug module goes on or the last one goes off. */
   public static void onActiveChanged(boolean on) {
      EntityPlayerSP p = mc.thePlayer;
      if (on) {
         if (p != null) {
            syncCameraToPlayer(p);
         }

         cameraActive = true;
      } else {
         cameraActive = false;
         if (p != null) {
            // back to vanilla: the player's rotation is the camera again
            YawPitchHelper cam = camera();
            p.rotationYaw = cam.realYaw;
            p.rotationPitch = cam.realPitch;
            p.prevRotationYaw = cam.realLastYaw;
            p.prevRotationPitch = cam.realLastPitch;
         }
      }
   }

   private static void syncCameraToPlayer(EntityPlayerSP p) {
      YawPitchHelper cam = camera();
      cam.realYaw = p.rotationYaw;
      cam.realPitch = p.rotationPitch;
      cam.realLastYaw = p.prevRotationYaw;
      cam.realLastPitch = p.prevRotationPitch;
      RotationController rc = rotations();
      rc.setPreviousRotation(new Rotation(p.prevRotationYaw, p.prevRotationPitch));
      rc.setCurrentRotation(new Rotation(p.rotationYaw, p.rotationPitch));
      rc.syncCameraAngles(p.rotationYaw, p.rotationPitch);
   }

   /** Entity.setAngles for the local player (mouse look): the camera angles move, the player follows the controller. */
   public static boolean onSetAngles(Entity entity, float yawDelta, float pitchDelta) {
      if (!cameraActive || entity != mc.thePlayer) {
         return false;
      }

      try {
         EntityPlayerSP p = (EntityPlayerSP)entity;
         Rotation rotation = rotations().applyMouseLookDelta(yawDelta, pitchDelta);
         YawPitchHelper cam = camera();
         float realPitch = cam.realPitch;
         float realYaw = cam.realYaw;
         cam.realYaw = (float)((double)cam.realYaw + (double)yawDelta * 0.15);
         cam.realPitch = (float)((double)cam.realPitch - (double)pitchDelta * 0.15);
         cam.realPitch = MathHelper.clamp_float(cam.realPitch, -90.0F, 90.0F);
         cam.realLastPitch = cam.realLastPitch + (cam.realPitch - realPitch);
         cam.realLastYaw = cam.realLastYaw + (cam.realYaw - realYaw);
         float prevYaw = cam.alignYawToReference(cam.realLastYaw, rotation.yaw);
         p.rotationYaw = rotation.yaw;
         p.rotationPitch = rotation.pitch;
         p.prevRotationPitch = cam.realLastPitch;
         p.prevRotationYaw = prevYaw;
         return true;
      } catch (Throwable t) {
         error("setAngles", t);
         return false;
      }
   }

   /** EntityLivingBase.onUpdate tail: keep the camera's previous angles next to the current ones. */
   public static void onPlayerEntityUpdated(Entity entity) {
      if (cameraActive && entity == mc.thePlayer) {
         YawPitchHelper cam = camera();
         cam.realLastYaw = cam.wrapRelativeYaw(cam.realYaw, cam.realLastYaw);
         cam.realLastPitch = cam.wrapRelativeYaw(cam.realPitch, cam.realLastPitch);
      }
   }

   /** EntityRenderer.renderWorld head: the frame is drawn from the camera, not from the server rotation. */
   public static void onRenderWorldStart() {
      if (!cameraActive || renderAnglesSaved || mc.getRenderViewEntity() != mc.thePlayer || mc.thePlayer == null) {
         return;
      }

      EntityPlayerSP p = mc.thePlayer;
      savedYaw = p.rotationYaw;
      savedPitch = p.rotationPitch;
      savedPrevYaw = p.prevRotationYaw;
      savedPrevPitch = p.prevRotationPitch;
      YawPitchHelper cam = camera();
      p.rotationYaw = cam.realYaw;
      p.rotationPitch = cam.realPitch;
      p.prevRotationYaw = cam.realLastYaw;
      p.prevRotationPitch = cam.realLastPitch;
      renderAnglesSaved = true;
   }

   /** EntityRenderer.updateCameraAndRender tail: back to the server rotation for the next tick. */
   public static void onFrameRendered() {
      if (!renderAnglesSaved) {
         return;
      }

      renderAnglesSaved = false;
      EntityPlayerSP p = mc.thePlayer;
      if (p != null) {
         p.rotationYaw = savedYaw;
         p.rotationPitch = savedPitch;
         p.prevRotationYaw = savedPrevYaw;
         p.prevRotationPitch = savedPrevPitch;
      }
   }

   /** EntityPlayerSP.updateEntityActionState tail: the hand sways with the camera (Augustus used realYaw). */
   public static void onUpdateArmSway(EntityPlayerSP p) {
      if (cameraActive && p == mc.thePlayer) {
         YawPitchHelper cam = camera();
         p.renderArmPitch = (float)((double)p.prevRenderArmPitch + (double)(cam.realPitch - p.prevRenderArmPitch) * 0.5);
         p.renderArmYaw = (float)((double)p.prevRenderArmYaw + (double)(cam.realYaw - p.prevRenderArmYaw) * 0.5);
      }
   }

   /** NetHandlerPlayClient.handlePlayerPosLook tail: a server teleport sets the camera too (unless it kept the rotation). */
   public static void onServerPositionLook(S08PacketPlayerPosLook packet) {
      EntityPlayerSP p = mc.thePlayer;
      if (!installed || p == null) {
         return;
      }

      try {
         boolean relativeZero = packet.func_179834_f().contains(S08PacketPlayerPosLook.EnumFlags.X_ROT)
            && packet.func_179834_f().contains(S08PacketPlayerPosLook.EnumFlags.Y_ROT)
            && packet.getYaw() == 0.0F
            && packet.getPitch() == 0.0F;
         if (cameraActive) {
            camera().syncPlayerAngles(p, relativeZero);
         }
      } catch (Throwable t) {
         error("S08", t);
      }
   }

   // ================================================================== game loop and runTick

   /** Minecraft.runGameLoop, before running this frame's ticks. */
   public static void onFrameTicksStart() {
      if (!installed) {
         return;
      }

      tickIndexInFrame = 0;
      try {
         ClientManagers.moduleManager.rotationHandler.framesSinceLastTick++;
         if (listening() && FrameTimer.elapsedTicks() > 0) {
            TickListener.onTick2(TickPhase.PRE);
         }
      } catch (Throwable t) {
         error("tick PRE", t);
      }
   }

   /** Minecraft.runGameLoop, after this frame's ticks. */
   public static void onFrameTicksEnd() {
      if (!installed) {
         return;
      }

      try {
         int elapsed = FrameTimer.elapsedTicks();
         if (elapsed > 0) {
            McState.ranMultipleTicks = elapsed > 1;
            if (listening()) {
               TickListener.onTick2(TickPhase.POST);
            }

            ClientManagers.moduleManager.rotationHandler.framesPerTick = ClientManagers.moduleManager.rotationHandler.framesSinceLastTick;
            ClientManagers.moduleManager.rotationHandler.framesSinceLastTick = 0;
         }
      } catch (Throwable t) {
         error("tick POST", t);
      }

      McState.previousScreen = mc.currentScreen;
   }

   /** Minecraft.runTick, first instruction. */
   public static void onRunTickHead() {
      if (!installed) {
         return;
      }

      tickIndexInFrame++;
      clicksHandled = false;
      skipMotionThisTick = false;
      EngineSetup.tickHead();
      if (mc.currentScreen == null) {
         McState.ticksWithoutScreen++;
      } else {
         McState.ticksWithoutScreen = 0;
      }

      slotAtTickStart = mc.thePlayer == null ? -1 : mc.thePlayer.inventory.currentItem;
   }

   /** Minecraft.runTick, just before the crosshair pick: the rotation tick (only the frame's first tick, as in Augustus). */
   public static void beforeMouseOver() {
      if (!listening() || !inGame()) {
         return;
      }

      try {
         boolean tickMode = ClientManagers.moduleManager.rotationHandler.rotationMode.getSelectedValue().equals("Tick");
         if (tickIndexInFrame == 1 || tickMode) {
            if (!active()) {
               // only modules that show things are on: their tick, without the rotation work
               TickListener.onTick2(TickPhase.EARLY);
               return;
            }

            RotationController rc = rotations();
            rc.beginRotationTick(new Rotation(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch), tickIndexInFrame);
            TickListener.onTick2(TickPhase.EARLY);
            // Gale's features ask through gale.rotation.GaleRotation
            gale.rotation.GaleRotation.applyRequests(rc);
            rc.applyServerRotation();
         }
      } catch (Throwable t) {
         error("rotation tick", t);
      }
   }

   /** Minecraft.runTick, right after the crosshair pick. */
   public static void afterMouseOver() {
      if (!active() || !inGame()) {
         return;
      }

      try {
         RayCastListener.onRayCast2();
      } catch (Throwable t) {
         error("raycast", t);
      }

      MovingObjectPosition over = mc.objectMouseOver;
      boolean hitLiving = over != null && over.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY && over.entityHit instanceof EntityLivingBase;
      McState.ticksLookingAtEntity = hitLiving ? McState.ticksLookingAtEntity + 1 : 0;
      McState.ticksNotLookingAtEntity = hitLiving ? 0 : McState.ticksNotLookingAtEntity + 1;
   }

   /** Minecraft.runTick, after the hotbar keys: Augustus's silent slot resolution. */
   public static void onSilentSlot() {
      EntityPlayerSP p = mc.thePlayer;
      if (!installed || p == null) {
         return;
      }

      int current = p.inventory.currentItem;
      if (current != slotAtTickStart) {
         SilentSlotManager.realHotbarSlot = current;
      }

      if (!active()) {
         SilentSlotManager.realHotbarSlot = current;
         SilentSlotManager.resetSlot(current);
         return;
      }

      try {
         SilentSlotListener.onSilentSlot(StateTypes.PRE);
         SilentSlotManager.resetSlot(p.inventory.currentItem);
         SilentSlotListener.onSilentSlot(StateTypes.POST);
         if (McState.isNotInGui(mc)) {
            p.inventory.currentItem = SilentSlotManager.tickAndResolveSlot();
         }
      } catch (Throwable t) {
         error("silent slot", t);
      }
   }

   /** Minecraft.runTick, before the TICK phase work (updateRenderer). */
   public static void onTickPhase() {
      if (listening() && mc.thePlayer != null) {
         try {
            TickListener.onTick2(TickPhase.TICK);
         } catch (Throwable t) {
            error("tick TICK", t);
         }
      }
   }

   /** Minecraft.runTick, last instruction. */
   public static void onRunTickEnd() {
      if (listening() && inGame()) {
         try {
            TickListener.onTick2(TickPhase.LATE);
         } catch (Throwable t) {
            error("tick LATE", t);
         }
      }
      try { gale.engine.utils.combat.BlockHitCounter.tick(); }
      catch (Throwable t) { error("block debug sampling", t); }
   }

   public static void onLoadWorld(World world) {
      if (installed) {
         gale.engine.utils.combat.BlockHitCounter.resetForWorld();
         try {
            LoadWorldListener.onLoadWorld2(world);
         } catch (Throwable t) {
            error("load world", t);
         }
      }
   }

   // ================================================================== clicks

   private static int pressTime(KeyBinding key) {
      return ((KeyBindingAccessor)key).gale$getPressTime();
   }

   private static void setPressTime(KeyBinding key, int value) {
      ((KeyBindingAccessor)key).gale$setPressTime(value);
   }

   /**
    * How many more ticks this frame runs after the current one (Augustus's Minecraft.remainingTicksInFrame, above 0 only
    * when the game catches up). McState's field of that name is never set, so KillAura's NoLoopHit does nothing.
    */
   public static int remainingTicksInFrame() {
      return Math.max(0, FrameTimer.elapsedTicks() - tickIndexInFrame);
   }

   public static boolean areClicksHandled() {
      return clicksHandled;
   }

   /**
    * Minecraft.runTick, where vanilla handles attack / use / pick: Augustus's EventClick. Modules add or clear clicks,
    * hold or release the buttons, forbid right clicks... then the clicks run as Augustus ran them. Vanilla's own click
    * section is then skipped for this tick (see MixinMinecraft's redirects).
    */
   public static void processClicks() {
      clicksHandled = false;
      if (!active() || !inGame() || mc.currentScreen != null && !mc.currentScreen.allowUserInput) {
         return;
      }

      try {
         GameSettings gs = mc.gameSettings;
         MinecraftAccessor access = (MinecraftAccessor)mc;
         EventClick.tickCounter.increment();
         EventClick.clicksThisTick = 0;
         boolean useDown = gs.keyBindUseItem.isKeyDown();
         boolean attackDown = gs.keyBindAttack.isKeyDown();
         Runnable click = access::gale$invokeClickMouse;
         Runnable rightClick = access::gale$invokeRightClickMouse;
         EventClick event = ClickListener.onClick(ClickButtonType.LEFT, useDown, attackDown, click, rightClick);
         int left = event.getExecutableLeftClicks(pressTime(gs.keyBindAttack));
         int right = event.getRightClicks() + (event.isIgnoreVanillaClicks() ? 0 : pressTime(gs.keyBindUseItem));
         int middle = event.isIgnoreVanillaClicks() ? 0 : pressTime(gs.keyBindPickBlock);
         boolean rightHeld = event.isRightMouseDown();
         boolean leftHeld = !event.areAttackActionsSuppressed() && event.isLeftMouseDown();
         if (event.isBlockAllClicks()) {
            left = 0;
            right = 0;
            middle = 0;
            rightHeld = false;
            leftHeld = false;
         }

         setPressTime(gs.keyBindAttack, 0);
         setPressTime(gs.keyBindUseItem, 0);
         setPressTime(gs.keyBindPickBlock, 0);
         clicksHandled = true;
         boolean breakBlock = false;
         boolean breakDecided = false;
         if (event.areAttackActionsSuppressed()) {
            breakDecided = true;
         } else if (event.isForceBreakBlock()) {
            breakBlock = true;
            breakDecided = true;
         }

         if (!event.isCancelled()) {
            EntityPlayerSP p = mc.thePlayer;
            if (p.isUsingItem() && (!rightHeld || ClientManagers.moduleManager.fixes.shouldApplyIntaveBlockingFix())) {
               mc.playerController.onStoppedUsingItem(p);
            }

            boolean clicked = false;
            for (int i = 0; i < left; i++) {
               if (!event.isBreakingBlock()
                  && event.getLeftClicks() > 0
                  && mc.objectMouseOver != null
                  && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
                  && wasLeftClicking
                  && DefaultRandomGenerator.instance.nextInt2((byte)0, (byte)100) >= 20) {
                  break; // keep mining: module clicks mostly wait while a block is being broken
               }

               event.getLeftClickAction().run();
               EventClick.pendingBlockBreakDelay = true;
               EventClick.clicksThisTick++;
               clicked = true;
            }

            if (!breakDecided) {
               breakBlock = decideBlockBreak(event, leftHeld);
               breakDecided = true;
            }

            if (breakBlock && !clicked && !EventClick.wasBreakingBlock && mc.objectMouseOver != null) {
               // starting to break needs one click first, as vanilla's held left button gets
               event.getLeftClickAction().run();
               EventClick.pendingBlockBreakDelay = true;
               EventClick.clicksThisTick++;
            }

            for (int i = 0; i < right; i++) {
               if (!event.isAllowRightClick() || ClientManagers.moduleManager.fixes.shouldApplyIntaveBlockingFix()) {
                  break;
               }

               if (i > 0 && !event.isAllowMultiRightClick() || i >= 10) {
                  break;
               }

               event.getRightClickAction().run();
            }

            for (int i = 0; i < middle; i++) {
               ((MinecraftAccessor)mc).gale$invokeMiddleClickMouse();
            }

            if (rightHeld
               && access.gale$getRightClickDelayTimer() == 0
               && !p.isUsingItem()
               && event.isAllowRightClick()
               && !ClientManagers.moduleManager.fixes.shouldApplyIntaveBlockingFix()) {
               event.getRightClickAction().run();
            }

            EventClick.recentClicksBuffer.add((double)EventClick.clicksThisTick);
         }

         if (!breakDecided) {
            breakBlock = decideBlockBreak(event, leftHeld);
         }

         Runnable breakAction = event.areAttackActionsSuppressed() ? null : event.getBlockBreakAction();
         if (breakAction == null) {
            access.gale$invokeSendClickBlockToController(breakBlock);
            EventClick.wasBreakingBlock = breakBlock;
         } else {
            breakAction.run();
         }

         wasLeftClicking = breakBlock;
      } catch (Throwable t) {
         error("clicks", t);
      }
   }

   private static boolean decideBlockBreak(EventClick event, boolean leftHeld) {
      int leftClickCounter = ((MinecraftAccessor)mc).gale$getLeftClickCounter();
      if (event.isOverrideBlockBreak()) {
         return leftClickCounter <= 100 && event.isBreakingBlock() && mc.currentScreen == null;
      }

      if (event.isDelayBlockBreak()) {
         return leftClickCounter <= 100 && EventClick.shouldBreakBlockAfterDelay(event.isDelayBlockBreak());
      }

      return leftClickCounter <= 100 && mc.currentScreen == null && leftHeld && mc.inGameHasFocus;
   }

   // ================================================================== local player update and movement packet

   /** EntityPlayerSP.onUpdate, before super.onUpdate. */
   public static void onPlayerUpdatePre(EntityPlayerSP p) {
      if (active()) {
         try {
            UpdateListener.onUpdate3(StateTypes.PRE);
         } catch (Throwable t) {
            error("update PRE", t);
         }
      }
   }

   /** EntityPlayerSP.onUpdate, after super.onUpdate (movement done, movement packet not sent yet). */
   public static void onPlayerUpdatePost(EntityPlayerSP p) {
      if (!installed) {
         return;
      }

      EntityData data = EntityData.of(p);
      if (p.onGround) {
         data.lastGroundY = p.posY;
         data.onGroundTicks++;
         data.airTicks = 0;
      } else {
         data.airTicks++;
         data.onGroundTicks = 0;
      }

      if (active()) {
         try {
            EventUpdate event = UpdateListener.onUpdate3(StateTypes.POST);
            skipMotionThisTick = event.isCancelled();
         } catch (Throwable t) {
            error("update POST", t);
         }
      }
   }

   /**
    * EntityPlayerSP.onUpdateWalkingPlayer: Augustus's version (EventMotion can change the packet's position, rotation
    * and ground state). Returns true when it replaced vanilla's.
    */
   public static boolean onUpdateWalkingPlayer(EntityPlayerSP p) {
      if (!active()) {
         return false;
      }

      if (skipMotionThisTick) {
         skipMotionThisTick = false;
         return true;
      }

      try {
         EntityPlayerSPAccessor acc = (EntityPlayerSPAccessor)p;
         NetHandlerPlayClient net = p.sendQueue;
         EventMotion event = MotionListener.onMotion(p.onGround, p.rotationYaw, p.rotationPitch, p.posX, p.getEntityBoundingBox().minY, p.posZ);
         boolean sprinting = p.isSprinting();
         if (sprinting != acc.gale$getServerSprintState()) {
            net.addToSendQueue(new C0BPacketEntityAction(p, sprinting ? C0BPacketEntityAction.Action.START_SPRINTING : C0BPacketEntityAction.Action.STOP_SPRINTING));
            acc.gale$setServerSprintState(sprinting);
         }

         boolean sneaking = p.isSneaking();
         if (sneaking != acc.gale$getServerSneakState()) {
            net.addToSendQueue(new C0BPacketEntityAction(p, sneaking ? C0BPacketEntityAction.Action.START_SNEAKING : C0BPacketEntityAction.Action.STOP_SNEAKING));
            acc.gale$setServerSneakState(sneaking);
         }

         if (mc.getRenderViewEntity() == p) {
            double dx = event.getX() - acc.gale$getLastReportedPosX();
            double dy = event.getY() - acc.gale$getLastReportedPosY();
            double dz = event.getZ() - acc.gale$getLastReportedPosZ();
            double dyaw = (double)(event.getYaw() - acc.gale$getLastReportedYaw());
            double dpitch = (double)(event.getPitch() - acc.gale$getLastReportedPitch());
            boolean moved = dx * dx + dy * dy + dz * dz > 9.0E-4 || acc.gale$getPositionUpdateTicks() >= 20;
            boolean rotated = dyaw != 0.0 || dpitch != 0.0;
            if (p.ridingEntity == null) {
               if (moved && rotated) {
                  net.addToSendQueue(new C03PacketPlayer.C06PacketPlayerPosLook(event.getX(), event.getY(), event.getZ(), event.getYaw(), event.getPitch(), event.isOnGround()));
               } else if (moved) {
                  net.addToSendQueue(new C03PacketPlayer.C04PacketPlayerPosition(event.getX(), event.getY(), event.getZ(), event.isOnGround()));
               } else if (rotated) {
                  net.addToSendQueue(new C03PacketPlayer.C05PacketPlayerLook(event.getYaw(), event.getPitch(), event.isOnGround()));
               } else {
                  net.addToSendQueue(new C03PacketPlayer(event.isOnGround()));
               }
            } else {
               net.addToSendQueue(new C03PacketPlayer.C06PacketPlayerPosLook(p.motionX, -999.0, p.motionZ, event.getYaw(), event.getPitch(), event.isOnGround()));
               moved = false;
            }

            acc.gale$setPositionUpdateTicks(acc.gale$getPositionUpdateTicks() + 1);
            if (moved) {
               acc.gale$setLastReportedPosX(event.getX());
               acc.gale$setLastReportedPosY(event.getY());
               acc.gale$setLastReportedPosZ(event.getZ());
               acc.gale$setPositionUpdateTicks(0);
            }

            EntityData data = EntityData.of(p);
            data.prevReportedYaw = acc.gale$getLastReportedYaw();
            data.prevReportedPitch = acc.gale$getLastReportedPitch();
            if (rotated) {
               acc.gale$setLastReportedYaw(event.getYaw());
               acc.gale$setLastReportedPitch(event.getPitch());
            }
         }

         MotionListener.onMotion2();
         EntityData data = EntityData.of(p);
         data.renderServerPos = data.serverPos;
         data.prevRenderServerPos = data.prevServerPos;
      } catch (Throwable t) {
         error("motion", t);
      }

      return true;
   }

   /** Vanilla's onUpdateWalkingPlayer ran (no Aug module on): keep Augustus's reported-rotation history. */
   public static void afterVanillaWalkingPlayer(EntityPlayerSP p, float yawBefore, float pitchBefore) {
      if (installed) {
         EntityData data = EntityData.of(p);
         data.prevReportedYaw = yawBefore;
         data.prevReportedPitch = pitchBefore;
         data.renderServerPos = data.serverPos;
         data.prevRenderServerPos = data.prevServerPos;
      }
   }

   // ================================================================== movement input

   private static float yawDriftOffset;
   private static boolean moveFixActive;

   /**
    * MovementInputFromOptions.updatePlayerMoveState: Augustus's version (the PRE move-input event, then MoveFix: with a
    * silent rotation the keys are turned so you still walk where the camera looks). Returns true when it replaced vanilla's.
    */
   public static boolean onUpdatePlayerMoveState(MovementInputFromOptions in, GameSettings gs) {
      if (!active() || mc.thePlayer == null) {
         return false;
      }

      try {
         float forward = 0.0F;
         float strafe = 0.0F;
         if (gs.keyBindForward.isKeyDown()) {
            forward++;
         }

         if (gs.keyBindBack.isKeyDown()) {
            forward--;
         }

         if (gs.keyBindLeft.isKeyDown()) {
            strafe++;
         }

         if (gs.keyBindRight.isKeyDown()) {
            strafe--;
         }

         in.moveForward = forward;
         in.moveStrafe = strafe;
         McState.rawMoveForward = forward;
         McState.rawMoveStrafe = strafe;
         in.jump = gs.keyBindJump.isKeyDown();
         in.sneak = gs.keyBindSneak.isKeyDown();
         EventMoveInput event = MoveInputListener.onMoveInput(in.moveStrafe, in.moveForward, in.jump, in.sneak, MoveInputStage.PRE);
         in.moveStrafe = event.getMoveStrafe();
         in.moveForward = event.getMoveForward();
         in.jump = event.isJump();
         in.sneak = event.isSneak();
         double sneakForward = event.getSneakForwardMultiplier();
         double sneakStrafe = event.getSneakStrafeMultiplier();
         if (in.sneak) {
            in.moveStrafe = (float)((double)in.moveStrafe * sneakStrafe);
            in.moveForward = (float)((double)in.moveForward * sneakForward);
         }

         float preForward = in.moveForward;
         if (!moveFixActive && event.getMoveFixMode() == MoveFixMode.NONE) {
            yawDriftOffset = 0.0F;
         } else {
            float diff = MathHelper.wrapAngleTo180_float(event.getYaw() + yawDriftOffset - mc.thePlayer.rotationYaw);
            float f5 = 0.0F;
            float f6 = 0.0F;
            float ms = in.moveStrafe;
            float mf = in.moveForward;
            if ((double)diff >= 22.5 && (double)diff < 67.5) {
               f6 += ms;
               f5 += mf;
               f6 -= mf;
               f5 += ms;
            } else if ((double)diff >= 67.5 && (double)diff < 112.5) {
               f6 -= mf;
               f5 += ms;
            } else if ((double)diff >= 112.5 && (double)diff < 157.5) {
               f6 -= ms;
               f5 -= mf;
               f6 -= mf;
               f5 += ms;
            } else if ((double)diff >= 157.5 || (double)diff <= -157.5) {
               f6 -= ms;
               f5 -= mf;
            } else if ((double)diff > -157.5 && (double)diff <= -112.5) {
               f6 -= ms;
               f5 -= mf;
               f6 += mf;
               f5 -= ms;
            } else if ((double)diff > -112.5 && (double)diff <= -67.5) {
               f6 += mf;
               f5 -= ms;
            } else if ((double)diff > -67.5 && (double)diff <= -22.5) {
               f6 += ms;
               f5 += mf;
               f6 += mf;
               f5 -= ms;
            } else {
               f6 += ms;
               f5 += mf;
            }

            if (in.sneak) {
               in.moveForward = (float)MathHelper.clamp_double((double)f5, -sneakForward, sneakForward);
               in.moveStrafe = (float)MathHelper.clamp_double((double)f6, -sneakStrafe, sneakStrafe);
            } else {
               f5 = (float)MathHelper.clamp_double((double)f5, -1.0, 1.0);
               f6 = (float)MathHelper.clamp_double((double)f6, -1.0, 1.0);
               if (event.isPreventInstantReverse()) {
                  float reverse = preForward - f5;
                  if (reverse >= 2.0F || reverse <= -2.0F) {
                     f5 = 0.0F;
                  }
               }

               in.moveForward = f5;
               in.moveStrafe = f6;
            }

            yawDriftOffset = 0.0F;
         }

         moveFixActive = event.getMoveFixMode() != MoveFixMode.NONE;
         return true;
      } catch (Throwable t) {
         error("move input", t);
         return false;
      }
   }

   /** EntityPlayerSP.onLivingUpdate, before the sprint decision: the POST move-input event. */
   public static void onMoveInputPost(EntityPlayerSP p) {
      if (!active() || p.movementInput == null) {
         return;
      }

      try {
         EventMoveInput event = MoveInputListener.onMoveInput(p.movementInput.moveStrafe, p.movementInput.moveForward, p.movementInput.jump, p.movementInput.sneak, MoveInputStage.POST);
         p.movementInput.moveForward = event.getMoveForward();
         p.movementInput.moveStrafe = event.getMoveStrafe();
      } catch (Throwable t) {
         error("move input POST", t);
      }
   }

   /** Augustus's SPRINT event of this tick: {overrideKey, keyDown, force, keepOnCollision, ignoreHunger, wasSprinting}. */
   private static boolean[] sprintFlags;

   /** EntityPlayerSP.onLivingUpdate, before vanilla's sprint logic (with the POST move input): the SPRINT event. */
   public static void onSprintLogicStart(EntityPlayerSP p) {
      sprintFlags = null;
      if (!active() || p != mc.thePlayer) {
         return;
      }

      try {
         gale.engine.events.EventSprint e = gale.engine.events.listeners.SprintListener.onSprint4(gale.engine.events.SprintEventType.SPRINT);
         sprintFlags = new boolean[]{e.isOverrideSprintKey(), e.isSprintKeyDown(), e.isForceSprint(), e.isKeepSprintOnCollision(), e.isIgnoreHunger(), p.isSprinting()};
      } catch (Throwable t) {
         error("sprint", t);
      }
   }

   /**
    * EntityPlayerSP.onLivingUpdate, right after vanilla's sprint logic: what Augustus's patched logic did differently
    * (its sprint key, sprinting through hunger, keeping sprint against walls, forced sprint).
    */
   public static void onSprintLogicEnd(EntityPlayerSP p) {
      boolean[] f = sprintFlags;
      sprintFlags = null;
      if (f == null || p.movementInput == null) {
         return;
      }

      try {
         boolean forward = p.movementInput.moveForward >= 0.8F;
         boolean food = (float)p.getFoodStats().getFoodLevel() > 6.0F || f[4] || p.capabilities.allowFlying;
         boolean free = !p.isUsingItem() && !p.isPotionActive(net.minecraft.potion.Potion.blindness) && !p.isSneaking();
         boolean key = f[0] ? f[1] : mc.gameSettings.keyBindSprint.isKeyDown();
         if (!p.isSprinting() && forward && food && free && (key || f[5] && f[4])) {
            p.setSprinting(true);
         }

         if (f[3] && f[5] && !p.isSprinting() && p.isCollidedHorizontally && forward && food && free) {
            p.setSprinting(true);
         }

         if (f[2]) {
            p.setSprinting(true);
         }
      } catch (Throwable t) {
         error("sprint end", t);
      }
   }

   /** EntityPlayer.getAIMoveSpeed for you: Augustus's MOTION_SPRINT (sprint speed without sprinting). */
   public static float onAIMoveSpeed(net.minecraft.entity.player.EntityPlayer p, float speed) {
      if (!active() || p != mc.thePlayer) {
         return speed;
      }

      try {
         if (gale.engine.events.listeners.SprintListener.onSprint4(gale.engine.events.SprintEventType.MOTION_SPRINT).isMotionSprint()) {
            return (float)gale.engine.vanilla.VanillaExt.getBaseMoveSpeed((EntityPlayerSP)p);
         }
      } catch (Throwable t) {
         error("move speed", t);
      }

      return speed;
   }

   /** EntityPlayerSP.onLivingUpdate, before the flying / horse jump handling: the POST_JUMP move-input event. */
   public static void onMoveInputPostJump(EntityPlayerSP p) {
      if (!active() || p.movementInput == null) {
         return;
      }

      try {
         EventMoveInput event = MoveInputListener.onMoveInput(p.movementInput.moveStrafe, p.movementInput.moveForward, p.movementInput.jump, p.movementInput.sneak, MoveInputStage.POST_JUMP);
         p.movementInput.jump = event.isJump();
      } catch (Throwable t) {
         error("move input POST_JUMP", t);
      }
   }

   /** Entity.moveFlying for the local player: EventMove can change the yaw and the input. Returns true when handled. */
   public static boolean onMoveFlying(Entity e, float strafe, float forward, float friction) {
      if (!active() || e != mc.thePlayer) {
         return false;
      }

      try {
         EventMove event = MoveListener.onMove(e.rotationYaw, forward, strafe, friction, MoveEventType.MOVE_FLYING);
         if (event.isCancelled()) {
            return true;
         }

         strafe = event.getStrafe();
         forward = event.getForward();
         friction = event.getFriction();
         float f4 = strafe * strafe + forward * forward;
         if (f4 >= 1.0E-4F) {
            f4 = MathHelper.sqrt_float(f4);
            if (f4 < 1.0F) {
               f4 = 1.0F;
            }

            f4 = friction / f4;
            strafe *= f4;
            forward *= f4;
            float sin = MathHelper.sin(event.getYaw() * (float)Math.PI / 180.0F);
            float cos = MathHelper.cos(event.getYaw() * (float)Math.PI / 180.0F);
            e.motionX += (double)(strafe * cos - forward * sin);
            e.motionZ += (double)(forward * cos + strafe * sin);
         }

         return true;
      } catch (Throwable t) {
         error("moveFlying", t);
         return false;
      }
   }

   private static float jumpYawRestore = Float.NaN;

   /** EntityLivingBase.jump head for the local player: returns true to cancel the jump. Sets the jump's yaw (EventMove). */
   public static boolean onJumpStart(EntityLivingBase e) {
      if (!active() || e != mc.thePlayer) {
         return false;
      }

      try {
         EventMove event = MoveListener.onMove(e.rotationYaw, MoveEventType.JUMP);
         if (event.isCancelled()) {
            return true;
         }

         float yaw = event.getYaw();
         gale.engine.events.EventSprint sprint = gale.engine.events.listeners.SprintListener.onSprint4(gale.engine.events.SprintEventType.JUMP_SPRINT);
         jumpOmniSprint = sprint.isOmniJumpSprint();
         jumpBoost = sprint.isApplyJumpBoost();
         if (jumpOmniSprint && e instanceof EntityPlayerSP) {
            EntityPlayerSP p = (EntityPlayerSP)e;
            if (p.moveForward < 0.0F) {
               yaw -= 180.0F;
            }

            if (p.moveStrafing != 0.0F && p.moveForward == 0.0F) {
               yaw += p.moveStrafing > 0.0F ? -45.0F : 45.0F;
            }
         }

         if (yaw != e.rotationYaw) {
            jumpYawRestore = e.rotationYaw;
            e.rotationYaw = yaw;
         }
      } catch (Throwable t) {
         error("jump", t);
      }

      return false;
   }

   private static boolean jumpOmniSprint;
   private static boolean jumpBoost = true;

   public static void onJumpEnd(EntityLivingBase e) {
      if (e == mc.thePlayer && active()) {
         // Augustus's jump boost: none when a module says so, and in any direction with omni jump sprint
         float f = e.rotationYaw * 0.017453292F;
         if (!jumpBoost && e.isSprinting()) {
            e.motionX += (double)(net.minecraft.util.MathHelper.sin(f) * 0.2F);
            e.motionZ -= (double)(net.minecraft.util.MathHelper.cos(f) * 0.2F);
         } else if (jumpBoost && jumpOmniSprint && !e.isSprinting()) {
            e.motionX -= (double)(net.minecraft.util.MathHelper.sin(f) * 0.2F);
            e.motionZ += (double)(net.minecraft.util.MathHelper.cos(f) * 0.2F);
         }
      }

      jumpOmniSprint = false;
      jumpBoost = true;
      if (!Float.isNaN(jumpYawRestore) && e == mc.thePlayer) {
         e.rotationYaw = jumpYawRestore;
      }

      jumpYawRestore = Float.NaN;
   }

   private static boolean movingEntity;

   /**
    * Entity.moveEntity head for the local player: EventMoveEntity can change or cancel the move. Returns the new move,
    * or null for "go on unchanged", or a zero-length array for "cancelled".
    */
   public static double[] onMoveEntityPre(Entity e, double x, double y, double z) {
      if (movingEntity || !active() || e != mc.thePlayer) {
         return null;
      }

      try {
         EventMoveEntity event = MoveEntityListener.onMoveEntity(x, y, z, MoveEntityPhase.PRE);
         if (event.isCancelled()) {
            MoveEntityListener.onMoveEntity(event.getX(), event.getY(), event.getZ(), MoveEntityPhase.POST);
            return new double[0];
         }

         if (event.getX() != x || event.getY() != y || event.getZ() != z) {
            movingEntity = true;
            try {
               e.moveEntity(event.getX(), event.getY(), event.getZ());
            } finally {
               movingEntity = false;
            }

            MoveEntityListener.onMoveEntity(event.getX(), event.getY(), event.getZ(), MoveEntityPhase.POST);
            return new double[0];
         }
      } catch (Throwable t) {
         error("moveEntity", t);
      }

      return null;
   }

   public static void onMoveEntityPost(Entity e, double x, double y, double z) {
      if (!movingEntity && active() && e == mc.thePlayer) {
         try {
            MoveEntityListener.onMoveEntity(x, y, z, MoveEntityPhase.POST);
         } catch (Throwable t) {
            error("moveEntity POST", t);
         }
      }
   }

   // ================================================================== combat

   /** EntityPlayer.attackTargetEntityWithCurrentItem: the knockback slowdown factor (vanilla 0.6). */
   public static double attackSlowdownFactor(Entity attacker, double vanilla) {
      if (!active() || attacker != mc.thePlayer) {
         return vanilla;
      }

      try {
         if (pendingSlowdown == null) {
            pendingSlowdown = AttackSlowdownListener.onAttackSlowdown3(AttackSlowdownStage.FIRST);
         }

         return pendingSlowdown.getSlowDownFactor();
      } catch (Throwable t) {
         error("attack slowdown", t);
         return vanilla;
      }
   }

   /** The setSprinting(false) after a knockback hit. */
   public static boolean attackSlowdownSprint(Entity attacker, boolean vanilla) {
      if (!active() || attacker != mc.thePlayer) {
         return vanilla;
      }

      EventAttackSlowdown event = pendingSlowdown;
      return event == null ? vanilla : event.isSprint();
   }

   /** After a hit that dealt no knockback: Augustus's second slowdown stage (off unless a module asks for it). */
   public static void onAttackLanded(Entity attacker) {
      if (!active() || attacker != mc.thePlayer) {
         return;
      }

      if (pendingSlowdown != null) {
         pendingSlowdown = null;
         return;
      }

      try {
         EventAttackSlowdown event = AttackSlowdownListener.onAttackSlowdown3(AttackSlowdownStage.SECOND);
         if (event.isApplySecondStage()) {
            attacker.motionX *= event.getSlowDownFactor();
            attacker.motionZ *= event.getSlowDownFactor();
            attacker.setSprinting(event.isSprint());
         }
      } catch (Throwable t) {
         error("attack slowdown 2", t);
      }
   }

   /** PlayerControllerMP.attackEntity head. */
   public static void onAttackEntity(Entity target) {
      if (!installed) {
         return;
      }

      if (target instanceof EntityLivingBase && ((EntityLivingBase)target).hurtTime == 0 && System.currentTimeMillis() - EntityData.of(target).lastDamageAttackTime > 225L) {
         EntityData.of(target).lastDamageAttackTime = System.currentTimeMillis();
      }

      if (active()) {
         try {
            AttackEntityListener.onAttackEntity(target, StateTypes.PRE);
         } catch (Throwable t) {
            error("attack entity", t);
         }
      }
   }

   // ================================================================== mouse

   /** EntityRenderer.updateCameraAndRender, after the mouse deltas are read: modules may change them. */
   public static void onMouseMovePre(float partialTicks) {
      if (!active() || mc.thePlayer == null) {
         return;
      }

      try {
         EventMouseMove event = MouseMoveListener.onMouseMove(mc.mouseHelper.deltaX, mc.mouseHelper.deltaY, partialTicks, StateTypes.PRE);
         mc.mouseHelper.deltaX = (int)event.getDeltaX();
         mc.mouseHelper.deltaY = (int)event.getDeltaY();
      } catch (Throwable t) {
         error("mouse PRE", t);
      }
   }

   public static void onMouseMovePost(float partialTicks) {
      if (active() && mc.thePlayer != null) {
         try {
            MouseMoveListener.onMouseMove(mc.mouseHelper.deltaX, mc.mouseHelper.deltaY, partialTicks, StateTypes.POST);
         } catch (Throwable t) {
            error("mouse POST", t);
         }
      }
   }

   // ================================================================== packets

   public static void sendUnchecked(NetHandlerPlayClient handler, Packet packet) {
      SENDING_UNCHECKED.set(Boolean.TRUE);
      try {
         handler.getNetworkManager().sendPacket(packet);
      } finally {
         SENDING_UNCHECKED.set(Boolean.FALSE);
      }
   }

   public static boolean isSendingUnchecked() {
      return SENDING_UNCHECKED.get();
   }

   /**
    * NetHandlerPlayClient.addToSendQueue head (game thread): Augustus's SEND packet event. Returns the packet to send
    * instead (the same one when unchanged), or null to drop it.
    */
   public static Packet onSendPacket(Packet packet) {
      if (!listening() || isSendingUnchecked()) {
         return packet;
      }

      try {
         EventPacket event = PacketListener.onPacket(packet, PacketStage.SEND);
         return event.isCancelled() ? null : event.getPacket();
      } catch (Throwable t) {
         error("packet SEND", t);
         return packet;
      }
   }

   /** PacketThreadUtil.checkThreadAndEnqueue on the game thread: Augustus's READ event. Returns true to drop the packet. */
   public static boolean onReadPacket(Packet packet) {
      boolean cancelled = false;
      if (listening()) {
         try { cancelled = PacketListener.onPacket(packet, PacketStage.READ).isCancelled(); }
         catch (Throwable t) { error("packet READ", t); }
      }
      if (!cancelled) {
         try { gale.engine.utils.combat.BlockHitCounter.onAppliedPacket(packet); }
         catch (Throwable t) { error("block debug evidence", t); }
      }
      return cancelled;
   }

   /** NetworkManager.channelRead0 (network thread): server positions of entities (ServerEntityPositionTracker). */
   public static void onNettyRead(Packet packet, net.minecraft.network.EnumPacketDirection direction) {
      if (installed) {
         try {
            ServerEntityPositionTracker.onPacket(packet, direction);
         } catch (Throwable t) {
            error("position tracker", t);
         }
      }
   }

   /** NetworkManager.sendPacket: the position the server was last told (EntityPlayerSP.getServerPos). */
   public static void onPacketLeaving(Packet packet) {
      if (installed && (packet instanceof C03PacketPlayer.C04PacketPlayerPosition || packet instanceof C03PacketPlayer.C06PacketPlayerPosLook)) {
         EntityPlayerSP p = mc.thePlayer;
         if (p != null && mc.theWorld != null) {
            C03PacketPlayer c03 = (C03PacketPlayer)packet;
            EntityData.of(p).setServerPos(new Vec3(c03.getPositionX(), c03.getPositionY(), c03.getPositionZ()));
         }
      }
   }

   // ================================================================== entity bookkeeping

   /** EntityLivingBase / EntityOtherPlayerMP.onLivingUpdate head: Augustus's interpolated server position. */
   public static void onLivingUpdateServerPos(EntityLivingBase e) {
      if (!installed) {
         return;
      }

      EntityData d = EntityData.of(e);
      d.prevInterpolatedServerPos = d.interpolatedServerPos;
      d.prevRawServerPos = d.rawServerPos;
      if (d.realPosRotationIncrements > 0) {
         double x = d.interpolatedServerPos.xCoord + (d.realPosX - d.interpolatedServerPos.xCoord) / (double)d.realPosRotationIncrements;
         double y = d.interpolatedServerPos.yCoord + (d.realPosY - d.interpolatedServerPos.yCoord) / (double)d.realPosRotationIncrements;
         double z = d.interpolatedServerPos.zCoord + (d.realPosZ - d.interpolatedServerPos.zCoord) / (double)d.realPosRotationIncrements;
         d.realPosRotationIncrements--;
         d.interpolatedServerPos = new Vec3(x, y, z);
         float w = e.width / 2.0F;
         d.serverBoundingBox = new AxisAlignedBB(x - (double)w, y, z - (double)w, x + (double)w, y + (double)e.height, z + (double)w);
      }

      d.rawServerPos = new Vec3(d.realPosX, d.realPosY, d.realPosZ);
   }

   /** After the living update's interpolation and motion damping: Augustus's motion history. */
   public static void onLivingMotionSnapshot(EntityLivingBase e) {
      if (installed && e.ticksExisted > 5 && mc.isCallingFromMinecraftThread()) {
         try {
            EntityData.of(e).motionSnapshotHistory.add(new EntityMotionSnapshot(e));
         } catch (Throwable t) {
            error("motion snapshot", t);
         }
      }
   }

   /** EntityPlayerSP.onLivingUpdate tail: Augustus's per-tick player snapshot. */
   public static void onPlayerTickSnapshot(EntityPlayerSP p) {
      if (installed) {
         try {
            EntityData.of(p).extraSnapshotHistory.add(new PlayerTickSnapshot(p));
         } catch (Throwable t) {
            error("player snapshot", t);
         }
      }
   }

   public static void onHurtAnimation(EntityLivingBase e) {
      if (installed) {
         EntityData.of(e).clientHurtTime = 10;
      }
   }

   /** EntityLivingBase.handleStatusUpdate(2): the server says this entity was hurt. */
   public static void onHurtStatus(EntityLivingBase e) {
      onHurtAnimation(e);
   }

   public static void onEntityUpdateTick(EntityLivingBase e) {
      if (installed) {
         EntityData d = EntityData.of(e);
         if (d.clientHurtTime > 0) {
            d.clientHurtTime--;
         }

         d.lastMotionX = e.motionX;
         d.lastMotionY = e.motionY;
         d.lastMotionZ = e.motionZ;
      }
   }

   public static void onSpawned(EntityLivingBase e, int x, int y, int z) {
      if (installed) {
         EntityData.of(e).setInitialServerPosition(x, y, z);
      }
   }

   public static void onEntityAdded(int id, Entity e) {
      if (installed) {
         ServerEntityPositionTracker.TRACKED_ENTITIES.put(id, e);
      }
   }

   public static void onEntityRemoved(int id) {
      if (installed) {
         ServerEntityPositionTracker.TRACKED_ENTITIES.remove(id);
      }
   }

   public static void onWorldCreated() {
      if (installed) {
         ServerEntityPositionTracker.TRACKED_ENTITIES.clear();
      }
   }

   public static void onSwing(EntityPlayerSP p) {
      if (installed) {
         EntityData.of(p).ticksSinceLastSwing = 0;
      }
   }

   public static void onPlayerTicked(Entity e) {
      if (installed && e == mc.thePlayer) {
         EntityData.of(e).ticksSinceLastSwing++;
      }
   }

   public static void onHeadRotationUpdated(EntityLivingBase e) {
      if (installed) {
         EntityData d = EntityData.of(e);
         d.prevRotationPitchHead = d.rotationPitchHead;
         d.rotationPitchHead = e.rotationPitch;
      }
   }

   // ================================================================== rendering (Forge events)

   /** Forge event handlers: Augustus's 3D and 2D render passes. */
   public static final class RenderEvents {
      @SubscribeEvent
      public void onWorldLast(RenderWorldLastEvent event) {
         if (listening() && inGame()) {
            try {
               RenderListener.onRender(event.partialTicks, null, RenderPassType.RENDER3D);
            } catch (Throwable t) {
               error("render 3D", t);
            }
         }
      }

      @SubscribeEvent
      public void onOverlayPre(RenderGameOverlayEvent.Pre event) {
         if (event.type == RenderGameOverlayEvent.ElementType.ALL && listening() && inGame()) {
            try {
               RenderListener.onRender(event.partialTicks, event.resolution, RenderPassType.RENDER2D_PRE);
            } catch (Throwable t) {
               error("render 2D pre", t);
            }
         }
      }

      @SubscribeEvent
      public void onOverlayPost(RenderGameOverlayEvent.Post event) {
         if (event.type == RenderGameOverlayEvent.ElementType.ALL && listening() && inGame()) {
            try {
               RenderListener.onRender(event.partialTicks, event.resolution, RenderPassType.RENDER2D_POST);
               if (ClientManagers.moduleManager.smartBlock.wantsBlockDebug() || ClientManagers.moduleManager.killAura.wantsBlockDebug()) {
                  gale.engine.utils.combat.BlockHitCounter.render(event.resolution);
               }
            } catch (Throwable t) {
               error("render 2D post", t);
            }
         }
      }
   }

   /** The frame timer's tick count (Minecraft.timer is private). */
   private static final class FrameTimer {
      static int elapsedTicks() {
         return ((MinecraftAccessor)mc).gale$getTimer().elapsedTicks;
      }
   }
}

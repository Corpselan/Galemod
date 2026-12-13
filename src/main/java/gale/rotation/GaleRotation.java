package gale.rotation;

import gale.engine.ClientManagers;
import gale.engine.Engine;
import gale.engine.EngineSetup;
import gale.engine.modules.Module;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

/**
 * Gale's rotation API (the engine's rotation system, from Augustus b4.23.3), for any Gale feature.
 * <p>Server rotations are silent: the camera stays where the player looks, and only the movement packets carry the
 * rotation, as the engine's KillAura does. Ask for one each tick with {@link #request}; it lasts while you keep asking
 * (a request not renewed ends after the next rotation tick) or until {@link #release}. Lower priority numbers win; the
 * engine's KillAura asks with 2. When nobody asks, the server rotation eases back to the camera (RotationHandler's
 * "SmoothBackRotate").
 * <p>While a request is held, the engine's control pipeline runs (its camera, movement packet and movement fix), as when
 * one of its modules is on. Helpers: {@link #toPosition}, {@link #toEntity}, {@link #step} (a human-like step toward a
 * rotation, with the mouse-sensitivity GCD fix), {@link #camera} and {@link #server}.
 */
public final class GaleRotation {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static final Map<Object, Request> REQUESTS = new HashMap<Object, Request>();
   private static Module ownerModule;
   private static boolean holding;
   private static Object lastWinner;

   private GaleRotation() {
   }

   /** Asks for this server rotation (yaw, pitch) for the coming rotation tick; ask again each tick to keep it. */
   public static synchronized void request(Object owner, float yaw, float pitch, int priority) {
      Request r = REQUESTS.get(owner);
      if (r == null) {
         r = new Request();
         REQUESTS.put(owner, r);
      }

      r.yaw = yaw;
      r.pitch = MathHelper.clamp_float(pitch, -90.0F, 90.0F);
      r.priority = priority;
      r.ticksLeft = 2;
      updateHold();
   }

   /** Gives the rotation back now (it eases back to the camera). */
   public static synchronized void release(Object owner) {
      if (REQUESTS.remove(owner) != null) {
         updateHold();
      }
   }

   /** Whether this owner's request won the last rotation tick (the server got its rotation). */
   public static synchronized boolean isWinning(Object owner) {
      return owner != null && owner == lastWinner && ClientManagers.rotationController.isOwnedBy(owner());
   }

   /** Where the player looks (the camera), whatever the server rotation is. */
   public static Rotation camera() {
      if (!EngineSetup.isActive() && mc.thePlayer != null) {
         return new Rotation(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch);
      }

      YawPitchHelper camera = Engine.getInstance().getYawPitchHelper();
      return new Rotation(camera.realYaw, camera.realPitch);
   }

   /** The rotation the server has (the last one sent). */
   public static Rotation server() {
      return new Rotation(ClientManagers.rotationController.getCurrentRotation());
   }

   /** The rotation from your eyes to a point. */
   public static Rotation toPosition(double x, double y, double z) {
      double dx = x - mc.thePlayer.posX;
      double dy = y - (mc.thePlayer.posY + (double)mc.thePlayer.getEyeHeight());
      double dz = z - mc.thePlayer.posZ;
      float yaw = (float)(MathHelper.atan2(dz, dx) * 180.0 / Math.PI - 90.0);
      float pitch = (float)(-(MathHelper.atan2(dy, (double)MathHelper.sqrt_double(dx * dx + dz * dz)) * 180.0 / Math.PI));
      return new Rotation(yaw, pitch);
   }

   /** The rotation to the nearest point of an entity's hitbox (where the engine's KillAura aims by default). */
   public static Rotation toEntity(Entity entity) {
      Vec3 point = RotationUtil.getNearestPointOnEntity(entity);
      return toPosition(point.xCoord, point.yCoord, point.zCoord);
   }

   /**
    * One step from a rotation toward another, at most maxYaw / maxPitch degrees, through the shortest way round and
    * with the mouse-sensitivity GCD fix (so it looks like mouse movement).
    */
   public static Rotation step(Rotation from, Rotation to, float maxYaw, float maxPitch) {
      float yaw = RotationUtil.updateAngle(from.yaw, to.yaw, maxYaw);
      float pitch = RotationUtil.updateAngle(from.pitch, to.pitch, maxPitch);
      return RotationUtil.applyGcdFix(yaw, MathHelper.clamp_float(pitch, -90.0F, 90.0F), from.yaw, from.pitch);
   }

   /** The rotation tick (gale.engine.hook.EngineHooks): the strongest request goes to the rotation controller. */
   public static synchronized void applyRequests(RotationController controller) {
      Object best = null;
      Request bestRequest = null;
      Iterator<Map.Entry<Object, Request>> it = REQUESTS.entrySet().iterator();
      while (it.hasNext()) {
         Map.Entry<Object, Request> e = it.next();
         Request r = e.getValue();
         if (--r.ticksLeft < 0) {
            it.remove();
            continue;
         }

         if (bestRequest == null || r.priority < bestRequest.priority) {
            best = e.getKey();
            bestRequest = r;
         }
      }

      lastWinner = best;
      if (bestRequest != null) {
         controller.requestRotation(new Rotation(bestRequest.yaw, bestRequest.pitch), bestRequest.priority, owner());
      }

      updateHold();
   }

   private static Module owner() {
      if (ownerModule == null) {
         ownerModule = new ExternalOwner();
      }

      return ownerModule;
   }

   private static void updateHold() {
      boolean want = !REQUESTS.isEmpty();
      if (want != holding) {
         holding = want;
         EngineSetup.holdRotation(want ? 1 : -1);
      }
   }

   private static final class Request {
      float yaw;
      float pitch;
      int priority;
      int ticksLeft;
   }

   /** The controller keeps an engine module as the owner of a rotation: this one stands for Gale's features. */
   private static final class ExternalOwner extends Module {
      ExternalOwner() {
         super("GaleRotation");
      }

      @Override
      public void onEnable() {
      }

      @Override
      public void onDisable() {
      }

      @Override
      public void updateEventSubscriptions() {
      }
   }
}

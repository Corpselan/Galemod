package gale.engine.vanilla;

import gale.engine.mixin.accessor.S12PacketEntityVelocityAccessor;
import gale.engine.mixin.accessor.S27PacketExplosionAccessor;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S27PacketExplosion;

/**
 * What Augustus added to the knockback packets for its Velocity modes: their motion can be changed, and a packet can
 * say to apply only the horizontal or only the vertical part (S12), or to reset it instead of adding (S27). The flags
 * live here; gale.engine.mixin.MixinNetHandlerPlayClient applies them as Augustus's patched NetHandlerPlayClient did.
 */
public final class PacketExt {
   /** {applyHorizontal, applyVertical} for S12; {resetHorizontal, resetVertical} for S27. */
   private static final Map<Object, boolean[]> FLAGS = Collections.synchronizedMap(new WeakHashMap<Object, boolean[]>());

   private PacketExt() {
   }

   private static boolean[] flags(Object packet, boolean defaults) {
      synchronized (FLAGS) {
         boolean[] f = FLAGS.get(packet);
         if (f == null) {
            f = new boolean[]{defaults, defaults};
            FLAGS.put(packet, f);
         }

         return f;
      }
   }

   private static boolean[] existing(Object packet) {
      return FLAGS.get(packet);
   }

   // S12
   public static void setMotionX(S12PacketEntityVelocity p, int v) {
      ((S12PacketEntityVelocityAccessor)p).gale$setMotionX(v);
   }

   public static void setMotionY(S12PacketEntityVelocity p, int v) {
      ((S12PacketEntityVelocityAccessor)p).gale$setMotionY(v);
   }

   public static void setMotionZ(S12PacketEntityVelocity p, int v) {
      ((S12PacketEntityVelocityAccessor)p).gale$setMotionZ(v);
   }

   public static void setApplyHorizontalVelocity(S12PacketEntityVelocity p, boolean v) {
      flags(p, true)[0] = v;
   }

   public static void setApplyVerticalVelocity(S12PacketEntityVelocity p, boolean v) {
      flags(p, true)[1] = v;
   }

   public static boolean isApplyHorizontalVelocity(S12PacketEntityVelocity p) {
      boolean[] f = existing(p);
      return f == null || f[0];
   }

   public static boolean isApplyVerticalVelocity(S12PacketEntityVelocity p) {
      boolean[] f = existing(p);
      return f == null || f[1];
   }

   // S27
   public static float getMotionX(S27PacketExplosion p) {
      return p.func_149149_c();
   }

   public static float getMotionY(S27PacketExplosion p) {
      return p.func_149144_d();
   }

   public static float getMotionZ(S27PacketExplosion p) {
      return p.func_149147_e();
   }

   public static void setMotionX(S27PacketExplosion p, float v) {
      ((S27PacketExplosionAccessor)p).gale$setMotionX(v);
   }

   public static void setMotionY(S27PacketExplosion p, float v) {
      ((S27PacketExplosionAccessor)p).gale$setMotionY(v);
   }

   public static void setMotionZ(S27PacketExplosion p, float v) {
      ((S27PacketExplosionAccessor)p).gale$setMotionZ(v);
   }

   public static void setResetHorizontalMotion(S27PacketExplosion p, boolean v) {
      flags(p, false)[0] = v;
   }

   public static void setResetVerticalMotion(S27PacketExplosion p, boolean v) {
      flags(p, false)[1] = v;
   }

   /**
    * NetHandlerPlayClient.handleEntityVelocity on the game thread: applies a velocity packet with only part of it to be
    * applied. Returns whether it was handled here (then vanilla's handling is skipped).
    */
   public static boolean applyVelocity(S12PacketEntityVelocity p) {
      boolean[] f = existing(p);
      Minecraft mc = Minecraft.getMinecraft();
      if (f == null || f[0] && f[1] || mc.theWorld == null) {
         return false;
      }

      Entity e = mc.theWorld.getEntityByID(p.getEntityID());
      if (e != null) {
         e.setVelocity(f[0] ? (double)p.getMotionX() / 8000.0 : e.motionX, f[1] ? (double)p.getMotionY() / 8000.0 : e.motionY,
            f[0] ? (double)p.getMotionZ() / 8000.0 : e.motionZ);
      }

      return true;
   }

   /** NetHandlerPlayClient.handleExplosion, after the explosion itself: the knockback with the reset flags. */
   public static boolean applyExplosion(S27PacketExplosion p) {
      boolean[] f = existing(p);
      Minecraft mc = Minecraft.getMinecraft();
      if (f == null || !f[0] && !f[1] || mc.thePlayer == null) {
         return false;
      }

      if (f[0]) {
         mc.thePlayer.motionX = 0.0;
         mc.thePlayer.motionZ = 0.0;
      } else {
         mc.thePlayer.motionX += (double)p.func_149149_c();
         mc.thePlayer.motionZ += (double)p.func_149147_e();
      }

      if (f[1]) {
         mc.thePlayer.motionY = 0.0;
      } else {
         mc.thePlayer.motionY += (double)p.func_149144_d();
      }

      return true;
   }
}

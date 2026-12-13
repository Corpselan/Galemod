package gale.engine.optifine;

/** OptiFine's shader state as Augustus reads it: no shader pack, so no shadow pass and nothing to switch. */
public final class Shaders {
   public static boolean isShadowPass = false;

   private Shaders() {
   }

   public static void enableTexture() {
   }

   public static void enableTexture2D() {
   }

   public static void disableTexture2D() {
   }

   public static void disableTexture() {
   }
}

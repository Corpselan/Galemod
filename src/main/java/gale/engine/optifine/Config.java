package gale.engine.optifine;

/**
 * Augustus ships its own OptiFine and asks it about shaders and render options; Gale is a Forge mod that runs with or
 * without OptiFine, so the port answers as plain OptiFine-less rendering does.
 */
public final class Config {
   private Config() {
   }

   public static boolean isShaderPackLoaded() {
      return false;
   }

   public static boolean isFastRender() {
      return false;
   }

   public static boolean isAntialiasing() {
      return false;
   }

   public static boolean isAnisotropicFiltering() {
      return false;
   }
}

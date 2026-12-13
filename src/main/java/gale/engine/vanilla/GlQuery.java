package gale.engine.vanilla;

import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import java.nio.FloatBuffer;

/**
 * GlStateManager's cached state, which Augustus's patched GlStateManager exposed (getBlendSrcFactor, isAlphaEnabled...)
 * and its render-state savers read. Forge's GlStateManager keeps those private, so these ask OpenGL for the current
 * state instead; GlStateManager only caches what it last sent to OpenGL, so both answer the same.
 */
public final class GlQuery {
   private static final FloatBuffer FLOATS = BufferUtils.createFloatBuffer(16);

   /** GlStateManager's private Color cache, as read by Augustus (red / green / blue / alpha). */
   public static final class ColorState {
      public float red = 1.0F;
      public float green = 1.0F;
      public float blue = 1.0F;
      public float alpha = 1.0F;
   }

   private GlQuery() {
   }

   private static boolean on(int cap) {
      return GL11.glIsEnabled(cap);
   }

   private static int integer(int name) {
      return GL11.glGetInteger(name);
   }

   private static float single(int name) {
      FLOATS.clear();
      GL11.glGetFloat(name, FLOATS);
      return FLOATS.get(0);
   }

   public static ColorState colorState() {
      FLOATS.clear();
      GL11.glGetFloat(GL11.GL_CURRENT_COLOR, FLOATS);
      ColorState c = new ColorState();
      c.red = FLOATS.get(0);
      c.green = FLOATS.get(1);
      c.blue = FLOATS.get(2);
      c.alpha = FLOATS.get(3);
      return c;
   }

   public static int getBlendSrcFactor() {
      return integer(GL14.GL_BLEND_SRC_RGB);
   }

   public static int getBlendDstFactor() {
      return integer(GL14.GL_BLEND_DST_RGB);
   }

   public static int getBlendSrcFactorAlpha() {
      return integer(GL14.GL_BLEND_SRC_ALPHA);
   }

   public static int getBlendDstFactorAlpha() {
      return integer(GL14.GL_BLEND_DST_ALPHA);
   }

   public static boolean isAlphaEnabled() {
      return on(GL11.GL_ALPHA_TEST);
   }

   public static boolean isTexture2DEnabled() {
      return on(GL11.GL_TEXTURE_2D);
   }

   public static boolean isTexture2DEnabled(int unit) {
      int active = getActiveTextureUnit();
      GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
      boolean enabled = on(GL11.GL_TEXTURE_2D);
      GL13.glActiveTexture(GL13.GL_TEXTURE0 + active);
      return enabled;
   }

   public static boolean isBlendEnabled() {
      return on(GL11.GL_BLEND);
   }

   public static boolean isCullEnabled() {
      return on(GL11.GL_CULL_FACE);
   }

   public static boolean isDepthEnabled() {
      return on(GL11.GL_DEPTH_TEST);
   }

   public static boolean isLightingEnabled() {
      return on(GL11.GL_LIGHTING);
   }

   public static boolean isFogEnabled() {
      return on(GL11.GL_FOG);
   }

   public static boolean isColorMaterialEnabled() {
      return on(GL11.GL_COLOR_MATERIAL);
   }

   public static boolean isPolygonOffsetEnabled() {
      return on(GL11.GL_POLYGON_OFFSET_FILL);
   }

   public static boolean isNormalizeEnabled() {
      return on(GL11.GL_NORMALIZE);
   }

   public static boolean isColorLogicEnabled() {
      return on(GL11.GL_COLOR_LOGIC_OP);
   }

   public static boolean isRescaleNormalEnabled() {
      return on(0x803A);
   }

   public static boolean isLightEnabled(int light) {
      return on(GL11.GL_LIGHT0 + light);
   }

   public static int getAlphaFunc() {
      return integer(GL11.GL_ALPHA_TEST_FUNC);
   }

   public static float getAlphaRef() {
      return single(GL11.GL_ALPHA_TEST_REF);
   }

   public static int getDepthFunc() {
      return integer(GL11.GL_DEPTH_FUNC);
   }

   public static boolean isDepthMaskEnabled() {
      return GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
   }

   public static int getBoundTexture() {
      return integer(GL11.GL_TEXTURE_BINDING_2D);
   }

   public static int getBoundTexture(int unit) {
      int active = getActiveTextureUnit();
      GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
      int texture = integer(GL11.GL_TEXTURE_BINDING_2D);
      GL13.glActiveTexture(GL13.GL_TEXTURE0 + active);
      return texture;
   }

   public static int getCullFaceMode() {
      return integer(GL11.GL_CULL_FACE_MODE);
   }

   /** The active texture unit as an index (0 = GL_TEXTURE0), like GlStateManager.activeTextureUnit. */
   public static int getActiveTextureUnit() {
      return integer(GL13.GL_ACTIVE_TEXTURE) - GL13.GL_TEXTURE0;
   }

   public static int getColorMaterialFace() {
      return integer(GL11.GL_COLOR_MATERIAL_FACE);
   }

   public static int getColorMaterialMode() {
      return integer(GL11.GL_COLOR_MATERIAL_PARAMETER);
   }

   public static int getFogMode() {
      return integer(GL11.GL_FOG_MODE);
   }

   public static float getFogDensity() {
      return single(GL11.GL_FOG_DENSITY);
   }

   public static float getFogStart() {
      return single(GL11.GL_FOG_START);
   }

   public static float getFogEnd() {
      return single(GL11.GL_FOG_END);
   }

   public static float getPolygonOffsetFactor() {
      return single(GL11.GL_POLYGON_OFFSET_FACTOR);
   }

   public static float getPolygonOffsetUnits() {
      return single(GL11.GL_POLYGON_OFFSET_UNITS);
   }

   public static int getColorLogicOp() {
      return integer(GL11.GL_LOGIC_OP_MODE);
   }

   public static int getActiveShadeModel() {
      return integer(GL11.GL_SHADE_MODEL);
   }

   /** Augustus's GlStateManager.enableTexture2D(unit) / disableTexture2D(unit) on another texture unit. */
   public static void enableTexture2D(int unit) {
      int active = getActiveTextureUnit();
      GlStateManager.setActiveTexture(GL13.GL_TEXTURE0 + unit);
      GlStateManager.enableTexture2D();
      GlStateManager.setActiveTexture(GL13.GL_TEXTURE0 + active);
   }

   public static void disableTexture2D(int unit) {
      int active = getActiveTextureUnit();
      GlStateManager.setActiveTexture(GL13.GL_TEXTURE0 + unit);
      GlStateManager.disableTexture2D();
      GlStateManager.setActiveTexture(GL13.GL_TEXTURE0 + active);
   }
}

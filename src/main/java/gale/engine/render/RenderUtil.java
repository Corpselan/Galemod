package gale.engine.render;

import gale.engine.ClientManagers;
import gale.engine.settings.ColorSetting;
import gale.engine.utils.render.ColorUtil;
import gale.engine.utils.render.GlStateSaver;
import gale.engine.utils.shader.RoundRectShader;
import java.awt.Color;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import gale.engine.utils.interfaces.MC;
import net.minecraft.block.Block;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import gale.engine.optifine.Config;
import gale.engine.optifine.Shaders;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

public class RenderUtil implements MC {
   private static final GlStateSaver BATCH_GL_STATE_SAVER = GlStateSaver.create();
   private static final GlStateSaver GL_STATE_SAVER = GlStateSaver.create();

   public static void drawRect2(float f, float f2, float f3, float f4, float f5, float f6, float f7, float f8) {
      if (f < f3) {
         float f9 = f;
         f = f3;
         f3 = f9;
      }

      if (f2 < f4) {
         float f10 = f2;
         f2 = f4;
         f4 = f10;
      }

      Tessellator instance = Tessellator.getInstance();
      WorldRenderer worldRenderer = instance.getWorldRenderer();
      GL_STATE_SAVER.setBlend(true);
      GL_STATE_SAVER.setTexture2D(false);
      GL_STATE_SAVER.setAlpha(false);
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
      GlStateManager.color(f5, f6, f7, f8);
      worldRenderer.begin(7, DefaultVertexFormats.POSITION);
      worldRenderer.pos((double)f, (double)f4, 0.0).endVertex();
      worldRenderer.pos((double)f3, (double)f4, 0.0).endVertex();
      worldRenderer.pos((double)f3, (double)f2, 0.0).endVertex();
      worldRenderer.pos((double)f, (double)f2, 0.0).endVertex();
      instance.draw();
      GL_STATE_SAVER.restoreTexture2D();
      GL_STATE_SAVER.restoreBlend();
      GL_STATE_SAVER.restoreAlpha();
   }

   public static void drawRoundedRectOutline(
      float f,
      float f2,
      float f3,
      float f4,
      float f5,
      int n,
      int n2,
      boolean flag,
      boolean flag2,
      boolean flag3,
      boolean flag4,
      int n3
   ) {
      if (ClientManagers.moduleManager.serverOptions.useAntialiasedRoundRects.getValue()) {
         RoundRectShader.getInstance().drawRoundedOutline2(f, f2, f3 - f, f4 - f2, f5, (float)n2, flag, flag2, flag4, flag3, n3);
      } else {
         drawRoundedRectOutlineGl(f, f2, f3, f4, f5, n, n2, flag, flag2, flag3, flag4, n3);
      }
   }

   public static void drawTopRoundedRect(float f, float f2, float f3, float f4, float f5, int n, int n2) {
      drawRoundedRect(f, f2, f3, f4, f5, n, true, true, false, false, n2);
   }

   public static void drawEntityEspBox(EntityLivingBase entity, ColorSetting colorSetting, float f, int n, boolean flag) {
      if (mc.thePlayer.getDistanceToEntity(entity) > 1.0F) {
         double d = (double)(1.0F - mc.thePlayer.getDistanceToEntity(entity) / 20.0F);
         if (d < 0.3) {
            d = 0.3;
         }

         f *= (float)d;
      }

      double d2;
      double d3;
      double d4;
      if (entity instanceof EntityPlayerSP) {
         if (flag) {
            d4 = gale.engine.vanilla.VanillaExt.getPrevRenderServerPos(mc.thePlayer).xCoord + (gale.engine.vanilla.VanillaExt.getRenderServerPos(mc.thePlayer).xCoord - gale.engine.vanilla.VanillaExt.getPrevRenderServerPos(mc.thePlayer).xCoord) * (double)gale.engine.vanilla.VanillaAccess.getTimer(mc).renderPartialTicks;
            d2 = gale.engine.vanilla.VanillaExt.getPrevRenderServerPos(mc.thePlayer).yCoord + (gale.engine.vanilla.VanillaExt.getRenderServerPos(mc.thePlayer).yCoord - gale.engine.vanilla.VanillaExt.getPrevRenderServerPos(mc.thePlayer).yCoord) * (double)gale.engine.vanilla.VanillaAccess.getTimer(mc).renderPartialTicks;
            d3 = gale.engine.vanilla.VanillaExt.getPrevRenderServerPos(mc.thePlayer).zCoord + (gale.engine.vanilla.VanillaExt.getRenderServerPos(mc.thePlayer).zCoord - gale.engine.vanilla.VanillaExt.getPrevRenderServerPos(mc.thePlayer).zCoord) * (double)gale.engine.vanilla.VanillaAccess.getTimer(mc).renderPartialTicks;
         } else {
            d4 = gale.engine.vanilla.VanillaExt.getServerPos(mc.thePlayer).xCoord;
            d2 = gale.engine.vanilla.VanillaExt.getServerPos(mc.thePlayer).yCoord;
            d3 = gale.engine.vanilla.VanillaExt.getServerPos(mc.thePlayer).zCoord;
         }
      } else if (flag && gale.engine.vanilla.EntityData.of(entity).interpolatedServerPos != null && gale.engine.vanilla.EntityData.of(entity).prevInterpolatedServerPos != null) {
         d4 = gale.engine.vanilla.EntityData.of(entity).prevInterpolatedServerPos.xCoord + (gale.engine.vanilla.EntityData.of(entity).interpolatedServerPos.xCoord - gale.engine.vanilla.EntityData.of(entity).prevInterpolatedServerPos.xCoord) * (double)gale.engine.vanilla.VanillaAccess.getTimer(mc).renderPartialTicks;
         d2 = gale.engine.vanilla.EntityData.of(entity).prevInterpolatedServerPos.yCoord + (gale.engine.vanilla.EntityData.of(entity).interpolatedServerPos.yCoord - gale.engine.vanilla.EntityData.of(entity).prevInterpolatedServerPos.yCoord) * (double)gale.engine.vanilla.VanillaAccess.getTimer(mc).renderPartialTicks;
         d3 = gale.engine.vanilla.EntityData.of(entity).prevInterpolatedServerPos.zCoord + (gale.engine.vanilla.EntityData.of(entity).interpolatedServerPos.zCoord - gale.engine.vanilla.EntityData.of(entity).prevInterpolatedServerPos.zCoord) * (double)gale.engine.vanilla.VanillaAccess.getTimer(mc).renderPartialTicks;
      } else {
         d4 = gale.engine.vanilla.EntityData.of(entity).prevRawServerPos.xCoord + (gale.engine.vanilla.EntityData.of(entity).rawServerPos.xCoord - gale.engine.vanilla.EntityData.of(entity).prevRawServerPos.xCoord) * (double)gale.engine.vanilla.VanillaAccess.getTimer(mc).renderPartialTicks;
         d2 = gale.engine.vanilla.EntityData.of(entity).prevRawServerPos.yCoord + (gale.engine.vanilla.EntityData.of(entity).rawServerPos.yCoord - gale.engine.vanilla.EntityData.of(entity).prevRawServerPos.yCoord) * (double)gale.engine.vanilla.VanillaAccess.getTimer(mc).renderPartialTicks;
         d3 = gale.engine.vanilla.EntityData.of(entity).prevRawServerPos.zCoord + (gale.engine.vanilla.EntityData.of(entity).rawServerPos.zCoord - gale.engine.vanilla.EntityData.of(entity).prevRawServerPos.zCoord) * (double)gale.engine.vanilla.VanillaAccess.getTimer(mc).renderPartialTicks;
      }

      float f2 = (float)(d4 - gale.engine.vanilla.VanillaExt.getRenderPosX(mc.getRenderManager()));
      float f3 = (float)(d2 - gale.engine.vanilla.VanillaExt.getRenderPosY(mc.getRenderManager()));
      float f4 = (float)(d3 - gale.engine.vanilla.VanillaExt.getRenderPosZ(mc.getRenderManager()));
      int colorInt = colorSetting.getColorInt((byte)0);
      setGlColor(colorInt);
      float f5 = ClientManagers.moduleManager.child.isToggled() && entity instanceof EntityPlayer ? entity.height / 1.7F : entity.height;
      double d5 = (double)(entity.width - 0.2F);
      drawRotatedEntityBox(entity, f2, f3, f4, d5, (double)(f5 + 0.1F));
      if (f > 0.0F) {
         GL11.glLineWidth(f);
         setGlColorWithAlpha2(colorInt, n);
         d5 = (double)(entity.width - 0.2F);
         drawRotatedEntityBoxOutline(entity, f2, f3, f4, d5, (double)(f5 + 0.1F));
      }
   }

   public static void drawLine4(double d, double d2, double d3, double d4, float f, int n) {
      GL_STATE_SAVER.setBlend(true);
      GL_STATE_SAVER.setTexture2D(false);
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      GL11.glLineWidth(f);
      setGlColor(n);
      GL11.glBegin(1);
      GL11.glVertex2d(d, d2);
      GL11.glVertex2d(d3, d4);
      GL11.glEnd();
      GL_STATE_SAVER.restoreBlend();
      GL_STATE_SAVER.restoreTexture2D();
   }

   public static void drawRotatedEntityBox(Entity entity, float f, float f2, float f3, double d, double d2) {
      float f4 = 0.017453292F;
      d *= 1.5;
      float f5 = MathHelper.wrapAngleTo180_float(entity.getRotationYawHead()) + 45.0F;
      float f6;
      if (f5 < 0.0F) {
         f6 = 0.0F;
         f6 += 360.0F - Math.abs(f5);
      } else {
         f6 = f5;
      }

      f6 *= -1.0F;
      f6 *= f4;
      float f7 = MathHelper.wrapAngleTo180_float(entity.getRotationYawHead()) + 135.0F;
      float f8;
      if (f7 < 0.0F) {
         f8 = 0.0F;
         f8 += 360.0F - Math.abs(f7);
      } else {
         f8 = f7;
      }

      f8 *= -1.0F;
      f8 *= f4;
      float f9 = MathHelper.wrapAngleTo180_float(entity.getRotationYawHead()) + 225.0F;
      float f10;
      if (f9 < 0.0F) {
         f10 = 0.0F;
         f10 += 360.0F - Math.abs(f9);
      } else {
         f10 = f9;
      }

      f10 *= -1.0F;
      f10 *= f4;
      float f11 = MathHelper.wrapAngleTo180_float(entity.getRotationYawHead()) + 315.0F;
      float f12;
      if (f11 < 0.0F) {
         f12 = 0.0F;
         f12 += 360.0F - Math.abs(f11);
      } else {
         f12 = f11;
      }

      f12 *= -1.0F;
      f12 *= f4;
      float f13 = (float)(Math.sin((double)f6) * d + (double)f);
      float f14 = (float)(Math.cos((double)f6) * d + (double)f3);
      float f15 = (float)(Math.sin((double)f8) * d + (double)f);
      float f16 = (float)(Math.cos((double)f8) * d + (double)f3);
      float f17 = (float)(Math.sin((double)f10) * d + (double)f);
      float f18 = (float)(Math.cos((double)f10) * d + (double)f3);
      float f19 = (float)(Math.sin((double)f12) * d + (double)f);
      float f20 = (float)(Math.cos((double)f12) * d + (double)f3);
      float f21 = (float)((double)f2 + d2);
      Tessellator instance = Tessellator.getInstance();
      WorldRenderer worldRenderer = instance.getWorldRenderer();
      worldRenderer.begin(7, DefaultVertexFormats.POSITION);
      worldRenderer.pos((double)f13, (double)f2, (double)f14).endVertex();
      worldRenderer.pos((double)f13, (double)f21, (double)f14).endVertex();
      worldRenderer.pos((double)f15, (double)f21, (double)f16).endVertex();
      worldRenderer.pos((double)f15, (double)f2, (double)f16).endVertex();
      worldRenderer.pos((double)f15, (double)f2, (double)f16).endVertex();
      worldRenderer.pos((double)f15, (double)f21, (double)f16).endVertex();
      worldRenderer.pos((double)f17, (double)f21, (double)f18).endVertex();
      worldRenderer.pos((double)f17, (double)f2, (double)f18).endVertex();
      worldRenderer.pos((double)f17, (double)f2, (double)f18).endVertex();
      worldRenderer.pos((double)f17, (double)f21, (double)f18).endVertex();
      worldRenderer.pos((double)f19, (double)f21, (double)f20).endVertex();
      worldRenderer.pos((double)f19, (double)f2, (double)f20).endVertex();
      worldRenderer.pos((double)f19, (double)f2, (double)f20).endVertex();
      worldRenderer.pos((double)f19, (double)f21, (double)f20).endVertex();
      worldRenderer.pos((double)f13, (double)f21, (double)f14).endVertex();
      worldRenderer.pos((double)f13, (double)f2, (double)f14).endVertex();
      worldRenderer.pos((double)f13, (double)f2, (double)f14).endVertex();
      worldRenderer.pos((double)f15, (double)f2, (double)f16).endVertex();
      worldRenderer.pos((double)f17, (double)f2, (double)f18).endVertex();
      worldRenderer.pos((double)f19, (double)f2, (double)f20).endVertex();
      worldRenderer.pos((double)f13, (double)f21, (double)f14).endVertex();
      worldRenderer.pos((double)f15, (double)f21, (double)f16).endVertex();
      worldRenderer.pos((double)f17, (double)f21, (double)f18).endVertex();
      worldRenderer.pos((double)f19, (double)f21, (double)f20).endVertex();
      worldRenderer.endVertex();
      instance.draw();
   }

   public static void drawOutlinedBoundingBox(AxisAlignedBB box) {
      drawOutlinedBoundingBox(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
   }

   public static void drawTileEntityEspBox(TileEntity tileEntity, int n, float f, float f2, double d, boolean flag) {
      BlockPos pos = tileEntity.getPos();
      double d2 = (double)((float)pos.getX() + 0.0625F);
      double y = (double)pos.getY();
      double d3 = (double)((float)pos.getZ() + 0.0625F);
      double d4 = (double)((float)pos.getX() + 0.9375F);
      double d5 = (double)((float)pos.getY() + 0.875F);
      double d6 = (double)((float)pos.getZ() + 0.9375F);
      if (tileEntity instanceof TileEntityChest) {
         TileEntityChest tileEntityChest = (TileEntityChest)tileEntity;
         TileEntityChest tileEntityChest2 = null;
         if (tileEntityChest.adjacentChestXPos != null) {
            tileEntityChest2 = tileEntityChest.adjacentChestXPos;
         } else if (tileEntityChest.adjacentChestZPos != null) {
            tileEntityChest2 = tileEntityChest.adjacentChestZPos;
         }

         if (tileEntityChest2 != null) {
            BlockPos pos2 = tileEntityChest2.getPos();
            d2 = Math.min(d2, (double)((float)pos2.getX() + 0.0625F));
            y = Math.min(y, (double)pos2.getY());
            d3 = Math.min(d3, (double)((float)pos2.getZ() + 0.0625F));
            d4 = Math.max(d4, (double)((float)pos2.getX() + 0.9375F));
            d5 = Math.max(d5, (double)((float)pos2.getY() + 0.875F));
            d6 = Math.max(d6, (double)((float)pos2.getZ() + 0.9375F));
         }
      }

      d2 -= gale.engine.vanilla.VanillaExt.getRenderPosX(mc.getRenderManager());
      y -= gale.engine.vanilla.VanillaExt.getRenderPosY(mc.getRenderManager());
      d3 -= gale.engine.vanilla.VanillaExt.getRenderPosZ(mc.getRenderManager());
      d4 -= gale.engine.vanilla.VanillaExt.getRenderPosX(mc.getRenderManager());
      d5 -= gale.engine.vanilla.VanillaExt.getRenderPosY(mc.getRenderManager());
      d6 -= gale.engine.vanilla.VanillaExt.getRenderPosZ(mc.getRenderManager());
      setGlColor(n);
      if (flag) {
         drawFilledBox(d2 - 0.0625, y, d3 - 0.0625, d4 + 0.0625, d5 + 0.125, d6 + 0.0625);
      } else {
         drawFilledBox(d2 - d, y - d, d3 - d, d4 + d, d5 + d, d6 + d);
      }

      if (f2 > 0.0F) {
         GL11.glLineWidth(f2);
         setGlColorWithAlpha(n, f);
         if (flag) {
            drawWireframeBox(d2 - 0.0625, y, d3 - 0.0625, d4 + 0.0625, d5 + 0.125, d6 + 0.0625);
         } else {
            drawWireframeBox(d2 - d, y - d, d3 - d, d4 + d, d5 + d, d6 + d);
         }
      }
   }

   public static void drawRect5(float f, float f2, float f3, float f4, int n, int n2, int n3) {
      drawRect2(f, f2, f3, f4, (float)n / 255.0F, (float)n2 / 255.0F, (float)n3 / 255.0F, 1.0F);
   }

   public static void drawRoundedRect2(float f, float f2, float f3, float f4, float f5, int n, Color color) {
      drawRoundedRect(f, f2, f3, f4, f5, n, color.getRGB());
   }

   public static void drawRect2(float f, float f2, float f3, float f4, int n) {
      float f5 = (float)(n >> 24 & 0xFF) / 255.0F;
      drawRect2(f, f2, f3, f4, (float)(n >> 16 & 0xFF) / 255.0F, (float)(n >> 8 & 0xFF) / 255.0F, (float)(n & 0xFF) / 255.0F, f5);
   }

   public static void drawTopRightRoundedRect(float f, float f2, float f3, float f4, float f5, int n, Color color) {
      drawRoundedRect2(f, f2, f3, f4, f5, n, false, true, false, false, color);
   }

   public static void addFilledBoxVertices(double d, double d2, long l, double d3, double d4, double d5, double d6) {
      addFilledBoxVertices((float)d, (float)d2, (float)d3, (float)d4, (float)d5, (float)d6);
   }

   public static void setGlColorWithAlpha2(int n, int n2) {
      GlStateManager.color((float)(n >> 16 & 0xFF) / 255.0F, (float)(n >> 8 & 0xFF) / 255.0F, (float)(n & 0xFF) / 255.0F, (float)n2 / 255.0F);
   }

   public static void drawRoundedRectOutlineGl(
      float f,
      float f2,
      float f3,
      float f4,
      float f5,
      int n,
      int n2,
      boolean flag,
      boolean flag2,
      boolean flag3,
      boolean flag4,
      int n3
   ) {
      GL_STATE_SAVER.setBlend(true);
      GL_STATE_SAVER.setTexture2D(false);
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      setGlColor(n3);
      GL11.glLineWidth((float)n2);
      float f6 = (float)n2 / 2.0F;
      float f7 = f + f6;
      float f8 = f2 + f6;
      float f9 = f3 - f6;
      float f10 = f4 - f6;
      GL11.glBegin(3);
      f5 = Math.min(Math.min(Math.abs(f10 - f8) / 2.0F, Math.abs(f9 - f7) / 2.0F), f5);
      n = Math.max(1, n - n % 3);
      if (flag4) {
         for (int i = 0; i <= 90; i += n) {
            GL11.glVertex2d(
               (double)(f9 - f5) + Math.sin(Math.toRadians((double)i)) * (double)f5,
               (double)(f10 - f5) + Math.cos(Math.toRadians((double)i)) * (double)f5
            );
         }
      } else {
         GL11.glVertex2d((double)f9, (double)f10);
      }

      if (flag2) {
         for (int j = 90; j <= 180; j += n) {
            GL11.glVertex2d(
               (double)(f9 - f5) + Math.sin(Math.toRadians((double)j)) * (double)f5,
               (double)(f8 + f5) + Math.cos(Math.toRadians((double)j)) * (double)f5
            );
         }
      } else {
         GL11.glVertex2d((double)f9, (double)f8);
      }

      if (flag) {
         for (int k = 180; k <= 270; k += n) {
            GL11.glVertex2d(
               (double)(f7 + f5) + Math.sin(Math.toRadians((double)k)) * (double)f5,
               (double)(f8 + f5) + Math.cos(Math.toRadians((double)k)) * (double)f5
            );
         }
      } else {
         GL11.glVertex2d((double)f7, (double)f8);
      }

      if (flag3) {
         for (int m = 270; m <= 360; m += n) {
            GL11.glVertex2d(
               (double)(f7 + f5) + Math.sin(Math.toRadians((double)m)) * (double)f5,
               (double)(f10 - f5) + Math.cos(Math.toRadians((double)m)) * (double)f5
            );
         }

         GL11.glVertex2d(
            (double)(f9 - f5) + Math.sin(Math.toRadians(0.0)) * (double)f5, (double)(f10 - f5) + Math.cos(Math.toRadians(0.0)) * (double)f5
         );
      } else {
         GL11.glVertex2d((double)f7, (double)f10);
      }

      GL11.glEnd();
      GL_STATE_SAVER.restoreBlend();
      GL_STATE_SAVER.restoreTexture2D();
   }

   public static void drawResizeCornerTriangle(float f, float f2, float f3, float f4, float f5, int n, int n2) {
      GL_STATE_SAVER.setBlend(true);
      GL_STATE_SAVER.setTexture2D(false);
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      setGlColor(n2);
      GL11.glBegin(9);
      f5 = Math.min(Math.min(Math.abs(f4 - f2) / 2.0F, Math.abs(f3 - f) / 2.0F), f5);
      n = Math.max(1, n - n % 3);

      for (int i = 0; i <= 90; i += n) {
         GL11.glVertex2d(
            (double)(f3 - f5) + Math.sin(Math.toRadians((double)i)) * (double)f5,
            (double)(f4 - f5) + Math.cos(Math.toRadians((double)i)) * (double)f5
         );
      }

      GL11.glVertex2d((double)f3, (double)f2);
      GL11.glVertex2d((double)f, (double)f4);
      GL11.glEnd();
      GL_STATE_SAVER.restoreBlend();
      GL_STATE_SAVER.restoreTexture2D();
   }

   public static void drawOutlinedBoundingBox(double d, double d2, double d3, double d4, double d5, double d6) {
      Tessellator instance = Tessellator.getInstance();
      WorldRenderer worldRenderer = instance.getWorldRenderer();
      worldRenderer.begin(3, DefaultVertexFormats.POSITION);
      worldRenderer.pos(d, d2, d3).endVertex();
      worldRenderer.pos(d, d2, d6).endVertex();
      worldRenderer.pos(d4, d2, d6).endVertex();
      worldRenderer.pos(d4, d2, d3).endVertex();
      worldRenderer.pos(d, d2, d3).endVertex();
      worldRenderer.pos(d, d5, d3).endVertex();
      worldRenderer.pos(d, d5, d6).endVertex();
      worldRenderer.pos(d4, d5, d6).endVertex();
      worldRenderer.pos(d4, d5, d3).endVertex();
      worldRenderer.pos(d, d5, d3).endVertex();
      instance.draw();
      worldRenderer.begin(1, DefaultVertexFormats.POSITION);
      worldRenderer.pos(d, d2, d3).endVertex();
      worldRenderer.pos(d, d5, d3).endVertex();
      worldRenderer.pos(d, d2, d6).endVertex();
      worldRenderer.pos(d, d5, d6).endVertex();
      worldRenderer.pos(d4, d2, d6).endVertex();
      worldRenderer.pos(d4, d5, d6).endVertex();
      worldRenderer.pos(d4, d2, d3).endVertex();
      worldRenderer.pos(d4, d5, d3).endVertex();
      instance.draw();
   }


   public static void drawWireframeBox(AxisAlignedBB box) {
      drawWireframeBox(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
   }

   public static void drawWireframeBox(double d, double d2, double d3, double d4, double d5, double d6) {
      drawWireframeBox2((float)d, (float)d2, (float)d3, (float)d4, (float)d5, (float)d6);
   }

   private static String getTexEnvModeName(int n) {
      switch (n) {
         case 260:
            return "GL_ADD";
         case 3042:
            return "GL_BLEND";
         case 7681:
            return "GL_REPLACE";
         case 8448:
            return "GL_MODULATE";
         case 8449:
            return "GL_DECAL";
         case 34160:
            return "GL_COMBINE";
         default:
            return "UNKNOWN (" + n + ")";
      }
   }

   public static void drawEntityCornerEsp(EntityLivingBase entity, int n) {
      float f = (float)(entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * (double)gale.engine.vanilla.VanillaAccess.getTimer(mc).renderPartialTicks - gale.engine.vanilla.VanillaExt.getRenderPosX(mc.getRenderManager()));
      float f2 = (float)(entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * (double)gale.engine.vanilla.VanillaAccess.getTimer(mc).renderPartialTicks - gale.engine.vanilla.VanillaExt.getRenderPosY(mc.getRenderManager()));
      float f3 = (float)(entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * (double)gale.engine.vanilla.VanillaAccess.getTimer(mc).renderPartialTicks - gale.engine.vanilla.VanillaExt.getRenderPosZ(mc.getRenderManager()));
      GlStateManager.pushMatrix();
      GlStateManager.translate(f, f2 + (entity.isChild() ? entity.height / 3.5F : entity.height / 2.0F), f3);
      GlStateManager.rotate(-mc.getRenderManager().playerViewY, 0.0F, 1.0F, 0.0F);
      GlStateManager.scale(-0.098, -0.098, 0.098);
      float f4 = (float)(26.6 * (double)entity.width / 2.0);
      float f5 = entity instanceof EntityPlayer
         ? (entity.isChild() ? 8.0F : 12.0F)
         : (float)(11.98 * (double)(entity.isChild() ? entity.height / 4.0F : entity.height / 2.0F));
      setGlColorWithAlpha(n, 1.0F);
      drawRawRect(f4, f5 - 1.0F, f4 - 4.0F, f5);
      drawRawRect(-f4, f5 - 1.0F, -f4 + 4.0F, f5);
      drawRawRect(-f4, f5, -f4 + 1.0F, f5 - 4.0F);
      drawRawRect(f4, f5, f4 - 1.0F, f5 - 4.0F);
      drawRawRect(f4, -f5, f4 - 4.0F, -f5 + 1.0F);
      drawRawRect(-f4, -f5, -f4 + 4.0F, -f5 + 1.0F);
      drawRawRect(-f4, -f5 + 1.0F, -f4 + 1.0F, -f5 + 4.0F);
      drawRawRect(f4, -f5 + 1.0F, f4 - 1.0F, -f5 + 4.0F);
      GlStateManager.color(0.0F, 0.0F, 0.0F);
      drawRawRect(f4, f5, f4 - 4.0F, f5 + 0.2F);
      drawRawRect(-f4, f5, -f4 + 4.0F, f5 + 0.2F);
      drawRawRect(-f4 - 0.2F, f5 + 0.2F, -f4, f5 - 4.0F);
      drawRawRect(f4 + 0.2F, f5 + 0.2F, f4, f5 - 4.0F);
      drawRawRect(f4 + 0.2F, -f5, f4 - 4.0F, -f5 - 0.2F);
      drawRawRect(-f4 - 0.2F, -f5, -f4 + 4.0F, -f5 - 0.2F);
      drawRawRect(-f4 - 0.2F, -f5, -f4, -f5 + 4.0F);
      drawRawRect(f4 + 0.2F, -f5, f4, -f5 + 4.0F);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      GlStateManager.popMatrix();
   }

   public static void drawRoundedRect(
      float f,
      float f2,
      float f3,
      float f4,
      float f5,
      int n,
      boolean flag,
      boolean flag2,
      boolean flag3,
      boolean flag4,
      int n2
   ) {
      if (ClientManagers.moduleManager.serverOptions.useAntialiasedRoundRects.getValue()) {
         RoundRectShader.getInstance().drawRoundedRect2(f, f2, f3 - f, f4 - f2, f5, flag, flag2, flag4, flag3, n2);
      } else {
         drawRoundedRectGl(f, f2, f3, f4, f5, n, flag, flag2, flag3, flag4, n2);
      }
   }

   public static void drawRectOutline2(double d, double d2, double d3, double d4, float f, int n) {
      drawRectOutline(d, d2, d3, d4, f, ColorUtil.getRedFloat(n), ColorUtil.getGreenFloat(n), ColorUtil.getBlueFloat(n), ColorUtil.getAlphaFloat(n));
   }

   public static void begin3DRender() {
      GlStateManager.enableBlend();
      GlStateManager.blendFunc(770, 771);
      GlStateManager.alphaFunc(516, 0.0F);
      GL11.glEnable(2848);
      GlStateManager.disableDepth();
      GlStateManager.disableTexture2D();
      if (Config.isShaderPackLoaded()) {
         Shaders.disableTexture2D();
      }

      GlStateManager.disableCull();
      GlStateManager.depthMask(false);
   }

   public static void drawRect(int n, int n2, int n3, int n4, float f, float f2, float f3, float f4) {
      if (n < n3) {
         int n5 = n;
         n = n3;
         n3 = n5;
      }

      if (n2 < n4) {
         int n6 = n2;
         n2 = n4;
         n4 = n6;
      }

      Tessellator instance = Tessellator.getInstance();
      WorldRenderer worldRenderer = instance.getWorldRenderer();
      GL_STATE_SAVER.setBlend(true);
      GL_STATE_SAVER.setTexture2D(false);
      GL_STATE_SAVER.setAlpha(false);
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
      GlStateManager.color(f, f2, f3, f4);
      worldRenderer.begin(7, DefaultVertexFormats.POSITION);
      worldRenderer.pos((double)n, (double)n4, 0.0).endVertex();
      worldRenderer.pos((double)n3, (double)n4, 0.0).endVertex();
      worldRenderer.pos((double)n3, (double)n2, 0.0).endVertex();
      worldRenderer.pos((double)n, (double)n2, 0.0).endVertex();
      instance.draw();
      GL_STATE_SAVER.restoreTexture2D();
      GL_STATE_SAVER.restoreBlend();
      GL_STATE_SAVER.restoreAlpha();
   }

   public static void drawRoundedRectGl(
      float f,
      float f2,
      float f3,
      float f4,
      float f5,
      int n,
      boolean flag,
      boolean flag2,
      boolean flag3,
      boolean flag4,
      int n2
   ) {
      GL_STATE_SAVER.setBlend(true);
      GL_STATE_SAVER.setTexture2D(false);
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      setGlColor(n2);
      GL11.glBegin(9);
      f5 = Math.min(Math.min(Math.abs(f4 - f2) / 2.0F, Math.abs(f3 - f) / 2.0F), f5);
      n = Math.max(1, n - n % 3);
      if (flag4) {
         for (int i = 0; i <= 90; i += n) {
            GL11.glVertex2d(
               (double)(f3 - f5) + Math.sin(Math.toRadians((double)i)) * (double)f5,
               (double)(f4 - f5) + Math.cos(Math.toRadians((double)i)) * (double)f5
            );
         }
      } else {
         GL11.glVertex2d((double)f3, (double)f4);
      }

      if (flag2) {
         for (int j = 90; j <= 180; j += n) {
            GL11.glVertex2d(
               (double)(f3 - f5) + Math.sin(Math.toRadians((double)j)) * (double)f5,
               (double)(f2 + f5) + Math.cos(Math.toRadians((double)j)) * (double)f5
            );
         }
      } else {
         GL11.glVertex2d((double)f3, (double)f2);
      }

      if (flag) {
         for (int k = 180; k <= 270; k += n) {
            GL11.glVertex2d(
               (double)(f + f5) + Math.sin(Math.toRadians((double)k)) * (double)f5,
               (double)(f2 + f5) + Math.cos(Math.toRadians((double)k)) * (double)f5
            );
         }
      } else {
         GL11.glVertex2d((double)f, (double)f2);
      }

      if (flag3) {
         for (int m = 270; m <= 360; m += n) {
            GL11.glVertex2d(
               (double)(f + f5) + Math.sin(Math.toRadians((double)m)) * (double)f5,
               (double)(f4 - f5) + Math.cos(Math.toRadians((double)m)) * (double)f5
            );
         }
      } else {
         GL11.glVertex2d((double)f, (double)f4);
      }

      GL11.glEnd();
      GL_STATE_SAVER.restoreBlend();
      GL_STATE_SAVER.restoreTexture2D();
   }

   public static void drawRect2(float f, float f2, float f3, float f4, float f5, float f6, float f7) {
      drawRect2(f, f2, f3, f4, f5, f6, f7, 1.0F);
   }

   public static void drawTileEntityCornerEsp(TileEntity tileEntity, int n) {
      double d = 0.0;
      double d2 = 0.0;
      if (tileEntity instanceof TileEntityChest) {
         TileEntityChest tileEntityChest = (TileEntityChest)tileEntity;
         if (tileEntityChest.adjacentChestXPos != null) {
            d += 0.5;
         } else if (tileEntityChest.adjacentChestZPos != null) {
            d2 += 0.5;
         }
      }

      float f = (float)((double)tileEntity.getPos().getX() + d - gale.engine.vanilla.VanillaExt.getRenderPosX(mc.getRenderManager()));
      float f2 = (float)((double)tileEntity.getPos().getY() - gale.engine.vanilla.VanillaExt.getRenderPosY(mc.getRenderManager()));
      float f3 = (float)((double)tileEntity.getPos().getZ() + d2 - gale.engine.vanilla.VanillaExt.getRenderPosZ(mc.getRenderManager()));
      GlStateManager.pushMatrix();
      GlStateManager.translate((double)f + 0.5, (double)f2 + 0.47, (double)f3 + 0.5);
      GlStateManager.rotate(-mc.getRenderManager().playerViewY, 0.0F, 1.0F, 0.0F);
      GlStateManager.rotate(mc.getRenderManager().playerViewX, 1.0F, 0.0F, 0.0F);
      GlStateManager.scale(-0.098, -0.098, 0.098);
      float f4 = d == 0.0 && d2 == 0.0 ? 8.0F : 14.0F;
      float f5 = 7.5F;
      setGlColorWithAlpha(n, 1.0F);
      drawRawRect(f4, f5 - 1.0F, f4 - 4.0F, f5);
      drawRawRect(-f4, f5 - 1.0F, -f4 + 4.0F, f5);
      drawRawRect(-f4, f5, -f4 + 1.0F, f5 - 4.0F);
      drawRawRect(f4, f5, f4 - 1.0F, f5 - 4.0F);
      drawRawRect(f4, -f5, f4 - 4.0F, -f5 + 1.0F);
      drawRawRect(-f4, -f5, -f4 + 4.0F, -f5 + 1.0F);
      drawRawRect(-f4, -f5 + 1.0F, -f4 + 1.0F, -f5 + 4.0F);
      drawRawRect(f4, -f5 + 1.0F, f4 - 1.0F, -f5 + 4.0F);
      GlStateManager.color(0.0F, 0.0F, 0.0F);
      drawRawRect(f4, f5, f4 - 4.0F, f5 + 0.2F);
      drawRawRect(-f4, f5, -f4 + 4.0F, f5 + 0.2F);
      drawRawRect(-f4 - 0.2F, f5 + 0.2F, -f4, f5 - 4.0F);
      drawRawRect(f4 + 0.2F, f5 + 0.2F, f4, f5 - 4.0F);
      drawRawRect(f4 + 0.2F, -f5, f4 - 4.0F, -f5 - 0.2F);
      drawRawRect(-f4 - 0.2F, -f5, -f4 + 4.0F, -f5 - 0.2F);
      drawRawRect(-f4 - 0.2F, -f5, -f4, -f5 + 4.0F);
      drawRawRect(f4 + 0.2F, -f5, f4, -f5 + 4.0F);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      GlStateManager.popMatrix();
   }

   public static void setGlColorWithAlpha(int n, float f) {
      GlStateManager.color((float)(n >> 16 & 0xFF) / 255.0F, (float)(n >> 8 & 0xFF) / 255.0F, (float)(n & 0xFF) / 255.0F, f);
   }

   public static void drawRect(double d, double d2, double d3, double d4, int n) {
      float f = (float)(n >> 24 & 0xFF) / 255.0F;
      drawRect4(d, d2, d3, d4, (float)(n >> 16 & 0xFF) / 255.0F, (float)(n >> 8 & 0xFF) / 255.0F, (float)(n & 0xFF) / 255.0F, f);
   }

   public static void drawLine2(int n, int n2, int n3, int n4, float f, int n5) {
      GL_STATE_SAVER.setBlend(true);
      GL_STATE_SAVER.setTexture2D(false);
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      GL11.glLineWidth(f);
      setGlColor(n5);
      GL11.glBegin(1);
      GL11.glVertex2f((float)n, (float)n2);
      GL11.glVertex2f((float)n3, (float)n4);
      GL11.glEnd();
      GL_STATE_SAVER.restoreBlend();
      GL_STATE_SAVER.restoreTexture2D();
   }

   public static void drawRect6(int n, int n2, int n3, int n4, int n5, int n6, int n7) {
      drawRect(n, n2, n3, n4, (float)n5 / 255.0F, (float)n6 / 255.0F, (float)n7 / 255.0F, 1.0F);
   }

   public static void drawRect3(int n, int n2, int n3, int n4, int n5) {
      float f = (float)(n5 >> 24 & 0xFF) / 255.0F;
      drawRect(n, n2, n3, n4, (float)(n5 >> 16 & 0xFF) / 255.0F, (float)(n5 >> 8 & 0xFF) / 255.0F, (float)(n5 & 0xFF) / 255.0F, f);
   }

   public static void printGlStateDebug() {
      System.out.println("===== GL STATE DEBUG START =====");
      boolean flag = GL11.glIsEnabled(3042);
      System.out.println("GL_BLEND Enabled: " + flag);
      if (flag) {
         int n = GL11.glGetInteger(3041);
         int n2 = GL11.glGetInteger(3040);
         System.out.println("  Blend Src: " + getBlendFactorName(n) + " (" + n + ")");
         System.out.println("  Blend Dst: " + getBlendFactorName(n2) + " (" + n2 + ")");
      }

      boolean flag2 = GL11.glIsEnabled(3553);
      System.out.println("GL_TEXTURE_2D Enabled: " + flag2);
      if (flag2) {
         int n3 = GL11.glGetInteger(32873);
         System.out.println("  Bound Texture ID: " + n3);
         IntBuffer intBuffer = BufferUtils.createIntBuffer(16);
         GL11.glGetTexEnv(8960, 8704, intBuffer);
         int n4 = intBuffer.get(0);
         System.out.println("  TexEnv Mode: " + getTexEnvModeName(n4) + " (" + n4 + ")");
      }

      FloatBuffer floatBuffer = BufferUtils.createFloatBuffer(16);
      GL11.glGetFloat(2816, floatBuffer);
      System.out.printf("Current Color (RGBA): [%.2f, %.2f, %.2f, %.2f]%n", floatBuffer.get(0), floatBuffer.get(1), floatBuffer.get(2), floatBuffer.get(3));
      boolean flag3 = GL11.glIsEnabled(2896);
      System.out.println("GL_LIGHTING Enabled: " + flag3);
      boolean flag4 = GL11.glIsEnabled(2929);
      System.out.println("GL_DEPTH_TEST Enabled: " + flag4);
      if (flag4) {
         boolean flag5 = GL11.glGetBoolean(2930);
         System.out.println("  Depth Mask (Write): " + flag5);
      }

      boolean flag6 = GL11.glIsEnabled(3008);
      System.out.println("GL_ALPHA_TEST Enabled: " + flag6);
      System.out.println("===== GL STATE DEBUG END =====");
   }

   public static boolean isPointInBounds(int n, int n2, double d, double d2, double d3, double d4) {
      return (double)n >= d && (double)n2 >= d2 && (double)n < d3 && (double)n2 < d4;
   }

   public static int getHoveredColor(int n, double d, int n2, int n3, int n4, int n5, int n6, int n7) {
      return isHovered((float)n4, (float)n5, (float)n6, (float)n7, n2, n3) ? adjustColorBrightness(n, d) : n;
   }

   public static void drawBlockEspBox(BlockPos pos, int n, float f, float f2) {
      setGlColor(n);
      float f3 = (float)((double)pos.getX() - gale.engine.vanilla.VanillaExt.getRenderPosX(mc.getRenderManager()));
      float f4 = (float)((double)pos.getY() - gale.engine.vanilla.VanillaExt.getRenderPosY(mc.getRenderManager()));
      float f5 = (float)((double)pos.getZ() - gale.engine.vanilla.VanillaExt.getRenderPosZ(mc.getRenderManager()));
      Block block = mc.theWorld.getBlockState(pos).getBlock();
      drawFilledBox(
         (double)f3,
         (double)f4,
         (double)f5,
         (double)f3 + block.getBlockBoundsMaxX(),
         (double)f4 + block.getBlockBoundsMaxY(),
         (double)f5 + block.getBlockBoundsMaxZ()
      );
      if (f2 > 0.0F) {
         GL11.glLineWidth(f2);
         setGlColorWithAlpha(n, f);
         drawWireframeBox(
            (double)f3,
            (double)f4,
            (double)f5,
            (double)f3 + block.getBlockBoundsMaxX(),
            (double)f4 + block.getBlockBoundsMaxY(),
            (double)f5 + block.getBlockBoundsMaxZ()
         );
      }

      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }

   public static void emitQuadVertices2D(double d, double d2, double d3, double d4) {
      if (d < d3) {
         double d5 = d;
         d = d3;
         d3 = d5;
      }

      if (d2 < d4) {
         double d6 = d2;
         d2 = d4;
         d4 = d6;
      }

      GL11.glVertex2d(d, d4);
      GL11.glVertex2d(d3, d4);
      GL11.glVertex2d(d3, d2);
      GL11.glVertex2d(d, d2);
   }

   public static void drawRect3(double d, double d2, double d3, double d4, float f, float f2, float f3) {
      drawRect4(d, d2, d3, d4, f, f2, f3, 1.0F);
   }

   public static void drawRect4(
      double d, double d2, double d3, double d4, float f, float f2, float f3, float f4
   ) {
      if (d < d3) {
         double d5 = d;
         d = d3;
         d3 = d5;
      }

      if (d2 < d4) {
         double d6 = d2;
         d2 = d4;
         d4 = d6;
      }

      Tessellator instance = Tessellator.getInstance();
      WorldRenderer worldRenderer = instance.getWorldRenderer();
      GL_STATE_SAVER.setBlend(true);
      GL_STATE_SAVER.setTexture2D(false);
      GL_STATE_SAVER.setAlpha(false);
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
      GlStateManager.color(f, f2, f3, f4);
      worldRenderer.begin(7, DefaultVertexFormats.POSITION);
      worldRenderer.pos(d, d4, 0.0).endVertex();
      worldRenderer.pos(d3, d4, 0.0).endVertex();
      worldRenderer.pos(d3, d2, 0.0).endVertex();
      worldRenderer.pos(d, d2, 0.0).endVertex();
      instance.draw();
      GL_STATE_SAVER.restoreTexture2D();
      GL_STATE_SAVER.restoreBlend();
      GL_STATE_SAVER.restoreAlpha();
   }

   public static void end3DRender() {
      GlStateManager.depthMask(true);
      GlStateManager.enableCull();
      GlStateManager.enableTexture2D();
      if (Config.isShaderPackLoaded()) {
         Shaders.enableTexture2D();
      }

      GlStateManager.enableDepth();
      GlStateManager.alphaFunc(516, 0.2F);
      GlStateManager.disableBlend();
      GlStateManager.blendFunc(770, 771);
      GL11.glDisable(2848);
   }

   public static void resetGlColorState() {
      GlStateManager.disableAlpha();
      GlStateManager.enableLighting();
      GlStateManager.resetColor();
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      GlStateManager.disableLighting();
   }

   public static void drawRectOutline(double d, double d2, double d3, double d4, float f, Color color) {
      drawRectOutline(
         d,
         d2,
         d3,
         d4,
         f,
         (float)color.getRed() / 255.0F,
         (float)color.getGreen() / 255.0F,
         (float)color.getBlue() / 255.0F,
         (float)color.getAlpha() / 255.0F
      );
   }

   public static void drawRect3(double d, double d2, double d3, double d4, int n, int n2, int n3, int n4) {
      drawRect4(d, d2, d3, d4, (float)n / 255.0F, (float)n2 / 255.0F, (float)n3 / 255.0F, (float)n4 / 255.0F);
   }

   public static void drawRoundedRectOutline2(float f, float f2, float f3, float f4, float f5, int n, int n2, Color color) {
      drawRoundedRectOutline(f, f2, f3, f4, f5, n, n2, color.getRGB());
   }

   public static void drawRect(double d, double d2, double d3, double d4, int n, int n2, int n3) {
      drawRect4(d, d2, d3, d4, (float)n / 255.0F, (float)n2 / 255.0F, (float)n3 / 255.0F, 1.0F);
   }

   public static void drawLine(double d, double d2, double d3, double d4, float f, Color color) {
      drawLine4(d, d2, d3, d4, f, color.getRGB());
   }

   public static void drawRoundedRect(float f, float f2, float f3, float f4, float f5, int n, int n2) {
      drawRoundedRect(f, f2, f3, f4, f5, n, true, true, true, true, n2);
   }

   public static void renderItemIntoGui(ItemStack stack, int n, int n2, boolean flag) {
      if (stack != null) {
         GL_STATE_SAVER.setBlend(false);
         GL_STATE_SAVER.setDepth(true);
         if (flag) {
            mc.getRenderItem().renderItemIntoGUI(stack, n, n2);
            mc.getRenderItem().renderItemOverlays(mc.fontRendererObj, stack, n, n2);
            GlStateManager.disableLighting();
         } else {
            mc.getRenderItem().renderItemIntoGUI(stack, n, n2);
         }

         GL_STATE_SAVER.restoreBlend();
         GL_STATE_SAVER.restoreDepth();
      }
   }

   public static void drawRect4(int n, int n2, int n3, int n4, float f, float f2, float f3) {
      drawRect(n, n2, n3, n4, f, f2, f3, 1.0F);
   }

   public static void drawRoundedRect2(
      float f, float f2, float f3, float f4, float f5, int n, boolean flag, boolean flag2, boolean flag3, boolean flag4, Color color
   ) {
      drawRoundedRect(f, f2, f3, f4, f5, n, flag, flag2, flag3, flag4, color.getRGB());
   }

   public static void drawTracerLine(EntityLivingBase entity, int n, String str) {
      float f = (float)(entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * (double)gale.engine.vanilla.VanillaAccess.getTimer(mc).renderPartialTicks - gale.engine.vanilla.VanillaExt.getRenderPosX(mc.getRenderManager()));
      float f2 = (float)(entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * (double)gale.engine.vanilla.VanillaAccess.getTimer(mc).renderPartialTicks - gale.engine.vanilla.VanillaExt.getRenderPosY(mc.getRenderManager()));
      float f3 = (float)(entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * (double)gale.engine.vanilla.VanillaAccess.getTimer(mc).renderPartialTicks - gale.engine.vanilla.VanillaExt.getRenderPosZ(mc.getRenderManager()));
      setGlColor(n);
      drawTracerSegment(f, f2, f3, str);
   }

   public static void drawCornerBrackets(double d, double d2, double d3, double d4, float f, double d5, double d6, int n) {
      double d7 = Math.abs(d - d3) / 2.0 / (100.0 / d5);
      double d8 = Math.abs(d2 - d4) / 2.0 / (100.0 / d6);
      GL_STATE_SAVER.setBlend(true);
      GL_STATE_SAVER.setTexture2D(false);
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      setGlColor(n);
      GL11.glLineWidth(f);
      GL11.glBegin(3);
      GL11.glVertex2d(d, d2 + d8);
      GL11.glVertex2d(d, d2);
      GL11.glVertex2d(d + d7, d2);
      GL11.glEnd();
      GL11.glBegin(3);
      GL11.glVertex2d(d3, d2 + d8);
      GL11.glVertex2d(d3, d2);
      GL11.glVertex2d(d3 - d7, d2);
      GL11.glEnd();
      GL11.glBegin(3);
      GL11.glVertex2d(d3, d4 - d8);
      GL11.glVertex2d(d3, d4);
      GL11.glVertex2d(d3 - d7, d4);
      GL11.glEnd();
      GL11.glBegin(3);
      GL11.glVertex2d(d, d4 - d8);
      GL11.glVertex2d(d, d4);
      GL11.glVertex2d(d + d7, d4);
      GL11.glEnd();
      GL_STATE_SAVER.restoreBlend();
      GL_STATE_SAVER.restoreTexture2D();
   }

   public static void drawWireframeBox2(float f, float f2, float f3, float f4, float f5, float f6) {
      Tessellator instance = Tessellator.getInstance();
      WorldRenderer worldRenderer = instance.getWorldRenderer();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      worldRenderer.begin(3, DefaultVertexFormats.POSITION);
      worldRenderer.pos((double)f, (double)f2, (double)f3).endVertex();
      worldRenderer.pos((double)f, (double)f2, (double)f6).endVertex();
      worldRenderer.pos((double)f, (double)f5, (double)f6).endVertex();
      worldRenderer.pos((double)f, (double)f5, (double)f3).endVertex();
      worldRenderer.pos((double)f, (double)f2, (double)f3).endVertex();
      worldRenderer.pos((double)f4, (double)f2, (double)f3).endVertex();
      worldRenderer.pos((double)f4, (double)f5, (double)f3).endVertex();
      worldRenderer.pos((double)f4, (double)f5, (double)f6).endVertex();
      worldRenderer.pos((double)f4, (double)f2, (double)f6).endVertex();
      worldRenderer.pos((double)f4, (double)f2, (double)f3).endVertex();
      worldRenderer.pos((double)f4, (double)f2, (double)f6).endVertex();
      worldRenderer.pos((double)f, (double)f2, (double)f6).endVertex();
      worldRenderer.pos((double)f, (double)f5, (double)f6).endVertex();
      worldRenderer.pos((double)f4, (double)f5, (double)f6).endVertex();
      worldRenderer.pos((double)f4, (double)f5, (double)f3).endVertex();
      worldRenderer.pos((double)f, (double)f5, (double)f3).endVertex();
      worldRenderer.endVertex();
      instance.draw();
   }

   public static void drawRect6(int n, int n2, int n3, int n4, int n5, int n6, int n7, int n8) {
      drawRect(n, n2, n3, n4, (float)n5 / 255.0F, (float)n6 / 255.0F, (float)n7 / 255.0F, (float)n8 / 255.0F);
   }

   public static void drawFilledBox(AxisAlignedBB box) {
      drawFilledBox(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
   }

   public static void drawOutlinedTriangle(float f, float f2, float f3, int n) {
      GlStateManager.enableBlend();
      GlStateManager.disableTexture2D();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      setGlColor(n);
      Tessellator instance = Tessellator.getInstance();
      WorldRenderer worldRenderer = instance.getWorldRenderer();
      worldRenderer.begin(3, DefaultVertexFormats.POSITION);
      float f4 = f3 / 2.0F;
      float f5 = f + f4;
      float f6 = f - f4;
      float f7 = f2 + f4;
      float f8 = f2 - f4;
      worldRenderer.pos((double)f5, (double)f8, 0.0).endVertex();
      worldRenderer.pos((double)f6, (double)f8, 0.0).endVertex();
      worldRenderer.pos((double)f, (double)f7, 0.0).endVertex();
      worldRenderer.pos((double)f5, (double)f8, 0.0).endVertex();
      instance.draw();
      GlStateManager.enableTexture2D();
      GlStateManager.disableBlend();
   }

   public static int adjustColorBrightness(int n, double d) {
      float[] floats = ColorUtil.toHsb(n);
      float f = (float)((double)floats[2] + d);
      if (f > 1.0F || f < 0.0F) {
         f = (float)((double)floats[2] - d);
      }

      if (f > 1.0F || f < 0.0F) {
         f = (float)((double)floats[2] + d);
      }

      if (f > 1.0F) {
         f = 1.0F;
      } else if (f < 0.0F) {
         f = 0.0F;
      }

      return Color.HSBtoRGB(floats[0], floats[1], f);
   }

   public static void setGlColorRgba(int n, int n2, int n3, int n4) {
      GlStateManager.color((float)n / 255.0F, (float)n2 / 255.0F, (float)n3 / 255.0F, (float)n4 / 255.0F);
   }

   public static void drawLine3(int n, int n2, int n3, int n4, float f, Color color) {
      drawLine2(n, n2, n3, n4, f, color.getRGB());
   }

   public static void scissorRectScaled(float f, float f2, float f3, float f4, double d) {
      int framebufferHeight = mc.getFramebuffer().framebufferHeight;
      float f5 = (float)d;
      GL11.glScissor((int)(f * f5), (int)(((float)framebufferHeight - f4) * f5), (int)((f3 - f) * f5), (int)((f4 - f2) * f5));
   }

   public static void drawRawRect(float f, float f2, float f3, float f4) {
      Tessellator instance = Tessellator.getInstance();
      WorldRenderer worldRenderer = instance.getWorldRenderer();
      worldRenderer.begin(7, DefaultVertexFormats.POSITION);
      worldRenderer.pos((double)f3, (double)f2, 0.0).endVertex();
      worldRenderer.pos((double)f, (double)f2, 0.0).endVertex();
      worldRenderer.pos((double)f, (double)f4, 0.0).endVertex();
      worldRenderer.pos((double)f3, (double)f4, 0.0).endVertex();
      instance.draw();
   }

   public static void scissorRect(float f, float f2, float f3, float f4) {
      ScaledResolution sr = new ScaledResolution(mc);
      float scaleFactor = (float)sr.getScaleFactor();
      GL11.glScissor(
         (int)(f * scaleFactor), (int)((sr.getScaledHeight_double() - (double)f4) * (double)scaleFactor), (int)((f3 - f) * scaleFactor), (int)((f4 - f2) * scaleFactor)
      );
   }

   public static void drawFilledBox(double d, double d2, double d3, double d4, double d5, double d6) {
      drawFilledBox2((float)d, (float)d2, (float)d3, (float)d4, (float)d5, (float)d6);
   }

   public static void drawBatchedRect(int n, int n2, int n3, int n4, float f, float f2, float f3, float f4, boolean flag) {
      if (n < n3) {
         int n5 = n;
         n = n3;
         n3 = n5;
      }

      if (n2 < n4) {
         int n6 = n2;
         n2 = n4;
         n4 = n6;
      }

      Tessellator instance = Tessellator.getInstance();
      WorldRenderer worldRenderer = instance.getWorldRenderer();
      if (!gale.engine.vanilla.VanillaExt.isDrawing(worldRenderer)) {
         worldRenderer.begin(7, DefaultVertexFormats.POSITION_COLOR);
         BATCH_GL_STATE_SAVER.setBlend(true);
         BATCH_GL_STATE_SAVER.setTexture2D(false);
         BATCH_GL_STATE_SAVER.setAlpha(false);
         GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
      }

      worldRenderer.pos((double)n, (double)n4, 0.0).color(f, f2, f3, f4).endVertex();
      worldRenderer.pos((double)n3, (double)n4, 0.0).color(f, f2, f3, f4).endVertex();
      worldRenderer.pos((double)n3, (double)n2, 0.0).color(f, f2, f3, f4).endVertex();
      worldRenderer.pos((double)n, (double)n2, 0.0).color(f, f2, f3, f4).endVertex();
      if (flag) {
         instance.draw();
         BATCH_GL_STATE_SAVER.restoreBlend();
         BATCH_GL_STATE_SAVER.restoreTexture2D();
         BATCH_GL_STATE_SAVER.restoreAlpha();
      }
   }

   public static void setGlColor2(Color color) {
      GlStateManager.color((float)color.getRed() / 255.0F, (float)color.getGreen() / 255.0F, (float)color.getBlue() / 255.0F, (float)color.getAlpha() / 255.0F);
   }

   public static void drawRoundedRectOutline(float f, float f2, float f3, float f4, float f5, int n, int n2, int n3) {
      drawRoundedRectOutline(f, f2, f3, f4, f5, n, n2, true, true, true, true, n3);
   }

   private static void drawTracerSegment(float f, float f2, float f3, String str) {
      float f4 = str.equals("Feet") ? 0.0F : ClientManagers.moduleManager.tracers.cameraEyeHeight;
      Tessellator instance = Tessellator.getInstance();
      WorldRenderer worldRenderer = instance.getWorldRenderer();
      worldRenderer.begin(1, DefaultVertexFormats.POSITION);
      worldRenderer.pos(0.0, (double)f4, 0.0).endVertex();
      worldRenderer.pos((double)f, (double)f2, (double)f3).endVertex();
      worldRenderer.endVertex();
      instance.draw();
   }

   public static void drawRectOutline(double d, double d2, double d3, double d4, float f, float f2, float f3, float f4, float f5) {
      if (f5 != 0.0F) {
         GL_STATE_SAVER.setBlend(true);
         GL_STATE_SAVER.setTexture2D(false);
         GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
         GlStateManager.color(f2, f3, f4, f5);
         GL11.glLineWidth(f);
         GL11.glBegin(3);
         GL11.glVertex2d(d, d2);
         GL11.glVertex2d(d3, d2);
         GL11.glVertex2d(d3, d4);
         GL11.glVertex2d(d, d4);
         GL11.glVertex2d(d, d2);
         GL11.glEnd();
         GL_STATE_SAVER.restoreBlend();
         GL_STATE_SAVER.restoreTexture2D();
      }
   }

   public static void drawRect5(float f, float f2, float f3, float f4, int n, int n2, int n3, int n4) {
      drawRect2(f, f2, f3, f4, (float)n / 255.0F, (float)n2 / 255.0F, (float)n3 / 255.0F, (float)n4 / 255.0F);
   }

   public static void addFilledBoxVertices(float f, float f2, float f3, float f4, float f5, float f6) {
      WorldRenderer worldRenderer = Tessellator.getInstance().getWorldRenderer();
      worldRenderer.pos((double)f, (double)f2, (double)f3).endVertex();
      worldRenderer.pos((double)f, (double)f2, (double)f6).endVertex();
      worldRenderer.pos((double)f, (double)f5, (double)f6).endVertex();
      worldRenderer.pos((double)f, (double)f5, (double)f3).endVertex();
      worldRenderer.pos((double)f, (double)f2, (double)f6).endVertex();
      worldRenderer.pos((double)f4, (double)f2, (double)f6).endVertex();
      worldRenderer.pos((double)f4, (double)f5, (double)f6).endVertex();
      worldRenderer.pos((double)f, (double)f5, (double)f6).endVertex();
      worldRenderer.pos((double)f4, (double)f2, (double)f6).endVertex();
      worldRenderer.pos((double)f4, (double)f2, (double)f3).endVertex();
      worldRenderer.pos((double)f4, (double)f5, (double)f3).endVertex();
      worldRenderer.pos((double)f4, (double)f5, (double)f6).endVertex();
      worldRenderer.pos((double)f4, (double)f2, (double)f3).endVertex();
      worldRenderer.pos((double)f, (double)f2, (double)f3).endVertex();
      worldRenderer.pos((double)f, (double)f5, (double)f3).endVertex();
      worldRenderer.pos((double)f4, (double)f5, (double)f3).endVertex();
      worldRenderer.pos((double)f, (double)f5, (double)f3).endVertex();
      worldRenderer.pos((double)f, (double)f5, (double)f6).endVertex();
      worldRenderer.pos((double)f4, (double)f5, (double)f6).endVertex();
      worldRenderer.pos((double)f4, (double)f5, (double)f3).endVertex();
      worldRenderer.pos((double)f4, (double)f2, (double)f3).endVertex();
      worldRenderer.pos((double)f4, (double)f2, (double)f6).endVertex();
      worldRenderer.pos((double)f, (double)f2, (double)f6).endVertex();
      worldRenderer.pos((double)f, (double)f2, (double)f3).endVertex();
   }

   public static void drawFilledBox2(float f, float f2, float f3, float f4, float f5, float f6) {
      Tessellator instance = Tessellator.getInstance();
      instance.getWorldRenderer().begin(7, DefaultVertexFormats.POSITION);
      addFilledBoxVertices(f, f2, f3, f4, f5, f6);
      instance.draw();
   }

   public static void drawFilledTriangle(float f, float f2, float f3, int n) {
      GlStateManager.enableBlend();
      GlStateManager.disableTexture2D();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      setGlColor(n);
      Tessellator instance = Tessellator.getInstance();
      WorldRenderer worldRenderer = instance.getWorldRenderer();
      worldRenderer.begin(4, DefaultVertexFormats.POSITION);
      float f4 = f3 / 2.0F;
      float f5 = f + f4;
      float f6 = f - f4;
      float f7 = f2 + f4;
      float f8 = f2 - f4;
      worldRenderer.pos((double)f5, (double)f8, 0.0).endVertex();
      worldRenderer.pos((double)f6, (double)f8, 0.0).endVertex();
      worldRenderer.pos((double)f, (double)f7, 0.0).endVertex();
      instance.draw();
      GlStateManager.enableTexture2D();
      GlStateManager.disableBlend();
   }

   public static void drawRotatedEntityBoxOutline(Entity entity, float f, float f2, float f3, double d, double d2) {
      float f4 = 0.017453292F;
      d *= 1.5;
      float f5 = MathHelper.wrapAngleTo180_float(entity.getRotationYawHead()) + 45.0F;
      float f6;
      if (f5 < 0.0F) {
         f6 = 0.0F;
         f6 += 360.0F - Math.abs(f5);
      } else {
         f6 = f5;
      }

      f6 *= -1.0F;
      f6 *= f4;
      float f7 = MathHelper.wrapAngleTo180_float(entity.getRotationYawHead()) + 135.0F;
      float f8;
      if (f7 < 0.0F) {
         f8 = 0.0F;
         f8 += 360.0F - Math.abs(f7);
      } else {
         f8 = f7;
      }

      f8 *= -1.0F;
      f8 *= f4;
      float f9 = MathHelper.wrapAngleTo180_float(entity.getRotationYawHead()) + 225.0F;
      float f10;
      if (f9 < 0.0F) {
         f10 = 0.0F;
         f10 += 360.0F - Math.abs(f9);
      } else {
         f10 = f9;
      }

      f10 *= -1.0F;
      f10 *= f4;
      float f11 = MathHelper.wrapAngleTo180_float(entity.getRotationYawHead()) + 315.0F;
      float f12;
      if (f11 < 0.0F) {
         f12 = 0.0F;
         f12 += 360.0F - Math.abs(f11);
      } else {
         f12 = f11;
      }

      f12 *= -1.0F;
      f12 *= f4;
      float f13 = (float)(Math.sin((double)f6) * d + (double)f);
      float f14 = (float)(Math.cos((double)f6) * d + (double)f3);
      float f15 = (float)(Math.sin((double)f8) * d + (double)f);
      float f16 = (float)(Math.cos((double)f8) * d + (double)f3);
      float f17 = (float)(Math.sin((double)f10) * d + (double)f);
      float f18 = (float)(Math.cos((double)f10) * d + (double)f3);
      float f19 = (float)(Math.sin((double)f12) * d + (double)f);
      float f20 = (float)(Math.cos((double)f12) * d + (double)f3);
      float f21 = (float)((double)f2 + d2);
      Tessellator instance = Tessellator.getInstance();
      WorldRenderer worldRenderer = instance.getWorldRenderer();
      worldRenderer.begin(3, DefaultVertexFormats.POSITION);
      worldRenderer.pos((double)f13, (double)f2, (double)f14).endVertex();
      worldRenderer.pos((double)f13, (double)f21, (double)f14).endVertex();
      worldRenderer.pos((double)f15, (double)f21, (double)f16).endVertex();
      worldRenderer.pos((double)f15, (double)f2, (double)f16).endVertex();
      worldRenderer.pos((double)f13, (double)f2, (double)f14).endVertex();
      worldRenderer.pos((double)f19, (double)f2, (double)f20).endVertex();
      worldRenderer.pos((double)f17, (double)f2, (double)f18).endVertex();
      worldRenderer.pos((double)f17, (double)f21, (double)f18).endVertex();
      worldRenderer.pos((double)f19, (double)f21, (double)f20).endVertex();
      worldRenderer.pos((double)f19, (double)f2, (double)f20).endVertex();
      worldRenderer.pos((double)f19, (double)f21, (double)f20).endVertex();
      worldRenderer.pos((double)f17, (double)f21, (double)f18).endVertex();
      worldRenderer.pos((double)f15, (double)f21, (double)f16).endVertex();
      worldRenderer.pos((double)f15, (double)f2, (double)f16).endVertex();
      worldRenderer.pos((double)f17, (double)f2, (double)f18).endVertex();
      worldRenderer.pos((double)f19, (double)f2, (double)f20).endVertex();
      worldRenderer.pos((double)f19, (double)f21, (double)f20).endVertex();
      worldRenderer.pos((double)f13, (double)f21, (double)f14).endVertex();
      worldRenderer.pos((double)f13, (double)f2, (double)f14).endVertex();
      worldRenderer.endVertex();
      instance.draw();
   }

   public static void renderItemIntoGuiElevated(ItemStack stack, int n, int n2, boolean flag) {
      if (stack != null) {
         mc.getRenderItem().zLevel += 50.0F;
         renderItemIntoGui(stack, n, n2, flag);
         mc.getRenderItem().zLevel -= 50.0F;
      }
   }

   private static String getBlendFactorName(int n) {
      switch (n) {
         case 0:
            return "GL_ZERO";
         case 1:
            return "GL_ONE";
         case 768:
            return "GL_SRC_COLOR";
         case 769:
            return "GL_ONE_MINUS_SRC_COLOR";
         case 770:
            return "GL_SRC_ALPHA";
         case 771:
            return "GL_ONE_MINUS_SRC_ALPHA";
         case 772:
            return "GL_DST_ALPHA";
         case 773:
            return "GL_ONE_MINUS_DST_ALPHA";
         case 774:
            return "GL_DST_COLOR";
         case 775:
            return "GL_ONE_MINUS_DST_COLOR";
         case 776:
            return "GL_SRC_ALPHA_SATURATE";
         default:
            return "UNKNOWN (" + n + ")";
      }
   }

   public static boolean isHovered(float f, float f2, float f3, float f4, int n, int n2) {
      return (float)n >= f && (float)n2 >= f2 && (float)n < f + f3 && (float)n2 < f2 + f4;
   }

   public static void setGlColor(int n) {
      GlStateManager.color(
         (float)(n >> 16 & 0xFF) / 255.0F, (float)(n >> 8 & 0xFF) / 255.0F, (float)(n & 0xFF) / 255.0F, (float)(n >> 24 & 0xFF) / 255.0F
      );
   }



}

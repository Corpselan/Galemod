package gale.engine.vanilla;

import gale.engine.mixin.accessor.EntityAccessor;
import gale.engine.mixin.accessor.EntityLivingBaseAccessor;
import gale.engine.mixin.accessor.EntityOtherPlayerMPAccessor;
import gale.engine.mixin.accessor.EntityPlayerAccessor;
import gale.engine.mixin.accessor.EntityPlayerSPAccessor;
import gale.engine.mixin.accessor.EntityRendererAccessor;
import gale.engine.mixin.accessor.MinecraftAccessor;
import gale.engine.mixin.accessor.PlayerControllerMPAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.Timer;
import net.minecraft.util.Vec3;

/**
 * Vanilla members that are private or protected in Forge's 1.8.9 but public in Augustus's patched classes, through the
 * accessor mixins (gale.engine.mixin.accessor). The ported code calls these instead of the member.
 */
public final class VanillaAccess {
   private VanillaAccess() {
   }

   // ---- Minecraft
   public static Timer getTimer(Minecraft mc) {
      return ((MinecraftAccessor)mc).gale$getTimer();
   }

   public static int getLeftClickCounter(Minecraft mc) {
      return ((MinecraftAccessor)mc).gale$getLeftClickCounter();
   }

   public static void setLeftClickCounter(Minecraft mc, int value) {
      ((MinecraftAccessor)mc).gale$setLeftClickCounter(value);
   }

   public static int getRightClickDelayTimer(Minecraft mc) {
      return ((MinecraftAccessor)mc).gale$getRightClickDelayTimer();
   }

   public static void setRightClickDelayTimer(Minecraft mc, int value) {
      ((MinecraftAccessor)mc).gale$setRightClickDelayTimer(value);
   }

   public static void clickMouse(Minecraft mc) {
      ((MinecraftAccessor)mc).gale$invokeClickMouse();
   }

   public static void rightClickMouse(Minecraft mc) {
      ((MinecraftAccessor)mc).gale$invokeRightClickMouse();
   }

   // ---- Entity
   public static Vec3 getVectorForRotation(Entity entity, float pitch, float yaw) {
      return ((EntityAccessor)entity).gale$invokeGetVectorForRotation(pitch, yaw);
   }

   public static boolean getFirstUpdate(Entity entity) {
      return ((EntityAccessor)entity).gale$getFirstUpdate();
   }

   public static void setFirstUpdate(Entity entity, boolean value) {
      ((EntityAccessor)entity).gale$setFirstUpdate(value);
   }

   // ---- EntityLivingBase
   public static float getJumpUpwardsMotion(EntityLivingBase entity) {
      return ((EntityLivingBaseAccessor)entity).gale$invokeGetJumpUpwardsMotion();
   }

   public static int getNewPosRotationIncrements(EntityLivingBase entity) {
      return ((EntityLivingBaseAccessor)entity).gale$getNewPosRotationIncrements();
   }

   public static void setNewPosRotationIncrements(EntityLivingBase entity, int value) {
      ((EntityLivingBaseAccessor)entity).gale$setNewPosRotationIncrements(value);
   }

   public static double getNewPosX(EntityLivingBase entity) {
      return ((EntityLivingBaseAccessor)entity).gale$getNewPosX();
   }

   public static double getNewPosY(EntityLivingBase entity) {
      return ((EntityLivingBaseAccessor)entity).gale$getNewPosY();
   }

   public static double getNewPosZ(EntityLivingBase entity) {
      return ((EntityLivingBaseAccessor)entity).gale$getNewPosZ();
   }

   /** Augustus's "jumping" is vanilla's protected isJumping. */
   public static boolean getJumping(EntityLivingBase entity) {
      return ((EntityLivingBaseAccessor)entity).gale$getIsJumping();
   }

   public static void setJumping(EntityLivingBase entity, boolean value) {
      ((EntityLivingBaseAccessor)entity).gale$setIsJumping(value);
   }

   // ---- EntityPlayerSP
   public static float getLastReportedYaw(EntityPlayerSP player) {
      return ((EntityPlayerSPAccessor)player).gale$getLastReportedYaw();
   }

   public static void setLastReportedYaw(EntityPlayerSP player, float value) {
      ((EntityPlayerSPAccessor)player).gale$setLastReportedYaw(value);
   }

   public static float getLastReportedPitch(EntityPlayerSP player) {
      return ((EntityPlayerSPAccessor)player).gale$getLastReportedPitch();
   }

   public static void setLastReportedPitch(EntityPlayerSP player, float value) {
      ((EntityPlayerSPAccessor)player).gale$setLastReportedPitch(value);
   }

   // ---- EntityPlayer
   public static float getSpeedInAir(EntityPlayer player) {
      return ((EntityPlayerAccessor)player).gale$getSpeedInAir();
   }

   public static void setSpeedInAir(EntityPlayer player, float value) {
      ((EntityPlayerAccessor)player).gale$setSpeedInAir(value);
   }

   public static void setItemInUseCount(EntityPlayer player, int value) {
      ((EntityPlayerAccessor)player).gale$setItemInUseCount(value);
   }

   // ---- EntityOtherPlayerMP
   public static double getOtherPlayerMPX(EntityOtherPlayerMP player) {
      return ((EntityOtherPlayerMPAccessor)player).gale$getOtherPlayerMPX();
   }

   public static double getOtherPlayerMPY(EntityOtherPlayerMP player) {
      return ((EntityOtherPlayerMPAccessor)player).gale$getOtherPlayerMPY();
   }

   public static double getOtherPlayerMPZ(EntityOtherPlayerMP player) {
      return ((EntityOtherPlayerMPAccessor)player).gale$getOtherPlayerMPZ();
   }

   public static int getOtherPlayerMPPosRotationIncrements(EntityOtherPlayerMP player) {
      return ((EntityOtherPlayerMPAccessor)player).gale$getOtherPlayerMPPosRotationIncrements();
   }

   public static void setOtherPlayerMPPosRotationIncrements(EntityOtherPlayerMP player, int value) {
      ((EntityOtherPlayerMPAccessor)player).gale$setOtherPlayerMPPosRotationIncrements(value);
   }

   // ---- EntityRenderer
   public static Entity getPointedEntity(EntityRenderer renderer) {
      return ((EntityRendererAccessor)renderer).gale$getPointedEntity();
   }

   public static void setPointedEntity(EntityRenderer renderer, Entity entity) {
      ((EntityRendererAccessor)renderer).gale$setPointedEntity(entity);
   }

   // ---- PlayerControllerMP
   public static int getCurrentPlayerItem(PlayerControllerMP controller) {
      return ((PlayerControllerMPAccessor)controller).gale$getCurrentPlayerItem();
   }

   public static void setCurrentPlayerItem(PlayerControllerMP controller, int value) {
      ((PlayerControllerMPAccessor)controller).gale$setCurrentPlayerItem(value);
   }

   public static void syncCurrentPlayItem(PlayerControllerMP controller) {
      ((PlayerControllerMPAccessor)controller).gale$invokeSyncCurrentPlayItem();
   }
}

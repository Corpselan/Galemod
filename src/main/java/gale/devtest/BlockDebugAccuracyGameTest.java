package gale.devtest;

import com.mojang.authlib.GameProfile;
import gale.Gale;
import gale.core.NetHook;
import gale.engine.utils.combat.BlockHitCounter;
import gale.engine.utils.player.SilentSlotManager;
import gale.event.Priority;
import gale.event.impl.PacketEvent;
import gale.event.impl.Render2DEvent;
import gale.module.Module;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.entity.DataWatcher;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.server.*;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ScreenShotHelper;

/** Controlled packets through the real inbound pipeline, real world geometry, hooks and renderer. */
final class BlockDebugAccuracyGameTest {
   private enum Case { MELEE, IDLE_PLAYER, NO_DAMAGE, FIRE_MELEE, FIRE_ALONE, FALL_NEAR_IDLE, POISON_NEAR_IDLE, WRONG_AIM, WALL, ABSORPTION, INBOUND_DELAY, REPLAY, CANCELLED, MUTATED_HEALTH, BOUNDARY }
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static final int ID = -5193;
   private static EntityOtherPlayerMP dummy;
   private static BlockPos wall;
   private static Case current;
   private static int tick, frames;
   private static boolean captured;

   static void phases() {
      Gale.BUS.listen(PacketEvent.Receive.class, Priority.HIGHEST, e -> {
         if (current == Case.CANCELLED && e.is(S19PacketEntityStatus.class)) e.cancel();
         if (current == Case.MUTATED_HEALTH && e.is(S06PacketUpdateHealth.class) && ((S06PacketUpdateHealth)e.getPacket()).getHealth() == 14)
            e.setPacket(new S06PacketUpdateHealth(10, 20, 5));
      }, "block-debug-accuracy");
      Gale.BUS.listen(Render2DEvent.class, Priority.MONITOR, e -> {
         if (current == null) return;
         frames++;
         if (!captured && current == Case.BOUNDARY && tick >= 23) {
            captured = true;
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, "block-debug-confidence.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
         }
      }, "block-debug-accuracy");
      for (Case value : Case.values()) DevTest.PHASES.add(new DevTest.Phase("BlockDebug evidence " + value, 28,
         () -> enter(value), BlockDebugAccuracyGameTest::tick, BlockDebugAccuracyGameTest::exit));
   }
   private static void enter(Case value) {
      for (Module module : Gale.modules().all()) if (!module.isAlwaysOn()) module.setEnabled(false);
      current = value; tick = frames = 0; captured = false;
      mc.displayGuiScreen(null); mc.inGameHasFocus = true; mc.gameSettings.pauseOnLostFocus = false;
      clearEffects();
      mc.thePlayer.inventory.mainInventory[0] = new ItemStack(Items.diamond_sword);
      mc.thePlayer.inventory.currentItem = SilentSlotManager.realHotbarSlot = 0;
      Gale.modules().get("BlockDebug").setEnabled(true);
      dummy = new EntityOtherPlayerMP(mc.theWorld, new GameProfile(UUID.randomUUID(), "DebugAttacker"));
      dummy.setPositionAndRotation(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ + 2.5, 180, 0);
      dummy.rotationYawHead = dummy.prevRotationYawHead = dummy.prevRotationYaw = 180;
      dummy.setCurrentItemOrArmor(0, new ItemStack(Items.diamond_sword));
      mc.theWorld.addEntityToWorld(ID, dummy);
      wall = new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY + 1, mc.thePlayer.posZ + 1);
      wire(new S06PacketUpdateHealth(20, 20, 5));
      wire(absorption(0));
      mc.getNetHandler().addToSendQueue(release());
      DevTest.server(player -> { player.inventory.mainInventory[0] = new ItemStack(Items.diamond_sword); player.inventory.currentItem = 0; });
      int before = BlockHitCounter.getReceived(); mc.thePlayer.handleStatusUpdate((byte)2);
      check("local hurt animation alone cannot increment server observations", BlockHitCounter.getReceived() == before);
   }
   private static void tick(int t) {
      tick = t; mc.inGameHasFocus = true;
      if (t == 2) mc.getNetHandler().addToSendQueue(new C08PacketPlayerBlockPlacement(new ItemStack(Items.diamond_sword)));
      if (t == 2 && current == Case.ABSORPTION) wire(absorption(8));
      if (t == 3) {
         if (current == Case.FIRE_MELEE || current == Case.FIRE_ALONE) mc.thePlayer.setFire(10);
         if (current == Case.POISON_NEAR_IDLE) mc.thePlayer.addPotionEffect(new net.minecraft.potion.PotionEffect(net.minecraft.potion.Potion.poison.id, 200, 0));
         if (current == Case.WRONG_AIM) dummy.rotationYaw = dummy.rotationYawHead = dummy.prevRotationYaw = dummy.prevRotationYawHead = 90;
         if (current == Case.WALL) mc.theWorld.setBlockState(wall, Blocks.stone.getDefaultState(), 3);
         if (current == Case.INBOUND_DELAY) NetHook.IN.start(null);
      }
      if (t == 4 && current == Case.FALL_NEAR_IDLE)
         net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingFallEvent(mc.thePlayer, 4f, 1f));
      if (t == 5) {
         if (current == Case.BOUNDARY) mc.getNetHandler().addToSendQueue(release());
         boolean swinging = current != Case.IDLE_PLAYER && current != Case.FIRE_ALONE && current != Case.FALL_NEAR_IDLE && current != Case.POISON_NEAR_IDLE;
         if (swinging) wire(new S0BPacketAnimation(dummy, 0));
         S19PacketEntityStatus hurt = new S19PacketEntityStatus(mc.thePlayer, (byte)2);
         wire(hurt); if (current == Case.REPLAY) wire(hurt);
         if (current == Case.ABSORPTION) wire(absorption(4));
         else if (current != Case.NO_DAMAGE) wire(new S06PacketUpdateHealth(14, 20, 5));
      }
      if (t == 7 && current == Case.INBOUND_DELAY) mc.getNetHandler().addToSendQueue(release());
      if (t == 15 && current == Case.INBOUND_DELAY) NetHook.IN.stop();
      if (t == 23) {
         check("pending evidence settles", BlockHitCounter.getPending() == 0);
         if (current == Case.MELEE || current == Case.ABSORPTION || current == Case.INBOUND_DELAY || current == Case.REPLAY) {
            check("correlated melee is counted exactly once", BlockHitCounter.getTaken() == 1 && BlockHitCounter.getReceived() == 1);
            check("stable sent sword use is estimated blocking", BlockHitCounter.getEstimatedBlocked() == 1 && BlockHitCounter.getUnknown() == 0);
         } else if (current == Case.FIRE_ALONE || current == Case.FALL_NEAR_IDLE || current == Case.POISON_NEAR_IDLE) {
            check("environmental damage near an idle player is excluded", BlockHitCounter.getTaken() == 0 && BlockHitCounter.getExcluded() == 1);
         } else if (current == Case.CANCELLED) {
            check("cancelled status is not counted as applied damage", BlockHitCounter.getReceived() == 0);
         } else if (current == Case.BOUNDARY) {
            check("a send transition is time-ambiguous", BlockHitCounter.getTaken() == 1 && BlockHitCounter.getUnknown() == 1 && BlockHitCounter.getEstimatedTaken() == 0);
            check("confidence HUD shows an interval", BlockHitCounter.getSummaryLines()[1].contains("0–100%"));
         } else {
            check("insufficient/conflicting source evidence is unknown", BlockHitCounter.getTaken() == 0 && BlockHitCounter.getSourceUnknown() == 1);
         }
         check("debug rendering remains active", frames > 0);
      }
   }
   private static S1CPacketEntityMetadata absorption(float amount) {
      DataWatcher watcher = new DataWatcher(mc.thePlayer); watcher.addObject(17, Float.valueOf(amount));
      return new S1CPacketEntityMetadata(mc.thePlayer.getEntityId(), watcher, true);
   }
   private static C07PacketPlayerDigging release() { return new C07PacketPlayerDigging(C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN); }
   private static void wire(Packet<?> packet) {
      io.netty.channel.Channel channel = mc.getNetHandler().getNetworkManager().channel();
      channel.eventLoop().execute(() -> channel.pipeline().fireChannelRead(packet));
   }
   private static void exit() {
      NetHook.IN.stop();
      clearEffects();
      mc.theWorld.setBlockState(wall, Blocks.air.getDefaultState(), 3);
      mc.theWorld.removeEntityFromWorld(ID); dummy = null;
      mc.getNetHandler().addToSendQueue(release());
      Gale.modules().get("BlockDebug").setEnabled(false); current = null;
   }
   private static void check(String what, boolean ok) { DevTest.check(current + " " + what, ok, "reason=" + BlockHitCounter.getLastReason() + ", raw=" + BlockHitCounter.getReceived() + ", fire=" + mc.thePlayer.isBurning() + ", inside=" + mc.thePlayer.isEntityInsideOpaqueBlock() + " / " + String.join(" / ", BlockHitCounter.getSummaryLines())); }
   private static void clearEffects() {
      mc.thePlayer.extinguish(); mc.thePlayer.fallDistance = 0;
      // clearActivePotions only clears on the server in 1.8.9.
      for (net.minecraft.potion.Potion potion : net.minecraft.potion.Potion.potionTypes)
         if (potion != null) mc.thePlayer.removePotionEffectClient(potion.id);
   }
}

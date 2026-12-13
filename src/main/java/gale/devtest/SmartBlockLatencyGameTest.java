package gale.devtest;

import com.mojang.authlib.GameProfile;
import gale.Gale;
import gale.engine.Engine;
import gale.engine.modules.combat.SmartBlock;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.DoubleValue;
import gale.engine.settings.StringValue;
import gale.engine.utils.player.SilentSlotManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S0BPacketAnimation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;

/** Injects reported ping in an isolated local world; exercises real swing and click hooks, not network delay. */
final class SmartBlockLatencyGameTest {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static final int ID = -4751;
   private static EntityOtherPlayerMP dummy;
   private static NetworkPlayerInfo self;
   private static int originalPing;
   private static int reportedPing;

   static void phases() {
      DevTest.PHASES.add(new DevTest.Phase("SmartBlock automatic latency", 125,
         SmartBlockLatencyGameTest::enter, SmartBlockLatencyGameTest::tick, SmartBlockLatencyGameTest::exit));
   }

   private static SmartBlock block() { return Engine.getInstance().getModuleManager().smartBlock; }
   private static void enter() {
      for (gale.module.Module module : Gale.modules().all()) {
         if (!module.isAlwaysOn() && !module.getName().equals("Fixes")) module.setEnabled(false);
      }
      mc.displayGuiScreen(null);
      mc.inGameHasFocus = true;
      mc.thePlayer.inventory.mainInventory[0] = new ItemStack(Items.diamond_sword);
      mc.thePlayer.inventory.currentItem = SilentSlotManager.realHotbarSlot = 0;
      self = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
      if (self == null) throw new IllegalStateException("local player missing from tab list");
      originalPing = self.getResponseTime();
      reportedPing = 0;
      ping(reportedPing);
      dummy = new EntityOtherPlayerMP(mc.theWorld, new GameProfile(UUID.randomUUID(), "LatencyDummy"));
      dummy.setPositionAndRotation(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ + 2.5, 180, 0);
      dummy.rotationYawHead = dummy.prevRotationYawHead = dummy.prevRotationYaw = 180;
      dummy.setCurrentItemOrArmor(0, new ItemStack(Items.diamond_sword));
      mc.theWorld.addEntityToWorld(ID, dummy);
      tabList().put(dummy.getUniqueID(), new NetworkPlayerInfo(dummy.getGameProfile()));
      check("automatic latency is enabled by default", ((BooleanValue)field("autoLatency")).getValue());
      ((StringValue)field("mode")).setSelectedValue("Reactive");
      ((DoubleValue)field("predictTicks")).setValue(1);
      ((DoubleValue)field("swingWindow")).setValue(2);
      ((DoubleValue)field("blockTicks")).setValue(2);
      ((DoubleValue)field("unblockTicks")).setValue(2);
      ((BooleanValue)field("predict")).setValue(true);
      Gale.modules().get("SmartBlock").setEnabled(true);
   }

   private static void tick(int tick) {
      mc.inGameHasFocus = true;
      ping(reportedPing);
      if (tick == 5) {
         check("zero ping uses the configured reactive timing", effective("predictionLead") == 1
            && effective("reactiveBlockTicks") == 2 && effective("reactiveGapTicks") == 2);
         check("an idle enemy does not trigger blocking at low ping", !mc.thePlayer.isBlocking());
      }
      if (tick == 6) reportedPing = 200;
      if (tick == 30) {
         check("live reported ping advances prediction automatically", effective("predictionLead") == 4);
         check("live reported ping lengthens blocks and shortens gaps", effective("reactiveBlockTicks") >= 3
            && effective("reactiveGapTicks") <= 1 && effective("reactiveSwingWindow") >= 3);
         check("high ping without a swing cannot open a block", !mc.thePlayer.isBlocking());
         check("automatic adjustment does not rewrite saved sliders", ((DoubleValue)field("predictTicks")).getValue() == 1
            && ((DoubleValue)field("blockTicks")).getValue() == 2 && ((DoubleValue)field("unblockTicks")).getValue() == 2);
      }
      if (tick == 32) swing();
      if (tick == 34) check("a qualified swing uses the enlarged reactive block", mc.thePlayer.isBlocking());
      if (tick == 49) check("Reactive still releases after an isolated high-ping swing", !mc.thePlayer.isBlocking());
      if (tick == 50) {
         ((BooleanValue)field("autoLatency")).setValue(false);
         check("turning automatic timing off restores all manual values immediately", effective("predictionLead") == 1
            && effective("timingUncertainty") == 1 && effective("reactiveBlockTicks") == 2
            && effective("reactiveGapTicks") == 2 && effective("reactiveSwingWindow") == 2);
      }
      if (tick == 61) {
         Gale.modules().get("SmartBlock").setEnabled(false);
         ((BooleanValue)field("autoLatency")).setValue(true);
         ((StringValue)field("mode")).setSelectedValue("Hold");
         Gale.modules().get("SmartBlock").setEnabled(true);
      }
      if (tick == 64) check("switching mode and enabling compensation cannot resurrect an old swing", !mc.thePlayer.isBlocking());
      if (tick == 65 || tick == 69 || tick == 73) swing();
      if (tick == 76) check("Hold covers a confirmed high-ping attack cadence", mc.thePlayer.isBlocking());
      if (tick == 85) check("Hold still expires after the high-ping attacker stops", !mc.thePlayer.isBlocking());
      if (tick == 86) reportedPing = Integer.MAX_VALUE;
      if (tick == 108) {
         check("extreme reported ping is capped", effective("predictionLead") <= 4 && effective("timingUncertainty") <= 3);
         check("a ping spike alone cannot re-arm an expired session", !mc.thePlayer.isBlocking());
      }
      if (tick == 110) {
         reportedPing = 20; ping(reportedPing);
         Gale.modules().get("SmartBlock").setEnabled(false);
         Gale.modules().get("SmartBlock").setEnabled(true);
      }
      if (tick == 114) check("re-enable discards old-server latency and attack history", effective("predictionLead") == 1
         && effective("timingUncertainty") == 1 && !mc.thePlayer.isBlocking());
      if (tick == 116) {
         tabList().remove(mc.thePlayer.getUniqueID());
         block().onTick();
         check("missing ping information falls back to manual timing", effective("predictionLead") == 1
            && effective("reactiveBlockTicks") == 2 && effective("reactiveGapTicks") == 2);
         tabList().put(mc.thePlayer.getUniqueID(), self);
      }
   }

   private static Object field(String name) {
      try { Field f = SmartBlock.class.getDeclaredField(name); f.setAccessible(true); return f.get(block()); }
      catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
   }
   private static double effective(String name) {
      try { Method m = SmartBlock.class.getDeclaredMethod(name); m.setAccessible(true); return ((Number)m.invoke(block())).doubleValue(); }
      catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
   }
   private static void ping(int value) {
      try { Field f = NetworkPlayerInfo.class.getDeclaredField("responseTime"); f.setAccessible(true); f.setInt(self, value); }
      catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
   }
   @SuppressWarnings("unchecked") private static Map<UUID, NetworkPlayerInfo> tabList() {
      try {
         Field f = net.minecraft.client.network.NetHandlerPlayClient.class.getDeclaredField("playerInfoMap");
         f.setAccessible(true); return (Map<UUID, NetworkPlayerInfo>)f.get(mc.getNetHandler());
      } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
   }
   private static void swing() { new S0BPacketAnimation(dummy, 0).processPacket(mc.getNetHandler()); }
   private static void check(String message, boolean passed) { DevTest.check(message, passed, block().getDebugStatus()); }
   private static void exit() {
      Gale.modules().get("SmartBlock").setEnabled(false);
      ping(originalPing); tabList().put(mc.thePlayer.getUniqueID(), self);
      tabList().remove(dummy.getUniqueID()); mc.theWorld.removeEntityFromWorld(ID);
   }
}

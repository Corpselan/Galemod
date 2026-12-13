package gale.devtest;

import com.mojang.authlib.GameProfile;
import gale.Gale;
import gale.engine.Engine;
import gale.engine.events.ClickButtonType;
import gale.engine.events.EventClick;
import gale.engine.modules.combat.AutoBlock;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.DoubleValue;
import gale.engine.utils.combat.SlinkyBlockCycle;
import gale.engine.utils.network.AutoBlockPacketBuffer;
import gale.engine.utils.player.SilentSlotManager;
import gale.event.Priority;
import gale.event.impl.PacketEvent;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;

/** Actual click pipeline and local network: no self-generated attacks, finite holds, mutual exclusion and Lag FIFO. */
final class SlinkyAutoBlockGameTest {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static final int ID = -4861;
   private static final AtomicInteger starts = new AtomicInteger(), stops = new AtomicInteger(), attacks = new AtomicInteger();
   private static EntityOtherPlayerMP dummy;
   private static int checkpoint;

   static void phases() {
      Gale.BUS.listen(PacketEvent.Send.class, Priority.MONITOR, event -> {
         if (event.isCancelled() || dummy == null) return;
         if (event.is(C08PacketPlayerBlockPlacement.class)
               && ((C08PacketPlayerBlockPlacement)event.getPacket()).getPlacedBlockDirection() == 255) starts.incrementAndGet();
         if (event.is(C07PacketPlayerDigging.class)
               && ((C07PacketPlayerDigging)event.getPacket()).getStatus() == C07PacketPlayerDigging.Action.RELEASE_USE_ITEM) stops.incrementAndGet();
         if (event.is(C02PacketUseEntity.class)
               && ((C02PacketUseEntity)event.getPacket()).getAction() == C02PacketUseEntity.Action.ATTACK) attacks.incrementAndGet();
      }, "slinky-autoblock-test");
      DevTest.PHASES.add(new DevTest.Phase("Slinky AutoBlock integration", 138,
         SlinkyAutoBlockGameTest::enter, SlinkyAutoBlockGameTest::tick, SlinkyAutoBlockGameTest::exit));
   }

   private static AutoBlock block() { return Engine.getInstance().getModuleManager().autoBlock; }
   private static SlinkyBlockCycle cycle() { return (SlinkyBlockCycle)field("cycle"); }
   private static void enter() {
      for (gale.module.Module module : Gale.modules().all()) {
         if (!module.isAlwaysOn() && !module.getName().equals("Fixes")) module.setEnabled(false);
      }
      mc.displayGuiScreen(null); mc.inGameHasFocus = true;
      mc.thePlayer.rotationYaw = mc.thePlayer.rotationPitch = 0;
      mc.thePlayer.inventory.mainInventory[0] = new ItemStack(Items.diamond_sword);
      mc.thePlayer.inventory.mainInventory[1] = new ItemStack(Items.diamond_axe);
      mc.thePlayer.inventory.currentItem = SilentSlotManager.realHotbarSlot = 0;
      DevTest.server(player -> {
         player.mcServer.setDifficultyForAllWorlds(net.minecraft.world.EnumDifficulty.PEACEFUL);
         player.inventory.mainInventory[0] = new ItemStack(Items.diamond_sword);
         player.inventory.mainInventory[1] = new ItemStack(Items.diamond_axe);
      });
      dummy = new EntityOtherPlayerMP(mc.theWorld, new GameProfile(UUID.randomUUID(), "SlinkyDummy"));
      position(2.5);
      mc.theWorld.addEntityToWorld(ID, dummy);
      tabList().put(dummy.getUniqueID(), new NetworkPlayerInfo(dummy.getGameProfile()));
      starts.set(0); stops.set(0); attacks.set(0);
      ((gale.engine.settings.StringValue)field("mode")).setSelectedValue("Slinky");
      check("registered as independent AutoBlock", Gale.modules().get("AutoBlock") == block().getGaleModule());
      check("source defaults preserved", number("range") == 3.1 && number("maximumHoldTicks") == 5
         && number("maximumHurtTime") == 6 && number("lagChance") == 0 && bool("requireLeftMouse")
         && !bool("requireRightMouse") && !bool("requireDamage") && !bool("blockAgainImmediately"));
      Gale.modules().get("SmartBlock").setEnabled(true);
      block().setToggled(true);
      check("enabling AutoBlock disables competing SmartBlock", !Gale.modules().get("SmartBlock").isEnabled());
   }

   private static void tick(int tick) {
      mc.inGameHasFocus = true;
      if (tick == 10) check("default physical-left condition does not block automatically", starts.get() == 0 && !mc.thePlayer.isBlocking());
      if (tick == 12) setBool("requireLeftMouse", false);
      if (tick == 16) check("one start packet holds the sword without per-tick C08 spam", mc.thePlayer.isBlocking() && starts.get() == 1);
      if (tick == 20) check("maximum hold creates a real release window", !mc.thePlayer.isBlocking() && stops.get() >= 1);
      if (tick == 36) {
         check("target-driven cycles resume after cooldown without an enemy swing", starts.get() >= 3);
         check("AutoBlock never invents attack packets", attacks.get() == 0);
         EventClick event = new EventClick(ClickButtonType.LEFT, false, true, () -> attacks.addAndGet(10000), () -> {});
         event.addLeftClicks(2);
         int beforePackets = starts.get() + stops.get();
         // DevTest runs after the player clock advances; preparing the action may legitimately advance one tick.
         block().onClick(event);
         int preparedHold = cycle().getHeldTicks();
         if (!event.areAttackActionsSuppressed()) {
            event.getLeftClickAction().run(); event.getLeftClickAction().run();
         }
         block().onClick(event);
         check("blocked multi-click callbacks do not release attack and reblock", event.areAttackActionsSuppressed() && attacks.get() == 0
            && starts.get() + stops.get() == beforePackets && cycle().getHeldTicks() == preparedHold);
      }
      if (tick == 40) mc.displayGuiScreen(new GuiChat());
      if (tick == 42) check("GUI watchdog releases owned sword use", !mc.thePlayer.isBlocking() && !cycle().isBlocking());
      if (tick == 43) mc.displayGuiScreen(null);
      if (tick == 48) mc.thePlayer.inventory.currentItem = SilentSlotManager.realHotbarSlot = 1;
      if (tick == 50) check("switching to an axe clears automatic blocking", !cycle().isBlocking() && !mc.thePlayer.isBlocking());
      if (tick == 51) mc.thePlayer.inventory.currentItem = SilentSlotManager.realHotbarSlot = 0;
      if (tick == 57) { position(10); checkpoint = starts.get(); }
      if (tick == 65) check("out-of-range target cannot start another hold", !mc.thePlayer.isBlocking() && starts.get() == checkpoint);
      if (tick == 66) position(2.5);
      if (tick == 74) check("an in-range target can recover the cycle", starts.get() > checkpoint);
      if (tick == 76) setBool("requireDamage", true);
      if (tick == 80) check("require-damage condition suppresses unhurt blocking", !cycle().isBlocking());
      if (tick == 81) mc.thePlayer.hurtTime = 6;
      if (tick == 83) check("qualifying hurt time permits blocking", cycle().isBlocking() && mc.thePlayer.isBlocking());
      if (tick == 88) mc.thePlayer.hurtTime = 0;
      if (tick == 91) Gale.modules().get("SmartBlock").setEnabled(true);
      if (tick == 92) check("enabling SmartBlock disables AutoBlock in the other direction", !block().isToggled() && Gale.modules().get("SmartBlock").isEnabled());
      if (tick == 93) { setBool("requireDamage", false); block().setToggled(true); }
      if (tick == 95) {
         Engine.getInstance().getModuleManager().killAura.blockMode.setSelectedValue("Constant");
         Engine.getInstance().getModuleManager().killAura.setToggled(true);
      }
      if (tick == 97) check("KillAura's own block mode retains ownership", !cycle().isBlocking() && block().getDebugStatus().contains("KillAura AutoBlock"));
      if (tick == 98) {
         Engine.getInstance().getModuleManager().killAura.setToggled(false);
         Engine.getInstance().getModuleManager().killAura.blockMode.setSelectedValue("None");
         if (mc.thePlayer.isUsingItem()) mc.playerController.onStoppedUsingItem(mc.thePlayer);
      }
      if (tick == 104) {
         block().setToggled(false); setNumber("maximumHoldTicks", 2); setNumber("lagDurationTicks", 3);
         setNumber("lagChance", 100); block().setToggled(true);
      }
      if (tick == 108) {
         AutoBlockPacketBuffer buffer = (AutoBlockPacketBuffer)field("packets");
         check("optional Lag holds real outgoing packets after release", buffer != null && buffer.isHolding() && buffer.size() > 0);
      }
      if (tick == 112) {
         AutoBlockPacketBuffer buffer = (AutoBlockPacketBuffer)field("packets");
         check("optional Lag flushes at its finite tick boundary", buffer != null && !buffer.isHolding() && buffer.size() == 0);
      }
      if (tick == 118) block().setToggled(false);
      if (tick == 120) check("disable removes its own network handler", mc.getNetHandler().getNetworkManager().channel()
         .pipeline().get("gale_slinky_autoblock") == null);
      if (tick == 123) {
         position(10); setNumber("lagChance", 0); setBool("requireLeftMouse", true);
         setBool("fakeBlockAnimation", true); block().setToggled(true);
      }
      if (tick == 127) check("fake animation still respects physical input conditions", !mc.thePlayer.isUsingItem() && mc.thePlayer.getItemInUseCount() == 0);
      if (tick == 128) { checkpoint = starts.get(); setBool("requireLeftMouse", false); }
      if (tick == 130) check("fake animation does not send a real out-of-range block", !mc.thePlayer.isUsingItem()
         && mc.thePlayer.getItemInUseCount() > 0 && starts.get() == checkpoint);
      if (tick == 132) block().setToggled(false);
      if (tick == 134) check("disable removes the fake item-use counter", mc.thePlayer.getItemInUseCount() == 0);
   }

   private static void position(double distance) { dummy.setPositionAndRotation(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ + distance, 180, 0); }
   private static Object field(String name) {
      try { Field field = AutoBlock.class.getDeclaredField(name); field.setAccessible(true); return field.get(block()); }
      catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
   }
   private static double number(String name) { return ((DoubleValue)field(name)).getValue(); }
   private static boolean bool(String name) { return ((BooleanValue)field(name)).getValue(); }
   private static void setNumber(String name, double value) { ((DoubleValue)field(name)).setValue(value); }
   private static void setBool(String name, boolean value) { ((BooleanValue)field(name)).setValue(value); }
   private static void check(String message, boolean passed) { DevTest.check(message, passed,
      block().getDebugStatus() + " | C08=" + starts.get() + " C07=" + stops.get() + " attacks=" + attacks.get()); }
   @SuppressWarnings("unchecked") private static Map<UUID, NetworkPlayerInfo> tabList() {
      try { Field field = net.minecraft.client.network.NetHandlerPlayClient.class.getDeclaredField("playerInfoMap"); field.setAccessible(true);
         return (Map<UUID, NetworkPlayerInfo>)field.get(mc.getNetHandler()); }
      catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
   }
   private static void exit() {
      block().setToggled(false); Gale.modules().get("SmartBlock").setEnabled(false);
      setNumber("maximumHoldTicks", 5); setNumber("lagDurationTicks", 2); setNumber("lagChance", 0);
      setBool("requireLeftMouse", true); setBool("requireDamage", false); setBool("fakeBlockAnimation", false);
      Engine.getInstance().getModuleManager().killAura.setToggled(false);
      tabList().remove(dummy.getUniqueID()); mc.theWorld.removeEntityFromWorld(ID); dummy = null;
   }
}

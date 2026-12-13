package gale.devtest;

import com.mojang.authlib.GameProfile;
import gale.Gale;
import gale.core.NetHook;
import gale.engine.Engine;
import gale.engine.hook.EngineHooks;
import gale.engine.modules.combat.AutoBlock;
import gale.engine.modules.combat.SmartBlock;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.DoubleValue;
import gale.engine.settings.StringValue;
import gale.engine.utils.combat.BlockHitCounter;
import gale.engine.utils.network.AutoBlockPacketBuffer;
import gale.engine.utils.player.SilentSlotManager;
import gale.event.Priority;
import gale.event.impl.PacketEvent;
import gale.event.impl.Render2DEvent;
import gale.event.impl.TickEvent;
import gale.module.Module;
import gale.module.impl.render.BlockDebug;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.*;
import net.minecraft.network.play.server.S0BPacketAnimation;
import net.minecraft.util.ScreenShotHelper;

/** Actual game hooks and renderer; Ping settings are synthetic, wire/damage delays are covered headlessly. */
final class BlockingIntegrationGameTest {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static final AtomicInteger starts = new AtomicInteger(), stops = new AtomicInteger(), attacks = new AtomicInteger();
   private static EntityOtherPlayerMP dummy;
   private static NetworkPlayerInfo self;
   private static String mode;
   private static int ping, tick, usingTicks, openTicks, renderFrames;
   private static boolean sawQueue, captured, active, episodePhase;
   private static volatile boolean conservativePhase;
   private static final java.util.List<Integer> conservativeStarts = new java.util.concurrent.CopyOnWriteArrayList<>();
   private static int quietStarts;
   private static final int ID = -4981;
   private static AutoBlock ab() { return Engine.getInstance().getModuleManager().autoBlock; }
   private static SmartBlock lag() { return Engine.getInstance().getModuleManager().lagBlock; }

   static void phases() {
      Gale.BUS.listen(PacketEvent.Send.class, Priority.MONITOR, e -> {
         if (!active || e.isCancelled()) return;
         if (e.is(C08PacketPlayerBlockPlacement.class) && ((C08PacketPlayerBlockPlacement)e.getPacket()).getPlacedBlockDirection() == 255) {
            starts.incrementAndGet();
            if (conservativePhase) conservativeStarts.add(mc.thePlayer.ticksExisted);
         }
         if (e.is(C07PacketPlayerDigging.class) && ((C07PacketPlayerDigging)e.getPacket()).getStatus() == C07PacketPlayerDigging.Action.RELEASE_USE_ITEM) stops.incrementAndGet();
         if (e.is(C02PacketUseEntity.class) && ((C02PacketUseEntity)e.getPacket()).getAction() == C02PacketUseEntity.Action.ATTACK) attacks.incrementAndGet();
      }, "blocking-integration");
      Gale.BUS.listen(TickEvent.Pre.class, Priority.MONITOR, e -> {
         if (!active || mc.thePlayer == null) return;
         mc.inGameHasFocus = true;
         mc.gameSettings.pauseOnLostFocus = false;
         ping(ping);
         mc.thePlayer.rotationYaw = mc.thePlayer.rotationPitch = 0;
         KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), tick < (episodePhase ? 96 : 42));
         if (tick < (episodePhase ? 96 : 42) && tick % 2 == 0) KeyBinding.onTick(mc.gameSettings.keyBindAttack.getKeyCode());
      }, "blocking-integration");
      Gale.BUS.listen(Render2DEvent.class, Priority.MONITOR, e -> {
         if (!active || !Gale.modules().get("BlockDebug").isEnabled()) return;
         renderFrames++;
         if (!captured && tick >= 25 && tick <= 35) {
            captured = true;
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, "block-debug-" + (conservativePhase ? "conservative-" : episodePhase ? "restart-" : "") + mode + "-" + ping + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
         }
      }, "blocking-integration");
      for (String m : new String[]{"Adaptive", "Slinky", "Lag"}) for (int p : new int[]{0, 300}) {
         DevTest.PHASES.add(new DevTest.Phase("Block integration " + m + " ping " + p, 80,
            () -> enter(m, p), BlockingIntegrationGameTest::tick, BlockingIntegrationGameTest::exit));
      }
      for (int p : new int[]{0, 70, 300}) {
         DevTest.PHASES.add(new DevTest.Phase("Conservative LagBlock ping " + p, 80,
            () -> enter("Lag", p, true), BlockingIntegrationGameTest::conservativeTick, BlockingIntegrationGameTest::exit));
      }
         for (String m : new String[]{"Adaptive", "Lag"}) {
         DevTest.PHASES.add(new DevTest.Phase("Restart integration " + m, 106,
            () -> { enter(m, 300); episodePhase = true; }, BlockingIntegrationGameTest::episodeTick, BlockingIntegrationGameTest::exit));
      }
   }

   private static void enter(String m, int p) {
      enter(m, p, false);
   }
   private static void enter(String m, int p, boolean safe) {
      for (Module module : Gale.modules().all()) if (!module.isAlwaysOn()) module.setEnabled(false);
      episodePhase = false;
      conservativePhase = safe; conservativeStarts.clear();
      mode = m; ping = p; tick = usingTicks = openTicks = renderFrames = 0;
      sawQueue = captured = false; starts.set(0); stops.set(0); attacks.set(0);
      mc.displayGuiScreen(null); mc.inGameHasFocus = true; mc.gameSettings.pauseOnLostFocus = false;
      mc.thePlayer.inventory.mainInventory[0] = new ItemStack(Items.diamond_sword);
      mc.thePlayer.inventory.mainInventory[1] = new ItemStack(Items.diamond_axe);
      mc.thePlayer.inventory.currentItem = SilentSlotManager.realHotbarSlot = 0;
      self = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID()); ping(p);
      dummy = new EntityOtherPlayerMP(mc.theWorld, new GameProfile(UUID.randomUUID(), "BlockDummy"));
      dummy.setCurrentItemOrArmor(0, new ItemStack(Items.diamond_sword));
      dummy.setPositionAndRotation(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ + 2.5, 180, 0);
      dummy.rotationYawHead = dummy.prevRotationYawHead = dummy.prevRotationYaw = 180;
      mc.theWorld.addEntityToWorld(ID, dummy); tab().put(dummy.getUniqueID(), new NetworkPlayerInfo(dummy.getGameProfile()));
      Gale.modules().get("BlockDebug").setEnabled(true);
      if (m.equals("Lag")) {
         ((StringValue)field(lag(), "mode")).setSelectedValue("Lag");
         ((BooleanValue)field(lag(), "conservative")).setValue(safe);
         ((BooleanValue)field(lag(), "requireLeftMouse")).setValue(false);
         lag().setToggled(true);
      } else {
         ((StringValue)field(ab(), "mode")).setSelectedValue(m);
         ((BooleanValue)field(ab(), "requireLeftMouse")).setValue(false);
         ((DoubleValue)field(ab(), "lagChance")).setValue(m.equals("Slinky") ? 100 : 0);
         ab().setToggled(true);
      }
      active = true;
      check("debug selects active module", BlockDebug.getStatusLine().contains(m.equals("Lag") ? "LagBlock" : "AutoBlock"));
   }

   private static void tick(int t) {
      tick = t;
      if (t >= 8 && t < 42 && t % 4 == 0 || t == 50 || t == 54) NetHook.deliver(new S0BPacketAnimation(dummy, 0));
      if (t < 42) {
         if (mc.thePlayer.isBlocking()) usingTicks++; else openTicks++;
         AutoBlockPacketBuffer buffer = buffer();
         sawQueue |= buffer != null && buffer.isHolding() && buffer.size() > 0;
      }
      if (!mode.equals("Slinky") && (t == 12 || !conservativePhase && (t == 24 || t == 36)))
         NetHook.deliver(new net.minecraft.network.play.server.S19PacketEntityStatus(mc.thePlayer, (byte)2));
      if (t == 2 && !mode.equals("Slinky")) check("new close threat receives brief prevention", starts.get() > 0);
      if (t == 7 && !mode.equals("Slinky")) check("idle proximity does not repeatedly restart prevention", !mc.thePlayer.isBlocking() && starts.get() <= 1);
      if (t == 20) {
         int before = BlockHitCounter.getTaken(); EngineHooks.onHurtStatus(mc.thePlayer);
         check("local animation hook cannot fabricate a counted melee hit", BlockHitCounter.getTaken() == before);
      }
      if (t == 30) {
         String before = phaseSnapshot();
         Gale.modules().get("BlockDebug").setEnabled(false); Gale.modules().get("BlockDebug").setEnabled(true);
         check("debug toggle resets both readings", BlockHitCounter.getTaken() == 0 && BlockHitCounter.getEstimatedTaken() == 0);
         check("debug toggle does not change block phase", before.equals(phaseSnapshot()));
      }
      if (t == 42) {
         check("actual sword start and release packets", starts.get() > 0 && stops.get() > 0);
         check("both block and release ticks occur", usingTicks > 0 && openTicks > 0);
         check("fresh clicks reach actual attack packets", attacks.get() > 0);
         check("render module drew without listener errors", renderFrames > 0 && captured);
         if (!mode.equals("Adaptive") && !conservativePhase) check("live optional Lag queues outgoing packets", sawQueue);
         if (!mode.equals("Slinky")) check(conservativePhase ? "hurt status does not train a damage rhythm" : "real received swing/hurt hooks establish a rhythm", status().contains(conservativePhase ? "conservative" : mode.equals("Lag") ? "rhythm 1/1" : "learned 1"));
      }
      if (t == 45) mc.displayGuiScreen(new GuiChat());
      if (t == 47) check("GUI releases own sword and queue", !mc.thePlayer.isBlocking() && (buffer() == null || !buffer().isHolding()));
      if (t == 48) { mc.displayGuiScreen(null); mc.inGameHasFocus = true; }
      if (t == 60) mc.thePlayer.inventory.currentItem = SilentSlotManager.realHotbarSlot = 1;
      if (t == 63) check("axe cannot continue automatic block", !mc.thePlayer.isBlocking() && (buffer() == null || !buffer().isHolding()));
      if (t == 64) mc.thePlayer.inventory.currentItem = SilentSlotManager.realHotbarSlot = 0;
      if (t == 68) { ab().setToggled(false); lag().setToggled(false); }
      if (t == 70) check("disable removes both owned handlers", !mc.thePlayer.isBlocking()
         && mc.getNetHandler().getNetworkManager().channel().pipeline().get("gale_lagblock") == null
         && mc.getNetHandler().getNetworkManager().channel().pipeline().get("gale_slinky_autoblock") == null);
      if (t == 72) {
         ab().setToggled(true); lag().setToggled(true);
         check("LagBlock owns input after enabling", lag().isToggled() && !ab().isToggled());
         ab().setToggled(true);
         check("AutoBlock owns input after enabling", ab().isToggled() && !lag().isToggled());
         ab().setToggled(false);
      }
   }
   private static void conservativeTick(int t) {
      tick(t);
      if (t == 15) check("hurt yields the sword and its queue", !mc.thePlayer.isBlocking() && (buffer() == null || !buffer().isHolding()));
      if (t == 20) NetHook.deliver(new net.minecraft.network.play.server.S12PacketEntityVelocity(mc.thePlayer));
      if (t == 22) check("incoming velocity yields without restarting", !mc.thePlayer.isBlocking() && status().contains("retreat"));
      if (t == 32) NetHook.OUT.start(null);
      if (t == 34) check("foreign outbound hold prevents automatic block", !mc.thePlayer.isBlocking() && (buffer() == null || !buffer().isHolding()));
      if (t == 36) NetHook.OUT.stop();
      if (t == 42) {
         boolean spaced = true;
         for (int i = 1; i < conservativeStarts.size(); i++) spaced &= conservativeStarts.get(i) - conservativeStarts.get(i - 1) >= 10;
         check("actual outgoing block starts respect ten-tick spacing", conservativeStarts.size() >= 2 && spaced);
         check("combat resumes after retreat without retoggling", starts.get() >= 2 && attacks.get() > 0);
      }
      if (t == 50) ((BooleanValue)field(lag(), "conservative")).setValue(false);
      if (t == 51) ((BooleanValue)field(lag(), "conservative")).setValue(true);
      if (t == 53) check("switching to conservative preserves its retreat through queue creation", !mc.thePlayer.isBlocking() && status().contains("retreat") && (buffer() == null || !buffer().isHolding()));
   }
   private static void episodeTick(int t) {
      tick = t;
      if (t <= 54 && t % 24 <= 6 && t % 2 == 0) NetHook.deliver(new S0BPacketAnimation(dummy, 0));
      if (t == 62) quietStarts = starts.get();
      if (t == 65) {
         check("paused rhythm predicts one restart before another swing", status().contains(mode.equals("Lag") ? "restart" : "restarts 1"));
         check("actual input pipeline starts a sword block for the restart", starts.get() > quietStarts);
      }
      if (t == 88) {
         check("missed restart releases the sword and own queue", !mc.thePlayer.isBlocking() && (buffer() == null || !buffer().isHolding()));
         quietStarts = starts.get();
      }
      if (t == 94) {
         check("a missed restart does not schedule repeated new holds", starts.get() == quietStarts);
         NetHook.deliver(new S0BPacketAnimation(dummy, 0));
      }
      if (t == 99) check("a fresh real swing can recover after a missed prediction", starts.get() > quietStarts);
   }

   private static String status() { return mode.equals("Lag") ? lag().getDebugStatus() : ab().getDebugStatus(); }
   private static String phaseSnapshot() {
      Object cycle = mode.equals("Lag") ? field(lag(), "lagCycle") : field(ab(), mode.equals("Adaptive") ? "adaptive" : "cycle");
      return cycle.toString() + ":" + mc.thePlayer.isBlocking() + ":" + starts.get() + ":" + stops.get();
   }
   private static AutoBlockPacketBuffer buffer() { return (AutoBlockPacketBuffer)field(mode.equals("Lag") ? lag() : ab(), mode.equals("Lag") ? "lagPackets" : "packets"); }
   private static Object field(Object object, String name) {
      try { Field f = object.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(object); }
      catch (Exception e) { throw new IllegalStateException(e); }
   }
   private static void ping(int value) {
      if (self == null) return;
      try { Field f = NetworkPlayerInfo.class.getDeclaredField("responseTime"); f.setAccessible(true); f.setInt(self, value); }
      catch (Exception e) { throw new IllegalStateException(e); }
   }
   @SuppressWarnings("unchecked") private static Map<UUID,NetworkPlayerInfo> tab() {
      try { Field f = net.minecraft.client.network.NetHandlerPlayClient.class.getDeclaredField("playerInfoMap"); f.setAccessible(true); return (Map<UUID,NetworkPlayerInfo>)f.get(mc.getNetHandler()); }
      catch (Exception e) { throw new IllegalStateException(e); }
   }
   private static void exit() {
      active = false; ab().setToggled(false); lag().setToggled(false); Gale.modules().get("BlockDebug").setEnabled(false);
      KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), false);
      if (dummy != null) { tab().remove(dummy.getUniqueID()); mc.theWorld.removeEntityFromWorld(ID); dummy = null; }
   }
   private static void check(String what, boolean ok) { DevTest.check(mode + " @" + ping + "ms " + what, ok, status()); }
}

package gale.devtest;

import com.mojang.authlib.GameProfile;
import gale.Gale;
import gale.engine.Engine;
import gale.engine.events.ClickButtonType;
import gale.engine.events.EventClick;
import gale.engine.modules.combat.KillAura;
import gale.engine.settings.TargetSelectionSettings;
import gale.engine.settings.options.EntityTargetFilterOption;
import gale.event.Priority;
import gale.event.impl.PacketEvent;
import gale.util.Friends;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.util.MovingObjectPosition;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/** Regression for enabling teammate targeting without restarting KillAura. Dummy attacks stay in a local test world. */
final class KillAuraFilterTest {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static final int ID = -4651;
   private static final AtomicInteger attacks = new AtomicInteger();
   private static EntityOtherPlayerMP dummy;
   private static int checkpoint;

   static void phases() {
      Gale.BUS.listen(PacketEvent.Send.class, Priority.MONITOR, event -> {
         if (event.isCancelled() || dummy == null || !event.is(C02PacketUseEntity.class)) return;
         C02PacketUseEntity packet = event.as(C02PacketUseEntity.class);
         if (packet.getAction() == C02PacketUseEntity.Action.ATTACK
               && packet.getEntityFromWorld(mc.theWorld) == dummy) attacks.incrementAndGet();
      }, "killaura-filter-test");
      DevTest.PHASES.add(new DevTest.Phase("KillAura live teammate/friend filter", 235,
         KillAuraFilterTest::enter, KillAuraFilterTest::tick, KillAuraFilterTest::exit));
   }

   private static KillAura aura() { return Engine.getInstance().getModuleManager().killAura; }
   private static void enter() {
      for (gale.module.Module module : Gale.modules().all()) {
         if (!module.isAlwaysOn() && !module.getName().equals("Fixes")) module.setEnabled(false);
      }
      mc.inGameHasFocus = true;
      mc.thePlayer.rotationYaw = 0;
      mc.thePlayer.rotationPitch = 0;
      mc.thePlayer.inventory.mainInventory[0] = new ItemStack(Items.diamond_sword);
      mc.thePlayer.inventory.currentItem = gale.engine.utils.player.SilentSlotManager.realHotbarSlot = 0;
      dummy = new EntityOtherPlayerMP(mc.theWorld, new GameProfile(UUID.randomUUID(), "FilterDummy"));
      dummy.setPositionAndRotation(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ + 2.3, 180, 0);
      dummy.rotationYawHead = dummy.prevRotationYawHead = 180;
      dummy.setCurrentItemOrArmor(0, new ItemStack(Items.diamond_sword));
      mc.theWorld.addEntityToWorld(ID, dummy);
      tabList().put(dummy.getUniqueID(), new NetworkPlayerInfo(dummy.getGameProfile()));
      ScorePlayerTeam team = mc.theWorld.getScoreboard().createTeam("ka_filter");
      team.setAllowFriendlyFire(true);
      mc.theWorld.getScoreboard().addPlayerToTeam(mc.thePlayer.getName(), team.getRegisteredName());
      mc.theWorld.getScoreboard().addPlayerToTeam(dummy.getName(), team.getRegisteredName());
      Friends.remove(dummy.getName());
      option("Player").setSelected(true);
      option("Teammate").setSelected(false);
      option("Friend").setSelected(false);
      attacks.set(0);
      aura().getGaleModule().setEnabled(true);
      check("dummy is recognized as a teammate", gale.util.TeamUtil.isTeammate(dummy));
      DevTest.line("  user click mode=" + aura().clickMode.getSelectedValue() + ", block mode=" + aura().blockMode.getSelectedValue());
   }

   private static void tick(int tick) {
      mc.inGameHasFocus = true;
      if (tick == 18) check("teammate targeting off sends no attack", attacks.get() == 0);
      if (tick == 20) option("Teammate").setSelected(true);
      if (tick == 75) { check("enabling teammates keeps attacking beyond the first hit", attacks.get() >= 10); checkpoint = attacks.get(); }
      if (tick == 76) option("Teammate").setSelected(false);
      if (tick == 80) checkpoint = attacks.get();
      if (tick == 95) check("disabling teammates stops further attacks", attacks.get() == checkpoint);
      if (tick == 96) { option("Teammate").setSelected(true); checkpoint = attacks.get(); }
      if (tick == 145) check("re-enabling teammates resumes sustained attacks without toggling KillAura", attacks.get() - checkpoint >= 10);
      if (tick == 146) {
         option("Teammate").setSelected(false);
         int before = attacks.get();
         MovingObjectPosition saved = mc.objectMouseOver;
         try {
            mc.objectMouseOver = new MovingObjectPosition(dummy, dummy.getPositionEyes(1.0F));
            EventClick click = new EventClick(ClickButtonType.LEFT, false, false, () -> {}, () -> {});
            aura().dispatchAttackClick(click, false);
            click.getLeftClickAction().run();
            check("a queued extra first hit cannot bypass the updated teammate filter", attacks.get() == before);
         } finally { mc.objectMouseOver = saved; }
      }
      if (tick == 150) { option("Teammate").setSelected(true); Friends.add(dummy.getName()); }
      if (tick == 155) checkpoint = attacks.get();
      if (tick == 168) check("friend filter remains effective", attacks.get() == checkpoint);
      if (tick == 169) { option("Friend").setSelected(true); checkpoint = attacks.get(); }
      if (tick == 210) check("explicitly allowing a friend also permits sustained attacks", attacks.get() - checkpoint >= 10);
      if (tick == 212) { option("Teammate").setSelected(false); Friends.remove(dummy.getName()); mc.theWorld.getScoreboard().removePlayerFromTeams(dummy.getName()); checkpoint = attacks.get(); }
      if (tick == 232) check("ordinary enemies still receive attacks with teammate targeting off", attacks.get() - checkpoint >= 5);
   }

   private static void check(String message, boolean passed) {
      DevTest.check(message, passed, "attacks=" + attacks.get() + ", " + aura().getDebugStatus());
   }
   private static EntityTargetFilterOption option(String name) {
      try {
         Field field = KillAura.class.getDeclaredField("targetSelection"); field.setAccessible(true);
         for (EntityTargetFilterOption option : ((TargetSelectionSettings)field.get(aura())).getTargetFilter().getOptions())
            if (option.getName().equals(name)) return option;
      } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
      throw new IllegalArgumentException(name);
   }
   @SuppressWarnings("unchecked") private static Map<UUID, NetworkPlayerInfo> tabList() {
      try {
         Field field = net.minecraft.client.network.NetHandlerPlayClient.class.getDeclaredField("playerInfoMap"); field.setAccessible(true);
         return (Map<UUID, NetworkPlayerInfo>)field.get(mc.getNetHandler());
      } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
   }
   private static void exit() {
      aura().getGaleModule().setEnabled(false);
      Friends.remove(dummy.getName());
      tabList().remove(dummy.getUniqueID()); mc.theWorld.removeEntityFromWorld(ID);
      mc.theWorld.getScoreboard().removePlayerFromTeams(mc.thePlayer.getName());
      ScorePlayerTeam team = mc.theWorld.getScoreboard().getTeam("ka_filter");
      if (team != null) mc.theWorld.getScoreboard().removeTeam(team);
   }
}

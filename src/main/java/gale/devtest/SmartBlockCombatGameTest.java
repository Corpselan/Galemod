package gale.devtest;

import com.mojang.authlib.GameProfile;
import gale.Gale;
import gale.engine.Engine;
import gale.engine.utils.player.SilentSlotManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S0BPacketAnimation;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.util.BlockPos;
import java.util.Map;
import java.util.UUID;
import java.util.LinkedHashMap;
import net.minecraft.block.state.IBlockState;

/** Real click/packet hooks: no nearby-idle blocking, bounded sessions, line of sight and multi-attacker ownership. */
final class SmartBlockCombatGameTest {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static EntityOtherPlayerMP first, second;
   private static final int FIRST = -4521, SECOND = -4522;
   private static int continuousTicks, missingTicks, lastTailTick;
   private static final Map<BlockPos, IBlockState> changed = new LinkedHashMap<>();

   static void phases() {
      DevTest.PHASES.add(new DevTest.Phase("Engine SmartBlock combat windows", 145,
         SmartBlockCombatGameTest::enter, SmartBlockCombatGameTest::tick, SmartBlockCombatGameTest::exit));
   }

   private static void enter() {
      continuousTicks = missingTicks = lastTailTick = 0;
      changed.clear();
      for (gale.module.Module module : Gale.modules().all()) {
         if (!module.isAlwaysOn() && !module.getName().equals("Fixes")) module.setEnabled(false);
      }
      mc.displayGuiScreen(null);
      mc.inGameHasFocus = true;
      mc.thePlayer.inventory.mainInventory[0] = new ItemStack(Items.diamond_sword);
      mc.thePlayer.inventory.mainInventory[1] = new ItemStack(Items.iron_sword);
      mc.thePlayer.inventory.currentItem = SilentSlotManager.realHotbarSlot = 0;
      DevTest.server(p -> {
         p.mcServer.setDifficultyForAllWorlds(net.minecraft.world.EnumDifficulty.PEACEFUL);
         for (Entity entity : new java.util.ArrayList<>(p.worldObj.loadedEntityList)) {
            if (entity != p && entity instanceof EntityLivingBase && entity.getDistanceSqToEntity(p) < 64) entity.setDead();
         }
         p.inventory.mainInventory[0] = new ItemStack(Items.diamond_sword);
         p.inventory.mainInventory[1] = new ItemStack(Items.iron_sword);
      });
      ((gale.module.setting.ModeSetting)Gale.modules().get("SmartBlock").getSetting("Mode")).set("Hold");
      Gale.modules().get("SmartBlock").setEnabled(true);
   }

   private static void tick(int tick) {
      mc.inGameHasFocus = true;
      if (tick == 5) {
         first = spawn(FIRST, "GuardA", 0, 2.5, 180);
         second = spawn(SECOND, "GuardB", 2.5, 0, 90);
      }
      if (tick == 12) check("nearby enemies looking at us do not start Hold", !blocking());
      if (tick == 13) { face(first, 0, 0); swing(first, 0); }
      if (tick == 17) check("swings aimed away from us do not start a session", !blocking());
      if (tick == 18) { face(first, 180, 90); swing(first, 0); }
      if (tick == 21) check("a downward mining swing does not start a session", !blocking());
      if (tick == 22) { face(first, 180, 0); swing(first, 1); }
      if (tick == 24) check("other animation types are not attack signals", !blocking());
      if (tick == 25) swing(first, 0);
      if (tick == 27) check("an incoming qualified swing starts real sword use", blocking());
      if (tick == 28) face(first, 0, 0);
      if (tick == 30) check("turning away releases the active block promptly", !blocking());
      if (tick == 31) face(first, 180, 0);
      if (tick == 33) check("turning back without a fresh swing cannot resurrect the block", !blocking());
      if (tick == 34) new S19PacketEntityStatus(mc.thePlayer, (byte)2).processPacket(mc.getNetHandler());
      if (tick == 37) check("our own hurt status alone does not start blocking", !blocking());
      if (tick == 38 || tick == 42 || tick == 46 || tick == 50 || tick == 54) swing(first, 0);
      if (tick >= 40 && tick <= 56) { continuousTicks++; if (!blocking()) missingTicks++; }
      if (tick >= 55 && tick <= 64 && blocking()) lastTailTick = tick;
      if (tick == 64) {
         check("continuous enemy swings keep the guard without forced gaps", continuousTicks >= 15 && missingTicks == 0);
         check("stopping swings expires the learned session", !blocking());
         DevTest.line("  SmartBlock fast-attacker stop tail: " + Math.max(0, lastTailTick - 54) + " ticks; missing guard " + missingTicks + "/" + continuousTicks);
      }
      if (tick == 66) swing(second, 0);
      if (tick == 67) swing(first, 0);
      if (tick == 68) face(first, 0, 0);
      if (tick == 70) check("another attacker keeps the guard when one turns away", blocking());
      if (tick == 72) face(second, -90, 0);
      if (tick == 74) check("all attackers turning away releases the guard", !blocking());
      if (tick == 75) {
         face(first, 180, 0);
         BlockPos base = new BlockPos(mc.thePlayer).south();
         set(base, Blocks.stone.getDefaultState()); set(base.up(), Blocks.stone.getDefaultState());
      }
      if (tick == 76) swing(first, 0);
      if (tick == 78) check("a swing through a wall is rejected", !blocking());
      if (tick == 79) restoreBlocks();
      if (tick == 80) second.setPosition(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ + 1.2);
      if (tick == 81) swing(first, 0);
      if (tick == 84) check("another living target intercepting the enemy ray prevents false blocking", !blocking());
      if (tick == 85) second.setPosition(mc.thePlayer.posX + 2.5, mc.thePlayer.posY, mc.thePlayer.posZ);
      if (tick == 90) swing(first, 0);
      if (tick == 92) { check("a fresh attack starts a new session after expiry", blocking()); mc.displayGuiScreen(new GuiChat()); }
      if (tick == 94) check("opening chat releases automatic sword blocking", !blocking());
      if (tick == 95) mc.displayGuiScreen(null);
      if (tick == 98) check("closing chat without a new swing does not re-arm a stale session", !blocking());
      if (tick == 101) swing(first, 0);
      if (tick == 103) mc.thePlayer.inventory.currentItem = SilentSlotManager.realHotbarSlot = 1;
      if (tick == 106) check("switching swords during combat restores sword use", blocking());
      if (tick == 123) check("an isolated swing cannot leave Hold running forever", !blocking());
   }

   private static boolean blocking() { return mc.thePlayer.isBlocking(); }
   private static void check(String message, boolean result) {
      DevTest.check(message, result, Engine.getInstance().getModuleManager().smartBlock.getDebugStatus());
   }
   private static void face(EntityOtherPlayerMP player, float yaw, float pitch) {
      player.rotationYaw = player.prevRotationYaw = player.rotationYawHead = player.prevRotationYawHead = yaw;
      player.rotationPitch = player.prevRotationPitch = pitch;
   }
   private static EntityOtherPlayerMP spawn(int id, String name, double dx, double dz, float yaw) {
      EntityOtherPlayerMP player = new EntityOtherPlayerMP(mc.theWorld, new GameProfile(UUID.randomUUID(), name));
      player.setPosition(mc.thePlayer.posX + dx, mc.thePlayer.posY, mc.thePlayer.posZ + dz);
      face(player, yaw, 0);
      player.setCurrentItemOrArmor(0, new ItemStack(Items.diamond_sword));
      mc.theWorld.addEntityToWorld(id, player);
      tabList().put(player.getUniqueID(), new NetworkPlayerInfo(player.getGameProfile()));
      return player;
   }
   @SuppressWarnings("unchecked")
   private static Map<UUID, NetworkPlayerInfo> tabList() {
      try {
         java.lang.reflect.Field field = net.minecraft.client.network.NetHandlerPlayClient.class.getDeclaredField("playerInfoMap");
         field.setAccessible(true);
         return (Map<UUID, NetworkPlayerInfo>)field.get(mc.getNetHandler());
      } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
   }
   private static void swing(EntityOtherPlayerMP player, int type) {
      new S0BPacketAnimation(player, type).processPacket(mc.getNetHandler());
   }
   private static void set(BlockPos pos, IBlockState state) {
      if (!changed.containsKey(pos)) changed.put(pos, mc.theWorld.getBlockState(pos));
      mc.theWorld.setBlockState(pos, state, 2);
   }
   private static void restoreBlocks() {
      for (Map.Entry<BlockPos, IBlockState> entry : changed.entrySet()) mc.theWorld.setBlockState(entry.getKey(), entry.getValue(), 2);
      changed.clear();
   }
   private static void exit() {
      Gale.modules().get("SmartBlock").setEnabled(false);
      mc.displayGuiScreen(null);
      restoreBlocks();
      for (EntityOtherPlayerMP player : new EntityOtherPlayerMP[]{first, second}) if (player != null) {
         tabList().remove(player.getUniqueID()); mc.theWorld.removeEntityFromWorld(player.getEntityId());
      }
   }
}

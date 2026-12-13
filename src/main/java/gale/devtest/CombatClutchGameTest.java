package gale.devtest;

import gale.engine.Engine;
import gale.engine.events.ClickButtonType;
import gale.engine.events.EventClick;
import gale.engine.modules.world.Clutch;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;

/** World raycasts and click arbitration, with all temporary state restored within one game tick. */
final class CombatClutchGameTest {
   private static final Minecraft mc = Minecraft.getMinecraft();

   static void phases() {
      DevTest.PHASES.add(new DevTest.Phase("Engine Clutch placement regression", 3,
         () -> {}, tick -> {}, CombatClutchGameTest::checkWorld));
      if (Boolean.getBoolean("gale.combatclutchfocused")) {
         DevTest.PHASES.removeIf(p -> !p.name.equals("Engine modules and mixins")
            && !p.name.equals("Engine SmartBlock blocks a swing")
            && !p.name.equals("Engine SmartBlock combat windows")
            && !p.name.startsWith("Engine block rate:")
            && !p.name.equals("Engine Clutch placement regression"));
      }
   }

   private static Object field(Object owner, String name) throws Exception {
      Field f = owner.getClass().getDeclaredField(name);
      f.setAccessible(true);
      return f.get(owner);
   }

   private static void check(String message, boolean result) {
      DevTest.check(message, result, "Clutch world regression");
   }

   private static void checkWorld() {
      Clutch clutch = Engine.getInstance().getModuleManager().clutch;
      gale.module.Module module = gale.Gale.modules().get("Clutch");
      Map<BlockPos, IBlockState> saved = new LinkedHashMap<>();
      ItemStack[] inventory = mc.thePlayer.inventory.mainInventory.clone();
      Vec3 position = mc.thePlayer.getPositionVector();
      Vec3 motion = new Vec3(mc.thePlayer.motionX, mc.thePlayer.motionY, mc.thePlayer.motionZ);
      int slot = mc.thePlayer.inventory.currentItem;
      int realSlot = gale.engine.utils.player.SilentSlotManager.realHotbarSlot;
      boolean ground = mc.thePlayer.onGround;
      boolean focus = mc.inGameHasFocus;
      MovingObjectPosition mouse = mc.objectMouseOver;
      BlockPos origin = new BlockPos(mc.thePlayer).up(12);
      try {
         // Stay in loaded chunks, above the ordinary flat-world terrain.
         for (int x = -2; x <= 2; x++) for (int y = -5; y <= 5; y++) for (int z = -2; z <= 2; z++) {
            BlockPos p = origin.add(x, y, z);
            saved.put(p, mc.theWorld.getBlockState(p));
            mc.theWorld.setBlockState(p, Blocks.air.getDefaultState(), 2);
         }
         BlockPos support = origin.west();
         mc.theWorld.setBlockState(support, Blocks.stone.getDefaultState(), 2);
         mc.thePlayer.setPosition(origin.getX() + 0.5, origin.getY() + 1.5, origin.getZ() + 0.5);
         mc.thePlayer.onGround = false;
         mc.thePlayer.motionX = mc.thePlayer.motionZ = 0.0;
         mc.thePlayer.motionY = -0.2;
         mc.inGameHasFocus = true;
         for (int i = 0; i < 9; i++) mc.thePlayer.inventory.mainInventory[i] = null;
         mc.thePlayer.inventory.mainInventory[0] = new ItemStack(Blocks.stone, 64);
         mc.thePlayer.inventory.currentItem = 0;
         gale.engine.utils.player.SilentSlotManager.realHotbarSlot = 0;
         module.setEnabled(true);
         clutch.onTick();
         check("Clutch finds a reachable side support above a void", clutch.isClutching() && support.equals(field(clutch, "targetBlock")));
         Vec3 point = (Vec3)field(clutch, "aimPoint");
         EnumFacing face = (EnumFacing)field(clutch, "targetFace");
         Method valid = Clutch.class.getDeclaredMethod("validTarget", Vec3.class, BlockPos.class, EnumFacing.class, Vec3.class);
         valid.setAccessible(true);
         Vec3 eye = mc.thePlayer.getPositionEyes(1.0F);
         check("Clutch accepts the visible support face", (Boolean)valid.invoke(clutch, eye, support, face, point));

         mc.objectMouseOver = new MovingObjectPosition(point, face, support);
         EventClick click = new EventClick(ClickButtonType.LEFT, true, true, () -> {}, () -> {});
         click.addLeftClicks((byte)2);
         click.addRightClicks(2);
         clutch.onClick(click);
         check("Clutch suppresses raw and module attack clicks", click.isIgnoreVanillaClicks() && click.getLeftClicks() == 0 && !click.isLeftMouseDown());
         check("Clutch schedules one placement without a manual-RMB bypass", click.getRightClicks() == 1 && !click.isRightMouseDown() && click.isOverrideBlockBreak() && !click.isBreakingBlock());
         check("Clutch does not advance its target before placement succeeds", support.equals(field(clutch, "targetBlock")));

         mc.theWorld.setBlockState(origin, Blocks.stone.getDefaultState(), 2);
         check("Clutch rejects an occupied destination", !(Boolean)valid.invoke(clutch, eye, support, face, point));
         mc.theWorld.setBlockState(origin, Blocks.air.getDefaultState(), 2);
         mc.theWorld.setBlockState(origin.up(2), Blocks.stone.getDefaultState(), 2);
         check("Clutch rejects a face hidden by another block", !(Boolean)valid.invoke(clutch, eye, support, face, point));
         mc.theWorld.setBlockState(origin.up(2), Blocks.air.getDefaultState(), 2);
         check("Clutch rejects an out-of-reach support", !(Boolean)valid.invoke(clutch, eye.addVector(0, 8, 0), support, face, point));
         mc.theWorld.setBlockState(support, Blocks.water.getDefaultState(), 2);
         check("Clutch rejects liquids as support blocks", !(Boolean)valid.invoke(clutch, eye, support, face, point));
         mc.theWorld.setBlockState(support, Blocks.chest.getDefaultState(), 2);
         check("Clutch rejects a support that would open a GUI", !(Boolean)valid.invoke(clutch, eye, support, face, point));
         mc.theWorld.setBlockState(origin.down(), Blocks.stone.getDefaultState(), 2);
         Vec3 top = new Vec3(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5);
         check("Clutch accepts the top face at its actual world height", (Boolean)valid.invoke(clutch, eye, origin.down(), EnumFacing.UP, top));
      } catch (Exception e) {
         throw new IllegalStateException("Clutch world regression failed", e);
      } finally {
         module.setEnabled(false);
         for (Map.Entry<BlockPos, IBlockState> e : saved.entrySet()) mc.theWorld.setBlockState(e.getKey(), e.getValue(), 2);
         System.arraycopy(inventory, 0, mc.thePlayer.inventory.mainInventory, 0, inventory.length);
         mc.thePlayer.inventory.currentItem = slot;
         gale.engine.utils.player.SilentSlotManager.realHotbarSlot = realSlot;
         mc.thePlayer.setPosition(position.xCoord, position.yCoord, position.zCoord);
         mc.thePlayer.motionX = motion.xCoord;
         mc.thePlayer.motionY = motion.yCoord;
         mc.thePlayer.motionZ = motion.zCoord;
         mc.thePlayer.onGround = ground;
         mc.inGameHasFocus = focus;
         mc.objectMouseOver = mouse;
      }
   }

}

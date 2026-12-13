package gale.devtest;

import gale.Gale;
import gale.event.Priority;
import gale.event.impl.PacketEvent;
import gale.module.Category;
import gale.module.Module;
import gale.module.setting.ModeSetting;
import gale.module.setting.Setting;
import gale.ui.ClickGui;
import gale.ui.Lang;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.util.BlockPos;

import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;

/** Augustus's AutoClicker in the game: a golem in front, the attack key held (or not), clicks and hits counted. */
final class AutoClickerTest {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final AtomicInteger swings = new AtomicInteger(), hits = new AtomicInteger();
    private static final int TICKS = 80, WARM = 20;
    private static volatile int golem;
    private static float health;
    private static BlockPos block;

    private AutoClickerTest() { }

    private static Module module() { return Gale.modules().get("AutoClicker"); }
    private static void check(String what, boolean ok, Object detail) { DevTest.check(what, ok, String.valueOf(detail)); }
    private static void set(String setting, Object value) { module().getSetting(setting).parse(String.valueOf(value)); }
    private static void hold(boolean down) { KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), down); }
    private static double perSecond() { return swings.get() * 20.0 / (TICKS - WARM); }

    private static void give(ItemStack stack) {
        DevTest.server(p -> p.inventory.setInventorySlotContents(0, stack));
        mc.thePlayer.inventory.currentItem = 0;
    }

    /** Counts what is clicked in the last three seconds of four. */
    private static void clicking(String name, boolean held, Runnable enter, Runnable exit) {
        DevTest.PHASES.add(new DevTest.Phase("AutoClicker: " + name, TICKS, () -> {
            for (Setting<?> s : module().getSettings()) s.reset();
            enter.run();
            module().setEnabled(true);
            mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = 0;
            mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = 5;
        }, t -> {
            mc.inGameHasFocus = true;
            hold(held);
            if (t == WARM) {
                swings.set(0);
                hits.set(0);
                Entity e = mc.theWorld.getEntityByID(golem);
                health = e instanceof EntityLivingBase ? ((EntityLivingBase) e).getHealth() : -1;
            }
        }, () -> {
            hold(false);
            exit.run();
            module().setEnabled(false);
        }));
    }

    static void phases() {
        Gale.BUS.listen(PacketEvent.Send.class, Priority.MONITOR, e -> {
            if (e.isCancelled()) return;
            if (e.as(C0APacketAnimation.class) != null) swings.incrementAndGet();
            C02PacketUseEntity use = e.as(C02PacketUseEntity.class);
            if (use != null && use.getAction() == C02PacketUseEntity.Action.ATTACK) hits.incrementAndGet();
        }, "autoclicker-test");

        DevTest.PHASES.add(new DevTest.Phase("AutoClicker: module", 40, () -> {
            check("registered in Combat, off", module() != null && module().getCategory() == Category.COMBAT && !module().isEnabled(), module());
            check("version", "3.0.1".equals(Gale.VERSION), Gale.VERSION);
            TreeSet<String> plain = new TreeSet<>();
            for (Setting<?> s : module().getSettings()) {
                if (Lang.t(s.getName()).equals(s.getName())) plain.add(s.getName());
                if (s instanceof ModeSetting) for (String o : ((ModeSetting) s).getModes()) if (Lang.t(o).equals(o)) plain.add("(option) " + o);
            }
            check("every setting has a Chinese name", plain.isEmpty(), plain);
            check("the chosen mode's own settings are shown, the others' are not", module().getSetting("SmartCPS").isVisible() && module().getSetting("▸ ModeValues").isVisible()
                && !module().getSetting("SimpleCPS").isVisible(), "");
            set("Mode", "Simple");
            check("and follow the mode", !module().getSetting("SmartCPS").isVisible() && module().getSetting("SimpleCPS").isVisible(), "");
            set("Mode", "Smart");
            give(new ItemStack(Items.diamond_sword));
            double x = mc.thePlayer.posX, y = mc.thePlayer.posY, z = mc.thePlayer.posZ + 2.6;
            DevTest.server(p -> {
                EntityIronGolem g = new EntityIronGolem(p.worldObj);
                g.setPosition(x, y, z);
                NBTTagCompound tag = new NBTTagCompound();
                g.writeEntityToNBT(tag);
                tag.setBoolean("NoAI", true);
                g.readEntityFromNBT(tag);
                g.getEntityAttribute(net.minecraft.entity.SharedMonsterAttributes.maxHealth).setBaseValue(1000);
                g.setHealth(1000);
                p.worldObj.spawnEntityInWorld(g);
                golem = g.getEntityId();
            });
            ClickGui gui = new ClickGui();
            gui.select(Category.COMBAT);
            ClickGui.setExpanded(module(), true);
            mc.displayGuiScreen(gui);
        }, t -> { if (t == 30) DevTest.shot = "autoclicker-01-settings"; }, () -> {
            ClickGui.setExpanded(module(), false);
            mc.displayGuiScreen(null);
        }));

        clicking("button not held", false, () -> { }, () -> check("no clicks without the button", swings.get() == 0, swings));
        clicking("defaults, button held", true, () -> { }, () -> {
            Entity e = mc.theWorld.getEntityByID(golem);
            check("clicks by itself, within the 20 CPS limit", perSecond() >= 8 && perSecond() <= 20.5, perSecond() + " CPS");
            check("the clicks hit the golem", hits.get() >= 20, hits);
            check("it took damage", e instanceof EntityLivingBase && ((EntityLivingBase) e).getHealth() < health, health + " -> " + (e instanceof EntityLivingBase ? ((EntityLivingBase) e).getHealth() : null));
        });
        // the last two play back a recording; DefaultButterfly comes with the mod
        for (String mode : new String[]{ "Simple", "SimpleV2", "Advanced", "Deviation", "DragClick", "Recorded", "Distribution" })
            clicking(mode, true, () -> set("Mode", mode), () -> check(mode + " clicks", mode.equals(((ModeSetting) module().getSetting("Mode")).get())
                && perSecond() >= 5 && perSecond() <= 20.5, perSecond() + " CPS"));
        clicking("CPSLimiter 5", true, () -> set("CPSLimiter", 5), () -> check("the limit holds", perSecond() > 1 && perSecond() <= 5.7, perSecond() + " CPS"));
        clicking("NoLoopHit", true, () -> set("NoLoopHit", true), () -> check("NoLoopHit still clicks", perSecond() >= 8, perSecond() + " CPS"));
        clicking("SimpleCPS 7-8", true, () -> {
            set("Mode", "Simple");
            ((gale.module.setting.RangeSetting) module().getSetting("SimpleCPS")).set(7, 8);
            set("DoubleClicks", false);
        }, () -> check("the mode's CPS setting works", perSecond() >= 5 && perSecond() <= 10, perSecond() + " CPS"));
        clicking("swords off", true, () -> set("Weapons: Swords", false), () -> check("not with a sword when Swords is off", hits.get() == 0 && swings.get() <= 1, swings + " swings"));
        clicking("OnlyOnClick off", false, () -> set("OnlyOnClick", false), () -> check("clicks without the button", hits.get() >= 20, hits));
        clicking("a screen open", true, () -> mc.displayGuiScreen(new ClickGui()), () -> {
            check("no clicks in a screen", swings.get() == 0, swings);
            mc.displayGuiScreen(null);
        });
        clicking("OnlyOnTarget, looking at air", true, () -> {
            set("OnlyOnTarget", true);
            DevTest.server(p -> {
                Entity g = p.worldObj.getEntityByID(golem);
                if (g != null) g.setDead();
            });
        }, () -> check("only on a target", swings.get() == 0, swings));
        clicking("BreakBlocks", true, () -> {
            set("BreakBlocks", true);
            give(new ItemStack(Items.diamond_pickaxe));
            block = new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY + 1, mc.thePlayer.posZ + 2);
            DevTest.server(p -> p.worldObj.setBlockState(block, Blocks.stone.getDefaultState()));
        }, () -> check("mines a block while the button is held", mc.theWorld.isAirBlock(block), mc.theWorld.getBlockState(block)));
        clicking("off", true, () -> { }, () -> { });
        DevTest.PHASES.add(new DevTest.Phase("AutoClicker: switched off", 40, () -> {
            check("off: the controls are vanilla's again", !gale.engine.EngineSetup.isActive(), "");
            swings.set(0);
        }, t -> hold(false), () -> check("off: no clicks", swings.get() == 0, swings)));
    }
}

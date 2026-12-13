package gale.devtest;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MathHelper;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.Random;

/**
 * Measures blocking on the (integrated) server, where it counts: a zombie with a sword, kept 2.5 blocks in front of
 * you and looking at you, swings and hits you every 11-14 server ticks (a player's rhythm; each hit lands after the
 * hurt-resistance time). At each hit the server's own isBlocking() says whether it was blocked (the damage is halved
 * then). Both players are healed every tick.
 */
public final class BlockRateBench {
    private static final BlockRateBench INSTANCE = new BlockRateBench();
    private static boolean registered;

    private final Random random = new Random(42);
    private volatile boolean running;
    private volatile int hits, blocked;
    private EntityZombie zombie;
    private EntityPlayerMP player;
    private double zx, zy, zz;
    private int nextHit;

    private BlockRateBench() { }

    static BlockRateBench get() {
        if (!registered) {
            registered = true;
            MinecraftForge.EVENT_BUS.register(INSTANCE);
            FMLCommonHandler.instance().bus().register(INSTANCE);
        }
        return INSTANCE;
    }

    /** Server thread: the zombie in front of the player (yaw: where the player looks). */
    void start(EntityPlayerMP p, float yaw) {
        stop();
        // mobs vanish and deal no damage on Peaceful
        MinecraftServer.getServer().setDifficultyForAllWorlds(net.minecraft.world.EnumDifficulty.NORMAL);
        player = p;
        double r = Math.toRadians(yaw);
        zx = p.posX - Math.sin(r) * 2.5;
        zy = p.posY;
        zz = p.posZ + Math.cos(r) * 2.5;
        zombie = new EntityZombie(p.worldObj);
        zombie.setPosition(zx, zy, zz);
        NBTTagCompound tag = new NBTTagCompound();
        zombie.writeEntityToNBT(tag);
        tag.setBoolean("NoAI", true);
        zombie.readEntityFromNBT(tag);
        zombie.setCurrentItemOrArmor(0, new ItemStack(Items.iron_sword));
        p.worldObj.spawnEntityInWorld(zombie);
        hits = 0;
        blocked = 0;
        nextHit = 40;
        running = true;
    }

    void pause(boolean pause) { running = !pause && zombie != null; }

    void resetCounts() { hits = 0; blocked = 0; }

    int hits() { return hits; }

    int blocked() { return blocked; }

    int zombieId() { return zombie == null ? -1 : zombie.getEntityId(); }

    /** Server thread. */
    void stop() {
        running = false;
        if (zombie != null) zombie.setDead();
        zombie = null;
        player = null;
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !running || zombie == null || player == null) return;
        if (zombie.isDead || player.isDead) { running = false; return; }
        // the zombie stays put, looking at the player
        zombie.setPositionAndUpdate(zx, zy, zz);
        zombie.motionX = zombie.motionY = zombie.motionZ = 0;
        float face = (float) (Math.toDegrees(Math.atan2(player.posZ - zz, player.posX - zx)) - 90.0);
        zombie.rotationYaw = zombie.rotationYawHead = zombie.renderYawOffset = face;
        zombie.setHealth(zombie.getMaxHealth());
        player.setHealth(player.getMaxHealth());
        player.getFoodStats().addStats(20, 1f);
        // knocked too far: back in front of the zombie
        if (player.getDistanceSq(zx, zy, zz) > 3.3 * 3.3) {
            float back = (float) (Math.toDegrees(Math.atan2(zz - player.posZ, zx - player.posX)) - 90.0);
            double r = Math.toRadians(face);
            player.playerNetServerHandler.setPlayerLocation(zx - Math.sin(r) * 2.5, zy, zz + Math.cos(r) * 2.5, back, player.rotationPitch);
        }
        if (--nextHit <= 0) {
            nextHit = 11 + random.nextInt(4);
            zombie.swingItem();
            zombie.attackEntityAsMob(player);
        }
    }

    @SubscribeEvent
    public void onHurt(LivingHurtEvent e) {
        if (!running || zombie == null || e.entityLiving != player || e.source.getEntity() != zombie) return;
        hits++;
        if (((EntityPlayerMP) e.entityLiving).isBlocking()) blocked++;
    }

    static String rate(int blocked, int hits) {
        return hits == 0 ? "no hits" : String.format("%d/%d = %.0f%%", blocked, hits, 100.0 * blocked / hits);
    }

    static float yawOf(EntityLivingBase e) { return MathHelper.wrapAngleTo180_float(e.rotationYaw); }

    static MinecraftServer server() { return MinecraftServer.getServer(); }
}

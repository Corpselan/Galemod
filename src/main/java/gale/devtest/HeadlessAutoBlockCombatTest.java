package gale.devtest;

import com.mojang.authlib.GameProfile;
import gale.engine.utils.combat.AdaptiveBlockCycle;
import gale.engine.utils.combat.BlockLatencyTiming;
import gale.engine.utils.combat.LagBlockCycle;
import gale.engine.utils.combat.CombatGuardWindow;
import gale.engine.utils.combat.BlockUseTimeline;
import gale.engine.utils.combat.SlinkyBlockCycle;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.PriorityQueue;
import java.util.UUID;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;
import net.minecraft.profiler.Profiler;
import net.minecraft.stats.StatBase;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.SaveHandlerMP;
import net.minecraft.world.storage.WorldInfo;

/**
 * No Minecraft client, native Display, AWT window, integrated server, or renderer is started.
 * Real 1.8.9 EntityPlayer damage is used; transport delays and packet intents are deterministic simulations.
 * This validates controller timing and damage-state consequences, not the full client hook or an external server.
 */
public final class HeadlessAutoBlockCombatTest {
   private static int passed;
   private static final int ATTACKER_ID = 71;
   private static final int START_TICK = 40, END_TICK = 400, FINISH_TICK = 500;
   private static final double HIT_DAMAGE = 6.0;

   /** Reject window classes before their initialization; java.awt.headless alone does not prevent LWJGL windows. */
   public static final class NoDisplayLoader extends LaunchClassLoader {
      public NoDisplayLoader(URL[] urls) { super(urls); }
      @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
         if (name.equals("org.lwjgl.opengl.Display") || name.equals("org.lwjgl.opengl.WindowsDisplay")
               || name.equals("java.awt.Window") || name.equals("javax.swing.JFrame") || name.equals("javax.swing.JDialog")) {
            throw new ClassNotFoundException("Window creation is forbidden in this headless test: " + name);
         }
         return super.loadClass(name, resolve);
      }
   }

   public static void main(String[] args) throws Exception {
      System.setProperty("java.awt.headless", "true");
      if (args.length == 0) {
         URL[] urls = ((java.net.URLClassLoader)HeadlessAutoBlockCombatTest.class.getClassLoader()).getURLs();
         try (NoDisplayLoader loader = new NoDisplayLoader(urls)) {
            loader.addClassLoaderExclusion("net.minecraft.launchwrapper.");
            loader.addClassLoaderExclusion(HeadlessAutoBlockCombatTest.class.getName() + "$NoDisplayLoader");
            Launch.classLoader = loader;
            Launch.blackboard = new HashMap<String, Object>();
            Launch.blackboard.put("fml.deobfuscatedEnvironment", true);
            Thread.currentThread().setContextClassLoader(loader);
            boolean denied = false;
            try { Class.forName("org.lwjgl.opengl.Display", false, loader); }
            catch (ClassNotFoundException expected) {
               denied = expected.getMessage() != null && expected.getMessage().contains("Window creation is forbidden");
            }
            if (!denied) throw new AssertionError("Display load guard is not effective");
            try {
               Class.forName(HeadlessAutoBlockCombatTest.class.getName(), true, loader).getMethod("main", String[].class)
                  .invoke(null, new Object[]{new String[]{"--headless-child"}});
            } catch (InvocationTargetException ex) {
               Throwable cause = ex.getCause();
               if (cause instanceof Exception) throw (Exception)cause;
               if (cause instanceof Error) throw (Error)cause;
               throw ex;
            }
         }
         return;
      }
      if (!(HeadlessAutoBlockCombatTest.class.getClassLoader() instanceof NoDisplayLoader)) {
         throw new SecurityException("The child marker cannot bypass the no-window classloader guard");
      }
      net.minecraftforge.fml.common.Loader.injectData("1", "8", "9", "0", "1.8.9", "9.19", new File("."), new ArrayList<String>());
      Bootstrap.register();
      verifyActualDamage();
      System.out.println("Headless test: real EntityPlayer.attackEntityFrom/damageEntity; simulated ordered RTT transport.");
      System.out.println("Input: 6 raw melee damage, no armor/potions, 10 CPS attempted output, enemy 2/5/10/15 CPS. LagBlock uses its live scheduler; no external Blink/NoSlow.");
      System.out.println("enemy CPS, RTT, policy, incoming attempts, incoming damaging hits, blocked hits, blocked %, attack intents, accepted outgoing hits, outgoing damage, invalid use-attacks, late idle block ticks");
      for (int enemyCps : new int[]{2, 5, 10, 15}) {
      for (int rtt : new int[]{0, 30, 50, 100, 200, 300, 500, -1}) {
         for (Policy policy : Policy.values()) {
            Totals totals = new Totals();
            for (int phase : new int[]{5, 25, 45}) totals.add(new Simulation(enemyCps, rtt, phase, policy).run());
            require(totals.invalidUseAttacks == 0, policy + " never sends attack while its server-side item use remains active");
            require(totals.attackIntents > 0, policy + " fresh clicks still reach the attack stage");
            if (policy == Policy.ADAPTIVE || policy == Policy.LAGBLOCK) require(totals.lateIdleBlocks == 0, "adaptive block does not persist more than 30t after the last attack");
            System.out.printf(Locale.ROOT, "%d,%s,%s,%d,%d,%d,%.1f,%d,%d,%.1f,%d,%d%n",
               enemyCps, rtt < 0 ? "jitter-50..250ms" : Integer.toString(rtt), policy, totals.incomingAttempts, totals.incomingHits, totals.blockedHits,
               totals.incomingHits == 0 ? 0.0 : totals.blockedHits * 100.0 / totals.incomingHits,
               totals.attackIntents, totals.acceptedOutputHits, totals.outputDamage, totals.invalidUseAttacks, totals.lateIdleBlocks);
         }
      }
      }
      System.out.println("Headless AutoBlock combat: " + passed + " passed, 0 failed; no graphical client was started.");
   }

   private static void verifyActualDamage() throws Exception {
      TestWorld world = new TestWorld();
      Player attacker = new Player(world, "attacker"), defender = new Player(world, "defender");
      defender.inventory.mainInventory[0] = new ItemStack(Items.iron_sword);
      defender.rawDamage(attacker, 6);
      require(close(defender.getHealth(), 14), "unblocked raw damage uses real Minecraft health loss");
      defender.setHealth(20); defender.setItemInUse(defender.getHeldItem(), 72000);
      require(defender.isBlocking(), "server-side sword item use is actual blocking");
      defender.rawDamage(attacker, 6);
      require(close(defender.getHealth(), 16.5), "1.8.9 sword block transforms 6 damage into (1+6)/2 = 3.5");
      defender.clearItemInUse(); defender.setHealth(20);
      Field count = EntityPlayer.class.getDeclaredField("itemInUseCount"); count.setAccessible(true); count.setInt(defender, 72000);
      require(!defender.isBlocking(), "a fake animation counter alone is not real blocking");
      defender.rawDamage(attacker, 6);
      require(close(defender.getHealth(), 14), "fake counter alone does not reduce actual damage");
      defender.clearItemInUse(); defender.inventory.mainInventory[0] = new ItemStack(Items.iron_axe);
      defender.setItemInUse(defender.getHeldItem(), 72000);
      require(!defender.isBlocking(), "using an axe is not sword blocking");
      defender.clearItemInUse(); defender.inventory.mainInventory[0] = new ItemStack(Items.iron_sword);
      defender.setHealth(20); defender.hurtResistantTime = 0;
      boolean first = defender.attackEntityFrom(DamageSource.causePlayerDamage(attacker), 6);
      float after = defender.getHealth();
      defender.attackEntityFrom(DamageSource.causePlayerDamage(attacker), 6);
      require(first && after < 20 && close(defender.getHealth(), after), "real attack path distinguishes effective damage from repeated attack packets during resistance");
   }

   private enum Policy { UNBLOCKED, SLINKY, ADAPTIVE, LAGBLOCK }

   private static final class Totals {
      int incomingAttempts, incomingHits, blockedHits, attackIntents, acceptedOutputHits, invalidUseAttacks, lateIdleBlocks;
      double outputDamage;
      void add(Totals other) {
         this.incomingAttempts += other.incomingAttempts; this.incomingHits += other.incomingHits; this.blockedHits += other.blockedHits;
         this.attackIntents += other.attackIntents; this.acceptedOutputHits += other.acceptedOutputHits;
         this.invalidUseAttacks += other.invalidUseAttacks; this.lateIdleBlocks += other.lateIdleBlocks;
         this.outputDamage += other.outputDamage;
      }
   }

   private static final class Delivery {
      final long time, order;
      final Runnable action;
      Delivery(long time, long order, Runnable action) { this.time = time; this.order = order; this.action = action; }
   }

   private static final class Simulation {
      final int enemyCps, rtt, phase;
      final Policy policy;
      final AdaptiveBlockCycle adaptive = new AdaptiveBlockCycle();
      final SlinkyBlockCycle slinky = new SlinkyBlockCycle();
      final LagBlockCycle lag = new LagBlockCycle();
      final AdaptiveBlockCycle lagPrevention = new AdaptiveBlockCycle();
      final CombatGuardWindow guard = new CombatGuardWindow();
      final List<Runnable> held = new ArrayList<>();
      boolean lagHolding;
      long lagDeadline;
      final BlockLatencyTiming latency = new BlockLatencyTiming();
      final TestWorld world = new TestWorld();
      final Player self = new Player(this.world, "self"), enemy = new Player(this.world, "enemy");
      final PriorityQueue<Delivery> deliveries = new PriorityQueue<>(Comparator.comparingLong((Delivery d) -> d.time).thenComparingLong(d -> d.order));
      final Totals totals = new Totals();
      long now, order, lastUp, lastDown, nextEnemyAttack;
      int enemySwings;
      boolean localUse;
      int observedHurt;

      Simulation(int enemyCps, int rtt, int phase, Policy policy) {
         this.enemyCps = enemyCps; this.nextEnemyAttack = START_TICK * 50L + phase;
         this.rtt = rtt; this.phase = phase; this.policy = policy;
         this.self.setPosition(0, 64, 0); this.enemy.setPosition(0, 64, 2.5);
         this.self.inventory.mainInventory[0] = new ItemStack(Items.iron_sword);
         this.enemy.inventory.mainInventory[0] = new ItemStack(Items.iron_sword);
      }

      Totals run() {
         for (this.now = 0; this.now <= FINISH_TICK * 50L; this.now++) {
            if (this.lagHolding && this.now >= this.lagDeadline) this.flushLag();
            this.deliverDue();
            if (this.now % 50 == 0) {
               advanceEntity(this.self); advanceEntity(this.enemy);
               // A fixed opposing block-hit pattern also allows outgoing *effective* damage to be measured.
               this.setUse(this.enemy, this.now >= START_TICK * 50L && this.now < END_TICK * 50L && this.now / 50 % 10 < 2);
            }
            if (this.now >= this.nextEnemyAttack && this.now < END_TICK * 50L) {
               this.enemyAttack(); this.enemySwings++;
               this.nextEnemyAttack = START_TICK * 50L + this.phase + this.enemySwings * 1000L / this.enemyCps;
            }
            this.deliverDue();
            if (this.now % 50 == 0) this.clientStep();
            this.deliverDue();
         }
         // Tail keeps the input qualification/nearby target, but stops new attack clicks and enemy swings.
         // Slinky's target-driven cycling can keep blocking here; measure it instead of failing that baseline.
         if (this.policy != Policy.SLINKY) require(!this.self.isBlocking(), this.policy + " leaves server-side item use released after combat");
         return this.totals;
      }

      private int currentRtt() {
         if (this.rtt >= 0) return this.rtt;
         int[] readings = {50, 100, 200, 250, 100, 50, 150, 200};
         return readings[(int)(this.now / 1000) % readings.length];
      }

      private void up(Runnable action) {
         long due = Math.max(this.lastUp, this.now + this.currentRtt() / 2);
         this.lastUp = due; this.deliveries.add(new Delivery(due, this.order++, action));
      }

      private void down(Runnable action) {
         long due = Math.max(this.lastDown, this.now + this.currentRtt() / 2);
         this.lastDown = due; this.deliveries.add(new Delivery(due, this.order++, action));
      }

      private void deliverDue() {
         while (!this.deliveries.isEmpty() && this.deliveries.peek().time <= this.now) this.deliveries.poll().action.run();
      }

      private void enemyAttack() {
         this.totals.incomingAttempts++;
         this.down(() -> {
            this.adaptive.recordSwing(ATTACKER_ID, (int)(this.now / 50));
            this.guard.recordSwing((int)(this.now / 50));
            this.lag.recordSwing(ATTACKER_ID, (int)(this.now / 50));
         });
         boolean wasBlocking = this.self.isBlocking();
         float before = this.self.getHealth();
         this.self.attackEntityFrom(DamageSource.causePlayerDamage(this.enemy), (float)HIT_DAMAGE);
         if (before > this.self.getHealth()) {
            this.totals.incomingHits++;
            if (wasBlocking) this.totals.blockedHits++;
            this.down(() -> { this.observedHurt = 10; this.adaptive.recordDamage((int)(this.now / 50)); this.guard.recordDamage((int)(this.now / 50)); this.lag.recordDamage(ATTACKER_ID, (int)(this.now / 50)); });
         }
      }

      private void clientStep() {
         int tick = (int)(this.now / 50);
         boolean nearby = tick >= START_TICK;
         boolean requestingAttack = tick >= START_TICK && tick < END_TICK && tick % 2 == 0;
         this.latency.sample(tick, this.currentRtt());
         this.adaptive.configureTiming(Boolean.parseBoolean(System.getProperty("gale.rhythmTiming", "true")), this.latency.getPingMs() / 50.0, this.latency.getVariationMs() / 50.0);
         this.lag.configureTiming(Boolean.parseBoolean(System.getProperty("gale.rhythmTiming", "true")), this.latency.getPingMs() / 50.0, this.latency.getVariationMs() / 50.0);
         this.lag.setDangerIds(nearby ? new int[]{ATTACKER_ID} : new int[0]);
         this.lag.setNearbyIds(tick, nearby ? new int[]{ATTACKER_ID} : new int[0]);
         this.lag.setAttackRequested(requestingAttack);
         boolean wasUsing = this.localUse;
         boolean wantUse, allowAttack;
         if (this.policy == Policy.ADAPTIVE) {
            this.adaptive.step(tick, nearby ? new int[]{ATTACKER_ID} : new int[0], true, requestingAttack,
               5, 1, 2, this.latency.predictionLeadTicks(1), this.latency.paddingTicks(), true);
            wantUse = this.adaptive.isBlocking(); allowAttack = !wasUsing && this.adaptive.allowsAttack();
         } else if (this.policy == Policy.SLINKY) {
            this.slinky.step(nearby && this.observedHurt <= 6, nearby, nearby ? ATTACKER_ID : 0, this.observedHurt,
               tick, -1000, 5, 2, false, true, false);
            wantUse = this.slinky.isBlocking();
            // Vanilla can attack then begin item use; a tick that *began* using consumes the attack press.
            allowAttack = !wasUsing;
         } else if (this.policy == Policy.LAGBLOCK) {
            this.lagPrevention.step(tick, nearby ? new int[]{ATTACKER_ID} : new int[0], true, false, 5, 1,
               Boolean.parseBoolean(System.getProperty("gale.rhythmTiming", "true")) ? 2 : 0, 0, this.latency.paddingTicks(), false);
            boolean active = nearby && (this.guard.isActive(tick, 16, 2, this.latency.uncertaintyTicks(1), true) || this.lagPrevention.isBlocking());
            LagBlockCycle.Action action = this.lag.step(tick, this.now * 1000000L, active, wasUsing, false,
               true, this.lagHolding, 3, this.latency.lagWindowMillis(100, true), 1);
            if (action == LagBlockCycle.Action.START_LAG) {
               this.lagHolding = true; this.lagDeadline = this.now + this.latency.lagWindowMillis(100, true);
            } else if (action == LagBlockCycle.Action.RELEASE && this.lag.getPhase() != LagBlockCycle.Phase.LAG) this.flushLag();
            wantUse = action == LagBlockCycle.Action.BLOCK;
            allowAttack = !wasUsing;
         } else { wantUse = false; allowAttack = true; }

         // The incoming release precedes attacks; a new block follows this tick's accepted attack intent.
         if (wasUsing && !wantUse) this.send(() -> this.setUse(this.self, false), false);
         if (requestingAttack && allowAttack) {
            this.totals.attackIntents++;
            this.send(() -> {
               if (this.self.isBlocking()) this.totals.invalidUseAttacks++;
               float before = this.enemy.getHealth();
               this.enemy.attackEntityFrom(DamageSource.causePlayerDamage(this.self), (float)HIT_DAMAGE);
               float loss = before - this.enemy.getHealth();
               if (loss > 0) { this.totals.acceptedOutputHits++; this.totals.outputDamage += loss; }
            }, true);
         }
         if (!wasUsing && wantUse) this.send(() -> this.setUse(this.self, true), false);
         this.localUse = wantUse;
         if (tick > END_TICK + 30 && wantUse) this.totals.lateIdleBlocks++;
         if (this.observedHurt > 0) this.observedHurt--;
      }

      private void send(Runnable action, boolean attack) {
         if (this.lagHolding && attack) this.flushLag();
         if (this.lagHolding) this.held.add(action);
         else this.up(action);
      }

      private void flushLag() {
         this.lagHolding = false;
         for (Runnable action : this.held) this.up(action);
         this.held.clear();
      }

      private void setUse(Player player, boolean use) {
         if (use) player.setItemInUse(player.getHeldItem(), 72000);
         else player.clearItemInUse();
      }
   }

   private static void advanceEntity(Player player) {
      player.ticksExisted++;
      if (player.hurtResistantTime > 0) player.hurtResistantTime--;
      if (player.hurtTime > 0) player.hurtTime--;
      player.setHealth(player.getMaxHealth());
   }

   private static final class Player extends EntityPlayer {
      Player(World world, String name) { super(world, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name)); }
      @Override public boolean isSpectator() { return false; }
      @Override public void addStat(StatBase stat, int amount) { }
      void rawDamage(EntityPlayer attacker, float amount) { this.damageEntity(DamageSource.causePlayerDamage(attacker), amount); }
   }

   private static final class TestWorld extends World {
      TestWorld() {
         super(new SaveHandlerMP(), new WorldInfo(new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.FLAT), "headless-autoblock"),
            new WorldProviderSurface(), new Profiler(), false);
      }
      @Override public BlockPos getSpawnPoint() { return new BlockPos(0, 64, 0); }
      @Override protected IChunkProvider createChunkProvider() { return null; }
      @Override protected int getRenderDistanceChunks() { return 0; }
      @Override public IBlockState getBlockState(BlockPos pos) { return Blocks.air.getDefaultState(); }
      @Override public <T extends Entity> List<T> getEntitiesWithinAABB(Class<? extends T> type, AxisAlignedBB box) { return new ArrayList<T>(); }
      @Override public List<Entity> getEntitiesWithinAABBExcludingEntity(Entity entity, AxisAlignedBB box) { return new ArrayList<Entity>(); }
   }

   private static boolean close(double first, double second) { return Math.abs(first - second) < 0.0001; }
   private static void require(boolean condition, String message) {
      if (!condition) throw new AssertionError(message);
      passed++;
   }
}

package gale.devtest;

import gale.engine.utils.combat.SwingTiming;
import java.lang.reflect.Method;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

/** Headless regression checks; run with tools/combat-clutch-tests.init.gradle. */
public final class CombatClutchRegressionTest {
   private static int passed;

   public static void main(String[] args) throws Exception {
      if (args.length == 0) {
         // Forge's registries expect the same classloader family used by the game.
         java.net.URL[] urls = ((java.net.URLClassLoader)CombatClutchRegressionTest.class.getClassLoader()).getURLs();
         try (net.minecraft.launchwrapper.LaunchClassLoader loader = new net.minecraft.launchwrapper.LaunchClassLoader(urls)) {
            loader.addClassLoaderExclusion("net.minecraft.launchwrapper.");
            net.minecraft.launchwrapper.Launch.classLoader = loader;
            net.minecraft.launchwrapper.Launch.blackboard = new java.util.HashMap<String, Object>();
            net.minecraft.launchwrapper.Launch.blackboard.put("fml.deobfuscatedEnvironment", true);
            Thread.currentThread().setContextClassLoader(loader);
            Class.forName(CombatClutchRegressionTest.class.getName(), true, loader).getMethod("main", String[].class)
               .invoke(null, new Object[]{new String[]{"--launched"}});
         }
         return;
      }
      latencyTiming();
      SwingTiming timing = new SwingTiming();
      timing.record(0);
      require(!timing.isDue(1, 3.0), "one swing cannot predict a rhythm");
      timing.record(4);
      require(!timing.isDue(7, 1.0), "one interval is insufficient");
      timing.record(8);
      require(!timing.isDue(10, 1.0), "do not predict too early");
      require(timing.isDue(11, 1.0), "predict the next swing one tick early");
      require(timing.isDue(12, 0.0), "predict on the expected tick");
      require(timing.isDue(13, 0.0), "allow one late tick");
      require(!timing.isDue(14, 3.0), "missed prediction must expire");
      timing.record(8);
      require(timing.getInterval() == 4.0, "same-tick duplicates do not distort rhythm");
      timing.record(60);
      require(!timing.isDue(63, 3.0), "a long gap resets prediction");
      timing.record(64);
      timing.record(68);
      require(timing.isDue(71, 1.0), "rhythm can recover after a pause");
      timing.record(1);
      require(!timing.isDue(2, 3.0), "world/tick reset discards old rhythm");
      SwingTiming slower = new SwingTiming();
      slower.record(0);
      slower.record(12);
      slower.record(24);
      require(slower.isDue(35, 1.0), "learn swings slower than two CPS instead of resetting every swing");
      require(!slower.isDue(38, 3.0), "a slow rhythm still expires after a missed swing");

      gale.engine.utils.combat.CombatGuardWindow guard = new gale.engine.utils.combat.CombatGuardWindow();
      require(!guard.isActive(100, 16, 2, 1, true), "nearby idle enemies have no combat session");
      guard.recordDamage(100);
      require(!guard.isActive(100, 16, 2, 1, true), "damage alone cannot arm the guard");
      guard.recordSwing(100);
      require(guard.isActive(100, 16, 2, 1, true), "a real swing opens a session");
      require(guard.isActive(116, 16, 2, 1, true), "unknown rhythm has a bounded opening exchange");
      require(!guard.isActive(117, 16, 2, 1, true), "opening exchange expires");
      guard.recordSwing(104);
      require(guard.duration(16, 2, 1, true) == 7, "fast rhythm shortens the stop tail");
      require(guard.isActive(111, 16, 2, 1, true), "observed cadence plus uncertainty remains covered");
      require(!guard.isActive(112, 16, 2, 1, true), "a learned fast session expires without a swing");
      guard.recordDamage(106);
      require(!guard.isActive(112, 16, 2, 1, true), "damage cannot renew an expired attack timestamp");
      guard.recordSwing(104);
      require(guard.duration(16, 2, 1, true) == 7, "duplicate swing does not distort cadence");
      guard.recordSwing(118);
      require(guard.duration(16, 2, 1, true) == 16, "variable slower attacks get bounded coverage");
      require(!guard.isActive(135, 16, 2, 1, true), "slow rhythm cannot keep guard permanently active");
      require(guard.duration(16, 2, 1, false) == 4, "disabling prediction selects the short confirmed-swing window");
      guard.recordSwing(200);
      require(guard.duration(16, 2, 1, true) == 16, "a long pause discards old timing samples");
      guard.recordSwing(1);
      require(!guard.isActive(0, 16, 2, 1, true), "a reset clock cannot activate a future swing");
      require(guard.isActive(1, 16, 2, 1, true), "new swings recover after a clock reset");

      net.minecraftforge.fml.common.Loader.injectData("1", "8", "9", "0", "1.8.9", "9.19", new java.io.File("."), new java.util.ArrayList<String>());
      Bootstrap.register();
      Method score = Class.forName("gale.engine.modules.player.AutoTool").getDeclaredMethod("scoreWeapon", ItemStack.class);
      score.setAccessible(true);
      ItemStack axe = new ItemStack(Items.diamond_axe);
      axe.addEnchantment(Enchantment.sharpness, 5);
      require(score(score, axe) == 0.0, "Sword mode rejects a Sharpness V diamond axe");
      require(score(score, new ItemStack(Items.diamond_pickaxe)) == 0.0, "Sword mode rejects pickaxes");
      require(score(score, null) == 0.0, "empty slots are not weapons");
      ItemStack wood = new ItemStack(Items.wooden_sword);
      ItemStack diamond = new ItemStack(Items.diamond_sword);
      require(score(score, wood) > 1.0, "weakest sword remains a valid combat choice");
      require(score(score, diamond) > score(score, wood), "choose stronger swords");
      wood.addEnchantment(Enchantment.sharpness, 5);
      require(score(score, wood) > score(score, diamond), "sword enchantments affect selection");
      System.out.println("Combat/Clutch regression: " + passed + " passed, 0 failed");
   }

   private static void latencyTiming() {
      gale.engine.utils.combat.BlockLatencyTiming low = new gale.engine.utils.combat.BlockLatencyTiming();
      require(low.predictionLeadTicks(1) == 1 && low.blockTicks(2) == 2 && low.gapTicks(2) == 2,
         "missing ping preserves the manual timing");
      low.sample(0, 20);
      require(low.predictionLeadTicks(1) == 1, "low ping preserves the minimum manual lead");
      require(low.blockTicks(2) < 3 && low.gapTicks(2) > 1, "low ping only adds a small reaction allowance");
      low.sample(1, 600);
      require(low.getPingMs() == 20, "click/packet frequency cannot oversample one ping reading");

      gale.engine.utils.combat.BlockLatencyTiming medium = new gale.engine.utils.combat.BlockLatencyTiming();
      medium.sample(0, 100);
      require(medium.predictionLeadTicks(1) == 2, "100ms RTT advances the next observed swing by two ticks");
      require(medium.blockTicks(2) == 3 && medium.swingWindowTicks(2) == 3,
         "100ms RTT widens the confirmed swing window and block by one tick");
      require(medium.gapTicks(2) == 1, "higher ping reduces forced reactive gaps");
      require(medium.predictionLeadTicks(3) == 3, "manual prediction remains a minimum");

      gale.engine.utils.combat.BlockLatencyTiming high = new gale.engine.utils.combat.BlockLatencyTiming();
      high.sample(0, 200);
      require(high.predictionLeadTicks(1) == 4 && high.paddingTicks() == 2, "200ms timing uses bounded RTT lead and one-way padding");
      require(high.blockTicks(2) == 4 && high.gapTicks(2) == 0, "high ping keeps the reaction longer without a forced gap");
      high.sample(20, 20);
      require(high.getPingMs() > 150 && high.getPingMs() < 200, "a single low ping does not abruptly remove coverage");
      require(high.getVariationMs() > 0, "observed ping variation contributes a safety margin");
      for (int tick = 40; tick <= 800; tick += 20) high.sample(tick, 20);
      require(high.getPingMs() < 21 && high.getVariationMs() < 1, "stable low latency eventually releases excess compensation");
      high.sample(820, 220);
      require(high.getPingMs() > 100, "rising latency is followed promptly");
      require(high.paddingTicks() > 1, "ping variation widens the timing allowance");
      high.sample(1, 20);
      require(high.getPingMs() == 20 && high.getVariationMs() == 0, "clock reset discards the previous server estimate");
      high.sample(21, -1);
      require(high.paddingTicks() == 0 && high.predictionLeadTicks(1) == 1,
         "missing player information clears stale compensation");
      high.sample(22, Integer.MAX_VALUE);
      require(high.getPingMs() == 600 && high.paddingTicks() == 3 && high.predictionLeadTicks(1) == 4,
         "extreme server ping cannot create unbounded compensation");
      require(high.blockTicks(6) == 9 && high.swingWindowTicks(6) == 9 && high.gapTicks(0) == 0,
         "reactive duration has a hard cap and gaps stay nonnegative");
      high.reset(); high.sample(0, 0);
      require(high.paddingTicks() == 0 && high.blockTicks(2) == 2 && high.gapTicks(2) == 2,
         "local zero-latency play retains the configured reaction timing");

      SwingTiming rhythm = new SwingTiming();
      require(!rhythm.isDue(0, 4), "high latency alone cannot invent an attack rhythm");
      rhythm.record(0); rhythm.record(10); rhythm.record(20);
      require(!rhythm.isDue(26, 1) && rhythm.isDue(26, 4), "compensation starts a known prediction earlier");
      require(!rhythm.isDue(32, 4), "the larger prediction lead cannot keep a missed swing alive");
      gale.engine.utils.combat.CombatGuardWindow window = new gale.engine.utils.combat.CombatGuardWindow();
      require(!window.isActive(0, 16, 2, 3, true), "latency never opens Hold without a swing");
      window.recordSwing(0); window.recordSwing(4);
      require(window.duration(16, 2, 3, true) == 9, "Hold applies bounded latency allowance to an observed cadence");
      require(!window.isActive(14, 16, 2, 3, true), "Hold still expires after attacks stop at maximum compensation");
      require(window.duration(4, 2, 3, true) == 4, "automatic allowance never exceeds the user's Hold timeout");
   }

   private static double score(Method method, ItemStack stack) throws Exception {
      return ((Number)method.invoke(null, new Object[]{stack})).doubleValue();
   }

   private static void require(boolean condition, String message) {
      if (!condition) throw new AssertionError(message);
      passed++;
   }
}

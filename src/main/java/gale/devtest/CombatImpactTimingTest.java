package gale.devtest;

import gale.engine.utils.combat.CombatImpactTiming;
import gale.engine.utils.combat.LagBlockCycle;
import gale.engine.utils.combat.AdaptiveBlockCycle;

/** Confidence, clock, finite-hold and input invariants, independent of any benchmark score. */
public final class CombatImpactTimingTest {
   private static int checks;
   public static void main(String[] args) {
      gale.engine.utils.combat.BlockLatencyTiming latency = new gale.engine.utils.combat.BlockLatencyTiming();
      require(!latency.hasSamples(), "missing Ping must not be treated as measured zero latency");
      latency.sample(0, 200); require(latency.hasSamples(), "a real sample enables timing estimates");
      latency.sample(20, -1); require(!latency.hasSamples(), "lost Ping information disables the measured timing path");
      CombatImpactTiming t = new CombatImpactTiming();
      t.damage(0); require(!t.reliable(0), "damage alone cannot create a rhythm");
      for (int tick = 0; tick <= 30; tick += 2) { t.swing(tick); if (tick % 10 == 0) t.damage(tick); }
      require(t.reliable(30) && t.period() == 10, "damage cadence is learned separately from swing CPS");
      require(t.risk(38, 0, 0) && t.risk(30, 10, 0), "full RTT shifts command risk rather than lengthening every block");
      require(t.quietFor(32, 2, 0, 0), "a stable cadence admits a bounded quiet output segment");
      require(!t.reliable(37), "stopping swings expires an otherwise learned forecast");
      t.damage(100); require(!t.reliable(100), "later damage without fresh swings cannot renew the forecast");
      CombatImpactTiming irregular = new CombatImpactTiming();
      for (int tick : new int[]{0, 4, 20}) { irregular.swing(tick); irregular.damage(tick); }
      require(!irregular.reliable(20), "a large change in hit cadence is not trusted as a quiet interval");
      for (int ping : new int[]{0, 1, 4, 10, 1000}) for (double jitter : new double[]{0, 1, 2}) {
         LagBlockCycle lag = new LagBlockCycle();
         AdaptiveBlockCycle adaptive = new AdaptiveBlockCycle();
         lag.configureTiming(true, ping, jitter); adaptive.configureTiming(true, ping, jitter);
         boolean using = false, holding = false; long deadline = 0;
         int longest = 0, streak = 0, starts = 0, releases = 0;
         for (int tick = 0; tick < 240; tick++) {
            if (tick % 2 == 0) { lag.recordSwing(1, tick); adaptive.recordSwing(1, tick); }
            if (tick % 10 == 0) { lag.recordDamage(1, tick); adaptive.recordDamage(tick); }
            lag.setDangerIds(tick, new int[]{1}); lag.setAttackRequested(tick % 2 == 0);
            if (tick * 50L >= deadline) holding = false;
            LagBlockCycle.Action action = lag.step(tick, tick * 50000000L, true, using, false, true, holding, 3, 100, 1);
            if (action == LagBlockCycle.Action.START_LAG) { require(using, "queue arm always follows real sword use"); holding = true; deadline = tick * 50L + 100; starts++; }
            using = action == LagBlockCycle.Action.BLOCK;
            if (using) { streak++; longest = Math.max(longest, streak); } else { streak = 0; releases++; }
            adaptive.step(tick, new int[]{1}, true, tick % 2 == 0, 5, 1, 2, 1, Math.min(3, ping / 2.0), true);
         }
         require(longest <= 8 && starts > 5 && releases > 20, "latency cannot remove LagBlock's finite hold/output boundaries");
         String before = lag.getPhase() + ":" + lag.remainingMillis(12000000000L);
         for (int n = 0; n < 100; n++) lag.getTimingStatus();
         require(before.equals(lag.getPhase() + ":" + lag.remainingMillis(12000000000L)), "BlockDebug timing reads do not advance the cycle");
         lag.step(240, 12000000000L, false, using, false, true, holding, 3, 100, 1);
         require(lag.getPhase() == LagBlockCycle.Phase.IDLE, "lost geometry releases and discards timing");
         lag.recordSwing(2, 241); lag.setDangerIds(241, new int[]{1, 2});
         require(lag.getTimingStatus().contains("group"), "multiple possible attackers disable a single-attacker quiet assumption");
         lag.step(0, 0, true, false, false, true, false, 3, 100, 1);
         require(!lag.getTimingStatus().contains("group"), "clock/world reset drops old group state");
      }
      System.out.println("Combat impact timing: " + checks + " passed, 0 failed");
   }
   private static void require(boolean ok, String message) { if (!ok) throw new AssertionError(message); checks++; }
}

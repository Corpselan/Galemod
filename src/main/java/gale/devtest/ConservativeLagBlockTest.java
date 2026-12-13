package gale.devtest;

import gale.engine.utils.combat.LagBlockCycle;
import gale.engine.utils.combat.LagBlockCycle.Action;
import gale.engine.utils.combat.LagBlockCycle.Phase;

/** Safety invariants, including adversarial legacy settings and repeated loss/reacquisition. */
public final class ConservativeLagBlockTest {
   private static int checks;
   public static void main(String[] args) {
      for (int ping : new int[]{0, 30, 70, 200, 500, 1000}) {
         LagBlockCycle c = new LagBlockCycle(); c.configureConservative(true);
         c.configureTiming(true, ping / 50.0, 2); c.configureRestartPrediction(true);
         int start = -100, hold = -100, lastHold = -100, starts = 0;
         Action previous = Action.RELEASE;
         for (int tick = 0; tick < 500; tick++) {
            c.recordSwing(7, tick); c.recordDamage(7, tick); c.setDangerIds(tick, new int[]{7});
            Phase before = c.getPhase();
            Action a = c.step(tick, ns(tick * 50), true, previous == Action.BLOCK, false, true,
               before == Phase.LAG, 8, 250, 1);
            if (a == Action.BLOCK && before != Phase.HOLD) {
               require(tick - start >= 10, "start interval cannot be shortened by rhythm or attack demand at ping " + ping);
               if (starts > 0) require(tick - lastHold >= 4, "release interval includes a real gap");
               start = hold = tick; starts++;
            }
            if (a == Action.BLOCK) { require(tick - hold < 3, "legacy hold=8 cannot extend conservative hold"); lastHold = tick; }
            if (a == Action.START_LAG) require(c.remainingMillis(ns(tick * 50)) <= 100, "legacy lag=250 is bounded");
            require(!c.hasEpisodeRisk(tick), "conservative does not forecast a restart");
            previous = a;
         }
         require(starts >= 20, "bounded policy still blocks during sustained combat");
      }
      LagBlockCycle c = new LagBlockCycle(); c.configureConservative(true);
      require(step(c, 0, true) == Action.BLOCK, "initial threat can receive prevention");
      step(c, 1, false); c.pauseCycle();
      for (int t = 2; t < 10; t++) require(step(c, t, true) == Action.RELEASE, "leaving and reentering range cannot bypass start throttle");
      require(step(c, 10, true) == Action.BLOCK, "qualified threat can resume after throttle");
      c.retreat(11);
      for (int t = 11; t < 15; t++) require(step(c, t, true) == Action.RELEASE && c.isRetreating(t), "hurt/correction immediately yields");
      require(step(c, 15, true) == Action.RELEASE, "retreat does not erase the previous start deadline");
      require(step(c, 20, true) == Action.BLOCK, "combat recovers without retoggling");
      c.pauseCycle(); require(step(c, 21, true) == Action.RELEASE, "pause preserves deadlines");
      require(step(c, 0, true) == Action.BLOCK, "new world clock forgets old deadlines");
      c.configureConservative(false); require(step(c, 1, true) == Action.BLOCK, "legacy opt-out is explicit");
      c = new LagBlockCycle(); c.configureConservative(true);
      c.step(0, ns(0), true, true, false, true, false, 3, 100, 8);
      c.step(3, ns(150), true, true, false, true, false, 3, 100, 8);
      c.step(5, ns(250), true, false, false, true, true, 3, 100, 8);
      step(c, 6, false); c.pauseCycle();
      for (int t = 10; t < 13; t++) require(step(c, t, true) == Action.RELEASE, "losing a target preserves a configured cooldown longer than the start throttle");
      require(step(c, 13, true) == Action.BLOCK, "longer configured cooldown expires normally");
      System.out.println("Conservative LagBlock: " + checks + " passed, 0 failed");
   }
   private static Action step(LagBlockCycle c, int tick, boolean threat) {
      return c.step(tick, ns(tick * 50), threat, true, false, true, false, 8, 250, 1);
   }
   private static long ns(long ms) { return ms * 1000000L; }
   private static void require(boolean ok, String why) { if (!ok) throw new AssertionError(why); checks++; }
}

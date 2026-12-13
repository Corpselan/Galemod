package gale.devtest;

import gale.engine.utils.combat.AdaptiveBlockCycle;
import gale.engine.utils.combat.AdaptiveBlockCycle.Phase;

/** Black-box scheduling invariants; standard Java only, no Minecraft, AWT or window creation. */
public final class AdaptiveBlockRegressionTest {
   private static int checks;
   private static final int[] A = {1}, BOTH = {1, 2}, NONE = {};

   public static void main(String[] args) {
      prevention(); geometryJitter(); phasesAndOutput(); clickPhaseLiveness(); prediction(); independentAttackers(); damage(); robustness();
      System.out.println("Adaptive AutoBlock regression: " + checks + " passed, 0 failed");
   }

   private static void clickPhaseLiveness() {
      for (int period = 2; period <= 3; period++) for (int clickPhase = 0; clickPhase < period; clickPhase++) {
         AdaptiveBlockCycle c = new AdaptiveBlockCycle();
         int executed = 0;
         for (int tick = 0; tick < 400; tick++) {
            if (tick % 4 == 0) c.recordSwing(1, tick);
            boolean requested = tick % period == clickPhase;
            step(c, tick, A, requested, 5, 1, 2, 4, 3, true);
            if (requested && c.allowsAttack()) executed++;
         }
         require(executed > 10, "periodic fresh clicks cannot permanently miss every output window");
      }
   }

   private static void prevention() {
      AdaptiveBlockCycle c = new AdaptiveBlockCycle();
      step(c, 0, A, false, 5, 1, 2, 1, 0, true);
      require(c.isBlocking(), "entering a new danger admits one preventive window");
      step(c, 1, A, false, 5, 1, 2, 1, 0, true);
      require(c.isBlocking(), "the preventive window covers its configured duration");
      step(c, 2, A, false, 5, 1, 2, 1, 0, true);
      require(c.getPhase() == Phase.RELEASE && !c.allowsAttack(), "prevention expires into an actual release phase");
      boolean restarted = false;
      for (int tick = 3; tick < 100; tick++) {
         step(c, tick, A, false, 5, 1, 2, 4, 3, true); restarted |= c.isBlocking();
      }
      require(!restarted, "idle proximity and a later high ping cannot repeat the initial prevention");
      for (int tick = 100; tick < 105; tick++) step(c, tick, NONE, false, 5, 1, 2, 1, 0, true);
      step(c, 105, A, false, 5, 1, 2, 1, 0, true);
      require(c.isBlocking(), "leaving and freshly re-entering can create a new preventive window");
      c.reset(); step(c, 0, A, false, 5, 1, 0, 4, 3, true);
      require(!c.isBlocking(), "zero preventive duration is not re-enabled by ping padding");
   }

   private static void geometryJitter() {
      AdaptiveBlockCycle c = new AdaptiveBlockCycle();
      int blocked = 0;
      for (int tick = 0; tick <= 100; tick++) {
         step(c, tick, tick % 2 == 0 ? A : NONE, false, 5, 1, 2, 4, 3, true);
         if (c.isBlocking()) blocked++;
      }
      require(blocked == 1, "one-tick geometry flicker cannot repeat prevention over a hundred idle ticks");
      require(c.getTrackedThreatCount() == 1 && c.getPreventionLedgerSize() == 1,
         "a briefly obscured enemy loses attack timing but retains its consumed prevention entry");
      c.recordSwing(1, 101); step(c, 101, A, false, 5, 1, 2, 1, 0, false);
      require(c.isBlocking(), "a fresh real swing can still confirm danger without rearming prevention");
      for (int tick = 102; tick <= 110; tick++) step(c, tick, A, false, 5, 1, 2, 1, 0, false);
      for (int tick = 111; tick <= 114; tick++) step(c, tick, NONE, false, 5, 1, 2, 1, 0, false);
      step(c, 115, A, false, 5, 1, 2, 1, 0, false);
      require(c.isBlocking(), "four fully absent ticks allow a genuinely new preventive encounter");

      c.reset(); step(c, 0, A, false, 5, 1, 2, 1, 0, false);
      c.step(1, A, false, false, 5, 1, 2, 1, 0, false);
      step(c, 2, A, false, 5, 1, 2, 1, 0, false);
      require(!c.isBlocking(), "brief permission toggles are not proof that the same enemy left danger");

      c.reset();
      boolean bounded = true;
      for (int tick = 0; tick < 500; tick++) {
         step(c, tick, new int[]{1000 + tick}, false, 5, 1, 2, 1, 0, false);
         bounded &= c.getPreventionLedgerSize() <= 128;
      }
      require(bounded, "rapidly changing entity IDs cannot grow the prevention ledger without a bound");
      for (int tick = 500; tick <= 702; tick++) step(c, tick, NONE, false, 5, 1, 2, 1, 0, false);
      require(c.getPreventionLedgerSize() == 0, "long-absent prevention entries are evicted");

      c.reset();
      int[] crowded = new int[128];
      for (int i = 0; i < crowded.length; i++) crowded[i] = 100 + i;
      for (int tick = 0; tick <= 8; tick++) step(c, tick, crowded, false, 5, 1, 2, 1, 0, false);
      int[] overflow = new int[129]; System.arraycopy(crowded, 0, overflow, 0, crowded.length); overflow[128] = 9999;
      for (int tick = 9; tick <= 15; tick++) step(c, tick, overflow, false, 5, 1, 2, 4, 3, false);
      require(!c.isBlocking() && c.getPreventionLedgerSize() == 128,
         "a saturated ledger does not evict nearby enemies to cycle fresh prevention");
      c.recordSwing(9999, 16); step(c, 16, overflow, false, 5, 1, 2, 1, 0, false);
      require(c.isBlocking(), "ledger saturation never suppresses a qualified actual swing");
      c.reset(); step(c, 0, A, false, 5, 1, 2, 1, 0, false);
      require(c.isBlocking() && c.getPreventionLedgerSize() == 1, "explicit world reset clears prevention consumption");
   }

   private static void phasesAndOutput() {
      AdaptiveBlockCycle c = new AdaptiveBlockCycle();
      int blocked = 0, opportunities = 0, longest = 0, streak = 0;
      Phase previous = Phase.IDLE;
      for (int tick = 0; tick < 180; tick++) {
         c.recordSwing(1, tick);
         step(c, tick, A, true, 5, 0, 2, 1000, 1000, true);
         if (c.isBlocking()) { blocked++; streak++; longest = Math.max(longest, streak); }
         else streak = 0;
         if (c.hasAttackOpportunity()) opportunities++;
         if (previous == Phase.RELEASE) require(c.getPhase() != Phase.BLOCK,
            "zero requested release cannot skip the attack/recovery boundary");
         if (c.getPhase() == Phase.RELEASE) require(!c.allowsAttack(), "release tick never admits an attack");
         previous = c.getPhase();
      }
      require(blocked > 60 && opportunities >= 10, "continuous attacks and continuous input preserve both protection and output");
      require(longest <= 8, "extreme ping cannot extend continuous blocking past base hold plus three ticks");
      require(c.getHoldLimitTicks() <= 8, "the exposed hold limit is also bounded");

      c.reset(); c.recordSwing(1, 0);
      step(c, 0, A, false, 5, 3, 2, 0, 0, false);
      step(c, 2, A, true, 5, 3, 2, 0, 0, false);
      require(c.getPhase() == Phase.RELEASE, "expired threat starts release even if an attack is requested");
      step(c, 3, A, true, 5, 3, 2, 0, 0, false);
      step(c, 4, A, true, 5, 3, 2, 0, 0, false);
      require(c.getPhase() == Phase.RELEASE && !c.allowsAttack(), "configured multi-tick release is respected");
      step(c, 5, A, true, 5, 3, 2, 0, 0, false);
      require(c.hasAttackOpportunity(), "a finite release reaches the output window");

      c.reset(); c.recordSwing(1, 0);
      step(c, 0, A, false, 5, 1, 0, 0, 3, false);
      step(c, 1, A, true, 1, 1, 0, 0, 0, false);
      require(!c.isBlocking(), "lowering the hold cap can shorten an already-running hold");
   }

   private static void prediction() {
      AdaptiveBlockCycle stable = new AdaptiveBlockCycle();
      AdaptiveBlockCycle irregular = new AdaptiveBlockCycle();
      for (int tick = 0; tick <= 24; tick++) {
         if (tick % 8 == 0) stable.recordSwing(1, tick);
         if (tick == 0 || tick == 3 || tick == 15 || tick == 24) irregular.recordSwing(1, tick);
         step(stable, tick, A, false, 5, 1, 0, 2, 0, true);
         step(irregular, tick, A, false, 5, 1, 0, 2, 0, true);
      }
      for (int tick = 25; tick <= 30; tick++) {
         step(stable, tick, A, false, 5, 1, 0, 2, 0, true);
         step(irregular, tick, A, false, 5, 1, 0, 2, 0, true);
      }
      require(stable.isBlocking() && !irregular.isBlocking(), "only a stable observed rhythm gets a bounded next-swing prediction");
      boolean lateRestart = false;
      for (int tick = 31; tick < 100; tick++) {
         step(stable, tick, A, false, 5, 1, 0, 100, 100, true);
         if (tick > 36) lateRestart |= stable.isBlocking();
      }
      require(!lateRestart, "one missed prediction expires instead of repeatedly forecasting an idle enemy");

      AdaptiveBlockCycle fixed = new AdaptiveBlockCycle();
      for (int tick = 0; tick <= 24; tick++) {
         if (tick % 8 == 0) fixed.recordSwing(1, tick);
         step(fixed, tick, A, false, 5, 1, 0, 0, 0, true);
      }
      for (int tick = 25; tick <= 29; tick++) step(fixed, tick, A, false, 5, 1, 0, 4, 3, true);
      require(!fixed.isBlocking(), "a ping jump cannot pull an already-planned future prediction earlier");
      step(fixed, 32, A, false, 5, 1, 0, 4, 3, true);
      require(fixed.isBlocking(), "a prediction may still execute at its originally planned time");

      AdaptiveBlockCycle disabled = new AdaptiveBlockCycle();
      for (int tick = 0; tick <= 35; tick++) {
         if (tick <= 24 && tick % 8 == 0) disabled.recordSwing(1, tick);
         step(disabled, tick, A, false, 5, 1, 0, 4, 3, false);
      }
      require(!disabled.isBlocking(), "prediction disabled never extrapolates a next swing");
   }

   private static void independentAttackers() {
      AdaptiveBlockCycle c = new AdaptiveBlockCycle();
      c.recordSwing(1, 0); step(c, 0, BOTH, false, 5, 1, 0, 0, 0, false);
      step(c, 1, BOTH, false, 5, 1, 0, 0, 0, false);
      c.recordSwing(2, 2); step(c, 2, BOTH, false, 5, 1, 0, 0, 0, false);
      require(c.isBlocking(), "another attacker's new swing retains coverage when the first signal expires");
      step(c, 3, new int[]{2}, false, 5, 1, 0, 0, 0, false);
      require(c.isBlocking() && c.getTrackedThreatCount() == 1, "removing one attacker preserves the other attacker independently");
      step(c, 4, NONE, false, 5, 1, 0, 4, 3, true);
      require(!c.isBlocking() && c.getTrackedThreatCount() == 0, "losing all geometry-qualified threats clears their timing");
      for (int tick = 5; tick < 8; tick++) step(c, tick, NONE, false, 5, 1, 0, 4, 3, true);
      step(c, 8, new int[]{2}, false, 5, 1, 0, 4, 3, true);
      require(!c.isBlocking(), "re-entry without prevention does not resurrect the previous attacker's swing");
   }

   private static void damage() {
      AdaptiveBlockCycle c = new AdaptiveBlockCycle();
      c.recordDamage(0); step(c, 0, A, false, 8, 1, 0, 4, 3, true);
      require(!c.isBlocking() && c.getDamageIntervalTicks() == 0, "damage without a known real swing cannot open a session");
      for (int tick = 1; tick <= 30; tick++) {
         c.recordSwing(1, tick);
         if (tick % 10 == 0) c.recordDamage(tick);
         step(c, tick, A, true, 8, 1, 0, 2, 0, true);
      }
      require(c.getDamageIntervalTicks() == 10, "three attributable damage observations establish a finite damage cadence");
      boolean offeredAfterDamage = c.hasAttackOpportunity() || c.getPhase() == Phase.RELEASE;
      for (int tick = 31; tick <= 33; tick++) {
         c.recordSwing(1, tick); step(c, tick, A, true, 8, 1, 0, 2, 0, true);
         offeredAfterDamage |= c.hasAttackOpportunity() || c.getPhase() == Phase.RELEASE;
      }
      require(offeredAfterDamage, "sustained fast swings can still yield output near an observed damage-cycle gap");
      for (int tick = 34; tick <= 60; tick++) {
         c.recordDamage(tick); step(c, tick, A, false, 8, 1, 0, 4, 3, true);
      }
      require(!c.isBlocking(), "later damage notifications never renew a stopped attacker's block window");
      c.reset();
      for (int tick = 0; tick <= 20; tick++) {
         c.recordSwing(1, tick); c.recordSwing(2, tick);
         if (tick % 10 == 0) c.recordDamage(tick);
         step(c, tick, BOTH, false, 5, 1, 0, 1, 0, true);
      }
      require(c.getDamageIntervalTicks() == 0, "ambiguous multi-attacker damage is not assigned a false safe cadence");
   }

   private static void robustness() {
      AdaptiveBlockCycle c = new AdaptiveBlockCycle();
      c.recordSwing(1, 100); step(c, 100, A, false, 5, 1, 0, 1, 3, true);
      step(c, 100, A, true, 5, 1, 0, 1, 3, true);
      require(c.isBlocking() && c.getHoldTicks() == 0, "duplicate processing within one tick cannot consume the hold");
      step(c, 101, A, false, 5, 1, 0, 1, 3, true);
      c.step(101, A, false, true, 5, 1, 0, 1, 3, true);
      require(!c.isBlocking() && !c.allowsAttack() && c.getTrackedThreatCount() == 0, "permission loss immediately clears state even within the same tick");
      step(c, 102, A, false, 5, 1, 0, 1, 3, true);
      require(!c.isBlocking(), "permission recovery does not recover a discarded swing");
      c.recordSwing(1, 1); step(c, 1, A, false, 5, 1, 0, 1, 0, true);
      require(c.isBlocking(), "clock rollback discards old timing and permits only the new signal");
      step(c, 50, A, false, Integer.MAX_VALUE, Integer.MIN_VALUE, 0,
         Double.POSITIVE_INFINITY, Double.NaN, true);
      require(!c.isBlocking() && c.getPhase() == Phase.RELEASE, "large clock gaps expire coverage while preserving a release boundary");
      c.reset();
      step(c, Integer.MAX_VALUE - 1, A, false, 5, 1, 2, 4, 3, true);
      step(c, Integer.MAX_VALUE, A, false, 5, 1, 2, 4, 3, true);
      require(c.isBlocking(), "near-overflow tick deadlines use wide arithmetic");
      c.reset(); require(!c.isBlocking() && !c.allowsAttack() && c.getTrackedThreatCount() == 0, "explicit reset clears all ownership and timing");
   }

   private static void step(AdaptiveBlockCycle c, int tick, int[] ids, boolean attack, int hold,
         int release, int preblock, double lead, double padding, boolean predict) {
      c.step(tick, ids, true, attack, hold, release, preblock, lead, padding, predict);
   }

   private static void require(boolean condition, String message) {
      if (!condition) throw new AssertionError(message);
      checks++;
   }
}

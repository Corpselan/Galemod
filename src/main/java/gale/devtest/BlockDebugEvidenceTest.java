package gale.devtest;

import gale.engine.utils.combat.BlockDebugTracker;
import gale.engine.utils.combat.BlockUseTimeline;

/** Classification and uncertainty use known synthetic observations, without loading Minecraft or a Display. */
public final class BlockDebugEvidenceTest {
   private static int checks;
   private static long ns(long ms) { return ms * 1000000L; }
   public static void main(String[] args) {
      for (int ping : new int[]{0, 30, 70, 200, 500, 1000}) for (int processDelay : new int[]{0, 300, 800}) {
         BlockUseTimeline timeline = new BlockUseTimeline(); timeline.record(ns(1000), true); timeline.record(ns(1500), false);
         for (int sendTime : new int[]{1200, 1490, 1500, 1510, 1700}) {
            BlockDebugTracker tracker = new BlockDebugTracker(timeline);
            long wire = ns(sendTime + ping), applied = wire + ns(processDelay);
            tracker.baselineHealth(20); tracker.health(wire + ns(10), 14, true);
            tracker.swing(7, wire - ns(10)); tracker.snapshot(wire, new int[]{7}, false, false);
            tracker.hurt(wire, applied, ping, 25, true);
            tracker.flush(applied + ns(149)); require(tracker.pending() == 1, "wait for late swing/health evidence");
            tracker.flush(applied + ns(151));
            require(tracker.melee() == 1 && tracker.sourceUnknown() == 0, "correlated damage is a melee sample");
            if (sendTime == 1200) require(tracker.blocked() == 1 && tracker.released() == 0, "inbound processing delay cannot shift a blocked hit into a release");
            else if (sendTime == 1700) require(tracker.released() == 1 && tracker.blocked() == 0, "a stable released interval remains a miss");
            else require(tracker.uncertain() == 1 && tracker.blocked() == 0 && tracker.released() == 0, "boundary samples are unknown, never a confident success/failure");
            require(tracker.received() == tracker.melee() + tracker.sourceUnknown() + tracker.excluded() + tracker.pending(), "every received status remains accounted for");
         }
      }
      BlockUseTimeline timeline = new BlockUseTimeline(); timeline.record(ns(0), true);
      BlockDebugTracker idle = sample(timeline, true, false, false, false);
      require(idle.sourceUnknown() == 1 && idle.melee() == 0, "an idle nearby player alone is not melee evidence");
      BlockDebugTracker fall = sample(timeline, true, true, false, false);
      require(fall.excluded() == 1 && fall.blocked() == 0, "fall/fire/projectile evidence without a matching attacker is excluded");
      BlockDebugTracker mixed = sample(timeline, true, true, true, true);
      require(mixed.sourceUnknown() == 1 && mixed.melee() == 0, "simultaneous environmental and melee clues stay source-ambiguous");
      BlockDebugTracker fakeAnimation = sample(timeline, false, false, true, true);
      require(fakeAnimation.sourceUnknown() == 1 && fakeAnimation.blocked() == 0, "hurt animation without matched health/absorption loss is not counted as a blocked hit");
      BlockDebugTracker blockedRay = sample(timeline, true, false, true, false);
      require(blockedRay.sourceUnknown() == 1 && blockedRay.melee() == 0, "swing without valid geometry does not identify an attacker");
      BlockDebugTracker lostWire = new BlockDebugTracker(timeline);
      lostWire.baselineHealth(20); lostWire.health(ns(1000), 14, true); lostWire.swing(7, ns(990)); lostWire.snapshot(ns(1000), new int[]{7}, false, true);
      lostWire.hurt(ns(1000), ns(2000), 50, 25, false); lostWire.flush(ns(2200));
      require(lostWire.sourceUnknown() == 1 && lostWire.blocked() == 0, "missing original arrival time is not guessed as zero delay");

      BlockDebugTracker absorption = new BlockDebugTracker(timeline);
      absorption.absorption(ns(0), 8, true); absorption.absorption(ns(1000), 4, true);
      absorption.swing(7, ns(990)); absorption.snapshot(ns(1000), new int[]{7}, false, true);
      absorption.hurt(ns(1000), ns(1000), 50, 25, true); absorption.flush(ns(1200));
      require(absorption.melee() == 1 && absorption.blocked() == 1, "golden-heart loss can confirm actual damage without red-health loss");
      BlockDebugTracker coalesced = new BlockDebugTracker(timeline);
      coalesced.baselineHealth(20); coalesced.health(ns(1000), 10, true);
      coalesced.swing(7, ns(990)); coalesced.snapshot(ns(1000), new int[]{7}, false, true);
      coalesced.hurt(ns(1000), ns(1000), 50, 25, true); coalesced.hurt(ns(1040), ns(1040), 50, 25, true);
      coalesced.flush(ns(1250));
      require(coalesced.sourceUnknown() == 2 && coalesced.melee() == 0, "one health update cannot be reused to confirm two separate hurt statuses");
      BlockDebugTracker lateSwing = new BlockDebugTracker(timeline);
      lateSwing.baselineHealth(20); lateSwing.health(ns(1010), 14, true); lateSwing.snapshot(ns(1000), new int[]{7}, false, false);
      lateSwing.hurt(ns(1000), ns(1000), 50, 25, true); lateSwing.swing(7, ns(1050)); lateSwing.flush(ns(1200));
      require(lateSwing.melee() == 1, "a slightly later swing packet can be correlated without changing the hurt timestamp");
      lateSwing.hurt(ns(2000), ns(2000), 50, 25, false); lateSwing.flush(ns(2200));
      require(lateSwing.summary()[1].contains("50–100%") && lateSwing.summary()[2].contains("50%"), "unknown-source observations widen the range and reduce coverage instead of reporting a bare 100 percent");
      lateSwing.resetCounts(); require(lateSwing.received() == 0 && lateSwing.pending() == 0, "reset clears counts and pending work");
      require(timeline.atHurt(ns(1000), 50) == BlockUseTimeline.State.BLOCKING, "a statistics reset preserves outgoing state history");
      lateSwing.resetWorld(); timeline.reset(); require(timeline.estimateAtHurt(ns(2000), 50, 25) == BlockUseTimeline.State.UNKNOWN, "world change forgets prior state");
      BlockDebugTracker bounded = new BlockDebugTracker(timeline);
      for (int i = 0; i < 1000; i++) bounded.hurt(ns(i), ns(i), -1, 25, false);
      require(bounded.pending() <= 64 && bounded.received() == bounded.pending() + bounded.sourceUnknown(), "a paused consumer is bounded and never silently loses observations");
      System.out.println("BlockDebug evidence/uncertainty: " + checks + " passed, 0 failed");
   }
   private static BlockDebugTracker sample(BlockUseTimeline timeline, boolean loss, boolean hazard, boolean swing, boolean geometry) {
      BlockDebugTracker tracker = new BlockDebugTracker(timeline);
      tracker.baselineHealth(20); if (loss) tracker.health(ns(1010), 14, true);
      if (swing) tracker.swing(7, ns(990));
      tracker.snapshot(ns(1000), geometry ? new int[]{7} : new int[0], hazard, true);
      tracker.hurt(ns(1000), ns(1000), 50, 25, true); tracker.flush(ns(1200)); return tracker;
   }
   private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); checks++; }
}

package gale.devtest;

import gale.engine.utils.combat.BlockLatencyTiming;
import gale.engine.utils.combat.BlockUseTimeline;
import gale.engine.utils.combat.LagBlockCycle;
import gale.engine.utils.combat.LagBlockCycle.Action;
import gale.engine.utils.combat.LagBlockCycle.Phase;

public final class LagBlockCycleTest {
   private static int checks;
   public static void main(String[] args) {
      for (int ping : new int[]{0, 30, 50, 100, 200, 300, 500, 1000}) {
         BlockLatencyTiming latency = new BlockLatencyTiming();
         latency.sample(0, ping);
         int lag = latency.lagWindowMillis(100, true);
         require(lag >= 50 && lag <= 100, "bounded auto lag at " + ping);
         require(latency.lagWindowMillis(100, false) == 100, "manual setting preserved");
         LagBlockCycle c = new LagBlockCycle();
         for (int tick = 0; tick < 3; tick++) require(step(c, tick, true, tick > 0, false, true, false, lag) == Action.BLOCK, "hold " + ping);
         require(step(c, 3, true, true, false, true, false, lag) == Action.START_LAG, "only actual block enters lag");
         long remaining = c.remainingMillis(150000000L);
         c.step(3, 151000000L, true, false, false, true, true, 3, 250, 1);
         require(c.remainingMillis(151000000L) <= remaining, "same tick cannot extend deadline");
         c.step(4, 150000000L + lag * 1000000L, true, false, false, true, true, 3, 250, 1);
         require(c.getPhase() == Phase.COOLDOWN, "ping changes cannot renew a running window");
         c.reset(); step(c, 0, true, false, false, true, false, lag);
         require(step(c, 3, true, false, false, true, false, lag) == Action.RELEASE && c.getPhase() == Phase.COOLDOWN, "failed start never delays packets");
         c.reset(); step(c, 0, true, true, false, true, false, lag);
         require(step(c, 3, true, true, true, true, false, lag) == Action.RELEASE, "slot reblock must finish first");
         c.reset(); step(c, 0, true, true, false, true, false, lag);
         require(step(c, 3, true, true, false, false, false, lag) == Action.RELEASE, "foreign hold prevents lag");
         c.reset(); step(c, 0, true, true, false, true, false, lag); step(c, 3, true, true, false, true, false, lag);
         step(c, 4, true, false, false, true, false, lag);
         require(c.getPhase() == Phase.COOLDOWN, "attack flush ends lag on next tick");
         require(step(c, 5, false, false, false, true, false, lag) == Action.RELEASE && c.getPhase() == Phase.IDLE, "lost threat resets");
         c.reset(); step(c, 100, true, true, false, true, false, lag);
         require(step(c, 0, true, true, false, true, false, lag) == Action.BLOCK, "new clock does not inherit hold age");
      }
      BlockUseTimeline timeline = new BlockUseTimeline();
      for (int rtt : new int[]{0, 30, 200, 500}) {
         timeline.reset(); timeline.record(ns(1000), true); timeline.record(ns(1300), false);
         require(timeline.atHurt(ns(1100 + rtt), rtt) == BlockUseTimeline.State.BLOCKING, "hurt is aligned by RTT");
         require(timeline.atHurt(ns(1400 + rtt), rtt) == BlockUseTimeline.State.RELEASED, "release arrives before later hurt");
         require(timeline.atHurt(ns(900 + rtt), rtt) == BlockUseTimeline.State.UNKNOWN, "prehistory is unknown");
      }
      require(timeline.atHurt(ns(1500), -1) == BlockUseTimeline.State.UNKNOWN, "missing ping is not claimed");
      timeline.reset(); require(timeline.atHurt(ns(1500), 0) == BlockUseTimeline.State.UNKNOWN, "connection reset forgets state");
      for (int i = 0; i < 10000; i++) timeline.record(ns(i * 10), i % 2 == 0);
      require(timeline.atHurt(ns(0), 0) == BlockUseTimeline.State.UNKNOWN, "old bounded history is discarded");
      require(timeline.atHurt(ns(99990), 0) == BlockUseTimeline.State.RELEASED, "bounded history retains current state");
      System.out.println("LagBlock cycle/timeline: " + checks + " passed, 0 failed");
   }
   private static long ns(long ms) { return ms * 1000000L; }
   private static Action step(LagBlockCycle c, int tick, boolean threat, boolean using, boolean reblock, boolean ready, boolean holding, int lag) {
      return c.step(tick, tick * 50000000L, threat, using, reblock, ready, holding, 3, lag, 1);
   }
   private static void require(boolean ok, String message) { if (!ok) throw new AssertionError(message); checks++; }
}

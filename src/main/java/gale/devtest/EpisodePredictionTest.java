package gale.devtest;

import gale.engine.utils.combat.CombatImpactTiming;
import gale.engine.utils.combat.LagBlockCycle;

/** Episode restarts are finite forecasts, not synthetic swing or damage observations. */
public final class EpisodePredictionTest {
   private static int checks;
   public static void main(String[] args) {
      CombatImpactTiming timing = new CombatImpactTiming();
      for (int start : new int[]{0, 24, 48}) for (int t = start; t <= start + 10; t += 2) {
         timing.swing(t); if (t == start || t == start + 10) timing.damage(t);
      }
      require(timing.reliable(58) && timing.period() == 10, "a pause does not pollute the learned intra-episode hit period");
      timing.prepareEpisodeForecast(0, 0);
      for (int rtt : new int[]{0, 1, 4, 6, 10, 12}) {
         CombatImpactTiming candidate = sample(); candidate.prepareEpisodeForecast(rtt, 1);
         int windows = 0, ticks = 0; boolean before = false;
         for (int t = 59; t < 300; t++) {
            boolean risk = candidate.episodeRisk(t);
            if (risk) { ticks++; if (!before) windows++; }
            before = risk;
         }
         require(windows <= 1 && ticks <= 8, "one missed prediction never creates another future window");
         require(!candidate.episodeRisk(90), "restart protection has a fixed expiry after the last real signal");
      }
      int laterWindows = 0; boolean previous = false;
      for (int t = 59; t < 140; t++) {
         timing.prepareEpisodeForecast(t % 2 == 0 ? 12 : 0, 2);
         boolean risk = timing.episodeRisk(t);
         if (risk && !previous) laterWindows++;
         previous = risk;
      }
      require(laterWindows == 1, "Ping oscillation cannot revive the already frozen forecast");
      require(!timing.episodeRisk(140), "debug reads cannot move the deadline");
      CombatImpactTiming irregular = new CombatImpactTiming();
      for (int start : new int[]{0, 24, 55, 80}) for (int t = start; t < start + 8; t += 2) irregular.swing(t);
      irregular.prepareEpisodeForecast(0, 0);
      boolean invented = false;
      for (int t = 87; t < 150; t++) invented |= irregular.episodeRisk(t);
      require(!invented, "irregular stopping intervals are not treated as a reliable restart rhythm");
      CombatImpactTiming slow = new CombatImpactTiming();
      for (int t = 0; t < 100; t += 5) slow.swing(t);
      slow.prepareEpisodeForecast(0, 0);
      boolean falseEpisode = false;
      for (int t = 100; t < 150; t++) falseEpisode |= slow.episodeRisk(t);
      require(!falseEpisode, "ordinary slow attacks are not each classified as a new episode");

      LagBlockCycle lag = new LagBlockCycle(); lag.configureTiming(true, 6, 0);
      boolean use = false, sawForecast = false;
      int lastSwing = -1000, longest = 0, streak = 0;
      for (int t = 0; t < 110; t++) {
         if (t <= 58 && t % 24 <= 10 && t % 2 == 0) { lag.recordSwing(1, t); lastSwing = t; }
         lag.configureTiming(true, 6, 0);
         lag.setNearbyIds(t, new int[]{1});
         boolean active = t - lastSwing <= 6;
         lag.setDangerIds(t, active ? new int[]{1} : new int[0]);
         boolean prediction = lag.hasEpisodeRisk(t);
         LagBlockCycle.Action action = lag.step(t, t * 50000000L, active, use, false, true, false, 3, 50, 1);
         if (!active && prediction && action == LagBlockCycle.Action.BLOCK) sawForecast = true;
         use = action == LagBlockCycle.Action.BLOCK;
         if (use) { streak++; longest = Math.max(longest, streak); } else streak = 0;
      }
      require(sawForecast, "LagBlock retains qualified nearby history across an inactive guard gap");
      require(longest <= 8 && lag.getPhase() == LagBlockCycle.Phase.IDLE, "a missed restart returns to idle without indefinite blocking");
      lag.reset(); lag.configureTiming(true, 6, 0);
      for (int start : new int[]{0, 24, 48}) for (int t = start; t <= start + 10; t += 2) lag.recordSwing(1, t);
      lag.configureTiming(true, 6, 0);
      lag.setNearbyIds(64, new int[]{1}); require(lag.hasEpisodeRisk(64), "a qualified nearby attacker can have one pending restart");
      require(lag.getTimingStatus().contains("restart"), "debug reads the current observation clock before an active step");
      lag.configureRestartPrediction(false); require(!lag.hasEpisodeRisk(64), "the new prediction can be disabled independently");
      lag.configureRestartPrediction(true); lag.setNearbyIds(90, new int[]{1}); lag.pauseCycle();
      require(!lag.getTimingStatus().contains("restart"), "idle debug status clears an expired forecast without advancing the cycle");
      lag.setNearbyIds(90, new int[0]);
      require(!lag.hasEpisodeRisk(64), "lost geometry invalidates the pending forecast immediately");
      System.out.println("Episode prediction: " + checks + " passed, 0 failed");
   }
   private static CombatImpactTiming sample() {
      CombatImpactTiming value = new CombatImpactTiming();
      for (int start : new int[]{0, 24, 48}) for (int t = start; t <= start + 10; t += 2) {
         value.swing(t); if (t == start || t == start + 10) value.damage(t);
      }
      return value;
   }
   private static void require(boolean ok, String name) { if (!ok) throw new AssertionError(name); checks++; }
}

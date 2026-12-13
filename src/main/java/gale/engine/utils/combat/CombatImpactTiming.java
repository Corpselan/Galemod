package gale.engine.utils.combat;

import java.util.Arrays;

/** Observed damaging-hit phase, distinct from swing CPS. Never starts a combat session on its own. */
public final class CombatImpactTiming {
   private static final int NONE = Integer.MIN_VALUE;
   private final int[] swings = new int[5], damages = new int[5];
   private int lastSwing = NONE, lastDamage = NONE, swingCount, swingIndex, damageCount, damageIndex;
   private final int[] episodes = new int[4];
   private int episodeStart = NONE, episodeCount, episodeIndex;
   private int preparedEpisode = NONE;
   private boolean forecastReady;
   private double expectedRestart, forecastStart, forecastEnd;

   public void swing(int tick) {
      if (lastSwing == tick) return;
      long interval = (long)tick - lastSwing;
      boolean resumed = swingCount >= 2 && lastSwing != NONE && interval > Math.max(4, median(swings, swingCount) * 2 + 2);
      if (lastSwing == NONE || interval < 0 || interval > 40) {
         swingCount = swingIndex = damageCount = damageIndex = episodeCount = episodeIndex = 0;
         lastDamage = NONE; episodeStart = tick; preparedEpisode = NONE; forecastReady = false;
      } else if (resumed) {
         long length = (long)tick - episodeStart;
         if (length >= 8 && length <= 120) {
            episodes[episodeIndex++ % episodes.length] = (int)length;
            episodeCount = Math.min(episodes.length, episodeCount + 1);
         } else episodeCount = episodeIndex = 0;
         episodeStart = tick;
         // The pause is not an attack-CPS sample and not an intra-episode damage interval.
      } else {
         swings[swingIndex++ % swings.length] = (int)interval;
         swingCount = Math.min(swings.length, swingCount + 1);
      }
      lastSwing = tick;
   }
   public void damage(int tick) {
      if (lastSwing == NONE || (long)tick - lastSwing < 0 || (long)tick - lastSwing > 3 || lastDamage == tick) return;
      long interval = (long)tick - lastDamage;
      if (lastDamage != NONE && lastDamage >= episodeStart && interval >= 2 && interval <= 40) {
         damages[damageIndex++ % damages.length] = (int)interval; damageCount = Math.min(damages.length, damageCount + 1);
      } else if (lastDamage == NONE || lastDamage >= episodeStart) damageCount = damageIndex = 0;
      lastDamage = tick;
   }
   public boolean reliable(int tick) {
      if (damageCount < 2 || swingCount < 2 || lastSwing == NONE || lastDamage == NONE || lastDamage < episodeStart) return false;
      int period = median(damages, damageCount);
      int spread = spread(damages, damageCount);
      int swing = median(swings, swingCount);
      // Fresh swings are required. A hurt message never renews this expiry, nor forecasts endless idle hits.
      int expiry = Math.max(4, Math.min(20, swing * 2 + 2));
      return spread <= Math.max(2, period / 5) && tick >= lastSwing && (long)tick - lastSwing <= expiry
         && tick >= lastDamage && (long)tick - lastDamage <= period + 3;
   }
   public boolean provisionalRisk(int tick, double rttTicks, double jitterTicks) {
      if (lastDamage == NONE || lastSwing == NONE || lastDamage < episodeStart || tick < lastDamage || tick < lastSwing
            || (long)tick - lastDamage > 14 || (long)tick - lastSwing > 4) return false;
      // An early warning around ordinary hurt-resistance recovery, not a claim of invulnerability.
      double until = lastDamage + 10.0 - clamp(rttTicks, 12) - tick;
      return until >= -2.0 - clamp(jitterTicks, 1.5) && until <= 3.0 + clamp(jitterTicks, 2);
   }
   /** Freeze the next restart window once per observed episode; later Ping changes cannot revive it. */
   public void prepareEpisodeForecast(double rttTicks, double jitterTicks) {
      if (preparedEpisode == episodeStart) return;
      preparedEpisode = episodeStart; forecastReady = false;
      if (episodeCount < 2 || episodeStart == NONE) return;
      double period = mean(episodes, episodeCount);
      if (spread(episodes, episodeCount) > Math.max(3, period * 0.12)) return;
      expectedRestart = episodeStart + period;
      double command = expectedRestart - clamp(rttTicks, 12);
      forecastStart = command - 2.5 - clamp(jitterTicks, 2);
      forecastEnd = command + 1.5 + clamp(jitterTicks, 1.5);
      forecastReady = true;
   }

   /** One bounded forecast, never recursively advanced after a miss. This getter is read-only. */
   public boolean episodeRisk(int tick) {
      if (!forecastReady || lastSwing == NONE || tick < lastSwing) return false;
      // Do not reach across long idle gaps; prediction ends within 28t of the last real swing.
      if (expectedRestart - lastSwing > 24 || tick - (long)lastSwing < 4) return false;
      return tick >= forecastStart && tick <= forecastEnd;
   }

   public boolean risk(int commandTick, double rttTicks, double jitterTicks) {
      double period = mean(damages, damageCount);
      if (period <= 0) return true;
      double phase = positiveMod(commandTick + clamp(rttTicks, 12) - lastDamage, period);
      double before = Math.min(period * 0.4, 2.5 + clamp(jitterTicks, 2));
      double after = Math.min(3, 1.5 + clamp(jitterTicks, 1.5));
      return phase >= period - before || phase <= after;
   }
   public boolean quietFor(int commandTick, int ticks, double rttTicks, double jitterTicks) {
      for (int offset = 0; offset <= Math.max(0, ticks); offset++) if (risk(commandTick + offset, rttTicks, jitterTicks)) return false;
      return true;
   }
   public int period() { return damageCount >= 2 ? median(damages, damageCount) : 0; }
   private static double mean(int[] values, int count) { double sum = 0; for (int i = 0; i < count; i++) sum += values[i]; return count == 0 ? 0 : sum / count; }
   private static double positiveMod(double value, double period) { return (value % period + period) % period; }
   private static double clamp(double value, double max) { return Double.isNaN(value) ? 0 : Math.max(0, Math.min(max, value)); }
   private static int median(int[] values, int count) { if (count == 0) return 0; int[] copy = Arrays.copyOf(values, count); Arrays.sort(copy); return copy[count / 2]; }
   private static int spread(int[] values, int count) { int min = Integer.MAX_VALUE, max = 0; for (int i = 0; i < count; i++) { min = Math.min(min, values[i]); max = Math.max(max, values[i]); } return max - min; }
}

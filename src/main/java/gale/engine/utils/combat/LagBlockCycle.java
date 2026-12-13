package gale.engine.utils.combat;

/** The live LagBlock scheduler, shared with deterministic transport/damage simulations. */
public final class LagBlockCycle {
   public enum Phase { IDLE, HOLD, LAG, COOLDOWN }
   public enum Action { BLOCK, START_LAG, RELEASE }
   private Phase phase = Phase.IDLE;
   private int holdStarted, lagStarted, cooldownUntil, lastTick = Integer.MIN_VALUE, lastObserved = Integer.MIN_VALUE;
   private long deadline;
   private boolean rhythmTiming, attackRequested;
   private boolean conservative;
   private long nextStartTick = Long.MIN_VALUE, retreatUntil = Long.MIN_VALUE;
   public void configureConservative(boolean enabled) {
      if (conservative != enabled) { reset(); conservative = enabled; }
   }
   /** Retreat does not identify the attacker or teach a damage rhythm. */
   public void retreat(int tick) {
      observeClock(tick);
      impacts.clear(); dangerIds = new int[0]; pauseCycle();
      retreatUntil = Math.max(retreatUntil, (long)tick + 4);
      nextStartTick = Math.max(nextStartTick, retreatUntil);
   }
   public boolean isRetreating(int tick) { return conservative && tick < retreatUntil; }
   public void setAttackRequested(boolean requested) { attackRequested = requested; }
   private double networkRtt, networkJitter;
   private final java.util.Map<Integer, CombatImpactTiming> impacts = new java.util.HashMap<>();
   private int[] dangerIds = new int[0];
   private long ambiguousUntil = Long.MIN_VALUE;
   private boolean nearbyContext;
   private boolean restartPrediction = true;
   public void configureRestartPrediction(boolean enabled) { restartPrediction = enabled; }
   public void setNearbyIds(int tick, int[] ids) {
      observeClock(tick); nearbyContext = true;
      java.util.Set<Integer> present = new java.util.HashSet<>();
      if (ids != null) for (int id : ids) present.add(id);
      impacts.keySet().retainAll(present);
   }
   public boolean episodeRisk(int id, int tick) {
      CombatImpactTiming timing = impacts.get(id);
      return !conservative && rhythmTiming && restartPrediction && tick >= ambiguousUntil && timing != null && timing.episodeRisk(tick);
   }
   public boolean hasEpisodeRisk(int tick) {
      for (int id : impacts.keySet()) if (episodeRisk(id, tick)) return true;
      return false;
   }
   public void pauseCycle() {
      if (conservative && (phase == Phase.HOLD || phase == Phase.LAG))
         nextStartTick = Math.max(nextStartTick, (long)lastObserved + 4);
      phase = Phase.IDLE; deadline = 0; attackRequested = false;
   }

   public void configureTiming(boolean enabled, double rttTicks, double jitterTicks) {
      rhythmTiming = enabled;
      networkRtt = Math.max(0, Math.min(12, rttTicks)); networkJitter = Math.max(0, Math.min(2, jitterTicks));
      for (CombatImpactTiming timing : impacts.values()) timing.prepareEpisodeForecast(networkRtt, networkJitter);
   }
   public void recordSwing(int id, int tick) {
      observeClock(tick);
      CombatImpactTiming timing = impacts.get(id);
      if (timing == null && impacts.size() < 128) { timing = new CombatImpactTiming(); impacts.put(id, timing); }
      if (timing != null) timing.swing(tick);
   }
   public void recordDamage(int id, int tick) { observeClock(tick); CombatImpactTiming timing = impacts.get(id); if (timing != null) timing.damage(tick); }
   public void setDangerIds(int[] ids) { setDangerIds(lastObserved == Integer.MIN_VALUE ? lastTick : lastObserved, ids); }
   public void setDangerIds(int tick, int[] ids) {
      observeClock(tick);
      if (ids != null && ids.length > 1) ambiguousUntil = (long)tick + 40;
      dangerIds = ids == null ? new int[0] : ids.clone();
      java.util.Set<Integer> present = new java.util.HashSet<>(); for (int id : dangerIds) present.add(id);
      if (!nearbyContext) impacts.keySet().retainAll(present);
   }
   private boolean allLearned(int tick) {
      if (!rhythmTiming || dangerIds.length != 1 || tick < ambiguousUntil) return false;
      for (int id : dangerIds) { CombatImpactTiming timing = impacts.get(id); if (timing == null || !timing.reliable(tick)) return false; }
      return true;
   }
   private boolean riskNow(int tick) {
      for (int id : dangerIds) { CombatImpactTiming timing = impacts.get(id); if (timing != null && timing.risk(tick, networkRtt, networkJitter)) return true; }
      return false;
   }
   private boolean deferRelease(int tick, int delayMs, int cooldownTicks) {
      if (!rhythmTiming || dangerIds.length != 1 || tick < ambiguousUntil) return false;
      if (hasEpisodeRisk(tick)) return true;
      int gap = Math.max(1, cooldownTicks) + 1;
      for (int id : dangerIds) {
         CombatImpactTiming timing = impacts.get(id);
         if (timing != null) {
            if (timing.reliable(tick) && !timing.quietFor(tick + 1, gap, networkRtt, networkJitter)) return true;
         }
      }
      return false;
   }

   public Action step(int tick, long now, boolean threat, boolean actuallyBlocking, boolean needsReblock,
         boolean queueReady, boolean queueHolding, int holdTicks, int delayMs, int cooldownTicks) {
      observeClock(tick);
      lastTick = tick;
      if (!threat && !hasEpisodeRisk(tick)) {
         if (nearbyContext || conservative) pauseCycle(); else reset();
         return Action.RELEASE;
      }
      if (isRetreating(tick)) { pauseCycle(); return Action.RELEASE; }
      if (phase == Phase.LAG) {
         if (now >= deadline || tick > lagStarted && !queueHolding) finish(tick, cooldownTicks);
         return Action.RELEASE;
      }
      if (phase == Phase.COOLDOWN) {
         if (tick < cooldownUntil) return Action.RELEASE;
         if (rhythmTiming && tick < ambiguousUntil && (long)tick < (long)cooldownUntil + 1 && !attackRequested) return Action.RELEASE;
         phase = Phase.IDLE;
      }
      boolean learned = !conservative && allLearned(tick);
      if (phase == Phase.IDLE) {
         if (conservative && tick < nextStartTick) return Action.RELEASE;
         if (learned && !riskNow(tick) && !hasEpisodeRisk(tick)) return Action.RELEASE;
         phase = Phase.HOLD; holdStarted = tick;
         if (conservative) nextStartTick = (long)tick + 10;
      }
      int baseHold = Math.max(1, Math.min(conservative ? 3 : 8, holdTicks));
      if (!conservative && rhythmTiming && tick < ambiguousUntil) baseHold = Math.min(8, baseHold + 1);
      long age = (long)tick - holdStarted;
      if (age >= (learned ? 1 : baseHold)) {
         if (!conservative && actuallyBlocking && !needsReblock && queueReady && age < (learned ? 8 : Math.min(8, baseHold + 3))
               && deferRelease(tick, delayMs, cooldownTicks)) return Action.BLOCK;
         if (!actuallyBlocking || needsReblock || !queueReady) { finish(tick, cooldownTicks); return Action.RELEASE; }
         phase = Phase.LAG; lagStarted = tick;
         deadline = now + Math.max(50, Math.min(conservative ? 100 : 250, delayMs)) * 1000000L;
         return Action.START_LAG;
      }
      return Action.BLOCK;
   }

   private void observeClock(int tick) {
      if (lastObserved != Integer.MIN_VALUE && tick < lastObserved) reset();
      lastObserved = tick;
   }
   private void finish(int tick, int cooldownTicks) {
      phase = Phase.COOLDOWN;
      cooldownUntil = tick + Math.max(conservative ? 4 : 1, Math.min(8, cooldownTicks));
      if (conservative) nextStartTick = Math.max(nextStartTick, cooldownUntil);
   }
   public void reset() { phase = Phase.IDLE; deadline = 0; lastTick = lastObserved = Integer.MIN_VALUE; impacts.clear(); dangerIds = new int[0]; ambiguousUntil = Long.MIN_VALUE; nearbyContext = false; attackRequested = false; nextStartTick = retreatUntil = Long.MIN_VALUE; }
   public String getTimingStatus() {
      if (conservative) return "conservative" + (isRetreating(lastObserved) ? " retreat" : "");
      int learned = 0; for (int id : dangerIds) { CombatImpactTiming t = impacts.get(id); if (t != null && t.reliable(lastObserved)) learned++; }
      return rhythmTiming ? "rhythm " + learned + "/" + dangerIds.length + (lastObserved < ambiguousUntil ? " group" : "") + (hasEpisodeRisk(lastObserved) ? " restart" : "") : "rhythm off";
   }
   public Phase getPhase() { return phase; }
   public long remainingMillis(long now) { return phase == Phase.LAG ? Math.max(0, (deadline - now) / 1000000L) : 0; }
}

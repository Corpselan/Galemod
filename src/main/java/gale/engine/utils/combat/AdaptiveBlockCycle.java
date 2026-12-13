package gale.engine.utils.combat;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * A finite, threat-driven block scheduler. All times are CLIENT OBSERVATION ticks.
 * Callers own geometry, item use and packet submission; this class has no Minecraft dependencies.
 */
public final class AdaptiveBlockCycle {
   public enum Phase { IDLE, BLOCK, RELEASE, ATTACK }
   private static final int NO_TICK = Integer.MIN_VALUE;
   private static final int MAX_INTERVAL = 40;
   private static final int ATTACK_TICKS = 1;
   private static final int MAX_ATTACK_WAIT_TICKS = 3;
   private static final int PREVENTION_REARM_TICKS = 4;
   private static final int MAX_PREVENTION_LEDGER = 128;
   private static final int PREVENTION_LEDGER_TTL = 200;
   private final Map<Integer, Threat> threats = new HashMap<>();
   private final Map<Integer, PreventionEntry> preventionLedger = new HashMap<>();
   private final int[] damageIntervals = new int[3];
   private int damageCount, damageIndex, lastDamage = NO_TICK, damageAttacker;
   private int lastStep = NO_TICK, lastEvent = NO_TICK;
   private Phase phase = Phase.IDLE;
   private long phaseStart;
   private int holdLimit, minimumHold, releaseLimit;
   private boolean permitted, pendingAttack, attackObserved;
   private boolean rhythmTiming;
   private boolean restartPrediction = true;
   public void configureRestartPrediction(boolean enabled) { restartPrediction = enabled; }
   private double networkRtt, networkJitter;
   private boolean learnedRisk, learnedQuiet;
   private int learnedCount, restartCount;

   private static final class PreventionEntry {
      int lastPresent, awaySince = NO_TICK;
      PreventionEntry(int tick) { this.lastPresent = tick; }
   }

   private static final class Threat {
      final CombatImpactTiming impact = new CombatImpactTiming();
      final int[] intervals = new int[3];
      int count, index, lastSwing = NO_TICK;
      boolean entered, fresh;
      long preblockEnd = Long.MIN_VALUE, confirmedEnd = Long.MIN_VALUE;
      long predictionStart = Long.MAX_VALUE, predictionEnd = Long.MIN_VALUE;
      long expectedSwing = Long.MAX_VALUE;

      void swing(int tick) {
         if (this.lastSwing == tick) return;
         long gap = (long)tick - this.lastSwing;
         if (this.lastSwing == NO_TICK || gap < 1 || gap > MAX_INTERVAL) this.count = this.index = 0;
         else {
            this.intervals[this.index] = (int)gap;
            this.index = (this.index + 1) % this.intervals.length;
            this.count = Math.min(this.intervals.length, this.count + 1);
         }
         this.lastSwing = tick;
         this.impact.swing(tick);
         this.fresh = true;
      }

      void prepare(int tick, int hardHold, int preblockTicks, int padding, double lead, boolean predict) {
         if (!this.entered) {
            this.entered = true;
            int duration = preblockTicks <= 0 ? 0 : Math.min(hardHold, Math.min(3, preblockTicks) + padding);
            this.preblockEnd = (long)tick + duration;
         }
         if (!this.fresh) return;
         this.fresh = false;
         // Every deadline is bound to this actual signal. Parameter changes cannot move it later.
         this.confirmedEnd = (long)this.lastSwing + Math.min(hardHold, 2 + padding);
         this.predictionStart = Long.MAX_VALUE;
         this.predictionEnd = Long.MIN_VALUE;
         this.expectedSwing = Long.MAX_VALUE;
         if (!predict || !stable(this.intervals, this.count, 3)) return;
         int interval = median(this.intervals, this.count);
         this.expectedSwing = (long)this.lastSwing + interval;
         // Never use a lead spanning an entire observed interval, and forecast only this next swing.
         int early = (int)Math.ceil(Math.min(lead, Math.max(0, interval - 1)));
         this.predictionStart = this.expectedSwing - early;
         this.predictionEnd = this.expectedSwing + 1 + Math.min(1, padding);
      }

      boolean active(int tick, boolean predict) {
         return tick < this.preblockEnd || this.lastSwing != NO_TICK && tick >= this.lastSwing && tick < this.confirmedEnd
            || predict && tick >= this.predictionStart && tick < this.predictionEnd;
      }

      boolean urgent(int tick, boolean predict) {
         long age = (long)tick - this.lastSwing;
         return this.lastSwing != NO_TICK && age >= 0 && age <= 1
            || predict && tick >= this.predictionStart && tick < this.predictionEnd
               && tick >= this.expectedSwing - 1;
      }
   }

   public void reset() {
      this.threats.clear(); this.preventionLedger.clear(); this.clearDamage();
      this.phase = Phase.IDLE; this.phaseStart = 0;
      this.lastStep = this.lastEvent = NO_TICK;
      this.holdLimit = this.minimumHold = this.releaseLimit = 0;
      this.learnedCount = this.restartCount = 0; this.learnedRisk = this.learnedQuiet = false;
      this.permitted = this.pendingAttack = this.attackObserved = false;
   }

   /** Only qualified real swings belong here. Same-tick duplicates do not add cadence samples. */
   public void recordSwing(int entityId, int tick) {
      this.observeClock(tick);
      Threat threat = this.threats.get(entityId);
      if (threat == null) { threat = new Threat(); this.threats.put(entityId, threat); }
      threat.swing(tick);
   }

   /** Damage can calibrate one known recent attacker. It never opens or renews a threat window. */
   public void recordDamage(int tick) {
      this.observeClock(tick);
      Integer attacker = this.uniqueRecentAttacker(tick);
      if (attacker == null || tick == this.lastDamage) return;
      if (this.lastDamage != NO_TICK && attacker != this.damageAttacker) this.clearDamage();
      long gap = (long)tick - this.lastDamage;
      if (this.lastDamage != NO_TICK && gap >= 2 && gap <= MAX_INTERVAL) {
         this.damageIntervals[this.damageIndex] = (int)gap;
         this.damageIndex = (this.damageIndex + 1) % this.damageIntervals.length;
         this.damageCount = Math.min(this.damageIntervals.length, this.damageCount + 1);
      } else if (this.lastDamage != NO_TICK) this.damageCount = this.damageIndex = 0;
      this.lastDamage = tick;
      this.damageAttacker = attacker;
      this.threats.get(attacker).impact.damage(tick);
   }

   public void configureTiming(boolean enabled, double rttTicks, double jitterTicks) {
      this.rhythmTiming = enabled;
      this.networkRtt = bounded(rttTicks, 12);
      this.networkJitter = bounded(jitterTicks, 2);
      for (Threat threat : this.threats.values()) threat.impact.prepareEpisodeForecast(this.networkRtt, this.networkJitter);
   }

   /**
    * Returns this tick's phase through getters. Repeated calls in one tick cannot advance the state.
    * attackRequested is a single intent, never an accumulated click count.
    */
   public void step(int tick, int[] qualifiedDangerIds, boolean permitted, boolean attackRequested,
         int baseMaximumHoldTicks, int minimumReleaseTicks, int preblockTicks,
         double leadTicks, double paddingTicks, boolean predict) {
      this.observeClock(tick);
      if (!permitted) {
         this.threats.clear(); this.clearDamage(); this.phase = Phase.IDLE;
         // A GUI/input suspension is not evidence that the same enemy actually left its danger geometry.
         for (PreventionEntry entry : this.preventionLedger.values()) {
            entry.lastPresent = tick; entry.awaySince = NO_TICK;
         }
         this.pendingAttack = this.permitted = this.attackObserved = false; this.lastStep = tick;
         return;
      }
      if (tick == this.lastStep) return;
      this.lastStep = tick; this.permitted = true;
      int base = Math.max(1, Math.min(10, baseMaximumHoldTicks));
      int padding = (int)Math.ceil(bounded(paddingTicks, 3));
      int hardHold = base + padding;
      int release = Math.max(1, Math.min(20, minimumReleaseTicks));
      double lead = bounded(leadTicks, 4);
      Set<Integer> present = new HashSet<>();
      if (qualifiedDangerIds != null) for (int id : qualifiedDangerIds) present.add(id);
      this.observeAbsence(tick, present);
      for (Iterator<Map.Entry<Integer, Threat>> it = this.threats.entrySet().iterator(); it.hasNext();) {
         if (!present.contains(it.next().getKey())) it.remove();
      }
      if (present.isEmpty() || !this.threats.containsKey(this.damageAttacker)) this.clearDamage();
      boolean danger = false, urgent = false, learnedAll = !present.isEmpty(), quietAll = true;
      this.learnedCount = this.restartCount = 0;
      for (int id : present) {
         Threat threat = this.threats.get(id);
         if (threat == null) { threat = new Threat(); this.threats.put(id, threat); }
         boolean preventiveArrival = this.preventiveArrival(id, tick);
         threat.prepare(tick, hardHold, preventiveArrival ? Math.max(0, preblockTicks) : 0, padding, lead, predict);
         boolean learned = this.rhythmTiming && predict && threat.impact.reliable(tick);
         learnedAll &= learned;
         boolean restart = this.rhythmTiming && this.restartPrediction && predict && threat.impact.episodeRisk(tick);
         danger |= restart; urgent |= restart; quietAll &= !restart;
         if (restart) this.restartCount++;
         if (learned) {
            this.learnedCount++;
            boolean risk = threat.impact.risk(tick, this.networkRtt, this.networkJitter);
            danger |= risk;
            urgent |= risk;
            quietAll &= threat.impact.quietFor(tick, release + 2, this.networkRtt, this.networkJitter);
         } else {
            boolean recovery = this.rhythmTiming && predict && threat.impact.provisionalRisk(tick, this.networkRtt, this.networkJitter);
            danger |= threat.active(tick, predict) || recovery;
            urgent |= threat.urgent(tick, predict) || recovery;
         }
      }
      this.learnedRisk = learnedAll && danger; this.learnedQuiet = learnedAll && quietAll;
      if (this.phase == Phase.BLOCK || this.phase == Phase.RELEASE) this.pendingAttack |= attackRequested;
      if (this.phase == Phase.BLOCK) {
         // Coverage may shrink immediately; a new Ping must not extend an already-running hold.
         this.holdLimit = Math.min(this.holdLimit, hardHold);
         long age = (long)tick - this.phaseStart;
         boolean outputGap = this.pendingAttack && age >= this.minimumHold
            && (learnedAll ? quietAll : !urgent || !this.rhythmTiming && this.damageOutputWindow(tick, release, lead, predict));
         if (!danger || age >= this.holdLimit || outputGap) {
            this.phase = Phase.RELEASE; this.phaseStart = tick; this.releaseLimit = release;
         }
         return;
      }
      if (this.phase == Phase.RELEASE) {
         if ((long)tick - this.phaseStart >= this.releaseLimit) {
            this.phase = Phase.ATTACK; this.phaseStart = tick; this.pendingAttack = false; this.attackObserved = attackRequested;
         }
         return;
      }
      if (this.phase == Phase.ATTACK) {
         long age = (long)tick - this.phaseStart;
         if (this.rhythmTiming && danger && urgent && age >= ATTACK_TICKS) {
            // A new click may execute before the new C08 on the first block tick.
            this.phase = Phase.IDLE;
         } else {
            if (!this.attackObserved && attackRequested) { this.attackObserved = true; return; }
            if (age < ATTACK_TICKS || !this.attackObserved && age < MAX_ATTACK_WAIT_TICKS) return;
            this.phase = Phase.IDLE;
         }
      }
      if (danger) {
         this.phase = Phase.BLOCK; this.phaseStart = tick;
         this.holdLimit = hardHold; this.minimumHold = Math.min(2, base);
         this.pendingAttack = attackRequested;
      } else if (attackRequested) {
         this.phase = Phase.ATTACK; this.phaseStart = tick; this.pendingAttack = false; this.attackObserved = attackRequested;
      }
   }

   private void observeAbsence(int tick, Set<Integer> present) {
      for (Iterator<Map.Entry<Integer, PreventionEntry>> it = this.preventionLedger.entrySet().iterator(); it.hasNext();) {
         Map.Entry<Integer, PreventionEntry> row = it.next();
         if (present.contains(row.getKey())) continue;
         PreventionEntry entry = row.getValue();
         if (entry.awaySince == NO_TICK) entry.awaySince = tick;
         if ((long)tick - entry.lastPresent >= PREVENTION_LEDGER_TTL
               && (long)tick - entry.awaySince >= PREVENTION_REARM_TICKS) it.remove();
      }
   }

   private boolean preventiveArrival(int id, int tick) {
      PreventionEntry entry = this.preventionLedger.get(id);
      if (entry != null) {
         boolean rearmed = entry.awaySince != NO_TICK && (long)tick - entry.awaySince >= PREVENTION_REARM_TICKS;
         entry.lastPresent = tick; entry.awaySince = NO_TICK;
         return rearmed;
      }
      if (this.preventionLedger.size() >= MAX_PREVENTION_LEDGER) {
         Integer oldestId = null;
         long oldestTick = Long.MAX_VALUE;
         for (Map.Entry<Integer, PreventionEntry> row : this.preventionLedger.entrySet()) {
            PreventionEntry old = row.getValue();
            // Never forget a present or briefly obscured enemy just to admit a new prevention entry.
            if (old.awaySince != NO_TICK && (long)tick - old.awaySince >= PREVENTION_REARM_TICKS
                  && old.lastPresent < oldestTick) { oldestId = row.getKey(); oldestTick = old.lastPresent; }
         }
         if (oldestId == null) return false; // Saturation suppresses prevention; real swings still work normally.
         this.preventionLedger.remove(oldestId);
      }
      this.preventionLedger.put(id, new PreventionEntry(tick));
      return true;
   }

   private boolean damageOutputWindow(int tick, int release, double lead, boolean predict) {
      if (!predict || this.lastDamage == NO_TICK || !stable(this.damageIntervals, this.damageCount, 2)) return false;
      Integer attacker = this.uniqueRecentAttacker(tick);
      if (attacker == null || attacker != this.damageAttacker) return false;
      int interval = median(this.damageIntervals, this.damageCount);
      // An observed quiet segment is an estimate, not an assertion of server-side invulnerability.
      long end = (long)this.lastDamage + interval - (int)Math.ceil(lead) - release - ATTACK_TICKS - 1;
      return tick >= this.lastDamage && tick <= end;
   }

   private Integer uniqueRecentAttacker(int tick) {
      Integer candidate = null;
      for (Map.Entry<Integer, Threat> entry : this.threats.entrySet()) {
         long age = (long)tick - entry.getValue().lastSwing;
         if (entry.getValue().lastSwing == NO_TICK || age < 0 || age > 3) continue;
         if (candidate != null) return null;
         candidate = entry.getKey();
      }
      return candidate;
   }

   private void clearDamage() { this.damageCount = this.damageIndex = 0; this.lastDamage = NO_TICK; }

   private void observeClock(int tick) {
      if (this.lastEvent != NO_TICK && tick < this.lastEvent) this.reset();
      this.lastEvent = tick;
   }

   private static double bounded(double value, double maximum) {
      return Double.isNaN(value) || value <= 0 ? 0 : Math.min(maximum, value);
   }

   private static boolean stable(int[] intervals, int count, int required) {
      if (count < required) return false;
      int low = Integer.MAX_VALUE, high = 0;
      for (int i = 0; i < count; i++) { low = Math.min(low, intervals[i]); high = Math.max(high, intervals[i]); }
      return high - low <= Math.max(1.0, median(intervals, count) * 0.25);
   }

   private static int median(int[] intervals, int count) {
      int[] copy = Arrays.copyOf(intervals, count); Arrays.sort(copy);
      return copy[count / 2];
   }

   public boolean isBlocking() { return this.phase == Phase.BLOCK; }
   public Phase getPhase() { return this.phase; }
   public String phase() { return this.phase.name(); }
   public boolean allowsAttack() { return this.permitted && (this.phase == Phase.ATTACK || this.phase == Phase.IDLE
      || this.rhythmTiming && this.phase == Phase.BLOCK && this.getHoldTicks() == 0); }
   public boolean hasAttackOpportunity() { return this.permitted && this.phase == Phase.ATTACK; }
   public int getHoldTicks() { return this.phase == Phase.BLOCK ? (int)Math.max(0, (long)this.lastStep - this.phaseStart) : 0; }
   public int getHoldLimitTicks() { return this.holdLimit; }
   public int getTrackedThreatCount() { return this.threats.size(); }
   public int getPreventionLedgerSize() { return this.preventionLedger.size(); }
   public double getDamageIntervalTicks() { return this.damageCount >= 2 ? median(this.damageIntervals, this.damageCount) : 0; }
   public String getDebugStatus() {
      return this.phase.name() + " | hold " + this.getHoldTicks() + "/" + this.holdLimit
         + "t threats " + this.threats.size() + " learned " + this.learnedCount + " restarts " + this.restartCount + " risk " + this.learnedRisk + " quiet " + this.learnedQuiet + " damage-cycle " + this.getDamageIntervalTicks() + "t";
   }
}

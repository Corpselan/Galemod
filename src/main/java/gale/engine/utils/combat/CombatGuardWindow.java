package gale.engine.utils.combat;

/** Bounded, per-attacker combat session. Only a fresh qualified swing can start or renew it. */
public final class CombatGuardWindow {
   private static final int RESET_TICKS = 40;
   private final int[] intervals = new int[3];
   private int intervalCount;
   private int intervalIndex;
   private int lastSwing = -1000000;
   private int lastDamage = -1000000;
   private double damageInterval;
   private int damageSamples;

   public void recordSwing(int tick) {
      int gap = tick - this.lastSwing;
      if (gap == 0) return;
      if (gap < 0 || gap > RESET_TICKS) {
         this.intervalCount = this.intervalIndex = 0;
         this.damageSamples = 0;
         this.damageInterval = 0.0;
         this.lastDamage = -1000000;
      } else {
         this.intervals[this.intervalIndex] = gap;
         this.intervalIndex = (this.intervalIndex + 1) % this.intervals.length;
         this.intervalCount = Math.min(this.intervalCount + 1, this.intervals.length);
      }
      this.lastSwing = tick;
   }

   /** Damage may calibrate an existing attacker's timing, never open or renew a session. */
   public void recordDamage(int tick) {
      if (this.age(tick) < 0 || this.age(tick) > 3 || tick == this.lastDamage) return;
      int gap = tick - this.lastDamage;
      if (gap >= 2 && gap <= RESET_TICKS) {
         this.damageInterval = this.damageSamples == 0 ? gap : this.damageInterval * 0.6 + gap * 0.4;
         this.damageSamples++;
      }
      this.lastDamage = tick;
   }

   public int age(int tick) {
      return tick - this.lastSwing;
   }

   public int duration(int maximumTicks, int graceTicks, double uncertaintyTicks, boolean predict) {
      int maximum = Math.max(1, maximumTicks);
      if (!predict) return Math.min(maximum, 4);
      // Until a second swing establishes a rhythm, cover one bounded opening exchange.
      if (this.intervalCount == 0) return maximum;
      double expected = 0.0;
      for (int i = 0; i < this.intervalCount; i++) expected = Math.max(expected, this.intervals[i]);
      // For spaced-out attacks, damage cadence helps cover delayed/irregular follow-up hits.
      // A fast click stream remains governed by its own much shorter swing intervals.
      if (expected >= 8.0 && this.damageSamples > 0) expected = Math.max(expected, this.damageInterval);
      return Math.min(maximum, Math.max(4, (int)Math.ceil(expected + graceTicks + uncertaintyTicks)));
   }

   public boolean isActive(int tick, int maximumTicks, int graceTicks, double uncertaintyTicks, boolean predict) {
      int age = this.age(tick);
      return age >= 0 && age <= this.duration(maximumTicks, graceTicks, uncertaintyTicks, predict);
   }
}

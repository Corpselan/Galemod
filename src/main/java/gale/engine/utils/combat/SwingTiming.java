package gale.engine.utils.combat;

/** Per-attacker swing rhythm. Times are client game ticks, never Netty-thread wall clock times. */
public final class SwingTiming {
   private static final int RESET_TICKS = 40;
   private int lastTick = -1000;
   private double interval;
   private int samples;

   public void record(int tick) {
      int gap = tick - this.lastTick;
      if (gap < 0 || gap > RESET_TICKS) {
         this.samples = 0;
         this.interval = 0.0;
      } else if (gap > 0) {
         this.interval = this.samples == 0 ? gap : this.interval * 0.6 + gap * 0.4;
         this.samples++;
      }
      this.lastTick = tick;
   }

   public int age(int tick) {
      return tick - this.lastTick;
   }

   public double getInterval() {
      return this.interval;
   }

   public double untilNext(int tick) {
      return this.interval - this.age(tick);
   }

   public boolean isDue(int tick, double leadTicks) {
      int age = this.age(tick);
      double remaining = this.untilNext(tick);
      // A missed prediction expires; an old rhythm must not keep Reactive blocking indefinitely.
      return this.samples >= 2 && age >= 0 && age <= RESET_TICKS
         && remaining <= leadTicks && remaining >= -1.0;
   }
}

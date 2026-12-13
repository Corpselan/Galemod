package gale.engine.utils.combat;

/** Bounded timing estimates from the server-reported round-trip ping, sampled at most once a second. */
public final class BlockLatencyTiming {
   private static final int SAMPLE_TICKS = 20;
   private static final int MAX_PING_MS = 600;
   private boolean available;
   private int lastSampleTick;
   private int previousPing;
   private double pingMs;
   private double variationMs;

   public void reset() {
      this.available = false;
      this.lastSampleTick = 0;
      this.previousPing = 0;
      this.pingMs = this.variationMs = 0.0;
   }

   public void sample(int tick, int reportedPingMs) {
      if (this.available && tick < this.lastSampleTick) this.reset();
      // Missing information must fall back to manual settings, not retain the previous server's latency.
      if (reportedPingMs < 0) {
         this.reset();
         return;
      }
      if (this.available && (long)tick - this.lastSampleTick < SAMPLE_TICKS) return;
      int ping = Math.min(MAX_PING_MS, reportedPingMs);
      if (!this.available) {
         this.pingMs = ping;
         this.variationMs = 0.0;
         this.available = true;
      } else {
         double change = Math.min(200, Math.abs(ping - this.previousPing));
         this.variationMs += (change - this.variationMs) * 0.25;
         // Follow rising latency sooner, but avoid abruptly dropping coverage after a single low reading.
         this.pingMs += (ping - this.pingMs) * (ping > this.pingMs ? 0.5 : 0.15);
      }
      this.previousPing = ping;
      this.lastSampleTick = tick;
   }

   public int lagWindowMillis(int configuredMs, boolean autoAdjust) {
      double delay = configuredMs - (autoAdjust ? this.pingMs * 0.5 : 0.0);
      return (int)Math.round(Math.max(50, Math.min(250, delay)));
   }

   public boolean hasSamples() { return this.available; }

   public double getPingMs() { return this.pingMs; }
   public double getVariationMs() { return this.variationMs; }

   /** Local swing arrival and the outgoing block together cost roughly one RTT. Never predict over 4t early. */
   public double predictionLeadTicks(double manualTicks) {
      return Math.max(manualTicks, Math.min(4.0, (this.pingMs + 2.0 * this.variationMs) / 50.0));
   }

   /** A bounded one-way delay plus observed ping variation; never a reason to start blocking by itself. */
   public double paddingTicks() {
      return Math.min(3.0, (this.pingMs * 0.5 + this.variationMs) / 50.0);
   }

   public double uncertaintyTicks(double manualTicks) {
      return Math.max(manualTicks, this.paddingTicks());
   }

   public int swingWindowTicks(int manualTicks) {
      return Math.min(9, manualTicks + (int)Math.ceil(this.paddingTicks()));
   }

   public double blockTicks(double manualTicks) {
      return Math.min(9.0, manualTicks + this.paddingTicks());
   }

   public double gapTicks(double manualTicks) {
      return Math.max(0.0, manualTicks - this.paddingTicks());
   }
}

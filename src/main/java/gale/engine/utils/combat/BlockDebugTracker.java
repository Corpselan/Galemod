package gale.engine.utils.combat;

import java.util.ArrayDeque;

/** Evidence correlation only. Does not control inputs, packet queues, or combat modules. */
public final class BlockDebugTracker {
   private static final long MS = 1000000L, HISTORY = 10000 * MS, WAIT = 150 * MS;
   private final BlockUseTimeline timeline;
   private final ArrayDeque<Swing> swings = new ArrayDeque<>();
   private final ArrayDeque<Snapshot> snapshots = new ArrayDeque<>();
   private final ArrayDeque<Loss> losses = new ArrayDeque<>();
   private final ArrayDeque<Hurt> pending = new ArrayDeque<>();
   private float lastHealth = Float.NaN, lastAbsorption = Float.NaN;
   private final ArrayDeque<Long> explosions = new ArrayDeque<>();
   private int received, melee, localBlocked, blocked, released, uncertain, sourceUnknown, excluded;
   private String lastReason = "NONE";

   private static final class Swing {
      final int id; final long time;
      Swing(int id, long time) { this.id = id; this.time = time; }
   }
   private static final class Snapshot {
      final long time; final int[] threats; final boolean hazard, local;
      Snapshot(long time, int[] threats, boolean hazard, boolean local) {
         this.time = time; this.threats = threats.clone(); this.hazard = hazard; this.local = local;
      }
   }
   private static final class Loss {
      final long time; final boolean trusted; boolean claimed, ambiguous;
      Loss(long time, boolean trusted) { this.time = time; this.trusted = trusted; }
   }
   private static final class Hurt {
      final long wire, applied; final int ping, uncertainty; final boolean trusted;
      Hurt(long wire, long applied, int ping, int uncertainty, boolean trusted) {
         this.wire = wire; this.applied = applied; this.ping = ping; this.uncertainty = uncertainty; this.trusted = trusted;
      }
   }
   public BlockDebugTracker(BlockUseTimeline timeline) { this.timeline = timeline; }
   public void swing(int id, long receivedAt) { swings.addLast(new Swing(id, receivedAt)); trim(swings, 512); }
   public void snapshot(long now, int[] threateningIds, boolean environmentalOrProjectile, boolean localUse) {
      snapshots.addLast(new Snapshot(now, threateningIds, environmentalOrProjectile, localUse));
      while (!snapshots.isEmpty() && now - snapshots.peekFirst().time > HISTORY) snapshots.removeFirst();
      trim(snapshots, 256);
   }
   public void baselineHealth(float health) { if (Float.isNaN(lastHealth)) lastHealth = health; }
   public void health(long wireTime, float health, boolean trusted) {
      if (!Float.isNaN(lastHealth) && health < lastHealth - 0.001f) losses.addLast(new Loss(wireTime, trusted));
      lastHealth = health; trim(losses, 128);
   }
   public void absorption(long observedAt, float amount, boolean trustedTime) {
      if (!Float.isNaN(lastAbsorption) && amount < lastAbsorption - 0.001f) losses.addLast(new Loss(observedAt, trustedTime));
      lastAbsorption = amount; trim(losses, 128);
   }
   public void explosion(long wireTime) { explosions.addLast(wireTime); trim(explosions, 32); }
   public void hurt(long receivedAt, long appliedAt, int pingMs, int uncertaintyMs, boolean trustedReceipt) {
      received++;
      if (pending.size() >= 64) { pending.removeFirst(); sourceUnknown++; }
      pending.addLast(new Hurt(receivedAt, appliedAt, pingMs, Math.max(25, Math.min(250, uncertaintyMs)), trustedReceipt));
   }
   public void flush(long now) {
      while (!pending.isEmpty() && now - pending.peekFirst().applied >= WAIT) classify(pending.removeFirst());
      while (!swings.isEmpty() && now - swings.peekFirst().time > HISTORY) swings.removeFirst();
      while (!losses.isEmpty() && now - losses.peekFirst().time > HISTORY) losses.removeFirst();
   }
   private void classify(Hurt hurt) {
      Snapshot nearest = null; long distance = Long.MAX_VALUE;
      for (Snapshot s : snapshots) {
         long d = Math.abs(s.time - hurt.wire);
         if (d < distance) { nearest = s; distance = d; }
      }
      if (!hurt.trusted || nearest == null || distance > 75 * MS) {
         lastReason = !hurt.trusted ? "UNTRUSTED_RECEIPT" : "STALE_GEOMETRY";
         sourceUnknown++; return;
      }
      boolean healthMatched = false;
      for (Loss loss : losses) {
         if (!loss.trusted || loss.claimed || loss.ambiguous || Math.abs(loss.time - hurt.wire) > 125 * MS) continue;
         boolean shared = false;
         for (Hurt other : pending) if (Math.abs(other.wire - loss.time) <= 125 * MS) { shared = true; break; }
         if (shared) loss.ambiguous = true;
         else { healthMatched = true; loss.claimed = true; break; }
      }
      if (!healthMatched) { lastReason = "NO_MATCHED_DAMAGE"; sourceUnknown++; return; }
      boolean candidate = false;
      for (Swing swing : swings) {
         long age = hurt.wire - swing.time;
         if (age < -75 * MS || age > 250 * MS) continue;
         for (int id : nearest.threats) if (id == swing.id) { candidate = true; break; }
         if (candidate) break;
      }
      boolean hazard = nearest.hazard;
      for (Snapshot snapshot : snapshots) if (snapshot.hazard && Math.abs(snapshot.time - hurt.wire) <= 100 * MS) hazard = true;
      for (long explosion : explosions) if (Math.abs(hurt.wire - explosion) <= 200 * MS) { hazard = true; break; }
      if (!candidate) { lastReason = hazard ? "HAZARD_WITHOUT_ATTACKER" : "NO_MATCHED_ATTACKER"; if (hazard) excluded++; else sourceUnknown++; return; }
      if (hazard) { lastReason = "CONFLICTING_SOURCES"; sourceUnknown++; return; }
      lastReason = "MELEE";
      melee++;
      if (nearest.local) localBlocked++;
      BlockUseTimeline.State state = timeline.estimateAtHurt(hurt.wire, hurt.ping, hurt.uncertainty);
      if (state == BlockUseTimeline.State.BLOCKING) blocked++;
      else if (state == BlockUseTimeline.State.RELEASED) released++;
      else uncertain++;
   }
   public void resetCounts() {
      received = melee = localBlocked = blocked = released = uncertain = sourceUnknown = excluded = 0;
      pending.clear(); losses.clear();
      lastReason = "NONE";
   }
   public void resetWorld() {
      resetCounts(); swings.clear(); snapshots.clear(); losses.clear();
      lastHealth = lastAbsorption = Float.NaN; explosions.clear();
   }
   public int received() { return received; }
   public int melee() { return melee; }
   public int localBlocked() { return localBlocked; }
   public int blocked() { return blocked; }
   public int released() { return released; }
   public int uncertain() { return uncertain; }
   public int sourceUnknown() { return sourceUnknown; }
   public int excluded() { return excluded; }
   public int pending() { return pending.size(); }
   public String lastReason() { return lastReason; }
   public String[] summary() {
      int possible = melee + sourceUnknown;
      int low = possible == 0 ? 0 : Math.round(100f * blocked / possible);
      int high = possible == 0 ? 0 : Math.round(100f * (blocked + uncertain + sourceUnknown) / possible);
      int coverage = possible == 0 ? 0 : Math.round(100f * (blocked + released) / possible);
      String rate = melee == 0 ? "--" : low == high ? low + "%" : low + "–" + high + "%";
      return new String[]{
         "近战线索 " + melee + " | 来源不明 " + sourceUnknown + " | 排除线索 " + excluded,
         "格挡估计 " + blocked + "挡 / " + released + "未 / " + uncertain + "不明 | " + rate,
         "判定覆盖 " + coverage + "% | 本地举剑 " + localBlocked + "/" + melee + " | 待处理 " + pending.size()
      };
   }
   private static <T> void trim(ArrayDeque<T> values, int maximum) { while (values.size() > maximum) values.removeFirst(); }
}

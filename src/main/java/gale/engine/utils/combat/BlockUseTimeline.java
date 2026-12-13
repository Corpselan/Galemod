package gale.engine.utils.combat;

import java.util.ArrayDeque;

/** Read-only estimate from packets that passed the outbound hold queues, never a server acknowledgement. */
public final class BlockUseTimeline {
   public enum State { UNKNOWN, RELEASED, BLOCKING }
   private static final int LIMIT = 256;
   private static final long HISTORY_NS = 10000000000L;
   private static final BlockUseTimeline NETWORK = new BlockUseTimeline();
   private final ArrayDeque<Change> changes = new ArrayDeque<>();
   private static final class Change {
      final long sentAt;
      final State state;
      Change(long sentAt, State state) { this.sentAt = sentAt; this.state = state; }
   }
   public static BlockUseTimeline network() { return NETWORK; }

   public synchronized void record(long now, boolean blocking) {
      State state = blocking ? State.BLOCKING : State.RELEASED;
      // Preserve the first observation of a state; repeated C08 must not erase its start time.
      if (!changes.isEmpty() && changes.peekLast().state == state) return;
      changes.addLast(new Change(now, state));
      while (changes.size() > LIMIT) changes.removeFirst();
      while (changes.size() > 1 && now - changes.peekFirst().sentAt > HISTORY_NS) {
         Change first = changes.removeFirst();
         if (now - changes.peekFirst().sentAt <= HISTORY_NS) { changes.addFirst(first); break; }
      }
   }

   /** Hurt receipt trails the relevant outbound send by roughly one RTT; missing Ping remains unknown. */
   public synchronized State atHurt(long receivedAt, int pingMs) {
      if (pingMs < 0 || pingMs > 2000) return State.UNKNOWN;
      long cutoff = receivedAt - pingMs * 1000000L;
      State result = State.UNKNOWN;
      for (Change change : changes) {
         if (change.sentAt > cutoff) break;
         result = change.state;
      }
      return result;
   }

   /** A transition anywhere in the plausible timing band is ambiguous, not a confident success/failure. */
   public synchronized State estimateAtHurt(long receivedAt, int pingMs, int uncertaintyMs) {
      if (pingMs < 0 || pingMs > 2000) return State.UNKNOWN;
      long centre = receivedAt - pingMs * 1000000L;
      long width = Math.max(0, Math.min(500, uncertaintyMs)) * 1000000L;
      long first = centre - width, last = centre + width;
      State state = State.UNKNOWN;
      for (Change change : changes) {
         if (change.sentAt <= first) state = change.state;
         else if (change.sentAt <= last) return State.UNKNOWN;
         else break;
      }
      return state;
   }

   public synchronized void reset() { changes.clear(); }
}

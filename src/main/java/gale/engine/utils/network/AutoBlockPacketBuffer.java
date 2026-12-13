package gale.engine.utils.network;

import gale.core.NetHook;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.util.ReferenceCountUtil;
import java.util.ArrayDeque;
import java.util.concurrent.TimeUnit;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.client.C01PacketChatMessage;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.network.play.client.C0DPacketCloseWindow;

/** Connection-bound outbound FIFO. Flushes only its own packets and never replays into another connection. */
public final class AutoBlockPacketBuffer extends ChannelDuplexHandler {
   private static final String DEFAULT_NAME = "gale_slinky_autoblock";
   private static final int MAX_PACKETS = 512;
   private final Channel channel;
   private final String handlerName;
   private final ArrayDeque<Entry> queue = new ArrayDeque<>();
   private volatile ChannelHandlerContext context;
   private volatile boolean holding;
   private volatile boolean flushOnAttack;
   private volatile boolean conservative;
   private volatile int queued;
   private long generation;

   private static final class Entry {
      final Object message;
      final ChannelPromise promise;
      Entry(Object message, ChannelPromise promise) { this.message = message; this.promise = promise; }
   }

   public AutoBlockPacketBuffer(Channel channel) {
      this(channel, DEFAULT_NAME);
   }

   public AutoBlockPacketBuffer(Channel channel, String handlerName) {
      if (handlerName == null || handlerName.isEmpty() || NetHook.NAME.equals(handlerName)) {
         throw new IllegalArgumentException("A distinct outbound handler name is required");
      }
      this.channel = channel;
      this.handlerName = handlerName;
      // Outbound travels from tail to head: hold before NetHook, then release through its normal checks.
      channel.eventLoop().execute(() -> {
         if (channel.isActive() && channel.pipeline().get(NetHook.NAME) != null
               && channel.pipeline().get(this.handlerName) == null) {
            channel.pipeline().addAfter(NetHook.NAME, this.handlerName, this);
         }
      });
   }

   @Override public void handlerAdded(ChannelHandlerContext ctx) { this.context = ctx; }

   /** Original Slinky tick API: preserve its extra watchdog grace and maximum ten-tick duration. */
   public void begin(int lagTicks) {
      this.beginWindow(Math.max(1, Math.min(10, lagTicks)) * 50 + 100);
   }

   /** Millisecond API for a finite LagBlock window, with no hidden grace added to the requested duration. */
   public void beginMillis(int delayMs) {
      this.beginWindow(Math.max(50, Math.min(this.conservative ? 100 : 500, delayMs)));
   }

   /** Opt-in: Slinky's queue policy is unchanged. A policy change ends the current window. */
   public void setConservative(boolean enabled) {
      this.channel.eventLoop().execute(() -> {
         if (this.conservative == enabled) return;
         ChannelHandlerContext ctx = this.context;
         if (ctx != null) this.flushOwn(ctx);
         this.conservative = enabled;
      });
   }

   private void beginWindow(int delayMs) {
      this.channel.eventLoop().execute(() -> {
         ChannelHandlerContext ctx = this.context;
         if (ctx == null) return;
         if (!ctx.channel().isActive()) { this.drop(); return; }
         // Repeated requests belong to this existing window, not a new sliding deadline.
         if (this.holding) return;
         this.holding = true;
         long token = ++this.generation;
         // A paused client or stopped tick loop must not strand a release packet.
         ctx.executor().schedule(() -> {
            if (this.generation == token) this.flushOwn(ctx);
         }, Math.min(this.conservative ? 100 : 600, delayMs), TimeUnit.MILLISECONDS);
      });
   }

   public void release() {
      this.channel.eventLoop().execute(() -> {
         ChannelHandlerContext ctx = this.context;
         if (ctx != null) this.flushOwn(ctx);
      });
   }

   public void detach(boolean flush) {
      this.channel.eventLoop().execute(() -> {
         ChannelHandlerContext ctx = this.context;
         if (ctx == null) return;
         if (flush && ctx.channel().isActive()) this.flushOwn(ctx); else this.drop();
         if (ctx.pipeline().context(this) != null) ctx.pipeline().remove(this);
      });
   }

   public int size() { return this.queued; }
   public boolean isHolding() { return this.holding; }
   public boolean isAttached() {
      ChannelHandlerContext ctx = this.context;
      return ctx != null && ctx.channel().isActive() && ctx.pipeline().context(this) == ctx;
   }
   public void setFlushOnAttack(boolean enabled) { this.flushOnAttack = enabled; }

   @Override public void write(ChannelHandlerContext ctx, Object message, ChannelPromise promise) throws Exception {
      if (this.holding && message instanceof Packet) {
         boolean command = message instanceof C01PacketChatMessage && ((C01PacketChatMessage)message).getMessage().startsWith("/");
         if (this.conservative && (message instanceof C00PacketKeepAlive || message instanceof C01PacketChatMessage && !command)) {
            ctx.write(message, promise);
            return;
         }
         // Transactions and inventory actions must not overtake older queued actions.
         if (this.conservative && (command || message instanceof C0FPacketConfirmTransaction
               || message instanceof C09PacketHeldItemChange || message instanceof C0EPacketClickWindow
               || message instanceof C0DPacketCloseWindow)) {
            this.flushOwn(ctx);
         } else if (this.flushOnAttack && message instanceof C02PacketUseEntity
               && ((C02PacketUseEntity)message).getAction() == C02PacketUseEntity.Action.ATTACK) {
            // Drain the queued release/movement packets before this actual attack reaches NetHook.
            this.flushOwn(ctx);
         } else if (this.queue.size() < (this.conservative ? 64 : MAX_PACKETS)) {
            this.queue.addLast(new Entry(message, promise));
            this.queued = this.queue.size();
            return;
         } else this.flushOwn(ctx);
      }
      ctx.write(message, promise);
   }

   private void flushOwn(ChannelHandlerContext ctx) {
      this.holding = false;
      this.generation++;
      if (!ctx.channel().isActive()) { this.drop(); return; }
      Entry entry;
      while ((entry = this.queue.pollFirst()) != null) ctx.write(entry.message, entry.promise);
      this.queued = 0;
      ctx.flush();
   }

   private void drop() {
      this.holding = false;
      this.generation++;
      Entry entry;
      while ((entry = this.queue.pollFirst()) != null) {
         ReferenceCountUtil.release(entry.message);
         entry.promise.trySuccess();
      }
      this.queued = 0;
   }

   @Override public void channelInactive(ChannelHandlerContext ctx) throws Exception {
      this.drop();
      super.channelInactive(ctx);
   }

   @Override public void close(ChannelHandlerContext ctx, ChannelPromise promise) throws Exception {
      this.drop();
      ctx.close(promise);
   }

   @Override public void handlerRemoved(ChannelHandlerContext ctx) { this.drop(); this.context = null; }
}

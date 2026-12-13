package gale.devtest;

import gale.engine.utils.combat.SlinkyBlockCycle;
import gale.engine.utils.network.AutoBlockPacketBuffer;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.local.LocalEventLoopGroup;
import io.netty.channel.local.LocalAddress;
import io.netty.channel.local.LocalChannel;
import io.netty.channel.local.LocalServerChannel;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import net.minecraft.network.play.client.C09PacketHeldItemChange;

/** Deterministic Slinky cycle boundaries and the real Netty outbound FIFO. No game/world required. */
public final class SlinkyAutoBlockRegressionTest {
   private static int passed;
   private static final class Fixture {
      final SlinkyBlockCycle cycle = new SlinkyBlockCycle();
      int tick, target = 1, hurt, lastAttack = -1000, hold = 5, lag = 2;
      boolean roll, flush = true, immediate;
      void step(boolean eligible, boolean inRange) {
         this.cycle.step(eligible, inRange, this.target, this.hurt, ++this.tick, this.lastAttack,
            this.hold, this.lag, this.roll, this.flush, this.immediate);
      }
      void releaseWithLag() {
         this.roll = true; this.step(true, true);
         for (int i = 0; i < this.hold; i++) this.step(true, true);
      }
   }

   public static void main(String[] args) throws Exception {
      Fixture f = new Fixture();
      f.step(false, false); require(!f.cycle.isBlocking(), "no input and target cannot start blocking");
      f.step(true, false); require(!f.cycle.isBlocking(), "eligible input still requires an in-range target");
      f.step(true, true); require(f.cycle.isBlocking() && f.cycle.getCooldownTicks() == 10, "a qualified target starts a ten-tick cycle");
      for (int i = 0; i < 4; i++) f.step(true, true);
      require(f.cycle.isBlocking() && f.cycle.getHeldTicks() == 4, "hold remains through the configured window");
      f.step(true, true);
      require(!f.cycle.isBlocking() && f.cycle.getLagTicks() == 0, "ordinary hold releases with lag disabled");
      for (int i = 0; i < 4; i++) f.step(true, true);
      require(!f.cycle.isBlocking(), "cooldown leaves a real release interval");
      f.step(true, true); require(f.cycle.isBlocking(), "blocking can resume after the cooldown");
      f.step(false, true); require(!f.cycle.isBlocking(), "losing eligibility releases an active hold");
      f.hurt = 10; f.step(false, true);
      require(f.cycle.getCooldownTicks() == 0 && !f.cycle.isBlocking(), "fresh damage resets cooldown without bypassing eligibility");
      f.hurt = 6; f.step(true, true); require(f.cycle.isBlocking(), "eligibility can recover after fresh damage");
      f.cycle.reset(); require(!f.cycle.isBlocking() && f.cycle.getLagTicks() == 0 && f.cycle.getCooldownTicks() == 0, "reset clears all cycle state");

      f = new Fixture(); f.hold = 1; f.step(true, true); f.step(true, true);
      require(!f.cycle.isBlocking() && f.cycle.getCooldownTicks() == 9, "minimum hold still has a separate release phase");
      f = new Fixture(); f.releaseWithLag();
      require(!f.cycle.isBlocking() && f.cycle.getLagTicks() == 2, "optional lag starts when the sword is released");
      f.step(true, true); require(f.cycle.getLagTicks() == 1, "lag counts down in game ticks");
      f.step(true, true); require(f.cycle.getLagTicks() == 0 && !f.cycle.isBlocking(), "normal lag completion retains cooldown");
      f = new Fixture(); f.immediate = true; f.releaseWithLag(); f.step(true, true); f.step(true, true);
      require(f.cycle.isBlocking() && f.cycle.getLagTicks() == 0, "explicit immediate-reblock option clears cooldown after lag");
      f = new Fixture(); f.releaseWithLag(); f.target = 2; f.step(true, true);
      require(f.cycle.getLagTicks() == 0, "target change flushes lag with prevent-delaying-attacks enabled");
      f = new Fixture(); f.flush = false; f.releaseWithLag(); f.target = 2; f.step(true, true);
      require(f.cycle.getLagTicks() == 1, "target change does not flush lag when that option is off");
      f = new Fixture(); f.lag = 10; f.releaseWithLag();
      while (f.tick < 11) f.step(false, true);
      f.lastAttack = f.tick; f.step(false, true);
      require(f.cycle.getLagTicks() == 0, "a fresh own attack flushes an established lag window");
      f = new Fixture(); f.lag = 10; f.flush = false; f.releaseWithLag();
      while (f.tick < 11) f.step(false, true);
      f.lastAttack = f.tick; f.step(false, true);
      require(f.cycle.getLagTicks() > 0, "own-attack flushing respects the setting");

      packetBuffer();
      System.out.println("Slinky AutoBlock regression: " + passed + " passed, 0 failed");
   }

   private static void packetBuffer() throws Exception {
      try (Connection connection = new Connection()) {
         Channel channel = connection.client;
         AutoBlockPacketBuffer buffer = new AutoBlockPacketBuffer(channel);
         buffer.begin(2); connection.barrier();
         C09PacketHeldItemChange first = new C09PacketHeldItemChange(1), second = new C09PacketHeldItemChange(2);
         channel.writeAndFlush(first); channel.writeAndFlush(second); connection.barrier();
         require(buffer.size() == 2, "lag holds actual outbound packets");
         require(connection.received.isEmpty(), "nothing reaches downstream while held");
         buffer.release(); connection.barrier();
         require(connection.next() == first && connection.next() == second, "release preserves FIFO and packet identity");
         require(buffer.size() == 0 && !buffer.isHolding(), "release clears ownership and queued count");
         C09PacketHeldItemChange normal = new C09PacketHeldItemChange(3);
         channel.writeAndFlush(normal); require(connection.next() == normal, "ordinary traffic passes through after release");
         buffer.begin(2); connection.barrier(); channel.writeAndFlush(first); connection.barrier();
         buffer.detach(true); connection.barrier();
         require(connection.next() == first && channel.pipeline().context(buffer) == null, "disable flushes and removes only this handler");
         buffer = new AutoBlockPacketBuffer(channel); buffer.begin(1); connection.barrier(); channel.writeAndFlush(second);
         require(connection.next() == second && !buffer.isHolding(), "watchdog releases packets even without game ticks");
         buffer.begin(10); connection.barrier();
         for (int i = 0; i < 513; i++) channel.writeAndFlush(new C09PacketHeldItemChange(i));
         connection.barrier();
         boolean ordered = true;
         for (int i = 0; i < 513; i++) {
            Object value = connection.next();
            ordered &= value instanceof C09PacketHeldItemChange && ((C09PacketHeldItemChange)value).getSlotId() == i;
         }
         require(ordered && buffer.size() == 0 && !buffer.isHolding(), "queue cap flushes in order without dropping traffic");
         buffer.begin(2); connection.barrier(); channel.writeAndFlush(first); connection.barrier();
         buffer.detach(false); connection.barrier();
         require(connection.received.isEmpty() && buffer.size() == 0, "world reset drops old-session packets");
         AutoBlockPacketBuffer replacement = new AutoBlockPacketBuffer(channel); replacement.begin(2); connection.barrier();
         channel.writeAndFlush(second); connection.barrier(); channel.close().sync();
         require(replacement.size() == 0 && !replacement.isHolding(), "connection close clears pending packets");
         try (Connection fresh = new Connection()) {
            fresh.client.writeAndFlush(normal);
            require(fresh.next() == normal && fresh.received.isEmpty(), "a fresh connection never receives the previous session's packets");
         }
      }
   }

   private static final class Connection implements AutoCloseable {
      final LocalEventLoopGroup group = new LocalEventLoopGroup(2);
      final BlockingQueue<Object> received = new LinkedBlockingQueue<>();
      final Channel server, client;
      Connection() throws Exception {
         LocalAddress address = new LocalAddress("autoblock-test-" + java.util.UUID.randomUUID());
         this.server = new ServerBootstrap().group(this.group).channel(LocalServerChannel.class)
            .childHandler(new ChannelInitializer<LocalChannel>() {
               @Override protected void initChannel(LocalChannel channel) {
                  channel.pipeline().addLast(new ChannelInboundHandlerAdapter() {
                     @Override public void channelRead(ChannelHandlerContext context, Object message) { received.add(message); }
                  });
               }
            }).bind(address).sync().channel();
         this.client = new Bootstrap().group(this.group).channel(LocalChannel.class)
            .handler(new ChannelInitializer<LocalChannel>() {
               @Override protected void initChannel(LocalChannel channel) {
                  channel.pipeline().addLast("gale_packet_handler", new ChannelOutboundHandlerAdapter());
               }
            }).connect(address).sync().channel();
      }
      void barrier() throws Exception { this.client.eventLoop().submit(() -> {}).sync(); }
      Object next() throws Exception { return this.received.poll(1, TimeUnit.SECONDS); }
      @Override public void close() {
         this.client.close().syncUninterruptibly(); this.server.close().syncUninterruptibly();
         this.group.shutdownGracefully(0, 1, TimeUnit.SECONDS).syncUninterruptibly();
      }
   }
   private static void require(boolean condition, String message) {
      if (!condition) throw new AssertionError(message);
      passed++;
   }
}

package gale.devtest;

import gale.engine.utils.combat.BlockHitCounter;
import gale.engine.utils.combat.BlockUseTimeline;
import gale.engine.utils.network.AutoBlockPacketBuffer;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.*;
import io.netty.channel.local.*;
import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.launchwrapper.Launch;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.INetHandlerPlayServer;
import net.minecraft.network.play.client.*;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;

/** Real LocalChannel FIFO and timers, with simulated wire RTT; no client or Display is constructed. */
public final class LagBlockNetworkTest {
   private static int checks;
   private static Method sent;
   private static gale.engine.utils.combat.BlockDebugTracker stats;
   public static void main(String[] args) throws Exception {
      if (args.length == 0) {
         URL[] urls = ((java.net.URLClassLoader)LagBlockNetworkTest.class.getClassLoader()).getURLs();
         try (HeadlessAutoBlockCombatTest.NoDisplayLoader loader = new HeadlessAutoBlockCombatTest.NoDisplayLoader(urls)) {
            loader.addClassLoaderExclusion("net.minecraft.launchwrapper.");
            loader.addClassLoaderExclusion(HeadlessAutoBlockCombatTest.NoDisplayLoader.class.getName());
            Launch.classLoader = loader; Launch.blackboard = new HashMap<String,Object>();
            Launch.blackboard.put("fml.deobfuscatedEnvironment", true);
            Thread.currentThread().setContextClassLoader(loader);
            try { Class.forName(LagBlockNetworkTest.class.getName(), true, loader).getMethod("main", String[].class).invoke(null, new Object[]{new String[]{"child"}}); }
            catch (InvocationTargetException e) { throw new RuntimeException(e.getCause()); }
         }
         return;
      }
      if (!(LagBlockNetworkTest.class.getClassLoader() instanceof HeadlessAutoBlockCombatTest.NoDisplayLoader)) throw new SecurityException("No-window loader required");
      net.minecraftforge.fml.common.Loader.injectData("1", "8", "9", "0", "1.8.9", "9.19", new File("."), new ArrayList<String>());
      Bootstrap.register();
      sent = gale.core.ServerState.class.getDeclaredMethod("sent", Packet.class); sent.setAccessible(true);
      java.lang.reflect.Field field = BlockHitCounter.class.getDeclaredField("tracker"); field.setAccessible(true);
      stats = (gale.engine.utils.combat.BlockDebugTracker)field.get(null);
      for (int rtt : new int[]{0, 30, 100, 250, 500}) { exercise(rtt); conservative(rtt); }
      System.out.println("LagBlock real FIFO/debug network: " + checks + " passed, 0 failed");
   }

   private static void exercise(int rtt) throws Exception {
      BlockUseTimeline.network().reset(); BlockHitCounter.reset();
      try (Connection c = new Connection(rtt)) {
         AutoBlockPacketBuffer lag = new AutoBlockPacketBuffer(c.client, "gale_lagblock");
         c.barrier(); require(lag.isAttached(), "handler is ready before release");
         C08PacketPlayerBlockPlacement start = new C08PacketPlayerBlockPlacement(new ItemStack(Items.iron_sword));
         c.client.writeAndFlush(start); require(c.next() == start && c.blocking, "actual C08 enters remote item use at RTT " + rtt);
         long startSent = c.lastSent;
         C07PacketPlayerDigging release = release();
         lag.setFlushOnAttack(true); lag.beginMillis(250); c.barrier();
         c.client.writeAndFlush(release); c.client.writeAndFlush(new C03PacketPlayer(true)); c.barrier();
         require(lag.size() == 2 && c.sent.size() == 1, "queued release is absent from outbound observer");
         long hurtAt = startSent + TimeUnit.MILLISECONDS.toNanos(rtt + 80);
         observeHurt(hurtAt, rtt);
         require(BlockHitCounter.getBlocked() == 0 && BlockHitCounter.getEstimatedBlocked() == 1, "Lag local release and packet estimate are distinct");
         String[] text = BlockHitCounter.getSummaryLines();
         require(text.length == 3 && text[0].contains("近战线索 1") && text[1].contains("1挡"), "render counter uses separate readings");
         int queued = lag.size();
         for (int i = 0; i < 100; i++) BlockHitCounter.getSummaryLines();
         require(lag.size() == queued && lag.isHolding(), "debug getters never advance/flush queue");
         C02PacketUseEntity interact = action(C02PacketUseEntity.Action.INTERACT);
         c.client.writeAndFlush(interact); c.barrier(); require(lag.size() == 3, "INTERACT does not impersonate an attack");
         C02PacketUseEntity attack = action(C02PacketUseEntity.Action.ATTACK);
         c.client.writeAndFlush(attack); c.barrier();
         require(c.next() == release && c.next() instanceof C03PacketPlayer && c.next() == interact && c.next() == attack, "release/move/interact/attack FIFO at RTT " + rtt);
         require(!c.blocking && !c.attackWhileBlocking && !lag.isHolding() && lag.size() == 0, "actual attack flushes only own queue before itself");
         observeHurt(c.lastSent + TimeUnit.MILLISECONDS.toNanos(rtt + 80), rtt);
         require(BlockHitCounter.getEstimatedBlocked() == 1 && BlockHitCounter.getEstimatedTaken() == 2, "post-release hurt is estimated released");
         BlockHitCounter.reset(); require(BlockHitCounter.getTaken() == 0 && BlockHitCounter.getEstimatedTaken() == 0, "debug reset clears both counters");
         require(BlockUseTimeline.network().atHurt(c.lastSent + TimeUnit.MILLISECONDS.toNanos(rtt + 80), rtt) == BlockUseTimeline.State.RELEASED, "enabling debug does not erase network state");

         lag.setFlushOnAttack(false); lag.beginMillis(50); c.barrier();
         c.client.writeAndFlush(new C03PacketPlayer(true)); c.barrier();
         require(c.next() instanceof C03PacketPlayer && !lag.isHolding(), "finite watchdog flushes without game ticks");
         lag.beginMillis(100); c.barrier(); c.client.writeAndFlush(release); c.barrier();
         Thread.sleep(60); lag.beginMillis(250); c.barrier();
         long deadlineWait = System.nanoTime(); require(c.next() == release, "repeated begin cannot strand release");
         require(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - deadlineWait) < rtt / 2 + 190, "repeated begin does not extend fixed window");
         lag.beginMillis(250); c.barrier(); c.client.writeAndFlush(release); c.barrier(); lag.detach(false); c.barrier();
         require(lag.size() == 0 && !lag.isAttached() && c.received.isEmpty(), "world change drops prior-world queued release");
         AutoBlockPacketBuffer slinky = new AutoBlockPacketBuffer(c.client);
         AutoBlockPacketBuffer replacement = new AutoBlockPacketBuffer(c.client, "gale_lagblock"); c.barrier();
         replacement.beginMillis(250); c.barrier(); c.client.writeAndFlush(release); c.barrier();
         replacement.detach(true); c.barrier();
         require(c.next() == release && slinky.isAttached(), "Lag detach leaves Slinky handler intact");
         slinky.detach(false); c.barrier();
         C08PacketPlayerBlockPlacement axe = new C08PacketPlayerBlockPlacement(new ItemStack(Items.iron_axe));
         c.client.writeAndFlush(axe); c.next();
         require(BlockUseTimeline.network().atHurt(c.lastSent + TimeUnit.MILLISECONDS.toNanos(rtt + 80), rtt) == BlockUseTimeline.State.RELEASED, "axe use is not reported as sword block");
      }
      BlockHitCounter.resetForWorld();
      require(BlockHitCounter.getTaken() == 0 && BlockHitCounter.getEstimatedTaken() == 0, "world reset clears both counters");
      require(BlockUseTimeline.network().atHurt(System.nanoTime(), rtt) == BlockUseTimeline.State.UNKNOWN, "new connection starts unknown");
   }
   private static void conservative(int rtt) throws Exception {
      try (Connection c = new Connection(rtt)) {
         AutoBlockPacketBuffer lag = new AutoBlockPacketBuffer(c.client, "gale_lagblock");
         lag.setConservative(true); lag.setFlushOnAttack(true); lag.beginMillis(250); c.barrier();
         C07PacketPlayerDigging release = release();
         C03PacketPlayer move = new C03PacketPlayer(true);
         C00PacketKeepAlive alive = new C00PacketKeepAlive(12);
         C01PacketChatMessage chat = new C01PacketChatMessage("test");
         C02PacketUseEntity interact = action(C02PacketUseEntity.Action.INTERACT);
         C0FPacketConfirmTransaction transaction = new C0FPacketConfirmTransaction(0, (short)1, true);
         c.client.eventLoop().submit(() -> {
            c.client.writeAndFlush(release); c.client.writeAndFlush(move);
            c.client.writeAndFlush(alive); c.client.writeAndFlush(chat);
            require(lag.size() == 2 && c.sent.size() == 2, "connection messages pass while combat packets remain ordered");
            c.client.writeAndFlush(interact); c.client.writeAndFlush(transaction);
            require(!lag.isHolding() && lag.size() == 0, "transaction ends the local hold instead of overtaking inventory actions");
         }).sync();
         require(c.next() == alive && c.next() == chat && c.next() == release && c.next() == move
            && c.next() == interact && c.next() == transaction, "only independent connection messages bypass the combat FIFO at RTT " + rtt);
         lag.beginMillis(250); c.barrier();
         C09PacketHeldItemChange slot = new C09PacketHeldItemChange(1);
         c.client.eventLoop().submit(() -> { c.client.writeAndFlush(release); c.client.writeAndFlush(slot); }).sync();
         require(c.next() == release && c.next() == slot && !lag.isHolding(), "slot switch flushes older use/release first");
         lag.beginMillis(250); c.barrier();
         C01PacketChatMessage command = new C01PacketChatMessage("/spawn");
         c.client.eventLoop().submit(() -> { c.client.writeAndFlush(move); c.client.writeAndFlush(command); }).sync();
         require(c.next() == move && c.next() == command && !lag.isHolding(), "server commands cannot overtake older movement/inventory state");
         lag.beginMillis(500); c.barrier();
         c.client.eventLoop().submit(() -> {
            for (int i = 0; i < 65; i++) c.client.writeAndFlush(new C03PacketPlayer(true));
            require(!lag.isHolding() && lag.size() == 0, "conservative overflow cannot retain a burst beyond 64 packets");
         }).sync();
         for (int i = 0; i < 65; i++) require(c.next() instanceof C03PacketPlayer, "overflow retains every movement packet");
         lag.detach(true); c.barrier();
         AutoBlockPacketBuffer slinky = new AutoBlockPacketBuffer(c.client);
         slinky.beginMillis(250); c.barrier();
         c.client.eventLoop().submit(() -> {
            c.client.writeAndFlush(alive);
            require(slinky.isHolding() && slinky.size() == 1, "Slinky does not inherit LagBlock's opt-in queue policy");
            slinky.release();
         }).sync();
         require(c.next() == alive, "legacy Slinky queue still releases normally");
         slinky.detach(false); c.barrier();
      }
   }
   private static void observeHurt(long received, int ping) {
      stats.health(received - 50000000L, 20, true); stats.health(received, 14, true);
      stats.swing(7, received - 10000000L); stats.snapshot(received, new int[]{7}, false, false);
      stats.hurt(received, received, ping, 25, true); stats.flush(received + 200000000L);
   }
   private static C07PacketPlayerDigging release() { return new C07PacketPlayerDigging(C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN); }
   private static C02PacketUseEntity action(C02PacketUseEntity.Action action) throws Exception {
      PacketBuffer buffer = new PacketBuffer(io.netty.buffer.Unpooled.buffer());
      buffer.writeVarIntToBuffer(7); buffer.writeEnumValue(action);
      C02PacketUseEntity packet = new C02PacketUseEntity(); packet.readPacketData(buffer); buffer.release(); return packet;
   }
   private static final class Connection implements AutoCloseable {
      final LocalEventLoopGroup group = new LocalEventLoopGroup(2);
      final BlockingQueue<Object> received = new LinkedBlockingQueue<>();
      final List<Object> sent = new CopyOnWriteArrayList<>();
      final Channel server, client;
      volatile boolean blocking, attackWhileBlocking;
      volatile long lastSent;
      Connection(int rtt) throws Exception {
         LocalAddress address = new LocalAddress("block-debug-test-" + UUID.randomUUID());
         server = new ServerBootstrap().group(group).channel(LocalServerChannel.class).childHandler(new ChannelInitializer<LocalChannel>() {
            protected void initChannel(LocalChannel channel) {
               channel.pipeline().addLast(new ChannelInboundHandlerAdapter() {
                  public void channelRead(ChannelHandlerContext ctx, Object packet) {
                     if (packet instanceof C08PacketPlayerBlockPlacement && ((C08PacketPlayerBlockPlacement)packet).getStack().getItem() == Items.iron_sword) blocking = true;
                     if (packet instanceof C07PacketPlayerDigging) blocking = false;
                     if (packet instanceof C02PacketUseEntity && ((C02PacketUseEntity)packet).getAction() == C02PacketUseEntity.Action.ATTACK) attackWhileBlocking |= blocking;
                     received.add(packet);
                  }
               });
            }
         }).bind(address).sync().channel();
         client = new io.netty.bootstrap.Bootstrap().group(group).channel(LocalChannel.class).handler(new ChannelInitializer<LocalChannel>() {
            protected void initChannel(LocalChannel channel) {
               channel.pipeline().addLast("wire-delay", new ChannelOutboundHandlerAdapter() {
                  public void write(ChannelHandlerContext ctx, Object packet, ChannelPromise promise) {
                     ctx.executor().schedule(() -> ctx.writeAndFlush(packet, promise), rtt / 2, TimeUnit.MILLISECONDS);
                  }
               });
               channel.pipeline().addLast("gale_packet_handler", new ChannelOutboundHandlerAdapter() {
                  public void write(ChannelHandlerContext ctx, Object packet, ChannelPromise promise) throws Exception {
                     sent.add(packet); lastSent = System.nanoTime(); LagBlockNetworkTest.sent.invoke(null, packet); ctx.write(packet, promise);
                  }
               });
            }
         }).connect(address).sync().channel();
      }
      void barrier() throws Exception { client.eventLoop().submit(() -> {}).sync(); }
      Object next() throws Exception { return received.poll(2, TimeUnit.SECONDS); }
      public void close() { client.close().syncUninterruptibly(); server.close().syncUninterruptibly(); group.shutdownGracefully(0, 1, TimeUnit.SECONDS).syncUninterruptibly(); }
   }
   private static void require(boolean ok, String message) { if (!ok) throw new AssertionError(message); checks++; }
}

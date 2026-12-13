package gale.devtest.recorder;

import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.network.play.client.C0APacketAnimation;
import net.minecraft.network.play.client.C0BPacketEntityAction;
import net.minecraft.network.play.client.C0DPacketCloseWindow;
import net.minecraft.network.play.client.C0EPacketClickWindow;
import net.minecraft.network.play.client.C0FPacketConfirmTransaction;
import net.minecraft.network.play.client.C00PacketKeepAlive;
import net.minecraft.network.play.client.C01PacketChatMessage;
import net.minecraft.network.play.client.C16PacketClientStatus;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ChatComponentText;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A recording server for comparing bridging clients (development only; gale/devtest is not in the mod jar).
 * <p>On a dedicated server ({@code gradlew runServer}) it writes every packet each player sends, in order, to
 * {@code recordings/<time>-<player>.jsonl} in the server folder: movement packets (position, rotation, ground),
 * placements (block, side, point on the side, item), swings, slot changes, sprint and sneak, digging, attacks,
 * inventory clicks and transactions, with the server tick and the time it came in; also when the server set the player
 * back (S08) and every block it really placed. Any client can join (vanilla, Forge, other clients): nothing is needed
 * on the client side. {@code /rec mark <text>} writes a note into every open recording (to tell runs apart), {@code /rec}
 * shows where they go.
 * <p>On a singleplayer world it records only when the game was started with {@code -Dgale.recorder=true} or the
 * environment variable {@code GALE_RECORDER=1}, or a dev test turns it on ({@link #recordLocal}).
 * <p>{@code tools/telly_report.py} turns a recording into a report, or compares two.
 */
@Mod(modid = "galerecorder", name = "Gale Recorder", version = "1.0", acceptableRemoteVersions = "*", acceptedMinecraftVersions = "[1.8.9]")
public final class PacketRecorder {
    /** Records on the integrated server (singleplayer) too. The dedicated server always records. */
    public static volatile boolean recordLocal = Boolean.getBoolean("gale.recorder") || "1".equals(System.getenv("GALE_RECORDER"));

    private static final Map<NetworkManager, Recording> OPEN = new ConcurrentHashMap<NetworkManager, Recording>();
    private static volatile long serverTick;
    private static volatile File lastFile;

    /** The last recording started (for tests). */
    public static File lastFile() { return lastFile; }

    /** Ends every recording (for tests: the file is complete afterwards). */
    public static void closeAll() {
        for (Recording r : OPEN.values()) r.close();
        OPEN.clear();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        MinecraftForge.EVENT_BUS.register(this);
        FMLCommonHandler.instance().bus().register(this);
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent e) {
        e.registerServerCommand(new RecCommand());
    }

    @SubscribeEvent
    public void onConnect(FMLNetworkEvent.ServerConnectionFromClientEvent e) {
        boolean dedicated = MinecraftServer.getServer() != null && MinecraftServer.getServer().isDedicatedServer();
        if (!dedicated && !recordLocal) return;
        if (!(e.handler instanceof NetHandlerPlayServer)) return;
        EntityPlayerMP player = ((NetHandlerPlayServer) e.handler).playerEntity;
        String name = player == null ? "unknown" : player.getName();
        try {
            File folder = MinecraftServer.getServer().getFile("recordings");
            Files.createDirectories(folder.toPath());
            String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date());
            File file = new File(folder, stamp + "-" + name.replaceAll("[^A-Za-z0-9_]", "_") + ".jsonl");
            Recording r = new Recording(file);
            r.line("{\"p\":\"start\",\"player\":" + str(name) + ",\"local\":" + e.isLocal + ",\"tick\":" + serverTick + "}");
            OPEN.put(e.manager, r);
            lastFile = file;
            e.manager.channel().pipeline().addBefore("packet_handler", "galerecorder", new Tap(r));
        } catch (Exception ex) {
            org.apache.logging.log4j.LogManager.getLogger("GaleRecorder").error("could not start a recording", ex);
        }
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ServerDisconnectionFromClientEvent e) {
        Recording r = OPEN.remove(e.manager);
        if (r != null) r.close();
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase == TickEvent.Phase.START) {
            serverTick++;
        } else {
            for (Recording r : OPEN.values()) r.flush();
        }
    }

    @SubscribeEvent
    public void onPlace(BlockEvent.PlaceEvent e) {
        if (!(e.player instanceof EntityPlayerMP)) return;
        Recording r = OPEN.get(((EntityPlayerMP) e.player).playerNetServerHandler.getNetworkManager());
        if (r == null) return;
        BlockPos p = e.pos;
        r.line("{\"t\":" + serverTick + ",\"ms\":" + r.ms() + ",\"p\":\"placed\",\"x\":" + p.getX() + ",\"y\":" + p.getY() + ",\"z\":" + p.getZ()
            + ",\"block\":" + str(String.valueOf(net.minecraft.block.Block.blockRegistry.getNameForObject(e.placedBlock.getBlock()))) + "}");
    }

    // ------------------------------------------------------------------ one file per connection

    static final class Recording {
        private final Writer out;
        private final long start = System.nanoTime();
        private boolean closed;

        Recording(File file) throws IOException {
            out = new BufferedWriter(new OutputStreamWriter(Files.newOutputStream(file.toPath()), StandardCharsets.UTF_8));
        }

        long ms() { return (System.nanoTime() - start) / 1_000_000L; }

        synchronized void line(String json) {
            if (closed) return;
            try {
                out.write(json);
                out.write('\n');
            } catch (IOException ignored) { }
        }

        synchronized void flush() {
            if (closed) return;
            try { out.flush(); } catch (IOException ignored) { }
        }

        synchronized void close() {
            if (closed) return;
            closed = true;
            try { out.close(); } catch (IOException ignored) { }
        }

        void inbound(Packet<?> packet) {
            String body = describe(packet);
            if (body != null) line("{\"t\":" + serverTick + ",\"ms\":" + ms() + "," + body + "}");
        }

        void outbound(Packet<?> packet) {
            // only the setback; the server's other packets are not needed to read a client's bridging
            if (packet instanceof S08PacketPlayerPosLook) line("{\"t\":" + serverTick + ",\"ms\":" + ms() + ",\"p\":\"S08\"}");
        }
    }

    /** The netty handler on a player's connection: sees each packet the player sends, before the game handles it. */
    static final class Tap extends ChannelDuplexHandler {
        private final Recording r;

        Tap(Recording r) { this.r = r; }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
            if (msg instanceof Packet) {
                try { r.inbound((Packet<?>) msg); } catch (Throwable ignored) { }
            }
            super.channelRead(ctx, msg);
        }

        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
            if (msg instanceof Packet) {
                try { r.outbound((Packet<?>) msg); } catch (Throwable ignored) { }
            }
            super.write(ctx, msg, promise);
        }
    }

    /** One packet as JSON fields (without braces), or null to leave it out. */
    static String describe(Packet<?> p) {
        if (p instanceof C03PacketPlayer) {
            C03PacketPlayer c = (C03PacketPlayer) p;
            StringBuilder b = new StringBuilder("\"p\":\"C03\",\"g\":").append(c.isOnGround());
            if (c.isMoving()) b.append(",\"x\":").append(c.getPositionX()).append(",\"y\":").append(c.getPositionY()).append(",\"z\":").append(c.getPositionZ());
            if (c.getRotating()) b.append(",\"yaw\":").append(c.getYaw()).append(",\"pitch\":").append(c.getPitch());
            return b.toString();
        }
        if (p instanceof C08PacketPlayerBlockPlacement) {
            C08PacketPlayerBlockPlacement c = (C08PacketPlayerBlockPlacement) p;
            BlockPos at = c.getPosition();
            StringBuilder b = new StringBuilder("\"p\":\"C08\",\"x\":").append(at.getX()).append(",\"y\":").append(at.getY()).append(",\"z\":").append(at.getZ())
                .append(",\"face\":").append(c.getPlacedBlockDirection())
                .append(",\"hx\":").append(c.getPlacedBlockOffsetX()).append(",\"hy\":").append(c.getPlacedBlockOffsetY()).append(",\"hz\":").append(c.getPlacedBlockOffsetZ());
            ItemStack s = c.getStack();
            if (s != null) b.append(",\"item\":").append(str(String.valueOf(Item.itemRegistry.getNameForObject(s.getItem())))).append(",\"n\":").append(s.stackSize);
            return b.toString();
        }
        if (p instanceof C0APacketAnimation) return "\"p\":\"C0A\"";
        if (p instanceof C09PacketHeldItemChange) return "\"p\":\"C09\",\"slot\":" + ((C09PacketHeldItemChange) p).getSlotId();
        if (p instanceof C0BPacketEntityAction) return "\"p\":\"C0B\",\"action\":" + str(((C0BPacketEntityAction) p).getAction().name());
        if (p instanceof C07PacketPlayerDigging) {
            C07PacketPlayerDigging c = (C07PacketPlayerDigging) p;
            return "\"p\":\"C07\",\"status\":" + str(c.getStatus().name()) + ",\"x\":" + c.getPosition().getX() + ",\"y\":" + c.getPosition().getY()
                + ",\"z\":" + c.getPosition().getZ() + ",\"face\":" + str(String.valueOf(c.getFacing()));
        }
        if (p instanceof C02PacketUseEntity) return "\"p\":\"C02\",\"action\":" + str(((C02PacketUseEntity) p).getAction().name());
        if (p instanceof C0FPacketConfirmTransaction) {
            C0FPacketConfirmTransaction c = (C0FPacketConfirmTransaction) p;
            return "\"p\":\"C0F\",\"window\":" + c.getWindowId() + ",\"uid\":" + c.getUid();
        }
        if (p instanceof C0EPacketClickWindow) {
            C0EPacketClickWindow c = (C0EPacketClickWindow) p;
            return "\"p\":\"C0E\",\"window\":" + c.getWindowId() + ",\"slot\":" + c.getSlotId() + ",\"button\":" + c.getUsedButton() + ",\"mode\":" + c.getMode();
        }
        if (p instanceof C0DPacketCloseWindow) return "\"p\":\"C0D\"";
        if (p instanceof C16PacketClientStatus) return "\"p\":\"C16\",\"status\":" + str(((C16PacketClientStatus) p).getStatus().name());
        if (p instanceof C00PacketKeepAlive || p instanceof C01PacketChatMessage) return null;
        return "\"p\":" + str(p.getClass().getSimpleName());
    }

    static String str(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char ch : s.toCharArray()) {
            if (ch == '"' || ch == '\\') b.append('\\').append(ch);
            else if (ch < 0x20) b.append(String.format("\\u%04x", (int) ch));
            else b.append(ch);
        }
        return b.append('"').toString();
    }

    // ------------------------------------------------------------------ /rec

    static final class RecCommand extends CommandBase {
        @Override public String getCommandName() { return "rec"; }

        @Override public String getCommandUsage(ICommandSender sender) { return "/rec [mark <text>]"; }

        @Override public int getRequiredPermissionLevel() { return 0; }

        @Override public boolean canCommandSenderUseCommand(ICommandSender sender) { return true; }

        @Override
        public void processCommand(ICommandSender sender, String[] args) {
            if (args.length >= 1 && args[0].equalsIgnoreCase("mark")) {
                List<String> words = new ArrayList<String>();
                for (int i = 1; i < args.length; i++) words.add(args[i]);
                String text = String.join(" ", words);
                for (Recording r : OPEN.values()) r.line("{\"t\":" + serverTick + ",\"ms\":" + r.ms() + ",\"p\":\"mark\",\"text\":" + str(text) + "}");
                sender.addChatMessage(new ChatComponentText("[rec] marked: " + text));
                return;
            }
            File folder = MinecraftServer.getServer().getFile("recordings");
            sender.addChatMessage(new ChatComponentText("[rec] " + OPEN.size() + " recording(s) open, in " + folder.getAbsolutePath()));
        }
    }
}

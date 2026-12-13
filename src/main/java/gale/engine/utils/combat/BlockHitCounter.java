package gale.engine.utils.combat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.entity.projectile.EntityThrowable;
import net.minecraft.item.ItemSword;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.*;

/** Read-only damage evidence. A client cannot acknowledge the server's actual block reduction. */
public final class BlockHitCounter {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static final long MS = 1000000L;
   private static final BlockDebugTracker tracker = new BlockDebugTracker(BlockUseTimeline.network());
   private static final Map<Packet<?>, Receipt> arrivals = new LinkedHashMap<>();
   private static final Map<Packet<?>, Receipt> originalReceipts = new LinkedHashMap<>();
   private static final Map<Object, Boolean> applied = new LinkedHashMap<>();
   private static final java.lang.reflect.Field STATUS_ID = gale.util.ReflectUtil.field(S19PacketEntityStatus.class, "entityId", "field_149164_a");
   private static volatile long worldEpoch, statsEpoch;
   private static volatile NetworkEstimate network = new NetworkEstimate(-1, 0, 0);
   private static long lastSnapshot, lastFall = Long.MIN_VALUE;
   private static boolean heldSword;
   private static final class NetworkEstimate {
      final int ping, uncertainty; final long sampledAt;
      NetworkEstimate(int ping, int uncertainty, long sampledAt) { this.ping = ping; this.uncertainty = uncertainty; this.sampledAt = sampledAt; }
   }
   private static final class Receipt {
      final long time, world, stats; final int ping, uncertainty; final String signature;
      Receipt(long time, Packet<?> packet) {
         this.time = time; world = worldEpoch; stats = statsEpoch; signature = signature(packet);
         NetworkEstimate n = network;
         ping = time - n.sampledAt <= 2000 * MS ? n.ping : -1;
         uncertainty = n.uncertainty;
      }
   }
   private BlockHitCounter() { }
   private static boolean relevant(Packet<?> p) {
      return p instanceof S0BPacketAnimation || p instanceof S19PacketEntityStatus || p instanceof S06PacketUpdateHealth
         || p instanceof S1CPacketEntityMetadata || p instanceof S27PacketExplosion || p instanceof S09PacketHeldItemChange
         || p instanceof S07PacketRespawn;
   }
   private static String signature(Packet<?> p) {
      try {
         if (p instanceof S19PacketEntityStatus) return "hurt:" + STATUS_ID.getInt(p) + ":" + ((S19PacketEntityStatus)p).getOpCode();
         if (p instanceof S0BPacketAnimation) return "swing:" + ((S0BPacketAnimation)p).getEntityID() + ":" + ((S0BPacketAnimation)p).getAnimationType();
         if (p instanceof S06PacketUpdateHealth) return "health:" + Float.floatToIntBits(((S06PacketUpdateHealth)p).getHealth());
         if (p instanceof S1CPacketEntityMetadata) {
            S1CPacketEntityMetadata m = (S1CPacketEntityMetadata)p; String value = "none";
            if (m.func_149376_c() != null) for (net.minecraft.entity.DataWatcher.WatchableObject w : m.func_149376_c())
               if (w.getDataValueId() == 17) value = String.valueOf(w.getObject());
            return "absorption:" + m.getEntityId() + ":" + value;
         }
         if (p instanceof S27PacketExplosion) {
            S27PacketExplosion e = (S27PacketExplosion)p; return "explosion:" + e.getX() + ":" + e.getY() + ":" + e.getZ() + ":" + e.getStrength();
         }
         if (p instanceof S09PacketHeldItemChange) return "slot:" + ((S09PacketHeldItemChange)p).getHeldItemHotbarIndex();
      } catch (Exception ignored) { }
      return null;
   }
   /** Network thread, before Receive listeners and before any inbound hold. No Minecraft world reads. */
   public static void onNetworkPacket(Packet<?> packet) { onNetworkPacket(packet, System.nanoTime()); }
   public static void onNetworkPacket(Packet<?> packet, long receivedAt) {
      if (!relevant(packet)) return;
      synchronized (arrivals) {
         Receipt receipt = originalReceipts.get(packet);
         if (receipt == null) { receipt = new Receipt(receivedAt, packet); originalReceipts.put(packet, receipt); }
         arrivals.put(packet, receipt);
         while (arrivals.size() > 512) arrivals.remove(arrivals.keySet().iterator().next());
         while (originalReceipts.size() > 512) originalReceipts.remove(originalReceipts.keySet().iterator().next());
      }
   }
   /** Preserve receipt identity through a wrapper/copy. Changed relevant payloads will fail signature validation. */
   public static void transferReceipt(Packet<?> original, Packet<?> replacement) {
      if (original == replacement || !relevant(replacement)) return;
      synchronized (arrivals) {
         Receipt receipt = arrivals.remove(original);
         if (receipt != null) {
            arrivals.put(replacement, receipt); originalReceipts.put(replacement, receipt);
            while (originalReceipts.size() > 512) originalReceipts.remove(originalReceipts.keySet().iterator().next());
         }
      }
   }
   /** Game thread, only after the packet's cancellation checks have accepted it. */
   public static void onAppliedPacket(Packet<?> packet) {
      if (!relevant(packet)) return;
      Receipt receipt;
      synchronized (arrivals) {
         receipt = arrivals.remove(packet);
         // Vanilla/main-thread re-entry or replay may revisit an already consumed packet.
         // Its original receipt still identifies the same observation.
         if (receipt == null) receipt = originalReceipts.get(packet);
         if (applied.put(receipt == null ? packet : receipt, Boolean.TRUE) != null) return;
         while (applied.size() > 512) applied.remove(applied.keySet().iterator().next());
      }
      if (mc.thePlayer == null || mc.theWorld == null || receipt != null && receipt.world != worldEpoch) return;
      long now = System.nanoTime(), time = receipt == null ? now : receipt.time;
      boolean trusted = receipt != null && receipt.signature != null && receipt.signature.equals(signature(packet));
      tracker.baselineHealth(mc.thePlayer.getHealth());
      if (packet instanceof S0BPacketAnimation) {
         S0BPacketAnimation swing = (S0BPacketAnimation)packet;
         Entity entity = mc.theWorld.getEntityByID(swing.getEntityID());
         if (trusted && swing.getAnimationType() == 0 && entity instanceof EntityPlayer && entity != mc.thePlayer)
            tracker.swing(entity.getEntityId(), time);
      } else if (packet instanceof S06PacketUpdateHealth) {
         tracker.health(time, ((S06PacketUpdateHealth)packet).getHealth(), trusted && receipt.stats == statsEpoch);
         if (((S06PacketUpdateHealth)packet).getHealth() <= 0) BlockUseTimeline.network().reset();
      } else if (packet instanceof S1CPacketEntityMetadata) {
         S1CPacketEntityMetadata metadata = (S1CPacketEntityMetadata)packet;
         if (metadata.getEntityId() == mc.thePlayer.getEntityId() && metadata.func_149376_c() != null)
            for (net.minecraft.entity.DataWatcher.WatchableObject value : metadata.func_149376_c())
               if (value.getDataValueId() == 17 && value.getObject() instanceof Number)
                  tracker.absorption(time, ((Number)value.getObject()).floatValue(), trusted && receipt.stats == statsEpoch);
      } else if (packet instanceof S27PacketExplosion) {
         S27PacketExplosion explosion = (S27PacketExplosion)packet;
         double reach = Math.max(4, explosion.getStrength() * 2.0);
         if (mc.thePlayer.getDistanceSq(explosion.getX(), explosion.getY(), explosion.getZ()) <= reach * reach) tracker.explosion(time);
      }
      else if (packet instanceof S09PacketHeldItemChange || packet instanceof S07PacketRespawn) BlockUseTimeline.network().reset();
      else if (packet instanceof S19PacketEntityStatus) {
         S19PacketEntityStatus hurt = (S19PacketEntityStatus)packet;
         if (hurt.getOpCode() == 2 && hurt.getEntity(mc.theWorld) == mc.thePlayer
               && (receipt == null || receipt.stats == statsEpoch)) {
            captureSnapshot(now);
            tracker.hurt(time, now, receipt == null ? -1 : receipt.ping,
               receipt == null ? 250 : receipt.uncertainty, trusted);
         }
      }
   }
   /** Local animations alone are not evidence that the server dealt damage. */
   public static void onLocalHurt(EntityPlayerSP player) { }
   public static void onFall() { lastFall = System.nanoTime(); }

   /** Main-thread sampling also runs when no combat module is enabled. */
   public static void tick() {
      if (mc.thePlayer == null || mc.theWorld == null) return;
      long now = System.nanoTime();
      NetworkPlayerInfo info = mc.getNetHandler() == null ? null : mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
      int ping = info == null ? -1 : info.getResponseTime();
      NetworkEstimate old = network;
      int uncertainty = 25;
      if (ping >= 0 && old.ping >= 0) uncertainty += Math.min(200, Math.max(Math.abs(ping - old.ping), Math.max(0, old.uncertainty - 25) * 3 / 4));
      network = new NetworkEstimate(ping, uncertainty, now);
      tracker.baselineHealth(mc.thePlayer.getHealth());
      tracker.absorption(now, mc.thePlayer.getAbsorptionAmount(), false);
      boolean sword = mc.thePlayer.getHeldItem() != null && mc.thePlayer.getHeldItem().getItem() instanceof ItemSword;
      if (heldSword && !sword) BlockUseTimeline.network().reset();
      heldSword = sword;
      captureSnapshot(now);
      tracker.flush(now);
   }
   private static void captureSnapshot(long now) {
      if (now - lastSnapshot < 5 * MS) return;
      lastSnapshot = now;
      EntityPlayerSP self = mc.thePlayer;
      if (self.fallDistance > 2.0f) lastFall = now;
      boolean hazard = self.isBurning() || self.isInLava() || self.isPotionActive(net.minecraft.potion.Potion.poison)
         || self.isPotionActive(net.minecraft.potion.Potion.wither) || self.isInWater() && self.getAir() <= 0
         || self.isEntityInsideOpaqueBlock() || lastFall != Long.MIN_VALUE && now - lastFall < 175 * MS;
      for (Entity entity : mc.theWorld.getEntitiesWithinAABBExcludingEntity(self, self.getEntityBoundingBox().expand(2, 2, 2))) {
         if ((entity instanceof EntityArrow || entity instanceof EntityThrowable || entity instanceof EntityFireball)
               && entity.motionX * entity.motionX + entity.motionY * entity.motionY + entity.motionZ * entity.motionZ > 0.005) hazard = true;
      }
      ArrayList<Integer> ids = new ArrayList<>();
      for (EntityPlayer player : mc.theWorld.playerEntities) {
         if (player == self || player.isDead || self.getDistanceSqToEntity(player) > 36) continue;
         if (GuardThreatGeometry.threatens(self, player, 4.2, 1)) ids.add(player.getEntityId());
      }
      int[] threats = new int[ids.size()]; for (int i = 0; i < threats.length; i++) threats[i] = ids.get(i);
      tracker.snapshot(now, threats, hazard, self.isBlocking());
   }
   public static void resetForWorld() {
      worldEpoch++; statsEpoch++;
      synchronized (arrivals) { arrivals.clear(); originalReceipts.clear(); applied.clear(); }
      tracker.resetWorld(); BlockUseTimeline.network().reset();
      network = new NetworkEstimate(-1, 0, 0); lastSnapshot = 0; lastFall = Long.MIN_VALUE; heldSword = false;
   }
   public static void reset() { statsEpoch++; tracker.resetCounts(); }
   public static int getTaken() { return tracker.melee(); }
   public static int getBlocked() { return tracker.localBlocked(); }
   public static int getEstimatedBlocked() { return tracker.blocked(); }
   public static int getEstimatedTaken() { return tracker.blocked() + tracker.released(); }
   public static int getUnknown() { return tracker.uncertain(); }
   public static int getSourceUnknown() { return tracker.sourceUnknown(); }
   public static int getExcluded() { return tracker.excluded(); }
   public static int getReceived() { return tracker.received(); }
   public static int getPending() { return tracker.pending(); }
   public static String getLastReason() { return tracker.lastReason(); }
   public static String[] getSummaryLines() { return tracker.summary(); }
   public static void render(ScaledResolution sr) {
      gale.module.Module standalone = gale.Gale.modules().get("BlockDebug");
      if (standalone != null && standalone.isEnabled() || mc.fontRendererObj == null) return;
      int y = sr.getScaledHeight() / 2 + 14;
      for (String text : getSummaryLines()) {
         int x = sr.getScaledWidth() / 2 - mc.fontRendererObj.getStringWidth(text) / 2;
         mc.fontRendererObj.drawStringWithShadow(text, (float)x, (float)y, 0xFFFFFF); y += 11;
      }
   }
}

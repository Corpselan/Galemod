package gale.engine.modules.player;

import java.awt.Color;
import gale.engine.events.EventMoveInput;
import gale.engine.events.EventPacket;
import gale.engine.events.EventUpdate;
import gale.engine.events.listeners.MoveInputListener;
import gale.engine.events.listeners.PacketListener;
import gale.engine.events.listeners.UpdateListener;
import gale.engine.modules.Categorys;
import gale.engine.modules.Module;
import gale.engine.settings.DoubleValue;
import gale.engine.settings.StringValue;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S27PacketExplosion;

/**
 * Port of OpenB4's "Stasis" (xyz.daikirai.module.movement.StasisModule): hangs the player mid-air.
 *
 * While frozen all motion is zeroed every tick and movement keys are ignored; on Hypixel (or when forced) position
 * packets are replaced by look-only packets. Pulse briefly unfreezes every N ticks (2 = never). A server teleport or
 * knockback unfreezes and re-freezes a few ticks later, exactly like the original.
 */
public class AirStuck extends Module implements UpdateListener, PacketListener, MoveInputListener {
   // kept for AutoEnderPearl, which checks the old Engine mode name
   public final StringValue mode;
   private final DoubleValue pulse;
   private final StringValue lookOnlyPackets;
   private boolean frozen;
   private double savedX;
   private double savedY;
   private double savedZ;
   private int frozenAt;
   private int delay;

   public AirStuck() {
      super("AirStuck", "LuftStecken", new Color(78, 186, 112), Categorys.PLAYER);
      this.mode = new StringValue(this, "Mode", "Stasis", new String[]{"Stasis"});
      this.pulse = new DoubleValue(this, "Pulse", 65.0, 2.0, 85.0, 0);
      this.lookOnlyPackets = new StringValue(this, "LookOnlyPackets", "Auto", new String[]{"Auto", "Always", "Never"});
   }

   @Override
   public void onEnable() {
      this.delay = 2;
   }

   @Override
   public void onDisable() {
      if (mc.thePlayer != null) {
         this.freeze(false);
      }

      this.frozen = false;
      this.delay = 0;
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)43);
      this.toggleEventSubscription((byte)26);
      this.toggleEventSubscription((byte)21);
   }

   private void freeze(boolean freeze) {
      if (freeze) {
         this.savedX = mc.thePlayer.motionX;
         this.savedY = mc.thePlayer.motionY;
         this.savedZ = mc.thePlayer.motionZ;
         this.frozenAt = mc.thePlayer.ticksExisted;
      } else if (this.frozen) {
         mc.thePlayer.motionX = this.savedX;
         mc.thePlayer.motionY = this.savedY;
         mc.thePlayer.motionZ = this.savedZ;
      }

      this.frozen = freeze;
   }

   private boolean useLookOnlyPackets() {
      switch (this.lookOnlyPackets.getSelectedValue()) {
         case "Always":
            return true;
         case "Never":
            return false;
         default:
            return mc.getCurrentServerData() != null
               && mc.getCurrentServerData().serverIP != null
               && mc.getCurrentServerData().serverIP.toLowerCase().contains("hypixel");
      }
   }

   // pre-update (OpenB4 onPreUpdate)
   @Override
   public void onUpdate(EventUpdate event) {
      if (mc.thePlayer == null) {
         return;
      }

      if (this.delay > 0 && --this.delay == 0) {
         this.freeze(true);
      }

      if (this.frozen) {
         mc.thePlayer.motionX = 0.0;
         mc.thePlayer.motionY = 0.0;
         mc.thePlayer.motionZ = 0.0;
         if (this.pulse.getValue() > 2.0 && mc.thePlayer.ticksExisted - this.frozenAt >= (int)this.pulse.getValue()) {
            this.freeze(false);
            this.delay = 1;
         }
      }
   }

   // outgoing packets (OpenB4 onSendPacketAlways)
   @Override
   public void onPacket2(EventPacket event) {
      Packet packet = event.getPacket();
      if (this.frozen && packet instanceof C03PacketPlayer && !(packet instanceof C03PacketPlayer.C05PacketPlayerLook) && this.useLookOnlyPackets()) {
         event.setCancelled(true);
         mc.thePlayer.sendQueue.addToSendQueue(new C03PacketPlayer.C05PacketPlayerLook(mc.thePlayer.rotationYaw, mc.thePlayer.rotationPitch, mc.thePlayer.onGround));
      }
   }

   // incoming packets: teleport (OpenB4 onS08) and knockback (onVelocityAlways)
   @Override
   public void onPacket(EventPacket event) {
      if (mc.thePlayer == null) {
         return;
      }

      Packet packet = event.getPacket();
      if (packet instanceof S08PacketPlayerPosLook) {
         this.freeze(false);
         this.delay = 3;
      } else if (this.frozen
         && (packet instanceof S12PacketEntityVelocity && ((S12PacketEntityVelocity)packet).getEntityID() == mc.thePlayer.getEntityId() || packet instanceof S27PacketExplosion)) {
         this.freeze(false);
         this.delay = 4;
      }
   }

   // after input (OpenB4 onPostPlayerInput): no walking while frozen or about to re-freeze
   @Override
   public void onMoveInput3(EventMoveInput event) {
      if (this.frozen || this.delay == 1) {
         event.setMoveForward(0.0F);
         event.setMoveStrafe(0.0F);
      }
   }

   @Override
   public String getDebugStatus() {
      return this.frozen ? "frozen " + (mc.thePlayer == null ? 0 : mc.thePlayer.ticksExisted - this.frozenAt) + "t" : (this.delay > 0 ? "refreeze in " + this.delay : "idle");
   }
}

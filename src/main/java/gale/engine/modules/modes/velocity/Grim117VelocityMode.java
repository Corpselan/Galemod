package gale.engine.modules.modes.velocity;

import net.minecraft.network.play.client.C03PacketPlayer;
import gale.engine.events.EventMotion;
import gale.engine.events.EventPacket;
import gale.engine.events.listeners.MotionListener;
import gale.engine.events.listeners.PacketListener;
import java.util.function.BiFunction;
import gale.engine.modules.combat.Velocity;
import gale.engine.settings.SettingGroup;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;

public class Grim117VelocityMode extends VelocityMode implements PacketListener, MotionListener {
   private int lastSetbackTick = 0;
   private int cancelStage = 1;

   public Grim117VelocityMode(Velocity velocity, SettingGroup doubleValue) {
      super(velocity, doubleValue, "Grim-1.17");
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)26);
      this.toggleEventSubscription((byte)18);
   }

   @Override
   public void onEnable() {
   }

   @Override
   public void onDisable() {
   }

   public static BiFunction factory() {
      return (obj, obj2) -> new Grim117VelocityMode((Velocity)obj, (SettingGroup)obj2);
   }

   @Override
   public void onPacket(EventPacket event) {
      if (this.canApplyVelocity()) {
         Packet packet = event.getPacket();
         if (packet instanceof S12PacketEntityVelocity) {
            if (((S12PacketEntityVelocity)packet).getEntityID() == mc.thePlayer.getEntityId() && this.lastSetbackTick != mc.thePlayer.ticksExisted) {
               event.cancel();
               this.cancelStage = 1;
            }
         } else if (packet instanceof S08PacketPlayerPosLook) {
            this.lastSetbackTick = mc.thePlayer.ticksExisted;
         }
      }
   }

   @Override
   public void onMotion(EventMotion event) {
      if (this.cancelStage > 0 && this.canApplyVelocity()) {
         this.cancelStage++;
         if (this.cancelStage == 2) {
            gale.engine.vanilla.VanillaExt.addToSendQueueUnchecked(mc.thePlayer.sendQueue,
                  new C03PacketPlayer.C06PacketPlayerPosLook(
                     mc.thePlayer.prevPosX, mc.thePlayer.prevPosY, mc.thePlayer.prevPosZ, mc.thePlayer.prevRotationYaw, mc.thePlayer.prevRotationPitch, mc.thePlayer.prevPosY % 0.015625 == 0.0
                  )
               );
            gale.engine.vanilla.VanillaExt.addToSendQueueUnchecked(mc.thePlayer.sendQueue, new C07PacketPlayerDigging(C07PacketPlayerDigging.Action.START_DESTROY_BLOCK, new BlockPos(mc.thePlayer), EnumFacing.UP));
         } else {
            this.cancelStage = 0;
         }
      }
   }

}

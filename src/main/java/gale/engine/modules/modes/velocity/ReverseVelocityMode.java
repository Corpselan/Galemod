package gale.engine.modules.modes.velocity;

import gale.engine.events.EventMotion;
import gale.engine.events.EventPacket;
import gale.engine.events.listeners.MotionListener;
import gale.engine.events.listeners.PacketListener;
import gale.engine.events.listeners.UpdateListener;
import gale.engine.settings.RangeSetting;
import gale.engine.settings.SettingVisibilityCondition;
import gale.engine.utils.MoveUtil;
import java.util.function.BiFunction;
import gale.engine.modules.combat.Velocity;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.SettingGroup;
import gale.engine.settings.DoubleValue;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S12PacketEntityVelocity;

public class ReverseVelocityMode extends VelocityMode implements UpdateListener, MotionListener, PacketListener {
   public final DoubleValue xzVelocityStrength;
   public final DoubleValue yVelocityStrength;
   public final DoubleValue reverseStart;
   public final BooleanValue reverseStrafe;
   public final RangeSetting reverseStrafeEnd;

   public ReverseVelocityMode(Velocity velocity, SettingGroup doubleValue) {
       super(velocity, doubleValue, "Reverse");
      this.xzVelocityStrength = new DoubleValue(this.parentModule, "XZ-Velocity Strength", 100.0, 0.0, 100.0, 0).visibleWhen(() -> this.isSelected());
      this.yVelocityStrength = new DoubleValue(this.parentModule, "Y-Velocity Strength", 100.0, 0.0, 100.0, 0).visibleWhen(() -> this.isSelected());
      this.reverseStart = new DoubleValue(this.parentModule, "ReverseStart", 9.0, 1.0, 10.0, 0, this.modeSetting).visibleWhen(() -> this.isSelected());
      this.reverseStrafe = (BooleanValue)new BooleanValue(this.parentModule, "ReverseStrafe", false, this.modeSetting).withVisibility(() -> this.isSelected());
      this.reverseStrafeEnd = (new RangeSetting(this.parentModule, "ReverseStrafeEnd", "ReverseStrafeStart", 9.0, 7.0, 1.0, 10.0, 0, this.modeSetting)).withMaxFirst().visibleWhen(() -> this.isReverseStrafeRangeVisible());
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)43);
      this.toggleEventSubscription((byte)18);
      this.toggleEventSubscription((byte)26);  // Packet
   }

   @Override
   public void onEnable() {
   }

   @Override
   public void onDisable() {
   }

   public static BiFunction factory() {
      return (obj, obj2) -> new ReverseVelocityMode((Velocity)obj, (SettingGroup)obj2);
   }

   @Override
   public void onPacket(EventPacket event) {
      if (this.canApplyVelocity() && !event.isCancelled()) {
         Packet packet = event.getPacket();
         if (mc.thePlayer != null && packet instanceof S12PacketEntityVelocity) {
            S12PacketEntityVelocity packet2 = (S12PacketEntityVelocity)packet;
            if (packet2.getEntityID() == mc.thePlayer.getEntityId()) {
               gale.engine.vanilla.PacketExt.setMotionX(packet2, (int)(((double)packet2.getMotionX()) * (this.xzVelocityStrength.getValue(true) / 100.0)));
               gale.engine.vanilla.PacketExt.setMotionY(packet2, (int)(((double)packet2.getMotionX()) * (this.yVelocityStrength.getValue(true) / 100.0)));
               gale.engine.vanilla.PacketExt.setMotionZ(packet2, (int)(((double)packet2.getMotionZ()) * (this.xzVelocityStrength.getValue(true) / 100.0)));
            }
         }
      }
   }

   @Override
   public void onUpdate2() {
      if (this.canApplyVelocity()) {
         if ((double)mc.thePlayer.hurtTime == this.reverseStart.getValue()) {
            mc.thePlayer.motionX *= -1.0;
            mc.thePlayer.motionZ *= -1.0;
            if (this.shouldReverseStrafe()) {
               MoveUtil.setSpeed2((float)MoveUtil.getSpeed());
            }
         }
      }
   }

   @Override
   public void onMotion(EventMotion event) {
   }

   @Override
   public void onMotion() {
      if (this.canApplyVelocity()) {
         if (this.shouldReverseStrafe()) {
            MoveUtil.strafe();
         }
      }
   }

   private boolean shouldReverseStrafe() {
      if (this.reverseStrafe.getValue()) {
         if (((double)mc.thePlayer.hurtTime) <= this.reverseStrafeEnd.getMaxValue() && (double)mc.thePlayer.hurtTime >= this.reverseStrafeEnd.getMinValue() && mc.thePlayer.hurtTime > 0) {
            return true;
         }
      }

      return false;
   }

   private boolean isReverseStrafeRangeVisible() {
      return this.isSelected() && this.reverseStrafe.getValue();
   }

}

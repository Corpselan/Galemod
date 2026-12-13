package gale.engine.modules.modes.velocity;

import gale.engine.events.EventMoveEntity;
import gale.engine.events.EventPacket;
import gale.engine.events.listeners.MoveEntityListener;
import gale.engine.events.listeners.PacketListener;
import gale.engine.settings.SettingVisibilityCondition;
import gale.engine.utils.MoveUtil;
import java.util.function.BiFunction;
import gale.engine.modules.combat.Velocity;
import gale.engine.settings.SettingGroup;
import gale.engine.settings.DoubleValue;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S12PacketEntityVelocity;

public class CustomMotionVelocityMode extends VelocityMode implements PacketListener, MoveEntityListener {
   public final DoubleValue xzMotionInAir;
   public final DoubleValue xzMotionOnGround;
   private boolean pendingVelocity;

   public CustomMotionVelocityMode(Velocity velocity, SettingGroup doubleValue) {
       super(velocity, doubleValue, "CustomMotion");
      this.xzMotionInAir = new DoubleValue(this.parentModule, "XZMotionInAir", 0.2, 0.0, 1.0, 4, this.modeSetting).visibleWhen(() -> this.isSelected());
      this.xzMotionOnGround = new DoubleValue(this.parentModule, "XZMotionOnGround", 0.2, 0.0, 1.0, 4, this.modeSetting).visibleWhen(() -> this.isSelected());
      this.pendingVelocity = true;
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)26);
      this.toggleEventSubscription((byte)20);
   }

   @Override
   public void onEnable() {
   }

   @Override
   public void onDisable() {
   }

   public static BiFunction factory() {
      return (obj, obj2) -> new CustomMotionVelocityMode((Velocity)obj, (SettingGroup)obj2);
   }

   @Override
   public void onPacket(EventPacket event) {
      Packet packet = event.getPacket();
      if (packet instanceof S12PacketEntityVelocity && this.canApplyVelocity()) {
         if (((S12PacketEntityVelocity)packet).getEntityID() == mc.thePlayer.getEntityId()) {
            this.pendingVelocity = true;
         }
      }
   }

   @Override
   public void onMoveEntity(EventMoveEntity event) {
      if (this.pendingVelocity) {
         this.pendingVelocity = false;
         double direction = MoveUtil.getDirection();
         double d = mc.thePlayer.onGround ? this.xzMotionOnGround.getValue() : this.xzMotionInAir.getValue();
         event.setX(-(Math.sin(direction) * d));
         event.setZ(Math.cos(direction) * d);
      }
   }

}

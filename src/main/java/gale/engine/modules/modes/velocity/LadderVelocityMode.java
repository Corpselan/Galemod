package gale.engine.modules.modes.velocity;

import gale.engine.events.EventPacket;
import gale.engine.events.listeners.PacketListener;
import gale.engine.settings.SettingVisibilityCondition;
import java.util.function.BiFunction;
import gale.engine.modules.combat.Velocity;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.SettingGroup;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S12PacketEntityVelocity;

public class LadderVelocityMode extends VelocityMode implements PacketListener {
   private final BooleanValue ladderXZOnly;

   public LadderVelocityMode(Velocity velocity, SettingGroup doubleValue) {
      super(velocity, doubleValue, "Ladder");
      this.ladderXZOnly = (BooleanValue)new BooleanValue(this.parentModule, "LadderXZOnly", true, this.modeSetting).withVisibility(() -> this.isSelected());
   }

   public static BiFunction factory() {
      return (obj, obj2) -> new LadderVelocityMode((Velocity)obj, (SettingGroup)obj2);
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)26);
   }

   @Override
   public void onEnable() {
   }

   @Override
   public void onDisable() {
   }

   @Override
   public void onPacket(EventPacket event) {
      if (this.canApplyVelocity() && !event.isCancelled() && mc.thePlayer != null) {
         if (event.getPacket() instanceof S12PacketEntityVelocity && mc.thePlayer.isOnLadder()) {
            S12PacketEntityVelocity packet2 = (S12PacketEntityVelocity)event.getPacket();
            if (packet2.getEntityID() == mc.thePlayer.getEntityId()) {
               gale.engine.vanilla.PacketExt.setMotionX(packet2, 0);
               gale.engine.vanilla.PacketExt.setMotionZ(packet2, 0);
               if (!this.ladderXZOnly.getValue()) {
                  gale.engine.vanilla.PacketExt.setMotionY(packet2, 0);
               }
            }
         }
      }
   }

}

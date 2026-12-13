package gale.engine.events;

import gale.engine.events.listeners.MoveEntityListener;
import gale.engine.lib.events.CancellableEvent;

public class EventMoveEntity extends CancellableEvent {
   public MoveEntityPhase phase;
   public static final int ID = 20;
   private double z;
   private double y;
   private double x;

   public static void reset(EventMoveEntity event, double d, double d2, double d3, MoveEntityPhase moveEntityPhase) {
      event.reset(d, d2, d3, moveEntityPhase);
   }

   public void call(Object obj) {
      this.call2((MoveEntityListener)obj);
   }

   public double getY() {
      return this.y;
   }

   private void reset(double d, double d2, double d3, MoveEntityPhase moveEntityPhase) {
      this.x = d;
      this.y = d2;
      this.z = d3;
      this.phase = moveEntityPhase;
      this.setCancelled(false);
   }

   public void setZ(double d) {
      this.z = d;
   }

   public double getX() {
      return this.x;
   }

   public double getZ() {
      return this.z;
   }

   public void call2(MoveEntityListener listener) {
      if (this.phase == MoveEntityPhase.PRE) {
         listener.onMoveEntity(this);
      } else {
         listener.onMoveEntity2(this);
      }
   }

   public void setY(double d) {
      this.y = d;
   }

   public void setX(double d) {
      this.x = d;
   }
}

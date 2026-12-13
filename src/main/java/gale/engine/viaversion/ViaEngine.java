package gale.engine.viaversion;

/** Augustus's built-in ViaVersion, reduced to the target version the ported code reads (always 1.8 in Gale). */
public class ViaEngine {
   public static ProtocolVersion targetProtocolVersion = ProtocolVersion.v1_8;

   /** Below this a motion component is set to 0 (1.8: 0.005, 1.9+: 0.003), as in Augustus. */
   public static double getMotionZeroThreshold() {
      return targetProtocolVersion.newerThan(ProtocolVersion.v1_9) ? 0.003 : 0.005;
   }
}

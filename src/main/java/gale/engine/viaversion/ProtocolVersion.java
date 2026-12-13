package gale.engine.viaversion;

/**
 * The part of ViaVersion's ProtocolVersion the ported modules compare against. Gale runs on a plain 1.8.9 client, so
 * the target is always 1.8 (protocol 47); servers on newer versions reach it through their own ViaVersion.
 */
public final class ProtocolVersion {
   public static final ProtocolVersion v1_8 = new ProtocolVersion(47, "1.8.x");
   public static final ProtocolVersion v1_9 = new ProtocolVersion(107, "1.9");
   private final int version;
   private final String name;

   private ProtocolVersion(int version, String name) {
      this.version = version;
      this.name = name;
   }

   public int getVersion() {
      return this.version;
   }

   public String getName() {
      return this.name;
   }

   public boolean newerThan(ProtocolVersion other) {
      return this.version > other.version;
   }

   public boolean newerThanOrEqualTo(ProtocolVersion other) {
      return this.version >= other.version;
   }

   public boolean olderThan(ProtocolVersion other) {
      return this.version < other.version;
   }

   public boolean olderThanOrEqualTo(ProtocolVersion other) {
      return this.version <= other.version;
   }

   @Override
   public String toString() {
      return this.name;
   }
}

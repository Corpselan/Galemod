package gale.engine.vendor;

/** One entry of {@link PlayerEffectRegistry} (never created in the port). */
public class PlayerEffectEntry {
   private final String playerName;
   private final String effectName;
   private final String effectData;
   private final int effectSlot;

   public PlayerEffectEntry(String playerName, String effectName, String effectData, int effectSlot) {
      this.playerName = playerName;
      this.effectName = effectName;
      this.effectData = effectData;
      this.effectSlot = effectSlot;
   }

   public String getEffectData() {
      return this.effectData;
   }

   public String getEffectName() {
      return this.effectName;
   }

   public String getPlayerName() {
      return this.playerName;
   }

   public int getEffectSlot() {
      return this.effectSlot;
   }
}

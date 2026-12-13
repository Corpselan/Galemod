package gale.engine.vanilla;

import gale.engine.ui.account.AccountEntry;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Session;

/**
 * What Augustus added to Session and Minecraft for its account manager: the account a session was logged in from
 * (Augustus kept it in Session), Minecraft.setSession (the field is final in vanilla), the play time and "not banned
 * here" bookkeeping, and switching authlib's (private, final) server addresses for TheAltening and EasyMC.
 */
public final class Sessions {
   private static final Map<Session, AccountEntry> ACCOUNTS = new WeakHashMap<Session, AccountEntry>();

   private Sessions() {
   }

   /** A session for an account (Augustus's Session(..., certificates, accountEntry)); type as in Session.Type. */
   public static Session create(String username, String uuid, String token, String type, AccountEntry account) {
      Session session = new Session(username, uuid, token, type);
      if (account != null) {
         synchronized (ACCOUNTS) {
            ACCOUNTS.put(session, account);
         }
      }

      return session;
   }

   public static AccountEntry getAccountEntry(Session session) {
      if (session == null) {
         return null;
      }

      synchronized (ACCOUNTS) {
         return ACCOUNTS.get(session);
      }
   }

   /** Minecraft.session is final: reflection can still set an instance field (Mixin 0.7 has no mutable accessors). */
   public static void setSession(Minecraft mc, Session session) {
      net.minecraftforge.fml.relauncher.ReflectionHelper.setPrivateValue(Minecraft.class, mc, session, "session", "field_71449_j");
   }

   /** Augustus's Session.updatePlayTime: joining a server (true) marks it "not banned" and starts the clock. */
   public static void updatePlayTime(Session session, boolean playing) {
      AccountEntry account = getAccountEntry(session);
      if (account == null) {
         return;
      }

      Minecraft mc = Minecraft.getMinecraft();
      if (playing && mc.getCurrentServerData() != null && mc.getCurrentServerData().serverIP != null && !mc.isSingleplayer()) {
         account.markUnbannedOnServer(mc.getCurrentServerData().serverIP);
      }

      if (playing && account.getSessionStartTime() <= 0L) {
         account.setSessionStartTime(System.currentTimeMillis());
      } else if (!playing && account.getSessionStartTime() > 0L) {
         account.addPlayTime(System.currentTimeMillis() - account.getSessionStartTime());
         account.setSessionStartTime(-1L);
      }
   }

   /** Sets a private static final field (authlib's server addresses; Augustus's authlib had them public). */
   public static void setStatic(Class<?> owner, String name, Object value) {
      try {
         Field field = owner.getDeclaredField(name);
         field.setAccessible(true);
         Field modifiers = Field.class.getDeclaredField("modifiers");
         modifiers.setAccessible(true);
         modifiers.setInt(field, field.getModifiers() & ~Modifier.FINAL);
         field.set(null, value);
      } catch (ReflectiveOperationException e) {
         throw new IllegalStateException("Could not set " + owner.getSimpleName() + "." + name, e);
      }
   }
}

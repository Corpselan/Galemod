package gale.engine.ui.account;

import gale.Gale;
import gale.engine.config.AccountConfigStorage;
import gale.engine.utils.BanMessageParser;
import gale.engine.vanilla.Sessions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiListExtended;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ServerListEntryNormal;
import net.minecraft.client.gui.ServerSelectionList;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.util.IChatComponent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/**
 * Augustus's account manager in Gale's menus, without patching them: an "账号" button on the main menu and the server
 * list, "标记封禁" on the server list (marks the selected server as banned for the account in use, Augustus's "Mark
 * banned"), ban messages recognised when you are kicked (gale.engine.mixin.MixinGuiDisconnected), the play time and
 * "not banned here" when you join, and the accounts saved.
 */
public final class AccountHooks {
   private static final int ACCOUNTS_BUTTON = 0x6A1;
   private static final int MARK_BANNED_BUTTON = -1338;
   private static final Minecraft mc = Minecraft.getMinecraft();
   private boolean playing;

   private AccountHooks() {
   }

   public static void install() {
      AccountHooks hooks = new AccountHooks();
      MinecraftForge.EVENT_BUS.register(hooks);
      FMLCommonHandler.instance().bus().register(hooks);
      try {
         // saved accounts log back in as they load (Augustus's behaviour): that reports to the account screen
         if (AccountManagerScreen.instance == null) {
            new AccountManagerScreen();
         }

         AccountConfigStorage.instance().load();
      } catch (Throwable t) {
         Gale.LOG.error("[Engine] could not load the saved accounts", t);
      }

      Runtime.getRuntime().addShutdownHook(new Thread(AccountHooks::save, "Gale accounts"));
   }

   public static void save() {
      try {
         AccountConfigStorage.instance().save();
      } catch (Throwable t) {
         Gale.LOG.error("[Engine] could not save the accounts", t);
      }
   }

   @SubscribeEvent
   public void onInitGui(GuiScreenEvent.InitGuiEvent.Post event) {
      GuiScreen gui = event.gui;
      if (gui instanceof GuiMainMenu) {
         event.buttonList.add(new GuiButton(ACCOUNTS_BUTTON, gui.width - 84, 4, 80, 20, "账号"));
      } else if (gui instanceof GuiMultiplayer) {
         event.buttonList.add(new GuiButton(ACCOUNTS_BUTTON, gui.width / 2 - 154, 6, 74, 20, "账号"));
         event.buttonList.add(new GuiButton(MARK_BANNED_BUTTON, gui.width / 2 + 80, 6, 74, 20, "标记封禁"));
      }
   }

   @SubscribeEvent
   public void onAction(GuiScreenEvent.ActionPerformedEvent.Pre event) {
      if (!(event.gui instanceof GuiMainMenu) && !(event.gui instanceof GuiMultiplayer)) {
         return;
      }

      if (event.button.id == ACCOUNTS_BUTTON) {
         AccountManagerScreen screen = AccountManagerScreen.instance != null ? AccountManagerScreen.instance : new AccountManagerScreen();
         screen.setParentScreen(event.gui);
         mc.displayGuiScreen(screen);
         event.setCanceled(true);
      } else if (event.button.id == MARK_BANNED_BUTTON && event.gui instanceof GuiMultiplayer) {
         markSelectedBanned((GuiMultiplayer)event.gui);
         event.setCanceled(true);
      }
   }

   private static void markSelectedBanned(GuiMultiplayer gui) {
      AccountEntry account = Sessions.getAccountEntry(mc.getSession());
      if (account == null) {
         return;
      }

      ServerSelectionList list = ReflectionHelper.getPrivateValue(GuiMultiplayer.class, gui, "serverListSelector", "field_146803_h");
      int selected = list.func_148193_k();
      if (selected < 0) {
         return;
      }

      GuiListExtended.IGuiListEntry entry = list.getListEntry(selected);
      if (entry instanceof ServerListEntryNormal) {
         ServerData server = ((ServerListEntryNormal)entry).getServerData();
         if (server != null) {
            account.markBannedOnServer(server.serverIP, 0L);
            save();
         }
      }
   }

   /** GuiDisconnected was opened with this message: a ban message marks the server banned for the account in use. */
   public static void onDisconnected(IChatComponent message) {
      AccountEntry account = Sessions.getAccountEntry(mc.getSession());
      ServerData server = mc.getCurrentServerData();
      if (message == null || account == null || server == null || server.serverIP == null) {
         return;
      }

      String text = message.getUnformattedText();
      if (BanMessageParser.isBanMessage(text)) {
         account.markBannedOnServer(server.serverIP, BanMessageParser.parseBanDurationMillis(text));
         save();
      }
   }

   @SubscribeEvent
   public void onJoin(EntityJoinWorldEvent event) {
      if (event.entity == mc.thePlayer && event.world.isRemote && !this.playing && !mc.isSingleplayer()) {
         this.playing = true;
         Sessions.updatePlayTime(mc.getSession(), true);
      }
   }

   @SubscribeEvent
   public void onLeave(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
      if (this.playing) {
         this.playing = false;
         mc.addScheduledTask(() -> {
            Sessions.updatePlayTime(mc.getSession(), false);
            save();
         });
      }
   }
}

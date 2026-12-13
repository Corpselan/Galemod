package gale.engine.utils.file;

import gale.engine.Engine;
import java.util.Locale;
import gale.engine.utils.interfaces.MC;

public class ClientPaths implements MC {
   public static final String CLIENT_DIR;

   static {
      CLIENT_DIR = ClientFileUtil.WORKING_DIR + "galemod" + java.io.File.separator + "engine";
   }

   public static void init() {
   }
}

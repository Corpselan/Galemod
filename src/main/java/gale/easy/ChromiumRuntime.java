package gale.easy;

import me.friwi.jcefmaven.CefAppBuilder;
import org.cef.CefApp;
import java.io.File;
import java.util.concurrent.CompletableFuture;

/** One lazily initialized browser process per game, shared across editor openings. */
public final class ChromiumRuntime {
    private static CompletableFuture<CefApp> future;
    public static volatile String status="Preparing Chromium";
    private ChromiumRuntime(){}
    public static synchronized CompletableFuture<CefApp> start(File directory){
        if(future!=null)return future;
        future=new CompletableFuture<>();
        Thread loader=new Thread(()->{
            try{
                CefAppBuilder builder=new CefAppBuilder();
                builder.setInstallDir(directory);
                builder.setProgressHandler((state,progress)->status=state.toString()+(progress>=0?" "+Math.round(progress)+"%":""));
                builder.getCefSettings().windowless_rendering_enabled=true;
                builder.getCefSettings().log_file=new File(directory,"chromium.log").getAbsolutePath();
                builder.getCefSettings().cache_path=new File(directory,"cache").getAbsolutePath();
                builder.addJcefArgs("--disable-gpu","--disable-gpu-compositing","--disable-background-networking","--disable-component-update");
                CefApp app=builder.build();status="Chromium ready";
                Runtime.getRuntime().addShutdownHook(new Thread(app::dispose,"Gale-Chromium-Shutdown"));
                future.complete(app);
            }catch(Throwable t){status=t.toString();future.completeExceptionally(t);}
        },"Gale-Chromium-Loader");
        loader.setDaemon(true);loader.start();return future;
    }
}

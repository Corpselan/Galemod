package gale.easy;

import com.google.gson.*;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;

/** Private, loopback-only editor host. No network/CDN dependency for the editor itself. */
public final class EditorServer implements AutoCloseable {
    public interface Handler { JsonObject handle(String action,JsonObject request) throws Exception; }
    private final Handler handler;
    private final HttpServer server;
    private final ExecutorService workers;
    private final String prefix,origin;
    public EditorServer(Handler handler) throws IOException {
        this.handler=handler;
        byte[] token=new byte[24];new SecureRandom().nextBytes(token);
        prefix="/"+Base64.getUrlEncoder().withoutPadding().encodeToString(token)+"/";
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),8);
        origin="http://127.0.0.1:"+server.getAddress().getPort();
        workers=new ThreadPoolExecutor(2,2,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(16),r->{Thread t=new Thread(r,"Gale-Easy-HTTP");t.setDaemon(true);return t;});
        server.setExecutor(workers);server.createContext("/",this::handle);
    }
    public void start(){server.start();}
    public String url(){return origin+prefix+"index.html";}
    private void handle(HttpExchange exchange) throws IOException {
        try {
            String host=exchange.getRequestHeaders().getFirst("Host");
            if(!("127.0.0.1:"+server.getAddress().getPort()).equals(host)){reply(exchange,403,"text/plain","Forbidden");return;}
            String requestOrigin=exchange.getRequestHeaders().getFirst("Origin");
            if(requestOrigin!=null&&!origin.equals(requestOrigin)){reply(exchange,403,"text/plain","Forbidden");return;}
            String path=exchange.getRequestURI().getRawPath();
            if(!path.startsWith(prefix)){reply(exchange,404,"text/plain","Not found");return;}
            String route=path.substring(prefix.length());
            if(route.startsWith("api/")) {
                if(!"POST".equals(exchange.getRequestMethod())){reply(exchange,405,"text/plain","POST required");return;}
                String type=exchange.getRequestHeaders().getFirst("Content-Type");
                if(type==null||!type.toLowerCase(Locale.ROOT).startsWith("application/json")){reply(exchange,415,"text/plain","JSON required");return;}
                String action=route.substring(4);
                if(!Arrays.asList("list","read","preview","save","saveJava","settings","setSetting","toggle","reload","folder","exportJava","exportProject","close","catalog","b4list","b4read").contains(action)){reply(exchange,404,"text/plain","Not found");return;}
                byte[] body=read(exchange.getRequestBody(),ScriptStore.MAX_BYTES);
                JsonObject request=new JsonParser().parse(new String(body,StandardCharsets.UTF_8)).getAsJsonObject();
                JsonObject response=handler.handle(action,request);
                reply(exchange,200,"application/json",response.toString());return;
            }
            if(!"GET".equals(exchange.getRequestMethod())){reply(exchange,405,"text/plain","GET required");return;}
            // the bundled Blockly runtime (see blockly/NOTICE.txt): a fixed list of files, served as bytes
            if(BLOCKLY.containsKey(route)){
                try(InputStream in=EditorServer.class.getResourceAsStream("/assets/galemod/html/easy/"+route)){
                    if(in==null){reply(exchange,404,"text/plain","Editor resource missing");return;}
                    replyBytes(exchange,BLOCKLY.get(route),read(in,4*1024*1024));return;
                }
            }
            String type;
            switch(route){case "index.html":type="text/html";break;case "editor.js":case "convert.js":type="application/javascript";break;case "style.css":type="text/css";break;default:reply(exchange,404,"text/plain","Not found");return;}
            try(InputStream in=EditorServer.class.getResourceAsStream("/assets/galemod/html/easy/"+route)){
                if(in==null){reply(exchange,404,"text/plain","Editor resource missing");return;}
                reply(exchange,200,type,new String(read(in,4*1024*1024),StandardCharsets.UTF_8));
            }
        }catch(Exception e){
            JsonObject error=new JsonObject();String message=e.getMessage();error.addProperty("error",message==null?e.getClass().getSimpleName():message);
            reply(exchange,400,"application/json",error.toString());
        }finally{exchange.close();}
    }
    private static byte[] read(InputStream in,int limit)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;
        while((n=in.read(b))!=-1){if(out.size()+n>limit)throw new IOException("请求过大");out.write(b,0,n);}return out.toByteArray();
    }
    private static void reply(HttpExchange e,int status,String type,String text)throws IOException{
        Headers h=e.getResponseHeaders();h.set("Content-Type",type+"; charset=utf-8");h.set("Cache-Control","no-store");
        h.set("Referrer-Policy","no-referrer");h.set("X-Content-Type-Options","nosniff");h.set("X-Frame-Options","DENY");
        h.set("Content-Security-Policy","default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; connect-src 'self'; img-src 'self' data:; base-uri 'none'; form-action 'none'; frame-ancestors 'none'");
        byte[] bytes=text.getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(status,bytes.length);e.getResponseBody().write(bytes);
    }
    private static final Map<String,String> BLOCKLY=new HashMap<>();
    static {
        BLOCKLY.put("blockly/blockly_compressed.js","application/javascript; charset=utf-8");
        BLOCKLY.put("blockly/zh-hans.js","application/javascript; charset=utf-8");
        for(String f:new String[]{"sprites.png","quote0.png","quote1.png","pilcrow.png"})BLOCKLY.put("blockly/media/"+f,"image/png");
        for(String f:new String[]{"sprites.svg","delete-icon.svg","dropdown-arrow.svg","foldout-icon.svg","resize-handle.svg"})BLOCKLY.put("blockly/media/"+f,"image/svg+xml");
        for(String f:new String[]{"handopen.cur","handclosed.cur","handdelete.cur"})BLOCKLY.put("blockly/media/"+f,"image/x-icon");
        BLOCKLY.put("blockly/media/1x1.gif","image/gif");
    }
    private static void replyBytes(HttpExchange e,String type,byte[] bytes)throws IOException{
        Headers h=e.getResponseHeaders();h.set("Content-Type",type);h.set("Cache-Control","max-age=3600");
        h.set("Referrer-Policy","no-referrer");h.set("X-Content-Type-Options","nosniff");
        e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);
    }
    @Override public void close(){server.stop(0);workers.shutdownNow();}
}

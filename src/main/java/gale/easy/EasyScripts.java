package gale.easy;

import com.google.gson.*;
import gale.Gale;
import gale.core.Scheduler;
import gale.event.impl.*;
import gale.module.Category;
import gale.module.Module;
import gale.util.ChatUtil;
import gale.util.RenderUtil;
import gale.module.setting.*;
import gale.event.CancellableEvent;
import net.minecraft.client.Minecraft;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Gale-native scripts: separate format, API, directory and lifecycle from B4 scripts. */
public final class EasyScripts {
    private static final Minecraft MC=Minecraft.getMinecraft();
    private static final Map<String,ScriptModule> LOADED=new LinkedHashMap<>();
    private static final Map<String,String> ERRORS=new LinkedHashMap<>();
    private static final Map<String,String> REVISIONS=new LinkedHashMap<>();
    private static final ExecutorService COMPILER=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"Gale-Easy-Compiler");t.setDaemon(true);return t;});
    private static ScriptStore store;
    private static boolean loading, queued;
    private static EditorServer server;
    private EasyScripts() { }

    public static void install() {
        if(store!=null)return;
        try {
            // JNI classes and our package-level OSR adapter must share the application loader.
            net.minecraft.launchwrapper.Launch.classLoader.addClassLoaderExclusion("org.cef.");
            net.minecraft.launchwrapper.Launch.classLoader.addClassLoaderExclusion("me.friwi.");
            store=new ScriptStore(new File(Gale.config().dir(),"easy-scripts").toPath());
            Gale.modules().register(new EasyModule());
            // values scripts give hooked game methods: as the parameter's type (numbers, text, B4 objects...)
            gale.easy.boot.HookEvent.coerce=JavaAccess::arg;
            // the API block catalog (reflection over Gale's functions and the B4 API) is built once, here
            try { EasyApi.catalog(); } catch (Throwable t) { Gale.LOG.warn("Easy API catalog could not be built", t); }
            reload();
            if(Boolean.getBoolean("gale.easytest"))Class.forName("gale.devtest.EasyInGameTest").getMethod("start").invoke(null);
        } catch (Exception e) { Gale.LOG.error("Gale Easy scripts could not start",e); }
    }
    public static ScriptStore store() { if(store==null)throw new IllegalStateException("脚本系统尚未初始化"); return store; }
    public static String editorUrl() throws IOException {
        if (server==null) { server=new EditorServer(EasyScripts::handle); server.start(); }
        return server.url();
    }
    public static void open() {
        try { MC.displayGuiScreen(new EasyScreen(MC.currentScreen)); }
        catch (Exception e) { ChatUtil.error("积木编辑器无法打开: "+e.getMessage()); }
    }
    public static void command(String[] args) {
        if(args.length==0 || args[0].equalsIgnoreCase("editor")) { open(); return; }
        switch(args[0].toLowerCase(Locale.ROOT)) {
            case "reload": reload(); ChatUtil.print("正在重新加载 Gale 脚本"); break;
            case "folder": openFolder(); break;
            case "list": for(ScriptModule m:LOADED.values())ChatUtil.print(m.getName()+": "+(m.isEnabled()?"ON":"OFF")); break;
            default: ChatUtil.print("/gale scripts [editor|reload|folder|list]");
        }
    }
    private static void openFolder() {
        try { java.awt.Desktop.getDesktop().open(store().root().toFile()); }
        catch (Exception e) { ChatUtil.print(store().root().toString()); }
    }
    public static void reload() {
        if(loading){queued=true;return;}
        loading=true;
        Map<String,String> previous=new HashMap<>(REVISIONS);
        COMPILER.execute(()->{
            List<String> names;
            try { names=store().names(); }
            catch(Exception e){ Scheduler.main(()->{ERRORS.put("system",e.toString());finishReload();});return; }
            for(String name:names) {
                try {
                    ScriptStore.Entry entry=store().read(name);
                    if(entry.revision.equals(previous.get(name)))continue;
                    ScriptCompiler.Result result=ScriptCompiler.compile(name,entry.source,store().root().resolve(".compiled"),ScriptCompiler.classpath());
                    Scheduler.main(()->apply(entry,result));
                } catch(Exception e){Scheduler.main(()->ERRORS.put(name,e.getMessage()==null?e.toString():e.getMessage()));}
            }
            Scheduler.main(()->{
                for(String n:new ArrayList<>(LOADED.keySet()))if(!names.contains(n))remove(n);
                ERRORS.keySet().removeIf(n->!names.contains(n)&&!n.equals("system"));
                finishReload();
            });
        });
    }
    private static void finishReload(){loading=false;if(queued){queued=false;reload();}}
    private static void apply(ScriptStore.Entry entry, ScriptCompiler.Result result) {
        try {
            if(!store().read(entry.name).revision.equals(entry.revision)){result.close();queued=true;return;}
            if(!result.ok()){String diagnostic=String.join("\n",result.errors);ERRORS.put(entry.name,diagnostic);Gale.LOG.warn("Easy script compilation failed: "+entry.name+"\n"+diagnostic);return;}
            ScriptModule old=LOADED.get(entry.name);
            Module conflict=Gale.modules().get(entry.name);
            if(conflict!=null && conflict!=old)throw new IllegalArgumentException("脚本名与现有模块冲突，请改名: "+entry.name);
            GaleScript script=result.instantiate();
            ScriptModule module=new ScriptModule(entry.name,script,result);
            JsonObject state=old==null?null:Gale.config().snapshot(old);
            remove(entry.name);
            Gale.modules().register(module);
            LOADED.put(entry.name,module);
            REVISIONS.put(entry.name,entry.revision);
            // onLoad first (sub-modules, commands), then the saved state switches it on
            module.load();
            if(state==null)Gale.config().applySaved(module);else Gale.config().restore(module,state);
            ERRORS.remove(entry.name);
        }catch(Exception|LinkageError e){result.close();ERRORS.put(entry.name,e.toString());Gale.LOG.warn("Easy script load failed: "+entry.name,e);}
    }
    private static void remove(String name) {
        ScriptModule old=LOADED.remove(name);
        REVISIONS.remove(name);
        if(old==null)return;
        Gale.config().keep(old);old.dispose();old.setEnabled(false);Gale.modules().unregister(old);old.compiled.close();
    }
    /** Invoked on the HTTP worker. Every game operation is marshalled through Scheduler. */
    private static JsonObject handle(String action, JsonObject request) throws Exception {
        // read-only and cached: answered here, without waiting for the game thread
        if(action.equals("catalog")){JsonObject r=new JsonObject();r.add("catalog",EasyApi.catalog());return r;}
        CompletableFuture<JsonObject> future=new CompletableFuture<>();
        Scheduler.main(()->{try{future.complete(handleMain(action,request));}catch(Throwable e){future.completeExceptionally(e);}});
        try { return future.get(10,TimeUnit.SECONDS); }
        catch(ExecutionException e){throw new IllegalArgumentException(e.getCause().getMessage(),e.getCause());}
    }
    static JsonObject handleMain(String action, JsonObject request) throws Exception {
        JsonObject response=new JsonObject();
        String name=EasyGenerator.str(request,"name","");
        switch(action) {
            case "saveJava": {
                if(Gale.modules().get(name)!=null&&!LOADED.containsKey(name))throw new IllegalArgumentException("脚本名与现有模块冲突");
                ScriptStore.Entry e=store().saveJava(name,request.get("source").getAsString(),EasyGenerator.str(request,"revision",""));response.addProperty("revision",e.revision);reload();break;
            }
            case "settings": {
                ScriptModule m=LOADED.get(name);if(m==null)throw new IllegalArgumentException("脚本尚未加载");JsonArray settings=new JsonArray();
                for(ScriptSetting d:m.script.settings()){Setting<?> actual=m.getSetting(d.name);JsonObject s=new JsonObject();s.addProperty("name",d.name);s.addProperty("type",d.type);s.add("value",actual.toJson());s.addProperty("min",d.min);s.addProperty("max",d.max);s.addProperty("step",d.step);JsonArray options=new JsonArray();for(String option:d.options)options.add(new JsonPrimitive(option));s.add("options",options);settings.add(s);}response.add("settings",settings);break;
            }
            case "setSetting": {
                ScriptModule m=LOADED.get(name);if(m==null)throw new IllegalArgumentException("脚本尚未加载");Setting<?> s=m.getSetting(request.get("setting").getAsString());if(s==null||!s.parse(request.get("value").getAsString()))throw new IllegalArgumentException("参数值无效");response.add("value",s.toJson());break;
            }
            case "close": if(MC.currentScreen instanceof EasyScreen)((EasyScreen)MC.currentScreen).back();break;
            case "list": {
                JsonArray list=new JsonArray();
                for(String n:store().names()) {
                    JsonObject item=new JsonObject();item.addProperty("name",n);
                    ScriptModule m=LOADED.get(n);item.addProperty("enabled",m!=null&&m.isEnabled());
                    item.addProperty("loaded",m!=null);item.addProperty("error",ERRORS.get(n));list.add(item);
                }
                response.add("scripts",list);response.addProperty("loading",loading);
                response.addProperty("compiler",javax.tools.ToolProvider.getSystemJavaCompiler()!=null);
                response.addProperty("systemError",ERRORS.get("system"));break;
            }
            case "read": {
                ScriptStore.Entry e=store().read(name);response.add("project",e.project);response.addProperty("source",e.source);response.addProperty("revision",e.revision);break;
            }
            case "catalog": response.add("catalog",EasyApi.catalog());break;
            // Raven B4 scripts Gale runs (galemod/scripts): listed and read so the editor can turn them into blocks
            case "b4list": {
                JsonArray list=new JsonArray();
                java.io.File[] files=gale.b4script.ScriptManager.folder().listFiles();
                if(files!=null){Arrays.sort(files,Comparator.comparing(java.io.File::getName,String.CASE_INSENSITIVE_ORDER));for(java.io.File f:files)if(f.isFile()&&f.getName().endsWith(".java"))list.add(new JsonPrimitive(f.getName()));}
                response.add("scripts",list);break;
            }
            case "b4read": {
                String file=EasyGenerator.str(request,"file","");
                if(!file.matches("[A-Za-z0-9_ ()\\-.]{1,96}\\.java")||file.startsWith(".")||file.contains(".."))throw new IllegalArgumentException("脚本文件名无效");
                java.io.File f=new java.io.File(gale.b4script.ScriptManager.folder(),file);
                if(!f.isFile()||f.length()>ScriptStore.MAX_BYTES)throw new IllegalArgumentException("没有这个脚本");
                response.addProperty("source",new String(java.nio.file.Files.readAllBytes(f.toPath()),java.nio.charset.StandardCharsets.UTF_8));break;
            }
            case "preview": response.addProperty("source",EasyGenerator.generate(name,request.getAsJsonObject("project")));break;
            case "exportJava": {
                String source=EasyGenerator.generate(name,request.getAsJsonObject("project"));
                store().export(name,".java",source);break;
            }
            case "exportProject": {
                JsonObject project=request.getAsJsonObject("project");EasyGenerator.generate(name,project);
                store().export(name,".gale.json",new GsonBuilder().setPrettyPrinting().create().toJson(project));break;
            }
            case "save": {
                if(Gale.modules().get(name)!=null && !LOADED.containsKey(name))throw new IllegalArgumentException("脚本名与现有模块冲突，请改名");
                ScriptStore.Entry e=store().save(name,request.getAsJsonObject("project"),EasyGenerator.str(request,"revision",""));
                response.addProperty("revision",e.revision);reload();break;
            }
            case "toggle": {
                ScriptModule module=LOADED.get(name);
                if(module==null)throw new IllegalArgumentException("脚本尚未编译加载，请查看错误信息");
                module.setEnabled(!module.isEnabled());response.addProperty("enabled",module.isEnabled());break;
            }
            case "reload":reload();break;
            case "folder":openFolder();break;
            default:throw new IllegalArgumentException("未知操作");
        }
        return response;
    }
    private static final class EasyModule extends Module {
        EasyModule(){
            super("Gale Scripts",Category.SCRIPTS,"Gale 自己的脚本与 Easy Mode 积木编辑器");alwaysOn();
            bool("Open editor",false).onChange(v->{if(v){getSetting("Open editor").parse("false");Scheduler.main(EasyScripts::open);}});
            bool("Reload",false).onChange(v->{if(v){getSetting("Reload").parse("false");reload();}});
        }
        @Override public String getInfo(){return loading?"Compiling...":LOADED.size()+" Gale scripts";}
    }
    // ===================================================================== chat commands and shared data
    /** ".name args" typed in chat: the script that registered the command gets it (nothing goes to the server). */
    private static final Map<String,ScriptModule> COMMANDS=new ConcurrentHashMap<>();
    private static final Map<String,String> COMMAND_DOCS=new ConcurrentHashMap<>();
    /** Data scripts share with each other (script:share / script:shared). */
    static final Map<String,Object> SHARED=new ConcurrentHashMap<>();
    private static gale.event.Listener<PacketEvent.Send> commandHook;
    private static final ScheduledExecutorService LATER=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"Gale-Script-Later");t.setDaemon(true);return t;});
    private static void hookCommands(){
        if(commandHook!=null)return;
        commandHook=Gale.BUS.listener(PacketEvent.Send.class,gale.event.Priority.HIGHEST,e->{
            if(!(e.getPacket() instanceof net.minecraft.network.play.client.C01PacketChatMessage))return;
            String msg=((net.minecraft.network.play.client.C01PacketChatMessage)e.getPacket()).getMessage();
            if(msg==null||msg.length()<2||msg.charAt(0)!='.')return;
            String body=msg.substring(1).trim();
            String cmd=body.split("\\s+",2)[0].toLowerCase(Locale.ROOT);
            if(cmd.equals("scmd")){e.setCancelled(true);Scheduler.main(()->{if(COMMANDS.isEmpty())ChatUtil.print("没有脚本命令");for(Map.Entry<String,String> c:new TreeMap<>(COMMAND_DOCS).entrySet())ChatUtil.print("."+c.getKey()+"  "+c.getValue());});return;}
            ScriptModule m=COMMANDS.get(cmd);
            if(m==null)return;
            e.setCancelled(true);
            String args=body.length()>cmd.length()?body.substring(cmd.length()).trim():"";
            Scheduler.main(()->m.runCommand(cmd,args));
        },"EasyScripts commands");
        Gale.BUS.register(commandHook);
    }

    /** What a script command handler reads with the event field block. */
    public static final class CommandEvent {
        public final String command, args;
        public final List<Object> argList;
        CommandEvent(String command,String args){this.command=command;this.args=args;this.argList=new ArrayList<>(args.isEmpty()?Collections.emptyList():Arrays.asList((Object[])args.split("\\s+")));}
    }
    /** A sub-module switched (moduleEnable / moduleDisable). */
    public static final class ModuleToggleEvent {
        public final String module;public final boolean enabled;
        ModuleToggleEvent(String module,boolean enabled){this.module=module;this.enabled=enabled;}
    }
    /** A module a script registers for itself: shown in the module list, with its own settings and key bind. */
    static final class SubModule extends Module {
        final ScriptModule owner;
        SubModule(ScriptModule owner,String name,Category category,String description){super(name,category,description);this.owner=owner;}
        @Override protected void onEnable(){owner.subToggled(this,true);}
        @Override protected void onDisable(){owner.subToggled(this,false);}
        void addBool(String n,boolean d){if(getSetting(n)==null)bool(n,d);}
        void addNumber(String n,double d,double min,double max,double step){if(getSetting(n)==null)number(n,d,min,max,step);}
        void addMode(String n,String d,String[] options){if(getSetting(n)==null)mode(n,d,options);}
        void addText(String n,String d){if(getSetting(n)==null)text(n,d);}
    }

    private static final Set<String> LEGACY_EVENTS=new LinkedHashSet<>(Arrays.asList("tick","render","key","chat","join","update","postUpdate","motion","input","attack","mouse","screen","worldRender","leave","packetSend","packetReceive"));

    private static final class ScriptModule extends Module implements GaleScript.Host {
        final GaleScript script;
        final ScriptCompiler.Result compiled;
        boolean rendering, failed;
        int invocationDepth;
        Object currentEvent;
        String key="",chat="";
        long ticks;
        final boolean legacy;
        final Set<String> hooked=new HashSet<>();
        final Map<Integer,java.util.function.Consumer<Object>> taps=new HashMap<>();
        /** Hooks into game methods (gale.easy.boot): id → this script's handler. */
        final Map<Integer,gale.easy.boot.ScriptHooks.Handler> methodHooks=new HashMap<>();
        final List<SubModule> subs=new ArrayList<>();
        final Set<String> commands=new HashSet<>();
        final Map<Integer,Scheduler.Task> timers=new HashMap<>();
        int timerSerial;
        final List<net.minecraft.network.Packet<?>> heldOut=new ArrayList<>(),heldIn=new ArrayList<>();
        ScriptModule(String name,GaleScript script,ScriptCompiler.Result compiled){
            super(name,Category.valueOf(script.category()),script.description());this.script=script;this.compiled=compiled;script.attach(this);
            List<ScriptSetting> declared=script.settings();if(declared.size()>160)throw new IllegalArgumentException("最多 160 个脚本参数");
            for(ScriptSetting d:declared){switch(d.type){case "boolean":bool(d.name,(Boolean)d.value);break;case "number":number(d.name,((Number)d.value).doubleValue(),d.min,d.max,d.step);break;case "choice":mode(d.name,(String)d.value,d.options);break;case "color":color(d.name,GaleScript.colorValue(d.value));break;default:text(d.name,String.valueOf(d.value));}}
            Set<String> events=script.events();
            legacy=events==null;
            on(TickEvent.Pre.class,e->{ticks++;if(legacy||hooked.contains("tick"))invoke(script::onTick);});
            for(String ev:legacy?LEGACY_EVENTS:events)hook(ev);
        }
        /** Hooks one event (only events a script uses are hooked: an unused hook costs nothing). Game thread. */
        void hook(String ev){
            if(hooked.contains(ev))return;
            Integer id=EngineTap.id(ev);
            if(id!=null){
                hooked.add(ev);
                java.util.function.Consumer<Object> c=e->invokeEvent(e,()->script.onEvent(ev));
                taps.put(id,c);
                if(isEnabled())EngineTap.subscribe(id,c);
                return;
            }
            switch(ev){
                case "tick":case "enable":case "disable":case "load":case "command":case "moduleEnable":case "moduleDisable":case "hook":break;
                case "render":on(Render2DEvent.class,e->{
                    rendering=true;boolean depth=org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_DEPTH_TEST),cull=org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_CULL_FACE);
                    net.minecraft.client.renderer.GlStateManager.disableDepth();net.minecraft.client.renderer.GlStateManager.disableCull();
                    try{invokeEvent(e,script::onRender);}finally{rendering=false;if(depth)net.minecraft.client.renderer.GlStateManager.enableDepth();if(cull)net.minecraft.client.renderer.GlStateManager.enableCull();}
                });break;
                case "key":on(KeyEvent.class,e->{if(e.pressed){key=e.name();try{invokeEvent(e,script::onKey);}finally{key="";}}});break;
                case "chat":on(ChatEvent.class,e->{chat=e.text();try{invokeEvent(e,script::onChat);}finally{chat="";}});break;
                case "join":on(WorldEvent.Load.class,e->invokeEvent(e,script::onJoin));break;
                case "update":gale(UpdateEvent.class,ev);break;
                case "postUpdate":gale(PostUpdateEvent.class,ev);break;
                case "motion":gale(MotionEvent.class,ev);break;
                case "input":gale(InputEvent.class,ev);break;
                case "attack":gale(AttackEvent.class,ev);break;
                case "mouse":gale(MouseEvent.class,ev);break;
                case "screen":gale(GuiEvent.class,ev);break;
                case "worldRender":gale(Render3DEvent.class,ev);break;
                case "leave":gale(WorldEvent.Unload.class,ev);break;
                // network thread, as in B4; invoke is synchronized so a script never runs on two threads at once
                case "packetSend":gale(PacketEvent.Send.class,ev);break;
                case "packetReceive":gale(PacketEvent.Receive.class,ev);break;
                case "tickPost":gale(TickEvent.Post.class,ev);break;
                case "frame":gale(FrameEvent.class,ev);break;
                case "flag":gale(AntiCheatFlagEvent.class,ev);break;
                case "bedwarsAlert":gale(BedWarsAlertEvent.class,ev);break;
                case "blockBreakAnim":gale(BlockBreakAnimEvent.class,ev);break;
                case "entityJoin":gale(EntityJoinEvent.class,ev);break;
                case "entityStatus":gale(EntityStatusEvent.class,ev);break;
                case "explosion":gale(ExplosionEvent.class,ev);break;
                case "irc":gale(IrcMessageEvent.class,ev);break;
                case "knockback":gale(KnockbackEvent.class,ev);break;
                case "locraw":gale(LocrawEvent.class,ev);break;
                case "serverConnect":gale(ServerEvent.Connect.class,ev);break;
                case "serverDisconnect":gale(ServerEvent.Disconnect.class,ev);break;
                default:throw new IllegalArgumentException("未知事件: "+ev);
            }
            hooked.add(ev);
        }
        private <E> void gale(Class<E> type,String ev){on(type,e->invokeEvent(e,()->script.onEvent(ev)));}
        void load(){invoke(script::onLoad);}
        void runCommand(String cmd,String args){invokeEvent(new CommandEvent(cmd,args),()->script.onEvent("command"));}
        void subToggled(SubModule sub,boolean on){
            if(on&&!isEnabled())setEnabled(true);
            invokeEvent(new ModuleToggleEvent(sub.getName(),on),()->script.onEvent(on?"moduleEnable":"moduleDisable"));
        }
        /** The script is unloaded: its hooks, timers, sub-modules and commands go with it. */
        void dispose(){
            for(Map.Entry<Integer,java.util.function.Consumer<Object>> t:taps.entrySet())EngineTap.unsubscribe(t.getKey(),t.getValue());
            for(Map.Entry<Integer,gale.easy.boot.ScriptHooks.Handler> h:methodHooks.entrySet())gale.easy.boot.ScriptHooks.unsubscribe(h.getKey(),h.getValue());
            cancelTimers();releaseHeld();
            for(SubModule s:subs){Gale.config().keep(s);s.setEnabled(false);Gale.modules().unregister(s);}
            subs.clear();
            for(String c:commands){COMMANDS.remove(c,this);COMMAND_DOCS.remove(c);}
            commands.clear();
        }
        private synchronized void invokeEvent(Object event,Runnable r){Object old=currentEvent;currentEvent=event;try{invoke(r);}finally{currentEvent=old;}}
        @Override protected void onEnable(){
            failed=false;
            for(Map.Entry<Integer,java.util.function.Consumer<Object>> t:taps.entrySet())EngineTap.subscribe(t.getKey(),t.getValue());
            for(Map.Entry<Integer,gale.easy.boot.ScriptHooks.Handler> h:methodHooks.entrySet())gale.easy.boot.ScriptHooks.subscribe(h.getKey(),h.getValue());
            invoke(script::onEnable);
        }
        @Override protected void onDisable(){
            for(Map.Entry<Integer,java.util.function.Consumer<Object>> t:taps.entrySet())EngineTap.unsubscribe(t.getKey(),t.getValue());
            for(Map.Entry<Integer,gale.easy.boot.ScriptHooks.Handler> h:methodHooks.entrySet())gale.easy.boot.ScriptHooks.unsubscribe(h.getKey(),h.getValue());
            cancelTimers();releaseHeld();
            if(!failed)invoke(script::onDisable);
            for(SubModule s:subs)if(s.isEnabled())s.setEnabled(false);
        }
        private synchronized void invoke(Runnable r){
            if(failed)return;
            boolean entered=false;
            try{if(invocationDepth>=32)throw new IllegalStateException("脚本事件重入超过 32 层");if(invocationDepth++==0)script.beginEvent();entered=true;r.run();}
            catch(Throwable t){failed=true;ERRORS.put(getName(),"运行错误: "+t);Gale.LOG.error("Easy script failed: "+getName(),t);Scheduler.main(()->setEnabled(false));}
            finally{if(entered)invocationDepth--;}
        }
        private synchronized Object invokeValue(java.util.function.Supplier<Object> s){Object[] box={""};invoke(()->box[0]=s.get());return box[0];}
        @Override public Object sense(String name){
            switch(name){
                case "ticks":return ticks;case "fps":return Minecraft.getDebugFPS();case "key":return key;case "chat":return chat;
                case "inWorld":return mc.thePlayer!=null&&mc.theWorld!=null;
                case "screenWidth":return RenderUtil.resolution().getScaledWidth();case "screenHeight":return RenderUtil.resolution().getScaledHeight();
                case "hasTarget":return mc.pointedEntity instanceof net.minecraft.entity.EntityLivingBase;
                case "targetName":return mc.pointedEntity==null?"":mc.pointedEntity.getName();
                case "targetHealth":return mc.pointedEntity instanceof net.minecraft.entity.EntityLivingBase?((net.minecraft.entity.EntityLivingBase)mc.pointedEntity).getHealth():0d;
                case "targetMaxHealth":return mc.pointedEntity instanceof net.minecraft.entity.EntityLivingBase?((net.minecraft.entity.EntityLivingBase)mc.pointedEntity).getMaxHealth():0d;
                case "targetDistance":return mc.pointedEntity==null||mc.thePlayer==null?0d:mc.thePlayer.getDistanceToEntity(mc.pointedEntity);
            }
            if(mc.thePlayer==null)return name.equals("name")?"":0d;
            switch(name){
                case "name":return mc.thePlayer.getName();case "health":return mc.thePlayer.getHealth();
                case "maxHealth":return mc.thePlayer.getMaxHealth();case "armor":return mc.thePlayer.getTotalArmorValue();case "yaw":return mc.thePlayer.rotationYaw;case "pitch":return mc.thePlayer.rotationPitch;
                case "x":return mc.thePlayer.posX;case "y":return mc.thePlayer.posY;case "z":return mc.thePlayer.posZ;
                case "speed":return Math.hypot(mc.thePlayer.motionX,mc.thePlayer.motionZ)*20;
                case "onGround":return mc.thePlayer.onGround;case "sneaking":return mc.thePlayer.isSneaking();
                case "moving":return mc.thePlayer.movementInput!=null&&(mc.thePlayer.movementInput.moveForward!=0||mc.thePlayer.movementInput.moveStrafe!=0);
                default:return 0d;
            }
        }
        @Override public Object api(String key,Object[] values){
            if(key.startsWith("script:"))return JavaAccess.out(scriptApi(key.substring(7),values));
            if(key.startsWith("packet:"))return JavaAccess.out(packetApi(key.substring(7),values));
            return EasyApi.invoke(key,values);
        }
        private static Object a(Object[] v,int i){return i<v.length?v[i]:"";}
        private static String s(Object[] v,int i){return GaleScript.text(a(v,i));}
        private static Object[] rest(Object[] v,int from){return from>=v.length?new Object[0]:Arrays.copyOfRange(v,from,v.length);}
        private static Object[] trim(Object[] v){int n=v.length;while(n>0&&(v[n-1]==null||"".equals(v[n-1])))n--;return Arrays.copyOf(v,n);}
        private Object scriptApi(String fn,Object[] v){
            switch(fn){
                case "listen":{String ev=s(v,0);if(!EasyGenerator.EVENTS.contains(ev)&&!EasyGenerator.EXTRA_EVENTS.contains(ev))throw new IllegalArgumentException("未知事件: "+ev);
                    if(MC.isCallingFromMinecraftThread())hook(ev);else Scheduler.main(()->hook(ev));return null;}
                case "hook":{
                    // a game method: from this start if it is in the boot list, otherwise written there for the next start
                    String cls=JavaAccess.type(a(v,0)).getName(),method=s(v,1).trim(),at=s(v,2).trim().toLowerCase(Locale.ROOT),desc=s(v,3).trim();
                    if(method.isEmpty())throw new IllegalArgumentException("要写方法名");
                    if(!at.equals("return"))at="head";
                    gale.easy.boot.ScriptHooks.Spec spec=new gale.easy.boot.ScriptHooks.Spec(cls,method,desc,at);
                    int id=gale.easy.boot.ScriptHooks.request(spec);
                    if(id<0){print("§e钩子 "+spec.key()+" 已登记，重启游戏后生效");return spec.key();}
                    if(!methodHooks.containsKey(id)){
                        gale.easy.boot.ScriptHooks.Handler h=e->invokeEvent(e,()->script.onEvent("hook"));
                        methodHooks.put(id,h);
                        if(isEnabled())gale.easy.boot.ScriptHooks.subscribe(id,h);
                    }
                    return spec.key();
                }
                case "hookStatus":return gale.easy.boot.ScriptHooks.status(s(v,0));
                case "hooks":return new ArrayList<Object>(gale.easy.boot.ScriptHooks.keys());
                case "eventObject":return currentEvent;
                case "eventType":return currentEvent==null?"":currentEvent.getClass().getSimpleName();
                case "eventFields":return currentEvent==null?new ArrayList<>():JavaAccess.fields(currentEvent);
                case "module":{
                    String n=s(v,0);if(!n.matches("[A-Za-z][A-Za-z0-9_ ]{0,47}"))throw new IllegalArgumentException("模块名须以英文字母开头，最多 48 字符");
                    for(SubModule sm:subs)if(sm.getName().equals(n))return n;
                    if(Gale.modules().get(n)!=null)throw new IllegalArgumentException("模块名已存在: "+n);
                    if(subs.size()>=32)throw new IllegalArgumentException("一个脚本最多注册 32 个模块");
                    Category cat;try{cat=Category.valueOf(s(v,1).trim().isEmpty()?"SCRIPTS":s(v,1).trim().toUpperCase(Locale.ROOT));}catch(IllegalArgumentException e){cat=Category.SCRIPTS;}
                    SubModule sm=new SubModule(this,n,cat,s(v,2).isEmpty()?getName()+" 的模块":s(v,2));
                    subs.add(sm);
                    Runnable reg=()->{Gale.modules().register(sm);Gale.config().applySaved(sm);};
                    if(MC.isCallingFromMinecraftThread())reg.run();else Scheduler.main(reg);
                    return n;
                }
                case "moduleBool":sub(s(v,0)).addBool(s(v,1),GaleScript.truth(a(v,2)));settingsChanged(s(v,0));return null;
                case "moduleNumber":{double d=GaleScript.number(a(v,2)),min=s(v,3).isEmpty()?0:GaleScript.number(a(v,3)),max=s(v,4).isEmpty()?Math.max(10,d):GaleScript.number(a(v,4)),step=s(v,5).isEmpty()?0.1:GaleScript.number(a(v,5));
                    sub(s(v,0)).addNumber(s(v,1),d,min,Math.max(min,max),step<=0?0.1:step);settingsChanged(s(v,0));return null;}
                case "moduleMode":{String[] options=s(v,3).split("\\s*,\\s*");String d=s(v,2).isEmpty()?options[0]:s(v,2);sub(s(v,0)).addMode(s(v,1),d,options);settingsChanged(s(v,0));return null;}
                case "moduleText":sub(s(v,0)).addText(s(v,1),s(v,2));settingsChanged(s(v,0));return null;
                case "command":{
                    String c=s(v,0).trim().toLowerCase(Locale.ROOT);if(c.startsWith("."))c=c.substring(1);
                    if(!c.matches("[a-z0-9_]{1,32}")||c.equals("scmd"))throw new IllegalArgumentException("命令名只能用字母、数字、下划线");
                    ScriptModule owner=COMMANDS.get(c);if(owner!=null&&owner!=this)throw new IllegalArgumentException("命令 ."+c+" 已被脚本 "+owner.getName()+" 占用");
                    COMMANDS.put(c,this);COMMAND_DOCS.put(c,s(v,1));commands.add(c);hookCommands();return null;
                }
                case "after":case "every":{
                    int t=(int)Math.max(1,Math.min(72000,GaleScript.number(a(v,0))));String block=s(v,1);Object[] args=trim(rest(v,2));
                    if(timers.size()>=256)throw new IllegalStateException("一个脚本最多 256 个计时器");
                    int id=++timerSerial;
                    Runnable run=()->{if(!isEnabled()){Scheduler.Task task=timers.remove(id);if(task!=null)task.cancel();return;}invoke(()->script.runBlock(block,args));};
                    Scheduler.Task task=fn.equals("after")?Scheduler.later(t,()->{timers.remove(id);run.run();}):Scheduler.every(t,run);
                    timers.put(id,task);return (double)id;
                }
                case "cancelTimer":{Scheduler.Task task=timers.remove((int)GaleScript.number(a(v,0)));if(task!=null)task.cancel();return null;}
                case "cancelTimers":cancelTimers();return null;
                case "share":{if(!SHARED.containsKey(s(v,0))&&SHARED.size()>=4096)throw new IllegalStateException("共享数据超过 4096 项");Object val=a(v,1);if(val==null||"".equals(val))SHARED.remove(s(v,0));else SHARED.put(s(v,0),val);return null;}
                case "shared":{Object val=SHARED.get(s(v,0));return val==null?"":val;}
                case "callScript":{
                    ScriptModule other=LOADED.get(s(v,0));if(other==null)throw new IllegalArgumentException("没有加载这个脚本: "+s(v,0));
                    String block=s(v,1);Object[] args=trim(rest(v,2));
                    return other==this?script.runBlock(block,args):other.invokeValue(()->other.script.runBlock(block,args));
                }
                case "scripts":return new ArrayList<Object>(LOADED.keySet());
                default:throw new IllegalArgumentException("没有这个脚本 API: script:"+fn);
            }
        }
        private SubModule sub(String name){for(SubModule s:subs)if(s.getName().equals(name))return s;throw new IllegalArgumentException("这个脚本没有注册模块: "+name);}
        private void settingsChanged(String name){SubModule s=sub(name);Runnable r=()->Gale.config().applySaved(s);if(MC.isCallingFromMinecraftThread())r.run();else Scheduler.main(r);}
        void cancelTimers(){for(Scheduler.Task t:timers.values())t.cancel();timers.clear();}
        private static net.minecraft.network.Packet<?> packet(Object o){Object u=JavaAccess.unwrap(o);if(!(u instanceof net.minecraft.network.Packet))throw new IllegalArgumentException("不是数据包: "+(u==null||"".equals(u)?"空":u.getClass().getSimpleName()));return (net.minecraft.network.Packet<?>)u;}
        private Object eventPacket(){
            if(currentEvent instanceof PacketEvent)return ((PacketEvent)currentEvent).getPacket();
            if(currentEvent!=null)try{Object p=JavaAccess.get(currentEvent,"packet");if(p instanceof net.minecraft.network.Packet)return p;}catch(RuntimeException ignored){}
            throw new IllegalStateException("当前事件不是数据包事件");
        }
        private static boolean outgoing(net.minecraft.network.Packet<?> p){return p.getClass().getName().contains(".play.client.")||p.getClass().getName().contains(".client.C");}
        private void cancelEvent(){
            if(currentEvent instanceof CancellableEvent){((CancellableEvent)currentEvent).setCancelled(true);return;}
            JavaAccess.call(currentEvent,"setCancelled",new Object[]{true});
        }
        void releaseHeld(){
            List<net.minecraft.network.Packet<?>> out,in;
            synchronized(this){out=new ArrayList<>(heldOut);in=new ArrayList<>(heldIn);heldOut.clear();heldIn.clear();}
            for(net.minecraft.network.Packet<?> p:out)gale.util.PacketUtil.sendNoEvent(p);
            for(net.minecraft.network.Packet<?> p:in)gale.core.NetHook.deliver(p);
        }
        private Object packetApi(String fn,Object[] v){
            switch(fn){
                case "current":return eventPacket();
                case "name":{Object u=JavaAccess.unwrap(a(v,0));return u==null||"".equals(u)?"":u.getClass().getSimpleName();}
                case "replace":{net.minecraft.network.Packet<?> p=packet(a(v,0));eventPacket();
                    if(currentEvent instanceof PacketEvent)((PacketEvent)currentEvent).setPacket(p);else JavaAccess.set(currentEvent,"packet",p);return null;}
                case "new":return JavaAccess.construct(a(v,0),trim(rest(v,1)));
                case "send":gale.util.PacketUtil.send(packet(a(v,0)));return null;
                case "sendNoEvent":gale.util.PacketUtil.sendNoEvent(packet(a(v,0)));return null;
                case "sendSilent":return gale.core.NetHook.sendSilent(packet(a(v,0)));
                case "sendLater":{net.minecraft.network.Packet<?> p=packet(a(v,0));long ms=(long)Math.max(0,Math.min(60000,GaleScript.number(a(v,1))));LATER.schedule(()->gale.util.PacketUtil.sendNoEvent(p),ms,TimeUnit.MILLISECONDS);return null;}
                case "receive":return gale.core.NetHook.deliver(packet(a(v,0)));
                case "receiveLater":{net.minecraft.network.Packet<?> p=packet(a(v,0));long ms=(long)Math.max(0,Math.min(60000,GaleScript.number(a(v,1))));LATER.schedule(()->gale.core.NetHook.deliver(p),ms,TimeUnit.MILLISECONDS);return null;}
                case "hold":{net.minecraft.network.Packet<?> p=packet(eventPacket());cancelEvent();
                    synchronized(this){List<net.minecraft.network.Packet<?>> l=outgoing(p)?heldOut:heldIn;if(l.size()>=20000)throw new IllegalStateException("扣住的数据包超过 20000 个");l.add(p);}return null;}
                case "release":releaseHeld();return null;
                case "drop":synchronized(this){heldOut.clear();heldIn.clear();}return null;
                case "held":synchronized(this){return (double)(heldOut.size()+heldIn.size());}
                default:throw new IllegalArgumentException("没有这个数据包 API: packet:"+fn);
            }
        }
        @Override public void print(String text){ChatUtil.print(text);}
        @Override public void hud(String text,int x,int y,int color){if(rendering)mc.fontRendererObj.drawStringWithShadow(text,x,y,color);}
        @Override public void sprint(boolean enabled){if(mc.thePlayer!=null)mc.thePlayer.setSprinting(enabled);}
        @Override public Object setting(String name){Setting<?> s=getSetting(name);if(s==null)throw new IllegalArgumentException("未知脚本参数: "+name);return s instanceof ColorSetting?String.format(Locale.ROOT,"#%08X",((ColorSetting)s).get()):s.getValue();}
        @Override public void module(String name,boolean enabled){Module m=Gale.modules().get(name);if(m==null)throw new IllegalArgumentException("未知模块: "+name);m.setEnabled(enabled);}
        @Override public Object event(String name){
            if(currentEvent==null)return "";
            if(name.equals("cancelled"))return currentEvent instanceof CancellableEvent?((CancellableEvent)currentEvent).isCancelled():truthy(()->JavaAccess.call(currentEvent,"isCancelled",new Object[0]));
            if(name.equals("type"))return currentEvent.getClass().getSimpleName();
            if(currentEvent instanceof gale.easy.boot.HookEvent){gale.easy.boot.HookEvent h=(gale.easy.boot.HookEvent)currentEvent;
                if(name.matches("arg\\d{1,2}"))return JavaAccess.out(h.getArg(Integer.parseInt(name.substring(3))));
                if(name.equals("args"))return h.getArgs();}
            if(name.equals("message")&&currentEvent instanceof ChatEvent)return ((ChatEvent)currentEvent).text();
            if(name.equals("keyName")&&currentEvent instanceof KeyEvent)return ((KeyEvent)currentEvent).name();
            if(name.equals("screenName")&&currentEvent instanceof GuiEvent)return ((GuiEvent)currentEvent).getGui()==null?"":((GuiEvent)currentEvent).getGui().getClass().getSimpleName();
            if(currentEvent instanceof PacketEvent){PacketEvent p=(PacketEvent)currentEvent;if(name.equals("packet"))return gale.script.B4Link.wrapPacket(p.getPacket());if(name.equals("packetName"))return p.getPacket().getClass().getSimpleName();}
            if(name.equals("packetName")){try{Object p=JavaAccess.get(currentEvent,"packet");return p==null||"".equals(p)?"":p.getClass().getSimpleName();}catch(RuntimeException e){return "";}}
            if(name.equals("targetName")&&currentEvent instanceof AttackEvent)return ((AttackEvent)currentEvent).target.getName();
            // any field or getter of the event (also Augustus's engine events): numbers, text, game objects
            try{Object v=JavaAccess.get(currentEvent,name);return v instanceof Enum?((Enum<?>)v).name():v;}catch(RuntimeException e){return "";}
        }
        private static Object truthy(java.util.function.Supplier<Object> s){try{return GaleScript.truth(s.get());}catch(RuntimeException e){return false;}}
        @Override public void editEvent(String name,Object value){
            if(currentEvent==null)throw new IllegalStateException("当前没有事件上下文");
            if(name.equals("cancelled")&&currentEvent instanceof CancellableEvent){((CancellableEvent)currentEvent).setCancelled(GaleScript.truth(value));return;}
            if(name.equals("message")&&currentEvent instanceof ChatEvent){((ChatEvent)currentEvent).setMessage(new net.minecraft.util.ChatComponentText(GaleScript.text(value)));return;}
            if(name.equals("sneak")&&currentEvent instanceof InputEvent){((InputEvent)currentEvent).setSneak(GaleScript.truth(value));return;}
            if(name.equals("packet")&&currentEvent instanceof PacketEvent){((PacketEvent)currentEvent).setPacket(packet(value));return;}
            if(currentEvent instanceof gale.easy.boot.HookEvent&&name.matches("arg\\d{1,2}")){((gale.easy.boot.HookEvent)currentEvent).setArg(Integer.parseInt(name.substring(3)),value);return;}
            // the event's setter first (it may keep other state in step), then the field itself
            String cap=name.isEmpty()?name:Character.toUpperCase(name.charAt(0))+name.substring(1);
            try{JavaAccess.call(currentEvent,"set"+cap,new Object[]{value});return;}catch(IllegalArgumentException ignored){}
            try{JavaAccess.set(currentEvent,name,value);}catch(IllegalArgumentException e){throw new IllegalArgumentException("事件 "+currentEvent.getClass().getSimpleName()+" 没有可改的字段: "+name);}
        }
        @Override public void draw(String shape,Object[] a){
            if(!rendering)return;float x=(float)GaleScript.number(a[shape.equals("scaledText")?1:0]),y=(float)GaleScript.number(a[shape.equals("scaledText")?2:1]);
            switch(shape){
                case "rect":RenderUtil.box(x,y,(float)GaleScript.number(a[2]),(float)GaleScript.number(a[3]),GaleScript.colorValue(a[4]));break;
                case "rounded":RenderUtil.roundedRect(x,y,(float)GaleScript.number(a[2]),(float)GaleScript.number(a[3]),(float)GaleScript.number(a[4]),GaleScript.colorValue(a[5]));break;
                case "gradient":RenderUtil.gradient(x,y,x+(float)GaleScript.number(a[2]),y+(float)GaleScript.number(a[3]),GaleScript.colorValue(a[4]),GaleScript.colorValue(a[5]));break;
                case "circle":RenderUtil.circle(x,y,(float)GaleScript.number(a[2]),GaleScript.colorValue(a[3]));break;
                case "scaledText":float scale=(float)Math.max(.1,Math.min(10,GaleScript.number(a[3])));net.minecraft.client.renderer.GlStateManager.pushMatrix();try{net.minecraft.client.renderer.GlStateManager.translate(x,y,0);net.minecraft.client.renderer.GlStateManager.scale(scale,scale,1);mc.fontRendererObj.drawStringWithShadow(GaleScript.text(a[0]),0,0,GaleScript.colorValue(a[4]));}finally{net.minecraft.client.renderer.GlStateManager.popMatrix();}break;
                default:throw new IllegalArgumentException("未知绘图动作: "+shape);
            }
        }
    }
}

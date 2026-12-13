package gale.easy;

import javax.tools.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Compiler runs off-thread; constructors and module registration run on the Minecraft thread. */
public final class ScriptCompiler {
    public static final class Result implements AutoCloseable {
        public final String name;
        public final List<String> errors = new ArrayList<>();
        private Path output;
        private MemoryLoader loader;
        Result(String name) { this.name=name; }
        public boolean ok() { return errors.isEmpty() && output!=null; }
        public GaleScript instantiate() throws Exception {
            if (!ok()) throw new IllegalStateException("编译失败");
            // every class the script defines (its own classes too); in the released game, from the readable names it was
            // written with to the game's SRG names
            Map<String,byte[]> classes=new HashMap<>();
            try(java.util.stream.Stream<Path> paths=Files.walk(output)){
                for(Path p:(Iterable<Path>)paths::iterator){
                    if(!p.toString().endsWith(".class"))continue;
                    String rel=output.relativize(p).toString().replace(File.separatorChar,'/');
                    classes.put(rel.substring(0,rel.length()-6),Files.readAllBytes(p));
                }
            }
            if(gale.easy.boot.Names.obfuscated()){
                ScriptRemap remap=new ScriptRemap(classes,new ScriptRemap.Runtime(GaleScript.class.getClassLoader()));
                for(Map.Entry<String,byte[]> e:classes.entrySet())e.setValue(remap.remap(e.getValue()));
            }
            loader=new MemoryLoader(classes,GaleScript.class.getClassLoader());
            Class<?> type=Class.forName(name,true,loader);
            return type.asSubclass(GaleScript.class).getDeclaredConstructor().newInstance();
        }
        @Override public void close() {
            if (loader!=null) loader.close();
            if (output!=null) try (java.util.stream.Stream<Path> paths=Files.walk(output)) {
                paths.sorted(Comparator.reverseOrder()).forEach(p->{try { Files.deleteIfExists(p); } catch (IOException ignored) { }});
            } catch (IOException ignored) { }
        }
    }
    public static Result compile(String name, String source, Path cache, String classpath) {
        EasyGenerator.name(name);
        Result r=new Result(name);
        JavaCompiler compiler=ToolProvider.getSystemJavaCompiler();
        if (compiler==null) { r.errors.add("需要用 64 位 JDK 8 启动游戏，当前运行环境没有 Java 编译器"); return r; }
        DiagnosticCollector<JavaFileObject> diagnostics=new DiagnosticCollector<>();
        try {
            Files.createDirectories(cache);
            r.output=Files.createTempDirectory(cache,"compile-");
            JavaFileObject file=new SimpleJavaFileObject(URI.create("string:///"+name+".java"),JavaFileObject.Kind.SOURCE) {
                @Override public CharSequence getCharContent(boolean ignoreEncodingErrors) { return source; }
            };
            List<String> options=Arrays.asList("-proc:none","-encoding","UTF-8","-source","8","-target","8","-classpath",classpath,"-d",r.output.toString());
            try (StandardJavaFileManager manager=compiler.getStandardFileManager(diagnostics,Locale.ROOT,StandardCharsets.UTF_8)) {
                boolean ok=Boolean.TRUE.equals(compiler.getTask(null,manager,diagnostics,options,null,Collections.singletonList(file)).call());
                if (!ok) for (Diagnostic<?> d:diagnostics.getDiagnostics()) {
                    if (r.errors.size()>=32) break;
                    if (d.getKind()==Diagnostic.Kind.ERROR) r.errors.add("Line "+d.getLineNumber()+": "+d.getMessage(Locale.ROOT));
                }
                if (!ok && r.errors.isEmpty()) r.errors.add("Java 编译失败");
            }
        } catch (Exception e) { r.errors.add(e.toString()); }
        if (!r.ok()) r.close();
        return r;
    }
    public static String classpath() {
        // LaunchWrapper may report an individual class URL as its CodeSource.
        // Derive the classpath root from the actual resource, for both loose classes and release jars.
        try {
            URL resource=GaleScript.class.getResource("GaleScript.class");
            if(resource!=null&&resource.getProtocol().equals("jar"))
                return fullClasspath(new File(((JarURLConnection)resource.openConnection()).getJarFileURL().toURI()).getAbsolutePath());
            if(resource!=null&&resource.getProtocol().equals("file"))
                return fullClasspath(new File(resource.toURI()).getParentFile().getParentFile().getParentFile().getAbsolutePath());
            return fullClasspath(new File(GaleScript.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getAbsolutePath());
        }
        catch (Exception e) { return System.getProperty("java.class.path"); }
    }
    private static String fullClasspath(String root){
        // the released game runs with SRG names: scripts compile against Minecraft's API with its readable names
        String stubs=gale.easy.boot.Names.obfuscated()?mcApi():null;
        return (stubs==null?"":stubs+File.pathSeparator)+root+File.pathSeparator+System.getProperty("java.class.path");
    }
    /** The bundled Minecraft / Forge API with readable names (signatures only), unpacked once next to the compiled scripts. */
    private static String mcApi(){
        try{
            File out=new File(new File(net.minecraft.client.Minecraft.getMinecraft().mcDataDir,"galemod"),"easy-scripts/.compiled/mc-api.jar");
            try(InputStream in=ScriptCompiler.class.getResourceAsStream("/assets/galemod/script/mc-api.bin")){
                if(in==null)return null;
                byte[] bytes=readAll(in);
                if(!out.isFile()||out.length()!=bytes.length){Files.createDirectories(out.getParentFile().toPath());Files.write(out.toPath(),bytes);}
            }
            return out.getAbsolutePath();
        }catch(Exception e){return null;}
    }
    private static byte[] readAll(InputStream in)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[65536];for(int n;(n=in.read(buf))>0;)out.write(buf,0,n);return out.toByteArray();}
    /** A script's classes from memory. */
    static final class MemoryLoader extends ClassLoader{
        private final Map<String,byte[]> classes;
        MemoryLoader(Map<String,byte[]> classes,ClassLoader parent){super(parent);this.classes=new HashMap<>(classes);}
        @Override protected Class<?> findClass(String n)throws ClassNotFoundException{
            byte[] b=classes.get(n.replace('.','/'));
            if(b==null)throw new ClassNotFoundException(n);
            return defineClass(n,b,0,b.length);
        }
        void close(){classes.clear();}
    }
}

package gale.easy;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** One atomic JSON file contains each editable project. Java is derived, never trusted from a browser. */
public final class ScriptStore {
    public static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path root;
    public ScriptStore(Path root) throws IOException { this.root = root.toAbsolutePath().normalize(); Files.createDirectories(this.root); }
    public Path root() { return root; }
    public static final class Entry {
        public final String name, source, revision;
        public final JsonObject project;
        Entry(String name, String source, String revision, JsonObject project) { this.name=name; this.source=source; this.revision=revision; this.project=project; }
    }
    public synchronized List<String> names() throws IOException {
        List<String> names = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(root)) {
            for (Path file : files) {
                String n = file.getFileName().toString();
                if (Files.isSymbolicLink(file) || !Files.isRegularFile(file)) continue;
                if (n.endsWith(".gale.json")) n=n.substring(0,n.length()-10);
                else if (n.endsWith(".java")) n=n.substring(0,n.length()-5); else continue;
                try { EasyGenerator.name(n); if (!names.contains(n)) names.add(n); } catch (IllegalArgumentException ignored) { }
            }
        }
        Collections.sort(names,String.CASE_INSENSITIVE_ORDER);
        return names;
    }
    private Path path(String name, String ext) throws IOException {
        Path p=root.resolve(EasyGenerator.name(name)+ext);
        if (Files.isSymbolicLink(p)) throw new IOException("脚本文件不能是符号链接");
        return p;
    }
    public synchronized Entry read(String name) throws IOException {
        Path p=path(name,".gale.json");
        boolean blocks=Files.exists(p);
        if (!blocks) p=path(name,".java");
        byte[] bytes=readBytes(p);
        String s=new String(bytes,StandardCharsets.UTF_8);
        JsonObject project=blocks ? new JsonParser().parse(s).getAsJsonObject() : null;
        return new Entry(name,blocks ? EasyGenerator.generate(name,project) : s,hash(bytes),project);
    }
    public synchronized Entry save(String name, JsonObject project, String expectedRevision) throws Exception {
        String source=EasyGenerator.generate(name,project);
        Path dest=path(name,".gale.json");
        if (Files.exists(path(name,".java"))) throw new IllegalArgumentException("同名 Java 脚本已存在，请换一个名字");
        if (Files.exists(dest)) {
            String actual=hash(readBytes(dest));
            if (!actual.equals(expectedRevision)) throw new IllegalStateException("文件已变更或同名项目已存在，请重新打开或另存为新名字");
        } else if (expectedRevision!=null && !expectedRevision.isEmpty()) throw new IllegalStateException("原项目已不存在，请重新打开");
        byte[] bytes=JSON.toJson(project).getBytes(StandardCharsets.UTF_8);
        if (bytes.length>MAX_BYTES) throw new IllegalArgumentException("项目不能超过 2 MiB");
        Path tmp=Files.createTempFile(root,"save-",".tmp");
        try {
            Files.write(tmp,bytes);
            try { Files.move(tmp,dest,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException e) { Files.move(tmp,dest,StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(tmp); }
        return new Entry(name,source,hash(bytes),project);
    }
    public synchronized Entry saveJava(String name,String source,String expectedRevision)throws IOException{
        EasyGenerator.name(name);if(Files.exists(path(name,".gale.json")))throw new IllegalArgumentException("同名积木项目已存在，请使用新的 Java 脚本名");
        byte[] bytes=source.getBytes(StandardCharsets.UTF_8);if(bytes.length==0||bytes.length>MAX_BYTES)throw new IllegalArgumentException("Java 源码须为 1 字节至 2 MiB");Path dest=path(name,".java");
        if(Files.exists(dest)){if(!hash(readBytes(dest)).equals(expectedRevision))throw new IllegalStateException("Java 文件已变更或同名脚本已存在，请重新打开或另存");}else if(expectedRevision!=null&&!expectedRevision.isEmpty())throw new IllegalStateException("原 Java 脚本已不存在");
        Path temp=Files.createTempFile(root,"java-",".tmp");try{Files.write(temp,bytes);try{Files.move(temp,dest,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(temp,dest,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(temp);}
        return new Entry(name,source,hash(bytes),null);
    }
    private static byte[] readBytes(Path p) throws IOException {
        if (Files.size(p)>MAX_BYTES) throw new IOException("脚本不能超过 2 MiB");
        try (InputStream in=Files.newInputStream(p); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] b=new byte[8192]; int n;
            while ((n=in.read(b))!=-1) { if (out.size()+n>MAX_BYTES) throw new IOException("脚本不能超过 2 MiB"); out.write(b,0,n); }
            return out.toByteArray();
        }
    }
    public synchronized void export(String name,String extension,String text)throws IOException{
        if(!extension.equals(".java")&&!extension.equals(".gale.json"))throw new IllegalArgumentException("导出格式错误");
        byte[] bytes=text.getBytes(StandardCharsets.UTF_8);if(bytes.length>MAX_BYTES)throw new IOException("导出文件过大");
        Path dir=root.resolve("exports");if(Files.isSymbolicLink(dir))throw new IOException("导出目录不能是符号链接");Files.createDirectories(dir);
        Path dest=dir.resolve(EasyGenerator.name(name)+extension);if(Files.isSymbolicLink(dest))throw new IOException("导出文件不能是符号链接");
        Path temp=Files.createTempFile(dir,"export-",".tmp");
        try{Files.write(temp,bytes);try{Files.move(temp,dest,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(temp,dest,StandardCopyOption.REPLACE_EXISTING);}}
        finally{Files.deleteIfExists(temp);}
    }
    private static String hash(byte[] b) {
        try { byte[] d=MessageDigest.getInstance("SHA-256").digest(b); StringBuilder s=new StringBuilder(); for(byte x:d)s.append(String.format(Locale.ROOT,"%02x",x&255)); return s.toString(); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
}

package cn.concertshow;

import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import static java.nio.file.StandardCopyOption.*;
import static cn.concertshow.Show.*;

final class Store {
    private final Path file;
    private final Gson gson = new GsonBuilder().setStrictness(Strictness.STRICT).disableHtmlEscaping().create();
    Store(Path folder) { file = folder.resolve("show.json"); }

    Show read() throws IOException {
        if (!Files.exists(file)) {
            check(!Files.exists(backup(file)), "找不到主数据文件，请检查备份。");
            Show s=new Show();
            save(s);
            return s;
        }
        var root=gson.fromJson(Files.readString(file),JsonObject.class);
        check(root!=null && root.has("schema") && root.has("points") && root.has("songs") && root.has("history"),
            "数据文件缺少必要字段。");
        Show state=gson.fromJson(root,Show.class);
        state.validate();
        return state;
    }
    void save(Show s) throws IOException { atomic(file,gson.toJson(s)); }
    private static Path backup(Path f) { return f.resolveSibling(f.getFileName()+".bak"); }
    static void atomic(Path file,String value) throws IOException {
        Path temp=Files.createTempFile(file.getParent(),"save-",".tmp");
        try {
            Files.writeString(temp,value,StandardCharsets.UTF_8);
            if (Files.exists(file)) Files.copy(file,backup(file),REPLACE_EXISTING);
            try { Files.move(temp,file,ATOMIC_MOVE,REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ex) { Files.move(temp,file,REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temp); }
    }
}

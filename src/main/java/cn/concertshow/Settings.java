package cn.concertshow;

import java.nio.file.*;
import java.io.IOException;
import java.util.*;
import org.bukkit.Registry;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.configuration.InvalidConfigurationException;
import static cn.concertshow.Show.*;

final class Settings {
    static final String SUCCESS="minecraft:ui.toast.challenge_complete", FAILURE="minecraft:entity.villager.no";
    record Tone(String key,float volume,float pitch) {}
    final List<String> sounds;
    final Path path;
    private YamlConfiguration yaml;
    Settings(Path path,List<String> sounds) throws IOException,InvalidConfigurationException {
        this.path=path;
        this.sounds=sounds;
        yaml=new YamlConfiguration();
        yaml.load(path.toFile());
        validate();
    }
    static List<String> registry() {
        return Registry.SOUND_EVENT.keyStream().map(Object::toString).sorted().toList();
    }
    String key(String raw) {
        String s=raw.toLowerCase(Locale.ROOT);
        String k=s.contains(":") ? s : "minecraft:"+s;
        if(sounds.contains(k)) return k;
        var keys=sounds.stream().filter(x->x.startsWith("minecraft:") && x.substring(10).replace('.','_').equals(s)).toList();
        check(keys.size()==1,"音效无效或名称有歧义，请使用 Tab 选择注册表中的完整名称。");
        return keys.getFirst();
    }
    private String field(String path) {
        String val=yaml.getString(path);
        check(val!=null,"配置缺失："+path);
        return val;
    }
    double pass() { return number(field("pass-score"),0,10); }
    Mode mode() { return Mode.parse(field("default-mode")); }
    int count(String name) { return integer(field("effects."+name),0,500); }
    int lifetime() { return integer(field("effects.lifetime-ticks"),1,1200); }
    double speed(String axis) { return number(field("effects."+axis),0.01,3); }
    static String side(String side) {
        check(side.equals("success") || side.equals("failure"),"请选择 success（合格）或 failure（不合格）。");
        return side.equals("success")?"合格":"不合格";
    }
    Tone tone(String kind) {
        side(kind);
        String p="sounds."+kind+".";
        return new Tone(key(field(p+"key")),(float)number(field(p+"volume"),0,10),(float)number(field(p+"pitch"),0.5,2));
    }
    private void validate() {
        pass(); mode(); lifetime(); speed("upward"); speed("horizontal");
        for(String k:List.of("diamond","emerald","gold","cocoa")) count(k);
        tone("success"); tone("failure");
    }
    void change(String prop,String kind,String value) {
        var old=yaml;
        var copy=new YamlConfiguration();
        try {
            copy.loadFromString(old.saveToString());
            yaml=copy;
            if(prop.equals("threshold")) yaml.set("pass-score",number(value,0,10));
            else if(prop.equals("mode")) { Mode.parse(value); yaml.set("default-mode",value); }
            else {
                side(kind);
                String p="sounds."+kind+".";
                switch(prop) {
                    case "set" -> yaml.set(p+"key",key(value));
                    case "volume" -> yaml.set(p+prop,number(value,0,10));
                    case "pitch" -> yaml.set(p+prop,number(value,0.5,2));
                    case "reset" -> {
                        yaml.set(p+"key",kind.equals("success")?SUCCESS:FAILURE);
                        yaml.set(p+"volume",1.0); yaml.set(p+"pitch",1.0);
                    }
                    default -> throw new Fault("未知的音效操作。");
                }
            }
            validate();
            Store.atomic(path,yaml.saveToString());
        } catch (IOException | InvalidConfigurationException e) {
            yaml=old;
            throw new Fault("写入配置失败，请检查文件权限和磁盘。");
        } catch (RuntimeException e) { yaml=old; throw e; }
    }
}

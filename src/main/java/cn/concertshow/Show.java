package cn.concertshow;

import java.util.*;
import java.math.*;
import org.bukkit.FireworkEffect.Type;
import org.bukkit.Location;
import org.bukkit.Bukkit;
import org.bukkit.World;

/** 所有变更在服务器主线程串行执行。节目 ID 与场次 ID 分离，允许重演。 */
final class Show {
    static final class Fault extends RuntimeException {
        Fault(String message) { super(message); }
    }
    static void check(boolean ok, String msg) { if (!ok) throw new Fault(msg); }
    static String clean(String s) {
        check(s != null && !s.isBlank() && s.length() <= 200 && s.chars().noneMatch(Character::isISOControl),
            "请填写 1～200 个可显示的字符。");
        return s.strip();
    }
    static int integer(String value, int min, int max) {
        try {
            int n = Integer.parseInt(value);
            if (n >= min && n <= max) return n;
        } catch (NumberFormatException ignored) {}
        throw new Fault("请输入 " + min + "～" + max + " 的整数。");
    }
    static double number(String value, double min, double max) {
        try {
            double n = Double.parseDouble(value);
            if (n >= min && n <= max) return n;
        } catch (NumberFormatException ignored) {}
        throw new Fault("请输入 " + min + "～" + max + " 的数值。");
    }
    static String singers(String s) {
        var names = new LinkedHashSet<String>();
        for (String name : clean(s).split("[,，、]", -1)) names.add(clean(name));
        return String.join("、", names);
    }
    record Pos(String world, double x, double y, double z, float yaw, float pitch) {
        static Pos at(Location l) {
            return new Pos(l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
        }
        Location resolve() {
            World w = Bukkit.getWorld(world);
            check(w != null, "世界尚未加载：" + world);
            return new Location(w, x, y, z, yaw, pitch);
        }
        String info() {
            return String.format(Locale.ROOT,"%s  %.2f / %.2f / %.2f  朝向 %.1f°  俯仰 %.1f°",world,x,y,z,yaw,pitch);
        }
        void validate() {
            clean(world);
            check(Double.isFinite(x+y+z+yaw+pitch) && Math.abs(x)<=30000000 && Math.abs(z)<=30000000,
                "坐标数据异常。");
        }
    }

    static final class Point {
        UUID id = UUID.randomUUID();
        Pos pos;
        Type type = Type.BALL;
        int amount = 20, ticks = 10, power = 2;
        boolean enabled = true;
        Point(Pos pos) { this.pos = pos; }
        String info() {
            return type + " · " + amount + " 枚 · 间隔 " + ticks/20.0 + " 秒 · 高度 " + power + (enabled ? " · 已启用" : " · 已停用");
        }
        void set(String prop, String v) {
            switch (prop) {
                case "amount" -> amount = integer(v,1,500);
                case "interval" -> ticks = (int)Math.round(number(v,0.05,60)*20);
                case "power" -> power = integer(v,0,255);
                case "type" -> {
                    try { type = Type.valueOf(v.toUpperCase(Locale.ROOT)); }
                    catch (IllegalArgumentException ex) { throw new Fault("可选烟花类型：" + Arrays.toString(Type.values())); }
                }
                case "enabled" -> {
                    check(v.equals("on") || v.equals("off"),"请选择 on 开启或 off 关闭。");
                    enabled = v.equals("on");
                }
                default -> throw new Fault("未知的烟花设置。");
            }
        }
    }
    static final class Song {
        UUID id = UUID.randomUUID();
        String name, singers;
        String lastAverage;
        boolean played;
        Song(String name, String artists) { this.name = clean(name); singers = singers(artists); }
    }
    record Vote(String name, int score, long time) {}
    record Change(UUID voter, int before, int after, String operator, long time) {}
    enum Mode {
        NONE("未开启"), OPTIONAL("非强制"), FORCED("强制");
        final String label;
        Mode(String label) { this.label = label; }
        static Mode parse(String s) {
            return switch(s) {
                case "optional" -> OPTIONAL;
                case "forced" -> FORCED;
                default -> throw new Fault("请选择 optional（非强制）或 forced（强制）。");
            };
        }
    }
    record Stats(int count, int waiting, int sum, int min, int max) {
        String average() {
            return count == 0 ? "暂无" : BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(count),2,RoundingMode.HALF_UP).toPlainString();
        }
        String info() {
            return "已评 " + count + " 人 · 未评 " + waiting + " 人 · 平均 " + average()
                + (count == 0 ? "" : " · 最高 " + max + " · 最低 " + min);
        }
    }
    static final class Round {
        UUID id = UUID.randomUUID(), song;
        String name, singers;
        long started = System.currentTimeMillis(), ended;
        Mode mode = Mode.NONE;
        Map<UUID,String> audience = new LinkedHashMap<>();
        Map<UUID,Vote> votes = new LinkedHashMap<>();
        List<Change> changes = new ArrayList<>();
        String result, average, effect;
        int count;
        double threshold;
        boolean forcedEnd;
        Round(Song s) { song=s.id; name=s.name; singers=s.singers; }
        Stats stats() {
            var a = votes.values().stream().mapToInt(Vote::score).summaryStatistics();
            return new Stats(votes.size(),audience.size()-votes.size(),(int)a.getSum(),a.getMin(),a.getMax());
        }
        String summary() {
            return "《"+name+"》 "+ singers + " · " + (ended==0 ? "进行中 · "+mode.label+" · "+stats().info()
                : "已结束 · "+result+" · "+count+" 人 · 平均 "+average+" · "+effect);
        }
    }
    int schema = 1;
    Pos stage;
    Map<String,Point> points = new LinkedHashMap<>();
    List<Song> songs = new ArrayList<>();
    Round current;
    List<Round> history = new ArrayList<>();
    UUID next;
    Song lookup(UUID id) { return songs.stream().filter(s -> s.id.equals(id)).findFirst().orElse(null); }
    Song song(String name) {
        return songs.stream().filter(s -> s.name.equals(name)).findFirst().orElseThrow(() -> new Fault("找不到歌曲："+name));
    }
    Point point(String id) {
        Point p=points.get(id);
        check(p!=null,"找不到发射点："+id);
        return p;
    }
    void addPoint(String name, Pos pos) {
        check(clean(name).matches("[\\p{L}\\p{N}_-]{1,48}"),"发射点 ID 限 1～48 个字母、汉字、数字、下划线或短横线。");
        check(!points.containsKey(name),"发射点已存在。");
        points.put(name,new Point(pos));
    }
    Round live() { check(current!=null,"没有进行中的节目。"); return current; }
    Round latest() { return current!=null ? current : history.isEmpty() ? null : history.getLast(); }
    boolean active(Song s) { return current!=null && current.song.equals(s.id); }
    String status(Song s) { return active(s) ? "进行中" : s.played ? "已结束 · "+s.lastAverage : "未开始"; }
    void unique(String name) {
        String key=clean(name);
        check(songs.stream().noneMatch(s->s.name.equals(key)),"歌曲名称已存在。");
    }
    void add(String name,String artists) { unique(name); songs.add(new Song(name,artists)); }
    void edit(Song s,String prop,String value) {
        check(!active(s),"不能修改或删除进行中的节目。");
        switch(prop) {
            case "remove" -> { songs.remove(s); if(s.id.equals(next)) next=null; }
            case "rename" -> { unique(value); s.name=clean(value); }
            case "singer" -> s.singers=singers(value);
            case "order" -> {
                int index=integer(value,1,songs.size())-1;
                songs.remove(s);
                songs.add(index,s);
            }
            case "next" -> next=s.id;
            default -> throw new Fault("未知的节目操作。");
        }
    }
    Song adjacent(int direction) {
        if(direction>0 && next!=null) return lookup(next);
        Song base=latest()==null?null:lookup(latest().song);
        int index=base==null ? (direction>0 ? 0 : songs.size()-1) : songs.indexOf(base)+direction;
        check(index>=0 && index<songs.size(),"这个方向没有更多节目。");
        return songs.get(index);
    }
    void play(Song s) {
        check(current==null,"请先结束当前节目。");
        current=new Round(s);
        if(s.id.equals(next)) next=null;
    }
    void begin(Mode mode,Map<UUID,String> players) {
        Round r=live();
        check(r.mode==Mode.NONE,"本场评分已经开启。");
        check(mode!=Mode.NONE,"评分模式无效。");
        r.mode=mode;
        r.audience.putAll(players);
    }
    boolean waiting(UUID id) {
        return current!=null && current.mode==Mode.FORCED && current.audience.containsKey(id) && !current.votes.containsKey(id);
    }
    void submit(UUID round, UUID id, String player, int score) {
        Round r=live();
        check(r.mode!=Mode.NONE && r.id.equals(round),"评分尚未开启或此按钮已经过期。");
        check(!r.votes.containsKey(id),"你已完成本轮评分。");
        check(score>=0 && score<=10,"评分应为 0～10 分。");
        r.audience.put(id,player);
        r.votes.put(id,new Vote(player,score,System.currentTimeMillis()));
    }
    void correct(UUID id,int score,String operator) {
        Round r=live();
        Vote v=r.votes.get(id);
        check(v!=null,"该玩家尚未评分。");
        check(score>=0 && score<=10 && score!=v.score,"请输入与原评分不同的 0～10 分。");
        r.changes.add(new Change(id,v.score,score,operator,System.currentTimeMillis()));
        r.votes.put(id,new Vote(v.name,score,v.time));
    }
    Round finish(boolean force,double pass) {
        Round r=live();
        Stats a=r.stats();
        check(force || r.mode!=Mode.FORCED || a.waiting==0,"仍有 "+a.waiting+" 人未评分。可用 /concert end force 强制结束。");
        boolean ok=BigDecimal.valueOf(a.sum).compareTo(BigDecimal.valueOf(pass).multiply(BigDecimal.valueOf(a.count)))>=0;
        r.ended=System.currentTimeMillis();
        r.threshold=pass; r.count=a.count; r.average=a.average(); r.forcedEnd=force;
        r.result=a.count==0 ? "没有有效评分" : ok ? "合格" : "不合格";
        r.effect=a.count==0 ? "无特效" : ok ? "烟花与奖励喷射" : "可可豆喷射";
        Song s=lookup(r.song);
        s.played=true; s.lastAverage=r.average;
        history.add(r);
        current=null;
        return r;
    }
    void validate() {
        check(schema==1,"数据版本不匹配。");
        if(stage!=null) stage.validate();
        var names = new HashSet<String>();
        var ids = new HashSet<UUID>();
        for(Song song:songs) {
            check(song.id!=null && ids.add(song.id) && names.add(clean(song.name)),"节目重复。");
            singers(song.singers);
        }
        if(next!=null) check(ids.contains(next),"下一首节目不存在。");
        points.forEach((k,p)->{
            clean(k); p.pos.validate();
            check(p.id!=null && p.type!=null && p.amount>0 && p.amount<=500 && p.ticks>0 && p.ticks<=1200 && p.power>=0 && p.power<=255,"发射点配置损坏。");
        });
        for(Round r:history) {
            check(r.ended>0 && r.result!=null && r.count==r.votes.size() && r.stats().average().equals(r.average)
                && r.effect!=null,"历史记录异常。");
            validateRound(r);
        }
        if(current!=null) {
            check(current.ended==0 && ids.contains(current.song),"当前节目异常。");
            validateRound(current);
        }
    }
    private void validateRound(Round r) {
        clean(r.name); clean(r.singers);
        check(r.id!=null && r.mode!=null && r.changes!=null && r.audience.keySet().containsAll(r.votes.keySet()),"场次信息损坏。");
        r.audience.forEach((id,name)->check(id!=null && name!=null && !name.isBlank(),"观众数据损坏。"));
        r.votes.values().forEach(v->check(v.score>=0 && v.score<=10 && v.name!=null && v.time>0,"评分数据损坏。"));
        for(Change c:r.changes) check(r.votes.containsKey(c.voter) && c.operator!=null && c.time>0,"修正记录损坏。");
    }
}

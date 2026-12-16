package cn.concertshow;

import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import static cn.concertshow.Args.*;
import static cn.concertshow.Show.*;
import static cn.concertshow.ConcertShow.tell;

final class Commands implements TabExecutor {
    final ConcertShow app;
    final Show show;
    final Settings cfg;
    record Pending(long revision,long expires,String[] args,UUID token) {}
    final Map<String,Pending> pending=new HashMap<>();
    Commands(ConcertShow app) { this.app=app; show=app.show; cfg=app.cfg; }
    static String actor(CommandSender s) { return s instanceof Player p ? p.getUniqueId().toString() : "控制台/"+s.getName(); }
    void cancel(CommandSender s) { pending.remove(actor(s)); }
    void expire() { pending.values().removeIf(v->v.expires<System.currentTimeMillis()); }
    static Player player(CommandSender s) {
        check(s instanceof Player,"请在游戏中执行该操作。");
        return (Player)s;
    }
    static void admin(CommandSender s) { check(s.hasPermission("concert.admin"),"你没有演唱会管理权限。"); }
    @Override public boolean onCommand(CommandSender s,Command cmd,String alias,String[] raw) {
        app.safe(s,()->execute(s,false,parse(String.join(" ",raw),false).toArray(String[]::new)));
        return true;
    }
    void ask(CommandSender s,String[] a,String text) {
        UUID token=UUID.randomUUID();
        pending.put(actor(s),new Pending(app.revision,System.currentTimeMillis()+30000,a.clone(),token));
        s.sendMessage(Component.text(text+"  30 秒内输入 /concert confirm 或点击 ",NamedTextColor.YELLOW)
            .append(Component.text("[确认]",NamedTextColor.RED).clickEvent(ClickEvent.runCommand("/concert confirm "+token))));
    }
    void execute(CommandSender s,boolean confirmed,String... a) {
        String cmd=a.length==0?"help":low(a[0]);
        String op=a.length<2?"":low(a[1]);
        if(cmd.equals("vote") && op.equals("submit")) {
            check(a.length==3 || a.length==4,"用法：/concert vote submit <0～10>");
            app.submit(player(s),a.length==4?uuid(a[3]):show.live().id,integer(a[2],0,10));
            return;
        }
        if(cmd.equals("help")) {
            tell(s,"点击聊天中的分数或评分界面参与，也可用 /concert vote submit <0～10>。");
            if(s.hasPermission("concert.admin")) tell(s,"/concert gui 打开总控 · stage 舞台 · song 歌曲 · play 开始 · current 当前 · vote 评分 · end 结束 · firework 烟花 · sound 音效 · history 历史 · rule 规则。按 Tab 查看参数。");
            return;
        }
        admin(s);
        switch(cmd) {
            case "confirm" -> {
                check(a.length<=2,"用法：/concert confirm");
                var item=pending.get(actor(s));
                check(item!=null && (a.length==1 || item.token.toString().equals(a[1]))
                    && item.expires>=System.currentTimeMillis() && item.revision==app.revision,"确认已失效，请重新操作。");
                cancel(s);
                execute(s,true,item.args);
            }
            case "gui","panel" -> { size(a,1,"gui"); app.menus.home(player(s)); }
            case "stage" -> {
                size(a,2,"stage <set|info|teleport|remove>");
                switch(op) {
                    case "set" -> { show.stage=Pos.at(player(s).getLocation()); save(s,"已设置舞台："+show.stage.info()); }
                    case "info" -> tell(s,stage().info());
                    case "teleport" -> teleport(player(s),stage());
                    case "remove" -> {
                        stage();
                        if(!confirmed) { ask(s,a,"确定删除舞台中心点？"); return; }
                        show.stage=null; save(s,"已移除舞台中心点。");
                    }
                    default -> throw new Fault("请使用 stage set、info、teleport 或 remove。");
                }
            }
            case "firework" -> firework(s,confirmed,a);
            case "song" -> song(s,confirmed,a,op);
            case "play" -> {
                size(a,2,"play <歌曲名称>");
                show.play(show.song(a[1]));
                save(s,"开始节目："+show.live().summary());
                for(Player other:Bukkit.getOnlinePlayers()) if(!other.equals(s) && other.hasPermission("concert.admin")) tell(other,show.live().summary());
            }
            case "current" -> { size(a,1,"current"); tell(s,show.live().summary()); }
            case "history" -> {
                size(a,1,"history");
                if(s instanceof Player p) app.menus.history(p,0);
                else {
                    tell(s,"历史场次："+show.history.size());
                    show.history.forEach(r->tell(s,r.summary()));
                }
            }
            case "vote" -> vote(s,a,op);
            case "end" -> {
                check(a.length==1 || (a.length==2 && op.equals("force")),"用法：/concert end [force]");
                Round r=show.live();
                int left=r.stats().waiting();
                boolean force=op.equals("force");
                check(force || r.mode!=Mode.FORCED || left==0,"还有 "+left+" 人未评分，可用 /concert end force。");
                if(!confirmed) { ask(s,a,"确定"+(force?"强制":"")+"结束《"+r.name+"》？未评分 "+left+" 人。"); return; }
                app.finish(force);
                if(!(s instanceof Player)) tell(s,r.summary());
            }
            case "rule" -> {
                size(a,3,"rule <threshold|mode> <数值或模式>");
                check(op.equals("mode") || op.equals("threshold"),"请选择 threshold 或 mode。");
                cfg.change(op,"",a[2]); app.settingsChanged();
                tell(s,"合格线 "+cfg.pass()+" · 默认"+cfg.mode().label+"评分");
            }
            case "sound" -> {
                boolean test=op.equals("test");
                size(a,test || op.equals("reset") ? 3:4,"sound <set|volume|pitch|test|reset> <success|failure> [值]");
                String side=Settings.side(a[2]);
                if(test) {
                    Player p=player(s);
                    Effects.play(p,p.getLocation(),cfg.tone(a[2]));
                } else {
                    check(Set.of("set","volume","pitch","reset").contains(op),"未知的音效操作。");
                    cfg.change(op,a[2],a.length>3?a[3]:"");
                    app.settingsChanged();
                }
                var tone=cfg.tone(a[2]);
                tell(s,side+"音效 "+tone.key()+" · 音量 "+tone.volume()+" · 音调 "+tone.pitch());
            }
            default -> throw new Fault("未知操作，请使用 /concert help。");
        }
    }
    Pos stage() { check(show.stage!=null,"尚未设置舞台中心点。"); return show.stage; }
    void save(CommandSender s,String msg) { app.changed(); tell(s,msg); }
    void teleport(Player p,Pos pos) {
        check(p.teleport(pos.resolve()),"传送未成功。");
        tell(p,"已传送至 "+pos.info());
    }
    void song(CommandSender s,boolean confirmed,String[] a,String op) {
        switch(op) {
            case "add" -> { size(a,4,"song add <歌曲名> <歌手列表>"); show.add(a[2],a[3]); }
            case "list" -> {
                size(a,2,"song list");
                tell(s,"节目共 "+show.songs.size()+" 首");
                int n=1;
                for(Song item:show.songs) tell(s,(n++)+". 《"+item.name+"》 "+item.singers+" · "+show.status(item));
                return;
            }
            case "rename","singer","order","info","remove","next" -> {
                size(a,Set.of("rename","singer","order").contains(op)?4:3,"song "+op+" <歌曲名>"+switch(op) {
                    case "rename" -> " <新歌名>"; case "singer" -> " <歌手列表>"; case "order" -> " <顺序>"; default -> "";
                });
                Song song=show.song(a[2]);
                if(op.equals("info")) {
                    tell(s,"第 "+(show.songs.indexOf(song)+1)+" 首 · 《"+song.name+"》 "+song.singers+" · "+show.status(song)
                        +(song.id.equals(show.next)?" · 下一首":""));
                    return;
                }
                check(!show.active(song),"不能修改或删除进行中的节目。");
                if(op.equals("remove") && !confirmed) { ask(s,a,"确定删除《"+song.name+"》？"); return; }
                show.edit(song,op,a.length>3?a[3]:"");
            }
            default -> throw new Fault("歌曲操作：add、list、info、rename、singer、order、next、remove。");
        }
        save(s,"节目清单已更新。");
    }
    void firework(CommandSender s,boolean confirmed,String[] a) {
        if(a.length==2 && a[1].equals("test")) {
            int n=app.effects.launch(show.points.values(),true);
            check(n>0,"没有已启用且世界已加载的发射点。");
            tell(s,"开始测试 "+n+" 个发射点。"); return;
        }
        check(a.length>=3 && a[1].equals("point"),"用法：/concert firework point <操作> [发射点] [值] 或 /concert firework test");
        String op=low(a[2]);
        if(op.equals("list")) {
            size(a,3,"firework point list");
            tell(s,"共 "+show.points.size()+" 个发射点。");
            show.points.forEach((id,p)->tell(s,id+" · "+p.info())); return;
        }
        boolean setting=Set.of("amount","interval","power","type","enabled").contains(op);
        size(a,setting?5:4,"firework point "+op+" <编号>"+(setting?" <值>":""));
        String id=a[3];
        if(op.equals("add")) { show.addPoint(id,Pos.at(player(s).getLocation())); save(s,"已创建发射点 "+id); return; }
        Point p=show.point(id);
        switch(op) {
            case "info" -> { tell(s,id+" · "+p.info()+" · "+p.pos.info()); return; }
            case "gui" -> { app.menus.shapes(player(s),id); return; }
            case "move" -> p.pos=Pos.at(player(s).getLocation());
            case "teleport" -> { teleport(player(s),p.pos); return; }
            case "test" -> {
                p.pos.resolve(); app.effects.launch(List.of(p),false);
                tell(s,"已开始单点测试："+id); return;
            }
            case "remove" -> {
                if(!confirmed) { ask(s,a,"确定删除发射点 "+id+"？"); return; }
                show.points.remove(id);
            }
            default -> { check(setting,"未知发射点操作，请按 Tab 查看。"); p.set(op,a[4]); }
        }
        save(s,"发射点 "+id+(op.equals("remove")?" 已删除":" 已更新 · "+p.info()));
    }
    void vote(CommandSender s,String[] a,String op) {
        switch(op) {
            case "status" -> { size(a,2,"vote status"); tell(s,show.live().summary()); }
            case "start" -> {
                check(a.length==2 || a.length==3,"用法：/concert vote start [optional|forced]");
                Mode mode=a.length==3?Mode.parse(low(a[2])):cfg.mode();
                app.begin(mode); tell(s,"已开启"+mode.label+"评分。");
            }
            case "correct" -> {
                check(s.hasPermission("concert.correct"),"你没有评分修正权限。");
                size(a,4,"vote correct <玩家名或唯一标识> <新分数>");
                var r=show.live();
                var ids=r.votes.entrySet().stream().filter(e->e.getValue().name().equalsIgnoreCase(a[2]) || e.getKey().toString().equals(a[2]))
                    .map(Map.Entry::getKey).toList();
                check(ids.size()==1,"未找到唯一的评分记录，请核对玩家唯一标识。");
                show.correct(ids.getFirst(),integer(a[3],0,10),s.getName()+" / "+actor(s));
                save(s,"已修正并记录修改前后的分数及操作者。");
            }
            default -> throw new Fault("评分操作：start、status、submit、correct。");
        }
    }

    @Override public List<String> onTabComplete(CommandSender s,Command cmd,String alias,String[] raw) {
        String line=String.join(" ",raw);
        var args=parse(line,true);
        int i=args.size()-1;
        String prefix=low(args.get(i));
        String top=i>0?low(args.get(0)):"", op=i>1?low(args.get(1)):"", sub=i>2?low(args.get(2)):"";
        boolean admin=s.hasPermission("concert.admin"), can=s.hasPermission("concert.vote");
        var list=new ArrayList<String>();
        if(i==0) {
            list.add("help");
            if(admin) list.addAll(List.of("gui","panel","song","stage","play","current","firework","sound","end","history","rule","confirm"));
            if(can||admin) list.add("vote");
        } else if(top.equals("vote")) {
            if(i==1) {
                if(can) list.add("submit");
                if(admin) {
                    list.addAll(List.of("start","status"));
                    if(s.hasPermission("concert.correct")) list.add("correct");
                }
            } else if(i==2 && op.equals("start") && admin) list.addAll(List.of("forced","optional"));
            else if(i==2 && op.equals("correct") && admin && s.hasPermission("concert.correct") && show.current!=null)
                show.current.votes.values().forEach(v->list.add(v.name()));
            else if((i==2 && op.equals("submit") && can) || (i==3 && op.equals("correct") && admin))
                for(int n=0;n<=10;n++) list.add(""+n);
        } else if(admin) {
            if((top.equals("play") && i==1) || (top.equals("song") && i==2 && !Set.of("add","list").contains(op))) {
                int skip=Math.max(0,args.get(i).length()-raw[raw.length-1].length());
                return show.songs.stream().map(t->t.name).filter(n->low(n).startsWith(prefix)).map(Args::quote)
                    .map(q->skip>0?q.substring(Math.min(q.length(),skip+1)):q).toList();
            }
            if(i==1) list.addAll(switch(top) {
                case "stage" -> List.of("set","remove","info","teleport");
                case "song" -> List.of("add","list","info","singer","rename","order","remove","next");
                case "end" -> List.of("force");
                case "rule" -> List.of("mode","threshold");
                case "firework" -> List.of("point","test");
                case "sound" -> List.of("set","volume","pitch","test","reset");
                default -> List.of();
            });
            if(top.equals("song") && i==3) {
                if(op.equals("order")) for(int n=1;n<=show.songs.size();n++) list.add(""+n);
                if(op.equals("add") || op.equals("singer")) {
                    String base=args.get(i).substring(0,args.get(i).lastIndexOf(',')+1);
                    Bukkit.getOnlinePlayers().forEach(p->list.add(base+p.getName()));
                }
            }
            if(top.equals("rule") && i==2) list.addAll(op.equals("mode")?List.of("forced","optional"):List.of("5","6","7","8"));
            if(top.equals("firework") && op.equals("point")) {
                if(i==2) list.addAll(List.of("add","list","info","remove","gui","move","amount","interval","power","enabled","type","test","teleport"));
                if(i==3 && !Set.of("add","list").contains(sub)) list.addAll(show.points.keySet());
                if(i==4) switch(sub) {
                    case "type" -> { for(var t:FireworkEffect.Type.values()) list.add(t.name()); }
                    case "enabled" -> list.addAll(List.of("on","off"));
                    case "power" -> list.addAll(List.of("0","1","2","3"));
                    case "interval" -> list.addAll(List.of("0.2","0.5","1"));
                    case "amount" -> list.addAll(List.of("10","20","30","50"));
                }
            }
            if(top.equals("sound")) {
                if(i==2) list.addAll(List.of("success","failure"));
                if(i==3 && op.equals("set")) return cfg.sounds.stream().filter(k->k.contains(prefix)).limit(100).toList();
                if(i==3 && (op.equals("volume") || op.equals("pitch"))) list.addAll(List.of("0.5","1","1.5","2"));
            }
        }
        return list.stream().filter(v->low(v).startsWith(prefix)).toList();
    }
}

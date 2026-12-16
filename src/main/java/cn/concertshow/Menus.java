package cn.concertshow;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.bukkit.Material;
import org.bukkit.FireworkEffect.Type;
import org.bukkit.entity.Player;
import static org.bukkit.Material.*;
import static cn.concertshow.Show.*;
import static cn.concertshow.ConcertShow.color;

final class Menus extends InterfaceBase {
    Menus(ConcertShow app) { super(app); }
    static String time(long t) {
        return Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }
    static final Material[] SCORES={NETHER_BRICK,RED_NETHER_BRICKS,CRIMSON_FUNGUS,RED_DYE,RED_TULIP,GOLD_INGOT,
        YELLOW_DYE,LIME_DYE,CYAN_DYE,DIAMOND,EMERALD};
    @Override void ballot(Player p) {
        Round r=show.live();
        display(p,"观众评分 · 请选择一项",r.id,false,m->{
            m.text(4,JUKEBOX,"《"+r.name+"》","演唱："+r.singers,"请提交 0～10 的整数分，每场仅一次。");
            for(int i=0;i<=10;i++) {
                int n=i;
                m.icon(i<6?19+i:29+i-6,SCORES[i],color(i),i+" 分",()->run(p,"vote","submit",""+n,r.id.toString()),"点击后立即提交");
            }
            m.text(49,BOOK,"强制评分","完成评分后即可离开。");
        });
    }
    String stageLine() { return show.stage==null?"尚未设置":show.stage.info(); }
    void header(Page m,Round r) {
        Stats a=r==null?null:r.stats();
        m.text(0,NOTE_BLOCK,"ConcertShow",show.current!=null?"演唱中":r==null?"等待开场":"本场已结束", "节目共 "+show.songs.size()+" 首");
        m.text(1,MUSIC_DISC_CAT,r==null?"暂无节目":"《"+r.name+"》",r==null?"":r.ended==0?"进行中":"已结束 · "+r.result,
            r==null || r.effect==null?"":r.effect);
        m.text(2,PLAYER_HEAD,"演唱歌手",r==null?"暂无":r.singers);
        m.text(3,GOLD_BLOCK,"平均分 · "+(a==null?"暂无":a.average()),"合格线 "+(r!=null && r.ended!=0?r.threshold:cfg.pass()));
        m.text(4,WRITABLE_BOOK,"已评 "+(a==null?0:a.count())+" 人");
        m.text(5,CLOCK,"未评 "+(a==null?0:a.waiting())+" 人");
        m.text(6,COMPARATOR,"评分 · "+(r==null?"未开启":r.mode.label),r!=null && r.ended>0?"已关闭":"每人每场一次");
        m.text(7,EMERALD,"最高分 · "+(a==null || a.count()==0?"暂无":a.max()));
        m.text(8,REDSTONE,"最低分 · "+(a==null || a.count()==0?"暂无":a.min()));
    }
    @Override void home(Player p) {
        dynamic(p,"演唱会总控",m->{
            header(m,show.latest());
            m.button(10,LIME_CONCRETE,"开始节目",()->songs(p,0,true),"打开列表，点击歌曲开始");
            m.button(11,JUKEBOX,"歌曲管理",()->songs(p,0,false));
            m.button(12,FEATHER,"非强制评分",()->run(p,"vote","start","optional"));
            m.button(14,BELL,"强制评分",()->confirm(p,"向所有有权限的在线玩家发起强制评分？",
                ()->{ run(p,"vote","start","forced"); if(!show.waiting(p.getUniqueId())) home(p); },()->home(p)));
            m.button(15,SPYGLASS,"评分监控",()->monitor(p,0,null));
            m.button(16,RED_CONCRETE,"结束节目",()->end(p,false));
            m.button(19,REDSTONE_BLOCK,"强制结束",()->end(p,true),"仅计算已提交的评分");
            m.button(20,FIREWORK_ROCKET,"烟花管理",()->points(p,0),"共 "+show.points.size()+" 个发射点");
            m.button(21,FIREWORK_STAR,"烟花测试",()->run(p,"firework","test"),"同时测试所有已启用的发射点");
            m.button(23,BEACON,"舞台管理",()->stage(p),stageLine());
            m.button(24,GOAT_HORN,"音效管理",()->sounds(p));
            m.button(25,BOOKSHELF,"历史记录",()->history(p,0),"已结束 "+show.history.size()+" 场");
            m.button(28,ARROW,"上一首节目",()->song(p,show.adjacent(-1).id),"查看详情并选择开始");
            Song queued=show.lookup(show.next);
            m.button(29,SPECTRAL_ARROW,"下一首节目",()->song(p,show.adjacent(1).id),queued==null?"按清单顺序":queued.name);
            m.button(30,BOOK,"当前节目详情",()->song(p,show.live().song));
            m.button(31,EXPERIENCE_BOTTLE,"查看所有节目",()->songs(p,0,false));
            m.button(32,COMPARATOR,"评分规则设置",()->rules(p),"默认"+cfg.mode().label);
            m.button(33,GOLD_INGOT,"合格分数设置",()->threshold(p),"当前 "+cfg.pass());
            m.button(34,COMPASS,"舞台坐标",()->run(p,"stage","info"),stageLine());
            m.button(39,SUNFLOWER,"刷新界面",()->home(p));
            m.button(41,BARRIER,"关闭界面",p::closeInventory);
            m.text(49,NETHER_STAR,"演唱会总控","音乐由演出方自行播放。");
            m.text(53,PAPER,"第 1 / 1 页");
        });
    }
    void end(Player p,boolean force) {
        Round r=show.live();
        confirm(p,(force?"强制结束":"结束")+"《"+r.name+"》？",()->{
            if(force) run(p,"end","force"); else run(p,"end");
            home(p);
        },()->home(p),r.stats().info(),force?"未投票者不计入平均分。":"强制评分需要全员提交。");
    }
    void rules(Player p) {
        open(p,"评分规则",m->{
            m.text(4,BOOK,"每人一次，每次 0～10 整数分","默认模式用于 /concert vote start","当前默认："+cfg.mode().label);
            m.button(20,FEATHER,"默认非强制",()->run(p,"rule","mode","optional"));
            m.button(22,BELL,"默认强制",()->run(p,"rule","mode","forced"));
            m.button(24,GOLD_BLOCK,"修改合格线",()->threshold(p),"当前 "+cfg.pass());
        });
    }
    void threshold(Player p) {
        input(p,"请输入 0～10 的合格分数。",v->{run(p,"rule","threshold",v); rules(p);},()->rules(p));
    }
    void stage(Player p) {
        open(p,"舞台中心",m->{
            m.text(4,BEACON,"舞台中心点",stageLine(),"开始节目不会自动传送歌手。");
            m.button(19,COMPASS,"查看坐标",()->run(p,"stage","info"));
            m.button(21,LODESTONE,"设为我的位置",()->run(p,"stage","set"));
            m.button(23,ENDER_PEARL,"传送到舞台",()->run(p,"stage","teleport"));
            m.button(25,LAVA_BUCKET,"移除舞台",()->confirm(p,"删除舞台中心点？",()->{run(p,"stage","remove"); stage(p);},()->stage(p)));
        });
    }

    void songs(Player p,int page,boolean start) {
        open(p,start?"选歌开始":"节目清单",m->{
            int from=m.page(page,show.songs.size(),45,n->songs(p,n,start));
            for(int i=from;i<Math.min(from+45,show.songs.size());i++) {
                Song s=show.songs.get(i);
                m.button(i-from,show.active(s)?JUKEBOX:MUSIC_DISC_CAT,(i+1)+" · "+s.name,()->{
                    if(start) {run(p,"play",s.name); home(p);} else song(p,s.id);
                },s.singers,show.status(s),s.id.equals(show.next)?"下一首":"",start?"点击立即开始":"查看节目详情");
            }
            m.button(47,WRITABLE_BOOK,"添加歌曲",()->input(p,"请输入歌名，无需双引号。",name->
                input(p,"请输入歌手列表，多人用逗号分隔。",v->{run(p,"song","add",name,v); song(p,show.song(name).id);},
                    ()->songs(p,page,start)),()->songs(p,page,start)));
        });
    }
    void song(Player p,UUID id) {
        dynamic(p,"节目详情",m->{
            Song s=show.lookup(id);
            check(s!=null,"节目已被移除。");
            String name=s.name;
            int i=show.songs.indexOf(s);
            Runnable back=()->song(p,id);
            m.text(4,MUSIC_DISC_CAT,"第 "+(i+1)+" 首 · "+name,s.singers,show.status(s),
                show.active(s)?show.current.stats().info():"",s.id.equals(show.next)?"下一首":"");
            m.button(19,NAME_TAG,"修改歌曲名称",()->input(p,"请输入新歌名。",v->{run(p,"song","rename",name,v); back.run();},back));
            m.button(20,PLAYER_HEAD,"修改歌手",()->input(p,"请输入完整歌手列表，逗号分隔。",v->{run(p,"song","singer",name,v); back.run();},back));
            m.button(21,REPEATER,"调整节目顺序",()->input(p,"请输入新顺序，第一首为 1。",v->{run(p,"song","order",name,v); back.run();},back));
            m.button(23,SPECTRAL_ARROW,"设为下一首",()->run(p,"song","next",name));
            m.button(24,LIME_CONCRETE,"立即开始",()->{run(p,"play",name); home(p);});
            m.button(25,LAVA_BUCKET,"删除歌曲",()->confirm(p,"确定删除《"+name+"》？",()->{
                run(p,"song","remove",name); songs(p,i/45,false);
            },back,"已保存的演出历史会保留。"));
            m.back(()->songs(p,i/45,false));
        });
    }
    void points(Player p,int page) {
        open(p,"烟花发射点",m->{
            var ids=List.copyOf(show.points.keySet());
            int from=m.page(page,ids.size(),45,n->points(p,n));
            for(int i=from;i<Math.min(from+45,ids.size());i++) {
                String id=ids.get(i); Point f=show.point(id);
                m.button(i-from,f.enabled?FIREWORK_ROCKET:GUNPOWDER,id,()->point(p,id),f.info(),f.pos.info());
            }
            m.button(47,REDSTONE_TORCH,"在脚下添加发射点",()->input(p,"请输入发射点编号。",id->{
                run(p,"firework","point","add",id); point(p,id);
            },()->points(p,page)));
            m.button(52,FIREWORK_STAR,"测试已启用发射点",()->run(p,"firework","test"));
        });
    }
    void setting(Player p,String id,String prop,String question) {
        input(p,question,v->{run(p,"firework","point",prop,id,v); point(p,id);},()->point(p,id));
    }
    void point(Player p,String id) {
        open(p,"发射点详情",m->{
            Point f=show.point(id);
            int page=List.copyOf(show.points.keySet()).indexOf(id)/45;
            m.text(4,FIREWORK_ROCKET,id,f.info(),f.pos.info());
            m.button(10,FIREWORK_STAR,"烟花类型 · "+f.type,()->shapes(p,id));
            m.button(12,GUNPOWDER,"数量 · "+f.amount,()->setting(p,id,"amount","请输入发射数量（1～500）。"));
            m.button(14,CLOCK,"间隔 · "+f.ticks/20.0+" 秒",()->setting(p,id,"interval","请输入间隔秒数（0.05～60）。"));
            m.button(16,FEATHER,"飞行等级 · "+f.power,()->setting(p,id,"power","请输入飞行等级（0～255）。"));
            m.button(28,f.enabled?LIME_DYE:GRAY_DYE,f.enabled?"点击停用":"点击启用",()->run(p,"firework","point","enabled",id,f.enabled?"off":"on"));
            m.button(29,COMPASS,"查看坐标",()->run(p,"firework","point","info",id),f.pos.info());
            m.button(30,ENDER_PEARL,"传送到此处",()->run(p,"firework","point","teleport",id));
            m.button(32,LODESTONE,"移动到我的位置",()->run(p,"firework","point","move",id));
            m.button(33,FLINT_AND_STEEL,"单点测试",()->run(p,"firework","point","test",id),"也可测试停用的发射点");
            m.button(34,LAVA_BUCKET,"删除发射点",()->confirm(p,"确定删除 "+id+"？",()->{
                run(p,"firework","point","remove",id); points(p,page);
            },()->point(p,id)));
            m.back(()->points(p,page));
        });
    }
    void shapes(Player p,String id) {
        open(p,"烟花形状",m->{
            Point f=show.point(id);
            int slot=20;
            for(Type t:Type.values()) {
                Material icon=switch(t) {
                    case BALL -> SNOWBALL; case BALL_LARGE -> FIRE_CHARGE; case STAR -> NETHER_STAR;
                    case CREEPER -> CREEPER_HEAD; case BURST -> GLOWSTONE_DUST;
                };
                String title=switch(t) {
                    case BALL -> "小球"; case BALL_LARGE -> "大球"; case STAR -> "星形";
                    case CREEPER -> "苦力怕脸"; case BURST -> "爆裂";
                };
                m.button(slot++,icon,title+" · "+t,()->run(p,"firework","point","type",id,t.name()),
                    f.type==t?"✔ 已选中":"未选中",id);
            }
            m.back(()->point(p,id));
        });
    }

    void sounds(Player p) {
        open(p,"舞台音效",m->{
            for(String kind:List.of("success","failure")) {
                var sound=cfg.tone(kind);
                String title=Settings.side(kind);
                int i=kind.equals("success")?10:28;
                m.button(i,NOTE_BLOCK,title+"音效 · 选择",()->library(p,kind,0,""),sound.key());
                m.button(i+1,GOAT_HORN,"试听"+title+"音效",()->run(p,"sound","test",kind));
                m.button(i+3,REPEATER,"音量 · "+sound.volume(),()->input(p,"请输入音量（0～10）。",
                    v->{run(p,"sound","volume",kind,v); sounds(p);},()->sounds(p)));
                m.button(i+4,COMPARATOR,"音调 · "+sound.pitch(),()->input(p,"请输入音调（0.5～2）。",
                    v->{run(p,"sound","pitch",kind,v); sounds(p);},()->sounds(p)));
                m.button(i+6,MILK_BUCKET,"恢复"+title+"音效默认值",()->confirm(p,"恢复"+title+"音效默认设置？",
                    ()->{run(p,"sound","reset",kind); sounds(p);},()->sounds(p)));
            }
        });
    }
    void library(Player p,String kind,int page,String query) {
        open(p,Settings.side(kind)+"音效库",m->{
            var list=cfg.sounds.stream().filter(k->k.contains(query)).toList();
            int from=m.page(page,list.size(),45,n->library(p,kind,n,query));
            var selected=cfg.tone(kind);
            for(int i=from;i<Math.min(from+45,list.size());i++) {
                String key=list.get(i);
                boolean active=selected.key().equals(key);
                m.button(i-from,active?JUKEBOX:NOTE_BLOCK,key,()->{
                    run(p,"sound","set",kind,key); run(p,"sound","test",kind); sounds(p);
                },active?"已选中":"点击选择并试听");
            }
            m.button(46,SPYGLASS,"搜索音效",()->input(p,"输入音效名称片段。",v->library(p,kind,0,Args.low(v)),()->library(p,kind,page,query)),query);
            m.button(47,BOOK,"显示全部",()->library(p,kind,0,""));
            m.back(()->sounds(p));
        });
    }
    void history(Player p,int page) {
        open(p,"节目历史",m->{
            var rows=show.history.reversed();
            int from=m.page(page,rows.size(),45,n->history(p,n));
            for(int i=from;i<Math.min(from+45,rows.size());i++) {
                Round r=rows.get(i);
                m.button(i-from,WRITTEN_BOOK,"《"+r.name+"》 · "+r.result,()->monitor(p,0,r),
                    r.singers,time(r.ended),"平均 "+r.average+" · "+r.count+" 人 · 合格线 "+r.threshold,r.effect,
                    r.forcedEnd?"强制结束":"正常结束","点击查看每位观众的评分");
            }
        });
    }
    void monitor(Player p,int page,Round archive) {
        dynamic(p,archive==null?"实时评分":"历史评分",m->{
            Round r=archive==null?show.latest():archive;
            header(m,r);
            var ids=r==null?List.<UUID>of():List.copyOf(r.audience.keySet());
            int from=m.page(page,ids.size(),36,n->monitor(p,n,archive));
            for(int i=from;i<Math.min(from+36,ids.size());i++) {
                UUID id=ids.get(i);
                Vote vote=r.votes.get(id);
                m.button(9+i-from,PLAYER_HEAD,r.audience.get(id),()->detail(p,r,id,page,archive),
                    vote==null?"未评分":vote.score()+" 分",vote==null?"":time(vote.time()));
            }
            if(archive!=null) m.back(()->history(p,show.history.reversed().indexOf(r)/45));
        });
    }
    void detail(Player p,Round r,UUID id,int page,Round archive) {
        Runnable back=()->monitor(p,page,archive);
        dynamic(p,"观众评分详情",m->{
            Vote v=r.votes.get(id);
            m.text(13,PLAYER_HEAD,r.audience.get(id),id.toString(),"《"+r.name+"》",
                v==null?"尚未提交":v.score()+" 分 · "+time(v.time()));
            var changes=r.changes.stream().filter(c->id.equals(c.voter())).toList();
            m.button(21,WRITTEN_BOOK,"修正记录 · "+changes.size(),()->audit(p,r,id,0,()->detail(p,r,id,page,archive)));
            if(show.current==r && v!=null && p.hasPermission("concert.correct")) {
                m.button(23,ANVIL,"管理员修正评分",()->input(p,"输入 0～10 的新分数，变更将被记录。",value->{
                    int score=integer(value,0,10);
                    confirm(p,"修正 "+v.name()+" 的评分？",()->{
                        check(show.current==r && r.votes.get(id)==v,"原始评分已变化。");
                        run(p,"vote","correct",id.toString(),""+score); back.run();
                    },back,v.score()+" 分 → "+score+" 分","记录操作者 "+p.getName());
                },back));
            }
            m.back(back);
        });
    }
    void audit(Player p,Round r,UUID id,int page,Runnable back) {
        open(p,"修正记录",m->{
            var changes=r.changes.reversed().stream().filter(c->id.equals(c.voter())).toList();
            int from=m.page(page,changes.size(),45,n->audit(p,r,id,n,back));
            for(int i=from;i<Math.min(from+45,changes.size());i++) {
                Change c=changes.get(i);
                m.text(i-from,PAPER,c.before()+" 分 → "+c.after()+" 分",c.operator(),time(c.time()));
            }
            m.back(back);
        });
    }
}

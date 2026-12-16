package cn.concertshow;

import java.util.*;
import java.nio.file.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static cn.concertshow.Show.*;
import org.bukkit.FireworkEffect.Type;
import org.bukkit.event.inventory.ClickType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;

final class ConcertTest {
    @TempDir Path dir;
    Show state;
    UUID a=UUID.randomUUID(), b=UUID.randomUUID(), c=UUID.randomUUID();
    Pos stage=new Pos("舞台 世界",1.25,77.75,-8.0,180f,-45f);
    @BeforeEach void init() {
        state=new Show();
        state.add("稻 香","张三,李四，王五");
        state.add("Stars & Moon","Alice");
    }
    Round start(Mode mode) {
        state.play(state.songs.getFirst());
        state.begin(mode,Map.of(a,"A",b,"B",c,"C"));
        return state.live();
    }
    @Test void parser() {
        String name="1. 星光 & \"海\" \\ #Z 虹";
        assertEquals(List.of("song","add",name,"张三,李四"),Args.parse("song add "+Args.quote(name)+" \"张三,李四\"",false));
        assertThrows(Fault.class,()->Args.parse("play \"没结束",false));
        assertEquals(List.of("play","稻 "),Args.parse("play \"稻 ",true));
    }
    @Test void playlist() {
        Song s=state.songs.getFirst();
        assertEquals("张三、李四、王五",s.singers);
        assertThrows(Fault.class,()->state.add("稻 香","C"));
        state.edit(s,"singer","一,二,一");
        state.edit(s,"rename","重唱 #1");
        assertEquals("一、二",state.song("重唱 #1").singers);
        state.edit(s,"order","2");
        assertSame(s,state.songs.getLast());
        state.edit(s,"next","");
        assertSame(s,state.adjacent(1));
        state.play(s);
        assertNull(state.next);
        assertSame(state.songs.getFirst(),state.adjacent(-1));
        assertThrows(Fault.class,()->state.edit(s,"remove",""));
        assertThrows(Fault.class,()->state.play(state.songs.getFirst()));
        state.finish(false,6);
        state.edit(s,"remove","");
        assertEquals(1,state.songs.size());
        assertEquals("重唱 #1",state.history.getFirst().name);
    }
    @Test void voluntaryVotes() {
        var r=start(Mode.OPTIONAL);
        assertThrows(Fault.class,()->state.submit(r.id,a,"A",-1));
        assertThrows(Fault.class,()->state.submit(r.id,a,"A",11));
        assertThrows(Fault.class,()->integer("7.0",0,10));
        state.submit(r.id,a,"A",10);
        assertThrows(Fault.class,()->state.submit(r.id,a,"A",0));
        state.submit(r.id,b,"B",6);
        assertEquals("8.00",r.stats().average());
        assertEquals(6,r.stats().min());
        assertEquals(10,r.stats().max());
        assertEquals(1,r.stats().waiting());
        assertEquals("合格",state.finish(false,6).result);
        assertThrows(Fault.class,()->state.finish(true,6));
        start(Mode.OPTIONAL);
        assertThrows(Fault.class,()->state.submit(r.id,c,"C",10));
        assertThrows(Fault.class,()->state.begin(Mode.FORCED,Map.of()));
    }
    @Test void forcedVotesAndReconnect() throws Exception {
        Store store=new Store(dir);
        var r=start(Mode.FORCED);
        state.submit(r.id,a,"A",3);
        assertThrows(Fault.class,()->state.finish(false,6));
        store.save(state);
        var s=store.read();
        assertTrue(s.waiting(b)); assertFalse(s.waiting(a));
        assertThrows(Fault.class,()->s.submit(r.id,a,"改名",9));
        s.submit(r.id,b,"B",3);
        assertEquals("不合格",s.finish(true,6).result);
        store.save(s);
        var reboot=store.read();
        assertNull(reboot.current);
        assertEquals("3.00",reboot.latest().average);
        assertEquals(2,reboot.latest().count);
        assertThrows(Fault.class,()->reboot.finish(true,6));
    }
    @Test void noVotes() {
        start(Mode.FORCED);
        var r=state.finish(true,0);
        assertEquals("没有有效评分",r.result); assertEquals("无特效",r.effect);
    }
    @Test void roundedAndCorrected() throws Exception {
        var r=start(Mode.FORCED);
        state.submit(r.id,a,"A",0); state.submit(r.id,b,"B",10); state.submit(r.id,c,"C",7);
        assertEquals("5.67",r.stats().average());
        long before=r.votes.get(a).time();
        state.correct(a,1,"操作员");
        assertEquals(before,r.votes.get(a).time());
        assertEquals("合格",state.finish(false,6).result);
        var store=new Store(dir); store.save(state);
        Change entry=store.read().latest().changes.getFirst();
        assertEquals(0,entry.before()); assertEquals(1,entry.after()); assertEquals("操作员",entry.operator());
    }
    @Test void positionAndPoints() throws Exception {
        state.stage=stage;
        state.addPoint("left",stage);
        var p=state.point("left");
        p.set("type","creeper"); p.set("interval","0.5"); p.set("amount","20"); p.set("power","2");
        assertThrows(Fault.class,()->p.set("type","wrong"));
        assertThrows(Fault.class,()->p.set("power","256"));
        assertThrows(Fault.class,()->p.set("interval","NaN"));
        assertThrows(Fault.class,()->p.set("amount","0"));
        var store=new Store(dir); store.save(state);
        Show copy=store.read(); assertEquals(stage,copy.stage);
        assertEquals(Type.CREEPER,copy.point("left").type);
        assertEquals(10,copy.point("left").ticks);
        assertEquals(stage,copy.point("left").pos);
    }
    @Test void volleySchedules() {
        for(int i=1;i<=3;i++) {
            var p=new Point(stage); p.amount=i*10; p.ticks=2*i; p.type=Type.values()[i];
            var v=new Effects.Volley(p,12);
            p.ticks=1000;
            var fires=new ArrayList<Integer>();
            for(int t=0;t<300;t++) if(v.due(t)) fires.add(t);
            assertEquals(i*10,fires.size()); assertEquals(12,fires.getFirst());
            assertEquals(i*2,fires.get(1)-fires.getFirst());
            assertEquals(v.end()-1,fires.getLast().longValue());
        }
    }
    @Test void scatter() {
        Set<String> directions=new HashSet<>();
        for(int i=0;i<1000;i++) {
            var v=Effects.scatter(0.45,0.85);
            assertTrue(v.getY()>0 && v.getY()<1.2);
            directions.add((v.getX()>0?"东":"西")+(v.getZ()>0?"南":"北"));
        }
        assertEquals(4,directions.size());
    }
    @Test void chatComponents() {
        UUID id=UUID.randomUUID();
        var buttons=ConcertShow.scores(id).children().stream().filter(t->t.clickEvent()!=null).toList();
        assertEquals(11,buttons.size());
        for(int i=0;i<=10;i++) {
            assertEquals(ClickEvent.runCommand("/concert vote submit "+i+" "+id),buttons.get(i).clickEvent());
            assertEquals(ConcertShow.color(i),buttons.get(i).color());
        }
    }
    @Test void pagesAndClickGuards() {
        assertEquals(1,InterfaceBase.pages(0,45));
        assertEquals(1,InterfaceBase.pages(45,45));
        assertEquals(3,InterfaceBase.pages(91,45));
        assertEquals(2,InterfaceBase.pages(37,36));
        for(ClickType type:ClickType.values()) assertEquals(type==ClickType.LEFT,InterfaceBase.allowedClick(type,20));
        assertFalse(InterfaceBase.allowedClick(ClickType.LEFT,-999));
        assertFalse(InterfaceBase.allowedClick(ClickType.LEFT,54));
    }
    @Test void storageKeepsBackupAndRefusesCorruption() throws Exception {
        Store store=new Store(dir);
        store.save(state);
        String original=Files.readString(dir.resolve("show.json"));
        state.stage=stage; store.save(state);
        assertEquals(original,Files.readString(dir.resolve("show.json.bak")));
        Files.writeString(dir.resolve("show.json"),"{}");
        assertThrows(Fault.class,store::read);
        assertEquals("{}",Files.readString(dir.resolve("show.json")));
        Files.writeString(dir.resolve("show.json"),"{");
        assertThrows(RuntimeException.class,store::read);
    }
    @Test void settings() throws Exception {
        var file=dir.resolve("config.yml");
        try(var input=getClass().getResourceAsStream("/config.yml")) {Files.copy(input,file);}
        var names=List.of(Settings.SUCCESS,Settings.FAILURE,"minecraft:entity.cat.meow");
        var cfg=new Settings(file,names);
        assertEquals(6,cfg.pass());assertEquals(100,cfg.lifetime());
        assertEquals(30,cfg.count("diamond"));assertEquals(80,cfg.count("cocoa"));
        cfg.change("set","success","ENTITY_CAT_MEOW");
        cfg.change("pitch","failure","1.5");
        cfg.change("threshold","","7.5");
        cfg.change("mode","","forced");
        assertThrows(Fault.class,()->cfg.change("set","success","wrong"));
        assertThrows(Fault.class,()->cfg.change("volume","success","-1"));
        var copy=new Settings(file,names);
        assertEquals("minecraft:entity.cat.meow",copy.tone("success").key());
        assertEquals(1.5f,copy.tone("failure").pitch());
        assertEquals(7.5,copy.pass()); assertEquals(Mode.FORCED,copy.mode());
        copy.change("reset","success","");
        assertEquals(Settings.SUCCESS,copy.tone("success").key());
        Files.writeString(file,"pass-score: -100");
        assertThrows(Fault.class,()->new Settings(file,names));
    }
}

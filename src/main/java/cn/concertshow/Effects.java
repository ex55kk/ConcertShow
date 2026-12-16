package cn.concertshow;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Fireworks;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import static cn.concertshow.Show.*;

final class Effects implements Listener {
    final ConcertShow plugin;
    final NamespacedKey key;
    final Settings cfg;
    final List<Volley> volleys=new ArrayList<>();
    private final Map<Entity,Long> temporary=new HashMap<>();
    long clock;

    Effects(ConcertShow plugin,Settings settings) {
        this.plugin=plugin;
        cfg=settings;
        key=new NamespacedKey(plugin,"stage_effect");
    }

    // 每次测试或结算都取配置快照，后台调整不会改变已开始的序列。
    record Volley(Pos pos, FireworkEffect.Type type, int power, int interval, int count, long start) {
        Volley(Point p,long start) { this(p.pos,p.type,p.power,p.ticks,p.amount,start); }
        boolean due(long tick) { return tick>=start && tick<end() && (tick-start)%interval==0; }
        long end() { return start+(long)(count-1)*interval+1; }
    }

    int launch(Collection<Point> selected,boolean enabledOnly) {
        int n=0;
        for(Point p:selected) {
            if(enabledOnly && !p.enabled) continue;
            if(Bukkit.getWorld(p.pos.world())==null) continue;
            volleys.add(new Volley(p,clock+1));
            n++;
        }
        return n;
    }
    void tick() {
        clock++;
        temporary.entrySet().removeIf(entry->{
            Entity e=entry.getKey();
            if(!e.isValid()) return true;
            if(clock<entry.getValue()) return false;
            e.remove();
            return true;
        });
        volleys.removeIf(v->{
            if(v.due(clock)) {
                try { shoot(v); }
                catch (RuntimeException e) {
                    plugin.getLogger().warning("发射点不可用，已停止该序列："+v.pos.info());
                    return true;
                }
            }
            return clock+1>=v.end();
        });
    }
    void shoot(Volley v) {
        Location pos=v.pos.resolve().add(0,0.2,0);
        var rocket=ItemStack.of(Material.FIREWORK_ROCKET);
        var fx=FireworkEffect.builder().with(v.type).withColor(Color.AQUA,Color.FUCHSIA,Color.YELLOW)
            .withFade(Color.WHITE).trail(true).flicker(true).build();
        rocket.setData(DataComponentTypes.FIREWORKS,Fireworks.fireworks(List.of(fx),v.power));
        int fuse=10*(v.power+1)+ThreadLocalRandom.current().nextInt(6);
        Firework firework=pos.getWorld().spawn(pos,Firework.class,f->{
            mark(f);
            f.setItem(rocket);
            f.setTicksToDetonate(fuse);
            f.setShotAtAngle(false);
            f.setVelocity(new Vector(0,0.15,0));
        });
        temporary.put(firework,clock+fuse+30);
    }
    void mark(Entity e) {
        e.setPersistent(false);
        e.getPersistentDataContainer().set(key,PersistentDataType.BYTE,(byte)1);
    }
    boolean marked(Entity e) { return e.getPersistentDataContainer().has(key,PersistentDataType.BYTE); }

    static Vector scatter(double horizontal,double upward) {
        var rng=ThreadLocalRandom.current();
        double theta=rng.nextDouble(2*Math.PI);
        double speed=horizontal*rng.nextDouble(0.25,1.25);
        return new Vector(Math.cos(theta)*speed,upward*rng.nextDouble(0.7,1.35),Math.sin(theta)*speed);
    }
    void spray(Location pos,Material type,int count) {
        double h=cfg.speed("horizontal"), u=cfg.speed("upward");
        int lifetime=cfg.lifetime();
        var label=Component.text("Shit!").decoration(TextDecoration.ITALIC,false);
        var stack=ItemStack.of(type);
        if(type==Material.COCOA_BEANS) stack.setData(DataComponentTypes.CUSTOM_NAME,label);
        for(int i=0;i<count;i++) {
            Item item=pos.getWorld().dropItem(pos,stack.clone(),e->{
                mark(e);
                e.setCanPlayerPickup(false);
                e.setCanMobPickup(false);
                e.setInvulnerable(true);
                e.setVelocity(scatter(h,u));
                if(type==Material.COCOA_BEANS) {
                    e.customName(label);
                    e.setCustomNameVisible(true);
                }
            });
            temporary.put(item,clock+lifetime);
        }
    }

    static void play(Player p,Location stage,Settings.Tone t) {
        Location ear=p.getEyeLocation();
        if(!ear.getWorld().equals(stage.getWorld())) {
            p.playSound(ear,t.key(),SoundCategory.MASTER,t.volume(),t.pitch());
            return;
        }
        // 同世界始终发送舞台坐标。超过原版衰减半径时沿同一方向就近补声。
        p.playSound(stage,t.key(),SoundCategory.MASTER,t.volume(),t.pitch());
        double range=16*Math.max(1,t.volume());
        if(ear.distanceSquared(stage)>=range*range) {
            var nearby=ear.clone().add(stage.toVector().subtract(ear.toVector()).normalize().multiply(2));
            p.playSound(nearby,t.key(),SoundCategory.MASTER,t.volume(),t.pitch());
        }
    }
    String describe(Show s, Round r) {
        if(r.count==0) return "无特效";
        var parts=new ArrayList<String>();
        boolean good=r.result.equals("合格");
        if(good) {
            long enabled=s.points.values().stream().filter(p->p.enabled && Bukkit.getWorld(p.pos.world())!=null).count();
            parts.add(enabled==0?"无可用发射点":"烟花 "+enabled+" 处");
        }
        if(s.stage==null || Bukkit.getWorld(s.stage.world())==null) parts.add("舞台不可用，跳过音效和喷射");
        else parts.add(good?"合格音效与奖励喷射":"失败音效与可可豆喷射");
        return String.join(" · ",parts);
    }
    void perform(Show s,Round r) {
        if(r.count==0) return;
        boolean good=r.result.equals("合格");
        if(good) launch(s.points.values(),true);
        if(s.stage==null || Bukkit.getWorld(s.stage.world())==null) return;
        var center=s.stage.resolve();
        var sound=cfg.tone(good?"success":"failure");
        for(Player p:Bukkit.getOnlinePlayers()) play(p,center,sound);
        center.add(0,0.3,0);
        if(good) {
            spray(center,Material.DIAMOND,cfg.count("diamond"));
            spray(center,Material.EMERALD,cfg.count("emerald"));
            spray(center,Material.GOLD_INGOT,cfg.count("gold"));
        } else spray(center,Material.COCOA_BEANS,cfg.count("cocoa"));
    }

    @EventHandler public void pickup(EntityPickupItemEvent e) { if(marked(e.getItem())) e.setCancelled(true); }
    @EventHandler public void hopper(InventoryPickupItemEvent e) { if(marked(e.getItem())) e.setCancelled(true); }
    @EventHandler public void merge(ItemMergeEvent e) {
        if(marked(e.getEntity()) || marked(e.getTarget())) e.setCancelled(true);
    }
    @EventHandler public void damage(EntityDamageByEntityEvent e) {
        if(e.getDamager() instanceof Firework f && marked(f)) e.setCancelled(true);
    }
    void close() {
        volleys.clear();
        temporary.keySet().forEach(Entity::remove);
        temporary.clear();
    }
}

package cn.concertshow;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import java.io.IOException;
import java.util.*;
import java.util.logging.Level;
import static cn.concertshow.Show.*;
import static net.kyori.adventure.text.format.NamedTextColor.*;

public final class ConcertShow extends JavaPlugin implements Listener {
    Show show;
    Settings cfg;
    Store store;
    Effects effects;
    Menus menus;
    Commands commands;
    long revision;
    private boolean dirty, refresh, stopping;

    @Override public void onEnable() {
        try {
            saveDefaultConfig();
            var dir=getDataFolder().toPath();
            cfg=new Settings(dir.resolve("config.yml"),Settings.registry());
            store=new Store(dir);
            show=store.read();
            effects=new Effects(this,cfg);
            commands=new Commands(this);
            menus=new Menus(this);
            var command=Objects.requireNonNull(getCommand("concert"));
            command.setExecutor(commands);
            command.setTabCompleter(commands);
            for(Listener l:List.of(this,menus,effects)) Bukkit.getPluginManager().registerEvents(l,this);
            Bukkit.getScheduler().runTaskTimer(this,this::tick,1,1);
            for(Player p:Bukkit.getOnlinePlayers()) invite(p);
            getLogger().info("演唱会管理已启用，已读取 "+show.songs.size()+" 首节目。");
        } catch(Exception e) {
            getLogger().log(Level.SEVERE,"启动失败，已保留原文件。请检查配置和节目数据。",e);
            Bukkit.getPluginManager().disablePlugin(this);
        }
    }
    @Override public void onDisable() {
        stopping=true;
        Bukkit.getScheduler().cancelTasks(this);
        if(menus!=null) menus.closeAll();
        if(effects!=null) effects.close();
        if(dirty) {
            try { store.save(show); }
            catch(IOException e) { getLogger().severe("停服时保存节目数据失败，请检查磁盘。"); }
        }
    }
    boolean running() { return isEnabled() && !stopping; }
    private void tick() {
        if(dirty && !persist()) return;
        effects.tick();
        boolean update=refresh;
        refresh=false;
        if(update || effects.clock%20==0) menus.refresh(update);
        if(effects.clock%20==0) {
            commands.expire();
            menus.expire();
            if(show.current!=null && show.current.mode!=Mode.NONE) {
                for(Player player:Bukkit.getOnlinePlayers()) {
                    if(!player.hasPermission("concert.vote")) continue;
                    if(!show.current.audience.containsKey(player.getUniqueId())) invite(player);
                    else if(show.waiting(player.getUniqueId())) menus.enforce(player);
                }
            }
        }
    }
    // 同一游戏刻的观众提交合并写盘。管理操作和节目结算立即提交。
    private boolean persist() {
        try { store.save(show); dirty=false; return true; }
        catch(IOException | RuntimeException e) {
            dirty=false;
            getLogger().log(Level.SEVERE,"保存失败，为保护原始数据已停用插件。",e);
            Bukkit.getPluginManager().disablePlugin(this);
            return false;
        }
    }
    void changed() {
        check(persist(),"保存失败，操作已中止，请检查服务器日志。");
        revision++;
        refresh=true;
    }
    void settingsChanged() { revision++; refresh=true; }
    static void tell(CommandSender s,String text) { s.sendMessage(Component.text("♫ ",GOLD).append(Component.text(text,AQUA))); }
    void safe(CommandSender s,Runnable action) {
        try { action.run(); }
        catch(Fault e) { s.sendMessage(Component.text(e.getMessage(),RED)); }
        catch(RuntimeException e) {
            s.sendMessage(Component.text("操作出现异常，请检查服务器日志。",RED));
            getLogger().log(Level.WARNING,"演唱会操作异常。",e);
        }
    }
    static NamedTextColor color(int n) {
        return switch(n) {
            case 0,1,2 -> DARK_RED;
            case 3,4 -> RED;
            case 5 -> GOLD;
            case 6 -> YELLOW;
            case 7 -> DARK_GREEN;
            case 8,9 -> AQUA;
            default -> GREEN;
        };
    }
    static Component scores(UUID id) {
        var text=Component.text();
        for(int i=0;i<=10;i++) text.append(Component.text("["+i+"]",color(i))
            .hoverEvent(Component.text("提交 "+i+" 分"))
            .clickEvent(ClickEvent.runCommand("/concert vote submit "+i+" "+id))).appendSpace();
        return text.build();
    }
    void begin(Mode mode) {
        var players=new LinkedHashMap<UUID,String>();
        for(Player p:Bukkit.getOnlinePlayers()) if(p.hasPermission("concert.vote")) players.put(p.getUniqueId(),p.getName());
        show.begin(mode,players);
        changed();
        for(Player p:Bukkit.getOnlinePlayers()) invite(p);
    }
    void invite(Player p) {
        Round r=show.current;
        UUID id=p.getUniqueId();
        if(!p.isOnline() || r==null || r.mode==Mode.NONE || r.votes.containsKey(id) || !p.hasPermission("concert.vote")) return;
        if(r.audience.put(id,p.getName())==null) { dirty=true; refresh=true; }
        tell(p,"现在开始为节目《"+r.name+"》打分！");
        if(r.mode==Mode.FORCED) menus.enforce(p);
        else {
            tell(p,"请点击下方分数进行评分：");
            p.sendMessage(scores(r.id));
        }
    }
    void submit(Player p,UUID id,int score) {
        check(p.hasPermission("concert.vote"),"你没有评分权限。");
        show.submit(id,p.getUniqueId(),p.getName(),score);
        dirty=true; refresh=true;
        menus.closeVote(p);
        tell(p,"评分成功！你为《"+show.current.name+"》打了 "+score+" 分。");
    }
    void finish(boolean force) {
        Round r=show.finish(force,cfg.pass());
        r.effect=effects.describe(show,r);
        changed(); // 提交结束标记后才能产生世界副作用，启动时从不重放历史。
        for(Player p:Bukkit.getOnlinePlayers()) {
            menus.closeVote(p);
            tell(p,r.summary());
        }
        effects.perform(show,r);
    }
    @EventHandler public void join(PlayerJoinEvent e) {
        Player p=e.getPlayer();
        Bukkit.getScheduler().runTask(this,()->invite(p));
    }
    @EventHandler public void quit(PlayerQuitEvent e) {
        menus.leave(e.getPlayer());
        commands.cancel(e.getPlayer());
    }
}

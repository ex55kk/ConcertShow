package cn.concertshow;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.*;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.*;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import static net.kyori.adventure.text.format.NamedTextColor.*;
import static org.bukkit.Material.*;
import static cn.concertshow.ConcertShow.tell;
import static cn.concertshow.Show.*;

abstract class InterfaceBase implements Listener {
    final ConcertShow app;
    final Show show;
    final Settings cfg;
    final Map<UUID,Page> open=new HashMap<>();
    record Prompt(long revision,long expiry,Consumer<String> action,Runnable back) {}
    final Map<UUID,Prompt> prompts=new ConcurrentHashMap<>();

    InterfaceBase(ConcertShow app) { this.app=app; show=app.show; cfg=app.cfg; }
    abstract void home(Player p);
    abstract void ballot(Player p);

    static Component label(String s,NamedTextColor color) {
        return Component.text(s,color).decoration(TextDecoration.ITALIC,false);
    }
    final class Page implements InventoryHolder {
        final Player owner;
        final Inventory inv;
        final UUID round;
        final Consumer<Page> paint;
        final boolean live;
        long revision;
        boolean busy, closed;
        final Map<Integer,Runnable> actions=new HashMap<>();
        Page(Player owner,String title,UUID round,boolean live,Consumer<Page> paint) {
            this.owner=owner; this.paint=paint; this.live=live; this.round=round;
            inv=Bukkit.createInventory(this,54,label("♫  "+title,DARK_AQUA));
        }
        @Override public Inventory getInventory() { return inv; }
        void draw() {
            revision=app.revision;
            actions.clear();
            inv.clear();
            if(round==null) {
                button(49,NETHER_STAR,"返回总控",()->home(owner));
                button(53,BARRIER,"关闭界面",owner::closeInventory);
            }
            paint.accept(this);
        }
        void icon(int slot,Material material,NamedTextColor color,String title,Runnable action,String... lines) {
            ItemStack item=ItemStack.of(material);
            item.setData(DataComponentTypes.CUSTOM_NAME,label(title,color));
            List<Component> lore=new ArrayList<>();
            for(String line:lines) {
                if(line==null || line.isEmpty()) continue;
                int index=0;
                while(index<line.length()) {
                    int end=line.offsetByCodePoints(index,Math.min(36,line.codePointCount(index,line.length())));
                    lore.add(label(line.substring(index,end),GRAY));
                    index=end;
                }
            }
            if(action!=null) lore.add(label("左键点击",DARK_AQUA));
            item.setData(DataComponentTypes.LORE,ItemLore.lore(lore));
            inv.setItem(slot,item);
            if(action==null) actions.remove(slot); else actions.put(slot,action);
        }
        void button(int slot,Material mat,String title,Runnable action,String... lines) {
            icon(slot,mat,AQUA,title,action,lines);
        }
        void text(int slot,Material mat,String title,String... lines) { icon(slot,mat,GOLD,title,null,lines); }
        void back(Runnable back) { button(48,ARROW,"返回上级",back); }
        int page(int requested,int size,int capacity,IntConsumer go) {
            int pages=pages(size,capacity);
            int n=Math.clamp(requested,0,pages-1);
            if(n>0) button(45,ARROW,"上一页",()->go.accept(n-1));
            if(n+1<pages) button(51,ARROW,"下一页",()->go.accept(n+1));
            text(50,PAPER,"第 "+(n+1)+" / "+pages+" 页","共 "+size+" 项");
            if(size==0) text(22,GLASS_BOTTLE,"暂无记录");
            return n*capacity;
        }
    }
    static int pages(int size,int capacity) { return Math.max(1,(size+capacity-1)/capacity); }
    void open(Player p,String title,Consumer<Page> paint) { display(p,title,null,false,paint); }
    void dynamic(Player p,String title,Consumer<Page> paint) { display(p,title,null,true,paint); }
    void display(Player p,String title,UUID round,boolean live,Consumer<Page> draw) {
        if(!p.isOnline() || !app.running()) return;
        if(round==null) {
            Commands.admin(p);
            if(show.waiting(p.getUniqueId()) && p.hasPermission("concert.vote")) { enforce(p); return; }
        }
        prompts.remove(p.getUniqueId());
        Page page=new Page(p,title,round,live,draw);
        page.draw();
        p.openInventory(page.inv);
        if(current(p)==page) open.put(p.getUniqueId(),page);
    }
    Page current(Player p) {
        return p.getOpenInventory().getTopInventory().getHolder(false) instanceof Page m ? m:null;
    }
    void refresh(boolean update) {
        for(Page m:List.copyOf(open.values())) {
            Player p=m.owner;
            if(!p.isOnline() || current(p)!=m) { open.remove(p.getUniqueId(),m); continue; }
            if(m.round!=null) {
                if(!show.waiting(p.getUniqueId()) || !p.hasPermission("concert.vote") || !show.live().id.equals(m.round)) p.closeInventory();
            } else if(!p.hasPermission("concert.admin")) p.closeInventory();
            else if((update && m.live) || m.revision!=app.revision) {
                try { m.draw(); }
                catch(Fault e) { home(p); tell(p,e.getMessage()); }
            }
        }
    }
    void closeAll() {
        prompts.clear();
        for(Page m:List.copyOf(open.values())) if(current(m.owner)==m) m.owner.closeInventory();
        open.clear();
    }
    void closeVote(Player p) { Page m=current(p); if(m!=null && m.round!=null) p.closeInventory(); }
    void enforce(Player p) {
        if(!app.running() || !p.isOnline() || p.isDead() || !p.hasPermission("concert.vote") || !show.waiting(p.getUniqueId())) return;
        Page m=current(p);
        if(m==null || !show.live().id.equals(m.round)) ballot(p);
    }
    void leave(Player p) {
        Page page=open.remove(p.getUniqueId());
        if(page!=null) page.closed=true;
        prompts.remove(p.getUniqueId());
    }
    @EventHandler public void close(InventoryCloseEvent e) {
        if(!(e.getInventory().getHolder(false) instanceof Page m)) return;
        m.closed=true;
        Player p=m.owner;
        open.remove(p.getUniqueId(),m);
        if(m.round!=null && app.running() && show.waiting(p.getUniqueId()))
            Bukkit.getScheduler().runTask(app,()->enforce(p));
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void drag(InventoryDragEvent e) {
        if(e.getView().getTopInventory().getHolder(false) instanceof Page) e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void drop(PlayerDropItemEvent e) {
        if(current(e.getPlayer())!=null) e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void swap(PlayerSwapHandItemsEvent e) {
        if(current(e.getPlayer())!=null) e.setCancelled(true);
    }
    static boolean allowedClick(ClickType type,int slot) { return type==ClickType.LEFT && slot>=0 && slot<54; }
    @EventHandler(priority=EventPriority.HIGHEST) public void click(InventoryClickEvent e) {
        if(!(e.getView().getTopInventory().getHolder(false) instanceof Page m)) return;
        boolean blocked=e.isCancelled();
        e.setCancelled(true);
        if(blocked || m.busy || m.closed || e.getWhoClicked()!=m.owner || !allowedClick(e.getClick(),e.getRawSlot())) return;
        Runnable action=m.actions.get(e.getRawSlot());
        if(action==null) return;
        m.busy=true;
        long revision=m.revision;
        Player p=m.owner;
        Bukkit.getScheduler().runTask(app,()->{
            m.busy=false;
            if(m.closed || !p.isOnline() || current(p)!=m || !app.running()) return;
            app.safe(p,()->{
                if(m.round==null) {
                    Commands.admin(p);
                    check(revision==app.revision,"内容已变化，请核对后再操作。");
                } else check(show.waiting(p.getUniqueId()) && m.round.equals(show.live().id) && p.hasPermission("concert.vote"),"评分已失效。");
                action.run();
            });
        });
    }
    void input(Player p,String question,Consumer<String> action,Runnable back) {
        Commands.admin(p);
        p.closeInventory();
        prompts.put(p.getUniqueId(),new Prompt(app.revision,System.currentTimeMillis()+90000,action,back));
        tell(p,question+"  请在 90 秒内直接发送聊天消息，输入“取消”返回。");
    }
    @EventHandler(priority=EventPriority.LOWEST) public void chat(AsyncChatEvent e) {
        Player p=e.getPlayer();
        Prompt prompt=prompts.remove(p.getUniqueId());
        if(prompt==null) return;
        e.setCancelled(true);
        String value=PlainTextComponentSerializer.plainText().serialize(e.originalMessage()).strip();
        Bukkit.getScheduler().runTask(app,()->{
            if(!p.isOnline() || current(p)!=null || !app.running()) return;
            app.safe(p,()->{
                Commands.admin(p);
                if(value.equals("取消")) { prompt.back.run(); return; }
                check(prompt.revision==app.revision && prompt.expiry>=System.currentTimeMillis(),"输入已过期或节目已变更，请重新打开面板。");
                prompt.action.accept(clean(value));
            });
        });
    }
    void expire() {
        prompts.forEach((id,prompt)->{
            if(prompt.expiry<System.currentTimeMillis() && prompts.remove(id,prompt)) {
                Player p=Bukkit.getPlayer(id);
                if(p!=null) tell(p,"本次输入已超时，后续消息将正常发送。");
            }
        });
    }
    void run(Player p,String... args) { app.commands.execute(p,true,args); }
    void confirm(Player p,String title,Runnable action,Runnable back,String... details) {
        long initial=app.revision;
        open(p,"操作确认",m->{
            check(initial==app.revision,"节目或配置已变化，请重新确认。");
            m.text(13,BOOK,title,details);
            m.button(29,LIME_CONCRETE,"确认执行",()->{
                check(initial==app.revision,"确认已失效。");
                action.run();
            },title);
            m.button(33,RED_CONCRETE,"取消并返回",back);
        });
    }
}

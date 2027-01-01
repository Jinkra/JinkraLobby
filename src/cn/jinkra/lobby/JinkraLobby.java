package cn.jinkra.lobby;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import net.skinsrestorer.api.SkinsRestorerProvider;
import net.skinsrestorer.api.event.SkinApplyEvent;

/** 每个子服都装：/lobby 回大厅，进服时在聊天框显示提示。要兼容 1.20.1 到 1.21.11，只用老接口 */
public final class JinkraLobby extends JavaPlugin implements Listener {
    private boolean authme;
    /** 还没回应材质包窗口的人，值是下一次弹窗的任务 */
    private final Map<UUID, BukkitTask> asking = new HashMap<>();
    /** 材质包没装上、马上要送回大厅的人 */
    private final Map<UUID, BukkitTask> leaving = new HashMap<>();

    @Override public void onEnable() {
        saveDefaultConfig();
        getServer().getMessenger().registerOutgoingPluginChannel(this, "BungeeCord");
        getServer().getPluginManager().registerEvents(this, this);
        if (getServer().getPluginManager().isPluginEnabled("AuthMe")) hookAuthMe();
        if (!packUrl().isEmpty() && getServer().getPluginManager().isPluginEnabled("SkinsRestorer")) try { Skins.hook(this); }
        catch (Throwable x) { getLogger().warning("接不上 SkinsRestorer，换皮肤会关掉材质包窗口：" + x); }
    }

    /** 大厅要登录后才显示。不想为一个事件引入 AuthMe 依赖，所以用反射 */
    private void hookAuthMe() {
        try {
            Class<? extends Event> login = Class.forName("fr.xephi.authme.events.LoginEvent", true, getServer().getPluginManager().getPlugin("AuthMe").getClass().getClassLoader()).asSubclass(Event.class);
            var player = login.getMethod("getPlayer");
            getServer().getPluginManager().registerEvent(login, this, EventPriority.MONITOR, (l, e) -> {
                try { welcome((Player) player.invoke(e)); } catch (ReflectiveOperationException x) { getLogger().warning("读不到登录的玩家：" + x); }
            }, this);
            authme = true;
        } catch (ReflectiveOperationException x) { getLogger().warning("接不上 AuthMe，进服时就显示提示：" + x); }
    }

    private boolean pack() { return getConfig().getBoolean("wait-for-pack"); }

    private String packUrl() { return getConfig().getString("pack-url", ""); }

    @EventHandler public void onJoin(PlayerJoinEvent e) {
        if (!packUrl().isEmpty()) ask(e.getPlayer(), 40);
        if (!authme && !pack()) welcome(e.getPlayer());
    }

    @EventHandler public void onQuit(PlayerQuitEvent e) { answered(e.getPlayer()); stay(e.getPlayer()); }

    /** 材质包不写在 server.properties 里：那样进服瞬间就弹窗，一秒后换皮肤，客户端重新载入世界，窗口就没了。这里等皮肤换好再弹 */
    private void ask(Player p, long ticks) {
        answered(p);
        asking.put(p.getUniqueId(), Bukkit.getScheduler().runTaskLater(this, () -> {
            if (p.isOnline()) p.setResourcePack(packUrl(), HexFormat.of().parseHex(getConfig().getString("pack-sha1", "")), MiniMessage.miniMessage().deserialize(getConfig().getString("pack-prompt", "")), true);
        }, ticks));
    }

    private void answered(Player p) { BukkitTask t = asking.remove(p.getUniqueId()); if (t != null) t.cancel(); }

    private void stay(Player p) { BukkitTask t = leaving.remove(p.getUniqueId()); if (t != null) t.cancel(); }

    /** 单独一个类：没装 SkinsRestorer 的服不会加载它 */
    private static final class Skins {
        static void hook(JinkraLobby lobby) {
            SkinsRestorerProvider.get().getEventBus().subscribe(lobby, SkinApplyEvent.class, e -> {
                Player p = e.getPlayer(Player.class);
                Bukkit.getScheduler().runTask(lobby, () -> { if (lobby.asking.containsKey(p.getUniqueId())) lobby.ask(p, 20); }); // 窗口被关掉了，再弹一次
            });
        }
    }

    @EventHandler public void onPack(PlayerResourcePackStatusEvent e) {
        answered(e.getPlayer());
        if (!pack()) return;
        stay(e.getPlayer());
        switch (e.getStatus().name()) {
            case "SUCCESSFULLY_LOADED" -> welcome(e.getPlayer());
            case "DECLINED", "FAILED_DOWNLOAD", "FAILED_RELOAD", "INVALID_URL" -> {
                // 等一秒：弹了两次窗时，客户端会先报前一次作废，再报后一次装好
                Player p = e.getPlayer();
                leaving.put(p.getUniqueId(), Bukkit.getScheduler().runTaskLater(this, () -> {
                    leaving.remove(p.getUniqueId());
                    p.sendMessage(Component.text("材质包没有装上，已送你回大厅。再进一次就会重新下载", NamedTextColor.RED));
                    send(p);
                }, 20));
            }
            default -> { }
        }
    }

    /** 晚半秒，排在进服播报和登录提示后面 */
    private void welcome(Player p) {
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (p.isOnline()) for (String s : getConfig().getStringList("welcome")) p.sendMessage(MiniMessage.miniMessage().deserialize(s));
        }, 10);
    }

    private void send(Player p) {
        var b = new ByteArrayOutputStream(); var o = new DataOutputStream(b);
        try { o.writeUTF("Connect"); o.writeUTF(getConfig().getString("lobby", "lobby")); } catch (IOException x) { throw new IllegalStateException(x); }
        p.sendPluginMessage(this, "BungeeCord", b.toByteArray());
    }

    @Override public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (c.getName().equals("jlobby")) {
            if (a.length != 1 || !a[0].equalsIgnoreCase("reload")) return false;
            reloadConfig(); s.sendMessage(Component.text("已重新读取配置", NamedTextColor.GREEN));
            if (s instanceof Player p) welcome(p);
            return true;
        }
        if (!(s instanceof Player p)) { s.sendMessage("只能在游戏里用"); return true; }
        if (getConfig().getBoolean("is-lobby")) p.sendMessage(Component.text("你已经在大厅了", NamedTextColor.YELLOW));
        else send(p);
        return true;
    }
}

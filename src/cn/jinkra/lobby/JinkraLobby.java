package cn.jinkra.lobby;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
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
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** 每个子服都装：/lobby 回大厅，进服时在聊天框显示提示。要兼容 1.20.1 到 1.21.11，只用老接口 */
public final class JinkraLobby extends JavaPlugin implements Listener {
    private boolean authme;

    @Override public void onEnable() {
        saveDefaultConfig();
        getServer().getMessenger().registerOutgoingPluginChannel(this, "BungeeCord");
        getServer().getPluginManager().registerEvents(this, this);
        if (getServer().getPluginManager().isPluginEnabled("AuthMe")) hookAuthMe();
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

    @EventHandler public void onJoin(PlayerJoinEvent e) { if (!authme && !pack()) welcome(e.getPlayer()); }

    @EventHandler public void onPack(PlayerResourcePackStatusEvent e) {
        if (!pack()) return;
        switch (e.getStatus().name()) {
            case "SUCCESSFULLY_LOADED" -> welcome(e.getPlayer());
            case "DECLINED", "FAILED_DOWNLOAD", "FAILED_RELOAD", "INVALID_URL" -> {
                e.getPlayer().sendMessage(Component.text("材质包没有装上，已送你回大厅。再进一次就会重新下载", NamedTextColor.RED));
                send(e.getPlayer());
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

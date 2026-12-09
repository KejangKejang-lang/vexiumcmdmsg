package com.vexium.cmdmsg;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public final class TotemMute {
    private static boolean warned;
    private static Plugin settingsPlugin;

    private TotemMute() { }

    public static void register(JavaPlugin plugin) {
        ProtocolLibrary.getProtocolManager().addPacketListener(
                new PacketAdapter(plugin, ListenerPriority.HIGH, PacketType.Play.Server.ENTITY_STATUS) {
                    @Override
                    public void onPacketSending(PacketEvent e) {
                        handle(plugin, e);
                    }
                });
    }

    private static Plugin settings() {
        if (settingsPlugin != null && settingsPlugin.isEnabled()) return settingsPlugin;
        for (Plugin pl : Bukkit.getPluginManager().getPlugins()) {
            if ("me.vexium.settings.Settings".equals(pl.getDescription().getMain())) {
                settingsPlugin = pl;
                return pl;
            }
        }
        return null;
    }

    private static boolean particlesOff(Player p) {
        Plugin s = settings();
        if (s == null || !s.isEnabled()) return false;
        return !s.getConfig().getBoolean(
                "players." + p.getUniqueId() + ".totem_particles", true);
    }

    private static void handle(Plugin plugin, PacketEvent e) {
        Player viewer = e.getPlayer();
        if (viewer == null) return;
        try {
            PacketContainer pk = e.getPacket();
            byte status = pk.getBytes().read(0);
            if (status != 35) return;
            int id = pk.getIntegers().read(0);
            if (id == viewer.getEntityId()) return;     // totem pop sendiri tetap normal
            if (!particlesOff(viewer)) return;
            e.setCancelled(true);                        // buang partikel + suara bawaan
            viewer.getScheduler().run(plugin, t -> {     // suaranya dimainkan manual
                Entity ent = ProtocolLibrary.getProtocolManager()
                        .getEntityFromID(viewer.getWorld(), id);
                if (ent == null) return;
                viewer.playSound(ent.getLocation(), Sound.ITEM_TOTEM_USE,
                        SoundCategory.PLAYERS, 1f, 1f);
            }, null);
        } catch (Throwable ex) {
            if (!warned) {
                warned = true;
                plugin.getLogger().warning("Gagal memfilter totem: " + ex);
            }
        }
    }
}

package com.vexium.cmdmsg;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.reflect.StructureModifier;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public final class ExplosionMute {
    private static boolean warned;
    private static Object emptyCache;

    private ExplosionMute() { }

    public static void register(JavaPlugin plugin) {
        registerSounds(plugin);
        ProtocolLibrary.getProtocolManager().addPacketListener(
                new PacketAdapter(plugin, ListenerPriority.HIGHEST, PacketType.Play.Server.EXPLOSION) {
                    @Override
                    public void onPacketSending(PacketEvent e) {
                        handle(plugin, e);
                    }
                });
    }

    private static final String[] EXPLOSION_SOUNDS = {
            "entity.generic.explode",
            "entity.dragon_fireball.explode",
            "entity.firework_rocket.blast",
            "entity.firework_rocket.large_blast",
            "entity.firework_rocket.twinkle",
            "entity.wind_charge.wind_burst",
            "block.respawn_anchor.charge",
            "block.respawn_anchor.deplete",
            "block.respawn_anchor.set_spawn"
    };

    private static void registerSounds(Plugin plugin) {
        ProtocolLibrary.getProtocolManager().addPacketListener(
                new PacketAdapter(plugin, ListenerPriority.HIGHEST,
                        PacketType.Play.Server.NAMED_SOUND_EFFECT,
                        PacketType.Play.Server.ENTITY_SOUND) {
                    @Override
                    public void onPacketSending(PacketEvent e) {
                        handleSound(plugin, e);
                    }
                });
    }

    private static void handleSound(Plugin plugin, PacketEvent e) {
        Player p = e.getPlayer();
        if (p == null) return;
        try {
            if (!muted(p)) return;
            StructureModifier<Object> m = e.getPacket().getModifier();
            for (int i = 0; i < m.size(); i++) {
                Object v = m.readSafely(i);
                if (v == null || !isSoundHolder(v)) continue;
                String s = v.toString();
                for (String k : EXPLOSION_SOUNDS) {
                    if (s.contains(k)) {
                        e.setCancelled(true);
                        return;
                    }
                }
            }
        } catch (Throwable ex) {
            if (!warned) {
                warned = true;
                plugin.getLogger().warning("Gagal memfilter suara ledakan: " + ex);
            }
        }
    }

    private static boolean muted(Player p) {
        Plugin s = Bukkit.getPluginManager().getPlugin("Settings");
        if (s == null || !s.isEnabled()) return false;
        return !s.getConfig().getBoolean(
                "players." + p.getUniqueId() + ".explosion_sounds", true);
    }

    private static void handle(Plugin plugin, PacketEvent e) {
        Player p = e.getPlayer();
        if (p == null) return;
        try {
            if (!muted(p)) return;
            Object empty = emptyHolder();
            StructureModifier<Object> m = e.getPacket().getModifier();
            boolean done = false;
            StringBuilder diag = new StringBuilder();
            for (int i = 0; i < m.size(); i++) {
                Object v = m.readSafely(i);
                diag.append(i).append('=')
                        .append(v == null ? "null" : v.getClass().getName()).append("; ");
                if (v != null && isSoundHolder(v)) {
                    m.write(i, empty);
                    done = true;
                }
            }
            if (!done && !warned) {
                warned = true;
                plugin.getLogger().warning("Field suara ledakan tidak ditemukan: " + diag);
            }
        } catch (Throwable t) {
            if (!warned) {
                warned = true;
                plugin.getLogger().warning("Gagal membisukan ledakan: " + t);
            }
        }
    }

    private static boolean implementsName(Class<?> c, String name) {
        for (; c != null; c = c.getSuperclass()) {
            if (c.getName().equals(name)) return true;
            for (Class<?> i : c.getInterfaces()) {
                if (implementsName(i, name)) return true;
            }
        }
        return false;
    }

    private static boolean isSoundHolder(Object v) throws Exception {
        if (!implementsName(v.getClass(), "net.minecraft.core.Holder")) return false;
        Object val = Class.forName("net.minecraft.core.Holder")
                .getMethod("value").invoke(v);
        return val != null && val.getClass().getSimpleName().equals("SoundEvent");
    }

    private static Object emptyHolder() throws Exception {
        if (emptyCache != null) return emptyCache;
        Object o = Class.forName("net.minecraft.sounds.SoundEvents")
                .getField("EMPTY").get(null);
        if (!implementsName(o.getClass(), "net.minecraft.core.Holder")) {
            o = Class.forName("net.minecraft.core.Holder")
                    .getMethod("direct", Object.class).invoke(null, o);
        }
        emptyCache = o;
        return o;
    }
}

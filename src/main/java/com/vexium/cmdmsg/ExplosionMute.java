package com.vexium.cmdmsg;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.reflect.StructureModifier;
import com.comphenix.protocol.wrappers.WrappedParticle;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public final class ExplosionMute {
    private static boolean warned;
    private static int dbgCount;
    private static Object emptyCache;

    private ExplosionMute() { }

    public static void register(JavaPlugin plugin) {
        registerSounds(plugin);
        registerParticles(plugin);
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

    private static boolean particlesOff(Player p) {
        Plugin s = Bukkit.getPluginManager().getPlugin("Settings");
        if (s == null || !s.isEnabled()) return false;
        return !s.getConfig().getBoolean(
                "players." + p.getUniqueId() + ".explosion_particles", true);
    }

    private static Object airParticleCache;

    private static Object airParticle() throws Exception {
        if (airParticleCache != null) return airParticleCache;
        Object block = Class.forName("net.minecraft.core.particles.ParticleTypes")
                .getField("BLOCK").get(null);
        Object air = Class.forName("net.minecraft.world.level.block.Blocks")
                .getField("AIR").get(null);
        Object state = air.getClass().getMethod("defaultBlockState").invoke(air);
        Class<?> opt = Class.forName("net.minecraft.core.particles.BlockParticleOption");
        for (java.lang.reflect.Constructor<?> c : opt.getConstructors()) {
            if (c.getParameterCount() == 2) {
                airParticleCache = c.newInstance(block, state);
                return airParticleCache;
            }
        }
        throw new IllegalStateException("BlockParticleOption tidak cocok");
    }

    private static void handle(Plugin plugin, PacketEvent e) {
        Player p = e.getPlayer();
        if (p == null) return;
        try {
            boolean ms = muted(p);
            boolean mp = particlesOff(p);
            if (dbgCount++ < 20) plugin.getLogger().info("DEBUG ledakan -> " + p.getName() + " suaraOFF=" + ms + " partikelOFF=" + mp);
            if (!ms && !mp) return;
            StructureModifier<Object> m = e.getPacket().getModifier();
            boolean done = false;
            StringBuilder diag = new StringBuilder();
            for (int i = 0; i < m.size(); i++) {
                Object v = m.readSafely(i);
                diag.append(i).append('=')
                        .append(v == null ? "null" : v.getClass().getName()).append("; ");
                if (v == null) continue;
                if (ms && isSoundHolder(v)) {
                    m.write(i, emptyHolder());
                    done = true;
                } else if (mp && implementsName(v.getClass(),
                        "net.minecraft.core.particles.ParticleOptions")) {
                    m.write(i, airParticle());
                    done = true;
                } else if (mp && v.getClass().getSimpleName().equals("WeightedList")) {
                    m.write(i, v.getClass().getMethod("of").invoke(null));
                    done = true;
                }
            }
            if (!done && !warned) {
                warned = true;
                plugin.getLogger().warning("Field ledakan tidak ditemukan: " + diag);
            }
        } catch (Throwable t) {
            if (!warned) {
                warned = true;
                plugin.getLogger().warning("Gagal memproses ledakan: " + t);
            }
        }
    }

    private static void registerParticles(Plugin plugin) {
        ProtocolLibrary.getProtocolManager().addPacketListener(
                new PacketAdapter(plugin, ListenerPriority.HIGHEST,
                        PacketType.Play.Server.WORLD_PARTICLES) {
                    @Override
                    public void onPacketSending(PacketEvent e) {
                        handleParticle(plugin, e);
                    }
                });
    }

    private static void handleParticle(Plugin plugin, PacketEvent e) {
        Player p = e.getPlayer();
        if (p == null) return;
        try {
            if (!particlesOff(p)) return;
            WrappedParticle wp = e.getPacket().getNewParticles().readSafely(0);
            if (wp == null) return;
            String name = String.valueOf(wp.getParticle()).toLowerCase();
            if (name.contains("explosion")) e.setCancelled(true);
        } catch (Throwable ex) {
            if (!warned) {
                warned = true;
                plugin.getLogger().warning("Gagal memfilter partikel ledakan: " + ex);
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

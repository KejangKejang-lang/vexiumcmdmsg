package com.vexium.cmdmsg;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.wrappers.WrappedChatComponent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public class CmdMsgPlugin extends JavaPlugin {
    private static final String MSG = "\u00a7cThis command does not exist";
    private boolean warned;

    @Override
    public void onEnable() {
        ProtocolLibrary.getProtocolManager().addPacketListener(
                new PacketAdapter(this, ListenerPriority.HIGH, PacketType.Play.Server.SYSTEM_CHAT) {
                    @Override
                    public void onPacketSending(PacketEvent e) {
                        handle(e);
                    }
                });
        ExplosionMute.register(this);
        TotemMute.register(this);
        getLogger().info("VexiumCmdMsg aktif.");
    }

    private void handle(PacketEvent e) {
        String json = read(e.getPacket());
        if (json == null) return;

        boolean first = json.contains("command.unknown.command")
                || json.contains("command.unknown.argument");
        boolean context = json.contains("command.context.here")
                || json.contains("command.context.parse_error");
        if (!first && !context) return;

        e.setCancelled(true);       // buang pesan bawaan
        if (!first) return;         // baris <--[HERE]: cukup dibuang

        Player p = e.getPlayer();
        if (p == null) return;
        p.getScheduler().run(this, t -> {
            Component c = LegacyComponentSerializer.legacySection().deserialize(MSG);
            p.sendMessage(c);
            p.sendActionBar(c);
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, SoundCategory.MASTER, 1f, 1f);
        }, null);
    }

    private String read(PacketContainer pk) {
        try {
            WrappedChatComponent c = pk.getChatComponents().readSafely(0);
            if (c != null) return c.getJson();
        } catch (Throwable ignored) { }
        try {
            String s = pk.getStrings().readSafely(0);
            if (s != null) return s;
        } catch (Throwable ignored) { }
        if (!warned) {
            warned = true;
            getLogger().warning("Tidak bisa membaca paket system chat.");
        }
        return null;
    }
}

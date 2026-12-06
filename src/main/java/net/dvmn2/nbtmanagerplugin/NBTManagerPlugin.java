package net.dvmn2.nbtmanagerplugin;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.dvmn2.nbtmanagerplugin.command.NBTManagerCommand;
import net.dvmn2.nbtmanagerplugin.editor.RichText;
import net.dvmn2.nbtmanagerplugin.network.NBTManagerChannelListener;
import org.bukkit.plugin.java.JavaPlugin;

/** Composition root of the NBTManager plugin: wires the objects and owns the enable/disable order. */
public final class NBTManagerPlugin extends JavaPlugin {

    private volatile NBTManagerSettings settings;
    private ItemEditManager manager;
    private NBTManagerChannelListener channels;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadSettings();

        manager = new ItemEditManager(this, () -> settings);
        manager.start();

        channels = new NBTManagerChannelListener(this, manager);
        channels.register();

        getServer().getPluginManager().registerEvents(new NBTManagerListener(manager), this);

        NBTManagerCommand command = new NBTManagerCommand(this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
                event.registrar().register(command.build(), "Manage the NBTManager plugin"));

        getLogger().info("Enabled: language " + settings.language() + ", " + settings.allowedTags().size()
                + " optional tags, editing is limited to creative mode.");
    }

    @Override
    public void onDisable() {
        if (channels != null) {
            channels.unregister();
        }
        if (manager != null) {
            manager.shutdown();
        }
    }

    /** Re-reads config.yml and rebuilds everything derived from it. */
    public void reloadAll() {
        reloadConfig();
        reloadSettings();
        manager.onSettingsReloaded();
    }

    private void reloadSettings() {
        settings = NBTManagerSettings.parse(getConfig(), getLogger());
        Lang.setLanguage(settings.language());
        RichText.configure(settings.allowedTags());
    }
}

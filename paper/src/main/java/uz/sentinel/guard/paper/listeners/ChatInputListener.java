package uz.sentinel.guard.paper.listeners;

import io.papermc.paper.event.player.AsyncChatEvent;
import uz.sentinel.guard.paper.GuardPlugin;
import uz.sentinel.guard.paper.config.ConfigManager;
import uz.sentinel.guard.paper.gui.PlayerControlGUI;
import uz.sentinel.guard.paper.sus.SusEntry;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ChatInputListener implements Listener {
    private final GuardPlugin plugin;
    private final Map<UUID, PendingInput> pendingInputs = new ConcurrentHashMap<>();

    public ChatInputListener(GuardPlugin plugin) {
        this.plugin = plugin;
    }

    public void startListening(Player admin, SusEntry targetEntry, int returnPage) {
        this.pendingInputs.put(admin.getUniqueId(), new PendingInput(targetEntry, returnPage));
    }

    public boolean isListening(UUID adminUuid) {
        return this.pendingInputs.containsKey(adminUuid);
    }

    public void removeListening(UUID adminUuid) {
        this.pendingInputs.remove(adminUuid);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPaperChat(AsyncChatEvent event) {
        Player admin = event.getPlayer();
        PendingInput input = this.pendingInputs.remove(admin.getUniqueId());
        if (input == null) return;
        event.setCancelled(true);
        String message = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        this.processInput(admin, input, message);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onLegacyChat(AsyncPlayerChatEvent event) {
        Player admin = event.getPlayer();
        PendingInput input = this.pendingInputs.remove(admin.getUniqueId());
        if (input == null) return;
        event.setCancelled(true);
        String message = event.getMessage().trim();
        this.processInput(admin, input, message);
    }

    /** Chat events run on async threads; the sus list, permissions and the GUI are main-thread work. */
    private void processInput(Player admin, PendingInput input, String message) {
        if (!Bukkit.isPrimaryThread()) {
            Bukkit.getScheduler().runTask(this.plugin, () -> { if (admin.isOnline()) processInput(admin, input, message); });
            return;
        }
        ConfigManager config = this.plugin.getConfigManager();
        if (message.equalsIgnoreCase("cancel")) {
            admin.sendMessage(config.getPrefix() + config.getRawMessage("add-reason-cancelled"));
        } else {
            SusEntry entry = input.getTargetEntry();
            this.plugin.getSusManager().addSus(entry.getPlayerUuid(), entry.getPlayerName(), message, admin.getName(), count -> {
                if (count == -1) {
                    admin.sendMessage(config.getMessage("cannot-sus-admin"));
                } else {
                    String successMsg = config.getRawMessage("add-reason-success").replace("{reason}", message);
                    admin.sendMessage(config.getPrefix() + successMsg);
                }
                if (admin.isOnline()) new PlayerControlGUI(this.plugin, input.getTargetEntry(), input.getReturnPage()).open(admin);
            });
            return;
        }
        new PlayerControlGUI(this.plugin, input.getTargetEntry(), input.getReturnPage()).open(admin);
    }

    public static class PendingInput {
        private final SusEntry targetEntry;
        private final int returnPage;

        public PendingInput(SusEntry targetEntry, int returnPage) {
            this.targetEntry = targetEntry;
            this.returnPage = returnPage;
        }

        public SusEntry getTargetEntry() {
            return this.targetEntry;
        }

        public int getReturnPage() {
            return this.returnPage;
        }
    }
}

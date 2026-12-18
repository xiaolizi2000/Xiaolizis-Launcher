package net.neoforged.neoforge.client.event;

public final class ClientChatEvent {
    private final String message;
    private boolean canceled;

    public ClientChatEvent(String message) {
        this.message = message;
    }

    public String getMessage() { return message; }
    public boolean isCanceled() { return canceled; }
    public void setCanceled(boolean canceled) { this.canceled = canceled; }
}

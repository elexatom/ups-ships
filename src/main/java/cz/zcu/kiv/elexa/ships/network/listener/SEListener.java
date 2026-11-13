package cz.zcu.kiv.elexa.ships.network.listener;


public interface SEListener {
    /**
     * Called from NetworkManager when server send error (denies login).
     *
     * @param errMsg error message from server
     */
    default void onError(String errMsg) {
    }

    /**
     * Called from NetworkManager when server confirms successful disconnection.
     */
    default void onDisconnected() {
    }

    default void onReconnecting(int attempt) {
    }
}
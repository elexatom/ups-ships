package cz.zcu.kiv.elexa.ships.network.listener;

public interface AuthListener extends SEListener {
    /**
     * Called when the client successfully connects to the server.
     *
     * @apiNote CMD LOGIN [nickname]
     */
    void onConnected();

    /**
     * Called from NetworkManager when server confirms successful login.
     *
     * @param nickName approved nickname from server
     */
    void onLoginSucess(String nickName);

    /**
     * Called from NetworkManager when server confirms successful reconnection.
     *
     * @apiNote ACK RECONNECT [state]
     */
    default void onReconnectSuccess() {
    }
}

package cz.zcu.kiv.elexa.ships.network.listener;

public interface LobbyListener extends SEListener {
    /**
     * Called from NetworkManager when server sends updated list of rooms.
     *
     * @param roomsData array of strings representing rooms data
     */
    void onRoomListUpdate(String[] roomsData);

    /**
     * Called from NetworkManager when server confirms successful room join.
     *
     * @param roomId the ID of the room that was joined
     */
    void onRoomJoined(int roomId);

    /**
     * Called from NetworkManager when server confirms successful room leave.
     */
    void onRoomLeft();

    /**
     * Called from NetworkManager when server sends a game start notification.
     * @param oppNick the nickname of the opponent player
     */
    void onGameStart(String oppNick);

    /**
     * Called from NetworkManager when server confirms successful logout.
     */
    default void onLogoutSuccess() {
    }
}

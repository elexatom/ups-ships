package cz.zcu.kiv.elexa.ships.network.listener;

import cz.zcu.kiv.elexa.ships.model.GameSession.RoomItem;

import java.util.List;

public interface LobbyListener extends SEListener {
    /** ACK ROOMS - aktualni seznam mistnosti. */
    void onRoomListUpdate(List<RoomItem> rooms);

    /** ACK ROOM_JOINED - hrac zalozil mistnost nebo do ni vstoupil. */
    void onRoomJoined(int roomId);

    /** ACK LEFT - hrac opustil mistnost. */
    void onRoomLeft();

    /** EVT GAME_START - hra zacala. */
    void onGameStart(String oppNick);

    /** ACK LOGOUT - server potvrdil odhlaseni. */
    void onLogoutSuccess();
}

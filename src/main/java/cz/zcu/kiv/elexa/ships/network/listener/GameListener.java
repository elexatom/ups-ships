package cz.zcu.kiv.elexa.ships.network.listener;

public interface GameListener extends SEListener {
    void onShipsPlacedOk();

    void onTurnChanged(String activePlayerNick);

    void onMyFireResult(int x, int y, String result);

    void onOpponentFired(int x, int y, String result);

    void onGameOver(String winnerNick);

    void onOpponentDisconnected();

    void onOpponentReconnected();

    /**
     * Stav hry po navratu (EVT SYNC_STATE).
     *
     * @param battle   true = bitva, false = rozmistovani lodi
     * @param turnNick hrac na tahu, ve fazi rozmistovani null
     * @param myBoard  100 znaku: = voda, 0-8 lod, X zasah, O vedle
     * @param oppBoard 100 znaku, jen = X O
     */
    void onSyncState(boolean battle, String oppNick, String turnNick, String myBoard, String oppBoard);

    void onGameAborted();
}

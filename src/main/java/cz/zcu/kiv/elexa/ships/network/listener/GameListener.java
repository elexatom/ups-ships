package cz.zcu.kiv.elexa.ships.network.listener;

public interface GameListener extends SEListener {
    void onShipsPlacedOk();

    void onTurnChanged(String activePlayerNick);

    void onMyFireResult(int x, int y, String result);

    void onOpponentFired(int x, int y, String result);

    void onGameOver(String winnerNick);

    // reconnection events
    void onOpponentDisconnected();

    void onOpponentReconnected();

    void onSyncState(String activePlayer, String myBoard, String oppBoard);

    void onGameAborted();

    void onSelfRecon();

    void onReconFailed();
}
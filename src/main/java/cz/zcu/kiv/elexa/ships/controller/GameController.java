package cz.zcu.kiv.elexa.ships.controller;

import cz.zcu.kiv.elexa.ships.ShipsApplication;
import cz.zcu.kiv.elexa.ships.components.BoardGrid;
import cz.zcu.kiv.elexa.ships.model.FleetSetupModel;
import cz.zcu.kiv.elexa.ships.model.GameSession;
import cz.zcu.kiv.elexa.ships.network.NetworkManager;
import cz.zcu.kiv.elexa.ships.network.listener.GameListener;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;

public class GameController implements GameListener {

    @FXML
    private Label titleLbl;
    @FXML
    private Label statusLbl;
    @FXML
    private Label turnLbl;

    @FXML
    private StackPane myBoard;
    @FXML
    private StackPane oppBoard;

    @FXML
    private HBox setupToolbar;
    @FXML
    private HBox dock;
    @FXML
    private Button rotateBtn;
    @FXML
    private Button resetBtn;
    @FXML
    private Button confirmBtn;
    @FXML
    private Button backBtn;

    private BoardGrid myGrid;
    private BoardGrid oppGrid;
    private FleetSetupModel setupModel;

    private boolean isBattle = false;
    private boolean isMyTurn = false;
    private boolean waitFireAck = false;

    @FXML
    public void initialize() {
        String myNick = GameSession.getMyNick();
        String oppNick = GameSession.getOppNick();
        titleLbl.setText(myNick + " vs. " + (oppNick != null ? oppNick : "Oponent"));

        myGrid = new BoardGrid();
        oppGrid = new BoardGrid();

        myBoard.getChildren().add(myGrid);
        oppBoard.getChildren().add(oppGrid);

        setupModel = new FleetSetupModel();
        myGrid.enableSetupMode(setupModel, this::updateSetupUI);
        oppGrid.enableBattleMode(this::onEnemyCell);
        oppGrid.setActionEnabled(false);

        backBtn.setVisible(false);
        backBtn.setManaged(false);

        NetworkManager.getInstance().addListener(this);
        updateSetupUI();
    }

    private void updateSetupUI() {
        dock.getChildren().clear();

        for (Integer len : setupModel.getToBePlacedShips()) {
            Button shipBtn = new Button("Loď [" + len + "]");
            if (len.equals(setupModel.getSelShipLength())) {
                shipBtn.setStyle("-fx-background-color: #1976d2; -fx-text-fill: white; -fx-font-weight: bold;");
            }
            shipBtn.setOnAction(e -> {
                setupModel.selShipFromDock(len);
                updateSetupUI();
            });
            dock.getChildren().add(shipBtn);
        }

        char ori = setupModel.getOri();
        rotateBtn.setText("Orientace: " + (ori == 'H' ? "Horizontální" : "Vertikální"));

        boolean allPlaced = setupModel.isAllPlaced();
        confirmBtn.setDisable(!allPlaced);

        if (allPlaced) {
            statusLbl.setText("Všechny lodě jsou rozmístěny! Klikni na 'Potvrdit flotilu' (nebo klikni na loď pro přesun).");
        } else {
            statusLbl.setText("Polož vybranou loď levým tlačítkem. Pravým tlačítkem v mřížce loď otočíš.");
        }
    }

    // ---- Button actions in Setup mode ----

    @FXML
    private void onRotate() {
        setupModel.toggleOri();
        updateSetupUI();
    }

    @FXML
    private void onReset() {
        setupModel.reset();
        myGrid.refreshFromSetupModel();
        updateSetupUI();
    }

    @FXML
    private void onConfirm() {
        if (!setupModel.isAllPlaced()) return;

        confirmBtn.setDisable(true);
        resetBtn.setDisable(true);
        rotateBtn.setDisable(true);
        myGrid.disableSetupMode();

        String payload = setupModel.toProtocol();
        statusLbl.setText("Odesílám rozmístění lodí na server...");
        NetworkManager.getInstance().sendCommand("CMD PLACE_SHIPS " + payload);
    }

    @FXML
    private void onBack() {
        NetworkManager.getInstance().removeListener(this);
        ShipsApplication.switchScene("lobby-view.fxml");
        GameSession.setInGame(false);
    }

    // ---- Click actions in Opponent Board ----

    private void onEnemyCell(int x, int y) {
        if (!isBattle || !isMyTurn || waitFireAck) return;

        waitFireAck = true;
        oppGrid.setActionEnabled(false);
        statusLbl.setText("Střílím na [" + x + "," + y + "]...");
        NetworkManager.getInstance().sendCommand("CMD FIRE " + x + " " + y);
    }

    // ---- GameListener events ----

    @Override
    public void onShipsPlacedOk() {
        setupToolbar.setVisible(false);
        setupToolbar.setManaged(false);
        statusLbl.setText("Rozmístění lodí bylo potvrzeno. Čekám na soupeře...");
        turnLbl.setText("ČEKÁNÍ NA SOUPEŘE");
        turnLbl.setStyle("-fx-text-fill: #f57c00; -fx-font-size: 16px; -fx-font-weight: bold;");
    }

    @Override
    public void onTurnChanged(String activePlayerNick) {
        isBattle = true;
        waitFireAck = false;
        isMyTurn = activePlayerNick.equals(GameSession.getMyNick());

        oppGrid.setActionEnabled(isMyTurn);

        if (isMyTurn) {
            turnLbl.setText("JSI NA TAHU!");
            turnLbl.setStyle("-fx-text-fill: #2e7d32; -fx-font-size: 18px; -fx-font-weight: bold;");
            statusLbl.setText("Vyber políčko na soupeřově mřížce vpravo a vystřel.");
        } else {
            turnLbl.setText("TAH SOUPEŘE (" + activePlayerNick + ")");
            turnLbl.setStyle("-fx-text-fill: #c62828; -fx-font-size: 18px; -fx-font-weight: bold;");
            statusLbl.setText("Čekej, soupeř míří...");
        }
    }

    @Override
    public void onMyFireResult(int x, int y, String result) {
        waitFireAck = false;

        if (result.equals("SUNK")) {
            oppGrid.markSunkShip(x, y);
        } else {
            BoardGrid.CellState newState = result.equals("HIT")
                    ? BoardGrid.CellState.HIT
                    : BoardGrid.CellState.MISS;
            oppGrid.updateCell(x, y, newState);
        }

        if (result.equals("HIT") || result.equals("SUNK")) {
            oppGrid.setActionEnabled(true);
            statusLbl.setText(result.equals("SUNK")
                    ? "POTOPENA! Soupeřova loď šla ke dnu! Střílíš znovu!"
                    : "ZÁSAH! Pokračuješ v tahu, střílej znovu!");
        } else {
            statusLbl.setText("Minul jsi. Čekej na soupeře...");
        }
    }

    @Override
    public void onOpponentFired(int x, int y, String result) {
        if (result.equals("SUNK")) {
            myGrid.markSunkShip(x, y);
        } else {
            BoardGrid.CellState newState = result.equals("HIT")
                    ? BoardGrid.CellState.HIT
                    : BoardGrid.CellState.MISS;
            myGrid.updateCell(x, y, newState);
        }
        statusLbl.setText("Soupeř vystřelil na [" + x + ", " + y + "] -> " + result);
    }

    @Override
    public void onGameOver(String winnerNick) {
        isBattle = false;
        isMyTurn = false;
        oppGrid.setActionEnabled(false);

        boolean iWon = winnerNick.equals(GameSession.getMyNick());
        turnLbl.setText(iWon ? "VÍTĚZSTVÍ!" : "PROHRA!");
        turnLbl.setStyle("-fx-text-fill: " + (iWon ? "#2e7d32" : "#c62828") + "; -fx-font-size: 22px; -fx-font-weight: bold;");
        statusLbl.setText("Hra skončila. Vítězem je " + winnerNick + ".");

        backBtn.setVisible(true);
        backBtn.setManaged(true);

        GameSession.setInGame(false);

        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Konec hry");
        alert.setHeaderText(iWon ? "Gratuluji, vyhrál jsi bitvu!" : "Tentokrát vyhrál soupeř (" + winnerNick + ").");
        alert.setContentText("Server tě vrátil do Lobby. Můžeš přejít zpět na seznam místností.");
        alert.show();
    }

    // ---- Reconnection events ----

    @Override
    public void onOpponentDisconnected() {
        oppGrid.setActionEnabled(false);
        turnLbl.setText("SOUPEŘ SE ODPOJIL (PAUZA)");
        turnLbl.setStyle("-fx-text-fill: #f57c00; -fx-font-size: 18px; -fx-font-weight: bold;");
        statusLbl.setText("Hra je pozastavena. Čekáme max. 60 sekund na návrat soupeře...");
    }

    @Override
    public void onOpponentReconnected() {
        statusLbl.setText("Soupeř se vrátil do hry! Bitva pokračuje.");
        if (isBattle) {
            onTurnChanged(isMyTurn ? GameSession.getMyNick() : GameSession.getOppNick());
        }
    }

    @Override
    public void onSyncState(String activePlayer, String myBoard, String oppBoard) {
        setupToolbar.setVisible(false);
        setupToolbar.setManaged(false);
        myGrid.disableSetupMode();

        myGrid.loadFromSync(myBoard);
        oppGrid.loadFromSync(oppBoard);

        onTurnChanged(activePlayer);
        statusLbl.setText("Spojení obnoveno! Hrací plochy byly synchronizovány se serverem.");
    }

    @Override
    public void onGameAborted() {
        isBattle = false;
        oppGrid.setActionEnabled(false);
        turnLbl.setText("HRA ZRUŠENA");
        turnLbl.setStyle("-fx-text-fill: #c62828; -fx-font-size: 20px; -fx-font-weight: bold;");
        statusLbl.setText("Hra byla ukončena serverem (soupeř se nevrátil včas nebo porušil protokol).");

        backBtn.setVisible(true);
        backBtn.setManaged(true);

        GameSession.setInGame(false);
    }

    @Override
    public void onReconnecting(int attempt) {
        waitFireAck = false;
        oppGrid.setActionEnabled(false);
        turnLbl.setText("VÝPADEK SPOJENÍ – OBNOVUJI (" + attempt + ")...");
        turnLbl.setStyle("-fx-text-fill: #f57c00; -fx-font-size: 18px; -fx-font-weight: bold;");
        statusLbl.setText("Spojení se serverem bylo přerušeno. Automaticky zkouším navázat nové spojení...");
    }

    @Override
    public void onSelfRecon() {
        statusLbl.setText("Spojení se serverem úspěšně obnoveno! Synchronizuji hrací plochu...");
    }

    @Override
    public void onReconFailed() {
        isBattle = false;
        oppGrid.setActionEnabled(false);
        turnLbl.setText("SPOJENÍ ZTRACENO");
        turnLbl.setStyle("-fx-text-fill: #c62828; -fx-font-size: 20px; -fx-font-weight: bold;");
        statusLbl.setText("Nepodařilo se obnovit relaci se serverem.");

        NetworkManager.getInstance().removeListener(this);
        ShipsApplication.switchScene("login.fxml");
    }

    @Override
    public void onError(String errMsg) {
        waitFireAck = false;
        statusLbl.setText("Nastala chyba: " + errMsg);

        if (!isBattle) {
            setupToolbar.setVisible(true);
            setupToolbar.setManaged(true);
            confirmBtn.setDisable(false);
            resetBtn.setDisable(false);
            rotateBtn.setDisable(false);
            myGrid.enableSetupMode(setupModel, this::updateSetupUI);
        } else if (isMyTurn) {
            oppGrid.setActionEnabled(true);
        }
    }

    @Override
    public void onDisconnected() {
        statusLbl.setText("Spojení se serverem bylo ztraceno!");
        turnLbl.setText("ODPOJENO");
    }
}

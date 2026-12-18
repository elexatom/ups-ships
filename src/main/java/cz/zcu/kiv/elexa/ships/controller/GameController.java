package cz.zcu.kiv.elexa.ships.controller;

import cz.zcu.kiv.elexa.ships.ShipsApplication;
import cz.zcu.kiv.elexa.ships.components.BoardGrid;
import cz.zcu.kiv.elexa.ships.model.FleetSetupModel;
import cz.zcu.kiv.elexa.ships.model.GameSession;
import cz.zcu.kiv.elexa.ships.network.NetworkManager;
import cz.zcu.kiv.elexa.ships.network.ProtocolException;
import cz.zcu.kiv.elexa.ships.network.ServerErrors;
import cz.zcu.kiv.elexa.ships.network.listener.GameListener;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

public class GameController implements GameListener {
    private enum Phase {
        SETUP, // rozmistovani lodi
        CONFIRMING, // flotila odeslana, ceka se na potvrzeni
        READY, // flotila potvrzena, ceka se na soupere
        BATTLE,
        OVER
    }

    private static final String GREEN = "#2e7d32";
    private static final String RED = "#c62828";
    private static final String ORANGE = "#f57c00";
    private static final String BLUE = "#1976d2";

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

    private final NetworkManager net = NetworkManager.getInstance();
    private final BoardGrid myGrid = new BoardGrid();
    private final BoardGrid oppGrid = new BoardGrid();
    private final FleetSetupModel setupModel = new FleetSetupModel();

    private Phase phase = Phase.SETUP;
    private boolean myTurn;
    private boolean oppAway; // souper je odpojen, hra stoji
    private int shotX = -1, shotY = -1; // vystrel cekajici na odpoved serveru, -1 = zadny

    @FXML
    public void initialize() {
        net.setListener(this);
        updateTitle();

        myBoard.getChildren().add(myGrid);
        oppBoard.getChildren().add(oppGrid);
        myGrid.enableSetupMode(setupModel, this::updateSetupUI);
        oppGrid.enableBattleMode(this::onEnemyCell);
        oppGrid.setActionEnabled(false);

        showBackButton(false);
        updateSetupUI();
    }

    private void updateTitle() {
        String opp = GameSession.getOppNick();
        titleLbl.setText(GameSession.getMyNick() + " vs. " + (opp != null ? opp : "soupeř"));
    }

    private void setTurnLabel(String text, String color) {
        turnLbl.setText(text);
        turnLbl.setStyle("-fx-text-fill: " + color + "; -fx-font-size: 18px; -fx-font-weight: bold;");
    }

    /** Hlavni popisek podle faze hry. */
    private void showPhaseLabel() {
        switch (phase) {
            case SETUP, CONFIRMING -> setTurnLabel("PŘÍPRAVA FLOTILY", BLUE);
            case READY -> setTurnLabel("ČEKÁNÍ NA SOUPEŘE", ORANGE);
            case BATTLE -> {
                if (myTurn) setTurnLabel("JSI NA TAHU!", GREEN);
                else setTurnLabel("TAH SOUPEŘE (" + GameSession.getOppNick() + ")", RED);
            }
            case OVER -> {
            }
        }
    }

    private void showBackButton(boolean show) {
        backBtn.setVisible(show);
        backBtn.setManaged(show);
    }

    private void updateFireEnabled() {
        oppGrid.setActionEnabled(phase == Phase.BATTLE && myTurn && !oppAway && shotX == -1 && net.isOnline());
    }

    // ---- rozmistovani lodi ----

    private void updateSetupUI() {
        dock.getChildren().clear();
        for (Integer len : setupModel.getToBePlacedShips()) {
            Button shipBtn = new Button(String.valueOf(len)); // popisek = delka lode
            shipBtn.setMinWidth(Region.USE_PREF_SIZE);
            if (len.equals(setupModel.getSelShipLength())) {
                shipBtn.setStyle("-fx-background-color: " + BLUE + "; -fx-text-fill: white; -fx-font-weight: bold;");
            }
            shipBtn.setOnAction(e -> {
                setupModel.selShipFromDock(len);
                updateSetupUI();
            });
            dock.getChildren().add(shipBtn);
        }

        rotateBtn.setText("Orientace: " + (setupModel.getOri() == 'H' ? "Horizontální" : "Vertikální"));
        confirmBtn.setDisable(phase != Phase.SETUP || !setupModel.isAllPlaced());

        if (phase != Phase.SETUP) return;
        statusLbl.setText(setupModel.isAllPlaced()
                ? "Všechny lodě jsou rozmístěny! Klikni na 'Potvrdit flotilu' (nebo klikni na loď pro přesun)."
                : "Polož vybranou loď levým tlačítkem. Pravým tlačítkem v mřížce loď otočíš.");
    }

    /** Lisu s lodemi lze pouzivat jen ve fazi SETUP, po potvrzeni flotily zmizi. */
    private void updateSetupControls() {
        boolean visible = phase == Phase.SETUP || phase == Phase.CONFIRMING;
        setupToolbar.setVisible(visible);
        setupToolbar.setManaged(visible);

        boolean editable = phase == Phase.SETUP;
        rotateBtn.setDisable(!editable);
        resetBtn.setDisable(!editable);
        if (editable) myGrid.enableSetupMode(setupModel, this::updateSetupUI);
        else myGrid.disableSetupMode();
        updateSetupUI();
    }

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
        if (phase != Phase.SETUP || !setupModel.isAllPlaced()) return;
        if (!net.isOnline()) {
            statusLbl.setText("Spojení se serverem není k dispozici, zkus to po jeho obnovení.");
            return;
        }
        phase = Phase.CONFIRMING;
        updateSetupControls();
        statusLbl.setText("Odesílám rozmístění lodí na server...");
        net.send("CMD PLACE_SHIPS " + setupModel.toProtocol());
    }

    @FXML
    private void onBack() {
        ShipsApplication.showLobby(null);
    }

    // ---- strelba ----

    private void onEnemyCell(int x, int y) {
        if (phase != Phase.BATTLE || !myTurn || oppAway || shotX != -1 || !net.isOnline()) return;

        shotX = x;
        shotY = y;
        updateFireEnabled();
        statusLbl.setText("Střílím na [" + x + "," + y + "]...");
        net.send("CMD FIRE " + x + " " + y);
    }

    private static void markShot(BoardGrid grid, int x, int y, String result) {
        switch (result) {
            case "SUNK" -> grid.markSunkShip(x, y);
            case "HIT" -> grid.updateCell(x, y, BoardGrid.CellState.HIT);
            default -> grid.updateCell(x, y, BoardGrid.CellState.MISS);
        }
    }

    // ---- GameListener ----

    @Override
    public void onShipsPlacedOk() {
        if (phase != Phase.CONFIRMING) throw new ProtocolException("nečekané potvrzení flotily");
        phase = Phase.READY;
        updateSetupControls();
        showPhaseLabel();
        statusLbl.setText("Rozmístění lodí bylo potvrzeno. Čekám na soupeře...");
    }

    @Override
    public void onTurnChanged(String activePlayerNick) {
        if (phase != Phase.READY && phase != Phase.BATTLE) throw new ProtocolException("tah mimo bitvu");
        phase = Phase.BATTLE;
        myTurn = activePlayerNick.equals(GameSession.getMyNick());
        oppAway = false; // tah prijde jen kdyz jsou oba hraci pripojeni
        shotX = shotY = -1;
        updateFireEnabled();
        showPhaseLabel();
        statusLbl.setText(myTurn ? "Vyber políčko na soupeřově mřížce vpravo a vystřel." : "Čekej, soupeř míří...");
    }

    @Override
    public void onMyFireResult(int x, int y, String result) {
        if (phase != Phase.BATTLE || x != shotX || y != shotY) throw new ProtocolException("výsledek nečekané střely");
        shotX = shotY = -1;
        markShot(oppGrid, x, y, result);
        myTurn = !result.equals("MISS"); // po zasahu se strili znovu, po minuti prijde TURN
        updateFireEnabled();

        statusLbl.setText(switch (result) {
            case "SUNK" -> "POTOPENA! Soupeřova loď šla ke dnu! Střílíš znovu!";
            case "HIT" -> "ZÁSAH! Pokračuješ v tahu, střílej znovu!";
            default -> "Minul jsi. Čekej na soupeře...";
        });
    }

    @Override
    public void onOpponentFired(int x, int y, String result) {
        if (phase != Phase.BATTLE || myTurn) throw new ProtocolException("soupeř střílí mimo svůj tah");
        markShot(myGrid, x, y, result);
        statusLbl.setText("Soupeř vystřelil na [" + x + ", " + y + "] -> " + result);
    }

    @Override
    public void onGameOver(String winnerNick) {
        if (phase != Phase.BATTLE) throw new ProtocolException("konec hry mimo bitvu");
        phase = Phase.OVER;
        updateFireEnabled();

        boolean iWon = winnerNick.equals(GameSession.getMyNick());
        setTurnLabel(iWon ? "VÍTĚZSTVÍ!" : "PROHRA!", iWon ? GREEN : RED);
        statusLbl.setText("Hra skončila. Vítězem je " + winnerNick + ".");
        showBackButton(true);

        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Konec hry");
        alert.setHeaderText(iWon ? "Gratuluji, vyhrál jsi bitvu!" : "Tentokrát vyhrál soupeř (" + winnerNick + ").");
        alert.setContentText("Tlačítkem 'Zpět do Lobby' se vrátíš na seznam místností.");
        alert.show();
    }

    @Override
    public void onOpponentDisconnected() {
        if (phase == Phase.OVER || oppAway) throw new ProtocolException("nečekané odpojení soupeře");
        oppAway = true;
        updateFireEnabled();
        setTurnLabel("SOUPEŘ SE ODPOJIL (PAUZA)", ORANGE);
        statusLbl.setText(phase == Phase.SETUP
                ? "Soupeř je odpojen, čekáme max. 60 s na jeho návrat. Lodě můžeš rozmisťovat dál."
                : "Hra je pozastavena. Čekáme max. 60 sekund na návrat soupeře...");
    }

    @Override
    public void onOpponentReconnected() {
        if (!oppAway) throw new ProtocolException("nečekaný návrat soupeře");
        oppAway = false;
        showPhaseLabel(); // v bitve hned prijde i TURN
        statusLbl.setText("Soupeř se vrátil do hry!");
    }

    @Override
    public void onSyncState(boolean battle, String oppNick, String turnNick, String myBoard, String oppBoard) {
        updateTitle();
        oppAway = false;
        shotX = shotY = -1;
        oppGrid.loadFromSync(oppBoard);

        if (battle) {
            phase = Phase.BATTLE;
            myTurn = turnNick.equals(GameSession.getMyNick());
        } else if (myBoard.chars().anyMatch(Character::isDigit)) {
            phase = Phase.READY; // flotila uz je na serveru
        } else {
            phase = Phase.SETUP; // flotila se k serveru nedostala, rozmisteni zustava jak bylo
        }
        updateSetupControls();
        if (phase != Phase.SETUP) myGrid.loadFromSync(myBoard);
        updateFireEnabled();
        showPhaseLabel();
        statusLbl.setText("Spojení obnoveno, hra pokračuje.");
    }

    @Override
    public void onGameAborted() {
        if (phase == Phase.OVER) throw new ProtocolException("zrušení skončené hry");
        phase = Phase.OVER;
        updateSetupControls();
        updateFireEnabled();
        setTurnLabel("HRA ZRUŠENA", RED);
        statusLbl.setText("Hra byla ukončena serverem (soupeř se nevrátil včas nebo porušil protokol).");
        showBackButton(true);
    }

    @Override
    public void onError(String code) {
        statusLbl.setText(ServerErrors.describe(code));
        if (phase == Phase.CONFIRMING) { // flotila odmitnuta, rozmistuje se znovu
            phase = Phase.SETUP;
            updateSetupControls();
        }
        shotX = shotY = -1;
        updateFireEnabled();
    }

    @Override
    public void onDisconnected(String reason) {
        ShipsApplication.showLogin(reason);
    }

    @Override
    public void onReconnecting(int attempt) {
        shotX = shotY = -1; // vystrel se mohl ztratit, stav doplni SYNC_STATE
        updateFireEnabled();
        setTurnLabel("VÝPADEK SPOJENÍ – OBNOVUJI (" + attempt + ")", ORANGE);
        statusLbl.setText("Spojení se serverem bylo přerušeno. Automaticky zkouším navázat nové spojení...");
    }

    @Override
    public void onRejoinGame() {
        statusLbl.setText("Spojení obnoveno, synchronizuji hru...");
    }

    @Override
    public void onReconnected() {
        // server nas vratil do lobby: hra mezitim skoncila (souper se odpojil nebo vyprsel cas)
        ShipsApplication.showLobby(phase == Phase.OVER
                ? "Spojení se serverem obnoveno."
                : "Spojení obnoveno, ale hra mezitím skončila.");
    }
}

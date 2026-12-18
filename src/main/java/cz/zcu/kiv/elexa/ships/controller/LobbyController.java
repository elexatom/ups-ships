package cz.zcu.kiv.elexa.ships.controller;

import cz.zcu.kiv.elexa.ships.ShipsApplication;
import cz.zcu.kiv.elexa.ships.model.GameSession;
import cz.zcu.kiv.elexa.ships.model.GameSession.RoomItem;
import cz.zcu.kiv.elexa.ships.network.NetworkManager;
import cz.zcu.kiv.elexa.ships.network.ProtocolException;
import cz.zcu.kiv.elexa.ships.network.ServerErrors;
import cz.zcu.kiv.elexa.ships.network.listener.LobbyListener;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.util.Duration;

import java.util.List;
import java.util.regex.Pattern;

public class LobbyController implements LobbyListener {
    private static final Pattern ROOM_NAME = Pattern.compile("[A-Za-z0-9_-]{3,16}");
    private static final int REFRESH_PERIOD_S = 3;

    @FXML
    private Label welcomeLabel;
    @FXML
    private Label statusLabel;
    @FXML
    private ListView<RoomItem> roomList;
    @FXML
    private TextField newRoomNameField;
    @FXML
    private Button refreshBtn;
    @FXML
    private Button createBtn;
    @FXML
    private Button joinBtn;
    @FXML
    private Button leaveBtn;
    @FXML
    private Button logoutBtn;

    private final NetworkManager net = NetworkManager.getInstance();
    private final Timeline refresher = new Timeline(new KeyFrame(Duration.seconds(REFRESH_PERIOD_S), e -> autoRefresh()));

    private boolean inRoom; // ceka v zalozene mistnosti na soupere
    private boolean pending; // ceka na odpoved serveru (zalozeni, vstup, opusteni, odhlaseni)

    @FXML
    public void initialize() {
        net.setListener(this);
        welcomeLabel.setText("Přihlášen jako: " + GameSession.getMyNick());

        refresher.setCycleCount(Animation.INDEFINITE);
        refresher.play();
        updateControls();
        requestRooms();
    }

    public void showMessage(String message) {
        statusLabel.setText(message);
    }

    // seznam mistnosti se obnovuje sam, dokud je tato obrazovka aktivni
    private void autoRefresh() {
        if (!net.isListener(this)) {
            refresher.stop();
            return;
        }
        if (!inRoom && !pending) requestRooms();
    }

    private void requestRooms() {
        if (net.isOnline()) net.send("CMD LIST_ROOMS");
    }

    private void sendRequest(String cmd) {
        pending = true;
        updateControls();
        net.send(cmd);
    }

    private void updateControls() {
        boolean free = net.isOnline() && !pending;
        refreshBtn.setDisable(!free || inRoom);
        joinBtn.setDisable(!free || inRoom);
        createBtn.setDisable(!free || inRoom);
        newRoomNameField.setDisable(!free || inRoom);
        roomList.setDisable(inRoom);
        leaveBtn.setDisable(!free || !inRoom);
        logoutBtn.setDisable(pending || inRoom);
    }

    // ---- tlacitka ----

    @FXML
    private void onRefreshClicked() {
        requestRooms();
    }

    @FXML
    private void onCreateRoomClicked() {
        String name = newRoomNameField.getText().trim();
        if (!ROOM_NAME.matcher(name).matches()) {
            showMessage("Název místnosti musí mít 3-16 znaků (písmena bez diakritiky, číslice, _ a -).");
            return;
        }
        showMessage("Zakládám místnost...");
        sendRequest("CMD CREATE_ROOM " + name);
    }

    @FXML
    private void onJoinRoomClicked() {
        RoomItem sel = roomList.getSelectionModel().getSelectedItem();
        if (sel == null) {
            showMessage("Vyber místnost ze seznamu.");
            return;
        }
        showMessage("Vstupuji do místnosti #" + sel.id() + "...");
        sendRequest("CMD JOIN_ROOM " + sel.id());
    }

    @FXML
    private void onLeaveRoomClicked() {
        sendRequest("CMD LEAVE_ROOM");
    }

    @FXML
    private void onLogoutClicked() {
        if (!net.isOnline()) { // behem vypadku neni komu se odhlasit
            net.disconnect();
            ShipsApplication.showLogin("Byl jsi odhlášen.");
            return;
        }
        sendRequest("CMD LOGOUT");
    }

    // ---- LobbyListener ----

    @Override
    public void onRoomListUpdate(List<RoomItem> rooms) {
        RoomItem sel = roomList.getSelectionModel().getSelectedItem();
        roomList.getItems().setAll(rooms);
        if (sel != null) { // zachovat vyber
            rooms.stream().filter(r -> r.id() == sel.id()).findFirst()
                    .ifPresent(r -> roomList.getSelectionModel().select(r));
        }
    }

    @Override
    public void onRoomJoined(int roomId) {
        pending = false;
        inRoom = true;
        updateControls();
        showMessage("Jsi v místnosti #" + roomId + ", čekáš na soupeře.");
    }

    @Override
    public void onRoomLeft() {
        pending = false;
        inRoom = false;
        updateControls();
        showMessage("Místnost byla zrušena.");
        requestRooms();
    }

    @Override
    public void onGameStart(String oppNick) {
        if (!inRoom) throw new ProtocolException("začátek hry mimo místnost");
        GameSession.setOppNick(oppNick);
        ShipsApplication.switchScene("game-view.fxml");
    }

    @Override
    public void onLogoutSuccess() {
        if (!pending) throw new ProtocolException("nečekané odhlášení");
        net.disconnect();
        ShipsApplication.showLogin("Byl jsi odhlášen.");
    }

    @Override
    public void onError(String code) {
        pending = false;
        updateControls();
        showMessage(ServerErrors.describe(code));
        requestRooms();
    }

    @Override
    public void onDisconnected(String reason) {
        ShipsApplication.showLogin(reason);
    }

    @Override
    public void onReconnecting(int attempt) {
        pending = false; // pozadavek se mohl ztratit
        updateControls();
        showMessage("Výpadek spojení se serverem, obnovuji (pokus " + attempt + ")...");
    }

    @Override
    public void onReconnected() {
        boolean wasInRoom = inRoom;
        inRoom = false; // server mistnost pri vypadku zrusil
        updateControls();
        showMessage(wasInRoom ? "Spojení obnoveno, tvoje místnost byla mezitím zrušena." : "Spojení se serverem obnoveno.");
        requestRooms();
    }

    @Override
    public void onRejoinGame() {
        // hra zacala tesne pred vypadkem a server na nas ceka
        ShipsApplication.switchScene("game-view.fxml");
    }
}

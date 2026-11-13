package cz.zcu.kiv.elexa.ships.controller;

import cz.zcu.kiv.elexa.ships.ShipsApplication;
import cz.zcu.kiv.elexa.ships.model.GameSession;
import cz.zcu.kiv.elexa.ships.network.listener.LobbyListener;
import cz.zcu.kiv.elexa.ships.network.NetworkManager;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;

import java.time.LocalDateTime;

public class LobbyController implements LobbyListener {

    @FXML
    private Label welcomeLabel;
    @FXML
    private Label statusLabel;
    @FXML
    private ListView<GameSession.RoomItem> roomList;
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

    @FXML
    public void initialize() {
        welcomeLabel.setText("Přihlášen jako: " + GameSession.getMyNick());
        leaveBtn.setDisable(true);

        NetworkManager.getInstance().addListener(this);
        NetworkManager.getInstance().sendCommand("CMD LIST_ROOMS");
    }

    @FXML
    private void onRefreshClicked() {
        statusLabel.setText("Aktualizuji seznam místností...");
        NetworkManager.getInstance().sendCommand("CMD LIST_ROOMS");
    }

    @FXML
    private void onCreateRoomClicked() {
        String name = newRoomNameField.getText().trim();
        if (name.length() < 3 || name.length() > 16) {
            statusLabel.setText("Název místnosti musí mít 3 až 16 znaků bez mezer.");
            return;
        }
        statusLabel.setText("Vytvářím místnost...");
        NetworkManager.getInstance().sendCommand("CMD CREATE_ROOM " + name);
    }

    @FXML
    private void onJoinRoomClicked() {
        GameSession.RoomItem sel = roomList.getSelectionModel().getSelectedItem();
        if (sel == null) {
            statusLabel.setText("Vyberte místnost ze seznamu.");
            return;
        }
        NetworkManager.getInstance().sendCommand("CMD JOIN_ROOM " + sel.id());
    }

    @FXML
    private void onLeaveRoomClicked() {
        NetworkManager.getInstance().sendCommand("CMD LEAVE_ROOM");
    }

    @FXML
    private void onLogoutClicked() {
        NetworkManager.getInstance().sendCommand("CMD LOGOUT");
    }

    private void setWaitingInRoomMode(boolean w, int rId) {
        refreshBtn.setDisable(w);
        joinBtn.setDisable(w);
        leaveBtn.setDisable(!w);
        logoutBtn.setDisable(w);
        createBtn.setDisable(w);
        newRoomNameField.setDisable(w);
        roomList.setDisable(w);
        leaveBtn.setDisable(!w);

        if (w) statusLabel.setText("Jste v místnosti #" + rId + ", čekání na druhého hráče.");
        else statusLabel.setText("Vyberte místnost nebo založte novou.");
    }

    // ---- LobbyListener ----

    @Override
    public void onRoomListUpdate(String[] roomsData) {
        roomList.getItems().clear();
        for (String roomData : roomsData) {
            roomList.getItems().add(GameSession.RoomItem.parse(roomData));
        }
        statusLabel.setText("Seznam místností aktualizován (" + LocalDateTime.now() + ")");
    }

    @Override
    public void onRoomJoined(int roomId) {
        GameSession.setRoomId(roomId);
        setWaitingInRoomMode(true, roomId);
    }

    @Override
    public void onRoomLeft() {
        GameSession.setRoomId(-1);
        setWaitingInRoomMode(false, -1);
        NetworkManager.getInstance().sendCommand("CMD LIST_ROOMS");
    }

    @Override
    public void onGameStart(String oppNick) {
        GameSession.setOppNick(oppNick);
        GameSession.setInGame(true);
        NetworkManager.getInstance().removeListener(this);
        ShipsApplication.switchScene("game-view.fxml");
    }

    @Override
    public void onLogoutSuccess() {
        NetworkManager.getInstance().removeListener(this);
        NetworkManager.getInstance().disconnect();
        ShipsApplication.switchScene("login-view.fxml");
    }

    @Override
    public void onError(String errMsg) {
        statusLabel.setText("Chyba: " + errMsg);
    }

    @Override
    public void onDisconnected() {
        NetworkManager.getInstance().removeListener(this);
        ShipsApplication.switchScene("login-view.fxml");
    }
}

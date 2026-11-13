package cz.zcu.kiv.elexa.ships.controller;

import cz.zcu.kiv.elexa.ships.ShipsApplication;
import cz.zcu.kiv.elexa.ships.model.GameSession;
import cz.zcu.kiv.elexa.ships.network.listener.AuthListener;
import cz.zcu.kiv.elexa.ships.network.NetworkManager;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;

public class LoginController implements AuthListener {

    @FXML
    private TextField ipField;

    @FXML
    private TextField portField;

    @FXML
    private TextField nicknameField;

    @FXML
    private Button connectButton;

    @FXML
    private Label errorLabel;

    @FXML
    public void initialize() {
        NetworkManager.getInstance().addListener(this);
    }

    @FXML
    protected void onConnectClicked() {
        errorLabel.setText("");

        String ip = ipField.getText().trim();
        String portText = portField.getText().trim();
        String nickname = nicknameField.getText().trim();

        if (ip.isEmpty() || portText.isEmpty() || nickname.isEmpty()) {
            errorLabel.setText("Všechna pole musí být vyplněna.");
            return;
        }

        int port;
        try {
            port = Integer.parseInt(portText);
            if (1 > port || port > 65535) {
                errorLabel.setText("Port musí být číslo v rozsahu 1-65535.");
                return;
            }
        } catch (NumberFormatException e) {
            errorLabel.setText("Port musí být číslo.");
            return;
        }

        try {
            connectButton.setDisable(true);
            errorLabel.setText("Připojuji se k serveru...");
            NetworkManager.getInstance().connect(ip, port);
        } catch (Exception e) {
            errorLabel.setText("Nelze se připojit k serveru.");
            connectButton.setDisable(false);
        }
    }

    // ---- ServerEventListener  ----

    @Override
    public void onConnected() {
        String nickName = nicknameField.getText().trim();
        NetworkManager.getInstance().sendCommand("CMD LOGIN " + nickName);
    }

    @Override
    public void onLoginSucess(String nickName) {
        NetworkManager.getInstance().removeListener(this);
        GameSession.setMyNick(nickName);
        ShipsApplication.switchScene("lobby-view.fxml");
    }

    @Override
    public void onError(String errMsg) {
        errorLabel.setText("Chyba: " + errMsg);
        connectButton.setDisable(false);
    }
}

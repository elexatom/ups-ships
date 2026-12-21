package cz.zcu.kiv.elexa.ships.controller;

import cz.zcu.kiv.elexa.ships.ShipsApplication;
import cz.zcu.kiv.elexa.ships.network.NetworkManager;
import cz.zcu.kiv.elexa.ships.network.ServerErrors;
import cz.zcu.kiv.elexa.ships.network.listener.AuthListener;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;

import java.util.regex.Pattern;

public class LoginController implements AuthListener {
    private static final Pattern NICK = Pattern.compile("[A-Za-z0-9_-]{3,16}");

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

    private final NetworkManager net = NetworkManager.getInstance();

    @FXML
    public void initialize() {
        net.setListener(this);
        // posledni pouzite hodnoty
        ipField.setText(net.getHost());
        portField.setText(String.valueOf(net.getPort()));
        nicknameField.setText(net.getNick());
    }

    public void showMessage(String message) {
        errorLabel.setText(message);
    }

    @FXML
    protected void onConnectClicked() {
        String ip = ipField.getText().trim();
        String portText = portField.getText().trim();
        String nickname = nicknameField.getText().trim();

        if (ip.isEmpty()) {
            showMessage("Zadejte IP adresu nebo jméno serveru.");
            return;
        }
        int port;
        try {
            port = Integer.parseInt(portText);
        } catch (NumberFormatException e) {
            port = -1;
        }
        if (port < 1 || port > 65535) {
            showMessage("Port musí být číslo v rozsahu 1-65535.");
            return;
        }
        if (!NICK.matcher(nickname).matches()) {
            showMessage("Přezdívka musí mít 3-16 znaků (písmena bez diakritiky, číslice, _ a -).");
            return;
        }

        setBusy(true);
        showMessage("Připojuji se k serveru...");
        net.connect(ip, port, nickname); // neblokuje, vysledek prijde jako udalost
    }

    private void setBusy(boolean busy) {
        connectButton.setDisable(busy);
        ipField.setDisable(busy);
        portField.setDisable(busy);
        nicknameField.setDisable(busy);
    }

    // ---- AuthListener ----

    @Override
    public void onLoginSuccess() {
        ShipsApplication.showLobby(null);
    }

    @Override
    public void onRejoinGame() {
        // hrac s touto prezdivkou ma rozehranou hru (napr. po padu klienta)
        ShipsApplication.switchScene("game-view.fxml");
    }

    @Override
    public void onError(String code) {
        net.disconnect();
        setBusy(false);
        showMessage(ServerErrors.describe(code));
    }

    @Override
    public void onDisconnected(String reason) {
        setBusy(false);
        showMessage(reason);
    }

    @Override
    public void onReconnecting(int attempt) {
        // pred prihlasenim se spojeni neobnovuje
    }

    @Override
    public void onReconnected() {
        // pred prihlasenim se spojeni neobnovuje
    }
}

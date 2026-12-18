package cz.zcu.kiv.elexa.ships;

import cz.zcu.kiv.elexa.ships.controller.LobbyController;
import cz.zcu.kiv.elexa.ships.controller.LoginController;
import cz.zcu.kiv.elexa.ships.network.NetworkManager;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;
import java.io.UncheckedIOException;

public class ShipsApplication extends Application {

    private static Stage primaryStage;

    @Override
    public void start(Stage stage) {
        primaryStage = stage;
        primaryStage.setTitle("KIV/UPS Elexa - Lodě TCP");
        primaryStage.setResizable(false);

        switchScene("login-view.fxml");
        primaryStage.show();
    }

    @Override
    public void stop() {
        NetworkManager.getInstance().disconnect();
    }

    /** Prepne obrazovku a vrati jeji controller. */
    public static <T> T switchScene(String fxml) {
        try {
            FXMLLoader loader = new FXMLLoader(ShipsApplication.class.getResource(fxml));
            Parent root = loader.load();
            primaryStage.setScene(new Scene(root));
            primaryStage.sizeToScene();
            primaryStage.centerOnScreen();
            return loader.getController();
        } catch (IOException e) {
            throw new UncheckedIOException("Nelze načíst " + fxml, e); // chybejici FXML je chyba aplikace
        }
    }

    /** Prihlasovaci obrazovka se zpravou (napr. proc bylo spojeni ukonceno). */
    public static void showLogin(String message) {
        LoginController login = switchScene("login-view.fxml");
        login.showMessage(message);
    }

    /** Lobby se zpravou ve stavovem radku (null = bez zpravy). */
    public static void showLobby(String message) {
        LobbyController lobby = switchScene("lobby-view.fxml");
        if (message != null) lobby.showMessage(message);
    }
}

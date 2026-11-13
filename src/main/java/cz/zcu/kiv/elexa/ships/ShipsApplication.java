package cz.zcu.kiv.elexa.ships;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;

public class ShipsApplication extends Application {

    private static Stage primaryStage;

    @Override
    public void start(Stage stage) throws IOException {
        primaryStage = stage;
        primaryStage.setTitle("KIV/UPS Elexa - Lodě TCP");
        primaryStage.setResizable(false);

        switchScene("login-view.fxml");
        primaryStage.show();
    }

    public static void switchScene(String fxml) {
        try {
            FXMLLoader loader = new FXMLLoader(ShipsApplication.class.getResource(fxml));
            Parent root = loader.load();
            Scene scene = new Scene(root);
            primaryStage.setScene(scene);
            primaryStage.sizeToScene();
            primaryStage.centerOnScreen();
        } catch (IOException e) {
            System.err.println("[UI] Error loading scene: " + e.getMessage());
        }
    }
}

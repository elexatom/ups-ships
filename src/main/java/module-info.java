module cz.zcu.kiv.elexa.ships {
    requires javafx.controls;
    requires javafx.fxml;

    requires org.controlsfx.controls;
    requires com.dlsc.formsfx;
    requires org.kordamp.bootstrapfx.core;
    requires com.almasb.fxgl.all;

    opens cz.zcu.kiv.elexa.ships to javafx.fxml;
    exports cz.zcu.kiv.elexa.ships;
    exports cz.zcu.kiv.elexa.ships.controller;
    opens cz.zcu.kiv.elexa.ships.controller to javafx.fxml;
}
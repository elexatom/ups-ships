module cz.zcu.kiv.elexa.ships {
    requires javafx.controls;
    requires javafx.fxml;

    opens cz.zcu.kiv.elexa.ships to javafx.fxml;
    exports cz.zcu.kiv.elexa.ships;
    exports cz.zcu.kiv.elexa.ships.controller;
    opens cz.zcu.kiv.elexa.ships.controller to javafx.fxml;
}

package cz.zcu.kiv.elexa.ships.network.listener;

public interface AuthListener extends SEListener {
    /** Server prijal prihlaseni (ACK LOGIN), hrac je v lobby. */
    void onLoginSuccess();
}

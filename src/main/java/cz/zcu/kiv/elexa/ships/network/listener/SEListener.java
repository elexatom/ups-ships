package cz.zcu.kiv.elexa.ships.network.listener;

/**
 * Udalosti spolecne pro vsechny obrazovky. NetworkManager je vola na FX vlakne.
 */
public interface SEListener {
    /** Server odmitl pozadavek, code je kod chyby (ERR &lt;code&gt;). */
    void onError(String code);

    /** Spojeni bylo definitivne ukonceno (nelze se pripojit, server plny, dlouhy vypadek, nevalidni zprava). */
    void onDisconnected(String reason);

    /** Spojeni vypadlo, probiha pokus o obnovu cislo attempt. */
    void onReconnecting(int attempt);

    /** Spojeni obnoveno, hrac je v lobby (pripadna hra mezitim skoncila). */
    void onReconnected();

    /** Server vratil hrace do rozehrane hry, nasleduje EVT SYNC_STATE. */
    void onRejoinGame();
}

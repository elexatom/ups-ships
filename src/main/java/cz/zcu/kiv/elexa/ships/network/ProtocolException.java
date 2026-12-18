package cz.zcu.kiv.elexa.ships.network;

/**
 * Zprava ze serveru neodpovida protokolu nebo aktualnimu stavu hry.
 * Vyhazuje ji NetworkManager i controllery; NetworkManager pak spojeni se serverem ukonci.
 */
public class ProtocolException extends RuntimeException {
    public ProtocolException(String message) {
        super(message);
    }
}

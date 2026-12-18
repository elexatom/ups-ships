package cz.zcu.kiv.elexa.ships.network;

/** Srozumitelne texty chybovych kodu serveru (ERR &lt;code&gt;). */
public final class ServerErrors {
    private ServerErrors() {
    }

    public static String describe(String code) {
        return switch (code) {
            case "NICK_TAKEN" -> "Přezdívka je obsazená.";
            case "INVALID_NICK" -> "Neplatná přezdívka.";
            case "ROOM_FULL" -> "Místnost je plná.";
            case "ROOM_NOT_FOUND" -> "Místnost už neexistuje.";
            case "ROOM_LIMIT_REACHED" -> "Server už nemá volnou místnost.";
            case "INVALID_PLACEMENT" -> "Server odmítl rozmístění lodí.";
            case "OUT_OF_BOUNDS" -> "Střela mimo hrací pole.";
            case "ALREADY_FIRED" -> "Na toto pole už se střílelo.";
            case "GAME_PAUSED" -> "Hra je pozastavena, soupeř je odpojený.";
            case "INVALID_STATE" -> "Akce teď není povolená.";
            case "SYNTAX_INVALID" -> "Server nerozuměl požadavku.";
            default -> "Chyba serveru: " + code;
        };
    }
}

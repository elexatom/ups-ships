package cz.zcu.kiv.elexa.ships.model;

/** Udaje o prihlasenem hraci a jeho hre, sdilene mezi obrazovkami. */
public class GameSession {
    private static String myNick;
    private static String oppNick;

    public static void setMyNick(String nick) {
        myNick = nick;
    }

    public static String getMyNick() {
        return myNick;
    }

    public static void setOppNick(String nick) {
        oppNick = nick;
    }

    public static String getOppNick() {
        return oppNick;
    }

    /**
     * Mistnost ze seznamu mistnosti.
     *
     * @param id          id mistnosti
     * @param name        nazev mistnosti
     * @param playerCount obsazenost, napr. 1/2
     */
    public record RoomItem(int id, String name, String playerCount) {
        @Override
        public String toString() {
            return String.format("#%d | %s (%s)", id, name, playerCount);
        }
    }
}

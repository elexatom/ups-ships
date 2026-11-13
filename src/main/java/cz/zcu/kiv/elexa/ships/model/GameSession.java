package cz.zcu.kiv.elexa.ships.model;

public class GameSession {
    private static String myNick;
    private static String oppNick;
    private static int roomId = -1;
    private static boolean inGame = false;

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

    public static void setRoomId(int id) {
        roomId = id;
    }

    public static int getRoomId() {
        return roomId;
    }

    public static void setInGame(boolean active) {
        inGame = active;
    }

    public static boolean getInGame() {
        return inGame;
    }

    public static void clear() {
        myNick = null;
        oppNick = null;
        roomId = -1;
        inGame = false;
    }
    /**
     * Represents a room item with an ID, name, and player count.
     *
     * @param id          id of the room
     * @param name        name of the room
     * @param playerCount how many players are in, eg. (?/2)
     */
    public record RoomItem(int id, String name, String playerCount) {
        /**
         * Parses a string representation of a room item in the format "id:name/playerCount".
         *
         * @param text the string representation of the room item
         * @return a RoomItem object
         */
        public static RoomItem parse(String text) {
            // 1:Bitva:1/2
            String[] parts = text.split(":");
            if (parts.length == 3) {
                return new RoomItem(Integer.parseInt(parts[0]), parts[1], parts[2]);
            }
            return new RoomItem(-1, text, "?/2");
        }

        /**
         * @return A string representation of the room item in the format "#id | name (playerCount)".
         */
        @Override
        public String toString() {
            return String.format("#%d | %s (%s)", id, name, playerCount);
        }
    }
}

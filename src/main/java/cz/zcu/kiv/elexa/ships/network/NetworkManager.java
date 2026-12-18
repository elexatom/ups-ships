package cz.zcu.kiv.elexa.ships.network;

import cz.zcu.kiv.elexa.ships.model.GameSession;
import cz.zcu.kiv.elexa.ships.model.GameSession.RoomItem;
import cz.zcu.kiv.elexa.ships.network.listener.AuthListener;
import cz.zcu.kiv.elexa.ships.network.listener.GameListener;
import cz.zcu.kiv.elexa.ships.network.listener.LobbyListener;
import cz.zcu.kiv.elexa.ships.network.listener.SEListener;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.util.Duration;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Spojeni se serverem. Vsechen stav se meni jen na FX vlakne; kazdy soket ma vlastni cteci vlakno, ktere
 * prijate radky predava pres Platform.runLater. Blokujici navazani spojeni bezi na vlakne executoru.
 */
public class NetworkManager {
    public static final String MAGIC = "LODE";

    private static final int CONNECT_TIMEOUT_MS = 3000;
    private static final int READ_TIMEOUT_MS = 5000; // server odpovida na PING kazde 3 s, ticho = vypadek
    private static final int PING_PERIOD_S = 3;
    private static final int RETRY_PERIOD_S = 2;
    private static final int RECONNECT_LIMIT_S = 60;
    private static final int MAX_LINE = 4096;
    private static final Pattern NICK = Pattern.compile("[A-Za-z0-9_-]{3,16}");
    private static final Pattern BOARD = Pattern.compile("[=0-8XO]{100}");

    private static NetworkManager instance;

    private final ScheduledExecutorService connector = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "Net-Connector");
        t.setDaemon(true);
        return t;
    });
    private final Timeline pinger = new Timeline(new KeyFrame(Duration.seconds(PING_PERIOD_S), e -> send("CMD PING")));

    private SEListener listener;
    private Socket socket; // aktualni spojeni, null = odpojeno
    private int generation; // zvysi se pri kazdem connect/disconnect, zahodi vysledky starych pokusu

    private String host = "127.0.0.1";
    private int port = 8765;
    private String nick = "";

    private boolean loggedIn; // server nas prijal, vypadek se resi automatickym reconnectem
    private boolean reconnecting;
    private long reconnectStart;
    private int attempt;

    private NetworkManager() {
        pinger.setCycleCount(Animation.INDEFINITE);
    }

    public static NetworkManager getInstance() {
        if (instance == null) instance = new NetworkManager();
        return instance;
    }

    public void setListener(SEListener listener) {
        this.listener = listener;
    }

    public boolean isListener(SEListener l) {
        return listener == l;
    }

    /** Prihlaseny a spojeni prave funguje. */
    public boolean isOnline() {
        return loggedIn && !reconnecting && socket != null;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public String getNick() {
        return nick;
    }

    // ---- spojeni ----

    /** Neblokujici pripojeni a prihlaseni, vysledek prijde listeneru. */
    public void connect(String host, int port, String nick) {
        disconnect();
        this.host = host;
        this.port = port;
        this.nick = nick;
        openConnection(0);
    }

    /** Ukonci spojeni bez dalsich pokusu o obnovu. */
    public void disconnect() {
        generation++;
        loggedIn = false;
        reconnecting = false;
        closeSocket();
    }

    private void openConnection(int delaySec) {
        final int gen = generation;
        final String h = host;
        final int p = port;
        connector.schedule(() -> {
            try {
                Socket s = new Socket();
                s.connect(new InetSocketAddress(h, p), CONNECT_TIMEOUT_MS);
                s.setSoTimeout(READ_TIMEOUT_MS);
                Platform.runLater(() -> onSocketOpened(gen, s));
            } catch (IOException | IllegalArgumentException e) {
                Platform.runLater(() -> onConnectFailed(gen));
            }
        }, delaySec, TimeUnit.SECONDS);
    }

    private void onSocketOpened(int gen, Socket s) {
        if (gen != generation) { // mezitim disconnect nebo nove pripojeni
            closeQuietly(s);
            return;
        }
        socket = s;
        Thread reader = new Thread(() -> readLoop(s), "Net-Reader");
        reader.setDaemon(true);
        reader.start();
        pinger.playFromStart();
    }

    private void onConnectFailed(int gen) {
        if (gen != generation) return;
        if (reconnecting) {
            retry();
        } else {
            disconnect();
            listener.onDisconnected("Nelze se připojit k serveru " + host + ":" + port + ".");
        }
    }

    private void closeSocket() {
        pinger.stop();
        if (socket != null) closeQuietly(socket);
        socket = null;
    }

    private static void closeQuietly(Socket s) {
        try {
            s.close();
        } catch (IOException ignored) {
        }
    }

    // ---- cteni (vlakno Net-Reader) ----

    private void readLoop(Socket s) {
        String reason = "Server ukončil spojení.";
        try (InputStream in = new BufferedInputStream(s.getInputStream())) {
            String line;
            while ((line = readLine(in)) != null) {
                final String l = line;
                Platform.runLater(() -> handleLine(s, l));
            }
        } catch (SocketTimeoutException e) {
            reason = "Server neodpovídá.";
        } catch (IOException e) {
            reason = "Spojení se serverem bylo přerušeno.";
        } catch (ProtocolException e) {
            final String msg = e.getMessage();
            Platform.runLater(() -> protocolError(s, msg));
            return;
        }
        final String r = reason;
        Platform.runLater(() -> connectionLost(s, r));
    }

    /** Precte radek ukonceny \n (bez \r), null = konec spojeni. */
    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') {
                String text = line.toString(StandardCharsets.UTF_8);
                return text.endsWith("\r") ? text.substring(0, text.length() - 1) : text;
            }
            if (line.size() >= MAX_LINE) throw new ProtocolException("příliš dlouhá zpráva");
            line.write(b);
        }
        return null;
    }

    // ---- reakce na udalosti spojeni (FX vlakno) ----

    private void connectionLost(Socket s, String reason) {
        if (s != socket) return; // stare spojeni
        closeSocket();
        System.out.println("[NET] connection lost: " + reason);

        if (loggedIn) {
            startReconnect();
        } else {
            disconnect();
            listener.onDisconnected(reason);
        }
    }

    private void protocolError(Socket s, String detail) {
        if (s != socket) return;
        System.out.println("[NET] protocol error: " + detail);
        disconnect();
        listener.onDisconnected("Server poslal neplatnou zprávu (" + detail + "), spojení bylo ukončeno.");
    }

    private void startReconnect() {
        if (!reconnecting) {
            reconnecting = true;
            reconnectStart = System.currentTimeMillis();
            attempt = 0;
        }
        retry();
    }

    /** Dalsi pokus o obnovu spojeni, po vyprseni limitu to vzda. */
    private void retry() {
        closeSocket();
        if (System.currentTimeMillis() - reconnectStart > RECONNECT_LIMIT_S * 1000L) {
            disconnect();
            listener.onDisconnected("Server je dlouhodobě nedostupný, spojení bylo ukončeno.");
            return;
        }
        attempt++;
        listener.onReconnecting(attempt);
        openConnection(RETRY_PERIOD_S);
    }

    // ---- odesilani ----

    public void send(String cmd) {
        if (socket == null) return;
        if (!cmd.equals("CMD PING")) System.out.println("[SEND] " + cmd);
        try {
            socket.getOutputStream().write((MAGIC + " " + cmd + "\r\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            // chybu zapisu zjisti cteci vlakno
        }
    }

    // ---- prijate zpravy (FX vlakno) ----

    private void handleLine(Socket s, String line) {
        if (s != socket) return;
        if (!line.startsWith("ACK PONG", MAGIC.length() + 1)) System.out.println("[RECV] " + printable(line));
        if (line.isEmpty()) return;

        try {
            String[] t = line.split(" ", -1);
            if (!t[0].equals(MAGIC)) throw new ProtocolException("chybí " + MAGIC);
            dispatch(Arrays.copyOfRange(t, 1, t.length));
        } catch (ProtocolException e) {
            protocolError(s, e.getMessage());
        }
    }

    private void dispatch(String[] t) {
        if (t.length < 2) throw new ProtocolException("neúplná zpráva");

        switch (t[0] + " " + t[1]) {
            case "CMD ACK" -> {
                expect(t, 3);
                if (!t[2].equals("CONNECTION")) throw new ProtocolException("neznámá zpráva");
                send("CMD LOGIN " + nick); // prvni prihlaseni i navrat po vypadku
            }
            case "CMD REJECT" -> {
                expect(t, 3);
                disconnect();
                listener.onDisconnected("Server je plný, zkus to později.");
            }
            case "ACK PONG" -> expect(t, 2);
            case "ACK LOGIN" -> {
                expect(t, 3);
                if (!t[2].equals(nick)) throw new ProtocolException("cizí přezdívka");
                boolean wasReconnecting = reconnecting;
                acceptLogin();
                if (wasReconnecting) listener.onReconnected();
                else as(AuthListener.class).onLoginSuccess();
            }
            case "ACK RECONNECT" -> {
                expect(t, 2);
                if (loggedIn && !reconnecting) throw new ProtocolException("nečekaný návrat do hry");
                acceptLogin();
                listener.onRejoinGame(); // nasleduje EVT SYNC_STATE
            }
            case "ACK ROOMS" -> as(LobbyListener.class).onRoomListUpdate(parseRooms(t));
            case "ACK ROOM_JOINED" -> {
                expect(t, 3);
                int roomId = parseInt(t[2], 1, Integer.MAX_VALUE);
                as(LobbyListener.class).onRoomJoined(roomId);
            }
            case "ACK LEFT" -> {
                expect(t, 2);
                as(LobbyListener.class).onRoomLeft();
            }
            case "ACK LOGOUT" -> {
                expect(t, 2);
                as(LobbyListener.class).onLogoutSuccess();
            }
            case "ACK SHIPS_OK" -> {
                expect(t, 2);
                as(GameListener.class).onShipsPlacedOk();
            }
            case "ACK FIRE_RES" -> {
                expect(t, 5);
                as(GameListener.class).onMyFireResult(coord(t[2]), coord(t[3]), shotResult(t[4]));
            }
            case "EVT GAME_START" -> {
                expect(t, 3);
                if (!NICK.matcher(t[2]).matches() || t[2].equals(nick)) throw new ProtocolException("neplatný soupeř");
                as(LobbyListener.class).onGameStart(t[2]);
            }
            case "EVT TURN" -> {
                expect(t, 3);
                as(GameListener.class).onTurnChanged(player(t[2]));
            }
            case "EVT OPP_FIRED" -> {
                expect(t, 5);
                as(GameListener.class).onOpponentFired(coord(t[2]), coord(t[3]), shotResult(t[4]));
            }
            case "EVT GAME_OVER" -> {
                expect(t, 3);
                as(GameListener.class).onGameOver(player(t[2]));
            }
            case "EVT OPP_DISCONNECTED" -> {
                expect(t, 2);
                as(GameListener.class).onOpponentDisconnected();
            }
            case "EVT OPP_RECONNECTED" -> {
                expect(t, 2);
                as(GameListener.class).onOpponentReconnected();
            }
            case "EVT GAME_ABORTED" -> {
                expect(t, 2);
                as(GameListener.class).onGameAborted();
            }
            case "EVT SYNC_STATE" -> handleSync(t);
            default -> {
                if (!t[0].equals("ERR")) throw new ProtocolException("neznámá zpráva");
                expect(t, 2);
                handleError(t[1]);
            }
        }
    }

    private void acceptLogin() {
        loggedIn = true;
        reconnecting = false;
        GameSession.setMyNick(nick);
    }

    private void handleError(String code) {
        if (reconnecting && code.equals("NICK_TAKEN")) {
            // server o vypadku jeste nevi a drzi stare spojeni, zkusime to za chvili znovu
            final Socket s = socket;
            PauseTransition wait = new PauseTransition(Duration.seconds(RETRY_PERIOD_S));
            wait.setOnFinished(e -> {
                if (s != socket || !reconnecting) return;
                if (System.currentTimeMillis() - reconnectStart > RECONNECT_LIMIT_S * 1000L) {
                    retry(); // vyprsel limit -> retry to vzda
                    return;
                }
                listener.onReconnecting(++attempt);
                send("CMD LOGIN " + nick);
            });
            wait.play();
            return;
        }
        listener.onError(code);
    }

    // EVT SYNC_STATE <SETUP|BATTLE> <souper> <na tahu|-> <moje pole> <pole soupere>
    private void handleSync(String[] t) {
        expect(t, 7);
        boolean battle = switch (t[2]) {
            case "SETUP" -> false;
            case "BATTLE" -> true;
            default -> throw new ProtocolException("neznámá fáze hry");
        };
        if (!NICK.matcher(t[3]).matches() || t[3].equals(nick)) throw new ProtocolException("neplatný soupeř");
        GameSession.setOppNick(t[3]);

        String turn = battle ? player(t[4]) : null;
        if (!battle && !t[4].equals("-")) throw new ProtocolException("tah ve fázi přípravy");
        if (!BOARD.matcher(t[5]).matches() || !BOARD.matcher(t[6]).matches()) {
            throw new ProtocolException("neplatné hrací pole");
        }
        as(GameListener.class).onSyncState(battle, t[3], turn, t[5], t[6]);
    }

    // ---- validace ----

    /** Aktivni listener jako dany typ; zprava, kterou aktualni obrazovka necekame, je chyba protokolu. */
    private <T extends SEListener> T as(Class<T> type) {
        if (!type.isInstance(listener)) throw new ProtocolException("zpráva v nečekaném stavu");
        return type.cast(listener);
    }

    private static void expect(String[] t, int count) {
        if (t.length != count) throw new ProtocolException("špatný počet parametrů");
    }

    private static int parseInt(String text, int min, int max) {
        try {
            int value = Integer.parseInt(text);
            if (value >= min && value <= max) return value;
        } catch (NumberFormatException ignored) {
        }
        throw new ProtocolException("neplatné číslo");
    }

    private static int coord(String text) {
        return parseInt(text, 0, 9);
    }

    private static String shotResult(String text) {
        if (text.equals("HIT") || text.equals("MISS") || text.equals("SUNK")) return text;
        throw new ProtocolException("neplatný výsledek střely");
    }

    /** Prezdivka jednoho z hracu teto hry. */
    private String player(String text) {
        if (text.equals(nick) || text.equals(GameSession.getOppNick())) return text;
        throw new ProtocolException("neznámý hráč");
    }

    // ACK ROOMS <pocet> [id:nazev:hracu/2 ...]
    private static List<RoomItem> parseRooms(String[] t) {
        if (t.length < 3) throw new ProtocolException("špatný počet parametrů");
        int count = parseInt(t[2], 0, 1000);
        expect(t, 3 + count);

        List<RoomItem> rooms = new ArrayList<>();
        for (int i = 3; i < t.length; i++) {
            String[] parts = t[i].split(":", -1);
            if (parts.length != 3 || !NICK.matcher(parts[1]).matches() || !parts[2].matches("[12]/2")) {
                throw new ProtocolException("neplatná místnost");
            }
            rooms.add(new RoomItem(parseInt(parts[0], 1, Integer.MAX_VALUE), parts[1], parts[2]));
        }
        return rooms;
    }

    /** Text pro log: jen tisknutelne znaky, zkraceny. */
    private static String printable(String text) {
        String clean = text.replaceAll("[^\\x20-\\x7E]", "?");
        return clean.length() > 200 ? clean.substring(0, 200) + "..." : clean;
    }
}

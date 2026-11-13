package cz.zcu.kiv.elexa.ships.network;

import cz.zcu.kiv.elexa.ships.model.GameSession;
import cz.zcu.kiv.elexa.ships.network.listener.AuthListener;
import cz.zcu.kiv.elexa.ships.network.listener.GameListener;
import cz.zcu.kiv.elexa.ships.network.listener.LobbyListener;
import cz.zcu.kiv.elexa.ships.network.listener.SEListener;
import javafx.application.Platform;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class NetworkManager {
    private static NetworkManager instance;

    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private ScheduledExecutorService heartbeat;
    private Thread listeningThread;

    private String lastHost = "127.0.0.1";
    private int lastPort = 8765;

    private AtomicBoolean manualDiscon = new AtomicBoolean(false);
    private AtomicBoolean reconnecting = new AtomicBoolean(false);

    private final List<SEListener> listeners = new CopyOnWriteArrayList<>();

    private NetworkManager() {
    }

    public static NetworkManager getInstance() {
        if (instance == null) instance = new NetworkManager();
        return instance;
    }

    public void addListener(SEListener listener) {
        listeners.add(listener);
    }

    public void removeListener(SEListener listener) {
        listeners.remove(listener);
    }

    public void connect(String host, int port) throws IOException {
        this.lastHost = host;
        this.lastPort = port;
        this.manualDiscon.set(false);
        this.reconnecting.set(false);

        openSocketAndStreams();
        startListening();
        startHeartbeat();
    }

    private void openSocketAndStreams() throws IOException {
        closeResources();
        socket = new Socket();
        socket.connect(new InetSocketAddress(lastHost, lastPort), 3000);
        socket.setSoTimeout(5000);

        in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), false);
    }

    private void startHeartbeat() {
        stopHeartbeat();
        heartbeat = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Heartbeat-Thread");
            t.setDaemon(true);
            return t;
        });

        heartbeat.scheduleAtFixedRate(() -> {
            if (socket != null && socket.isConnected() && !socket.isClosed() && !reconnecting.get()) {
                sendCommand("CMD PING");
            }
        }, 3, 3, TimeUnit.SECONDS);
    }

    private void stopHeartbeat() {
        if (heartbeat != null && !heartbeat.isShutdown()) {
            heartbeat.shutdownNow();
        }
    }

    public void disconnect() {
        manualDiscon.set(true);
        reconnecting.set(false);
        stopHeartbeat();
        closeResources();
    }

    public synchronized void sendCommand(String cmd) {
        if (out != null && socket != null && !socket.isClosed()) {
            if (!cmd.equals("CMD PING")) {
                System.out.println("[SEND] " + cmd);
            }
            out.print(cmd + "\r\n");
            out.flush();
        }
    }

    private void startListening() {
        Thread listenerThread = new Thread(() -> {
            try {
                String line;
                while ((line = in.readLine()) != null) {
                    final String cleanLine = line.replace("\r", "");
                    if (!cleanLine.isEmpty()) {
                        if (!cleanLine.equals("ACK PONG")) {
                            System.out.println("[NET] Received: " + cleanLine);
                        }
                        Platform.runLater(() -> processMessage(cleanLine));
                    }
                }
            } catch (IOException e) {
                System.out.println("[NET] Connection lost: " + e.getMessage());
            } finally {
                stopHeartbeat();
                closeResources();
                handleConnectionLost();
            }
        }, "Net-Listener-Thread");

        listenerThread.setDaemon(true); // vlakno skonci spolu s aplikaci
        listenerThread.start();
    }

    private void closeResources() {
        try {
            if (socket != null && !socket.isClosed()) socket.close();
        } catch (IOException ignored) {
        }
    }

    private void handleConnectionLost() {
        if (manualDiscon.get()) return;

        if (GameSession.getInGame() && GameSession.getMyNick() != null) {
            triggerReconnect();
        } else {
            Platform.runLater(() -> {
                for (SEListener l : listeners) l.onDisconnected();
            });
        }
    }

    private void triggerReconnect() {
        if (!reconnecting.compareAndSet(false, true)) return;

        Thread reconnectThread = new Thread(() -> {
            int maxAttempts = 25;
            for (int attempt = 1; attempt <= maxAttempts; attempt++) {
                if (manualDiscon.get() || !GameSession.getInGame()) break;

                final int curAttempt = attempt;
                Platform.runLater(() -> {
                    for (SEListener l : listeners) l.onReconnecting(curAttempt);
                });

                try {
                    Thread.sleep(2000);
                    openSocketAndStreams();

                    // pripojeno
                    startListening();
                    stopHeartbeat();
                    return;
                } catch (Exception e) {
                    System.out.println("[NET] Reconnection attempt " + attempt + " failed: " + e.getMessage());
                }
            }

            reconnecting.set(false);
            GameSession.setInGame(false);
            Platform.runLater(() -> {
                for (SEListener l : listeners) {
                    if (l instanceof GameListener game) game.onReconFailed();
                    else l.onDisconnected();
                }
            });
        }, "Auto-Reconnect-Thread");

        reconnectThread.setDaemon(true);
        reconnectThread.start();
    }

    private void processMessage(String line) {
        if (line.equals("CMD ACK CONNECTION")) {
            if (reconnecting.get() && GameSession.getInGame() && GameSession.getMyNick() != null) {
                sendCommand("CMD RECONNECT " + GameSession.getMyNick());
            } else {
                for (SEListener l : listeners) {
                    if (l instanceof AuthListener auth) auth.onConnected();
                }
            }
            return;
        }

        String[] tokens = line.split(" ");
        if (tokens.length == 0) return;

        switch (tokens[0]) {
            case "ACK" -> handleAck(tokens);
            case "EVT" -> handleEvt(tokens);
            case "ERR" -> {
                if (tokens[1].equals("NO_SESSION") && reconnecting.get()) {
                    reconnecting.set(false);
                    GameSession.setInGame(false);
                    for (SEListener l : listeners) {
                        if (l instanceof GameListener game) game.onReconFailed();
                    }
                } else {
                    for (SEListener l : listeners) l.onError(tokens[1]);
                }
            }
        }
    }

    private void handleAck(String[] tokens) {
        switch (tokens[1]) {
            case "PONG" -> {
                // ACK PONG
            }
            case "LOGIN" -> {
                // ACK LOGIn <nick>
                if (tokens.length >= 3) {
                    for (SEListener l : listeners) {
                        if (l instanceof AuthListener auth) auth.onLoginSucess(tokens[2]);
                    }
                }
            }
            case "RECONNECT" -> {
                // ACK RECONNECT
                for (SEListener l : listeners) {
                    if (l instanceof AuthListener auth) auth.onReconnectSuccess();
                }
            }
            case "ROOMS" -> {
                // ACK ROOMS <count> [id:name:players/max]
                int count = tokens.length > 3 ? tokens.length - 3 : 0;
                String[] roomsData = new String[count];
                if (count > 0) System.arraycopy(tokens, 3, roomsData, 0, count);
                for (SEListener l : listeners) {
                    if (l instanceof LobbyListener room) room.onRoomListUpdate(roomsData);
                }
            }
            case "ROOM_JOINED" -> {
                // ACK ROOM_JOINED <roomId>
                if (tokens.length >= 3) {
                    int roomId = Integer.parseInt(tokens[2]);
                    for (SEListener l : listeners) {
                        if (l instanceof LobbyListener room) room.onRoomJoined(roomId);
                    }
                }
            }
            case "LEFT" -> {
                // ACK LEFT
                for (SEListener l : listeners) {
                    if (l instanceof LobbyListener room) room.onRoomLeft();
                }
            }
            case "LOGOUT" -> {
                // ACK LOGOUT
                for (SEListener l : listeners) {
                    if (l instanceof LobbyListener room) room.onLogoutSuccess();
                }
            }
            case "SHIPS_OK" -> {
                // ACK SHIPS_OK
                for (SEListener l : listeners) {
                    if (l instanceof GameListener game) game.onShipsPlacedOk();
                }
            }
            case "FIRE_RES" -> {
                // ACK FIRE_RES <x> <y> <HIT|MISS|SUNK>
                if (tokens.length >= 5) {
                    int x = Integer.parseInt(tokens[2]);
                    int y = Integer.parseInt(tokens[3]);
                    String result = tokens[4];
                    for (SEListener l : listeners) {
                        if (l instanceof GameListener game) game.onMyFireResult(x, y, result);
                    }
                }
            }
        }
    }

    private void handleEvt(String[] tokens) {
        switch (tokens[1]) {
            case "GAME_START" -> {
                // EVT GAME_START <oppNick>
                if (tokens.length >= 3) {
                    for (SEListener l : listeners) {
                        if (l instanceof LobbyListener room) room.onGameStart(tokens[2]);
                    }
                }
            }
            case "TURN" -> {
                if (tokens.length >= 3) {
                    for (SEListener l : listeners) {
                        if (l instanceof GameListener game) game.onTurnChanged(tokens[2]);
                    }
                }
            }
            case "OPP_FIRED" -> {
                // EVT OPP_FIRED <x> <y> <HIT|MISS|SUNK>
                if (tokens.length >= 5) {
                    int x = Integer.parseInt(tokens[2]);
                    int y = Integer.parseInt(tokens[3]);
                    String result = tokens[4];
                    for (SEListener l : listeners) {
                        if (l instanceof GameListener game) game.onOpponentFired(x, y, result);
                    }
                }
            }
            case "GAME_OVER" -> {
                // EVT GAME_OVER <winnerNick>
                if (tokens.length >= 3) {
                    for (SEListener l : listeners) {
                        if (l instanceof GameListener game) game.onGameOver(tokens[2]);
                    }
                }
            }
            case "OPP_DISCONNECTED" -> {
                for (SEListener l : listeners) {
                    if (l instanceof GameListener game) game.onOpponentDisconnected();
                }
            }
            case "OPP_RECONNECTED" -> {
                for (SEListener l : listeners) {
                    if (l instanceof GameListener game) game.onOpponentReconnected();
                }
            }
            case "SYNC_STATE" -> {
                // EVT SYNC_STATE <activePlayer> <myBoard> <oppBoard>
                if (tokens.length >= 5) {
                    for (SEListener l : listeners) {
                        if (l instanceof GameListener game) game.onSyncState(tokens[2], tokens[3], tokens[4]);
                    }
                }
            }
            case "GAME_ABORTED" -> {
                for (SEListener l : listeners) {
                    if (l instanceof GameListener game) game.onGameAborted();
                }
            }
        }
    }
}

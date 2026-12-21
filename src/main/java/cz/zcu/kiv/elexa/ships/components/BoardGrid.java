package cz.zcu.kiv.elexa.ships.components;

import cz.zcu.kiv.elexa.ships.model.FleetSetupModel;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.function.BiConsumer;

public class BoardGrid extends GridPane {

    public enum CellState {
        WATER("#e8f4f8", "#b8d8e8"),   // voda
        SHIP("#607d8b", "#455a64"),    // lod
        MISS("#b0bec5", "#90a4ae"),    // miss
        HIT("#ff9800", "#e65100"),     // hit
        SUNK("#d32f2f", "#b71c1c");    // sunk

        final String bgColor;
        final String borderColor;

        CellState(String bgColor, String borderColor) {
            this.bgColor = bgColor;
            this.borderColor = borderColor;
        }
    }

    private static final int SIZE = 10;
    private static final int CELL_PIXEL_SIZE = 34;

    private final Cell[][] cells = new Cell[SIZE][SIZE];
    private final List<Cell> currentHover = new ArrayList<>();

    private FleetSetupModel setupModel = null;
    private Runnable onSetupChanged = null;

    private BiConsumer<Integer, Integer> onTargetShoot = null;
    private boolean actionEnabled = false;

    public BoardGrid() {
        setHgap(1);
        setVgap(1);
        setAlignment(Pos.CENTER);

        // horni popisky
        for (int x = 0; x < SIZE; x++) {
            Label col = new Label(String.valueOf(x));
            col.setStyle("-fx-font-weight: bold; -fx-text-fill: #333;");
            StackPane header = new StackPane(col);
            header.setPrefSize(CELL_PIXEL_SIZE, 22);
            add(header, x + 1, 0);
        }

        // leve popisky
        for (int y = 0; y < SIZE; y++) {
            Label row = new Label(String.valueOf(y));
            row.setStyle("-fx-font-weight: bold; -fx-text-fill: #333;");
            StackPane header = new StackPane(row);
            header.setPrefSize(22, CELL_PIXEL_SIZE);
            add(header, 0, y + 1);
        }

        // bunky
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                Cell cell = new Cell(x, y);
                cells[y][x] = cell;
                add(cell, x + 1, y + 1);
            }
        }
    }

    // ---- Mode 1 - Setup ----
    public void enableSetupMode(FleetSetupModel model, Runnable onSetupChanged) {
        this.setupModel = model;
        this.onSetupChanged = onSetupChanged;
        this.onTargetShoot = null;
        this.actionEnabled = true;
        refreshFromSetupModel();
    }

    public void disableSetupMode() {
        clearHoverPreview();
        this.setupModel = null;
        this.actionEnabled = false;
    }

    public void refreshFromSetupModel() {
        if (setupModel == null) return;
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                cells[y][x].setState(setupModel.isOccupied(x, y) ? CellState.SHIP : CellState.WATER);
            }
        }
    }

    // ---- Mode 2 - Battle ----
    public void enableBattleMode(BiConsumer<Integer, Integer> onShoot) {
        this.setupModel = null;
        this.onTargetShoot = onShoot;
        this.actionEnabled = true;
    }

    public void setActionEnabled(boolean enabled) {
        this.actionEnabled = enabled;
        if (!enabled) clearHoverPreview();
    }

    // ---- Update cells ----
    public void updateCell(int x, int y, CellState newState) {
        if (x >= 0 && x < SIZE && y >= 0 && y < SIZE) {
            cells[y][x].setState(newState);
        }
    }

    public CellState getCellState(int x, int y) {
        return cells[y][x].getState();
    }

    // ---- Obnova celeho pole (EVT SYNC_STATE) ----
    public void loadFromSync(String board) {
        if (board == null || board.length() < 100) return;
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                char c = board.charAt(y * 10 + x);
                if (c >= '0' && c <= '9') {
                    cells[y][x].setState(CellState.SHIP);
                } else if (c == 'X') {
                    cells[y][x].setState(CellState.HIT);
                } else if (c == 'O') {
                    cells[y][x].setState(CellState.MISS);
                } else {
                    cells[y][x].setState(CellState.WATER);
                }
            }
        }
        upgradeSunkShips();
    }

    private void upgradeSunkShips() {
        boolean[][] visited = new boolean[SIZE][SIZE];
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (cells[y][x].getState() == CellState.HIT && !visited[y][x]) {
                    List<int[]> group = new ArrayList<>();
                    java.util.Queue<int[]> q = new java.util.ArrayDeque<>();
                    q.add(new int[]{x, y});
                    visited[y][x] = true;
                    boolean touchesWaterOrAliveShip = false;

                    while (!q.isEmpty()) {
                        int[] curr = q.poll();
                        group.add(curr);
                        for (int[] d : dirs) {
                            int nx = curr[0] + d[0];
                            int ny = curr[1] + d[1];
                            if (nx >= 0 && nx < SIZE && ny >= 0 && ny < SIZE) {
                                CellState st = cells[ny][nx].getState();
                                if (st == CellState.HIT && !visited[ny][nx]) {
                                    visited[ny][nx] = true;
                                    q.add(new int[]{nx, ny});
                                } else if (st == CellState.WATER || st == CellState.SHIP) {
                                    touchesWaterOrAliveShip = true;
                                }
                            }
                        }
                    }
                    if (!touchesWaterOrAliveShip) {
                        for (int[] coord : group) {
                            cells[coord[1]][coord[0]].setState(CellState.SUNK);
                        }
                    }
                }
            }
        }
    }

    // prebarvit na SUNK
    public void markSunkShip(int hitX, int hitY) {
        if (hitX < 0 || hitX >= SIZE || hitY < 0 || hitY >= SIZE) return;

        List<int[]> shipCoords = new ArrayList<>();
        boolean[][] visited = new boolean[SIZE][SIZE];

        // najit clanky potopene lodi
        Queue<int[]> queue = new ArrayDeque<>();
        queue.add(new int[]{hitX, hitY});
        visited[hitY][hitX] = true;

        int[][] directions = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

        while (!queue.isEmpty()) {
            int[] current = queue.poll();
            int cx = current[0];
            int cy = current[1];
            shipCoords.add(current);

            for (int[] dir : directions) {
                int nx = cx + dir[0];
                int ny = cy + dir[1];
                if (nx >= 0 && nx < SIZE && ny >= 0 && ny < SIZE && !visited[ny][nx]) {
                    CellState state = cells[ny][nx].getState();
                    if (state == CellState.HIT || state == CellState.SUNK) {
                        visited[ny][nx] = true;
                        queue.add(new int[]{nx, ny});
                    }
                }
            }
        }

        // prebarvit clanky na SUNK
        for (int[] coord : shipCoords) {
            cells[coord[1]][coord[0]].setState(CellState.SUNK);
        }

        // okolni pole odhalit
        for (int[] coord : shipCoords) {
            int cx = coord[0];
            int cy = coord[1];
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int nx = cx + dx;
                    int ny = cy + dy;
                    if (nx >= 0 && nx < SIZE && ny >= 0 && ny < SIZE) {
                        if (cells[ny][nx].getState() == CellState.WATER) {
                            cells[ny][nx].setState(CellState.MISS);
                        }
                    }
                }
            }
        }
    }

    // ---- Hover preview ----
    private void showSetupPreview(int startX, int startY) {
        clearHoverPreview();
        if (setupModel == null || !actionEnabled) return;

        Integer len = setupModel.getSelShipLength();
        if (len == null) return;

        char orient = setupModel.getOri();
        boolean valid = setupModel.canBePlaced(startX, startY, len, orient);

        for (int i = 0; i < len; i++) {
            int cx = (orient == 'H') ? startX + i : startX;
            int cy = (orient == 'V') ? startY + i : startY;

            if (cx >= 0 && cx < SIZE && cy >= 0 && cy < SIZE) {
                Cell cell = cells[cy][cx];
                cell.applyHover(valid);
                currentHover.add(cell);
            }
        }
    }

    private void clearHoverPreview() {
        for (Cell c : currentHover) c.clearHover();
        currentHover.clear();
    }

    public class Cell extends StackPane {
        private final int x;
        private final int y;
        private CellState state = CellState.WATER;
        private final Label label = new Label();

        public Cell(int x, int y) {
            this.x = x;
            this.y = y;
            setPrefSize(CELL_PIXEL_SIZE, CELL_PIXEL_SIZE);
            label.setStyle("-fx-font-weight: bold; -fx-font-size: 15px;");
            getChildren().add(label);
            applyBaseStyle();

            // ghost preview na hoveru
            setOnMouseEntered(e -> {
                if (!actionEnabled) return;
                if (setupModel != null) showSetupPreview(x, y);
                else if (onTargetShoot != null && state == CellState.WATER) {
                    setStyle("-fx-background-color: #bbdefb; -fx-border-color: #1976d2; -fx-border-width: 1.5; -fx-cursor: hand;");
                }
            });

            // opusteni hoveru
            setOnMouseExited(e -> {
                if (setupModel != null) clearHoverPreview();
                else applyBaseStyle();
            });

            // kliknuti
            setOnMouseClicked(e -> {
                if (!actionEnabled) return;

                // A) jsme v setup modu
                if (setupModel != null) {
                    if (e.getButton() == MouseButton.SECONDARY) {
                        // RMB - rotate
                        setupModel.toggleOri();
                        showSetupPreview(x, y);
                        if (onSetupChanged != null) onSetupChanged.run();
                    } else if (e.getButton() == MouseButton.PRIMARY) {
                        // LMB - polozit lod
                        if (setupModel.getSelShipLength() != null && setupModel.place(x, y)) {
                            clearHoverPreview();
                            refreshFromSetupModel();
                            showSetupPreview(x, y);
                            if (onSetupChanged != null) onSetupChanged.run();
                        } else if (setupModel.isOccupied(x, y)) {
                            if (setupModel.remove(x, y)) {
                                clearHoverPreview();
                                refreshFromSetupModel();
                                showSetupPreview(x, y);
                                if (onSetupChanged != null) onSetupChanged.run();
                            }
                        }
                    }
                }
                // B) battle mode
                else if (onTargetShoot != null && e.getButton() == MouseButton.PRIMARY) {
                    if (state == CellState.WATER) onTargetShoot.accept(x, y);
                }
            });
        }

        public void setState(CellState newState) {
            this.state = newState;
            switch (newState) {
                case WATER, SHIP -> label.setText("");
                case MISS -> {
                    label.setText("•");
                    label.setStyle("-fx-text-fill: #37474f; -fx-font-size: 18px;");
                }
                case HIT -> {
                    label.setText("✕");
                    label.setStyle("-fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 16px;");
                }
                case SUNK -> {
                    label.setText("X");
                    label.setStyle("-fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 16px;");
                }
            }
            applyBaseStyle();
        }

        public CellState getState() {
            return state;
        }

        public void applyHover(boolean valid) {
            String color = valid ? "#81c784" : "#e57373";
            String border = valid ? "#2e7d32" : "#c62828";
            setStyle("-fx-background-color: " + color + "; -fx-border-color: " + border + "; -fx-border-width: 1.5; -fx-cursor: hand;");
        }

        public void clearHover() {
            applyBaseStyle();
        }

        private void applyBaseStyle() {
            setStyle("-fx-background-color: " + state.bgColor + "; -fx-border-color: " + state.borderColor + "; -fx-border-width: 0.5;");
        }
    }
}

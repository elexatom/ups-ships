package cz.zcu.kiv.elexa.ships.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

public class FleetSetupModel {

    public record PlacedShip(int x, int y, int length, char ori) {
        public boolean occupies(int targetX, int targetY) {
            for (int i = 0; i < length; i++) {
                int cx = (ori == 'H') ? x + i : x;
                int cy = (ori == 'V') ? y + i : y;
                if (cx == targetX && cy == targetY) return true;
            }
            return false;
        }
    }

    private final List<Integer> toBePlacedShips = new ArrayList<>();
    private final List<PlacedShip> placedShips = new ArrayList<>();
    private final boolean[][] occupiedCells = new boolean[10][10];

    private Integer selShipLength = null;
    private char selShipOri = 'H';

    public FleetSetupModel() {
        reset();
    }

    public void reset() {
        toBePlacedShips.clear();
        placedShips.clear();
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < 10; x++) {
                occupiedCells[y][x] = false;
            }
        }

        // max 10 lodí (1-5)
        Collections.addAll(toBePlacedShips, 4, 3, 3, 2, 2, 2, 2, 1, 1);
        selNextToBP();
    }

    public void selShipFromDock(Integer length) {
        if (toBePlacedShips.contains(length)) {
            this.selShipLength = length;
        }
    }

    public void toggleOri() {
        selShipOri = (selShipOri == 'H') ? 'V' : 'H';
    }

    public char getOri() {
        return selShipOri;
    }

    public Integer getSelShipLength() {
        return selShipLength;
    }

    public List<Integer> getToBePlacedShips() {
        return toBePlacedShips;
    }

    public List<PlacedShip> getPlacedShips() {
        return placedShips;
    }

    public boolean isAllPlaced() {
        return toBePlacedShips.isEmpty();
    }

    public boolean isOccupied(int x, int y) {
        return occupiedCells[y][x];
    }

    public boolean canBePlaced(int x, int y, int len, char ori) {
        if (len < 1 || len > 5) return false;

        for (int i = 0; i < len; i++) {
            int cx = (ori == 'H') ? x + i : x;
            int cy = (ori == 'V') ? y + i : y;

            if (cx < 0 || cx >= 10 || cy < 0 || cy >= 10) return false; // OOB

            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int nx = cx + dx;
                    int ny = cy + dy;
                    if (nx >= 0 && nx < 10 && ny >= 0 && ny < 10) {
                        if (occupiedCells[ny][nx]) return false; // adjacent occupied
                    }
                }
            }
        }
        return true;
    }

    public boolean place(int x, int y) {
        if (selShipLength == null) return false;
        if (!canBePlaced(x, y, selShipLength, selShipOri)) return false;

        PlacedShip newShip = new PlacedShip(x, y, selShipLength, selShipOri);
        placedShips.add(newShip);

        for (int i = 0; i < selShipLength; i++) {
            int cx = (selShipOri == 'H') ? x + i : x;
            int cy = (selShipOri == 'V') ? y + i : y;
            occupiedCells[cy][cx] = true;
        }

        toBePlacedShips.remove(selShipLength);
        selNextToBP();
        return true;
    }

    public boolean remove(int x, int y) {
        PlacedShip toRemove = null;
        for (PlacedShip ship : placedShips) {
            if (ship.occupies(x, y)) {
                toRemove = ship;
                break;
            }
        }
        if (toRemove == null) return false;

        placedShips.remove(toRemove);
        for (int i = 0; i < toRemove.length(); i++) {
            int cx = (toRemove.ori() == 'H') ? toRemove.x() + i : toRemove.x();
            int cy = (toRemove.ori() == 'V') ? toRemove.y() + i : toRemove.y();
            occupiedCells[cy][cx] = false;
        }

        toBePlacedShips.add(toRemove.length());
        selNextToBP();
        return true;
    }

    public String toProtocol() {
        return placedShips.stream()
                .map(s -> s.x() + "," + s.y() + "," + s.length() + "," + s.ori())
                .collect(Collectors.joining(";"));
    }

    private void selNextToBP() {
        selShipLength = toBePlacedShips.isEmpty() ? null : toBePlacedShips.get(0);
    }

}

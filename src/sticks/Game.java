package sticks;

/**
 * Игра "Палочки" (Dots & Boxes) для прямоугольного поля width x height.
 * width, height — количество КВАДРАТОВ (клеток), а не точек.
 *
 * Горизонтальные рёбра: (height + 1) x width
 * Вертикальные рёбра:   height x (width + 1)
 *
 * Индексация:
 *  - горизонтальные: row in [0..height], col in [0..width-1]
 *  - вертикальные:   row in [0..height-1], col in [0..width]
 *
 * Квадраты (клетки): owners[height][width], -1 если не занято, иначе 0 или 1 — игрок.
 */
public class Game {

    private final int width;   // кол-во клеток по горизонтали
    private final int height;  // кол-во клеток по вертикали

    private final boolean[][] hEdges; // горизонтальные отрезки
    private final boolean[][] vEdges; // вертикальные отрезки
    private final int[][] owners;     // чей квадрат (-1, 0, 1)

    private final int[] scores = new int[2]; // очки игроков
    private int currentPlayer;               // 0 или 1

    private final int totalEdges;
    private int drawnEdges = 0;

    public Game(int width, int height) {
        this.width = width;
        this.height = height;

        this.hEdges = new boolean[height + 1][width];
        this.vEdges = new boolean[height][width + 1];
        this.owners = new int[height][width];

        for (int r = 0; r < height; r++) {
            for (int c = 0; c < width; c++) {
                owners[r][c] = -1;
            }
        }

        this.currentPlayer = 0; // начинает игрок 0

        int horiz = (height + 1) * width;
        int vert = height * (width + 1);
        this.totalEdges = horiz + vert;
    }

    public int getCurrentPlayer() {
        return currentPlayer;
    }

    public int getScore(int player) {
        return scores[player];
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public int getDrawnEdges() {
        return drawnEdges;
    }

    public int getTotalEdges() {
        return totalEdges;
    }

    /**
     * Проверка: можно ли провести линию.
     * @param horizontal true — горизонтальная, false — вертикальная
     * @param row индекс строки (см. комментарий в начале)
     * @param col индекс столбца
     */
    public boolean isLineFree(boolean horizontal, int row, int col) {
        if (horizontal) {
            if (row < 0 || row > height || col < 0 || col >= width) {
                return false;
            }
            return !hEdges[row][col];
        } else {
            if (row < 0 || row >= height || col < 0 || col > width) {
                return false;
            }
            return !vEdges[row][col];
        }
    }

    /**
     * Применить ход.
     *
     * @param horizontal true — горизонтальная линия, false — вертикальная
     * @param row        индекс строки
     * @param col        индекс столбца
     * @return число ЗАХВАЧЕННЫХ квадратиков этим ходом (0, 1 или 2)
     *         (сервер по этому числу решает, меняется ли ходящий игрок)
     */
    public int applyMove(boolean horizontal, int row, int col) {
        if (!isLineFree(horizontal, row, col)) {
            throw new IllegalArgumentException("Линия уже занята или координаты некорректны");
        }

        if (horizontal) {
            hEdges[row][col] = true;
        } else {
            vEdges[row][col] = true;
        }
        drawnEdges++;

        int completed = 0;

        if (horizontal) {
            // Квадрат сверху (row > 0)
            if (row > 0) {
                if (isSquareCompleted(row - 1, col) && owners[row - 1][col] == -1) {
                    owners[row - 1][col] = currentPlayer;
                    scores[currentPlayer]++;
                    completed++;
                }
            }
            // Квадрат снизу (row < height)
            if (row < height) {
                if (isSquareCompleted(row, col) && owners[row][col] == -1) {
                    owners[row][col] = currentPlayer;
                    scores[currentPlayer]++;
                    completed++;
                }
            }
        } else {
            // Квадрат слева (col > 0)
            if (col > 0) {
                if (isSquareCompleted(row, col - 1) && owners[row][col - 1] == -1) {
                    owners[row][col - 1] = currentPlayer;
                    scores[currentPlayer]++;
                    completed++;
                }
            }
            // Квадрат справа (col < width)
            if (col < width) {
                if (isSquareCompleted(row, col) && owners[row][col] == -1) {
                    owners[row][col] = currentPlayer;
                    scores[currentPlayer]++;
                    completed++;
                }
            }
        }

        // Если не захватили ни одного квадрата — ход переходит сопернику,
        // иначе игрок ходит ещё раз.
        if (completed == 0) {
            currentPlayer = 1 - currentPlayer;
        }

        return completed;
    }

    /**
     * Проверка, что клетка (r, c) окружена со всех сторон.
     */
    private boolean isSquareCompleted(int r, int c) {
        // верхняя горизонталь (r) - hEdges[r][c]
        // нижняя горизонталь (r+1) - hEdges[r+1][c]
        // левая вертикаль (c) - vEdges[r][c]
        // правая вертикаль (c+1) - vEdges[r][c+1]
        return hEdges[r][c]
                && hEdges[r + 1][c]
                && vEdges[r][c]
                && vEdges[r][c + 1];
    }

    /**
     * Игра закончена, когда все возможные линии проведены.
     */
    public boolean isGameOver() {
        return drawnEdges == totalEdges;
    }

    /**
     * @return 0 или 1 — победитель; -1 — ничья.
     */
    public int getWinner() {
        if (scores[0] > scores[1]) return 0;
        if (scores[1] > scores[0]) return 1;
        return -1; // ничья
    }
}

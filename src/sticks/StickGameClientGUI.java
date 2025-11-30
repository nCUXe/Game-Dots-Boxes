package sticks;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.*;
import java.net.Socket;

/**
 * Графический клиент для игры "Палочки".
 * Работает через протокол:
 * ASSIGN, ASK_SIZE, WAIT_SIZE, SIZE (от клиента), START, SCORES, YOUR_TURN, OPPONENT_TURN, LINE, INVALID, GAME_OVER.
 */
public class StickGameClientGUI extends JFrame {

    // --- сетевые вещи ---
    private static final String HOST = "localhost";
    private static final int PORT = 5000;

    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;

    // --- состояние игры на клиенте ---
    private int width = 0;   // кол-во клеток по горизонтали
    private int height = 0;  // кол-во клеток по вертикали

    private boolean[][] hLines; // (height+1) x width
    private boolean[][] vLines; // height x (width+1)

    private int[] scores = new int[]{0, 0};

    private int myPlayer = -1;   // 0 или 1
    private boolean myTurn = false;

    // --- интерфейс ---
    private BoardPanel boardPanel;
    private JLabel statusLabel;
    private JLabel scoreLabel;

    public StickGameClientGUI() {
        super("Палочки — клиент");
        initUI();
        connectToServer();
        startListenerThread();
    }

    private void initUI() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout());

        boardPanel = new BoardPanel();
        add(boardPanel, BorderLayout.CENTER);

        JPanel bottomPanel = new JPanel(new BorderLayout());
        statusLabel = new JLabel("Подключение к серверу...");
        scoreLabel = new JLabel("Счёт: 0 : 0");
        bottomPanel.add(statusLabel, BorderLayout.CENTER);
        bottomPanel.add(scoreLabel, BorderLayout.EAST);

        add(bottomPanel, BorderLayout.SOUTH);

        setSize(800, 800);
        setLocationRelativeTo(null);
        setVisible(true);
    }

    private void connectToServer() {
        try {
            socket = new Socket(HOST, PORT);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out = new PrintWriter(socket.getOutputStream(), true);
            statusLabel.setText("Подключено к " + HOST + ":" + PORT + ", ожидаем данные от сервера...");
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this,
                    "Не удалось подключиться к серверу: " + e.getMessage(),
                    "Ошибка",
                    JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }
    }

    private void startListenerThread() {
        Thread t = new Thread(() -> {
            try {
                String line;
                while ((line = in.readLine()) != null) {
                    final String msg = line.trim();
                    if (msg.isEmpty()) continue;
                    SwingUtilities.invokeLater(() -> handleServerMessage(msg));
                }
            } catch (IOException e) {
                SwingUtilities.invokeLater(() ->
                        statusLabel.setText("Соединение с сервером потеряно.")
                );
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private void handleServerMessage(String line) {
        String[] parts = line.split("\\s+");
        String cmd = parts[0];

        switch (cmd) {
            case "ASSIGN":
                if (parts.length >= 3 && "PLAYER".equals(parts[1])) {
                    int num = Integer.parseInt(parts[2]) - 1; // 1/2 -> 0/1
                    myPlayer = num;
                    statusLabel.setText("Вы — игрок " + (myPlayer + 1));
                }
                break;

            case "ASK_SIZE":
                // Это увидит только первый игрок
                if (myPlayer == 0) {
                    chooseAndSendBoardSize();
                }
                break;

            case "WAIT_SIZE":
                statusLabel.setText("Ожидаем, пока игрок 1 выберет размер поля...");
                break;

            case "START":
                // START width height
                if (parts.length >= 3) {
                    width = Integer.parseInt(parts[1]);
                    height = Integer.parseInt(parts[2]);
                    initBoardState();
                    statusLabel.setText("Игра началась. Поле " + width + "x" + height + " клеток.");
                    boardPanel.repaint();
                } else {
                    statusLabel.setText("Получена команда START без размеров.");
                }
                break;

            case "SCORES":
                if (parts.length >= 3) {
                    scores[0] = Integer.parseInt(parts[1]);
                    scores[1] = Integer.parseInt(parts[2]);
                    scoreLabel.setText("Счёт: " + scores[0] + " : " + scores[1]);
                }
                break;

            case "YOUR_TURN":
                myTurn = true;
                statusLabel.setText("Ваш ход! Кликните по линии.");
                break;

            case "OPPONENT_TURN":
                myTurn = false;
                statusLabel.setText("Ход соперника...");
                break;

            case "LINE":
                // LINE H row col PLAYER X
                if (parts.length >= 6) {
                    String d = parts[1];
                    int r = Integer.parseInt(parts[2]);
                    int c = Integer.parseInt(parts[3]);
                    applyLineLocally(d, r, c);
                    boardPanel.repaint();
                }
                break;

            case "INVALID":
                statusLabel.setText("Неверный ход! Линия занята или вне поля. Попробуйте ещё раз.");
                break;

            case "GAME_OVER":
                handleGameOver(parts);
                break;

            default:
                System.out.println("SERVER: " + line);
                break;
        }
    }

    /**
     * Окошко выбора размера поля (для игрока 1).
     */
    private void chooseAndSendBoardSize() {
        int w = 0;
        int h = 0;
        boolean ok = false;

        while (!ok) {
            String wStr = JOptionPane.showInputDialog(this,
                    "Введите ширину поля (кол-во клеток по горизонтали):",
                    "6");
            if (wStr == null) {
                // Отменили — выходим
                statusLabel.setText("Размер поля не выбран. Завершение клиента.");
                try {
                    socket.close();
                } catch (IOException ignored) {}
                System.exit(0);
            }

            String hStr = JOptionPane.showInputDialog(this,
                    "Введите высоту поля (кол-во клеток по вертикали):",
                    "6");
            if (hStr == null) {
                statusLabel.setText("Размер поля не выбран. Завершение клиента.");
                try {
                    socket.close();
                } catch (IOException ignored) {}
                System.exit(0);
            }

            try {
                w = Integer.parseInt(wStr.trim());
                h = Integer.parseInt(hStr.trim());
                if (w <= 0 || h <= 0) {
                    JOptionPane.showMessageDialog(this,
                            "Размеры должны быть положительными целыми числами.",
                            "Ошибка",
                            JOptionPane.ERROR_MESSAGE);
                } else if (w > 15 || h > 15) {
                    JOptionPane.showMessageDialog(this,
                            "Для удобства ограничим размер поля максимум 15x15.",
                            "Слишком большое поле",
                            JOptionPane.WARNING_MESSAGE);
                } else {
                    ok = true;
                }
            } catch (NumberFormatException e) {
                JOptionPane.showMessageDialog(this,
                        "Введите целые числа.",
                        "Ошибка",
                        JOptionPane.ERROR_MESSAGE);
            }
        }

        out.println("SIZE " + w + " " + h);
        statusLabel.setText("Размер поля " + w + "x" + h + " отправлен на сервер. Ожидаем старт.");
    }

    private void handleGameOver(String[] parts) {
        String result = (parts.length >= 2) ? parts[1] : "";
        myTurn = false;
        String text;
        switch (result) {
            case "WIN":
                text = "Игра окончена: ВЫ ПОБЕДИЛИ!";
                break;
            case "LOSE":
                text = "Игра окончена: вы проиграли.";
                break;
            case "DRAW":
                text = "Игра окончена: ничья.";
                break;
            default:
                text = "Игра окончена.";
        }
        statusLabel.setText(text);
        JOptionPane.showMessageDialog(this,
                text + "\nСчёт: " + scores[0] + " : " + scores[1],
                "Игра окончена",
                JOptionPane.INFORMATION_MESSAGE);
    }

    private void initBoardState() {
        hLines = new boolean[height + 1][width];
        vLines = new boolean[height][width + 1];
    }

    private void applyLineLocally(String d, int row, int col) {
        if (hLines == null || vLines == null) return;

        if (d.equalsIgnoreCase("H")) {
            if (row >= 0 && row < hLines.length && col >= 0 && col < hLines[0].length) {
                hLines[row][col] = true;
            }
        } else if (d.equalsIgnoreCase("V")) {
            if (row >= 0 && row < vLines.length && col >= 0 && col < vLines[0].length) {
                vLines[row][col] = true;
            }
        }
    }

    private void sendMove(boolean horizontal, int row, int col) {
        if (!myTurn) {
            statusLabel.setText("Сейчас не ваш ход!");
            return;
        }
        String dir = horizontal ? "H" : "V";
        out.println("MOVE " + dir + " " + row + " " + col);
    }

    private class BoardPanel extends JPanel {
        private static final int PADDING = 50;
        private static final int CELL_SIZE = 60;
        private static final int DOT_SIZE = 6;

        public BoardPanel() {
            setBackground(Color.WHITE);

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (width <= 0 || height <= 0) return;
                    if (!myTurn) return;

                    int x = e.getX();
                    int y = e.getY();

                    EdgeSelection sel = pickEdgeFromClick(x, y);
                    if (sel != null) {
                        sendMove(sel.horizontal, sel.row, sel.col);
                    }
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (width <= 0 || height <= 0) {
                g.drawString("Ожидание начала игры...", 20, 20);
                return;
            }

            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int wDots = width + 1;
            int hDots = height + 1;

            // точки
            g2.setColor(Color.BLACK);
            for (int r = 0; r < hDots; r++) {
                for (int c = 0; c < wDots; c++) {
                    int cx = PADDING + c * CELL_SIZE;
                    int cy = PADDING + r * CELL_SIZE;
                    g2.fillOval(cx - DOT_SIZE / 2, cy - DOT_SIZE / 2, DOT_SIZE, DOT_SIZE);
                }
            }

            // горизонтальные
            if (hLines != null) {
                for (int r = 0; r < hLines.length; r++) {
                    for (int c = 0; c < hLines[0].length; c++) {
                        int x1 = PADDING + c * CELL_SIZE;
                        int y1 = PADDING + r * CELL_SIZE;
                        int x2 = PADDING + (c + 1) * CELL_SIZE;
                        int y2 = y1;

                        if (hLines[r][c]) {
                            g2.setStroke(new BasicStroke(3));
                            g2.setColor(Color.BLUE);
                        } else {
                            g2.setStroke(new BasicStroke(1));
                            g2.setColor(Color.LIGHT_GRAY);
                        }
                        g2.drawLine(x1, y1, x2, y2);
                    }
                }
            }

            // вертикальные
            if (vLines != null) {
                for (int r = 0; r < vLines.length; r++) {
                    for (int c = 0; c < vLines[0].length; c++) {
                        int x1 = PADDING + c * CELL_SIZE;
                        int y1 = PADDING + r * CELL_SIZE;
                        int x2 = x1;
                        int y2 = PADDING + (r + 1) * CELL_SIZE;

                        if (vLines[r][c]) {
                            g2.setStroke(new BasicStroke(3));
                            g2.setColor(Color.RED);
                        } else {
                            g2.setStroke(new BasicStroke(1));
                            g2.setColor(Color.LIGHT_GRAY);
                        }
                        g2.drawLine(x1, y1, x2, y2);
                    }
                }
            }
        }

        private EdgeSelection pickEdgeFromClick(int x, int y) {
            EdgeSelection best = null;
            double bestDist = Double.MAX_VALUE;

            // горизонтальные
            if (hLines != null) {
                for (int r = 0; r < hLines.length; r++) {
                    for (int c = 0; c < hLines[0].length; c++) {
                        int x1 = PADDING + c * CELL_SIZE;
                        int y1 = PADDING + r * CELL_SIZE;
                        int x2 = PADDING + (c + 1) * CELL_SIZE;
                        int y2 = y1;

                        double d = distanceToSegment(x, y, x1, y1, x2, y2);
                        if (d < bestDist) {
                            bestDist = d;
                            best = new EdgeSelection(true, r, c);
                        }
                    }
                }
            }

            // вертикальные
            if (vLines != null) {
                for (int r = 0; r < vLines.length; r++) {
                    for (int c = 0; c < vLines[0].length; c++) {
                        int x1 = PADDING + c * CELL_SIZE;
                        int y1 = PADDING + r * CELL_SIZE;
                        int x2 = x1;
                        int y2 = PADDING + (r + 1) * CELL_SIZE;

                        double d = distanceToSegment(x, y, x1, y1, x2, y2);
                        if (d < bestDist) {
                            bestDist = d;
                            best = new EdgeSelection(false, r, c);
                        }
                    }
                }
            }

            if (best != null && bestDist < 15.0) {
                return best;
            }
            return null;
        }

        private double distanceToSegment(int px, int py, int x1, int y1, int x2, int y2) {
            double dx = x2 - x1;
            double dy = y2 - y1;
            if (dx == 0 && dy == 0) {
                dx = px - x1;
                dy = py - y1;
                return Math.sqrt(dx * dx + dy * dy);
            }
            double t = ((px - x1) * dx + (py - y1) * dy) / (dx * dx + dy * dy);
            if (t < 0) {
                dx = px - x1;
                dy = py - y1;
            } else if (t > 1) {
                dx = px - x2;
                dy = py - y2;
            } else {
                double projX = x1 + t * dx;
                double projY = y1 + t * dy;
                dx = px - projX;
                dy = py - projY;
            }
            return Math.sqrt(dx * dx + dy * dy);
        }

        private class EdgeSelection {
            final boolean horizontal;
            final int row;
            final int col;

            EdgeSelection(boolean horizontal, int row, int col) {
                this.horizontal = horizontal;
                this.row = row;
                this.col = col;
            }
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(StickGameClientGUI::new);
    }
}

package sticks;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;

public class StickGameServer {

    private static final int PORT = 5000;

    public static void main(String[] args) {
        System.out.println("Сервер 'Палочки' запускается на порту " + PORT);

        try (ServerSocket serverSocket = new ServerSocket(PORT)) {
            System.out.println("Ожидаю подключения двух игроков...");

            Socket player1Socket = serverSocket.accept();
            System.out.println("Игрок 1 подключился: " + player1Socket.getInetAddress());

            Socket player2Socket = serverSocket.accept();
            System.out.println("Игрок 2 подключился: " + player2Socket.getInetAddress());

            PrintWriter out1 = new PrintWriter(player1Socket.getOutputStream(), true);
            BufferedReader in1 = new BufferedReader(new InputStreamReader(player1Socket.getInputStream()));

            PrintWriter out2 = new PrintWriter(player2Socket.getOutputStream(), true);
            BufferedReader in2 = new BufferedReader(new InputStreamReader(player2Socket.getInputStream()));

            // Назначаем игроков
            out1.println("ASSIGN PLAYER 1");
            out2.println("ASSIGN PLAYER 2");

            // Просим первого игрока выбрать размер поля
            out1.println("ASK_SIZE");
            out2.println("WAIT_SIZE");

            int width;
            int height;

            // Ждём от первого игрока команду SIZE w h
            String sizeLine = in1.readLine();
            if (sizeLine == null || !sizeLine.startsWith("SIZE")) {
                System.out.println("Не получен размер поля от игрока 1. Завершаем.");
                player1Socket.close();
                player2Socket.close();
                return;
            }

            String[] sizeParts = sizeLine.trim().split("\\s+");
            if (sizeParts.length != 3) {
                System.out.println("Некорректная команда размера: " + sizeLine);
                player1Socket.close();
                player2Socket.close();
                return;
            }

            try {
                width = Integer.parseInt(sizeParts[1]);
                height = Integer.parseInt(sizeParts[2]);
            } catch (NumberFormatException e) {
                System.out.println("Некорректные числа в размере: " + sizeLine);
                player1Socket.close();
                player2Socket.close();
                return;
            }

            if (width <= 0 || height <= 0) {
                System.out.println("Размер поля должен быть > 0. Получено: " + width + "x" + height);
                player1Socket.close();
                player2Socket.close();
                return;
            }

            System.out.println("Выбран размер поля: " + width + "x" + height);

            Game game = new Game(width, height);

            // Старт игры
            out1.println("START " + width + " " + height);
            out2.println("START " + width + " " + height);

            System.out.println("Игра началась. Поле " + width + "x" + height + " клеток.");

            // Игровой цикл
            while (!game.isGameOver()) {
                int currentPlayer = game.getCurrentPlayer();

                PrintWriter currentOut = (currentPlayer == 0) ? out1 : out2;
                BufferedReader currentIn = (currentPlayer == 0) ? in1 : in2;
                PrintWriter otherOut = (currentPlayer == 0) ? out2 : out1;

                // Обновляем счета для обоих
                String scoresLine = "SCORES " + game.getScore(0) + " " + game.getScore(1);
                out1.println(scoresLine);
                out2.println(scoresLine);

                // Говорим, чей ход
                currentOut.println("YOUR_TURN");
                otherOut.println("OPPONENT_TURN");

                boolean valid = false;
                boolean horizontal = true;
                int row = 0;
                int col = 0;

                while (!valid) {
                    String line = currentIn.readLine();
                    if (line == null) {
                        System.out.println("Игрок " + (currentPlayer + 1) + " отключился.");
                        player1Socket.close();
                        player2Socket.close();
                        return;
                    }

                    line = line.trim();
                    if (!line.startsWith("MOVE")) {
                        currentOut.println("INVALID");
                        continue;
                    }

                    String[] parts = line.split("\\s+");
                    if (parts.length != 4) {
                        currentOut.println("INVALID");
                        continue;
                    }

                    String dir = parts[1];
                    try {
                        row = Integer.parseInt(parts[2]);
                        col = Integer.parseInt(parts[3]);
                    } catch (NumberFormatException e) {
                        currentOut.println("INVALID");
                        continue;
                    }

                    if (dir.equalsIgnoreCase("H")) {
                        horizontal = true;
                    } else if (dir.equalsIgnoreCase("V")) {
                        horizontal = false;
                    } else {
                        currentOut.println("INVALID");
                        continue;
                    }

                    if (!game.isLineFree(horizontal, row, col)) {
                        currentOut.println("INVALID");
                    } else {
                        valid = true;
                    }
                }

                // Делаем ход
                int captured = game.applyMove(horizontal, row, col);
                System.out.println("Игрок " + (currentPlayer + 1)
                        + " провёл линию " + (horizontal ? "H" : "V")
                        + " (" + row + "," + col + "), захвачено клеток: " + captured);

                // Сообщаем обоим о проведенной линии
                String moveInfo = "LINE " + (horizontal ? "H" : "V") + " " + row + " " + col +
                        " PLAYER " + (currentPlayer + 1);
                out1.println(moveInfo);
                out2.println(moveInfo);
            }

            int winner = game.getWinner();
            String finalScores = "SCORES " + game.getScore(0) + " " + game.getScore(1);
            out1.println(finalScores);
            out2.println(finalScores);

            System.out.println("Игра окончена. Итоговый счет: P1=" +
                    game.getScore(0) + ", P2=" + game.getScore(1));

            if (winner == -1) {
                out1.println("GAME_OVER DRAW");
                out2.println("GAME_OVER DRAW");
                System.out.println("Ничья.");
            } else if (winner == 0) {
                out1.println("GAME_OVER WIN");
                out2.println("GAME_OVER LOSE");
                System.out.println("Победил игрок 1.");
            } else {
                out1.println("GAME_OVER LOSE");
                out2.println("GAME_OVER WIN");
                System.out.println("Победил игрок 2.");
            }

            player1Socket.close();
            player2Socket.close();

        } catch (IOException e) {
            e.printStackTrace();
        }

        System.out.println("Сервер завершил работу.");
    }
}

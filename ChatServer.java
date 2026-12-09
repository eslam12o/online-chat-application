import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Multi-client TCP chat server.
 *
 * <p>Each connected client is assigned a unique numeric ID and handled on its
 * own thread. Every line a client sends is broadcast to all other connected
 * clients, prefixed with the sender's ID. Sending {@code exit} (or simply
 * disconnecting) leaves the chat; the remaining clients are notified.
 *
 * <p>Usage: {@code java ChatServer [port]} (default port 1234).
 */
public class ChatServer {

    private static final int DEFAULT_PORT = 1234;

    /** Thread-safe registry of connected clients, keyed by user ID. */
    private static final ConcurrentHashMap<Integer, ClientHandler> CLIENTS =
            new ConcurrentHashMap<>();

    /** Hands out unique, monotonically increasing user IDs. */
    private static final AtomicInteger NEXT_USER_ID = new AtomicInteger(1);

    public static void main(String[] args) {
        int port = parsePort(args);

        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("Chat server listening on port " + port + " ...");
            System.out.println("Press Ctrl+C to stop.");

            while (true) {
                Socket clientSocket = serverSocket.accept();
                int userId = NEXT_USER_ID.getAndIncrement();
                ClientHandler handler = new ClientHandler(clientSocket, userId);
                CLIENTS.put(userId, handler);
                new Thread(handler, "client-" + userId).start();
                System.out.println("User " + userId + " connected from "
                        + clientSocket.getRemoteSocketAddress());
            }
        } catch (IOException e) {
            System.err.println("Server error: " + e.getMessage());
        }
    }

    /** Parses an optional port argument, falling back to the default. */
    private static int parsePort(String[] args) {
        if (args.length == 0) {
            return DEFAULT_PORT;
        }
        try {
            int port = Integer.parseInt(args[0]);
            if (port < 1 || port > 65535) {
                throw new NumberFormatException("port out of range");
            }
            return port;
        } catch (NumberFormatException e) {
            System.err.println("Invalid port '" + args[0] + "', using " + DEFAULT_PORT);
            return DEFAULT_PORT;
        }
    }

    /** Sends a message to every connected client except the sender. */
    private static void broadcast(String message, int senderId) {
        for (ClientHandler client : CLIENTS.values()) {
            if (client.userId != senderId) {
                client.send(message);
            }
        }
    }

    /** Handles one client connection: reads lines and broadcasts them. */
    private static final class ClientHandler implements Runnable {
        private final Socket socket;
        private final int userId;
        private PrintWriter out;

        ClientHandler(Socket socket, int userId) {
            this.socket = socket;
            this.userId = userId;
        }

        @Override
        public void run() {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(
                        socket.getInputStream(), StandardCharsets.UTF_8))) {
                out = new PrintWriter(socket.getOutputStream(), true,
                        StandardCharsets.UTF_8);

                send("Welcome! You are User " + userId + ". Type 'exit' to quit.");
                broadcast("User " + userId + " joined the chat.", userId);

                String line;
                while ((line = in.readLine()) != null) {
                    String message = line.trim();
                    if (message.equalsIgnoreCase("exit")) {
                        break;
                    }
                    if (!message.isEmpty()) {
                        broadcast("User " + userId + ": " + message, userId);
                    }
                }
            } catch (IOException e) {
                // A dropped connection is a normal way to leave; only log it.
                System.out.println("Connection to User " + userId
                        + " ended (" + e.getMessage() + ").");
            } finally {
                disconnect();
            }
        }

        /** Writes one line to this client; drops the client if the write fails. */
        void send(String message) {
            PrintWriter writer = out;
            if (writer != null) {
                writer.println(message);
                if (writer.checkError()) {
                    disconnect();
                }
            }
        }

        /** Removes the client from the registry and closes its socket. */
        private void disconnect() {
            if (CLIENTS.remove(userId) != null) {
                System.out.println("User " + userId + " disconnected.");
                broadcast("User " + userId + " left the chat.", userId);
            }
            try {
                socket.close();
            } catch (IOException ignored) {
                // Socket already closed; nothing left to clean up.
            }
        }
    }
}

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ConnectException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Console client for {@link ChatServer}.
 *
 * <p>A background thread prints incoming messages as they arrive while the
 * main thread reads lines from the keyboard and sends them to the server, so
 * sending and receiving happen independently. Type {@code exit} to leave.
 *
 * <p>Usage: {@code java ChatClient [host] [port]}
 * (defaults: localhost, 1234).
 */
public class ChatClient {

    private static final String DEFAULT_HOST = "localhost";
    private static final int DEFAULT_PORT = 1234;

    public static void main(String[] args) {
        String host = args.length > 0 ? args[0] : DEFAULT_HOST;
        int port = parsePort(args);

        try (Socket socket = new Socket(host, port);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true,
                     StandardCharsets.UTF_8);
             BufferedReader in = new BufferedReader(new InputStreamReader(
                     socket.getInputStream(), StandardCharsets.UTF_8));
             Scanner keyboard = new Scanner(System.in, StandardCharsets.UTF_8)) {

            AtomicBoolean connected = new AtomicBoolean(true);
            startReceiver(in, connected);

            System.out.print("You: ");
            while (connected.get() && keyboard.hasNextLine()) {
                String message = keyboard.nextLine();
                out.println(message);
                if (message.trim().equalsIgnoreCase("exit")) {
                    System.out.println("Disconnecting from chat...");
                    break;
                }
                System.out.print("You: ");
            }

            // The receiver is a daemon thread; closing the socket via
            // try-with-resources ends the program cleanly.
        } catch (ConnectException e) {
            System.err.println("Unable to connect to " + host + ":" + port
                    + ". Is the server running?");
        } catch (IOException e) {
            System.err.println("Client error: " + e.getMessage());
        }
    }

    /**
     * Starts the daemon thread that prints messages from the server and
     * redraws the input prompt after each one.
     */
    private static Thread startReceiver(BufferedReader in, AtomicBoolean connected) {
        Thread receiver = new Thread(() -> {
            try {
                String message;
                while ((message = in.readLine()) != null) {
                    System.out.println("\r" + message);
                    System.out.print("You: ");
                }
                System.out.println("\rConnection closed by server.");
            } catch (IOException e) {
                if (connected.get()) {
                    System.out.println("\rConnection lost: " + e.getMessage());
                }
            } finally {
                connected.set(false);
            }
        }, "receiver");
        receiver.setDaemon(true);
        receiver.start();
        return receiver;
    }

    /** Parses an optional port argument, falling back to the default. */
    private static int parsePort(String[] args) {
        if (args.length < 2) {
            return DEFAULT_PORT;
        }
        try {
            int port = Integer.parseInt(args[1]);
            if (port < 1 || port > 65535) {
                throw new NumberFormatException("port out of range");
            }
            return port;
        } catch (NumberFormatException e) {
            System.err.println("Invalid port '" + args[1] + "', using " + DEFAULT_PORT);
            return DEFAULT_PORT;
        }
    }
}

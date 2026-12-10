// Real-Time Chat in Java (sockets + multithreading)
// Run as server:  java ChatApp server [port]
// Run as client:  java ChatApp client [host] [port]


import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ChatApp {

    private static final int DEFAULT_PORT = 5000;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private static String now() {
        return LocalTime.now().format(TIME);
    }

    // ======================= SERVER =======================

    static class ChatServer {
        private final int port;
        private final Map<String, ClientHandler> clients = new ConcurrentHashMap<>();
        private final ExecutorService pool = Executors.newCachedThreadPool();
        private volatile boolean running = true;
        private ServerSocket serverSocket;

        ChatServer(int port) {
            this.port = port;
        }

        void start() throws IOException {
            serverSocket = new ServerSocket(port);
            Runtime.getRuntime().addShutdownHook(new Thread(this::stop));
            log("Chat server listening on port " + port + " (Ctrl+C to stop)");

            while (running) {
                try {
                    Socket socket = serverSocket.accept();
                    pool.execute(new ClientHandler(socket));
                } catch (SocketException ex) {
                    if (running) throw ex;   // closed on purpose when stopping
                }
            }
        }

        void stop() {
            running = false;
            broadcast("* Server is shutting down");
            clients.values().forEach(ClientHandler::close);
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
            pool.shutdownNow();
        }

        void log(String message) {
            System.out.println("[" + now() + "] " + message);
        }

        void broadcast(String message) {
            for (ClientHandler handler : clients.values()) {
                handler.send(message);
            }
        }

        // One handler runs per connected client, each on its own thread
        class ClientHandler implements Runnable {
            private final Socket socket;
            private PrintWriter out;
            private String name;
            private boolean registered = false;

            ClientHandler(Socket socket) {
                this.socket = socket;
            }

            void send(String message) {
                if (out != null) {
                    out.println(message);
                }
            }

            void close() {
                try {
                    socket.close();
                } catch (IOException ignored) {
                }
            }

            @Override
            public void run() {
                try (Socket s = socket;
                     BufferedReader in = new BufferedReader(
                             new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))) {

                    out = new PrintWriter(
                            new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true);

                    send("Enter your name:");
                    String requested = in.readLine();
                    if (requested == null) return;

                    name = requested.trim();
                    if (!name.matches("\\w{1,15}")) {
                        send("Invalid name (use letters, digits, underscore; max 15 characters).");
                        return;
                    }
                    // putIfAbsent is atomic, so two people can't take the same name
                    if (clients.putIfAbsent(name, this) != null) {
                        send("That name is already taken.");
                        return;
                    }
                    registered = true;

                    send("Welcome, " + name + "! Commands: /list, /msg <name> <text>, /quit");
                    broadcast("* " + name + " joined the chat");
                    log(name + " connected (" + clients.size() + " online)");

                    String line;
                    while ((line = in.readLine()) != null) {
                        line = line.trim();
                        if (line.isEmpty()) continue;

                        if (line.equals("/quit")) {
                            break;
                        } else if (line.equals("/list")) {
                            send("Online: " + String.join(", ", new TreeSet<>(clients.keySet())));
                        } else if (line.startsWith("/msg ")) {
                            privateMessage(line);
                        } else {
                            broadcast("[" + now() + "] " + name + ": " + line);
                        }
                    }
                } catch (IOException ex) {
                    // Client disconnected abruptly; handled in finally
                } finally {
                    if (registered) {
                        clients.remove(name, this);
                        broadcast("* " + name + " left the chat");
                        log(name + " disconnected (" + clients.size() + " online)");
                    }
                }
            }

            private void privateMessage(String line) {
                String[] parts = line.split(" ", 3);
                if (parts.length < 3) {
                    send("Usage: /msg <name> <text>");
                    return;
                }
                ClientHandler target = clients.get(parts[1]);
                if (target == null) {
                    send("No user named '" + parts[1] + "' is online.");
                    return;
                }
                target.send("[" + now() + "] (private) " + name + ": " + parts[2]);
                send("[" + now() + "] (private to " + parts[1] + "): " + parts[2]);
            }
        }
    }

    // ======================= CLIENT =======================

    static void runClient(String host, int port) throws IOException {
        try (Socket socket = new Socket(host, port);
             BufferedReader serverIn = new BufferedReader(
                     new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter serverOut = new PrintWriter(
                     new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
             BufferedReader keyboard = new BufferedReader(new InputStreamReader(System.in))) {

            // Reader thread: prints incoming messages the moment they arrive
            Thread reader = new Thread(() -> {
                try {
                    String line;
                    while ((line = serverIn.readLine()) != null) {
                        System.out.println(line);
                    }
                } catch (IOException ignored) {
                }
                System.out.println("Disconnected from server.");
                System.exit(0);   // main thread may be blocked waiting for keyboard input
            }, "reader");
            reader.setDaemon(true);
            reader.start();

            // Main thread: sends whatever the user types
            String input;
            while ((input = keyboard.readLine()) != null) {
                serverOut.println(input);
                if (input.trim().equals("/quit")) break;
            }
        }
    }

    // ======================= MAIN =======================

    private static int parsePort(String text) {
        try {
            int port = Integer.parseInt(text);
            if (port < 1 || port > 65535) throw new NumberFormatException();
            return port;
        } catch (NumberFormatException ex) {
            System.out.println("Invalid port: " + text);
            System.exit(1);
            return -1;
        }
    }

    private static void usage() {
        System.out.println("Usage:");
        System.out.println("  java ChatApp server [port]");
        System.out.println("  java ChatApp client [host] [port]");
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            usage();
            return;
        }
        switch (args[0].toLowerCase()) {
            case "server" -> new ChatServer(args.length > 1 ? parsePort(args[1]) : DEFAULT_PORT).start();
            case "client" -> runClient(
                    args.length > 1 ? args[1] : "localhost",
                    args.length > 2 ? parsePort(args[2]) : DEFAULT_PORT);
            default -> usage();
        }
    }
}

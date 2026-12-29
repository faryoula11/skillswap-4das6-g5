package tn.esprit.exchangeservice.messaging.outbox;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Relais TCP vers RabbitMQ, coupé et rétabli par les tests : la panne reste du côté des tests, le broker tourne. */
final class TcpProxy implements AutoCloseable {

    private final String targetHost;
    private final int targetPort;
    private final ServerSocket server;
    private final Set<Socket> sockets = ConcurrentHashMap.newKeySet();
    private boolean online = true;

    TcpProxy(String targetHost, int targetPort) throws IOException {
        this.targetHost = targetHost;
        this.targetPort = targetPort;
        // Le système réserve un seul port pour toute la durée de la suite.
        server = new ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"));
        daemon(this::accept);
    }

    int port() {
        return server.getLocalPort();
    }

    synchronized void start() {
        if (server.isClosed()) {
            throw new IllegalStateException("Proxy fermé");
        }
        online = true;
    }

    /** Coupe les connexions sans libérer le port entre deux tests. */
    synchronized void stop() {
        online = false;
        sockets.forEach(TcpProxy::closeQuietly);
        sockets.clear();
    }

    @Override
    public synchronized void close() throws IOException {
        stop();
        server.close();
    }

    private void accept() {
        while (!server.isClosed()) {
            try {
                forward(server.accept());
            } catch (IOException closed) {
                return;
            }
        }
    }

    private void forward(Socket client) {
        Socket upstream = new Socket();
        synchronized (this) {
            if (!online) {
                closeQuietly(client);
                closeQuietly(upstream);
                return;
            }
            sockets.add(client);
            sockets.add(upstream);
        }
        try {
            upstream.connect(new InetSocketAddress(targetHost, targetPort), 3000);
            daemon(() -> pipe(client, upstream));
            daemon(() -> pipe(upstream, client));
        } catch (IOException unavailable) {
            release(client, upstream);
        }
    }

    private void release(Socket first, Socket second) {
        closeQuietly(first);
        closeQuietly(second);
        sockets.remove(first);
        sockets.remove(second);
    }

    private static void closeQuietly(Socket socket) {
        try {
            socket.close();
        } catch (IOException ignored) {
            // Toujours fermer l'autre extrémité.
        }
    }

    private void pipe(Socket from, Socket to) {
        try (InputStream in = from.getInputStream(); OutputStream out = to.getOutputStream()) {
            in.transferTo(out);
        } catch (IOException ignored) {
            // connexion coupée
        } finally {
            release(from, to);
        }
    }

    private static void daemon(Runnable task) {
        Thread thread = new Thread(task, "tcp-proxy");
        thread.setDaemon(true);
        thread.start();
    }
}

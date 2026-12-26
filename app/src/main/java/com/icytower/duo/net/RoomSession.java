package com.icytower.duo.net;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;

import com.icytower.duo.engine.IcyTowerWorld;
import com.icytower.duo.engine.MatchMode;
import com.icytower.duo.engine.RemotePlayerState;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Manages local Wi-Fi / Hotspot Room Hosting, Automatic Room Discovery,
 * TCP Peer Connection, and 30Hz Live Split-Screen Telemetry Sync.
 */
public final class RoomSession {

    public static final class DiscoveredRoom {
        public final String hostIp;
        public final int port;
        public final String roomCode;
        public final String hostName;
        public final int hostSkin;
        public final int matchModeId;
        public long lastSeenMs;

        public DiscoveredRoom(String hostIp, int port, String roomCode,
                              String hostName, int hostSkin, int matchModeId, long lastSeenMs) {
            this.hostIp = hostIp;
            this.port = port;
            this.roomCode = roomCode;
            this.hostName = hostName;
            this.hostSkin = hostSkin;
            this.matchModeId = matchModeId;
            this.lastSeenMs = lastSeenMs;
        }
    }

    public interface Listener {
        void onRoomHosted(String roomCode, String localIp, int tcpPort);
        void onRoomDiscovered(DiscoveredRoom room);
        void onPartnerConnected(String partnerName, int partnerSkin, String roomCode, int matchModeId);
        void onLobbyUpdated(String partnerName, int partnerSkin, int matchModeId);
        void onMatchStart(long towerSeed, MatchMode mode, int hostWins, int guestWins);
        void onPartnerState(JSONObject statePacket);
        void onPartnerRematchRequested();
        void onDisconnected(String reason);
        void onError(String message);
    }

    private final Context appContext;
    private final Handler mainHandler;
    private volatile Listener listener;

    private final AtomicBoolean active = new AtomicBoolean(false);
    private final AtomicBoolean scanning = new AtomicBoolean(false);
    private final AtomicBoolean connected = new AtomicBoolean(false);

    private volatile boolean isHost = false;
    private volatile String roomCode = "";
    private volatile String localName = "Oyuncu";
    private volatile int localSkin = 0;
    private volatile int currentMatchModeId = 0;
    private volatile int boundPort = RoomProtocol.DEFAULT_TCP_PORT;

    private ServerSocket serverSocket;
    private Socket peerSocket;
    private DatagramSocket discoverySocket;
    private WifiManager.MulticastLock multicastLock;

    private final LinkedBlockingQueue<String> sendQueue = new LinkedBlockingQueue<>(64);
    private final RemotePlayerState partnerState = new RemotePlayerState();

    public RoomSession(Context context) {
        this.appContext = (context != null) ? context.getApplicationContext() : null;
        this.mainHandler = (Looper.getMainLooper() != null)
                ? new Handler(Looper.getMainLooper()) : null;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public boolean isHost() {
        return isHost;
    }

    public boolean isConnected() {
        return connected.get();
    }

    public String getRoomCode() {
        return roomCode;
    }

    public RemotePlayerState getPartnerState() {
        return partnerState;
    }

    public void updateLocalProfile(String name, int skinId, int matchModeId) {
        this.localName = (name != null && !name.trim().isEmpty()) ? name.trim() : "Oyuncu";
        this.localSkin = skinId;
        this.currentMatchModeId = matchModeId;
        if (connected.get()) {
            enqueue(RoomProtocol.buildLobbyUpdate(this.localName, this.localSkin, this.currentMatchModeId));
        }
    }

    /**
     * Starts hosting a Wi-Fi/Hotspot Split-Screen room on this phone.
     */
    public void startHosting(String playerName, int skinId, int matchModeId) {
        close();
        this.isHost = true;
        this.localName = (playerName != null && !playerName.trim().isEmpty()) ? playerName.trim() : "Oyuncu 1";
        this.localSkin = skinId;
        this.currentMatchModeId = matchModeId;
        this.roomCode = RoomProtocol.generateRoomCode();
        active.set(true);

        new Thread(() -> {
            try {
                ServerSocket ss;
                try {
                    ss = new ServerSocket(RoomProtocol.DEFAULT_TCP_PORT);
                } catch (Throwable busy) {
                    ss = new ServerSocket(0);
                }
                ss.setReuseAddress(true);
                serverSocket = ss;
                boundPort = ss.getLocalPort();
                String ip = RoomProtocol.getLocalIpv4Address();

                post(() -> {
                    Listener l = listener;
                    if (l != null) l.onRoomHosted(roomCode, ip, boundPort);
                });

                // Start UDP discovery beacon while waiting for partner
                startBeaconThread();

                // Wait for partner connection
                Socket client = ss.accept();
                if (!active.get()) {
                    closeQuietly(client);
                    return;
                }
                client.setTcpNoDelay(true);
                client.setSoTimeout(0);
                peerSocket = client;
                connected.set(true);

                // Close accept socket so only 2 players share this room
                closeQuietly(ss);
                serverSocket = null;

                startIoThreads(client);
            } catch (Throwable t) {
                if (active.get()) {
                    String msg = "Oda kurulamadı: " + t.getMessage();
                    post(() -> {
                        Listener l = listener;
                        if (l != null) l.onError(msg);
                    });
                }
            }
        }, "IcyRoomHost").start();
    }

    private void startBeaconThread() {
        new Thread(() -> {
            DatagramSocket ds = null;
            try {
                ds = new DatagramSocket();
                ds.setBroadcast(true);
                while (active.get() && !connected.get()) {
                    String payload = RoomProtocol.buildDiscoveryBeacon(
                            roomCode, localName, localSkin, boundPort, currentMatchModeId);
                    byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
                    List<InetAddress> targets = RoomProtocol.getBroadcastAddresses();
                    for (InetAddress bcast : targets) {
                        try {
                            DatagramPacket pkt = new DatagramPacket(
                                    bytes, bytes.length, bcast, RoomProtocol.DISCOVERY_UDP_PORT);
                            ds.send(pkt);
                        } catch (Throwable ignored) {
                        }
                    }
                    Thread.sleep(600);
                }
            } catch (Throwable ignored) {
            } finally {
                closeQuietly(ds);
            }
        }, "IcyBeacon").start();
    }

    /**
     * Scans the local Wi-Fi / Hotspot network for open rooms automatically.
     */
    public void startScanning() {
        stopScanning();
        scanning.set(true);
        acquireMulticastLock();

        new Thread(() -> {
            try {
                DatagramSocket ds = new DatagramSocket(null);
                ds.setReuseAddress(true);
                ds.bind(new InetSocketAddress(RoomProtocol.DISCOVERY_UDP_PORT));
                ds.setSoTimeout(700);
                discoverySocket = ds;

                byte[] buf = new byte[1024];
                while (scanning.get()) {
                    try {
                        DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                        ds.receive(pkt);
                        String text = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8);
                        JSONObject o = new JSONObject(text);
                        if (!RoomProtocol.DISCOVERY_MAGIC.equals(o.optString("app"))) continue;

                        String hostIp = pkt.getAddress().getHostAddress();
                        String code = o.optString("code", "");
                        String hostName = o.optString("host", "Oda");
                        int skin = o.optInt("skin", 0);
                        int port = o.optInt("port", RoomProtocol.DEFAULT_TCP_PORT);
                        int mode = o.optInt("mode", 0);

                        DiscoveredRoom room = new DiscoveredRoom(
                                hostIp, port, code, hostName, skin, mode, System.currentTimeMillis());
                        post(() -> {
                            Listener l = listener;
                            if (l != null) l.onRoomDiscovered(room);
                        });
                    } catch (java.net.SocketTimeoutException ignored) {
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                closeQuietly(discoverySocket);
                discoverySocket = null;
                releaseMulticastLock();
            }
        }, "IcyScanner").start();
    }

    public void stopScanning() {
        scanning.set(false);
        closeQuietly(discoverySocket);
        discoverySocket = null;
        releaseMulticastLock();
    }

    /**
     * Connects as Guest to a discovered or manually typed host IP.
     */
    public void joinRoom(String hostIp, int port, String expectedCode, String playerName, int skinId) {
        close();
        this.isHost = false;
        this.localName = (playerName != null && !playerName.trim().isEmpty()) ? playerName.trim() : "Oyuncu 2";
        this.localSkin = skinId;
        this.roomCode = (expectedCode != null) ? expectedCode.trim().toUpperCase() : "";
        active.set(true);

        new Thread(() -> {
            try {
                Socket s = new Socket();
                s.connect(new InetSocketAddress(hostIp.trim(), port), 4500);
                s.setTcpNoDelay(true);
                peerSocket = s;
                connected.set(true);

                startIoThreads(s);
                enqueue(RoomProtocol.buildHello(this.localName, this.localSkin, this.roomCode));
            } catch (Throwable t) {
                if (active.get()) {
                    String msg = "Odaya bağlanılamadı (" + hostIp + "): " + t.getMessage();
                    post(() -> {
                        Listener l = listener;
                        if (l != null) l.onError(msg);
                    });
                }
            }
        }, "IcyRoomGuest").start();
    }

    public void sendStartMatch(long seed, MatchMode mode, int hostWins, int guestWins) {
        if (!isHost || !connected.get()) return;
        currentMatchModeId = mode.id;
        enqueue(RoomProtocol.buildStart(seed, mode.id, hostWins, guestWins));
    }

    public void sendGameState(IcyTowerWorld world, int skinId) {
        if (!connected.get()) return;
        // Drop stale state packets if network momentarily stalls so latency stays ultra-low
        if (sendQueue.size() > 6) {
            sendQueue.clear();
        }
        enqueue(RoomProtocol.buildStatePacket(world, skinId));
    }

    public void sendRematchRequest() {
        if (!connected.get()) return;
        enqueue(RoomProtocol.buildRematchRequest());
    }

    private void enqueue(String msg) {
        if (msg == null || msg.isEmpty()) return;
        sendQueue.offer(msg);
    }

    private void startIoThreads(Socket socket) {
        sendQueue.clear();

        // Writer thread
        new Thread(() -> {
            try {
                BufferedWriter bw = new BufferedWriter(
                        new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
                while (active.get() && connected.get()) {
                    String line = sendQueue.take();
                    bw.write(line);
                    bw.write('\n');
                    bw.flush();
                }
            } catch (Throwable ignored) {
            }
        }, "IcyNetWriter").start();

        // Reader thread
        new Thread(() -> {
            String disconnectReason = "Bağlantı kesildi";
            try {
                BufferedReader br = new BufferedReader(
                        new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                String line;
                while (active.get() && (line = br.readLine()) != null) {
                    if (line.isEmpty()) continue;
                    handleIncomingMessage(line);
                }
            } catch (Throwable t) {
                if (active.get()) {
                    disconnectReason = "Eşin bağlantısı koptu";
                }
            } finally {
                boolean wasActive = active.getAndSet(false);
                connected.set(false);
                closeQuietly(socket);
                if (wasActive) {
                    String reason = disconnectReason;
                    post(() -> {
                        Listener l = listener;
                        if (l != null) l.onDisconnected(reason);
                    });
                }
            }
        }, "IcyNetReader").start();
    }

    private void handleIncomingMessage(String jsonLine) {
        try {
            JSONObject o = new JSONObject(jsonLine);
            String type = o.optString("t", "");

            switch (type) {
                case "HELLO": {
                    String partnerName = o.optString("n", "Eşin");
                    int partnerSkin = o.optInt("s", 1);
                    partnerState.reset(partnerName, partnerSkin);
                    // Send WELCOME back with host details
                    enqueue(RoomProtocol.buildWelcome(localName, localSkin, roomCode, currentMatchModeId));
                    post(() -> {
                        Listener l = listener;
                        if (l != null) l.onPartnerConnected(partnerName, partnerSkin, roomCode, currentMatchModeId);
                    });
                    break;
                }
                case "WELCOME": {
                    String hostName = o.optString("n", "Oda Sahibi");
                    int hostSkin = o.optInt("s", 0);
                    String code = o.optString("c", roomCode);
                    int modeId = o.optInt("m", 0);
                    roomCode = code;
                    currentMatchModeId = modeId;
                    partnerState.reset(hostName, hostSkin);
                    post(() -> {
                        Listener l = listener;
                        if (l != null) l.onPartnerConnected(hostName, hostSkin, code, modeId);
                    });
                    break;
                }
                case "LOBBY": {
                    String pName = o.optString("n", partnerState.name);
                    int pSkin = o.optInt("s", partnerState.skinId);
                    int modeId = o.optInt("m", currentMatchModeId);
                    partnerState.name = pName;
                    partnerState.skinId = pSkin;
                    if (!isHost) currentMatchModeId = modeId;
                    post(() -> {
                        Listener l = listener;
                        if (l != null) l.onLobbyUpdated(pName, pSkin, modeId);
                    });
                    break;
                }
                case "START": {
                    long seed = o.optLong("seed", 1L);
                    int modeId = o.optInt("m", 0);
                    int hw = o.optInt("hw", 0);
                    int gw = o.optInt("gw", 0);
                    MatchMode mode = MatchMode.byId(modeId);
                    post(() -> {
                        Listener l = listener;
                        if (l != null) l.onMatchStart(seed, mode, hw, gw);
                    });
                    break;
                }
                case "ST": {
                    RoomProtocol.applyStatePacket(o, partnerState);
                    Listener l = listener;
                    if (l != null) l.onPartnerState(o);
                    break;
                }
                case "REMATCH": {
                    post(() -> {
                        Listener l = listener;
                        if (l != null) l.onPartnerRematchRequested();
                    });
                    break;
                }
                case "LEAVE": {
                    active.set(false);
                    connected.set(false);
                    post(() -> {
                        Listener l = listener;
                        if (l != null) l.onDisconnected("Eşin odadan ayrıldı");
                    });
                    break;
                }
                default:
                    break;
            }
        } catch (Throwable ignored) {
        }
    }

    public void close() {
        stopScanning();
        boolean wasConnected = connected.getAndSet(false);
        if (wasConnected) {
            enqueue(RoomProtocol.buildLeave());
        }
        active.set(false);
        closeQuietly(peerSocket);
        peerSocket = null;
        closeQuietly(serverSocket);
        serverSocket = null;
        sendQueue.clear();
    }

    private void post(Runnable r) {
        if (mainHandler != null) {
            mainHandler.post(r);
        } else {
            r.run();
        }
    }

    private void acquireMulticastLock() {
        if (appContext == null) return;
        try {
            WifiManager wm = (WifiManager) appContext.getSystemService(Context.WIFI_SERVICE);
            if (wm != null && multicastLock == null) {
                multicastLock = wm.createMulticastLock("IcyTowerDuoDiscovery");
                multicastLock.setReferenceCounted(false);
                multicastLock.acquire();
            }
        } catch (Throwable ignored) {
        }
    }

    private void releaseMulticastLock() {
        try {
            if (multicastLock != null && multicastLock.isHeld()) {
                multicastLock.release();
            }
        } catch (Throwable ignored) {
        }
        multicastLock = null;
    }

    private static void closeQuietly(AutoCloseable c) {
        if (c == null) return;
        try {
            c.close();
        } catch (Throwable ignored) {
        }
    }
}

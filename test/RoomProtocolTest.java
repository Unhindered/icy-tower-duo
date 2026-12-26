import com.icytower.duo.engine.*;
import com.icytower.duo.net.RoomProtocol;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * End-to-end TCP loopback test verifying RoomProtocol framing & split-screen state sync.
 */
public final class RoomProtocolTest {
    public static void main(String[] args) throws Exception {
        System.out.println("=== Running RoomProtocol TCP Sync Integration Test ===");
        String code = RoomProtocol.generateRoomCode();
        if (code.length() != 4) throw new AssertionError("Room code must be 4 chars");
        System.out.println("  [PASS] Generated 4-char room code: " + code);

        IcyTowerWorld hostWorld = new IcyTowerWorld(77777L, GameEvents.NONE);
        hostWorld.playerX = 123.4f;
        hostWorld.playerY = 750.0f;
        hostWorld.vx = 8.2f;
        hostWorld.vy = 14.5f;
        hostWorld.cameraY = 540.0f;
        hostWorld.currentFloor = 10;
        hostWorld.highestFloor = 10;
        hostWorld.score = 356;
        hostWorld.comboFloors = 16;
        hostWorld.comboTimer = 2.4f;
        hostWorld.bestCombo = 16;
        hostWorld.speedLevel = 2;
        hostWorld.spinning = true;
        hostWorld.spinAngle = 145f;
        hostWorld.noticeLabel = "GREAT!";
        hostWorld.noticeColor = ComboNotice.GREAT.color;
        hostWorld.noticePoints = 256;
        hostWorld.noticeTimer = 1.8f;

        AtomicReference<String> receivedOnGuest = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);

        try (ServerSocket ss = new ServerSocket(0)) {
            int port = ss.getLocalPort();
            Thread hostThread = new Thread(() -> {
                try (Socket client = ss.accept();
                     BufferedReader br = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
                     BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8))) {
                    String hello = br.readLine();
                    if (hello == null || !hello.contains("\"HELLO\"")) {
                        throw new AssertionError("Expected HELLO, got: " + hello);
                    }
                    bw.write(RoomProtocol.buildWelcome("Timur", 0, code, 1) + "\n");
                    bw.write(RoomProtocol.buildStart(77777L, 1, 2, 1) + "\n");
                    bw.write(RoomProtocol.buildStatePacket(hostWorld, 0) + "\n");
                    bw.flush();
                } catch (Throwable t) {
                    t.printStackTrace();
                }
            });
            hostThread.start();

            try (Socket guest = new Socket("127.0.0.1", port);
                 BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(guest.getOutputStream(), StandardCharsets.UTF_8));
                 BufferedReader br = new BufferedReader(new InputStreamReader(guest.getInputStream(), StandardCharsets.UTF_8))) {
                guest.setTcpNoDelay(true);
                bw.write(RoomProtocol.buildHello("Eşim", 1, code) + "\n");
                bw.flush();

                String welcome = br.readLine();
                String start = br.readLine();
                String stateLine = br.readLine();

                if (welcome == null || !welcome.contains("\"WELCOME\"") || !welcome.contains("Timur")) {
                    throw new AssertionError("Bad WELCOME: " + welcome);
                }
                if (start == null || !start.contains("77777")) {
                    throw new AssertionError("Bad START: " + start);
                }
                if (stateLine == null || !stateLine.contains("\"GREAT!\"") || !stateLine.contains("356")) {
                    throw new AssertionError("Bad STATE: " + stateLine);
                }
                receivedOnGuest.set(stateLine);
                latch.countDown();
            }
            hostThread.join(3000);
        }

        if (!latch.await(3, TimeUnit.SECONDS) || receivedOnGuest.get() == null) {
            throw new AssertionError("Did not receive TCP state packet!");
        }
        System.out.println("  [PASS] Full TCP HELLO -> WELCOME -> START -> STATE handshake succeeded");
        System.out.println("  [PASS] State packet size = " + receivedOnGuest.get().length() + " bytes (ultra-low latency)");
        System.out.println("=== ROOM PROTOCOL INTEGRATION TEST PASSED! ===");
    }
}

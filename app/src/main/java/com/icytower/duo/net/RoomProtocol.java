package com.icytower.duo.net;

import com.icytower.duo.engine.IcyTowerWorld;
import com.icytower.duo.engine.RemotePlayerState;

import org.json.JSONException;
import org.json.JSONObject;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Random;

/**
 * Compact JSON-over-TCP & UDP discovery protocol for zero-lag local Wi-Fi/Hotspot rooms.
 */
public final class RoomProtocol {
    public static final int DEFAULT_TCP_PORT = 47474;
    public static final int DISCOVERY_UDP_PORT = 47475;
    public static final String DISCOVERY_MAGIC = "ICY_TOWER_DUO_V1";

    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    public static String generateRoomCode() {
        Random r = new Random();
        StringBuilder sb = new StringBuilder(4);
        for (int i = 0; i < 4; i++) {
            sb.append(CODE_CHARS.charAt(r.nextInt(CODE_CHARS.length())));
        }
        return sb.toString();
    }

    public static String buildDiscoveryBeacon(String roomCode, String hostName,
                                              int hostSkin, int tcpPort, int matchModeId) {
        try {
            JSONObject o = new JSONObject();
            o.put("app", DISCOVERY_MAGIC);
            o.put("code", roomCode);
            o.put("host", hostName);
            o.put("skin", hostSkin);
            o.put("port", tcpPort);
            o.put("mode", matchModeId);
            return o.toString();
        } catch (JSONException e) {
            return "";
        }
    }

    public static String buildHello(String name, int skinId, String code) {
        try {
            JSONObject o = new JSONObject();
            o.put("t", "HELLO");
            o.put("n", name);
            o.put("s", skinId);
            o.put("c", code != null ? code : "");
            return o.toString();
        } catch (JSONException e) {
            return "";
        }
    }

    public static String buildWelcome(String hostName, int hostSkin, String roomCode, int matchModeId) {
        try {
            JSONObject o = new JSONObject();
            o.put("t", "WELCOME");
            o.put("n", hostName);
            o.put("s", hostSkin);
            o.put("c", roomCode);
            o.put("m", matchModeId);
            return o.toString();
        } catch (JSONException e) {
            return "";
        }
    }

    public static String buildLobbyUpdate(String name, int skinId, int matchModeId) {
        try {
            JSONObject o = new JSONObject();
            o.put("t", "LOBBY");
            o.put("n", name);
            o.put("s", skinId);
            o.put("m", matchModeId);
            return o.toString();
        } catch (JSONException e) {
            return "";
        }
    }

    public static String buildStart(long towerSeed, int matchModeId, int hostWins, int guestWins) {
        try {
            JSONObject o = new JSONObject();
            o.put("t", "START");
            o.put("seed", towerSeed);
            o.put("m", matchModeId);
            o.put("hw", hostWins);
            o.put("gw", guestWins);
            return o.toString();
        } catch (JSONException e) {
            return "";
        }
    }

    public static String buildStatePacket(IcyTowerWorld w, int skinId) {
        try {
            JSONObject o = new JSONObject();
            o.put("t", "ST");
            o.put("x", round1(w.playerX));
            o.put("y", round1(w.playerY));
            o.put("vx", round1(w.vx));
            o.put("vy", round1(w.vy));
            o.put("cy", round1(w.cameraY));
            o.put("f", w.currentFloor);
            o.put("hf", w.highestFloor);
            o.put("sc", w.score);
            o.put("cb", w.comboFloors);
            o.put("ct", round1(w.comboTimer));
            o.put("bc", w.bestCombo);
            o.put("sl", w.speedLevel);
            o.put("ca", (int) w.clockAngle);
            o.put("bk", w.clockBroken ? 1 : 0);
            o.put("sp", w.spinning ? 1 : 0);
            o.put("sa", (int) w.spinAngle);
            o.put("d", w.facing);
            o.put("g", w.onGround ? 1 : 0);
            o.put("a", w.alive ? 1 : 0);
            o.put("rg", w.reachedGoal ? 1 : 0);
            o.put("sk", skinId);
            if (w.noticeTimer > 0f && w.noticeLabel != null && !w.noticeLabel.isEmpty()) {
                o.put("nl", w.noticeLabel);
                o.put("nc", w.noticeColor);
                o.put("np", w.noticePoints);
                o.put("nt", round1(w.noticeTimer));
            }
            return o.toString();
        } catch (JSONException e) {
            return "";
        }
    }

    public static void applyStatePacket(JSONObject o, RemotePlayerState r) {
        synchronized (r) {
            r.targetX = (float) o.optDouble("x", r.targetX);
            r.targetY = (float) o.optDouble("y", r.targetY);
            r.vx = (float) o.optDouble("vx", 0.0);
            r.vy = (float) o.optDouble("vy", 0.0);
            r.targetCameraY = (float) o.optDouble("cy", r.targetCameraY);
            r.currentFloor = o.optInt("f", r.currentFloor);
            r.highestFloor = o.optInt("hf", r.highestFloor);
            r.score = o.optInt("sc", r.score);
            r.comboFloors = o.optInt("cb", 0);
            r.comboTimer = (float) o.optDouble("ct", 0.0);
            r.bestCombo = o.optInt("bc", r.bestCombo);
            r.speedLevel = o.optInt("sl", 0);
            r.clockAngle = (float) o.optDouble("ca", 0.0);
            r.clockBroken = o.optInt("bk", 0) == 1;
            r.spinning = o.optInt("sp", 0) == 1;
            r.targetSpinAngle = (float) o.optDouble("sa", 0.0);
            r.facing = o.optInt("d", 1);
            r.onGround = o.optInt("g", 1) == 1;
            r.alive = o.optInt("a", 1) == 1;
            r.reachedGoal = o.optInt("rg", 0) == 1;
            r.skinId = o.optInt("sk", r.skinId);

            if (o.has("nl")) {
                r.noticeLabel = o.optString("nl", "");
                r.noticeColor = o.optInt("nc", 0xFF38BDF8);
                r.noticePoints = o.optInt("np", 0);
                r.noticeTimer = (float) o.optDouble("nt", 0.0);
            }
            if (!r.hasReceivedPacket) {
                r.renderX = r.targetX;
                r.renderY = r.targetY;
                r.renderCameraY = r.targetCameraY;
                r.renderSpinAngle = r.targetSpinAngle;
                r.hasReceivedPacket = true;
            }
        }
    }

    public static String buildRematchRequest() {
        return "{\"t\":\"REMATCH\"}";
    }

    public static String buildLeave() {
        return "{\"t\":\"LEAVE\"}";
    }

    private static double round1(float v) {
        return Math.round(v * 10.0) / 10.0;
    }

    /**
     * Finds the device's primary Wi-Fi / Hotspot LAN IPv4 address.
     */
    public static String getLocalIpv4Address() {
        String fallback = null;
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface nif = ifaces.nextElement();
                if (!nif.isUp() || nif.isLoopback() || nif.isVirtual()) continue;
                String name = nif.getName().toLowerCase();
                Enumeration<InetAddress> addrs = nif.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        String ip = addr.getHostAddress();
                        if (name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan")) {
                            return ip;
                        }
                        if (fallback == null) fallback = ip;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return (fallback != null) ? fallback : "127.0.0.1";
    }

    /**
     * Returns all interface-directed IPv4 broadcast addresses plus 255.255.255.255
     * so discovery works reliably on both home Wi-Fi routers and Android Hotspots.
     */
    public static List<InetAddress> getBroadcastAddresses() {
        List<InetAddress> list = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface nif = ifaces.nextElement();
                if (!nif.isUp() || nif.isLoopback()) continue;
                for (InterfaceAddress ia : nif.getInterfaceAddresses()) {
                    InetAddress bcast = ia.getBroadcast();
                    if (bcast instanceof Inet4Address && !list.contains(bcast)) {
                        list.add(bcast);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            InetAddress global = InetAddress.getByName("255.255.255.255");
            if (!list.contains(global)) list.add(global);
        } catch (Throwable ignored) {
        }
        return list;
    }
}

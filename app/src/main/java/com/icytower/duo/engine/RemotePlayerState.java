package com.icytower.duo.engine;

/**
 * Lightweight synchronized state of the partner's tower for smooth 60fps split-screen rendering.
 */
public final class RemotePlayerState {
    public String name = "Eşin";
    public int skinId = CharacterSkin.MIRA.id;

    // Target network values (updated at ~30Hz from Wi-Fi socket)
    public float targetX = TowerGenerator.SHAFT_WIDTH * 0.5f - IcyTowerWorld.PLAYER_WIDTH * 0.5f;
    public float targetY = 0f;
    public float targetCameraY = -24f;
    public float vx = 0f;
    public float vy = 0f;
    public float targetSpinAngle = 0f;

    // Smoothly interpolated render values (updated at 60fps)
    public float renderX = targetX;
    public float renderY = targetY;
    public float renderCameraY = targetCameraY;
    public float renderSpinAngle = 0f;

    public int facing = 1;
    public boolean onGround = true;
    public boolean spinning = false;
    public boolean alive = true;
    public boolean reachedGoal = false;

    public int currentFloor = 0;
    public int highestFloor = 0;
    public int score = 0;
    public int comboFloors = 0;
    public float comboTimer = 0f;
    public int bestCombo = 0;
    public int speedLevel = 0;
    public float clockAngle = 0f;
    public boolean clockBroken = false;

    public String noticeLabel = "";
    public int noticeColor = 0xFF38BDF8;
    public int noticePoints = 0;
    public float noticeTimer = 0f;

    public float walkPhase = 0f;
    public boolean hasReceivedPacket = false;

    public synchronized void reset(String playerName, int characterSkinId) {
        this.name = (playerName != null && !playerName.isEmpty()) ? playerName : "Eşin";
        this.skinId = characterSkinId;
        this.targetX = TowerGenerator.SHAFT_WIDTH * 0.5f - IcyTowerWorld.PLAYER_WIDTH * 0.5f;
        this.targetY = 0f;
        this.targetCameraY = -24f;
        this.renderX = targetX;
        this.renderY = targetY;
        this.renderCameraY = targetCameraY;
        this.vx = 0f;
        this.vy = 0f;
        this.targetSpinAngle = 0f;
        this.renderSpinAngle = 0f;
        this.facing = 1;
        this.onGround = true;
        this.spinning = false;
        this.alive = true;
        this.reachedGoal = false;
        this.currentFloor = 0;
        this.highestFloor = 0;
        this.score = 0;
        this.comboFloors = 0;
        this.comboTimer = 0f;
        this.bestCombo = 0;
        this.speedLevel = 0;
        this.clockAngle = 0f;
        this.clockBroken = false;
        this.noticeLabel = "";
        this.noticePoints = 0;
        this.noticeTimer = 0f;
        this.walkPhase = 0f;
        this.hasReceivedPacket = false;
    }

    public synchronized void interpolate(float alpha) {
        if (!hasReceivedPacket) return;
        // Snap if huge teleport (e.g., match restart)
        if (Math.abs(targetY - renderY) > 250f || Math.abs(targetCameraY - renderCameraY) > 250f) {
            renderX = targetX;
            renderY = targetY;
            renderCameraY = targetCameraY;
            renderSpinAngle = targetSpinAngle;
        } else {
            renderX += (targetX - renderX) * alpha;
            renderY += (targetY - renderY) * alpha;
            renderCameraY += (targetCameraY - renderCameraY) * alpha;
            renderSpinAngle += (targetSpinAngle - renderSpinAngle) * alpha;
        }
        if (Math.abs(vx) > 0.3f && onGround) {
            walkPhase += Math.abs(vx) * 0.14f;
        }
        if (noticeTimer > 0f) {
            noticeTimer = Math.max(0f, noticeTimer - IcyTowerWorld.DT);
        }
    }
}

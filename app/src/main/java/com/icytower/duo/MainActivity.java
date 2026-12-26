package com.icytower.duo;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.icytower.duo.audio.SoundEngine;
import com.icytower.duo.engine.CharacterSkin;
import com.icytower.duo.engine.IcyTowerWorld;
import com.icytower.duo.engine.MatchMode;
import com.icytower.duo.net.RoomProtocol;
import com.icytower.duo.net.RoomSession;
import com.icytower.duo.ui.GameView;

import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/**
 * Main entry point for Icy Tower Duo (Android).
 * Provides sleek neon-dark UI for Profile/Character selection, Wi-Fi/Hotspot Room Hosting,
 * Auto-Discovery Room Joining, Split-Screen Gameplay, Couch 2P Split-Screen, and Solo Classic.
 */
public final class MainActivity extends Activity implements RoomSession.Listener, GameView.Callback {

    private static final String PREFS = "icy_tower_duo_prefs";

    private SharedPreferences prefs;
    private SoundEngine soundEngine;
    private RoomSession roomSession;

    private FrameLayout rootContainer;
    private GameView gameView;
    private FrameLayout overlayContainer;

    // Persistent player settings & personal bests
    private String playerName = "Oyuncu";
    private int selectedSkinId = CharacterSkin.HAROLD.id;
    private int selectedMatchModeId = MatchMode.CLASSIC_DUEL.id;
    private boolean sfxEnabled = true;
    private boolean musicEnabled = true;
    private boolean vibrationEnabled = true;
    private boolean rejumpEnabled = true;

    private int bestSoloFloor = 0;
    private int bestSoloScore = 0;
    private int bestSoloCombo = 0;

    // Room & Series state
    private boolean inGame = false;
    private boolean inRoomLobby = false;
    private boolean isHostingLobby = false;
    private boolean partnerJoinedLobby = false;
    private boolean iRequestedRematch = false;
    private boolean partnerRequestedRematch = false;
    private int hostSeriesWins = 0;
    private int guestSeriesWins = 0;
    private String hostedCode = "";
    private String hostedIp = "";
    private int hostedPort = RoomProtocol.DEFAULT_TCP_PORT;
    private String partnerDisplayName = "Eşin";
    private int partnerDisplaySkin = CharacterSkin.MIRA.id;

    // Live discovered rooms map (keyed by ip:port)
    private final Map<String, RoomSession.DiscoveredRoom> discoveredRooms = new LinkedHashMap<>();
    private LinearLayout discoveredRoomsContainer;
    private TextView hostStatusText;
    private Button hostStartBtn;
    private TextView rematchStatusText;
    private Button rematchActionBtn;

    private final Random seedRng = new Random();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        enterImmersiveMode();

        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        loadPrefs();

        soundEngine = new SoundEngine();
        soundEngine.sfxEnabled = sfxEnabled;
        soundEngine.musicEnabled = musicEnabled;

        roomSession = new RoomSession(this);
        roomSession.setListener(this);

        rootContainer = new FrameLayout(this);
        rootContainer.setBackgroundColor(0xFF070B17);

        gameView = new GameView(this, soundEngine);
        gameView.setCallback(this);
        gameView.vibrationEnabled = vibrationEnabled;
        gameView.setRejumpEnabled(rejumpEnabled);
        gameView.setVisibility(View.GONE);

        overlayContainer = new FrameLayout(this);

        rootContainer.addView(gameView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        rootContainer.addView(overlayContainer, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        setContentView(rootContainer);
        showHomeScreen();
    }

    @Override
    protected void onResume() {
        super.onResume();
        enterImmersiveMode();
        soundEngine.start();
        if (inGame && gameView != null) {
            gameView.setPaused(false);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (inGame && gameView != null) {
            gameView.setPaused(true);
        }
        soundEngine.stop();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (gameView != null) gameView.stopLoop();
        if (roomSession != null) roomSession.close();
        if (soundEngine != null) soundEngine.stop();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (inGame) {
            onRequestPauseMenu();
        } else if (inRoomLobby) {
            roomSession.close();
            inRoomLobby = false;
            showHomeScreen();
        } else {
            super.onBackPressed();
        }
    }

    @SuppressWarnings("deprecation")
    private void enterImmersiveMode() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            android.view.WindowInsetsController ctrl = getWindow().getInsetsController();
            if (ctrl != null) {
                ctrl.hide(android.view.WindowInsets.Type.statusBars()
                        | android.view.WindowInsets.Type.navigationBars());
                ctrl.setSystemBarsBehavior(
                        android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            View decor = getWindow().getDecorView();
            decor.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    private void loadPrefs() {
        playerName = prefs.getString("name", "Oyuncu");
        selectedSkinId = prefs.getInt("skin", CharacterSkin.HAROLD.id);
        selectedMatchModeId = prefs.getInt("mode", MatchMode.CLASSIC_DUEL.id);
        sfxEnabled = prefs.getBoolean("sfx", true);
        musicEnabled = prefs.getBoolean("music", true);
        vibrationEnabled = prefs.getBoolean("vib", true);
        rejumpEnabled = prefs.getBoolean("rejump", true);
        bestSoloFloor = prefs.getInt("best_floor", 0);
        bestSoloScore = prefs.getInt("best_score", 0);
        bestSoloCombo = prefs.getInt("best_combo", 0);
    }

    private void savePrefs() {
        prefs.edit()
                .putString("name", playerName)
                .putInt("skin", selectedSkinId)
                .putInt("mode", selectedMatchModeId)
                .putBoolean("sfx", sfxEnabled)
                .putBoolean("music", musicEnabled)
                .putBoolean("vib", vibrationEnabled)
                .putBoolean("rejump", rejumpEnabled)
                .putInt("best_floor", bestSoloFloor)
                .putInt("best_score", bestSoloScore)
                .putInt("best_combo", bestSoloCombo)
                .apply();
    }

    // ==================== HOME SCREEN ====================

    private void showHomeScreen() {
        inGame = false;
        inRoomLobby = false;
        partnerJoinedLobby = false;
        gameView.stopLoop();
        gameView.setVisibility(View.GONE);
        overlayContainer.setVisibility(View.VISIBLE);
        overlayContainer.removeAllViews();

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackground(makeGradient(0xFF0A1026, 0xFF151E3F, 0));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(20), dp(46), dp(20), dp(32));

        // Neon Hero Header
        TextView badge = makePillText("1:1 ORİJİNAL FİZİK  •  HD MOD", 0xFF0F172A, 0xFF38BDF8, 11);
        root.addView(badge, wrapParams(0, 0, 0, dp(8)));

        TextView title = new TextView(this);
        title.setText("ICY TOWER DUO");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        title.setShadowLayer(12f, 0f, 4f, 0xFF38BDF8);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Oda kur, eşinle aynı kulede canlı Split-Screen kapış!");
        subtitle.setTextColor(0xFF94A3B8);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        subtitle.setGravity(Gravity.CENTER);
        root.addView(subtitle, wrapParams(0, dp(4), 0, dp(18)));

        // Profile & Character Card
        LinearLayout profileCard = makeCard(0xFF131C36, 0xFF283A66);
        profileCard.addView(makeSectionLabel("PROFİL & KARAKTER SEÇİMİ"));

        EditText nameInput = new EditText(this);
        nameInput.setText(playerName);
        nameInput.setHint("İsmin (ör. Timur)");
        nameInput.setHintTextColor(0xFF64748B);
        nameInput.setTextColor(0xFFFFFFFF);
        nameInput.setSingleLine(true);
        nameInput.setPadding(dp(14), dp(10), dp(14), dp(10));
        nameInput.setBackground(makeRoundedBg(0xFF0B1120, 0xFF334155, dp(10)));
        nameInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override
            public void afterTextChanged(Editable s) {
                String txt = s.toString().trim();
                playerName = txt.isEmpty() ? "Oyuncu" : txt;
                savePrefs();
            }
        });
        profileCard.addView(nameInput, matchWrapParams(0, dp(8), 0, dp(12)));

        // Character row (4 skins)
        LinearLayout skinRow = new LinearLayout(this);
        skinRow.setOrientation(LinearLayout.HORIZONTAL);
        CharacterSkin[] allSkins = CharacterSkin.values();
        Button[] skinButtons = new Button[allSkins.length];
        for (int i = 0; i < allSkins.length; i++) {
            CharacterSkin sk = allSkins[i];
            Button sb = new Button(this);
            sb.setText(sk.displayName);
            sb.setAllCaps(false);
            sb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            sb.setTypeface(Typeface.DEFAULT_BOLD);
            sb.setPadding(dp(4), dp(10), dp(4), dp(10));
            skinButtons[i] = sb;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(i == 0 ? 0 : dp(6), 0, 0, 0);
            skinRow.addView(sb, lp);

            final int id = sk.id;
            sb.setOnClickListener(v -> {
                selectedSkinId = id;
                savePrefs();
                styleSkinButtons(skinButtons, selectedSkinId);
            });
        }
        styleSkinButtons(skinButtons, selectedSkinId);
        profileCard.addView(skinRow);
        root.addView(profileCard, matchWrapParams(0, 0, 0, dp(14)));

        // Main Split-Screen Room Action Buttons
        Button hostBtn = makeHeroButton("ODA KUR  (SPLIT-SCREEN)",
                "Wi-Fi / Hotspot'ta oda aç, eşin tek tıkla katılsın", 0xFF059669, 0xFF34D399);
        hostBtn.setOnClickListener(v -> openHostRoomLobby());
        root.addView(hostBtn, matchWrapParams(0, 0, 0, dp(10)));

        Button joinBtn = makeHeroButton("ODAYA KATIL  (SPLIT-SCREEN)",
                "Eşinin açtığı odayı otomatik bul veya IP ile bağlan", 0xFFDB2777, 0xFFF472B6);
        joinBtn.setOnClickListener(v -> openJoinRoomScreen());
        root.addView(joinBtn, matchWrapParams(0, 0, 0, dp(10)));

        // Secondary Row: Solo Classic + Same-Device Couch Split-Screen
        LinearLayout extraRow = new LinearLayout(this);
        extraRow.setOrientation(LinearLayout.HORIZONTAL);

        Button soloBtn = makeCompactButton("TEK KİŞİLİK", 0xFF1D4ED8, 0xFF38BDF8);
        soloBtn.setOnClickListener(v -> launchSoloGame());
        LinearLayout.LayoutParams lpLeft = new LinearLayout.LayoutParams(0, dp(54), 1f);
        lpLeft.setMargins(0, 0, dp(6), 0);
        extraRow.addView(soloBtn, lpLeft);

        Button couchBtn = makeCompactButton("AYNI EKRANDA 2P", 0xFF6D28D9, 0xFFA855F7);
        couchBtn.setOnClickListener(v -> launchCouchSplitGame());
        LinearLayout.LayoutParams lpRight = new LinearLayout.LayoutParams(0, dp(54), 1f);
        lpRight.setMargins(dp(6), 0, 0, 0);
        extraRow.addView(couchBtn, lpRight);
        root.addView(extraRow, matchWrapParams(0, 0, 0, dp(14)));

        // Personal Best Stats Card
        LinearLayout statsCard = makeCard(0xFF0F172A, 0xFF1E293B);
        String rank = IcyTowerWorld.computeRank(bestSoloFloor, bestSoloCombo);
        statsCard.addView(makeSectionLabel("KİŞİSEL REKORLARIN  •  RÜTBE: " + rank));
        TextView statsLine = new TextView(this);
        statsLine.setText("En Yüksek Kat: " + bestSoloFloor
                + "   |   Skor: " + bestSoloScore
                + "   |   Kombo: " + bestSoloCombo);
        statsLine.setTextColor(0xFFFDE047);
        statsLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        statsLine.setTypeface(Typeface.DEFAULT_BOLD);
        statsCard.addView(statsLine, wrapParams(0, dp(6), 0, 0));
        root.addView(statsCard, matchWrapParams(0, 0, 0, dp(14)));

        // Quick Toggles Bar (Rejump, SFX, Music, Vibration)
        LinearLayout toggleRow = new LinearLayout(this);
        toggleRow.setOrientation(LinearLayout.HORIZONTAL);
        toggleRow.addView(makeToggleChip("Rejump", rejumpEnabled, v -> {
            rejumpEnabled = !rejumpEnabled;
            gameView.setRejumpEnabled(rejumpEnabled);
            savePrefs();
            showHomeScreen();
        }), equalWeightParams(0));
        toggleRow.addView(makeToggleChip("Müzik", musicEnabled, v -> {
            musicEnabled = !musicEnabled;
            soundEngine.musicEnabled = musicEnabled;
            savePrefs();
            showHomeScreen();
        }), equalWeightParams(dp(6)));
        toggleRow.addView(makeToggleChip("Efekt", sfxEnabled, v -> {
            sfxEnabled = !sfxEnabled;
            soundEngine.sfxEnabled = sfxEnabled;
            savePrefs();
            showHomeScreen();
        }), equalWeightParams(dp(6)));
        toggleRow.addView(makeToggleChip("Titreşim", vibrationEnabled, v -> {
            vibrationEnabled = !vibrationEnabled;
            gameView.vibrationEnabled = vibrationEnabled;
            savePrefs();
            showHomeScreen();
        }), equalWeightParams(dp(6)));
        root.addView(toggleRow, matchWrapParams(0, 0, 0, 0));

        scroll.addView(root);
        overlayContainer.addView(scroll);
    }

    private void styleSkinButtons(Button[] btns, int activeId) {
        CharacterSkin[] skins = CharacterSkin.values();
        for (int i = 0; i < btns.length; i++) {
            boolean sel = (skins[i].id == activeId);
            btns[i].setBackground(makeRoundedBg(
                    sel ? skins[i].bodyColor : 0xFF0B1120,
                    sel ? 0xFFFFFFFF : skins[i].bodyColor,
                    dp(10)));
            btns[i].setTextColor(sel ? 0xFF070B17 : 0xFFE2E8F0);
        }
    }

    // ==================== HOST ROOM LOBBY ====================

    private void openHostRoomLobby() {
        inRoomLobby = true;
        isHostingLobby = true;
        partnerJoinedLobby = false;
        hostSeriesWins = 0;
        guestSeriesWins = 0;
        hostedCode = "....";
        hostedIp = RoomProtocol.getLocalIpv4Address();

        renderHostLobbyUi();
        roomSession.startHosting(playerName, selectedSkinId, selectedMatchModeId);
    }

    private void renderHostLobbyUi() {
        overlayContainer.setVisibility(View.VISIBLE);
        overlayContainer.removeAllViews();

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackground(makeGradient(0xFF0A1026, 0xFF151E3F, 0));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(20), dp(46), dp(20), dp(28));

        TextView title = new TextView(this);
        title.setText("ODA KURULDU");
        title.setTextColor(0xFF34D399);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title, wrapParams(0, 0, 0, dp(12)));

        // Big Glowing Room Code + IP Card
        LinearLayout codeCard = makeCard(0xFF111C38, 0xFF34D399);
        codeCard.setGravity(Gravity.CENTER_HORIZONTAL);
        codeCard.addView(makeSectionLabel("ODA KODU"));

        TextView codeTv = new TextView(this);
        codeTv.setText(hostedCode);
        codeTv.setTextColor(0xFFFDE047);
        codeTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 44);
        codeTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        codeTv.setLetterSpacing(0.18f);
        codeCard.addView(codeTv, wrapParams(0, dp(4), 0, dp(6)));

        TextView ipTv = new TextView(this);
        ipTv.setText("Wi-Fi / Hotspot IP: " + hostedIp + ":" + hostedPort);
        ipTv.setTextColor(0xFF94A3B8);
        ipTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        codeCard.addView(ipTv);

        TextView tipTv = new TextView(this);
        tipTv.setText("İkiniz aynı Wi-Fi ağında (veya telefon hotspot'unda) olun.\nEşin 'Odaya Katıl' deyince odan otomatik görünecek!");
        tipTv.setTextColor(0xFFCBD5E1);
        tipTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tipTv.setGravity(Gravity.CENTER);
        codeCard.addView(tipTv, wrapParams(0, dp(10), 0, 0));
        root.addView(codeCard, matchWrapParams(0, 0, 0, dp(14)));

        // Match Mode Selector
        LinearLayout modeCard = makeCard(0xFF131C36, 0xFF283A66);
        modeCard.addView(makeSectionLabel("OYUN MODU"));
        MatchMode[] modes = MatchMode.values();
        for (MatchMode m : modes) {
            boolean sel = (m.id == selectedMatchModeId);
            Button mb = new Button(this);
            mb.setText(m.titleTr + "  —  " + m.descTr);
            mb.setAllCaps(false);
            mb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            mb.setTextColor(sel ? 0xFF070B17 : 0xFFE2E8F0);
            mb.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            mb.setBackground(makeRoundedBg(sel ? 0xFF38BDF8 : 0xFF0B1120,
                    sel ? 0xFFFFFFFF : 0xFF334155, dp(10)));
            mb.setPadding(dp(12), dp(10), dp(12), dp(10));
            mb.setOnClickListener(v -> {
                selectedMatchModeId = m.id;
                savePrefs();
                roomSession.updateLocalProfile(playerName, selectedSkinId, selectedMatchModeId);
                renderHostLobbyUi();
            });
            modeCard.addView(mb, matchWrapParams(0, dp(8), 0, 0));
        }
        root.addView(modeCard, matchWrapParams(0, 0, 0, dp(14)));

        // Partner Connection Status
        LinearLayout statusCard = makeCard(0xFF0F172A, partnerJoinedLobby ? 0xFFF472B6 : 0xFF334155);
        hostStatusText = new TextView(this);
        if (partnerJoinedLobby) {
            hostStatusText.setText("✓ " + partnerDisplayName + " ("
                    + CharacterSkin.byId(partnerDisplaySkin).displayName + ") odaya katıldı! Hazır!");
            hostStatusText.setTextColor(0xFF34D399);
        } else {
            hostStatusText.setText("⏳ Eşinin katılması bekleniyor...");
            hostStatusText.setTextColor(0xFFFACC15);
        }
        hostStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        hostStatusText.setTypeface(Typeface.DEFAULT_BOLD);
        hostStatusText.setGravity(Gravity.CENTER);
        statusCard.addView(hostStatusText);
        root.addView(statusCard, matchWrapParams(0, 0, 0, dp(16)));

        // Start Match button (active once partner joins)
        hostStartBtn = makeHeroButton(
                partnerJoinedLobby ? "SPLIT-SCREEN BAŞLAT!" : "EŞİN BEKLENİYOR...",
                partnerJoinedLobby ? "İki ekranda aynı kule 3-2-1 ile başlar" : "Eşin bağlandığında aktif olur",
                partnerJoinedLobby ? 0xFF059669 : 0xFF334155,
                partnerJoinedLobby ? 0xFF34D399 : 0xFF475569);
        hostStartBtn.setEnabled(partnerJoinedLobby);
        hostStartBtn.setOnClickListener(v -> {
            if (!partnerJoinedLobby) return;
            long seed = Math.abs(seedRng.nextLong()) + 1L;
            MatchMode mode = MatchMode.byId(selectedMatchModeId);
            roomSession.sendStartMatch(seed, mode, hostSeriesWins, guestSeriesWins);
            launchRoomSplitMatch(seed, mode, hostSeriesWins, guestSeriesWins);
        });
        root.addView(hostStartBtn, matchWrapParams(0, 0, 0, dp(10)));

        Button backBtn = makeCompactButton("ODAYI KAPAT", 0xFF1E293B, 0xFF64748B);
        backBtn.setOnClickListener(v -> {
            roomSession.close();
            showHomeScreen();
        });
        root.addView(backBtn, matchWrapParams(0, 0, 0, 0));

        scroll.addView(root);
        overlayContainer.addView(scroll);
    }

    // ==================== JOIN ROOM SCREEN ====================

    private void openJoinRoomScreen() {
        inRoomLobby = true;
        isHostingLobby = false;
        partnerJoinedLobby = false;
        discoveredRooms.clear();

        renderJoinRoomUi();
        roomSession.startScanning();
    }

    private void renderJoinRoomUi() {
        overlayContainer.setVisibility(View.VISIBLE);
        overlayContainer.removeAllViews();

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackground(makeGradient(0xFF0A1026, 0xFF151E3F, 0));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(20), dp(46), dp(20), dp(28));

        TextView title = new TextView(this);
        title.setText("ODAYA KATIL");
        title.setTextColor(0xFFF472B6);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title, wrapParams(0, 0, 0, dp(12)));

        // Auto-Discovered Wi-Fi Rooms Card
        LinearLayout scanCard = makeCard(0xFF131C36, 0xFFF472B6);
        scanCard.addView(makeSectionLabel("AYNI WI-FI / HOTSPOT ODALARI (OTOMATİK)"));

        discoveredRoomsContainer = new LinearLayout(this);
        discoveredRoomsContainer.setOrientation(LinearLayout.VERTICAL);
        scanCard.addView(discoveredRoomsContainer, matchWrapParams(0, dp(10), 0, 0));
        refreshDiscoveredRoomsList();
        root.addView(scanCard, matchWrapParams(0, 0, 0, dp(14)));

        // Manual IP Connect Fallback Card
        LinearLayout manualCard = makeCard(0xFF131C36, 0xFF334155);
        manualCard.addView(makeSectionLabel("VEYA IP ADRESİ İLE DOĞRUDAN BAĞLAN"));

        EditText ipInput = new EditText(this);
        ipInput.setHint("Örn: 192.168.1.42");
        ipInput.setHintTextColor(0xFF64748B);
        ipInput.setTextColor(0xFFFFFFFF);
        ipInput.setInputType(InputType.TYPE_CLASS_TEXT);
        ipInput.setSingleLine(true);
        ipInput.setPadding(dp(14), dp(12), dp(14), dp(12));
        ipInput.setBackground(makeRoundedBg(0xFF0B1120, 0xFF475569, dp(10)));
        manualCard.addView(ipInput, matchWrapParams(0, dp(10), 0, dp(10)));

        Button connectBtn = makeCompactButton("IP İLE BAĞLAN", 0xFF0284C7, 0xFF38BDF8);
        connectBtn.setOnClickListener(v -> {
            String raw = ipInput.getText().toString().trim();
            if (raw.isEmpty()) {
                Toast.makeText(this, "Lütfen oda sahibinin IP adresini gir", Toast.LENGTH_SHORT).show();
                return;
            }
            String host = raw;
            int port = RoomProtocol.DEFAULT_TCP_PORT;
            if (raw.contains(":")) {
                String[] parts = raw.split(":");
                host = parts[0].trim();
                try {
                    port = Integer.parseInt(parts[1].trim());
                } catch (NumberFormatException ignored) {
                }
            }
            roomSession.joinRoom(host, port, "", playerName, selectedSkinId);
            Toast.makeText(this, "Bağlanılıyor: " + host + "...", Toast.LENGTH_SHORT).show();
        });
        manualCard.addView(connectBtn, matchWrapParams(0, 0, 0, 0));
        root.addView(manualCard, matchWrapParams(0, 0, 0, dp(16)));

        Button backBtn = makeCompactButton("GERİ DÖN", 0xFF1E293B, 0xFF64748B);
        backBtn.setOnClickListener(v -> {
            roomSession.close();
            showHomeScreen();
        });
        root.addView(backBtn, matchWrapParams(0, 0, 0, 0));

        scroll.addView(root);
        overlayContainer.addView(scroll);
    }

    private void refreshDiscoveredRoomsList() {
        if (discoveredRoomsContainer == null) return;
        discoveredRoomsContainer.removeAllViews();

        if (discoveredRooms.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("🔍 Ağ taranıyor... Eşin 'Oda Kur' dediğinde odası burada hemen belirecek.");
            empty.setTextColor(0xFF94A3B8);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            empty.setPadding(dp(4), dp(8), dp(4), dp(8));
            discoveredRoomsContainer.addView(empty);
            return;
        }

        for (RoomSession.DiscoveredRoom r : discoveredRooms.values()) {
            MatchMode m = MatchMode.byId(r.matchModeId);
            Button cardBtn = makeHeroButton(
                    r.hostName + "'ın Odası  •  [" + r.roomCode + "]",
                    m.titleTr + "  •  " + r.hostIp + "  —  KATILMAK İÇİN DOKUN!",
                    0xFF059669, 0xFF34D399);
            cardBtn.setOnClickListener(v -> {
                roomSession.stopScanning();
                roomSession.joinRoom(r.hostIp, r.port, r.roomCode, playerName, selectedSkinId);
                Toast.makeText(this, "Odaya bağlanılıyor...", Toast.LENGTH_SHORT).show();
            });
            discoveredRoomsContainer.addView(cardBtn, matchWrapParams(0, 0, 0, dp(8)));
        }
    }

    private void renderGuestWaitingLobby() {
        overlayContainer.setVisibility(View.VISIBLE);
        overlayContainer.removeAllViews();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(24), dp(24), dp(24), dp(24));
        root.setBackground(makeGradient(0xFF0A1026, 0xFF151E3F, 0));

        LinearLayout card = makeCard(0xFF131C36, 0xFF34D399);
        card.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView ok = new TextView(this);
        ok.setText("✓ ODAYA BAĞLANDIN!");
        ok.setTextColor(0xFF34D399);
        ok.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        ok.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(ok, wrapParams(0, 0, 0, dp(10)));

        TextView info = new TextView(this);
        MatchMode mode = MatchMode.byId(selectedMatchModeId);
        info.setText("Oda Kodu: " + hostedCode
                + "\nOda Sahibi: " + partnerDisplayName
                + "\nMod: " + mode.titleTr
                + "\n\n⏳ " + partnerDisplayName + " oyunu başlattığında Split-Screen hemen açılacak!");
        info.setTextColor(0xFFE2E8F0);
        info.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        info.setGravity(Gravity.CENTER);
        card.addView(info, wrapParams(0, 0, 0, dp(18)));

        Button leaveBtn = makeCompactButton("ODADAN AYRIL", 0xFF991B1B, 0xFFF87171);
        leaveBtn.setOnClickListener(v -> {
            roomSession.close();
            showHomeScreen();
        });
        card.addView(leaveBtn, matchWrapParams(0, 0, 0, 0));

        root.addView(card, matchWrapParams(0, 0, 0, 0));
        overlayContainer.addView(root);
    }

    // ==================== GAME LAUNCHERS ====================

    private void launchSoloGame() {
        inGame = true;
        inRoomLobby = false;
        overlayContainer.removeAllViews();
        overlayContainer.setVisibility(View.GONE);
        gameView.setVisibility(View.VISIBLE);
        long seed = Math.abs(seedRng.nextLong()) + 1L;
        gameView.startSolo(seed, playerName, CharacterSkin.byId(selectedSkinId));
    }

    private void launchRoomSplitMatch(long seed, MatchMode mode, int hWins, int gWins) {
        inGame = true;
        inRoomLobby = false;
        iRequestedRematch = false;
        partnerRequestedRematch = false;
        hostSeriesWins = hWins;
        guestSeriesWins = gWins;
        selectedMatchModeId = mode.id;

        overlayContainer.removeAllViews();
        overlayContainer.setVisibility(View.GONE);
        gameView.setVisibility(View.VISIBLE);

        int myWins = roomSession.isHost() ? hWins : gWins;
        int partnerWins = roomSession.isHost() ? gWins : hWins;
        gameView.startRoomSplitScreen(seed, mode, roomSession,
                playerName, CharacterSkin.byId(selectedSkinId), myWins, partnerWins);
    }

    private void launchCouchSplitGame() {
        inGame = true;
        inRoomLobby = false;
        overlayContainer.removeAllViews();
        overlayContainer.setVisibility(View.GONE);
        gameView.setVisibility(View.VISIBLE);

        long seed = Math.abs(seedRng.nextLong()) + 1L;
        CharacterSkin s1 = CharacterSkin.byId(selectedSkinId);
        CharacterSkin s2 = CharacterSkin.byId((selectedSkinId + 1) % CharacterSkin.values().length);
        gameView.startCouchSplitScreen(seed, MatchMode.byId(selectedMatchModeId),
                playerName, s1, "Eşin", s2);
    }

    // ==================== ROOM SESSION CALLBACKS ====================

    @Override
    public void onRoomHosted(String roomCode, String localIp, int tcpPort) {
        this.hostedCode = roomCode;
        this.hostedIp = localIp;
        this.hostedPort = tcpPort;
        if (inRoomLobby && isHostingLobby) {
            renderHostLobbyUi();
        }
    }

    @Override
    public void onRoomDiscovered(RoomSession.DiscoveredRoom room) {
        discoveredRooms.put(room.hostIp + ":" + room.port, room);
        if (inRoomLobby && !isHostingLobby && !partnerJoinedLobby) {
            refreshDiscoveredRoomsList();
        }
    }

    @Override
    public void onPartnerConnected(String partnerName, int partnerSkin, String roomCode, int matchModeId) {
        this.partnerJoinedLobby = true;
        this.partnerDisplayName = partnerName;
        this.partnerDisplaySkin = partnerSkin;
        this.hostedCode = roomCode;
        this.selectedMatchModeId = matchModeId;
        soundEngine.playCountdown(true);

        if (roomSession.isHost()) {
            renderHostLobbyUi();
        } else {
            renderGuestWaitingLobby();
        }
    }

    @Override
    public void onLobbyUpdated(String partnerName, int partnerSkin, int matchModeId) {
        this.partnerDisplayName = partnerName;
        this.partnerDisplaySkin = partnerSkin;
        if (!roomSession.isHost()) {
            this.selectedMatchModeId = matchModeId;
            if (inRoomLobby) renderGuestWaitingLobby();
        } else {
            if (inRoomLobby) renderHostLobbyUi();
        }
    }

    @Override
    public void onMatchStart(long towerSeed, MatchMode mode, int hostWins, int guestWins) {
        launchRoomSplitMatch(towerSeed, mode, hostWins, guestWins);
    }

    @Override
    public void onPartnerState(JSONObject statePacket) {
        // State is already applied directly into roomSession.getPartnerState()
    }

    @Override
    public void onPartnerRematchRequested() {
        partnerRequestedRematch = true;
        if (rematchStatusText != null) {
            rematchStatusText.setText("🔥 " + partnerDisplayName + " tekrar oynamak istiyor!");
            rematchStatusText.setTextColor(0xFF34D399);
        }
        if (roomSession.isHost() && iRequestedRematch) {
            startHostRematchNow();
        }
    }

    @Override
    public void onDisconnected(String reason) {
        Toast.makeText(this, reason, Toast.LENGTH_LONG).show();
        showHomeScreen();
    }

    @Override
    public void onError(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        if (!inGame) {
            showHomeScreen();
        }
    }

    private void startHostRematchNow() {
        long seed = Math.abs(seedRng.nextLong()) + 1L;
        MatchMode mode = MatchMode.byId(selectedMatchModeId);
        roomSession.sendStartMatch(seed, mode, hostSeriesWins, guestSeriesWins);
        launchRoomSplitMatch(seed, mode, hostSeriesWins, guestSeriesWins);
    }

    // ==================== GAMEVIEW CALLBACKS ====================

    @Override
    public void onSoloGameOver(int finalFloor, int finalScore, int bestCombo) {
        boolean newRecord = false;
        if (finalFloor > bestSoloFloor) { bestSoloFloor = finalFloor; newRecord = true; }
        if (finalScore > bestSoloScore) { bestSoloScore = finalScore; newRecord = true; }
        if (bestCombo > bestSoloCombo) { bestSoloCombo = bestCombo; newRecord = true; }
        if (newRecord) savePrefs();

        showResultOverlay(
                newRecord ? "🏆 YENİ REKOR!" : "OYUN BİTTİ",
                newRecord ? 0xFFFDE047 : 0xFF38BDF8,
                "Kat: " + finalFloor + "   •   Skor: " + finalScore + "\nEn Uzun Kombo: " + bestCombo + " kat",
                "TEKRAR OYNA",
                v -> launchSoloGame(),
                "ANA MENÜ",
                v -> showHomeScreen(),
                false
        );
    }

    @Override
    public void onRoomMatchFinished(boolean iWon, boolean isDraw, String headline,
                                    int myFloor, int myScore, int myBestCombo,
                                    int partnerFloor, int partnerScore, int partnerBestCombo) {
        if (!isDraw) {
            if (roomSession.isHost()) {
                if (iWon) hostSeriesWins++; else guestSeriesWins++;
            } else {
                if (iWon) guestSeriesWins++; else hostSeriesWins++;
            }
        }

        int mySeries = roomSession.isHost() ? hostSeriesWins : guestSeriesWins;
        int pSeries = roomSession.isHost() ? guestSeriesWins : hostSeriesWins;

        String summary = "SERİ SKORU:  " + playerName + "  " + mySeries + " - " + pSeries + "  " + partnerDisplayName
                + "\n\n"
                + playerName + ":  Kat " + myFloor + "  •  " + myScore + "p  •  Kombo " + myBestCombo
                + "\n"
                + partnerDisplayName + ":  Kat " + partnerFloor + "  •  " + partnerScore + "p  •  Kombo " + partnerBestCombo;

        showResultOverlay(
                headline,
                isDraw ? 0xFFFACC15 : (iWon ? 0xFF34D399 : 0xFFF472B6),
                summary,
                roomSession.isHost() ? "TEKRAR OYNA (YENİ KULE)" : "TEKRAR OYNA İSTE",
                v -> {
                    iRequestedRematch = true;
                    if (roomSession.isHost()) {
                        startHostRematchNow();
                    } else {
                        roomSession.sendRematchRequest();
                        if (rematchStatusText != null) {
                            rematchStatusText.setText("⏳ Oda sahibinin başlatması bekleniyor...");
                            rematchStatusText.setTextColor(0xFFFACC15);
                        }
                        if (rematchActionBtn != null) rematchActionBtn.setEnabled(false);
                    }
                },
                "ODADAN ÇIK",
                v -> {
                    roomSession.close();
                    showHomeScreen();
                },
                true
        );
    }

    @Override
    public void onCouchMatchFinished(String winnerTitle,
                                     int p1Floor, int p1Score, int p1Combo,
                                     int p2Floor, int p2Score, int p2Combo) {
        String summary = playerName + ":  Kat " + p1Floor + "  •  " + p1Score + "p  •  Kombo " + p1Combo
                + "\nEşin:  Kat " + p2Floor + "  •  " + p2Score + "p  •  Kombo " + p2Combo;
        showResultOverlay(
                winnerTitle, 0xFFFDE047, summary,
                "TEKRAR KAPIŞ", v -> launchCouchSplitGame(),
                "ANA MENÜ", v -> showHomeScreen(),
                false
        );
    }

    @Override
    public void onRequestPauseMenu() {
        if (!inGame) return;
        gameView.setPaused(true);

        overlayContainer.setVisibility(View.VISIBLE);
        overlayContainer.removeAllViews();

        FrameLayout dim = new FrameLayout(this);
        dim.setBackgroundColor(0xCC070B17);
        dim.setPadding(dp(24), dp(24), dp(24), dp(24));

        LinearLayout card = makeCard(0xFF131C36, 0xFF38BDF8);
        card.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView title = new TextView(this);
        title.setText("DURAKLATILDI");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title, wrapParams(0, 0, 0, dp(16)));

        Button resume = makeCompactButton("DEVAM ET", 0xFF059669, 0xFF34D399);
        resume.setOnClickListener(v -> {
            overlayContainer.removeAllViews();
            overlayContainer.setVisibility(View.GONE);
            gameView.setPaused(false);
        });
        card.addView(resume, matchWrapParams(0, 0, 0, dp(10)));

        Button toggleMusic = makeCompactButton(
                musicEnabled ? "MÜZİK: AÇIK" : "MÜZİK: KAPALI", 0xFF1E293B, 0xFF38BDF8);
        toggleMusic.setOnClickListener(v -> {
            musicEnabled = !musicEnabled;
            soundEngine.musicEnabled = musicEnabled;
            savePrefs();
            toggleMusic.setText(musicEnabled ? "MÜZİK: AÇIK" : "MÜZİK: KAPALI");
        });
        card.addView(toggleMusic, matchWrapParams(0, 0, 0, dp(10)));

        Button quit = makeCompactButton("ANA MENÜYE DÖN", 0xFF991B1B, 0xFFF87171);
        quit.setOnClickListener(v -> {
            roomSession.close();
            showHomeScreen();
        });
        card.addView(quit, matchWrapParams(0, 0, 0, 0));

        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        dim.addView(card, flp);
        overlayContainer.addView(dim);
    }

    @Override
    public void onRequestOrientationToggle() {
        int current = getResources().getConfiguration().orientation;
        if (current == android.content.res.Configuration.ORIENTATION_LANDSCAPE) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
    }

    private void showResultOverlay(String headline, int headlineColor, String bodyText,
                                   String primaryLabel, View.OnClickListener primaryAction,
                                   String secondaryLabel, View.OnClickListener secondaryAction,
                                   boolean showRematchStatus) {
        overlayContainer.setVisibility(View.VISIBLE);
        overlayContainer.removeAllViews();

        FrameLayout dim = new FrameLayout(this);
        dim.setBackgroundColor(0xCC070B17);
        dim.setPadding(dp(22), dp(22), dp(22), dp(22));

        LinearLayout card = makeCard(0xFF131C36, headlineColor);
        card.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView head = new TextView(this);
        head.setText(headline);
        head.setTextColor(headlineColor);
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        head.setGravity(Gravity.CENTER);
        card.addView(head, wrapParams(0, 0, 0, dp(12)));

        TextView body = new TextView(this);
        body.setText(bodyText);
        body.setTextColor(0xFFE2E8F0);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        body.setGravity(Gravity.CENTER);
        body.setLineSpacing(dp(4), 1f);
        card.addView(body, wrapParams(0, 0, 0, dp(14)));

        if (showRematchStatus) {
            rematchStatusText = new TextView(this);
            rematchStatusText.setText(partnerRequestedRematch
                    ? ("🔥 " + partnerDisplayName + " tekrar oynamak istiyor!")
                    : "Aynı odadasınız — hemen yeni kuleye geçebilirsiniz!");
            rematchStatusText.setTextColor(partnerRequestedRematch ? 0xFF34D399 : 0xFF94A3B8);
            rematchStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            rematchStatusText.setGravity(Gravity.CENTER);
            card.addView(rematchStatusText, wrapParams(0, 0, 0, dp(12)));
        } else {
            rematchStatusText = null;
        }

        rematchActionBtn = makeCompactButton(primaryLabel, 0xFF059669, 0xFF34D399);
        rematchActionBtn.setOnClickListener(primaryAction);
        card.addView(rematchActionBtn, matchWrapParams(0, 0, 0, dp(10)));

        Button sec = makeCompactButton(secondaryLabel, 0xFF1E293B, 0xFF64748B);
        sec.setOnClickListener(secondaryAction);
        card.addView(sec, matchWrapParams(0, 0, 0, 0));

        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        dim.addView(card, flp);
        overlayContainer.addView(dim);
    }

    // ==================== UI BUILDER HELPERS ====================

    private LinearLayout makeCard(int fillColor, int borderColor) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(makeRoundedBg(fillColor, borderColor, dp(16)));
        return card;
    }

    private TextView makeSectionLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(0xFF94A3B8);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setLetterSpacing(0.08f);
        return tv;
    }

    private TextView makePillText(String text, int bg, int border, int sp) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(border);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(dp(12), dp(5), dp(12), dp(5));
        tv.setBackground(makeRoundedBg(bg, border, dp(20)));
        return tv;
    }

    private Button makeHeroButton(String title, String subtitle, int bg, int border) {
        Button b = new Button(this);
        b.setText(title + "\n" + subtitle);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setPadding(dp(16), dp(14), dp(16), dp(14));
        b.setBackground(makeRoundedBg(bg, border, dp(14)));
        return b;
    }

    private Button makeCompactButton(String title, int bg, int border) {
        Button b = new Button(this);
        b.setText(title);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setPadding(dp(12), dp(12), dp(12), dp(12));
        b.setBackground(makeRoundedBg(bg, border, dp(12)));
        return b;
    }

    private Button makeToggleChip(String label, boolean on, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText((on ? "✓ " : "✕ ") + label);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(on ? 0xFF070B17 : 0xFF94A3B8);
        b.setBackground(makeRoundedBg(on ? 0xFF38BDF8 : 0xFF0F172A,
                on ? 0xFFFFFFFF : 0xFF334155, dp(10)));
        b.setPadding(dp(4), dp(8), dp(4), dp(8));
        b.setOnClickListener(click);
        return b;
    }

    private GradientDrawable makeRoundedBg(int fill, int stroke, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(radiusPx);
        d.setStroke(dp(1.5f), stroke);
        return d;
    }

    private GradientDrawable makeGradient(int top, int bottom, int radiusPx) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        d.setCornerRadius(radiusPx);
        return d;
    }

    private LinearLayout.LayoutParams wrapParams(int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(l, t, r, b);
        return lp;
    }

    private LinearLayout.LayoutParams matchWrapParams(int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(l, t, r, b);
        return lp;
    }

    private LinearLayout.LayoutParams equalWeightParams(int leftMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1f);
        lp.setMargins(leftMargin, 0, 0, 0);
        return lp;
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}

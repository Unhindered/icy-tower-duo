package com.icytower.duo.engine;

/**
 * Match modes for Split-Screen Room multiplayer.
 */
public enum MatchMode {
    CLASSIC_DUEL(0, "Klasik Düello", "Ayakta kalan veya en yüksek skoru yapan kazanır", 0, 0),
    RACE_100(1, "100 Kat Yarışı", "100. kata ilk ulaşan kazanır!", 100, 0),
    SCORE_BLITZ(2, "2 Dk Skor Kapışması", "2 dakikada en yüksek skoru toplayan kazanır", 0, 120);

    public final int id;
    public final String titleTr;
    public final String descTr;
    public final int targetFloor;
    public final int timeLimitSec;

    MatchMode(int id, String titleTr, String descTr, int targetFloor, int timeLimitSec) {
        this.id = id;
        this.titleTr = titleTr;
        this.descTr = descTr;
        this.targetFloor = targetFloor;
        this.timeLimitSec = timeLimitSec;
    }

    public static MatchMode byId(int id) {
        MatchMode[] all = values();
        if (id < 0 || id >= all.length) return CLASSIC_DUEL;
        return all[id];
    }
}

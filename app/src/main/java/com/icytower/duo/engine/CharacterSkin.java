package com.icytower.duo.engine;

/**
 * Playable characters for Solo & Couple Split-Screen modes.
 */
public enum CharacterSkin {
    HAROLD(
            0, "Harold",
            0xFF22C55E, // emerald hoodie
            0xFF38BDF8, // iconic big cyan beanie
            0xFFFDE047, // beanie stripe / pom
            0xFFFFDBB5, // skin
            0xFFEF4444, // red sneakers
            0xFF38BDF8, // trail primary
            0xFFFDE047  // trail secondary
    ),
    MIRA(
            1, "Mira",
            0xFFEC4899, // vibrant pink hoodie
            0xFFA855F7, // purple hair / ribbon
            0xFFFDE047, // golden star headband
            0xFFFFE0C2, // skin
            0xFFF8FAFC, // white-gold sneakers
            0xFFF472B6, // trail primary
            0xFFFDE047  // trail secondary
    ),
    DISCO_DAVE(
            2, "Disco Dave",
            0xFF8B5CF6, // neon purple jacket
            0xFFF59E0B, // golden disco afro
            0xFF22D3EE, // funky shades glow
            0xFFD99B66, // skin
            0xFFF43F5E, // hot red shoes
            0xFFC084FC, // trail primary
            0xFF22D3EE  // trail secondary
    ),
    FROSTY_CAT(
            3, "Frosty",
            0xFF06B6D4, // icy cyan parka
            0xFFF1F5F9, // snow-cat hood with ears
            0xFFF472B6, // cozy pink scarf
            0xFFFFFFFF, // cat face
            0xFF3B82F6, // blue boots
            0xFF67E8F9, // trail primary
            0xFFFFFFFF  // trail secondary
    );

    public final int id;
    public final String displayName;
    public final int bodyColor;
    public final int hatColor;
    public final int accentColor;
    public final int faceColor;
    public final int shoeColor;
    public final int trailPrimary;
    public final int trailSecondary;

    CharacterSkin(int id, String displayName,
                  int bodyColor, int hatColor, int accentColor,
                  int faceColor, int shoeColor,
                  int trailPrimary, int trailSecondary) {
        this.id = id;
        this.displayName = displayName;
        this.bodyColor = bodyColor;
        this.hatColor = hatColor;
        this.accentColor = accentColor;
        this.faceColor = faceColor;
        this.shoeColor = shoeColor;
        this.trailPrimary = trailPrimary;
        this.trailSecondary = trailSecondary;
    }

    public static CharacterSkin byId(int id) {
        CharacterSkin[] all = values();
        if (id < 0 || id >= all.length) return HAROLD;
        return all[id];
    }
}

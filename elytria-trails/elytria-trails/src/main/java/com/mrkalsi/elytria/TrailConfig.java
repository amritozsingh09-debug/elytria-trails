package com.mrkalsi.elytria;

/** All tunables in one place. Colour is ARGB-free RGB floats so a config screen can be added later. */
public final class TrailConfig {
    public static float r = 1f, g = 1f, b = 1f;     // default white (change later via config/command)
    public static float baseAlpha = 0.65f;
    public static float width = 0.22f;               // half-width at the head, in blocks
    public static int lifetimeTicks = 24;            // how long a point lives = trail length + fade-out time
    public static int subdivisions = 4;              // curve smoothness (segments per sample pair)
    public static int maxPointsPerRibbon = 40;       // hard cap, keeps it cheap
    public static double minPointSpacing = 0.15;     // skip points closer than this

    private TrailConfig() {}
}

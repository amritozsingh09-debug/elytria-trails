package com.mrkalsi.elytria;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/** Owns the ribbons and feeds them each client tick. */
public final class TrailManager {

    // Per-ribbon: sideways offset, vertical offset, backward offset, and twist (tilts the ribbon plane).
    private static final double[][] RIBBONS = {
        //  right,  up,   back, twist(rad)
        {  0.90,  0.15, 0.25,  0.6 },   // right wingtip
        { -0.90,  0.15, 0.25, -0.6 },   // left wingtip
        {  0.40, -0.10, 0.30,  1.2 },   // lower right
        { -0.40, -0.10, 0.30, -1.2 },   // lower left
    };

    public static final RibbonTrail[] TRAILS = new RibbonTrail[RIBBONS.length];
    static { for (int i = 0; i < TRAILS.length; i++) TRAILS[i] = new RibbonTrail(); }

    private TrailManager() {}

    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        for (RibbonTrail t : TRAILS) t.tick();               // always age -> fade-out when you stop
        if (p == null) { for (RibbonTrail t : TRAILS) t.clear(); return; }
        if (!p.isFallFlying()) return;                        // only emit points while gliding

        Vec3 vel = p.getDeltaMovement();
        Vec3 fwd = vel.lengthSqr() > 1.0E-4 ? vel.normalize() : p.getLookAngle();
        Vec3 up0 = new Vec3(0, 1, 0);
        Vec3 right = fwd.cross(up0);
        if (right.lengthSqr() < 1.0E-6) right = new Vec3(1, 0, 0); // flying straight up/down
        right = right.normalize();
        Vec3 up = right.cross(fwd).normalize();

        double bx = p.getX(), by = p.getY() + p.getBbHeight() * 0.5, bz = p.getZ();

        for (int i = 0; i < RIBBONS.length; i++) {
            double[] r = RIBBONS[i];
            double px = bx + right.x * r[0] + up.x * r[1] - fwd.x * r[2];
            double py = by + right.y * r[0] + up.y * r[1] - fwd.y * r[2];
            double pz = bz + right.z * r[0] + up.z * r[1] - fwd.z * r[2];
            double c = Math.cos(r[3]), s = Math.sin(r[3]);
            // width direction = right tilted toward up by the twist angle -> real 3D ribbons, not flat sheets
            TRAILS[i].addPoint(px, py, pz,
                right.x * c + up.x * s, right.y * c + up.y * s, right.z * c + up.z * s);
        }
    }
}

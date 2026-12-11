package com.mrkalsi.elytria;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * One ribbon: a short history of points, each with a "side" vector (the ribbon's width direction).
 * Pure math, no Minecraft classes, so it survives rendering-API changes between versions.
 */
public final class RibbonTrail {

    /** Receives the ribbon as a triangle strip: vertices come in (left, right, left, right...) order. */
    public interface Sink {
        void vertex(double x, double y, double z, float r, float g, float b, float a);
    }

    private static final class Node {
        final double x, y, z, sx, sy, sz;
        int age;
        Node(double x, double y, double z, double sx, double sy, double sz) {
            this.x = x; this.y = y; this.z = z; this.sx = sx; this.sy = sy; this.sz = sz;
        }
    }

    private final ArrayDeque<Node> nodes = new ArrayDeque<>(); // first = newest

    public boolean isEmpty() { return nodes.isEmpty(); }

    public void clear() { nodes.clear(); }

    /** Call once per client tick while flying. */
    public void addPoint(double x, double y, double z, double sx, double sy, double sz) {
        Node last = nodes.peekFirst();
        if (last != null) {
            double dx = x - last.x, dy = y - last.y, dz = z - last.z;
            if (dx * dx + dy * dy + dz * dz < TrailConfig.minPointSpacing * TrailConfig.minPointSpacing) return;
        }
        nodes.addFirst(new Node(x, y, z, sx, sy, sz));
        while (nodes.size() > TrailConfig.maxPointsPerRibbon) nodes.removeLast();
    }

    /** Call once per client tick ALWAYS (flying or not): ages points so the trail fades after you land/stop. */
    public void tick() {
        for (Iterator<Node> it = nodes.iterator(); it.hasNext(); ) {
            if (++it.next().age > TrailConfig.lifetimeTicks) it.remove();
        }
    }

    /** Emits the smoothed ribbon. partial = frame partial tick (0..1). */
    public void emit(float partial, Sink sink) {
        if (nodes.size() < 2) return;
        List<Node> n = new ArrayList<>(nodes);
        int sub = Math.max(1, TrailConfig.subdivisions);
        float life = TrailConfig.lifetimeTicks;

        int count = (n.size() - 1) * sub + 1;
        int idx = 0;
        for (int i = 0; i < n.size() - 1; i++) {
            Node p0 = n.get(Math.max(i - 1, 0));
            Node p1 = n.get(i);
            Node p2 = n.get(i + 1);
            Node p3 = n.get(Math.min(i + 2, n.size() - 1));
            for (int s = 0; s < sub; s++) {
                float t = s / (float) sub;
                write(sink, p0, p1, p2, p3, t, partial, life, idx++, count);
            }
        }
        Node last = n.get(n.size() - 1);
        write(sink, last, last, last, last, 0f, partial, life, idx, count);
    }

    private void write(Sink sink, Node p0, Node p1, Node p2, Node p3, float t,
                       float partial, float life, int idx, int count) {
        double x = cr(p0.x, p1.x, p2.x, p3.x, t);
        double y = cr(p0.y, p1.y, p2.y, p3.y, t);
        double z = cr(p0.z, p1.z, p2.z, p3.z, t);
        double sx = cr(p0.sx, p1.sx, p2.sx, p3.sx, t);
        double sy = cr(p0.sy, p1.sy, p2.sy, p3.sy, t);
        double sz = cr(p0.sz, p1.sz, p2.sz, p3.sz, t);

        float age = p1.age + (p2.age - p1.age) * t + partial;
        float fade = Math.max(0f, 1f - age / life);
        float along = idx / (float) Math.max(1, count - 1);   // 0 head -> 1 tail
        float alpha = TrailConfig.baseAlpha * fade * fade * (1f - along * 0.5f);
        double w = TrailConfig.width * (1f - along) * fade;   // taper toward the tail

        sink.vertex(x - sx * w, y - sy * w, z - sz * w, TrailConfig.r, TrailConfig.g, TrailConfig.b, alpha);
        sink.vertex(x + sx * w, y + sy * w, z + sz * w, TrailConfig.r, TrailConfig.g, TrailConfig.b, alpha);
    }

    /** Catmull-Rom spline. */
    private static double cr(double a, double b, double c, double d, double t) {
        double t2 = t * t, t3 = t2 * t;
        return 0.5 * ((2 * b) + (-a + c) * t + (2 * a - 5 * b + 4 * c - d) * t2 + (-a + 3 * b - 3 * c + d) * t3);
    }
}

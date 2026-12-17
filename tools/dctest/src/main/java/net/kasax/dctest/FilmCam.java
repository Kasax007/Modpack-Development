package net.kasax.dctest;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * A free film camera for one clip (FreeCamMixin): a path of camera positions and a path of points to look at, both
 * spread evenly over the clip, smoothed (Catmull-Rom) and eased in and out. Coordinates are either world coordinates
 * or relative to the player: right, up, forward in the frame of a fixed yaw, from the player's position in that very
 * frame (the camera follows a walking player). The camera is placed on the client right before every filmed frame,
 * with the frame's partial tick, so the move is smooth even though a frame takes seconds to render.
 */
final class FilmCam {
    private final List<double[]> pos = new ArrayList<>();
    private final List<double[]> look = new ArrayList<>();
    private final boolean rel;
    private final double yaw0;
    private double playerDy = Double.NaN;
    private boolean ease = true;
    private java.util.function.BiFunction<Minecraft, Float, Vec3> target;

    private FilmCam(boolean rel, double yaw0) {
        this.rel = rel;
        this.yaw0 = yaw0;
    }

    /** World coordinates. */
    static FilmCam world() {
        return new FilmCam(false, 0);
    }

    /** Relative to the player: (right, up, forward) seen from the yaw {@code yaw} (degrees, Minecraft convention). */
    static FilmCam around(double yaw) {
        return new FilmCam(true, yaw);
    }

    FilmCam pos(double a, double b, double c) {
        pos.add(new double[]{a, b, c});
        return this;
    }

    FilmCam look(double a, double b, double c) {
        look.add(new double[]{a, b, c});
        return this;
    }

    /** Looks at the player (feet + dy) instead of a look path. */
    FilmCam lookPlayer(double dy) {
        playerDy = dy;
        return this;
    }

    /**
     * Looks at a point computed on the client for every frame (an entity, with the frame's partial tick); when it
     * returns null, the look path or the player is used.
     */
    FilmCam lookAt(java.util.function.BiFunction<Minecraft, Float, Vec3> t) {
        target = t;
        return this;
    }

    FilmCam linear() {
        ease = false;
        return this;
    }

    /** Sets FilmState.freeCam for frame i of n (client thread). */
    void apply(Minecraft mc, int i, int n, float delta) {
        double u = n <= 1 ? 0 : (double) i / (n - 1);
        if (ease) u = u * u * (3 - 2 * u);
        Vec3 p = mc.player == null ? Vec3.ZERO : mc.player.getPosition(delta);
        double[] c = toWorld(path(pos, u), p);
        double[] t;
        Vec3 tv = target == null ? null : target.apply(mc, delta);
        if (tv != null) {
            t = new double[]{tv.x, tv.y, tv.z};
        } else if (!Double.isNaN(playerDy)) {
            t = new double[]{p.x, p.y + playerDy, p.z};
        } else if (!look.isEmpty()) {
            t = toWorld(path(look, u), p);
        } else {
            // no target: look along the path's direction
            double[] c2 = toWorld(path(pos, Math.min(1, u + 0.01)), p);
            t = new double[]{2 * c2[0] - c[0], 2 * c2[1] - c[1], 2 * c2[2] - c[2]};
        }
        double dx = t[0] - c[0], dy = t[1] - c[1], dz = t[2] - c[2];
        double yaw = Math.toDegrees(Math.atan2(-dx, dz));
        double pitch = Math.toDegrees(Math.atan2(-dy, Math.sqrt(dx * dx + dz * dz)));
        FilmState.freeCam = new double[]{c[0], c[1], c[2], yaw, pitch};
    }

    private double[] toWorld(double[] v, Vec3 p) {
        if (!rel) return v;
        double y = Math.toRadians(yaw0);
        double fx = -Math.sin(y), fz = Math.cos(y);        // forward
        double rx = -Math.cos(y), rz = -Math.sin(y);       // right
        return new double[]{p.x + rx * v[0] + fx * v[2], p.y + v[1], p.z + rz * v[0] + fz * v[2]};
    }

    /** Catmull-Rom through the keys, u in [0, 1] spread evenly over the segments. */
    private static double[] path(List<double[]> keys, double u) {
        int n = keys.size();
        if (n == 0) return new double[3];
        if (n == 1) return keys.getFirst().clone();
        double s = u * (n - 1);
        int k = Math.min(n - 2, (int) Math.floor(s));
        double f = s - k;
        double[] p0 = keys.get(Math.max(0, k - 1)), p1 = keys.get(k), p2 = keys.get(k + 1), p3 = keys.get(Math.min(n - 1, k + 2));
        double[] r = new double[3];
        for (int a = 0; a < 3; a++) {
            r[a] = 0.5 * (2 * p1[a] + (-p0[a] + p2[a]) * f + (2 * p0[a] - 5 * p1[a] + 4 * p2[a] - p3[a]) * f * f
                    + (-p0[a] + 3 * p1[a] - 3 * p2[a] + p3[a]) * f * f * f);
        }
        return r;
    }
}

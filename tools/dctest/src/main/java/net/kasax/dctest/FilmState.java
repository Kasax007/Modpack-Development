package net.kasax.dctest;

/**
 * Switches of the film harness that its mixins read (set on the test thread, read on the client and server threads).
 * Ported from the Beach Craft harness (bctest), where they made filming with shaders affordable.
 */
public final class FilmState {
    private FilmState() {}

    /** While set the client draws no per-tick frames (NoRenderMixin); screenshots render their own frame. */
    public static volatile boolean skipFrames;
    /** While above 0 the client draws a frame at most every throttleMs milliseconds (settle: lets Sodium mesh). */
    public static volatile long throttleMs;
    /** While set the world stands still (HoldWorldMixin, HoldPlayerMixin): a filmed frame is read back from the GPU. */
    public static volatile boolean holdWorld;
    /** Free film camera {x, y, z (eye), yaw, pitch}, or null for the normal camera (FreeCamMixin). */
    public static volatile double[] freeCam;
    /** Iris shader clock in nanoseconds while filming (IrisClockMixin), -1 = between takes. */
    public static volatile long clockNanos = -1;
    /**
     * Film scene: the shader clock never jumps (IrisClockMixin). Between takes it advances at most one film frame per
     * drawn frame; a take continues from {@link #irisNow}. A jump of a minute (wall clock after a take) left
     * Complementary's frame-to-frame buffers broken: every later take came out black.
     */
    public static volatile boolean filmClock;
    public static volatile long irisNow;
    public static volatile long irisReal = -1;
    public static final long FRAME_NANOS = 33_333_333L;
    /**
     * Set while a screenshot waits for its GPU readback: the ticks of that wait draw no frame either, but when the
     * wait lasts longer than {@link #READBACK_MAX_MS} one frame is drawn (safety net, so a readback can never hang).
     */
    public static volatile boolean readback;
    public static volatile long readbackSince;
    public static final long READBACK_MAX_MS = 15_000;
    /** Frames drawn by the client's own loop (not the screenshots), and those drawn by the readback safety net. */
    public static volatile int drawn, readbackDraws;
    /** Frames skipped while a readback was waiting (statistics). */
    public static volatile int readbackSkipped;
    /** Sodium builds all pending sections of every terrain pass before drawing (see SodiumBuildAllMixin). */
    public static volatile boolean buildAll;
}

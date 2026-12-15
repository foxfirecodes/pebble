package app.pebble;

final class Plan {
    static final long CLIP = 5000;
    static final int SAMPLES = 36;
    static final int[] EDGES = {480, 720, 1280, 1920, 3840};
    static final int[] IMAGES = {800, 1280, 1920, 3072, 6144};
    static final int[] JPEG = {40, 56, 72, 84, 93};
    private static final int[] AUDIO = {48000, 72000, 96000, 128000, 192000};
    private static final int[] VIDEO = {360000, 850000, 2200000, 5200000, 16000000};
    private static final double[] FRACTION = {.16,.29,.46,.67,.88};
    final int edge, audio, video;
    final long estimate;

    Plan(int q, int width, int height, long bytes, long ms, boolean sound) {
        long rate = ms > 0 && bytes > 0 ? bytes * 8000 / ms : 0;
        boolean film = width > 0;
        audio = !sound ? 0 : film || rate == 0 ? AUDIO[q] :
                (int)Math.min(AUDIO[q], Math.max(32000, rate * FRACTION[q]));
        edge = Math.min(Math.max(width,height), EDGES[q]);
        video = !film ? 0 : rate == 0 ? VIDEO[q] :
                (int)Math.min(VIDEO[q], Math.max(96000, rate * FRACTION[q] - audio));
        estimate = Math.round((audio + video) * (double)ms / 8000 * 1.012);
    }

    static long start(long position, long duration) {
        return Math.max(0, Math.min(position, duration - CLIP));
    }

    // Ignore small codec noise. Require at least 8% of pixels to change.
    static boolean changed(int[] a, int[] b) {
        int count = 0;
        for (int i=0; i<a.length; i++) {
            int x=a[i], y=b[i];
            int d=Math.abs((x&255)-(y&255))+Math.abs(((x>>8)&255)-((y>>8)&255))
                    +Math.abs(((x>>16)&255)-((y>>16)&255));
            if (d >= 72 && ++count * 100 >= a.length * 8) return true;
        }
        return false;
    }

    interface Reader { int[] frame(long ms); }
    static long motion(long duration, Reader reader) {
        int[] previous = null;
        for (int i=0;i<SAMPLES && i*CLIP<duration;i++) {
            if (Thread.currentThread().isInterrupted()) break;
            int[] frame=reader.frame(i*CLIP);
            if (frame == null) break;
            if (previous!=null && changed(previous,frame)) return (i-1)*CLIP;
            previous=frame;
        }
        return 0;
    }
}

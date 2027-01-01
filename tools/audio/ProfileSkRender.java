import com.dedanche.sp404companion.core.audio.ReggaeSkankArticulation;
import com.dedanche.sp404companion.core.audio.ReggaeSkankAnalyzer;
import com.dedanche.sp404companion.core.audio.ReggaeSkankProfiler;
import com.dedanche.sp404companion.core.audio.ReggaeSkankStyle;

/** Profiles all [SK] styles/articulations. Repeats are intentionally explicit for stable medians. */
class ProfileSkRender {
    public static void main(String[] args) {
        if (args.length > 1) {
            throw new IllegalArgumentException("Usage: ProfileSkRender [48000|96000]");
        }
        var sampleRate = args.length == 0 ? 48000 : Integer.parseInt(args[0]);
        var repeats = 3;
        System.out.println("style,articulation,sample_rate,median_ms,setup_ms,voices_ms,filters_ms,final_ms,frames,float_bytes");
        var seed = 1;
        for (var style : ReggaeSkankStyle.values()) {
            for (var articulation : ReggaeSkankArticulation.values()) {
                var patch = ReggaeSkankAnalyzer.INSTANCE.calibratedFixture(style, articulation, 60, seed++);
                var elapsed = new double[repeats];
                var last = ReggaeSkankProfiler.INSTANCE.profile(patch, sampleRate, 127);
                for (var i = 0; i < repeats; i++) {
                    last = ReggaeSkankProfiler.INSTANCE.profile(patch, sampleRate, 127);
                    elapsed[i] = last.getElapsedMs();
                }
                java.util.Arrays.sort(elapsed);
                System.out.printf(
                    java.util.Locale.ROOT,
                    "%s,%s,%d,%.3f,%.3f,%.3f,%.3f,%.3f,%d,%d%n",
                    style.name(), articulation.name(), sampleRate,
                    elapsed[repeats / 2], last.getSetupMs(), last.getVoicesMs(),
                    last.getFiltersMs(), last.getFinalizationMs(),
                    last.getFrames(), last.getEstimatedFloatBytes()
                );
            }
        }
    }
}

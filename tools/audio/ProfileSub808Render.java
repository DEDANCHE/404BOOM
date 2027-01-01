import com.dedanche.sp404companion.core.audio.Sub808Genre;
import com.dedanche.sp404companion.core.audio.Sub808Profiler;
import com.dedanche.sp404companion.core.audio.Sub808Synth;
import kotlin.random.RandomKt;

/** Profiles all concrete [808] genres at an offline render rate. */
class ProfileSub808Render {
    public static void main(String[] args) {
        if (args.length > 1) {
            throw new IllegalArgumentException("Usage: ProfileSub808Render [48000|96000]");
        }
        var sampleRate = args.length == 0 ? 48000 : Integer.parseInt(args[0]);
        var repeats = 3;
        System.out.println("genre,sample_rate,median_ms,setup_ms,voices_ms,filters_ms,final_ms,frames,short_bytes");
        for (var genre : Sub808Genre.values()) {
            if (genre == Sub808Genre.ANY) continue;
            var patch = Sub808Synth.INSTANCE.randomPatch(genre, 36, RandomKt.Random(0x808 + genre.ordinal()));
            var elapsed = new double[repeats];
            var last = Sub808Profiler.INSTANCE.profile(patch, patch.getRootNote(), 127, patch.getGlideFromNote(), sampleRate);
            for (var i = 0; i < repeats; i++) {
                last = Sub808Profiler.INSTANCE.profile(patch, patch.getRootNote(), 127, patch.getGlideFromNote(), sampleRate);
                elapsed[i] = last.getElapsedMs();
            }
            java.util.Arrays.sort(elapsed);
            System.out.printf(
                java.util.Locale.ROOT,
                "%s,%d,%.3f,%.3f,%.3f,%.3f,%.3f,%d,%d%n",
                genre.name(), sampleRate, elapsed[repeats / 2],
                last.getSetupMs(), last.getVoicesMs(), last.getFiltersMs(),
                last.getFinalizationMs(), last.getFrames(), last.getEstimatedShortBytes()
            );
        }
    }
}

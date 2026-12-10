import com.dedanche.sp404companion.core.audio.DrumSynth;
import com.dedanche.sp404companion.core.audio.KitFlavor;
import com.dedanche.sp404companion.core.audio.KitGenerator;
import com.dedanche.sp404companion.core.audio.MusicalScale;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import kotlin.Unit;
import kotlin.random.RandomKt;

/** Run with the app runtime, core module and Kotlin JARs on the classpath. */
class RenderVaAudit {
    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args.length > 2) {
            throw new IllegalArgumentException(
                "Usage: RenderVaAudit <output directory> [TR808_FACTORY|TR808_SHORT|TR909_FACTORY]"
            );
        }
        var preset = args.length == 2 ? KitFlavor.valueOf(args[1]) : KitFlavor.TR808_FACTORY;
        if (preset != KitFlavor.TR808_FACTORY && preset != KitFlavor.TR808_SHORT && preset != KitFlavor.TR909_FACTORY) {
            throw new IllegalArgumentException("Choose TR808_FACTORY, TR808_SHORT or TR909_FACTORY");
        }
        var destination = Files.createDirectories(Path.of(args[0]));
        var kit = KitGenerator.INSTANCE.generateRandomKit(
            preset, 36, MusicalScale.NATURAL_MINOR, RandomKt.Random(808),
            Set.of(), () -> Unit.INSTANCE
        );
        for (var pad : kit) {
            var pcm = DrumSynth.INSTANCE.render(pad.getDrumPatch(), 127, () -> Unit.INSTANCE);
            var buffer = ByteBuffer.allocate(pcm.length * 2).order(ByteOrder.LITTLE_ENDIAN);
            buffer.asShortBuffer().put(pcm);
            Files.write(destination.resolve(pad.getPadIndex() + ".pcm"), buffer.array());
        }
    }
}

import com.dedanche.sp404companion.core.audio.Sub808Analyzer;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

/** Renders one deterministic PCM16 one-shot per concrete Sub808Genre for external comparison. */
class RenderSub808Calibration {
    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args.length > 2 || args.length == 2 && !"--raw".equals(args[0])) {
            throw new IllegalArgumentException("Usage: RenderSub808Calibration [--raw] <output directory>");
        }
        var raw = args.length == 2;
        var output = Files.createDirectories(Path.of(args[raw ? 1 : 0]));
        var fixtures = raw ? Sub808Analyzer.INSTANCE.rawFixtures(36) : Sub808Analyzer.INSTANCE.fixtures(36);
        for (var fixture : fixtures) {
            var samples = Sub808Analyzer.INSTANCE.renderFixture(fixture);
            var genreDirectory = Files.createDirectories(output.resolve(fixture.getGenre().name()));
            Files.write(genreDirectory.resolve("fixture.wav"), wav(samples, 48_000));
        }
    }

    private static byte[] wav(float[] samples, int sampleRate) {
        var pcm = new ByteArrayOutputStream(samples.length * 2);
        var frame = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN);
        for (var sample : samples) {
            var value = Math.round(Float.isFinite(sample) ? Math.max(-1f, Math.min(1f, sample)) * 32767f : 0f);
            frame.clear();
            frame.putShort((short) value);
            pcm.writeBytes(frame.array());
        }
        var audio = pcm.toByteArray();
        var header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        header.put("RIFF".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        header.putInt(36 + audio.length);
        header.put("WAVE".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        header.put("fmt ".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        header.putInt(16);
        header.putShort((short) 1);
        header.putShort((short) 1);
        header.putInt(sampleRate);
        header.putInt(sampleRate * 2);
        header.putShort((short) 2);
        header.putShort((short) 16);
        header.put("data".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        header.putInt(audio.length);
        var wav = new byte[44 + audio.length];
        System.arraycopy(header.array(), 0, wav, 0, 44);
        System.arraycopy(audio, 0, wav, 44, audio.length);
        return wav;
    }
}

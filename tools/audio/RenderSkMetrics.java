import com.dedanche.sp404companion.core.audio.ReggaeSkankAnalyzer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Generates the current deterministic [SK] metrics table. */
class RenderSkMetrics {
    public static void main(String[] args) throws Exception {
        if (args.length > 2) {
            throw new IllegalArgumentException("Usage: RenderSkMetrics [--check] [output.md]");
        }
        var markdown = ReggaeSkankAnalyzer.INSTANCE.documentationMarkdown();
        if (args.length == 0) {
            System.out.print(markdown);
            return;
        }
        var check = "--check".equals(args[0]);
        var pathIndex = check ? 1 : 0;
        if (pathIndex >= args.length) {
            throw new IllegalArgumentException("Missing documentation path.");
        }
        var path = Path.of(args[pathIndex]);
        if (check) {
            if (!Files.exists(path) || !Files.readString(path).equals(markdown)) {
                throw new IllegalStateException("Generated [SK] metrics differ from " + path);
            }
            return;
        }
        var parent = path.getParent();
        if (parent != null) Files.createDirectories(parent);
        Files.writeString(path, markdown);
    }
}

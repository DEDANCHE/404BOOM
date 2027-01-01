import com.dedanche.sp404companion.core.audio.Sub808Analyzer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Generates and checks the deterministic [808] metrology table. */
class RenderSub808Metrics {
    public static void main(String[] args) throws Exception {
        if (args.length > 2) {
            throw new IllegalArgumentException("Usage: RenderSub808Metrics [--check] [output.md]");
        }
        var markdown = Sub808Analyzer.INSTANCE.documentationMarkdown();
        if (args.length == 0) {
            System.out.print(markdown);
            return;
        }
        var check = "--check".equals(args[0]);
        var pathIndex = check ? 1 : 0;
        if (args.length != pathIndex + 1) {
            throw new IllegalArgumentException(
                check ? "Usage: RenderSub808Metrics --check output.md"
                      : "Usage: RenderSub808Metrics output.md"
            );
        }
        var path = Path.of(args[pathIndex]);
        if (check) {
            if (!Files.exists(path) || !Files.readString(path).equals(markdown)) {
                throw new IllegalStateException("Generated [808] metrics differ from " + path);
            }
            return;
        }
        var parent = path.getParent();
        if (parent != null) Files.createDirectories(parent);
        Files.writeString(path, markdown);
    }
}

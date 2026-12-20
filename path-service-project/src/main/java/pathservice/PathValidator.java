package pathservice;

import java.nio.file.Path;

public class PathValidator {

    public static Path resolveSafe(Path baseDir, String relativeFile) {
        if (baseDir == null || relativeFile == null || relativeFile.isEmpty()) {
            return null;
        }

        Path base = baseDir.toAbsolutePath().normalize();
        Path result = base.resolve(relativeFile).normalize();

        if (!result.startsWith(base)) {
            return null;
        }

        return result;
    }

    public static void main(String[] args) {
        Path base = Path.of("workspace", "reports").toAbsolutePath().normalize();

        System.out.println(resolveSafe(base, "2026/q1.txt"));
        System.out.println(resolveSafe(base, "../../etc/passwd"));
    }
}

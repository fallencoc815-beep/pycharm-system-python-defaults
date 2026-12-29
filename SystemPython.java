package local.singlefile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Resolve the Windows interpreter, never the directory of the file being opened. */
record SystemPython(String home, String version) {
    private static final String QUERY =
        "import sys; print(sys.executable); print('%d.%d.%d' % sys.version_info[:3]); " +
        "print(int(sys.prefix == sys.base_prefix))";

    static String normalized(String s) { return s == null ? "" : s.replace('\\', '/'); }

    static boolean same(String a, String b) {
        return normalized(a).equalsIgnoreCase(normalized(b));
    }

    private static boolean local(Path p) {
        return p.isAbsolute() && p.getRoot().toString().matches("[A-Za-z]:[\\\\/]") &&
               Files.isRegularFile(p);
    }

    private static boolean virtual(Path exe) {
        Path dir = exe.getParent();
        return Files.exists(dir.resolve("pyvenv.cfg")) ||
               Files.exists(dir.resolve("../pyvenv.cfg")) ||
               Files.isDirectory(dir.resolve("conda-meta")) ||
               Files.isDirectory(dir.resolve("../conda-meta")) ||
               same(dir.toString(), System.getenv("CONDA_PREFIX"));
    }

    private static SystemPython query(Path exe) throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(exe.toString(), "-I", "-S", "-X", "utf8", "-c", QUERY);
        pb.directory(Path.of(System.getenv("SystemRoot"), "System32").toFile());
        pb.redirectError(ProcessBuilder.Redirect.DISCARD);
        for (String key : new String[]{"VIRTUAL_ENV","CONDA_PREFIX","PYTHONHOME","PYTHONPATH","PYLAUNCHER_ALLOW_INSTALL"})
            pb.environment().remove(key);
        Process p = pb.start();
        try {
            if (!p.waitFor(1500, TimeUnit.MILLISECONDS) || p.exitValue() != 0) return null;
            var lines = new String(p.getInputStream().readNBytes(16384), StandardCharsets.UTF_8).lines().toList();
            if (lines.size() != 3 || !lines.get(1).matches("3[.]\\d+[.]\\d+") || !"1".equals(lines.get(2))) return null;
            Path home = Path.of(lines.get(0)).normalize();
            if (!local(home) || virtual(home)) return null;
            return new SystemPython(normalized(home.toString()), "Python " + lines.get(1));
        } finally {
            if (p.isAlive()) p.destroyForcibly();
            p.getInputStream().close();
            p.getOutputStream().close();
        }
    }

    static boolean supported() {
        return java.io.File.separatorChar == '\\' && System.getenv("SystemRoot") != null;
    }

    static SystemPython detect() {
        if (!supported()) return null;
        Set<Path> choices = new LinkedHashSet<>();
        String path = System.getenv("PATH");
        if (path != null) for (String entry : path.split(";")) {
            try {
                Path dir = Path.of(entry.trim().replace("\"", "")).normalize();
                if (!dir.isAbsolute() || dir.endsWith("WindowsApps")) continue;
                Path exe = dir.resolve("python.exe");
                if (local(exe) && !virtual(exe)) choices.add(exe);
            } catch (IllegalArgumentException ignored) { /* Ignore malformed PATH entries. */ }
        }
        // Use the launcher when PATH has only a Store alias or no usable python.exe.
        choices.add(Path.of(System.getenv("SystemRoot"), "py.exe"));
        String data = System.getenv("LOCALAPPDATA");
        if (data != null) choices.add(Path.of(data, "Programs", "Python", "Launcher", "py.exe"));
        for (Path exe : choices) {
            if (!local(exe)) continue;
            try {
                SystemPython result = query(exe);
                if (result != null) return result;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            } catch (IOException | IllegalArgumentException ignored) { /* Try the next candidate. */ }
        }
        return null;
    }
}

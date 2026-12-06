package ing.prometheusreengineer.minecraft.log;

import ing.prometheusreengineer.minecraft.util.java.StreamUtil;
import ing.prometheusreengineer.minecraft.util.os.OS;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;
import org.jetbrains.annotations.VisibleForTesting;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.CodeSource;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static ing.prometheusreengineer.minecraft.util.java.LambdaUtil.runCatching;

/**
 * {@code <prometheus folder>/logs/<project>.log}, one per project.
 * <br>
 * Opened on the first line written, so nothing touches the disk until something is logged. The first copy of the lib
 * to open it in this JVM moves the previous run to {@code <project>.1.log}; a second copy of the same project (its jar
 * loaded twice) appends instead. Every line is flushed, so the file survives a crash.
 */
@NotNullByDefault
final class LogFile {
    /**
     * Per run (counted in chars, close enough), so a logging loop can't fill the disk.
     */
    static final long MAX_BYTES = 8L * 1024 * 1024;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
    private static final String NEWLINE = System.lineSeparator();

    private final String project;
    /**
     * Defaults to {@code OS.getConfigFolder()/logs} (resolved when the file is opened).
     * @see OS#getConfigFolder()
     */
    private final @Nullable Path folder;

    @VisibleForTesting
    @Nullable Writer writer;
    private @Nullable Path path;
    private boolean opened;
    private boolean full;
    private long written;

    LogFile(String project, @Nullable Path folder) {
        this.project = project;
        this.folder = folder;
    }

    /**
     * Never throws. If the file can't be opened, file logging is turned off and the console keeps working.
     */
    synchronized void write(Level level, String name, String message, @Nullable Throwable t) {
        if (!opened) open();
        if (writer == null || full) return;

        StringBuilder line = new StringBuilder(line(level, name, message)).append(NEWLINE);
        if (t != null) line.append(stackTrace(t));

        if (written + line.length() > MAX_BYTES) {
            full = true;
            append("---- " + MAX_BYTES / 1024 / 1024 + " MB reached, the rest of this run only goes to the console ----" + NEWLINE);
            return;
        }
        append(line.toString());
    }

    private void open() {
        opened = true;
        Path target = null;
        try {
            Path dir = folder != null ? folder : OS.getConfigFolder().resolve("logs");
            target = dir.resolve(project + ".log");
            Files.createDirectories(dir);

            // system properties are shared by every class loader, so this is once per JVM even with several copies;
            // it holds the first copy's jar, so a later one can tell whether it's the same lib
            String jar = jar(LogFile.class);
            Object firstJar = System.getProperties().putIfAbsent("prometheus.log." + project + ".rotated", jar);
            boolean first = firstJar == null;
            if (first && Files.exists(target)) {
                try {
                    Files.move(target, dir.resolve(project + ".1.log"), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e) {
                    // locked or read only, appending to the old run beats losing this one
                }
            }

            writer = Files.newBufferedWriter(target, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            path = target;
            append(first ? header(Environment.detect()) : continued(jar, firstJar.toString()));
        } catch (Throwable e) {
            writer = null;
            // the file is the one place this could go, so say it once on stderr
            System.err.println(line(Level.WARN, "Prometheus/" + project, "log file " + target + ": could not open: " + e));
        }
    }

    /**
     * Only called while {@link #writer} is open.
     */
    private void append(String text) {
        try {
            //noinspection DataFlowIssue - see above
            writer.write(text);
            writer.flush();
            written += text.length();
        } catch (Throwable e) {
            writer = null;
            System.err.println(line(Level.WARN, "Prometheus/" + project, "log file " + path + ": stopped writing: " + e));
        }
    }

    /**
     * Where a second copy of the lib in this JVM takes over the file. The loader's core runs its own copy and puts the
     * same jar on the game's class path for the patches, so two copies of one jar are normal; a different jar means
     * two lib versions are running (a patch bundling its own, say).
     */
    @VisibleForTesting
    static String continued(String jar, String firstJar) {
        return (jar.equals(firstJar)
                ? "---- continued by another copy of the lib, from the same jar ----"
                : "---- continued by another copy of the lib, from " + jar + " (the first is from " + firstJar + ") ----")
                + NEWLINE;
    }

    @VisibleForTesting
    String header(List<String> environment) {
        return "==== Prometheus/" + project + " log, started " + LocalDateTime.now().format(TIME) + " ====" + NEWLINE
                + "jar:         " + jar(LogFile.class) + NEWLINE
                + "java:        " + System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")" + NEWLINE
                + "os:          " + System.getProperty("os.name") + " " + System.getProperty("os.version")
                + " (" + System.getProperty("os.arch") + ")" + NEWLINE
                + "folder:      " + OS.getConfigFolder() + NEWLINE
                + "environment: " + (environment.isEmpty() ? "unknown" : String.join(", ", environment)) + NEWLINE
                + "debug:       " + (Log.isDebug(project) ? "on" : "off") + NEWLINE;
    }

    /**
     * The jar {@code c} was loaded from: for this class, which copy of the lib (and so which core) is running.
     */
    @VisibleForTesting
    static String jar(@Nullable Class<?> c) {
        try {
            // a null class lands in the catch, like any other failure
            //noinspection DataFlowIssue
            CodeSource source = c.getProtectionDomain().getCodeSource();
            if (source != null && source.getLocation() != null) return source.getLocation().toString();
        } catch (Throwable ignored) {}
        return "unknown";
    }

    /**
     * Every Prometheus line, in the files and on a plain console:
     * {@code 2026-12-04 19:19:05.965 INFO  [main] (Prometheus/essential/cosmetics) merged 120 cosmetics (3 new)}.
     */
    static String line(Level level, String name, String message) {
        return LocalDateTime.now().format(TIME) + ' ' + pad(level) + " [" + Thread.currentThread().getName() + "] "
                + '(' + name + ") " + message;
    }

    private static String pad(Level level) {
        String name = level.name();
        return name.length() == 4 ? name + ' ' : name;
    }

    private static String stackTrace(Throwable t) {
        StringWriter out = new StringWriter();
        try (PrintWriter writer = new PrintWriter(out)) {
            t.printStackTrace(writer);
        }
        return out.toString();
    }

    /**
     * What the game is running on: the loader stage 0 hooked into, else by which loader classes exist. Nothing is
     * initialized.
     */
    static final class Environment {
        private Environment() {}

        /**
         * Set by stage 0 to the hook that started Prometheus. Clients bundle other loaders' classes (Lunar ships
         * LaunchWrapper's on Fabric too), so when it's set it names the loader and the classes only add the client.
         */
        static final String HOOK = "prometheus.stage0.claimed";

        private static final String[][] CLIENTS = {
                {"com.moonsworth.lunar.genesis.Genesis", "Lunar Client"},
        };

        private static final String[][] KNOWN = {
                {"net.fabricmc.loader.api.FabricLoader", "Fabric"},
                {"net.minecraft.launchwrapper.Launch", "LaunchWrapper (Forge 1.8-1.12)"},
                {"cpw.mods.modlauncher.Launcher", "ModLauncher (Forge 1.13+)"},
                {"net.neoforged.fml.loading.FMLLoader", "NeoForge"},
                CLIENTS[0],
        };

        static @Unmodifiable List<String> detect() {
            String hook = System.getProperty(HOOK);
            if (hook == null) return detect(KNOWN);
            List<String> found = new ArrayList<>();
            found.add(loader(hook, isPresent("net.neoforged.fml.loading.FMLLoader")));
            found.addAll(detect(CLIENTS));
            return Collections.unmodifiableList(found);
        }

        /** The loader stage 0 hooked into, by its hook id. */
        static String loader(String hook, boolean neoForge) {
            switch (hook) {
                case "fabric": return "Fabric";
                case "launchwrapper": return "LaunchWrapper (Forge 1.8-1.12)";
                case "modlauncher": return neoForge ? "ModLauncher (NeoForge)" : "ModLauncher (Forge 1.13+)";
                case "neoforge": return "NeoForge (FML 11+)";
                default: return hook;
            }
        }

        static @Unmodifiable List<String> detect(String[][] candidates) {
            return StreamUtil.of(candidates)
                    .map(known -> isPresent(known[0]) ? known[1] : null)
                    .filterNotNull()
                    .toUnmodifiableList();
        }

        /**
         * Asks each loader on this thread, never in parallel: a log line can come from inside a class loader's lock
         * (ModLauncher holds Mixin's while it runs a config plugin), and a loader asked from another thread would wait
         * for that lock forever.
         */
        static boolean isPresent(String className) {
            return StreamUtil.from(
                    Thread.currentThread().getContextClassLoader(),
                    LogFile.class.getClassLoader(),
                    ClassLoader.getSystemClassLoader()
            )
                .anyMatch(loader ->
                    runCatching(() ->
                        Class.forName(className, false, loader)
                    )
            );
        }
    }
}

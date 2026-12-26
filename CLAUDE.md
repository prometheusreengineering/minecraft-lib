# CLAUDE.md

minecraft-lib: the code the Prometheus loader and its five patches share.

**Architecture (see the loader's
[docs/ROADMAP.md](https://github.com/prometheusreengineering/prometheus-minecraft/blob/main/docs/ROADMAP.md)):** the
loader is the only way in. Every patch has a `PrometheusPatch`, and the core calls it.

- **Stage 0:** a tiny jar the user installs. It has no dependencies and downloads the **core** from GitHub releases.
- **Core:** the loader logic plus this lib, with its package not renamed. It downloads the patches, adds them to the
  classpath and calls their `PrometheusPatch`.
- **Patches:** they have no entry points or mod metadata of their own, and they compile against this lib as `provided`.

So there is exactly one copy of this lib in a game, and it updates with the core.

| Project | Repo | Build | Java | Runs on |
|---|---|---|---|---|
| Loader | [prometheus-minecraft](https://github.com/prometheusreengineering/prometheus-minecraft) | Maven, modules `stage0`, `stage0-legacy`, `core` | 8 (needs JDK 25 to compile) | Fabric, Forge 1.8-1.12 (LaunchWrapper), Forge 1.14.4+ (ModLauncher), NeoForge |
| Lunar | [minecraft-lunar](https://github.com/prometheusreengineering/minecraft-lunar) | Maven | 8 | Lunar Client (Forge 1.8+, Fabric 1.16+) |
| Essential | [minecraft-essential](https://github.com/prometheusreengineering/minecraft-essential) | Maven | 8 | Forge 1.8+, Fabric 1.16+, NeoForge 1.20+ |
| Dawn | [minecraft-dawn](https://github.com/prometheusreengineering/minecraft-dawn) | Maven | 8 | Dawn Client (Forge 1.8.9 and 1.12.2, Fabric 1.17+, NeoForge 1.21+) |
| PolyPlus | [minecraft-polyplus](https://github.com/prometheusreengineering/minecraft-polyplus) | Maven | 8 | PolyPlus (Fabric 1.21.1, 1.21.11 and 26.1+, Ornithe 1.8.9) |
| LabyMod | [minecraft-labyclient](https://github.com/prometheusreengineering/minecraft-labyclient) | Maven | 8 (needs JDK 25 to compile) | LabyMod 4 (Forge 1.8.9+, Fabric 1.16.5+, NeoForge 26.1.2+) |

Cloning them side by side (one parent folder) is the easiest setup: the loader's core then builds against this lib
after a `mvn install` here.

The loader downloads each patch from its GitHub release and adds it to the classpath (`patches.json` in the loader repo).
Several patches can end up in the same game.

## Rules

- **Java 8.** No `var`, `List.of`, `Path.of`, `String.isBlank`, records or other post-8 API. The pom compiles with
  `--release 8`, so any of those fails the build.
- **The game supplies the dependencies.** Gson and Log4j are `provided`. Compile against the oldest version any project
  runs on, or a call can compile and then fail with `NoSuchMethodError` on 1.8.9:
  - Log4j: `2.0-beta9` (Forge 1.8.9).
  - Gson: `2.2.4` (1.8-1.11). Gson by Minecraft version: 1.8-1.11.2 → 2.2.4, 1.12-1.17 → 2.8.0, 1.18 → 2.8.9,
    1.19-1.20.1 → 2.10, 1.20.5-1.21.1 → 2.10.1, 1.21.8 → 2.11.0, 1.21.11+ → 2.13.2.
  - No Guava: it differs too much between game versions. Use the JDK.
- **Only add API, never change or remove it.** Patches are released separately from the core and run against whatever
  core is newest. A changed signature breaks every user at once with `NoSuchMethodError`. New behavior goes in new
  methods, and old ones can be deprecated.
- **The core ships this lib with its package unchanged.** Nobody renames or bundles it. Patches use it as `provided`.
  Never rename `org.apache.logging` or `com.google.gson` in anything: those must stay the game's own classes.
- **Not Essential's Gson.** Essential's model classes (`Cosmetic`, `CosmeticSetting`, ...) are annotated with
  `gg.essential.lib.gson.annotations.SerializedName` (fields serialize as `a`, `b`, `c`, ...). Minecraft's Gson ignores
  those annotations, so `GsonUtil` must not be used for Essential types. The Essential repo keeps its own `GsonUtil`
  for them.
- **Never crash the game.** Library code that runs in the game catches and logs instead of throwing, unless the caller
  asked for the exception (ex: `PathUtil` methods declare `IOException`).
- **Absolute paths.** Everything goes under `OS.getConfigFolder()`, never a path relative to the working directory, which
  changes with how the game was launched.

## Layout

`src/main/java/ing/prometheusreengineer/minecraft/`

- `util/OS`: current OS and `getConfigFolder()`: `%APPDATA%/.minecraft/prometheus` on Windows,
  `~/Library/Application Support/prometheus` on macOS, `$XDG_DATA_HOME` (or `~/.local/share`)`/prometheus` on Linux.
  Overridden by the `folder` setting.
- `util/Settings`: user overrides. `Settings.get("dawn.port")` reads `-Dprometheus.dawn.port`, then
  `PROMETHEUS_DAWN_PORT`. Blank values count as unset, and booleans accept only `true`/`false`.
- `util/PathUtil`: home and env paths, recursive copy, copy-missing and delete.
- `util/GsonUtil`: 4-space pretty JSON with Minecraft's Gson.
- `util/Env`: writes to `System.getenv()` through `sun.misc.Unsafe` (Dawn uses it to set `DAWN_API_URL`). It calls
  `Unsafe` through reflection (`Env.UnsafeAccess`), because `--release 8` hides `sun.misc`.
- `util/AtomicFiles`: writes to a unique temp file next to the target, then moves it into place. A failed or crashed
  write leaves the old file as it was.
- `util/Hashing`: SHA-256 and SHA-1 as lowercase hex, with the JDK only. `matches()` accepts GitHub's `sha256:<hex>`
  asset digests.
- `util/Http`: built on `HttpURLConnection`:
  - timeouts (`http.timeout` setting, default 10s) and a User-Agent
  - a status of 400 or above is an `IOException`
  - `download()` is atomic and checks the SHA-256 and the byte count against `Content-Length`, because a server
    hanging up early can look like a normal end of stream
- `util/java`: Java 8 helpers. `LambdaUtil` (`runCatching` and friends), `StreamUtil` (a `Stream` wrapper with more
  operations), `unchecked/` (functional interfaces that may throw) and `ChildFirstClassLoader` (being removed).
- `patch/PrometheusPatch` + `PatchContext`: the only way into a patch, described below.
- `log/`: the logger, described below.

### Usage

```java
String port = Settings.get("dawn.port", "8080");               // -Dprometheus.dawn.port, then PROMETHEUS_DAWN_PORT
boolean offline = Settings.getBoolean("offline", false);
Path folder = OS.getConfigFolder();                            // %APPDATA%/.minecraft/prometheus on Windows

// throws on a status of 400 or above, a wrong SHA-256, or a download cut short
Http.download(url, folder.resolve("cache/thing.jar"), "sha256:<hex>");
String json = Http.getString(url, Collections.singletonMap("Accept", "application/json"));
AtomicFiles.writeString(folder.resolve("state.json"), json);
```

## Patch contract (`patch/`)

- **Declaring it:** a patch implements `PrometheusPatch` and lists the class in
  `META-INF/services/ing.prometheusreengineer.minecraft.patch.PrometheusPatch`.
- **What the core does:** it adds the jar, registers its mixin configs, then calls `init(PatchContext)` once. An
  exception only disables that patch.
- **`PatchContext`:** gives `project()`, `platform()`, `coreVersion()`, `folder()` (`<config folder>/<project>`) and
  `log(...)` (`Log.get(project, ...)`).

  ```java
  public final class EssentialPatch implements PrometheusPatch {
      @Override
      public void init(@NotNull PatchContext context) throws Exception {
          context.log().info("on %s, core %s", context.platform(), context.coreVersion());
          Path data = context.folder();                          // <prometheus folder>/essential
      }
  }
  ```
- **It doesn't call `Log.setOwner`.** There is one copy of the lib, so the owner is global. The core sets it to
  `loader`, and lib lines go to `loader.log`.

## Logging (`log/`)

Hosts handle logging differently: Lunar replaces JUL's output, Forge 1.8.9 ships a Log4j beta, and the loader runs before
most of it is set up. So `Log` decides the level and the format itself, and does not depend on the host.

```java
private static final Log log = Log.get("essential", "cosmetics");   // logs as Prometheus/essential/cosmetics
log.info("merged %d cosmetics (%d new)", total, added);              // String.format, done before any backend
log.error("could not save the cosmetics list", e);
log.warn("failed %s", id, e);                                  // a trailing Throwable arg is the exception
```

- **One format and style everywhere** (the loader, stage 0 and every patch):
  - Each line, in the file and on a plain console: `2026-12-04 19:19:05.965 INFO  [main] (Prometheus/essential/cosmetics) merged 120 cosmetics (3 new)`
    (`LogFile.line`). On Log4j the host's layout applies.
  - Sub names are short lowercase topics (`cosmetics`, `releases`, `staff`), never class names.
  - Messages start lowercase and have no closing period or exclamation mark. Names of classes, files and IDs keep their
    case.
  - **Wording: `subject: outcome`.** Start with what the line is about (a file, a patch, an outfit, a service), then
    what happened, with its data: IDs, counts, paths, versions. Failures say what happens instead:
    `outfits.json: unreadable, starting with no overrides: java.io.EOFException`.
  - **Levels.** Every action a project takes is INFO, with its data (a request it answers, a file it saves, an override
    it applies). Bulk per-item work (hundreds of cosmetics) is one INFO count per batch, with the items at DEBUG. WARN
    is degraded but working, ERROR is a feature that doesn't work. Never log that code is about to run ("patched X
    request"): log what it did.
  - **Exceptions.** Expected failures (offline, a missing or damaged file, a disk or server error) are one line ending
    in `e.toString()`, without a stack trace. Pass the exception itself, for its stack trace, only when it means a bug
    or a changed target (Essential, Lunar, Feather).

- **Code inside this lib uses `Log.lib("env")`, never a project name.** Its lines belong to whoever claimed the lib
  with `Log.setOwner(...)`.
  - The core calls `Log.setOwner("loader")` first thing. From then on, `Log.lib` loggers write to `loader.log` as
    `Prometheus/loader/lib/env`.
  - Lines logged before that call go to `lib.log` as `Prometheus/lib/env`.
  - The owner is read on every line, so `static final` loggers created before the call still follow it.
  - Patches never call `setOwner`. They log through `PatchContext.log()` or `Log.get("<project>")`.

- **The file always gets every line**: `<config folder>/logs/<project>.log` (`LogFile`).
  - It's opened on the first line written, which also moves the previous run to `<project>.1.log`.
  - It rotates once per JVM. The marker is a system property, which every copy of the lib can see, so a project's jar
    loaded twice appends instead of rotating again.
  - Each line is flushed, and each run is capped at about 8 MB.
  - The header lists the jar path (which gives the patch and its version), Java, the OS, the folder, the detected loaders
    and the debug state.
- **The console is best effort** (`Console`):
  - `LOG4J` (the default) uses the game's Log4j when it is present. If Log4j is missing or broken, it falls back to
    `STDOUT`.
  - `Log4jConsole` is the only class that imports Log4j, and it is only touched after a check that Log4j exists. Keep it
    that way.
  - A project picks its own default with `Log.setDefaultConsole(...)`. This is read on every line, so loggers created
    earlier still pick it up. Lunar should use `STDERR`, because its old JUL workaround wrote to `System.err` and that
    showed up. This hasn't been checked in the game yet.
- **Settings**:
  - `debug` / `<project>.debug` (default off).
  - `log.console` / `<project>.log.console` (`log4j|stdout|stderr|off`).
- **It never throws.** If the file can't be opened, there is one warning on stderr, the file output turns off and the
  console keeps working.

## Build and test

There may be no `mvn` on the PATH. IntelliJ's bundled Maven works:
`%APPDATA%/JetBrains/IntelliJIdea<version>/plugins/maven-plugin/lib/maven3/bin/mvn`.

- Build with JDK 9 or newer (CI uses 25): `--release 8` doesn't exist on JDK 8.
- `mvn test` runs the tests. `mvn install` puts the lib in `~/.m2`, where the loader's core picks it up. **Run it
  after every change the core needs**, because the core build doesn't see this repo otherwise.
  A Gradle project needs `mavenLocal()` in its repositories, and the dependency as `compileOnly`.
- **Coverage is 100% of lines and branches but `ChildFirstClassLoader`**, which is being removed (JaCoCo). The
  report is `target/site/jacoco/index.html`. The pom's minimum is commented out until it's gone; then `mvn verify`
  (so also `mvn install`) fails below 100% again. Every new line needs a test, passing on Java 8 and 25. To run the tests on Java 8, build
  with a newer JDK and point Surefire at a Java 8 JVM: `mvn verify -Djvm=<jdk 8>/bin/java`. That catches what compiles
  but behaves differently on 8, like `Env`'s reflection into the JDK or the default charset (UTF-8 only from Java 18).
  - A path a test can't reach on its own (a failing write, another OS, a missing Log4j) gets a package-private seam:
    an overload taking the dependency (`AtomicFiles.write(.., Mover)`, `Env.setenv(.., Write, Write, Write)`), a
    non-final field (`OS.current`, `LogFile.writer`) or a package-private helper (`PathUtil.children`). Public API
    stays unchanged.
  - Prefer `if`/`else` over a `switch` on an enum: the switch has a hidden default branch that can't be covered.
  - A method that only ever exits by throwing counts as uncovered, so test the success path too.
  - Code that can never run is removed, not suppressed. For example, `Env` only keeps the one way of reading `Unsafe`
    that works on Java 8 to 25.

Without Maven, use `javac` against the jars in `~/.m2/repository`. On Windows, give `javac` forward-slash Windows paths
(`C:/...`), because Windows `javac` can't read git-bash `/c/...` paths.

- Build like Maven does, against `gson-2.2.4.jar` (not in `~/.m2` by default, so download it from Maven Central and
  verify its `.sha1`): `javac --release 8 -Xlint:all,-options -Werror -cp <annotations;log4j-api-2.0-beta9;gson-2.2.4> <sources>`
- Tests are JUnit 5 in `src/test/java`. Run them with `junit-platform-console-standalone-1.14.4.jar`:
  `java -jar <it> execute -cp <main;test;deps> --select-package ing.prometheusreengineer.minecraft`

- **Logging tests** set `-Dprometheus.folder` to a temp folder and turn the console off. They use a unique project name
  per test, because log files and rotation are keyed by project.
- **`HttpTest`** runs a JDK `com.sun.net.httpserver.HttpServer` on the loopback address. It never touches the network.
- **`EnvTest`** (and the tests that use `Env`) set real variables in the test JVM, named `PROMETHEUS_TEST_<uuid>`.
- **Log4j:** the test classpath has log4j-api, so `Console.LOG4J` really goes through it. `LogTest` loads a second
  copy of `Log` in a class loader without Log4j to test the broken-Log4j fallback.

## CI

`.github/workflows/unit-tests.yml` runs on pushes to `main` and on pull requests, forks included: no account, token or
secret.

- **Unit tests:** `mvn verify` on Linux and Windows, each with the tests on Java 8 (`-Djvm`) and on 25. JDK 25
  compiles every run.
- **Coverage:** each run is reported against the classes it compiled (JaCoCo only matches the exact ones that ran),
  then merged by source line (`coverage_report.py`).
- **Reporting:** `pr-report.yml` (on `workflow_run`, so it only runs from `main`) posts one embed per run to Discord's CI channel (`pr_report.py discord`, with the org secret `DISCORD_CI_WEBHOOK`; nothing without it) and the Tests and Coverage check
  runs on the commit, with no pull request comments, and `main` runs push the unit tests and coverage badges to the
  orphan `badges` branch.
- A push to `main` whose code a successful run already tested, usually a merge, skips every job (`duplicates`). A new
  push to a pull request cancels its run in progress. The JaCoCo jars are cached by version (`actions/cache`), since
  Maven Central sometimes answers CI with 404 or 429.
- `coverage_report.py` and `pr_report.py` (the `ci` action), the `duplicates` step (`skip-duplicates`) and what `pr-report.yml` does (`report.yml`) come from [prometheusreengineering/.github](https://github.com/prometheusreengineering/.github): change them there, never here. The `paths-ignore` list is the standard one in its GUIDELINES.md.
- `release.yml`, on a pushed `v*.*.*` tag: deploys that version to the Prometheus Maven repo and GitHub Packages, and
  creates the GitHub release with `.github/release-notes/<tag>.md` (see CONTRIBUTING). It needs the
  `MAVEN_REPO_DEPLOY_KEY` secret.

## Style

- Commits: `type: message` (`feat:`, `fix:`, `build:`, `docs:`, `chore:`), small, and each one builds on its own.
- `org.jetbrains.annotations`: `@NotNull`, `@Nullable` and `@Contract` on public API.
- Short lowercase `//` comments that explain why. Javadoc on public methods.
- Utility classes are `final` with a private constructor.
- Name threads `Prometheus - <project> - <task>` and make them daemon threads.

## Known issues

- `PathUtil.deleteRecursively` and `copyRecursively` follow symlinks and junctions: `File.isDirectory()` is true for a
  link to a folder.
- `OS`: Windows adds `.minecraft` to the path, but macOS and Linux don't.
- `GsonUtil` uses `new Gson()`, which escapes `<`, `>`, `=` and `'` as `\u003c` and similar codes. Use
  `disableHtmlEscaping()`.
- Not built yet, and planned: read-with-fallback, daemon thread helpers, and helpers for finding obfuscated classes by
  shape (from Lunar's `StaffMods` and Dawn's `FeatherMapping`).

# minecraft-lib

The code the [Prometheus](https://github.com/prometheusreengineering/prometheus-minecraft) loader and its patches
share: logging, settings, verified downloads and the way the loader starts a patch. It ships inside the loader, so
every game has exactly one copy.

[![Discord](https://img.shields.io/discord/1197794960985043034?style=for-the-badge&label=Discord&color=rgb(88%2C%20101%2C%20242)%20)](https://discord.gg/BFDWmPfmXg)
[![Unit tests](https://img.shields.io/endpoint?url=https%3A%2F%2Fraw.githubusercontent.com%2Fprometheusreengineering%2Fminecraft-lib%2Fbadges%2Funit-tests.json&style=for-the-badge)](https://github.com/prometheusreengineering/minecraft-lib/actions/workflows/unit-tests.yml)
[![Coverage](https://img.shields.io/endpoint?url=https%3A%2F%2Fraw.githubusercontent.com%2Fprometheusreengineering%2Fminecraft-lib%2Fbadges%2Fcoverage.json&style=for-the-badge)](https://github.com/prometheusreengineering/minecraft-lib/actions/workflows/unit-tests.yml)

## Includes

- **The patch interface:** `PrometheusPatch` and `PatchContext`, how the
  [loader](https://github.com/prometheusreengineering/prometheus-minecraft) starts each patch.
- **Logging:** `Log`, one log file per project in the Prometheus folder, plus the game's console.
- **Settings and folders:** `Settings` reads `-Dprometheus.<key>` or `PROMETHEUS_<KEY>`; `OS` finds the Prometheus
  folder on each OS.
- **Downloads:** `Http` and `Hashing`, with timeouts and SHA-256 checks.
- **Files:** `AtomicFiles` (writes that never leave a half-written file), `PathUtil` and `GsonUtil` (JSON with
  Minecraft's own Gson).
- **Environment variables:** `Env` sets them in the running JVM.
- **Java 8 helpers:** `LambdaUtil`, `StreamUtil` and functional interfaces that may throw.

## Usage

```xml
<repositories>
    <repository>
        <id>prometheus</id>
        <url>https://maven.prometheusreengineer.ing/</url>
    </repository>
</repositories>

<dependencies>
    <dependency>
        <groupId>ing.prometheusreengineer.minecraft</groupId>
        <artifactId>minecraft-lib</artifactId>
        <version>1.1.1</version>
        <!-- the loader ships the lib: never bundle it in a patch -->
        <scope>provided</scope>
    </dependency>
</dependencies>
```

With Gradle: `compileOnly("ing.prometheusreengineer.minecraft:minecraft-lib:1.1.1")`.

Built for Java 8+. [CLAUDE.md](CLAUDE.md) shows how to use each class.

## Disclaimer

This project is intended for educational purposes only. We are not responsible for any damage caused by this project.

Prometheus is not affiliated with or endorsed by Mojang, Microsoft, or any client or mod its patches target, or their
developers.

## License

AGPL-3.0-or-later © Prometheus Reengineering

# minecraft-lib

The code the [Prometheus](https://github.com/prometheusreengineering/prometheus-minecraft) loader and its patches
share: logging, settings, verified downloads and the way the loader starts a patch. It ships inside the loader, so
every game has exactly one copy.

[![Discord](https://img.shields.io/discord/1197794960985043034?style=for-the-badge&label=Discord&color=rgb(88%2C%20101%2C%20242)%20)](https://discord.gg/BFDWmPfmXg)
[![Verify](https://img.shields.io/github/actions/workflow/status/prometheusreengineering/minecraft-lib/verify.yml?branch=main&style=for-the-badge&label=Verify)](https://github.com/prometheusreengineering/minecraft-lib/actions/workflows/verify.yml)
[![Coverage](https://img.shields.io/endpoint?url=https%3A%2F%2Fraw.githubusercontent.com%2Fprometheusreengineering%2Fminecraft-lib%2Fbadges%2Fcoverage.json&style=for-the-badge)](https://github.com/prometheusreengineering/minecraft-lib/actions/workflows/verify.yml)

## Includes
- A cross-loader entrypoint system (see [prometheus-minecraft](https://github.com/prometheusreengineering/prometheus-minecraft))
- Utilities for:
  - Logging
  - GSON
  - Path handling
  - Backports of newer Lambda and Stream APIs
  - Environment variables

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
        <groupId>ing.prometheusreengineer</groupId>
        <artifactId>minecraft-lib</artifactId>
        <version>1.0.0</version>
    </dependency>
</dependencies>
```
Built for Java 8+.

## Disclaimer

This project is intended for educational purposes only. We are not responsible for any damage caused by this project.

Prometheus is not affiliated with or endorsed by Mojang, Microsoft, or any client or mod its patches target, or their
developers.

## License
AGPL-3.0-or-later © Prometheus Reengineering

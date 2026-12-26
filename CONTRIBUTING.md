# Contributing

Want help contributing? Join the [Discord](https://discord.gg/BFDWmPfmXg)!

## Code Contributions

This is the code the [loader](https://github.com/prometheusreengineering/prometheus-minecraft) and its patches
([minecraft-lunar](https://github.com/prometheusreengineering/minecraft-lunar),
[minecraft-essential](https://github.com/prometheusreengineering/minecraft-essential),
[minecraft-dawn](https://github.com/prometheusreengineering/minecraft-dawn),
[minecraft-polyplus](https://github.com/prometheusreengineering/minecraft-polyplus),
[minecraft-labyclient](https://github.com/prometheusreengineering/minecraft-labyclient)) share: logging, settings, the Prometheus
folder, downloads and hashing, atomic writes, and `PrometheusPatch`, the way the loader calls into a patch.

There is exactly one copy of it in a game. The loader's core ships it, with its package unchanged, and the patches
compile against it as `provided`. So a change here reaches players with the next core release, and every patch runs
against whatever core is newest.

[CLAUDE.md](CLAUDE.md) has the details: what each class does, how to use it, and the rules.

Please use [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/) in your pull request titles.

### Building and testing

Use JDK 9 or newer (CI uses 25). If `mvn` isn't on your PATH, IntelliJ's bundled Maven works.

```
mvn verify     # JUnit 5 tests and the coverage report, in target/site/jacoco/index.html; no network needed
mvn install    # into ~/.m2, where the loader and the patches find an unreleased version
```

The lib compiles with `--release 8`, so a call to API newer than Java 8, which every game from Forge 1.8.9 up can run,
fails the build. The tests run on Java 8 and 25: `mvn verify -Djvm=<jdk 8>/bin/java` runs them on Java 8 while a newer
JDK builds. Every new line and branch needs a test; CLAUDE.md explains the seams for paths a test can't reach on its own.

On every pull request, CI runs `mvn verify` on Linux and Windows, with the tests on Java 8 and 25. The Tests and Coverage
checks on the pull request show the results, and the Coverage check marks the lines your change added that no test ran.
No account is involved, so pull requests from forks run it too.

To try a change in the loader or a patch, `mvn install` it here and build them against that version.

### Rules

[CLAUDE.md](CLAUDE.md#rules) has all of them; the ones that matter most:

- Java 8 only: no `var`, `List.of`, `Path.of`, records and so on.
- The game supplies Gson and Log4j: compile against the oldest any project runs on (Gson 2.2.4, Log4j 2.0-beta9). No
  Guava.
- Only add API, never change or remove it: a patch built against an older version must keep working with a new core.
- Never crash the game: library code catches and logs, unless the caller asked for the exception.
- Paths are absolute, under `OS.getConfigFolder()`: the game's working directory depends on how it was launched.

### Releasing

Write the release notes in `.github/release-notes/v<version>.md` (in [the pattern every release follows](https://github.com/prometheusreengineering/.github/blob/main/RELEASE_NOTES.md)), bump the version in `pom.xml` and the README's Usage,
commit, then push a tag like `v1.2.0`. The release workflow builds and tests that version (the tag sets it), deploys it
to the Prometheus Maven repo (maven.prometheusreengineer.ing) and GitHub Packages, and creates the GitHub release with
the jars and those notes (GitHub's generated ones if the file is missing). Run again, it skips what's already deployed
and attaches the jars again. Then update the version the loader's core and the patches depend on.

### AI

The use of AI-generated code is allowed so long as
 - It is used alongside human-generated code (fully vibe-coded PRs are not allowed)
 - You are the one creating and discussing the PR. We do not want to talk to your agent.
 - You are able to explain the code your agent has written as if you wrote it.

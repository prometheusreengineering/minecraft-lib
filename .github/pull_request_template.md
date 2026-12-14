<!-- Title: Conventional Commits, e.g. `fix(log): rotate once per JVM` or `feat: add Http.head`. -->

## What and why

<!-- What this changes, and the problem it solves. Link the issue: "Fixes #123". -->

## How it was tested

<!-- `mvn verify` runs the tests and the coverage report. Say what else you checked: in the loader or a patch built
against this branch (`mvn install`). -->

## Checklist

- [ ] `mvn verify` passes, with the tests on Java 8 too (`-Djvm=<jdk 8>/bin/java`), and every new line and branch is
      covered.
- [ ] New code targets Java 8 (no `var`, `List.of`, `Path.of`, records, ...), and compiles against Gson 2.2.4 and
      Log4j 2.0-beta9.
- [ ] Public API was only added to, never changed or removed: patches run against whatever core is newest.
- [ ] Nothing new can crash the game: library code catches and logs, unless the caller asked for the exception.
- [ ] I followed the [AI policy](https://github.com/prometheusreengineering/minecraft-lib/blob/main/CONTRIBUTING.md#ai): I wrote or understand every line, and I'm the one discussing
      this PR.

# Omnius

A Java library that evolves neural networks with NEAT (NeuroEvolution of Augmenting Topologies: networks start small, and evolution
adds nodes and connections), to put AI players and creatures into games and simulations.

The first version is in progress: the project is set up, but the library has no features yet. The
[design](docs/superpowers/specs/2026-12-24-omnius-redesign-design.md) describes what it will do.

## Building

Requires JDK 25. Gradle is downloaded by the wrapper. The commands work as written in PowerShell; in cmd, use `gradlew.bat`.

| Command | Does |
|---|---|
| `./gradlew build` | Compiles everything and runs the tests |
| `./gradlew assemble` | Makes the jars, in the `build/libs` folder of each module |

## Projects

- `omnius-core`: the library. Its only dependency is [Gson](https://github.com/google/gson).
- `omnius-viewer`: a Swing component that shows a network; depends on core.
- `omnius-examples`: programs that use the two. Not part of a release.

## Releases

Every change on `master` that passes all checks can become a release: [semantic-release](https://semantic-release.gitbook.io) reads
the commit messages since the last one, chooses the version, writes the notes and attaches the jars of core and viewer. The first
release is 1.0.0.

| Message starts with | New version |
|---|---|
| `fix:` or `perf:` | 1.0.0 → 1.0.1 |
| `feat:` | 1.0.0 → 1.1.0 |
| any of them, with a line `BREAKING CHANGE: ...` at the end | 1.0.0 → 2.0.0 |
| `docs:`, `test:`, `refactor:`, `build:`, `ci:`, `chore:` | none |

## License

[Apache License 2.0](LICENSE)

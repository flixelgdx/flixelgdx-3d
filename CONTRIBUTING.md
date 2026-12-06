# Contributing to FlixelGDX 3D

FlixelGDX 3D follows the same contribution guidelines as the main framework. Rather than duplicate them here (and
risk the two drifting out of sync), please read the canonical version:

> [!IMPORTANT]
> **All contribution guidelines live in the main framework repository:**
> **[flixelgdx/flixelgdx -> CONTRIBUTING.md](https://github.com/flixelgdx/flixelgdx/blob/master/CONTRIBUTING.md)**
>
> That document covers the JDK requirement, coding style, our stance on AI, commit conventions, and everything
> else expected of a contribution. It all applies here unchanged.

> [!NOTE]
> This repository is a work in progress. While that holds, changes are committed straight to `master` instead of
> going through branches and pull requests. Once the extension leaves that phase, the framework's branch and pull
> request workflow applies here too.

The only things specific to this repository are:

- **Building and testing.** The extension depends on the framework rather than standing alone, so how to build and
  test it locally is documented separately in **[COMPILING.md](COMPILING.md)**.
- **The 3D design rules.** Decisions such as the object model, the y-up coordinate system, and the degrees and
  radians naming are listed in **[AGENTS.md](AGENTS.md)** (which also holds this repository's AI-assistant
  instructions) and explained in **[ARCHITECTURE.md](ARCHITECTURE.md)**.

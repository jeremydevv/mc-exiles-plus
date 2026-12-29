# Canonical repository

Use https://github.com/jeremydevv/mc-exiles-plus for issues, worktrees, PRs and releases.

# Development workflow

Use GitHub as the source of truth. For each new feature or bug, open its issue, fetch dev, create the issue worktree, and open a draft PR into dev. Build and stage the current head locally, run the Fabric, Forge and version checks, enter the staged head and both JAR digests in the PR, and share the summary and private clip with the owner before selecting Ready for review. Only @jeremydevv accepts changes by merging the PR after reviewing Files changed and the clip. Promote only dev into main through a separate PR with the same review process. See [Contributing](CONTRIBUTING.md).

# Local UI testing

Use `./tools/test-ui-headless` for local shop and merchant UI checks. Share one headless worker per workstation across worktrees and agents. Test logic against fixtures with the renderer and physical input unavailable. Keep the active player profile and client separate. Graphical loader startup checks belong on a separate authorized test host.

# Player builds

Run `./tools/stage-public-release` on the current head or `gradlew.bat stagePublicRelease` on Windows. Review new player classes and changed resources before updating the release allowlists. Keep feature-use telemetry out of player builds and review new outbound requests. See [Build and compatibility](README.md#build-and-compatibility).

The Release workflow attaches both reviewed player JARs to GitHub Releases. Keep both SHA-256 values in the production PR. Modrinth uses its main-only GitHub environment. Keep publishing credentials and review clips private.

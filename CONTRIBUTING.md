# Contributing to Exiles+

## Start from dev

Open one [issue](https://github.com/jeremydevv/mc-exiles-plus/issues/new/choose) per feature or bug. Describe the expected behavior and how to test it. Fetch `origin/dev` and create a worktree for the issue.

```sh
git fetch origin dev
git worktree add -b fix/42-marker-offset ../exiles-plus-42 origin/dev
```

Commit and push the branch. Open a draft PR against `dev` with the issue number and test steps.

## Verify the current head

Use Java 25 to [build and stage the player JAR](README.md#build-and-compatibility). Record the commit from `git rev-parse HEAD` and the JAR digest from `shasum -a 256 build/public-release/*.jar`. Run both Fabric checks for Minecraft 26.4 and 26.4.1 and confirm that GitHub Actions passes on the same PR head.

Coordinate with the owner before any live test. Use the existing shared client after the owner hands it over. Use offline checks while the owner is playing. Record a short clip showing the starting state, action and result. Keep chat, account identifiers and personal settings out of the clip.

## Owner review

Enter the tested commit and JAR SHA-256 in the PR. Send the summary and clip privately to @jeremydevv. Once both checks pass, select **Ready for review**. If the head changes, return the PR to draft and repeat verification.

Only @jeremydevv accepts changes by reviewing **Files changed** and the clip, then merging the PR on GitHub. Promote `dev` into `main` through a separate draft PR with the same checks and review. Summarize the accepted changes for players.

## Releases

Review changed player classes and resources before updating the release allowlists. Document the purpose and destination of new network requests. Each new version promoted from dev to main runs the Release workflow. It verifies the production merge and JAR digest, tests the same JAR on both Minecraft versions and attaches it to GitHub Releases. Modrinth receives those bytes when the main-only environment has its publishing token and the repository variable `MODRINTH_PUBLISH_ENABLED` is `true`. To publish the initial snapshot version or retry a reviewed promotion, dispatch Release on main with the version and full production merge SHA.

Each new version promoted to main also uploads the smoke-tested JAR to CurseForge project 1910773 using the main-only `curseforge` environment. CurseForge moderates uploads. If the upload job fails, check the project's Files tab for the file before rerunning the failed job. A manual Release dispatch skips CurseForge to avoid resubmitting an existing version.

Run `./tools/stage-public-release --forge` with Java 25 to stage the Forge JAR in `forge/build/public-release/`. The Forge workflow starts isolated clients for both supported Minecraft versions using one staged JAR. Add its digest to the production PR on a separate line beginning with `Forge JAR SHA-256:`. A reviewed promotion introducing the Forge edition or increasing the mod version publishes it to Modrinth and CurseForge. Supply Forge release notes under `releases/forge/<version>.md`.

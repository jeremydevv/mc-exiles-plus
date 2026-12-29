# Contributing to Exiles+

## Start from dev

Open one [issue](https://github.com/jeremydevv/mc-exiles-plus/issues/new/choose) per feature or bug. Describe the expected behavior and how to test it. Fetch `origin/dev` and create a worktree for the issue.

```sh
git fetch origin dev
git worktree add -b fix/42-marker-offset ../exiles-plus-42 origin/dev
```

Commit and push the branch. Open a draft PR against `dev` with the issue number and test steps.

## Verify the current head

Use Java 25 to [build and stage both player JARs](README.md#build-and-compatibility). Record the current commit and the SHA-256 of each file.

```sh
./tools/stage-public-release
./tools/stage-public-release --forge
git rev-parse HEAD
shasum -a 256 build/public-release/*.jar forge/build/public-release/*.jar
```

Check the release version test and the Fabric and Forge client startups for Minecraft 26.4 and 26.4.1 on this exact PR head. Compare the uploaded files with the local builds.

Coordinate with the owner before any live test. Use the existing shared client after the owner hands it over. Use offline checks while the owner is playing. Record a short clip showing the starting state, action and result. Keep chat, account identifiers and personal settings out of the clip.

## Owner review

Enter the tested commit and both SHA-256 values in the PR. Send the summary and clip privately to @jeremydevv. Once all checks pass, select **Ready for review**. If the head changes, return the PR to draft and repeat verification.

Only @jeremydevv accepts changes by reviewing **Files changed** and the clip, then merging the PR on GitHub. Promote `dev` into `main` through a separate draft PR with the same checks and review. Summarize the accepted changes for players.

## Releases

Review changed player classes and resources before updating the release allowlists. Document the purpose and destination of new network requests. Each new version promoted from dev to main runs the Release workflow. It verifies the production merge and both reviewed JAR digests. The GitHub release stays in draft until both the Fabric and Forge files match the approved builds. The Fabric publication job rechecks the same JAR on both Minecraft versions. Modrinth receives those bytes when the main-only environment has its publishing token and the repository variable `MODRINTH_PUBLISH_ENABLED` is `true`. To publish the initial snapshot version or retry a reviewed promotion, dispatch Release on main with the version and full production merge SHA.

Each new version promoted to main also uploads the smoke-tested JAR to CurseForge project 1910773 using the main-only `curseforge` environment. CurseForge moderates uploads. The uploader checks the client, loader and game versions before each submission. If an upload fails, inspect the project’s Files tab before any further attempt. Never resubmit a file already listed or awaiting review. A manual Release dispatch skips CurseForge by default.

**Recover a missing CurseForge file** from a published stable GitHub release. Check the [project files](https://authors.curseforge.com/#/projects/1910773/files) for the exact loader and version, including files under review. In the Release workflow on main, enter the current version and the full SHA of the owner-merged production commit. Set the CurseForge option to **check** for a read-only catalog check. If the check passes and the file is missing, select **fabric** or **forge** to submit just that edition. Confirm the returned file ID in the author dashboard. These options compare both JARs and changelogs with the published tag and skip GitHub and Modrinth publication. They do not change the tag or version.

The Forge workflow starts isolated clients for both supported Minecraft versions using one staged JAR. A reviewed version increase also publishes that file to Modrinth and CurseForge. Both loaders share the same change list and get separate installation instructions. The GitHub publisher rejects mismatched lists before creating a tag.

### Automatic version preparation

For a player-facing PR, add one sentence to `releases/changes/<issue>.<kind>.md`. Choose `patch` for a compatible fix, `minor` for a compatible feature or deprecation, and `major` for a breaking public change. We use those same categories during 0.x development. Documentation and CI-only changes can omit a note.

For a reviewed patch-only release that skips version numbers, add the exact stable version on one line in `releases/next-patch` after the change notes land. It must advance the patch within the current major and minor series. The prepared PR consumes the file and the version check reads the target from dev.

After a merge to dev, the **Release version** workflow calculates one stable version using the highest pending change, resets lower components, and prepares both loaders’ release notes on a release branch. Open the native PR from the workflow summary. Review the newest candidate if more changes land before merging. GitHub tests the version and notes on the PR. The owner then promotes dev to main through the usual release review. A version preparation alone does not publish either JAR.

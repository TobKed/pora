# Releases

## One time: make the signing key

```bash
./scripts/create-release-key.sh
```

The script makes a key in `.pora-release-key`, which git ignores, and stores it as two secrets of the GitHub repository. Keep a copy of that folder in a safe place outside of the repository, because `git clean -fdx` deletes it. Android accepts an update only if the same key signed it.

## Each release

1. In `gradle.properties`, increase `app.versionCode` by 1 and set `app.versionName`.
2. Write the release notes in `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`. The limit is 500 characters.
3. Commit and push. Wait until the build is green.
4. Push a tag with the same version:

```bash
git tag v0.1.1 && git push origin v0.1.1
```

GitHub then tests and builds the app in one job, without the key. A second job signs the APK, checks that the certificate is the same as in release 0.1.0, and publishes it with its checksum and the release notes. The second job runs no code from the repository or from a library, so a bad library cannot read the key.

After the release, add the version and its commit ID to `fdroid.yml`.

## Updates of libraries and actions

Dependabot opens a pull request each month. Each GitHub action has a fixed commit ID, so nobody can change it later under the same version.

## Our own F-Droid source

After each release, the workflow `F-Droid source` makes the source again from the APKs of all releases and publishes it on GitHub Pages. You do nothing. To start it by hand:

```bash
gh workflow run fdroid.yml
```

The address is `https://tobked.dev/pora/fdroid/repo`. The texts and pictures come from `fastlane/`, and the settings are in `fdroid/`.

The source has its own key. `./scripts/create-fdroid-key.sh` made it in `.pora-fdroid-key`, which git ignores, and stored it as two secrets of the GitHub repository. Keep a copy of that folder in a safe place outside of the repository. Do not make a new key: people who added the source trust only this one.

The workflow installs `fdroidserver` with fixed checksums. To update it, change the version here and run:

```bash
echo 'fdroidserver==2.4.6' | uv pip compile - --generate-hashes --python-version 3.12 --python-platform x86_64-manylinux_2_28 --no-header -o fdroid/requirements.txt
```

## The official F-Droid catalogue

The repository has what F-Droid needs: a free license, only free libraries, no trackers, version tags, and the store texts in `fastlane/`. [`fdroid.yml`](fdroid.yml) is a draft of the recipe.

Before you send it to F-Droid:

1. For each version, set the `commit` in the recipe to the full commit ID of its tag.
2. Copy the recipe to `metadata/io.github.tobked.pora.yml` in your fork of [fdroiddata](https://gitlab.com/fdroid/fdroiddata), and open a merge request.

The build is reproducible: a build on a Mac and a build on GitHub gave the same file. F-Droid can therefore publish the APK with your signature, and people can change between GitHub and F-Droid without a new install.

The [F-Droid policy](https://f-droid.org/en/docs/Inclusion_Policy/) asks for 6 months of development in public. Pora is public since 28 December 2026. There are exceptions, for example for an app that has users already.

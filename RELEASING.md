# Releases

## One time: make the signing key

```bash
./scripts/create-release-key.sh
```

The script makes a key in `~/pora-release-key` and stores it as two secrets of the GitHub repository. Keep a copy of that folder in a safe place. Android accepts an update only if the same key signed it.

## Each release

1. In `gradle.properties`, increase `app.versionCode` by 1 and set `app.versionName`.
2. Write the release notes in `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`. The limit is 500 characters.
3. Commit and push. Wait until the build is green.
4. Push a tag with the same version:

```bash
git tag v0.1.0 && git push origin v0.1.0
```

GitHub then tests, builds and signs the app. It publishes a release with the APK, its checksum and the release notes.

## F-Droid

The repository has what F-Droid needs: a free license, only free libraries, no trackers, version tags, and the store texts in `fastlane/`. [`fdroid.yml`](fdroid.yml) is a draft of the recipe.

Before you send it to F-Droid:

1. Make the repository public. F-Droid builds the app from the public source code.
2. Publish a release, and set the `commit` in the recipe to the full commit ID of its tag.
3. Copy the recipe to `metadata/io.github.tobked.pora.yml` in your fork of [fdroiddata](https://gitlab.com/fdroid/fdroiddata), and open a merge request.

The [F-Droid policy](https://f-droid.org/en/docs/Inclusion_Policy/) asks for 6 months of development in public. There are exceptions, for example for an app that has users already.

# Building Sonora with Codemagic

The root `codemagic.yaml` configures the **Sonora Android Release (Mobile, TV, Wear OS)** workflow. It produces signed production APKs with the same Gradle tasks and signing variables as GitHub Actions.

## First-time configuration

1. In Codemagic, add the Sonora-music repository using the GitHub integration.
2. Use the YAML workflow configuration, and choose the branch you want to build.
3. In the app or team environment variables create a group called `sonora_release`.
4. Configure the following variables (the same values used for your working GitHub Actions release):

| Variable | Required | Purpose |
| --- | --- | --- |
| `LISTEN_TOGETHER_SERVER` | Yes | Public HTTPS origin of the Listen Together backend |
| `KEYSTORE_BASE64` | Yes | Base64-encoded existing release keystore (secret) |
| `KEYSTORE_PASSWORD` | Yes | Release keystore password (secret) |
| `KEY_ALIAS` | Yes | Existing signing key alias (secret) |
| `KEY_PASSWORD` | Yes | Existing signing key password (secret) |
| `LASTFM_API_KEY` | Optional | Last.fm integration (secret) |
| `LASTFM_SECRET` | Optional | Last.fm integration (secret) |
| `SECRET_MIXTAPE_URL` | Optional | Existing configured secret mixtape endpoint (secret) |

Mark credentials as Secret in the Codemagic UI. GitHub Actions secrets do not automatically transfer to Codemagic. Do not generate a replacement signing key for an existing public APK: it must use the same key for Android updates and Wear OS pairing. Never commit the keystore or passwords.

## Start a build

- In the Start new build dialog, select the desired branch and the Sonora Android Release workflow.
- Select `platform`: `mobile` (default), `tv`, `wear`, or `all`.
- Leave `run_regression_tests` enabled for normal release builds. Disable it only for an explicitly requested quick APK build.
- Start the build manually. Automatic builds and app-store publishing are not enabled by this configuration.
- On success, download selected signed APKs from the build artifacts. Mobile and TV use the universal APK; Wear OS uses its output APK.

The workflow uses Java 17, the mac_mini_m2 instance, SDK platforms 36 and 37, CMake 3.22.1 and the shared NDK setup script. Mobile may build the watch companion as an internal Gradle dependency, but only the selected platform APKs are collected. Gradle caches are reused; credentials and APKs are not cached.

If the pipeline fails in the configuration step, verify the environment variable group and that the original keystore is valid. If it fails during SDK/NDK setup, check the Codemagic build machine logs before changing compiler or Gradle versions.

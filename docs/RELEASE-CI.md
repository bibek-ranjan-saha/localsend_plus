# CI and release guide

Both flavors are built, linted and unit-test tasks are run on pull requests and master. Download debug APKs and reports from Actions. Unit-test tasks may have no sources; add meaningful tests and TV remote instrumentation before treating CI as a full QA gate.

For signed release bundles, create a GitHub environment named release and configure the existing Play upload key as environment secrets:

- ANDROID_KEYSTORE_BASE64
- ANDROID_STORE_PASSWORD
- ANDROID_KEY_ALIAS
- ANDROID_KEY_PASSWORD

Use your existing upload key, not a replacement. Never commit it or paste secrets into issues. Configure environment approval if available. Publish a GitHub release from a reviewed master commit to build signed bundles. Download both AABs and their R8 maps from Actions and upload each to the appropriate Play track. This workflow does not automatically publish to Play.

Verify SDK 37 availability and the checked-in Gradle distribution in the first run. Verify Firebase configuration, mapping upload behavior, version codes, physical TV remote navigation and mobile behavior before release.

## Discoverability

Suggested repository description: Open-source Wi-Fi file transfer for Android TV, Google TV and Android phones, with a file manager, media player and SFTP support.

Suggested topics: android, android-tv, google-tv, localsend, file-transfer, local-network, kotlin, jetpack-compose, sftp, file-manager, media-player, open-source.

Pin the repository on your GitHub profile, enable private vulnerability reporting, add a genuine app screenshot as social preview and link the published Play listing in the About panel. Enable required checks after successful CI runs.

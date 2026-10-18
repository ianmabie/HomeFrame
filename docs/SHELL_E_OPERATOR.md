# Public build and operation notes

Frame source version **1.8 / code 9 source**. Use an authorized build/sign entrypoint with an isolated Android source sibling and fresh output directory. Preserve the signing identity and private configuration in the authorized build environment. No new key or updater companion is part of this release.

A blank generated read token reuses the installed app's private preferences during a matching-signer update. Preserve app data; installation and on-device acceptance remain separate owner actions. Build/signing alone does not establish installation, rendering, restart behavior or source publication.

For the public feature guide and remaining device checks, see [RELEASE_1_8.md](RELEASE_1_8.md). Content publication still requires the existing exact-content acceptance workflow; display changes do not grant a weekly publication.

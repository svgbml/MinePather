# Releasing on Modrinth

Only the public edition (MinePather, which draws routes and never presses keys) goes on Modrinth. When a GitHub release is published in [svgbml/MinePather](https://github.com/svgbml/MinePather), the workflow `.github/workflows/modrinth.yml` builds every version in `versions/` and uploads each jar to Modrinth as a version of its own: game versions from `mc_range` in its `versions/<v>/gradle.properties`, loader Fabric, Fabric API required, and the release notes as the changelog. The workflow is in both repositories but only runs in the public one.

## Before the first release: check the rules

Read [Modrinth's content rules](https://modrinth.com/legal/rules) yourself before you submit. Three points matter for this project:

- **Generative AI (section 6).** A project whose contents are "primarily or entirely a product of AI output" may not be published publicly, and a project with a substantial share of AI-written code must set the "Contains AI-generated content" disclosure. Much of this code was written with Claude, so set the disclosure, and judge honestly whether the rule allows the project at all before you submit. Images on the page (icon, gallery, description) may not come from an AI image generator either: use your own screenshots, and check where `icon.png` came from.
- **Cheats (section 3).** A client mod counts as a cheat if it "gives an unfair advantage in a multiplayer setting" without a server-side opt-out. MinePather doesn't move the player, but it does find parkour routes, and it has no server opt-out. The description below says plainly that servers may forbid it; a moderator may still ask for an opt-out.
- **Licence.** The repository has no licence file yet. Pick one (MIT if anyone may reuse the code, LGPL-3.0 like Baritone if changes must stay open, or All Rights Reserved), add it as `LICENSE`, and choose the same one on Modrinth.

## Steps

1. **Create the project** on [modrinth.com](https://modrinth.com) (Create a project): type Mod, name `MinePather`, URL `minepather`, visibility as you like. It stays a draft until you submit it.
2. **Fill in the page** with the texts below: summary, description, licence, source link `https://github.com/svgbml/MinePather`, issues link `https://github.com/svgbml/MinePather/issues`. Environment: client side required, server side unsupported. Categories: Utility (and, if you like, Transportation). Add a few in-game screenshots to the gallery.
3. **Make a token**: your profile picture > Settings > Personal access tokens > Create a token. Scopes: Read projects, Read versions, Create versions, Write versions. Give it an expiry date and copy it once.
4. **Give GitHub the token and the project**: in the public repository, Settings > Secrets and variables > Actions.
   - Secrets tab > New repository secret: name `MODRINTH_TOKEN`, value the token.
   - Variables tab > New repository variable: name `MODRINTH_PROJECT_ID`, value the project's ID (on the project page: the ⋯ menu > Copy ID).
5. **Cut a release** the way the next section says.
6. **Submit for review** on Modrinth once the first versions are there (the project page shows a checklist). Later releases need no review.

## Cutting a release

1. Set `version=` in `gradle.properties` and the README's download table to the new version.
2. Commit and push.
3. In the public repository on GitHub: Releases > Draft a new release, tag `v<version>` (for example `v0.4.0`; the workflow stops when the tag doesn't match `version=`), title and notes as you like (the notes become the Modrinth changelog), Publish release. Mark it a pre-release to upload the versions as beta.
4. Watch Actions > Modrinth release: one job per Minecraft version. A job that fails can be re-run on its own.

The workflow doesn't attach jars to the GitHub release; upload those by hand as before.

To stop uploading, delete the secret or the variable; the jobs then fail instead of uploading.

## Summary

Finds parkour routes where there's no visible path and draws them in the world, each jump checked with a copy of the game's own movement physics. You run the route yourself.

## Description

MinePather finds parkour routes where no path is visible (from a footpath onto bushes, up a tree, across to a roof) and draws them in the world as a blue line. It never presses your keys or turns your camera: you run every route yourself.

Every jump on a route is checked with a copy of the game's own movement physics, with the differences between Minecraft versions included, so a drawn jump is one a player can make. A setting decides how hard the jumps may be: lower takes a longer route with easier jumps.

It doesn't find every route. Some jumps it rarely finds, and on a large or busy map a route can take a while to work out.

**Install**

1. Install Fabric Loader for your Minecraft version, and Fabric API.
2. Put the MinePather jar for your version in the `mods` folder, next to Fabric API. Remove any older MinePather jar first.
3. Start the game, open a world or join a server, and type `#help` in chat.

Minecraft 1.16.5 and 1.17.1 need Java 16 or newer; the official launcher starts 1.16.5 with Java 8, so pick a Java 17 install in the profile.

**Commands**

Commands start with `#` in chat (they stay on your computer and are never sent to the server), or `/pk`.

| Command | What it does |
|---|---|
| `#path <x> <y> <z>` / `#path <x> <z>` | Find a route to that block and draw it. The chat says how many seconds of running it is. |
| `#path clear` | Hide the route. |
| `#checkpoint add <x> <y> <z>` / `here` / `list` / `remove <n>` / `clear` | A route goes through the checkpoints in order, so a long route can be split into parts. |
| `#difficulty [0-10]` | How hard the jumps may be (default 8). |
| `#ignorefall <true\|false>` | Treat falls as harmless, for maps without fall damage. |
| `#barriers [true\|false]` | Show the barriers near you as red boxes. |
| `#export ...` | Save the blocks around you for the offline lab on GitHub. |
| `#stop` | Stop a search and hide the route. |

Keys: **M** opens a menu with the same actions and the settings, **B** shows barriers, **K** saves the chunks around you, **X** stops a search. They can be changed under Options > Controls.

**Multiplayer**

Everything runs on your client and nothing is sent anywhere. The mod only sees the chunks your client has loaded, and it can't read a map's command blocks on a server. Many parkour servers don't allow route helpers: check a server's rules before you use it there.

**Source**

The code, the offline lab and the jump course it is tested on are on [GitHub](https://github.com/svgbml/MinePather). Report problems under [Issues](https://github.com/svgbml/MinePather/issues).

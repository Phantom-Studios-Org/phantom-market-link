# PhantomMarket Link

A client-side [Fabric](https://fabricmc.net/) addon for [Litematica](https://github.com/maruohon/litematica)
that connects Minecraft to your [PhantomMarket](https://market.phantom-node.com) account.

Log in once from Litematica's main menu, and schematics you send from the PhantomMarket
website drop straight into your game: they are downloaded, saved to Litematica's schematics
folder, and (when you're in a world) loaded as a placement automatically.

## What it does

- Adds a button to the bottom-right of **Litematica's main menu**:
  - Logged out → **"Login with Phantom Market"** — starts the OAuth device flow and opens your browser.
  - Logged in → **"Connected to `<username>`"** — a live WebSocket link to PhantomMarket.
    Clicking it asks you to confirm, then logs out.
- Holds a persistent WebSocket to the PhantomMarket gateway (auto-reconnects with backoff).
- When you press **Send to game** on the website, the mod downloads that schematic over HTTPS,
  saves it as `<slug>.<ext>` into Litematica's schematics directory, shows an in-game message,
  and — if you're in a world and it's a `.litematic` — loads it as a placement.
- Reports which world/server you're in so the website can show where a schematic will land.
- **Record replay** (only for your own builds sent from PhantomMarket, pasted in the world):
  a button in Litematica's main menu records what you do to the build and when: empty-hand
  right-clicks, left-clicks, steps on plates and tripwires (yours or a mob's), items and arrows
  that reach it, items put in or taken out of its containers, and blocks placed or broken in or
  next to it. On Stop it uploads them over HTTPS to your PhantomMarket account (positions, ticks
  and the ids of those blocks and items, nothing else), where Redstone Lab offers them as a
  replay draft. What can't be repeated (an item with a name or damage, a minecart) is only
  counted.
  Nothing is recorded or sent unless you press Record.

## What it sends

Nothing until you log in. After that, only to PhantomMarket (`market.phantom-node.com`), over HTTPS:

- your Minecraft username and version and a random id for this run of the game, while connected;
- the name of the world or server you are in (its address if it has no name);
- whether each schematic you send to the game arrived, or why it failed;
- a recording, when you press Record and then stop it: the build, positions, ticks and ids of the blocks, items and
  projectiles involved.

Logging out closes the connection and ends the session.

## Supported versions

Fabric only. Built with [Stonecutter](https://stonecutter.kikugie.dev/); active/pinned version is **26.2**.

| Minecraft | Java | Litematica | MaLiLib        |
|-----------|------|------------|----------------|
| 1.20.1    | 17   | 0.15.4     | 0.16.3         |
| 1.20.4    | 17   | 0.17.4     | 0.18.4-alpha.1 |
| 1.21.1    | 21   | 0.19.61    | 0.21.10        |
| 1.21.4    | 21   | 0.21.7     | 0.23.5         |
| 1.21.11   | 21   | 0.26.12    | 0.27.16        |
| 26.1      | 25   | 0.27.10    | 0.28.9         |
| 26.2      | 25   | 0.28.4     | 0.29.3         |
| 26.3      | 25   | 0.29.0     | 0.30.1         |
| 26.4      | 25   | 0.30.0     | 0.31.0         |

The table is what each jar is **built** against (the rest of the pins are in
`versions/<mc>-fabric/gradle.properties`); the shipped `fabric.mod.json` requires
`litematica`/`malilib` `>=` those versions and that Minecraft version (on 26.x its patches
too, e.g. 26.4.1). Litematica and MaLiLib are pulled from the
[Modrinth Maven](https://docs.modrinth.com/docs/tutorials/maven/).

MC 26.0+ ships a **deobfuscated** jar (Mojang dropped published mappings), so those
versions use no Yarn and are built with plain `fabric-loom`; everything older is built
with `fabric-loom-remap` (intermediary → Yarn). The handful of vanilla calls that differ
between the two naming schemes are gated per-version with Stonecutter (see the `mc26`
constant in `build.gradle.kts`); all Litematica/MaLiLib API is naming-stable across both.

## Building

Requires a JDK 25 (used to run Gradle — needed so Loom can set up MC 26.x; per-version
compilation still uses Java toolchains 17/21/25 as per the table).

```bash
# Build every supported version (jars land in versions/<mc>-fabric/build/libs/)
./gradlew chiseledBuild

# Build (or just compile) only the active version
./gradlew build
./gradlew compileJava

# Switch the active version, then build
./gradlew "Set active project to 1.20.1-fabric"
./gradlew build
```

## Configuration

On first launch the mod writes `config/phantom-market-link.json`:

```json
{
  "baseUrl": "https://market.phantom-node.com",
  "gatewayUrl": "wss://market.phantom-node.com/link/connect",
  "sessionToken": null,
  "phantomUsername": null
}
```

- `baseUrl` — PhantomMarket web origin (HTTP API + device flow). Only `*.phantom-node.com` over HTTPS, or localhost.
- `gatewayUrl` — WebSocket URL (`/link/connect` on the same marketplace worker).
- `sessionToken` — your BetterAuth session token, written after you log in. **Keep it secret** (it is never logged).
  Log out before sharing your `config` folder or exporting a modpack with it: that ends the session on the server too.
- `phantomUsername` — cached display name for the button.

`config/phantom-market-link-sent.json` keeps which PhantomMarket build each file saved by
**Send to game** is (slug and file hash, last 200), so Record knows what it is recording.

## License

[MIT](LICENSE)

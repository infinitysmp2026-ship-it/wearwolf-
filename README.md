# PIXY WEREWOLF — Fabric mod source (Minecraft Java 1.21.11)

Supernatural werewolf powers:

* **Summoning Domain (G)** – a dark 50-block domain, two hunting **Werewolf Beasts** (four-legged, custom model).
* **Werewolf Transformation (H, press again to revert)** – a humanoid **Werewolf** (custom model), speed/jump/resistance
  and a **super punch** (3x damage, big knockback, shockwave).

Source only: **no JAR is included, you build it yourself.**

## Requirements
* JDK **21** (Gradle 9.2.1 needs JDK 17+, Minecraft 1.21.11 needs 21)
* Internet access on first build (Gradle downloads Loom, Minecraft, Yarn mappings, Fabric API)
* Pinned versions (`gradle.properties`): Minecraft 1.21.11, Yarn `1.21.11+build.4`, Fabric Loader 0.18.4,
  Fabric Loom `1.14-SNAPSHOT`, Fabric API `0.141.1+1.21.11`. Cross-check at https://fabricmc.net/develop/

## Build
The Gradle *wrapper JAR* could not be bundled (the project was prepared offline). Pick one:

1. **IntelliJ IDEA (easiest):** File > Open the folder, let it import. Run the Gradle task `build`.
2. **Command line, with Gradle 9.2.1 installed:**
   ```
   gradle wrapper --gradle-version 9.2.1
   ./gradlew build          (Windows: gradlew.bat build)
   ```
The mod JAR appears in `build/libs/pixy-werewolf-1.0.0.jar` (not the `-sources` one).
Test in a dev client with `./gradlew runClient`.

## Install
Put the JAR and **Fabric API** into `.minecraft/mods` with a Fabric Loader 0.18+ profile for 1.21.11.
Install on both client and server for multiplayer.

## Controls & commands
* G = Summoning Domain, H = transform / untransform (rebind in Options > Controls > PIXY WEREWOLF)
* `/pixywerewolf summon | transform | untransform | reload` — same permission as vanilla `/gamemode` (operators).
  Commands ignore cooldowns.

## Config — `config/pixywerewolf.json` (created on first launch, validated/clamped, `/pixywerewolf reload`)
Domain radius/duration, beast count/lifetime/health/damage, summon cooldown, transformation duration/cooldown/animation
length, speed/jump/attack bonuses, resistance level, punch damage multiplier/knockback/cooldown, shockwave radius,
`powersEnabledInMultiplayer`. (Beast health/damage/speed are read at startup; restart to change them.)

## How it works
* Server-authoritative: keys only send a request; cooldowns, spawning, targeting, damage and knockback run on the server.
* Beasts never target their summoner; only Survival players inside the domain are targets (not Creative/Spectator/Adventure);
  they pick the nearest target, share it with the sibling beast, scan every 10 ticks, and are never saved to disk.
* Transformation: the player is made invisible and a synced `WerewolfBodyEntity` (custom model) mirrors them, so other
  players see the werewolf. It hides itself for you in first person. Everything is removed on expiry, death, respawn,
  disconnect or dimension change.
* Domain visuals are client-side only (screen darkening/haze overlay + particles near you); no blocks are changed.

## Honest limitations (please read)
* **Not compiled or run.** I had no network/Minecraft in my environment. 1.21.11 changed many APIs (render states, Yarn
  renames), so expect to fix a few compile errors. Likely spots: `Compat.java` (world/position helpers),
  `ModelTransform.of(...)` in both models, `HudRenderCallback` (deprecated), `KeyBinding.Category`, `DustParticleEffect(int,float)`.
* **Sounds:** no original audio files; vanilla sound events are used (Ravager, Warden, Ender Dragon...). Swap them in `AbilityManager`
  / `WerewolfBeastEntity`, or add a `sounds.json` and your own `.ogg` files.
* **Eyes do not truly glow** in the dark (no emissive render layer); they are bright texture pixels.
* **Reference images were never received**, so both models/textures are original designs from your text description,
  not copies of your images. Textures are procedural; repaint them in an image editor (layout: `tools/generate_assets.py`).
* Transformation uses an invisible player + body entity, not a replaced player skin. Armor/held items stay visible, the
  first-person arm is still the normal arm, and the body can trail the player by up to ~3 ticks.
* Domain "fog" is a screen overlay, not real fog. Death animation is vanilla's fall-over; attack animation = jaw/arm swing.
* Not tested: multiplayer sync, dimension change, disconnect cleanup. Invisibility also reduces mob detection range.
* No GeckoLib: models are plain vanilla `ModelPart` code.

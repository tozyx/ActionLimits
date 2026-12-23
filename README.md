# Action Limits

[简体中文](README.zh-CN.md) · [Developer guide](developer-docs/README.md) · [Wiki](https://github.com/tozyx/ActionLimits/wiki/Home)

**Minecraft Java 1.21.1 · Java 21 · Fabric / NeoForge · In development**

Action Limits gives mod and pack authors per-player crafting quotas. It ships without recipes or restrictions. Rules can count crafts or output items. Item use limits are still planned.

## Installation

- **Multiplayer:** Action Limits supports server-only installation on Fabric and NeoForge. The server enforces crafting limits and saves player usage. Players can join without Action Limits on their clients. Check each add-on and other mod for its own client requirements.
- **Singleplayer:** Install Action Limits in your local game instance.

On Fabric, install Fabric API wherever you install Action Limits.

## Support

- Vanilla crafting tables and inventory crafting support normal and Shift clicks. The Crafter follows the automation policy.
- Optional integrations cover selected crafting paths in Create (Mechanical Crafter), AE2, Refined Storage, Sophisticated Backpacks and Sophisticated Storage. See [Compatibility](developer-docs/compat/README.md).
- Use Fabric Loader 0.16.0 or later with Fabric API, or NeoForge 21.1.219 or later.

## Quick start

Try the one-elytra-per-player example in [Data pack rules](developer-docs/datapack/README.md) or [KubeJS scripts](developer-docs/kubejs/README.md). For add-ons, see the [Java API](developer-docs/api/README.md).

Use your own namespace for new recipes and reference the full recipe ID in your rule. See [recipe IDs and JEI attribution](developer-docs/README.md#recipe-ids).

## Add-on development

[Elytra Once](https://github.com/tozyx/ElytraOnce) is an **Architectury add-on targeting both Fabric and NeoForge**. It registers one shared rule in Common. Each player can craft one elytra per save using its recipe.

| Project | Action Limits dependency |
| --- | --- |
| [Architectury](developer-docs/api/README.md#architectury) | Common for compilation, plus the matching build in each platform module |
| [Fabric Loom](developer-docs/api/README.md#fabric-loom) | Fabric only |
| [NeoForge ModDevGradle](developer-docs/api/README.md#moddevgradle) | NeoForge only |

Add this repository to the single-platform `build.gradle`. For Architectury, put the same block inside `subprojects { ... }` in the root build script.

```groovy
repositories {
    maven {
        url = uri(providers.gradleProperty('tozyx_maven_url').getOrElse('https://tozyx.github.io/maven/'))
        content { includeGroup 'com.tozyx.actionlimits' }
    }
}
```

The default is [GitHub Pages](https://tozyx.github.io/maven/). To use the [Cloudflare mirror](https://tozyx-maven.pages.dev/), set `tozyx_maven_url=https://tozyx-maven.pages.dev/` in `gradle.properties` and reload Gradle.

Choose the matching lines for your module’s `dependencies` block.

### Architectury · Fabric + NeoForge

```groovy
// common/build.gradle
modCompileOnly 'com.tozyx.actionlimits:actionlimits-common-1.21.1:0.1.1'

// fabric/build.gradle
modImplementation 'com.tozyx.actionlimits:actionlimits-fabric-1.21.1:0.1.1'

// neoforge/build.gradle
modImplementation 'com.tozyx.actionlimits:actionlimits-neoforge-1.21.1:0.1.1'
```

### Fabric Loom

```groovy
modImplementation 'com.tozyx.actionlimits:actionlimits-fabric-1.21.1:0.1.1'
```

### NeoForge ModDevGradle

```groovy
implementation 'com.tozyx.actionlimits:actionlimits-neoforge-1.21.1:0.1.1'
```

Declare `actionlimits` as required in the loader metadata. See the [API guide](developer-docs/api/README.md) for entry points and registration.

## Local development

This Architectury project uses Gradle. Run the common tests and both builds, then choose a development client.

```powershell
.\gradlew.bat :common:test :fabric:build :neoforge:build
.\gradlew.bat :fabric:runClient
.\gradlew.bat :neoforge:runClient
```

Replace `runClient` with `runServer` for a development server. Use `./gradlew` on Linux and macOS. Find the jars in `fabric/build/libs` and `neoforge/build/libs`.

[GPL-3.0-only with the Minecraft linking exception](LICENSE)

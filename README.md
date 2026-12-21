# Action Limits

[简体中文](README.zh-CN.md) · [Developer guide](developer-docs/README.md) · [Wiki](https://github.com/tozyx/ActionLimits/wiki/Home)

**Minecraft Java 1.21.1 · Java 21 · Fabric / NeoForge · In development**

Action Limits gives mod and pack authors per-player crafting quotas. It ships without recipes or restrictions. Rules can count crafts or output items. Item use limits are still planned.

## Support

- Vanilla crafting tables and inventory crafting support normal and Shift clicks. The Crafter follows the automation policy.
- Optional integrations cover selected crafting paths in Create (Mechanical Crafter), AE2, Refined Storage, Sophisticated Backpacks and Sophisticated Storage. See [Compatibility](developer-docs/compat/README.md).
- Use Fabric Loader 0.16.0 or later with Fabric API, or NeoForge 21.1.219 or later.

## Quick start

Try the one-elytra-per-player example in [Data pack rules](developer-docs/datapack/README.md) or [KubeJS scripts](developer-docs/kubejs/README.md). For add-ons, see the [Java API](developer-docs/api/README.md).

## Maven dependencies

Add this to the root `build.gradle` of your Architectury add-on. The default is [GitHub Pages](https://tozyx.github.io/maven/). To use the [Cloudflare Pages mirror](https://tozyx-maven.pages.dev/), set `tozyx_maven_url=https://tozyx-maven.pages.dev/` in `gradle.properties` and reload Gradle. Remove the property to switch back.

```groovy
subprojects {
    repositories {
        maven {
            url = uri(providers.gradleProperty('tozyx_maven_url').getOrElse('https://tozyx.github.io/maven/'))
            content { includeGroup 'com.tozyx.actionlimits' }
        }
    }
}
```

Add the matching line to each module’s `dependencies` block. Both platform jars include the shared code. Use `common` only for compilation. Configure the loader and Fabric API separately.

```groovy
// common/build.gradle
modCompileOnly 'com.tozyx.actionlimits:actionlimits-common-1.21.1:0.1.0'

// fabric/build.gradle
modImplementation 'com.tozyx.actionlimits:actionlimits-fabric-1.21.1:0.1.0'

// neoforge/build.gradle
modImplementation 'com.tozyx.actionlimits:actionlimits-neoforge-1.21.1:0.1.0'
```

## Local development

This Architectury project uses Gradle. Run the common tests and both builds, then choose a development client.

```powershell
.\gradlew.bat :common:test :fabric:build :neoforge:build
.\gradlew.bat :fabric:runClient
.\gradlew.bat :neoforge:runClient
```

Replace `runClient` with `runServer` for a development server. Use `./gradlew` on Linux and macOS. Find the jars in `fabric/build/libs` and `neoforge/build/libs`.

[GPL-3.0-only with the Minecraft linking exception](LICENSE)

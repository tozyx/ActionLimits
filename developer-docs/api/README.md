# Action Limits · Crafting API

[简体中文](README.zh-CN.md) · [Documentation](../README.md) · [Data packs](../datapack/README.md) · [KubeJS](../kubejs/README.md) · [Compatibility](../compat/README.md) · [Example](#example) · [Reference](#reference)

## Set up an add-on

Action Limits tracks usage by **world save, player UUID and rule ID**. Dimensions in the same save share usage. Your add-on supplies rules. Action Limits checks and records crafts that pass through its supported crafting hooks.

1. Add the matching Action Limits build to your development compile and runtime dependencies. Fabric also requires Fabric API. The example uses Mojang mappings.
2. Declare `actionlimits` as a required dependency in your add-on's `fabric.mod.json` under `depends` or in `META-INF/neoforge.mods.toml`. Install the matching platform build in the test instance.
3. Import only `com.tozyx.actionlimits.api.craft` and its `matcher` subpackage. Classes under `internal` may change.
4. Copy the [example](#example) into your add-on. Call `ExampleLimits.init()` once from Fabric's `onInitialize()` or the NeoForge mod constructor. If you have a shared initializer, call it there only.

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

## Local development with Maven Local

For local builds, replace the `maven { ... }` block above with `mavenLocal()` and keep the same coordinates.

Run `./gradlew publishToMavenLocal` on Java 21 from the Action Limits root (`.\gradlew.bat publishToMavenLocal` on Windows). This installs the release jar, sources and POM for each module in your local Maven repository. After changing Action Limits, publish again and refresh the add-on’s Gradle project.

## Limit elytra crafting

The example limits only `example:craft_elytra` to one manual craft per player per save and blocks it on supported automated machines. Other elytra recipes remain unaffected by this rule. Supply the recipe through an add-on, data pack or KubeJS and register the rule using the actual recipe ID. Adding a recipe alone does not register a limit.

Prefer shaped, non-compressible recipes. See [compatibility and bypass risks](../compat/README.md#bypasses).

| ID | Example | Purpose |
|---|---|---|
| Provider ID | `example:craft_rules` | Identifies a registration callback. Register each provider once. |
| Rule ID | `example:elytra_once` | Persistent usage key. Must be unique across providers. |
| Item ID | `minecraft:elytra` | Identifies the output item. |
| Recipe ID | `example:craft_elytra` | Use the actual loaded recipe ID for recipe matching. |

Targets in one rule share a counter. Use separate rule IDs for independent allowances. Keep the ID when adjusting the limit. If the unit or meaning changes, migrate existing data or choose a new ID. Historical counts are never converted automatically.

## Lifecycle and failures

- Call `registerRules` during mod initialization. Registration closes when the first server context is built and stays closed across world changes. Duplicate provider IDs throw `IllegalArgumentException`. Late registrations throw `IllegalStateException`.
- At world startup, providers run in registration order before the rule table freezes. Each new context or retry can invoke your callback again. Supply the full rule set on each invocation.
- Call `registrar.register(rule)` synchronously on the callback thread. Do not retain the registrar, schedule registration or query the server context from the callback. Duplicate rule IDs fail initialization. Check the provider ID and underlying exception.
- Run queries on the server thread once the overworld is available. Early queries can trigger initialization. Storage and initialization failures propagate to callers.

## Matching and counting

- `RecipeMatcher(Set<ResourceLocation>)` matches recipe IDs. `OutputItemMatcher(Set<ResourceLocation>)` matches item IDs regardless of components. Both require a nonempty set.
- Implement `CraftLimitMatcher.matches(recipeId, output)` for custom conditions. Checks and accounting can call it repeatedly. Keep it deterministic, avoid I/O, and never modify or retain the supplied stack.
- `CRAFTS` charges one per successful execution. `ITEMS` charges the entire output count. A zero limit blocks matching crafts. Every matching rule must allow the craft and each is charged on success.
- For example, a recipe allows two crafts and an output rule allows six items. One craft produces four items. After the first craft, one execution and two items remain. Neither rule is exhausted, yet the second craft is blocked.
- `canCraft` checks only Action Limits. Pass the actual output of one execution. It does not check ingredients, reserve allowance or record usage. A custom machine that bypasses the crafting hooks cannot charge usage through a query. The public API exposes no usage writes or resets.

### Vanilla Crafter and automation

The four-argument constructor defaults to `AutomationPolicy.DENY`. If any matching rule denies automation, the vanilla Crafter follows its failure path and keeps its inputs without delivering outputs or remainders. Manual crafting still uses player allowances. Recipe previews remain available.

For manual-only restrictions, import `com.tozyx.actionlimits.api.craft.AutomationPolicy` and pass `AutomationPolicy.IGNORE` as the fifth constructor argument. This skips only that rule. Automation never consumes player usage. Third-party machines must call `canAutomatedCraft` with the actual recipe and output before consuming ingredients or delivering items and cancel on false.

<a id="example"></a>
## Example

`ExampleLimits.java` · Replace the package with your add-on's package.

```java
package example;

import com.tozyx.actionlimits.api.craft.CountUnit;
import com.tozyx.actionlimits.api.craft.CraftLimitRule;
import com.tozyx.actionlimits.api.craft.CraftLimitsApi;
import com.tozyx.actionlimits.api.craft.CraftUsageSnapshot;
import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class ExampleLimits {
    private static final ResourceLocation PROVIDER = ResourceLocation.parse("example:craft_rules");
    private static final ResourceLocation RULE = ResourceLocation.parse("example:elytra_once");
    private static final ResourceLocation RECIPE = ResourceLocation.parse("example:craft_elytra");

    private ExampleLimits() {}

    public static void init() {
        CraftLimitsApi.registerRules(PROVIDER, registrar -> registrar.register(
                new CraftLimitRule(RULE, new RecipeMatcher(Set.of(RECIPE)), CountUnit.CRAFTS, 1)
        ));
    }

    public static Optional<CraftUsageSnapshot> usage(MinecraftServer server, UUID playerId) {
        return CraftLimitsApi.getUsage(server, playerId, RULE);
    }

    public static boolean allows(MinecraftServer server, UUID playerId,
                                 ResourceLocation recipeId, ItemStack output) {
        return CraftLimitsApi.canCraft(server, playerId, recipeId, output);
    }
}
```

<a id="reference"></a>
## Reference

[CraftLimitsApi](../../common/src/main/java/com/tozyx/actionlimits/api/craft/CraftLimitsApi.java) · All methods are static and require non-null arguments.

| Call | Return | Notes |
|---|---|---|
| `registerRules(providerId, callback)` | `void` | Callback type · `Consumer<CraftRuleRegistrar>` |
| `findRule(server, ruleId)` | `Optional<CraftLimitRule>` | Empty for unknown rule |
| `getRules(server)` | `Collection<CraftLimitRule>` | Unmodifiable snapshot, unspecified order |
| `findMatchingRules(server, recipeId, output)` | `List<CraftLimitRule>` | All matches, unmodifiable |
| `getUsage(server, playerId, ruleId)` | `Optional<CraftUsageSnapshot>` | Unknown rule is empty, unused rule has zero usage |
| `canAutomatedCraft(server, recipeId, output)` | `boolean` | Any matching DENY blocks playerless crafting |
| `canCraft(server, playerId, recipeId, output)` | `boolean` | Allowed when no rules match |

`server` = `MinecraftServer` · `playerId` = `UUID` · `providerId`, `ruleId`, `recipeId` = `ResourceLocation` · `output` = `ItemStack`

All methods taking an output reject empty stacks with `IllegalArgumentException`.

[CraftUsageSnapshot](../../common/src/main/java/com/tozyx/actionlimits/api/craft/CraftUsageSnapshot.java) · `ruleId()`, `countUnit()`, `used()`, `limit()`, `remaining()`, `isExhausted()`

Query again for fresh values. Historical usage may exceed a lowered limit. Remaining allowance is clamped to zero.

## Verify in game

Run these commands with permission level 2 in a test world.

```mcfunction
/actionlimits craft rules
/actionlimits craft info example:elytra_once
/actionlimits craft query example:elytra_once
```

Expect one remaining craft before taking the output and zero afterward. Restart the same save and verify that zero remains.

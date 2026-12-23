# Reloadable crafting limits with KubeJS

[简体中文](README.zh-CN.md) · [Documentation](../README.md) · [Java API](../api/README.md) · [Data packs](../datapack/README.md) · [Compatibility](../compat/README.md)

This example targets NeoForge 1.21.1 with KubeJS 7 and its dependencies. Action Limits also runs independently.

## Set an explicit recipe ID

Follow the [namespace and JEI guidelines](../README.md#recipe-ids). Replace `example:craft_elytra` in the script below with your recipe ID, e.g. `my_pack:crafting/elytra_from_nether_star`. Use the same constant in `.id(actionLimitsElytraRecipe)` and `recipes: [actionLimitsElytraRecipe]` to avoid relying on an automatically generated ID.

For a new rule, `event.json('my_pack:crafting_limits/gear/elytra.json', ...)` creates the rule ID `my_pack:gear/elytra`. This resource path does not set the recipe ID. Keep the existing rule path if you only rename the recipe.

## One script for the recipe and its limit

Copy only [elytra.js](server_scripts/elytra.js) into `kubejs/server_scripts/`. The server loads it at startup and on `/reload`. Install this example separately from the sample data pack for the same recipe.

Prefer shaped, non-compressible recipes. See [compatibility and bypass risks](../compat/README.md#bypasses).

~~~js
// Keep this ID shared by the recipe and the generated rule.
const actionLimitsElytraRecipe = 'example:craft_elytra'

ServerEvents.recipes(event => {
  event.shaped('minecraft:elytra', [
    'P P',
    'PNP',
    'P P'
  ], {
    P: 'minecraft:phantom_membrane',
    N: 'minecraft:nether_star'
  }).id(actionLimitsElytraRecipe)
})

// The path after crafting_limits/ is the persistent rule ID within this namespace.
ServerEvents.generateData('after_mods', event => {
  event.json('example:crafting_limits/elytra_once.json', {
    recipes: [actionLimitsElytraRecipe],
    limit: 1,
    count_unit: 'crafts',
    automation: 'deny'
  })
})
~~~

`ServerEvents.recipes` adds the workbench recipe. `ServerEvents.generateData` creates the virtual resource `data/example/crafting_limits/elytra_once.json` at the `after_mods` stage. The rule ID is `example:elytra_once`. The recipe ID is `example:craft_elytra`. Each player may craft it once per save. Supported automated machines cannot use it. Other elytra recipes remain unaffected by this rule.

For an existing recipe, remove the entire `ServerEvents.recipes` callback and set the constant at the top to the actual recipe ID. Use `recipes: ['demo:a', 'demo:b']` to share an allowance. Set `count_unit: 'items'` to count output items or `automation: 'ignore'` to exempt automation from this rule.

## Verify live changes

1. Run `/reload`, then `/actionlimits craft info example:elytra_once` to check the target and limit.
2. Craft once and run `/actionlimits craft query example:elytra_once`. With one craft used, zero should remain.
3. Change `limit: 1` to `limit: 3`, save and run `/reload`. The same player should have two crafts remaining.
4. To remove just the limit, delete the data generation callback and reload. The rule disappears unless another pack supplies the same resource. Restoring the rule ID restores its saved usage.

**Troubleshooting** — Invalid generated JSON or conflicts with static rules fail the reload and preserve the previous rules. If script errors prevent generation altogether, a successful reload may remove the missing rule. Check the KubeJS server log and `/actionlimits craft rules`. Higher priority packs can override the same resource path.

## Developer verification

The optional Rhino test executes the example with simulated event callbacks and loads the rule through Minecraft's resource manager. From the repository root run `./gradlew :common:test "-PrhinoJar=/path/to/rhino.jar"`. Tested with Rhino 2101.2.8-build.91. Verify actual KubeJS event registration and commands in a running modpack.

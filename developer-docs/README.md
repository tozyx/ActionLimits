# Action Limits · Developer guide

[简体中文](README.zh-CN.md) · [Project home](../README.md)

## Choose an integration

- [Java API](api/README.md) for add-ons. Register static rules with `CraftLimitsApi.registerRules` and restart the server after changes.
- [Data pack rules](datapack/README.md) for both loaders. Add JSON files and run `/reload`.
- [KubeJS scripts](kubejs/README.md) for NeoForge packs with KubeJS 7. Define recipes and rules in the same `server_scripts` file and run `/reload`.
- [Compatibility](compat/README.md) lists supported manual and automated crafting paths, bypass risks and verification steps.

<a id="recipe-ids"></a>
## Recipe IDs and JEI attribution

**Use the namespace of the pack or add-on that provides the recipe.** [JEI 1.21.1](https://github.com/mezz/JustEnoughItems/blob/1.21.1/Library/src/main/java/mezz/jei/library/gui/recipes/OutputSlotTooltipCallback.java) uses the recipe namespace when it displays the recipe source. This can differ from the output item's mod. Prefixing every recipe with `actionlimits:` can incorrectly credit the library.

For new recipes, consider `<namespace>:crafting/<output>[_from_<ingredient>]`. Replace `my_pack` with a stable lowercase project ID. Action Limits does not require a specific prefix.

| Identifier | Example | Purpose |
| --- | --- | --- |
| Recipe ID | `my_pack:crafting/elytra_from_nether_star` | Set by the recipe path or KubeJS `.id(...)`. Copy it exactly into `recipes`. |
| Rule ID | `my_pack:gear/elytra` | Saved usage and commands such as `/actionlimits craft query my_pack:gear/elytra` |
| Output ID | `minecraft:elytra` | The item produced by crafting |

- Give alternative recipes distinct IDs. List them in one rule's `recipes` array to share an allowance.
- To limit an existing recipe, reference its exact ID, e.g. `elytraonce:craft_elytra`. Registering the same ID again may replace the original recipe.
- When renaming a recipe, update `recipes` and keep the **rule ID** stable to retain usage. Test the craft after reloading. A valid rule can still reference a missing recipe.

## Usage and persistence

Recipe IDs select crafts. The rule ID identifies the counter, so multiple recipes can share a quota. Each manual craft must satisfy every matching rule. Item quotas must cover the entire output of that craft. Automation never charges a player and is blocked if any matching rule denies it.

Usage is stored by player UUID and rule ID in `<world>/data/actionlimits_craft.dat` and shared across dimensions in that save. Removing a rule preserves its history.

## Commands

Prefix each command with `/actionlimits craft`. Players can check their own usage. All other operations require permission level 2.

| Subcommand | Purpose |
| --- | --- |
| `query <ruleId>` | Check your usage |
| `rules` | List loaded rules |
| `info <ruleId>` | Inspect a rule |
| `query <ruleId> <player>` | Check another player’s usage |
| `set <player> <ruleId> <amount>` | Set usage without changing the limit |
| `reset <player> <ruleId>` | Clear this player’s usage for the rule |

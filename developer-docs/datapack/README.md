# Crafting rules in data packs

[简体中文](README.zh-CN.md) · [Documentation](../README.md) · [Java API](../api/README.md) · [KubeJS](../kubejs/README.md) · [Compatibility](../compat/README.md)

## Install and verify

Fabric and NeoForge 1.21.1 load rules from enabled data packs on server startup and `/reload`. Copy the [example-datapack](../example-datapack/) folder into the world's `datapacks/` directory with `pack.mcmeta` at the pack root. It adds an elytra recipe with one craft per player. Use it separately from the KubeJS example for the same recipe.

Run `/reload` and check `/actionlimits craft info example:gear/elytra`. Change the limit, reload again and check `/actionlimits craft query example:gear/elytra`. Removing the file removes the rule on reload but preserves usage for its ID.

## File path and rule ID

Each file defines one rule. The path `data/example/crafting_limits/gear/elytra.json` gives the rule ID `example:gear/elytra`. Moving or renaming the file changes the saved usage key.

```json
{
  "recipes": ["example:craft_elytra"],
  "limit": 1,
  "count_unit": "crafts",
  "automation": "deny"
}
```

| Field | Format | Default |
| --- | --- | --- |
| `recipes` | Nonempty array of unique `namespace:path` recipe IDs sharing one allowance | Required |
| `limit` | Integer from 0 through 2147483647. Zero blocks manual crafting | Required |
| `count_unit` | `crafts` counts operations, `items` counts output quantity | `crafts` |
| `automation` | `deny` blocks automated crafting, `ignore` skips this rule for automation | `deny` |

Only listed recipes match. The parser checks ID syntax without checking whether the recipe is loaded. Unknown or duplicate fields, wrong types and invalid values fail the entire batch.

## Reloads and conflicts

Higher priority packs override identical paths. Dynamic IDs must be distinct from static Java rule IDs. Parsing or merging errors fail the reload and preserve the previous rules. Invalid initial rules fail startup. Check server logs for the file or conflicting ID.

Prefer shaped, non-compressible recipes. See [compatibility and bypass risks](../compat/README.md#bypasses).

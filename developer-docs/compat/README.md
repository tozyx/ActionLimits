# Action Limits · Mod compatibility

[简体中文](README.zh-CN.md) · [Documentation](../README.md) · [Java API](../api/README.md) · [Data packs](../datapack/README.md) · [KubeJS](../kubejs/README.md)

These crafting paths are covered on Minecraft 1.21.1. All third-party mods are optional.

## Scope

Register rules by the actual recipe ID. A rule for `example:craft_elytra` follows that workbench recipe through the supported devices below. Other recipes producing the same item do not match that ID. Explicit output or custom matchers can also cover vanilla recipes.

| Mod | Player allowance | Automation policy |
| --- | --- | --- |
| Vanilla | Crafting table and inventory grid | Crafter |
| Create | Crafting Blueprint (right-click and Shift + right-click) | Mechanical Crafter |
| AE2 | Crafting Terminal, Wireless Crafting Terminal | Pattern Provider, Molecular Assembler |
| RS | Crafting Grid | Autocrafter |
| Sophisticated Backpacks and Storage | Crafting Upgrade including refill | — |

<a id="bypasses"></a>
## Reducing bypasses

**Use shaped, non-compressible crafting recipes.** Use at least two distinct ingredients that cannot substitute for one another and leave gaps in the pattern. Avoid shapeless recipes and solid 2×2 or 3×3 squares of identical ingredients. Other mods may automatically process these recipes and bypass the limit.

Create's Mechanical Mixer can accept shapeless recipes. Its Mechanical Press and the Sophisticated Compacting and Advanced Compacting Upgrades may recognize square compression patterns. Action Limits does not intercept these devices. They may produce the item without consuming a player allowance even with `DENY`.

The elytra example uses `P P / PNP / P P`, where P is a phantom membrane and N is a nether star. The gaps and distinct ingredients avoid common compression patterns. Recipe shape alone cannot cover every mod. Check alternate recipes and test machines in the target pack. Disable any remaining conversion in the relevant mod or adjust the recipe.

## Create

| Machine | Supported recipes | Behavior on denial |
| --- | --- | --- |
| Crafting Blueprint | The actual crafting recipe, including patterns set via JEI | Stop the batch and let Create return the current round’s ingredients |
| Mechanical Crafter | Regular crafting recipes when enabled in Create, and mechanical crafting recipes | Create ejects the ingredients through its failure path |

**Crafting Blueprints** (Action Limits 0.1.1+) use the player’s allowance, even with `IGNORE`. Right-click checks one craft. Shift + right-click checks the actual recipe ID and output on every iteration. The crafting table and blueprint share usage for the same rule. Only delivered crafts count. Item-based rules use the original output count before insertion. Returning empty buckets or other remainders incurs no extra charge.

For example, with two crafts remaining and ingredients for five, Shift + right-click should complete two crafts. The same player then has no crafts left for that recipe at either the table or the blueprint.

**Mechanical Crafter** — After Create selects a recipe, Action Limits checks the actual recipe ID and assembled output. Any matching `DENY` rule blocks the craft. A denied regular recipe cannot fall back to a mechanical recipe. `IGNORE` skips only that rule. Automated crafts never consume player allowances.

**Verification** — We checked the bytecode of Create 6.0.10 for NeoForge and unit-tested the handlers. Blueprint tests cover single and batch allowance checks and accounting. In-game Mixin application, JEI setup and actual ingredient returns remain unverified. Other versions and Fabric ports have not been verified.

## Applied Energistics 2 (AE2)

| Entry point | Checks and accounting |
| --- | --- |
| Crafting Terminal and Wireless Crafting Terminal | Each iteration checks the player's allowance before extracting replacements. Only successful, nonempty results count, including during bulk crafting. |
| Pattern Provider | On refresh, skips denied crafting patterns without removing their items. Player-requested network jobs also count as automation. |
| Molecular Assembler | Rechecks the actual output, including for directly installed crafting patterns. Denial returns an empty result without charging a player. |

Manual crafts share player allowances with vanilla crafting. Automation follows `AutomationPolicy`. Processing patterns for external machines and other pattern types are outside this integration. If substitutions change the output, a job may pass planning and then be blocked during execution. Check the job and machine inventories in that case. Action Limits does not cancel outstanding orders.

**Verification** — Checked AE2 19.2.20 bytecode for Minecraft 1.21.1 NeoForge and unit-tested the handlers. In-game injection, network jobs and item transfer remain unverified.

## Refined Storage (RS)

| Entry point | Checks and accounting |
| --- | --- |
| Crafting Grid | Normal clicks use the vanilla result slot allowance check. Shift crafting checks each iteration and stops when the next craft exceeds the allowance. Each successful take charges the original recipe ID and its output. |
| Autocrafter | During server-side crafting pattern resolution, Action Limits checks the recipe ID and assembled output against `AutomationPolicy`. Any matching `DENY` rule prevents a usable crafting pattern from being resolved. |

Manual crafts share allowances with vanilla crafting. Player-requested network jobs count as automation and never consume player allowances. RS executes resolved resource plans. This integration does not cancel existing tasks retroactively. Processing, stonecutting and smithing patterns are outside its scope.

**Verification** — Checked RS 2.0.9 bytecode for Minecraft 1.21.1 NeoForge and unit-tested the handlers. In-game injection, bulk transfers, network jobs and the Fabric version of RS remain unverified.

## Sophisticated Backpacks and Sophisticated Storage

Both mods use the Crafting Upgrade from Sophisticated Core. Normal clicks and Shift crafts share the player's vanilla crafting allowance. With automatic refill enabled, each Shift iteration checks the allowance before taking the result. When counting items, the entire output of one craft must fit within the remaining allowance.

Automatic refill still counts as manual crafting. `AutomationPolicy` does not apply.

**Verification** — Checked Minecraft 1.21.1 NeoForge bytecode for Sophisticated Core 1.5.49.2524, Backpacks 3.26.27.2292 and Storage 1.6.28.2278. Unit tests simulate normal takes and repeated Shift crafting. In-game injection, refill and item transfer remain unverified.

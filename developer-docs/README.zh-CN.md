# Action Limits · 开发文档

[English](README.md) · [项目首页](../README.zh-CN.md)

## 选择接入方式

- [Java API](api/README.zh-CN.md) 适合附属模组。通过 `CraftLimitsApi.registerRules` 注册静态规则，修改后重启服务器。
- [数据包规则](datapack/README.zh-CN.md) 适合 Fabric 和 NeoForge。直接添加 JSON 文件，支持 `/reload`。
- [KubeJS 脚本](kubejs/README.zh-CN.md) 适合使用 KubeJS 7 的 NeoForge 整合包。在同一个 `server_scripts` 文件中定义配方和规则，支持 `/reload`。
- [兼容范围](compat/README.zh-CN.md) 列出手动合成和自动化入口、绕过风险及验证步骤。

<a id="recipe-ids"></a>
## 配方 ID 与 JEI 来源显示

**用实际提供配方的整合包、数据包或附属模组的命名空间。** [JEI 1.21.1](https://github.com/mezz/JustEnoughItems/blob/1.21.1/Library/src/main/java/mezz/jei/library/gui/recipes/OutputSlotTooltipCallback.java) 显示配方来源时会读取配方 ID 的命名空间。配方来源和产物所属模组可以不同。统一使用 `actionlimits:` 可能让玩家误以为配方由前置添加。

建议使用 `<命名空间>:crafting/<产物>[_from_<材料>]`，将 `my_pack` 换成自己项目稳定的小写 ID。这是命名建议，Action Limits 不要求特定前缀。

| 标识 | 示例 | 用途 |
| --- | --- | --- |
| 配方 ID | `my_pack:crafting/elytra_from_nether_star` | 由配方文件路径或 KubeJS 的 `.id(...)` 确定，原样写入规则的 `recipes` |
| 规则 ID | `my_pack:gear/elytra` | 存档计数和命令，如 `/actionlimits craft query my_pack:gear/elytra` |
| 产物 ID | `minecraft:elytra` | 合成产出的物品 |

- 同一产物的不同做法使用不同配方 ID。要共享额度，把这些 ID 放进同一条规则的 `recipes`。
- 只限制已有配方时，直接引用原 ID，例如 `elytraonce:craft_elytra`。重复注册同一 ID 可能覆盖原配方。
- 给自己的配方改名时，同步更新 `recipes`，保留原**规则 ID** 才能沿用存档计数。重载后检查实际配方是否受限，规则加载成功只表示格式通过校验。

## 计数与存档

配方 ID 决定匹配哪些合成，规则 ID 决定用量记在哪条规则上。多条配方可以共享一条规则。每轮手动合成都必须满足所有命中的规则，按物品计数时剩余额度须容纳整批产物。自动化不扣玩家额度，任一命中规则禁止自动化就会拦截。

用量按玩家 UUID 和规则 ID 保存在 `<world>/data/actionlimits_craft.dat`，同一存档的各维度共享。删除规则不会清空历史用量。

## 命令速查

以下子命令均以 `/actionlimits craft` 开头。玩家可以查询自己，其余操作需要权限等级 2。

| 子命令 | 作用 |
| --- | --- |
| `query <ruleId>` | 查询自己的用量 |
| `rules` | 列出已加载规则 |
| `info <ruleId>` | 查看规则详情 |
| `query <ruleId> <player>` | 查询指定玩家的用量 |
| `set <player> <ruleId> <amount>` | 修改已用量，规则上限保持不变 |
| `reset <player> <ruleId>` | 清零该玩家在此规则下的用量 |

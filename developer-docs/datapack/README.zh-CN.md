# 数据包合成规则

[English](README.md) · [文档首页](../README.zh-CN.md) · [Java API](../api/README.zh-CN.md) · [KubeJS](../kubejs/README.zh-CN.md) · [兼容范围](../compat/README.zh-CN.md)

## 安装与验证

Fabric 和 NeoForge 1.21.1 会在服务器启动和 `/reload` 时读取已启用数据包中的规则。把 [example-datapack](../example-datapack/) 整个目录复制到存档的 `datapacks/` 下，确保 `pack.mcmeta` 位于包根目录。示例同时添加鞘翅配方和每人一次的限制，请勿与同配方的 KubeJS 示例叠加使用。

执行 `/reload` 后使用 `/actionlimits craft info example:gear/elytra` 查看规则。修改上限并再次重载，再用 `/actionlimits craft query example:gear/elytra` 检查个人用量。删除规则文件后重载会移除限制，同一 ID 的历史用量仍保留。

## 如何指定配方 ID

随附示例的 `data/example/recipe/craft_elytra.json` 对应 `example:craft_elytra`。实际使用时，按[配方命名与 JEI 来源说明](../README.zh-CN.md#recipe-ids)替换示例命名空间。以下为同一个自定义数据包的配方和规则路径。

- `data/my_pack/recipe/crafting/elytra_from_nether_star.json` → `my_pack:crafting/elytra_from_nether_star`
- `data/my_pack/crafting_limits/gear/elytra.json` → `my_pack:gear/elytra`

第二个文件中填写 `"recipes": ["my_pack:crafting/elytra_from_nether_star"]`。1.21.1 使用单数目录 `recipe/`，ID 不带 `.json`。修改数据包外层文件夹名不会改变配方 ID。

## 文件路径与规则 ID

每个文件定义一条规则。路径 `data/example/crafting_limits/gear/elytra.json` 对应规则 ID `example:gear/elytra`。移动或重命名文件会改变存档使用的计数键。

```json
{
  "recipes": ["example:craft_elytra"],
  "limit": 1,
  "count_unit": "crafts",
  "automation": "deny"
}
```

| 字段 | 格式 | 默认值 |
| --- | --- | --- |
| `recipes` | 非空且不重复的配方 ID 数组，格式为 `namespace:path`。多条配方共享额度 | 必填 |
| `limit` | 0 至 2147483647 的整数，0 禁止手动合成 | 必填 |
| `count_unit` | `crafts` 按次数，`items` 按产物数量 | `crafts` |
| `automation` | `deny` 禁止自动合成，`ignore` 让自动化跳过本规则 | `deny` |

只匹配指定配方。解析器检查 ID 格式，不检查配方是否已加载。未知字段、重复字段、类型错误或非法值都会导致整批解析失败。

## 重载与冲突

同路径文件由高优先级数据包覆盖。动态规则不得与 Java 附属模组的静态规则重名。文件解析或合并失败时，重载失败并保留上一份规则。初次启动遇到无效规则会报错。请查看服务器日志定位文件或冲突 ID。

建议使用有序、不可压缩的配方。参阅[兼容范围与绕过风险](../compat/README.zh-CN.md#bypasses)。

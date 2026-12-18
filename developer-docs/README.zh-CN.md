# Action Limits · 开发文档

[English](README.md) · [项目首页](../README.zh-CN.md)

## 选择接入方式

- [Java API](api/README.zh-CN.md) 适合附属模组。通过 `CraftLimitsApi.registerRules` 注册静态规则，修改后重启服务器。
- [数据包规则](datapack/README.zh-CN.md) 适合Fabric 和 NeoForge。直接添加 JSON 文件，支持 `/reload`。
- [KubeJS 脚本](kubejs/README.zh-CN.md) 适合使用 KubeJS 7 的 NeoForge 整合包。在同一个 `server_scripts` 文件中定义配方和规则，支持 `/reload`。
- [兼容范围](compat/README.zh-CN.md) 列出手动合成和自动化入口、绕过风险及验证步骤。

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

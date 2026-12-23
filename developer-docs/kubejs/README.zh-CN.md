# KubeJS 动态合成限制

[English](README.md) · [文档首页](../README.zh-CN.md) · [Java API](../api/README.zh-CN.md) · [数据包规则](../datapack/README.zh-CN.md) · [兼容范围](../compat/README.zh-CN.md)

适用于 Minecraft 1.21.1 NeoForge 和 KubeJS 7。使用脚本需安装 KubeJS 及其依赖。Action Limits 本身仍可独立运行。

## 显式指定配方 ID

参阅[配方命名与 JEI 来源说明](../README.zh-CN.md#recipe-ids)。把下方脚本顶部的 `example:craft_elytra` 换成自己的配方 ID，例如 `my_pack:crafting/elytra_from_nether_star`。让 `.id(actionLimitsElytraRecipe)` 和 `recipes: [actionLimitsElytraRecipe]` 引用同一常量，避免依赖自动生成的 ID。

新建规则时，`event.json('my_pack:crafting_limits/gear/elytra.json', ...)` 对应规则 ID `my_pack:gear/elytra`。这个资源路径不会改变配方 ID。仅重命名配方时，保留原规则路径。

## 一个脚本添加鞘翅配方和限制

只将 [elytra.js](server_scripts/elytra.js) 复制到实例的 `kubejs/server_scripts/`。服务器启动时会加载脚本，运行中可执行 `/reload`。请勿同时安装同配方的示例数据包。

建议使用有序、不可压缩的配方。参阅[兼容范围与绕过风险](../compat/README.zh-CN.md#bypasses)。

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

`ServerEvents.recipes` 添加工作台配方。`ServerEvents.generateData` 在 `after_mods` 阶段生成虚拟资源 `data/example/crafting_limits/elytra_once.json`。规则 ID 是 `example:elytra_once`，配方 ID 是 `example:craft_elytra`。每名玩家每个存档只能手动合成一次，受支持的自动化设备不能执行该配方。其他产出鞘翅的配方不受此规则影响。

已有配方时，删除 `ServerEvents.recipes` 整段并把脚本顶部的常量改为实际配方 ID。多个配方共享额度时可写 `recipes: ['demo:a', 'demo:b']`。按产物数量计费用 `count_unit: 'items'`，自动化跳过本条规则用 `automation: 'ignore'`。

## 验证热重载

1. 执行 `/reload`，用 `/actionlimits craft info example:elytra_once` 检查目标和上限。
2. 首次合成后执行 `/actionlimits craft query example:elytra_once`。已用 1 次时应剩 0 次。
3. 将 `limit: 1` 改为 `limit: 3`，保存并再次执行 `/reload`。同一玩家应剩 2 次。
4. 若只想解除限制，移除生成规则的回调并重载。只要没有其他数据包提供同路径资源，规则就会消失。恢复原 ID 后可继续使用历史计数。

**排错**　已生成的 JSON 无效或与静态规则冲突时，重载失败，原规则保留。如果 KubeJS 脚本错误导致资源根本没有生成，成功重载可能移除该规则。检查 KubeJS 服务端日志和 `/actionlimits craft rules`。更高优先级数据包可覆盖同路径文件。

## 开发验证

可选 Rhino 测试使用模拟的事件回调执行真实脚本，并通过 Minecraft 资源管理器加载规则。在项目根目录运行 `./gradlew :common:test "-PrhinoJar=/path/to/rhino.jar"`。测试使用 Rhino 2101.2.8-build.91。完整的 KubeJS 事件注册和游戏内命令仍需在整合包中验证。

# Action Limits · 合成限制 API

[English](README.md) · [文档首页](../README.zh-CN.md) · [数据包规则](../datapack/README.zh-CN.md) · [KubeJS](../kubejs/README.zh-CN.md) · [兼容范围](../compat/README.zh-CN.md) · [完整示例](#example) · [方法速查](#reference)

## 接入前准备

Action Limits 按**世界存档、玩家 UUID 和规则 ID** 记录用量。同一存档的不同维度共用额度。附属模组提供规则，前置负责在支持的合成流程中校验、记账和保存。

[Elytra Once](https://github.com/tozyx/ElytraOnce) 是一个采用 **Architectury 双平台架构（Fabric 和 NeoForge）** 的示例附属模组。它在 Common 中注册一条共享规则，让每位玩家在同一存档中只能用该配方合成一次鞘翅。

以下示例适用于 Minecraft 1.21.1、Java 21 和 Gradle Groovy DSL。两个平台包都包含公共 API，单平台项目只选一行。

| 项目架构 | Action Limits 依赖 |
| --- | --- |
| [Architectury](#architectury) | Common 编译公共代码，Fabric 和 NeoForge 模块各引入对应平台包 |
| [Fabric Loom](#fabric-loom) | 只引入 Fabric 包 |
| [NeoForge ModDevGradle](#moddevgradle) | 只引入 NeoForge 包 |

默认使用 [GitHub Pages](https://tozyx.github.io/maven/)。如需切换到 [Cloudflare 镜像](https://tozyx-maven.pages.dev/)，在 `gradle.properties` 中添加 `tozyx_maven_url=https://tozyx-maven.pages.dev/` 并刷新 Gradle。

游戏中需安装对应平台的 Action Limits。Fabric 还需要 Fabric API。示例采用 Mojang 映射，只使用 `com.tozyx.actionlimits.api.craft` 和其 `matcher` 子包。

<a id="architectury"></a>
## Architectury · Fabric + NeoForge

在根 `build.gradle` 中为三个子项目配置仓库。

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

将下面三行分别放入对应模块的 `dependencies` 块。Common 只在编译时需要 API，两个平台模块分别提供开发运行时所需的前置模组。

```groovy
// common/build.gradle
modCompileOnly 'com.tozyx.actionlimits:actionlimits-common-1.21.1:0.1.1'

// fabric/build.gradle
modImplementation 'com.tozyx.actionlimits:actionlimits-fabric-1.21.1:0.1.1'

// neoforge/build.gradle
modImplementation 'com.tozyx.actionlimits:actionlimits-neoforge-1.21.1:0.1.1'
```

在公共类 [ElytraOnce.java](https://github.com/tozyx/ElytraOnce/blob/main/common/src/main/java/com/tozyx/elytraonce/ElytraOnce.java) 中注册规则。运行时由当前平台入口调用一次 `ElytraOnce.init()`，见 [ElytraOnceFabric](https://github.com/tozyx/ElytraOnce/blob/main/fabric/src/main/java/com/tozyx/elytraonce/fabric/ElytraOnceFabric.java) 和 [ElytraOnceNeoForge](https://github.com/tozyx/ElytraOnce/blob/main/neoforge/src/main/java/com/tozyx/elytraonce/neoforge/ElytraOnceNeoForge.java)。两个平台的元数据分别按下文配置。

<a id="fabric-loom"></a>
## Fabric Loom

仅开发 Fabric 时，在 `build.gradle` 中添加仓库和 Fabric 依赖。

```groovy
repositories {
    maven {
        url = uri(providers.gradleProperty('tozyx_maven_url').getOrElse('https://tozyx.github.io/maven/'))
        content { includeGroup 'com.tozyx.actionlimits' }
    }
}
```

```groovy
dependencies {
    modImplementation 'com.tozyx.actionlimits:actionlimits-fabric-1.21.1:0.1.1'
}
```

将以下依赖合并到 [fabric.mod.json](https://github.com/tozyx/ElytraOnce/blob/main/fabric/src/main/resources/fabric.mod.json) 的 `depends` 中。在 `ModInitializer.onInitialize()` 中调用 `ElytraOnce.init()`。

```json
{
  "depends": { "actionlimits": ">=0.1.1" }
}
```

<a id="moddevgradle"></a>
## NeoForge ModDevGradle

单平台 NeoForge 项目使用 ModDevGradle 时，在 `build.gradle` 中用 `implementation` 引入 NeoForge 包。上面 Architectury 示例的 NeoForge 模块使用 Loom，因此写作 `modImplementation`。

```groovy
repositories {
    maven {
        url = uri(providers.gradleProperty('tozyx_maven_url').getOrElse('https://tozyx.github.io/maven/'))
        content { includeGroup 'com.tozyx.actionlimits' }
    }
}
```

```groovy
dependencies {
    implementation 'com.tozyx.actionlimits:actionlimits-neoforge-1.21.1:0.1.1'
}
```

在 `@Mod` 类的构造函数中调用 `ElytraOnce.init()`。将以下内容追加到 [META-INF/neoforge.mods.toml](https://github.com/tozyx/ElytraOnce/blob/main/neoforge/src/main/resources/META-INF/neoforge.mods.toml)，把 `elytraonce` 换成自己的模组 ID。

```toml
[[dependencies.elytraonce]]
modId = "actionlimits"
type = "required"
versionRange = "[0.1.1,)"
ordering = "AFTER"
side = "BOTH"
```

## 通过 Maven Local 联调

本地联调时，可将上面的 `maven { ... }` 换成 `mavenLocal()`，坐标不变。

在 Action Limits 根目录使用 Java 21 运行 `./gradlew publishToMavenLocal`（Windows 使用 `.\gradlew.bat publishToMavenLocal`）。该任务将三个模块的正式 JAR、源码 JAR 和 POM 写入本机 Maven 仓库。修改前置后重新发布，并刷新附属模组的 Gradle 项目。

## Elytra Once 配方

[配方 JSON](https://github.com/tozyx/ElytraOnce/blob/main/common/src/main/resources/data/elytraonce/recipe/craft_elytra.json) 位于 Common 中，文件路径决定配方 ID。

示例只限制工作台配方 `elytraonce:craft_elytra`。每名玩家在同一存档中可手动合成一次，受支持的自动化设备不能执行该配方。其他产出鞘翅的配方不受这条规则影响。请通过附属模组、数据包或 KubeJS 单独添加配方，并在注册规则时填写实际配方 ID。单独添加配方不会自动注册限制。

建议使用有序、不可压缩的配方。参阅[兼容范围与绕过风险](../compat/README.zh-CN.md#bypasses)。

| ID | 示例 | 用途 |
|---|---|---|
| Provider ID | `elytraonce:craft_rules` | 标识一组注册回调，每个 Provider ID 只能登记一次 |
| 规则 ID | `elytraonce:elytra_once` | 标识持久化额度，必须在所有 Provider 之间唯一 |
| 物品 ID | `minecraft:elytra` | 供产物匹配器查找物品 |
| 配方 ID | `elytraonce:craft_elytra` | 仅按配方限制时，填写实际加载的配方 ID |

同一条规则匹配多个配方或物品时，这些目标共用一个计数器。需要独立额度时使用不同规则 ID。调整上限可以保留原 ID。更换计数单位或改变规则含义时，请规划数据迁移或使用新 ID，旧记录不会自动换算。

## 注册时机与错误处理

- 模组初始化时调用 `registerRules` 登记回调。首次创建服务器上下文时关闭登记，之后即使切换世界也不会重新开放。重复 Provider ID 抛出 `IllegalArgumentException`，晚注册抛出 `IllegalStateException`。
- 世界启动时按登记顺序执行回调，构建并冻结规则表。新世界或初始化重试时可能再次执行回调。每次都应注册完整规则，避免使用“一生只执行一次”的回调标志。
- 只在当前回调线程内同步调用 `registrar.register(rule)`。不要保存 Registrar、异步注册或在回调中查询服务器上下文。重复规则 ID 会导致初始化失败，检查异常中的 Provider ID 和底层原因。
- 主世界可用后在服务器线程调用查询。过早查询可能触发初始化。存档损坏或初始化失败会抛出异常，不会返回零额度或空规则列表来掩盖错误。

## 匹配与计数

- `RecipeMatcher(Set<ResourceLocation>)` 匹配配方 ID。`OutputItemMatcher(Set<ResourceLocation>)` 匹配产物物品 ID，忽略组件差异。两种集合都必须非空。
- 自定义 `CraftLimitMatcher` 实现 `matches(recipeId, output)`。校验和记账可能多次调用它，请保证相同输入得到相同结果，不修改或保留传入的物品堆，避免磁盘和网络操作。
- `CRAFTS` 每次成功合成消耗 1，`ITEMS` 消耗本次完整产物数量。上限为 0 会禁止匹配的合成。多条规则同时命中时，每条都必须有足够额度，成功后分别计数。
- 例如一条配方规则限制 2 次，另一条产物规则限制 6 个，每次产出 4 个。首次合成后分别剩余 1 次和 2 个。两个计数器都没有耗尽，但第二次合成仍会被拒绝。
- `canCraft` 只检查合成限制，不验证材料、预留额度或记账。传入单次合成的真实产物。自定义机器若绕过前置的合成钩子，单独调用查询不会产生记录。当前公共 API 没有写入或重置接口。

### 原版合成器与自动化

四参数构造方法默认使用 `AutomationPolicy.DENY`。原版合成器触发时只要命中任意一条禁止自动化的规则，就会按原版失败流程保留材料，不输出产物或返还物。手动合成仍按玩家额度判断。配方本身仍可用于预览。

如果某条规则只限制手动合成，请导入 `com.tozyx.actionlimits.api.craft.AutomationPolicy` 并将 `AutomationPolicy.IGNORE` 作为第五个构造参数。该策略只跳过本条规则。自动合成不消耗玩家额度。第三方机器需在扣料或输出前使用实际配方和本次产物调用 `canAutomatedCraft`，返回 false 时取消操作。

<a id="example"></a>
## 完整示例

下面的 `ElytraOnce.java` 在示例附属模组的注册逻辑上增加了两个可选查询方法。创建自己的模组时，请替换包名和命名空间。

```java
package com.tozyx.elytraonce;

import com.tozyx.actionlimits.api.craft.AutomationPolicy;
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

public final class ElytraOnce {
    public static final String MOD_ID = "elytraonce";
    private static final ResourceLocation PROVIDER = ResourceLocation.parse("elytraonce:craft_rules");
    private static final ResourceLocation RULE = ResourceLocation.parse("elytraonce:elytra_once");
    private static final ResourceLocation RECIPE = ResourceLocation.parse("elytraonce:craft_elytra");

    private ElytraOnce() {}

    public static void init() {
        CraftLimitsApi.registerRules(PROVIDER, registrar -> registrar.register(
                new CraftLimitRule(RULE, new RecipeMatcher(Set.of(RECIPE)), CountUnit.CRAFTS, 1, AutomationPolicy.DENY)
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
## 方法速查

[CraftLimitsApi](../../common/src/main/java/com/tozyx/actionlimits/api/craft/CraftLimitsApi.java) · 所有方法均为静态方法，参数不可为 `null`。

| 调用 | 返回值 | 说明 |
|---|---|---|
| `registerRules(providerId, callback)` | `void` | 回调类型 · `Consumer<CraftRuleRegistrar>` |
| `findRule(server, ruleId)` | `Optional<CraftLimitRule>` | 未知规则返回空 |
| `getRules(server)` | `Collection<CraftLimitRule>` | 只读快照，顺序未指定 |
| `findMatchingRules(server, recipeId, output)` | `List<CraftLimitRule>` | 全部命中规则，只读 |
| `getUsage(server, playerId, ruleId)` | `Optional<CraftUsageSnapshot>` | 未知规则为空，未使用为 0 |
| `canAutomatedCraft(server, recipeId, output)` | `boolean` | 无玩家合成，任一 DENY 命中即禁止 |
| `canCraft(server, playerId, recipeId, output)` | `boolean` | 无匹配时允许 |

`server` = `MinecraftServer` · `playerId` = `UUID` · `providerId`, `ruleId`, `recipeId` = `ResourceLocation` · `output` = `ItemStack`

所有接收产物的方法遇到空堆会抛出 `IllegalArgumentException`。

[CraftUsageSnapshot](../../common/src/main/java/com/tozyx/actionlimits/api/craft/CraftUsageSnapshot.java) · `ruleId()`, `countUnit()`, `used()`, `limit()`, `remaining()`, `isExhausted()`

快照不会自动更新。降低上限后，历史用量可以超过当前上限，剩余额度最低为 0。

## 联调

在测试存档中用权限等级 2 的账号执行以下命令。

```mcfunction
/actionlimits craft rules
/actionlimits craft info elytraonce:elytra_once
/actionlimits craft query elytraonce:elytra_once
```

首次合成前应剩余 1 次，领取产物后应剩余 0 次。重启同一存档再次查询，仍应为 0。

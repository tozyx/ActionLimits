# Action Limits · 合成限制 API

[English](README.md) · [文档首页](../README.zh-CN.md) · [数据包规则](../datapack/README.zh-CN.md) · [KubeJS](../kubejs/README.zh-CN.md) · [兼容范围](../compat/README.zh-CN.md) · [完整示例](#example) · [方法速查](#reference)

## 接入前准备

Action Limits 按**世界存档、玩家 UUID 和规则 ID** 记录用量。同一存档的不同维度共用额度。附属模组提供规则，前置负责在支持的合成流程中校验、记账和保存。

1. 在开发环境中将匹配平台与版本的 Action Limits 加入编译和运行依赖。Fabric 还需要 Fabric API。下方示例使用 Mojang 映射。
2. 在附属模组的 `fabric.mod.json` 的 `depends` 或 `META-INF/neoforge.mods.toml` 的必需依赖中声明 `actionlimits`。在测试实例中安装对应平台的前置模组。
3. 只依赖 `com.tozyx.actionlimits.api.craft` 及其 `matcher` 子包。`internal` 下的类可能随实现变化。
4. 将[完整示例](#example)放入附属模组，在 Fabric 的 `onInitialize()` 或 NeoForge 的模组构造函数中调用一次 `ExampleLimits.init()`。如果已有公共初始化入口，只在那里调用一次。

## Maven 依赖

将以下配置添加到 Architectury 附属模组的根 `build.gradle`。默认使用 [GitHub Pages](https://tozyx.github.io/maven/)。如需切换到 [Cloudflare Pages 备用源](https://tozyx-maven.pages.dev/)，在 `gradle.properties` 中加入 `tozyx_maven_url=https://tozyx-maven.pages.dev/`，然后刷新 Gradle 项目。移除该属性即可切回主源。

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

将对应的一行加入各模块的 `dependencies` 块。两个平台包都已包含公共代码，`common` 只用于编译。另行配置加载器和 Fabric API。

```groovy
// common/build.gradle
modCompileOnly 'com.tozyx.actionlimits:actionlimits-common-1.21.1:0.1.0'

// fabric/build.gradle
modImplementation 'com.tozyx.actionlimits:actionlimits-fabric-1.21.1:0.1.0'

// neoforge/build.gradle
modImplementation 'com.tozyx.actionlimits:actionlimits-neoforge-1.21.1:0.1.0'
```

## 通过 Maven Local 联调

本地联调时，可将上面的 `maven { ... }` 换成 `mavenLocal()`，坐标不变。

在 Action Limits 根目录使用 Java 21 运行 `./gradlew publishToMavenLocal`（Windows 使用 `.\gradlew.bat publishToMavenLocal`）。该任务将三个模块的正式 JAR、源码 JAR 和 POM 写入本机 Maven 仓库。修改前置后重新发布，并刷新附属模组的 Gradle 项目。

## 用一条规则限制鞘翅

示例只限制工作台配方 `example:craft_elytra`。每名玩家在同一存档中可手动合成一次，受支持的自动化设备不能执行该配方。其他产出鞘翅的配方不受这条规则影响。请通过附属模组、数据包或 KubeJS 单独添加配方，并在注册规则时填写实际配方 ID。单独添加配方不会自动注册限制。

建议使用有序、不可压缩的配方。参阅[兼容范围与绕过风险](../compat/README.zh-CN.md#bypasses)。

| ID | 示例 | 用途 |
|---|---|---|
| Provider ID | `example:craft_rules` | 标识一组注册回调，每个 Provider ID 只能登记一次 |
| 规则 ID | `example:elytra_once` | 标识持久化额度，必须在所有 Provider 之间唯一 |
| 物品 ID | `minecraft:elytra` | 供产物匹配器查找物品 |
| 配方 ID | `example:craft_elytra` | 仅按配方限制时，填写实际加载的配方 ID |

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

`ExampleLimits.java` · 将示例包名替换为附属模组的包名。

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
/actionlimits craft info example:elytra_once
/actionlimits craft query example:elytra_once
```

首次合成前应剩余 1 次，领取产物后应剩余 0 次。重启同一存档再次查询，仍应为 0。

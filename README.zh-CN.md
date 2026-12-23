# Action Limits

[English](README.md) · [开发文档](developer-docs/README.zh-CN.md) · [Wiki](https://github.com/tozyx/ActionLimits/wiki/Home-zh-CN)

**Minecraft Java 1.21.1 · Java 21 · Fabric / NeoForge · 开发中**

Action Limits 为附属模组和整合包提供每位玩家独立的合成额度。默认不添加配方或限制。当前已实现按合成次数或产物数量计数，物品使用限制尚未实现。

## 安装环境

- **多人游戏**：Fabric 和 NeoForge 均支持仅在服务端安装 Action Limits。服务器负责校验合成并保存玩家用量，玩家无需在客户端安装 Action Limits。其他模组和附属模组可能有各自的客户端要求。
- **单人游戏**：在本地游戏实例中安装 Action Limits。

使用 Fabric 时，在安装 Action Limits 的一端同时安装 Fabric API。

## 支持范围

- 原版工作台和背包合成栏支持普通点击与 Shift 批量合成。原版合成器按自动化策略处理。
- 可选兼容机械动力的动力合成器、AE2、Refined Storage、精妙背包和精妙存储的部分合成入口。详见[兼容范围](developer-docs/compat/README.zh-CN.md)。
- 安装时选择 Fabric Loader 0.16.0 及以上并安装 Fabric API，或使用 NeoForge 21.1.219 及以上。

## 快速开始

整合包作者可从[数据包规则](developer-docs/datapack/README.zh-CN.md)中的一次性鞘翅示例开始，或使用 [KubeJS 脚本](developer-docs/kubejs/README.zh-CN.md)。附属模组开发者请参阅 [Java API](developer-docs/api/README.zh-CN.md)。

新增配方时，建议使用整合包自己的命名空间，并在规则中引用完整配方 ID。详见[配方 ID 与 JEI 来源显示](developer-docs/README.zh-CN.md#recipe-ids)。

## 附属模组开发

[Elytra Once](https://github.com/tozyx/ElytraOnce) 是一个采用 **Architectury 双平台架构（Fabric 和 NeoForge）** 的示例附属模组。它在 Common 中注册一条共享规则，让每位玩家在同一存档中只能用该配方合成一次鞘翅。

| 项目架构 | Action Limits 依赖 |
| --- | --- |
| [Architectury](developer-docs/api/README.zh-CN.md#architectury) | Common 编译公共代码，Fabric 和 NeoForge 模块各引入对应平台包 |
| [Fabric Loom](developer-docs/api/README.zh-CN.md#fabric-loom) | 只引入 Fabric 包 |
| [NeoForge ModDevGradle](developer-docs/api/README.zh-CN.md#moddevgradle) | 只引入 NeoForge 包 |

单平台项目将以下仓库配置写入 `build.gradle`。Architectury 项目将整个配置块放入根构建脚本的 `subprojects { ... }` 中。

```groovy
repositories {
    maven {
        url = uri(providers.gradleProperty('tozyx_maven_url').getOrElse('https://tozyx.github.io/maven/'))
        content { includeGroup 'com.tozyx.actionlimits' }
    }
}
```

默认使用 [GitHub Pages](https://tozyx.github.io/maven/)。如需切换到 [Cloudflare 镜像](https://tozyx-maven.pages.dev/)，在 `gradle.properties` 中添加 `tozyx_maven_url=https://tozyx-maven.pages.dev/` 并刷新 Gradle。

按项目类型将对应的依赖行放入各模块的 `dependencies` 块。

### Architectury · Fabric + NeoForge

```groovy
// common/build.gradle
modCompileOnly 'com.tozyx.actionlimits:actionlimits-common-1.21.1:0.1.1'

// fabric/build.gradle
modImplementation 'com.tozyx.actionlimits:actionlimits-fabric-1.21.1:0.1.1'

// neoforge/build.gradle
modImplementation 'com.tozyx.actionlimits:actionlimits-neoforge-1.21.1:0.1.1'
```

### Fabric Loom

```groovy
modImplementation 'com.tozyx.actionlimits:actionlimits-fabric-1.21.1:0.1.1'
```

### NeoForge ModDevGradle

```groovy
implementation 'com.tozyx.actionlimits:actionlimits-neoforge-1.21.1:0.1.1'
```

还需在加载器元数据中声明必需依赖 `actionlimits`。入口和规则注册见 [API 指南](developer-docs/api/README.zh-CN.md)。

## 本地开发

项目使用 Architectury。以下命令运行公共模块测试、构建两个平台并分别启动开发客户端。

```powershell
.\gradlew.bat :common:test :fabric:build :neoforge:build
.\gradlew.bat :fabric:runClient
.\gradlew.bat :neoforge:runClient
```

开发服务器使用 `runServer` 替换 `runClient`。Linux 和 macOS 使用 `./gradlew`。构建产物位于 `fabric/build/libs` 和 `neoforge/build/libs`。

[GPL-3.0-only（附 Minecraft 链接例外）](LICENSE)

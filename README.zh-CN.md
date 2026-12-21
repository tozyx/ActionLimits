# Action Limits

[English](README.md) · [开发文档](developer-docs/README.zh-CN.md) · [Wiki](https://github.com/tozyx/ActionLimits/wiki/Home-zh-CN)

**Minecraft Java 1.21.1 · Java 21 · Fabric / NeoForge · 开发中**

Action Limits 为附属模组和整合包提供每位玩家独立的合成额度。默认不添加配方或限制。当前已实现按合成次数或产物数量计数，物品使用限制尚未实现。

## 支持范围

- 原版工作台和背包合成栏支持普通点击与 Shift 批量合成。原版合成器按自动化策略处理。
- 可选兼容机械动力的动力合成器、AE2、Refined Storage、精妙背包和精妙存储的部分合成入口。详见[兼容范围](developer-docs/compat/README.zh-CN.md)。
- 安装时选择 Fabric Loader 0.16.0 及以上并安装 Fabric API，或使用 NeoForge 21.1.219 及以上。

## 快速开始

整合包作者可从[数据包规则](developer-docs/datapack/README.zh-CN.md)中的一次性鞘翅示例开始，或使用 [KubeJS 脚本](developer-docs/kubejs/README.zh-CN.md)。附属模组开发者请参阅 [Java API](developer-docs/api/README.zh-CN.md)。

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

## 本地开发

项目使用 Architectury。以下命令运行公共模块测试、构建两个平台并分别启动开发客户端。

```powershell
.\gradlew.bat :common:test :fabric:build :neoforge:build
.\gradlew.bat :fabric:runClient
.\gradlew.bat :neoforge:runClient
```

开发服务器使用 `runServer` 替换 `runClient`。Linux 和 macOS 使用 `./gradlew`。构建产物位于 `fabric/build/libs` 和 `neoforge/build/libs`。

[GPL-3.0-only（附 Minecraft 链接例外）](LICENSE)

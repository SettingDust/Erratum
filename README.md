# Erratum

Erratum 在 Minecraft Java 版的数据包加载日志中标出出错的文件和字段。模组 ID 为 `erratum`，Java 包名为 `settingdust.erratum`。

[English · Modrinth / CurseForge](README.publish.md)

## 安装

将 `build/libs/erratum-0.1.0.jar` 放进客户端或服务器的 `mods/` 目录。所有支持的版本和加载器都使用这一个文件。升级时请先移除原来按版本分发的 Erratum。Fabric 需要 Fabric Loader 0.20 或更新版本。

| Minecraft | 加载器 |
| --- | --- |
| 1.20.1 | Forge、Fabric |
| 1.21–1.21.11、26.1–26.4.1 | NeoForge、Fabric |

NeoForge 用户还需要安装 [Preloading Tricks 4.0.1](https://modrinth.com/mod/preloading-tricks/version/IaZWHLw3)。把它和 Erratum 放在同一个 `mods/` 目录。它在加载早期跳过标记为 `LexForge` 的子包，避免 Forge 专用 Mixin 和 MixinExtras 进入 NeoForge。Fabric 和 Forge 1.20.1 使用 Erratum 时无需额外安装此前置。

## 读懂日志

加载失败后，在 `logs/latest.log` 里搜索 `[Erratum]`。下面是一个示例。

```text
[Erratum] pack=file/demo.zip file=data/demo/rules/example.json | [Erratum] $.rules[1].count expected integer, got "bad" | Not a number: "bad"
```

打开 `demo.zip` 中的 `data/demo/rules/example.json`，检查 `rules` 数组第二项的 `count`。数组从 0 开始计数。这里需要整数，实际写入了字符串 `"bad"`。`<missing>` 表示字段缺失，`null` 表示 JSON 中明确写入了空值。

注册表和通用 JSON 重载器会补充来源信息。其他直接调用 Codec 的代码可能只有字段路径。自定义 Codec 未提供类型信息时，请查看末尾保留的原始错误。JSON 语法错误发生在解码之前，行列号取决于解析器提供的信息。Erratum 保留原有的失败、部分结果和异常，不会修复或跳过数据。

在能拦截 Codec 解码的环境中，Erratum 在进入字段和数组元素时记录路径。即使其他模组给错误加上前缀，原始错误也会保留。若列表本身合法且无法确定是哪个元素出错，日志会保留列表路径和原始原因。

## 源码布局

- `src/shared` 存放所有版本共用的诊断逻辑和 Mixin。
- `src/minecraft/<起始版本>/java` 存放该版本引入的实现。同一目录的不同文件可以沿用到不同版本，选择规则见 [Versions.kt](buildSrc/src/main/kotlin/erratum/Versions.kt)。
- `src/forge` 和 `src/neoforge` 存放加载器入口、配置和专用适配。`common` 供该加载器的所有版本共用。
- [MinecraftVersion.java](src/neoforge/compat/java/settingdust/erratum/neo/MinecraftVersion.java) 定义版本区间，Gradle 和 NeoForge 共用。添加适配时，在对应起始版本目录下放入实现，并为新的 NeoForge 适配组注册 Mixin JSON。
- `src/test` 下的 `diagnostics`、`archive` 和 `gametest` 分别验证诊断逻辑、发行包和游戏内行为。

## 构建与测试

使用 JDK 25 运行 Gradle Wrapper。Windows 执行 `./gradlew.bat build`，Linux 和 macOS 执行 `bash ./gradlew build`。Cloche 将 16 个编译目标组合为一个发行 JAR。`build/libs/intermediates/` 里的文件仅用于构建。

Fabric Loader 根据嵌套模组的 Minecraft 依赖选择版本。Gradle 为 Forge 生成 `lowcodefml` 外层描述，真正的 Forge 入口和依赖位于标记为 `LexForge` 的子包内。外层类使用 Java 17 字节码。

NeoForge 的 Mixin 插件通过 Java SPI 获取 Minecraft 版本。`NeoForgeVersionProvider` 在 Mixin 初始化阶段从 `LoadingModList` 读取 `minecraft` 的版本。`verifyUniversalJar` 检查发行包能否发现唯一的版本提供者。

NeoForge 按共享、注册表和重载三类实现分组。构建时根据各版本选中的源码目录生成 `@RequiresMinecraft`，插件在 `shouldApplyMixin` 中读取类注解。`check` 运行八组诊断回归测试，并按发行包中实际注册的配置检查每个版本的五个注入点。`./gradlew :buildSrc:test build` 还会运行构建逻辑测试。两条命令都不启动游戏。

运行 `bash ./gradlew gameTest`（Windows 用 `./gradlew.bat gameTest`）会加载通用 JAR，分别启动两台独立测试服务器。也可以单独执行下列任务。

- `runVersionFabric261Test` 在 Fabric 26.1.2 上验证嵌套字段、缺失字段、正常解码，以及同目录中正确和错误 JSON 的加载结果。报告位于 `build/gametest-native/versionFabric261/gametest-results.xml`。
- `runVersionForge201Test` 在 Forge 1.20.1 上验证注册表报错中的数据包、文件和字段路径，并检查正常解码。查看 `build/gametest-native/versionForge201/logs/latest.log` 中的测试汇总。

NeoForge 请单独运行 `bash ./gradlew neoGameTest --continue`。`--continue` 让其他版本在一个版本失败后继续测试。

- `runVersionNeoforge210Test` 在 1.21.1 上测试注册表错误和正常解码。三个 NeoForge 测试任务都会将 Preloading Tricks 安装到各自的测试目录。
- `runVersionNeoforge261Test` 和 `runVersionNeoforge263Test` 分别在 26.1.2 和 26.3 上扫描包含正常和错误条目的数据包，验证来源、字段路径、缺失值以及正常条目的加载结果。XML 报告位于 `build/gametest-native/versionNeoforge*/gametest-results.xml`。

Fabric 和新版 NeoForge 任务在启动前会清除旧 XML 报告，结束后按名称核对 Erratum 用例。缺少用例、失败或跳过都会让任务失败。Forge 和 NeoForge 1.21.1 则检查本次日志中的 `All 2 required tests passed`。

测试会故意加载错误数据，日志中会出现预期的错误。Forge 1.20.1 和 NeoForge 26.1.2、26.3 的独立 Codec 调用在实测环境中只返回原版消息。注册表加载时，Erratum 会从原始错误中查找唯一匹配的 JSON 值或缺失键。无法确定位置时保留根路径 `$`，无法确定类型时保留 Codec 原因。

要在游戏中验证，可在测试世界的数据包中覆写 `data/minecraft/damage_type/in_fire.json`，将原有 `exhaustion` 的数字改为 `"bad"`，重新打开世界并检查日志。恢复数字后再启动，确认错误消失。

功能参考 [Codecium](https://modrinth.com/mod/codecium) 和 [Cyanide](https://modrinth.com/mod/cyanide)。

## 发布到 Modrinth 和 CurseForge

在 GitHub Actions Secrets 中配置 `MODRINTH_TOKEN` 和 `CURSEFORGE_TOKEN`。确认两个项目都已准备好接收文件，首次上传可能触发平台审核。

将 `gradle.properties` 的 `version` 更新为发行版本，提交后推送同名标签（例如 `0.1.0`，不加 `v`）。[发布工作流](.github/workflows/publish.yml)会校验版本、构建并上传唯一的通用 JAR。普通分支推送和 PR 只执行 CI。

两个平台按整个文件标记依赖，因此 Preloading Tricks 标为可选，发布说明中注明 NeoForge 必装。若只有一站上传成功，工作流保留成功的文件，核对两站记录后只补发缺失的一站。

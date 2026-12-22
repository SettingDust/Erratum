# Erratum

Erratum 在 Minecraft Java 版的数据包加载日志中标出出错的文件和字段。模组 ID 为 `erratum`，Java 包名为 `settingdust.erratum`。

## 安装

将 `build/libs/erratum-0.1.0.jar` 放进客户端或服务器的 `mods/` 目录。所有支持的版本和加载器都使用这一个文件。升级时请先移除原来按版本分发的 Erratum。Fabric 需要 Fabric Loader 0.20 或更新版本。

| Minecraft | 加载器 |
| --- | --- |
| 1.20.1 | Forge、Fabric |
| 1.21–1.21.11、26.1–26.4 | NeoForge、Fabric |

## 读懂日志

加载失败后，在 `logs/latest.log` 里搜索 `[Erratum]`。下面是一个示例。

```text
[Erratum] pack=file/demo.zip file=data/demo/rules/example.json | [Erratum] $.rules[1].count expected integer, got "bad" | Not a number: "bad"
```

打开 `demo.zip` 中的 `data/demo/rules/example.json`，检查 `rules` 数组第二项的 `count`。数组从 0 开始计数。这里需要整数，实际写入了字符串 `"bad"`。`<missing>` 表示解码器没有读到该字段。

注册表和通用 JSON 重载器会补充来源信息。其他直接调用 Codec 的代码可能只有字段路径。自定义 Codec 未提供类型信息时，请查看末尾保留的原始错误。JSON 语法错误发生在解码之前，行列号取决于解析器提供的信息。Erratum 保留原有的失败、部分结果和异常，不会修复或跳过数据。

## 构建与测试

使用 JDK 25 运行 Gradle Wrapper。Windows 执行 `./gradlew.bat build`，Linux 和 macOS 执行 `bash ./gradlew build`。Cloche 将 16 个编译目标组合为一个发行 JAR。`build/libs/intermediates/` 里的文件仅用于构建。

Fabric Loader 根据嵌套模组的 Minecraft 依赖选择版本。Forge 和 NeoForge 分别读取自己的元数据，外层类使用 Java 17 字节码。NeoForge 在加载 Mixin 前按游戏版本选择实现。`check` 会运行八组诊断回归测试并验证最终归档，不启动游戏。

要在游戏中验证，可在测试世界的数据包中覆写 `data/minecraft/damage_type/in_fire.json`，将原有 `exhaustion` 的数字改为 `"bad"`，重新打开世界并检查日志。恢复数字后再启动，确认错误消失。

功能参考 [Codecium](https://modrinth.com/mod/codecium) 和 [Cyanide](https://modrinth.com/mod/cyanide)。

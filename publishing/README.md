# Erratum 双平台建项

在仓库根目录使用 Node.js 22+。这是一次性建项工具，不关联 Gradle 构建、推送、发版或送审。两站共用[英文发布页](../README.publish.md)和根目录的 512 像素图标。首次执行前确认项目归属和许可。当前预设为 Apache License 2.0，分类为 Modrinth Utility 和 CurseForge Miscellaneous。

```sh
node publishing/project.mjs
node publishing/project.mjs check
```

第一条只预览，第二条只查询 Modrinth 的公开 slug。404 不能证明名称可注册。请先在两站作者后台检查已有草稿。

## Modrinth

通过本机环境变量 `MODRINTH_TOKEN` 提供带 `PROJECT_CREATE` 权限的个人令牌。不要把令牌写进仓库或聊天。确认预览后，下面的命令会在该令牌所属账号创建真实草稿。

```sh
node publishing/project.mjs modrinth
```

脚本先带授权查询 slug，仅收到 404 才发送一次创建请求。遇到网络中断或响应异常，先在后台确认是否已创建。脚本不上传版本，也不提交审核。参见 [Modrinth 建项 API](https://docs.modrinth.com/api/operations/createproject)。

## CurseForge

```sh
npm ci --prefix publishing --ignore-scripts
node publishing/project.mjs curseforge
```

在单独的 Edge 窗口登录，完成人机验证，选择 Minecraft。在资料、描述和许可三步分别回到终端按回车填当前页。检查结果后手动点 Next。工具按英文标签寻找控件，描述优先切到 Markdown 编辑器。若控件未识别，按预览内容补填。最后自行核对许可、分发选项和条款并决定是否创建。创建后在终端输入实际数字项目 ID，或输入 `q` 退出并关闭临时浏览器。参见 [作者后台建项说明](https://support.curseforge.com/support/solutions/articles/9000197241-creating-and-submitting-a-project)。

## 结果和验证

两条命令顺序执行。本机 `publishing/ids.json` 保存项目 ID，已有 ID 的平台会跳过。CurseForge ID 由操作者录入，未做远端核验。换机器时请先从作者后台核对并恢复 ID。

```sh
node --test publishing/project.test.mjs
```

测试使用模拟响应和本地 Edge 表单，不对平台写入。

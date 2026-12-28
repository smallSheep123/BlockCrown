# 方块与王冠 · BlockCrown

Minecraft Java 版的中世纪单人战役模组。从青禾村的三名民兵起步，沿商路贸易、招募与训练士兵、加入军队，参与八国之间的战争。

**0.3.6 试玩基线**　Minecraft 1.20.1 / Forge 47.4.10 / Java 17

[开发顺序与验收条件](ROADMAP.md) · [三维旅行方案](方块与王冠_三维旅行设计草案.md) · [山路原型与使用方法](prototypes/road/README.md)

[0.3.6 源码基线](https://github.com/smallSheep123/BlockCrown/tree/v0.3.6) · [安装和按键](BlockCrown/README.md) · [设计书](BlockCrown/DESIGN.md) · [测试记录](BlockCrown/TESTING.md)

## 当前进度

| 版本 | 能体验什么 |
| --- | --- |
| [v0.3.6](https://github.com/smallSheep123/BlockCrown/tree/v0.3.6) | 可在 Minecraft 中游玩的旧版。支持战略地图行军、进入三维场景、招募、交易、战斗与王国经营 |
| [白桦驿东坡](方块与王冠_山路走查.html) | 独立网页原型。下载 HTML 后本地打开，试走一段山路，观察地形、天气和侦察怎样影响视野 |
| [接下来的改版](ROADMAP.md) | 确定扩大大陆并接入 Diorama。P3 在白桦驿东坡首次试玩侦察、交易、追逐和原地交战，P4 走通完整商路，P5 进入新地区。暂停新增剧情 |

![白桦驿东坡的独立网页原型，右上角为侦察地图](prototypes/road/preview.png)

## 开始试玩

预编译附件目前保存在发行草稿中。公开仓库可按下方步骤从源码构建。将得到的 `blockcrown-0.3.6.jar` 放进独立 Forge 实例的 `mods`，再创建一个单人世界。种子 `143748` 对应开发时的测试地形。站稳下马后按 **M** 打开舆图，按 **L** 再按 **1** 可以先打一场不计战损的演武。升级前备份整个存档。

| 入口 | 用途 |
| --- | --- |
| [源码和资源](BlockCrown/src) | 战役模拟、客户端、三维地形、战斗、模型、字体、测试 |
| [美术手册](BlockCrown/ART.md) · [肖像原稿](BlockCrown/ARTWORK.md) | 材质制作、人物表现与素材来源 |
| [0.3.6 实机图](BlockCrown/preview/0.3.6) · [人物志](BlockCrown/preview/人物志-0.3.6.html) | 开局地图、三维场景、界面、人物与对白 |
| [设计与验证资料](BlockCrown/design) | 历次设计、文本审稿和玩法验证。旧稿用于追溯，当期规则见版本设计书 |
| [开发接口](BlockCrown/API.md) · [工具](BlockCrown/tools) | 代码结构、模拟测试、静态检查与打包 |

## 从源码构建

在仓库根目录打开 PowerShell，使用 JDK 17 执行以下命令。首次运行需要下载 Gradle 与 Forge 依赖。

```powershell
Set-Location BlockCrown
.\gradlew.bat build
```

构建产物在 `BlockCrown/build/libs`。在 Linux 或 macOS 中进入同一子目录并运行 `./gradlew build`。需要复核构建、旧档兼容或性能数据时，参见[复测命令](BlockCrown/TESTING.md#复测命令)。

## 仓库与发行附件

源码保留 Gradle 已排除的早期纹理和地形文件。发布用的项目压缩包按工具白名单生成，只含对应正式版的构建和开发资料。

私人存档、账号设置、测试日志、本机启动器整合包、第三方动作模组与光影留在本机。可选组件的版本与配置见[动作和光影](BlockCrown/README.md#动作和光影)。

根目录的「开始游玩」和「实机与配置」保留原开发机的入口布局，其中的 PCL 实例、完整图册和整合包路径仅在原机可用。公开仓库可直接查看[开局实景](BlockCrown/preview/0.3.6/实景)和[对白画面](BlockCrown/preview/0.3.6/对白)。旧版画面中的按键以对应版本为准。

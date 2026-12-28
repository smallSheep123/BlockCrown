# 美术与素材 · 0.3.6

## 暮铁与亚麻　1.1

在赤脊镇北门停马。远处先看见一支金色枪头。走到吊灯旁，能分辨两幅旗的缀边与布缝。再低头看腕上，皮带外绕着一根红线。披风下摆的亚麻补丁和日后金穗旗下的针脚都沿用这一抹茜草红。

`BlockCrown-TwilightFlax-1.1.zip` 是独立客户端资源包，适配方块与王冠 **0.3.6**。保留旧实例的 1.0，新实例只启用一份。将完整 ZIP 放进实例的 `resourcepacks`，在选项中启用并移到其他修改相同资源的包上方。带有 `-atelier` 的本机包已经包含它。只装模组也能看到整面垂旗、盾纹和不同毛色的战马。关闭资源包会恢复基础美术，正在进行的军役、城市归属和穿戴均不受影响。

方块和物品以 32×32 像素为主，人物面孔正面为 16×16 像素，整张人物贴图为 128×128。资源包会同时影响该实例其他世界里的同名原版资源，包括羊毛、石砖、木门、树叶和弓剑。只想给战役使用时，建议为它单建一个隔离实例。光影可选。资源包只提供颜色、透明度和模型，没有打包光影程序，也没有额外的法线或镜面图。

### 从城门到袖口

与 Claude 对照过实机画面、工具输出和源文件。第一轮确定三段观察距离和染料明度。第二轮讨论了试拍中出现的眉眼相似、灯芯过亮和逐格铺布的问题。此后又核对了居民的视线与表情、墙头器械的预警、山林远近交界和海上视线。可对照[第六轮审阅记录](design/claude/36/美术与对白演出六审.md)检查个别镜头，具体实现以实机为准。

[第七轮](design/claude/36/美术与对白演出七审.md)、[第八轮](design/claude/36/美术与对白演出八审.md)和[第九轮](design/claude/36/美术与对白演出九审.md)记录后续美术意见。[模型与帧时间](design/验证/模型与帧时间.md)列出了不同材质和观看距离下的取样条件。

| 观察点 | 落在游戏里的细节 |
| --- | --- |
| 70 格外 | 先读底色和大纹。霜隘的浅旗给冰晶加深色衬边，琥砂与金穗以暗纹压住明亮的橙黄。地图上的盾徽、披风上的立体配件、盾面的旗纹和城门挂旗各自简化到适合的大小 |
| 进门前 15 格 | 暖灰切石用八个同规格变体，城脚毛石用六个。深板岩砖、泥砖和砂岩侧面各有四种错缝，屋檐和踏步沿用各自模型。大幅旗布只画两条拼缝，褶皱贯穿多格 |
| 说话时 3 格 | 眉峰、眼皮、发际、胡须和颧影分开画。灰帆的眼罩、苔雁的雀斑与布岑的煤痕各有主人。锁环压低反差，衣料只在肩线与边角略微磨白 |
| 换装页 | 以 18 像素为阅读尺寸，在浅底和深色选中条上检查轮廓。五顶头饰、六件身甲、三双靴、三件披挂与一把枪各有自己的外形 |

### 十面旗

| 旗主 | 城门旗纹 | 主染料 | 识别处 |
| --- | --- | --- | --- |
| 赤岭侯国 | 金枪 | `#9b382e` | 翼形横档与空心枪尖 |
| 河誓同盟 | 汇流 | `#2e706d` | 两臂相合，水纹落在下方 |
| 银杉王廷 | 银杉 | `#526d41` | 三层枝叶和向下的树根 |
| 暮砧公国 | 交锤 | `#674260` | 锤柄在砧面上方交叉 |
| 霜隘公国 | 雪晶 | `#6284a0` | 六支冰针，深色衬边 |
| 碧湾商邦 | 双帆 | `#344e79` | 亮帆、金帆与两道浪花 |
| 琥砂王庭 | 黑日 | `#bd7135` | 十二道日芒 |
| 枫原诸部 | 鹿角 | `#67432d` | 两侧分叉，鹿首收尖 |
| 金穗王国 | 麦穗 | `#d1a342` | 六颗谷粒和下缘的红线补丁 |
| 琥珀关叛军 | 关门 | `#754622` | 赭底上的金色门楼 |

每一面门旗由 5 列、12 层内的 54 格实物组成。上沿宽五格，尾端收至一格。[旗面模型](src/main/java/cn/blockcrown/client/LoomStandards.java)在资源加载时把整张图分给各块的正反面。它只查战役内已测绘的旗位。墙外横幅、瞭望塔上的小旗和市场棚布使用自己的贴图。缺少某国的整幅图时，该国退回羊毛拼纹。染料块本身由 [Charter](src/main/java/cn/blockcrown/Charter.java) 管理，未加入新的存档方块。换主后会把涉及的区段标为需要重画。

正规军的盾用 [Armoury](src/main/java/cn/blockcrown/Armoury.java) 生成对应底色和二至四层原版旗纹。盾牌仍按原来的兵种和装备规则发放。纹样在小盾上再次简化，未经装饰的盾在增强材质下是铁箍木板。战马取自游戏的七种毛色，[HorseCoats](src/main/java/cn/blockcrown/HorseCoats.java) 按世界种子、军团和骑兵序位分配。同一序位的坐骑可以在路上和战场上认出来。它不记录独立马匹生平，也不改坐骑数值。

### 构建资源包

```powershell
python tools/atelier.py
java "-Djava.awt.headless=true" tools/StandardArt.java src/main/resources --base
```

第一条命令用 JDK 17 和 Python 标准库在临时目录生成增强材质，检验路径、尺寸与引用，读回核对后写入 `release`。第二条仅在调整垂旗原画、需要重建模组自带的 80×192 基础旗面时执行。增强旗面为 160×384。资源包使用 [Minecraft Java 1.20 资源包格式 15](https://feedback.minecraft.net/hc/en-us/articles/16499677456781-Minecraft-Java-Edition-1-20-Trails-Tales)。

| 工具 | 贴图数 | 用途 |
| --- | ---: | --- |
| [MasonArt](tools/MasonArt.java) | 107 | 墙石、灰泥、瓦、铜、砧面与铺地 |
| [JoineryArt](tools/JoineryArt.java) | 76 | 板材、端面、木门、活板门、桶、五类工位 |
| [MeadowArt](tools/MeadowArt.java) | 34 | 驿道、草地、花、谷物与亚麻 |
| [AtelierArt](tools/AtelierArt.java) | 57 | 织物、彩窗、灯火、铁器、普通盾、弓剑与模块衣甲图集 |
| [LineageArt](tools/LineageArt.java) | 32 | 8 张通用面孔、16 位领主、8 位旅伴的静态备用图 |
| [CanopyArt](tools/CanopyArt.java) | 13 | 9 种树叶与两类瓜果的侧面、顶面 |
| [InsigniaArt](tools/InsigniaArt.java) | 18 | 装备栏图标 |
| [StandardArt](tools/StandardArt.java) | 10 | 整幅垂旗 |

合计 **347 张纹理、25 个模型、8 份方块状态**。三种单帧材质另附各自的帧说明。选择页的方形马首徽记由内置生图工具制作，原图和提示词保留于[原画记录](ARTWORK.md)。包内像素材质全部由项目绘制程序生成。打包工具 [atelier.py](tools/atelier.py) 不读取第三方贴图。

## 舆图与界面

浅褐纸上以刻线标出山脊、河谷和驿道。八国各用一组旗色和盾徽，城镇换主时保留当地的建筑轮廓。暗木、旧铜和象牙白分别用于操作栏、边框与正文。全图优先留出城名和路线，放大后可读村名与队伍人数。宽屏全图上，指向聚落可在右侧纸边查看领主、驻军与收购价。

| 位置 | 绘制要点 |
| --- | --- |
| [Engraver.java](tools/Engraver.java) | 生成 [纸面与徽记](src/main/resources/assets/blockcrown/textures/gui)。保留图集网格和透明边距 |
| [ChartRaster](src/main/java/cn/blockcrown/client/ChartRaster.java)、[ReliefMap](src/main/java/cn/blockcrown/client/ReliefMap.java) | 纸面与立体沙盘共用地形、道路和桥梁。修改投影后，复查转向时的落点与点选范围 |
| [CampaignScreen](src/main/java/cn/blockcrown/client/CampaignScreen.java)、[FieldHud](src/main/java/cn/blockcrown/client/FieldHud.java) | 地名按字宽避让。步行时左上角显示地点、时刻和坐标，亲战时上缘显示军令与目标，留出准星和快捷栏 |

## 人物、衣甲与动作

### 刀从哪里落下

站到教头面前，看他先沉肩，再把剑柄举到太阳穴外侧，短暂停住。重砍用 14 刻走到接触帧。正反横斩由腰带、肩线先转，刀尖随后划过。受到截击时，前一个姿势留一小段余势，再过渡到收手或失衡。盾面离开拳头，压盾时盔甲、衣袖和前臂一起下沉。

[BattlePose](src/main/java/cn/blockcrown/client/BattlePose.java) 以游戏刻加帧内插值采样。关键角度在接触帧保持连续，脚步混合实际步幅，骑姿保留坐骑上的腿部角度。同一模型反复使用姿势缓存，每个人的上一动作来自自己的实体。领主发号时可用手势、枪尖、肩膀和视线表达不同性情。弓手拔剑后不会继续拉一根看不见的弓弦。

箭筒、肩带和两处皮扣共用挂点。无披风时箭羽向后错开兜帽。披风骑乘扬起时，箭筒跟随背布一起转动。普通皮肤、定制玩家与外部动作姿态共用这个几何位置。

近战的第一视觉线索是对手的肩、手、刃口，其次是格挡的声音和盾面回震。重砍准备时近处能听到甲片摩擦，落空有破风，架开用一声短促的铁响。密集交锋对同类声音限频。近处的兵种名和生命细线放到上方战况栏，留出头顶空间。新建的 Epic Fight 私用预设也将目标箭头与浮空血条关掉，玩家可以在该模组设置中自行更改。

**越肩观察。** 战斗第三人称后视里，从镜头朝玩家上身取一小段，检查友军躯干和马身离这条线有多远。贴得太近就暂时跳过整个妨碍视线的模型，武器、盔甲、鞍具及骑手同进同出。恢复显示时留出 0.16 格余量，减少马身摇摆时的反复闪现。保留 F5 镜头原有的避墙、俯仰与玩家自己的坐骑。敌兵仍可能扑到镜头跟前。

[肖像原稿](ARTWORK.md) 记录了两张原创蚀刻风格图集的生成方式和人物顺序。[旅伴](src/main/resources/assets/blockcrown/textures/gui/roadfolk.png) 按四列两行排布，[领主](src/main/resources/assets/blockcrown/textures/gui/peers.png) 按四列四行排布。图集保留为备用资源。正式交谈页显示正在说话的三维人物。

### 从花名册认出同一个人

1. 军伍默认看装备。对照新兵和晋升后的同一人，姓名、发式、面孔、最初的入队地一致。武器、盾、箭袋、头盔、护腕、披挂和当日衣甲随身份调整。预览骑枪时留出上下空间，不能用缩小整支队伍来迁就一件长兵器。
2. 右侧用文字列明兵器、头盔、身甲、护胫、披挂。生命、护甲、日饷共用一行。战法页把亲战伤害和自动指挥战力分开标注。并排比较时统一用生手的数据，避免把个人历练算成装备加成。
3. 交谈时保留人物体积、服装和目光。当前角色可以停顿、眨眼、开口。在册旧人或已阵亡者不用在场交谈模型。答复、条款、战报、地点说明走各自的排版。引号只包住实际说的话。
4. 客户端检查与试穿复用本地模型，模型不生成在战役维度。四兵种对照页的转身、配装和视角在客户端完成。确认征兵、晋升和换装时才送交服务器。

| 位置 | 绘制要点 |
| --- | --- |
| [ArmsArt.java](tools/ArmsArt.java)、[SoldierRenderer](src/main/java/cn/blockcrown/client/SoldierRenderer.java) | 保留 [32 张静态备用贴图](src/main/resources/assets/blockcrown/textures/entity)。`face_0` 至 `face_7` 为普通人，`face_8` 至 `face_23` 为领主，`face_24` 至 `face_31` 为旅伴。改动顺序时同步检查肖像与身形 |
| [Regalia](src/main/java/cn/blockcrown/client/Regalia.java) | 用 [drapery.png](src/main/resources/assets/blockcrown/textures/entity/drapery.png) 分区绘制头饰、衣甲、护胫、披风和武器附件。兵种与换装决定轮廓。普通臂和细臂分别校准袖甲，第一人称通过 `RenderArmEvent` 绘制 |
| [Gestures](src/main/java/cn/blockcrown/client/Gestures.java)、[Motion](src/main/java/cn/blockcrown/sim/Motion.java) | 士兵、领主和居民使用模组内的动作。挥砍、突刺与盾击的出手时机跟随战斗判定，手中物件和衣甲随骨骼移动 |
| [LanceView](src/main/java/cn/blockcrown/client/LanceView.java) | 骑乘时以手握处为转轴，按距离和出手进度压低枪杆，第一人称减小转角。每次模型重载缓存角度，背包图标保持原样 |
| [FieldNames](src/main/java/cn/blockcrown/client/FieldNames.java) | 场景里的名牌按视线、说话动作与距离筛选，优先显示准星指向的人物。排除重叠，最多留四块，仍受地形遮挡 |
| [EpicArmour](src/main/java/cn/blockcrown/client/EpicArmour.java) | 选装史诗战斗 Epic Fight 20.9.7 时，通过 `PrepareModelEvent` 将玩家的战役甲片绑定到动作骨骼。换装后用 `kit` 场景复查正面、背面和双手 |

### 从八格的轮廓到一张会说话的脸

按原版方头的比例保留大色块。眉毛、嘴角各动一格，远看也能分辨疑惑和喜悦。第一轮试画把皱纹和眼窝铺得太满。与 Claude 对看后，第二轮淡去鼻梁、脸颊的固定阴影，留出眉眼的活动范围。阴影由场景里的天光、屋檐和头盔提供。原型对照可以用 [FaceStudies](tools/FaceStudies.java) 生成。

- **眉眼。** [VisagePaint](src/main/java/cn/blockcrown/client/VisagePaint.java) 使用 128 × 128 皮肤，正面 16 × 16。每只眼睛的瞳色居中，两侧尽量留出眼白或眼角，上缘用一条睫毛线收住。眉毛整条避让刘海，不逐格断开。平直、单边抬起、内低或内高的眉形和眼睑一起变化。包括 16 种眼型、8 种瞳色、8 种眉形。细节集中在发际、眉眼、嘴角和少量记号。
- **轮廓。** [VisageHair](src/main/java/cn/blockcrown/client/VisageHair.java) 负责额发、鬓角、辫子、发髻和胡须的立体件。头盔与头巾压住头发时按装备让出位置。人物的脸、发色、记号保留。近距离名牌限制到正常界面字号以内，避免挡住眼睛。
- **时机。** 角色眨眼各有节奏。说话用开口、圆唇和短促停顿，争斗时眉端下压，受伤时短暂闭眼。主动向人「掩面」时，对方低头、伸出空手、轻声回应。回答者不会跟着流泪。扶额会让对方侧头询问。所有 14 帧都能在离线人物志逐一查看，其中 8 种可在捏脸页直接预览。
- **物件。** 给桑禾保留拉线的小动作，将线轴降到下颌以下。普通居民挥手时，袖口从头外侧摆动。玩家做抚胸礼时手背压住衣带，集结时先举拳，再向前发令。腰带、披挂和手腕上的线与场内同一套衣甲一起转动。
- **交谈。** [FieldReply](src/main/java/cn/blockcrown/client/FieldReply.java) 在街头只显示署名和字幕。说话的人停下手里的活，面向玩家，嘴形跟着字幕走。玩家走远或警钟响起时，对话中止。

### 手势与图标

八对原创 [动作和图标](tools/emotes) 都放在导入包的 `overrides/emotes`。原作者为本项目，图标由 [EmoteArt](tools/EmoteArt.java) 通过出场人物的像素脸、护腕和服色绘成，每张 64 × 64。JSON 的关节键帧以刻和角度记，坐标系采用 Emotecraft 的手臂、头和躯干约定。不要改变既有剪辑的 UUID。轮盘第二页的六项标准动作只记录 UUID，由用户安装的 [Emotecraft](https://modrinth.com/mod/emotecraft) 提供。

#### 八个动作怎么演

表里的两个数字分别是最后一个关键帧和播放结束的游戏刻，从 0 算起。每秒按 20 刻计，末尾给手臂留 6 刻回到待机。右手要能离开面甲，眉眼变化安排在手臂经过脸前或离开之后。

| 轮盘顺序 | 剪辑 | 末帧 / 停止 | 主角脸上的变化 |
| --- | --- | --- | --- |
| 一　抚胸礼 | `salute` | 42 / 48 | 手贴胸口，低头时嘴角上扬 |
| 二　集结号令 | `rally` | 52 / 58 | 先压眉。第 10 刻张口，第 17 刻收窄嘴形，23 刻起重新盯住前方 |
| 三　驿路挥手 | `waving` | 48 / 54 | 保持笑容，手掌从额角外侧经过 |
| 四　击掌喝彩 | `clap` | 42 / 48 | 每轮前 5 刻扬眉张口，然后笑起来 |
| 五　指路 | `point` | 46 / 52 | 指向前方时先开口，收声后两边眉毛一高一低 |
| 六　招呼过来 | `here` | 48 / 54 | 每 18 刻从张口、说话到微笑，随手势再来一遍 |
| 七　扶额 | `palm` | 52 / 58 | 先疑惑，手抬到眼前时闭眼，放下后眉尾收拢 |
| 八　掩面 | `crying` | 65 / 71 | 擦泪时闭眼，手放下后眼下还带着一行亮色 |

[EmoteBridge](src/main/java/cn/blockcrown/client/EmoteBridge.java) 读取播放器的当前刻，决定这一瞬间画哪张脸。手势的开始只告诉附近的人一次。对方的动作由 [Courtesy](src/main/java/cn/blockcrown/sim/Courtesy.java) 按身份和往事选择。主角掩面时，桑禾会听他说完，轻声回答，最后抿起嘴，留一点担心。

[轮盘试玩页模板](tools/atelier/gestures.html) 另用 [分段表](tools/atelier/gestures.json) 标记实录中的秒数。其中有些片段带着对方的反应，时长会比主角的动作更长。重剪短片后要一起调整分段和封面。

#### 轮盘与工具

**胡桃木与黄铜。** [EmoteWheel](tools/EmoteWheel.java) 用八个扇区绘制木纹、包边和菱形铆钉，另有八个独立悬停区。512 × 512 的 `radial.png` 匹配新版暗色菜单，`radial-light.png` 匹配新版浅色菜单。前者用胡桃木托住浅色字，后者用明亮的榉木托住深色字。两者都在页码下保留深色衬底。旧版轮盘沿用原来的外观。材质由 [profiles.py](tools/profiles.py) 单独装入 `BlockCrown-Walnut-0.3.6.zip`，可以独立停用。它不参与暮铁与亚麻的纹理计数。

重画人物志和手势图标时，在项目目录执行下面的 PowerShell 命令。重新制包前运行 `python tools/sim_test.py --portraits`。

```powershell
New-Item -ItemType Directory -Path .localbuild/faces -Force | Out-Null
javac --release 17 -encoding UTF-8 -d .localbuild/faces -sourcepath src/main/java tools/FaceBook.java tools/EmoteArt.java tools/EmoteWheel.java
java -cp .localbuild/faces FaceBook release/人物志-0.3.6.html
java -cp .localbuild/faces EmoteArt tools/emotes
java -cp .localbuild/faces EmoteWheel tools/emotes/radial.png tools/emotes/radial-light.png
```

人物志模板在 [faces.html](tools/atelier/faces.html)。人物名、称谓和引语在 [FaceBook.java](tools/FaceBook.java)，与人物簿和剧情资料一起校对。单文件包含人物与眼型两张像素图集和目录，无需联网。用 `人物志-0.3.6.html#桑禾` 可直接打开她的条目，`人物志-0.3.6.html#桑禾/担忧` 会停在指定神情。人物近照和轮盘里的回话也用同一套姓名定位。

「试眼型」在每套主角预设上替换一个字段，按游戏绘制顺序重画整张脸。眉毛、眼罩和伤疤仍由同一个绘制器处理。每行排四组，组内是同一套预设与眼型的 14 张正脸，合计 7,168 张。打开 `人物志-0.3.6.html#渡口新兵/疑惑/剑目` 可固定到指定搭配。方向键选眼型，左右两侧的金色箭头换人。试选留在当前页面，刷新后按打开时的地址显示。想用在战役里，请在行装页选同名预设和眼型。领主和旅伴保持各自的面容。

## 据点与远景

[聚落规划](src/main/java/cn/blockcrown/sim/Realm.java) 列出 16 座城镇和 32 座村落。[街巷](src/main/java/cn/blockcrown/TownScenery.java) 和 [城防](src/main/java/cn/blockcrown/Citadel.java) 沿坡选址，再处理石基、门槛、道路和梯道。[地标](src/main/java/cn/blockcrown/Monuments.java) 包括三炬烽台、双拱水渠与栎木长厅。[风帆港](src/main/java/cn/blockcrown/Harbour.java) 的栈桥和帆船与远景共用 [港湾布局](src/main/java/cn/blockcrown/sim/HarbourPlan.java)。

[HarvestArt.java](tools/HarvestArt.java) 生成大麦和亚麻的 32 像素纹理。[DistanceArt.java](tools/DistanceArt.java) 生成地表颗粒。[Horizon](src/main/java/cn/blockcrown/client/Horizon.java) 在后台构建远山、林冠、塔楼和屋脊的简化模型，近处由游戏区块呈现实地建筑。近景与远景按同一套高度和噪声决定山岩与积雪。大麦和亚麻叶片边缘的极低透明度像素带有最近叶片的颜色，缩小纹理时，透过叶间的天空不会给麦苗添上一道黑边。

## 字体与授权

舆图、军书、人物对话与实地提示默认使用 Minecraft 像素字，跟随玩家的字体设置。按 **M** 打开舆图，再按 **F7** 或点击左上角的标题、日期即可切换宋体和像素字。[字体设置](src/main/java/cn/blockcrown/client/CampaignType.java) 仅在本次游戏的战役界面中生效，原版菜单沿用玩家设置。

[MarchesSong](src/main/resources/assets/blockcrown/font/book.json) 由 [Noto Serif SC](https://github.com/google/fonts/tree/main/ofl/notoserifsc) 裁剪并改名，缺字回退到游戏默认字体。字体采用 SIL Open Font License 1.1，随包附上 [许可原文](src/main/resources/META-INF/licenses/NotoSerifSC-OFL.txt)。

项目的疆域、纹章、人物与故事均为原创。Claude 参与视觉评审和人物、军旅、国家剧情设计，原稿和逐轮复审见 [design/claude](design/claude/)。资源在本地加载，方块和短音效取自玩家安装的 Minecraft。预览采用 Forge 实机截图，部分场景使用测试相机、预设编队与已定位到章节的测试战役。

## 重新生成

源码包已含 PNG 和 TTF。修改绘制工具时，在项目目录用 JDK 17 运行对应命令，再重新构建模组。

```powershell
java "-Djava.awt.headless=true" tools/Engraver.java
java "-Djava.awt.headless=true" tools/ArmsArt.java
java "-Djava.awt.headless=true" tools/HarvestArt.java
java "-Djava.awt.headless=true" tools/DistanceArt.java
```

扩充中文台词后，安装 Python 的 `fonttools` 并准备 Noto Serif SC 原始可变字体。生成器以字重 760 裁剪 MarchesSong，按 MC 1.20.1 的字形定位方式修正《、〈、左引号等开标点，保留字宽与行距。可指定本地游戏素材目录一并核验像素字体、强制 Unicode 字体和宋体的覆盖。

```powershell
python -B tools/subset_font.py .localbuild/fonts/NotoSerifSC.ttf --assets ../../.minecraft/assets
python -B tools/subset_font.py --check --assets ../../.minecraft/assets
```

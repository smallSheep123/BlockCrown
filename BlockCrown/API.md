# 战役开发接口 · 0.3.6

本项目运行在 Minecraft 1.20.1 的 Forge 单人世界中，开发使用 JDK 17。下列接口供本项目维护使用。除特别说明，类位于 [cn.blockcrown](src/main/java/cn/blockcrown)，不依赖游戏运行时的模拟逻辑位于 [sim](src/main/java/cn/blockcrown/sim)。玩法取舍见 [DESIGN.md](DESIGN.md)。

| 版本标识 | 当前值 | 使用处 |
| --- | --- | --- |
| `Net.PROTOCOL` | 字符串 `"12"` | 通道 `blockcrown:orders`，客户端和服务端均要求相等 |
| `CampaignData.FORMAT` | 整数 8 | 主世界 SavedData 中的 `version`，读取 1–8 |
| `Campaign.storyVersion` | 整数 1 | 战役内的军旅历史标识，只有格式 1–3 可由 0 迁入 |

## 数据与时钟

1. 用 `Campaign.create(long seed)` 创建战役。单独跑模拟时在同一线程调用 `command(String op,int a,int b)` 和 `tick()`。第 1 日从 `time=0` 起算，新战役从 `time=60` 开始。一步为六分钟，`PER_HOUR=10`、`PER_DAY=240`。军议周从 1 起算，`WarCouncil.week(c)` 每 7 日递增。家庭年龄用 `Household.YEAR=112` 日。
2. 实机由 `CampaignServer.tick` 在玩家刻末推进。打开战役、未暂停且未进实景时，每刻将 `speed` 加到 `fraction`，每积满 5 走一步，倍率为 1、2 或 4。随军步行由 `Journey` 每 144 刻尝试一次 `Campaign.advanceOnFoot`，远眺及扎营排除在外。正式战场由 `Battle.step` 使用自己的现场刻计时。航程经 `walkClock` 后调用 `Naval.advance`，仍推进世界和日结。
3. 在宅休整复用 `Campaign.step`，每个玩家刻至多推进 8 步。最近 100 个服务端刻中耗时超过 40 ms 的超过 5 个时，上限降至 4。每步调用 `HomeStay.next`，到期、遇险、欠饷或出现待处理事项时可提前结束。常规速度及余数保留。服务端暂停立即刷新，休整中每 4 刻刷新，常速在时间变化时刷新，其余倍率每 3 刻刷新。
4. `count()` 为可战部下数，`company.occupied(c)` 另计普通伤员和重伤同袍。两者均不含玩家、旅伴、家人、俘虏、驻军和支援军团。`company.paid(c,role)` 计入重伤同袍的军饷。日饷用 `wages()`，日粮用 `dailyFood()`，载重用 `capacity()`，招募价用 `hirePrice()`。这些接口已计入相应的装备、人员、专长或家属修正。
5. `sites` 与常驻 `parties` 依靠稳定下标关联，禁止任意重排。`here`、`encounter`、`tracking`、`questTo` 用 −1 表示无目标。`Party.kind` 的 0–5 依次是商队、匪队、巡逻、领主军团、出击队与攻城目标。6 由 `FieldMission.begin` 在列表末尾临时创建，结算或暂缓时按任务槽回收。军团的 `hero` 是人物号，和队伍下标分开。
6. `Dominion.FREE=-1`，原八国编号 0–7，义军及玩家王国共用 `CROWN=8`，`AMBER=9` 只用于第 36 号地点独立的情形。读取实际席位用 `compact.decrees.effective`，反查原国用 `original`，显示当前称谓用 `Campaign.country`。`Site.faction` 是现有领属，`Realm.Place.side()` 是原始建筑文化。`Site.lord==Dominion.HOLDER`（16）表示玩家持有。`LORDS`、`SEATS`、`TITLES` 用 0–15 关联领主。
7. 商品顺序为面包、小麦、原木、羊毛、皮革、铁锭。买卖按库存变化逐件估价，`TradeGuide.order` 计算能成交的数量和总价，`Campaign.trade` 实扣。部队顺序为民兵、步兵、射手、骑兵。使用 `c.guardLimit(site)` 和 `c.freeBunks(site)` 查询实际驻军容量及空位，直接使用 `Site` 同名方法只得到基础值。

`Career` 保存军衔、军功、效忠、随军和书信，`Company` 保存各兵种伤员、俘虏、契约和换装状态，`Wardrobe` 保存拥有和穿戴的行装。`Dominion` 处理战争、所有权、围城与调防，`WorldAI` 处理行商、巡逻、劫掠与队伍移动。`Strategy` 给军团分配性格、意图、巡防距离与援助范围，避免每个时钟步为每支队伍全图寻路。

## 坐标与地形

- `Terrain.W=576`、`H=432`、`SCALE=32`。战略坐标为连续的 `x,y`，东为正 x，南为正 y。格心是整数。路径元素编码为 `y*W+x`。界面像素与格子左上角之间另含半格偏移。
- `blockX(x)`、`blockZ(y)` 转换到方块，`gridX(bx)`、`gridY(bz)` 反算，`cellX` 和 `cellY` 取所属战略格。格心 (192,144) 对应方块 (0,0)。方块范围 X 为 −6160 到 12271，Z 为 −4624 到 9199。海平面 52，最小高度 −64，高度范围 640。
- `Terrain.atlas(seed)` 返回只读地图。`kind` 读取战略类型，`column(bx,bz)` 读取地表、河床、道路距离、桥梁和所属聚落。桥面用 `floor()`，河床用 `bed()`。进入 3D 仍须经过 `FieldGround` 检查实地地面、楼梯、液体和人物净空。
- `Realm.PLACES` 提供 48 处原始聚落。沿用旧版前 24 个下标以支持旧档迁移。`Realm.quarters` 按实际地势选择大厅与地标位置。`Realm.stair` 从当地坡面计算登城梯。规划、方块生成和远景共用地图对象。
- `MarchGenerator` 每次只写当前区块。`TownScenery` 先生成地块规划、相接围栏和纹章，再分入区块。`Citadel` 负责城防，`Charter` 应用易主和工事。调整生成器后请新建世界验证，已经存盘的区块不会自动重建。
- `Provinces` 处理地域着色与植被，`Monuments` 提供文化地标。`HarbourPlan` 定义风帆港几何，`Harbour` 写入栈桥、装卸区和船体。`Horizon` 只在本机客户端构建远景，切换世界时清理。
- 陆路仍由 `Terrain` 寻路。海路由 `NavalChart` 单独计算，连接市场至登陆点的陆路、水道和目的地陆路。`Naval.ports()` 按存档顺序给出聚落号 30、35、33、32、31、25，旧记录按槽位保存港口风险和封锁，不能按聚落号排序后回写。航行中 `Campaign.path` 不能代替 `NavalVoyage`。 `Naval.sailing()` 以 `lane.length>0` 判定，含两端陆路接驳。`Naval.afloat()` 还要求 `cursor` 在 `first` 至 `last` 的水程内。两者不可互换。

## 网络与返回页

客户端调用 `Net.send(op,a,b)`，只提交请求。五种消息均用 `consumerMainThread` 处理。`CampaignServer.command` 首先检查单人世界所有者及存活状态。只有消息 0 允许 `PLAY_TO_SERVER`，其余为 `PLAY_TO_CLIENT`。下表按 `Net.register` 的真实线序列出负载，不含 Forge 通道和消息编号。`UTF(n)` 表示 `writeUtf` 与 `readUtf` 的字符长度上限，`u8` 和 `i8` 分别用无符号和有符号字节读取。

| 编号 | 类型 | 线序 |
| --- | --- | --- |
| 0 | `Request` | `op` 用 `writeUtf(…,24)`，`a`、`b` 各为有符号 32 位 `writeInt` |
| 1 | `View` | `mode` VarInt、`stayEnd` VarInt、`writeByteArray(ChartWire.pack(json))` |
| 2 | `Field` | 模式 u8、地点 UTF(48)、旗色 i8、友军数/敌军数/时钟各一个 VarInt、部队 UTF(24)、命令 UTF(24)、任务 UTF(100)、进度 i8、日照 VarLong、`controls.bits()` VarInt |
| 3 | `Reply` | 演员实体 ID VarInt、称谓 UTF(96)、原话 UTF(512) |
| 4 | `Clash` | 实体 ID VarInt、种类 u8、剩余刻数 u8 |

协议 12 在 `View` 的 `mode` 与字节数组之间加入 `stayEnd`。Java 构造顺序为 `new Net.View(mode,json,stayEnd)`。`stayEnd` 是战役时钟上的绝对截止步数，0 表示没有居家快进。`View.campaign()` 把它补回反序列化后的临时字段，客户端用 `c.residing()`（`stayEnd>time && !paused`）判断状态。单独调用 `Net.read(json)` 无法恢复它。协议 11 及以前的对端在通道协商时即被拒绝，存档版本不参与通道协商。

`writeByteArray` 先写数组长度 VarInt，`readByteArray` 的上限为 `ChartWire.PACKET_LIMIT`（768 KiB 加 4 字节）。数组内部首 4 字节为大端整数。0 表示其后直接存放 UTF-8 原文，正数为解压后的 UTF-8 字节数，后接 `Deflater` 产生的 zlib 数据。原文最多 768 KiB，超过 1024 字节才尝试快速压缩，仅在压缩后更小时采用。解包拒绝越界长度、数据不完整或带有多余压缩尾部的输入。`Net.SNAPSHOT` 只排除 `Campaign.Party.path`，保留玩家路径。存档使用 `Net.JSON`，保留 AI 行程。

`ClientEvents.view` 收到 `mode=2` 关闭现有战役界面，服务端此时传空字符串和 `stayEnd=0`。已有 `CampaignScreen` 时其他模式只更新快照。没有界面或正在接收世界时，1 打开地图，3 以上打开后再调用 `showPage(mode-2)`。0 只刷新，不主动打开。其他界面占用屏幕时，未能打开的请求回送 `close`。实景返程用 `Battle.returnPage` 保存下表原页号，`CampaignServer` 对非零页加 2，普通回图发 `mode=1`。遭遇待决时 `showPage` 优先返回地图。

| 返回页 | 目标 |
| --- | --- |
| 1–10 | 军伍、市场、差事、战报、行装、军役、领地、人物、风土、演武 |
| 11、12–19、20–35 | 议事入口、八位旅伴、十六位领主 |
| 36、37、38、39、40 | 专长、竞技大会、战绩、锻造、招募，后两者使用 `Net.FORGE_PAGE`、`Net.RECRUIT_PAGE` |
| 350–352 | 三位同袍的军旅档案 |
| 400 加人物键 | 由 `FieldMission.chapterKey` 识别的章节返回页 |
| 710–717、720、731、732、744 | 710–717 打开 P 的对应亲友，其他依次为 U 的婚约、住宅、婚后安排、长辈 |
| 747、749 及子女分题页 | `CouncilBook.child` 识别的子女页面 |
| 800–815 | 相应领主的交涉 |
| `Net.SOLDIER_PAGE + id` | 花名册检查页，基数 1,000,000，`id` 必须是正数 |

此表只描述实景返回。议事页和章节页各有编号空间，`council` 的 400 段是盟约，不能当作章节 `returnPage`。`showPage(710+i)` 打开 P，`familyPage(710+i)` 打开 U，页面号相同但入口不同。

## 操作协议

`CampaignServer.command` 在 `FIELDS` 中只接受现场操作和用 `open` 返程，在 `RETURNING` 中忽略全部请求。其余开关地图请求单独处理。普通地图命令要求玩家在主世界且已加入 `VIEWERS`。服务端核实 `sortie` 后转为一次 `fight(0,0)`。章节任务的亲战请求在此检查编号和类型，`withdraw`、`postpone`、`direct` 和海上 `hail` 交 `FieldMission.confirmation` 复核。

`Campaign.command` 在休整中只用 `pause` 或 `stop` 结束快进。常规分派前后核对荣誉，`story` 与 `council` 之后调用 `household.observe`。`Campaign.dispatch` 先处理任务，再由 `Naval.command` 接管航程中的请求。航程中除港务签单 `naval` 外，仅受理 `pause`、`speed`、`stop`，暂停不会让陆地按钮恢复可用。线上只提交当前页面或报价对象的两个参数，服务端按实时状态重验。下表省略的参数传 0，部分 `stamp` 可为负数，必须原样传递。

### 地图、市场与生产

| 操作 | 参数和验证 |
| --- | --- |
| `open`、`close` | 打开或收起地图。开图要求主世界安全着地、下马、未处于受伤等状态。收起时结束居家快进并暂停。在实景中 `open` 请求返程或撤退 |
| `move`、`visit`、`chase` | 分别为战略格 `(x,y)`、聚落下标、队伍下标 |
| `resume` | `(resumeX,resumeY)` 必须仍然吻合。若 `resumeCompany>=0`，重新核对所属和编制，按现位置追赶该军团 |
| `pause`、`stop` | 切换暂停、停止行程。随军时 `pause` 只切换暂停。未随军且在陆上暂停、没有路线、等待或追踪目标时，`pause` 启动 6 小时等待。`stop` 清除续行目标并离队。航行中 `stop` 只暂停。休整中任一命令均提前结束休整 |
| `speed`、`wait`、`work` | `a` 为倍率 1/2/4 或等待 1–24 小时。短工无参数，在允许交易的当地工作 6 小时 |
| `foot`、`inspect`、`enter` | 分别传方块坐标 `(X,Z)`、察看队伍下标、无参数。`foot` 拒绝地图外和被水淹没的落点。本队正在围攻或目标距 `blockX(c.x),blockZ(c.y)` 超过 1.5 个方块时转为远眺。`inspect` 只察看仍有兵员的队伍，不迁移大队 |
| `buy`、`sell` | `(商品号,件数)`，1–100 件，实际成交量受货物、银币、行囊及市场容量约束 |
| `quote` | `TradeGuide.Ticket` 的 `(code,stamp)`。复核产销地、货量、价格后按普通交易处理 |
| `quest`、`letter` | `a` 为 `c.post()` 对应的 `PostTerms.View.packet()`，`b=0`。前者签约，后者问询。无附加条款时普通委托可用 0 |
| `enterprise` | `c.enterprise.offer(c,code)` 返回的 `(code,stamp)`。作坊开设、周转、留货、修复，商队雇用、押运、收取、转售与返程均走此入口 |
| `naval` | `c.naval.offer(c,code)` 返回的 `(code,stamp)`。装卸用 `Naval.batch`，航线用 `sail`，指定批次用 `consignment`，护航、巡缉和信号用 `charter`、`patrol`、`listen`。船只、修理及战利品交割也取当前报价 |
| `smith` | `c.smithy.quote` 返回的 `(packet(),seal())`。低六位为参数，动作 1–6 对应制作、委托、携带、放回、熔解、交货 |
| `wear`、`visage` | `wear(slot,id)` 使用 `Wardrobe` 槽位和款式，武器槽为 4。`visage(code,0)` 校验 `Visage.valid`，0 恢复原皮 |
| `talent`、`profession` | `(分支号,ticket(分支号,选择))`，选择为 1 或 2。分别用 `Talents` 的刀剑、弓、骑、行军，`Professions` 的商贸、医护、营造、交涉，均从 0 编号 |

### 兵员、军旅和国政

| 操作 | 参数和验证 |
| --- | --- |
| `hire`、`upgrade` | 招募用 `(人数,0)`，批量升级用 `(目标兵种,人数)`。人数 1–100，目标兵种 1–3 |
| `promote`、`post` | `a` 为 `Roster.Man.id`，`b` 分别为目标兵种或驻防 +1、召回 −1 |
| `issue`、`soldier` | 按兵种换装用 `(兵种,0或1)`。按人换装、专修或转训用 `(兵号,Barracks.ticket(c,man,order))` |
| `spoils` | `c.spoils.offer(c,request)` 的 `(action(),seal())`。1 装入行囊，2 存入封地，3 分给部下，4–7 按兵种抵扣换装。只处理当前胜仗，截止到战斗日加 2 日，最多分配一次 |
| `training`、`payroll` | `TrainingRoll.offer` 的 `(slots,ticket)` 表示至多 5 人的晋升名单。`Payroll.quote` 对应 `(兵号,ticket)`，办理退役或重雇 |
| `ward` | `(value,c.company.wardTicket(c,kind,value))`。普通批治 0、收赎 2、释放 3 传人数，指定普通伤员 1 传兵号。重伤同袍另行休养 |
| `treat`、`ransom`、`pardon` | 旧批量入口，分别尝试全部可付费治疗人数、当地可赎人数、全部俘虏 |
| `parole` | `(俘虏编号,c.company.parole.offer(c,id).ticket())`，按该俘虏当前条件处理 |
| `lineup` | `(队长兵号,c.lineup.ticket(group,order))`。0 号代表亲领，组 1–3 依次为步、射、骑。此处写常用部署 |
| `sortie` | 一次性野战布置。用 `Deployment.preview(c)` 取得 `brief`，发送 `(packed,Deployment.ticket(c,brief,packed))`。由 `pack(foot,bow,horse,rear)` 打包，验证通过后转为亲战，常令不变 |
| `oath`、`grant`、`rebel`、`crown` | 分别请求入伍、封地、举义、建国。在 `MusterRoll` 或 `Decrees` 下核对前提及后续选择 |
| `patrol`、`road` | 前者请求巡逻。军令用 `RoadDuty.Offer` 的 `(mode,token)`。交粮及拒交用 `receipt` 的选项，问询用 `(RoadDuty.ASK,askToken(c))` |
| `attach`、`enrol`、`release`、`reply` | 自动选择军团、按队伍下标加入、退役、答复旧信。旧信用 `(信件号,0或1)`，只处理手上未答复的一封 |
| `invest`、`ram`、`storm`、`lift`、`relieve` | 在当前据点围攻、造撞车、强攻、撤围、解围。撞车用 `a=0` 出料或 1 雇工，解围用 `a=c.here` |
| `siegeTrain` | `(kit,c.here*2+pay)`，出料 0、雇工 1。1–5 分别为投石车、云梯、火罐、守备入库、修缮。10–13 选择攻城部署，20/21 选择固守或出击，部署只传 `pay=0` |
| `garrison`、`tax`、`works` | 按兵种调防 `(兵种,+1或−1)`，税制 `a=0/1/2`，支付工料增建 |
| `governor` | `(聚落号,c.governor.offer(c,site,task,candidate).packet())`，覆盖任免、募兵、粮食、巡逻、取消与召回 |
| `decree`、`treaty` | 前者传目标聚落号下军令。后者传 `(对方国家号,1)` 宣战，传 0 只指向议和入口。拟定和约走 `council` 的 830–837 页 |

### 对话与实景

| 操作 | 参数和验证 |
| --- | --- |
| `talk` | `(旅伴号,Tales.token(link,code))`，即修订号 × 16 加答复号。托付、交割、改道、入队及战后谈话均重验现场和阶段 |
| `wagon` | `(Wagon.Page.id(),option.packet())`。复核对应旅伴是否同行、当前场合以及该次交谈记录 |
| `audience` | `(领主号,Audience.ticket(c,id,reply))`。低 3 位表示请求，凭据还绑定本人、信任、阵营和实际可办事项。赠物 1、请援 2。旧归附请求 3 只开始招揽交涉 |
| `honour` | `(已解锁称呼号,c.honour.seal())`，称呼号 0–6 |
| `story`、`council` | `(Stories.key(noble,id),option.packet())` 或 `(议事页号,option.packet())`。必须使用当前选项的完整凭据 |
| `recognise`、`ulf` | 前者为 `(encounter,c.relations.field.opening(c))`，登记此次阵前认人。后者为 `(encounter,c.time)`，校验人物任务、巡哨身份与通行资格 |
| `feast` | 从 720 或 732 申请进入 3D 婚宴。要求已选席面、双方在场且 `household.ceremony(c,c.here)` 成立，玩家未随军、出海、遇敌或围城。该命令只负责入场，签婚书通过 `council` 提交 |
| `practice` | `a` 为 0 盾前试刀、1 弓盾合练、2 骑队穿阵。要求无遭遇、无围城并允许亲战 |
| `tourney` | `(action,c.tourney.packet(c,site))`。1 参赛、2 观赛进入实景，3 报名、4/5 下注、6 弃赛由模拟处理，弃赛绑定原报名地点 |
| `fight`、`auto`、`flee` | 普通遭遇用 `(0,0)` 亲战、自动结算或战前脱离。任务战亲战用 `(mission.serial,mission.type)` |
| `withdraw`、`postpone`、`direct` | 均传 `(mission.serial,mission.type)`。无章节的任务撤离结算，章节战可暂缓，允许指挥时可直接结算。暂缓只移走临时遭遇，原约定和已支付的成本保留 |
| `hail` | 仅海战待决时提交 `(mission.serial,选择号1至3)`。成功避战仅消费临时遭遇，继续原航程 |
| `group`、`order`、`command` | H 切换兵组，G 请求循环换令。`command` 用 `a` 指定，X 发 0 突击，Z 发 2 盾墙。以服务端当前指挥权为准 |
| `signal`、`bash`、`hold` | J 发战术信号，R 请求场景交互或架枪。章节现场按住 R 时每 3 刻刷新 `hold(1,0)`，松开传 `(0,0)` |
| `chopGate`、`shipSight` | 前者请求一次城门攻击，命中由现场核实。后者限本人正在乘坐的 `NavalShip`，两参数分别为瞄准与开火状态，1 表示按下 |
| `greet` | `(致意类型1至6,0)`，由服务端选定唯一在场对象 |

## 现场同步与军令

`Net.Field.mode` 中 0 至 5 是远眺、随军步行、野战、攻城、守城、章节现场。它和 `Net.View.mode` 的编码独立。只有进入 `ChapterScene` 才用章节模式，海战可用野战模式叠加任务进度。字段由 `Journey` 或 `Battle.report` 写入。

- `clock` 平时为当日分钟，战场一般为剩余秒数。负数隐藏倒计时。`gauge` 取 0 至 100，负数隐藏进度条，−2（`NavalWatch.HELM_KEYS`）另按本机键位显示操舵提示。
- `Journey` 的 `allies` 取 `c.count()`，不含主角。`Battle.report` 的 `allies` 计入参战主角，旁观比武时除外。普通战场的 `unit` 按所选兵组分别报告可指挥人数和另外在场的友军。现场命令用 `Battle.receivesOrder` 对活人重验，不能仅按旗色选人。
- `daylight` 以 `Campaign.sunTicks()` 为基准。每六分钟为 100 个日照刻，清晨六点取 24000 的整倍数。步行有段内插值，送水与章节现场可按实际任务调整日照。`ClientEvents.sky` 只在战役客户端改写天色，服务端主世界时间、游戏规则和天气不变。
- 平时每 20 刻、作战每 10 刻刷新一次，切换军令立即刷新。木廊落石及火场警报改变时也会加发报告。野战中骑枪蓄势借用 `gauge`，进度变动每 3 刻加发一帧，就绪、架枪、命中、换兵器与上下马立即更新。`FieldHud` 只在战役维度绘制，超过 60 刻没有新报告时隐藏。骑兵和坐骑均触发本地玩家的跟踪事件之后才上马。

`daylight` 之后沿用协议 10 增加的 `controls`，按 VarInt 编码，占 1 或 2 字节。低 4 位为 `FieldSignals.Activity` 的序号，依次为 `BATTLE`、`DRILL`、`SHIELD`、`VISIT`、`INTERIOR`、`STAGING`、`WATCH`、`DUEL`、`JOUST`、`ENDED`。第 4 至 9 位（从 0 起）依次表示可下军令、可用战术信号、停手、队伍选择包含弓手、正在截击、已架枪。`FieldSignals.Controls` 解码时校验合法组合。此字段只用于显示，操作请求不携带这些标志，服务端每次重新判断权限。

- `Lineup` 保存常用编组，`Deployment` 负责本场预览，`FieldLineup` 负责现场开局。`Battle.order` 下达的命令覆盖本场初阵，不回写常令。兵组 0 为全军，1 含民兵和步兵，2 为弓手，3 为骑兵。
- 正式交战中 `FieldOrders.next` 按兵种和地形跳过不适用的命令。按住潜行键再换令可停手，已停手时再换令恢复原命令。直接发令只接受 0–6，7 是内部恢复码。章节现场只支持 0、1、2、3、6。比武中没有军令。
- `FieldPennant` 处理战术信号。服务端用主角视线选择实际目标、集结点或截击小队。范围 39 格，信号冷却 12 刻。客户端不指定兵号、目标实体或落点。

`Battle.bash()` 复用 R 的战场交互请求。攻守城时只交给 `Siege`。其他战型依次尝试营地和任务场景交互。未被消费时由服务端检查乘马、持枪、蓄势和是否正在使用物品。`LanceRun` 以马的坐标、朝向和服务端刻为准，架枪持续 16 刻。客户端不上传碰撞对象、距离或伤害。满蓄势时 `FieldHud` 读取 `controls.braced()` 区分就绪和已架枪，改写 `task` 不影响判定。

`brushLance()` 在实际位移后检查前方 0.65 至 3.5 格、左右各 0.8 格的枪路，取高度合适、在冲刺方向内的最近一名士兵。友军在前、视线不通或方块碰撞时不出枪。普通攻击蓄力至少到九成才调用一次 `ServerPlayer.attack`。伤害事件消费蓄势并加成，格挡等情况单独处理冷却。骑枪关闭原版横扫。手动攻击和架枪共享一次蓄势，不另造伤害来源。

## 身份与动作

- `Civic` 提供居民身份、时段和警报下的职责。`Journey` 管理附近实体，`StreetLife` 根据距离、到达情况和交谈状态安排动作。蹲下问话与普通交互分流。街谈是游戏内的本地台词，不调用在线模型。
- `Tales` 处理八件托付、旅伴邀请、分开与首战回忆。最多一条在途托付和四名同行旅伴。`companion` 仍是主位，`riders` 位图只存额外成员。查询用 `with(id)`、`riders()` 和 `seats()`，载入时用 `validSeats(c)` 校验。`Roadfolk.cards` 和 `Roadfolk.talent` 按在任状态提供名片与实际加成。`Audience` 管理领主私交、援军和改旗。`Stories` 持久化 24 条人物线。
- `Motion` 定义动作编号、接触时刻、范围与朝向。服务器的 `Bladeplay.start` 确定目标和起手方向，`impact` 在接触刻检查存活、格挡、受击打断、视线和距离。弓手检测射线附近的友军。骑兵的侧翼目标只选一次，路点超时、接敌或换令会退出绕行。攻城门和桥梁不能被侧翼寻路绕过。
- `LanceRun` 对骑手的水平位置和马身朝向每刻采样一次。累计距离投影至起跑方向，跑满 5 格才接受正面命中。距离过大、急转、倒退和连续两刻低速都会重置。主角在 `LivingHurtEvent` 经 `Battle.lanceHit` 消耗整次蓄势，同刻的第二个目标不会吃到同一加成。兵员在 `prepare` 选压枪或普通突刺。主角基础冷却 30 刻，正式命中后按 `Talents.recovery()` 可缩至 25 刻。士兵冷却 86 刻。记录只存活于本场战斗。
- `FieldNames` 限定在战役维度的士兵和居民。按刻缓存近处候选与遮挡信息，按帧对目光焦点、说话者和近处角色的投影做重叠测试。最多四块名牌。保留原版隐藏界面与旁观处理。
- `Muster.claim` 仅在开场编队运行。队形先选好地面，`Battle.beginRanks` 留出主角和鞍马的位置。可用时直接登记，冲突时才经 `FieldGround.exact` 按相邻地块寻找新位置。每个马位另过 `clearance`。拒绝过陡的格子与水隙。一个独立高台被完全占满时返回空值，由战场处理下马或步兵挤靠。地面阵列放好即丢弃这份记录。
- `RearView` 仅在本地战斗后视使用 `RenderLivingEvent.Pre`。镜头至胸口的线段取最前 38%，上限 1.22 格。步兵和马匹分别取 0.64 格及 1.04 格的横向半径。已遮挡者多留 0.16 格再显示。按马匹实体编号合并友方人马的判断。自己的马、敌军及其他视角不受影响。这里不发送网络包。
- `FieldPlan.opening` 按地形和指挥官性格选择开局。每名士兵分散在不同刻思考。预订目标时更新 `engaged`，同一士兵转向和死亡时释放旧计数。近身威胁优先。动作只在变化时同步到 `Soldier.ACTION`，低 7 位存编号，位 7 对 `STEP` 表示左移，对 `GREET` 和 `WAVE` 表示有声。位 8 翻转以区分同刻重复出招，右移 9 位得到动作开始时的游戏刻。重建客户端实体时按 `Motion.elapsedOnAttach` 补齐已过的动作时间。正常出招仍从接收时开始播放，接触判定只看服务端。客户端在 `SoldierRenderer` 重置骨骼后调用 `Gestures`。盔甲、武器和衣袖共享模型姿态。
- 骑枪的两份可选武器配置位于 `data/blockcrown/weapon_attributes` 和 `data/blockcrown/capabilities/weapons`。`EpicArmour` 仅在 Epic Fight 存在时通过其客户端事件读取关节矩阵，并驱动固定在肩膀、前臂和小腿的护具。独立版与 Better Combat 走原版模型的 `Regalia` 渲染层。正式模组不打包这些外部依赖。

### 自定义面容与回礼

`Soldier.face()` 的常规备用号为 0–7。领主用 8 加领主号，旅伴用 24 加 `Roadfolk.ALL` 中的下标，亲友用 `Soldier.HOUSE_FACE`（48）加亲友号。它们与 `Stories.key`、议事页的 `speaker` 以及客户端实体 ID 各自编码。

- `Campaign.gear.visage` 记录整型外观，0 沿用本来的皮肤。位 0 标记自定义，位 1、5、8、11、14、17、21、24、27 分别开始存放眼型、瞳色、眉形、脸型、肤色、发型、发色、胡须和细节，最高两位保留为 0。只用 `Visage.get/set` 和 `valid` 操作。旧档缺失字段按 0 读入。
- `Visage.local` 按种子、据点、岗位与工位稳定生成，`soldier` 按队伍、兵种和序位生成。实名兵员用 `Roster.Man.visage(c)` 以稳定兵号生成，转训不换脸。分配外观使用单独的确定性随机数，不消耗账本的经济、战斗序列。领主和旅伴的贴图键为 `-1-face`，从 `VisagePaint.paintNamed` 获取。
- `VisageLook` 将面容与当前表情组合成 `VisagePaint.cacheKey`，最多 192 张 128 × 128 贴图。低 4 位使用 0–15，包括近景静默眨眼与低声口型。当前帧已提交的纹理不可复写，为主角和界面保留位置。这组贴图像素缓冲上限 12 MiB，另计显存与渲染对象。`householdStill` 有独立的 8 个亲友静态槽位。再加表情前需调整键宽与测试。
- `EmoteBridge` 只在客户端可选解析 Emotecraft 的动作对象、UUID 和时间，控制动作表情。Epic Fight 行走姿态下播放动作时使用玩家动画层，战斗姿态仍由 Epic 负责。`EmoteSignal` 仅在动作类型切换时发起请求，战斗中开始的手势不会在切回行走后补发。只有确认处于 Epic 战斗姿态时才提示切换。接口缺失或角色状态尚未就绪时跳过问候，不改变战斗状态。无外部动作模组时，战役人物自己的动作与表情仍然有效。
- `Courtesy` 的信号依次为抚胸礼、挥手、喝彩、号令或指向、掩面、扶额。`Journey.greet` 检查实际到场、警报、敌对状态、八格距离、双方视线及朝向。按距离及偏角只选一位可应答者。成功后冷却 55 刻，未找到人时为 9 刻。回话无奖励，也不改任务。旅伴、居民及随从通过 `Soldier.ACTION` 触发相应动作，`Motion.COMFORT` 与 `PONDER` 表现安慰和思索。
- 第 3 号消息 `Net.Reply` 沿用协议 11 的文本上限。字段依次为演员实体 ID（VarInt）、称谓和原话。称谓最多 96、原话最多 512 个 UTF‑16 代码单元，见 `CaptionLimits`。两端使用相同的 `writeUtf` 和 `readUtf` 上限，线上只发送实际 UTF‑8 字节和长度前缀。非撤回消息任一项超过上限或署名为空白时，服务端把完整署名和原话写入当前玩家的聊天记录，按安全长度分段。字幕不写入战役存档。
- 步行时，`FieldReply` 只响应当前 12 格内的演员。接收后按 `Civic.replyTicks` 计时，至少 76 刻，每个码点给 4 刻，另加 4 刻。口型同样按码点推进。普通姓名保持固定，放不下的称谓另起一行，超过整行时在原位分段显示。空称谓仅撤回相同演员、相同原话的字幕，不会再次发送超长原话。退出、人物离场、超出 12 格或换场时清理。
- 演员 ID 为 0 时，章节现场由 `ChapterCaption` 接收，战场口令由 `RelayCaption` 接收。`CaptionPages` 合并 3 刻内最多 3 人的应答，按实测字宽和准星下方的空位分页。更换字体或窗口尺寸时重新排版。新的独立对话取代上一组，退出现场时清除。
- 使用 JDK 17 运行 `python tools/reply_test.py`，从已有 Forge 开发类路径调用实际编解码，并用两套字宽模拟 320 × 240 及以上的字幕布局。离线构建可传入 `--client` 指定 `client-dev.jar`，用 `--libraries` 指定依赖目录。此检查不启动游戏。

### 出手、响应和结算

- `Net.Clash` 仅发客户端。三个字段依次为实体 ID（VarInt）、种类与剩余刻数（无符号字节）。`Fencing` 的 1 到 6 依次表示架开、还击命中、盾被压下、玩家护援、对方挡住、同袍救下玩家。无可靠接触就没有对应消息。常规 `Net.Field` 刷新不重置计时。切场、退出或到期清空。画面隐藏、打开菜单和离开战役维度时不绘制。
- `Fencing.Window` 每场一份。步战盾的有效抬起时间为第 2 至 10 刻，正面朝向余弦大于 0.48。还击对象绑定本场对手，时限 24 刻。真实攻击在 `LivingHurtEvent` 上追加伤害。一击最多加 4，目标、武器、面向、视线或姿态不符时不消耗机会。动作组件和原版负责攻击本身。
- `Bladeplay.Hand` 挂在当前士兵上。准备和恢复每刻推进，重新选择目标与导航通常每五刻错开执行。只有下劈和重砍能引发同伴援手。合格步卒在距来敌 2.7 格、距要保护的人 3.5 格以内。一次只选一人，等到原来接触前七刻开始还击，再在接触前一刻复核。只有造成实际伤害才可截断。AI 的 `rescues` 与玩家的 `covered` 分开。
- 正式战斗在 `LivingDamageEvent` 的护甲减伤后调用 `Battle.proficiency`。仅主角直接挥剑或斧、本人箭矢及确实消费蓄势的骑枪命中参战敌兵才可登记，火罐和投石排除。`Talents.Sortie.hit` 对同目标同刻去重。伤害至少 0.5 才得分，每个目标每类最多记两次。骑枪和 16 格以上的箭每次得 2 点，其余得 1 点。每类每场至多 6 点。达到计分上限后技能伤害加成仍有效。
- `Archery` 持有每位弓手的 `BowShot`、近身压力、收起的弓、射线和位移状态。松弦前检查分段弧线。箭上的阵营标签仅用于本维度的友军误伤保护。受击、失去目标和换令均可取消拉弓。换武器时保留原始 `ItemStack`，不改兵种。
- `Practice` 只构造临时兵员表。`PracticeGround.choose` 只读图集，`FieldGround` 另查实际地面与坐骑空间。演武没有 `Campaign.encounter`，不能索引 `parties[-1]`。临时场景用同一套穿戴、攻击和返程代码，结算先写演武结果，跳过 `finishBattle`。最后用本场选址清理临时物体。
- `Tourney` 由城镇编号与日历确定 18 日一轮、开放 3 日的赛期。参赛或观赛先调用 `begin`，`settle` 只接受本次返回的 `Bout` 对象一次。报名、轮次和下注记账，现场票据为临时引用。第二轮的 `round==1` 是骑战。
- 正式亲战在 `Battle.settle` 先调用 `Talents.settle`，再把 `FieldDeeds` 交给 `Campaign.finishBattle`。先核对本次遭遇，扣减兵力、保存当事主将、检查领主身份，随后分别更新军籍和旅伴记录。相同遭遇结算第二次无效。自动结算走原有重载，传入空战绩。战绩、伤亡和短评都由服务端生成。

## 遭遇、攻守与任务战

### 常规战场

- `Campaign.defence()` 返回现场解围的聚落号或 −1。村落也可出动真实驻军，只有城镇才部署城墙。`Career.reinforcement`、`Campaign.enemyWing`、`SiegeColumn.arrived` 共同区分在途和已参战的军团。查询敌军合计用 `Campaign.opposition()`。
- `Roster.field` 与 `MusterRoll.fieldLoss` 分别登记具名出战记录和同期同袍倒地掩码。战后传给 `Campaign.finishBattle` 的 `losses` 只含本队，`auxiliaryLosses` 是己方支援总损失。`WallReport` 的 `garrisonLost` 为守军分兵种损失，`invadersLost` 为守军以外的敌方损失，`reserveWingLost` 和 `invadingWingLost` 是各自总数中的副队份额，不能再相加。只有解围时驻军计入友方。城外会战也可传副队损失。
- 主动撤退仍扣损并结算遭遇，但不推进 `MusterRoll.battles`、攻守次数、点名触发或头两次同袍保护。正常败战仍计次。溃退与倒地分开统计。战绩页读取 `FieldRecord`，回放不能再次触发战后收益。
- 匪队的 `Party.denUntil` 用战役步数。按 `Raid.mode(c)` 区分普通野战、昼攻、夜袭和守营。19 时至次日 6 时前算夜间。守营要求 `raidWatch` 且未进聚落。只有实际扎营的匪队才按其营地部署。

### 城防

1. 由 `Dominion.siegeRequirement(c,site)` 检查敌对、保护期、现有围军和资格。自由身与义军要求声望至少 10、可战部下至少 5，其余军人要求军阶至少 3。易主后 `Site.protectedUntil` 保护 4 日，`assaultDelay` 不阻止本队已经进行中的围城收尾。 `followedCamp` 要求本队随军、军团正在当前聚落围攻，军团到聚落及本队到军团的距离均小于 1.5 个战略格。加入后沿用原军团的围城、援助和粮食时限，不重复通报新围城。
2. `domain.siegeTrain` 保存当前营地的器械与部署。撤营调用 `abandon` 清除攻击工程。驻地的工事储备独立按 48 个地点存位图。每批守备为 6 弹 4 罐。`stock(site,false)` 表示自动入库，不能记为玩家交货。`delivered` 必须是 `stores` 的子集，`spent` 清除两者及出击部署。自动结算使用 `assault()` 和 `defence(site)`。
3. 实地由 `Siege` 管理城门、撞车、`SiegeArtillery` 投石、`SiegeGallery` 木廊、`SiegeLadders` 双梯、`SiegeFires` 火场和 `SiegeStairs` 补防。玩家指向和 AI 选位均由现场检查。闭门作用域由 `GateShutters` 限定在相关城门。城外支援战也会临时关门，日常步行的封锁由 `Journey` 另行处理。离场与故障恢复时清理临时器械并还原门洞。
4. `GateControl` 只计算破门后内侧地面。攻方独占一刻加 1，争夺一刻减 1，守方独占一刻减 3，无人一刻减 2，累计 240 刻占领。报告中的 `broken`、`occupied`、`damage` 分别是破门、夺点和墙体损坏，不能互换。
5. 常规野战上限 300 秒，城战 540 秒。超时在最后一刻的击杀和夺点判定之后处理。守方本人存活、未越界、据点未失且尚有攻方时，以 `repulsed=true`、`won=false`、`withdrew=false` 报告守住本轮。兵力照实扣减，`MusterRoll.attendance` 计入实战，存活围军首领的 `readyAt` 推迟至 `time+6*PER_HOUR`。最后一刻已歼敌则为正常胜利。

### 现场任务与航海

- `FieldMission.begin(c,kind,branch,where)` 建立临时遭遇，保存 `type`、`action`、`site`、`slot`，递增 `serial`。类型 1–9 依次为 `TIMBER`、`RESCUE`、`BELL`、`LION`、`FORD`、`PINCER`、`WATER`、`GATEHOUSE`、`HUNT`。10–13 是 `REARGUARD`、`AMBUSH`、`ESCORT`、`NAVAL`。陆上伏击与护送是否创建人物场景，要核对 `action` 和 `chapter`，不能单凭类型推断。
- `FieldOperation` 负责选址、部署、交互与退场。章节逻辑使用 `ChapterScene` 的对应实现。`FieldMission.settle` 接收结果、目标进度、暴露状态、部队损失及同袍倒地掩码。结果 −2、−1、0、1、2 依次表示撤离、伤退、失败、部分完成、成功。必须校验当前任务与 `serial`，不得再调用普通战斗结算。
- `NAVAL` 由 `NavalOperation` 选择水域与船上位置。登船编制取 `naval.fleet.aboard(c)`，结算另传商船与落水记录。决出结果后先入账再播沉船余帧，余帧内退出不可重结。战前喊话若避免交战，只收走临时遭遇，保留真实船队、货物、托管与航程。

## 人物、军旅与议事

### 旅伴与战后记忆

`Tales.Link.aftermath` 为空表示尚无这段经历。`Tales.afterBattle` 每次只选一位正在同行、可以开口的朋友。已有未决事项时通常不再新建，同行的 0 号旅伴遇到本队伤员有例外。没有新的记录时，可提取已作答且尚未回应的一条旧事。`Aftermath.witness` 记录主角的实际动作。首次引语与之后两日内的临时印象分别保存，战斗序号可区分同一分钟里的两仗。

人物簿的 `talk` 参数沿用修订号和低四位答复。13 选择物资方案，14 选择另一做法，15 暂缓或重提。每次重验同行关系、所在场景、可用选项、物资和当前修订号。扣款和奖励只结算一次。初次作答时间和再次战斗的回话时间初始为 −1，战役起点的 0 是合法时刻。`Aftermath.journal` 按当前人物身份读取日期、战损、实际选择与已经听到的回话。新加的军籍字段和记忆编号在旧档中可缺省，保留原有委托和人物修订号。

### 士兵、章节与国战

- `Roster.Man.id` 在同一战役内单调分配。1–3 留给同袍，普通士兵从 4 开始。姓名和面孔由个人身份保留。列表顺序、兵种席位、实体号都不能代替它。0 表示缺失日期。驻地招募日与首次随军日分开。`Man.source` 保留存档来源键，显示用 `sourceLabel()`。
- `Roster.field` 提交出战者、倒下者与击倒数。结算时消费一次。倒下者按实际人员进入医帐、被俘或阵亡，未归属的自动战果不计个人击倒。守军使用单独的驻防记录。离队时保存最后已知配装，后续换发不改旧人。
- `TroopKit` 提供数值与装备。实体近战面板使用 `Soldier.armedAttack` 把物品攻击计入基础值。自动指挥和驻防的贡献另外计算。`ConversationActor` 的检查模型保留在客户端，不加入世界、不参与寻路或伤害。
- `Stories.key` 把旅伴映射到 0–7，将领与君主映射到 8–23。`StoryText` 收录基础文本，资格、答复、证物与结局在 `Stories`、`ChapterTasks`、`ChapterResults` 等处处理。`CheckManuscript` 通过签署选项按原稿回放。开发用的预置战役不随模组发布。
- `WarCouncil` 按日推进关系和占领记录，按周调用 `WarEconomy` 和 `WarPlans`。国家决策交由实际军团执行。`Compact`、`FrontEvents`、`TreatyBook` 和议会相关类处理不同的世界状态。军议页面只提交选项。新军令不可覆盖未完成任务的行动凭据。

### 议事分区和行动号

`Council.entries(c,section)` 列出分区当前可见的 `Entry`。取 `Council.page(c,entry.id())` 获取 `Sheet`、发言人和可选行动。分区号只负责导航。页面号由对应模块处理，同一页可以有多个入口。分区名从 `Council.TABS` 读取。

| 分区 | 数据来源 |
| --- | --- |
| 0 战线 | `FrontEvents` 100–199、`Compact.frontPage` 600–699 |
| 1 `POLICY` | `Statecraft` 200–219、`Decrees` 220–299、王印 748、围城交涉 820、和约 830–837 |
| 2 军旅 | `MusterRoll` 300–399、`Oarsman` 823 |
| 3 盟约 | `TreatyBook` 400–489、`Commons` 490–599 |
| 4 `KINSHIP` | 亲友 710–717、婚约 720、婚后安排 732、姻亲 735、家庭事件 740–745、心愿 750–757 |
| 5 `NEWS` | `compact.bulletins` 的 1000 以上只读页面 |
| 6 `HONOUR` | 声誉 700、事迹 701 |
| 7 `HOMES` | 家名与家世 730、住房 731、孩子与收养 733、往来 734、战后孩子问起 746、子女近况 747 与 749，以及分题 758–765 |

`CampaignScreen.familyPage(id)` 通过 `Council.personalSection(id)` 选分区。旧存档及网络页号不变，730 现归 7，732 仍归 4，王印 748 归 1。用 `FamilyPages.childRoot(id)` 查子女分题的根页，分题不再可见时回到对应近况页。

`FamilyPages.list(c,records,false)` 列出全部八人，已认识者在前，未相识者显示去处或已关闭的关系状态。阅读目录或详情不会产生相识记录。人物簿 `PeopleBook` 的亲友目录和人物详情、`ParleyBook` 的亲友入口调用 `CampaignScreen.familyAffairs(i)`。`0<=i<8` 定位到 `710+i`，包括未相识者，其他参数打开分区 4 的目录。`familyContacts()` 反向打开人物簿，有伴侣时定位本人，否则返回亲友目录。`KinBook` 的已相识人物卡按目标页号跳转。正页号调用 `familyPage`，负目标 `-20-parent` 取相反数跳回人物簿的家长页。`Household.known(i)` 只检查下标，判断实际相识须核对 `people[i].met`。

`Council.page(c,id)` 对 700–799 页统一检查 `c.residing()`、`c.naval.sailing()`。休整或航行期间仍可翻阅，`Council.readOnly` 保留原按钮、提示与凭据，给选项加不可用原因。客户端读取签单要走这个入口。`FamilyPages.page` 是生成正文的内部接口。服务端另由 `Campaign.command` 和 `Council.choose` 校验，不能用旧快照绕过。停泊与航行、拥有住所与正在休整要分别判断。

`Council.choose` 拒绝页号超出 100–899、任务激活、情境不符、凭据过期或不可选的请求。领主交涉使用 800–815。已有遭遇时只接阵前交涉 821 或守城交涉 822，本队围城时只接 820。以下为模拟端在可用快照上提交一项操作的例子。线上把最后一行换成 `Net.send("council",id,choice.packet())`。

```java
int id = FamilyPages.HOUSE;
Council.Sheet sheet = Council.page(c, id);
if (sheet == null) return;
var choice = java.util.Arrays.stream(sheet.options())
    .filter(o -> (o.packet() & 31) == 19 && o.available())
    .findFirst().orElse(null);
if (choice != null) c.command("council", id, choice.packet());
```

### 住宅、婚姻与子女

下表的动作仅指 `packet() & 31`，包括有效动作号 **0**。仍须提交整份凭据。家庭状态保存于 `h = c.household`，八人的记录是 `h.people[i]`，子女记录是 `h.growth.children[n]`。人物簿 `KinBook` 提供链接，最终签单走议事簿。确认页使用 `FamilyPages.review`，翻到末页才可发送。收到新快照后重新取页，过期、不可用或已消失的选项不能沿用。

| 页号 | 动作与状态 |
| --- | --- |
| 710–717 | `Courtship` 按人处理结识 1、走访 2、通信 3、只做朋友 13 或同意后改为朋友 23、说明心意 14。相识资格 `Household.metGate` 可由声望达到 20、在对方当前国家服役且军阶至少 3，或完成家长第一章且未失败取得。达成两件差事不是说明心意的前提。情分达到 13 仍需核对本人意愿、已有关系、未决事项及拒绝记录。对方同意后按家长答复和现场条件开放 0 或 22 两种定亲方式 |
| 720 | 仅订婚时出现。1–4 可选父母情况，5–8、14 处理场地和受阻改期，15–18 处理日期，9–11 选席，12 签署并付宴费，20 直接签署不办宴，13 退婚。签署成功后 720 从目录消失，婚后安排通过 732 另选 |
| 730 | 家名和家世。1–6 取 `Household.HOUSES[action-1]`，首次免费，可再花 120 银改一次。已使用的家名不列入选项 |
| 731 | 18 在家休整 28 日。`HomeStay` 预留军饷并限制补买粮食的总支出，按日实扣。19 在安全可通行的城镇付 180 银购房，写入 `deed=true`、`house=c.here`、`estateLevel=1`。20 换到其他合格城镇付 90 银，仅限原有一级私宅。21 为无配偶时在住宅所在地询问收养 |
| 732 | 1 同行、2 照应封地、3 本行、14 邀请同住。12 主动讨论孩子，13 暂不讨论。15 主动分居，分居后可选 4 复合或 5 和离。6 邀请议政。被扣留时改列 10 赎回和 11 换俘。可见选项以 `FamilyPages.life` 当次返回为准 |
| 733 | 1 生养，预期 84 日。2、16、17 分别收养 6、10、14 岁的孩子，预期 14 日。3 暂缓，18 停止讨论。夫妻共同决定要求相处至少 12、在安全聚落会面且无冲突事务，生养还要求配偶未满 45 岁。独自收养只能选择收养或暂缓 |
| 747、749 | 两个子女槽位 0、1 的近况。按 `FamilyPages.childRoot` 和 `childTabs` 取根页与可见分题。9、14、16 岁分别开放求学 `758+n`、旅行 `760+n`、立业 `762+n`。分题开放后仍按 `FamilyGrowth.activity` 检查经历和时机，成年立业无需先走完其他分题 |
| 758、759 | 9–11 付 60 银选择学习方向，22–29 对应 `action-22` 号在队且能授课的旅伴。没有按年龄自动填入的课程 |
| 760、761 | 有所长且未安排工作时，15–17 记录远行方式，30 留在当地。出发后第 28 日来信，最早第 29 日返回 |
| 762、763 | 18 支付 120 银次日开工，19 自筹 28 日后开工，两者沿用已学方向。20 延后一年一次。22–24 另选职业，56 日后开工。开工后 21 探望，25 委任、26 解除、27 在当前聚落独立落脚。27 与近况页的留宅动作同号，按页区分 |
| 748 | 在位时委托掌印。槽位 `n` 的动作从 `1+3*n` 起，依次为授印、旁听一年、暂缓 28 日。7 收回。首次授印与再次授印的政务数值不同 |
| 764、765 | `764+n` 为当面闲谈。子女须年满 9 岁，`ChildResidence.present` 核对实际住处或随行、玩家所在聚落、委任是否有效及战时状态。游学未归、随被扣留的家长生活、玩家出海或出征时均不可用。客户端按 `FamilyTalk.count(c,id)` 显示 0、3 或 4 个问题 |

#### 定亲、改期和签署

- 亲友页 `710+i` 的 0（`WeddingPlans.FLEXIBLE`）和 22（`Courtship.ENGAGE`）均要求本人同意、情分至少 16、已处理家长答复且能当面在安全聚落商定。答复为 `PRIVATE` 或 `NO_REPLY` 且已由本人决定时，另要求有可用住宅、封地或至少 240 银。只判断动作号是否大于 0 会漏掉未定期的有效签单。两种操作都把当前聚落记为 `wedding`，把当地阵营记为 `realm`。0 写入 `plans.openDate=true`、`due=0`，22 定在 14 天后。应结合 `h.openDate()` 和当前婚约判断，`h.weddingDay()==0` 也可能表示没有婚约。
- 720 的 15 撤销日期，保留婚约和已选席面。16、17、18 分别从签单当天算起 3、14、28 天，跳过与现有日期相同的选项。`WeddingPlans.choices` 在宾客已动身或场地正常但约定日已过时锁定这些日期操作。未定期时 `FamilyLife.calendar` 不计误期，也不发放婚宴通行权。
- 720 的 5 选对方常住地，6 选当前自有安全封地或 `domain.home(c)`，7 选聚落 0，14 选 `TownHouse.open` 的住所。重复地点合并，改址清空原邀请。已定期时新日期至少距今天 3 天，未定期时仍待定。场地受阻时另查 8，可用时沿用原址改到 14 天后。失守、封锁或通行中断期间暂停计误期，恢复后至少留 3 天。伤势覆盖原婚期时顺延到伤愈后一天。
- 9、10、11 分别预选 60、240、720 银席面，不扣银。11 要求声望至少 40。答复为 `PRIVATE` 或玩家已称王但没有领地时只提供 60 银席面。12 才按预选成本签署，须已到约定日、双方到场、无伤且付得起宴费。20 调用 `FamilyLife.marry(c,h,0)`，允许未定期或提前签署，要求婚约地点可用、双方在那里会面、无伤且宾客尚未动身。另选地点不会立即把对方移过去，仍要核对 `h.place(c,h.partner())` 和 `h.present`。父母情况可留空。20 清空宴席与宾客记录，不生成宴会奖励或 3D 婚宴。
- 两种签署都只在 `BLESSING` 时结算 240 银嫁妆。宴费资格按结算前的银币判断。已定期且迟到签署时相处减 2。超过婚期 7 天仍未签，第一次情分减 4 并从处理当天再约 14 天，第二次解除婚约。主动退婚可从 720 的 13 或亲友页的 29 进入。

#### 婚宴到场与通行

- `WeddingPlans.canHost` 重新检查婚约、日期、席面、银币、声望及场地。`FamilyLife.invite` 仅在 720 银席面符合条件且 `c.day()>=h.due-3` 时生成领主邀请。`FamilyLife.guests` 按领主编号选前 6 名合格者，要求交情至少 6、`!c.compact.absent(c,hero)`、军团仍有兵、没有扎营、与场地阵营非敌对且不属 `AMBER`。`guestMask` 按领主编号记位，`travelFlags` 按受邀者阵营记位。`WeddingPlans.guestsAway` 成立时禁止换席、改址、排期、取消日期及改为不办宴签署。
- `WeddingPlans.rememberInvitation` 在首次有实际来宾时保存原定婚日 `plans.invitationDay`。`Household.invitation(c,side)` 仅在 `due-3` 至 `due+4`（含两端）、720 银宴席、有受邀领主、阵营位命中且仍订婚或已婚时成立。签署前另须可办宴，非零 `invitationDay` 必须等于当前 `due`。改期可以重排座位，不能连续取得新的婚前通行期。举办地失守或受封锁时请查 `FamilyLife.disrupted`，婚宴邀请不能代替 `directPass`。
- `Household.ceremony(c,site)` 在场地安全且阵营未变、本人未被扣留或分居时，允许到期且能办宴的婚约进入实景。签署后只保留付费宴席当天，另要求 `plan==WORK` 且 `homecoming<0`。`seating(c)` 在签署前取邀请和当前资格的交集，之后取 `visitors`，到场前复查军团、缺席、扎营及敌对。`weddingGuest(c,i)` 另查亲友，签署前按相识、友情、常住地安全等条件筛选，私下婚约不请亲友，付费签署后读 `partyMask`。亲友名单不授予领主通行权。

#### 婚后状态、跳转和休整

- 成婚后 `plan=WORK`、`plans.residencePending=true`，不会自动入住玩家的房屋。732 的 14 要求可用住宅和当面邀请，成功后 `plans.domestic=true`。更改安排后 14 天可再议。临产或孩子抵达前的短住使用 `plans.shelter`，保留长期安排。
- 732 的 15 要求配偶可在安全聚落会面、`h.expect==0` 且能处理当日家庭大事。成功后 `plans.trial=true`、`apartUntil` 至少为当天加 7，停止随行、封地管理和同住。到期不会自动作决定。4 和 5 仍须当面确认。4 清除分居状态，相处至少恢复至 8，居所待选。5 把原关系置为 `FORMER`，再谈婚事需等 112 天。其他事件引起的分居沿用各自等待期。
- 731 的配偶快捷入口在已婚且标题行放得下时定位 732。`CouncilBook.discussionStarted` 在 732 的 12 开始讨论、或 731 的 21 成功询问收养后，定位分区 7 的 733。732 的 14 可通过 `TownHouse.response` 回看当次搬家前的当面回应。普通亲友实体右击返回人物簿 `710+i`，私宅同住配偶返回 732，婚宴中的当事人按签署前后返回 720 或 732。
- 731 的 18 由 `HomeStay.blocked` 验证驻足、居所、和平、行程、军令、期限、军饷与口粮。已定期且未因场地暂停、28 天内到期的婚约会阻止休整。未定期婚约本身不阻止。休整开始时记录 `household.version`、子女事件和通知位。按小时复查，家庭新增通知位为 64。`FamilyPages.urgentPartner` 区分临近婚期、被扣留、婚后事件、围城来信、议政和可复命事项。其他家庭版本变化或监护人待重定也可结束休整。只暂停并提示，不替玩家提交选择。

#### 子女与实景

- `FamilyTalk.ask(c,id,q)` 中 `q=0` 为招呼，1–3 读取所忙的事、住处和打算。这些读取与关闭页面都不发指令、不写档。`q=4`（`PRIVATE`）对应“有心事吗”，仅在 12–15 岁、未作答且未避难时可能出现。有入户年龄记录的收养子女须已到家满 28 天。槽位 0 随编号 0 或 5 的家长生活时，还须有求学记录。另居和槽位 1 使用子女本人分支。
- 闲谈使用当日快照。求学分支按 `studied` 区分签单当天、次日和日后。随行住处回答按 `h.move>c.day()+10` 识别刚出发。游学未归时不开放闲谈，委任失效时不以原岗位安排会面。相关分支不另存对话进度。
- 问题编号仅用于本地浏览。第四问返回带 12、13、14 号选项的当次签单，确认后才通过 `council` 发送该闲谈页号和完整的 `option.packet()`。近况页 747、749 不受理这些决定。换日、换人、搬家或已作答后重新取页，勿重用旧签单。
- 独自收养由 `SingleAdoption` 管理。`plans.seeking` 只表示询问。选定后保存 `soloAt` 和 `soloAge`。到期检查 `TownHouse.open`，住所不可用则延期。接收时写 `mother[n]=-1`、收养位和原名。人数最多两名。按年龄排序仅用于展示，不能重排子女槽位或凭年龄推测是否收养。
- `ChildNotes.review` 在确认 733 的 2、16、17 时按 `FamilyPlanning.candidate` 的收养姓名编号和所选年龄给出访谈记录，`prior` 在抵达后按 `given` 与 `adoptedAt` 复现。偏好只影响闲谈、求学时的提示和答复，不预选课程、提供折扣或限定职业。候选编号由战役种子、亲属编号与年龄档确定。第二次收养时跳过第一人已占用的编号。跨日、改期或读档不重抽。旧档缺少入户年龄时不伪造访谈记录。`ChildNotes` 没有独立存档表。
- `Household.address(c,site)` 只在当地有可用私宅时返回 `Realm.Home`，门坐标相对城心，`floor` 为脚下站位高度。`Doorstep` 在已有房屋设置临时门牌与交互目标，右击返回 731。私宅只占用已有房屋，不改变地图地形。同住配偶按 `sharing` 就位，返回 732。
- `KinPortrait.where(c,n,site)` 对未满 9 岁、被扣留、出游或当前场景不允许的子女返回 `ABSENT`。其他按真实安排返回 `FOLLOWING`、`HOUSE` 或 `MARKET`。`HouseholdVisitors` 每名子女只保留一个演员，无法安全布置门牌时回退街头。随行不占战斗兵额。右击本人进入 747 或 749。
- `Soldier.FACE` 低 6 位保留面孔号，位 6–7 存子女槽位加 1，0 表示无。位 8–10 存少年外形权重的分子，除以 7 还原。读取用 `face()`、`youngId()` 和 `kinYouth()`。不要直接把带标记的值当作面孔号。

## 年表与持久化

### 历史数据

`Campaign.chronicle` 的个人经历与里程碑共用 40 条容量。键 0 为普通记录，1–19 为生涯事件，21–31 为军中书信，32–39 为八位旅伴的结局。正键只保护首次出现的记录。条目保存事件当日数值，领属为 `CROWN` 时另存 `polity`。读取历史国号使用 `Entry.country()`，避免后来的继位或改名修改旧记录。

只在服务端追加年表。普通记录用 `add`，选择用 `choice`，当事人回话用 `reply`，结算用 `result`。`Entry.answerRole` 的 0–3 对应 `ORIGINAL`、`CHOICE`、`WITNESS`、`RESULT`。缺少类型的旧条目按原文中性展示，不从标点推测发言人。非零类型要求 `answer` 非空。

### 战役账本

`CampaignData` 使用主世界 SavedData，路径为 `data/blockcrown_<玩家 UUID>.dat`。当前文件为压缩 NBT，外层写原版 `DataVersion`，内层 `data.version=8`、`data.state` 为 `Net.JSON` 生成的 UTF-8 JSON 字节数组。读取兼容旧字符串。直接调用 `CampaignData.load` 时传内层 `data`。不要把网络快照或玩家返程数据写到这个文件。

读取顺序见 [CampaignData.java](src/main/java/cn/blockcrown/CampaignData.java) 和 [LedgerFields.java](src/main/java/cn/blockcrown/LedgerFields.java)。下表列出各版本的关键差异。每个版本都要通过 `CampaignData.validate` 的尺寸、范围、对象引用和各系统 `valid` 检查。

| 格式 | 读取与迁移 |
| --- | --- |
| 1 | `Campaign.migrate` 从 8 聚落旧地图恢复战役 |
| 2 | `Frontier.expand` 将 24 聚落扩展至 48。旧玩家王国 4 映射到 8，持有人 8 映射到 16。旧路径按行宽 384 反解目的地后重新寻路 |
| 1–3 | 若 `storyVersion==0`，通过基础校验后调用 `MusterRoll.migrate`，再次验证 |
| 4 起 | 要求军旅、世界、人物、战线、任务、行囊、队伍与路径等主表完整且 `storyVersion==1` |
| 5 起 | 增加 `honour`、`household`、`relations`、`naval`、`enterprise`、`governor`、`smithy`、`spoils`、`talents`、`tourney`、`lineup`、`fieldRecord`，另要求 `company.parole` 和 `domain.siegeTrain` |
| 6 起 | 反序列化前执行 `LedgerFields.verify`，检查字段类型、固定长度数组和嵌套记录。恢复人物去向前需通过 `Tales.validSeats` |
| 7 起 | 检查 `career.roadCall`、`passedOrder`、同行交谈记录、`roll.colours` 和 `relations.field.familiar` |
| 8 | 要求 `household.growth` 和 `household.table`、结局中的子女与印信记录、借款结清日、作坊最近生产状态及海上喊话记忆相关数组。此前部分字段只在已存在时检查 |

迁移时区分字段缺省和显式值。

- 低于 5 的旧档由 `Honour.inherit` 恢复既有经历。缺少整个 `household` 时，`restoreFirstMeetings` 根据已完成且生效的历史决定恢复初次见面的限制。没有见过的人不补署名回复，不补发往事或惩罚。已有家庭表不重放。
- 低于 8 的旧档在缺少收养姓名时由 `restoreChildren` 补齐。格式 8 的 `household.deed`、`household.plans`、`household.account`、`audience.bonds[].recallAid` 和 `chronicle.pages[].answerRole` 仍允许缺省，存在时核对结构和类型。
- `household.plans.openDate` 和 `household.plans.trial` 为格式 8 内的可选布尔值，缺省均为 false，旧档的既定婚期、预选席面与既有分居期限继续生效。订婚时 `openDate` 与 `due==0` 必须一致。未定期不能带 `ceremonyShifted`、`guestMask` 或 `travelFlags`。主动分居状态只适用于已婚且正在分居的角色。`trial=true` 时 `apartUntil==separated+7`。
- `household.plans.invitationDay` 为可选整数，缺省 0，兼容已有邀请。非零时必须仍订婚，且值在 `pledged` 与当前日加 3 之间。取消日期不会抹掉原邀请日，婚姻成立或关系解除时清零。`openDate`、`trial` 和 `invitationDay` 均参与 `FamilyPlanning.version` 的签单计算，不需要新增网络命令。
- 仅当所有队伍均缺少 `deserters` 时，`LedgerFields.restoreLegacyWarbands` 才按旧名、类型和阵营恢复逃兵标记。已有任何一行携带该布尔字段，其他缺省行都按 false 处理。新档重命名不能改变招降资格。
- 其他恢复入口包括 `MusterRoll.restoreService`、`Roster.upgradeLegacy`、`company.parole.restore`、`compact.decrees.resumeSuccession`、`stories.restoreDepartures` 和 `Chronicle.resume`。尚未形成世界结局时再运行 `stories.restoreCopies`。不合法的自定义脸回落到 0。
- 读入后强制暂停。`Campaign.stay`、`Campaign.stayEnd` 是临时快进状态，不入档。`household.stay` 是已在家共同生活的小时计数，需保留。`household.account` 是独立的休整收支明细。协议 12 的 `View.stayEnd` 不会让重载的旧战役自动快进。

`CampaignData.get` 先查询已载入账本。返回 null 表示读取失败，调用方应停止开图。只有确认 `.dat` 与 `.dat.bak` 均不存在时才允许新建。版本超界、JSON 残缺或结构不合法均拒绝载入，不自动用备份覆盖原件。写入先在同目录完成临时 NBT，保存现有文件为 `.dat.bak`，再优先使用原子更名替换。失败时保留脏标记以便下次重试。

### 实景进出与断线

`CampaignServer` 按 UUID 管理 `VIEWERS`、`FIELDS`、`RETURNING` 和 `PAGES`。进场前要求玩家本人的物品栏菜单、鼠标未持物、无待恢复备份。战役时钟先暂停。`Battle.deploy` 将主世界的背包、选中槽位、位置、朝向、模式、生命、吸收、状态效果、饥饿、空气、冰冻和经验写入玩家自身的 `blockcrown.field.v1`，与战役账本分开保存。

正常结束先结算，再清理临时实体。`Battle.restore` 验证返程记录、还原临时城防、送回主世界并恢复玩家，成功后才删除备份。`RETURNING` 初始化为 12 刻，归零后再开图，期间屏蔽重复指令。断线只清理现场，不移动正在退出的玩家。登录时检测返程备份，必要时按地图键重试。未结算遭遇在下次开图后继续处理。

模拟回归参见 `CourtshipChecks`、`WeddingPlanChecks`、`FamilyPlanningChecks`、`FamilyFreedomChecks`、`FamilyTalkChecks`、`ChildResidenceChecks` 和 `HomeStayChecks`。实景只在独立测试世界验证。账本校验由 `SurveyLedger` 调用 `LegacyFamilyChecks` 覆盖旧档。`SurveyTies` 通过人物簿和议事簿操作定期、取消日期、不办宴签署、主动分居及复合。家宅、单独收养、门牌和子女实体分别由 `SurveyHomestead`、`SurveySingle`、`SurveyDoorstep` 与 `SurveyResidents` 检查。各分支的在场与存读反例见 [家族对白触发](design/验证/家族对白触发.md)。其他开发验收见 [TESTING.md](TESTING.md)。

# 海战弹道与护航核验

阶段为 game36，核验日期为 2026-12-28。弩箭与商船的两条实机路线均由同一份出港记录开始。实机只在一次性开发世界中操作，战斗登记和存档由服务端读回。

## 复跑

从项目根目录、使用 JDK 17 与 Python 3.10 或更新版本执行下列命令。首条只测射击与掩护，第二条再重复多航次账目存读。第二条需传入本地项目实际使用的 Gson 2.10.1 文件路径。

```powershell
python -X utf8 "design/验证/海战弹道/replay.py"
python -X utf8 "design/验证/海战弹道/replay.py" --gson $gson
```

[回放程序](replay.py)编译当前模拟源码，在临时目录另编旧版 `NavalDuel.resolve` 和 `NavalScreen.contact`。两套规则各跑一个独立 JVM。临时目录位于 `.localbuild`，程序结束即清理。原工作区、个人存档和启动器均不参与。每次都会打印主源码摘要，新版本调整经济或 AI 后，应以本次的同版本两组差别为准。

| 参与对照的文件 | 被测版 SHA256，UTF-8，换行 LF |
| --- | --- |
| [NavalDuel.java](../../../src/main/java/cn/blockcrown/sim/NavalDuel.java) | c268a0097032e7d89ae966ce5961f6304a574ebd49fd3f15cc9e8351903cc083 |
| [NavalScreen.java](../../../src/main/java/cn/blockcrown/sim/NavalScreen.java) | 8adf7833dd5eb352ab798cfe89a5e52b5a42e2e7dcc83ea32b2e8c31e1c43826 |

## 敌弩被谁挡住

旧规则在飞行进度超过 30% 后检查平面矩形。即使弩箭在收帆的甲板上空数格，也会让下方的船和水手代受伤。修正后，阻拦者与友军射界共用船体、桅杆和帆布的三维扫掠。按实际最早的相交点确定船只，击中高处帆桅不会再把伤害投到甲板上的人。商船与战船的受损量由真实中箭者决定。

[样本驱动](SightStats.java)按独立坐标变换检查每一次改换目标的命中位置。旧版用该刻弹道位置，新版用命中时刻在该段中的确切位置。判定以游戏的船体包围盒和帆桅包围盒为准，没有逐三角形复刻动帆网格。新旧两次样本的航向和开火规则相同，船体受损后局势会自然分歧。

- 每组 512 次，共八组，每版本 4,096 场。每场到首次接舷、舰弩战结束或 950 个物理刻为止。接舷不自动算赢。到上限时仍在航行的记为未决。
- `wind` 组有一艘商船、无翼艇。64 个战斗种子逐个测试 8 个风向，奇偶种子分别驾驶重、轻船，风力随风向和种子轮换。
- `wing` 组轮换种子 143748 的三种真实出航配置。单翼和双翼护送商船、双翼追击 2 号海寇。每组有 344 艘商船。双翼护送的起始试验金为 520 银，巡缉使用 [NavalDeckChecks.patrol](../../../src/test/java/cn/blockcrown/sim/NavalDeckChecks.java) 的整队准备。该组同一路径会重复，不能当作 512 个独立随机世界。
- 编号 0 为收帆自动弩，1 为按目标中心角稳定手瞄，2 为先机动再开火，3 为旗舰全程不开火且持续变向。翼艇仍能按真实命令开火。固定输入的碰撞验证不代表普通玩家胜率。

| 观测 | 旧规则 | 修正后 |
| --- | ---: | ---: |
| 物理刻 | 1,434,196 | 1,449,973 |
| 海寇发射数 | 12,429 | 12,566 |
| 改命中另一艘船 | 853 | 128 |
| 其中命中点不在受损船的船体或帆桅上 | 809 | 0 |
| 舰弩取胜 | 2,830 | 2,922 |
| 接舷 | 1,060 | 1,014 |
| 失船 | 183 | 137 |
| 未决 | 23 | 23 |
| 商船存活 | 3,311 / 3,424 | 3,296 / 3,424 |

`wind0` 的 512 场中，舰弩取胜从 402 增至 472，接舷从 101 降至 38，失船从 9 降至 2。两版商船均全部存活，但剩余耐久平均从 63.27 降至 53.09。平均值不能保证每单满酬。商船耐久至少 34 才能拿满约定酬金。低于 34 时仍可在交付前按原规则补修。压低帆面让主船更安全，代价是对背后商船的遮挡变小。

原始数据中的 `t` 是本组舰船物理刻总数，`hits` 依次为旗舰、商船、翼艇命中次数。`inter` 为命中非原目标，`high` 为其中实触帆桅，`false` 为其中未触船体或帆桅。`hp/cargo/foe` 是各船剩余耐久之和。`sec` 是整组墙钟秒数，受场景并发和 JVM 预热影响。一次单核样本汇总为 2.44 秒和 2.78 秒，另一次在实机并行下为 10.84 秒和 12.64 秒。两次的所有战果及命中计数均一致。这里只测模拟层，不测客户端帧率、绘制或网络。

```text
before
wind0 n512 t166038 shot1509 hits1365/101/0 inter292 high0 false292 won402 boarded101 dead9 unresolved0 hold512/512 hp30635 cargo32392 foe2324 sec0.29
wing0 n512 t99864 shot880 hits512/0/208 inter0 high0 false0 won512 boarded0 dead0 unresolved0 hold344/344 hp39920 cargo23392 foe0 sec0.26
wind1 n512 t97743 shot833 hits666/18/0 inter100 high0 false100 won507 boarded5 dead0 unresolved0 hold512/512 hp45352 cargo34384 foe90 sec0.15
wing1 n512 t68608 shot512 hits472/0/0 inter0 high0 false0 won512 boarded0 dead0 unresolved0 hold344/344 hp40760 cargo23392 foe0 sec0.15
wind2 n512 t192085 shot1644 hits1143/373/0 inter176 high16 false160 won220 boarded290 dead2 unresolved0 hold492/512 hp35671 cargo26899 foe13759 sec0.26
wing2 n512 t124250 shot1083 hits453/0/387 inter16 high15 false1 won390 boarded122 dead0 unresolved0 hold344/344 hp41099 cargo23392 foe6828 sec0.25
wind3 n512 t361379 shot3078 hits2201/760/0 inter232 high11 false221 won0 boarded386 dead106 unresolved20 hold419/512 hp18029 cargo19697 foe48384 sec0.44
wing3 n512 t324229 shot2890 hits1574/13/1088 inter37 high2 false35 won287 boarded156 dead66 unresolved3 hold344/344 hp21885 cargo23145 foe5799 sec0.64
after
wind0 n512 t170187 shot1586 hits1118/318/0 inter17 high17 false0 won472 boarded38 dead2 unresolved0 hold512/512 hp36203 cargo27184 foe540 sec0.29
wing0 n512 t99864 shot880 hits512/0/208 inter0 high0 false0 won512 boarded0 dead0 unresolved0 hold344/344 hp39920 cargo23392 foe0 sec0.26
wind1 n512 t97562 shot843 hits572/112/0 inter6 high6 false0 won512 boarded0 dead0 unresolved0 hold512/512 hp47626 cargo32128 foe0 sec0.18
wing1 n512 t68608 shot512 hits472/0/0 inter0 high0 false0 won512 boarded0 dead0 unresolved0 hold344/344 hp40760 cargo23392 foe0 sec0.18
wind2 n512 t194007 shot1677 hits1025/507/0 inter42 high42 false0 won237 boarded273 dead2 unresolved0 hold491/512 hp38391 cargo23911 foe13000 sec0.34
wing2 n512 t124250 shot1083 hits453/0/387 inter16 high16 false0 won390 boarded122 dead0 unresolved0 hold344/344 hp41099 cargo23392 foe6828 sec0.29
wind3 n512 t370801 shot3092 hits1965/1016/0 inter38 high38 false0 won0 boarded424 dead68 unresolved20 hold405/512 hp22509 cargo14453 foe48384 sec0.53
wing3 n512 t324694 shot2893 hits1592/17/1065 inter9 high9 false0 won287 boarded157 dead65 unresolved3 hold344/344 hp21553 cargo23069 foe5749 sec0.71
```

## 同一场护航的两次实机

对应 `v36-pair73.log` 的 A 路快照 `2a2f5b7ff779a9a3bbffc5d468820c1c694125000013e3d15c927cc726a30061`，基础资源包，堆 1664 MiB。运行目录 `.localbuild/multiclient36/run-1228-124054-r1jbtey7/A/` 中的 `console.log` 和 `.localbuild/playtest/screenshots` 提供开发机核查。运行目录为临时资料，重新测试请用同名 Survey 模式。下述相同文件名仅指此快照，时间为 UTC。

[SurveyVolley](../../../tools/smoke/cn/blockcrown/SurveyVolley.java) 仅把新测试角色放在港 30，沿用 143748 的起始 200 银、3 名队员，先实际买船，再接 35 号港委托。服务端保存首次遭遇，两个分支按真实前进、后退、转向、瞄准、射击和退场键驱动，旁观相机只在摄影期作用于客户端。

| 镜头 | 时间 | 实机结果 | PNG SHA256 前 12 位 |
| --- | --- | --- | --- |
| v3-volley-over.png | 04:41:43 | 第 177 刻，弩箭从收帆旗舰上方 5.46 格飞过，旗舰仍为 80 | F248ECDC81D4 |
| v3-volley-passed.png | 04:41:44 | 第 192 刻命中原定商船，68 → 49 | 13836F2E4642 |
| v3-volley-wide.png | 04:41:45 | 偏离 16°，第 238 刻落水，敌船仍为 84 | 14CF482A7EE1 |
| v3-volley-aim.png | 04:41:47 | 重新手瞄敌舰船腹 | 78D41C10A7C2 |
| v3-volley-hit.png | 04:41:50 | 第 294 刻命中，敌船 84 → 55 | 18D6984F2F7E |
| v3-volley-oncoming.png | 04:42:02 | 重载同一遭遇，张帆右转，进入敌弩与商船之间 | FC6A99137A4A |
| v3-volley-rig.png | 04:42:02 | 第 181 刻弩箭命中高 4.89 格的帆桅，旗舰 80 → 64，商船仍为 68 | DB7C49E8E46B |
| v3-beacon-wake.png | 04:43:07 | 夜海追援，两侧尾流均有亮带和少量断口 | 4F0131D55718 |
| v3-deckfire-wake.png | 04:45:18 | 白昼旗舰和两翼，左右尾流亮度一致 | 3FFBCBA8E7D9 |

同批 `toll` 先交 24 银，复见带有历史的 1 号海寇，保留未参战退回、重载及再次迎战验证。第 7、67、127 刻看到对方耐久 84、55、26，手瞄三发击沉。缴获 28 银已含追回的 20 银。另有 `restitution` 用真实甲板战检验 4 份货物的追缴、归还与拖船改装。以下为按事件截取的实机日志。

```text
[SURVEY] VOLLEY_EVENT round=0 t=108 shot=1->0 result=HIT vessel=0 y=0.16999999999999993 hp=80/68/84 rig=false
[SURVEY] VOLLEY_CLEAR t=177 y=5.460384615384614 own=80 trim=0.0
[SURVEY] VOLLEY_EVENT round=0 t=192 shot=1->2 result=HIT vessel=2 y=0.16999999999999993 hp=80/49/84 rig=false
[SURVEY] VOLLEY_EVENT round=0 t=238 shot=0->1 result=MISS vessel=1 y=0.0 hp=80/49/84 rig=false
[SURVEY] VOLLEY_EVENT round=0 t=257 shot=1->0 result=HIT vessel=0 y=0.16999999999999993 hp=64/49/84 rig=false
[SURVEY] VOLLEY_EVENT round=0 t=294 shot=0->1 result=HIT vessel=1 y=0.5406710035251157 hp=64/49/55 rig=false
[SURVEY] VOLLEY_EVENT round=1 t=108 shot=1->0 result=HIT vessel=0 y=0.16999999999999993 hp=80/68/84 rig=false
[SURVEY] VOLLEY_EVENT round=1 t=181 shot=1->2 result=HIT vessel=0 y=4.890833333333333 hp=64/68/84 rig=true
[SURVEY] VOLLEY_OK ticks=655 pass=177 tender=192 rig=181 manualMiss=238 manualHit=294 shots=2 cargo=68 hp=64 saves=3 actors=0 errors=0
[SURVEY] TOLL_AIM tick=7 enemy=84 bearing=0 range=48
[SURVEY] TOLL_AIM tick=67 enemy=55 bearing=-2 range=41
[SURVEY] TOLL_AIM tick=127 enemy=26 bearing=-10 range=31
[SURVEY] TOLL_OK ticks=461 helm=143 keypresses=3 voice=70 paid=24 prize=28 recovered=20 gold=140 saves=4 skipped=true cleared=true errors=0
[SURVEY] BEACON_OK ticks=740 helm=254 keypresses=5 trader=20 hp=96 port=35 wake=141 owner=70 struck=70 bypass=lost4 saved=4 wins=1 detour=2h sold=2 loaded=true errors=0
[SURVEY] RESTITUTION_OK fixture=port30 crew=6 originalLoss=249 owner=10 returned=4 swings=11 hooks=1 care=1 trust=1 cutter=68 reloaded=true replay=true actors=0 errors=0
[SURVEY] GRAPPLE_OK ticks=906 warning=582 slip=624 counter=634 swim=15 rescue=60 drown=3.0 hull=48 save=true clean=true errors=0
[SURVEY] DECK_FIRE_OK ticks=542 helm=148 board=240 shots=27 byWing=8,8 pirates=11 aboard=13 return=6 across=1 contacts=22 hits=11 onWing=4 fromNewPost=3 loaded=true cleared=true errors=0
[SURVEY] HAIL_OK loads=6 price=24 payout=29 gold=141 passes=1 delivered=1 tactical=0 victories=0 defeats=0 errors=0
[SURVEY] BRAND_OK ticks=323 arm=19 enemyBurn=43 warning=87 caught=104 reef=152 cost=1 loaded=true cleanup=true errors=0
```

## 多航次账目

[RunFleets](RunFleets.java) 的可选重放取 143742 至 143763 共 22 个种子。每个种子从港 30 安排 6500 银、40 份面包，用征兵命令增员。按种子准备不同的船型、翼艇数量、护舷和舰弩，最多 25 航次。测试随机源与战役分离，每一条获准海务指令均立即重发旧票，核验银币和船务状态不再次变化。

下列 `worldTicks` 只计驱动器调用的战役 tick，`duelTicks` 是亲战控制器的物理刻，`reversals` 指主动转向，`withdrawals` 指战前退出。`orders` 包括购船、换装、启航及其他获准的海务指令。为检查接舷后的账目，测试驱动仅在已接舷后模拟敌人清零，没有模拟甲板武器伤亡。战士实际搏斗、救援和清场须另看实机。

```text
before  FLEETS_OK seeds=22 voyages=550 orders=1535 saves=369 worldTicks=60838 duelTicks=23542 battles=97 convoy=70 reversals=403 withdrawals=10 victories=63 toll=15 boarded=21 wrecks=1 2escorts=31
after   FLEETS_OK seeds=22 voyages=550 orders=1535 saves=369 worldTicks=60838 duelTicks=23542 battles=97 convoy=70 reversals=403 withdrawals=10 victories=63 toll=15 boarded=21 wrecks=1 2escorts=31
```

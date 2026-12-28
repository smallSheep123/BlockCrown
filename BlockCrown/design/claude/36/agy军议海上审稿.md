以下是我作为独立审稿与剧情设计协作者（agy），在完整查阅当前工程 `项目副本` 的设计定稿、台词总表与相关实际 Java 源码后，向主创（Claude）与工程方（Codex）提交的**完整独立审阅、精确台词修订与跨线一致性核对交稿**。

---

## 一、总体审阅结论与当前工程实装核实

1. **三份文稿均已落入当前代码库**：经逐文件核对，[军议与战后.md](../../../design/claude/36/军议与战后.md)、[海上城下与再见面.md](../../../design/claude/36/海上城下与再见面.md) 以及 [军议与海上复核.md](../../../design/claude/36/军议与海上复核.md) 裁定的“《少了一支桨》风帆港修船替换稿 + 《军议与战后》十一处修订”**均已在当前 `项目副本` 源码中实装**（核心落点在 [CampaignCouncil.java](../../../src/main/java/cn/blockcrown/sim/CampaignCouncil.java)、[CampaignVoices.java](../../../src/main/java/cn/blockcrown/sim/CampaignVoices.java)、[Dispatches.java](../../../src/main/java/cn/blockcrown/sim/Dispatches.java)、[DefenceParley.java](../../../src/main/java/cn/blockcrown/sim/DefenceParley.java)、[LandingWords.java](../../../src/main/java/cn/blockcrown/sim/LandingWords.java)、[Oarsman.java](../../../src/main/java/cn/blockcrown/sim/Oarsman.java)、[NavalCalls.java](../../../src/main/java/cn/blockcrown/sim/NavalCalls.java)、[NavalText.java](../../../src/main/java/cn/blockcrown/sim/NavalText.java)）。
   - 原稿末尾标注“待程序方确认”的两处入口也已接通：**汐铃谈瑞夫的四句**挂在 [PeopleBook.java](../../../src/main/java/cn/blockcrown/client/PeopleBook.java#L144-L147) 莫德/汐铃页顶栏按钮“少了一支桨”，转入 [Oarsman.java](../../../src/main/java/cn/blockcrown/sim/Oarsman.java#L153-L154)（823 号页）；**风帆港修船匠的四句**接在 [HarbourBook.java](../../../src/main/java/cn/blockcrown/client/HarbourBook.java#L387-L390) 与 [Naval.java](../../../src/main/java/cn/blockcrown/sim/Naval.java#L446-L454) 点击“修补”后的即时回执中。
2. **整体文风评估**：对照 [主编说明.md](../../../主编说明.md) 与 [人物对白_定稿.tsv](../../../design/claude/人物对白_定稿.tsv)，这两批新稿绝大部分台词非常扎实——人物开口先要眼前的东西（盐、鞋、水囊、欠条、修船钱），有动作、有半截话，基本戒掉了 AI 常见的总结升华。特别是 [NavalText.java](../../../src/main/java/cn/blockcrown/sim/NavalText.java) 中的海寇、船主、八旅伴与三同袍靠岸回话，以及结局《名册中人》的“里头已经翻页了”，克制且有真实中世纪军营与码头的烟火气，建议原样保留。
3. **本轮独立核出的必改点**：
   - **台词层（共 13 处精确句子替换，严守“只改措辞，不改条件、数值和选项含义”）**：解决 **芮娜与伊蕾娜城下拒退句同构撞车**、**玛蕾克与萨弥尔城下开口句套同一模板**、**赫罗失关驳回句失去人物特征**、**老狮格兰两篇连用同一句式且守村无墙穿帮**、**伊蕾娜劝降村庄时出现“门是自己开的”无门穿帮**、**汐铃随军/内陆管家时说“船要开了”场景穿帮**，以及两处残留的**文艺道具腔/格言说教腔**。
   - **触发条件与跨线一致性层（共 8 处代码/逻辑核查项）**：涵盖校尉战后将军记账被君主状态误吞、内争换帅后军需官与原君主回话错位、芮娜领兵劝降时队正战后页无台词、烧毁双桅镇作废条子的两处漏口、莫德归顺金穗王国后“照规矩办”仍给河誓加声誉、守村界面残留“城下喊话/交城”字样等。

---

## 二、逐条回答《军议与战后.md》末尾请 agy 复核的四项问题（含《军议与海上复核.md》覆盖部分）

### 1. 八位君主遮住名字后，能否分得出是谁（重点核对：赫罗与玛蕾克、伊蕾娜与伊莎）

逐句遮名盲测 [CampaignVoices.java](../../../src/main/java/cn/blockcrown/sim/CampaignVoices.java) 中八位君主的 `OPENING`、`MOTION`（5 列）、`COURT`（2 列）及替补句：
- **一眼可辨、无需动刀的四位**：
  - **奥德里克（0）**：“谁要说麦子还没收，出去说”“{城}归我了。……行，归赤岭了，一样的”，专横揽权又在战败时补一句安顿伤兵，人物立体。
  - **斐里斯（6）**：句句盯泄密、关门说话、字据与抄本双留，`OPENING[3]` 与战败 `COURT[3][1]`（“他们怎么知道咱们要去{城}？”）形成戏剧闭环，极稳。
  - **芙岚（10）**：句句算成本、怕超支、拉玩家明天去议会一块儿站着挨骂，商人执政的精明与苦处很准。
  - **托岚（14）**：牵马、请全营喝酒、嫌地方窄马跑不开，草原大汗辨识度极高。
- **重点组一：赫罗（3）vs 玛蕾克（8）**
  - **常态可分**：鸦岭关在手时，赫罗句句不离“关门、墙后头、收据、在墙上划道子”，是恋栈抠门的守关老督；玛蕾克句句算“粮够走到{城}再走回来、按天发粮”，是北境算口粮过冬的统帅，界限清楚。
  - **两处薄弱点**：
    1. **赫罗失关后的驳回句 `NO_PASS[3]`**（[CampaignVoices.java](../../../src/main/java/cn/blockcrown/sim/CampaignVoices.java#L181)）：复核稿补的 `“不行。现在去{城}，人不够。”` 过于空泛，遮住名字既像临时执政又像玛蕾克算人头，丢掉了赫罗心疼兵饷灯油、死抠家底的口吻（参看 [ParleyText.java](../../../src/main/java/cn/blockcrown/sim/ParleyText.java#L95) `当面|3`）。注意此时 17 号鸦岭关不在本国手中，玩家提案的 `{城}` **可能恰好就是鸦岭关**，故改词不能写“关还没拿回来哪有人去{城}”，而应落回他抠残余人手与兵饷、嫌折腾不起的本色。
    2. **玛蕾克提案出资句 `MOTION[4][2]`**（[CampaignVoices.java](../../../src/main/java/cn/blockcrown/sim/CampaignVoices.java#L93)）：`“有这笔钱，粮就够了。去{城}。”` 与前一格采纳句 `“我算过了，粮够。去{城}。”` 同行复读，建议扣回他在 [ParleyText.java](../../../src/main/java/cn/blockcrown/sim/ParleyText.java#L60) `对路|8`“钱进公账、换麦子”的标志动作。
- **重点组二：伊蕾娜（4）vs 伊莎（13）**
  - **伊莎全篇极稳**：9 句全部踩在“年轻女王反感旁人替她改军令、抢着亲笔落字、怕底下说她不懂打仗”的独家处境上，没有一句与伊蕾娜混淆。
  - **伊蕾娜有一处偏虚**：`OPENING[2]`（[CampaignVoices.java](../../../src/main/java/cn/blockcrown/sim/CampaignVoices.java#L10)）`“去{城}，七天后动身。我知道你们累，我也不想开这个口。”` 偏现代式的温和道歉，遮住名字少了银杉苦寒多雾的地域感与她怕士卒折损在路上的实务叮嘱（参看 [ParleyText.java](../../../src/main/java/cn/blockcrown/sim/ParleyText.java#L96) `当面|4`“路上冷，你带两捆柴走吧”），宜改为交代多带伤药与柴火。

### 2. `{城}` 换成村庄名时，有没有说不通的句子

逐条代入全部 32 处村庄/驿站/矿营（如 `青禾村`、`磨坊湾`、`白桦驿`、`旧矿营`）核验：
1. **必改穿帮：`CampaignVoices.QUEEN`**（[CampaignVoices.java](../../../src/main/java/cn/blockcrown/sim/CampaignVoices.java#L195)，源自复核稿 §三.10）：
   - 原句：`“{城}的门是自己开的？那就好。今晚别叫人喝酒闹事。”`
   - 问题：玩家在银杉服役围困敌方**村庄**并劝降成功时，[SiegeTerms.java](../../../src/main/java/cn/blockcrown/sim/SiegeTerms.java#L129) 同样会记录 `m.surrendered = true`；但村庄在游戏设定与 `DEFENCES[3]`（`“这儿没有墙，只有几道篱笆。”`）中**根本没有城门**（驿报 [Dispatches.java](../../../src/main/java/cn/blockcrown/sim/Dispatches.java#L53) 也专门把村庄拆成“没有再打”）。[CampaignCouncil.java](../../../src/main/java/cn/blockcrown/sim/CampaignCouncil.java#L383) 未判 `s.town` 直接使用 `QUEEN`，会打出 `“磨坊湾的门是自己开的？”`。改为 `“{城}没动手就放咱们进去了？那就好。今晚别叫人喝酒闹事。”` 即可一语通吃城镇与村庄。
2. **顺手润色：`CampaignVoices.COST[1]`**（[CampaignVoices.java](../../../src/main/java/cn/blockcrown/sim/CampaignVoices.java#L131)）：
   - 原句：`{将}：“{城}拿下了，陛下。城里人问，明天集市还开不开。”`
   - [CampaignCouncil.java](../../../src/main/java/cn/blockcrown/sim/CampaignCouncil.java#L375) 虽已做了 `!town` 时将 `"城里人"` 替换为 `"村里人"` 的处理，但当 `{城}` 是 `白桦驿`、`旧矿营`、`石鹿村` 时，“明天集市还开不开”仍偏城镇化。把 `"明天集市还开不开"` 改为 `"明天的摊子还让不让摆"`，保留 `"城里人"` 三字不动代码逻辑，城镇与村驿两边都地道自然。
3. 其余含 `{城}` 的 `OPENING`、`ADVICE`、`MOTION`、`RETURN`、`COURT`、`REPORTS`、`SURRENDER`、`PICKET`、`STREET` 经逐句代入村庄名测试，均自然通顺。

### 3. 有没有哪句又成了格言，或者两个人说得像同一个人

1. **道具抒情腔：`CampaignVoices.COST[2]`**（[CampaignVoices.java](../../../src/main/java/cn/blockcrown/sim/CampaignVoices.java#L132)）`{将}：“没打下来，陛下。旗带回来了，就是短了一截。”` —— 典型的“借断旗抒情”文艺腔。实战败归主将面君，最紧迫的是报后队建制有没有散、伤兵有没有抬回来。
2. **对仗顺口溜腔：`CampaignVoices.ADVICE[3]`**（[CampaignVoices.java](../../../src/main/java/cn/blockcrown/sim/CampaignVoices.java#L24)，格兰）`“晚三天死不了人，早三天可就难说了。{城}的人正等着咱们犯傻呢。”` —— 前半句“晚三天……早三天……”呈工整对仗格言感，不如直接顺着老将心疼士卒赶路喘不过气来直说。
3. **跨篇同人句式复读**：格兰在本篇 `RETURN[3][1]` 说 `“我吃过的败仗，比你吃过的饭还多。坐下，先喝口热的。”`，在另一篇城下喊话 `WALL[7][2]` 又说 `“我爬过的墙，比你住过的屋子还多。不走。”`。本篇这句后面接着“坐下，先喝口热的”，紧扣格兰热汤锅的人物锚点，**保留本篇这句**，改掉另一篇那句。

### 4. 《军议与战后》可落地精确替换句子表（只改措辞，不改条件、数值与选项含义）

| # | 源码与文稿定位 | 现行原句 | 审定可落地替换句 | 修改理由 |
|---|---|---|---|---|
| 1 | [CampaignVoices.java](../../../src/main/java/cn/blockcrown/sim/CampaignVoices.java#L10) `OPENING[2]`（《军议与战后》§四.1 伊蕾娜） | `"“去{城}，七天后动身。我知道你们累，我也不想开这个口。”"` | `"“去{城}，七天后动身。伤药和柴火多带两车，我不想听见有人冻死在路上。”"` | 去掉泛化的现代式道歉，补足银杉苦寒与伊蕾娜怕添伤亡的实务叮嘱，盲测立辨。 |
| 2 | [CampaignVoices.java](../../../src/main/java/cn/blockcrown/sim/CampaignVoices.java#L24) `ADVICE[3]`（《军议与战后》§四.2 格兰） | `"“晚三天死不了人，早三天可就难说了。{城}的人正等着咱们犯傻呢。”"` | `"“急什么，让弟兄们歇三天再走。跑得上气不接下气的，到了{城}拿什么打？”"` | 消除“晚三天……早三天……”对仗顺口溜味，还原老将惜兵脚力的军营白话。 |
| 3 | [CampaignVoices.java](../../../src/main/java/cn/blockcrown/sim/CampaignVoices.java#L93) `MOTION[4][2]`（《军议与战后》§四.9 玛蕾克·出资） | `"“有这笔钱，粮就够了。去{城}。”"` | `"“钱先入公账，今天就去换麦子。行，去{城}。”"` | 避免与前格 `MOTION[4][1]`“粮够。去{城}”重复，呼应 `ParleyText` `对路|8` 玛蕾克“进公账换麦子”的招牌动作。 |
| 4 | [CampaignVoices.java](../../../src/main/java/cn/blockcrown/sim/CampaignVoices.java#L131) `COST[1]`（《军议与战后》§五.3 君主战后·攻下） | `"{将}：“{城}拿下了，陛下。城里人问，明天集市还开不开。”"` | `"{将}：“{城}拿下了，陛下。城里人问，明天的摊子还让不让摆。”"` | 兼容现有 `!town` 替换 `"村里人"` 的代码逻辑，解决小村/驿站天天开“集市”的违和感。 |
| 5 | [CampaignVoices.java](../../../src/main/java/cn/blockcrown/sim/CampaignVoices.java#L132) `COST[2]`（《军议与战后》§五.3 君主战后·没攻下） | `"{将}：“没打下来，陛下。旗带回来了，就是短了一截。”"` | `"{将}：“没打下来，陛下。后队没散，伤兵都抬回来了。”"` | 删去“断旗短一截”的文艺道具腔，回归主将向君主禀报建制与伤兵的写实口吻。 |
| 6 | [CampaignVoices.java](../../../src/main/java/cn/blockcrown/sim/CampaignVoices.java#L181) `NO_PASS[3]`（《军议与海上复核》§三.6 赫罗失关·驳回） | `"“不行。现在去{城}，人不够。”"` | `"“不行。手头就剩这点人、这点兵饷，去{城}不够折腾的。”"` | 原句如通用系统提示；新句找回赫罗算兵饷抠家底的口吻，且在 `{城}` 恰为鸦岭关时同样自洽。 |
| 7 | [CampaignVoices.java](../../../src/main/java/cn/blockcrown/sim/CampaignVoices.java#L195) `QUEEN`（《军议与海上复核》§三.10 伊蕾娜·劝降战后） | `"“{城}的门是自己开的？那就好。今晚别叫人喝酒闹事。”"` | `"“{城}没动手就放咱们进去了？那就好。今晚别叫人喝酒闹事。”"` | 修复劝降村庄（无城门）时出现“磨坊湾的门是自己开的”的场景穿帮。 |

---

## 三、逐条回答《海上城下与再见面.md》末尾请 agy 复核的四项问题（含《军议与海上复核.md》覆盖部分）

### 1. 遮住名字，十六位主将能否分得出来（重点核对：伊蕾娜与芮娜、玛蕾克与萨弥尔）

逐行盲测 [LandingWords.java](../../../src/main/java/cn/blockcrown/sim/LandingWords.java#L70-L87) `WALL[0..15]`：
- **其余十二位主将总体极稳**：奥德里克（喊你出来别让他扯嗓子）、莫德（讨热酒、水手走旱路脚烂、一只眼）、赫罗（守半辈子关头一回站外头、听脚步声）、乌尔夫（东边人太稀、夜里数火堆）、斐里斯（报名字别找人替、盯换岗）、铎林（腿抖但答应了人家、看明天刮什么风）、芙岚（开价、记一天军饷请吃饭、不信头一口价）、安瑟（耳朵背、数岔两回但按令得围）、伊莎（当面说不找人传话、自己答应的）、托岚（喝一碗再打、人多才热闹）、阿莉芙（先问里头是自己想守还是你叫守的、大伙儿举手）——这十一人遮住名字均能一眼认出；格兰前两句闻汤极准，仅第 3 句需改。
- **重点撞腔一（必改）：芮娜 `WALL[1]` vs 伊蕾娜 `WALL[4]`**
  1. **拒退句同构克隆**：芮娜 `WALL[1][2]` `“你人多，我看见了。可我也得跟后头的人交代，我不能走。”` 与伊蕾娜 `WALL[4][2]` `“我看见你的人了。可我既然来了，就不能这样回去。”` 从句式骨架、转折节奏到语气完全撞车，遮住名字根本分不出是谁。
  2. **开口题材重叠 + 未战先抬伤兵的时序瑕疵**：两人开口都在问里头的家小/孩子；且城下喊话发生在**守城遭遇尚未开战前**（[DefenceParley.java](../../../src/main/java/cn/blockcrown/sim/DefenceParley.java#L47)），芮娜 `WALL[1][1]` 说 `“先把伤着的抬走”` 时两边还没交手，阵前并没有待抬的伤兵。
  3. **分色方案**：芮娜落回她“河谷村户门牌、独子往后站、别让农家兵白跑一趟以后再受二茬罪”的基层带兵官视角（呼应《门牌》与 [ParleyText.java](../../../src/main/java/cn/blockcrown/sim/ParleyText.java#L172) `招揽|1`）；伊蕾娜落回女王的克制礼数（“请你……”“请回吧”）与白桦驿夜火没喊门的旧痛（“不想趁夜放火”“火把退后五十步”）。改后两人气质泾渭分明。
- **重点撞腔二（必改）：玛蕾克 `WALL[8]` vs 萨弥尔 `WALL[12]`**
  1. **开口句套同一模板**：玛蕾克 `WALL[8][0]` `“你仓里还剩几天的粮？说实话，咱们都省点事。”` 与萨弥尔 `WALL[12][0]` `“里头的井还够喝几天？不够就早点说。”` 句式完全同模；且萨弥尔拒退句 `WALL[12][2]` `“你的人我看过了，赶不走我。”` 过于平白通用。
  2. **分色方案**：玛蕾克三句（余粮→多烧三车柴→人多粮吃得更快）咬合极紧，**原封保留玛蕾克**；将萨弥尔改回琥砂摄政“按规矩动刀前先问一遍、撤兵则不动水井屋舍、军令没叫退多一倍也照围”的刻板铁律口吻（呼应 [ParleyText.java](../../../src/main/java/cn/blockcrown/sim/ParleyText.java#L104) `当面|12`）。

### 2. 有没有哪句像格言，或两个人说得像同一个人（含跨系统场景核查）

1. **格言说教腔：`LandingWords.YIELD[3][0]`**（[LandingWords.java](../../../src/main/java/cn/blockcrown/sim/LandingWords.java#L91)，兵势组让出封地）`“肯让出来，也得有胆子。走吧，今天没人笑话你。”` —— 兵势组对应奥德里克、乌尔夫、格兰、托岚四人（[Relations.java](../../../src/main/java/cn/blockcrown/sim/Relations.java#L18)），前半句“肯让出来，也得有胆子”是典型的现代旁白哲理评语，这四位武将绝不会在接管据点时讲这种鸡汤，改成爽利认实力、放对方带旗和兵器走即可。
2. **跨篇句式复读：`LandingWords.WALL[7][2]`**（[LandingWords.java](../../../src/main/java/cn/blockcrown/sim/LandingWords.java#L78)，格兰）`“我爬过的墙，比你住过的屋子还多。不走。”` —— 与《军议与战后》格兰自己的 `RETURN[3][1]` 撞同一句式模板，改为顺着他开口闻见的那锅汤回话。
3. **跨系统随军/内陆场景穿帮：`LandingWords.SKIPPER[2]`**（[LandingWords.java](../../../src/main/java/cn/blockcrown/sim/LandingWords.java#L46)，汐铃谈瑞夫交给港上）`“瑞夫的事我听说了。他教过我打绳结。……没事，你坐，船要开了。”` —— 查 [Oarsman.java](../../../src/main/java/cn/blockcrown/sim/Oarsman.java#L90) 与 [Household.java](../../../src/main/java/cn/blockcrown/sim/Household.java#L187)，当汐铃与玩家成婚后处于**随军**（哪怕正在琥砂沙漠或赤岭山地扎营）或**照应内陆封地**（如赤脊镇、铁砧城）时，`present(c, 1)` 同样成立，均可点“与汐铃谈谈”；在内陆营帐里说“船要开了”当场穿帮，且“你坐”紧接“船要开了”动作相悖。改为低头编手里的绳子逐客，任何地点都自然贴切。
4. **[NavalText.java](../../../src/main/java/cn/blockcrown/sim/NavalText.java) 全表复核通过**：海寇、船主、归还失货（铎林/芙岚/安瑟/仓吏）、八旅伴与三同袍共 35 行台词无一处格言腔或撞腔，建议全部按现稿定稿。

### 3. `{城}` 换成村庄名时是否通顺（含“守村庄时不出现墙和城门”验收核对）

1. **台词文本层**：
   - [LandingWords.java](../../../src/main/java/cn/blockcrown/sim/LandingWords.java#L50-L51) `SIEGE[0..1]`（`“上回在{城}，是你让我们走的……”` / `“你在{城}也是这么说的……”`）代入任意村庄名均完全通顺。
   - **唯一守村穿帮台词**为格兰 `WALL[7][2]`（`“我爬过的墙，比你住过的屋子还多。不走。”`）：守村庄时村庄无墙（第三项按钮已专门变成 `VILLAGE` `“你数数我这边有多少人”`），格兰却回答“爬过的墙”，通过下表替换一并消除。
2. **代码界面标题层（对照《海上城下与再见面.md》§八 验收第 6 条“守村庄时，界面不出现‘墙’和‘城门’”）**：
   - [DefenceParley.java](../../../src/main/java/cn/blockcrown/sim/DefenceParley.java#L63) 页标题硬编码为 `s.name + " · 城下喊话"`，守村庄时会出现 `青禾村 · 城下喊话`；建议工程方改为 `s.name + (s.town ? " · 城下喊话" : " · 村外喊话")`。
   - [DefenceParley.java](../../../src/main/java/cn/blockcrown/sim/DefenceParley.java#L101) 让出封地回执与年表硬编码为 `"交城 · 恤 +1"`，让出村庄封地时会出现 `苇塘村 · 交城 · 恤 +1`；建议工程方改为 `(s.town ? "交城" : "让出村落") + " · 恤 +1"`（同类的既有旧词还有 [SiegeTerms.java](../../../src/main/java/cn/blockcrown/sim/SiegeTerms.java#L141) 与 [Dominion.java](../../../src/main/java/cn/blockcrown/sim/Dominion.java#L571) 对村庄写 `"开门请降"` / `"直接进了城"`，可顺手按 `s.town` 区分）。

### 4. 《海上、城下与再见面》可落地精确替换句子表（只改措辞，不改条件、数值与选项含义）

| # | 源码与文稿定位 | 现行原句 | 审定可落地替换句 | 修改理由 |
|---|---|---|---|---|
| 1 | [LandingWords.java](../../../src/main/java/cn/blockcrown/sim/LandingWords.java#L46) `SKIPPER[2]`（《海上城下》§四.3 汐铃·交给港上） | `"“瑞夫的事我听说了。他教过我打绳结。……没事，你坐，船要开了。”"` | `"“瑞夫的事我听说了。我打绳结还是他教的。……没事，这根绳还没编完，你忙你的吧。”"` | 消除汐铃婚后随军或在内陆封地管家时说“船要开了”的场景穿帮，以低头干活收住情绪。 |
| 2 | [LandingWords.java](../../../src/main/java/cn/blockcrown/sim/LandingWords.java#L72) `WALL[1][0]`（《海上城下》§六.2 芮娜·开口） | `"“我不想打这一仗。你们那边，有多少人是带着家小的？”"` | `"“先别放箭。里头守着的都是哪几村的人？有独子的，叫他往后站。”"` | 与伊蕾娜拉开题材，紧扣芮娜记挂村户门牌与独子的核心特征。 |
| 3 | [LandingWords.java](../../../src/main/java/cn/blockcrown/sim/LandingWords.java#L72) `WALL[1][1]`（《海上城下》§六.2 芮娜·答应缓一天） | `"“就一天。先把伤着的抬走，两边都别放箭。”"` | `"“就一天。叫里头有家小的先安顿好，明早之前，我这边不放一枝箭。”"` | 修正遭遇战尚未开打就说“把伤着的抬走”的时序瑕疵。 |
| 4 | [LandingWords.java](../../../src/main/java/cn/blockcrown/sim/LandingWords.java#L72) `WALL[1][2]`（《海上城下》§六.2 芮娜·不答应） | `"“你人多，我看见了。可我也得跟后头的人交代，我不能走。”"` | `"“人我是数过了。可他们跟了我一路，空手回去，往后还得再受一趟罪。我不退。”"` | 破除与伊蕾娜 `WALL[4][2]` 的克隆句式，落回芮娜替麾下农家兵算苦处的实在话。 |
| 5 | [LandingWords.java](../../../src/main/java/cn/blockcrown/sim/LandingWords.java#L75) `WALL[4][0]`（《海上城下》§六.2 伊蕾娜·开口） | `"“里头还有孩子吧？我刚才听见哭声了。”"` | `"“请你出来答句话。我不想趁夜放火，能当面讲清楚最好。”"` | 贴合女王克制礼数，暗扣白桦驿夜火没喊门的旧痛，在大城墙外与村口距离感均合理。 |
| 6 | [LandingWords.java](../../../src/main/java/cn/blockcrown/sim/LandingWords.java#L75) `WALL[4][1]`（《海上城下》§六.2 伊蕾娜·答应缓一天） | `"“好，等到明天。今晚我叫他们别敲鼓，让孩子睡一觉。”"` | `"“好，我等到明天。今晚我叫营里别敲鼓，火把也退后五十步。”"` | 延续“不放火”的具象军令细节，与芮娜彻底区分。 |
| 7 | [LandingWords.java](../../../src/main/java/cn/blockcrown/sim/LandingWords.java#L75) `WALL[4][2]`（《海上城下》§六.2 伊蕾娜·不答应） | `"“我看见你的人了。可我既然来了，就不能这样回去。”"` | `"“你那边有多少人，我心里有数。可银杉今年退不起这一步，请回吧。”"` | 彻底消除与芮娜的撞句，写出银杉女王外柔内韧的分寸感。 |
| 8 | [LandingWords.java](../../../src/main/java/cn/blockcrown/sim/LandingWords.java#L78) `WALL[7][2]`（《海上城下》§六.2 格兰·不答应） | `"“我爬过的墙，比你住过的屋子还多。不走。”"` | `"“就这点阵仗，还吓不走我这把老骨头。回去把汤热着，明天见。”"` | 一举消除与 `RETURN[3][1]` 的同人句式复读及守村庄无墙穿帮，并扣回开口句的热汤。 |
| 9 | [LandingWords.java](../../../src/main/java/cn/blockcrown/sim/LandingWords.java#L83) `WALL[12][0]`（《海上城下》§六.2 萨弥尔·开口） | `"“里头的井还够喝几天？不够就早点说。”"` | `"“按规矩，动刀前我先问一遍。把兵撤出来，里头的井和屋子我一处不动。”"` | 破除与玛蕾克 `WALL[8][0]` 的同模板问句，立住萨弥尔讲规矩、惜水井的摄政口吻。 |
| 10 | [LandingWords.java](../../../src/main/java/cn/blockcrown/sim/LandingWords.java#L83) `WALL[12][2]`（《海上城下》§六.2 萨弥尔·不答应） | `"“你的人我看过了，赶不走我。”"` | `"“人数我点过了。军令没叫我退，多出一倍我也照围。”"` | 替换原平淡通用句，强化萨弥尔重条令、不吃虚张声势的辨识度。 |
| 11 | [LandingWords.java](../../../src/main/java/cn/blockcrown/sim/LandingWords.java#L91) `YIELD[3][0]`（《海上城下》§六.3 兵势组·让出封地） | `"“肯让出来，也得有胆子。走吧，今天没人笑话你。”"` | `"“识数就好，省得两边动刀。旗和家伙都带走，没人拦你们。”"` | 删去“肯让出来，也得有胆子”的格言说教，契合奥德里克/乌尔夫/格兰/托岚四人的武将口吻。 |

---

## 四、实际触发条件、三段任务与其他既有剧情的一致性深度核对

我将本轮**三段任务**（①《军议》与《战后》全军阶链路、② 海上喊话与莫德后续《少了一支桨》、③ 攻守城喊话、器械台词与街坊驿报记忆）与既有 **24 位人物 80 章剧情**（[Stories.java](../../../src/main/java/cn/blockcrown/sim/Stories.java)、[StoryText.java](../../../src/main/java/cn/blockcrown/sim/StoryText.java)、[CourtActs.java](../../../src/main/java/cn/blockcrown/sim/CourtActs.java)）、**家眷婚恋线**（[Household.java](../../../src/main/java/cn/blockcrown/sim/Household.java)、[FamilyWords.java](../../../src/main/java/cn/blockcrown/sim/FamilyWords.java)）、**军旅同袍与顶名线**（[MusterRoll.java](../../../src/main/java/cn/blockcrown/sim/MusterRoll.java)）、**八国内争换帅线**（[Estates.java](../../../src/main/java/cn/blockcrown/sim/Estates.java)）、**荣誉系统**（[Honour.java](../../../src/main/java/cn/blockcrown/sim/Honour.java)）及**终局点名**（[Afterword.java](../../../src/main/java/cn/blockcrown/sim/Afterword.java)）做了全量交叉审计：

### （一）已核实闭环且一致的关键机制

1. **军旅关键剧情互不抢戏**：《两道命令》《欢呼》通过 `MusterRoll` 优先展示，顶名“韩二顺”（`c.roll.falseName()`）选“把我的名字也写上”正确拦截声望并发 `ALIAS` 台词；同袍阵亡/离队时伙夫、文书、老卒替补逻辑全部闭环。
2. **海上与陆上冷却、存档校验对齐**：海战开打前撤回（`played == false`）不计 `defeats`（[Naval.java](../../../src/main/java/cn/blockcrown/sim/Naval.java#L593-L616)）；护航靠喊话过关已由 `talkedThrough` 放宽 `Naval.valid` 校验；海战旅伴信任与陆战共用 `Stories.sharedDay` 三天间隔（[Stories.java](../../../src/main/java/cn/blockcrown/sim/Stories.java#L948-L956)）；靠岸两天内仅在行**抚胸礼（`Courtesy.SALUTE`）**时触发旅伴/同袍海战回话（[Journey.java](../../../src/main/java/cn/blockcrown/scene/Journey.java#L819)），与 `DESIGN.md` 一致。
3. **守城未失守不误记 `lost`、终局变体对齐**：[Campaign.java](../../../src/main/java/cn/blockcrown/sim/Campaign.java#L1032-L1044) 仅在守军归零实际易主时调用 `Dispatches.defended(..., false, false)`，玩家败退但守军仍在时不会误触“你走那天，我还在窗口喊你”；[Afterword.java](../../../src/main/java/cn/blockcrown/sim/Afterword.java#L372-L373) 已纳入瑞夫 `OAR`/`BOAT` 两个点名标记且 `rememberedCity` 仅收录 `m.presentBattle` 真仗，不误收劝降。

### （二）新查出的 8 处触发条件与跨剧情一致性漏洞（附源码定位与修法）

| # | 模块与源码定位 | 实际触发条件 / 跨剧情冲突表现 | 建议落地修法（供 Claude 与 Codex 拍板） |
|---|---|---|---|
| 1 | 《军议·战后》校尉记账<br>[CampaignCouncil.java](../../../src/main/java/cn/blockcrown/sim/CampaignCouncil.java#L332-L338) | `if(!m.wheel && m.actor==m.issuer && speaking(c,m.side,who))` 对 **`sovereign == false`（即该由领兵将军发言记交情）** 也强加了 `m.actor == m.issuer`。若出征途中君主被俘入狱（`ruler()` 为 `-1`）或内争换君，哪怕领兵将军 `m.chief` 本人全程在场打赢/打输，将军也会“失忆”不说“多等这三天，值吧 / 我说过再等三天”，交情 ±1 也被吞掉。 | 将 `m.actor == m.issuer` 限定为 `( !sovereign \|\| m.actor == m.issuer )`，仅在归君主算账时校验君主未换。 |
| 2 | 《军议》与八国内争换帅<br>[CampaignCouncil.java](../../../src/main/java/cn/blockcrown/sim/CampaignCouncil.java#L247) 对比 [:268](../../../src/main/java/cn/blockcrown/sim/CampaignCouncil.java#L268)、[:335](../../../src/main/java/cn/blockcrown/sim/CampaignCouncil.java#L335) | 八国内争或领主第三章换政后（如《砾丘闭门》芮娜执政、奥德里克领兵；《两督推举》莫德执政、赫罗领兵；《八束火》阿莉芙任大汗、托岚领兵），原君主在 `KING[]` 不在 `GENERAL[]` 中。此时 `page()` 因 `generalVoice(m.chief) == GENERAL.length` 让**军需官**开口劝“车轴坏了两根，再等三天”；但校尉点“等三天吧”时，`answer()`（`:247`）只判了 `m.chief<0 \|\| m.chief==m.issuer`，漏判 `generalVoice(m.chief)>=GENERAL.length`，导致突然变成**奥德里克/赫罗/托岚**回话“总算有个肯说等的”，到战后 `:335` 又变回**军需官**出来算车轴。 | 在 `CampaignCouncil.java:247` 补齐 `\|\| generalVoice(m.chief) >= GENERAL.length`，确保全程由军需官一致接话。 |
| 3 | 《战后》芮娜领兵劝降<br>[CampaignCouncil.java](../../../src/main/java/cn/blockcrown/sim/CampaignCouncil.java#L380-L381) | 为避免零伤亡劝降时芮娜说 `RETURN[0][0]`“有几家得写信”，`:380` 写了 `(!m.surrendered \|\| m.chief != 1)` 直接跳过芮娜。但**队正（`rank == 3`）**本来就听不到 `:382` 的君主台词，跳过芮娜后整张《战后》页没有任何人物台词。 | 建议给芮娜补一句劝降专用句（如 `“{城}没死人就肯归顺，再好不过。今天不用写抚恤信，你早点去歇着吧。”`），既合人设又填补队正战后空白。 |
| 4 | 《战后》告示第二项隐藏<br>[CampaignCouncil.java](../../../src/main/java/cn/blockcrown/sim/CampaignCouncil.java#L402) | 代码写了 `if(i==1 && (!chief \|\| m.credit==m.chief)) continue;`：当校尉在《军议》选“等三天”且获胜、已得主将交情 +1（`m.credit == m.chief`）时，为严守原稿 §七“交情每次最多变化 1”，自动隐藏了“写{将}一个就够了”。原稿 §五.4 仅写“无名副将时不出现”。 | 代码保护合理，建议保留代码，在设计文档 §五.4 同步补注“校尉本场已因军议获该主将交情 +1 时亦不重复出现”。 |
| 5 | 《少了一支桨》烧双桅镇作废条子<br>[Oarsman.java](../../../src/main/java/cn/blockcrown/sim/Oarsman.java#L40-L42) 与 [WarCouncil.java](../../../src/main/java/cn/blockcrown/sim/WarCouncil.java#L460) | 存在两处漏判：① **先烧后结案**：玩家在《三个月》结案前曾亲手焚毁过双桅镇，因 `Oarsman.burn` 要求 `phase == OVER` 而漏记，结案后仍能白修船；② **王国军官善后烧镇**：玩家在王国任军官（非双桅镇封主 `s.lord != HOLDER`）通过 [Commons.java](../../../src/main/java/cn/blockcrown/sim/Commons.java#L46) 占领善后点“焚毁”双桅镇时，[Honour.java](../../../src/main/java/cn/blockcrown/sim/Honour.java#L155) 会判玩家亲手放火并触发琳杉决裂，但 `WarCouncil.after:460` 因限定 `if(s.lord == HOLDER)` 未调 `oar.burn(site)`，导致修船匠不认这把火。 | 将 `c.relations.oar.burn(site)` 移至玩家善后专属入口 `Honour.after` 的 `action == 3` 分支（与琳杉 `household.burned` 同源），并在 `Oarsman` 中持久化 `burnedYard` 标记，只要曾亲手烧过双桅镇，进入 `YARDHAND` 即置 `voided = true`。 |
| 6 | 《少了一支桨》与莫德第三章归顺线<br>[Oarsman.java](../../../src/main/java/cn/blockcrown/sim/Oarsman.java#L132)、[:155](../../../src/main/java/cn/blockcrown/sim/Oarsman.java#L155)、[:186](../../../src/main/java/cn/blockcrown/sim/Oarsman.java#L186) | 莫德第三章选 3“带着船队跟我走”（[CourtActs.java](../../../src/main/java/cn/blockcrown/sim/CourtActs.java#L149) `case 233 -> follow(c, 2)`）或经交涉招揽后，`lord(c, 2).faction` 已归入玩家 `CROWN`（金穗王国），甚至可能正与河誓交战；或河誓已被继受（`effective(RIVER) == CROWN`，`reputation(CROWN, 5)` 实际空转）。此时《三个月》选“他劫了船，照规矩办”仍显示“河誓声誉 +5”并加给河誓。 | 页旗帜与声誉归属改取莫德当前阵营 `lord(c, MODE).faction`；若 `< CROWN` 给该国声誉 +5，若已归 `CROWN` 则改为金穗士气 +5（或威望 +2），提示随阵营动态生成。 |
| 7 | 围困空城/空村点“强攻”误发强攻驿报<br>[Dominion.java](../../../src/main/java/cn/blockcrown/sim/Dominion.java#L569-L573) | 复核稿 §三.1 规定“已经无人防守”应发 `VACANT` 驿报（“没人守了……一箭没放，直接走了进去”）。劝降与断粮分支已改好，但玩家围城发现 `s.guards() == 0` 点“强攻”直接入城时，`:570` 仍调了默认 `ASSAULT` 的 `capture(c, siege)`，发出“城门口堆着断木头和盾牌”的假强攻驿报。 | `Dominion.java:570` 改为 `capture(c, siege, Dispatches.Entry.VACANT)`，`:571` 年表按 `s.town` 区分城/村字样。 |
| 8 | 实景海战“有序撤回”计负核认<br>[Naval.java](../../../src/main/java/cn/blockcrown/sim/Naval.java#L616-L619) | 开战前点撤回已不计 `defeats`；但进入 3D 海战后拉开距离成功“甩开追兵 · 保住船货 / 有序撤回”（`clean == true`）时，`:616` 在判 `clean` 前已执行 `defeats++`。 | 提请主创与工程确认：实景拉距脱离算“计负但保货”还是“不计负”，两行顺序即可调整，仅作核认提醒。 |

---

## 五、实际查看过的依据清单

以下文件均在项目的 `.localbuild/proofread36` 工作副本中实际读取核对，未读取任何索引外文件或父目录内容。

- **索引、规范与总体设计**：
  - [项目索引.txt](../../../项目索引.txt)
  - [主编说明.md](../../../主编说明.md)、[人物对白_主编说明.md](../../../design/claude/人物对白_主编说明.md)
  - [DESIGN.md](../../../DESIGN.md)、[共同裁定.md](../../../共同裁定.md)
  - [人物对白_定稿.tsv](../../../design/claude/人物对白_定稿.tsv)
- **本轮审阅目标稿与同轮关联设计稿（`design/claude/36/`）**：
  - [军议与战后.md](../../../design/claude/36/军议与战后.md)
  - [海上城下与再见面.md](../../../design/claude/36/海上城下与再见面.md)
  - [军议与海上复核.md](../../../design/claude/36/军议与海上复核.md)
  - [性格交涉裁定.md](../../../design/claude/36/性格交涉裁定.md)
  - [汐铃与琳杉.md](../../../design/claude/36/汐铃与琳杉.md)
- **核心模拟、任务与对白源码（`src/main/java/cn/blockcrown/sim/`）**：
  - 军议、国策与驿报：[CampaignCouncil.java](../../../src/main/java/cn/blockcrown/sim/CampaignCouncil.java)、[CampaignVoices.java](../../../src/main/java/cn/blockcrown/sim/CampaignVoices.java)、[Dispatches.java](../../../src/main/java/cn/blockcrown/sim/Dispatches.java)、[Bulletins.java](../../../src/main/java/cn/blockcrown/sim/Bulletins.java)、[Statecraft.java](../../../src/main/java/cn/blockcrown/sim/Statecraft.java)
  - 攻守城、器械与交涉：[DefenceParley.java](../../../src/main/java/cn/blockcrown/sim/DefenceParley.java)、[LandingWords.java](../../../src/main/java/cn/blockcrown/sim/LandingWords.java)、[SiegeTerms.java](../../../src/main/java/cn/blockcrown/sim/SiegeTerms.java)、[SiegeCalls.java](../../../src/main/java/cn/blockcrown/sim/SiegeCalls.java)、[SiegeTrain.java](../../../src/main/java/cn/blockcrown/sim/SiegeTrain.java)、[FortSupply.java](../../../src/main/java/cn/blockcrown/sim/FortSupply.java)、[FieldParley.java](../../../src/main/java/cn/blockcrown/sim/FieldParley.java)、[ParleyText.java](../../../src/main/java/cn/blockcrown/sim/ParleyText.java)、[Relations.java](../../../src/main/java/cn/blockcrown/sim/Relations.java)、[Audience.java](../../../src/main/java/cn/blockcrown/sim/Audience.java)
  - 海战、海务与瑞夫线：[Naval.java](../../../src/main/java/cn/blockcrown/sim/Naval.java)、[NavalCalls.java](../../../src/main/java/cn/blockcrown/sim/NavalCalls.java)、[NavalText.java](../../../src/main/java/cn/blockcrown/sim/NavalText.java)、[NavalPrize.java](../../../src/main/java/cn/blockcrown/sim/NavalPrize.java)、[NavalOrders.java](../../../src/main/java/cn/blockcrown/sim/NavalOrders.java)、[NavalSalvage.java](../../../src/main/java/cn/blockcrown/sim/NavalSalvage.java)、[NavalTraffic.java](../../../src/main/java/cn/blockcrown/sim/NavalTraffic.java)、[Oarsman.java](../../../src/main/java/cn/blockcrown/sim/Oarsman.java)、[FieldMission.java](../../../src/main/java/cn/blockcrown/sim/FieldMission.java)
  - 战役全局、人物剧情、荣誉、家眷与终局：[Campaign.java](../../../src/main/java/cn/blockcrown/sim/Campaign.java)、[WarCouncil.java](../../../src/main/java/cn/blockcrown/sim/WarCouncil.java)、[WarPlans.java](../../../src/main/java/cn/blockcrown/sim/WarPlans.java)、[Dominion.java](../../../src/main/java/cn/blockcrown/sim/Dominion.java)、[Council.java](../../../src/main/java/cn/blockcrown/sim/Council.java)、[Compact.java](../../../src/main/java/cn/blockcrown/sim/Compact.java)、[Commons.java](../../../src/main/java/cn/blockcrown/sim/Commons.java)、[Estates.java](../../../src/main/java/cn/blockcrown/sim/Estates.java)、[Decrees.java](../../../src/main/java/cn/blockcrown/sim/Decrees.java)、[Realm.java](../../../src/main/java/cn/blockcrown/sim/Realm.java)、[Civic.java](../../../src/main/java/cn/blockcrown/sim/Civic.java)、[Courtesy.java](../../../src/main/java/cn/blockcrown/sim/Courtesy.java)、[Honour.java](../../../src/main/java/cn/blockcrown/sim/Honour.java)、[MusterRoll.java](../../../src/main/java/cn/blockcrown/sim/MusterRoll.java)、[Stories.java](../../../src/main/java/cn/blockcrown/sim/Stories.java)、[StoryText.java](../../../src/main/java/cn/blockcrown/sim/StoryText.java)、[CourtActs.java](../../../src/main/java/cn/blockcrown/sim/CourtActs.java)、[Household.java](../../../src/main/java/cn/blockcrown/sim/Household.java)、[FamilyPages.java](../../../src/main/java/cn/blockcrown/sim/FamilyPages.java)、[FamilyWords.java](../../../src/main/java/cn/blockcrown/sim/FamilyWords.java)、[Afterword.java](../../../src/main/java/cn/blockcrown/sim/Afterword.java)
- **场景、服务端与客户端界面源码**：
  - [Journey.java](../../../src/main/java/cn/blockcrown/scene/Journey.java)、[StreetLife.java](../../../src/main/java/cn/blockcrown/scene/StreetLife.java)、[Siege.java](../../../src/main/java/cn/blockcrown/scene/Siege.java)、[Battle.java](../../../src/main/java/cn/blockcrown/scene/Battle.java)
  - [CampaignServer.java](../../../src/main/java/cn/blockcrown/server/CampaignServer.java)
  - [CampaignScreen.java](../../../src/main/java/cn/blockcrown/client/CampaignScreen.java)、[HarbourBook.java](../../../src/main/java/cn/blockcrown/client/HarbourBook.java)、[ParleyBook.java](../../../src/main/java/cn/blockcrown/client/ParleyBook.java)、[SiegeBook.java](../../../src/main/java/cn/blockcrown/client/SiegeBook.java)、[PeopleBook.java](../../../src/main/java/cn/blockcrown/client/PeopleBook.java)、[CouncilBook.java](../../../src/main/java/cn/blockcrown/client/CouncilBook.java)、[CourtBook.java](../../../src/main/java/cn/blockcrown/client/CourtBook.java)、[BattleBrief.java](../../../src/main/java/cn/blockcrown/client/BattleBrief.java)
- **校验测试源码（`src/test/java/cn/blockcrown/sim/`）**：
  - [CampaignCouncilChecks.java](../../../src/test/java/cn/blockcrown/sim/CampaignCouncilChecks.java)、[NavalCallChecks.java](../../../src/test/java/cn/blockcrown/sim/NavalCallChecks.java)、[RampartChecks.java](../../../src/test/java/cn/blockcrown/sim/RampartChecks.java)、[SiegeCallsChecks.java](../../../src/test/java/cn/blockcrown/sim/SiegeCallsChecks.java)、[SiegeChecks.java](../../../src/test/java/cn/blockcrown/sim/SiegeChecks.java)、[AfterwordChecks.java](../../../src/test/java/cn/blockcrown/sim/AfterwordChecks.java)

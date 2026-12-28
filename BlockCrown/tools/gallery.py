"""Build a local photo album from unedited game screenshots. Run after the survey clients."""
from pathlib import Path
from html import escape
import argparse, hashlib, json, re, shutil, struct

ROOT=Path(__file__).resolve().parents[1]
SHOTS=ROOT/".localbuild/playtest/screenshots"
VERSION=next(line.split("=",1)[1].strip() for line in (ROOT/"gradle.properties").read_text(
    encoding="utf-8").splitlines() if line.startswith("mod_version="))
if not re.fullmatch(r"[0-9]+(?:\.[0-9]+){2}",VERSION):
    raise ValueError("Use a three-part release version")
TARGET=ROOT/"release"/f"gallery-{VERSION}"

def exchange(scene,title,note):
    """Story close-ups are only present after the updated tales survey."""
    key=f"tales-{scene}-salute"
    return [(key,title,note)] if (SHOTS/f"v3-{key}.png").is_file() else []


# Stable anchors for the entry page, independent of which older albums are bundled.
ROUTES={
    "军伍":"army","点名":"roll-call","从军":"thread","人物线":"stories",
    "驻防":"reserve","重逢":"growth","现场":"fieldcases",
    "驿信":"dispatch","天下":"council","年表":"life",
    "相识":"meeting",
    "婚恋":"vows",
    "家宅":"homes",
    "孩子":"children",
    "本领":"crafts",
    "商行":"trade",
    "交涉":"negotiation",
    "城战":"fortress",
    "航海":"fleet",
}


def newer_chapters(folder):
    """Use the current edition of the captions and keep every screenshot unedited."""
    sheet = ROOT/"design/agy/36/图册题签.tsv"
    groups, seen = [], set()
    lines=sheet.read_text("utf-8").splitlines()
    if not lines or lines[0]!="卷名\t图号\t题名\t图注":
        raise ValueError("Unexpected caption file")
    for line in lines[1:]:
        section, key, title, note = line.split("\t")
        if not title or not note or section not in ROUTES:
            raise ValueError("Incomplete caption "+key)
        if key=="@":
            groups.append((section,title,note,[]))
        elif re.fullmatch("[a-z0-9-]+", key) and key not in seen and groups and groups[-1][0]==section:
            groups[-1][3].append((key,title,note))
            seen.add(key)
        else:
            raise ValueError("Invalid picture slot "+key)
    if [g[0] for g in groups]!=list(ROUTES)[10:] or len(seen)!=103 or not all(g[3] for g in groups):
        raise ValueError("Incomplete photo edition")
    return groups


def campaign_chapters(folder):
    """Campaign photographs. Keep each source image intact, including compact windows."""
    def optional(key,title,note):
        return [(key,title,note)] if (folder/f"v3-{key}.png").is_file() else []
    return [
        ("军伍","石满想站在前头","在舆图按 B，进花名册。上下键换人，左右键转身。先点「交谈」问问三位同乡的志愿，再决定把银币和经验花在谁身上。",[
            ("roster-talk","三个同乡","青禾村出发，先找阿粟。她手上只有木剑和盾。点「问志愿」，听她想当什么兵。"),
            ("roster-wish","骑兵","阿粟想跟骑兵走。点「看装备」回到兵器和衣甲一栏。"),
            ("roster-volunteer","第四个人","在村里花 10 银征了一名民兵。看右边的入队日期和来处，再看看他的木剑。"),
            ("roster-newcomer","新兵开口","这位刚来的士兵也能交谈。在他的花名册上，能找到「调驻封地」和「试穿军械」。"),
            *optional("roster-line-base","四种常装","从「征兵升级」或「军械换装」点开「兵种对照」。四人并排，都按生手计算。点兵种或费用查看详情。"),
            *optional("roster-line-issue","四种契约装","切到契约装，比较同一兵种的生命、护甲和日饷。预览免费，决定换装后再到军械页签约。"),
            ("roster-bow","给他一张弓","有了经验和银币，在花名册里单独把这名民兵升为射手。对照刚才的眉眼，再看手上的弓。"),
            *optional("roster-bow-tactics","射手的战法","选「战法」看射程和开弓时间。贴身遇敌时，这名射手还带着一把木剑。"),
            ("roster-try","先试穿","在军械换装页查看射手的新弓和链甲罩袍。这里列出签约所需的银币、经验，还有每人每日多付的军饷。"),
            ("roster-issued","换发以后","回到花名册，转过身来检查护腕。新装使这名射手的护甲从 2 升到 5，生命从 17 升到 19。"),
            *optional("roster-issued-tactics","再看随身短剑","同一个射手签约以后，近身用的木剑也换成了石剑。"),
            ("roster-infantry-wish","换石满说","选中第二个名字。这次问的是石满自己愿意当什么兵。"),
            ("roster-militia","民兵的行装","木剑、盾、夹棉战袄。看右下角，花 16 银和 8 点经验就能把石满单独升为步兵。"),
            *optional("roster-militia-tactics","先看木盾","点「战法」，看民兵的近战本领。他能举盾自保。"),
            ("roster-infantry","编入步兵","这次只升石满一人，合了他的志愿，士气涨了 3 点。他换上铁剑、宽檐铁盔和链甲罩袍。"),
            *optional("roster-infantry-tactics","步兵能替同伴截刀","再读一次石满的战法。晋升后他在近战中能替同伴截住对手的刀。"),
            ("roster-promoted","再问一次","留在花名册里点「交谈」。石满已经站在队伍前头，回答也跟着换了。"),
            ("roster-profile","军旅记事","从这页能查到他第一天跟随你的地方。还可以回到石满的花名册看换装和晋升。"),
            ("roster-company","一仗归来","队中又招了五个人，石满仍在第二行。右侧已经记下他参战的日子和次数。")
        ]),
        ("点名","第一次点名","军中派出去探路的吴大槐没回来。战报里只计自己的人。按 J 找到待答的「第一次点名」，也可按 U 进「军旅」。这里有两次不同的选择。",[
            ("roster-choices","点名官又念了一遍","留意斥候带回的消息。替吴大槐答到能领三份面包，军粮册上也会留下假账。"),
            *optional("roster-on-roll","先看看自己带的兵","从点名页打开花名册。看完石满的装备，按「返回点名」回去作答。"),
            ("roster-confirm","报亡，并垫抚恤","选第三项，先看要付的 12 银。还没按下「确认执行」，可以退回去再读一遍。"),
            ("roster-answer","小杵的答复","钱袋里从 518 银减到 506 银。声望涨 2 点，士气涨 5 点，选择留在军旅页。"),
            ("career-first-reply","另一回，报阵亡","换一场战役，选「阵亡」。这一次声望涨 1 点，军功涨 2 点。"),
            ("career-journal","翻到那一天","按 J 看军旅年表。那句话和「阵亡」两个字都留了下来，页下还记着当时的余银和部下人数。"),
            ("comrades-roll","从名册到路上","再换一支行军中的队伍。看阿粟的铁盔、肩甲和护腕。"),
            ("comrades-road","站到她面前","从舆图走进实地。阿粟拿着剑盾站在路边，身后是骑兵和马匹。"),
            ("comrades-field","一同出战","按 F5 看阵形。前方已有两名敌人，路旁的骑兵背对镜头，露出赤岭的红披风。")
        ]),
        ("从军","石鹿村的两道军令","这条路从桑禾的托付接起。办完军衣的事，请她同行，在石鹿村报名。第一仗亲自上阵，第二仗交给队伍。",[
            ("thread-oath","再买一份羊毛","花 4 银把一份羊毛留在行囊里。此时还是自由民，带着三个同乡，身上余 219 银。按 J 向赤岭侯国报名。"),
            ("thread-roll","名册外","募兵官问起名字。选择「那就添上，写我的真名」，声望加 1。"),
            ("thread-ambush","粮道伏兵","招六名民兵，补十份面包，身上还余 119 银。算上自己，十个人对上三名伏兵。选「亲自上阵」。"),
            ("thread-formed","九个部下","顺着山坡往下看，盾牌就在眼前。头顶的军令条写着「全军 9」。按 X 冲锋。"),
            ("thread-blades","让他们接敌","队伍已穿过高草。这一仗没有亲自挥剑，九人全数归队，无人负伤。"),
            ("thread-ask","袖里的名字","战后有两处等着答话。先按 P 找桑禾，看她想把什么缝进袖口。"),
            ("thread-letter","手伸直","把早上留下的羊毛交给桑禾，信任涨到 8。下方的同行记写下了这次决定。"),
            ("thread-scouts","还有一件事","再按 J，军籍上是 1 场胜仗、5 点军功。中间一行仍亮着「待答 · 第一次点名」。这次选择报阵亡。"),
            ("thread-deserters","第二天的逃兵团","回石鹿村等一天。四个逃兵拦路，这回选「自动结算」。"),
            ("thread-echo","袖子一翻","再找桑禾，听她提起绣在袖口里的名字。同行记里记着第一场的战损。"),
            ("thread-duty","还差一仗","两战全胜，军功 12，声望 7，余银 239。军阶仍是新兵。升老兵要打满三仗，眼下还差一仗。"),
            ("thread-later","重读第一次点名","重新进世界，按 J 翻军旅年表。第一天的条目里，点名时的选择是「阵亡」。"),
            ("thread-earlier","入营时的真名","再往前翻到《名册外》。右侧还记着当时的自由民身份和余银 219。"),
            ("tales-reunion-salute","走回队伍里","跟随部队进入实地，给桑禾行个礼。她说的还是那句「袖子一翻，就知道该找谁了。」")
        ]),
        ("人物线","在人物簿里见面","舆图按 P，选旅伴或领主。名录里认人，点开后看身前的脸和衣甲。「交谈」和「人物线」可以来回切换。以下是几条不同的路，含章节结果。",[
            ("chapters-yisha-index","先认人","翻到领主名录第二页。名字前标着主将或国主，盾徽标出所属势力。"),
            ("chapters-ruina-talk","与芮娜交谈","见面时先听她说话。左边能追踪军团，右边列出送礼、求援和投军的条件。点上方的「人物线」。"),
            ("chapters-ruina-open","芮娜 · 门牌","在砾丘镇读第一幕。三条路里，这次选「自掏腰包补足」。确认前先看银币够不够。"),
            ("chapters-ruina-reply","八小时后","补了 12 银，在当地待满八小时，再向芮娜复命。交情从 15 到 17，左边能重读第一则往事。"),
            ("chapters-yisha-open","伊莎 · 代笔","日轮城里有两份王令。三项答复都在下方，这一次选第二项。"),
            ("chapters-yisha-reply","铜井村","把王令带到铜井村后复命。伊莎的回话提到了村里的人。左下角又有了下一处去向。"),
            ("chapters-sanghe-open","桑禾 · 袖口","战后的同行记之外，桑禾还有自己的四章往事。这一页在白桦驿打开。"),
            ("chapters-sanghe-records","再读第四则","点「往事」，翻到《第十七件》。这次答了什么、后来怎样，都在同一页里。"),
            ("reunions-ferry","老温的去处","这条路上，老温退役后留在白石渡。在渡口打开人物簿，能点「步行相见」。"),
            ("reunions-ferry-routes","离开白石渡","人到了青禾村，再看老温那一页。按钮换成了「舆图定位」和「去白石渡」。"),
            ("reunions-anvil","布岑的沉默","在这条结局里，布岑还在队中。打开交谈页，答话处只有省略号。"),
            ("reunions-tracks-story","苔雁留下的脚印","这一页成了手记。人已辞别，画面里只剩一串脚印。"),
            ("reunions-tracks-history","先前走过的路","点「往事 4」，仍能翻到第一天选的那条路。长篇手记还能往下翻。"),
            ("reunions-envoy-1","弥罗 · 第一句","换到白石渡的议和桌。弥罗担任通译，眼前是河誓的使者。下方可选「磨平」或「留棱角」。"),
            ("reunions-envoy-2","第二句","轮到暮砧的使者。看桌边抬起的那只手，再决定怎么译。"),
            ("reunions-envoy-3","第三句","河誓的使者坐了下来。这回谈的是税和粮。点左边的「往事」，还能查到弥罗自己的经历。"),
            ("reunions-agreement","成约","三句话都选了「磨平」。四个小时后，议和的结果落进第四则往事。此约停战 30 日。")
        ]),
        ("驻防","谁还在队里","八张实拍来自同一个测试存档。沿花名册调防和召回，换一位同行者，再看负伤、离队后的装备与军饷。",[
            ("repost-wen","水路官与随军名单","老温已任水路官，名片显示行军速度提高 15%。将一名普通部下调驻封地。"),
            ("repost-posted","驻地供养","调出的士兵进入驻防册，生命与护甲按驻地常装显示。钱袋上少了随军日饷，封地多了驻军支出。"),
            ("repost-invite","换一位旅伴","在人物簿邀请乌岱。老温的去向和交情留在原来的存档里。"),
            ("repost-returned","从驻地召回","回到旧部页召回，选中的仍是调出的同一人。看上方名片，随军者已是乌岱。"),
            ("repost-messenger","传令长","点击军伍里的名片。人物簿也跟着打开乌岱，能查到协防的本领。"),
            ("repost-archive","离队的石英","另一个新兵在低士气时离开。旧部页保留他走时的装备，再给民兵换装也不会修改这份记录。"),
            ("repost-ordinary","医帐里的陶川","普通伤兵留下兵额，休养期间不支军饷。医师治疗每人 9 银。"),
            ("repost-comrade","石满的归队日","同样负伤，石满仍领军饷，要等到归队的日子。")
        ]),
        ("重逢","他们如何看你带兵","前八幅分别在不同身份、地点与日期的测试场景中拍摄。最后四幅连续读同一份桑禾第四章存档，保留了第一战的记录。",[
            ("growth-invite-0","桑禾 · 未任军职","托付已经办完，桑禾想与你一道出门。"),
            ("growth-senior-1","老温 · 将军的邀约","将军来请老温上路，他仍要确认船上由谁掌舵。"),
            ("growth-command-2","苔雁 · 队正","苔雁同行时，升任队正，听她谈脚印。"),
            ("growth-general-3","布岑 · 将军","升为将军后问问布岑。这次他仍愿意开口。另一条路上的沉默可在人物线一卷看到。"),
            ("growth-home-4","赫娅 · 白炬关","晋升已过七天。赫娅又站在熟悉的路上。"),
            ("growth-crown-5","弥罗 · 称呼","先认识弥罗，再登上王位。听听译员怎么称呼你。"),
            ("growth-general-6","泽娜 · 将军","泽娜谈的是高处能看见的东西。此处使用 F7 切换后的宋体。"),
            ("growth-home-7","乌岱 · 大角城","旅伴随队回到自己的故乡，话题也换了。"),
            ("growth-wounded","同一份战役 · 石鹿村","读完桑禾四章，队伍里还有一名伤员。她先说怎样拆线。"),
            ("growth-crowned","请医师用掉 9 银","治好唯一伤员后，桑禾注意到了王袍的袖口。看上方的兵力与银币。"),
            ("growth-eighth","第八天","加冕已过七天。第四章的近况回到了交谈页。"),
            ("growth-reunion","回青禾村","同一位桑禾随队回乡。下面的同行记仍然保留第一次参战和当时的答复。")
        ]),
        ("现场","从签约到回城","各场从对应任务开始，互为独立分支。按场景提示查证、调兵或撤离。图中含任务结局。",[
            *optional("mission-yard","三处油堆","抵达木场，任务条列出要做的事。站在目标附近按 R 处理。"),
            *optional("mission-oil","下一处","完成一处之后继续寻找，进度跟着队伍走。"),
            *optional("mission-report","交战之后","胜负以目标进度为准，名册中的负伤另行处理。"),
            *optional("mission-bell","警钟","换到另一处战场。这里要挨家叫醒居民。"),
            *optional("mission-crossing","两军合击","先等大地图上的军团抵达，合击才会开始。"),
            ("saga-122-ledger-1","老温 · 渡账","在渡口查证。现场证据与事后签字属于同一件事。"),
            *optional("saga-captured-122-return","被擒之后","换到被巡夜人拿住的分支。查阅下方的渡账誊抄结果。"),
            ("saga-232-memory-2","苔雁 · 驿站","跟着人物任务到现场查证。这里的操作和军团野战不同。"),
            ("saga-423-grain-1","赫娅 · 仓内","进入仓内辨认粮袋。接近目标后看上方的操作提示。"),
            ("saga-441-keys","交出钥匙","这里的交付时机和关隘归属会留在记录里。"),
            ("saga-721-fork","乌岱 · 追踪","走到岔口，辨认下一段路。"),
            ("saga-721-saddle","鞍布","继续追踪。按现场提示检查证物。"),
            ("saga-721-return","回到舆图","这一趟用了八小时，底栏保留任务本身的回报。")
        ]),
        ("驿信","签字前，问问弥罗","完成弥罗第一章，带他同行，在舆图打开「差事」。这封从双桅镇送到砾丘镇的信，限三天，酬金 80 银。两次送信，差在什么时候问。",[
            ("dispatch-gist","先听大意","弥罗择言译，只说了大意。「接下委托」旁边还有一个「问原话」。"),
            ("dispatch-unsealed","先问，再接","问一句不花银币和时间。这次才知道信纸已经受潮，签条能提前注明。"),
            ("dispatch-signed","按时送到，付全额","接下委托后，条款已经写定。按右侧的「前往砾丘镇」启程。"),
            ("dispatch-late","先接，再补问","同一封信，换个顺序。补问也能听到原话，可这张签条没注明受潮，送到只付 40 银。"),
            ("dispatch-receipt","收信人的回话","到砾丘镇，余银从 6055 到 6095，声望从 74 到 77。收信人的话还留在底栏。"),
            ("dispatch-literal","另一种译法","若第一章选了照原话念，签字前就能看见受潮的条款。图里还没有按下「接下委托」。")
        ]),
        ("天下","从战报到军令","舆图按 U。先看战线和消息，再到政务里看执政者、目标和粮草。以下几场战役，身份与辖地各不相同。",[
            ("council-front","战线","白桦驿的事牵涉赤岭侯国与银杉王廷。点「参与」，先看自己能做什么和还剩几天。"),
            ("council-actions","还有两天","画面下方最后一项写着所需身份。能否出面，要看当前身份和局势。"),
            ("council-dispatch","消息传到时","这条消息来自第 8 日，到第 13 日才送达。看日期，再决定是否赶去。"),
            ("council-policy","谁在执政","切到「政务」，点赤岭侯国。奥德里克的名字下方列出军粮、兵力和作战目标。"),
            ("writs-general-before","将军调度本军","点「本军调度」，核对军团。这里是芮娜军团，当前威望 15。"),
            ("writs-general-seal","破袭白桦驿","签字前再看一眼。目标是白桦驿，代价是 5 点威望。"),
            ("writs-general-after","下令以后","威望还剩 10。右侧列出的目标、领军人和出发日期都能核对。"),
            ("writs-king-before","君主调度全国","另一局已经建立金穗王国。看调度对象，写的是「全国军团」，当前命令为固守。"),
            ("writs-king-seal","让军团歇一歇","此处确认的是全国军团休整七天，花费 5 点威望。"),
            ("writs-king-after","休整","命令生效后，左侧「本军调度」下方从「固守」换成了「休整」。"),
            ("council-accord","盟约","翻到「冠石」。献石和强取分列，下面还有各国、各地的盟约事项。")
        ]),
        ("年表","从青禾村到金穗王国","同一场战役的二十二天，从初始钱粮起步。23 场胜仗都用自动结算，军籍里有 8 次攻守城及远征。想看早期选择的细节，请翻「点名」「军伍」两卷。含剧情结果。",[
            ("life-origins","第一天的清晨","青禾村，三个同乡、十个面包、两百银。点开「军旅」，先听石满、阿粟和小杵商量去处。"),
            ("life-promise","名册外","这一次也让募兵官添上真名。进入赤岭侯国军籍时，身上还有 200 银。"),
            ("life-roll","第一次点名","第一场胜仗以后，点名官念到吴大槐。这局选了「阵亡」。点名正文与三项选择可在「点名」卷细读。"),
            ("life-veteran","第三天 · 空位","三战过后，军功够了。读完传令兵和石满的话，这回花 12 银雇人断后，随后升为老兵。"),
            ("life-squad","第六天 · 十人九粮","阿粟数了三遍。第六场仗打完，选择「九份，十个人分」，接着升到队正。"),
            ("life-orders","第十一天 · 两道命令","传令兵带来两个印。这一局第十一战后军功到 60，办完这件事，升任校尉。"),
            ("life-cheers","第十七天 · 欢呼","十七场胜仗，士兵喊的是将军。这次选择「举手接受」。"),
            ("life-general","将军的军籍","按 J，军功 92，声望 53。下方是请求授封的入口。"),
            ("life-fief","一块封地","在石鹿村受封。捐出 720 银军费，选择免役四周，余下 809 银。"),
            ("life-banner","第二十二天 · 扯旗","已在石鹿村修过工事，现在到砾丘镇举义。打开军旅页，听小杵问旗上的字。"),
            ("life-siege","砾丘镇城下","撞车备好。算上自己，26 人对 17 人。第 23 场胜仗打完，手里有了石鹿村和砾丘镇。"),
            ("life-founding","建国","向城里调入守军，回到「政务」核对银币和军粮。选定的王庭在砾丘镇。"),
            ("life-coronation","冠石","回到「军旅」，小杵提起当初那本名册。这次选「自己戴上」。此时身上还有 882 银。"),
            ("life-first-law","第一道法令","按 U 回到政务。在新王国里，第一道法令还等着签字。"),
            ("life-decree","免渡税","这道法令让贸易增加 15%，税收减少 15%。重新打开「现行法令」，仍能查到生效的条款。"),
            ("life-country","金穗王国的国书","建国之后，邻国是否承认另算。这里列出八国各自的态度。"),
            ("life-annals","发出战书","花 120 银与赤岭侯国议和，随后重新宣战。年表把两次决定分别记下。"),
            ("life-king","第二十二日的军籍","君主，历战 23，军功 127，声望 74，余银 762。三名同乡仍在队里。"),
            ("life-memory","再念一次名字","翻回「军旅」末页，找到第一天的《第一次点名》。当初的答复和小杵的话都在。"),
            ("life-armour","旧人换新甲","按 I 查看行装。金叶王冠和金边御甲已经穿在身上。")
        ]),
    ]


# Each entry identifies an in-game screenshot made by a driver in tools/smoke.
CHAPTERS=[
    ("风帆港","顺着南门走到海边","碧湾商邦的港城沿海而建。城门、库房、卸货吊臂和三桅船由真实方块组成。",[
        ("harbour-gate","港区第一眼","从内城出发，沿石路下行。往前看，最高的一面主帆上有商邦纹章。"),
        ("harbour-pier","走上栈桥","吊臂横在左手。木板通向跳板，码头边的梯子一直延伸到水下。"),
        ("harbour-deck","登船","从广场一路步行上甲板。这里不能挖船板，也不能任意堵住跳板。"),
        ("harbour-bay","整座港湾","从海上看坡道和城墙的关系。按 M 回到舆图，行军仍以陆路为准。")
    ]),
    ("人物","袖口的红线","在 P 人物簿里找到桑禾，亲自走进青禾村和她说话。以下记录了一次送还军装的选择，包含任务结果。",[
        ("sleeve","风磨下的缝衣娘","人物在地图上有去处，进到村里就能找到她。"),
        *exchange("first","初次见面","走到跟前，行一个抚胸礼。她先看见的是你袖口那根红线。"),
        ("red-thread","十七件军衣","一条路去查账册，另一条路送衣回乡。"),
        *exchange("parcel","军衣收好了","接下委托后第一次回村。同一个手势，她惦记起包裹里的军衣。"),
        ("travel-task","同行的路","接下委托后留意行程、货物和期限。"),
        ("testimony","藏在里子的线头","到了石鹿村，听听老人是怎样认出军衣的。"),
        *exchange("hearing","还缺个主意","羊毛已经交出去了。她歪了歪头，等你决定军衣的事。"),
        ("verdict","回到旧案","钱和证词摆在一起。你能决定留下什么。"),
        *exchange("road","又见面了","作出选择，请她随军，再到石鹿村行一次礼。这次她提到了三截红线。队里若有伤兵，她会先惦记伤员。"),
        ("road-talk","此后的日子","桑禾入队。粮食充足时，她每天能多治好一名伤兵。"),
        ("service-camp","芮娜的军团","安排芮娜在青禾村等候。穿过市集，军团与缝衣娘都在，原有的托付仍由你保管。"),
        ("service-march","回到队列","回图按空格。底栏写着军团的去向，军团照原定路线开拔。"),
        ("peer","旧照 · 领主私谒","早期的领主交谈页使用画师肖像。现在可到「人物线」卷看芮娜与伊莎的三维交谈。"),
        ("roster","旧照 · 各有去处","旧名录里已有十六位领主的相貌、所属国纹章和当前动向。")
    ]),
    ("街巷","从开市到收摊","在同一座村庄，先去街头听人说话，再看午间的饭点和夜里的岗哨。",[
        ("civic-call","街上有人开口","靠近摊位，话从说话的人头顶传来。"),
        ("civic-answer","街坊接话","说完的人停下，另一人接过话头。"),
        ("civic-noon","正午","有人停工吃饭，岗哨仍有人值守。"),
        ("civic-lunch","歇一会儿","忙了半天，街上的手艺人会放下工具、拿出面包。"),
        ("civic-night","夜巡","夜里散市，只有路灯和巡逻的脚步声留在街头。")
    ]),
    ("远关","新国度的八座城","从白炬关的雪坡走到琥砂王庭，再折向南岸。城墙按每段地面高度设基，门楼和街道有各自的起伏。",[
        ("rampart-24-0","白炬关","雪境的城墙适应山地和关口。"),
        ("district-25-1","霜镜城","高处的尖顶和旗幡可以用来认路。"),
        ("borough-30-2","风帆港","越过镇内街巷才是码头。"),
        ("street-31-3","青釉城","商邦沿用当地的屋面、木柱与石基。"),
        ("district-36-4","琥珀关","关内的拱门与圆顶。"),
        ("borough-37-5","日轮城","从高处看街区、塔楼和城心的高差。"),
        ("keep-42-6","大角城","林原诸部的城标。"),
        ("rampart-43-7","红栎寨","顺着垛口找一条通向高处的路。")
    ]),
    ("城与山","从城门到街巷","先看守卫的身高，再沿台阶走进市集。赤脊镇的街道相差 17 格，雾峡堡的墙基相差 31 格。",[
        ("keep-1-0","赤脊镇北门","士兵高约 1.85 格。墙头步道高出脚下地面 14 格，正门塔身有 24 格，上面还有屋顶和旗杆。"),
        ("street-1-0","沿街上坡","主街随坡抬起。石梯接通坡口，两侧房屋分别以自己的门槛定地基。"),
        ("approach-1","飞临谷口","前墙已经加载为方块。远处的高塔、民宅和林地先显示简化外形。"),
        ("borough-8-3","雾峡堡的四个街区","领主大厅先占高处。院落、屋脊与次街受坡度和出入口影响。四周八道登城梯可通往城头。"),
        ("district-15-6","荒钟堡","钟楼在内墙边升起，背后能看到顺墙折上去的石阶。"),
        ("district-4-4","双桅镇","各城有自己的地标。走到帆影附近，能找到当地军械商。"),
        ("harvest","青禾村外","大麦与亚麻沿较缓的坡面分布，靠近驿道时留出通路。"),
        ("parish-6","牧风村的雪线","山路到这里仍可通行。过了适耕高度，农田让位给覆雪的针叶树和冬柴。")
    ]),
    ("舆图","沿着商路走","按 M 展开行军图，V 切换沙盘，Q 和 E 转向。左键看实地，右键命令大队启程。",[
        ("map-pixel","八国总图","默认使用 Minecraft 像素字。不同底色代表当地的占领者。"),
        ("map-serif","另一种读法","按 F7 在本次游戏中切换到宋体。"),
        ("gazetteer","问路与问价","按 G 进入风土页。商机以当前银钱、可用载重与逐件成交价估算。"),
        ("diplomacy","诸国之间","军团的意图和现时的敌友关系会随战局改变。"),
        ("raised","抬起沙盘","高低起伏与步行世界共用同一份地形数据。"),
        ("turned","转向后看河谷","每次旋转九十度。转向后仍可点选山麓、城镇和军团。"),
        ("bridge","渡河","桥位与行军路线一致。远方察看不改变部队和钱粮的位置。"),
        ("mouse-local","带着队伍走","左键点自己的标记来到青禾村。左上角显示「随军」，走过的路会记在舆图上。"),
        ("mouse-remote","先去远处看看","左键点远处后，画面标为「远眺」。脚下有了新的坐标，部队仍留在原地。"),
        ("roadside-0","村口","实际抵达后可找商人、募兵官或驿使交谈。按 M 回图。"),
        ("buy","市集里的算盘","先留出回程口粮。买卖时要看当地存量、市场余银和下一站的收购价。")
    ]),
    ("行装","认出自己的队伍","按 I 检视个人行装。军伍页为整种兵员换发军械，随后每一天都要支付额外军饷。",[
        ("military","北门列队","一排人站在门口，可以从衣服、甲片、箭袋、盾牌和盔顶分清兵种。"),
        ("court-lords","西境将领","第一批八位领主的列队。全部十六位领主和八位旅伴见卷首动作别册。"),
        ("dress-linen","素麻短衣","同一个人、同一处门前，依次换上六种搭配。短衣、行脚鞋和皮带合计 0 点护甲。"),
        ("dress-quilt","夹棉战袄","配绗缝软帽和高筒皮靴。皮带束住下摆，上阵时有 5 点护甲。"),
        ("dress-mail","链甲罩袍","宽檐铁盔挡住头顶，链甲从罩袍下露出。配铁片护胫共 11 点护甲。"),
        ("dress-scales","铜钉札甲","鼻梁加上护条。肩、胸、腹都有分层的甲片，整套 14 点护甲。"),
        ("dress-plate","分片板甲","面甲、肩甲和板甲战靴遮住更多部位。这套有 19 点护甲。"),
        ("dress-royal","金边御甲","同样的战靴和大氅，换上金叶王冠与金边御甲。王冠露出面孔，整套 18 点护甲。"),
        ("back-plate","军中披风","转身看盔顶、肩甲和披风。下摆针脚的颜色，和当初袖口的红线一样。"),
        ("back-royal","王旗下的大氅","城门依旧悬着红旗，披风已经换成金色。衣甲由角色的装备和归属决定。"),
        ("hand-linen","从自己的眼睛看出去","赤脊镇北门。右手露在素麻袖口外，腕上皮带绕着一圈旧红线。远眺时能看到自己的衣甲和城门守军。"),
        ("left-plate","换手，也换甲","同一处门前，改用左手。手背、金属腕甲和袖口的金边随身甲一起更换。"),
        ("road-plate","板甲上身","头盔、身甲、护胫、披挂与兵刃分开选择。转动人物可以检查肩甲和背面。"),
        ("road-ash-lance","持枪","换上骑枪后，试装人偶与真正上阵的角色使用同一种装备。"),
        ("issue","旧照 · 全队换发","早期军伍页里的军械契约。现在可按 B 进「军械换装」，先试穿再签约。"),
        ("shields-1","三面盾牌","赤岭、河誓、银杉。竖起盾，看看盾上的枪头、河道和杉树。"),
        ("shields-2","铁砧、雪晶与帆","暮砧、霜隘、碧湾。交战时只露出半面盾，也能从配色看出阵营。"),
        ("shields-3","王旗下","琥砂、枫原和自立的金穗王国。最后一面盾用玩家王国的纹章。"),
        ("steeds-1","列骑","换到马背再看看前三国。坐骑的毛色和斑纹在编队时就已经确定。"),
        ("steeds-2","并辔","从侧前方举盾，能看到马身的宽度、缰绳和靴子。"),
        ("steeds-3","金穗骑手","和刚才的步阵一样，骑手身上的颜色从头到脚都随所属势力。"),
        ("casualties","旧照 · 伤兵和俘虏","早期军伍页的伤俘记录。现在按 B 进「伤兵俘虏」，查看医帐和俘房。")
    ]),
    ("战场","同一座门，两种处境","在上方查看战力、倒计时与当前军令。H 选兵，G 换令，Z 结盾墙，X 发动冲锋。",[
        ("drill-charge-wide","先锋压上","同一片坡地，同样的两军。步兵向前封住正面，骑兵越过队列，开始接敌。"),
        ("drill-screen-wide","掩护阵","先用前排掩护弓手，随后步兵开始推进。对照前一张图里步兵与骑兵的间隔。"),
        ("drill-hook-wide","绕到侧翼","双方骑兵离开本阵，尝试从两侧包抄。步兵留在中路。"),
        ("drill-reserve-wide","守将观望","改由守将用兵。预备队仍守着开阵的位置。第一批敌骑迫近后，前排步卒会自行接敌。"),
        ("arms-horse","人马整队","上排我军人数含自己。下排显示当前选择的兵种和可以指挥的人数。"),
        ("lance-high","起跑之前","上阵前按 I，在兵刃栏购入骑枪并装备。上马时握住枪杆，枪尖朝上。"),
        ("lance-low","长枪放平","在同一条路上加速。直行超过五格，枪尖已经对准前方的靶兵。"),
        ("lance-run","骑枪就绪","右键上马，直行五格。军令条变绿后，先把马头对准目标，再按 R。"),
        ("brace-active","架枪中","看到两枚金色枪尖后继续直行。约 0.8 秒内贴近，枪尖会刺向前方一名对手。无需再点左键。"),
        ("arms-ram","护送撞车","攻方跟紧撞车推进。门楼木廊和城墙上都有守军，接近北门时尤为危险。"),
        ("defence-watch","门上守望","换到守方，在外挑木廊观察撞车。射程合适时可按 R 投石。"),
        ("arms-inner","门洞之战","破门后夺取金色地徽。上方显示在场双方人数，占领进度会随争夺变化。"),
        ("keep-1-1","易主后的金旗","同一座赤脊镇。换了驻军又增建工事后，门楼和旗帜随之改变。"),
        ("keep-1-2","旧地再易手","换一位领主，纹章与旗色一起变，石墙和山势留在原处。")
    ])
]


STYLE="""
*{box-sizing:border-box}html{scroll-padding-top:1rem}body{margin:0;color:#342a21;background:#efe6d2;font:17px/1.78 "Noto Serif SC","Songti SC",SimSun,serif}body:has(dialog[open]){overflow:hidden}
a{color:inherit}#top{background:#221e19;color:#fff1d0;border-bottom:4px double #b59057}
.wrap,main,footer{width:min(92%,1272px);margin:auto}
.wrap{padding:34px 0 23px}.kicker,.number,small{font:600 12px/1.7 system-ui,sans-serif;letter-spacing:.14em}
.kicker{display:flex;justify-content:space-between;flex-wrap:wrap;color:#d2b37e}
h1,h2,figure,p{margin:0}h1{font-size:clamp(38px,5vw,72px);line-height:1.45;letter-spacing:.11em;margin:14px 0}
h1 span{font-weight:400;color:#ddc191;font-size:.38em;display:inline-block;letter-spacing:.25em}
nav,.line{display:flex;align-items:baseline;gap:clamp(13px,3.6vw,57px);flex-wrap:wrap}
nav{column-gap:clamp(12px,2.35vw,41px);padding-top:15px;border-top:1px solid #5d4d39;font-weight:bold}
nav a,.line a{text-decoration:none}nav a:hover,.line a:hover{text-decoration:underline;text-underline-offset:.3em}
nav a{color:#f0dfb9}nav a:hover{color:white}nav small{margin-left:auto;color:#d2b37e;font-weight:400;letter-spacing:.03em}
nav.routes{padding-block:12px;column-gap:1em;justify-content:space-between;font-size:clamp(16px,1.55vw,21px)}
.routes a{color:#ffe5ad;white-space:nowrap}
.routes kbd{font:normal .8em Georgia,serif;margin-right:.4em;color:#e1c181}
.routes+nav{font-size:15px;gap:5px 1.4em;font-weight:normal}
.first{font-size:16px;margin:22px 0 0;border-block:1px solid #a68b60;padding:12px 0;line-height:1.8}
.first summary{cursor:pointer;font-weight:bold;letter-spacing:.06em;color:#6e3626}
.road{display:grid;gap:1.5em;grid-template-columns:repeat(3,minmax(0,1fr));padding:12px 0}
.road h3{margin:0 0 3px;color:#87401c;font-size:18px}
.road p{margin:0}.road a{color:#78371e}
@media(max-width:760px){.road{grid-template-columns:1fr;gap:.8em}}
.cover{margin-top:26px}.cover img{height:clamp(245px,49vw,660px);object-fit:cover;object-position:50% 64%}
.cover figcaption{display:flex;align-items:baseline;flex-wrap:wrap;column-gap:1.1em}
section{padding:42px 0 10px}section .line{border-top:1px solid #93714b;padding-top:15px;gap:1.2em}
.number{color:#7c3326;font-size:14px}h2{font-size:clamp(24px,3.3vw,40px);line-height:1.4;letter-spacing:.08em}
.line a{margin-left:auto;color:#7f532f;font-size:14px}section p{max-width:50em;margin:10px 0 21px;color:#624b37}
.grid{display:grid;gap:24px 28px;grid-template-columns:repeat(2,minmax(0,1fr))}
.shot{display:block;cursor:zoom-in;box-shadow:0 3px 9px #48250920;outline:1px solid #5b3a2266;outline-offset:-1px}
.shot:focus-visible,.shot:hover{outline:3px solid #9e692b;outline-offset:2px}
figure img{display:block;width:100%;height:auto;aspect-ratio:auto 8/5;background:#574b39}
figure.compact img{aspect-ratio:auto 4/3}
.grid{align-items:start}.grid figure{min-width:0}
figcaption{font-size:15px;line-height:1.7;padding-top:10px;color:#5c4936}
figcaption b{display:block;font-size:20px;letter-spacing:.06em;color:#422519}b i{font:normal 14px Georgia,serif;font-variant-numeric:oldstyle-nums;color:#913c2d;letter-spacing:.08em;margin-right:.9em}
footer{border-top:3px double #8c6e47;margin-top:38px;padding:18px 0 40px;font-size:14px;color:#5e4b39}
dialog{color:#f5e9cd;background:#221d17;border:1px solid #a27c45;padding:10px;max-width:98vw;max-height:98vh}
dialog::backdrop{background:#120f0cef}
dialog img{display:block;margin:auto;max-width:93vw;max-height:calc(95vh - 95px);height:auto}
.controls{margin-top:8px;display:flex;gap:12px;align-items:center}button{color:inherit;font:inherit;background:#32281c;border:1px solid #886940;cursor:pointer;padding:1px 12px}button:hover{background:#61482c}#caption{flex:1;text-align:center;font-size:15px}#full{font-size:14px;color:#dfbd81}
@media(max-width:740px){body{font-size:16px}.grid{grid-template-columns:1fr}.wrap{padding-top:20px}h1 span{display:block}nav small{display:none}nav{display:grid;grid-template-columns:repeat(6,minmax(0,1fr));gap:8px 4px;font-size:clamp(13px,3.8vw,16px)}nav a{text-align:center;white-space:nowrap}.controls{gap:6px}button{padding:2px 8px}#caption{font-size:14px}.line{gap:.65em}section{padding-top:29px}.cover img{height:auto}}
@media print{.grid{gap:12px}figure{break-inside:avoid}nav,.line a{display:none}}
@media(max-width:970px){nav.routes{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));text-align:center;gap:9px 4px}}
@media(max-width:740px){.routes+nav{grid-template-columns:repeat(6,minmax(0,1fr));font-size:clamp(13px,3.6vw,16px);gap:7px 3px}}
@media(max-width:470px){nav.routes{font-size:clamp(13px,3.7vw,16px)}.routes kbd{margin-right:.22em}}
"""
SCRIPT="""
const shots=[...document.querySelectorAll('.shot')], panel=document.querySelector('dialog');
let current=0;
function flip(next) {
  current=(next+shots.length)%shots.length;
  const item=shots[current], title=item.querySelector('img').alt, image=document.getElementById('photo');
  image.src=item.href;
  image.alt=title;
  document.getElementById('caption').textContent=(current+1)+' / '+shots.length+'　'+title;
  document.getElementById('full').href=item.href;
}
if(typeof panel.showModal==='function'){
  shots.forEach((item,index)=>item.addEventListener('click',event=>{
    if(event.ctrlKey||event.metaKey||event.shiftKey||event.altKey)return;
    event.preventDefault(); flip(index); panel.showModal();
  }));
  document.getElementById('prev').onclick=()=>flip(current-1);
  document.getElementById('next').onclick=()=>flip(current+1);
  document.getElementById('back').onclick=()=>panel.close();
  panel.onkeydown=event=>{
    if(event.key==='ArrowRight')flip(current+1);
    if(event.key==='ArrowLeft')flip(current-1);
  };
  panel.addEventListener('click',event=>{
    if(event.target!==panel)return;
    const r=panel.getBoundingClientRect();
    if(event.clientX<r.left||event.clientX>r.right||event.clientY<r.top||event.clientY>r.bottom)panel.close();
  });
}
"""



# These images are the actual 3D poses, sampled once every three game ticks.
CAST = [
    "赫罗　·　灰帆·莫德　·　芮娜　·　奥德里克",
    "老狮·格兰　·　斐里斯　·　乌尔夫　·　伊蕾娜",
    "老陶·安瑟　·　芙岚　·　铎林　·　玛蕾克",
    "阿莉芙　·　托岚　·　伊莎　·　萨弥尔",
    "布岑　·　苔雁　·　老温　·　桑禾",
    "乌岱　·　泽娜　·　弥罗　·　赫娅",
]
FOREIGN={}
CURRENT=set()
VINTAGE={}
def setup(args):
    def scene(group, entry):
        key,title,note=entry
        if not re.fullmatch(r"[a-zA-Z0-9_-]+",key):
            raise ValueError(f"Expected a capture name, got {key!r}")
        foreign_key=group+"-"+key
        folder=getattr(args,group)
        FOREIGN[foreign_key]=folder/(key+".png")
        if group in VINTAGE:
            title="〔"+VINTAGE[group]+"〕"+title
        return foreign_key,title,note
    front=("harbour-light","南风入港","从风帆港南门向海边走。眼前的商船可以直接登上去。")
    added=[]
    if args.tour:
        front=scene("tour",("tide-amber","晚风过桅杆","风帆港，日落前。日影随行军图上的时辰移动。拍摄时使用 Unbound 光影和高处相机。"))
        added.extend(scene("tour",entry) for entry in [
            ("tide-charts","暮色中的艉舱","只开 Unbound。下一步可以到对照栏查看安装新材质后的舱内灯火。"),
            ("tower-approach","晨光里的赤脊镇","从门外看旗帜的高度。墙门两侧是值守的卫兵。"),
            ("ridge-set","雾里的高墙","雾峡堡从高处一直修到谷底。把两座旗塔当作参照，顺着城墙可以看到两边越走越远的高差。"),
            ("tower-court","城墙之内","相机升至城头，看坊巷如何顺着山势铺开。"),
            ("tower-evening","守到黄昏","同一处城门。夕阳沉下去以后，门楼和木廊上的灯才显得亮。"),
            ("tide-sail","晨潮","南门外是吊臂、灯楼和停船的栈桥。"),
            ("tide-city","从海上回望","商船、码头、集市和城墙都在同一片地形上。"),
            ("tide-night","灯火初上","同一个角度，战役时钟走到夜里。"),
            ("tide-lamps","收摊以后","原路走回城去。沿栈桥的灯火可以一直找到南边的城门。")
        ])
    if args.epic:
        added.extend(scene("epic",entry) for entry in [
            ("formal-foot","市集初醒","晨光照过青禾村的帐篷。演示世界里，村子靠着雪线。"),
            ("salute","出阵前","Epic Fight 配 Unbound。玩家手持骑枪，队伍正从林边赶来。"),
            ("thrust-69","收盾","城下的第一支箭已经射到。调整盾面，为接下来的刺击腾出位置。"),
            ("company","赤脊镇外","站在盾牌后，等对方冲出城门下的晨雾。这张是选择重甲与长枪时的预览。"),
            (args.epic_action,"步卒接战","面甲、护臂和披风随玩家骨骼一起转动。近战命中与还击在服务端判定。")
        ])
    if args.better:
        added.extend(scene("better",entry) for entry in [
            ("formal-foot","另一种晨光","改用 Reimagined，看同一处村庄里的人物和门楼。"),
            ("salute","另一身手","Better Combat 配 Reimagined。玩家仍用同一把骑枪和同一批甲片。"),
            ("thrust-74","出枪","枪尖伸过盾面。与前一张图相比，手臂、腰部和盾的角度一起变了。"),
            ("company","阵列之前","在相同位置改用 Reimagined，观察树林下的阴影和远方的门楼。"),
            (args.better_action,"接敌","士兵继续使用自己的出招、举盾和避让动作。")
        ])
    if args.fast:
        added.extend(scene("fast",entry) for entry in [
            ("salute","轻装上路","这组使用原版玩家动作和 Embeddium，保留同一套盔甲与兵刃。"),
            ("company","原版天光","相同的时间、同一扇城门。关闭光影也能从盾徽、甲片和披风分清来人。")
        ])
    for code,method in (("saddle","Epic Fight"),("reins","Better Combat")):
        if getattr(args,code):
            added.extend(scene(code,entry) for entry in [
                ("mounted-high","马背上的起手",f"{method}。在演练场上，从侧面观察停止时的兵刃、马鞍与披风。"),
                ("mounted-low","驰马向前",f"{method}。在同一段路上全速跑过五格，观察骑枪和马头的相对位置。")
            ])
    if args.flax and args.tour:
        added.insert(0,front)
    if added:
        CHAPTERS.insert(0,("光影","天光与战阵","本组使用两套光影和一组原版天光。骑乘侧拍另用暮铁与亚麻。各组近战都从同一处林边列队，使用相同的军械、阵容和开战位置。",added))
    if all((SHOTS/f"v3-colours-{n}.png").is_file() for n in range(9)):
        flags=[
            ("赤岭侯国","赤脊镇北门。赤底金枪，翼形护手。"),
            ("河誓同盟","双桅镇东门。两条支流在白色的主河道汇合。"),
            ("银杉王廷","雾峡堡西门。三层杉枝，树冠留出斧刻般的缺口。"),
            ("暮砧公国","荒钟堡南门，两柄铁锤交在砧台上方。"),
            ("霜隘公国","白炬关北门。浅蓝底上的雪晶带着深色镶边。"),
            ("碧湾商邦","风帆港东门。金帆和白帆的下方有两道浪花。"),
            ("琥砂王庭","琥珀关西门。十二道日芒围着一颗黑日。"),
            ("枫原诸部","大角城南门，分叉的鹿角向两旁展开。"),
            ("金穗王国","同一座赤脊镇改归玩家统治。金穗下方，亚麻补丁缝着一根旧红线。")
        ]
        CHAPTERS.insert(0,("城旗","从赤岭到金穗","九幅均为基础版原图。走上城头，施政者的旗帜会随城池易主而更换，旁边的民居和摊棚保留原有风貌。",
                          [(f"colours-{n}",title,note) for n,(title,note) in enumerate(flags)]))
    faces=[]
    if args.before:
        faces.append(scene("before",("roster-0-3","旧照 · 镇上","0.3.2 的普通居民。可以用对照栏比较眼型和轮廓。")))
        faces.append(scene("before",("roster-24-3","旧照 · 旅伴","0.3.2 的四位旅伴。使用同一套暮铁与亚麻及 Unbound 光影。")))
    if args.faces:
        for n,first in enumerate((8,12,16,20,24,28)):
            group=["岭上与河畔","霜林与铁砧","群山与帆影","沙海与林原","四位故人","四方来客"][n]
            note="自左向右为"+"、".join(reversed(CAST[n].split("　·　")))+"。"
            faces.append(scene("faces",(f"roster-{first}-3",group,note)))
        faces.extend(scene("faces",row) for row in [
            ("roster-0-3","镇上的面孔","四种预设的眉眼、鬓角与胡型。给镇民穿上相同的工作服，便于看面孔。"),
            ("roster-4-3","同一条街","另外四张预设脸。和上一组一样是一身工作服。"),
            ("roster-24-5","走开两步","相机离队列五格，观察头巾、软帽和围裙的轮廓。")
        ])
        for key,title,note in [
            ("roster-32-3","手艺人","按工位生成的四位居民。相同的战役种子、地点和工位会得到相同的眉眼和发式。"),
            ("roster-36-3","守卫","同一条街，换四位守卫列队。看帽檐底下的眉眼，还有鼻梁和下巴的轮廓。")
        ]:
            if (args.faces/(key+".png")).is_file():
                faces.append(scene("faces",(key,title,note)))
    if args.unwoven:
        for first,caption in [(32,"手艺人"),(36,"城门守卫"),(24,"旅伴"),(8,"领主")]:
            faces.append(scene("unwoven",(f"roster-{first}-3","基础材质 · "+caption,
                                         "同一机位、同一批人。关闭暮铁与亚麻后，面容与发式仍由人物系统提供。")))
    if faces:
        CHAPTERS.insert(0,("面孔","在阳光下认人","在赤脊镇南门排好队。标着「旧照」的是 0.3.2。末尾四组标明基础材质，其余使用暮铁与亚麻。出镜的人仍会做自己的小动作。",faces))
    material=[]
    if args.past:
        material.append(scene("past",("tower-loom","旧城旗","0.3.1 的门楼，羊毛块本身排成了旗纹。下一幅是同一座门。")))
    if args.flax:
        material.extend(scene("flax",entry) for entry in [
            ("tower-loom","大旗下","每面旗由 54 格羊毛组成。近看可以分辨缀边、宽褶和两道拼缝。"),
            ("tower-approach","从驿道上看过去","第一眼先看军旗和门洞，再找脚下的卫兵与墙脚的田垄。"),
            ("tower-watch","守门人","顺着守军的身侧看城门的拱券、木廊与垂旗。"),
            ("tower-court","城里的屋脊","新陶瓦、木构和压在墙脚的毛石。"),
            ("tower-roadlight","落日前的长街","夕阳映在烧砖与灰泥上。顺着灯火走就是城门。"),
            ("tower-plaza","开市","木架上是亚麻棚布。摊位保留了自己的染色。"),
            ("tower-seal","云开","同一地点和时刻，用这张跟下一张比较能见度。"),
            ("tower-rain","落雨","同一面旗换到雨里看。近处的湿石板有了反光，远处的塔楼渐渐隐进雨幕。"),
            ("ridge-wall","垛口旁","雾峡堡。城头的路依着山坡一段一段往下走。"),
            ("tide-banners","走近商船","栈桥灯柱与主帆。日光下还能看清灯笼的铁骨。"),
            ("tide-rose","风玫瑰","从海面向岸上看，主帆的纹章和港城同在。"),
            ("tide-charts","艉舱的海图桌","一盏灯、一张桌和海图。透过斜格窗望向舷外。"),
            ("tide-bridge","出航前的栈桥","从栈桥看舷侧，脚下木板的接缝随铺设方向改变。"),
            ("tide-lantern","夜里的同一路口","和上一幅同一机位，灯柱在水面留下倒影。"),
            ("tide-amber","商船泊岸","落日下的风帆港。")
        ])
        front=scene("flax",("tower-reaping","风过麦田","赤脊镇北门，早晨。麦穗和蓝色亚麻沿着坡地生长。全屏实机原图，使用暮铁与亚麻、Unbound 与飞行相机。"))
    for key,method in (("woven","Epic Fight 和 Unbound"),("brocade","Better Combat 和 Reimagined"),("linen","原版战斗和 Embeddium")):
        if getattr(args,key):
            material.extend(scene(key,entry) for entry in [
                ("formal-foot","青禾村人",f"{method}。晨间市集，看人物的针线盒、皮带和居所的铅条窗。"),
                ("company","出战的背影",f"{method}。玩家的后颈、披风、补丁和枪身跟着转向一同移动。"),
                ("salute","临阵",f"{method}。同一套板甲和骑枪，比较面甲、甲片接缝和臂甲。")
            ])
    for key,method in (("haze","Reimagined"),("clear","原版天光")):
        if getattr(args,key):
            material.extend(scene(key,entry) for entry in [
                ("tower-approach",f"日照 · {method}","对照相同角度下的城门、旗帜和塔顶。"),
                ("tower-rain",f"雨天 · {method}","人工调出雨景，比较阴影中的石墙和旗面。"),
                ("tide-charts",f"灯火 · {method}","舱内的木梁、罗盘、黄玻璃和灯笼。")
            ])
    if args.mass:
        clash=[scene("mass",shot) for shot in [
            ("vanguard","藏在盔下的脸","林间集结。领头的人穿着重甲，额发露在护鼻两侧。后排的步卒穿一样的甲，胡须、眉眼和肤色各异。"),
            ("company","城门口的敌军","转身看向城墙。橙色的骑兵已经从右边绕了出来。"),
            ("melee-28","盾阵压上来","身前的骑兵贴到了树下。画面上方的军令栏把主角也算入我方人数。"),
            ("melee-250","追到麦田边","树枝压得低，骑手的头盔快要擦到叶子。两边的阵已经打散，军令栏上我方还剩三十二人，对面三十三人。")
        ]]
        if args.woven:
            clash.extend(scene("woven",shot) for shot in [
                ("melee-57","挨了一击","另一场野战，双方共有三十三名士兵。骑兵从右边挺枪过来。挨打的步卒闭紧了眼，身子往后一仰。"),
                ("melee-85","撞进步阵","侧面看盾与马镫的高度。蓝盾步卒顶在前面，骑手转向城墙。右手边还有人举起了剑。"),
                ("melee-127","回到林下","从两骑之间抬头看。越过披风和枪杆，能看见赤脊镇的城旗。")
            ])
        CHAPTERS.insert(0,("交锋","林间的八十名士兵","双方各四十人，另有主角。第一排站在树荫里，转过身就是一片麦田。全组使用 Epic Fight、Unbound、暮铁与亚麻和手势包。",clash))
    if material:
        CHAPTERS.insert(0,("材质","暮铁与亚麻","展开大图看衣角的针脚，或到上方对照页拖动分隔线。除注明的旧版画面，本章使用 32× 材质包。默认使用 Unbound，另两组天光标在图下。",material))
    if args.stage:
        company=[scene("stage",("emote-neighbour","村口的一针","走近桑禾，按住 Y，在正下方点抚胸礼。她先看见了你袖口的红线。"))]
        company.extend(scene("stage",entry) for entry in [
            ("emote-wheel-gold","胡桃木与黄铜","本机表情包的第一圈。将鼠标移到图标上，扇区会亮起。单击出手，右方括号键 ] 提前收势。"),
            ("emote-wheel","八个手势","从最下边往右数，先是抚胸礼、集结号令，其次是挥手和鼓掌。这一页的八个动作都可以在实地做。")
        ])
        if args.beech:
            company.append(scene("beech",("emote-wheel-gold","换一圈浅木","在 Emotecraft 里关闭暗样式。浅色木纹衬黑字，页码下仍留一小块深色。使用 Better Combat 和 Reimagined。")))
        company.extend(scene("stage",entry) for entry in [
            ("fashion","渡口新兵","打开 M 舆图，再按 I，到行装页选择角色捏脸。试着换掉瞳色，看看脸上的小记号。"),
            ("fashion-smile","试着笑一笑","无需出门。先在左下方切换表情，看看眉尾、嘴角和眼神能不能配合起来。"),
            ("fashion-outfit","穿上战袄","保存之后回到行装。除了身甲和兵刃，换头盔也会影响头顶的轮廓。"),
            ("newcomer","从地图走出来","行装里的人站在青禾村口。接下来八幅来自这同一个人的动作轮盘。"),
            ("emote-salute-21","一　抚胸礼","右手横过胸前，微微低头。问候对方时要站在八格以内，彼此都能看得见。"),
            ("emote-rally-21","二　集结号令","高举拳头，喊一声，再向前挥下。这招是表演。带兵上阵仍靠军令键。"),
            ("emote-wave-25","三　挥手","手从额角外侧挥出，露出笑脸。"),
            ("emote-clap-25","四　击掌喝彩","双手收向胸前。看见熟悉的旅伴时，也可以试试这一招。"),
            ("emote-point-25","五　指路","向侧前方伸手，指着路给同伴讲方向。"),
            ("emote-here-21","六　招呼过来","身体向一侧探，抬起手臂，弯回来招呼同路人。"),
            ("emote-palm-29","七　扶额","眉头拧起来，抬手遮住一边额角。找缝衣娘聊聊，她有解绳结的办法。"),
            ("emote-cry-29","八　掩面","一手擦泪，另一只手跟着抬起。此时旁人不会笑着拍手。"),
            ("emote-plate","翼饰重盔","分片板甲、板甲战靴、戍卫长披，连头盔共十八点护甲。面甲遮住嘴，眼睛还露在外面。"),
            ("emote-plate-salute","着甲行礼","同一个人，前臂多了一层铁护腕，披挂与肩甲一起抬起。"),
            ("emote-plate-rally","铁甲下的号令","盔顶羽饰随着头部轻摆。和布衣下的集结号令对照着看。"),
            ("emote-duel","切换姿态","进战斗姿态后，手势不再叫住路人。用 V 切回行走后，可以重新问候。")
        ])
        if args.beech:
            company.extend(scene("beech",entry) for entry in [
                ("emote-point-25","窄袖指路","细手臂体型，手掌根部少一列像素。手掌和布袖的贴图分别对齐。"),
                ("emote-plate-salute","窄袖穿甲","看左肩甲的边缘和手背。手臂宽度随体型变化。")
            ])
        if args.reface:
            company.extend(scene("reface",entry) for entry in [
                ("skin-cycle-linen","先卸下材质","在市场原地等一等。关掉暮铁与亚麻和轮盘材质，看看布袍袖口、腰带和背后的灯笼。"),
                ("skin-cycle-returned","再换回来","重新启用两套材质。仔细看眼睛、头发和下巴，捏好的脸依然是那一张。")
            ])
        company.extend([
            ("greet-companion","她认得这根线","本章从这一幅转到青禾村的村口。靠近桑禾，听她提起一件军衣。"),
            ("greet-companion-smile","话音落下","刚才的微笑留了一小会儿。拍摄时隐藏了界面。"),
            ("greet-worker","织工歇手","转向织工，向她挥手。只有离准星近、能看见你的那个人会开口。"),
            ("greet-worker-smile","挥手之后","手放下时，露出完整的眉眼和鬓发。"),
            ("greet-comfort","袖子借你擦擦","见你掩面，桑禾轻声宽慰。"),
            ("greet-comfort-listen","她在听","说完话，嘴唇抿起，眉尾没有立刻松开。"),
            ("greet-ponder","一个线结","扶额时，她想起手上的活。线打了结，越扯越紧。"),
            ("greet-ponder-listen","慢慢来","提起一边眉毛，偏过头，等你把话说完。"),
            ("faces-skin","保留自己的皮肤","初始选择。身体仍能做手势，原始皮肤的脸保持原样。"),
            ("faces-preset","另一张脸","从三十二个预设里挑一张。点左右箭头能细调眼型、眉形和头发。"),
            ("faces-talk","开口","说话会交替出现不同嘴形。游戏里还会自然眨眼。"),
            ("faces-frown","迎战","上阵时眉心压低，眼睛微眯。"),
            ("faces-smile","抿嘴微笑","嘴角轻轻扬起。成婚以后，在家里说话偶尔能见到这个神情。"),
        ("faces-grin","笑出声","眉毛往上挑，笑得露出牙齿。"),
            ("faces-sad","眼眶湿了","眼下出现一行泪光。伸手安慰你的人有自己的一套神情。"),
            ("faces-doubt","有个疑问","左右眉高度错开，嘴角向一边偏。"),
            ("faces-surprise","吃了一惊","瞪大眼睛，张开嘴。"),
            ("faces-random","换个模样","点随机挑选另一组眉眼和发色，满意再确认。"),
            ("faces-custom","改一改","调出自己喜欢的颜色和发式。只在这场战役里保存。"),
            ("faces-turn","看侧脸","拖动头像或按 Q、E 旋转。看过额发和衣领的关系，再决定要不要戴帽子。")
        ])
        CHAPTERS.insert(0,("神情","从一个抚胸礼开始","前半段在市集，后半段换到青禾村。玩家动作使用 Emotecraft，村里人的回礼和台词由战役驱动。朝同一个人试两次时，等上一句话说完。",company))
    if args.sabre:
        lesson=[scene("sabre",entry) for entry in [
            ("sabre-menu","山口有一位教头","主世界按 M，再按 L。选「盾前试刀」或按 1。带好战役里挑的衣甲，剑和盾到了场上再借。"),
            ("duel-approach-0","留两步地方","这一场开在石坡上。从身后看一眼，再切回第一人称。用准星找教头，留意顶上细细的一条血量。"),
            ("duel-cut-0","先看他的右肩","老兵的第一刀很重。刀尖越过肩膀，再按住右键举盾，脸要朝着他。太早举盾，下一轮就知道了。"),
            ("duel-parry","架开","盾沿一响，对方的剑偏向外侧。松开右键，趁他还没收好架势，准星对住他。"),
            ("duel-result-0","还他一剑","自己按下攻击。出手太慢，或转头去砍另一个敌人，刚刚架开那一下带来的优势就没了。"),
            ("duel-result-1","第二轮，盾被压下","这一回开场就把盾举了起来。重砍落下后，短时间举不起盾。试着移到攻击范围之外。")
        ]]
        for which,entries in [
            ("rapier",[
                ("duel-cut-0","日光下的教头","Better Combat 搭配 Reimagined。看木剑和头盔之间的空隙，这是他挥刀前的姿势。"),
                ("duel-result-0","剑尖够得着的地方","盾牌交错之后再递出一剑。留意剑锋的距离，用力后退一步就可能挥空。")]),
            ("foil",[
                ("duel-parry","原版天光","轻量预设下照样能架开。看盾牌露出的高度，也可以听金属声判断。"),
                ("duel-result-1","再看一次破防","木剑已经压低，盾牌跟着垂下去。这一轮举盾比上一轮早。")])
        ]:
            if getattr(args,which):
                lesson.extend(scene(which,entry) for entry in entries)
        CHAPTERS.insert(0,("试刀","教头的第一刀","山口的两种对练结果。前六幅为 Epic Fight、Unbound 和暮铁与亚麻。按 M 随时结束演武，钱粮和行军时间原样带回。",lesson))
    if (SHOTS/"v3-school.png").is_file():
        ranks=[
            ("school-shields","盾兵先走","选「弓盾合练」。朝两名盾兵中间看，远处还有一排人。等他们挪开，或自己向侧面横跨一步。"),
            ("school-volley","跟着弓手走","按 F5 看队伍。七对七的阵里，主角也占一个位置。切回第一人称再放箭。"),
            ("arrows-draw","等一条箭路","以下几幅把射手和步兵单独调到林边，看清他们换手的时机。战场上射手会为自己人留出空当。"),
            ("skirmish-guard","弓身横过来","敌人扑到跟前，弓手拿弓挡了一下，照样要吃一部分伤害。"),
            ("skirmish-cut","短兵相接","右边那把木剑是弓手刚抽出来的。有人贴着身，他就不急着把弓换回来。"),
            ("skirmish-redraw","重新张弓","等距离拉开，周围没有贴身的威胁，再拿出原来那张弓。"),
            ("escort-guard","还有半步","右边的射手来不及退。敌人正高举木剑，左边的步卒已经转过身。"),
            ("escort-strike","同袍伸手","步卒赶在重砍落下前打断了这一刀。射手保住了血量。你的军籍不会多记一次护援。"),
            ("school-riders","沙场借马","按 L 后选第三场「骑队穿阵」。左边有带箭囊的同袍，右边的马鞍留给你。"),
            ("school-cavalry","马队过田垄","右键上马，直走五格。看到骑枪就绪的提示，再按 R，把枪头指向迎面过来的敌兵。")
        ]
        if args.sabre:
            ranks.extend(scene("sabre",entry) for entry in [
                ("muster-2-24","石坡列队","换一片地形，四面盾沿着石阶展开。七名对手站在高处。"),
                ("muster-2-70","让开射界","前排沿着高低不一的石阶展开。右边两面盾之间，已经能瞄见对面的人了。"),
                ("muster-3-70","分上两翼","十一对十一。骑兵从两侧绕上山坡，近处的鞍马仍在等人。"),
                ("muster-3-120","第一拨人接近了","右侧已经有人冲下台阶。选择上马迎击，也可以留在阵中指挥。")
            ])
        if (SHOTS/"v3-foot-counter.png").is_file():
            ranks.extend([
                ("foot-novice-up","青禾村北的土路","同一名民兵，站在铁剑对面。左边的对手已经把刀举过头顶。"),
                ("foot-novice","新兵的第一刀","新兵来不及架盾。这一刀让他少了 5.95 点生命。"),
                ("foot-step-up","铁帽棉甲","给民兵换发军械，再来到同一个路口。对手依旧举刀过肩。"),
                ("foot-step","看他脚下","刀劈在原来的地方。民兵朝路边踏出近两格，安然无恙。"),
                ("foot-wall-up","盾墙令","武器、位置都一样。提前下盾墙令。在亲战中，你也可以按 Z。"),
                ("foot-wall","正面接刀","盾接下重劈，生命值没变。他被震退了一步，要缓一缓才能再举盾。")
            ])
        if (SHOTS/"v3-ward-saved.png").is_file():
            ranks.extend([
                ("ward-raised","这一刀冲你来","收起兵器，站在原地。敌人举起木剑时，看看右边那面黄盾和盾旁的剑。"),
                ("ward-saved","只差一刻","步卒的剑先到了。对方举刀后的第十刻挨了这一剑，第十一刻那一下就没能落下来。你的十颗心还好端端的。")
            ])
        if args.charge:
            ranks.extend(scene("charge",entry) for entry in [
                ("reel-battle-015","林边接敌","换到赤脊镇。前面十七名对手，身旁有十六名部下。镜头跟着深蓝披风上的交剑纹。"),
                ("reel-battle-060","并辔","朝着北门看过去，右手边两匹战马齐头并进。前排步卒的盾还举在手里。"),
                ("reel-battle-134","盾后的背影","有友军从身后经过。第三人称后视中，紧贴镜头的自己人会暂时隐去，离开后恢复。"),
                ("reel-battle-188","树下散开","回头再看城头两侧的塔楼。敌兵仍会挡住镜头，抬高视角可以多看一点脚下的路。")
            ])
        CHAPTERS.insert(1 if args.sabre else 0,("同袍","林边有人替他挡了一刀","从合练场走到林边，再上石坡。林边的演练从侧面取景，换武器、打断和复射由士兵自己决定。",ranks))
        CHAPTERS.insert(2 if args.sabre else 1,("战后","把名字缝在袖口里","以下两次都带了桑禾同行。第一场有人替射手截招，另一场有个同袍负伤。她开口说的第一句话不同。含一条选择的下文。",[
            ("cover-strike","这回轮到你","服役期间，在正要劈向友军的武器落下前，亲自冲过去截住它。"),
            ("cover-service","军籍添了一笔","打完这一仗，回到舆图按 J。记下的除了胜负，还有架开、还击、护援和骑枪命中。"),
            ("cover-witness","她看见了","战后按 P 找到桑禾。她记得你替人截的那一刀，想看看你的袖口，再提起旧衫里绣的那个字。"),
            ("echoes-book","另一仗","换一场战役，队里有一人负伤。两种答复的代价各不相同。也可以先不做决定。"),
            ("echoes-wait","把事放一放","先搁下，等手里有了羊毛，再点「再谈谈那一仗」。"),
            ("echoes-ask","亲口去问她","重提这件事后到村口朝桑禾行个礼。走到近处，准星对着她，右键就能接着说。"),
            ("echoes-stitch","从我这件开始","拿出一份羊毛。再打开人物簿，同行记会留下这一仗和你的答复。"),
            ("echoes-return","下回点名","再一起走过一场仗。听听绣在衣服里的名字，后来帮了谁的忙。"),
            ("echoes-thread","旧事还在","再行一次礼。袖口那三截红线，她也没有忘。")
        ]))
        if (SHOTS/"v3-captain-rival.png").is_file():
            CHAPTERS.insert(3 if args.sabre else 2,("主将","过桥的时候，你走前头","青禾村北，奥德里克对上了伊蕾娜。这段安排两位主将下马，主角从侧面出手。结算后先后去看两人的名册。",[
                ("captain-field","阵前","左边是戴鹿角冠的伊蕾娜。她挺枪刺向奥德里克，主角从侧面截住她。"),
                ("captain-rescued","过桥之约","跟着奥德里克出征，赢下这仗。救了他，他说下回过桥让你跟他走头一个。"),
                ("captain-rival","鹿角旁边","伊蕾娜也记住了你。她谈起自己露出的破绽。下次见面，未必又要兵刃相向。")
            ]))
    # Older photos remain available under their original names. The current campaign
    # can be staged separately, with no need to overwrite a previous capture folder.
    folder=getattr(args,"chronicle",None) or SHOTS
    new=campaign_chapters(folder)+newer_chapters(folder)
    for _,_,_,entries in new:
        for key,_,_ in entries:
            FOREIGN[key]=folder/f"v3-{key}.png"
            CURRENT.add(key)
    # A later run can supply an individual missing legacy portrait. Never
    # substitute a scene from a different gallery group, action or named set.
    for _,_,_,entries in CHAPTERS:
        for key,_,_ in entries:
            if key in FOREIGN:
                continue
            name=f"v3-{key}.png"
            if not (SHOTS/name).is_file() and (folder/name).is_file():
                FOREIGN[key]=folder/name
                CURRENT.add(key)
    CHAPTERS[:0]=new
    if (SHOTS/"v3-thread-unhurt.png").is_file():
        people=next(rows for label,_,_,rows in CHAPTERS if label=="人物")
        people.append(("thread-unhurt","旧照 · 桑禾的肖像","另一场战役里的《袖里的名字》。看她的头巾和袖口，再到对照栏看同一句话在三维交谈里的样子。"))
    return front


def copy_frame(source,name,*,compact=False):
    image=source.read_bytes()
    size=struct.unpack(">II",image[16:24]) if len(image)>=24 else ()
    if not image.startswith(b"\x89PNG\r\n\x1a\n") or not (size==(1440,900) or compact and size in ((640,480),(2160,1350))):
        raise RuntimeError(f"Unexpected image {source}")
    dest=TARGET/name
    shutil.copyfile(source,dest)
    if hashlib.sha256(dest.read_bytes()).digest()!=hashlib.sha256(image).digest():
        raise RuntimeError(f"Copy mismatch {source}")
    return size


START="""<details class="first" id="guide">
<summary>第一次出发　·　从青禾村到军营</summary>
<div class="road">
<div><h3>一　开一局单人战役</h3><p>在 Java 版 1.20.1、Forge 47.4.10、Java 17 的独立实例安装方块与王冠，任选一种动作方案。本机导入包可直接拖进 PCL 创建新实例。单独的暮铁与亚麻 ZIP 放在 resourcepacks，在选项的资源包页启用。建议新建世界，用种子 143748 能走到图中大多数地点。光影外景另用演示种子。</p></div>
<div><h3>二　认一认人</h3><p>在主世界按 M 打开舆图，左键看实地，右键行军，F 找自己。先按 B 看<a href="#army">军伍花名册</a>，找阿粟问志愿。按 I 到行装页捏脸。点自己进青禾村，右键与桑禾说话，听听<a href="#first-march">十七件军衣</a>的事。装有手势包的本机预设可按 Y 行礼、右方括号键 ] 收势。史诗战斗的战斗姿态下先按 V 切回行走。实地按 M 回图，按 P 看<a href="#stories">人物线</a>，按 G 查风土。F7 切换像素字和宋体。</p></div>
<div><h3>三　报名和点名</h3><p>按 J 申请投军，去《名册外》应名。领下军令后可选亲战或自动结算。打完第一仗，按 J 办<a href="#roll-call">第一次点名</a>，再看军旅年表。按 U 看<a href="#council">天下</a>，军旅、政务和战线都在这里。走另一条路也能先去行商，或到「差事」页<a href="#dispatch">接封驿信</a>。旧世界升级前先备份整个世界。</p></div>
<div><h3>四　试一刀</h3><p>在舆图按 L 开演武场，按 1 找教头。等木剑举到肩上，正对他按住右键。架开后松开，再瞄准他挥剑。按 M 收操。还可试试 2 弓盾合练和 3 骑队穿阵。</p></div>
<div><h3>五　跟上队伍</h3><p>在领主名册加入军团，按空格随军。上阵后按 H 选兵，G 换令，Z 结盾墙，X 冲锋。先看当前军阶能指挥谁。战斗中按 M，再确认败退。</p></div>
<div><h3>六　骑枪和城门</h3><p>出战前在 I 兵刃栏装备骑枪，上马后直行五格蓄势。野战看到「骑枪就绪」后按 R 架枪，迎敌直行。攻城时护送撞车，在城门前按 R，再抢下门内地徽。</p></div>
</div></details>"""


def on_parade():
    for group in range(6):
        for beat in range(12):
            key=f"motion-{group}-{beat}.png"
            copy_frame(SHOTS/("v3-"+key),key)
    buttons="".join(f'<button data-row="{n}" aria-pressed="{str(n==4).lower()}">{s}</button>' for n,s in
                    enumerate(["赤岭与河誓","银杉与暮砧","霜隘与碧湾","琥砂与枫原","缝衣娘与铸钟匠","通译与观星师"]))
    return f"""<section id="cast"><div class="line"><span class="number">旧影</span><h2>城门前的二十四人</h2><a href="#top">回到卷首 ↑</a></div>
    <p>每组四人。留意桑禾牵出红线的手、乌岱抬起的望远镜和将领各自的致意。可选任意一组播放，或拖动刻度逐帧查看。</p>
    <div class="cabinet"><div class="roles" role="group" aria-label="选择一组人物">{buttons}</div>
    <img id="stage" width="1440" height="900" src="motion-4-0.png" alt="{CAST[4]}">
    <div id="people" aria-live="polite">{CAST[4]}</div>
    <div class="reel"><button id="play">播放动作</button>
    <input type="range" aria-label="动作帧" id="seek" min="0" max="11" value="0" step="1">
    <output for="seek" id="pos">01 / 12</output><a id="still" href="motion-4-0.png" target="_blank" rel="noopener">查看原图</a></div></div>
    <p class="film">姓名从左至右排列。拍摄于赤脊镇北门，每三游戏刻记录一帧。想单独看一人说话，可翻到<a href="#stories">人物线</a>。</p></section>"""


STYLE+="""
#cast .cabinet{background:#221e19;color:#fff2d1;padding:clamp(6px,2vw,22px);border:4px double #a1783f}
.roles,.reel{display:flex;align-items:center;gap:10px;flex-wrap:wrap}
.roles{padding-bottom:1rem}.roles button,#play{font:500 15px/1.3 system-ui,sans-serif;cursor:pointer;padding:8px 13px;background:#342d25;color:#f2ddb0;border:1px solid #867052}
.roles button[aria-pressed=true],#play{background:#edcd91;color:#32200e}.roles button:hover,#play:hover{border-color:#fff}
#stage{display:block;width:100%;height:auto;aspect-ratio:8/5}
#people{text-align:center;text-wrap:balance;letter-spacing:.09em;font-size:clamp(15px,2vw,23px);line-height:1.6;margin:15px 0}
#seek{flex:1;min-width:60px;accent-color:#efcf92}#pos,.reel a,.film{font:14px/1.6 system-ui,sans-serif}
#pos{font-variant-numeric:tabular-nums}#seek:focus-visible,.roles button:focus-visible,#play:focus-visible{outline:2px solid white;outline-offset:2px}
"""
SCRIPT+="\nconst cast="+json.dumps(CAST,ensure_ascii=False)+";\n"+"""
const byId = id=>document.getElementById(id);
const stage=byId('stage'),play=byId('play'),seek=byId('seek');
let row=4,frame=0,timer=null,epoch=0,strip=[];
const rows=document.querySelectorAll('[data-row]');
function setFrame(n){
  frame=n;seek.value=n;
  byId('pos').textContent=String(n+1).padStart(2,'0')+' / 12';
  stage.src=byId('still').href='motion-'+row+'-'+n+'.png';
}
function pause(){
  clearInterval(timer);timer=null;play.disabled=false;play.textContent='播放动作';epoch++;
}
function choose(n){
  pause();row=n;
  rows.forEach(b=>b.setAttribute('aria-pressed', String(+b.dataset.row===row)));
  stage.alt=byId('people').textContent=cast[row];
  strip=[];setFrame(0);
}
async function start(){
  if(timer!==null){pause();return;}
  const token=++epoch;
  if(!strip.length){
    play.disabled=true;play.textContent='准备中…';
    const group=row;
    try{
      const batch=await Promise.all(Array.from({length:12},(_,i)=>new Promise((ok,no)=>{
        const pic=new Image();
        pic.onload=()=>ok(pic);pic.onerror=no;
        pic.src='motion-'+group+'-'+i+'.png';
      })));
      if(token===epoch)strip=batch;
    }catch(e){
      if(token===epoch){pause();play.textContent='重试播放';strip=[]}return;
    }
  }
  if(token!==epoch)return;
  play.disabled=false;play.textContent='暂停动作';
  if(frame===11)setFrame(0);
  timer=setInterval(()=>setFrame((frame+1)%12),150);
}
rows.forEach(b=>b.onclick=()=>choose(+b.dataset.row));
play.onclick=start;
seek.oninput=()=>{pause();setFrame(+seek.value)};
document.addEventListener('visibilitychange',()=>{if(document.hidden)pause()});
shots.forEach(el=>el.addEventListener('click',pause));
if('IntersectionObserver' in window)new IntersectionObserver(entries=>{
  if(!entries[0].isIntersecting)pause();
}).observe(byId('cast'));
"""


PAIRS=[
    ("兵种","roster-line-base","常装","roster-line-issue","契约装","四个兵种站在一起。沿同一列看衣甲、生命和日饷。可以从征兵升级或军械换装页点「兵种对照」。"),
    ("晋升","roster-militia","民兵","roster-infantry","步兵","看石满换上的铁盔、剑和盾。单独把他编入想去的兵种，队伍士气从 60 涨到 63。"),
    ("射手","roster-bow","常装","roster-issued","换发后","同一位青禾村新兵。看头盔、弓和身甲，再对照右边的生命、护甲与军饷。"),
    ("点名","roster-choices","点名时","roster-answer","垫付抚恤","同一次点名，先看阿粟，答复后换小杵开口。页首能对照银币、士气和声望。"),
    ("驿信","dispatch-gist","只听大意","dispatch-unsealed","签前问原话","双桅镇的同一封信。右边多了受潮的细节，仍能决定是否接下。"),
    ("军令","writs-general-before","固守","writs-general-after","破袭","同一支芮娜军团。确认破袭白桦驿后，目标和出发日期出现在右边，威望少了 5 点。"),
    ("交谈","thread-unhurt","旧照 · 画中人","thread-echo","三维交谈","两次都选了交出羊毛。桑禾又说起袖口里的名字。对照人物簿里的旧肖像和现在的三维人物。"),
    ("读招","sabre-duel-cut-0","举刀","sabre-duel-parry","架开","先看木剑抬到了哪里，再看盾沿和教头右手的位置。准星朝着敌人才能架开这一刀。"),
    ("破防","sabre-duel-result-0","松盾还击","sabre-duel-result-1","过早举盾","两场演武，面对同一个教头。看顶部的提示。成功架开后，还要自己出剑。"),
    ("侧闪","foot-novice","新兵","foot-step","换发军械","同一个民兵，两次迎面遭遇重劈。看右边的铁帽和盾，他已经离开落刀的位置。"),
    ("守阵","foot-step","侧闪","foot-wall","守住盾墙","同样的兵器。看看盾墙令怎样改变这个民兵的选择。"),
    ("救我","ward-raised","他在举刀","ward-saved","同袍先到","看右手边的黄盾。你的手里没有兵刃，步卒抢在前面拦下了这一刀。"),
    ("主将","captain-rescued","奥德里克","captain-rival","伊蕾娜","一场交锋留下两份记忆。交情变化包含战争和军团结算，不能全算到一次出手上。"),
    ("援手","escort-guard","举刀","escort-strike","被截住","聚焦中间的敌兵。左边的步卒用剑打断重砍，右边的射手毫发无损。"),
    ("弓手","skirmish-guard","格开","skirmish-cut","拔剑","弓手用弓身抵住第一击，紧跟着换上短兵器。再到「同袍」章看他何时重新拿弓。"),
    ("同行","echoes-ask","战后","echoes-return","下一仗以后","在村里找桑禾行礼。跟她商量好军衣的事，再并肩打一场，字幕换了。"),
    ("镇民","before-roster-0-3","0.3.2","faces-roster-0-3","新版眼型","同一队列的四个位置，两版都开了暮铁与亚麻和 Unbound。左侧为旧版面孔，右侧为从新预设挑出的镇民。"),
    ("笑容","faces-smile","微笑","faces-grin","大笑","捏脸页，同一人从抿嘴微笑到露齿大笑。留意眉毛和嘴角的变化。"),
    ("桑禾","greet-companion-smile","问好","greet-comfort-listen","宽慰","靠近她行礼，再看看掩面后她会怎样望着你。"),
    ("行礼","stage-emote-salute-21","夹棉战袄","stage-emote-plate-salute","翼盔板甲","同一套抚胸礼。盔甲覆上了肩和手背，面甲上方仍然能看见眼神。"),
    ("轮盘","stage-emote-wheel-gold","胡桃木","beech-emote-wheel-gold","浅榉木","同一圈八个动作。两次分别启用 Unbound 和 Reimagined，背景亮度略有区别。"),
    ("衣料","reface-skin-cycle-linen","基础材质","reface-skin-cycle-returned","暮铁与亚麻","同一位细手臂主角，原地切换材质包。看衣服和身后的灯笼，再看眼睛、额发和嘴角。"),
    ("守卫","unwoven-roster-36-3","基础材质","faces-roster-36-3","暮铁与亚麻","四位守卫。对照头盔边沿和护腕，看看眉眼能不能一一对上。"),
    ("城墙","tour-tower-approach","基础材质","flax-tower-approach","暮铁与亚麻","同一机位和光影。留意墙脚石块的尺寸、城门塔眉、旗色与前景的驿路。"),
    ("旅伴","before-roster-24-3","0.3.2","faces-roster-24-3","新版眼型","从左到右是桑禾、老温、苔雁、布岑。看他们的眉眼和帽檐。独立实拍，待机动作略有不同。"),
    ("记忆","tales-first-salute","青禾村初见","tales-road-salute","结伴以后","对桑禾行同一个抚胸礼。听她先看见什么，又把哪件事记到了今天。含送还军衣这条路的后续。"),
    ("船舱","tour-tide-charts","基础材质","flax-tide-charts","暮铁与亚麻","看向图桌上的灯、玻璃的铅条和舷侧木柱。相同时辰、位置与 Unbound 光影。"),
    ("旗织","past-tower-loom","0.3.1 的城旗","flax-tower-loom","整幅旗纹","同一面城门旗。右侧一幅纹章贯穿多格，墙上依然是实际的羊毛方块。"),
    ("易主","colours-0","赤岭侯国","colours-8","金穗王国","同一扇门、同一座塔、同一处坡脚。接管后，原来的枪徽换成玩家王国的金穗。"),
    ("城雨","flax-tower-seal","晴天","flax-tower-rain","雨幕","光影和旗帜都不变。换成雨景，比较城墙暗部和远处旗纹。"),
    ("臂甲","epic-company","基础装备","woven-company","暮铁与亚麻","同一套装束和动作模组，比较后颈锁环、披风、护肩与林地。敌方站位会随交战而变。"),
    ("栈桥","flax-tide-bridge","白昼","flax-tide-lantern","灯下","看灯笼的铜框与水面反光。木桥的同一头，战役时钟跨过正午与黄昏。"),
    ("晨雾","clear-tower-approach","原版天光","haze-tower-approach","Reimagined","都启用暮铁与亚麻。看城门洞口、瓦色和塔身背光处的差别。"),
    ("舆图字形","map-pixel","MC 像素字","map-serif","宋体","看赤脊镇的城名和右侧的货价。游戏内按 F7 切换，重开游戏默认像素字。"),
    ("衣甲","dress-linen","素麻短衣","dress-plate","分片板甲","看同一位玩家的头盔、肩甲、手肘和靴尖。轮廓随装备变化。"),
    ("披风","back-plate","板甲披风","back-royal","御甲大氅","从背面看同一个人。肩甲、领口和下摆会跟随身上穿的装备。"),
    ("城防","keep-1-0","原先的守军","keep-1-1","新旗与工事","在同一扇城门前比较两次驻防。留意门楼上方和外挑的木架。"),
    ("阵型","drill-charge-wide","全军压上","drill-reserve-wide","按兵不动","同一片山坡，主将换了人。比较前排到两翼的距离。"),
    ("光影","fast-company","原版天光","epic-company","Unbound","相同的林边开阵，比较树下、金属高光和远处城门。各组单独开局，队形有细微差异。"),
    ("晨光","better-formal-foot","Reimagined","epic-formal-foot","Unbound","从相同的村口望向集市。光影、雾和天空会改变远处建筑的轮廓。"),
    ("骑战","saddle-mounted-high","Epic Fight","reins-mounted-high","Better Combat","两种动作模组下都可用 R 架枪。对照马鞍、披风、肩甲和枪杆的位置。"),
    ("海港","tour-tide-city","傍晚","tour-tide-night","入夜","在海上看风帆港。沿码头和海堤找一找入夜后亮起的灯。")
]


def comparisons(present):
    rows=[p for p in PAIRS if p[1] in present and p[3] in present]
    if not rows:
        return ""
    buttons="".join(f'<button data-view="{i}" aria-pressed="{str(i==0).lower()}">{escape(p[0])}</button>'
                    for i,p in enumerate(rows))
    data=json.dumps(rows,ensure_ascii=False)
    return f"""<section id="compare"><div class="line"><span class="number">对照</span><h2>把两幅放在一起</h2><a href="#top">回到卷首 ↑</a></div>
    <p>点画面上方的名称看整张。选「各半」后可以左右拖动铜线，也可以用方向键移动。按 Home 或 End 查看整幅。</p>
    <div class="cabinet"><div class="roles" role="group" aria-label="选择对照内容">{buttons}</div>
    <div class="roles pair-presets" role="group" aria-label="选择全图或左右对照">
        <button type="button" data-cut="100" aria-controls="pair-view">看左图</button>
        <button type="button" data-cut="50" aria-controls="pair-view">各半</button>
        <button type="button" data-cut="0" aria-controls="pair-view">看右图</button></div>
    <div id="pair-view"><img id="lower" width="1440" height="900" alt="" loading="lazy">
    <img id="upper" width="1440" height="900" alt="" loading="lazy">
    <div class="cut" aria-hidden="true"><i>◂　▸</i></div>
    <input type="range" aria-label="左图可见比例" id="split" min="0" max="100" step="1" value="50"></div>
    <div class="pair-links"><a id="open-left" target="_blank" rel="noopener"></a><output for="split" id="percent"></output><a id="open-right" target="_blank" rel="noopener"></a></div>
    </div><p class="film" aria-live="polite" id="where"></p></section>
    <script type="application/json" id="pair-data">{data}</script>"""


STYLE+="""
#compare .cabinet{background:#221e19;color:#fff2d1;padding:clamp(6px,2vw,22px);border:4px double #a1783f}
#pair-view{--cut:50%;position:relative;aspect-ratio:8/5;background:#1c1713;overflow:hidden;isolation:isolate}
#pair-view img{position:absolute;inset:0;display:block;width:100%;height:100%;object-fit:contain;pointer-events:none}
#upper{clip-path:inset(0 calc(100% - var(--cut)) 0 0)}
#pair-view:active i{visibility:hidden}.cut{position:absolute;top:0;bottom:0;left:var(--cut);border-left:2px solid #ffdfa2;box-shadow:0 0 4px #241205}
.cut i{position:absolute;top:20%;left:0;transform:translate(-51%,-50%);padding:4px 7px;background:#2c211be8;color:#ffde9c;border:1px solid #efd490;font:18px/1 system-ui;white-space:nowrap}
#split{position:absolute;inset:0;opacity:0;cursor:ew-resize;width:100%;height:100%;margin:0;touch-action:pan-y}
#pair-view:focus-within{outline:2px solid #ffde9c;outline-offset:2px}
#pair-view[data-whole] .cut{display:none}
#compare .pair-presets{display:grid;grid-template-columns:1fr auto 1fr;gap:.5em;padding:12px 0;border-top:1px solid #6b563a}
#compare .pair-presets button{padding:6px 8px;min-height:36px;overflow-wrap:anywhere}
#compare .pair-presets button[aria-pressed=true]{color:#ffe0a7;background:#584025;border-color:#eac78b}
#compare button:focus-visible{outline:2px solid #ffde9c;outline-offset:2px}
.pair-links{display:grid;grid-template-columns:1fr auto 1fr;align-items:center;gap:.4em;font:15px/1.5 system-ui,sans-serif;padding:12px 2px 0}
#percent{color:#e8c38d;font-variant-numeric:tabular-nums}#open-right{text-align:right}
@media(max-width:540px){.pair-links{font-size:13px}#compare .roles{gap:5px}#compare .roles button{padding:6px 8px;font-size:14px}}
"""
SCRIPT+="""
if(byId('pair-data')){
  const groups=JSON.parse(byId('pair-data').textContent);
  const tabs=document.querySelectorAll('[data-view]'), ratio=byId('split');
  const presets=[...byId('compare').querySelectorAll('[data-cut]')];
  const moveLine=n=>{
    ratio.value=n;byId('pair-view').style.setProperty('--cut',ratio.value+'%');
    byId('percent').textContent=ratio.value+'%';
    ratio.setAttribute('aria-valuetext',byId('upper').alt+' '+ratio.value+'%，'+byId('lower').alt+' '+(100-ratio.value)+'%');
    byId('pair-view').toggleAttribute('data-whole',ratio.value==='0'||ratio.value==='100');
    for(const button of presets)button.setAttribute('aria-pressed',String(button.dataset.cut===ratio.value));
  };
  const lookAt=i=>{
    const [title,left,a,right,b,note]=groups[i];
    presets[0].textContent=a;presets[2].textContent=b;
    const links=[byId('open-left'),byId('open-right')];
    links[0].textContent='↖ '+a; links[1].textContent=b+' ↗';
    byId('upper').alt=a;byId('lower').alt=b;
    byId('upper').src=links[0].href=left+'.png';
    byId('lower').src=links[1].href=right+'.png';
    byId('where').textContent=note;
    tabs.forEach(t=>t.setAttribute('aria-pressed', String(+t.dataset.view===i)));
    moveLine(['记忆','同行','读招','破防','救我','主将','侧闪','守阵'].includes(title)?100:50);
  };
  tabs.forEach(t=>t.onclick=()=>{pause();lookAt(+t.dataset.view)});
  for(const button of presets)button.onclick=()=>moveLine(button.dataset.cut);
  ratio.oninput=()=>moveLine(ratio.value);
  const choice=new URLSearchParams(location.search).get('pair');
  const requested=choice==='伤员'?'交谈':choice;
  lookAt(Math.max(0,groups.findIndex(x=>x[0]===requested)));
  const drag=e=>{
    const r=ratio.getBoundingClientRect();
    moveLine(Math.round(100*(e.clientX-r.left)/r.width));
  };
  ratio.onpointerdown=e=>{
    if(e.button!==0)return;
    e.preventDefault();ratio.focus({preventScroll:true});ratio.setPointerCapture(e.pointerId);drag(e);
  };
  ratio.onpointermove=e=>{if(ratio.hasPointerCapture(e.pointerId))drag(e)};
}
"""


def gesture_page(folder):
    """Prepare the optional click-through edition for the matching 42 s cut."""
    import base64
    art=ROOT/"tools"/"atelier"
    actions=ROOT/"tools"/"emotes"
    def uri(key):
        if not re.fullmatch(r"[a-z-]+",key):
            raise ValueError("Unknown wheel asset")
        return "data:image/png;base64,"+base64.b64encode((actions/(key+".png")).read_bytes()).decode("ascii")
    cues=json.loads((art/"gestures.json").read_text(encoding="utf-8"))
    info=json.loads((folder/"chapters.json").read_text(encoding="utf-8"))
    end=0
    for cue in sorted(cues,key=lambda c:c["start"]):
        if cue["start"]!=end or cue["stop"]<=end:
            raise ValueError("Gap in preview timeline")
        end=cue["stop"]
    if end!=info["duration"] or end!=42 or len(cues)!=12:
        raise ValueError("Different film cut. Update preview timings before enabling --wheel.")
    for cue in cues[:8]:
        cue["icon"]=uri(cue["icon"])
    page=(art/"gestures.html").read_text(encoding="utf-8")
    for token,value in {
        "VERSION":VERSION,"DARK":uri("radial"),"LIGHT":uri("radial-light"),
        "GESTURES":json.dumps(cues,ensure_ascii=False,separators=(",",":")).replace("<",r"\u003c")
    }.items():
        page=page.replace("{{"+token+"}}",value)
    (TARGET/"gestures.html").write_bytes(page.encode("utf-8"))


def conversations(folder):
    """Display both responses from a pair of campaign runs, without editing a save."""
    if folder is None:
        return ""
    pages=json.loads((folder/"v3-company.json").read_text(encoding="utf-8"))
    def words(record,names):
        return isinstance(record,dict) and all(isinstance(record.get(k),str) and record[k].strip() for k in names)
    if not isinstance(pages,list) or len(pages)!=8:
        raise ValueError("Expected one entry for each companion")
    for row in pages:
        if not words(row,("name","title","speech","aside")):
            raise ValueError("Incomplete companion")
        choices=row.get("choices")
        if (not isinstance(choices,list) or len(choices)!=2 or
                not all(words(c,("label","hint","reply","note")) for c in choices) or
                any(choices[0][k]==choices[1][k] for k in ("label","reply","note"))):
            raise ValueError(f"Check both decisions for {row['name']}")
    if len({r["name"] for r in pages})!=len(pages):
        raise ValueError("Repeated companion")
    for i,_ in enumerate(pages):
        for side in ("","-after","-other"):
            fn=f"company-{i}{side}.png"
            copy_frame(folder/("v3-"+fn),fn)
    buttons="".join(f'<button type="button" data-reader="{i}" aria-pressed="{"true" if not i else "false"}"'
                    f' aria-controls="reading">{escape(row["name"])}</button>' for i,row in enumerate(pages))
    data=json.dumps(pages,ensure_ascii=False,separators=(",",":")).replace("<",r"\u003c")
    return f"""<section id="company">
    <div class="line"><span class="number">同行记</span><h2>听八位旅伴说说这一仗</h2><a href="#top">回到卷首 ↑</a></div>
    <p>点一个名字，读完问话后任选一句回答。再点另一句，对照旅伴的神情和同行记里的两种结果。含战后剧情。</p>
    <div class="camp"><div class="roles" role="group" aria-label="选择一位旅伴">{buttons}</div>
    <div id="reading">
      <div class="sheet">
        <a href="company-0.png" id="letter" title="在新标签页看原图" target="_blank" rel="noopener">
          <img id="paper" loading="lazy" width="1440" height="900" alt="人物簿实拍" src="company-0.png">
        </a>
        <div><span id="context"></span><a id="facsimile" href="company-0.png" target="_blank" rel="noopener">看原图 ↗</a></div>
      </div>
      <div class="voices">
        <div aria-live="polite" aria-atomic="true">
          <h3 id="speaker"></h3>
          <blockquote id="words"></blockquote>
          <p id="decision" hidden></p>
          <p id="entry" hidden></p>
        </div>
        <div class="replies" role="group" aria-label="选择你的答复">
          <button type="button" data-answer="0" aria-pressed="false"></button>
          <button type="button" data-answer="1" aria-pressed="false"></button>
        </div>
        <button id="ask" type="button">再听一遍问话</button>
      </div>
    </div></div>
    <details class="location"><summary>怎样在游戏里遇到这件事</summary>
    <p>办完托付，邀请那个人同行。打完一仗，回到舆图按 P。旅伴会先说起亲眼见过的事。拿不定主意可以点「先搁下」。说定以后，再一起打一场，回村找他聊聊。</p>
    <p>同一位旅伴，两场记录使用相同的战况与物资。第一次从人物簿作答，第二次右键与本人交谈。图册里可反复看两条路，战役里同一件事只能答一次。</p></details>
    <script id="camp-pages" type="application/json">{data}</script>
    </section>"""


STYLE+="""
.camp{background:#282119;padding:14px;border:4px double #ae8a57;color:#f5dfb2;margin-bottom:10px}
.camp .roles{display:grid;grid-template-columns:repeat(8,minmax(0,1fr));gap:6px;padding-bottom:13px}
.camp .roles button{letter-spacing:.1em;padding:9px 0}
#reading{display:grid;grid-template-columns:minmax(0,1.76fr) minmax(320px,1fr);align-items:center;gap:19px}
.sheet{min-width:0}
#letter{display:block}
#letter img{display:block;width:100%;height:auto;background:#362c20;aspect-ratio:8/5}
.sheet>div{display:flex;align-items:baseline;justify-content:space-between;gap:4px 15px;flex-wrap:wrap;padding-top:9px;color:#e2ceac;font-size:14px}
#facsimile{color:#efce8f;white-space:nowrap}
.voices{padding:7px 8px 5px 0;font-size:17px;line-height:1.7}
.voices h3{font-size:22px;letter-spacing:.05em;line-height:1.5;margin:0;font-weight:bold}
#words{margin:12px 0;color:#fff2cf}
.voices p{font-size:15px;margin:0 0 11px}
#decision{color:#aad6c4}
#entry{color:#dec699;border-left:2px solid #a27d47;padding-left:10px}
.replies{display:grid;gap:7px}
.replies button{text-align:left;background:#413526;padding:9px 11px;border:1px solid #987443;line-height:1.55;font-size:16px}
.replies button:not([aria-pressed=true]):hover{background:#563e27}
.replies button[aria-pressed=true]{background:#e3c38a;color:#291f13}
#ask{font:inherit;font-size:14px;color:#f2d29b;border:none;background:transparent;margin-top:8px;padding:3px 1px;text-decoration:underline;text-underline-offset:.25em}
#ask:disabled{color:#bead96;text-decoration:none;cursor:default}
.voices button:focus-visible,#letter:focus-visible,#facsimile:focus-visible{outline:2px solid #fff}
@media(max-width:910px){
 #reading{grid-template-columns:1fr;gap:12px}
 .voices{padding:0}
 #company .roles{grid-template-columns:repeat(4,minmax(0,1fr))}
 .camp{padding:10px}
}
@media(max-width:530px){
 .camp{padding:8px}
 #company .roles{gap:4px;padding-bottom:8px}
 #company .roles button{font-size:14px;padding:7px 0}
 .voices{font-size:16px;padding:0 4px}
 .voices h3{font-size:19px}
 #words{margin:7px 0 11px}
 .sheet>div{font-size:13px}
 .replies button{font-size:15px}
}
"""

SCRIPT+="""
{
  const source=document.getElementById('camp-pages');
  if(source){
    const pages=JSON.parse(source.textContent);
    const root=document.getElementById('company'),part=id=>root.querySelector('#'+id);
    const options=[...root.querySelectorAll('[data-answer]')];
    const readers=[...root.querySelectorAll('[data-reader]')];
    let id=0;
    function openBook(i,answer=-1){
      id=i;
      const talk=pages[i],result=talk.choices[answer];
      const name='company-'+i+(['','-after','-other'][answer+1])+'.png';
      part('paper').alt=talk.name+' · '+talk.title+' · '+(result?'答复后':'提问');
      part('paper').src=name;
      part('letter').href=name;
      part('facsimile').href=name;
      part('context').textContent=talk.aside;
      part('speaker').textContent=talk.name+'　·　'+talk.title;
      part('words').textContent='「'+(result?result.reply:talk.speech)+'」';
      part('decision').hidden=part('entry').hidden=!result;
      part('decision').textContent=result?result.hint:'';
      part('entry').textContent=result?result.note:'';
      readers.forEach((el,j)=>el.setAttribute('aria-pressed',String(i===j)));
      options.forEach((el,j)=>{
        el.textContent=talk.choices[j].label;
        el.setAttribute('aria-pressed',String(answer===j));
      });
      part('ask').disabled=!result;
    }
    readers.forEach((el,i)=>el.onclick=()=>openBook(i));
    options.forEach((el,i)=>el.onclick=()=>openBook(id,i));
    part('ask').onclick=()=>openBook(id);
    const query=new URLSearchParams(location.search);
    const who=query.get('reader'),reply=query.get('answer');
    const first=pages.findIndex((page,index)=>page.name===who||String(index)===who);
    openBook(first<0?0:first,first>=0&&['0','1'].includes(reply)?Number(reply):-1);
  }
}
"""


def short_film(folder,wheel=False,*,field=False):
    """Publish an optional silent cut of the live client's captures with seekable chapters."""
    if folder is None:
        return ""
    meta=json.loads((folder/"chapters.json").read_text(encoding="utf-8"))
    chapters=meta["chapters"]
    if (not chapters or not 0<meta["duration"]<3600 or chapters[0]["at"]!=0 or
        not all(a["at"]<b["at"] for a,b in zip(chapters,chapters[1:])) or
        chapters[-1]["at"]>=meta["duration"]):
        raise ValueError("Film chapter order")
    movie=folder/("field.mp4" if field else "gestures.mp4")
    copy=TARGET/movie.name
    shutil.copyfile(movie,copy)
    if hashlib.sha256(movie.read_bytes()).digest()!=hashlib.sha256(copy.read_bytes()).digest():
        raise RuntimeError("Film copy mismatch")
    tryout=''
    if wheel:
        gesture_page(folder)
        tryout='<a href="gestures.html">点轮盘试手势 ↗</a>'
    def clock(at):
        minute,second=divmod(at,60)
        tail=(f"{second:.3f}".rstrip("0").rstrip(".")).partition(".")[2]
        return f"{int(minute):02}:{int(second):02}"+("."+tail if tail else "")
    buttons="".join(f'<button type="button" data-jump="{c["at"]}" data-note="{escape(c["note"])}" '
                    f'aria-pressed="{"true" if not i else "false"}"><span>{clock(c["at"])}</span>'
                    f'{escape(c["name"])}</button>' for i,c in enumerate(chapters))
    extra=""
    if field:
        controls=""
        rows=meta.get("captions",[])
        if rows:
            from field_reel import timed_text
            site=timed_text(rows,meta["frames"]).encode("utf-8")
            if (folder/"field.srt").read_bytes()!=site:
                raise ValueError("Caption source differs from the recording")
            (TARGET/"field.srt").write_bytes(site)
            json_lines=json.dumps(rows,ensure_ascii=False,separators=(",",":")).replace("<",r"\u003c")
            controls=('<button type="button" data-subtitles aria-pressed="false" aria-controls="encounter">招式字幕</button>'
                      f'<script type="application/json" id="subtitles">{json_lines}</script>')
        if meta.get("fps")!=20 or abs(meta["frames"]-20*meta["duration"])>.001:
            raise ValueError("Unexpected timing for frame controls")
        if hashlib.sha256(copy.read_bytes()).hexdigest()!=meta["sha256"]:
            raise ValueError("Mismatched camera run")
        extra=f"""
        <div class="file-strip" role="group" aria-label="逐帧看招" data-rate="20" data-count="{int(meta["frames"])}">
          <button type="button" data-by="-1" aria-controls="encounter">‹ 前一帧</button>
          <span class="frame" aria-hidden="true">1 / {int(meta["frames"])}</span>
          <button type="button" data-by="1" aria-controls="encounter">后一帧 ›</button>
          <button type="button" data-slow aria-pressed="false" aria-controls="encounter">半速</button>
          <button type="button" data-repeat aria-pressed="false" aria-controls="encounter">循环本段</button>{controls}
        </div>"""
        section,player,caption,title,poster="field","encounter","impact","等他举起木剑","sabre-duel-cut-0.png"
        description="点半速看刀锋落下，暂停后可以逐帧往前或往回看。"
        tryout='<a href="?pair=援手#compare">看步卒截刀 ↗</a>'
        if rows:
            tryout+='<a href="field.srt" download>字幕文件 ↓</a>'
    else:
        section,player,caption,title,poster="film","feature","moment","袖口的红线","stage-emote-wave-25.png"
        description="选一个动作，看看穿布衣和披重甲有什么不同。"
    equipment=("保留自 0.3.4。教头、山口与城下三处使用 Epic Fight、暮铁与亚麻和 Unbound。换剑和护援在另一处取景，关闭光影，排好站位后由士兵自行应战。末段的两名领主下马交锋。剪辑省去了等候和转场，旧人物簿画面保留在片中。"
               if field else "保留自 0.3.3。取景时使用 Epic Fight、暮铁与亚麻和 Unbound，玩家动作使用 Emotecraft。")
    arrangement="takes many" if len(chapters)>10 else "takes"
    return f"""<section id="{section}"><div class="line"><span class="number">实录</span>
    <h2>{title}</h2>{tryout}<a href="#top">回到卷首 ↑</a></div>
    <p>{'0.3.4' if field else '0.3.3'} 留影 · {meta["duration"]:g} 秒无声实录。{description}</p>
    <div class="screening">
      <video controls playsinline muted preload="metadata" width="1440" height="900" id="{player}" aria-label="实机短片 · {title}"
          poster="{poster}" src="{movie.name}">浏览器无法播放，可在下方打开原片。</video>
      <div class="{arrangement}" role="group" aria-label="选择实录片段">{buttons}</div>
    </div>{extra}<div class="film-caption"><span id="{caption}" aria-live="polite">{escape(chapters[0]["note"])}</span><a href="{movie.name}">打开原片 ↗</a></div>
    <details class="location"><summary>取景和模组</summary><p>{equipment}</p></details>
    </section>"""


STYLE+="""
.location{font-size:15px;color:#6a5034}.location summary{cursor:pointer;width:fit-content}
#field,#film{padding-top:24px}
:is(#field,#film)>.line{gap:3px 14px;padding-top:10px}
:is(#field,#film)>.line a+a{margin-left:1.1em}
:is(#field,#film)>p{margin:4px 0 11px;font-size:16px}
:is(#field,#film) h2{font-size:clamp(24px,3.2vw,36px)}
.screening{display:grid;grid-template-columns:minmax(0,1fr) 205px;align-items:center;gap:14px;background:#201d18;padding:12px;border:4px double #9a784b}
.screening video{display:block;width:100%;height:auto;max-height:max(370px,calc(100vh - 277px));background:#100d0b}
.screening video::cue{font-family:system-ui,"Microsoft Yahei",sans-serif;background:#15120ee0;color:#fff0c6}
.takes{display:grid;grid-template-columns:1fr;gap:clamp(3px,.55vh,6px)}
.takes button{display:flex;align-items:center;gap:10px;background:#352f27;text-align:left;padding:clamp(5px,calc(5vh - 31px),13px) 10px;line-height:1.36;color:#f9e5bf;border:1px solid #695339;cursor:pointer;font-size:16px}
.takes button[aria-pressed=true]{background:#e7c893;color:#372816;border-color:#ebcc87}
.takes button:hover{border-color:#fbda9c}.takes button:focus-visible{outline:2px solid #fff}
.takes span{min-width:49px;font:14px Georgia,serif;font-variant-numeric:tabular-nums;opacity:.85}
.film-caption span{flex:1 1 75%}.film-caption{padding:9px 0;display:flex;justify-content:space-between;gap:10px;flex-wrap:wrap;font-size:16px}.film-caption a{white-space:nowrap;color:#773b20}
@media(max-width:960px){.screening{display:block;padding:7px}.takes{margin-top:8px;grid-template-columns:repeat(4,minmax(0,1fr))}.takes button{padding:8px 2px;gap:6px;justify-content:center}}
@media(max-width:740px){
 .routes+nav a:is([href="#field"],[href="#film"],[href="#footwork"]){grid-column:span 2}
 :is(#field,#film)>.line{gap:3px 11px}
 :is(#field,#film)>p{font-size:15px;line-height:1.6}
 #field,#film{padding-top:14px}
 .takes{grid-template-columns:repeat(3,minmax(0,1fr))}
 .film-caption{font-size:15px;gap:3px}
 .film-caption span{flex-basis:100%}
}
@media(max-width:570px){
 :is(#field,#film) h2{flex:1 0 75%}
 :is(#field,#film)>.line a{margin-left:0}
 :is(#field,#film)>.line a+a{margin-left:auto}
 .takes{grid-template-columns:1fr 1fr;gap:4px}
 .takes button{font-size:14px;padding:8px 1px;gap:5px}
 .takes span{min-width:41px;font-size:12px}
}
.file-strip{display:flex;align-items:center;gap:6px;flex-wrap:wrap;background:#362d22;padding:8px 12px;border:1px solid #9a784b;border-top:0}
.file-strip button{font:inherit;font-size:15px;border:1px solid #8e744d;border-radius:2px;padding:4px 12px;color:#eee1be;background:#2b231b;cursor:pointer}
.file-strip button[data-slow]{margin-left:auto}
.file-strip span{font:16px/1.25 Georgia,serif;color:#f7d599;font-variant-numeric:tabular-nums;min-width:91px;text-align:center}
.file-strip button:hover,.file-strip button:focus-visible{border-color:#f1d982}
.file-strip button[aria-pressed="true"]{background:#f1ce90;color:#332516}
.file-strip button:disabled{opacity:.56;cursor:default}
@media(max-width:595px){
 .file-strip{display:grid;grid-template-columns:1fr 1fr 1fr;gap:5px;padding:7px}
 .file-strip button{font-size:14px;padding:7px 3px}
 .file-strip button[data-slow]{margin:0}
 .file-strip:not(:has([data-subtitles])) button[data-repeat]{grid-column:2 / 4}
 .file-strip span{font-size:14px;min-width:0}
 .takes{margin-top:5px}
}
@media(min-width:961px){
 .takes.many{gap:clamp(3px,.48vh,6px)}
 .takes.many button{font-size:15px;padding-block:clamp(3px,calc(3.48vh - 23px),10px)}
}
@media(min-width:375px) and (max-width:570px){
 .takes.many{grid-template-columns:repeat(3,minmax(0,1fr))}
 .takes.many button{font-size:13px;gap:4px}
 .takes.many span{font-size:11px;min-width:36px}
}
@media print{#film,#field{display:none}}
"""
SCRIPT+="""
{
  const movies=[...document.querySelectorAll('.screening video')];
  for (const film of movies){
    const block=film.closest('section');
    const cuts=[...block.querySelectorAll('[data-jump]')];
    const caption=block.querySelector('.film-caption span');
    let selected=0;
    const mark=i=>{
      if(i===selected)return;
      selected=i;
      cuts.forEach((button,k)=>button.setAttribute('aria-pressed',k===i));
      caption.textContent=cuts[i].dataset.note;
    };
    const strip=block.querySelector('.file-strip');
    const output=strip?.querySelector('.frame');
    const repeat=strip?.querySelector('[data-repeat]');
    const slow=strip?.querySelector('[data-slow]');
    const step=strip?[...strip.querySelectorAll('[data-by]')]:[];
    const fps=Number(strip?.dataset.rate)||20,count=Number(strip?.dataset.count);
    const subtitles=strip?.querySelector('[data-subtitles]');
    if(subtitles){
      if('VTTCue' in window&&'addTextTrack' in film){
        const sheet=film.addTextTrack('subtitles','中文 · 出招提示','zh-CN');
        sheet.mode='hidden';
        for(const [a,b,line] of JSON.parse(block.querySelector('#subtitles').textContent)){
          const cue=new VTTCue(a/fps,b/fps,line);
          cue.snapToLines=false;cue.line=73;
          sheet.addCue(cue);
        }
        const display=()=>subtitles.setAttribute('aria-pressed',String(sheet.mode==='showing'));
        subtitles.onclick=()=>{sheet.mode=sheet.mode==='showing'?'hidden':'showing';display()};
        film.textTracks.addEventListener('change',display);
      }else subtitles.hidden=true;
    }
    const start=i=>i<cuts.length?Math.round(Number(cuts[i].dataset.jump)*fps):count;
    let repeating=false,seek=-1;
    const clamp=k=>Math.max(0,Math.min(k,count-1));
    const frame=()=>clamp(Math.floor(film.currentTime*fps+.00001));
    const paint=k=>{
      if(!output)return;
      output.textContent=(k+1)+' / '+count;
      step[0].disabled=k<=0;
      step[1].disabled=k>=count-1;
    };
    const cue=k=>{
      let n=cuts.length-1;
      while(n>0&&k<start(n))n--;
      mark(n);paint(k);
    };
    const jumpTo=(tick,go)=>{
      if(!go)film.pause();
      seek=tick;
      cue(tick);
      film.currentTime=(tick+(go?0:.25))/fps;
      if(go)film.play().catch(()=>{});
    };
    cuts.forEach((button,i)=>button.onclick=()=>jumpTo(start(i),true));
    for(const button of step)button.onclick=()=>{
      const next=clamp((seek<0?frame():seek)+Number(button.dataset.by));
      jumpTo(next,false);
    };
    if(strip){
      paint(0);
      slow.onclick=()=>{
        const half=film.playbackRate!==.5;
        film.playbackRate=half ? .5 : 1;
        slow.setAttribute('aria-pressed',String(half));
      };
      film.addEventListener('ratechange',()=>slow.setAttribute('aria-pressed',String(film.playbackRate===.5)));
      repeat.onclick=()=>{
        repeating=!repeating;
        repeat.setAttribute('aria-pressed',String(repeating));
        if(repeating)jumpTo(start(selected),true);
      };
    }
    const update=()=>{
      if(film.seeking)return;
      if(!strip){
        let n=cuts.length-1;
        while(n>0&&Number(cuts[n].dataset.jump)>film.currentTime+.015)n--;
        mark(n);return;
      }
      if(seek>=0&&Math.abs(film.currentTime*fps-seek)<.01)seek=-1;
      const k=frame();
      if(repeating&&!film.paused&&k>=start(selected+1)){
        jumpTo(start(selected),true);return;
      }
      cue(k);
    };
    film.addEventListener('timeupdate',update);
    film.addEventListener('seeked',()=>{seek=-1;update()});
    film.addEventListener('ended',()=>{if(repeating)jumpTo(start(selected),true)});
    if(strip&&'requestVideoFrameCallback' in film){
      const framePresented=()=>{update();film.requestVideoFrameCallback(framePresented)};
      film.requestVideoFrameCallback(framePresented);
    }
    film.addEventListener('play',()=>{
      pause();
      for (const other of movies) if (other!==film) other.pause();
    });
    play.addEventListener('click',()=>film.pause());
    shots.forEach(el=>el.addEventListener('click',()=>film.pause()));
    document.addEventListener('visibilitychange',()=>{if(document.hidden)film.pause()});
    if('IntersectionObserver' in window)new IntersectionObserver(items=>{
      if(!items[0].isIntersecting&&!document.fullscreenElement)film.pause();
    }).observe(block);
  }
}
"""


def picture(entry,no):
    key,title,note=entry
    source=FOREIGN.get(key,SHOTS/f"v3-{key}.png")
    name=key+".png"
    width,height=copy_frame(source,name,compact=key in CURRENT)
    eager="eager" if no<=3 else "lazy"
    mark=' class="cover"' if no==1 else ' class="compact"' if width==640 else ''
    if key=="red-thread":
        mark+=' id="first-march"'
    if key=="thread-later":
        mark+=' id="homecoming"'
    return f"""<figure{mark}><a class="shot" href="{name}"><img src="{name}" width="{width}" height="{height}" loading="{eager}" alt="{escape(title)}"></a>
    <figcaption><b><i>{no:02}</i>{escape(title)}</b>{escape(note)}</figcaption></figure>"""


def volume(n):
    chars="零一二三四五六七八九"
    if 1<=n<10:
        return chars[n]
    if 10<=n<100:
        tens,ones=divmod(n,10)
        return (chars[tens] if tens>1 else "")+"十"+(chars[ones] if ones else "")
    return str(n)


def footwork(folder):
    """An optional synchronized record of four real, staged AI encounters."""
    if not folder:
        return ""
    source=folder/"footwork.mp4"
    info=json.loads((folder/"footwork.json").read_text(encoding="utf-8"))
    cases=("novice","step","wall","counter")
    files={f"v3-feet-{name}-{i:02d}.png" for name in cases for i in range(24)}
    if (tuple(info["lanes"])!=cases or info["fps"]!=20 or info["frames"]!=24 or
           set(info["inputs"])!=files or hashlib.sha256(source.read_bytes()).hexdigest()!=info["sha256"]):
        raise ValueError("Unexpected footwork recording")
    copy=TARGET/source.name
    shutil.copyfile(source,copy)
    if hashlib.sha256(copy.read_bytes()).hexdigest()!=info["sha256"]:
        raise ValueError("Footwork copy differs")
    return """<section id="footwork">
    <div class="line"><span class="number">旧影 · 过招</span><h2>同一路口，四次交手</h2><a href="#top">回到卷首 ↑</a></div>
    <p>看黄盾后面的民兵。前三次迎面重劈，最后一次横斩。选一场放大，拖动进度逐帧比较。</p>
    <div class="yard">
      <div class="lanes">
        <div class="crossing" data-focus="all">
          <video id="duels" aria-label="四场交锋同时回放，左上新兵，右上侧闪，左下盾墙，右下还击" width="1920" height="1200" playsinline muted loop preload="auto" src="footwork.mp4"></video>
          <div class="quarters" aria-hidden="true">
            <span>一　新兵</span><span>二　侧闪</span><span>三　盾墙</span><span>四　还击</span>
          </div>
        </div>
        <div class="filmline">
          <button type="button" id="playDuel" aria-controls="duels">播放</button>
          <button type="button" data-nudge="-1" aria-label="往前一帧">‹</button>
          <input type="range" min="0" max="23" step="1" value="0" id="seekDuel" aria-label="四场交手的共同进度">
          <button type="button" data-nudge="1" aria-label="往后一帧">›</button>
          <output id="frameDuel" for="seekDuel">1 / 24</output>
          <button type="button" id="slowDuel" aria-controls="duels" aria-pressed="true">半速</button>
        </div>
        <div class="beats" role="group" aria-label="跳到某个动作">
          <button type="button" data-instant="0">起手</button>
          <button type="button" data-instant="5">让步</button>
          <button type="button" data-instant="9">横斩</button>
          <button type="button" data-instant="15">重劈</button>
          <button type="button" data-instant="20">还击</button>
        </div>
      </div>
      <div class="breakdown" role="group" aria-label="切换单场与四场对照">
        <button type="button" data-lane="all" aria-pressed="true"><b>四场并看</b></button>
        <button type="button" data-lane="0" aria-pressed="false"><b>一　刚入伍</b><span>抬盾慢了。挨了一刀，少了 5.95 点生命。</span></button>
        <button type="button" data-lane="1" aria-pressed="false"><b>二　换发铁帽棉甲</b><span>第 3 刻看出刀路。刀落下时，他已经侧移近两格。</span></button>
        <button type="button" data-lane="2" aria-pressed="false"><b>三　奉命结盾墙</b><span>盾接下这一刀。他被震退，暂时举不起盾。</span></button>
        <button type="button" data-lane="3" aria-pressed="false"><b>四　盾后还击</b><span>第 8 刻挡住横斩，5 刻后还手，对手也有时间举盾。</span></button>
      </div>
    </div>
    <p class="yardnote">四场实录各取 24 帧，以对手开始出招的画面对齐。预设站位、兵种、军令和第一招，双方各自判断如何应对。受击、距离和时机取自游戏服务器，动作到达画面稍有延迟。<a href="footwork.mp4">看无字原片 ↗</a></p>
    </section>"""


STYLE+="""
.yard{display:grid;grid-template-columns:minmax(0,1fr) minmax(248px,26%);gap:15px;padding:12px;border:4px double #9b794e;background:#251e17;color:#f5e7c7}
.crossing{aspect-ratio:8/5;overflow:hidden;position:relative;background:#16120d;isolation:isolate}
.crossing video{display:block;width:100%;height:100%;transform-origin:0 0}
.crossing[data-focus="0"] video{transform:scale(2)}
.crossing[data-focus="1"] video{transform:translateX(-100%) scale(2)}
.crossing[data-focus="2"] video{transform:translateY(-100%) scale(2)}
.crossing[data-focus="3"] video{transform:translate(-100%,-100%) scale(2)}
.quarters{display:grid;grid-template-columns:1fr 1fr;grid-template-rows:1fr 1fr;position:absolute;inset:0;pointer-events:none}
.crossing:not([data-focus="all"]) .quarters{display:none}
.quarters span{font-size:clamp(13px,1.2vw,16px);background:#211910d9;align-self:start;justify-self:start;padding:3px 12px;border-right:1px solid #f1d088;border-bottom:1px solid #f1d088}
.quarters:before,.quarters:after{content:"";position:absolute;background:#2a2118}
.quarters:before{inset:50% 0 auto;height:2px}
.quarters:after{inset:0 auto 0 50%;width:2px}
.yard button{font:inherit;line-height:1.5;font-size:16px;padding:6px 10px;color:#efdeb7}
.yard button:focus-visible,.yard input:focus-visible{outline:2px solid #ffdf9c;outline-offset:2px}
.yard button:hover{border-color:#ffecbe}
.yard button[aria-pressed=true]{background:#f0d397;color:#302014}
.breakdown{display:grid;grid-template-rows:auto repeat(4,1fr);gap:7px}
.breakdown button{text-align:left;background:#302a22;padding:8px 14px}
.breakdown button:first-child{text-align:center}
.breakdown b,.breakdown span{display:block}
.breakdown b{font-size:18px}
.breakdown span{font-size:15px;margin-top:.25em;line-height:1.6}
.filmline{display:flex;gap:8px;align-items:center;margin:10px 0}
.filmline input{width:0;flex:1;min-width:40px;accent-color:#f0d397;cursor:pointer}
.filmline button{min-width:36px}
.filmline button:disabled{opacity:.42;cursor:default}
.filmline output{white-space:nowrap;min-width:4.2em;text-align:center}
.beats{display:grid;grid-template-columns:repeat(5,minmax(0,1fr));gap:6px}
.beats button{background:transparent}
.yardnote{font-size:15px}
@media(max-width:910px){
 .yard{grid-template-columns:minmax(0,1fr);gap:9px}
 .breakdown{grid-template-columns:1fr 1fr;grid-template-rows:auto auto auto}
 .breakdown button:first-child{grid-column:1/-1}
}
@media(max-width:530px){
 .yard{padding:6px}
 .yard button{font-size:14px;padding:7px 4px}
 .quarters span{font-size:12px;padding:1px 5px}
 .filmline{gap:4px;margin:7px 0}
 .filmline output{font-size:13px;min-width:3.6em}
 .filmline button{min-width:28px}
 .breakdown b{font-size:15px}
 .breakdown button{padding:6px}
 .breakdown span{font-size:14px;line-height:1.5}
}
"""

SCRIPT+="""
{
  const box=document.getElementById('footwork');
  if(box){
    const one=q=>box.querySelector(q),all=q=>[...box.querySelectorAll(q)];
    const v=one('video'),step=one('#seekDuel'),play=one('#playDuel'),slow=one('#slowDuel');
    const lanes=all('[data-lane]'),film=one('.crossing');
    let desired=null;
    const sync=()=>{
      const f=desired===null?Math.max(0,Math.min(23,Math.floor(v.currentTime*20))):desired;
      step.value=f;
      one('#frameDuel').textContent=(f+1)+' / 24';
      one('[data-nudge="-1"]').disabled=f===0;
      one('[data-nudge="1"]').disabled=f===23;
    };
    const seek=i=>{
      v.pause();
      desired=Math.min(23,Math.max(0,i));
      sync();
      if(v.readyState>=1)v.currentTime=(desired+.5)/20;
    };
    step.oninput=()=>seek(+step.value);
    all('[data-nudge]').forEach(b=>b.onclick=()=>seek(+step.value+Number(b.dataset.nudge)));
    all('[data-instant]').forEach(b=>b.onclick=()=>seek(+b.dataset.instant));
    lanes.forEach(b=>b.onclick=()=>{
      film.dataset.focus=b.dataset.lane;
      lanes.forEach(t=>t.setAttribute('aria-pressed',String(b===t)));
    });
    let raf=0;
    function follow(){
      sync();
      if(!v.paused)raf=requestAnimationFrame(follow);
    }
    v.defaultPlaybackRate=.5;
    v.playbackRate=.5;
    v.onloadedmetadata=()=>{if(desired!==null)seek(desired)};
    v.onseeked=()=>{
      if(desired!==null&&Math.floor(v.currentTime*20)===desired)desired=null;
      sync();
    };
    v.onplay=()=>{
      document.querySelectorAll('.screening video').forEach(a=>a.pause());
      play.textContent='暂停';
      cancelAnimationFrame(raf);follow();
    };
    v.onpause=()=>{play.textContent='播放';cancelAnimationFrame(raf);sync()};
    play.onclick=()=>{
      if(!v.paused){v.pause();return}
      desired=null;
      if(+step.value===23)v.currentTime=0;
      v.play().catch(()=>{play.textContent='播放'});
    };
    slow.onclick=()=>{
      const half=v.playbackRate!==.5;
      v.playbackRate=half ? .5 : 1;
      slow.setAttribute('aria-pressed',String(half));
    };
    document.querySelectorAll('.screening video').forEach(a=>a.addEventListener('play',()=>v.pause()));
    document.addEventListener('visibilitychange',()=>{if(document.hidden)v.pause()});
    if('IntersectionObserver' in window)new IntersectionObserver(entries=>{
      if(!entries[0].isIntersecting)v.pause();
    }).observe(film);
    sync();
  }
}
"""


def main():
    ap=argparse.ArgumentParser(description=__doc__)
    for extension in ("tour","epic","better","fast","saddle","reins",
                      "flax","haze","clear","woven","brocade","linen","faces","before","past","stage","beech","mass","reface","unwoven","sabre","rapier","foil","charge"):
        ap.add_argument("--"+extension,type=Path,help="Path to the local screenshots directory")
    ap.add_argument("--chronicle",type=Path,default=SHOTS,help="Directory of v3-*.png captures for the campaign and 0.3.6 chapters")
    ap.add_argument("--archive",action="append",default=[],help="Label older session captures with group=version")
    ap.add_argument("--companions",type=Path,help="Directory containing v3-company.json and the 24 companion captures (auto-detected in --chronicle)")
    ap.add_argument("--footwork",type=Path,help="Directory containing the optional four-lane reel and its verified frame list")
    ap.add_argument("--wheel",action="store_true",help="Add the wheel for the original 42 second film")
    ap.add_argument("--field",type=Path,help="Directory containing field.mp4 and chapters.json")
    ap.add_argument("--movie",type=Path,help="Directory containing gestures.mp4 and chapters.json")
    ap.add_argument("--epic-action",default="melee-43")
    ap.add_argument("--better-action",default="melee-85")
    args=ap.parse_args()
    for label in args.archive:
        if not re.fullmatch(r"[a-z]+=\d+\.\d+\.\d+", label):
            ap.error("Archive groups require name=version")
        key,value=label.split("=",1)
        if not isinstance(getattr(args,key,None),Path):
            ap.error("No photo set for "+key)
        VINTAGE[key]=value
    COVER=setup(args)
    TARGET.mkdir(exist_ok=True,parents=True)
    items=[COVER]+[row for _,_,_,rows in CHAPTERS for row in rows]
    assert len({row[0] for row in items})==len(items)
    for key,_,_ in items:
        assert FOREIGN.get(key,SHOTS/f"v3-{key}.png").is_file(),f"Missing capture {key}"
    if args.movie and not args.stage:
        ap.error("--movie also requires --stage for the cover image")
    if args.wheel and not args.movie:
        ap.error("--wheel requires --movie")
    reel=short_film(args.movie,args.wheel)
    if args.field and not args.sabre:
        ap.error("--field requires --sabre for the cover image")
    footage=short_film(args.field,field=True)
    film_link=('<a href="#field">战斗短片</a>' if footage else '')+('<a href="#film">手势短片</a>' if reel else '')
    foot=footwork(args.footwork)
    if foot:
        film_link+='<a href="#footwork">步法对照</a>'
    if args.companions is None and (args.chronicle/"v3-company.json").is_file():
        args.companions=args.chronicle
    camp=conversations(args.companions)
    more="，另有 24 幅可试选的旅伴问答" if camp else ""
    tour='<a href="#company">八位旅伴</a>' if camp else ''
    for label,key in (("军伍","B"),("点名","J"),("从军",""),("人物线","P"),("驻防",""),("重逢",""),("现场",""),("驿信",""),("天下","U"),("年表",""),("相识",""),("婚恋",""),("家宅",""),("孩子",""),("本领",""),("商行",""),("交涉",""),("城战",""),("航海","")):
        prompt=f'<kbd>{key}</kbd>' if key else ''
        tour+=f'<a href="#{ROUTES[label]}">{prompt}{label}</a>'
    def anchor(label,i):
        # Keep old numbered links to the surviving chapters independent of the new ones.
        return ROUTES.get(label,f"ch{i-len(ROUTES)}")
    links="".join(f'<a href="#{anchor(label,i)}">{escape(label)}</a>' for i,(label,*_) in enumerate(CHAPTERS,1)
                  if label not in ROUTES)
    parts=[f"""<!doctype html>
<html lang="zh-CN"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>方块与王冠　远关与故人 · {VERSION}</title><style>{STYLE}</style></head>
<body><header id="top"><div class="wrap">
<div class="kicker"><span>单人战役　 ／　 实机图集　 ·　 {VERSION}</span><span>MINECRAFT 1.20.1　 /　 FORGE 47.4.10</span></div>
<h1>方块与王冠 <span>远关与故人</span></h1>
<nav class="routes" aria-label="战役玩法">{tour}</nav>
<nav aria-label="实拍与别册">{film_link}<a href="#compare">对照</a><a href="#cast">动作</a>{links}<small>点击放大　 ←　→ 翻页</small></nav>
</div></header><main>{picture(COVER,1)}{START}{camp}{footage}{foot}{reel}{comparisons({item[0] for item in items})}{on_parade()}"""]
    no=2
    for i,(label,heading,text,rows) in enumerate(CHAPTERS,1):
        # The final chapter of the preceding album was the campaign timeline.
        former_number=f' id="ch{len(CHAPTERS)-len(ROUTES)+1}"' if label=="年表" else ""
        parts.append(f"""<section id="{anchor(label,i)}"><div class="line"><span class="number">卷{volume(i)}</span>
<h2{former_number}>{escape(heading)}</h2><a href="#top">回到卷首 ↑</a></div><p>{escape(text)}</p><div class="grid">""")
        for row in rows:
            parts.append(picture(row,no))
            no+=1
        parts.append("</div></section>")
    parts.append(f"""</main>
<footer>共 {no-1} 幅实机原图与 72 帧角色动作{more}。拍摄于 Minecraft 1.20.1 Forge。大图为 1440 × 900 或 2160 × 1350，部分小窗留影为 640 × 480。卷首十九章记录 0.3.6 的战役玩法，年表来自同一局完整开局。其余各组独立取景，有些画面安排了机位、兵力、装备和物资。其他卷保留早期版本的城镇、动作、装备和取景对照。短片、旧照及其按键提示以拍摄时的版本为准。图册可离线查看。按 Esc 关闭大图。</footer>
<dialog aria-labelledby="caption"><img id="photo" alt=""><div class="controls"><button id="prev" aria-label="上一幅">←</button>
<span id="caption" aria-live="polite"></span><a id="full" target="_blank" rel="noopener">原图</a>
<button id="next" aria-label="下一幅">→</button><button id="back" aria-label="关闭大图">×</button></div></dialog>
<script>{SCRIPT}</script></body></html>""")
    (TARGET/"index.html").write_text("\n".join(parts),encoding="utf-8")
    print(f"{no-1} stills + 72 motion frames verified. Open {TARGET/'index.html'}")


if __name__=="__main__":
    main()

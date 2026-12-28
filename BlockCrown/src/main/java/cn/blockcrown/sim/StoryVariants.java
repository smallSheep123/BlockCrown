package cn.blockcrown.sim;

import static cn.blockcrown.sim.StoryText.*;

/** Role and continuity edits from 八国战线_对照项目复审 §3–4 and 八位伙伴_对照项目复审 §3–4.
 * Bits are local to a chapter. Record just those facts, not a second copy of the script.
 * Zero always means the original chapter so existing receipts remain readable. */
final class StoryVariants {
    private StoryVariants(){}
    static boolean publicChoice(int code){
        return switch(code){case 831,1131,1231,1431,1831,2231->true;default->false;};
    }
    static final int FIRST=1,SECOND=2,THIRD=4,FOURTH=8,INHERITED=16;
    // Bit 5 is reserved for a reply decided by settlement. Lower bits retain
    // the conditions at acceptance. Chapters 103 and 152 have a free third bit.
    static final int SETTLED=32;
    static int flag(boolean set,int bit){return set?bit:0;}
    static boolean has(int mask,int bit){return (mask&bit)!=0;}
    /** Receipts belong to the answer actually signed. Do not let a partial save
     * turn an instruction or a military order into a later political outcome.
     * Act 153 keeps both of the bell bits, including THIRD. */
    static boolean canSettle(int k,int act,int pick,int mask){
        if(!has(mask,SETTLED))return true;
        return switch(100*k+10*act+pick){
            case 1031->!has(mask,FIRST|THIRD);
            case 1033->has(mask,THIRD)&&!has(mask,FIRST);
            case 1522->!has(mask,FIRST);
            case 932,1933,2332->!has(mask,THIRD);
            case 1532,1533->true;
            default->false;
        };
    }
    static boolean fighting(Campaign c,int a,int b){
        return c.domain.hostile(c.compact.decrees.effective(a),c.compact.decrees.effective(b));
    }
    static boolean seal(Campaign c){
        return c.compact.estates.sealReturned()||c.stories.choice(20,3)==1&&!c.stories.failed(20,3);
    }
    static int context(Campaign c,int k,int act){
        if(k<8)return CompanionLines.context(c,k,act);
        Compact q=c.compact;
        int side=(k-8)/2,head=c.war.nations[side].ruler;
        Stories s=c.stories;
        boolean successor=act==3&&q.decrees.effective(side)==Dominion.CROWN;
        // A personal verdict can close the weekly event without a vote.
        boolean elected=k==11&&(q.estates.outcome(1)>0||head==2||s.choice(10,3)==1&&!s.failed(10,3));
        // 跨线裁定 §4–5. The office changes before the opening line too. A
        // factual exception (the granary or Sair) precedes a change of ruler.
        int facts=switch(k*10+act){
            case 82->flag(head==1,FIRST);
            case 83->flag(head==1||successor,FIRST)|flag(s.choice(0,3)==3,SECOND);
            case 92,93->head==1?FIRST:flag(q.detained(1)==Compact.RETIRED,SECOND);
            case 102->(!fighting(c,1,3)?THIRD:c.sites.get(21).faction==q.decrees.effective(1)?SECOND:FIRST)
                |flag(head==2,FOURTH);
            case 103->flag(head==2,FIRST);
            case 112->flag(elected,FIRST);
            case 113->(elected||successor?FIRST|flag(head!=3||successor,SECOND):0)
                |flag(c.tales.links[1].path==Tales.VILLAGE,THIRD);
            case 123->flag(q.estates.sairDelivered(),FIRST);
            case 132->q.estates.sairDelivered()?FIRST:s.choice(12,3)==2?SECOND:s.choice(12,3)==1?THIRD:
                flag(s.sairWhere()==3,FOURTH);
            case 141->flag(head==7,FIRST)|flag(s.choice(3,4)==1,SECOND);
            case 142->flag(head==7,FIRST);
            case 143->flag(head==7||successor,FIRST);
            case 151->flag(q.detained(7)==Compact.HOUSE,SECOND);
            case 152->head==7?FIRST:flag(q.detained(7)==Compact.HOUSE,SECOND);
            case 153->(head==7?FIRST:flag(q.detained(7)==Compact.HOUSE,SECOND))|(s.choice(3,4)<<2);
            case 163->s.stores(c)==4?SECOND:c.fronts.ninth?FIRST:FOURTH;
            case 172,173->flag(q.estates.outcome(4)==2,FIRST)|flag(q.detained(9)==Compact.RETIRED,SECOND);
            case 182->flag(s.stage(5)>=2,FIRST);
            case 183->flag(head==-1&&q.estates.outcome(5)==2||successor,FIRST);
            case 203->flag(seal(c)||successor,FIRST);
            case 211,212->flag(seal(c),FIRST);
            case 213->flag(c.fronts.deals[3].term==1,FIRST);
            case 221->flag(head==15,FIRST);
            case 223->flag(head==15||successor,FIRST)|flag(s.choice(7,3)==2,SECOND);
            case 232->flag(q.estates.outcome(7)>0,FIRST);
            case 233->head==15?FIRST:flag(q.estates.outcome(7)==1,SECOND);
            default->0;
        };
        return facts|flag(successor,INHERITED);
    }
    static final class Edit {
        final Chapter original;
        String words,objective;
        Answer[] answers;
        Edit(Chapter source){original=source;words=source.speech();objective=source.objective();}
        void preface(String intro){words=intro+words;}
        void change(int number,String label,String line){
            Answer a=(answers==null?original.answers():answers)[number-1];
            change(number,label,line==null?a.undertaking():"",line==null?a.reply():line);
        }
        void change(int number,String label,String undertaking,String reply){
            if(answers==null)answers=original.answers().clone();
            Answer a=answers[number-1];
            answers[number-1]=new Answer(label==null?a.label():label,undertaking,reply);
        }
        void append(int number,String ending){
            Answer a=(answers==null?original.answers():answers)[number-1];
            change(number,null,a.undertaking(),a.reply()+ending);
        }
        Chapter build(){return new Chapter(original.title(),words,objective,answers==null?original.answers():answers);}
    }
    private static Chapter settled(int k,int act,int mask){
        int slot=k*10+act;
        boolean alternate=has(mask,THIRD);
        int base=mask&~SETTLED;
        if(slot==103||slot==152)base&=~THIRD;
        Edit v=new Edit(chapter(k,act,base));
        switch(slot){
            case 103->{
                if(alternate)v.change(3,null,"行，我跟你。可你还没自己的旗，船先停在双桅镇。哪天你立了旗，捎个话，我当天就起锚。");
                else v.change(1,null,"跑了三个地方，嗓子都哑了。票箱开了三遍，竟真是我。明天我去拿钥匙。");
            }
            case 193->v.change(3,null,"行，哪天你立了门户，叫人来接我。账册我先抱着。丑话说在前头，我头一个查的就是你的账。");
            case 152->v.append(2,alternate?"冠都塞到我手里了，小点声，城里人还没醒。":"没闹成也好。那几个动刀的得连夜走，我去送送。");
            case 93,153,233->{
                v.change(2,null,"好，我应下了。眼下什么都还没着落，等回家再说。");
                if(slot==153)v.change(3,null,"剑留在墙上，其余的我自己收拾。弟兄们也都散了，别再去打扰他们。");
            }
        }
        return v.build();
    }
    static Chapter chapter(int k,int act,int mask){
        if(k>=8&&has(mask,SETTLED))return settled(k,act,mask);
        Chapter source=ALL[k].chapters()[act-1];
        if(mask==0)return source;
        Edit v=new Edit(source);
        if(k<8){CompanionLines.apply(v,k,act,mask);return v.build();}
        boolean first=has(mask,FIRST),second=has(mask,SECOND);
        switch(k*10+act){
            // 赤岭 and the delivery in 桑禾《营门前》.
            case 82->v.words="印是交了，城墙上还缺着梁。赤脊镇的人总得过冬，不能四面漏风。木头上哪儿弄，你替我拿个主意。";
            case 83->{
                if(first){
                    v.words="印不在我手里了。可越界取木的口令是我下的，跟芮娜没关系。你带来的东西，我一眼就认出来了。";
                    v.change(2,null,"地契我是给不了你了。这匣旧银你拿走，今天的话，就当没说过。");
                }
                if(second){
                    v.preface("你送来的那个人，我没敢见。关在哪儿，底下人没说，我也没问。");
                    v.append(1,"名字一念完，我就叫人去开牢门。里头没人。");
                }
            }
            case 92->{
                if(first){
                    v.words="这张征令是侯爷写的，如今送来等我盖印。上回带走的人还没还回来，这印我盖不下去。你说怎么办？";
                    v.change(2,"把征令撤了",null);
                    v.change(3,null,"你掏钱，换回来一村子的儿子，我谢谢你。这笔钱记我名下，别找河谷的人要。");
                }else v.words="我印都交了，征令还往我这儿送，上头连人家的独子都写了。我不接。你说怎么办？";
            }
            case 93->{
                if(first){
                    v.words="侯府顶上挂的是河谷的旗了。地都荒着，大伙儿急了，就把我推了上来。趁这会儿没人，你说句实话，我接着干，还是把位子还给侯爷？";
                    v.change(1,"请侯爷回来，你盯着他",null);
                    v.change(2,"你接着当",null);
                }else v.words="印我交了，河谷的旗可没交。侯府说我如今是闲人。闲人好啊，想说什么说什么。";
            }
            // 河誓
            case 102->{
                if(has(mask,FOURTH))v.change(3,"当众把封令撕了",null);
                v.words=has(mask,FOURTH)&&!has(mask,THIRD)?
                    "如今我掌舵了，赫罗那道封令还压在桌上。守关的天天跑来问，这河到底封不封。你站哪头？":first?
                "赫罗要我拿船堵死白石渡。村子是暮砧的，水道可在我船底下，一堵，一粒粮都过不去。两岸吃的是同一条河的水。封令你看过了，你站哪头？":
                second?"白石渡挂上咱们的旗了，可对岸的人也靠这条河吃饭。赫罗还是要我封，一粒粮都不许过。你站哪头？":
                "仗都停了，赫罗的封令还没收回去，说是要防着下一回。你说，我是照办，还是替他把这令收了？";
            }
            case 103->{
                if(!first)break;
                v.words="总督轮到我当了。水手们跑来问，我还算不算灰帆的人，把我问住了。往后船往哪儿开，你给句实在话。";
                v.change(1,"立个约，到期照样开票","行，票箱钥匙我这就挂到码头上，谁都看得见。输了就输了，我回去开船，总比不敢开箱强。");
                v.change(2,"总督还给赫罗，你管船",null);
            }
            case 112->{
                v.words="票都投完了，那摞请愿书还堆在我桌上。外头打着仗，谁有空念它。你拿走吧，压箱底也好，送回双桅镇也好，随你。";
                v.change(1,"收进旧档","锁柜子里吧，钥匙别弄丢。哪天有人来问，还找得着。");
                v.change(2,"送回双桅镇","他们还肯收？那就好。名单叫他们留着，下回推举还用得上。");
            }
            case 113->{
                if(!first)break;
                v.words="票投完了，账还没完。第七辆车压根没有过。守关缺钱，我就在账上多写了一辆。你说，这页账该往哪儿送？";
                v.change(1,"把假账念给两岸的人听","念吧。我关了半辈子的门，也不差这一回。念大声点，后排的人耳朵背。","两岸都念过了？我关了半辈子的门，也不差这一回。往后谁再来查账，叫他问河边那些人去。");
                v.change(2,"补上亏空，不再提","那辆假车的钱，你倒拿真钱给我补上了。墙没塌，今晚我能睡个好觉。");
                v.change(3,"拿假账跟他要价",second?"闹了半天，你也是来收过关费的。可惜啊，那扇门不归我开了。":null);
            }
            // 银杉 · 跨线裁定 §2
            case 123->{
                if(first){
                    v.words="赛尔交给赤岭了。他们问是谁点的火，他说了。可到现在也没人来问我，我是什么时候知道的。";
                    v.change(1,"请赤岭送赛尔来银杉镇对质",null);
                    v.change(2,"女王知情的事，不提了","他在赤岭该说的都说了，就是没人问起我。我欠你一份情。死者那边，我还是没话可说。");
                }
            }
            case 132->{
                if(first){
                    v.words="人交给赤岭了。我没拦，也没去送。鹿道图还在我这儿。你要是还肯帮我，就去问问清楚，那天夜里是谁点头让他走那条路的。";
                    v.change(1,"托人照看赛尔","他欠的，该他自己还。你能叫人给他端碗热水，就算我欠你一回。");
                }else if(second)v.words="赛尔走了，走的还是我小时候教他的那条路。我没拦，也没送。图还在我这儿，你要就拿去。";
                else if(has(mask,THIRD))v.words="审也审过了，人还押在银杉镇。我这辈子没怎么求过人，今天求你一回，放赛尔走吧。";
                else v.words="赛尔从你手里跑掉那晚，回了我这儿，在门口坐着，一句话也不说。是走是留，你一句话。算我求你，放他走吧。";
            }
            // 暮砧
            case 141->{
                if(second){
                    v.words=first?"钟又响了，我听见了。锁是我叫人上的，钥匙现在在格兰那儿。那天夜里的事，你最好别问。":
                        "钟又响了，我听见了。可堡里的规矩没改，不许谈钟，也不许问那天夜里的事。你要是聪明，就管好自己的嘴。";
                    v.change(3,"当众敲响警钟","够了！里头有钟舌，全堡的人都听见了，你满意了？出去！我叫你出去！");
                }else v.words="钟楼的锁是我叫人上的，钥匙现在在格兰那儿。你想打听那天夜里的事，就先来问我。问完赶紧走，别老往楼上看。";
            }
            case 142->v.words="炉子归格兰管了，可我欠军需的铁还没交齐，册子上写的是我的名字。你去收收看。实在收不上来，就把犁还给人家。";
            case 143->{
                v.words="老狮坐了我的位子，可熔钟令是我签的。那天夜里我在墙头等钟响，火都烧到街口了，才想起钟舌早打成了矛头。你说，我该怎么办？";
                v.change(3,"把熔钟令亲手交给格兰","这张令你带给老狮。告诉他，别像我似的，光站在墙上等钟响。底下人说话，他得去听。","令交给老狮了？跟他说了没有，别像我似的，光站在墙上等钟响。底下人说话，他得去听。");
            }
            case 151->v.words="坐吧。门口站岗的那两个是我的人，你可以放心说。咱们这位公爵，在你眼里到底是什么样的人？";
            case 152->{
                if(first){
                    v.words="那张图样画的，就是我头上这顶冠。几个老弟兄来讨赏，说当初是他们先动的手。你看，我拿他们怎么办？";
                    v.change(1,"按军法处置","规矩是这么定的，办吧。可那几个人替我挡过箭。今晚让我一个人待着。");
                    v.change(2,"照功封赏","赏就赏吧。你等着瞧，明天门口就得排起队来，个个都说扶过我一把。");
                }else if(second)v.words="老弟兄们还不死心，冠冕的图样又塞进来了，也不看看门外有人站岗。这回叫你撞见了，你打算怎么办？";
            }
            case 153->{
                if(first){
                    v.words="这冠我戴了几天，实在不自在。弟兄们都在等我拿主意。你说，我接着坐，退下来辅佐别人，还是干脆离开？";
                    v.change(1,"公爵认过罪了，请他回来",null);
                    switch((mask>>2)&3){
                        case 1->v.change(2,"你坐稳，把旧钟挂回去","那我就戴着。钟挂得好好的，谁也别去动。哪个想再熔它，叫他先来见我。");
                        case 2->v.change(2,"你坐稳，把空钟挂回去","行，我戴着。钟里头空了，也给我挂上去。往后有人问怎么不响，就把那年的事告诉他。");
                        case 3->v.change(2,"你坐稳，把旧钟挂回去","行，我戴着。楼上那三支矛谁也别碰，刮风的时候叮当响，我在屋里听得见。");
                        default->v.change(2,"你坐稳，把旧钟挂回去","行，我戴着。找几个有力气的，把旧钟给我抬回去挂上。哪个想再熔它，叫他先来见我。");
                    }
                }else{
                    if(second)v.words="门外站着我两个老部下，一个看着我，一个替我挡风。扶公爵，自己当，还是回家，就这三条路。可我眼下连这道门都出不去。";
                    if(((mask>>2)&3)==1)v.change(2,null,"成，冠给我吧。钟挂得好好的，谁也别去动。哪个想再熔它，叫他先来见我。");
                }
            }
            // 霜隘
            case 163->{
                if(first||second){
                    v.words=second?"仓门是开了，粮可没到他们手里。你搬的粮，我上的锁，在他们眼里咱俩是一伙的。你还来干什么，问往后谁管钥匙？":
                        "仓门早开了。分粮那天我就站在边上，光数了人，没敢数袋子。你还来，是想问我当初为什么锁它，还是问往后谁管钥匙？";
                    v.change(1,"交出总册，各户一起管","册子拿去吧。我怕断粮怕了这么多年，仓里明明有粮，还让人饿着肚子。");
                    v.change(2,"抵命粮就此作废","人肯回来就行，账我划了。往后再有人欠粮，先问问他家里几口人吃饭。");
                }else v.words="第九仓瞒不住了。白炬关那几垛是摆给人看的，底粮都在这矿道里，满的。我想留到真没活路那天，天天算着还能撑多久。你说，今天算不算？";
            }
            case 172->{
                if(first){
                    v.words="我算错的事，已经当众念过了。旧记录都在这儿，哪年改过，谁劝我别说，你一行行翻，都找得到。";
                    v.change(1,"抄一份旧记录","抄吧，墨在那边。空着的格子就空着，别替我填。","抄好了？空着的格子你也空着，没替我填吧？那就好。");
                    v.change(2,"送一份抄件去白炬关","好，给玛蕾克留一份。下回再有人去问冬天多长，让她先翻翻这个。","玛蕾克留下了？好。下回再有人去问冬天多长，让她先翻翻这个。");
                }
            }
            case 173->{
                if(second){
                    v.words="印我交了，那个错字还没改。冬天到底有多长，历书上总得有个准话。你看怎么写？";
                    v.change(2,"留在霜镜城修史",null);
                }
            }
            // 碧湾 and the grounded grain ship.
            case 182->v.words="舱里是空的，那粮就还在岸上，你顺着车辙去找。不过咱们先说好，找着了归谁？我想听听你的意思。";
            case 183->{
                v.words="椅子还是行会的，不过他们现在轮着坐。欠账那一栏倒没换，还是我的名字。今天得把账清了，你说怎么个清法？";
                v.change(3,"这把椅子，不争了",null);
            }
            // 琥砂
            case 203->{
                v.words="印还了，手里空落落的，还真不习惯。陛下叫我留下，又没说留下做什么。水、关口、旧账，你看我去管哪一样？";
                v.change(1,"留在王庭辅政","好，那我就站在陛下后头。她要问话，回个头就行。她跟别人说话，我不插嘴。");
            }
            case 211->{
                v.words="你手里有两份王令。一份是我盖的印。另一份是监国从前盖好的空白令，昨晚有人往上填了字。印是同一方，你听哪一份的？";
                v.change(1,"照旧空白令办","你还是照旧的那份办了。我不怪你。连我自己从前都觉得，这朝里听的从来只是那方印，不是我。");
                v.change(2,"照新令办",null);
            }
            case 212->{
                v.words="我亲政以后，这是头一道粮令，给陶渠村放粮。印是在我手里了，可一出日轮城，没几个人当真。你敢替我送去吗？";
                v.change(2,null,"你还要先去问从前的监国？印都还给我了，你们有事还是先找他。");
            }
            case 213->{
                v.words="和约上写了哪天放水，没写放多少斗。真到了那天，两边为一桶水又能打起来。你坐下，陪我把剩下的写完。";
                v.change(1,"闸房交给两边一起守","钥匙一边一把，缺了谁都开不了闸。先让他们学会抬头看见对方吧。");
                v.change(2,"定下每天放多少斗",null);
            }
            // 枫原 and 乌岱《口信》.
            case 221->v.words="大汗我不当了，牛栏还归我管！抢回来的牛就这么几头，伸手要的人倒站了一院子。你说，头一头先给谁？";
            case 223->{
                if(first){
                    v.words="大帐不归我管了，这话我倒敢说了。杀骑手的是咱们自己的大户，我早就知道。从前怕人心散了，没敢讲。现在散不散，都得讲。";
                    v.change(1,null,"那就掀开帐帘，当众审！哪几部气跑了，让阿莉芙挨个去请。还有，赫连生的名字，谁也不许念错！");
                }
                if(second)v.preface("你捎来的那句口信，我还压在杯子底下。");
            }
            case 232->v.words="头一回点火，七部都跑来看热闹。真要坐下来谈，得有三部派人来，最少也得两部。路上还是有人盯着，你多留神。";
            case 233->{
                if(first){
                    v.words="长角我没戴，挂在帐外头呢。可他们见了我，还是跟见大汗一样低着头。你说，今晚这火把，该怎么传？";
                    v.change(1,"把大帐改成大家共议","那先把我这把椅子搬走，大家围着火坐。柴也一起添，别都等着我。");
                    v.change(2,"你接着当","那你得常来看看。哪天我谁的话也不听了，你就把我的火浇灭，别客气。");
                }else{
                    v.words="帐子里的椅子都围成一圈了，七部的人也坐下了。第八支火把还插在门外，没人说该谁来举。你看呢？";
                    v.change(1,"给没有部族的人留个座","好，我把第八支火把带去大角城，就插在大汗旁边。往后点名，先点没有部族的人，省得又忘了。","第八支火把送到大角城了，就插在大汗旁边。往后点名，先点没有部族的人，省得又忘了。");
                }
            }
        }
        if(act==3&&has(mask,INHERITED))inherited(v,k,first,second);
        if(k==11&&act==3&&has(mask,THIRD))v.preface("水底下那副车架子也是空的，是税吏替我沉的。");
        return v.build();
    }

    // 跨线裁定 §5. Keeping external names in a separate edit avoids creating a
    // second history when another realm later inherits the same chair.
    private static void inherited(Edit v,int k,boolean first,boolean second){
        switch(k){
            case 8->{
                v.words="印归你了。可越界取木的口令是我下的，算不到你头上。你带来的东西，我一眼就认出来了。";
                if(second)v.preface("你送来的那个人，我没敢见。关在哪儿，底下人没说，我也没问。");
            }
            case 9->{
                v.words="位子归你了，河谷的旗我还没挂。你说，是要我留在侯府盯着，还是让我把旗带回自家门口？";
                v.change(1,"留下来盯着我","行，我就坐你对面。往后你要征人，征令先拿给我，我得数数是哪几家的。");
            }
            case 10->{
                v.words="换你掌舵了，票箱还在码头上搁着。灰帆可以替你守河，也可以靠岸歇着。你先给句实在话，往后还开不开票？";
                v.change(2,"你还是带船队吧",null);
                v.change(1,"答应到期开票","那我把钥匙挂在码头上。话说前头，你敢锁票箱，灰帆当天就走。");
            }
            case 11->v.words="关上的锁归你了，账还没完。第七辆车压根没有过。守关缺钱，我就在账上多写了一辆。你说，这页账该往哪儿送？";
            case 12->{
                v.change(1,null,"开庭那天我回银杉镇，就坐在底下听，王座你坐。先问我吧，问我为什么瞒到今天。");
                if(!first)v.words="王座归你了，有件事还得我自己说。火是赛尔点的，我早就知道。你说，我该先去告诉谁？";
            }
            case 13->v.words="这道伐木令，如今得你来盖印了。攻城要梯子，要撞木，上头写的还是砍古杉。砍不砍，你说了算。";
            case 14->{
                v.words="你坐了我的位子，可熔钟令是我签的。那天夜里我在墙头等钟响，火都烧到街口了，才想起钟舌早打成了矛头。你说，我该怎么办？";
                v.change(3,"收下熔钟令","拿好了。别像我似的，光站在墙上等钟响。底下人说话，你得去听。");
            }
            case 15->{
                v.words="冠戴到你头上了，弟兄们还在看我往哪边走。要我留下帮你，还是让我回家，你给句痛快话。";
                v.change(1,"留下来帮我","行，那我就在你边上待着。先说好，哪天你也想熔钟，头一个跟你翻脸的就是我。");
            }
            case 16->{if(!first&&!second)v.words="白炬关归你了，第九仓的钥匙还在我这儿。里头是满的。我想留到真没活路那天，天天算着还能撑多久。你说，今天算不算？";}
            case 18->{
                v.words="椅子是你的了，欠账那一栏还写着我的名字。今天得把账清了，你说怎么个清法？";
                v.change(3,null,"椅子是你的，我不争了。欠行会的那些，叫他们来找我。你替我记着，这回是我自己要走的。");
            }
            case 20->{
                v.words="印在你手里了。水、关口、旧账，眼下还有一半归我管。你看，往后我该去管哪一样？";
                v.change(1,"留下来辅政","好，那我就站在你后头。你要问话，回个头就行。你跟别人说话，我不插嘴。");
            }
            case 21->{if(!first)v.words="印在你那儿，闸也归你管了。全开，陶渠村要挨饿。全关，枫原的井要干。怎么选都有人遭罪，这回换我陪你想办法。";}
            case 22->{
                v.words="大帐归你管了，这话我倒敢说了。杀骑手的是咱们自己的大户，我早就知道。从前怕人心散了，没敢讲。现在散不散，都得讲。";
                if(second)v.preface("你捎来的那句口信，我还压在杯子底下。");
            }
            case 23->{
                v.words="大帐归你了，椅子要不要围成一圈，也是你说了算。第八支火把还插在门外，你看让谁来举？";
                v.change(1,"给没有部族的人留个座","好，我把第八支火把带去大角城，就插在你旁边。往后点名，先点没有部族的人，省得又忘了。","第八支火把送到大角城了，就插在你旁边。往后点名，先点没有部族的人，省得又忘了。");
            }
        }
    }
}

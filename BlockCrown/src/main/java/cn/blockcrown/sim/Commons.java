package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.S;
import static cn.blockcrown.sim.WarCouncil.week;
import static cn.blockcrown.sim.Compact.has;

/** Settlement tasks come from the town ledger, never a shopkeeper's personal story.
 * An occupation and its stone use the same site id, but different reply editions. */
public final class Commons {
    public static final int LOCAL=491;
    private static final String SUPPORT="民心";
    private static final int INDEX=490,STONE=500;
    private static final String[] GIFT={"{城}人翻修旧炉子，从炉底掏出一块冠石，拿在手里还是温的。",
            "{城}人把冠石搁在麦堆上压着，免得风把麦子吹跑。他们说，你要就拿去。",
            "{城}人劈开一个老树桩，发现木头里裹着一块冠石，便给你送来了。",
            "{城}人用新剪的羊毛裹着冠石，一路抱过来，生怕磕着。",
            "{城}人解开一只旧皮囊给你看。里面一个钱也没有，只有一块冠石。",
            "{城}人从炉边取来冠石。铁匠说他烧过好几回，怎么也熔不掉。"};
    private static final String[] TITLE={"断水之井","两家争田","军粮与冬粮","逃兵藏身"};
    private static final String[] WORDS={
        "妇人：“井里有水，就是够不着。桶绳都放到头了，还差一截。您手下有没有肯下井的人？”",
        "拿契的：“契在这儿，我爷爷买的地，上头有印。”\n种地的：“我在这块地上种了十年，也没见谁来认过！”",
        "管仓的：“你们断粮五天，我听说了。可剩下这点得熬过冬天，你看着办吧。”","邻居：“他不是存心当逃兵，是他妻子病得起不来床，才跑回来的。人就在我屋里，劳您小声些。”"};
    private static final String[] EVIDENCE={"契上的印没错，墨却是新的，折痕里一点灰也没有。",
        "界石底下的土是松的，草还没长回来，像是才挪过。",
        "邻居：“他爷爷？他爷爷是赶车的，一辈子哪买过什么地。这话您听过就算，别把我说出去。”"};
    private static final String[] STREET={"你喝水省着点。井里够不着水了，大伙儿都跑到邻村去挑。",
        "又吵起来了，为那块地。一家有契，一家种了十年，谁劝都不听。",
        "你的兵饿了好几天了吧？别老盯着我们家粮仓看，孩子都吓哭了。",
        "没有，我什么也没看见！您别再问了，这一片谁家都没藏人。",
        "粮还在路上？行，我们再等等。",
        "粮到了没有？孩子们一早就去路口等着了。"};
    private static final String[] MESSENGER={"井里打不上水，正找人下去看呢。",
        "两家为一块地吵了好些天，想找个外人来断。",
        "你的兵饿着，这儿的粮也不多。管仓的想当面跟你说。"};
    private static final String[] DECISIONS={"亲自下井清理",
            "派士兵修井",
            "开放领主私井",
            "收钱后再修",
            "按契归还，并补偿耕者",
            "分田，各得一半",
            "查明旧契为伪造，公开判决",
            "收贿断案",
            "高价收购一半",
            "全部征走",
            "分军粮给百姓",
            "带兵打猎、护送粮队",
            "依军法处决",
            "准假，命其归队",
            "改服地方劳役",
            "假装没看见"};
    private static final String[] REPLIES={
        "你从井里爬上来，一身泥。妇人先打上一桶，看清了水，才去喊邻居。",
        "士兵轮着下去淘井，上来都在抱怨靴子。妇人挨个给他们倒了水。",
        "私井的锁开了，打水的人排到了墙外。管家站在门口数桶，脸拉得老长。",
        "钱收齐了，井也修了。妇人把最后几个铜子放在你手里，没说谢。",
        "耕者：“钱我拿了。地里那茬麦子是我种的，让我割完再走，行不行？”",
        "两家各分一半。当天就去量界石，量完又吵起来，说差了一步。",
        "拿假契的那家低着头走了。另一家追出来，硬往你手里塞了两个鸡蛋。",
        "败诉者：“话我都说完了，你还是这么判。行，我回家。可我不服。”",
        "粮户：“价钱没什么好说的。就一样，剩下那半你可别再来买。”",
        "孩子：“等你们打完仗，我们家的粮能还回来吗？妈妈让我问的。”",
        "面包分下去了。有个孩子咬了一口，问你当兵的是不是天天吃这个。",
        "粮车和两头鹿一起进了村。管仓的忙着数袋子，孩子们先跑去看鹿角。",
        "人当着队伍处决了。收留逃兵的那家关上了门，到晚上也没点灯。",
        "逃兵红着眼圈连连道谢，说安顿好家里就归队。村里人赶紧给他包了两块干饼。",
        "人留在村里修渠，晚上能回家照看病人。营里缺了一个，排班的直叹气。",
        "你从那间屋子门口走过去，没停。屋里的人等你走远了才敢咳嗽。"
    };
    private static final int[] AID={10,5,8,-8,8,3,12,0,2,-25,15,8,-10,8,5,3};
    private int[] round=new int[48],next=new int[48],file=new int[48],seen=new int[48];
    private long resting,found;
    private int route=-1,returnDay=-1,food,adjustment,version;
    private int kind(Campaign c,int i){
        if(file[i]!=0)return 1; // a witness has already been questioned
        if(food>=5)return 2;
        int k=Math.floorMod(c.seed+i*31L+round[i],3);
        if(k!=2)return k;
        Site s=c.sites.get(i);
        return s.lord==HOLDER||s.faction==c.career.realm&&c.career.rank>=3?3:i&1;
    }
    private boolean canServe(Campaign c,int i){
        return i>=0&&i<48&&c.here==i&&route<0&&next[i]<=c.day()&&!c.war.unsettled(i)&&TradeGuide.open(c,i);
    }
    /** The counter, the town crier and the local book must describe the
     * same live petition. Only the book can sign for one. */
    public String current(Campaign c){
        if(route>=0)return "给"+Folio.site(c,route)+"护粮";
        return canServe(c,c.here)?TITLE[kind(c,c.here)]:"";
    }
    String rumour(Campaign c,int i,boolean messenger){
        if(route>=0)return i==route&&!messenger?STREET[c.day()<returnDay?4:5]:"";
        if(!canServe(c,i))return "";
        int k=kind(c,i);
        return !messenger?STREET[k]:k<MESSENGER.length?MESSENGER[k]:"";
    }
    private boolean open(Campaign c,int i){
        if(c.war.unsettled(i))return c.compact.controls(c,i)||c.career.realm==c.sites.get(i).faction;
        return c.here==i&&c.compact.offered(c,i);
    }
    private boolean visible(Campaign c,int site){
        return site>=0&&site<48&&(c.here==site||open(c,site)||c.compact.stone(site)>0||
            c.career.rank==7&&c.compact.controls(c,site));
    }
    boolean attention(Campaign c){
        if(route>=0&&c.day()>=returnDay&&c.here==route)return true;
        if(c.here>=0&&c.compact.offered(c,c.here))return true;
        for(int i=0;i<48;i++)if(c.war.unsettled(i)&&open(c,i))return true;
        return false;
    }
    private String label(Campaign c,int i){
        if(c.war.unsettled(i))return "占领善后";
        int kind=c.compact.stone(i);
        if(kind==0)return c.compact.offered(c,i)?"居民献石":"当地民心 "+c.compact.popularity(i);
        return (kind==1?"献石":"夺石")+(c.compact.controls(c,i)?"（治下）":"（未计入）");
    }
    void list(Campaign c,List<Entry> out){
        out.add(new Entry(INDEX,"冠石","献石 "+c.compact.stones(c,1,false)+" 枚，夺石 "+c.compact.stones(c,2,false)+" 枚",CROWN,false));
        int local=route>=0?route:c.here;
        if(local>=0){
            String title=route>=0?"护粮":canServe(c,local)?TITLE[kind(c,local)]:"地方事务";
            String sub=route>=0?"第 "+returnDay+" 日交粮":next[local]>c.day()?"第 "+next[local]+" 日再来":"地方事务";
            out.add(new Entry(LOCAL,title,Folio.site(c,local)+"，"+sub,c.sites.get(local).faction,
                route>=0&&c.here==local&&c.day()>=returnDay));
        }
        for(int i=0;i<48;i++)if(visible(c,i))
            out.add(new Entry(STONE+i,Folio.site(c,i),label(c,i),c.sites.get(i).faction,open(c,i)));
    }
    private Sheet index(Campaign c){
        int taken=c.compact.stones(c,2,true),given=c.compact.stones(c,1,true);
        return new Folio(INDEX,0,"冠石","天下四十八地",c.compact.decrees.seat(c),CROWN,-1)
            .line(BookRows.line("收到献石",c.compact.stones(c,1,false)+" 枚"))
            .line(BookRows.line("强取冠石",c.compact.stones(c,2,false)+" 枚"))
            .line(BookRows.line("计入王冠的献石",(c.career.rank==7?given:0)+" 枚"))
            .line(BookRows.line("计入王冠的夺石",(c.career.rank==7?taken:0)+" 枚"))
            .line("完成当地要事，民心满 60 点，可接受献石。五地献石后，前往" + Council.TABS[Council.POLICY] + "查看推举。")
            .line("只有君主治下的冠石计入结局。失地后收复可重新计入，焚毁会失去献石。")
            .line("占领地先安抚、征粮或焚毁，再决定是否取石。").sheet();
    }
    private Sheet stone(Campaign c,int id){
        int site=id-STONE;if(!visible(c,site))return null;
        var s=c.sites.get(site);var q=c.compact;
        int kind=q.stone(site);
        var f=new Folio(id,version*47+kind+(c.war.unsettled(site)?5:0),s.name,label(c,site),site,s.faction,-1)
            .line(BookRows.line("所属国家",c.country(s.faction)))
            .line(BookRows.line("忠诚",c.war.loyalty(site)+" 点"))
            .line(BookRows.line("民心",q.popularity(site)+" 点"))
            .line("接受献石须完成当地要事，民心满 60 点。")
            .line(q.served(site)?"已完成当地要事":"尚未完成当地要事");
        if(c.war.unsettled(site)){
            if(!open(c,site))return f.line("等候占领方处置。").sheet();
            boolean free=c.relations.gates.promised(c,site);
            String warning=c.relations.gates.warning(c,site);
            if(free)f.line((s.town?"开门时":"进村时")+"保证不抢不烧，征粮或焚毁将背信");
            return f.add(1,"安抚",(free?"依约免银":"60 银")+"，整合速度加倍",free?"":missing(c,S/2))
                .add(2,"征粮",warning+"增加一周粮储，繁荣减少 15 点，与原主关系减少 5 点。",TradeRoutes.keys(c,site))
                .add(3,"焚毁",warning+"停产八周，关系减少 20 点，全国忠诚减少 5 点，献石作废。").sheet();
        }
        if(q.offered(c,site)){
            if(c.here==site){
                f.line(GIFT[Realm.PLACES[site].produce()].replace("{城}",s.name))
                    .add(4,"收下，并记住他们","民心增加 5 点").add(5,"请他们先留着","民心增加 3 点，十六周后可再献石。");
            }else f.line("到当地接受献石。");
        }
        if(q.controls(c,site)&&c.career.rank==7){
            if(kind==0&&!c.war.burned(c,site)){
                f.add(6,"强取冠石","王权增加 5 点，当地忠诚减少 20 点。");
                if((resting&1L<<site)==0)f.add(7,"不动冠石","保留原状");
            }else if(kind==2)f.add(8,"归还冠石","当地忠诚增加 10 点，王权减少 5 点。");
        }
        return f.sheet();
    }
    // Only this household's six emergency loaves (or what is still there)
    // are at issue. Both offers draw from the actual bread on the market.
    private static int reserve(Site s){return Math.min(6,s.stock[0]);}
    private static int price(int loaves){return loaves*(S/15);} // twice the base price
    private String requirement(Campaign c,int action){
        if((action==9||action==10)&&!TradeRoutes.keys(c,c.here).isEmpty())return TradeRoutes.keys(c,c.here);
        return switch(action){
            case 1->c.career.wounds>0?"先等伤势恢复":"";
            case 2,12->c.count()==0?"需要同行士兵":"";
            case 5->file[c.here]==7?"契书是假的":missing(c,S/10);
            case 7->file[c.here]!=7?"先访查契书、界石和邻人证词":"";
            case 9,10->{
                int n=reserve(c.sites.get(c.here))/(action==9?2:1);
                if(n==0)yield "余粮不足";
                if(c.capacity()-c.load()<n)yield "行囊需空出 "+n+" 格";
                yield action==9?missing(c,price(n)):"";
            }
            case 11->c.cargo[0]<5?"需要五份面包":"";
            default->"";
        };
    }
    private static final String[] DETAILS={"有受伤风险","士气减少 2 点","与领主的交情减少 2 点","收取 12 银","赔偿 12 银","可能再次起争执","须集齐三项证据","收取 12 银，有当众败露的风险",
        "","士气增加 10 点","交出 5 份面包，士气减少 10 点","护送两天，交粮时士气增加 8 点","士气减少 5 点，忠诚增加 5 点","七成机会归队，若逃跑，士气减少 5 点","士气减少 2 点","可能有人离队"};
    private int adjustedAid(Campaign c,int site,int n){
        
        return seen[site]!=0&&c.day()-seen[site]<30&&round[site]>=3?n/2:n;
    }
    private Sheet task(Campaign c){
        int i=route>=0?route:c.here;if(i<0)return null;
        var site=c.sites.get(i);
        int k=route>=0?2:kind(c,i);
        int revision=java.util.Objects.hash(version,round[i],k,i,site.faction,site.lord,c.career.realm,c.career.rank,
            file[i],k==2&&route<0?reserve(site):0);
        var f=new Folio(LOCAL,revision,route>=0?"护粮":canServe(c,i)?TITLE[k]:"委托簿",site.name+"的地方事务",i,site.faction,-1);
        if(route>=0)return f.line("管仓的：“两天为限，这可是全村过冬的口粮。路上若能顺手猎点野味，也省得弟兄们饿着肚子赶路。”")
            .line("第 "+returnDay+" 日至第 "+(returnDay+5)+" 日回到"+site.name+"交粮。")
            .add(17,"交粮","完成护送",c.here!=i?"须在当地":Folio.delay(c,returnDay)).sheet();
        if(!canServe(c,i))return f.line(next[i]>c.day()?"第 "+next[i]+" 日可再接委托。":"暂不能在这里接取委托。").sheet();
        for(String line:WORDS[k].split("\n"))f.line(line);
        if(k==1)f.line(site.lord==HOLDER||site.faction==CROWN&&c.career.rank==7?
            "两家一路吵到你跟前，要你断。":"两家都信不过本地人，叫你这个外乡人来断。");
        f.line(BookRows.line("民心",c.compact.popularity(i)+" 点"))
            .line(BookRows.line("忠诚",c.war.loyalty(i)+" 点"));
        if(k==2)f.line(BookRows.line("这户人家的冬粮",reserve(site)+" 份面包"));
        if(k==1)for(int j=0;j<3;j++){
            String detail=switch(j){case 0->"旧契";case 1->"界石";default->"邻人证词";};
            if(!has(file[i],j))f.add(18+j,"查访"+detail,"留存一份证据");else f.line(detail+"  "+EVIDENCE[j]);
            if(j==2&&file[i]==7)f.line("三样都对过了，这张契是后来补的。");
        }
        for(int j=0;j<4;j++){
            int t=k*4+j;
            String hint=switch(t+1){
                case 9->"按双倍价买 "+reserve(site)/2+" 份面包，共付 "+price(reserve(site)/2)+" 银。";
                case 10->c.relations.gates.warning(c,i)+"征走 "+reserve(site)+" 份面包。士气增加 "+Math.min(10,100-c.morale)+" 点，民心减少 "+Math.min(c.compact.popularity(i),-adjustedAid(c,i,AID[9]))+" 点，四周内产出减半。";
                default->DETAILS[t];
            };
            f.add(t+1,DECISIONS[t],hint,requirement(c,t+1));
        }
        return f.sheet();
    }
    /** Use the exact decision published by the server, including contingent
     * mishaps and the final public standing. Never infer success from a click
     * or reconstruct the outcome from the name of the next local case. */
    public static Sheet response(Campaign before,Campaign c,Stories.Option choice){
        if(before==null||choice==null||before.day()!=c.day()||c.here<0||c.here!=before.here)return null;
        int action=choice.packet()&31,site=c.here;
        if(action<1||action==12||action>17)return null;
        var past=before.compact.decrees.commons;
        var now=c.compact.decrees.commons;
        if(now.version!=past.version+1||now.round[site]!=past.round[site]+1||now.seen[site]!=c.day())return null;
        Sheet sheet=past.task(before);
        if(sheet==null||sheet.place()!=site||java.util.Arrays.stream(sheet.options()).noneMatch(
                x->x.available()&&x.packet()==choice.packet()))return null;
        int n=action==17?11:action-1;
        String title=TITLE[n/4];
        String text=c.compact.bulletins.replyToday(c,site,title);
        if(text.isBlank())return null;
        int status=text.lastIndexOf("\n"+BookRows.line(SUPPORT,""));
        if(status<0)status=Math.max(text.lastIndexOf("\n民心    "),text.lastIndexOf(" · 民心 ")); // legacy-entry
        int prev=before.compact.popularity(site),value=c.compact.popularity(site);
        String standing=BookRows.line(SUPPORT,(prev==value?"":prev+" → ")+value+" 点");
        var receipt=new Folio(LOCAL,0,title,Folio.site(c,site)+"  "+choice.label(),site,c.sites.get(site).faction,-1)
            .line(status<0?text:text.substring(0,status)).line(standing);
            if(before.gold!=c.gold)receipt.line(BookRows.line("现银",before.gold+" → "+c.gold+" 银"));
        if(before.cargo[0]!=c.cargo[0])receipt.line(BookRows.line("面包",before.cargo[0]+" → "+c.cargo[0]+" 份"));
        if(before.morale!=c.morale)receipt.line(BookRows.line("士气",before.morale+" → "+c.morale+" 点"));
        if(before.career.wounds!=c.career.wounds)receipt.line(BookRows.line("养伤",c.career.wounds+" 天"));
        return receipt.line(BookRows.line("下一次委托","第 "+now.next[site]+" 日")).sheet();
    }
    Sheet page(Campaign c,int id){
        if(id==INDEX)return index(c);
        if(id==LOCAL)return task(c);
        return stone(c,id);
    }
    private void affect(Campaign c,int site,int n){
        if(n>0&&c.compact.popularity(site)>=80&&n<15)return;
        c.compact.localAid(c,site,n);
        if(n>0)c.compact.aided(site);
        long neighbours=WarRoutes.links(c,site);
        while(neighbours!=0){
            int to=Long.numberOfTrailingZeros(neighbours);neighbours&=neighbours-1;
            if(c.compact.popularity(to)<80||n<0)c.compact.localAid(c,to,n/4);
        }
    }
    private void serve(Campaign c,int a){
        int i=c.here;
        if(a>17){
            int which=a-18;file[i]|=1<<which;
            c.note(EVIDENCE[which]+(file[i]==7?"三样都对过了，这张契是后来补的。":""));return;
        }
        if(a==12){
            route=i;returnDay=c.day()+2;c.note("管仓的：“两天为限，这可是全村过冬的口粮。路上若能顺手猎点野味，也省得弟兄们饿着肚子赶路。”");return;
        }
        if(a==17){route=-1;returnDay=-1;a=12;}
        var s=c.sites.get(i);
        int change=adjustedAid(c,i,AID[a-1]);
        String line=REPLIES[a-1];int delay=5;
        switch(a){
            case 1->{
                if(c.next(5)==0){c.career.wounds=Math.max(2,c.career.wounds);line="井清好了，你也摔了一下。妇人一边打水一边数落你，叫你下回把绳子拴牢。";}
                found|=1L<<i;
            }
            case 2,15->c.morale=bound(c.morale-2);
            case 3->trust(c,s.lord,-10);
            case 4->c.gold+=S/10;
            case 5->c.gold-=S/10;
            case 6->{if(c.next(10)<3)delay=30;}
            case 7->{if(s.lord<16)trust(c,s.lord,-10);}
            case 8->{
                c.gold+=S/10;
                if(c.next(2)==0){change=adjustedAid(c,i,-20);line="败诉者：“那家给了你多少？全村都看见他们进你的门了。”";}
            }
            case 9->{int n=reserve(s)/2;c.gold-=price(n);transfer(c,s,n);}
            case 10->{c.morale=bound(c.morale+10);transfer(c,s,reserve(s));c.war.output(c,i,50,28);}
            case 11->{c.cargo[0]-=5;s.stock[0]+=Math.min(5,s.space(0));c.morale=bound(c.morale-10);}
            case 12->c.morale=bound(c.morale+8);
            case 13->{c.career.loyalty=bound(c.career.loyalty+5);c.morale=bound(c.morale-5);}
            case 14->{if(c.next(10)>=7){c.morale=bound(c.morale-5);line="逃兵接过假条就走，连铺盖都卷上了。营里有人说，这位八成不回来了。";}}
            case 16->adjustment=c.day()+30;
        }
        
        seen[i]=c.day();round[i]++;file[i]=0;next[i]=c.day()+delay;
        affect(c,i,change);
        Folio.reply(c,s.faction,i,TITLE[(a-1)/4],RanksTalk.plus(line,BookRows.line(SUPPORT,c.compact.popularity(i)+" 点")));
        if(a==10)c.relations.gates.breakWord(c,i);
    }
    private static void transfer(Campaign c,Site s,int n){
        int available=Math.max(0,Math.min(n,Math.min(s.stock[0],c.capacity()-c.load())));
        s.stock[0]-=available;c.cargo[0]+=available;
    }
    void shortage(boolean hungry){food=hungry?Math.min(5,food+1):0;}
    boolean desertion(Campaign c){return adjustment>c.day();}
    boolean well(){return found!=0;}
    void day(Campaign c){
        if(route>=0&&c.day()>returnDay+5){
            String words=Folio.site(c,route)+"的粮队没等到你，自己找人押回来了。";
            c.compact.bulletins.post(c,c.sites.get(route).faction,route,"护粮逾期",words,-1,true,false);
            c.note(words);route=returnDay=-1;version++;
        }
    }
    void choose(Campaign c,int id,int a){
        version++;
        if(id==LOCAL){serve(c,a);return;}
        int site=id-STONE;
        if(!visible(c,site))return;
        var q=c.compact;
        if(a<=3){
            if(!c.war.after(c,site,a-1))return;
            c.honour.after(c,site,a);
            if(a==1&&!c.relations.gates.promised(c,site))c.gold-=S/2;
            c.note((a==1?"已安抚":a==2?"已在":"已焚毁")+Folio.site(c,site)+(a==2?"征粮":""));
            if(a!=1)c.relations.gates.breakWord(c,site);
            return;
        }
        String reply;
        switch(a){
            case 4->{q.collect(c,site,1);q.localAid(c,site,5);reply="你收下冠石，记了几个人的名字。送石头的人这才肯坐下喝口水。";}
            case 5->{q.defer(c,site);reply="他们把石头抬了回去，走出几步又回头看你，怕你反悔。";}
            case 6->{q.collect(c,site,2);reply="士兵拿铁棍撬下了冠石。围观的人往后退了几步，没人出声。";}
            case 7->{resting|=1L<<site;reply="你没动那块冠石。看见的人回去告诉了邻居，当天就传开了。";}
            case 8->{q.collect(c,site,0);reply="冠石放回了原处。缝没有完全合上，有人说改天和点灰浆来补。";}
            default->{return;}
        }
        Folio.reply(c,c.sites.get(site).faction,site,"冠石",reply);
    }
    boolean valid(Campaign c){
        if(version<0||route< -1||route>=48||returnDay< -1||(route<0)!=(returnDay<0)||food<0||food>5||((resting|found)>>>48)!=0||
            file==null||next==null||round==null||seen==null||file.length!=48||next.length!=48||round.length!=48||seen.length!=48)return false;
        for(int i=0;i<48;i++)if(file[i]<0||file[i]>7||next[i]<0||round[i]<0||seen[i]<0||seen[i]>c.day())return false;
        return true;
    }
}

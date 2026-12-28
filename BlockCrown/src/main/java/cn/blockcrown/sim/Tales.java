package cn.blockcrown.sim;

import cn.blockcrown.sim.Roadfolk.Person;
import static cn.blockcrown.sim.Roadfolk.ALL;
import static cn.blockcrown.sim.Campaign.*;

/** A single travelling petition, eight persistent relationships and one travelling specialist.
 * Display text is computed from authoritative facts. The packet carries a revision and a choice,
 * never a price, destination, stage, reward or the result of a skill check. */
public final class Tales {
    static final String BESIEGED="请先撤围或结束攻城，再处理旅伴的托付";
    public static final int OPEN=0,ROAD=1,VERDICT=2,FRIEND=3,BROKEN=4;
    public static final int VILLAGE=1,COURT=2,PROOF=3,BOND=4,PUBLIC=5,SELL=6,FAIL=7,
        REPAIR=8,MAKE_GOOD=9,INVITE=10,PART=11,SWITCH=12,AID=13,ALTERNATIVE=14,LATER=15;
    public static final class Link {
        public int phase,path,site=-1,trust,broken,outcome,day,revision,base;
        public long visited;
        int parted;
        public Aftermath aftermath;
    }
    public record Reply(int code,String label,String hint,String blocked){
        public boolean available(){return blocked.isEmpty();}
    }
    public record Scene(String title,String speech,String aside,Reply... options) {}
    public Link[] links=init();
    public int active=-1,until=-1,companion=-1;
    /** Extra passengers only. The oldest occupied seat stays the legacy focus. */
    public int riders;
    public static final int SEATS=4;
    public int seats(){return companion<0?0:1+Integer.bitCount(riders);}
    public int[] riders(){
        int[] result=new int[seats()];
        if(companion>=0){
            result[0]=companion;int n=1;
            for(int mask=riders;mask!=0;mask&=mask-1)result[n++]=Integer.numberOfTrailingZeros(mask);
        }
        return result;
    }
    public String names(){
        StringBuilder result=new StringBuilder();
        for(int k:riders()){
            if(result.length()>0)result.append('、');
            result.append(ALL[k].name());
        }
        return result.toString();
    }
    void remove(int id){
        if(!with(id))return;
        if(id==companion){
            companion=riders==0?-1:Integer.numberOfTrailingZeros(riders);
            if(companion>=0)riders&=~(1<<companion);
        }else riders&=~(1<<id);
    }
    public boolean validSeats(Campaign c){
        if(companion< -1||companion>=ALL.length||active< -1||active>=ALL.length||with(active))return false;
        if(companion<0)return riders==0;
        if(riders<0||riders>=1<<ALL.length||(riders&1<<companion)!=0||seats()>SEATS)return false;
        for(int k:riders())if(links[k].phase!=FRIEND||c.stories.retired(k))return false;
        return true;
    }
    private static Link[] init(){
        Link[] result=new Link[ALL.length];
        for(int i=0;i<result.length;i++)result[i]=new Link();
        return result;
    }
    public boolean with(int id){return id>=0&&id<ALL.length&&(companion==id||(riders&1<<id)!=0);}
    public boolean travelling(int id){return id>=0&&active==id||with(id);}
    public boolean pending(int id){
        if(id<0||id>=links.length)return false;
        Link l=links[id];
        return l.phase==FRIEND&&l.aftermath!=null&&l.aftermath.choice==0;
    }
    public int waiting(){
        int first=-1;
        for(int k=0;k<links.length;k++)if(with(k)&&pending(k)&&!links[k].aftermath.deferred&&
            (first<0||links[k].aftermath.battleNumber()<links[first].aftermath.battleNumber()))first=k;
        return first;
    }
    public int where(int id){return links[id].site<0?ALL[id].home():links[id].site;}
    public int destination(int id){return links[id].path==COURT?ALL[id].seat():ALL[id].refuge();}
    public int goal(int id){return active==id?destination(id):with(id)?-1:where(id);}
    public int hours(Campaign c){return active<0?0:Math.max(0,(until-c.time+PER_HOUR-1)/PER_HOUR);}
    public int preferred(Campaign c){
        for(int i=0;i<links.length;i++)
            if(links[i].phase==VERDICT&&where(i)==c.here)return i;
        if(active>=0&&destination(active)==c.here)return active;
        if(active<0&&waiting()>=0)return waiting();
        for(int i=0;i<links.length;i++)
            if(!travelling(i)&&where(i)==c.here&&links[i].phase!=FRIEND&&!c.stories.vanished(i))return i;
        if(active>=0)return active;
        for(int i=0;i<links.length;i++)if(!travelling(i)&&where(i)==c.here&&!c.stories.vanished(i))return i;
        return companion>=0?companion:0;
    }
    public String status(Campaign c,int id){
        Link l=links[id];
        if(c.stories.estranged(id))return c.stories.vanished(id)?"决裂":c.sites.get(where(id)).name+"，决裂";
        if(c.stories.retained(id))return c.sites.get(where(id)).name+"，"+c.stories.status(c,id);
        if(id==active)return c.sites.get(destination(id)).name+"，剩 "+hours(c)+" 小时";
        if(pending(id))return with(id)?(l.aftermath.deferred?"约好再谈":"战后有话"):
            c.sites.get(where(id)).name+"，约好再谈";
        if(with(id))return "在队中";
        return c.sites.get(where(id)).name+"，"+switch(l.phase){
            case VERDICT->"待裁断";case BROKEN->"失约";case FRIEND->"旧识";default->"未了事";
        };
    }
    public String tracker(Campaign c){
        if(active<0){
            int k=waiting();
            if(k<0)for(int i=0;i<links.length;i++)if(with(i)&&pending(i)){k=i;break;}
            if(k>=0)return ALL[k].name()+"（"+status(c,k)+"），按 P 打开人物簿。";
            return companion>=0?names()+"同行":"";
        }
        String aim=links[active].path==VILLAGE?ALL[active].parcel():condition(active);
        return ALL[active].name()+"的托付，前往"+status(c,active)+"。"+aim;
    }
    private int progress(Campaign c,int id){
        return switch(id){
            case 1->c.sales;case 2->c.company.pardoned;case 3->c.trained;
            case 4->c.company.restored;case 5->c.career.contracts;
            case 6->Long.bitCount(links[id].visited);default->c.victories;
        };
    }
    private static String condition(int id){
        return switch(id){
            case 0->"赢一仗或声望达 8 点";case 1->"卖货得 45 银或持有 300 银";
            case 2->"放走一名俘虏或声望达 12 点";case 3->"晋升一名民兵或官至队正";
            case 4->"治好一名伤员或威望达 4 点";case 5->"递送一封驿信或持有 350 银";
            case 6->"走访两处沿途聚落或官至队正";default->"赢一仗或声望达 15 点";
        };
    }
    private boolean ready(Campaign c,int id){
        int gained=progress(c,id)-links[id].base;
        return switch(id){
            case 0->gained>0||c.renown>=8;case 1->gained>=45||c.gold>=300;
            case 2->gained>0||c.renown>=12;case 3->gained>0||c.career.rank>=3;
            case 4->gained>0||c.career.influence>=4;case 5->gained>0||c.gold>=350;
            case 6->gained>=2||c.career.rank>=3;default->gained>0||c.renown>=15;
        };
    }
    private static String prohibit(Campaign c,int where){
        if(where<0)return "请先前往可通行的聚落";
        if(c.domain.siege==where||c.domain.besieger(c,where)>=0)return "此处正在受围";
        int side=c.sites.get(where).faction;
        // A personal writ allows a meeting or a handover. It never opens
        // the garrison, and may expire between taking and keeping a promise.
        return c.domain.hostile(c.career.realm,side)&&!c.compact.decrees.passage(c,side)?"交战中，守军不会放行":"";
    }
    /** A familiar place is not a homecoming when we are laying siege or passing enemy lines. */
    static boolean safeHome(Campaign c,int home){
        if(c.here!=home||home<0||home>=c.sites.size()||c.domain.siege>=0||
            c.domain.besieger(c,home)>=0||c.war.burned(c,home))return false;
        int side=c.sites.get(home).faction;
        return !c.domain.hostile(c.career.realm,side)||c.compact.decrees.passage(c,side);
    }
    private static Reply option(int code,String label,String hint,String reason){
        return new Reply(code,label,hint,reason);
    }
    private static String title(Campaign c){
        return c.career.rank==7?"陛下，":c.career.rank>=5?"将军，":c.career.rank>=3?"长官，":"";
    }
    private String greeting(Campaign c,int id){
        if(id==0&&c.career.legacy==1)return "你担保过的那个兵，托我给你带个好。";
        if(id==1&&c.career.legacy==2)return "听说你给粮商看过车？";
        if(c.company.injured(c)>0&&id==0)return "还带着伤兵？快，先让他们坐下。";
        if(c.gold<32&&id==5)return "钱袋见底了吧？你走过来，我一点响都没听见。";
        if(c.renown>=24)return title(c)+"你的事，驿站里都在说。";
        return title(c);
    }
    public boolean present(Campaign c,int id){
        return !c.stories.vanished(id)&&(travelling(id)||c.here>=0&&where(id)==c.here);
    }
    /** Distinguish a report about a traveller from remembered words. */
    public boolean narrated(Campaign c,int id){
        if(c.stories.vanished(id))return true;
        if(c.stories.retired(id)||links[id].phase==FRIEND)return c.stories.wartimeReport(c,id);
        return !present(c,id);
    }
    public static int token(Link l,int code){return l.revision*16+code;}
    public Scene scene(Campaign c,int id){
        Scene page=conversation(c,id);
        if(c.domain.siege<0)return page;
        Reply[] options=page.options();
        for(int i=0;i<options.length;i++){
            Reply r=options[i];
            options[i]=option(r.code(),r.label(),r.hint(),BESIEGED);
        }
        return page;
    }
    private Scene conversation(Campaign c,int id){
        Person p=ALL[id];Link l=links[id];
        String talent=Roadfolk.talent(c,id);
        int place=where(id);
        String recent=c.stories.recent(c,id,false);
        if(c.stories.vanished(id))return new Scene("往事",recent,"已决裂，可在人物线回看往事。");
        if(c.stories.retired(id)){
            String line=recent.isEmpty()?c.stories.lastReply(id):recent;
            return new Scene("近况",line,status(c,id)+"。可在人物线回看往事。");
        }
        String parting=CampVoices.parted(c,id);
        String unfinished=c.stories.busy(id)&&!parting.isEmpty()?"差事未完，入队后接着办。":"";
        if(!present(c,id)){
            String line=switch(l.phase){
                case VERDICT->"在"+c.sites.get(place).name+"等你拿主意。";
                case BROKEN->"在约好的地方等了很久，没等到你，已经回了"+c.sites.get(place).name+"。";
                case FRIEND->!parting.isEmpty()?parting:!recent.isEmpty()?recent:RoadVoices.memory(c,id,l);
                default->"有人在"+c.sites.get(place).name+"见过"+p.name()+"。"+p.work()+"这两天在打听有没有队伍路过。";
            };
            return new Scene(parting.isEmpty()?p.title():"临别时",line,unfinished+"到当地当面交谈。同行时，"+talent);
        }
        String block=prohibit(c,travelling(id)?c.here:place);
        if(l.phase==OPEN){
            String need=!block.isEmpty()?block:active>=0?"先办完"+ALL[active].name()+"的托付":"";
            return new Scene(p.title(),l.broken>0?RoadVoices.again(id):greeting(c,id)+p.first(),"两条路任选一条，限 4 天。办成得 "+p.fee()+" 银，再由你作决定。",
                option(VILLAGE,p.common(),"抵达后交出"+p.parcel()+"，可沿途购买",need.isEmpty()?prohibit(c,p.refuge()):need),
                option(COURT,p.official(),condition(id)+"，也可付 50 银作保",need.isEmpty()?prohibit(c,p.seat()):need));
        }
        if(l.phase==ROAD){
            int dest=destination(id);boolean there=c.here==dest;
            boolean errand=l.path==VILLAGE;
            String gate=prohibit(c,dest);
            String name=c.sites.get(dest).name;
            String item=p.parcel();
            int gained=progress(c,id)-l.base;
            String task=errand?"把"+item+"送到"+name+"，行囊里有 "+c.cargo[p.good()]+" 份。":
                condition(id)+"。"+(ready(c,id)?"已有凭证。":"接手后"+switch(id){
                    case 1->"卖货得 "+Math.max(0,gained)+" 银。";
                    case 2->"放走 "+Math.max(0,gained)+" 名俘虏。";
                    case 3->"晋升 "+Math.max(0,gained)+" 名民兵。";
                    case 4->"治好 "+Math.max(0,gained)+" 名伤员。";
                    case 5->"送达 "+Math.max(0,gained)+" 封驿信。";
                    case 6->"走访 "+Math.max(0,gained)+" 处沿途聚落。";
                    default->"打赢 "+Math.max(0,gained)+" 仗。";
                });
            String speech=there?(errand?p.voiceA():p.voiceB()):
                (!gate.isEmpty()?name+"封了路。还有个地方也能办这件事，咱们得抓紧。":
                hours(c)<=9?RoadVoices.hurry(id,name):RoadVoices.road(id));
            Reply cancel=option(FAIL,"这趟我去不成了","失约，信任下降，回到初遇的地方再谈","");
            if(!gate.isEmpty()){
                int alt=errand?p.seat():p.refuge();
                return new Scene(p.title(),speech,task,option(SWITCH,"改走"+c.sites.get(alt).name+"（期限不变）",
                    errand?condition(id):"交出"+item,prohibit(c,alt)),cancel);
            }
            String lock=!there?"尚未抵达"+name:errand?(c.cargo[p.good()]<p.amount()?"缺少"+item:""):
                !ready(c,id)?"还没有合适的凭证":"";
            Reply submit=option(PROOF,errand?"交付"+item:"拿出凭证，见证此事","结得 "+p.fee()+" 银，约定作数",lock);
            if(errand)return new Scene(p.title(),speech,task,submit,cancel);
            return new Scene(p.title(),speech,task,submit,option(BOND,"我出 50 银作保","免去查验，照常领取酬金",
                !there?"尚未抵达"+name:c.gold<50?"银币不足":""),cancel);
        }
        if(l.phase==VERDICT){
            return new Scene("你来拿主意",p.question(),"已付 "+p.fee()+" 银。"+(l.path==VILLAGE?"乡亲们都围过来了。":"主事的叫你进屋谈。"),
                option(PUBLIC,p.left(),"声望 +"+Math.min(3,Math.max(0,100-c.renown))+" 点，当地繁荣 +"+
                    Math.min(8,Math.max(0,100-c.sites.get(place).prosperity))+" 点，信任 +3 点。",block),
                option(SELL,p.right(),"获得 85 银，威望 +2 点，信任 −1 点。",block));
        }
        if(l.phase==BROKEN){
            return new Scene("一场空等",p.apology(),"失约 "+l.broken+" 次。事后打过胜仗，或带 24 银上门赔礼。",
                option(REPAIR,c.victories>l.base?"我刚打完仗回来，这回一定去":"这 24 银，赔你的误工钱","重接托付，仍会记得你失约的事",
                    !block.isEmpty()?block:c.victories>l.base||c.gold>=24?"":"银币不足"));
        }
        String memory=!recent.isEmpty()?recent:RoadVoices.memory(c,id,l);
        if(with(id)){
            if(c.stories.silent(id))return new Scene("同行","……","锤声没停。",
                option(PART,"你先留在这儿吧，保重","留在当前聚落，未办完的事等重逢再续。",block));
            Reply part=option(PART,"你先留在这儿吧，保重","留在当前聚落，未办完的事等重逢再续。",block);
            if(pending(id)){
                if(!l.aftermath.deferred)return l.aftermath.scene(c,id);
                return new Scene("一路同行",hoursTogether(c,id),talent,
                    option(LATER,"说说那一仗吧",l.aftermath.summary(),""),part);
            }
            String talk=hoursTogether(c,id);
            return new Scene("一路同行",talk,talent,part);
        }
        if(l.trust<3){
            return new Scene("旧账",memory,"信任不足 3 点。将 65 银还给乡邻，或凭 18 点声望请长老出面。",
                option(MAKE_GOOD,c.renown>=18?"我请长老来替我说句话":"这笔钱，我来还","恢复信任，可以邀约",
                    !block.isEmpty()?block:c.renown>=18||c.gold>=65?"":"欠缺银币或声望"));
        }
        var voice=Roadfolk.GROWTH[id];
        String invite=c.career.rank>=5?voice.senior():voice.invite();
        boolean full=seats()>=SEATS;
        String wage=c.stories.serving(id)?"每日俸禄 1 银，不占军伍名额":"专职随行，免军饷，不占军伍名额";
        String greeting=!parting.isEmpty()?parting:recent.isEmpty()&&l.day!=c.day()&&!c.stories.wartimeReport(c,id)?memory+invite:memory;
        String heading=!parting.isEmpty()&&c.time-(l.parted-1)<PER_DAY?"暂别":"重逢";
        return new Scene(heading,greeting,unfinished+"同行时，"+talent,
            option(INVITE,full?"车上坐满了，你等我腾个位子":"跟我们走吧，位子还给你留着",
                full?"先请一位旅伴留在当地":wage,full?"先请一位旅伴留在当地":block));
    }
    public boolean knewBeforeCrown(Campaign c,int id){
        int crowned=c.career.rankDay;
        if(crowned<=0)return true; // legacy king, no coronation date
        if(c.day()<crowned||c.day()-crowned>=7)return false;
        // Old saves replaced Link.day whenever the two travelled together
        // again. The pinned verdict survives, including rank on that very day.
        if(c.chronicle!=null&&c.chronicle.pages!=null)
            for(var e:c.chronicle.pages)if(e.key==Chronicle.TALE+id)
                return e.day<crowned||e.day==crowned&&e.rank<7;
        return links[id].day>0&&links[id].day<crowned;
    }
    private String hoursTogether(Campaign c,int id){
        Person p=ALL[id];
        Roadfolk.Camp voice=Roadfolk.CAMP[id];
        Aftermath past=links[id].aftermath;
        if(past!=null&&past.choice!=0){
            String reaction=past.response(c,id);
            if(reaction!=null)return reaction;
        }
        String memory=c.wagon.memory(c,id);
        if(!memory.isEmpty())return memory;
        if(past!=null&&past.choice!=0){
            String warning=past.counsel(c,id);
            if(warning!=null)return warning;
        }
        if(c.company.injured(c)>0)return RoadVoices.hurt(c,id,voice);
        if(c.foodDays()<2)return RoadVoices.hungry(c,id,voice);
        int rank=c.career.rank,day=c.career.rankDay;
        if(rank==7&&knewBeforeCrown(c,id)){
            if(id!=3||c.here!=p.home()||links[id].outcome!=0&&safeHome(c,p.home()))return CrownMemories.greeting(c,id,voice);
            if(safeHome(c,p.home()))return "到荒钟堡了！把你那顶金冠摘了，过来听钟！";
        }
        var growth=Roadfolk.GROWTH[id];
        if(rank>=3&&rank<=6&&day>0&&day<=c.day()&&c.day()-day<7)
            return rank>=5?growth.general():growth.command();
        if(c.domain.siege>=0){
            if(c.hour()>=6&&c.hour()<19)return "咱们一生火，他们就看得见烟。把火堆挪到坡后头去吧。";
            if(!c.sites.get(c.domain.siege).town)return "村里都熄灯了。咱们也把火遮一遮，别让人数出有几堆。";
            return "城里都熄灯了。咱们也把火遮一遮，城墙上看得远着呢。";
        }
        if(safeHome(c,p.home()))return growth.home();
        String recent=c.stories.recent(id);
        return recent.isEmpty()?RoadVoices.rest(c,id):recent;
    }
    /** Only a settled engagement can start a personal story. Keep the original event through
     * later battles, changes of company, and the completion of other people's petitions. */
    String afterBattle(Campaign c,Party enemy,boolean won,int dead,int injured,int allies,int defended,int guards){
        if(companion<0)return c.battles==1?"。按 P 打开人物簿，办完托付可邀旅伴同行":"";
        int next=-1,echo=-1;
        boolean allowed=waiting()<0;
        for(int id=0;id<links.length;id++){
            if(!with(id)||links[id].phase!=FRIEND||c.stories.silent(id))continue;
            Aftermath a=links[id].aftermath;
            if(a==null&&next<0&&(allowed||id==0&&injured>0))next=id;
            if(a!=null&&a.choice!=0&&a.echoed<0&&(echo<0||a.battleNumber()<links[echo].aftermath.battleNumber()))echo=id;
        }
        if(next>=0){
            Link l=links[next];
            l.aftermath=new Aftermath(c,enemy,won,dead,injured,allies,defended,guards);
            l.revision++;
            return "。"+ALL[next].name()+"有话要说，按 P 打开人物簿";
        }
        if(echo<0)return "";
        Aftermath a=links[echo].aftermath;
        a.echoed=c.time;
        return "。"+ALL[echo].name()+"说：“"+a.echo(echo)+"”";
    }
    void arrive(Campaign c){
        if(active<0||c.here<0)return;
        if(destination(active)==c.here){
            c.note("已抵达约定之地。按 P 打开人物簿，与"+ALL[active].name()+"交谈。");
        }else if(c.here!=ALL[active].home())links[active].visited|=1L<<c.here;
    }
    void tick(Campaign c){
        if(active>=0&&c.time>until)broken(c,active);
    }
    private void broken(Campaign c,int id){
        Person p=ALL[id];Link l=links[id];l.revision++;
        l.phase=BROKEN;l.broken++;l.trust=Math.max(-2,l.trust-2);
        l.site=-1;l.base=c.victories;active=-1;until=-1;
        c.note("失约。"+p.name()+"回到了"+c.sites.get(p.home()).name+"。");
        c.chronicle.add(c,0,p.name()+"没有等到你",p.apology());
    }
    private void leave(Campaign c,int id){
        links[id].site=c.here;links[id].parted=c.time+1;
        c.wagon.alight(id);remove(id);
        c.note(ALL[id].name()+"留在"+c.sites.get(c.here).name);
    }
    public void choose(Campaign c,int id,int ticket){
        if(id<0||id>=ALL.length||ticket<0||c.encounter>=0||c.domain.siege>=0)return;
        Link l=links[id];
        if(l.revision!=ticket/16||!present(c,id))return;
        if(l.phase==ROAD&&c.time>until){broken(c,id);return;}
        Reply answer=null;
        Scene page=scene(c,id);
        for(Reply r:page.options())if(r.code()==ticket%16){answer=r;break;}
        if(answer==null)return;
        if(!answer.available()){c.message=answer.blocked();return;}
        int code=answer.code();Person p=ALL[id];
        if(code==FAIL){broken(c,id);return;}
        l.revision++;
        switch(code){
            case VILLAGE,COURT,SWITCH->{
                l.phase=ROAD;active=id;l.visited=0;
                if(code==SWITCH)l.path=l.path==VILLAGE?COURT:VILLAGE;
                else {l.path=code;until=c.time+4*PER_DAY;}
                l.base=progress(c,id);
                c.note((code==SWITCH?"已改道。":"已立约。")+tracker(c));
                c.chronicle.choice(c,0,p.title(),p.name()+"与你约好在"+c.sites.get(destination(id)).name+"办完这件事。",answer.label());
            }
            case PROOF,BOND->{
                Site s=c.sites.get(c.here);
                if(l.path==VILLAGE){
                    c.cargo[p.good()]-=p.amount();
                    s.stock[p.good()]+=Math.min(s.space(p.good()),p.amount());
                }else if(code==BOND){c.gold-=50;s.cash+=50;}
                l.site=c.here;l.phase=VERDICT;l.trust+=l.path==VILLAGE?3:2;
                c.gold+=p.fee();active=-1;until=-1;
                c.note(p.name()+"如约付来 "+p.fee()+" 银，还等你拿主意。");
            }
            case PUBLIC,SELL->{
                Site s=c.sites.get(c.here);
                if(code==PUBLIC){c.gainRenown(3);s.prosperity=Math.min(100,s.prosperity+8);l.trust+=3;}
                else{c.gold+=85;c.career.influence+=2;l.trust--;}
                if(s.lord>=0&&s.lord<Dominion.LORDS.length){
                    // Temperament index in Strategy.TRAITS. Its printed name is editable.
                    boolean merchant=Strategy.type(s.lord)==2;
                    c.audience.remember(s.lord,code==PUBLIC?2:merchant?1:-1,
                        code==PUBLIC?s.name+"那边有人跟我提起你。"+p.name()+"说，这一回你肯替他们出头。":
                            "我听说了，你和"+p.name()+"做过一笔买卖。"+(merchant?"换了我，我也收这个钱。":"钱你是拿到了，可别指望人人都忘了这事。"));
                }
                l.outcome=code;l.day=c.day();l.phase=FRIEND;
                c.note(p.name()+"记住了你的决定。"+answer.hint());
                c.chronicle.choice(c,Chronicle.TALE+id,p.title()+"（"+p.name()+"）",RoadVoices.verdict(id,code),answer.label());
                c.career.promote(c);
            }
            case REPAIR->{
                if(c.victories<=l.base){c.gold-=24;c.sites.get(c.here).cash+=24;}
                l.phase=OPEN;l.trust=0;c.note(p.name()+"愿意再信你一次");
            }
            case MAKE_GOOD->{
                if(c.renown<18){c.gold-=65;c.sites.get(c.here).cash+=65;}
                l.trust=3;c.note("乡邻不再追究这笔旧账");
            }
            case INVITE->{
                if(companion<0)companion=id;
                else riders|=1<<id;
                boolean first=!c.stories.ever(id)&&l.parted==0;
                l.parted=0;c.stories.joined(id);
                c.note(p.name()+"与你同行。"+Roadfolk.talent(c,id));
                if(first)c.chronicle.choice(c,0,"路上多了"+p.name(),RoadVoices.together(id),answer.label());
                c.wagon.joined(c,id);
            }
            case PART->leave(c,id);
            case AID,ALTERNATIVE,LATER->l.aftermath.choose(c,id,code);
        }
    }
}

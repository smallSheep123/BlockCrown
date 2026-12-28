package cn.blockcrown.sim;

import java.util.ArrayList;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.ParleyText.*;
import static cn.blockcrown.sim.Relations.*;

/** One exchange per field encounter. A pass is tied to the actual column,
 * never a realm-wide invulnerability timer. Several pickets can yield in one day. */
public final class FieldParley {
    private static final int PAY=1, CALL=2, ENLIST=3, RELEASE=4, NAME=5, OLD_FRIEND=6, ULF=7;

    private record Permit(int party,int faction,int expires){}
    private ArrayList<Permit> permits=new ArrayList<>();
    private int[] introduced=new int[9];
    private int serial,familiar=-1;
    private boolean refused;
    private String remark="";
    public String refusal(){return refused?remark:"";}
    void start(){serial++;familiar=-1;refused=false;remark="";}
    /** Rendering or inspecting the prospective page is read-only. Opening
     * it at the field consumes one greeting for this specific encounter. */
    public int opening(Campaign c){
        return available(c)&&c.roll.colours.knows(c,c.parties.get(c.encounter))?serial:-1;
    }
    void heard(Campaign c,int at,int stamp){
        if(stamp<0||at!=c.encounter||opening(c)!=stamp)return;
        Party p=c.parties.get(at);familiar=p.hero;c.roll.colours.heard(p);
    }
    private static boolean field(Campaign c){
        if(c.encounter<0||c.encounter>=c.parties.size()||c.encounter==c.career.duty||
            c.mission.active()||c.domain.siege>=0||c.defence()>=0||c.career.attached>=0||c.domain.marshal>=0)return false;
        Party p=c.parties.get(c.encounter);
        return p.count>0&&!p.expedition&&(p.kind==1||p.kind==2&&WarCouncil.side(p.faction)||
            p.kind==NOBLE&&p.hero>=0&&p.hero<16&&!c.compact.absent(c,p.hero));
    }
    public boolean available(Campaign c){return !refused&&field(c);}
    boolean passed(Campaign c,Party p){
        for(int i=permits.size()-1;i>=0;i--){
            Permit v=permits.get(i);
            if(c.time<v.expires&&v.faction==p.faction&&v.party!=c.tracking&&v.party<c.parties.size()&&c.parties.get(v.party)==p)return true;
        }
        return false;
    }
    void chase(int id){permits.removeIf(v->v.party==id);}
    private void allow(Campaign c,Party p,int hours){
        int id=c.encounter;chase(id);
        permits.add(new Permit(id,p.faction,c.time+hours*PER_HOUR));
        c.encounter=-1;c.halt();serial++;
        if(p.kind==1&&p.intent==Strategy.HUNT){p.path.clear();p.destination=-1;p.rethink=0;}
    }
    void day(Campaign c){permits.removeIf(v->v.expires<=c.time||v.party>=c.parties.size()||c.parties.get(v.party).faction!=v.faction);}
    private static boolean deputy(Campaign c,Party p){return p.kind==2&&c.compact.estates.deputy(c,p);}
    private static int recruits(Campaign c,Party p){return Math.min(Math.min(p.count,3),Math.max(0,c.limit()-c.company.occupied(c)));}
    private static int cost(Campaign c,Party p){
        if(p.kind==NOBLE)return p.hero==8?0:120;
        int price=(p.kind==1?10:30)+p.count*2;
        return companion(c,1)?(price*4+4)/5:price;
    }
    private static int prisoners(Campaign c,Party p){return (p.kind==NOBLE?3:2)-(companion(c,0)?1:0);}
    private static int baseRatio(Campaign c,Party p){
        if(p.kind==1)return c.renown>=40?10:15;
        if(p.kind==2||p.camp>=0)return 20;
        int pref=c.relations.preference(c,p.hero,MIGHT);
        return pref<0?20:pref>=20?12:15;
    }
    private static int need(Campaign c,Party p,boolean scout){
        int valour=c.honour.standing(c,Honour.VALOUR);
        return Math.max(p.kind==2||p.camp>=0?15:10,baseRatio(c,p)-
            (scout&&companion(c,2)?2:0)+(valour<0?3:valour>0?-2:0));
    }
    static boolean prevails(Campaign c,Party p){return (c.count()+1)*10>=need(c,p,true)*p.count;}
    private static int variant(Campaign c){return (c.encounter+c.day())&1;}
    private static String greeting(Campaign c,Party p){
        if(p.kind==NOBLE){
            if(trust(c,p.hero)<=-6)return line("阵前",p.hero,4);
            if(c.relations.field.familiar==p.hero||c.roll.colours.knows(c,p))return ColoursText.get("old."+p.hero);
            return line("阵前",p.hero,0);
        }
        if(p.kind==1)return line("匪队",p.deserters?"逃兵":p.count>c.count()+1?"人多":"开场",variant(c));
        int origin=c.compact.decrees.original(p.faction);
        // A new royal banner has no old national watchword.
        return origin>=0&&origin<CROWN?line("巡骑",origin,variant(c)):line("巡骑",3,0);
    }
    private static String patrol(Campaign c,Party p,int until){
        if(c.day()<until)return "上回刚露过面，第 "+until+" 日起再试";
        return c.compact.standing[p.faction]>=20||c.renown>=40&&c.compact.suspicion[p.faction]<40?"":
            "须有本国声誉 20 点，或声望 40 点且对方猜忌低于 40 点";
    }
    private static String address(Campaign c){
        return player(c.honour.introduce(c)?"骑外号":"骑报名").replace("{外号}",c.honour.nickname(c)).replace("{主角}",c.playerName);
    }
    Sheet page(Campaign c){
        if(!available(c))return null;
        Party p=c.parties.get(c.encounter);boolean noble=p.kind==NOBLE,band=p.kind==1,officer=deputy(c,p);
        String name=noble?LORDS[p.hero]:p.name;int hero=p.hero;
        var blocs=c.compact.congress.blocs;
        int army=band?FREE:blocs.fieldSide(c);
        int revision=java.util.Objects.hash(serial,c.encounter,c.time,p.count,p.kind,hero,p.faction,p.deserters,
            noble?trust(c,hero):0,noble?c.career.realm:FREE,army,!band&&c.domain.hostile(army,p.faction),
            !band&&blocs.permits(c,p.faction));
        Folio f=new Folio(FIELD,revision,name+"的阵前交涉",
            "本队 "+(c.count()+1)+" 人，对方本部 "+p.count+" 人",-1,p.faction,noble?8+hero:-1);
        f.line("你：“"+player("先说话")+"”").line(name+"：“"+greeting(c,p)+"”");
        if(noble&&trust(c,hero)<=-6)return f.line("有旧怨，对方拒绝交涉").sheet();
        int hours=companion(c,7)?16:8;
        String pass="放行 "+hours+" 小时"+(hours==16?"（"+Stories.name(7)+"延长 8 小时）":"")+
            "，主动追击即作废"+(noble&&Negotiation.watched(c)?"，本国猜忌 +3 点":"");
        if(noble){
            int old=trust(c,hero),required=c.relations.preference(c,hero,FRIEND)<0?9:6;
            f.line(BookRows.line("关系",Relations.standing(old))).line(BookRows.line("交情",old+" 点"))
                .line(BookRows.line("性格",trait(hero)));
            f.add(OLD_FRIEND,player("将叙旧"),pass,old<required?"交情须达 "+required+" 点":Folio.delay(c,c.relations.ties[hero].hail));
        }else if(!band&&!officer)f.add(NAME,address(c),pass,patrol(c,p,introduced[p.faction]));
        if(!officer&&(!noble||hero==3||hero==8||hero==10)){
            boolean bread=noble&&hero==8;
            String key=band?"匪买路":!noble?"骑买路":bread?"将面包":"将银两";
            String saving=!noble&&companion(c,1)?"（"+Stories.name(1)+" 省 "+((band?10:30)+p.count*2-cost(c,p))+" 银）":"";
            f.add(PAY,player(key),(bread?"交出 12 份面包":"付 "+cost(c,p)+" 银"+saving)+"，"+pass,
                bread?(c.cargo[0]<12?"还需备齐十二份面包":""):missing(c,cost(c,p)));
        }
        if(!band){
            int n=prisoners(c,p),available=c.company.parole.exchangeable(c,p.faction);
            int reserved=c.company.exchangeNeed(c);
            int shortfall=Math.max(0,reserved-Math.max(0,c.company.prisoners-n));
            int old=available<n?0:Math.max(0,n-c.company.parole.identified(p.faction));
            String care=companion(c,0)?"（"+Stories.name(0)+" 少交 1 人）":"";
            f.add(RELEASE,player(noble?"将俘虏":"骑俘虏").replace("{人}",n==1?"一":n==2?"两":"三"),
                "交还 "+n+" 名俘虏"+care+(old>0?"，旧册未记 "+old+" 名":"")+"。"+pass+(noble&&trust(c,hero)<20?"，交情 +1 点":"")+
                (shortfall>0?"。营救亲友尚需 "+shortfall+" 名":""),available<n?"对方俘虏需 "+n+" 名，现有 "+available+" 名":"");
        }
        if(p.faction!=AMBER){
            int required=(need(c,p,true)*p.count+9)/10;
            int saving=(need(c,p,false)*p.count+9)/10-required;
            f.add(CALL,player(band?"匪喊话":noble?"将喊话":"骑喊话"),
                "算上你共需 "+required+" 人，现有 "+(c.count()+1)+" 人"+(saving>0?"，"+Stories.name(2)+" 少需 "+saving+" 人":"")+"。"+
                (prevails(c,p)?"可迫其撤兵一天":"兵力不足，谈不拢"));
        }
        if(band&&p.deserters){
            int n=recruits(c,p);
            f.add(ENLIST,player("匪收编"),"收编 "+n+" 名民兵，付 "+(n*10)+" 银，余众解散",n==0?"编制已满":missing(c,n*10));
        }
        if(c.routes.canPass(c))f.add(ULF,"报乌尔夫之名","放行一次，4 小时内不再拦截，主动追击除外");
        return quoted(f,action->switch(action){
            case RELEASE -> java.util.Objects.hash(c.company.parole.stamp(),c.company.prisoners);
            case CALL -> need(c,p,true);
            case OLD_FRIEND -> c.relations.ties[hero].hail;
            default -> 0;
        });
    }
    private static String bystander(Campaign c,int action,int count,boolean bread){
        if(action!=PAY&&action!=CALL)return "";
        // Advance the same saved roll-call turn as camp reports, and only on
        // a completed pass. Viewing the offer or a failed bluff must be silent.
        String[] words=new String[ComradeLook.COUNT];
        for(int i=0;i<words.length;i++)words[i]=bread?line("同袍","面包",i):
            line("同袍",i,action==PAY?0:1).replace("{人}",Integer.toString(count));
        return RanksTalk.camp(c,words);
    }
    private static String answer(Campaign c,Party p,int action,boolean success){
        if(p.kind==NOBLE)return line("阵前",p.hero,!success?3:action==CALL?2:1);
        String label=switch(action){
            case PAY->"收钱";case NAME->"报名";case RELEASE->"俘虏";case ENLIST->"收编";
            default->success?"喊成":"喊败";
        };
        return line(p.kind==1?"匪队":"巡骑答",label,variant(c));
    }
    void choose(Campaign c,int action){
        if(!available(c))return;
        if(action==ENLIST&&!c.parties.get(c.encounter).deserters)return;
        heard(c,c.encounter,serial);
        if(action==ULF){c.routes.pass(c,c.encounter,c.time);return;}
        Party p=c.parties.get(c.encounter);
        boolean noble=p.kind==NOBLE;
        int helper=-1,head=p.count,hero=p.hero,side=p.faction;
        String name=noble?LORDS[hero]:p.name;
        boolean ok=action!=CALL||prevails(c,p);
        String response=name+"：“"+answer(c,p,action,ok)+"”";
        if(!ok){
            serial++;refused=true;remark=response;
            c.note(RanksTalk.plus("对方拒绝让路",response));
            c.chronicle.result(c,0,"阵前交涉未果",response,"仍须迎战或撤离");
            return;
        }
        int hours=companion(c,7)?16:8;
        String title="放行 "+hours+" 小时";
        Movement before=noble?Movement.at(c,hero):null;
        switch(action){
            case PAY->{
                if(noble&&hero==8){c.cargo[0]-=12;title+="，交出 12 份面包";}
                else{
                    int cost=cost(c,p);c.gold-=cost;p.purse+=cost;title+="，付 "+cost+" 银";
                    if(!noble&&companion(c,1))helper=1;
                }
            }
            case CALL->{
                if(need(c,p,true)<need(c,p,false))helper=2;
                p.camp=-1;p.path.clear();p.destination=-1;p.rethink=0;p.intent=Strategy.REST;
                p.readyAt=Math.max(p.readyAt,c.time+PER_DAY);
                if(noble)c.relations.ties[hero].known|=1<<MIGHT;
                hours=24;title="对方撤兵整队一日";
            }
            case ENLIST->{
                int n=recruits(c,p);
                c.gold-=n*10;c.roster.recruit(c,0,n,p.origin,"收编逃兵");WorldAI.defeat(c,p);
                c.stories.recruited(c,n);title="收编 "+n+" 人，付 "+(10*n)+" 银";
            }
            case RELEASE->{
                int n=prisoners(c,p);
                if(!c.company.parole.exchange(c,p.faction,n))return;
                title+="，释俘 "+n+" 名";
                if(companion(c,0))helper=0;
                if(noble)adjust(c,hero,1);
            }
            case OLD_FRIEND->c.relations.ties[hero].hail=c.day()+28;
            case NAME->introduced[side]=c.day()+14;
        }
        if(noble&&action!=CALL)Negotiation.suspicion(c,3);
        if(noble)title+=before.result(c,hero);
        if(hours==16&&action!=ENLIST&&helper<0)helper=7;
        String witness=helper<0?bystander(c,action,head,action==PAY&&noble&&hero==8):Negotiation.intervention(helper);
        if(action==ENLIST){c.encounter=-1;c.halt();serial++;}
        else allow(c,p,hours);
        c.chronicle.reply(c,0,"阵前交涉，"+title,response,witness);
        Folio.reply(c,side,c.here,title,RanksTalk.plus(response,witness));
    }
    boolean valid(Campaign c){
        if(familiar< -1||familiar>=HOLDER||familiar>=0&&(c.roll==null||c.roll.colours==null||
            (c.roll.colours.seen&1<<familiar)==0))return false;
        if(permits==null||permits.size()>c.parties.size()||introduced==null||introduced.length!=9||serial<0||
            remark==null||remark.length()>160)return false;
        for(int day:introduced)if(day<0)return false;
        for(int i=0;i<permits.size();i++){
            Permit p=permits.get(i);
            if(p==null||p.party<0||p.party>=c.parties.size()||p.expires<0||p.faction<FREE||p.faction>AMBER)return false;
            for(int j=0;j<i;j++)if(permits.get(j).party==p.party)return false;
        }
        return true;
    }
}

package cn.blockcrown.sim;

import java.util.Arrays;
import java.util.List;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.ParleyText.*;
import static cn.blockcrown.sim.Relations.GATES;

/** One hearing per settlement per day. Capitulation never creates a battle,
 * an on-field distinction or a casualty record for the departing garrison. */
public final class SiegeTerms {
    private int[] next=new int[48],until=new int[48],owner=new int[48];
    private int edition,last=-1,at;
    // Zero means "not recorded", including old saves. The original realm is
    // remembered even after we replace its banner and assign the new lord.
    private int[] original=new int[48];
    private int[] freeDay=new int[AMBER+1],freeAt=new int[AMBER+1],brokenDay=new int[AMBER+1],brokenAt=new int[AMBER+1];
    private String answer="";
    private static boolean present(Campaign c){
        int i=c.domain.siege;
        return i>=0&&i<c.sites.size()&&c.here==i&&c.domain.marshal<0&&c.encounter<0&&
            !c.mission.active()&&c.domain.canAttack(c,i)&&c.domain.invested>=0&&c.domain.invested<=c.time;
    }
    private static boolean personal(Campaign c){
        int side=c.compact.congress.blocs.fieldSide(c);
        return side==FREE||side==c.career.realm&&(side==CROWN||c.career.rank>=5);
    }
    public boolean promised(Campaign c,int i){
        return i>=0&&i<48&&i<c.sites.size()&&until[i]>c.day()&&c.sites.get(i).lord==HOLDER&&
            c.sites.get(i).faction==owner[i];
    }
    public String warning(Campaign c,int i){
        return promised(c,i)?"背弃保证后，守信 −4 点，民心 −15 点。":"";
    }
    void clear(int i){
        if(i>=0&&i<48&&until[i]!=0){until[i]=0;owner[i]=original[i]=0;edition++;}
    }
    void day(Campaign c){
        for(int i=0;i<48;i++)if(until[i]>0){
            Site s=c.sites.get(i);
            if(promised(c,i)){
                if(c.day()==until[i]-55)c.compact.news(c,s.faction,i,s.name+(s.town?"开城次日":"进村次日"),
                    "街坊：“"+line("劝城","街坊",s.town?0:1)+"”");
                continue;
            }
            if(c.day()>=until[i]&&owner[i]==s.faction&&s.lord==HOLDER){
                c.honour.mark(c,Honour.WORD,1,s.name+(s.town?"恪守开城之约":"恪守进村时的约定"));
                c.compact.news(c,s.faction,i,s.name+"守约，守信 +1 点","街坊：“"+line("劝城","守约",s.town?0:1)+"”");
            }
            clear(i);
        }
    }
    void breakWord(Campaign c,int i){
        if(!promised(c,i))return;
        int side=original[i]-1;
        if(side>=0&&side<=AMBER){brokenDay[side]=c.day();brokenAt[side]=i;}
        clear(i);
        Site s=c.sites.get(i);
        c.relations.fail(c,4,s.name+(s.town?"违背城下保证":"违背进村时的约定"));
        c.compact.localAid(c,i,-15);
        Folio.reply(c,s.faction,i,s.name+"失约，守信 −4 点，民心 −15 点","老妇人：“"+line("劝城","毁约老妇",s.town?0:1)+"”");
    }
    private static int elapsed(Campaign c){return c.time-c.domain.invested;}
    int rumour(Campaign c,int side){
        if(side<0||side>AMBER)return 0;
        if(brokenDay[side]>0&&c.day()-brokenDay[side]<112)return -10;
        return freeDay[side]>0&&c.day()-freeDay[side]<56?5:0;
    }
    private static int oath(Campaign c){return c.honour.value(c,Honour.WORD)<=-8?0:10;}
    int score(Campaign c,int i){
        Site s=c.sites.get(i);
        int odds=(int)Math.floor(((c.count()+1.0)/Math.max(1,s.guards())-1)*20);
        return rumour(c,s.faction)+elapsed(c)/PER_DAY*6+Math.min(25,odds)+(60-c.war.morale(i))/2+(60-c.war.loyalty(i))/2+
            (c.compact.popularity(i)-40)/2+c.honour.value(c,Honour.CARE)/2+(s.stock[0]==0?20:0)-5*s.work-s.wall/10;
    }
    private String block(Campaign c,int i){
        Site s=c.sites.get(i);
        if(s.guards()==0)return s.town?"城头没人应声，可直接进城":"村口没人应声，可直接进村";
        if(c.time<next[i])return "再等 "+((next[i]-c.time+PER_HOUR-1)/PER_HOUR)+" 小时方可再谈";
        if(elapsed(c)>=PER_DAY||s.stock[0]==0&&elapsed(c)>=8*PER_HOUR||s.town&&s.wall<40)return "";
        return "须围满一日，或断粮且围满八小时"+(s.town?"，或城防低于 40%":"");
    }
    /** null if there is no personal siege, empty when the first offer can be made. */
    public String requirement(Campaign c){return present(c)?block(c,c.domain.siege):null;}
    void list(Campaign c,List<Entry> out){
        if(!present(c))return;
        int i=c.domain.siege;Site s=c.sites.get(i);
        out.add(new Entry(GATES,"劝降"+s.name,s.guards()==0?(s.town?"可直接进城":"可直接进村"):block(c,i).isEmpty()?"可喊话":"等待时机",s.faction,false));
    }
    Sheet page(Campaign c){
        if(!present(c))return null;
        int i=c.domain.siege;Site s=c.sites.get(i);int v=score(c,i),word=oath(c),memory=rumour(c,s.faction);
        String why=block(c,i);
        boolean night=c.hour()<6||c.hour()>=19;
        Folio f=new Folio(GATES,edition*61+i+c.domain.invested*191+v*13+word*71+s.faction*109+s.guards()*157+memory*173+c.day()*199+(night?227:0),"劝降"+s.name,"围困 "+elapsed(c)/PER_HOUR+
            " 小时，守军 "+s.guards()+" 人",i,s.faction,-1);
        if(s.guards()==0){
            f.line(why);
            return f.add(1,player(s.town?"城带械":"村带械"),"",why)
                .add(2,player("城保证"),"",why)
                .add(3,player(limit(s.town,night)),"",why).sheet();
        }
        f.line(BookRows.line("当前劝降值",v+" 点"))
            .line("加上开出的条件，劝降值须达 50 点。谈崩后须等 24 小时。").line(why);
        if(memory!=0){
            int before=memory>0?freeAt[s.faction]:brokenAt[s.faction];
            f.line("守军："+LandingWords.SIEGE[memory>0?0:1].replace("{城}",Folio.site(c,before)))
                .line(memory>0?"上次放行守军，劝降值 +5 点。":"上次失约，劝降值 −10 点。");
        }
        if(last==i&&at>=c.domain.invested&&at<=c.time)f.line(answer);
        f.line(BookRows.line("守军士气",c.war.morale(i)+" 点")).line(BookRows.line("当地忠诚",c.war.loyalty(i)+" 点"))
            .line(BookRows.line("当地民心",c.compact.popularity(i)+" 点"))
            .line(BookRows.line("面包库存",s.stock[0]+" 份")).line(BookRows.line("防御工事",s.work+" 级"));
        if(s.town)f.line(BookRows.line("城防完好度",s.wall+"%"));
        f.line(BookRows.line("体恤",c.honour.value(c,Honour.CARE)+" 点"));
        // Give the reason for a zero guarantee bonus beside its source.
        f.line(BookRows.line("守信",c.honour.value(c,Honour.WORD)+" 点"));
        return f.add(1,player(s.town?"城带械":"村带械"),terms(v,15)+"准许守军撤往本国驻地",why)
            .add(2,player("城保证"),terms(v,word)+(word==0?"守信不高于 −8 点，保证不加分。":"")+"守军解散，安抚免付 60 银，56 日内不抢不烧",
                !personal(c)?"须由本人接管此地才能担保":why)
            .add(3,player(limit(s.town,night)),terms(v,0)+"守军缴械，按押送能力收俘",why).sheet();
    }
    private String terms(int score,int bonus){
        int value=score+bonus;
        return "劝降值 "+value+" 点"+(bonus>0?"（条件加 "+bonus+" 点）":"")+
                (value<50?"，还差 "+(50-value)+" 点。":"，已达 50 点。");
    }
    private static String limit(boolean town,boolean night){
        return town?(night?"夜限时":"城限时"):(night?"村夜限时":"村限时");
    }
    void choose(Campaign c,int action){
        if(!present(c)||action<1||action>3)return;
        int i=c.domain.siege;Site s=c.sites.get(i);int col=s.town?0:1;
        if(!block(c,i).isEmpty()||action==2&&!personal(c))return;
        boolean doubted=action==2&&oath(c)==0;
        int value=score(c,i)+(action==1?15:action==2?oath(c):0);
        last=i;at=c.time;next[i]=c.time+PER_DAY;edition++;
        if(value<50){
            answer=doubted?"守军："+LandingWords.SIEGE[2]:"守军：“"+line("劝城",value>=35?"犹豫":s.stock[0]==0?"拒绝断粮":"拒绝有粮",col)+"”";
            Folio.reply(c,s.faction,i,s.name+"仍在坚守",answer);
            return;
        }
        c.fronts.contact(c,i);
        // Cooldown is already set for this reply. Check only what contact can actually change.
        if(!present(c)||c.domain.siege!=i||s.guards()==0||action==2&&!personal(c))return;
        int wall=s.wall,forces=s.guards(),former=s.faction;
        if(action==1&&c.domain.evacuate(c,i)>0&&former>=0&&former<=AMBER){
            freeDay[former]=c.day();freeAt[former]=i;
        }
        Arrays.fill(s.watch,0);
        c.roster.reconcile(c,i,false);
        CampaignCouncil.of(c).accepted(c,i);
        c.domain.capture(c,i,Dispatches.Entry.TERMS);
        s.wall=wall;
        int surrendered=action==3?c.company.capture(c,forces,i,former,s.name+"守军"):0;
        if(action==2&&s.lord==HOLDER){until[i]=c.day()+56;owner[i]=s.faction;original[i]=former+1;}
        c.career.merit+=4;int fame=c.gainRenown(2);
        answer=switch(action){
            case 1->"守将：“"+line("劝城","带械守将",col)+"”"+line("劝城","带械旁白",col);
            case 2->"老妇人：“"+line("劝城","保证老妇",col)+"”"+line("劝城","保证旁白",col);
            default->"守军：“"+line("劝城","限时守军",col)+"”";
        };
        if(doubted)answer="守军："+LandingWords.SIEGE[2]+"\n"+answer;
        String reward="军功 +4 点，声望 +"+fame+" 点"+(action==2?"。第 "+until[i]+" 日前不得征粮、焚毁":action==3?"，收俘 "+surrendered+" 人":"");
        c.chronicle.result(c,0,s.name+(s.town?"开门请降":"放下兵器"),answer,reward);
        Folio.reply(c,s.faction,i,s.name+"请降，"+reward,answer);
    }
    boolean valid(Campaign c){
        if(next==null||until==null||owner==null||original==null||original.length!=48||next.length!=48||until.length!=48||owner.length!=48||
            !validHistory(c,freeDay,freeAt)||!validHistory(c,brokenDay,brokenAt)||
            edition<0||last< -1||last>=48||at<0||answer==null||answer.length()>240)return false;
        for(int i=0;i<48;i++)if(next[i]<0||until[i]<0||owner[i]<0||owner[i]>CROWN||original[i]<0||original[i]>AMBER+1||
            until[i]==0&&(owner[i]!=0||original[i]!=0))return false;
        return true;
    }
    private static boolean validHistory(Campaign c,int[] days,int[] places){
        if(days==null||days.length!=AMBER+1||places==null||places.length!=days.length)return false;
        for(int i=0;i<days.length;i++)if(days[i]<0||days[i]>c.day()||places[i]<0||places[i]>=48||days[i]==0&&places[i]!=0)return false;
        return true;
    }
}

package cn.blockcrown.sim;

import java.util.Objects;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.LandingWords.*;
import static cn.blockcrown.sim.Relations.*;

/** The garrison can ask for time, not a national cease-fire. One delay per
 * investment. The besieger keeps its camp, siege food clock and real soldiers. */
public final class DefenceParley {
    private record Stay(int hero,int side,int until,boolean broken){}
    private Stay[] stays=new Stay[WarCouncil.PLACES];
    private int serial;
    private boolean spent;
    private String remark="";
    void start(){spent=false;remark="";serial++;}
    void reset(int site){if(site>=0&&site<stays.length)stays[site]=null;}
    private static boolean same(Campaign c,int site,Stay pact){
        var p=lord(c,pact.hero);
        return p!=null&&p.camp==site&&p.count>0&&p.faction==pact.side&&!c.compact.absent(c,p.hero)&&
            c.domain.hostile(c.sites.get(site).faction,p.faction);
    }
    void day(Campaign c){
        for(int i=0;i<stays.length;i++)if(stays[i]!=null&&!same(c,i,stays[i]))reset(i);
    }
    public int hours(Campaign c,int site){
        if(site<0||site>=stays.length)return 0;
        var pact=stays[site];
        return pact!=null&&!pact.broken&&pact.until>c.time&&same(c,site,pact)?
            (pact.until-c.time+PER_HOUR-1)/PER_HOUR:0;
    }
    boolean quiet(Campaign c,Party p){
        if(p.kind!=NOBLE||p.count<=0)return false;
        Party chief=p.camp>=0?p:SiegeColumn.partner(c,p);
        if(chief==null||chief.camp<0||hours(c,chief.camp)==0)return false;
        return stays[chief.camp].hero==chief.hero;
    }
    public String warning(Campaign c,int site){
        int t=hours(c,site);
        return t==0?"":"缓攻还剩 "+t+" 小时，主动出击会使守信 −2 点。";
    }
    public static String title(Campaign c,int site){
        return c.sites.get(site).town?"城下喊话":"村口喊话";
    }
    public String refusal(){return remark;}
    private static boolean seat(Campaign c){
        int i=c.defence();
        if(i<0||c.career.attached>=0||c.domain.siege>=0||c.domain.marshal>=0||c.mission.active())return false;
        Party p=c.parties.get(c.encounter);
        return (c.career.rank>=3||c.sites.get(i).lord==HOLDER)&&p.count>0&&!p.expedition&&
            p.hero>=0&&p.hero<LORDS.length&&!c.compact.absent(c,p.hero)&&WarCouncil.side(p.faction);
    }
    public boolean available(Campaign c){
        if(spent||!seat(c))return false;
        var old=stays[c.here];
        return old==null||!same(c,c.here,old);
    }
    private static int total(Campaign c){return c.count()+1+c.sites.get(c.here).guards();}
    private static int need(Campaign c){return (c.opposition()*3+1)/2;}
    Sheet page(Campaign c){
        if(!available(c))return null;
        int i=c.here;
        var s=c.sites.get(i);var p=c.parties.get(c.encounter);
        int hero=p.hero,t=trust(c,hero),min=c.relations.preference(c,hero,FRIEND)<0?9:6;
        var captives=c.company.parole;
        int n=captives.exchangeable(c,p.faction);
        int rescue=c.company.exchangeNeed(c);
        int need=Math.max(0,rescue-Math.max(0,c.company.prisoners-3));
        int stamp=Objects.hash(serial,c.encounter,c.time,i,p.hero,p.faction,s.faction,s.lord,t,c.career.realm,c.career.rank);
        var f=new Folio(RAMPART,stamp,s.name+"（"+title(c,i)+"）","守方 "+total(c)+" 人，攻方 "+c.opposition()+" 人",
            i,p.faction,hero+8);
        if(t<=-6)return f.line(LORDS[hero]+"：“"+ParleyText.line("阵前",hero,4)+"”")
            .line("有旧怨，对方拒绝交涉").sheet();
        f.line(LORDS[hero]+"："+WALL[hero][0]).line(BookRows.line("关系",standing(t)))
            .line(BookRows.line("交情",t+" 点")).line(BookRows.line("性格",trait(hero)))
            .line("缓攻一日，围困照旧。主动出击会使守信 −2 点。");
        f.add(1,ASK[0],"缓攻一日，同一人每 28 日限一次，与阵前叙旧共用",t<min?"交情须达 "+min+" 点":Folio.delay(c,c.relations.ties[hero].hail));
        f.add(2,n>=3&&captives.identified(p.faction)<3?Homecoming.OLD_ESCORT:ASK[1],
            "交还 3 名俘虏，缓攻一日"+(t<20?"，交情 +1 点":"")+(need>0?"。营救亲友尚需 "+need+" 名":""),n<3?"对方俘虏需 3 名，现有 "+n+" 名":"");
        f.add(3,s.town?ASK[2]:VILLAGE,"守军与本队共需 "+need(c)+" 人，"+(total(c)>=need(c)?"可缓攻一日":"兵力不足，会谈破裂"));
        f.add(4,ASK[3],"失去"+s.name+"，守军撤往本国驻地，满员者离队，体恤 +1 点",
            s.lord!=HOLDER?"只能让出自己的封地":"");
        f.add(5,ASK[4],"停止交涉，回到迎战页");
        return quoted(f,action->switch(action){
            case 1 -> Objects.hash(c.relations.ties[hero].hail,min);
            case 2 -> Objects.hash(n,need,captives.stamp(),c.company.prisoners);
            case 3 -> Objects.hash(total(c),c.opposition());
            case 4 -> Objects.hash(s.guards(),p.count,c.opposition());
            default -> 0;
        });
    }
    private static void receipt(Campaign c,Party p,int site,String title,String text,int outcome){
        receipt(c,p,site,title,text,outcome,"");
    }
    private static void receipt(Campaign c,Party p,int site,String title,String text,int outcome,String result){
        title=c.sites.get(site).name+title;
        String witness="";
        int start=Math.floorMod(c.day()+site+p.hero,3);
        for(int k=0;k<3;k++){
            int i=(start+k)%3;
            if(!ComradeLook.present(c,i))continue;
            witness=ComradeLook.name(i)+"："+Homecoming.COMPANION[outcome][i].replace("{城}",Folio.site(c,site));
            break;
        }
        String message=RanksTalk.plus(RanksTalk.plus(text,result),witness);
        if(!result.isEmpty())c.chronicle.result(c,0,title,RanksTalk.plus(text,witness),result);
        else c.chronicle.reply(c,0,title,text,witness);
        c.compact.bulletins.post(c,p.faction,site,title,message,c.career.realm,true,false);
        c.note(RanksTalk.plus(title,text.split("\n",2)[0]));
    }
    private static void letter(Campaign c,int site,int king){
        if(king<0||king>=LORDS.length||!CampaignCouncil.speaking(c,c.career.realm,king))return;
        int voice=0;while(voice<KING.length&&KING[voice]!=king)voice++;
        String message=LORDS[king]+"："+Homecoming.YIELDED[voice].replace("{城}",Folio.site(c,site));
        c.compact.bulletins.post(c,c.career.realm,site,"君主来信（"+Folio.site(c,site)+"）",message);
    }
    void choose(Campaign c,int action){
        var sheet=page(c);
        if(sheet==null)return;
        boolean ok=false;
        for(var opt:sheet.options())if((opt.packet()&31)==action&&opt.available())ok=true;
        if(!ok)return;
        int i=c.here;
        Party p=c.parties.get(c.encounter);
        int hero=p.hero;
        String name=LORDS[hero]+"：";
        spent=true;serial++;
        if(action==5)return;
        if(action==3&&total(c)<need(c)){
            remark=name+WALL[hero][2];receipt(c,p,i,"交涉未果",remark,1);return;
        }
        int before=trust(c,hero);
        if(action==2){
            if(!c.company.parole.exchange(c,p.faction,3))return;
            adjust(c,hero,1);
        }
        c.encounter=-1;c.halt();
        if(action==4){
            int side=c.career.realm;
            int king=side>=0&&side<CROWN&&(c.career.rank==5||c.career.rank==6)?c.war.nations[side].ruler:-1;
            Site s=c.sites.get(i);
            int wall=s.wall,guards=s.guards(),left=c.domain.evacuate(c,i);
            int garrison=Math.min(p.count,Math.max(1,p.count/4));
            Dispatches.of(c).defended(c,i,false,guards>0);
            c.domain.conquer(c,i,p.faction,hero,garrison,guards>0?Dispatches.Entry.YIELDED:Dispatches.Entry.VACANT);
            s.wall=wall;p.count-=garrison;
            if(p.count==0)WorldAI.defeat(c,p);
            c.withdrawFrom(i);
            c.honour.mark(c,Honour.CARE,1,s.name+"让守军撤走");
            letter(c,i,king);
            receipt(c,p,i,(s.town?"交城":"交村")+"，体恤 +1 点",name+YIELD[LIKES[hero]][0],2,"撤至"+Folio.site(c,c.here)+
                "，守军转驻 "+left+" 人"+(guards==left?"":"，离队 "+(guards-left)+" 人"));
            return;
        }
        if(action==1)c.relations.ties[hero].hail=c.day()+28;
        if(action==3)c.relations.ties[hero].known|=1<<MIGHT;
        p.readyAt=Math.max(p.readyAt,c.time)+PER_DAY;
        stays[i]=new Stay(hero,p.faction,c.time+PER_DAY,false);
        String words=name+(action==2?Homecoming.RELEASE[LIKES[hero]]+"\n"+Homecoming.PRISONER:WALL[hero][1]);
        receipt(c,p,i,"缓攻一日"+(action==2?"，释俘 3 人"+(trust(c,hero)>before?"，交情 +1 点":""):""),words,0);
    }
    /** Explicit sortie at the same camp only. Enemy movement or an allied
     * relief army fighting on its own does not break the player's word. */
    void broke(Campaign c,Party p){
        int site=p.camp;
        if(c.defence()!=site||site<0||!quiet(c,p)||c.career.attached>=0)return;
        var pact=stays[site];
        stays[site]=new Stay(pact.hero,pact.side,pact.until,true);
        p.readyAt=Math.max(c.time+PER_HOUR,p.readyAt-PER_DAY);
        c.relations.fail(c,2,c.sites.get(site).name+"缓攻期间主动出击");
        spent=true;remark=LORDS[p.hero]+"："+YIELD[LIKES[p.hero]][1];
        receipt(c,p,site,"背弃缓攻之约，守信 −2 点",remark,3);
    }
    boolean valid(Campaign c){
        if(stays==null||stays.length!=WarCouncil.PLACES||serial<0||remark==null||remark.length()>150||
            !spent&&!remark.isEmpty())return false;
        for(Stay pact:stays)if(pact!=null&&(pact.hero<0||pact.hero>=LORDS.length||!WarCouncil.side(pact.side)||
            pact.until<PER_DAY||pact.until>c.time+PER_DAY))return false;
        return true;
    }
}

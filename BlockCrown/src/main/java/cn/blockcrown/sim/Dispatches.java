package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.*;

/** Letters travel after the fact. Street memories are about the place,
 * not the person who happens to be talking, and expire after seven days. */
final class Dispatches {
    enum Entry { ASSAULT, STARVED, TERMS, VACANT, YIELDED }
    private int[] clashed=new int[PAIRS],changed=new int[PLACES],held=new int[PLACES],lost=new int[PLACES];
    private int change,field,stand;
    private static final String[] RETURNING=LandingWords.RETURNING;

    static Dispatches of(Campaign c){return c.compact.bulletins.dispatches;}
    private static int index(int a,int b){return Math.max(a,b)*(Math.max(a,b)-1)/2+Math.min(a,b);}
    private static boolean present(Campaign c,int first,int second,double x,double y){
        int home=c.career.realm;
        return home>=0&&(home==first||home==second)||Math.hypot(c.x-x,c.y-y)<=8;
    }
    static boolean seen(Campaign c,int first,int second,int id){
        if(!site(id))return false;
        Site s=c.sites.get(id);
        return present(c,first,second,s.x,s.y)||s.lord==HOLDER||c.domain.siege==id;
    }
    private static void send(Campaign c,int a,int b,int id,int type,String winner,String loser,boolean seen){
        String[] v=type>=14?new String[]{"{城}易主",Homecoming.GRANT[type-14]}:type>=11?new String[]{type==11?"{城}开门":"{城}易主",CampaignVoices.SURRENDER[type-11]}:
            CampaignVoices.REPORTS[type];
        String city=Folio.site(c,id);
        String title=v[0].replace("{城}",city);
        String body=v[1].replace("{城}",city).replace("{甲}",c.country(a)).replace("{乙}",c.country(b))
            .replace("{胜将}",winner).replace("{败将}",loser);
        c.compact.bulletins.post(c,a,id,title,body,b,seen,true);
    }
    void battle(Campaign c,Party winner,Party loser,int defeated){
        int a=winner.faction,b=loser.faction;
        if(!pair(a,b)||defeated<8||winner.kind!=NOBLE||loser.kind!=NOBLE||
            winner.hero<0||loser.hero<0)return;
        int k=index(a,b);
        if(clashed[k]>0&&c.day()-clashed[k]<7)return;
        clashed[k]=c.day();
        send(c,a,b,-1,9+(field++&1),LORDS[winner.hero],LORDS[loser.hero],present(c,a,b,winner.x,winner.y));
    }
    static boolean seen(Campaign c,Party p,Party q){
        return present(c,p.faction,q.faction,p.x,p.y);
    }
    void taken(Campaign c,int id,int before,int after,Entry cause,boolean player){
        if(before==after||!site(id))return;
        changed[id]=c.day();held[id]=0;
        Site s=c.sites.get(id);
        boolean restored=c.compact.congress.legal(id)==after;
        if(player||after==c.career.realm){
            if(lost[id]==1||lost[id]==2)lost[id]+=2;
        }else if(lost[id]>2)lost[id]=0;
        int type=restored?5:switch(cause){
            case YIELDED->s.town?14:15;
            case VACANT->13;
            case TERMS->s.town?11:12;
            case STARVED->s.town?2:12;
            case ASSAULT->s.town?change++&1:3+(change++&1);
        };
        send(c,after,before,id,type,"","",player||seen(c,after,before,id));
    }
    void repulsed(Campaign c,int id,int enemy){
        if(!site(id))return;
        Site s=c.sites.get(id);
        boolean visible=seen(c,s.faction,enemy,id);
        if(!s.town){
            c.compact.bulletins.post(c,s.faction,id,s.name+"守住了",CampaignVoices.PICKET.replace("{城}",s.name).replace("{乙}",c.country(enemy)),enemy,visible,true);
            return;
        }
        send(c,s.faction,enemy,id,6+(stand++&1),"","",visible);
    }
    void withdraw(Campaign c,int id,int attacker){
        if(!site(id))return;
        int defender=c.sites.get(id).faction;
        send(c,attacker,defender,id,8,"","",seen(c,attacker,defender,id));
    }
    boolean stood(int site){return lost[site]==1;}
    void defended(Campaign c,int id,boolean won,boolean yielded){
        if(!site(id))return;
        if(won){held[id]=c.day();lost[id]=0;}
        else{held[id]=0;lost[id]=yielded?2:1;}
    }
    String street(Campaign c,int id,int worker){
        if(!site(id))return "";
        Site s=c.sites.get(id);
        boolean newFlag=changed[id]>0&&c.day()-changed[id]<7;
        if(newFlag&&lost[id]>=3)return RETURNING[lost[id]];
        if(held[id]>0&&c.day()-held[id]<7)return RETURNING[s.town?Math.floorMod(worker+id,2):2];
        int voice=Math.floorMod(id+worker+c.day(),3);
        if(newFlag)return voice==1&&c.relations.gates.promised(c,id)?CampaignVoices.KEPT:CampaignVoices.STREET[voice];
        if(!side(s.faction))return "";
        Nation n=c.war.nations[s.faction];
        return n.general!=-1&&site(n.target)&&n.muster>c.day()&&c.domain.hostile(s.faction,c.sites.get(n.target).faction)?
            CampaignVoices.STREET[3+voice].replace("{城}",Folio.site(c,n.target)):"";
    }
    private static boolean range(int[] a,int size,int high){
        if(a==null||a.length!=size)return false;
        for(int x:a)if(x<0||x>high)return false;
        return true;
    }
    boolean valid(Campaign c){
        return range(clashed,PAIRS,c.day())&&range(changed,PLACES,c.day())&&range(held,PLACES,c.day())&&
            range(lost,PLACES,4)&&field>=0&&stand>=0&&change>=0;
    }
}

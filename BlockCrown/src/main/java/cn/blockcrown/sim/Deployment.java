package cn.blockcrown.sim;

import java.util.Objects;

/** A temporary field deployment lives on the Battle object only. The server
 * derives its own ground, command roster and restrictions for every order.
 * No plan, ticket, temporary formation or reserve is written to the save. */
public final class Deployment {
    private Deployment(){}
    public static final String STALE="战场或军籍已变，请重新布置";
    public static final String TOO_FAR="你离战场太远，这一仗还没分胜负。遭遇保留，可以重新进入。";
    public static boolean warning(String note){
        return STALE.equals(note)||TOO_FAR.equals(note);
    }
    private static final int SPLIT=1<<9, MASK=(SPLIT<<1)-1;
    public record Brief(FieldPlan field,int enemyFoot,int enemyArchers,int enemyHorse,int stamp){}
    public record Order(FieldPlan field,int foot,int bow,int horse,boolean rear){}
    public static boolean available(Campaign c){
        if(c==null||c.encounter<0||c.encounter>=c.parties.size()||c.count()<1||
            c.mission.active()||c.mission.convalescent(c)||c.naval.sailing()||c.domain.underArms())return false;
        var enemy=c.parties.get(c.encounter);
        return enemy.count>0&&enemy.kind!=Dominion.GATE&&c.defence()<0&&Raid.mode(c)==Raid.FIELD;
    }
    /** Both the deployment sheet and an ordinary direct attack use this
     * exact orientation and the same division of enemy foot, archers and horse. */
    public static FieldPlan ground(Terrain.Atlas map,int x,int z,Campaign.Party enemy){
        int site=Realm.near(x,z);
        if(site>=0){
            var settlement=Realm.PLACES[site];
            return new FieldPlan(settlement.bx(),settlement.bz()-(settlement.town()?72:45),0,-1,8,false);
        }
        return FieldPlan.choose(map,x,z,Terrain.blockX(enemy.x),Terrain.blockZ(enemy.y));
    }
    public static FieldPlan ground(Campaign c,Terrain.Atlas map,int x,int z,Campaign.Party enemy){
        int id=Realm.near(x,z);
        if(id>=0&&Blockade.field(c,id)){
            var town=Realm.PLACES[id];
            int gate=town.bz()-Realm.WALL;
            for(int d=Blockade.depth(c,8);d>12;d--){
                if(!map.column(town.bx(),gate-d).flooded())
                    return new FieldPlan(town.bx(),gate-d,0,-1,8,false);
            }
        }
        return ground(map,x,z,enemy);
    }
    public static int enemyRole(Campaign.Party enemy,int i){
        if(enemy.kind==Dominion.SORTIE&&enemy.hardened)return RoadDuty.role(i);
        return enemyRole(enemy.kind,enemy.expedition,i);
    }
    static int enemyRole(int kind,boolean expedition,int i){
        return kind==Dominion.NOBLE?(i%6==0?3:i%3==1?2:1):
            expedition&&i%4==0?3:i%4==3?2:kind==2?1:0;
    }
    /** A second lord has his own muster and is always the first rider of
     * his troop, regardless of how many soldiers the first lord brought. */
    public static int enemyRole(Campaign.Party enemy,Campaign.Party wing,int file){
        return wing!=null&&file>=enemy.count?enemyRole(wing,file-enemy.count):enemyRole(enemy,file);
    }
    public static Brief preview(Campaign c){
        if(!available(c))return null;
        var enemy=c.parties.get(c.encounter);
        int x=Terrain.blockX(c.x),z=Terrain.blockZ(c.y);
        var field=ground(c,Terrain.atlas(c.seed),x,z,enemy);
        var wing=c.enemyWing();
        var ally=c.career.reinforcement(c);
        int total=enemy.count+SiegeColumn.size(wing),archers=0,horses=0;
        for(int i=0;i<total;i++){
            int role=enemyRole(enemy,wing,i);
            if(role==2)archers++;else if(role==3)horses++;
        }
        int stamp=Objects.hash(c.seed,c.time,c.battles,c.encounter,x,z,enemy.kind,enemy.hero,enemy.expedition,
            enemy.faction,enemy.count,enemy.name,Terrain.blockX(enemy.x),Terrain.blockZ(enemy.y),field,
            c.career.attached,c.career.support(c),c.troops[0],c.troops[1],c.troops[2],c.troops[3]);
        if(wing!=null)stamp=Objects.hash(stamp,wing.hero,wing.count,wing.name);
        if(ally!=null)stamp=Objects.hash(stamp,ally.hero,Math.min(8,ally.count));
        for(int group=Lineup.FOOT;group<=Lineup.HORSE;group++)
            stamp=Objects.hash(stamp,c.lineup.leader(group),c.lineup.order(group));
        for(var m:c.roster.people(c))if(m.status==Roster.READY)
            stamp=Objects.hash(stamp,m.id,m.role,m.revision(),m.fights,m.kills,m.study(),m.issued(c));
        return new Brief(field,total-archers-horses,archers,horses,stamp);
    }
    public static boolean split(Campaign c){return c.troops[0]>0&&c.troops[1]>0;}
    public static int toggleRear(int packed){return packed^SPLIT;}
    public record Post(double lane,double along){}
    /** Centre even the last partial file behind the bowmen. Keep the normal
     * file number for later signals, rather than reusing another man's lane. */
    public static Post fallback(FieldPlan field,int index,int company,int militia){
        int front=company-militia,offset=index-front,files=Math.max(1,field.files());
        int width=Math.min(files,militia-offset/files*files);
        double lane=(offset%files-(width-1)*.5)*(field.choke()?1.65:1.99);
        return new Post(lane,-7.25-(double)((front-1)/files+offset/files)*2.29);
    }
    public static int pack(int foot,int bow,int horse,boolean rear){
        if(!Lineup.allows(Lineup.FOOT,foot)||!Lineup.allows(Lineup.BOW,bow)||!Lineup.allows(Lineup.HORSE,horse))return -1;
        return foot|(bow<<3)|(horse<<6)|(rear?SPLIT:0);
    }
    public static int order(int packed,int group){return (packed>>>(3*(group-1)))&7;}
    public static boolean rear(int packed){return (packed&SPLIT)!=0;}
    public static int defaults(Campaign c,Brief brief){
        int value=0;
        for(int group=Lineup.FOOT;group<=Lineup.HORSE;group++){
            if(Lineup.count(c,group)==0)continue;
            int n=c.lineup.order(group);
            if(brief.field.choke()&&n==Lineup.WHEEL)n=Lineup.HOLD;
            value|=n<<(3*(group-1));
        }
        return value;
    }
    public static boolean permits(Campaign c,Brief brief,int group,int n){
        return brief!=null&&Lineup.allows(group,n)&&!(brief.field.choke()&&n==Lineup.WHEEL)&&
            (n==Lineup.CHARGE||Lineup.count(c,group)>0);
    }
    public static int ticket(Campaign c,Brief brief,int packed){
        if(brief==null||(packed&~MASK)!=0||rear(packed)&&!split(c))return -1;
        for(int g=Lineup.FOOT;g<=Lineup.HORSE;g++)if(!permits(c,brief,g,order(packed,g)))return -1;
        return Objects.hash(brief.stamp,packed)&Integer.MAX_VALUE;
    }
    public static Order authorize(Campaign c,int packed,int ticket){
        if(ticket<0||(packed&~MASK)!=0)return null;
        Brief view=preview(c);
        if(view==null||ticket(c,view,packed)!=ticket)return null;
        return new Order(view.field,order(packed,Lineup.FOOT),order(packed,Lineup.BOW),
            order(packed,Lineup.HORSE),rear(packed));
    }
}

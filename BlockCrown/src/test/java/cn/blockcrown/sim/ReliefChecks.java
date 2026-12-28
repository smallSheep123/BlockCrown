package cn.blockcrown.sim;

import java.util.ArrayList;

import static cn.blockcrown.sim.Dominion.*;

/** Order of battle vs. the post-battle ledgers. Real IDs and per-arm watch
 * totals are distinct. A retreating column is not a casualty. */
public final class ReliefChecks {
    private static int checks;
    private static void check(boolean value,String name){
        checks++;
        if(!value)throw new AssertionError(name);
    }
    private static Campaign arrive(int realm){
        var c=Campaign.create(143748);
        var site=Realm.PLACES[1];
        c.setFoot(site.bx(),site.bz(),true);
        c.gold=820;c.renown=65;c.troops=new int[]{7,5,0,0};
        c.career.realm=realm;c.career.rank=realm<0?0:6;
        c.roster.people(c);
        return c;
    }
    private static int guards(Campaign c,int side){
        int total=0;
        for(var s:c.sites)if(s.faction==side)total+=s.guards();
        return total;
    }
    private static void breach(int realm,int down,boolean crest,boolean legacy){
        var c=arrive(realm);
        var gate=c.sites.get(1);
        gate.watch=new int[]{8,4,0,0};
        var nation=c.war.nations[0];
        int before=nation.loss,standing=guards(c,0);
        c.command("invest",0,0);c.command("storm",0,0);
        check(c.encounter>=0&&c.parties.get(c.encounter).kind==GATE,"entry "+c.message);
        var lost=new int[]{Math.min(8,down),Math.max(0,down-8),0,0};
        c.finishBattle(crest,new int[4],0,0,legacy?null:new Campaign.WallReport(lost,11,0,true,crest),null,false);
        int charged=nation.loss-before;
        check(standing-guards(c,0)==down,"remaining watch failed to relocate "+down+" "+guards(c,0)+"/"+standing);
        check(charged==down,"survivors counted twice realm="+realm+" lost="+down+" charged="+charged);
        int taken=crest?down/4:0;
        check(c.company.prisoners==taken,"captives from untouched posts");
        check((gate.faction!=0)==crest&&c.encounter==-1,"transfer");
        check(c.roster.valid(c)&&c.fieldRecord.valid(),"watch ledger");
    }
    private static Campaign defend(boolean wingPresent){
        var c=arrive(0);
        var gate=c.sites.get(1);
        gate.lord=HOLDER;gate.watch=new int[]{0,1,0,0};
        c.command("garrison",1,1);c.command("garrison",1,1);
        check(gate.watch[1]==3&&c.troops[1]==3,"post two veterans");
        var ally=lord(c,0);ally.x=c.x;ally.y=c.y;ally.count=7;
        c.career.attached=c.parties.indexOf(ally);
        var lead=lord(c,4);lead.x=c.x;lead.y=c.y;lead.count=6;lead.camp=1;
        var wing=lord(c,5);wing.x=c.x;wing.y=c.y;wing.count=5;
        wing.path.clear();wing.destination=1;wing.intent=Strategy.STORM;
        if(!wingPresent)wing.x+=2;
        var n=c.war.nations[2];n.policy=WarCouncil.SIEGE;n.general=4;n.wing=5;n.target=1;
        c.command("relieve",1,0);
        check(c.defence()==1&&c.career.support(c)==7&&c.opposition()==(wingPresent?11:6),"relief "+c.message);
        return c;
    }
    private static void noBerths(){
        var c=defend(true);
        var surviving=c.roster.station(c,1).get(0);
        for(var seat:c.sites)if(seat.faction==0&&seat!=c.sites.get(1))
            seat.watch=new int[]{c.guardLimit(seat),0,0,0};
        int before=c.war.nations[0].loss;
        c.finishBattle(false,new int[4],0,0,new Campaign.WallReport(new int[4],22,0,true,true,0,0),null,true);
        check(c.sites.get(1).faction==2&&surviving.status==Roster.LEFT,"no billet is a departure");
        check(c.war.nations[0].loss==before&&surviving.uniformSide()==0,"a dispersed guard is not a casualty");
        check(c.roster.valid(c),"returned from unavailable refuge");
    }
    private static void relief(boolean wing,boolean occupied,boolean withdrew,int frontLost,int wingLost){
        var c=defend(wing);
        var home=c.war.nations[0];var enemy=c.war.nations[2];
        int first=home.loss,second=enemy.loss,watch=guards(c,0);
        var posted=c.roster.station(c,1);
        var gone=posted.get(0);var keep=posted.get(1);
        var participants=new ArrayList<>(c.roster.people(c));
        participants.addAll(posted);
        int[] ids=participants.stream().mapToInt(m->m.id).toArray();
        int[] fallen=participants.stream().filter(m->m.role==1&&m!=keep).mapToInt(m->m.id).toArray();
        check(fallen.length==4,"wrong fallen identities");
        c.roster.field(ids,fallen,new int[ids.length]);
        boolean transfer=occupied&&(frontLost+wingLost<(wing?11:6));
        c.finishBattle(false,new int[]{0,3,0,0},0,2,
            new Campaign.WallReport(new int[]{0,1,0,0},9,frontLost+wingLost,occupied,occupied,0,wingLost),
            null,withdrew);
        check(c.count()==7&&c.company.injured()==1&&c.fieldRecord.dead()==2&&c.fieldRecord.wounded()==1,"own losses");
        check(lord(c,0).count==5&&home.loss-first==6,"ally not a member of the watch");
        check(enemy.loss-second==frontLost+wingLost,"enemy force debited once");
        check(watch-guards(c,0)==1,"retreating guards lost");
        check(gone.status==Roster.DEAD&&gone.fights==1&&gone.uniformSide()==0,"actual watch casualty");
        check(keep.status==Roster.POSTED&&keep.fights==(withdrew?0:1)&&(keep.post!=1)==transfer,"live watch identity");
        check((c.sites.get(1).faction!=0)==transfer,"control after withdrawal");
        int staying=transfer?c.sites.get(1).guards():0;
        int a=lord(c,4).count,b=lord(c,5).count;
        check(a+b+staying==11-frontLost-wingLost,"double bill to invaders");
        check(b==5-wingLost-(transfer&&frontLost==6?staying:0),"wrong army pays wing loss");
        check(c.roster.valid(c)&&c.fieldRecord.valid(),"invalid report");
    }
    public static void main(String[] args){
        noBerths();
        for(boolean withdrew:new boolean[]{true,false}){
            relief(true,false,withdrew,2,3);
            relief(true,true,withdrew,2,3);
            relief(true,true,withdrew,6,2);
            relief(true,true,withdrew,6,5);
            relief(false,false,withdrew,3,0);
        }
        for(int realm:new int[]{2,FREE}){
            for(int down:new int[]{0,1,4,9,12})breach(realm,down,true,false);
            breach(realm,12,true,true);
            breach(realm,3,false,false);
        }
        System.out.println("RELIEF_OK checks="+checks+" reserves=true relocated=true wings=true prisoners=true");
    }
}

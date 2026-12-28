package cn.blockcrown.sim;

import cn.blockcrown.sim.Campaign.Party;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.*;

/** Landless armies use real roads and real survivors. Opening an opportunity
 * does not guarantee a victory or grant an extra garrison. */
public final class ExileMarchChecks {
    private static int assertions;
    private static void check(boolean ok,String label){
        if(!ok)throw new AssertionError(label);
        assertions++;
    }
    private static Party chief(Campaign c,int hero){return lord(c,hero);}
    private static int target(Campaign c,boolean town){
        for(int i=0;i<c.sites.size();i++)if(c.compact.congress.legal(i)==0&&c.sites.get(i).town==town)return i;
        throw new AssertionError("no homeland");
    }
    private static Campaign setup(boolean city,int first,int second){
        Campaign c=Campaign.create(143748L);
        int goal=target(c,city);
        // The rest of the homeland belongs to a neutral neighbour. Only
        // the one occupied post may ever be attacked on this front.
        for(int i=0;i<c.sites.size();i++)if(c.sites.get(i).faction==0)
            c.war.cede(c,i,i==goal?2:3);
        c.sites.get(goal).watch[0]=city?10:4;
        for(Party p:c.parties){
            if(p.kind==NOBLE&&p.faction==0){
                p.count=p.hero==0?first:second;
                p.camp=p.destination=-1;p.intent=Strategy.REST;p.path.clear();
                p.readyAt=p.inactiveUntil=p.rethink=0;
            }else if(p.kind==1||p.kind==NOBLE||p.kind==2){
                p.count=0;p.inactiveUntil=p.readyAt=c.time+130*PER_DAY;p.path.clear();
            }
        }
        c.safeUntil=c.time+130*PER_DAY;
        check(c.domain.lands(c,0)==0&&c.war.nations[0].exile==c.day()+112&&
            c.domain.hostile(0,2)&&c.war.loyalty(goal)>=30,"exile fixture");
        return c;
    }
    private static void recapture(boolean city,boolean gather){
        int first=gather?7:22,second=gather?7:18;
        Campaign c=setup(city,first,second);
        int goal=target(c,city),initial=first+second;
        var site=c.sites.get(goal);
        var n=c.war.nations[0];
        int food=n.food,last=0,clock=site.protectedUntil,earliest=0;
        Party a=chief(c,0),b=chief(c,1);
        boolean moving=false,merged=false,joined=false,camp=false,ordered=false;
        int until=c.time+25*PER_DAY;
        while(c.time<until&&site.faction!=0){
            double ax=a.x,ay=a.y,bx=b.x,by=b.y;
            c.advanceOnFoot();
            check(c.encounter<0,"unexpected battle");
            double da=Math.hypot(ax-a.x,ay-a.y),db=Math.hypot(bx-b.x,by-b.y);
            check(da<2&&db<2,"an officer teleported");
            if(gather&&!merged&&a.count>first){
                check(WorldAI.meets(a,b,1.41)&&a.count==Strategy.mind(a.hero).reserve()&&
                    b.count==initial-a.count&&b.count>0,"transfer before contact or erased donor");
                merged=true;
            }
            if(n.target>=0){
                if(!ordered)earliest=c.day()+7;
                check(n.target==goal&&n.muster>=earliest&&n.general>=0,"unlawful destination or no muster");
                ordered=true;
            }
            for(Party p:new Party[]{a,b}){
                if(p.intent==Strategy.STORM){
                    check(c.time>=clock&&c.day()>=earliest,"ignored protected days or departed early");
                    if(!p.path.isEmpty())moving=true;
                }
                if(p.camp>=0){
                    camp=true;
                    check(p.camp==goal&&p.x==site.x&&p.y==site.y,"remote siege");
                    if(SiegeColumn.arrived(c,p)!=null)joined=true;
                }
            }
            if(site.faction!=0){
                check(c.domain.lands(c,0)==0&&a.count+b.count==initial,"remote transfer or extra field army");
                last=c.time;
            }
        }
        check(site.faction==0&&c.domain.lands(c,0)==1&&n.exile==0,"no restoration, d="+c.day()+" site="+goal);
        check(ordered&&moving&&camp&&c.time==last+1,"missed real approach");
        check(!gather||merged,"two broken columns did not meet");
        check(!city||joined,"wing never arrived");
        check(n.food<food&&site.guards()>0&&a.count+b.count+site.guards()+n.loss==initial,
            "invented food, troops or garrison: "+a.count+"/"+b.count+"/"+site.guards()+"/"+n.loss);
        check(c.war.valid(c),"invalid restored council");
    }
    private static void orders(){
        for(int reason=0;reason<8;reason++){
            Campaign c=setup(false,20,19);int id=target(c,false);
            var n=c.war.nations[0];
            switch(reason){
                case 0->c.war.pause(c,0,2,28);
                case 1->n.food=9;
                case 2->n.exile=c.day()+7;
                case 3->n.restUntil=c.day()+7;
                case 4->c.war.peace(c,0,2,28);
                case 5->c.sites.get(id).protectedUntil=c.time+14*PER_DAY;
                case 6->{c.compact.detain(c,0,2,30);c.compact.detain(c,1,2,30);}
                case 7->c.compact.congress.pact=true;
            }
            WarPlans.decide(c,0);
            check(n.general==-1&&n.target==-1&&n.wing==-1,"forbidden launch "+reason);
        }
        Campaign c=setup(false,20,19);int id=target(c,false);var n=c.war.nations[0];
        WarPlans.decide(c,0);
        Party owner=chief(c,n.general),other=chief(c,1-n.general);
        owner.intent=other.intent=Strategy.STORM;
        check(WarRoutes.march(c,owner,id).isEmpty(),"no premature home road");
        c.time=(n.muster-1)*PER_DAY;
        check(!WarRoutes.march(c,owner,id).isEmpty()&&WarRoutes.march(c,other,id).isEmpty(),
            "authorization did not select exactly the appointed leader");
        c.war.pause(c,0,2,28);
        check(WarRoutes.march(c,owner,id).isEmpty(),"ceasefire left an attack route");
        c=setup(false,20,19);id=target(c,false);n=c.war.nations[0];
        c.war.allegiance(id,-100);
        WarEconomy.settle(c,0,false);
        check(n.exile==0&&c.sites.get(id).faction==0,"spontaneous return was lost");
    }
    private static Party patrol(Campaign c){
        for(var p:c.parties)if(p.kind==2&&p.faction==0&&!c.compact.estates.deputy(c,p))return p;
        throw new AssertionError("missing patrol");
    }
    private static void custody(){
        Campaign c=setup(false,7,7);
        Party a=chief(c,0),b=chief(c,1);
        c.compact.detain(c,0,2,3);
        for(int i=0;i<PER_DAY*2;i++)c.advanceOnFoot();
        check(c.compact.absent(c,0)&&a.count==0&&b.count==7&&c.war.armed(c,0)==7,"borrowed prisoners");
        for(int i=0;i<PER_DAY*2;i++)c.advanceOnFoot();
        check(!c.compact.absent(c,0)&&c.war.armed(c,0)==14&&a.count+b.count==14,"released twice");
        c=setup(false,7,0);a=chief(c,0);
        var donor=patrol(c);donor.count=8;donor.intent=Strategy.PATROL;donor.rethink=donor.readyAt=donor.inactiveUntil=0;
        donor.x=a.x;donor.y=a.y;
        c.career.attached=c.parties.indexOf(a);
        check(!Strategy.remnants(c,donor)&&donor.count==8,"took over player retinue");
        c.career.detach();donor.rethink=0;
        check(Strategy.remnants(c,donor)&&donor.count==3&&a.count==12&&c.war.armed(c,0)==15,"patrol transfer");
        check(!Strategy.remnants(c,donor)&&donor.count==3,"patrol duplicated");
        c=setup(false,7,1);c.spendHours(6*24);
        check(c.war.armed(c,0)==8&&c.war.nations[0].general==-1,"created levies without a post");
    }
    private static void attached(){
        Campaign c=setup(false,22,0);int id=target(c,false);
        c.career.realm=0;c.career.rank=2;c.gear.color=0;
        var captain=chief(c,0);int slot=c.parties.indexOf(captain);
        c.x=captain.x;c.y=captain.y;c.here=c.nearestSite();
        c.command("enrol",slot,0);
        check(c.career.attached==slot,"exiled column could not be followed");
        int initial=c.count(),steps=0;
        c.speed=5;
        while(c.encounter<0&&c.day()<20&&steps++<20*PER_DAY){
            c.paused=false;c.tick();
            check(c.x==captain.x&&c.y==captain.y,"player left the marching column");
        }
        check(c.encounter>=0&&c.parties.get(c.encounter).kind==GATE&&c.here==id&&
            c.domain.siege==id&&c.domain.marshal==slot,"no personal assault");
        c.command("auto",0,0);
        check(c.encounter<0&&c.sites.get(id).faction==0&&c.war.nations[0].exile==0&&
            c.count()<=initial&&captain.count+c.sites.get(id).guards()<=22,"attached conquest bypassed troops");
    }
    private static void interruption(){
        Campaign c=setup(true,22,18);int id=target(c,true);
        var n=c.war.nations[0];
        n.exile=c.day()+8;
        boolean started=false;
        for(int days=0;days<15*PER_DAY;days++){
            c.advanceOnFoot();
            if(c.domain.besieger(c,id)>=0)started=true;
            if(c.day()>=n.exile)check(c.domain.besieger(c,id)<0&&c.domain.lands(c,0)==0,"posthumous return");
        }
        check(started,"no siege interrupted");
        c=setup(false,7,7);
        var captain=chief(c,0);var helper=chief(c,1);
        c.advanceOnFoot();
        check(helper.intent==Strategy.MUSTER&&helper.destination<0&&!helper.path.isEmpty(),"no assembled stragglers");
        c.compact.detain(c,captain.hero,2,10);
        for(int k=0;k<6*PER_DAY;k++)c.advanceOnFoot();
        check(captain.count==0&&helper.count==7&&c.war.armed(c,0)==7,"marched to a captive");
        c=setup(false,22,18);id=target(c,false);
        n=c.war.nations[0];c.advanceOnFoot();
        int first=n.general;n.food=0;
        for(int k=0;k<10*PER_DAY;k++)c.advanceOnFoot();
        check(first>=0&&n.general==-1&&c.domain.lands(c,0)==0,"launched while hungry");
    }
    public static void main(String[] args){
        orders();custody();recapture(false,true);recapture(true,false);attached();interruption();
        System.out.println("EXILE_MARCH_OK "+assertions);
    }
}

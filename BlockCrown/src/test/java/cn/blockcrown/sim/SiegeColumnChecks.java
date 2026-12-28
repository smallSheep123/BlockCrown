package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.*;

/** Real camps, not the off-map strength estimate used by the weekly council. */
public final class SiegeColumnChecks{
    private static int checks,loads;
    private static final int PORT=25,SOUTH=5,NORTH=4,ADMIRAL=10,WING=11;
    private static void check(boolean ok,String problem){
        checks++;
        if(!ok)throw new AssertionError(problem);
    }
    private static Campaign ready(){
        Campaign c=Campaign.create(143748L);
        c.time=14*PER_DAY+60;
        var n=c.war.nations[SOUTH];var town=c.sites.get(PORT);
        check(town.town&&town.faction==NORTH&&c.domain.hostile(SOUTH,NORTH),"coastal geography");
        n.policy=SIEGE;n.muster=c.day();n.target=PORT;n.general=ADMIRAL;n.wing=WING;n.food=82;
        for(int id:new int[]{ADMIRAL,WING}){
            Party p=lord(c,id);
            check(p!=null&&p.faction==SOUTH&&!c.compact.absent(c,id),"available column "+id);
            p.count=id==ADMIRAL?23:19;p.readyAt=c.time;p.inactiveUntil=0;p.intent=Strategy.STORM;
            p.path.clear();p.camp=-1;p.destination=PORT;p.x=town.x;p.y=town.y;
        }
        return c;
    }
    private static Campaign join(boolean reverse,boolean serve){
        Campaign c=ready();
        var a=lord(c,reverse?WING:ADMIRAL);var b=lord(c,reverse?ADMIRAL:WING);
        var n=c.war.nations[SOUTH];var town=c.sites.get(PORT);
        if(serve){
            c.career.realm=SOUTH;c.career.rank=1;c.career.attached=c.parties.indexOf(b);
            c.gear.color=SOUTH;
        }
        b.x-=3;
        int started=c.domain.sieges;
        c.domain.commander(c,a);
        check(a.camp==PORT&&n.general==a.hero&&n.wing==b.hero,"first actual arrival "+a.hero);
        check(SiegeColumn.arrived(c,a)==null&&!SiegeColumn.detail(c,n).contains("已会师"),"remote troops");
        check(WarPlans.order(c,b)==PORT&&b.intent==Strategy.STORM,"follow order despite occupied camp");
        int due=a.readyAt;
        b.x=town.x;b.destination=PORT;c.time+=3;
        c.domain.commander(c,b);
        Party lead=serve?b:a,help=serve?a:b;
        check(lead.camp==PORT&&help.camp<0&&lead.readyAt==due,"camp timer changed");
        check(n.general==lead.hero&&n.wing==help.hero&&c.domain.sieges==started+1,"duplicate commander");
        check(SiegeColumn.arrived(c,lead)==help&&SiegeColumn.partner(c,help)==lead,"camp membership");
        check(Strategy.plan(c,help).contains("会师")&&SiegeColumn.detail(c,n).contains("已会师"),"visible orders");
        c.time+=PER_HOUR;
        c.domain.commander(c,help);
        check(c.domain.sieges==started+1&&lead.readyAt==due,"repeated blockade");
        check(c.war.valid(c),"council validation");return c;
    }
    private static Campaign reload(Campaign c)throws Exception{
        try{
            var cl=Class.forName("com.google.gson.Gson");var gson=cl.getConstructor().newInstance();
            String json=(String)cl.getMethod("toJson",Object.class).invoke(gson,c);
            Campaign copy=(Campaign)cl.getMethod("fromJson",String.class,Class.class).invoke(gson,json,Campaign.class);
            check(copy.war.valid(copy),"read council");loads++;return copy;
        }catch(ClassNotFoundException absent){return c;}
    }
    private static void orders()throws Exception{
        var c=reload(join(false,false));var n=c.war.nations[SOUTH];
        Party a=lord(c,ADMIRAL),b=lord(c,WING);int deadline=a.readyAt;
        check(SiegeColumn.arrived(c,a)==b,"load lost reinforcement");
        b.x++;check(SiegeColumn.arrived(c,a)==null,"neighbouring tile credited");b.x--;
        b.intent=Strategy.RELIEF;check(SiegeColumn.arrived(c,a)==null,"relief still credited");b.intent=Strategy.STORM;
        WorldAI.defeat(c,a);
        check(b.camp==PORT&&b.readyAt==deadline&&n.general==WING&&n.wing<0,"successor reset siege");
        check(c.domain.sieges==1&&c.domain.besieger(c,PORT)==c.parties.indexOf(b),"duplicate succession");
        c=join(true,false);n=c.war.nations[SOUTH];a=lord(c,WING);b=lord(c,ADMIRAL);
        check(c.war.peace(c,NORTH,SOUTH,14)&&a.camp<0&&b.camp<0&&b.destination!=PORT&&a.destination!=PORT&&b.intent==Strategy.RECOVER&&n.wing<0&&n.target<0,"truce left a camp");
        c=ready();a=lord(c,ADMIRAL);b=lord(c,WING);n=c.war.nations[SOUTH];
        b.x+=15;c.domain.commander(c,a);WorldAI.defeat(c,a);
        check(b.camp<0&&b.intent==Strategy.REST&&b.destination<0&&n.wing<0&&n.target<0,"distant wing appeared instantly");
        b.x=c.sites.get(PORT).x;b.destination=PORT;b.readyAt=0;b.intent=Strategy.STORM;
        c.domain.commander(c,b);check(b.camp<0&&c.domain.sieges==1,"old order restarted siege");
        c=ready();a=lord(c,ADMIRAL);b=lord(c,WING);n=c.war.nations[SOUTH];
        n.food=9;n.wing=-1;SiegeColumn.assemble(c,SOUTH,a,n);
        check(n.wing<0&&WarPlans.order(c,b)<0,"hungry army ordered a second assault");
        n.food=65;b.intent=Strategy.ORDER;SiegeColumn.assemble(c,SOUTH,a,n);
        check(n.wing<0,"stole a direct order");
        b.intent=Strategy.STORM;
        for(int i=0;i<c.sites.size();i++){
            var s=c.sites.get(i);if(i!=PORT&&s.faction==NORTH&&s.town)s.faction=0;
        }
        check(WarPlans.lastTown(c,PORT)&&!Double.isFinite(SiegeColumn.priority(c,SOUTH,PORT,-1,66,-1L)),"last town invaded early");
    }
    private static void battle()throws Exception{
        Campaign c=reload(join(true,true));
        Party a=lord(c,ADMIRAL),b=lord(c,WING);
        c.time=a.readyAt;c.domain.commander(c,a);
        check(c.encounter>=0&&c.domain.marshal==c.career.attached&&c.domain.siege==PORT,"attached assault");
        check(c.career.reinforcement(c)==b&&c.career.support(c)==24,"missing relief in assault");
        int main=a.count,other=b.count,loss=c.war.nations[SOUTH].loss;
        c.finishBattle(false,new int[4],0,7,new WallReport(new int[4],6,0,false,false,5,0));
        check(a.count==main-2&&b.count==other-5,"wrong wing charged");
        check(c.war.nations[SOUTH].loss-loss==7,"war ledger charged other than seven");
        check(b.destination<0&&a.camp<0&&c.career.attached<0&&c.domain.siege<0,"army stuck at gate");
        c.finishBattle(true,new int[4],0,7,new WallReport(new int[4],6,0,false,false,5,0));
        check(a.count==main-2&&b.count==other-5,"charged twice");
    }
    private static Campaign early(int rank){
        var c=join(true,true);c.career.rank=rank;c.career.follow(c);
        check(c.here==PORT&&c.domain.besieger(c,PORT)==c.career.attached,"wrong camp");
        return c;
    }
    private static void officer()throws Exception{
        Campaign c=early(5);Party lead=lord(c,ADMIRAL),wing=lord(c,WING);
        int heir=c.career.attached,when=lead.readyAt,initial=c.domain.sieges;
        int own=c.count(),men=lead.count,helpers=wing.count;
        long now=c.time;
        String control=c.domain.control(c,PORT);
        check(control.contains(LORDS[ADMIRAL]+"主攻 16 人")&&control.contains(LORDS[WING]+"协攻 8 人")&&
            control.endsWith("主将接管，本队不留守")&&c.domain.campSupport(c,PORT)==24,"stale preview "+control);
        var sheet=Council.page(c,200+NORTH);
        String label="围攻"+c.sites.get(PORT).name;
        Stories.Option order=java.util.Arrays.stream(sheet.options())
            .filter(o->o.label().equals(label)).findFirst().orElseThrow();
        check(order.hint().equals(control)&&order.available(),"minister and camp disagree");
        c.command("council",200+NORTH,order.packet());c=reload(c);lead=lord(c,ADMIRAL);wing=lord(c,WING);
        check(c.domain.siege==PORT&&c.domain.marshal==heir&&c.domain.ram==0&&c.time==now&&lead.readyAt==when&&
            c.domain.sieges==initial&&c.relations.gates.requirement(c)==null,"early attack created a second camp");
        c.command("storm",0,0);
        check(c.encounter>=0&&c.career.support(c)==24&&c.career.reinforcement(c)==wing,"lost wing on storm");
        var ledger=new WallReport(new int[4],0,0,false,false,5,0);
        c.finishBattle(true,new int[4],0,7,ledger);
        var keep=c.sites.get(PORT);
        check(keep.lord==ADMIRAL&&keep.guards()==4&&c.count()==own&&lead.count==men-2-4&&wing.count==helpers-5,
            "attached player stole the fief or paid losses twice");
        c.finishBattle(true,new int[4],0,7,ledger);
        check(keep.lord==ADMIRAL&&lead.count==men-6&&wing.count==helpers-5,"repeated settlement");

        c=early(5);wing=lord(c,WING);wing.x-=3;
        check(c.domain.campSupport(c,PORT)==16&&!c.domain.control(c,PORT).contains("协攻"),"distant wing preview");
        c.command("invest",0,0);c.command("storm",0,0);
        check(c.career.support(c)==16&&c.career.reinforcement(c)==null,"distant wing entered field");
        c.command("flee",0,0);
        check(c.domain.siege<0&&lord(c,ADMIRAL).camp==PORT&&c.sites.get(PORT).faction==NORTH&&
            c.here!=PORT&&c.career.attached<0,"retreat claimed the fort");

        c=early(3);c.command("invest",0,0);c.command("stop",0,0);c.command("storm",0,0);
        check(c.encounter<0&&c.domain.siege<0&&lord(c,ADMIRAL).camp==PORT&&c.sites.get(PORT).faction==NORTH,
            "detached officer kept the camp");
        c=early(2);c.command("invest",0,0);
        check(c.domain.siege<0&&c.career.attached==heir,"junior usurped command");
        c=early(5);c.command("stop",0,0);c.command("invest",0,0);
        check(c.domain.siege<0&&c.domain.canJoinCamp(c,heir),"unattached general displaced allied camp");
        c.command("enrol",heir,0);c.command("invest",0,0);
        check(c.domain.marshal==heir,"enrolled general could not join");
        c=early(5);c.command("stop",0,0);c.career.realm=FREE;c.renown=10;c.troops[0]=5;
        c.command("invest",0,0);c.command("storm",0,0);
        check(c.domain.siege<0&&c.encounter<0&&!c.domain.canJoinCamp(c,heir)&&lord(c,ADMIRAL).camp==PORT,"free company displaced army");
    }
    private static void succession(){
        for(boolean victory:new boolean[]{true,false})for(boolean support:new boolean[]{true,false}){
            Campaign c=early(6);
            Party lead=lord(c,ADMIRAL),wing=lord(c,WING);
            lead.count=12;
            if(!support)wing.x-=3;
            int self=c.count(),before=wing.count;
            c.command("invest",0,0);c.command("storm",0,0);
            check(c.encounter>=0&&c.career.support(c)==(support?20:12),"wrong detachment");
            c.finishBattle(victory,new int[4],0,12,new WallReport(new int[4],0,0,false,false,0,0));
            var keep=c.sites.get(PORT);
            check(lead.count==0&&c.count()==self&&c.career.attached<0&&c.domain.marshal<0&&c.domain.siege<0,
                "lost marshal not released");
            if(victory&&support)check(keep.lord==WING&&keep.guards()==4&&wing.count==before-4,"surviving column did not garrison");
            else if(victory)check(keep.lord!=HOLDER&&keep.lord!=ADMIRAL&&keep.guards()==0&&wing.count==before,
                "invented a replacement guard or personal fief");
            else check(keep.faction==NORTH&&wing.count==before&&wing.camp<0,"defeated wing seized a town");
        }
    }
    private static Campaign defend()throws Exception{
        var c=join(false,false);c.career.realm=NORTH;c.career.rank=6;c.gear.color=NORTH;
        c.sites.get(PORT).lord=HOLDER;c.setFoot(Realm.PLACES[PORT].bx(),Realm.PLACES[PORT].bz(),true);
        c.command("relieve",PORT,0);
        check(c.defence()==PORT&&c.opposition()==42&&c.enemyWing()==lord(c,WING),"missing second assault column");
        return reload(c);
    }
    private static void defence()throws Exception{
        var c=defend();var a=lord(c,ADMIRAL);var b=lord(c,WING);
        int before=c.war.nations[SOUTH].loss;
        c.finishBattle(false,new int[4],0,0,new WallReport(new int[4],0,8,false,false,0,7));
        check(a.count==22&&b.count==12&&a.camp==PORT&&SiegeColumn.arrived(c,a)==b,"survivors debited twice");
        check(c.war.nations[SOUTH].loss==before+8&&c.fieldRecord.opponents()==42,"lost battle ledger");
        c=defend();a=lord(c,ADMIRAL);b=lord(c,WING);
        c.finishBattle(false,new int[4],0,0,new WallReport(new int[4],0,25,false,false,0,2));
        check(a.count==0&&b.count==17&&b.camp==PORT&&b.readyAt==c.time+6*PER_HOUR,"second lord did not regroup");
        c=defend();a=lord(c,ADMIRAL);b=lord(c,WING);
        int[] fall=c.sites.get(PORT).watch.clone();
        c.finishBattle(false,new int[4],0,0,new WallReport(fall,30,27,true,true,0,4));
        check(c.sites.get(PORT).faction==SOUTH&&c.sites.get(PORT).lord==WING&&a.count==0,"absent lord took city");
        check(b.count+c.sites.get(PORT).guards()==15&&b.camp<0&&c.domain.besieger(c,PORT)<0,"occupation invented troops");
        c=defend();a=lord(c,ADMIRAL);b=lord(c,WING);before=c.war.nations[SOUTH].loss;
        c.finishBattle(true,new int[4],0,0,new WallReport(new int[4],0,42,false,false,0,19));
        check(a.count==0&&b.count==0&&c.war.nations[SOUTH].loss==before+42,"defending victory not counted once");
        check(c.fieldRecord.opponents()==42&&c.fieldRecord.enemy().contains(b.name)&&c.domain.besieger(c,PORT)<0,"victory record");
    }
    private static void relief(){
        var c=join(false,false);
        Party camp=lord(c,ADMIRAL),wing=lord(c,WING),a=lord(c,8),b=lord(c,9);
        for(Party p:c.parties)if(p!=a&&p!=b&&p!=camp&&p!=wing)p.count=0;
        for(var p:new Party[]{a,b}){
            p.intent=Strategy.RELIEF;p.destination=PORT;p.count=26;p.path.clear();p.path.add(1);
            p.inactiveUntil=0;p.readyAt=0;p.y=camp.y;
        }
        a.x=camp.x-2.5;b.x=camp.x+56;
        check(SiegeColumn.hold(c,a)&&a.readyAt==c.time+3,"failed to wait at approach");
        check(SiegeColumn.relief(c,a,camp,wing)==null,"distant relief joined field");
        int ready=camp.readyAt;
        camp.readyAt=c.time+PER_HOUR;
        check(!SiegeColumn.hold(c,a),"waiting past breach");
        camp.readyAt=ready;b.x=camp.x+195;
        check(!SiegeColumn.hold(c,a),"waiting for unreachable friend");
        b.x=camp.x+2.5;
        check(!SiegeColumn.hold(c,a)&&!SiegeColumn.hold(c,b),"mutual deadlock");
        check(SiegeColumn.relief(c,a,camp,wing)==b&&SiegeColumn.relief(c,b,wing,camp)==a,"order-dependent relief");
        a.x=camp.x-1;c.domain.clashes(c);
        check(camp.count==0&&wing.count==0&&a.count+b.count==38,"relieving army not counted once");
        check(c.domain.besieger(c,PORT)<0&&c.domain.battles==1,"left blockade after relief");
    }
    private static void grain(){
        for(int mode=0;mode<4;mode++){
            var c=ready();var n=c.war.nations[NORTH];
            if(mode==3)c.war.peace(c,SOUTH,NORTH,14);
            for(var s:c.sites)s.stock[0]=s.stock[1]=0;
            var seller=c.sites.get(24);seller.stock[0]=10;seller.stock[1]=mode==2?9:10;
            int men=c.war.armed(c,NORTH),pay=(S*men+11)/22;
            int cash=seller.cash,stock=seller.stock[0]+seller.stock[1];
            n.treasury=pay+(mode==1?S:8*S);int old=n.treasury;
            n.food=29;
            WarEconomy.settle(c,NORTH,false);
            int trade=mode==0?1:0;
            check(n.food==29-7-men/18+10*trade&&seller.stock[0]+seller.stock[1]==stock-10*trade,"stock "+mode);
            check(n.treasury==old-pay-trade*S&&seller.cash==cash+trade*S,"silver "+mode);
        }
    }
    private static void contacts(){
        for(boolean reverse:new boolean[]{true,false})for(boolean strong:new boolean[]{true,false}){
            var c=join(reverse,false);
            Party a=lord(c,ADMIRAL),b=lord(c,WING),foe=lord(c,8);
            for(Party p:c.parties)if(p!=a&&p!=b&&p!=foe)p.count=0;
            foe.x=a.x;foe.y=a.y;foe.count=strong?84:31;
            int pre=c.war.nations[SOUTH].loss,events=c.domain.battles;
            c.domain.clashes(c);
            check(c.domain.battles==events+1,"duplicate clash");
            if(strong)check(a.count==0&&b.count==0&&foe.count==70&&c.war.nations[SOUTH].loss==pre+42,"joint rout");
            else check(a.count+b.count==32&&a.count<23&&b.count<19&&foe.count==0&&c.war.nations[SOUTH].loss==pre+10,"isolated relief battle");
        }
    }
    public static void main(String[] args)throws Exception{
        for(int a=0;a<=16;a++)for(int b=0;b<=8;b++)for(int n=0;n<=a+b;n++)for(int actual:new int[]{-1,0,b,n,99}){
            int share=SiegeColumn.share(n,a,b,actual);
            check(share>=0&&share<=b&&share<=n&&n-share<=a,"overflow "+a+"/"+b+"/"+n);
        }
        orders();contacts();battle();officer();succession();defence();relief();grain();
        System.out.println("COLUMN_OK checks="+checks+" loads="+loads+" friendly=true enemy=true replacement=true");
    }
}

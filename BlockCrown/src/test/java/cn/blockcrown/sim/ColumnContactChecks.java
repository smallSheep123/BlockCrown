package cn.blockcrown.sim;

import static cn.blockcrown.sim.Dominion.lord;

/** An investment and a relief column meeting on the last part of the
 * approach. Neither changing the player's lord nor changing list order
 * should make a second contingent invisible, free, or immortal. */
public final class ColumnContactChecks {
    private static final int TOWN=1;
    private static int checks;
    private static void check(boolean ok,String what){checks++;if(!ok)throw new AssertionError(what);}
    private static Campaign meet(int hero,boolean reversed){
        Campaign c=Campaign.create(143748L);
        c.time=95;
        var town=c.sites.get(TOWN);
        town.protectedUntil=0;
        var a=lord(c,0);var b=lord(c,1);
        var x=lord(c,4);var y=lord(c,5);
        for(var p:c.parties){
            if(p!=a&&p!=b&&p!=x&&p!=y){p.count=0;continue;}
            p.count=10;p.x=town.x;p.y=town.y;p.inactiveUntil=p.readyAt=0;
            p.camp=-1;p.path.clear();
        }
        a.intent=b.intent=Strategy.RELIEF;a.destination=b.destination=TOWN;
        a.x+=1.39;b.x+=2.5;
        (reversed?x:y).intent=Strategy.STORM;
        (reversed?x:y).destination=TOWN;
        (reversed?y:x).camp=TOWN;
        (reversed?y:x).readyAt=c.time+120;
        var order=c.war.nations[2];
        order.policy=WarCouncil.SIEGE;order.target=TOWN;order.general=reversed?5:4;order.wing=reversed?4:5;
        c.career.realm=hero>=4?2:0;c.career.rank=2;
        c.career.link(c,c.parties.indexOf(lord(c,hero)));
        c.domain.clashes(c);
        return c;
    }
    private static void present(Campaign c,int hero,boolean reversed){
        boolean rescue=hero<4;
        check(c.encounter>=0&&c.parties.get(c.encounter)==lord(c,rescue?(reversed?5:4):0),"wrong command");
        check(c.career.reinforcement(c)==lord(c,hero^1),"other friendly");
        check(c.enemyWing()==lord(c,rescue?(reversed?4:5):1),"other enemy");
        check(c.opposition()==20&&c.career.vanguard(c)==10&&c.career.support(c)==18,"capped detachment");
        check(c.defence()==(rescue?TOWN:-1),"field/watch distinction");
        if(rescue){check(!Deployment.available(c),"no ground plan above a gate");return;}
        var plan=Deployment.preview(c);
        check(plan!=null&&plan.enemyHorse()==4&&plan.enemyArchers()==6&&plan.enemyFoot()==10,"brief division");
        var p=c.parties.get(c.encounter);
        for(int i=0;i<10;i++)
            check(Deployment.enemyRole(p,c.enemyWing(),10+i)==Deployment.enemyRole(c.enemyWing(),i),"file "+i);
        var rear=c.enemyWing();
        rear.path.addAll(java.util.List.of(1,2,3,4,5,6));
        check(c.opposition()==10&&Deployment.preview(c).stamp()!=plan.stamp(),"not arrived or stale order");
        rear.path.clear();rear.x+=1.1;
        check(c.opposition()==10,"too far");
        rear.x-=1.1;rear.inactiveUntil=c.time+1;
        check(c.opposition()==10,"recovering");
        rear.inactiveUntil=0;rear.destination=2;
        check(c.opposition()==10,"different order");
        rear.destination=TOWN;
        check(c.opposition()==20&&Deployment.preview(c).stamp()==plan.stamp(),"regroup");
    }
    private static void retreat(int hero,boolean reversed,int lost,int wing){
        var c=meet(hero,reversed);
        var own=lord(c,hero);var ally=lord(c,hero^1);
        var p=c.parties.get(c.encounter);var enemy=c.enemyWing();
        int ownLoss=c.war.nations[own.faction].loss,enemyLoss=c.war.nations[p.faction].loss;
        int watch=c.sites.get(TOWN).guards();
        c.finishBattle(false,new int[4],0,3,
            new Campaign.WallReport(new int[4],0,lost,false,false,2,wing),new FieldDeeds(0,0,0,0,-1,-1),true);
        check(own.count==9&&ally.count==8,"charged the wrong support");
        check(p.count==10-(lost-wing)&&enemy.count==10-wing,"charged wrong invader "+hero+" / "+lost+" / "+wing);
        check(c.war.nations[own.faction].loss-ownLoss==3&&c.war.nations[p.faction].loss-enemyLoss==lost,"charged twice");
        check(c.sites.get(TOWN).guards()==watch&&c.sites.get(TOWN).faction==0,"fictitious watch");
        var r=c.fieldRecord;
        check(r.valid()&&r.personal()&&r.opponents()==20&&r.enemy().contains(p.name)&&r.enemy().contains(enemy.name),"field ledger");
        check(r.summary().contains("援军 18 人")&&r.summary().contains("友军阵亡 3 人"),"reserve record");
        if(p.count==0&&enemy.count>0){
            if(hero<4)check(enemy.camp==TOWN&&c.war.nations[2].general==enemy.hero,"retained investment");
            else check(enemy.camp<0&&enemy.intent==Strategy.RELIEF,"royal guard became its own besieger");
        }
        c.finishBattle(false,new int[4],0,3,new Campaign.WallReport(new int[4],0,lost,false,false,2,wing));
        check(c.war.nations[p.faction].loss-enemyLoss==lost&&r.number()==1,"repeated battle return");
    }
    private static void marshal(){
        var c=meet(4,false);
        var a=lord(c,4);var b=lord(c,5);
        int clock=a.readyAt;
        c.finishBattle(true,new int[4],0,11,new Campaign.WallReport(new int[4],0,20,false,false,1,10));
        check(a.count==0&&b.count==9&&b.camp==TOWN&&b.readyAt==clock,"leader fell in a relief battle");
        check(c.career.attached<0&&c.war.nations[2].general==5,"captain did not take command");
        check(c.war.nations[0].loss==20&&c.war.nations[2].loss==11,"pre-loss enemy headcount");
        check(lord(c,0).count==0&&lord(c,1).count==0&&c.fieldRecord.opponents()==20,"unrouted wing");
        var old=meet(4,false);
        old.finishBattle(false,new int[4],0,4,new Campaign.WallReport(new int[4],0,6,false));
        check(lord(old,0).count==7&&lord(old,1).count==7&&lord(old,4).count==8&&lord(old,5).count==8,"legacy split");
    }
    private static void automatic(){
        var c=meet(5,false);
        int watch=c.sites.get(TOWN).guards();
        c.command("auto",0,0);
        check(c.battles==1&&c.fieldRecord.opponents()==20&&!c.fieldRecord.personal(),"auto contact");
        int both=c.fieldRecord.won()?3:9;
        int aid=SiegeColumn.share(both,10,8,-1);
        check(lord(c,4).count==10-aid&&lord(c,5).count==10-both+aid,"auto support split");
        check(c.sites.get(TOWN).guards()==watch,"field borrowed town garrison");
        var far=meet(0,false);
        lord(far,1).x+=1.0;
        check(far.career.support(far)==10&&far.opposition()==20,"late relief column");
        lord(far,5).x+=1;
        check(far.opposition()==10&&far.career.reinforcement(far)==null,"missing besieging wing");
    }
    private static void restore()throws Exception{
        Class<?> codec;
        try{codec=Class.forName("com.google.gson.Gson");}catch(ClassNotFoundException noGson){return;}
        var gson=codec.getConstructor().newInstance();
        for(int h:new int[]{0,1,4,5}){
            var c=meet(h,true);
            var json=(String)codec.getMethod("toJson",Object.class).invoke(gson,c);
            var copy=(Campaign)codec.getMethod("fromJson",String.class,Class.class).invoke(gson,json,Campaign.class);
            present(copy,h,true);
        }
    }
    private static void blockade(){
        var c=meet(5,false);var town=Realm.PLACES[TOWN];
        var lead=lord(c,4);var wing=lord(c,5);
        var a=Blockade.post(c,lead);var b=Blockade.post(c,wing);
        int gate=town.bz()-Realm.WALL;
        check(a!=null&&b!=null&&a.x()==town.bx()-7&&b.x()==town.bx()+7&&
                a.z()==gate-18&&b.z()==a.z(),"both standards at north approach");
        check(Blockade.field(c,TOWN)&&!Blockade.field(c,0)&&!Blockade.field(c,-1),"one town only");
        check(Blockade.barred(c,TOWN)&&!Blockade.barred(c,0)&&!Blockade.barred(c,-1),"hostile camp");
        for(int s=0;s<4;s++){
            int x=Blockade.dx(s)*Realm.WALL,z=Blockade.dz(s)*Realm.WALL;
            check(Blockade.side(x,z)==s&&Blockade.radius(town.bx()+x,town.bz()+z,TOWN)==Realm.WALL,"gate "+s);
        }
        c.renown=1100;
        for(int n=1;n<=c.limit();n++){
            c.troops=new int[]{0,0,0,n};
            int d=Blockade.depth(c,8);
            check(d>=12&&d<=36&&d>4.85+1.24*Math.min(3,(n-1)/2)+3.35*((n-1)/8)+2,"horse ranks "+n);
        }
        c=meet(5,false);lead=lord(c,4);wing=lord(c,5);
        c.compact.decrees.pass[0]=c.day()+2;
        check(!Blockade.barred(c,TOWN)&&!TradeGuide.open(c,TOWN),"seal is not a trade licence");
        c.compact.decrees.pass[0]=c.day();
        check(Blockade.barred(c,TOWN),"expired seal");
        wing.count=0;
        check(Blockade.post(c,wing)==null&&Blockade.post(c,lead)!=null,"no reserve from nothing");
        wing.count=10;
        c.encounter=-1;c.career.detach();c.career.realm=Dominion.FREE;
        check(!Blockade.barred(c,TOWN),"unpledged civilian");c.career.realm=0;
        check(!Blockade.barred(c,TOWN),"defender ingress");
        c.setFoot(town.bx(),town.bz(),false);
        c.meet(c.parties.indexOf(lead));
        check(c.encounter<0&&!Blockade.near(c,a),"cannot click through wall from market");
        c.setFoot(b.x(),b.z(),false);c.meet(c.parties.indexOf(wing));
        check(c.encounter==c.parties.indexOf(lead)&&c.enemyWing()==wing,"approach reserve directly");
        c=meet(4,true);lord(c,5).camp=-1;
        check(!Blockade.barred(c,TOWN)&&!Blockade.field(c,TOWN),"lifted siege");
        c=meet(5,false);c.domain.war(0,2,false);
        check(!Blockade.barred(c,TOWN)&&Blockade.post(c,lord(c,4))==null,"truce");
    }
    public static void main(String[] args)throws Exception{
        for(int hero:new int[]{0,1,4,5})for(boolean reverse:new boolean[]{false,true}){
            present(meet(hero,reverse),hero,reverse);
            retreat(hero,reverse,3,3);
            retreat(hero,reverse,11,1);
            retreat(hero,reverse,12,10);
        }
        marshal();automatic();restore();blockade();
        System.out.println("COLUMN_CONTACT_OK checks="+checks+" hosts=4 wings=2 withdrawal=24");
    }
}

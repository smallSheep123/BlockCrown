package cn.blockcrown.sim;

import static cn.blockcrown.sim.SiegeTrain.*;

/** Pure campaign and geometry checks. No registry bootstrap or Minecraft world. */
public final class SiegeChecks {
    private static int checks;
    private static void check(boolean value,String what){
        if(!value)throw new AssertionError("Siege: "+what);
        checks++;
    }
    private static Campaign base(){
        Campaign c=Campaign.create(143748);
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        c.renown=72;c.gold=940;c.troops=new int[]{18,0,0,0};
        c.cargo[0]=20;c.cargo[2]=16;c.cargo[5]=5;
        return c;
    }
    private static Campaign camp(){
        Campaign c=base();
        c.command("invest",0,0);
        check(c.domain.siege==1,"investment");
        return c;
    }
    private static void order(Campaign c,int kit,boolean silver){
        c.command("siegeTrain",kit,2*c.here+(silver?1:0));
    }
    private static void prepare(Campaign c,int kit){
        var t=c.domain.siegeTrain;
        order(c,kit,true);
        check(t.building()==kit&&t.valid(c)&&!t.has(kit),"building "+kit);
        int due=c.time+hours(kit)*Campaign.PER_HOUR;
        c.time=due-1;c.domain.maintain(c);
        check(t.building()==kit&&t.left(c)==1&&!t.has(kit),"last step "+kit);
        c.time=due;c.domain.maintain(c);
        check(t.has(kit)&&t.building()==0&&t.valid(c),"finished "+kit);
        c.halt();
    }
    private static void stores(){
        Campaign c=base();
        SiegeTrain t=c.domain.siegeTrain;
        int gold=c.gold;
        check(!t.has(ENGINE)&&!t.fortified(-1)&&t.valid(c)&&t.assault()==1,"empty");
        order(c,ENGINE,true);order(c,MAGAZINE,true);
        check(c.gold==gold&&!t.fortified(1),"no camp or allegiance");
        c.command("invest",0,0);
        c.command("siegeTrain",ENGINE,11);c.command("siegeTrain",ENGINE,-1);
        order(c,Integer.MAX_VALUE,true);order(c,0,true);order(c,MAGAZINE,true);
        check(c.gold==gold&&t.building()==0,"wrong site or malformed order");
        int now=c.time;
        order(c,ENGINE,false);
        check(c.cargo[2]==6&&c.cargo[5]==2&&t.left(c)==8,"materials");
        order(c,ENGINE,true);order(c,LADDERS,true);c.command("ram",1,0);c.command("storm",0,0);
        check(c.gold==gold&&c.domain.ram==0&&t.building()==ENGINE&&c.encounter<0,"one construction at a time");
        for(int i=0;i<700&&!c.paused;i++)c.tick();
        check(c.time-now==80&&t.has(ENGINE)&&c.paused&&t.valid(c),"real campaign hours");
        order(c,ENGINE,true);
        check(c.gold==gold,"repeat work after completion");
        c.command("ram",0,0);
        order(c,LADDERS,true);
        check(c.domain.ram==1&&t.building()==0&&c.gold==gold,"ram has builder");
        for(int i=0;i<500&&!c.paused;i++)c.tick();
        check(c.domain.ram==2&&t.has(ENGINE),"ram coexists");
        order(c,POTS,false);
        check(t.building()==0,"no iron");
        prepare(c,POTS);
        check(c.gold==gold-silver(POTS),"silver bill");
        order(c,LADDERS,true);
        c.command("lift",0,0);
        c.time+=240;c.domain.maintain(c);
        check(!c.domain.underArms()&&t.building()==0&&t.assault()==1&&t.valid(c)&&c.domain.ram==0,"camp packs up");
        int rest=c.gold;
        c.command("invest",0,0);c.gold=silver(ENGINE)-1;
        order(c,ENGINE,true);
        check(t.building()==0&&c.gold==silver(ENGINE)-1,"short of silver");
        c.gold=rest;
        order(c,LADDERS,true);
        c.setFoot(Realm.PLACES[0].bx(),Realm.PLACES[0].bz(),true);
        c.domain.maintain(c);
        check(!c.domain.underArms()&&t.building()==0&&t.valid(c),"interrupted build");
    }
    private static Campaign guard(){
        var c=base();
        c.troops=new int[]{5,0,0,0};
        c.career.realm=0;c.career.rank=6;c.sites.get(1).lord=Dominion.HOLDER;
        return c;
    }
    private static void foe(Campaign c){
        var p=Dominion.lord(c,4);
        p.count=37;p.camp=1;p.x=c.x;p.y=c.y;p.expedition=false;
        c.command("relieve",1,0);
        check(c.defence()==1,"real defence");
    }
    private static void fortress(){
        var c=guard();var t=c.domain.siegeTrain;
        int bill=c.gold;
        order(c,MAGAZINE,true);order(c,MAGAZINE,true);
        check(c.gold==bill-silver(MAGAZINE)&&t.fortified(1)&&t.valid(c),"one garrison purchase");
        c.setFoot(Realm.PLACES[0].bx(),Realm.PLACES[0].bz(),true);
        order(c,MAGAZINE,true);
        check(t.fortified(1)&&!t.fortified(0)&&t.defence(0)==1&&t.defence(1)>1,"kept at fortress");
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        foe(c);
        int watch=c.sites.get(1).guards();
        c.finishBattle(true,new int[4],0,0,new Campaign.WallReport(new int[]{1,1,0,0},18,37,false,false));
        check(!t.fortified(1)&&c.sites.get(1).wall==82&&c.sites.get(1).guards()==watch-2,"breach report");
        check(t.valid(c)&&c.encounter<0,"defence settled");
        c=guard();t=c.domain.siegeTrain;
        order(c,MAGAZINE,false);
        check(t.fortified(1)&&c.cargo[2]==11&&c.cargo[5]==3,"local stores");
        c.domain.conquer(c,1,2,4,4);
        check(!t.fortified(1)&&t.valid(c),"no inherited ammunition");
    }
    private static void planning(){
        var c=camp();
        var t=c.domain.siegeTrain;
        order(c,PUSH,false);order(c,WEST,false);order(c,SORTIE,false);
        check(t.assaultPlan()==BALANCED&&t.defencePlan(1)==HOLD,"locked tactical orders");
        c.command("ram",1,0);
        for(int n=0;n<700&&!c.paused;n++)c.tick();
        check(c.domain.ram==2,"real ram is ready");
        order(c,PUSH,false);
        check(t.assaultPlan()==PUSH&&t.valid(c),"reserve an escort");
        prepare(c,LADDERS);
        int coins=c.gold;
        order(c,WEST,true);
        check(t.assaultPlan()==PUSH&&coins==c.gold,"payment bit rejected for tactics");
        order(c,WEST,false);
        check(t.assaultPlan()==WEST&&t.valid(c),"west placement");
        c.command("siegeTrain",EAST,22);
        check(t.assaultPlan()==WEST,"stale deployment");
        order(c,EAST,false);
        check(t.assaultPlan()==EAST&&t.valid(c),"east placement");
        c.command("lift",0,0);
        check(t.assaultPlan()==BALANCED&&t.valid(c),"assault order abandoned with camp");
        c=guard();t=c.domain.siegeTrain;
        c.troops=new int[]{0,0,7,0};
        order(c,SORTIE,false);
        check(t.defencePlan(1)==HOLD,"no foot soldiers");
        c.troops[0]=3;
        order(c,SORTIE,false);
        check(t.defencePlan(1)==SORTIE&&t.defencePlan(4)==HOLD,"reserve belongs to this fort");
        c.setFoot(Realm.PLACES[0].bx(),Realm.PLACES[0].bz(),true);t.maintenance(c);
        check(t.defencePlan(1)==HOLD,"local order cancelled when leaving");
    }

    private static void repairs(){
        var c=guard();var t=c.domain.siegeTrain;var gate=c.sites.get(1);
        int money=c.gold;
        order(c,REPAIR,true);
        check(c.gold==money&&t.workSite()<0,"no repair on sound gate");
        gate.wall=37;
        order(c,REPAIR,false);order(c,REPAIR,true);
        check(c.gold==money&&c.cargo[2]==12&&c.cargo[5]==4&&t.workSite()==1&&t.hoursToRepair(c)==4,"one repair");
        c.time+=hours(REPAIR)*Campaign.PER_HOUR-1;t.maintenance(c);
        check(t.valid(c)&&t.hoursToRepair(c)==1&&gate.wall==37,"ongoing work");
        c.setFoot(Realm.PLACES[0].bx(),Realm.PLACES[0].bz(),true);
        c.time++;t.maintenance(c);t.maintenance(c);
        check(t.valid(c)&&t.workSite()<0&&gate.wall==62,"paid builders finish once in absentia");
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        gate.wall=96;order(c,REPAIR,true);
        check(c.gold==money-silver(REPAIR),"cash bill");
        var enemy=Dominion.lord(c,4);
        enemy.count=25;enemy.camp=1;enemy.x=c.x;enemy.y=c.y;
        c.time+=hours(REPAIR)*Campaign.PER_HOUR;t.maintenance(c);
        check(t.workSite()==1&&t.valid(c)&&gate.wall==96,"do not patch under fire");
        enemy.camp=-1;t.maintenance(c);
        check(t.workSite()<0&&gate.wall==100,"release and cap");
        gate.wall=58;order(c,REPAIR,true);
        c.domain.conquer(c,1,2,4,3);int after=gate.wall;
        c.time+=400;t.maintenance(c);
        check(t.workSite()<0&&gate.wall==after&&t.valid(c),"no repairs for occupiers");
    }
    private static void shutters(){
        int previous=0;
        for(int h=0;h<=100;h++){
            int n=0,port=0;
            for(int x=-3;x<=3;x++){
                int run=0;
                for(int y=0;y<=6;y++){
                    if(SiegeLayout.board(h,x,y)){n++;run=0;}else run++;
                    if(y<=2)check(run<2,"locked gate has walkable hole");
                    if(SiegeLayout.port(x,y))port++;
                }
            }
            check(port==6&&n>=previous&&SiegeLayout.board(h,0,1),"ascending strength");
            previous=n;
        }
        check(previous==47&&SiegeLayout.condition(45,120,120)==45&&
                SiegeLayout.condition(65,60,120)<35,"intact shutter and visible damage");
    }
    private static boolean campaignResult(boolean defending,boolean equipped){
        var c=defending?guard():camp();
        var t=c.domain.siegeTrain;
        if(defending){
            if(equipped)order(c,MAGAZINE,true);
            foe(c);
        }else{
            if(equipped){
                prepare(c,ENGINE);prepare(c,LADDERS);prepare(c,POTS);
                check(Math.abs(t.assault()-1.3)<1e-8,"offensive command bonus");
            }
            c.command("storm",0,0);
            check(c.encounter>=0&&c.parties.get(c.encounter).kind==Dominion.GATE,"assault launched");
        }
        // All four battles use the same first draw, so only stores differ.
        c.random=-0x9e3779b97f4a7c15L;c.morale=70;
        c.command("auto",0,0);
        check(!t.fortified(1)&&t.assault()==1&&t.valid(c)&&c.encounter<0&&!c.domain.underArms(),"auto cleanup");
        return c.victories==1;
    }
    private static void auto(){
        check(!campaignResult(false,false)&&campaignResult(false,true),"prepared assault changes a close result");
        check(!campaignResult(true,false)&&campaignResult(true,true),"garrison preparation changes a close result");
    }
    private static void strategic(){
        Campaign c=camp();prepare(c,LADDERS);
        c.command("storm",0,0);c.command("flee",0,0);
        check(c.domain.siegeTrain.assault()==1&&!c.domain.underArms()&&c.encounter<0,"break off and pack up");
        c=guard();order(c,MAGAZINE,true);
        var p=Dominion.lord(c,4);p.count=17;p.camp=1;p.x=c.x;p.y=c.y;
        p.intent=Strategy.ORDER;p.readyAt=c.time+20;
        c.setFoot(Realm.PLACES[0].bx(),Realm.PLACES[0].bz(),true);
        c.domain.commander(c,p);
        check(c.domain.siegeTrain.fortified(1)&&p.camp==1,"no stores spent on distant preparations");
        c.time+=20;c.domain.commander(c,p);
        check(!c.domain.siegeTrain.fortified(1)&&c.encounter<0&&p.camp<0,"actual distant AI assault consumes stores");
        c=guard();order(c,MAGAZINE,true);foe(c);
        c.command("flee",0,0);
        check(c.encounter<0&&c.domain.siegeTrain.fortified(1),"the garrison keeps stores when relief withdraws before contact");
    }
    private static void trajectories(){
        for(boolean outside:new boolean[]{false,true}){
            check(!BatteryOrder.replace(outside,1,1)&&!BatteryOrder.replace(outside,9,1)&&
                !BatteryOrder.replace(outside,0,2)&&!BatteryOrder.replace(outside,2,2),"cannot strip last file");
            check(BatteryOrder.replace(outside,4,2),"missing volunteer");
            check(BatteryOrder.replace(outside,3,2)==outside,"reserve strength");
            int role=outside?1:2;
            check(BatteryOrder.candidate(outside,!outside,role,false,81,1.25),"reachable post");
            check(!BatteryOrder.candidate(outside,!outside,role,true,9,0)&&
                !BatteryOrder.candidate(outside,outside,role,false,9,0)&&
                !BatteryOrder.candidate(outside,!outside,role,false,9,4)&&
                !BatteryOrder.candidate(outside,!outside,role,false,225,0)&&
                !BatteryOrder.candidate(outside,!outside,role,false,Double.NaN,0),"through deck or forced job");
        }
        var loaded=SiegeBallistics.spoon(0);
        var reset=SiegeBallistics.spoon(SiegeBallistics.RESET);
        var release=SiegeBallistics.MUZZLE;
        check(loaded.reach()<0&&release.reach()>0&&release.height()>loaded.height()&&
                Math.abs(loaded.reach()-reset.reach())<1e-6&&Math.abs(loaded.height()-reset.height())<1e-6&&
                loaded.angle()==reset.angle(),"real arm cycle");
        for(boolean pot:new boolean[]{false,true}){
            int max=SiegeBallistics.reach(pot);
            for(int dy:new int[]{-20,-5,0,8}){
                var arc=SiegeBallistics.solve(pot,4,8,12,4+max,8+dy,12);
                check(arc!=null&&arc.ticks()>4&&arc.ticks()<91,"bounded trajectory");
                int t=arc.ticks();
                check(Math.abs(arc.x(t)-4-max)<1e-6&&Math.abs(arc.y(t)-8-dy)<1e-6&&arc.z(t)==12,"arc endpoint");
                double apex=arc.vy()/arc.gravity();
                check(apex>0&&apex<t&&arc.y(apex)>Math.max(8,8+dy),"rise and fall");
            }
            check(SiegeBallistics.solve(pot,0,0,0,max+.25,0,0)==null&&
                  SiegeBallistics.solve(pot,0,0,0,0,0,0)==null&&
                  SiegeBallistics.solve(pot,0,0,0,Double.NaN,0,0)==null,"invalid reticle");
            var m=new SiegeBallistics.Magazine(pot,2);int t=SiegeBallistics.recovery(pot);
            check(m.use(9)&&!m.use(9)&&!m.use(8+t)&&m.remaining(8+t)==1&&m.left()==1,"shared cooldown");
            check(m.use(9+t)&&m.left()==0&&!m.use(9+2*t),"finite ammunition");
            check(SiegeBallistics.blast(pot,0)>SiegeBallistics.blast(pot,2)&&
                SiegeBallistics.blast(pot,SiegeBallistics.radius(pot))==0,"finite blast");
        }
    }
    private static void wings(){
        check(SiegeLayout.wingPost(0,38,1,2,1,v->true)==0,"cannot leave a lone foot guard");
        check(SiegeLayout.wingPost(0,38,6,1,1,v->true)==0,"keep both door lookouts");
        check(SiegeLayout.wingPost(0,38,6,2,0,v->true)==0,"keep the far wing");
        check(SiegeLayout.wingPost(0,38,6,2,1,v->false)==0,"blocked curtain");
        check(SiegeLayout.wingPost(0,-38,6,2,1,v->v==4)==4,"mirrored gun");
        check(SiegeLayout.wingPost(0,24,6,2,1,v->v==5)==5,"outward relief");
        int sites=0,original=0,served=0;
        for(long seed:new long[]{143748,143749,1,35,42,1337,2026,20261228}){
            var map=Terrain.atlas(seed);
            for(var town:Realm.PLACES)if(town.town()){
                sites++;
                int x=town.bx(),z=town.bz()-Realm.WALL;
                var rig=SiegeLayout.station(map,x,z,false,p->true);
                check(rig!=null,"no battery "+town.name());
                int side=Integer.compare(rig.x(),x),post=x+19*side;
                int dh=map.column(post,z-1).floor()+1+Realm.WALK-rig.y();
                double d=(double)(post-rig.x())*(post-rig.x())+1+dh*dh;
                if(BatteryOrder.candidate(false,true,2,false,d,dh)){served++;original++;continue;}
                int dx=SiegeLayout.wingPost(x,rig.x(),6,2,1,offset->{
                    int h=rig.y();
                    for(int i=2;i<=Math.abs(offset);i++){
                        int bx=rig.x()+Integer.signum(offset)*i;
                        int y=map.column(bx,z).bed()+1+Realm.WALK;
                        if(!Rampart.walk(bx-x,0)||Math.abs(y-h)>1||Math.abs(y-rig.y())>1)return false;
                        h=y;
                    }
                    return true;
                });
                if(town==Realm.PLACES[1]&&seed==143748)check(dx==-4,"high eastern curtain");
                if(dx==0)continue; // Do not displace a sentry where no safe post exists.
                int rise=map.column(rig.x()+dx,z).bed()+1+Realm.WALK-rig.y();
                check(Math.abs(dx)>=3&&BatteryOrder.candidate(false,true,2,false,dx*dx+rise*rise,rise),"unreachable post");
                check(Math.abs(rig.x()+dx-post)<=20,"lost ladder coverage");
                served++;
            }
        }
        check(served>original&&served*10>=sites*9,"sparse on steep ground "+served+"/"+sites);
        System.out.println("WING_POSTS original="+original+" served="+served+" sites="+sites);
    }
    private static void positions(){
        int sites=0;
        for(long seed:new long[]{143748,143749,42,2026}){
            var map=Terrain.atlas(seed);
            for(var town:Realm.PLACES)if(town.town()){
                sites++;
                int x=town.bx(),z=town.bz()-Realm.WALL;
                for(int dir:new int[]{-1,1}){
                    var p=SiegeLayout.ladder(map,x,z,dir,q->true);
                    check(p!=null&&Math.abs(p.x()-x)>=17&&p.deck()-p.foot()<20,"ladder at "+town.name());
                    check(SiegeLayout.ladder(map,x,z,dir,q->!q.equals(p))!=null,"alternate ladder access");
                }
                var pad=SiegeLayout.station(map,x,z,true,p->true);
                var wall=SiegeLayout.station(map,x,z,false,p->true);
                check(pad!=null&&wall!=null&&Math.abs(wall.x()-x)>21&&pad.z()<z-22,"two batteries");
                double y=map.column(x,z).floor()+1;
                var launch=SiegeBallistics.MUZZLE;
                double dx=x-pad.x(),dz=z+.23-pad.z()-.5;
                double k=launch.reach()/Math.hypot(dx,dz);
                var shot=SiegeBallistics.solve(false,pad.x()+.5+dx*k,pad.y()+launch.height(),pad.z()+.5+dz*k,
                        x+.5,y+1.35,z+.23);
                check(shot!=null,"siege range");
                // Solid arch at d=4, iron bars one course lower at d=3.
                for(double t=0;t<shot.ticks();t+=.25){
                    int d=z-(int)Math.floor(shot.z(t));
                    if(d>4)continue;
                    int f=Math.abs((int)Math.floor(shot.x(t))-x);
                    check(f<=3&&shot.y(t)>y&&shot.y(t)-y<(f==3?6:f==2?7:8)-(d==3?1:0),"clear gate arc "+town.name());
                }
            }
        }
        System.out.println("SIEGE_LAYOUT strongholds="+sites);
    }
    private static void save() throws ReflectiveOperationException {
        try{
            Class<?> g=Class.forName("com.google.gson.Gson");
            var gson=g.getConstructor().newInstance();
            var write=g.getMethod("toJson",Object.class);var read=g.getMethod("fromJson",String.class,Class.class);
            var c=camp();prepare(c,ENGINE);order(c,POTS,true);
            c=(Campaign)read.invoke(gson,write.invoke(gson,c),Campaign.class);
            var t=c.domain.siegeTrain;
            check(t.valid(c)&&t.has(ENGINE)&&t.building()==POTS&&t.left(c)==2,"reload under construction");
            c.time+=2*Campaign.PER_HOUR;c.domain.maintain(c);
            check(t.valid(c)&&t.has(POTS),"resume once");
            var d=(Dominion)read.invoke(gson,"{}",Dominion.class);
            check(d.siegeTrain!=null&&d.siegeTrain.assault()==1&&d.siegeTrain.valid(c),"pre-v5 default");
            var old=(SiegeTrain)read.invoke(gson,"{\"stores\":2}",SiegeTrain.class);
            check(old.valid(c)&&old.fortified(1)&&!old.delivered(1),"old stock assigned to player");
            for(String bad:new String[]{"{\"delivered\":2}","{\"stores\":2,\"delivered\":4}",
                    "{\"stores\":1}","{\"stores\":-1}","{\"equipped\":64}",
                    "{\"building\":9}","{\"finish\":300}","{\"building\":3,\"equipped\":8,\"finish\":20}",
                    "{\"approach\":5}","{\"approach\":1}","{\"approach\":2}","{\"sortieAt\":-1}",
                    "{\"repairAt\":2}","{\"repairDue\":60}","{\"repairSide\":18}"}){
                var broken=(SiegeTrain)read.invoke(gson,bad,SiegeTrain.class);
                check(!broken.valid(c),"reject "+bad);
            }
            c=guard();order(c,MAGAZINE,true);
            c.sites.get(1).wall=39;order(c,SORTIE,false);order(c,REPAIR,true);
            c=(Campaign)read.invoke(gson,write.invoke(gson,c),Campaign.class);
            check(c.domain.siegeTrain.valid(c)&&c.domain.siegeTrain.delivered(1),"garrison reload");
            check(c.domain.siegeTrain.defencePlan(1)==SORTIE&&c.domain.siegeTrain.workSite()==1&&
                    c.sites.get(1).wall==39,"repair and orders survive save");
            c.time+=40;c.domain.siegeTrain.maintenance(c);
            check(c.sites.get(1).wall==64&&c.domain.siegeTrain.workSite()<0,"resumed repair");
            System.out.println("SIEGE_SAVE v4-default=true resume=true magazine=true");
        }catch(ClassNotFoundException absent){System.out.println("SIEGE_SAVE Gson unavailable");}
    }
    private static void traction(){
        for(int sign:new int[]{-1,1}){
            check(SiegeLayout.besideRam(2.03*sign,0,-.82),"rear escort");
            check(SiegeLayout.besideRam(2*sign,.86,.84),"front escort over a step");
            check(!SiegeLayout.besideRam(3*sign,0,.84),"no remote pushing");
            check(!SiegeLayout.besideRam(2*sign,1.35,.84),"cannot push from a ledge");
            check(!SiegeLayout.besideRam(2*sign,0,-3.1),"absent driver");
            check(SiegeLayout.handsOnRam(sign,0,-2.5)&&!SiegeLayout.handsOnRam(sign,0,-4),"rear rail");
        }
        double speed=0;
        for(int crew=1;crew<=4;crew++){
            double previous=speed;
            for(int i=0;i<10;i++)speed=SiegeLayout.pushRate(crew,speed);
            check(speed>previous&&speed<=.13301,"graded ram speed");
        }
        check(SiegeLayout.pushRate(0,speed)==0&&SiegeLayout.pushRate(4,0)<speed*.2,"orders stop and restart");
    }
    public static void main(String[] args) throws ReflectiveOperationException {
        traction();
        stores();fortress();planning();repairs();shutters();auto();strategic();trajectories();save();positions();
        wings();
        System.out.println("SIEGE_OK checks="+checks+" assault=true defence=true");
    }
}

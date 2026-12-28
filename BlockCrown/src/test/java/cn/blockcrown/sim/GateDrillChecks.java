package cn.blockcrown.sim;

import java.util.HashSet;
import static cn.blockcrown.sim.GateDrill.*;

/** Logical drill plus a cross-seed survey of the actual approaches. The
 * live pathfinding, shooting and withdrawal checks are in SurveyBreach. */
public final class GateDrillChecks {
    private static int checked,towns,lanes;
    private static void check(boolean ok,String why){
        if(!ok)throw new AssertionError(why);
        checked++;
    }
    private static void limits(){
        check(!muster(false,76,100,-1,false,false),"premature guard rotation");
        check(muster(false,75,100,-1,false,false)&&muster(true,99,100,-1,false,false),"gate trigger");
        check(muster(false,94,100,13,false,false)&&!muster(false,94,100,13.1,false,false),"ram distance");
        check(muster(false,94,100,-1,true,false)&&muster(false,94,100,-1,false,true),"ladder or sortie");
        for(int n=0;n<=96;n++){
            int guard=guardSeats(n),wave=assaultSeats(n);
            check(guard>=0&&guard<=STAND&&guard<=n&&wave>=0&&wave<=WAVE&&wave<=n,"extra bodies");
            check(n<4||guard<n&&wave<n,"nobody left for engine and chopping");
            check(n>=4||wave==0,"lone scout has a wave");
            check((wave&1)==0,"flank with no partner");
        }
        check(guardSeats(0)==0&&guardSeats(1)==1&&guardSeats(2)==2&&guardSeats(3)==3,"last stand");
        check(pressure(2,3)==0&&pressure(3,2)==0&&pressure(1,3)==1&&pressure(5,3)==-1,"overreaction");
        check(cost(false,1,25,true,false)<cost(false,1,9,false,false),"shield shielded behind levy");
        check(cost(true,0,25,true,true)>cost(true,0,25,true,false),"captain priority");
        check(cost(false,0,9,false,true)<cost(false,0,12,true,false),"reserve should be nearby");
        check(!engage(false,1,false,2,1)&&!engage(true,0,false,1,3),"fighting through wall");
        check(engage(false,0,true,6,99)&&engage(false,0,true,150,15),"ignore immediate threat or capture");
        check(!engage(false,0,true,20,22)&&!engage(false,2,true,67,15),"dragged off duty");
        check(!engage(true,2,true,25,8)&&engage(true,2,true,24,99),"attacker distraction");
    }
    private static void breachPressure(){
        check(GatePressure.SWING>0&&GatePressure.SWING<GatePressure.READY&&
                GatePressure.CHOP==Motion.delay(Motion.CHOP)&&GatePressure.CHOP<GatePressure.AGAIN/2,"contact timing");
        check(GatePressure.blow(0,true)==0&&GatePressure.blow(0,false)==0,"unarmed pressure");
        for(int file=0;file<128;file++){
            int slot=GatePressure.approach(file,true);
            check((slot&1)==(file&1)&&GatePressure.approach(file,false)==file,"road lane changed");
            // Last archer file 7 used to stop at -4.5 after the path node
            // one block before the destination. Do not inflate its reach.
            double point=Math.floor(-GatePressure.setback(slot))-.5;
            check(GatePressure.canCut(1.09,point,0),"last file beyond reach");
        }
        check(!GatePressure.canCut(1.09,-4.5,0),"remote chop");
        check(GatePressure.blow(GatePressure.AXE,true)>GatePressure.blow(GatePressure.BLADE,true)&&
                GatePressure.blow(GatePressure.BLADE,true)>GatePressure.blow(GatePressure.SHAFT,true),"tool tiers");
        // Count the actual release ticks. A prepared full crew reaches and
        // breaks an intact shutter before a lone fighter with the best axe.
        int road=19+(int)Math.ceil(20.45/.133);
        for(int upgrade=0;upgrade<=3;upgrade++)for(int health=95;health<=100;health++){
            int hp=52+health+upgrade*18;
            int ram=road+1+(hp-1)/46*41;
            int axe=GatePressure.SWING+(hp-1)/GatePressure.blow(GatePressure.AXE,true)*GatePressure.interval(GatePressure.AXE);
            check(ram<axe&&axe>road,"hand attacks dominate intact gate");
            int lone=GatePressure.CHOP+(hp-1)/GatePressure.blow(GatePressure.BLADE,false)*GatePressure.AGAIN;
            check(lone<20*150&&lone>axe,"last foot can still breach");
        }
        for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++){
            boolean near=GatePressure.near(x,z,0);
            check(!GatePressure.canCut(x,z,0)||near&&z<0,"other side");
            check(!GatePressure.near(x,z,12)&&!GatePressure.canCut(x,z,-4),"upper storey");
            check(GatePressure.contact(0,1,x,z)==(Math.abs(x)+Math.abs(z-1)<=1),"redirected impact");
        }
        var sidearm=new BowShot.Pressure();
        for(int now=80;now<200;now++){
            if(now%24==8)sidearm.work(now);
            check(sidearm.decide(now,true,false,999,false)==BowShot.Response.SEPARATE,"bow jitter");
        }
        check(sidearm.decide(230,true,false,999,false)==BowShot.Response.RESTORE,"no bow after gate");
    }
    private static void crest(){
        var c=new GateControl();
        for(int i=0;i<120;i++)c.step(true,1,0);
        check(c.percent()==50,"gate control");
        for(boolean defend:new boolean[]{true,false}){
            String own=defend?"敌方占领":"我方占领";
            String busy=GatePressure.crest(defend,c.percent(),2,3,0,0,0);
            check(busy.contains(own)&&busy.contains("50%")&&busy.contains("争夺"),"ownership");
            check(busy.contains("攻方 2 人")&&busy.contains("守方 3 人")&&!busy.contains("·"),"contest headcount "+busy);
            check(GatePressure.crest(defend,12,0,1,0,0,6).contains("回落"),"decay");
            check(GatePressure.crest(defend,12,1,0,0,-14,0).contains("下城"),"above crest");
            check(GatePressure.crest(defend,12,1,0,6,0,8).contains("东南 10 格"),"bearing");
            for(int x=-10;x<=10;x++)for(int z=-10;z<=10;z++){
                check(GatePressure.onCrest(x,0,z)==(x*x+z*z<=49),"boundary changed");
                check(!GatePressure.onCrest(x,4.51,z),"captured from wall");
            }
        }
        for(int i=0;i<40;i++)c.step(true,1,1);
        check(c.percent()==33,"contested");
        for(int i=0;i<27;i++)c.step(true,0,1);
        check(c.percent()==0,"recovered");
    }
    private static void postern(){
        for(int n=0;n<=160;n++)for(int enemies=0;enemies<=16;enemies++){
            int send=reply(n,enemies);
            check(send>=0&&send<=REPLY&&send<=2*enemies,"unbounded response");
            check(n<=1?send<=n:send*2<=n,"abandoned post");
            check((n>0&&enemies>0)==(send>0),"no response");
            check(rushers(n,enemies)<=PORT&&rushers(n,enemies)<=n,"invented rushers");
            if(enemies>0&&n>0)check(rushers(n,enemies)<n,"abandoned ram");
        }
        var army=new Campaign.Party();
        army.kind=Dominion.NOBLE;
        int fit=0;
        for(int i=0;i<24;i++){
            int role=Deployment.enemyRole(army,i);
            if(rushing(role,i==0,-1,-5,0))fit++;
        }
        check(fit>=2&&rushers(fit,1)==2,"noble file collision");
        check(!rushing(2,false,0,-5,0)&&!rushing(1,true,0,-5,0)&&!rushing(1,false,4,-5,12),"stripped posts");
        check(!rushing(1,false,0,-14,0)&&!rushing(1,false,0,2,0),"wrong approach");
        check(atPassage(-1,.2,0)&&!atPassage(4,.2,0)&&!atPassage(-1,.2,12),"aperture");
        check(!sameCourt(false,false,4,0)&&!sameCourt(true,false,-2,0),"target behind shutter");
        check(sameCourt(true,false,4,0)&&sameCourt(false,true,2,0)&&sameCourt(false,false,-3,0),"safe behind enemy");
        check(!sameCourt(true,true,1,14),"reached the battlement");
    }
    private static void positions(int line,int wing,int weak){
        for(boolean stakes:new boolean[]{true,false})for(boolean lost:new boolean[]{true,false}){
            var posts=new HashSet<Post>();
            for(int i=0;i<STAND;i++){
                var p=stand(i,line,wing,stakes,lost,weak);
                check(posts.add(p),"double allocated "+p);
                int dx=p.across(),dz=p.depth()-14;
                check(dx*dx+dz*dz<=49,"guard outside objective "+p);
                check(Math.abs(dx)<=4&&p.depth()<=17,"out of street");
                check(!stakes||p.depth()>line,"left guard in front of new rail");
                if(i==0)check(dx==weak&&dz==1,"reserve ignored side");
            }
        }
        var before=new HashSet<Post>();var after=new HashSet<Post>();
        for(int i=0;i<WAVE;i++){
            check(before.add(advance(i,line,wing,true,-5,weak)),"overlapping approach");
            check(after.add(advance(i,line,wing,false,3,weak)),"overlapping exits");
            int lane=gap(i,wing,weak);
            check(Math.abs(lane)>wing&&Math.abs(lane)<=wing+2,"blocked lane");
            if(i<4||weak==0)check(Integer.signum(lane)==flank(i),"lost flank");
            else check(Integer.signum(lane)==weak,"ignored weak side");
            var p=advance(i,line,wing,true,line-2,weak);
            check(p.across()==lane&&p.depth()>line,"turn before passing fence");
            check(advance(i,line,wing,true,line+.2,weak).equals(p),"turn on top of fence");
            var end=advance(i,line,wing,false,line-2,weak);
            check(advance(i,line,wing,true,line+1,weak).equals(end),"late diversion");
            if(i>=4)check(Math.abs(end.across())==1,"exploit the opening");
        }
    }
    private static void marks(){
        check(threat(Motion.CALM,false,true,true)==0&&threat(Motion.CRAFT,false,false,false)==0,"idle workman exposed");
        int ladder=threat(Motion.CLIMB,false,false,false),blade=threat(Motion.CHOP,false,true,false);
        int handy=threat(Motion.HURL,false,false,false),rope=threat(Motion.LANYARD,false,false,false);
        check(threat(Motion.CRAFT,false,false,true)>blade&&blade>ladder&&ladder>rope&&handy==rope&&rope>0,"work priorities");
        check(threat(Motion.CALM,true,false,false)==ladder&&threat(Motion.CHOP,false,false,false)==0,"wall rules");
        for(boolean high:new boolean[]{true,false}){
            double limit=TroopKit.bowRange(high);limit*=limit;
            check(!shot(high,limit,false,0)&&shot(high,limit-.1,false,2),"range");
            check(!shot(high,16,false,0)&&!shot(high,36,true,0)&&!shot(high,36,false,3),"weapon and numbers");
            check(shot(high,36,false,0),"open target ignored");
        }
        check(shot(true,900,false,0)&&!shot(false,900,false,0),"wall range");
        var flag=new GateControl();
        for(int i=0;i<GateControl.HOLD-1;i++)flag.step(true,2,0);
        flag.step(true,2,1);flag.step(true,2,0);
        check(!flag.taken(),"reserve failed to contest");
        flag.step(true,2,0);check(flag.taken(),"capture stalled");
    }
    private static void road(long seed){
        var atlas=Terrain.atlas(seed);
        for(var place:Realm.PLACES)if(place.town()){
            towns++;
            int x=place.bx(),z=place.bz()-Realm.WALL;
            var line=Entrenchment.choose(x,z,(a,b)->{
                var q=atlas.column(a,b);
                return q.flooded()?Entrenchment.CLOSED:q.floor()+1;
            });
            if(line==null)continue;
            int depth=line.z()-z;
            for(int i=0;i<WAVE;i++){
                int lane=gap(i,line.wing(),-1);
                int previous=line.y();
                for(int j=-2;j<=2;j++){
                    var q=atlas.column(x+lane,line.z()+j);
                    check(!q.flooded()&&!line.at(x+lane,line.y(),line.z()+j)&&Math.abs(q.floor()+1-previous)<=1,
                            "bad lane "+place.name()+" "+seed);
                    previous=q.floor()+1;
                }
                lanes++;
            }
            check(depth>=6&&depth<=10,"unsupported setback");
        }
    }
    public static void main(String[] args){
        limits();marks();postern();breachPressure();crest();
        for(int line=6;line<=10;line++)for(int wing=1;wing<=2;wing++)
            for(int weak=-1;weak<=1;weak++)positions(line,wing,weak);
        for(long seed:new long[]{143748,143749,1,0,-45190,7081,42,35,902871,9387})road(seed);
        check(towns==160&&lanes>=towns*4,"too few working streets");
        System.out.println("GATE_DRILL_OK checked="+checked+" towns="+towns+" lanes="+lanes);
    }
}

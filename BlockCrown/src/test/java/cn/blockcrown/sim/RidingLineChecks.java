package cn.blockcrown.sim;

import static cn.blockcrown.sim.RidingLine.*;

public final class RidingLineChecks {
    private static int total;
    private static void check(boolean pass,String what){
        total++;if(!pass)throw new AssertionError(what);
    }
    private static final Floor FLAT=(x,z)->81;
    private static void slots(){
        for(int command=1;command<=4;command++)for(int i=0;i<32;i++){
            var p=wing(i,command);
            check((p.x()<0)==(i%2==0)&&p.z()<0,"slot mirrored");
            check(Math.abs(p.x())>(command==2?6:2),"room for infantry");
            for(int j=0;j<i;j++){
                var q=wing(j,command);
                check(Math.hypot(q.x()-p.x(),q.z()-p.z())>2.23,"horse separation");
            }
        }
    }
    private static void predictions(){
        var a=lead(0,0,0,12,.21,0,.35);
        check(a!=null&&a.x()>1.6&&a.x()<=1.85&&a.z()==12,"sideways lead");
        check(lead(0,0,0,2,.26,.31,.45)==null,"short thrust");
        check(lead(0,0,0,16,8,0,.42)==null&&lead(0,0,0,16,0,0,.26)==null,"teleport or still");
        check(lead(0,0,0,12,Double.NaN,0,.4)==null,"bad motion");
    }
    private static void arcs(){
        for(int deg=0;deg<360;deg+=5){
            double theta=Math.toRadians(deg),fx=Math.sin(theta),fz=Math.cos(theta);
            for(boolean shield:new boolean[]{false,true})for(int side:new int[]{1,-1}){
                double x=5180.5,z=-2808.87;
                var t=turn(x,81,z,fx,fz,side,shield,FLAT);
                check(t!=null&&t.wing()==side,"predicted flank");
                double forward=(t.through().x()-x)*fx+(t.through().z()-z)*fz;
                double width=(t.bend().x()-x)*fz-(t.bend().z()-z)*fx;
                check(shield?forward<0:forward>8,"correct side of contact");
                check(Math.signum(width)==side&&Math.abs(width)>8.95,"outside turn");
                check(Math.hypot(t.bend().x()-x,t.bend().z()-z)<17,"contact, not original deployment");
                var line=new Circuit();
                line.start(t,1);
                check(line.next(6,x,z)==t.through()&&!line.rounding(),"run through");
                check(line.next(25,t.through().x(),t.through().z())==t.bend()&&line.rounding(),"turn");
                check(line.next(51,t.bend().x(),t.bend().z())!=null,"recover");
                check(line.next(75,t.bend().x(),t.bend().z())==t.bend(),"do not waste approach during recovery");
                check(line.next(REST+1,t.bend().x(),t.bend().z())==null&&!line.active(),"release for second pass");
            }
        }
        int[] tests={0};
        var t=turn(.5,81,.5,0,1,-1,false,(x,z)->{tests[0]++;return x<-3?CLOSED:81;});
        check(t!=null&&t.wing()==1&&tests[0]<=44,"closed flank fallback and cap");
        check(turn(0,81,0,0,1,-1,false,(x,z)->z>4?78:81)==null,"drop");
        check(turn(0,81,0,0,1,1,false,(x,z)->z==6?CLOSED:81)==null,"one block gap");
        check(turn(0,81,0,0,0,1,true,FLAT)==null,"no heading");
        var line=new Circuit();
        line.start(t,0);line.next(4,0,0);
        check(line.next(36,0,0)==null&&line.stuck(),"jam abort");
        var escape=breakaway(5,81,0,0,0,1,FLAT);
        check(escape!=null&&Math.hypot(escape.bend().x(),escape.bend().z())>12,"escape swing");
        check(breakaway(5,81,0,0,0,1,(x,z)->Math.abs(z)>3?CLOSED:81)==null,"no unsafe retry");
        check(breakaway(13,81,0,0,0,1,FLAT)==null,"already clear");
        line.start(t,0);line.clear();
        check(line.next(20,0,0)==null&&!line.stuck(),"recall");
    }
    private static void strides(){
        var path=new Approach();
        for(int deg=0;deg<360;deg+=10){
            double heading=Math.toRadians(deg),dx=Math.cos(heading),dz=Math.sin(heading);
            double x=1002.5,z=3023.5;
            path.reset(x,z);
            for(int i=1;i<=30;i++){
                // Grid navigation makes small left and right corrections.
                double drift=i%2==1?.156:0;
                double d=path.step(x+.35*i*dx+drift*dz,z+.35*i*dz-drift*dx,5);
                check(i<15?d<5:d==5,"grid correction charge");
                check(dx*path.dx()+dz*path.dz()>.86,"bearing follows road");
            }
            path.reset(x,z);
            for(int i=1;i<=28;i++){
                double a=Math.min(3.8,i*.25),b=(i*.25-a);
                check(path.step(x+a*dx+b*dz,z+a*dz-b*dx,5)<5,"no charge by corner");
            }
            path.reset(x,z);
            for(int i=1;i<=120;i++){
                double a=(i%14)*.31,b=(i/14%2)==0?a:4.34-a;
                check(path.step(x+b*dx,z+b*dz,5)<5,"no shuttle charge");
            }
        }
        var lance=new LanceRun();
        lance.follow(44,0,0,path);
        for(int i=1;i<=18;i++)lance.follow(44,.31*i,(i%2)*.13,path);
        check(lance.gauge()==100&&lance.aimed(8,0)&&!lance.aimed(3,0),"real run and bearing");
        check(lance.onHorse(44)&&!lance.onHorse(45),"horse sampled at release");
        for(int order=0;order<=FieldOrders.STOP;order++){
            boolean charging=order==Lineup.CHARGE||order==Lineup.WHEEL;
            check(lance.couch(order,8,0)==charging,"order before release "+order);
            check(Motion.strike(3,0,1,true,lance.couch(order,8,0))==(charging?Motion.COUCH:Motion.THRUST),"correct weapon stroke "+order);
        }
        check(!lance.couch(Lineup.CHARGE,4,0),"no charge behind");
        check(lance.lowering(15,0)&&!lance.aimed(15,0)&&lance.consume(15,0)==0,"wind-up never extends reach");
        check(!lance.lowering(21,0)&&!lance.lowering(4,0)&&!lance.lowering(7,6),"no remote or sideways wind-up");
        lance.follow(44,5.58,0,path);
        check(!lance.lowering(10,0)&&!lance.couch(Lineup.WHEEL,8,0),"stationary hand");
        check(lance.consume(8,0)==0,"manual stationary charge");
        check(lance.gauge()==100,"single navigation gap");
        lance.follow(44,5.58,0,path);
        check(lance.gauge()==0&&!lance.couch(Lineup.CHARGE,8,0),"stalled horse");
        for(int i=1;i<=16;i++)lance.follow(44,5.58+i*.36,0,path);
        check(lance.gauge()==100,"rebuilt charge");
        lance.spend(REST);
        check(!lance.lowering(15,0),"spent charge");
        for(int i=1;i<REST;i++)lance.follow(44,11.34+i*.36,0,path);
        check(lance.gauge()==0,"real recovery");
        lance.follow(44,102,0,path);
        check(lance.gauge()==0,"no teleport");
        for(int i=1;i<=60;i++)lance.follow(44,102+.12*i,0,path);
        check(lance.gauge()==0,"too slow");
        for(int i=1;i<=16;i++)lance.follow(44,109.2+i*.36,0,path);
        lance.follow(45,115.32,0,path);
        check(lance.gauge()==0&&lance.onHorse(45)&&!lance.onHorse(44),"changed mount");
        lance.spend(REST);
        for(int i=0;i<REST;i++)lance.halt();
        for(int i=1;i<REST;i++){lance.dismount();check(lance.recovering()&&!lance.onHorse(45),"repeated orders spent recovery "+i);}
        lance.dismount();check(!lance.recovering(),"resting while stopped");
        for(int i=0;i<=11;i++)lance.follow(1,.5*i,0,path);
        check(lance.couch(Lineup.CHARGE,8.5,0),"began frontal run");
        lance.commit();
        for(int i=0;i<Motion.delay(Motion.COUCH);i++)lance.follow(1,5.5,0,path);
        check(Motion.within(Motion.COUCH,10,1)&&!lance.couch(Lineup.CHARGE,8.5,0)&&
            !lance.impact(Lineup.CHARGE,1,0),"stationary horse retained impact");
        for(int trial=0;trial<8;trial++){
            lance.dismount();
            for(int i=0;i<=11;i++)lance.follow(1,.5*i,0,path);
            check(lance.couch(Lineup.CHARGE,8.5,0),"cannot start run "+trial);
            lance.commit();
            double x=5.5,z=0;
            for(int tick=1;tick<=Motion.delay(Motion.COUCH);tick++){
                check(!lance.impact(Lineup.CHARGE,1,0),"early contact");
                boolean pause=trial==1&&tick==1||trial==2&&tick==3||trial==3&&tick>1;
                if(trial==4)z+=.4;
                else if(!pause)x+=trial==5?2.4:trial==6?-.4:.4;
                lance.follow(trial==7&&tick==2?2:1,x,z,path);
            }
            boolean advanced=trial<3;
            for(int order=0;order<=FieldOrders.STOP;order++)
                check(lance.impact(order,1,0)==(advanced&&(order==Lineup.CHARGE||order==Lineup.WHEEL)),
                    "winding through terrain "+trial+" order "+order);
            if(!advanced)check(!lance.crossing(Lineup.CHARGE,1,0),"unsafe exit after interruption "+trial);
            lance.spend(REST);
            check(!lance.impact(Lineup.CHARGE,1,0),"repeated contact");
            for(int i=0;i<REST;i++)lance.dismount();
        }
    }
    /** The downhill approach on the actual meadow run slows on the
     * two lip blocks. The point still has to close to ordinary range. */
    private static void downhill(){
        double[] edge={.39848,.21757,.11886,.06487,.21635,.29870,.347,.185,.180};
        double base=5243.38317,target=5248.5;
        for(int orientation=0;orientation<8;orientation++){
            double a=orientation*Math.PI/4,fx=Math.cos(a),fz=Math.sin(a);
            var path=new Approach();var lance=new LanceRun();
            double x0=7013,z0=-5243;
            double tx=x0+(target-base)*fx+.5*fz,tz=z0+(target-base)*fz-.5*fx;
            for(int i=-18;i<=0;i++)lance.follow(1,x0+i*.39*fx,z0+i*.39*fz,path);
            double d=0;
            for(int i=0;i<edge.length;i++){
                d+=edge[i];
                lance.follow(1,x0+d*fx,z0+d*fz,path);
                check(lance.couch(Lineup.CHARGE,tx,tz),"lost a moving horse at the lip "+orientation+"/"+i);
                if(i==5)lance.commit();
                if(i>=5&&i<8)check(!lance.impact(Lineup.CHARGE,fx,fz),"early downhill strike");
            }
            double dz=target-base-d;
            check(lance.impact(Lineup.CHARGE,fx,fz)&&Motion.within(Motion.COUCH,dz*dz+.25+1.85*1.85,.95),
                    "downhill point lost before contact");
            check(!lance.impact(Lineup.HOLD,fx,fz),"hold after the slope");
        }
        // A pillar, a sustained crawl and a turn at the same lip cannot
        // inherit the speed of the last full galloping stride.
        for(int trial=0;trial<5;trial++){
            var path=new Approach();var lance=new LanceRun();
            for(int i=0;i<=18;i++)lance.follow(1,i*.39,0,path);
            double x=18*.39,z=0;
            for(int i=0;i<6;i++){
                if(trial==1)x+=.12;
                if(trial==2)x-=.11;
                if(trial==3)z+=.11;
                if(trial==4)x+=.04;
                lance.follow(1,x,z,path);
            }
            check(lance.gauge()==0&&!lance.couch(Lineup.CHARGE,x+3,z),"borrowed gallop "+trial);
        }
        var player=new LanceRun();
        for(int i=0;i<=18;i++)player.sample(2,0,i*.39,0);
        player.sample(2,0,18*.39+.119,0);player.sample(2,0,18*.39+.184,0);
        check(player.gauge()==0,"NPC navigation affected manual control");
    }
    private static void woodland(){
        // A straight charge on the atlas at the moment the old path
        // turned to an adjacent waypoint. Reproduce t=89..92 and its
        // missed impact before exercising the short horse control.
        double x=-3462.8568811938308,z=209.3719486864536,tx=-3463.5,tz=213.5;
        double n=Math.hypot(tx-x,tz-z),dx=(tx-x)/n,dz=(tz-z)/n;
        var map=Terrain.atlas(143748);
        var p=finish(x,119,z,dx,dz,(i,j)->map.column(i,j).floor()+1);
        check(p!=null&&p.x()<x&&p.z()>z&&p.z()<tz,"clear approach to the woodland line");
        for(int i=0;i<2;i++){
            var path=new Approach();var lance=new LanceRun();
            for(int j=-15;j<=0;j++)lance.follow(3,x,z+j*.395,path);
            check(lance.couch(Lineup.CHARGE,tx,tz),"unarmed at woodland release");
            lance.commit();
            if(i==0){
                lance.follow(3,-3462.63282924522,209.55871376110505,path);
                lance.follow(3,-3462.4377469259503,209.82634974904948,path);
                lance.follow(3,-3462.26799666481,210.14200137909418,path);
            }else for(int j=1;j<=3;j++)lance.follow(3,x+(p.x()-x)*j*.21,z+(p.z()-z)*j*.21,path);
            check(lance.impact(Lineup.CHARGE,dx,dz)==(i==1),"bent pass must miss, straight pass must retain force");
            check(lance.crossing(Lineup.CHARGE,dx,dz)&&!lance.crossing(Lineup.HOLD,dx,dz),"moving exit or recall");
            lance.spend(REST);
            check(!lance.crossing(Lineup.CHARGE,dx,dz),"spent wing");
        }
        for(int i=0;i<8;i++){
            double a=i*Math.PI/4,fx=Math.cos(a),fz=Math.sin(a);
            var v=finish(.5,119,.5,fx,fz,(j,k)->119);
            check(v!=null&&Math.abs(Math.hypot(v.x()-.5,v.z()-.5)-1.65)<1e-7,"steering "+i);
            for(int obstacle:new int[]{CLOSED,117,121}){
                int u=(int)Math.floor(v.x()+fz*.7),w=(int)Math.floor(v.z()-fx*.7);
                check(finish(.5,119,.5,fx,fz,(j,k)->u==j&&w==k?obstacle:119)==null,"unchecked hoof "+i);
            }
        }
        check(finish(x,119,z,0,0,(i,j)->119)==null&&finish(x,119,z,Double.NaN,0,(i,j)->119)==null,"invalid heading");
    }
    private static void campaignGround(){
        var m=Terrain.atlas(143748);
        int good=0,closed=0;
        for(var site:Realm.PLACES){
            int x=site.bx(),z=site.bz()-(site.town()?93:62);
            int y=m.column(x,z).floor()+1;
            for(int side:new int[]{-1,1}){
                var r=turn(x+.5,y,z+.5,0,-1,side,false,(a,b)->{
                    var col=m.column(a,b);
                    return col.flooded()||col.span()?CLOSED:col.floor()+1;
                });
                if(r==null){closed++;continue;}
                good++;
                for(var p:new Place[]{r.through(),r.bend()}){
                    var col=m.column((int)Math.floor(p.x()),(int)Math.floor(p.z()));
                    check(!col.flooded()&&!col.span()&&col.floor()+1==p.y(),"real terrain");
                }
            }
        }
        check(good>12,"no rideable sites");
        System.out.println("RIDING_TERRAIN open="+good+" declined="+closed);
    }
    public static void main(String[] args){
        slots();predictions();arcs();strides();downhill();woodland();campaignGround();
        System.out.println("RIDING_LINE_OK checks="+total);
    }
}

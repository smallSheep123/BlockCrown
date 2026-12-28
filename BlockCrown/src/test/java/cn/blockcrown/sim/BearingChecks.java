package cn.blockcrown.sim;

import static cn.blockcrown.sim.Civic.*;
import static cn.blockcrown.sim.Motion.*;
import java.util.EnumSet;

/** Check combat beats, public knowledge, alarm priorities, and executable market quotes. */
public final class BearingChecks {
    private static int count;
    private static void check(boolean value,String reason){count++;if(!value)throw new AssertionError(reason);}
    private static void motion(){
        for(int k=CUT;k<=RECOIL;k++){
            int length=duration(k);
            check(length>=8&&length<=60,"clip length "+k);
            check(envelope(-1,k)==0&&envelope(0,k)==0&&envelope(length,k)==0,"clip endpoints");
            for(int i=0;i<4*length;i++){
                float pulse=envelope(i/4f,k);check(pulse>=0&&pulse<=1,"overshoot");
            }
            if(k<=BASH){
                check(delay(k)>=3&&delay(k)<length-4&&envelope(delay(k),k)>.95,"invisible impact");
                check(within(k,reach(k)*reach(k),1)&&!within(k,reach(k)*reach(k)+.001,1),"range");
                check(!within(k,3,-.05)&&!within(k,3,Double.NaN),"back swing");
                check(within(k,2,.8)&&!within(k,Double.NaN,1),"contact cone");
            }else check(delay(k)==0&&!within(k,.5,1),"noncombat action");
        }
        check(!within(COUCH,9,.52)&&within(CUT,4,.52),"cavalry cone");
        for(int face=0;face<32;face++)for(int swing=0;swing<12;swing++){
            check(strike(3,face,swing,true,true)==COUCH&&strike(3,face,swing,true,false)==THRUST,"rider");
            check(strike(2,face,swing,false,false)==BASH,"archer");
            for(int role=0;role<2;role++){
                int a=strike(role,face,swing,false,false);
                check(a>=CUT&&a<=BASH&&a!=COUCH,"invalid blow");
            }
        }
    }
    private static void activity(){
        for(int worker=0;worker<10;worker++){
            var civil=EnumSet.noneOf(Duty.class);var patrol=EnumSet.noneOf(Duty.class);
            for(int h=0;h<24;h++){
                civil.add(duty(h,worker,false,false));patrol.add(duty(h,worker,true,false));
                check(duty(h,worker,true,true)==Duty.ALARM&&duty(h,worker,false,true)==Duty.SHELTER,"alarm");
                check(duty(h,worker,false,false)==duty(h+24,worker,false,false),"drift");
            }
            check(civil.equals(EnumSet.of(Duty.HOME,Duty.MEAL,Duty.WORK,Duty.MARKET)),"daily cycle");
            check(patrol.equals(EnumSet.of(Duty.PATROL,Duty.WATCH)),"watch");
        }
        var c=Campaign.create(7849);
        for(var p:c.parties){p.x=-80;p.y=-80;}
        var brigand=c.parties.stream().filter(p->p.kind==1&&p.count>0).findFirst().orElseThrow();
        for(int i=0;i<c.sites.size();i++){
            var s=c.sites.get(i);
            check(threat(c,i)<0,"phantom alarm");
            for(int w=0;w<6;w++){
                check(!role(i,w).isBlank(),"missing trade");
                for(int visit=0;visit<6;visit++)check(!news(c,i,w,visit).isBlank(),"news");
            }
            brigand.x=s.x+5;brigand.y=s.y;
            check(threat(c,i)==c.parties.indexOf(brigand)&&news(c,i,1,1).contains(brigand.name),"warning");
            brigand.x=s.x+6;check(threat(c,i)<0,"all clear");
            brigand.x=-80;brigand.y=-80;
            s.lord=Dominion.HOLDER;s.tax=2;
            check(news(c,i,0,0).contains("税"),"high tax");
        }
    }
    private static void market(){
        var c=Campaign.create(131);
        int quoted=0;
        for(int i=0;i<c.sites.size();i++){
            var s=c.sites.get(i);
            c.setFoot(Terrain.blockX(s.x),Terrain.blockZ(s.y),true);
            int money=c.gold=300,load=c.load();
            var q=TradeGuide.best(c,i);
            if(q==null)continue;
            quoted++;
            check(q.start()==i&&i!=q.end()&&q.profit()>0&&q.quantity()<=10,"bad quote");
            c.command("buy",q.good(),q.quantity());
            check(c.gold==money-q.cost()&&c.load()==load+q.quantity(),"price ladder buy");
            var b=c.sites.get(q.end());
            c.setFoot(Terrain.blockX(b.x),Terrain.blockZ(b.y),true);
            c.command("sell",q.good(),q.quantity());
            check(c.gold==money+q.profit()&&c.load()==load,"price ladder sell");
        }
        check(quoted>=20,"no useful quotes");
        c.gold=0;check(TradeGuide.best(c,0)==null,"cash");
        c.gold=500;c.cargo[2]=c.capacity()-c.load();check(TradeGuide.best(c,c.here)==null,"full cart");
        c.cargo[2]=0;c.domain.siege=0;
        check(TradeGuide.best(c,0)==null&&TradeGuide.best(c,-1)==null&&TradeGuide.best(c,999)==null,"blocked");
    }
    private static void deployments(){
        var land=new FieldPlan(0,0,0,1,9,false);
        var pass=new FieldPlan(0,0,1,0,3,true);
        var styles=EnumSet.noneOf(FieldPlan.Opening.class);
        for(int i=0;i<16;i++){
            var tactic=land.opening(i);
            styles.add(tactic);
            check(!pass.opening(i).wheels,"horse flank on bridge");
            for(boolean riding:new boolean[]{false,true}){
                check(!tactic.waits(50,64,riding),"ignore close attack");
                check(!tactic.waits(160,400,riding),"ranks stuck");
            }
        }
        check(styles.size()==4,"limited approaches");
        int[] pressure=new int[9];
        for(int j=0;j<18;j++){
            double closest=Double.POSITIVE_INFINITY;int pick=-1;
            for(int i=0;i<9;i++){
                int dx=i-j%9;
                double score=FieldPlan.threat((i==4?18:19)*(i==4?18:19)+dx*dx,dx,pressure[i],false,false,false,false,false);
                if(score<closest){closest=score;pick=i;}
            }
            pressure[pick]++;
        }
        for(int n:pressure)check(n>=1&&n<=3,"all reached the centre");
        // A single advanced horse or two should not pull the whole force
        // off the remaining line. Contact in reach is tested separately below.
        int[] raid=new int[14];
        for(int j=0;j<25;j++){
            double bestCost=Double.POSITIVE_INFINITY;int choice=-1;
            for(int i=0;i<raid.length;i++){
                double along=i==0?7:17,dx=(i==0?0:i-7)-(j%13-6);
                double score=FieldPlan.threat(along*along+dx*dx,dx,raid[i],false,j%3==0,false,false,i==0);
                if(score<bestCost){bestCost=score;choice=i;}
            }
            raid[choice]++;
        }
        check(raid[0]>=1&&raid[0]<=7,"all chased one rider "+raid[0]);
        check(java.util.Arrays.stream(raid).filter(n->n!=0).count()>=11,"ignored line");
        for(double d=6;d<400;d+=.5){
            double near=FieldPlan.threat(5,0,4,false,false,false,false,false);
            check(near<FieldPlan.threat(d,0,0,true,false,false,false,true),"bypass immediate threat");
        }
    }
    private static void sunlight(){
        var c=Campaign.create(124);
        check(c.sunTicks()%24000==0,"first dawn");
        for(int i=0;i<480;i++){
            c.time=i;
            check(c.sunTicks()>=0&&c.sunTicks()%24000==Math.floorMod((c.hour()-6)*1000+c.minute()*100/6,24000),"clock projection");
        }
        c.time=Integer.MAX_VALUE;
        check(c.sunTicks()>Integer.MAX_VALUE,"long campaigns");
    }
    private static void lances(){
        for(int a=0;a<360;a+=15){
            double r=Math.toRadians(a),dx=-Math.sin(r),dz=Math.cos(r);
            var j=new LanceRun();
            for(int t=0;t<10;t++){
                j.sample(5,dx*t*.5,dz*t*.5,a);
                check(j.gauge()==10*t||j.gauge()==10*t-1,"approach "+a+" / "+t);
                check(j.consume(dx*6,dz*6)==0,"early contact");
            }
            j.sample(5,dx*5,dz*5,a);
            check(j.gauge()==100&&!j.recovering(),"lance ready "+a);
            check(!j.aimed(dx*4,dz*4)&&!j.aimed(dx*15,dz*15),"rear or distant target");
            check(j.consume(dx*5+dz,dz*5-dx)==0&&j.gauge()==100,"side target spent charge");
            check(j.consume(dx*7,dz*7)==11&&j.gauge()==0,"frontal charge");
            check(j.consume(dx*7,dz*7)==0&&j.recovering(),"sweep bonus repeated");
            for(int t=1;t<LanceRun.RECOVERY;t++){
                j.sample(5,dx*(5+t*.5),dz*(5+t*.5),a);
                check(j.gauge()==0&&j.recovering(),"reload");
            }
            for(int t=0;t<12;t++)j.sample(5,dx*(20+t*.5),dz*(20+t*.5),a);
            check(j.gauge()==100&&!j.recovering(),"second pass");
            j.sample(5,dx*25.5,dz*25.5,a);
            check(j.gauge()==100,"one missing move packet");
            j.sample(5,dx*25.5,dz*25.5,a);
            check(j.gauge()==0,"stood still");
            for(int t=0;t<22;t++)j.sample(5,-dx*t*.5,-dz*t*.5,a);
            check(j.gauge()==0,"backward run");
            for(int t=0;t<22;t++)j.sample(5,-dz*t*.5,dx*t*.5,a);
            check(j.gauge()==0,"sideways run");
        }
        var j=new LanceRun();
        j.sample(3,100,20,0);j.sample(3,100,70,0);
        check(j.gauge()==0,"teleport");
        for(int i=0;i<12;i++)j.sample(3,100,70+i*.46,0);
        check(j.gauge()==100,"straight");
        j.sample(3,100.45,75.06,-90);
        check(j.gauge()<10,"hard turn");
        j.sample(4,100.45,75.06,-90);
        check(j.gauge()==0,"changed mount");
        for(int i=0;i<220;i++){
            double a=Math.toRadians(i*10);
            j.sample(4,2*Math.cos(a),2*Math.sin(a),i*10);
            check(j.gauge()<100,"circling");
        }
        for(int t=0;t<28;t++)j.sample(4,0,t*.2,0);
        float slow=j.consume(0,8);
        check(slow>5&&slow<5.3f,"slow bonus");
        j.dismount();
        check(j.gauge()==0&&j.recovering(),"dismount did not preserve recovery");
    }
    private static LanceRun approaching(){
        var run=new LanceRun();
        for(int i=0;i<=10;i++)run.sample(7,0,i*.5,0);
        check(run.brace(),"could not lower lance");
        return run;
    }
    private static void braces(){
        check(LanceRun.WINDOW==16&&LanceRun.RECOVERY==30,"lance timings");
        for(int a=0;a<360;a+=15){
            double r=Math.toRadians(a),dx=-Math.sin(r),dz=Math.cos(r);
            double x=10121.5,z=-3391.5;
            var run=new LanceRun();
            for(int t=0;t<10;t++){
                run.sample(7,x+dx*(t-10)*.5,z+dz*(t-10)*.5,a);
                check(!run.brace()&&!run.braced(),"braced before full run");
            }
            run.sample(7,x,z,a);
            check(run.contact(x+dx,z+dz)==-1,"passive impact");
            check(run.brace()&&run.braced()&&!run.brace(),"double brace");
            for(double[] point:new double[][]{
                {.65,0},{.64999,0},{.65,.8},{2,.8},{2,-.8},{2,.80001},{2,-.80001},
                {3.5,.8},{3.50001,0},{-1,0},{0,.5},{1.2,.12}}){
                double f=point[0],s=point[1];
                double d=run.contact(x+dx*f+dz*s,z+dz*f-dx*s);
                boolean valid=f>=.65&&f<=3.5&&Math.abs(s)<=.8&&f>=.72*Math.hypot(f,s);
                check(valid?Math.abs(d-f)<1e-9:d==-1,"contact "+a+" / "+f+" / "+s);
            }
            check(run.contact(Double.NaN,z)==-1&&run.contact(x,Double.POSITIVE_INFINITY)==-1,"invalid target");
            check(run.braced()&&run.gauge()==100,"query spent the run");
            check(run.consume(x+dx*2,z+dz*2)==11&&!run.braced()&&run.recovering(),"first contact");
            check(!run.brace()&&run.contact(x+dx,z+dz)==-1&&run.consume(x+dx,z+dz)==0,"second contact");
        }
        var run=approaching();
        double z=5;
        for(int t=1;t<LanceRun.WINDOW;t++){
            if(t!=9)z+=.5;
            run.sample(7,0,z,0);
            check(run.braced()&&!run.brace()&&run.gauge()==100,"window cut short");
            check((run.contact(0,z+2)>0)==(t!=9),"hit during missing movement");
            if(t==9)check(run.consume(0,z+2)==0&&run.braced()&&run.gauge()==100,"manual strike spent a stalled run");
        }
        run.sample(7,0,z+=.5,0);
        check(!run.braced()&&!run.brace()&&!run.recovering()&&run.gauge()==0,"miss refreshed the run");
        check(run.contact(0,z+1)==-1&&run.consume(0,z+1)==0,"expired charge");
        for(int t=1;t<=10;t++)run.sample(7,0,z+t*.5,0);
        check(run.brace(),"fresh run after a miss");
        run.dismount();
        check(!run.braced()&&run.gauge()==0,"held through dismount");
        run=approaching();run.sample(8,0,5.5,0);
        check(!run.braced()&&run.gauge()==0,"held through mount swap");
        run=approaching();run.spend(86);
        check(!run.braced()&&run.gauge()==0&&run.recovering(),"held through spend");
        run=approaching();run.sample(7,0,5.01,0);run.sample(7,0,5.02,0);
        check(!run.braced()&&run.gauge()==0,"held through stop");
        run=approaching();run.sample(7,0,4.5,0);
        check(!run.braced()&&run.gauge()==0,"backwards impact");
        run=approaching();run.sample(7,.3,5.4,-37);
        check(!run.braced()&&run.gauge()==0,"held through sharp turn");
        run=approaching();run.sample(7,0,5,-90);
        check(!run.braced()&&run.gauge()==0,"turned in place");
        run=approaching();run.sample(7,.2,5.5,-22);
        check(run.braced()&&run.contact(1.1,8)==-1&&run.contact(-.5,8)==2.5,"bent the original axis");
    }
    public static void main(String[] args){
        motion();activity();market();sunlight();deployments();lances();braces();
        System.out.println("Bearing checks passed "+count);
    }
}

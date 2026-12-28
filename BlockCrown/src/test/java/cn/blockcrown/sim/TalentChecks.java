package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.Talents.*;

/** Run with just the simulation classes. No Minecraft or test framework needed. */
public final class TalentChecks {
    private static int assertions;
    private static final FieldDeeds WITNESS=new FieldDeeds(3,3,3,0,-1,-1);
    private static void check(boolean ok,String reason){
        assertions++;if(!ok)throw new AssertionError(reason);
    }
    private static boolean close(double a,double b){return Math.abs(a-b)<.00001;}
    private static Campaign fresh(){return Campaign.create(143748L);}
    private static int band(Campaign c){
        for(int i=0;i<c.parties.size();i++){
            Campaign.Party p=c.parties.get(i);
            if(p.kind==1&&p.count>0)return i;
        }
        throw new AssertionError("no active bandit");
    }
    private static Sortie full(){
        var s=new Sortie();
        for(int i=0;i<3;i++){
            s.hit(BLADE,100+i,10,2,2);
            s.hit(BOW,200+i,20,RANGE,2);
            s.hit(RIDE,300+i,30,2,5);
        }
        return s;
    }
    private static void ledger(Campaign c){
        // New opposing force, one read of the report before battle settlement.
        c.encounter=band(c);
        c.talents.settle(c,full(),WITNESS);c.battles++;c.encounter=-1;
    }
    private static void walk(Campaign c,int steps){
        c.paused=false;
        for(int i=0;i<steps;i++){c.time++;c.talents.march(c,1);}
        c.paused=true;
    }
    private static Campaign ready(){
        var c=fresh();
        for(int i=0;i<4;i++)ledger(c);
        walk(c,PER_ACTION*need(SPECIAL));
        for(int i=0;i<COUNT;i++)check(c.talents.ready(i),"not ready "+i);
        return c;
    }

    private static void freshAndProof(){
        var c=fresh();var t=c.talents;
        check(t.valid()&&!t.available()&&t.report(c).isEmpty(),"new record");
        check(close(t.pace(),1)&&t.command()==0&&t.pack(c)==0&&t.recovery()==LanceRun.RECOVERY,"starter unchanged");
        for(int k=0;k<COUNT;k++){
            check(t.ticket(k,1)<0&&t.level(k)==0&&t.points(k)==0&&t.bonus(k,4,18,true)==0,"starter effect");
            for(int a=0;a<640;a++)c.command("talent",k,a);
            check(t.selected(k)==0&&t.points(k)==0,"free progress");
        }
        var s=new Sortie();
        check(!s.hit(-1,3,1,1,1)&&!s.hit(MARCH,3,1,1,1)&&!s.hit(BOW,3,-1,1,1),"invalid class");
        check(!s.hit(RIDE,4,1,0,Float.NaN)&&!s.hit(BOW,4,1,Double.POSITIVE_INFINITY,5)&&
            !s.hit(BLADE,4,1,1,0)&&!s.hit(BLADE,4,1,1,-1),"fake hit");
        check(s.hit(BLADE,11,0,2,THRESHOLD-.01f)&&s.hit(BOW,9,1,RANGE-.01,1),"valid contact");
        check(!s.hit(RIDE,9,1,RANGE,2)&&!s.hit(BOW,9,0,1,2),"one target in one tick");
        check(s.hit(BOW,9,2,RANGE,THRESHOLD)&&s.hit(BOW,9,3,120,3),"cap lost normal attack");
        check(s.hit(RIDE,8,4,1,4),"lance contact");
        c.intercept(band(c));
        int funds=c.gold,training=c.xp;
        var deeds=new FieldDeeds(1,1,0,0,-1,-1);
        t.settle(c,s,deeds);
        check(t.points(BLADE)==2&&t.points(BOW)==3&&t.points(RIDE)==0,"wrong witness or distance");
        check(!s.hit(BOW,7,99,21,2)&&t.report(c).isEmpty(),"settled report reused");
        t.settle(c,s,WITNESS);t.settle(c,full(),WITNESS);
        check(t.points(BLADE)==2&&t.points(BOW)==3&&c.gold==funds&&c.xp==training,"double settlement");
        c.finishBattle(true,new int[4],0,0,null,deeds,false);
        check(c.battles==1&&t.lastGain(BOW)==3&&t.report(c).contains(name(BOW))&&t.valid(),"missing receipt");
        c.intercept(band(c));c.command("auto",0,0);
        check(t.points(BOW)==3&&t.points(BLADE)==2&&t.report(c).isEmpty(),"automatic battle trained hero");
        c=fresh();t=c.talents;
        t.settle(c,full(),WITNESS);
        check(t.lastDay()==0&&t.points(BLADE)==0,"training without a campaign encounter");
        c.encounter=band(c);t.settle(c,full(),null);
        check(t.lastDay()==0,"null field witness");
    }
    private static void fieldSkills(){
        var a=ready();var b=ready();
        for(int k=0;k<COUNT;k++){
            var first=a.talents;var second=b.talents;
            int left=first.ticket(k,1),right=first.ticket(k,2);
            check(left>0&&right>0&&left!=right&&first.ticket(k,0)==-1&&first.ticket(k,3)==-1,"bad ticket");
            a.command("talent",(k+1)%COUNT,left);
            check(first.selected((k+1)%COUNT)==(k==COUNT-1?1:0),"ticket applied elsewhere");
            a.encounter=band(a);a.command("talent",k,left);a.encounter=-1;
            a.domain.siege=0;a.command("talent",k,left);a.domain.siege=-1;
            check(first.selected(k)==0,"combat or siege selection");
            int log=a.chronicle.pages.size();
            a.command("talent",k,left);b.command("talent",k,right);
            for(int i=0;i<4;i++){a.command("talent",k,left);a.command("talent",k,right);}
            check(first.selected(k)==1&&second.selected(k)==2&&!first.ready(k)&&
                a.chronicle.pages.size()==log+1&&a.message.contains(name(k,2)),"seal was mutable "+k);
        }
        var one=a.talents;var two=b.talents;
        check(!one.available()&&one.level(BLADE)==2&&two.level(MARCH)==2,"pending badge");
        check(close(one.bonus(BLADE,10,1,false),.6)&&close(one.bonus(BLADE,10,1,true),.6),"heavy strikes");
        check(close(two.bonus(BLADE,10,1,false),.2)&&close(two.bonus(BLADE,10,1,true),1.4),"riposte");
        check(close(one.bonus(BOW,10,RANGE-.01,false),1)&&close(one.bonus(BOW,10,RANGE,false),.2)&&
            close(two.bonus(BOW,10,RANGE-.01,false),.2)&&close(two.bonus(BOW,10,RANGE,false),1),"bow boundary");
        check(close(one.bonus(RIDE,10,3,true),1)&&close(two.bonus(RIDE,10,3,false),.2)&&
            one.recovery()==30&&two.recovery()==25,"mount specialization");
        check(close(one.pace(),1.04)&&close(two.pace(),1.01)&&a.limit()==20&&b.limit()==22,"march alternatives");
        check(close(a.marchSpeed()/b.marchSpeed(),one.pace()/two.pace()),"actual speed");
        b.renown=90;b.career.rank=5;
        check(b.limit()==40&&two.pack(b)==4,"one spare place");
        int load=b.capacity();b.renown=100;
        check(b.limit()==40&&two.pack(b)==8&&b.capacity()==load+4,"capacity fallback");
        for(int i=0;i<12;i++)ledger(a);
        walk(a,PER_ACTION*need(TOP));
        for(int k=0;k<COUNT;k++)check(one.level(k)==TOP&&one.points(k)==need(TOP)&&one.selected(k)==1,"rank cap");
        check(one.distance()==0&&one.lastGain(RIDE)==0&&close(one.pace(),1.05)&&one.valid(),"maximum");
        check(close(two.bonus(BLADE,2000,2,true),DAMAGE_CAP)&&two.bonus(BLADE,Float.NaN,2,true)==0&&
            one.bonus(RIDE,0,3,true)==0&&one.bonus(BOW,8,-1,false)==0,"unsafe damage");
    }
    private static void economics(){
        var c=ready();var t=c.talents;
        c.xp=Campaign.XP[1];int gold=c.gold;
        var own=c.gear.own.clone();var worn=c.gear.worn.clone();
        int ticket=t.ticket(BLADE,1);
        c.command("talent",BLADE,ticket);c.command("talent",BLADE,ticket);
        check(c.xp==Campaign.XP[1]&&c.gold==gold&&Arrays.equals(own,c.gear.own)&&Arrays.equals(worn,c.gear.worn),"gear or XP spent");
        c.command("upgrade",1,1);c.command("upgrade",1,1);
        check(c.xp==0&&c.gold==gold-c.trainingPrice(1)&&c.trained==1&&t.points(BLADE)==24&&t.selected(BLADE)==1,"shared currency");
        ticket=t.ticket(BOW,2);
        for(int i=0;i<3;i++)ledger(c);
        c.command("talent",BOW,ticket);check(t.selected(BOW)==0&&t.ready(BOW),"stale rank");
        c.command("talent",BOW,t.ticket(BOW,2));check(t.selected(BOW)==2,"no choice with zero XP");
    }
    private static void miles(){
        var c=fresh();var t=c.talents;
        t.march(c,1);check(t.distance()==0,"paused");
        c.paused=false;
        t.march(c,0);t.march(c,-1);t.march(c,Double.NaN);t.march(c,200);
        check(t.distance()==0,"invalid or teleport");
        t.march(c,1);t.march(c,1);
        check(t.distance()==1,"two rewards for one step");
        c.time++;c.career.attached=0;t.march(c,1);c.career.attached=-1;
        c.time++;c.encounter=band(c);t.march(c,1);c.encounter=-1;
        c.time++;c.domain.siege=0;t.march(c,1);c.domain.siege=-1;
        check(t.distance()==1,"passive mileage");
        walk(c,PER_ACTION-2);check(t.points(MARCH)==0&&t.distance()==PER_ACTION-1,"early step");
        walk(c,1);check(t.points(MARCH)==1&&t.distance()==0,"step rollover");
        c=fresh();t=c.talents;
        c.command("wait",1,0);
        for(int ticks=0;ticks<160&&!c.paused;ticks++)c.tick();
        check(t.distance()==0,"camp training");
        c.safeUntil=100000;c.command("visit",1,0);
        for(int ticks=0;ticks<1600&&!c.paused;ticks++)c.tick();
        check(c.here==1&&t.distance()+t.points(MARCH)*PER_ACTION>0,"live travel hook");
    }
    public static void main(String[] args){
        freshAndProof();fieldSkills();economics();miles();
        System.out.println("TALENTS_OK assertions="+assertions);
    }
}

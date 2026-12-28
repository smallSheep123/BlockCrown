package cn.blockcrown.sim;

import static cn.blockcrown.sim.Fencing.*;
import static cn.blockcrown.sim.Motion.*;

/** Screen-free guard, timing, crowd and training invariants. The Forge
 * integration scenarios exercise real block/hurt events and inventory return. */
public final class FencingChecks {
    private static int total;
    private static void check(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
        total++;
    }
    private static void timing(){
        for(int code=1;code<=STAGGER;code++){
            int t=duration(code);
            check(t>0&&t<=60&&envelope(-1,code)==0&&envelope(t,code)==0,"invalid motion");
            long a=stamp(0,5000000L,code);
            check((a&127)==code&&a!=stamp(a,5000000L,code),"repeat synchronization");
            check(elapsedOnAttach(a,5000007)==Math.min(7,t)&&elapsedOnAttach(a,9000000)==t,"late observer");
            for(int held=0;held<40;held++){
                boolean expected=held>=2&&held<=10&&delay(code)>0&&code!=COUCH;
                check(canCheck(code,held,1)==expected,"timing");
                check(!canCheck(code,held,-.8)&&!canCheck(code,held,Double.NaN),"behind player");
            }
            if(delay(code)>0){
                check(envelope(delay(code),code)>.95,"contact outside animation");
                check(within(code,reach(code)*reach(code),1)&&!within(code,reach(code)*reach(code)+.01,1),"reach");
                check(!within(code,3,-.25),"strike turns through target");
            }
        }
        for(int action=0;action<=STAGGER;action++){
            boolean longBlow=action==BREAK||action==CHOP;
            int delay=rescueDelay(action);
            check(longBlow?delay>=3&&delay+Motion.delay(RIPOSTE)==Motion.delay(action)-1:delay<0,
                "time left to intercept");
            for(int skill=0;skill<=3;skill++){
                check(canAssist(skill,action,0,4.0,5.2,.8)==(longBlow&&skill>0),"eligible escort");
                check(!canAssist(skill,action,0,7.30,5.2,.8)&&!canAssist(skill,action,0,4,12.26,1),
                    "out of formation");
                check(!canAssist(skill,action,0,4,5.2,.2)&&!canAssist(skill,action,18,4,5.2,.9),
                    "unseen or still recovering");
            }
        }
        for(int action:new int[]{BREAK,CHOP}){
            int reach=Motion.delay(action)-1;
            check(canAssist(1,action,reach,7.29,12.25,1)&&!canAssist(1,action,reach+1,7.29,12.25,1),
                "weapon ready at actual impact");
        }
        for(int i=0;i<=330;i++){
            double gap=i*.01,push=give(gap);
            check(push>=0&&push<=.055&&(gap<2.32||push==0),"shield recoil direction");
            check(gap>2.45||gap+push/(1-.546)<2.5,"shield lifts beyond a short blade");
        }
        check(give(Double.NaN)==0&&give(Double.POSITIVE_INFINITY)==0,"recoil safety");
        long sidestep=stamp(0,42,STEP|128);
        check((sidestep&127)==STEP&&(sidestep&128)>0&&elapsedOnAttach(sidestep,51)==9,"left side");
        check(!within(BREAK,4,.87)&&within(CUT,4,.87),"heavy attack is avoidable");
    }
    private static void decisions(){
        check(training(1,true,false)>training(1,false,false)&&training(1,false,true)>training(1,true,false),"skill progression");
        for(int i=0;i<300;i++){
            check(opening(1,2,i,i%8,true,false)&&!opening(1,2,i,i%8,true,true),"pressure lockout");
            check(!opening(2,0,i,0,true,false)&&!opening(3,3,i,0,true,false),"bad role");
            check(!canReply(0,i,CUT)&&!canReply(3,i,RIPOSTE)&&!canReply(3,i,BREAK)&&!canReply(3,i,COUCH),"infinite answer");
            check(response(3,i,BREAK,true,true,9)==SIDESTEP&&response(3,i,BREAK,true,false,9)==NO,"honour line");
            check(response(3,i,CUT,true,true,1)==NO&&response(0,i,CHOP,false,true,9)==NO,"instant reaction");
            check(response(2,i,COUCH,true,true,12)==NO&&response(2,i,RIPOSTE,true,true,12)==NO,"free dodge");
            for(int a:new int[]{CUT,CHOP,THRUST,BASH,REVERSE,BREAK,COUCH,RIPOSTE}){
                int gap=tempo(i%4,3,a,i,(i&1)==0);
                check(gap>duration(a)&&gap<42,"telegraph clipped");
            }
        }
    }
    private static void exchange(){
        var w=new Fencing.Window();
        check(!w.ready(0,55)&&w.answer(0,55,6)==0,"cold opening");
        check(w.check(100,55,BREAK,4,1)&&!w.check(103,54,CUT,3,1),"double check");
        check(!w.ready(99,55)&&w.ready(123,55)&&!w.ready(124,55),"timeout");
        check(w.answer(103,54,7)==0&&w.answer(104,55,Float.NaN)==0,"wrong recipient");
        check(w.answer(105,55,9)==4&&w.answer(106,55,9)==0,"stacked bonus");
        check(!w.check(114,54,CUT,7,1)&&w.check(115,54,CUT,7,1),"recovery");
        check(Math.abs(w.answer(133,54,1)-.65)<.001,"weapon charge respected");
        int last=-99,count=0;
        for(int t=0;t<800;t++){
            for(int action:new int[]{CHOP,CUT,RIPOSTE,BREAK,BASH}){
                if(!w.lane(t,action))continue;
                w.reserve(t,action);
                check(t+delay(action)-last>=6,"multiple attackers hit together");
                last=t+delay(action);count++;
            }
            check(w.lane(t,COUCH),"mounted pass must not wait");
        }
        check(count>100&&count<140,"gaps");
    }
    private static void practices(){
        var c=Campaign.create(143748);
        check(Practice.allowed(c)&&Practice.get(-1)==null&&Practice.get(3)==null,"validation");
        int initial=c.parties.size();
        for(var p:Practice.values()){
            check(p==Practice.get(p.ordinal()),"choice");
            for(boolean ally:new boolean[]{false,true})for(int i=0;i<p.count(ally);i++){
                int role=p.role(ally,i);
                check(role>=0&&role<Campaign.UNITS.length,"formation");
            }
            var g=p.guest(1);
            check(g.faction!=1&&g.count==p.count(false)&&g.hero<0&&!c.parties.contains(g),"unlisted party");
        }
        c.domain.siege=0;
        check(!Practice.allowed(c),"siege bypass");
        c.domain.siege=-1;c.encounter=0;
        check(!Practice.allowed(c)&&c.parties.size()==initial,"encounter bypass");
    }
    private static Campaign witness(boolean enrolled){
        var c=Campaign.create(143748);
        c.troops=new int[]{2,1,1,1};c.encounter=4;
        if(enrolled){c.career.realm=0;c.career.rank=1;}
        return c;
    }
    private static void records(){
        FieldDeeds no=new FieldDeeds(0,0,0,0,-1,-1);
        FieldDeeds deeds=new FieldDeeds(3,2,1,2,-1,-1);
        for(boolean service:new boolean[]{false,true})for(boolean win:new boolean[]{false,true}){
            var plain=witness(service);var actual=witness(service);
            plain.finishBattle(win,new int[4],0,0,null,no);
            actual.finishBattle(win,new int[4],0,0,null,deeds);
            int expected=win&&service?1:0;
            check(actual.career.merit==plain.career.merit+expected,"per battle limit");
            check(actual.career.influence==plain.career.influence+expected,"service only");
            check(actual.career.covered==2&&actual.career.parries==3&&actual.career.replies==2&&actual.career.lanceHits==1,
                "campaign record");
            check(actual.chronicle.pages.stream().anyMatch(line->line.detail.contains("截刀 2 次")&&line.detail.contains("还击 2 次")),"chronicle");
            int merit=actual.career.merit;
            actual.finishBattle(win,new int[4],0,0,null,deeds);
            check(actual.career.merit==merit&&actual.career.covered==2,"return twice");
            var simulated=witness(service);
            simulated.finishBattle(win,new int[4]);
            check(simulated.career.covered==0&&simulated.career.merit==plain.career.merit,"auto result");
        }
        var free=witness(false);free.career.realm=Dominion.CROWN;free.career.rank=7;
        check(deeds.recognition(free.career,true)==0,"award self");
        var c=witness(true);
        var nobles=c.parties.stream().filter(part->part.kind==Dominion.NOBLE).toList();
        check(nobles.size()==16,"known officers");
        java.util.HashSet<String> voices=new java.util.HashSet<>();
        for(var noble:nobles){
            String a=FieldDeeds.rescue(noble.hero),b=FieldDeeds.rival(noble.hero);
            check(!a.isBlank()&&!b.isBlank()&&a.length()<=60&&b.length()<=60&&voices.add(a)&&voices.add(b),"lord's voice");
            var sample=witness(true);
            var contact=sample.parties.stream().filter(part->part.hero==noble.hero).findFirst().orElseThrow();
            var enemy=sample.parties.stream().filter(part->part.hero>=0&&part.faction!=contact.faction).findFirst().orElseThrow();
            sample.career.realm=contact.faction;
            sample.career.attached=sample.parties.indexOf(contact);
            sample.encounter=sample.parties.indexOf(enemy);
            sample.finishBattle(true,new int[4],0,0,null,new FieldDeeds(1,1,0,1,contact.hero,enemy.hero));
            check(sample.audience.bonds[contact.hero].memory.equals(FieldDeeds.rescue(contact.hero))&&sample.audience.bonds[contact.hero].trust==3,"officer remembered intervention");
            check(sample.audience.bonds[enemy.hero].memory.equals(FieldDeeds.rival(enemy.hero))&&sample.audience.bonds[enemy.hero].defeats==1,"rival recognized contact");
            check(sample.chronicle.pages.stream().anyMatch(page->page.detail.contains("替"+Dominion.LORDS[contact.hero]+"截住一刀")),"credited a real lord");
        }
        var unseen=witness(false);
        unseen.finishBattle(true,new int[4],0,0,null,new FieldDeeds(0,0,0,1,1,0));
        check(unseen.audience.bonds[1].memory.isEmpty()&&unseen.audience.bonds[0].memory.isEmpty(),"absent lord");
    }
    public static void main(String[] args){
        timing();decisions();exchange();practices();records();
        System.out.println("FENCING_OK "+total);
    }
}

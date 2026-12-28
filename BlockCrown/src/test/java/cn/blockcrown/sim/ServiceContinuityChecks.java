package cn.blockcrown.sim;

import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Tales.*;

/** Orders and world transitions must leave the same person and company in the ledger. */
public final class ServiceContinuityChecks {
    private static int checks;
    private static void check(boolean ok,String detail){
        checks++;
        if(!ok)throw new AssertionError(detail);
    }
    private static void talk(Campaign c,int code){
        c.command("talk",0,Tales.token(c.tales.links[0],code));
    }
    private static Campaign recruit(){
        var c=Campaign.create(143748);
        talk(c,VILLAGE);
        ServiceSteps.enrol(c);
        check(c.tales.active==0&&c.career.story==0&&c.career.rank==1&&Council.page(c,301).options().length==0,"new oath and petition");
        return c;
    }
    private static int post(Campaign c,int where){
        var company=lord(c,1);
        var s=c.sites.get(where);
        company.x=s.x;company.y=s.y;company.path.clear();
        company.camp=-1;company.destination=-1;company.readyAt=c.time+90;
        return c.parties.indexOf(company);
    }
    private static int setOut(Campaign c){
        int id=post(c,9);
        c.command("enrol",id,0);
        check(c.tracking==id&&c.career.join==id&&c.career.attached<0&&!c.path.isEmpty(),"rendezvous order");
        return id;
    }
    private static void camp(){
        Campaign c=recruit();
        int id=post(c,0);
        c.command("enrol",id,0);
        int support=c.career.support(c),time=c.time,until=c.tales.until;
        double x=c.x,y=c.y;
        var away=Realm.PLACES[9];
        check(support>0&&c.career.attached==id&&!c.paused,"first formation");
        check(c.beginWalk(away.bx(),away.bz())&&c.paused,"camp does not send stop");
        for(int i=0;i<20;i++){
            c.setFoot(away.bx()+i,away.bz(),true);
            c.advanceOnFoot();
        }
        check(c.x==x&&c.y==y&&c.here==0&&c.time==time,"scouting moved the column");
        check(c.career.attached==id&&c.career.support(c)==support,"lost company in camp");
        check(c.tales.active==0&&c.tales.until==until&&c.tales.links[0].visited==0,"camp progressed an errand");
        c.command("pause",0,0);
        check(!c.paused&&c.career.attached==id,"cannot resume attached company");
        c.command("stop",0,0);
        check(!c.beginWalk(away.bx(),away.bz())&&c.career.attached<0&&c.here==9,"independent walk");
        c.advanceOnFoot();
        check(c.time==time+1,"independent clock frozen");
    }
    private static void interruption(int result){
        Campaign c=recruit();
        int id=setOut(c);
        int x=c.targetX,y=c.targetY;
        c.intercept(4);
        check(c.resumeX==x&&c.resumeY==y&&c.resumeCompany==id&&c.career.join<0&&c.tracking<0,"lost destination");
        if(result==0)c.command("flee",0,0);
        else c.finishBattle(result==1,new int[4]);
        check(c.encounter<0&&c.resumeCompany==id&&c.paused,"encounter discarded appointment");
        c.command("resume",x+1,y);
        check(c.resumeCompany==id&&c.tracking<0,"stale packet");
        post(c,1);
        c.command("resume",x,y);
        check(c.tracking==id&&c.career.join==id&&c.resumeX<0&&c.resumeCompany<0,"wrong company on resume");
        check(c.targetX==c.sites.get(1).x&&c.targetY==c.sites.get(1).y&&!c.path.isEmpty(),"routed to old position");
        check(c.tales.active==0&&c.tales.travelling(0),"traveller lost during encounter");
        c.intercept(5);c.command("flee",0,0);
        var chief=c.parties.get(id);
        chief.x=c.x;chief.y=c.y;
        c.command("resume",c.resumeX,c.resumeY);
        check(c.career.attached==id&&c.career.join<0&&c.resumeX<0&&c.resumeCompany<0,"second interruption");
    }
    private static void changes(){
        for(int change=0;change<6;change++){
            var c=recruit();
            int id=setOut(c);
            check(!c.beginWalk(Realm.PLACES[0].bx(),Realm.PLACES[0].bz())&&c.resumeCompany==id,"walking lost a meeting");
            int x=c.resumeX,y=c.resumeY;
            switch(change){
                case 0->c.parties.get(id).count=0;
                case 1->c.parties.get(id).faction=2;
                case 2->c.command("stop",0,0);
                case 3->c.command("release",0,0);
                case 4->c.command("visit",10,0);
                default->c.command("enrol",post(c,0),0);
            }
            c.command("resume",x,y);
            check(c.resumeX<0&&c.resumeCompany<0&&c.career.join<0,"stale meeting "+change);
            if(change<4)check(c.paused&&c.tracking<0&&c.career.attached<0,"invalid order took effect");
            if(change==4)check(c.targetX==c.sites.get(10).x&&c.targetY==c.sites.get(10).y,"new route overwritten");
            if(change==5)check(c.career.attached==id,"nearby party detached");
        }
    }
    private static void delayedLetter(int branch){
        var c=Campaign.create(143748);
        // A letter that was already open in a previous version remains answerable.
        c.career.story=1;
        ServiceSteps.enrol(c);
        for(int i=0;i<6;i++){
            c.time+=Campaign.PER_DAY;
            c.command("patrol",0,0);
            check(c.career.duty>=0,"failed to issue patrol "+i);
            c.intercept(c.career.duty);
            c.finishBattle(true,new int[4],3,0);
            var home=Realm.PLACES[0];
            c.setFoot(home.bx(),home.bz(),true);
            if(i==0)ServiceSteps.pick(c,302,2);
            if(i==2)ServiceSteps.pick(c,303,3);
            check(c.career.story==1,"promotion overwrote pending letter");
        }
        check(c.career.rank==2&&c.roll.battles==6,"missing service progression");
        c.command("reply",1,branch);
        int pages=c.career.annals;
        c.command("reply",1,1-branch);
        check(c.career.legacy==branch+1&&c.career.annals==pages&&c.career.story==0,"duplicate or overwritten answer");
        c.career.offer(c);
        check(c.career.story==0&&!c.roll.falseName()&&!c.roll.ghost(),"retired offer reissued");
        ServiceSteps.pick(c,304,branch+1);
        check(c.career.rank==3&&c.career.legacy==branch+1,"letter displaced the new chapter");
        // Old saves may equally contain the *consequence* as the still-open sheet.
        c.career.story=10+branch;
        c.command("reply",10+branch,1);
        check(c.career.annals==pages+1&&c.career.story==0,"lost pending legacy consequence "+branch);
    }
    private static void siege(){
        var c=recruit();
        int revision=c.tales.links[0].revision;
        c.domain.siege=0;
        var options=c.tales.scene(c,0).options();
        check(options.length>0,"missing scene");
        for(var option:options)check(!option.available()&&option.blocked().equals(BESIEGED),"enabled while besieging");
        talk(c,FAIL);
        check(c.message.equals(BESIEGED)&&c.tales.active==0&&c.tales.links[0].revision==revision,"silent or accepted siege request");
        c.domain.siege=-1;
        talk(c,FAIL);
        check(c.tales.active<0&&c.tales.links[0].phase==BROKEN,"blocked after siege");
    }
    public static void main(String[] args){
        camp();
        for(int result=0;result<3;result++)interruption(result);
        changes();
        delayedLetter(0);delayedLetter(1);siege();
        System.out.println("Service continuity checks passed "+checks);
    }
}

package cn.blockcrown.sim;

import static cn.blockcrown.sim.Barracks.*;
import static cn.blockcrown.sim.Discipline.*;
import static cn.blockcrown.sim.Roster.*;

/** Personal training must travel with a named soldier. A command can outlast
 * its owner, but only a living replacement can contribute in that division. */
public final class DisciplineChecks {
    private static int checks,loads;
    private static void check(boolean ok,String reason){
        checks++;
        if(!ok)throw new AssertionError(reason);
    }
    private static void value(Campaign c,int hundredths){
        double actual=Discipline.strength(c);
        check(Math.abs(100*actual-hundredths)<.00001,"expected "+hundredths+"/100, got "+actual);
        check(c.roster.valid(c)&&c.lineup.valid(),"unreadable roster");
    }
    private static Campaign camp(int role,int amount){
        Campaign c=Campaign.create(143748L);
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        c.gold=800;c.xp=500;c.cargo[0]=20;
        c.roster.recruit(c,role,amount,1,"征兵");
        return c;
    }
    private static void battles(Campaign c,int n,int... ids){
        for(int i=0;i<n;i++){
            c.roster.field(ids,new int[0],null);
            c.roll.operationLoss(c,true,new int[4],0);
            c.battles++;
        }
    }
    private static void casualty(Campaign c,Man m,boolean win){
        int[] losses=new int[4];losses[m.role]=1;
        c.roster.field(new int[]{m.id},new int[]{m.id},null);
        c.roll.operationLoss(c,win,losses,0);c.battles++;
    }
    private static void command(Campaign c,Man m,int order){
        int receipt=ticket(c,m,order);check(receipt>=0,"negative quote");
        c.command("soldier",m.id,receipt);c.command("soldier",m.id,receipt);
    }
    private static void lead(Campaign c,int id,int group){
        c.command("lineup",id,c.lineup.ticket(group,id==0?Lineup.CHARGE:Lineup.HOLD));
        check(c.lineup.leader(group)==id,c.message);
    }
    private static void officer(Campaign c,int group,int id,boolean substitute){
        var formation=c.lineup.deploy(c,4,c.count(),false);
        int found=0;
        for(var post:formation.line())if(post.captain()&&Lineup.group(post.role())==group){
            check(post.id()==id&&post.acting()==substitute,"wrong acting leader");found++;
        }
        check(found==(id==0?0:1),"captain count");
        var m=c.lineup.leading(c,group);
        check(id==0?m==null:m!=null&&m.id==id,"roster and deployed officer disagree");
    }
    private static void effects(int code,int branch,int tier){
        check(armour(code)==(branch==1?tier:0)&&melee(code)==(branch==2?tier*.5:0),"infantry effect");
        check(focus(code)==(branch==3?tier*10:0)&&quick(code)==(branch==4?tier+1:0),"bow effect");
        check(impact(code)==(branch==5?tier*.5+.25:0)&&pace(code)==(branch==6?tier*3+1:0),"rider effect");
        check(power(code)==(tier==0?0:tier==1?8:14),"automatic power");
        check(effect(code).isEmpty()==(tier==0)&&name(code).isEmpty()==(tier==0),"missing skill summary");
    }
    private static void branches(){
        effects(0,0,0);effects(13,0,0);
        for(int r=1;r<=3;r++)for(int pick=1;pick<=2;pick++){
            int choice=2+pick,other=7-choice,branch=(r-1)*2+pick;
            var c=camp(r,2);Man m=c.roster.get(c,4);
            int wage=c.wages(),weight=c.capacity(),spirit=c.morale;
            command(c,m,choice);battles(c,2,4,4);command(c,m,choice);
            check(m.fights==2&&m.study()==0&&!block(c,m,choice).isEmpty(),"unearned skill");
            battles(c,1,5);check(m.fights==2,"absent soldier credited");
            battles(c,1,4);int old=ticket(c,m,choice);
            check(block(c,m,choice).isEmpty()&&role(m,choice)==r,"blocked at 3");
            for(int i=0;i<12;i++)check(!preview(c,m,choice)&&ticket(c,m,choice)==old,"preview wrote order");
            c.gold-=1;c.command("soldier",m.id,old);
            check(m.study()==0&&c.xp==500&&c.gold==799,"stale receipt");
            c.gold=800;command(c,m,choice);command(c,m,choice);command(c,m,other);
            check(m.study()==pick&&m.studiedAt()==c.day()&&code(m)==branch,"wrong choice");
            check(c.gold==800-SILVER&&c.xp==500-XP&&c.morale==spirit&&c.wages()==wage&&
                c.capacity()==weight&&c.trained==0,"wrong price or training credit");
            effects(code(m),branch,1);value(c,8);
            c.company.contracts=15;command(c,m,ISSUE);check(m.issued(c)&&code(m)==branch,"lost on reissue");
            battles(c,6,4);check(m.fights==9,"bad service");effects(code(m),branch,1);
            battles(c,1,4);check(m.fights==10&&code(m)==branch+6&&c.gold==800-SILVER&&c.xp==500-XP,"tier price");
            effects(code(m),branch,2);value(c,14);
            c.domain.siege=1;value(c,r==3?0:14);c.domain.siege=-1;
            int to=r%3+1,gold=c.gold-c.trainingPrice(to),xp=c.xp-Campaign.XP[to];
            command(c,m,training(to));c.command("soldier",m.id,old);
            check(m.role==to&&m.study()==0&&m.studiedAt()==0&&code(m)==0&&m.fights==10&&
                m.fitting()==FOLLOW&&c.gold==gold&&c.xp==xp,"transfer retained old branch or paid twice");
            value(c,0);command(c,m,choice);
            check(code(m)==sample(to,pick,true)&&c.gold==gold-SILVER&&c.xp==xp-XP,"new branch after transfer");
        }
    }
    private static int first(int start,int id,int advance,int phase){
        int tick=start;
        while(!decision(tick,id,advance,phase))tick++;
        return tick;
    }
    private static void cadence(){
        for(int id=1;id<=5;id++)for(int advance=0;advance<=2;advance++){
            int normal=first(43,id,0,0);
            check(first(43-advance,id,advance,0)==normal-advance,"captain rounded to next decision slot");
            for(int code:new int[]{0,3,4,10,9}){
                int phase=0,tick=normal-advance;
                for(int arrow=0;arrow<12;arrow++){
                    int fired=tick+20;
                    int beat=bowBeat(code,phase);
                    int next=first(fired+reload(code),id,advance,beat);
                    check(next-fired==(code==10?19:code==4?20:25),"changed firing cadence "+code);
                    check(decision(next+5,id,advance,beat)&&!decision(next+4,id,advance,beat),"extra scan");
                    tick=next;phase=beat;
                }
            }
        }
    }
    private static void locks(){
        var c=camp(2,1);Man a=c.roster.get(c,1),m=c.roster.get(c,4);
        battles(c,3,1,4);command(c,a,STUDY_A);
        c.gold=SILVER;c.xp=XP-1;command(c,m,STUDY_A);
        c.gold=SILVER-1;c.xp=XP;command(c,m,STUDY_A);
        check(c.gold==SILVER-1&&c.xp==XP&&a.study()==0&&m.study()==0,"ineligible or poor spent resources");
        c.gold=SILVER;c.domain.siege=0;command(c,m,STUDY_A);
        c.domain.siege=-1;c.encounter=1;
        check(!block(c,m,STUDY_A).isEmpty()&&m.study()==0,"combat order");
        c.encounter=-1;command(c,m,STUDY_A);
        check(c.gold==0&&c.xp==0&&m.study()==1,"exact cost rejected");
        var b=camp(1,0);a=b.roster.get(b,1);command(b,a,training(1));battles(b,3,1);
        command(b,a,STUDY_B);lead(b,1,1);value(b,8+6);
        casualty(b,a,true);check(a.status==WOUNDED&&stored(a)==2&&code(a)==0,"cohort wound");
        value(b,0);officer(b,1,0,false);
        b.time=Campaign.PER_DAY*b.roll.cohort.until[0];b.roll.cohort.day(b);
        check(a.status==READY&&code(a)==2,"cohort return");
        value(b,14);officer(b,1,1,false);
    }
    private static void officers(){
        for(int r=1;r<=3;r++){
            var c=camp(r,3);var m=c.roster.get(c,4);var reserve=c.roster.get(c,5);var third=c.roster.get(c,6);
            int allies=r==1?4:2;
            battles(c,3,4,5);battles(c,7,4);
            command(c,m,STUDY_A);lead(c,4,r);officer(c,r,4,false);value(c,14+6*allies);
            c.domain.siege=0;value(c,r==3?0:14);c.domain.siege=-1;
            int old=ticket(c,third,STUDY_B);
            casualty(c,m,true);
            check(m.status==WOUNDED&&code(m)==0&&stored(m)!=0,"injured still active");
            check(!block(c,m,STUDY_B).isEmpty(),"wound allowed training");
            officer(c,r,5,true);value(c,3*(r==1?4:1));
            check(c.roster.recoverOne(c,m.id),"recovery rejected");officer(c,r,4,false);value(c,14+6*allies);
            c.sites.get(1).lord=Dominion.HOLDER;
            c.command("post",4,1);check(m.status==POSTED&&code(m)!=0&&m.study()==1,"lost when posted");
            officer(c,r,5,true);value(c,3*(r==1?4:1));
            c.command("post",4,-1);check(m.status==READY,"not recalled");officer(c,r,4,false);value(c,14+6*allies);
            casualty(c,m,false);check(m.status==DEAD&&code(m)==0&&stored(m)!=0,"dead officer applied");
            officer(c,r,5,true);value(c,3*(r==1?4:1));
            c.command("soldier",6,old);check(third.study()==0,"unearned reassignment");
            casualty(c,reserve,false);officer(c,r,0,false);value(c,0);
            c.roster.recruit(c,r,1,1,"征兵");var successor=c.roster.get(c,7);
            check(successor.study()==0&&successor.fights==0&&c.lineup.leader(r)==4,"rookie inherited command");
            battles(c,3,7);officer(c,r,7,true);value(c,3*(r==1?4:1));
            lead(c,0,r);officer(c,r,0,false);value(c,0);
        }
        var c=camp(1,1);var m=c.roster.get(c,4);
        battles(c,3,4);command(c,m,STUDY_B);lead(c,4,1);
        c.gold=c.wages()-1;c.morale=25;c.time=Campaign.PER_DAY-1;c.spendHours(1);
        check(m.status==LEFT&&code(m)==0&&stored(m)==2,"deserter kept active command");
        value(c,0);officer(c,1,0,false);
    }
    private static void saves()throws Exception{
        Object gson;
        try{gson=Class.forName("com.google.gson.Gson").getConstructor().newInstance();}
        catch(ClassNotFoundException e){return;}
        var writer=gson.getClass().getMethod("toJson",Object.class);
        var reader=gson.getClass().getMethod("fromJson",String.class,Class.class);
        var c=camp(2,3);battles(c,3,4,5);lead(c,4,2);
        int order=ticket(c,c.roster.get(c,4),STUDY_B);c.command("soldier",4,order);
        String raw=(String)writer.invoke(gson,c);
        String old=raw.replaceAll("\"(study|studiedAt)\":[0-9]+,","");
        var migrated=(Campaign)reader.invoke(gson,old,Campaign.class);loads++;
        check(!old.contains("\"study\"")&&migrated.roster.get(migrated,4).study()==0,"legacy defaults");
        value(migrated,6);
        for(String bad:new String[]{raw.replace("\"study\":2","\"study\":3"),
                raw.replace("\"studiedAt\":1","\"studiedAt\":0"),raw.replace("\"studiedAt\":1","\"studiedAt\":2")}){
            Campaign broken=(Campaign)reader.invoke(gson,bad,Campaign.class);loads++;
            check(!broken.roster.valid(broken),"accepted damaged discipline");
        }
        for(int i=0;i<4;i++){
            c=(Campaign)reader.invoke(gson,writer.invoke(gson,c),Campaign.class);loads++;
            var m=c.roster.get(c,4);
            c.command("soldier",4,order);
            check(m.study()==2&&stored(m)==4&&c.gold==800-SILVER&&c.xp==500-XP,"lost order on load");
            boolean active=i%2==0;
            officer(c,2,active?4:5,!active);value(c,active?14:3);
            if(i==0)casualty(c,m,true);
            if(i==1)check(c.roster.recoverOne(c,4),"reload recovery");
            if(i==2)casualty(c,m,false);
        }
    }
    public static void main(String[]args)throws Exception{
        branches();cadence();locks();officers();saves();
        System.out.println("DISCIPLINE_OK checks="+checks+" loads="+loads);
    }
}

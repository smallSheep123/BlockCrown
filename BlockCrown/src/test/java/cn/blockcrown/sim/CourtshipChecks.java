package cn.blockcrown.sim;

import java.util.Arrays;
import java.lang.reflect.Method;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Courtship.*;
import static cn.blockcrown.sim.Household.*;

/** Exercise the real council actions, including rejection of stale answers.
 * Time and travel are controlled independently of foreign armies. */
public final class CourtshipChecks {
    private static int orders,checks,saves;
    private static Object gson;
    private static Method encode,decode;

    private static void check(boolean value,String message){
        checks++;
        if(!value)throw new AssertionError(message);
    }
    private static Campaign save(Campaign c,boolean legacy){
        check(c.household.valid(c),"invalid household before save");
        if(gson==null)return c;
        try{
            String json=(String)encode.invoke(gson,c);
            if(legacy){
                check(json.contains("\"friendDay\":0"),"legacy fixture");
                json=json.replace("\"friendDay\":0,","");
            }
            var copy=(Campaign)decode.invoke(gson,json,Campaign.class);
            check(copy.household.valid(copy)&&encode.invoke(gson,c).equals(encode.invoke(gson,copy)),"changed on load");
            saves++;return copy;
        }catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
    }
    private static void days(Campaign c,int count){
        for(int d=0;d<count;d++){
            c.time+=PER_DAY;c.honour.day(c);c.household.day(c);
        }
        check(c.household.valid(c),"state after day "+c.day());
    }
    private static void visit(Campaign c,int site){
        check(Household.site(site),"site");
        c.halt();var s=c.sites.get(site);c.x=s.x;c.y=s.y;c.here=site;
    }
    private static void meet(Campaign c,int i){
        visit(c,c.household.place(c,i));check(c.household.present(c,i),"meeting "+i);
    }
    private static Campaign start(int i){
        var c=Campaign.create(143748L);
        c.gold=3000;c.renown=60;c.audience.bonds[parent(i)].trust=16;
        meet(c,i);talk(c,i,INTRO);return c;
    }
    private static Stories.Option find(Campaign c,int i,int action){
        return Arrays.stream(Council.page(c,710+i).options()).filter(o->(o.packet()&31)==action).findFirst().orElse(null);
    }
    private static boolean offered(Campaign c,int i,int action){
        var row=find(c,i,action);return row!=null&&row.available();
    }
    private static void talk(Campaign c,int i,int action){
        var row=find(c,i,action);
        check(row!=null,"missing "+i+"/"+action+" day "+c.day());
        sign(c,710+i,row);
    }
    private static void sign(Campaign c,int page,Stories.Option row){
        int version=c.household.version;
        check(row.available(),page+" "+row);
        c.command("council",page,row.packet());
        check(c.household.version>version&&c.household.valid(c),"not applied "+page+" "+row);
        version=c.household.version;
        int gold=c.gold;var history=java.util.List.copyOf(c.household.history());
        c.command("council",page,row.packet());
        check(c.household.version==version&&c.gold==gold&&history.equals(c.household.history()),"duplicate "+row);
        orders++;
    }

    // 0 local visits, 1 remote letters, 2 a first-hand deed she values followed by visits.
    private static Campaign acquainted(int i,int way){
        var c=start(i);var a=c.household.people[i];
        var sheet=Council.page(c,710+i);
        check(Arrays.asList(sheet.lines()).contains(SideWords.KNOW_EACH_OTHER)&&
            (sheet.options()[0].packet()&31)==CHAT&&offered(c,i,FRIENDSHIP),"free routes "+i);
        check(!offered(c,i,DECLARE)&&!offered(c,i,ASK_A),"early declaration");
        if(way==1)visit(c,0);
        if(way==2){
            int liked=VALUE[i];c.honour.mark(c,(liked+1)%3,2,"test");
            check(a.affinity==0,"unrelated reputation");
            c.honour.mark(c,liked,2,"test");c.honour.mark(c,liked,2,"test");
            check(a.affinity==1&&a.seen==1,"witness or cooldown "+i);
        }
        int every=way==1?7:3,action=way==1?LETTER:CHAT;
        for(int guard=0;a.affinity<13&&guard<14;guard++){
            if(guard>0)days(c,every);
            check(!offered(c,i,DECLARE),"threshold "+a.affinity);
            talk(c,i,action);
            check(!offered(c,i,action)&&!offered(c,i,ASK_A),"repeat contact or fictitious dispute");
        }
        check(a.affinity==13&&a.jobs==0&&a.choice==0&&a.job==null&&a.disputed==0&&
            a.chats==(way==1?0:6)&&a.letters==(way==1?13:0),"earned without assignments "+way);
        if(way==1){
            check(!offered(c,i,DECLARE)&&!offered(c,i,FRIENDSHIP),"promised by post");meet(c,i);
        }
        check(offered(c,i,DECLARE)&&offered(c,i,FRIENDSHIP)&&
            (Council.page(c,710+i).options()[0].packet()&31)==DECLARE,"choice at 13 "+i);
        return c;
    }
    private static void accept(int i,int way){
        var c=acquainted(i,way);
        talk(c,i,DECLARE);c=save(c,false);
        var h=c.household;var a=h.people[i];
        check(a.state==CONSENT&&a.affinity==16&&h.partner()==i&&a.line.equals("yes")&&
            find(c,i,ACCEPT)==null&&find(c,i,ASK_A)==null&&find(c,i,FRIENDSHIP)==null,"consent "+i);
        check(!offered(c,i,VISIT),"same-day approval");
        days(c,1);
        if(way==2){
            talk(c,i,LET_GO);
            check(h.partner()<0&&h.friend(i)&&a.friendSince()==c.day()&&!offered(c,i,DECLARE),"end pursuit");
            return;
        }
        talk(c,i,VISIT);check(a.reply==BLESSING,"family "+i);
        days(c,1);talk(c,i,ENGAGE);
        check(h.betrothed()&&h.weddingDay()==c.day()+14&&find(c,i,ASK_A)==null,"betrothal "+i);
        sign(c,720,ServiceSteps.choice(c,720,2));sign(c,720,ServiceSteps.choice(c,720,9));
        days(c,14);meet(c,i);sign(c,720,ServiceSteps.choice(c,720,12));
        c=save(c,false);a=c.household.people[i];
        check(c.household.married(i)&&a.jobs==0&&a.choice==0&&a.disputed==0&&
            find(c,i,ACCEPT)==null&&find(c,i,ASK_A)==null,"marriage without a hidden job "+i);
    }
    private static void friends(int i){
        var c=start(i);talk(c,i,FRIENDSHIP);
        check(c.household.friend(i)&&find(c,i,DECLARE)==null,"first-day friendship");
        int since=c.day();
        for(int d=0;d<28;d++){
            if(d%3==0)talk(c,i,CHAT);
            if(d%7==0)talk(c,i,LETTER);
            if(d==14)c=save(c,false);
            check(Council.page(c,750+i)==null&&find(c,i,DECLARE)==null,"early wish or renewed courtship");
            if(d<27)days(c,1);
        }
        check(c.household.fondness(i)==14&&c.household.progress(c,i).disputed()==since,"friend date");
        days(c,1);c=save(c,false);
        check(Council.page(c,750+i)!=null&&offered(c,i,ACCEPT)&&
            c.household.people[i].jobs==0&&c.household.people[i].choice==0,"friend wish "+i);
        var a=c.household.people[i];a.friendDay=c.day()+1;
        check(!c.household.valid(c),"future friendship date");a.friendDay=since;
        if(i!=6){
            sign(c,750+i,ServiceSteps.choice(c,750+i,1));
            days(c,7);check(a.wish==FamilyWishes.DONE&&a.friend()&&a.jobs==0,"wish without errands "+i);
        }
    }
    private static Campaign commissioned(int i){
        var c=start(i);
        talk(c,i,CHAT);talk(c,i,LETTER);days(c,3);talk(c,i,CHAT);
        check(find(c,i,ACCEPT).hint().equals(SideWords.ERRAND_REWARD),"stale reward hint");
        talk(c,i,ACCEPT);return c;
    }
    private static void jobs(){
        for(int i=0;i<COUNT;i++){
            var c=commissioned(i);var a=c.household.people[i];
            int before=a.affinity;
            talk(c,i,REFUSE);
            check(a.affinity==before&&a.jobs==0&&a.job==null&&a.choice==0&&
                !offered(c,i,ACCEPT)&&!a.line.equals("onefail"),"returned "+i);
            days(c,3);talk(c,i,ACCEPT);check(a.job.kind==FamilyJob.FIRST,"lost first errand");
        }
        var c=commissioned(3);var a=c.household.people[3];
        days(c,14);check(a.job.expired,"deadline");talk(c,3,PROCEED);
        check(a.jobs==0&&a.affinity==3&&a.line.equals("onefail")&&a.job==null,"late report");
        days(c,3);talk(c,3,ACCEPT);
        c.household.battle(c,true,new Party());days(c,1);talk(c,3,PROCEED);
        check(a.jobs==1&&a.affinity==6,"actual completion");
        // Reject the second delivery and finish the relationship through visits.
        days(c,3);talk(c,3,ACCEPT);talk(c,3,REFUSE);
        check(a.jobs==1&&a.affinity==6&&!offered(c,3,ASK_A),"returned second task");
        for(int n=0;n<7;n++){days(c,3);talk(c,3,CHAT);}
        talk(c,3,DECLARE);
        check(a.jobs==1&&a.choice==0&&a.state==CONSENT,"mixed route");

        c=commissioned(7);a=c.household.people[7];
        for(int at:new int[]{46,47}){visit(c,at);talk(c,7,PROCEED);}
        meet(c,7);days(c,1);talk(c,7,PROCEED);days(c,3);talk(c,7,ACCEPT);
        int end=c.compact.decrees.pass[7];
        check(end==c.day()+4,"escort pass");talk(c,7,REFUSE);
        days(c,3);check(!offered(c,7,ACCEPT)&&c.compact.decrees.pass[7]==end,"overlapping safe-conduct");
        days(c,1);talk(c,7,ACCEPT);
        check(c.compact.decrees.pass[7]==c.day()+4&&a.jobs==1,"fresh escort");
    }
    private static void choice(){
        // A promise is still the person's decision even without the dispute.
        var c=acquainted(0,0);var a=c.household.people[0];
        int stale=find(c,0,DECLARE).packet();
        c.honour.mark(c,VALUE[0],-9,"test");
        c.command("council",710,stale);check(a.declined==0&&a.state==OPEN,"changed standing");
        days(c,3);talk(c,0,CHAT);talk(c,0,DECLARE);
        check(a.declined==1&&a.state==OPEN&&!offered(c,0,DECLARE),"first refusal");
        days(c,27);check(!offered(c,0,DECLARE),"appealed too soon");
        days(c,1);check(c.honour.value(c,VALUE[0])==-8,"refusal threshold");talk(c,0,DECLARE);
        check(a.declined==2&&a.friend()&&a.friendDay==c.day()&&c.household.partner()<0,"second refusal");
        days(c,28);check(find(c,0,DECLARE)==null,"reopened refusal");

        c=acquainted(1,0);a=c.household.people[1];
        a.notice|=1;a.grievance=1;
        talk(c,1,LETTER);
        check(!offered(c,1,DECLARE)&&offered(c,1,SPEAK)&&a.affinity==13,"grievance bypass");
        c.household.breach(c,1,false);
        check(!offered(c,1,FRIENDSHIP)&&find(c,1,LETTER)==null,"permanent refusal");

        c=acquainted(0,0);meet(c,1);talk(c,1,INTRO);
        for(int n=0;n<13;n++){
            if(n!=0)days(c,3);
            talk(c,1,CHAT);
        }
        check(offered(c,1,DECLARE)&&find(c,1,LIE)==null&&find(c,1,TELL)==null,"invented involvement");
        talk(c,1,DECLARE);meet(c,0);
        check(find(c,0,DECLARE)==null&&offered(c,0,FRIENDSHIP),"second pursuit");
        talk(c,0,FRIENDSHIP);
        check(c.household.partner()==1&&c.household.friend(0),"casual acquaintance displaced partner");
    }
    private static void archives(){
        var c=start(4);var h=c.household;var a=h.people[4];
        a.jobs=SHARED_JOBS;a.choice=1;a.disputed=c.day();a.change(15);a.platonic();
        c=save(c,true);days(c,28);
        check(Council.page(c,754)!=null&&c.household.progress(c,4).disputed()==1,"legacy friendship");

        c=commissioned(1);h=c.household;a=h.people[1];talk(c,1,FRIENDSHIP);
        int since=c.day();check(a.job!=null&&a.friend(),"lost active commission");
        c.cargo[2]=6;visit(c,4);talk(c,1,PROCEED);days(c,1);meet(c,1);talk(c,1,PROCEED);
        days(c,3);talk(c,1,ACCEPT);
        for(int at:new int[]{4,20,23}){visit(c,at);talk(c,1,PROCEED);}
        meet(c,1);days(c,1);talk(c,1,PROCEED);days(c,1);talk(c,1,ASK_A);
        check(a.disputed==c.day()&&a.friendSince()==since&&a.disputed>since,"optional dispute reset friend clock");
        days(c,1);talk(c,1,CHAT);days(c,since+28-c.day());
        c=save(c,false);
        check(Council.page(c,751)!=null&&find(c,1,DECLARE)==null,"friend project moved");
    }

    public static void main(String[] args)throws Exception{
        try{
            var type=Class.forName("com.google.gson.Gson");gson=type.getConstructor().newInstance();
            encode=type.getMethod("toJson",Object.class);decode=type.getMethod("fromJson",String.class,Class.class);
        }catch(ClassNotFoundException absent){System.out.println("Gson unavailable");}
        for(int i=0;i<COUNT;i++){
            for(int way=0;way<3;way++)accept(i,way);
            friends(i);
        }
        jobs();choice();archives();
        System.out.println("COURTSHIP_OK checks="+checks+" orders="+orders+" saves="+saves);
    }
}

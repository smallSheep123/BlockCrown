package cn.blockcrown.sim;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Household.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.FamilyPages.WISHES;
import static cn.blockcrown.sim.FamilyWishes.*;
import static cn.blockcrown.sim.Courtship.*;
import static cn.blockcrown.sim.ServiceSteps.choice;

/** Sign actual council tickets and move only the household clock. The eight
 * families use the same campaign seed, dates and compiled script as the GUI. */
public final class WishChecks {
    private static SignedEdition edition;
    private static String status(String original){return edition.text("FamilyWishes",original);}
    private static String boatsBack(){return edition.text("FamilyPages","归还客船，");}
    private static int checks,signs,saves,reports,lines;
    private static Object gson;
    private static Method encode,decode;
    private static void ok(boolean condition,String detail){
        checks++;
        if(!condition)throw new AssertionError(detail);
    }
    private static String body(Campaign c,int page){
        var sheet=Council.page(c,page);
        return sheet==null?"":String.join("\n",sheet.lines());
    }
    private static void saved(Campaign c){
        ok(c.household.valid(c)&&c.honour.valid(c),"invalid household "+c.day()+" "+c.message);
    }
    private static Campaign save(Campaign c){return save(c,false);}
    private static Campaign save(Campaign c,boolean legacy){
        saved(c);
        if(gson==null){
            if(legacy)for(Bond b:c.household.people){b.wishDay=b.ashesDay=0;b.boatsBack=false;b.wishLine="";}
            return c;
        }
        try{
            String json=(String)encode.invoke(gson,c);
            if(legacy){
                json=json.replaceAll("\"(?:wishDay|ashesDay|boatsBack|wishLine)\":(?:[0-9]+|true|false|\"[a-z0-9]*\"),","");
                ok(!json.contains("\"wishLine\":")&&!json.contains("\"wishDay\":")&&
                    !json.contains("\"ashesDay\":")&&!json.contains("\"boatsBack\":"),"legacy fixture");
            }
            var copy=(Campaign)decode.invoke(gson,json,Campaign.class);
            saved(copy);saves++;
            if(!legacy)ok(json.equals(encode.invoke(gson,copy)),"round trip");
            return copy;
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void visit(Campaign c,int at){
        var s=c.sites.get(at);c.here=at;c.x=s.x;c.y=s.y;c.halt();
    }
    private static void hours(Campaign c,int hours){
        for(int t=0;t<hours;t++){
            c.time+=PER_HOUR;c.household.hour(c);
            if(c.hour()==0){c.honour.day(c);c.household.day(c);}
        }
        saved(c);
    }
    private static void days(Campaign c,int days){hours(c,days*24);}
    private static Campaign start(int i,boolean marriage){
        Campaign c=Campaign.create(143748L);
        c.gold=800;c.renown=60;
        c.time=28*PER_DAY+6*PER_HOUR;
        Household h=c.household;var a=h.people[i];
        a.met=a.lastContact=a.disputed=1;a.jobs=2;a.choice=1;a.change(16);
        if(marriage){
            a.state=MARRIED;h.pair=i;h.affinity=16;h.marriage=1;
            h.realm=i;h.wedding=HOME[i];h.lastVisit=c.day();
        }else a.platonic();
        if(i==6)c.domain.war(6,7,false);
        visit(c,h.place(c,i));
        ok(c.day()==29&&h.present(c,i)&&choice(c,WISHES+i,1).available(),"ready "+i);
        return c;
    }
    private static void sign(Campaign c,int id,int act){
        var option=choice(c,id,act);int version=c.household.version;
        ok(option.available(),id+"/"+act+" locked "+option.blocked());
        c.command("council",id,option.packet());saved(c);
        ok(c.household.version>version,"not signed "+id+"/"+act);
        int after=c.household.version,gold=c.gold,n=c.household.history().size();
        c.command("council",id,option.packet());
        ok(after==c.household.version&&c.gold==gold&&c.household.history().size()==n,"stale packet "+id+"/"+act);
        signs++;
    }
    private static void burn(Campaign c,int place,int duration){
        c.war.burn(c,place,duration);c.honour.after(c,place,3);saved(c);
    }
    private static void closed(Campaign c,int i,String key,String last){
        var h=c.household;var a=h.people[i];var page=Council.page(c,WISHES+i);
        String words=FamilyWords.get(i,key);
        ok(!words.isBlank()&&page!=null&&page.speaker()==-1&&page.options().length==0,"silent report "+i);
        ok(Arrays.asList(page.lines()).contains(words)&&!body(c,WISHES+i).contains("：“"),"line of record "+i);
        ok(a.wishLine.equals(key)&&a.line.equals(last)&&a.wish==(key.equals("wishseized")?STOPPED:DONE),
            "wrong result "+i+" "+a.wishLine+" "+a.line+" "+a.wish);
        ok(h.history().stream().filter(m->m.who()==i&&NEWS.equals(m.title())&&m.words().equals(words)).count()==1,
            "household receipt "+key);
        ok(c.chronicle.pages.stream().filter(m->m.title.equals(ASPIRATION[i])&&m.detail.equals(words)).count()==1,
            "campaign receipt "+key);
        ok(body(c,734).contains("第 "+h.history().stream().filter(m->m.who()==i&&NEWS.equals(m.title())&&m.words().equals(words)).findFirst().orElseThrow().day()+" 日，"+NEWS+"\n"+words)&&!body(c,734).contains(NEWS+"（"+name(i)+"）"),
            "narration attributed to an actor");
        reports++;
    }
    private static void silver(){
        for(boolean old:new boolean[]{false,true}){
            var c=start(2,false);var nation=c.war.nations[2];
            nation.authority=37;
            int before=c.compact.popularity(16);
            sign(c,752,1);burn(c,9,14);
            ok(c.household.people[2].line.equals("hurt")&&body(c,752).startsWith("琳杉"+status("没有停手，自己接着办，")),"other village");
            if(old){
                c.time+=10*PER_DAY;c=save(c,true);
                ok(c.day()==39&&body(c,752).equals(status("日子到了，明天就有消息")),"stale due date");
            }else{days(c,6);c=save(c);}
            ok(c.compact.popularity(16)==before&&c.gold==680,"premature settlement");
            days(c,1);
            ok(c.day()==(old?40:36)&&c.compact.popularity(16)==before+8&&c.war.nations[2].authority==42,"wrong settlement day");
            closed(c,2,"wishshut","hurt");c=save(c);days(c,8);closed(c,2,"wishshut","hurt");
            ok(c.compact.popularity(16)==before+8&&c.war.nations[2].authority==42&&c.gold==680,"double payment or award");
        }
        var c=start(2,false);sign(c,752,1);burn(c,16,5);
        ok(body(c,752).equals("银杉镇"+status("眼下进不去人，这件事先停着")),"blocked town");
        days(c,4);ok(c.household.people[2].until==40&&c.household.people[2].line.equals("burntown"),"burned town");
        days(c,6);ok(c.household.people[2].wish==PENDING,"too soon after fire");days(c,1);
        closed(c,2,"wishshut","burntown");
        c=start(2,true);burn(c,9,5);ok(c.household.people[2].line.equals("apart")&&c.household.closeness()==8,"first fire");
        days(c,1);burn(c,16,5);
        ok(c.household.people[2].line.equals("burntownwed")&&c.household.closeness()==0&&
            c.household.apartUntil==c.day()+28,"second fire in town");
        c=start(2,true);c.household.affinity=19;burn(c,16,4);
        ok(c.household.closeness()==7&&c.household.history().size()==1,"charged twice for one fire");
        for(int state:new int[]{CONSENT,BETROTHED}){
            c=start(2,false);var h=c.household;var a=h.people[2];
            h.pair=2;a.state=state;if(state==BETROTHED){h.due=c.day()+14;h.wedding=16;}
            burn(c,16,3);ok(a.closed()&&h.partner()<0&&a.line.equals("x19"),"pledge during fire "+state);
        }
    }
    private static void brokenTies(){
        for(int i=0;i<8;i++){
            Campaign c=start(i,false);sign(c,WISHES+i,3);c.household.breach(c,i,false);
            String last=c.household.people[i].line;
            c=save(c);days(c,28);closed(c,i,i==1?"wishseized":"wishshut",last);
            ok(c.gold==800,"independent project charged");
            if(i==3)ok(c.household.trainingDiscount(1)==4,"deputy discount");
            c=start(i,true);sign(c,WISHES+i,1);c.household.separate(c,28);
            int affection=c.household.closeness();
            c=save(c);days(c,7);closed(c,i,"wishshut","");
            ok(c.household.closeness()==affection&&c.gold==680,"separation changed payment");
            c=start(i,true);sign(c,WISHES+i,3);
            var h=c.household;h.separate(c,28);h.held=HOME[i];h.bail=c.day()+3;
            days(c,3);ok(h.held<0&&h.people[i].until==60,"release date");
            days(c,25);visit(c,h.place(c,i));sign(c,732,5);
            ok(h.people[i].state==FORMER&&h.people[i].wish==PENDING,"parted before outcome");
            c=save(c);days(c,3);closed(c,i,"wishshut","part");
        }
    }
    private static void requisition(Campaign c){
        var a=c.household.people[1];a.choice=3;a.fixed=true;
        c.career.realm=CROWN;c.career.rank=7;c.domain.war(CROWN,0,true);
        visit(c,c.household.place(c,1));sign(c,711,REQUISITION);
    }
    private static void boats(){
        Campaign c=start(1,false);int before=c.sites.get(4).prosperity;
        sign(c,751,1);days(c,1);requisition(c);c=save(c);
        closed(c,1,"wishseized","hurt");days(c,15);
        ok(c.gold==680&&c.sites.get(4).prosperity==before,"requisition benefits");
        c=start(1,true);sign(c,751,1);days(c,1);requisition(c);
        ok(body(c,751).contains(status("客船还在军中，这件事先停着"))&&choice(c,732,4).hint().contains(boatsBack()),"missing ships");
        c=save(c,true);days(c,28);ok(c.household.people[1].until==64,"ship clock");
        sign(c,732,4);ok(!ships(c.household,1)&&c.household.people[1].boatsBack,"returned vessels");
        c=save(c);days(c,6);ok(c.household.people[1].wish==DONE&&c.household.people[1].line.equals("wishend"),"ship resumed");
        c.household.separate(c,28);ok(!choice(c,732,4).hint().contains(boatsBack()),"re-seized on unrelated dispute");
        c=start(1,true);sign(c,751,3);days(c,1);requisition(c);
        days(c,28);sign(c,732,5);closed(c,1,"wishseized","part");
        c=start(1,false);sign(c,751,1);var a=c.household.people[1];
        a.limits=1;a.state=CLOSED;a.change(0);c=save(c,true);days(c,1);
        closed(c,1,"wishseized","");
    }
    private static void manual(){
        // When a partner travels with the player, the job still belongs to
        // a real site. Confirm that exact location and reject stale guidance.
        var away=start(0,true);var household=away.household;
        household.plan=FOLLOW;visit(away,12);
        var first=choice(away,750,2);
        ok(household.present(away,0)&&first.available()&&first.hint().contains(away.sites.get(HOME[0]).name),
            "help in the wrong place");
        household.people[0].home=13;
        away.command("council",750,first.packet());
        ok(household.people[0].job==null&&choice(away,750,2).hint().contains(away.sites.get(13).name),
            "stale project moved without a new signature");
        sign(away,750,2);hours(away,2);
        ok(Council.page(away,750).place()==13&&Council.page(away,710).place()==13&&
            household.wishStatus(away,0).contains(away.sites.get(13).name)&&
            household.people[0].job.hours==0,"wrong map or hours away from project");
        visit(away,13);hours(away,48);visit(away,12);
        ok(Council.page(away,750).place()==12&&household.wishStatus(away,0).endsWith(status("，从亲友页复命。")),"report at spouse");
        sign(away,710,PROCEED);
        ok(body(away,750).contains(household.wishStatus(away,0)),"P and U disagree");
        for(int spent:new int[]{47,48}){
            var c=start(0,false);sign(c,750,2);hours(c,spent);c=save(c);
            c.household.breach(c,0,false);
            ok(c.household.people[0].job==null,"stale help");
            if(spent==47){
                ok(Council.page(c,750)==null&&c.household.people[0].wish==0,"unfinished hours");
            }else{
                ok(c.household.people[0].until==c.day()+5,"orphan report");
                c=save(c);days(c,5);closed(c,0,"wishshut","hurt");
            }
        }
        var c=start(0,true);sign(c,750,2);hours(c,47);c=save(c);
        ok(c.household.people[0].job.hours==47,"lost an hour on reload");
        hours(c,1);ok(c.household.people[0].job.achieved,"did not work");
        sign(c,710,PROCEED);
        ok(c.household.closeness()==18&&c.household.people[0].until==c.day()+5,"report reward");
        ok(!body(c,750).contains(FamilyWords.get(0,"wishend")),"premature ending");
        days(c,4);ok(c.household.people[0].wish==PENDING,"not yet open");days(c,1);
        ok(c.household.people[0].wish==DONE&&c.household.closeness()==18&&c.gold==800,"report awarded twice");
        c=start(0,true);sign(c,750,2);c.household.separate(c,28);hours(c,48);sign(c,710,PROCEED);
        ok(c.household.closeness()==16,"separated reward");days(c,5);closed(c,0,"wishshut","");
        c=start(0,false);sign(c,750,2);days(c,1);sign(c,710,REFUSE);c=save(c);
        ok(c.household.people[0].job==null&&c.household.people[0].wishDay==0,"aborted shift");
    }
    private static void delays(){
        int[][] sites={{1},{4,23},{16},{},{29,27,28},{31,33,32},{40,44},{46,47}};
        for(int i=0;i<8;i++)for(int place:sites[i]){
            var c=start(i,false);var a=c.household.people[i];
            int old=choice(c,WISHES+i,1).packet();
            c.domain.siege=place;
            ok(body(c,WISHES+i).equals(c.sites.get(place).name+status("眼下进不去人，等能进去了再谈"))&&
                Council.page(c,WISHES+i).options().length==0&&Council.page(c,WISHES+i).place()==-1,"besieged "+i+"/"+place);
            ok(c.household.wishStatus(c,i).equals(body(c,WISHES+i)),"siege not in P");
            c.command("council",WISHES+i,old);ok(a.wish==0&&c.gold==800,"blocked order accepted");
            c.domain.siege=-1;sign(c,WISHES+i,1);
            ok(body(c,WISHES+i).equals(status("今天刚定下，")+status("第 ")+36+status(" 日可办成")),"project greeting");
            days(c,1);ok(body(c,WISHES+i).contains(FamilyWords.get(i,"wishwait")),"day two "+i);
            c.war.burn(c,place,4);days(c,3);
            ok(a.until==39&&Council.page(c,WISHES+i).speaker()==-1&&
                body(c,WISHES+i).equals(c.sites.get(place).name+status("眼下进不去人，这件事先停着")),"fire clock");
            days(c,5);ok(a.wish==PENDING,"fire delay");days(c,1);ok(a.wish==DONE,"missing end");
        }
        Campaign c=start(3,false);sign(c,753,1);c.war.burn(c,HOME[3],14);days(c,7);
        ok(c.household.trainingDiscount(1)==4,"training depended on town");
        c=start(5,true);sign(c,755,2);hours(c,23);c.war.burn(c,32,4);hours(c,48);
        ok(c.household.people[5].job.hours==23&&!choice(c,715,RESUME).available(),"working during fire");
        c=start(4,true);var h=c.household;sign(c,754,1);
        h.plan=ESTATE;h.land=0;c.sites.get(0).lord=-1;
        FamilyLife.lost(c,0);ok(h.held==0,"test did not lose estate");
        days(c,7);ok(h.people[4].until==43&&body(c,754).equals(status("等")+"维雪"+status("获释，再接着办")),"hostage working");
        sign(c,732,10);days(c,7);ok(h.people[4].wish==DONE&&c.gold==560,"after release");
        c=start(6,false);sign(c,756,3);c.domain.war(6,7,true);c.time+=32*PER_DAY;
        c=save(c,true);days(c,1);
        ok(c.household.people[6].until==c.day()+1&&body(c,756).contains(status("两国交战，停战后接着办。")),"past due during war");
        c.domain.war(6,7,false);days(c,1);ok(c.household.people[6].wish==DONE,"truce");
    }
    private static void frozen()throws Exception{
        Campaign c=start(2,false);sign(c,752,1);days(c,7);c=save(c);
        String answer=body(c,752);c.compact.detain(c,4,1,12);days(c,1);
        ok(body(c,752).equals(answer)&&answer.contains(FamilyWords.get(2,"wishend")),"revised past after arrest");
        c=start(2,false);c.compact.absentUntil(c,4,Compact.HOUSE,-1);c.war.nations[2].ruler=5;
        int power=c.war.nations[2].authority,before=c.compact.popularity(16);
        ok(body(c,752).contains(FamilyWords.get(2,"x23")),"house arrest");
        sign(c,752,1);days(c,1);ok(body(c,752).contains(FamilyWords.get(2,"wishwaitalone")),"alone waiting");
        days(c,6);c=save(c);ok(c.household.people[2].wishLine.equals("x24")&&c.war.nations[2].authority==power&&
            c.compact.popularity(16)==before+8,"rewarded former ruler");
        c=start(2,false);c.compact.detain(c,4,3,10);sign(c,752,1);days(c,7);answer=body(c,752);
        days(c,10);ok(body(c,752).equals(answer)&&answer.contains(FamilyWords.get(2,"x24")),"revised past after release");
        c=start(2,false);c.compact.detain(c,4,3,10);sign(c,752,3);burn(c,9,3);days(c,18);
        c.compact.detain(c,4,3,11);days(c,10);closed(c,2,"wishshutalone","hurt");
        c=start(2,false);c.compact.detain(c,4,3,10);sign(c,752,4);
        ok(c.household.people[2].line.equals("wishstopalone"),"absent mother");
        var field=Stories.class.getDeclaredField("ledger");field.setAccessible(true);
        for(boolean quiet:new boolean[]{true,false}){
            c=start(6,false);
            var progress=(Stories.Progress[])field.get(c.stories);
            var p=progress[6]=new Stories.Progress();p.completed=3;p.pick[2]=3;p.date[2]=c.time;
            ok(body(c,756).contains(FamilyWords.get(6,"x10")),"wrong canal");
            sign(c,756,1);days(c,1);
            ok(body(c,756).contains(FamilyWords.get(6,"wishwaitbranch")),"wrong canal work");
            if(quiet)c.household.breach(c,6,false);
            days(c,6);answer=body(c,756);p.pick[2]=1;c=save(c);
            ok(body(c,756).equals(answer)&&answer.contains(FamilyWords.get(6,quiet?"wishshutbranch":"x11")),"revised canal");
        }
    }
    private static void stoppage(){
        for(int i=0;i<8;i++){
            var c=start(i,true);sign(c,WISHES+i,4);c=save(c);var a=c.household.people[i];
            ok(c.household.closeness()==10&&a.line.equals("wishstop")&&a.speaker==0&&a.wish==STOPPED&&
                body(c,710+i).contains(FamilyWords.get(i,"wishstop")),"stop response "+i);
            ok(body(c,WISHES+i).equals(status("已搁置"))&&Council.page(c,WISHES+i).speaker()==-1,"asked again after refusal");
            c=save(c,true);days(c,30);ok(c.household.people[i].wish==STOPPED&&c.gold==800,"legacy cancellation");
            c=start(i,false);sign(c,WISHES+i,1);days(c,7);int records=c.chronicle.pages.size();
            c=save(c,true);days(c,3);ok(c.household.people[i].wish==DONE&&c.chronicle.pages.size()==records&&c.gold==680,
                "legacy receipt reissued "+i);
        }
    }
    private static void ashes(){
        for(int i=0;i<8;i++)if(i!=2)for(boolean friend:new boolean[]{true,false}){
            var c=start(i,false);var a=c.household.people[i];
            if(!friend)a.state=OPEN;
            burn(c,HOME[i],3);days(c,3);c=save(c);a=c.household.people[i];
            visit(c,c.household.place(c,i));
            int score=a.affinity;String line=FamilyWords.get(i,"ashes");
            ok(c.household.greeting(c,i).equals(line),"friendly after arson "+i);
            sign(c,710+i,CHAT);ok(a.line.equals("ashes")&&a.chats==0&&a.affinity==score,"bonus for ashes");
            sign(c,710+i,LETTER);ok(a.line.equals("ashes")&&a.speaker==2&&a.affinity==score&&a.letters==0,"mail bonus");
            days(c,24);ok(c.household.greeting(c,i).equals(line),"early recovery");
            days(c,1);ok(!c.household.greeting(c,i).equals(line),"permanent silence");
            sign(c,710+i,CHAT);ok(a.chats==1&&a.affinity==score+1,"unrecovered chat");
        }
        var c=Campaign.create(143748L);c.renown=60;visit(c,16);burn(c,9,2);
        ok(!c.household.present(c,2)&&body(c,712).contains("琳杉"+edition.text("Courtship","没有见你。守门的说，她知道你是谁。"))&&
            Council.page(c,712).speaker()==-1&&Council.page(c,712).options().length==0,"unmet actor");
    }
    private static void manuscript(Path root)throws Exception{
        if(!Files.isRegularFile(root))throw new AssertionError("missing original "+root);
        edition=SignedEdition.read(root,"FamilyWords","FamilyWishes","FamilyPages","Courtship");
        var unique=new HashSet<String>();
        for(String row:Files.readAllLines(root))if(row.matches("[0-7]\\|[a-z]+\\|.*")){
            int split=row.indexOf('|',2);
            ok(unique.add(row.substring(0,split))&&FamilyWords.get(row.charAt(0)-'0',row.substring(2,split))
                .equals(edition.text("FamilyWords",row.substring(0,split).replace('|','.')+".0",row.substring(split+1))),
                "wrong manuscript line "+row.substring(0,split));
            lines++;
        }
        ok(lines==39,"incomplete wish manuscript");
    }
    private static void invalid(){
        var fresh=Campaign.create(143748L);
        for(int k=-1;k<=8;k++)ok(fresh.household.wishStatus(fresh,k).isEmpty(),"unmet wish information");
        Campaign c=start(0,false);var h=c.household;var a=h.people[0];
        a.wishDay=1;ok(!h.valid(c),"date without a project");a.wishDay=0;
        a.ashesDay=c.day()+1;ok(!h.valid(c),"future fire");a.ashesDay=0;
        a.boatsBack=true;ok(!h.valid(c),"boats on land");a.boatsBack=false;
        sign(c,750,3);
        a.until++;ok(!h.valid(c),"impossible wait");a.until--;
        a.wishDay=c.day()+1;ok(!h.valid(c),"future contract");a.wishDay--;
        a.wishLine="wishend";ok(!h.valid(c),"receipt before conclusion");a.wishLine="";
        days(c,28);
        for(String key:new String[]{null,"x24","wishseized","wishshutbranch","street"}){
            a.wishLine=key;ok(!h.valid(c),"wrong project key "+key);
        }
        a.wishLine="wishend";saved(c);
    }
    public static void main(String[] args)throws Exception{
        try{
            var type=Class.forName("com.google.gson.Gson");gson=type.getConstructor().newInstance();
            encode=type.getMethod("toJson",Object.class);decode=type.getMethod("fromJson",String.class,Class.class);
        }catch(ClassNotFoundException absent){System.out.println("Gson unavailable");}
        manuscript(Path.of(args.length==0?"design/claude/36/家事心愿裁定与补稿.md":args[0]));
        silver();brokenTies();boats();manual();delays();frozen();stoppage();ashes();invalid();
        System.out.println("WISHES_OK checks="+checks+" signatures="+signs+" saves="+saves+" reports="+reports+" lines="+lines);
    }
}

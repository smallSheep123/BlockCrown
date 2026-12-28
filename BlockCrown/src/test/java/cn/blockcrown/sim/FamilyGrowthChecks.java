package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Household.*;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.FamilyGrowth.*;
import static cn.blockcrown.sim.FamilyTableChecks.*;
import static cn.blockcrown.sim.ServiceSteps.choice;

/** The decisions in this check go through the same dated options as the family book. */
public final class FamilyGrowthChecks {
    private static int checks,orders,replies;
    private static void ok(boolean b,String why){
        checks++;if(!b)throw new AssertionError(why);
    }
    private static void days(Campaign c,int d){
        c.time+=d*PER_DAY;
        var h=c.household;
        h.growth.day(c,h);
        ok(h.valid(c),"invalid at "+c.day()+" "+c.message);
    }
    private static void age(Campaign c,int n,int years){
        var h=c.household;int left=h.births[n]+years*YEAR-c.day();
        ok(left>=0,"backwards");
        h.steps[n]=4;
        days(c,left);
    }
    private static String act(Campaign c,int id,int a){
        int version=c.household.version;
        var old=save(c);body(c,id);
        var o=choice(c,id,a);
        ok(o.available(),id+" / "+a+" "+o.blocked());
        c.command("council",id,o.packet());
        ok(c.household.version>version&&c.household.valid(c),"decision "+id+"/"+a+" "+c.message);
        String reply=c.message;
        if(old!=c){
            var facts=FamilyPages.review(old,id,o);
            ok(facts!=null&&!facts.isEmpty(),"empty context");
            if(c.gold<old.gold)ok(String.join(" ",facts).contains(c.gold+" 银"),"wrong balance "+facts);
        }
        ok(!reply.isBlank()&&!reply.contains("{")&&!reply.contains("}")&&!reply.contains("“”"),"line "+reply);
        if(old!=c){
            var sheet=FamilyPages.response(old,c,id,o);
            ok(sheet!=null&&String.join("\n",sheet.lines()).equals(reply),"receipt "+reply);
            if(topic(id)==SCHOOL)
                ok(sheet.speaker()==(a>=22?a-22:-1),"wrong teacher");
            if(id!=SEAL){
                int index=child(id);String name=old.household.growth.title(old,old.household,index);
                for(var alternative:Council.page(old,id).options()){
                    if(alternative.available()&&alternative.packet()!=o.packet()&&!alternative.label().equals(o.label()))
                        ok(FamilyPages.response(old,c,id,alternative)==null,"accepted a different answer for "+name);
                }
            }
            replies++;
        }
        int rev=c.household.version,gold=c.gold;
        c.command("council",id,o.packet());
        ok(c.household.version==rev&&c.gold==gold,"replay "+id+"/"+a);
        orders++;return reply;
    }
    private static void blocked(Campaign c,int id,int a){
        var o=choice(c,id,a);
        ok(!o.available()&&!o.blocked().isBlank(),"available "+id+"/"+a);
        int v=c.household.version,cash=c.gold;
        c.command("council",id,o.packet());
        ok(c.household.version==v&&cash==c.gold,"commit blocked "+id+" / "+a+" "+c.message);
    }
    private static void parent(int i,int craft){
        var c=wed(i);var h=c.household;var g=h.growth;var k=g.children[0];
        baby(c,0,0);ok(Council.page(c,YOUNGER)==null&&Council.page(c,SEAL)==null,"empty pages");
        ok(act(c,GROWTH,i+1).contains(savedName(i+1))&&k.given==i+1,"name");
        age(c,0,9);ok(body(c,page(0,SCHOOL)).contains(savedName(i+1)),"mother nine");
        c.gold=59;blocked(c,page(0,SCHOOL),8+craft);c.gold=400;
        int stale=choice(c,page(0,SCHOOL),8+craft).packet();
        int teacher=new int[]{-1,4,2,0}[craft];
        c.tales.companion=teacher;c.command("council",page(0,SCHOOL),stale);
        ok(k.craft==0&&c.gold==400,"stale fee");
        int free=(i+craft)%2;
        if(free==0)c.tales.companion=-1;
        String answer=act(c,page(0,SCHOOL),free==1?22+teacher:8+craft);
        ok(k.craft==craft&&c.gold==(free==1?400:340),"tuition "+answer);
        ok(answer.contains(free==1?Roadfolk.ALL[teacher].name():"60 银"),"teacher "+answer);
        age(c,0,12);
        int trouble=12+i%3,away=15+i%3;
        ok(body(c,GROWTH).contains(name(i)),"mother twelve");
        at(c,0);ok(Council.page(c,page(0,CHAT))==null,"interview at a distance");at(c,1);
        act(c,page(0,CHAT),trouble);ok(k.heard&&k.close==(trouble!=14?1:0),"listening");
        age(c,0,14);act(c,page(0,ROAD),away);
        ok(k.trip==c.day()&&k.close==(away!=17?2:0),"parting");
        days(c,27);ok(k.letter==0,"letter early");
        days(c,1);ok(k.letter==c.day()&&h.history().get(0).title().contains("的信"),"letter");
        int firstDate=k.letter;days(c,1);ok(k.letter==firstDate,"letter twice");
        var apprentice=KinPortrait.of(c,0);
        ok(apprentice!=null&&apprentice.age()==14&&apprentice.youth()>.25f,"young sitter");
        String childLine=apprentice.name()+"：“"+FamilyWords.get(8,"learn"+craft)+"”";
        ok(KinPortrait.speaking(c,SEAL,childLine)<0&&KinPortrait.speaking(c,LETTERS,childLine)<0&&
            KinPortrait.speaking(c,GROWTH,childLine.replace("：“","的信：“"))<0,"letter became live");
        age(c,0,16);ok(!minor(c,h),"adult in nursery");
        KinPortrait first=KinPortrait.of(c,0);
        ok(first!=null&&first.name().equals(savedName(i+1))&&first.craft()==craft&&
            Visage.valid(first.features())&&first.features()!=0&&Visage.get(first.features(),Visage.BEARD)==0,
            "young adult appearance "+first);
        ok(first.features()==apprentice.features()&&first.youth()==0f,"different face on coming of age");
        ok(first.equals(KinPortrait.of(save(c),0)),"adult changed after reload");
        String tagged=first.name()+"：“"+FamilyWords.get(8,"visit"+craft)+"”";
        ok(KinPortrait.speaking(c,SEAL,tagged)==KinPortrait.FIRST&&
            KinPortrait.speaking(c,GROWTH,tagged)==KinPortrait.FIRST&&KinPortrait.speaking(c,YOUNGER,tagged)<0&&
            KinPortrait.speaking(c,LETTERS,tagged)<0&&KinPortrait.speaking(c,SEAL,first.name())<0&&
            KinPortrait.speaking(c,SEAL,name(i)+"：“"+tagged+"”")<0,"wrong visitor or speaker");
        if(craft==3){
            act(c,page(0,LIVELIHOOD),20);days(c,YEAR-1);
            ok(g.stage(c,h,0)==0&&k.delayed,"delay");
            days(c,1);
            for(var o:Council.page(c,page(0,LIVELIHOOD)).options())ok((o.packet()&31)!=20,"delay twice");
        }
        c.gold=119;blocked(c,page(0,LIVELIHOOD),18);c.gold=300;
        boolean fund=(i&1)==0;
        act(c,page(0,LIVELIHOOD),fund?18:19);
        ok(k.job==c.day()+(fund?1:28)&&c.gold==(fund?180:300),"capital");
        days(c,k.job-c.day());
        ok(k.post==0&&k.working(c.day()),"work assigned to an unchosen site");
        act(c,page(0,LIVELIHOOD),25);int site=k.at();
        ok(site==1&&k.working(c.day()),"workplace "+site);
        var town=c.sites.get(site);town.recruits=2;town.stock[2]=4;town.stock[5]=2;
        c.war.allegiance(site,45-c.war.loyalty(site));
        act(c,page(0,LIVELIHOOD),21);blocked(c,page(0,LIVELIHOOD),21);
        days(c,5);ok(town.stock[5]==2&&town.recruits==2&&c.war.loyalty(site)==45,"early work");
        days(c,1);
        ok(town.stock[5]==(craft==3?3:2)&&town.stock[2]==(craft==3?6:4)&&town.recruits==(craft==2?3:2)
            &&c.war.loyalty(site)==(craft==1?46:45),"work "+craft);
        c.domain.siege=site;int logs=town.stock[2],recruits=town.recruits,faith=c.war.loyalty(site);
        days(c,7);ok(town.stock[2]==logs&&town.recruits==recruits&&c.war.loyalty(site)==faith,"siege");
        ok(!g.out(c,h,site).isEmpty(),"missing siege line");blocked(c,page(0,LIVELIHOOD),21);c.domain.siege=-1;
        days(c,14);blocked(c,page(0,LIVELIHOOD),21);days(c,1);act(c,page(0,LIVELIHOOD),21);
        town.recruits=6;town.stock[2]+=town.space(2);town.stock[5]+=town.space(5);
        c.war.allegiance(site,80-c.war.loyalty(site));
        days(c,6);ok(town.recruits==6&&town.space(2)==0&&town.space(5)==0&&c.war.loyalty(site)==80,"cap");
        days(c,k.job+YEAR-1-c.day());blocked(c,SEAL,1);days(c,1);
        c.domain.war(CROWN,3,true);h.observe(c);blocked(c,SEAL,1);c.domain.war(CROWN,3,false);h.observe(c);
        at(c,0);blocked(c,SEAL,1);at(c,1);
        if(craft==3){
            act(c,SEAL,2);int close=k.close;days(c,YEAR-1);blocked(c,SEAL,1);days(c,1);
            act(c,SEAL,2);ok(close==k.close,"repeat beside");days(c,YEAR);
        }else if(craft==2){
            act(c,SEAL,3);days(c,27);blocked(c,SEAL,1);days(c,1);
        }
        var realm=c.war.nations[CROWN];realm.authority=60;realm.discord=18;
        ok(Council.entries(c,Council.POLICY).stream().filter(e->e.id()==SEAL).count()==1&&
            Council.entries(c,Council.KINSHIP).stream().noneMatch(e->e.id()==SEAL),"decree misplaced");
        ok(KinPortrait.of(c,0).features()==first.features(),"sitter changed clothes and face together");
        String response=act(c,SEAL,1);
        ok(g.keeper==0&&g.rewarded&&g.handovers==1&&realm.authority==65&&realm.discord==13,"first seal "+response);
        ok(response.contains(g.title(c,h,0))&&response.contains("王权")&&!response.contains(name(i)+"：“"),"only the appointee speaks");
        ok(response.contains("60 点 → 65 点")&&response.contains("18 点 → 13 点")&&response.contains("第 "+(c.day()+28)+" 日"),"decree");
        for(String soldier:Cohort.NAME)ok(!response.contains(soldier+"：“"),"a soldier joined a private audience");
        ok(c.chronicle.pages.get(0).answerRole==Chronicle.CHOICE&&c.chronicle.pages.get(0).detail.equals(response),"authority in archive");
        c.war.allegiance(0,21-c.war.loyalty(0));
        days(c,27);ok(c.war.loyalty(0)==21,"early aid");
        days(c,1);ok(c.war.loyalty(0)==26&&!c.message.contains("{"),"aid "+c.message);
        act(c,SEAL,7);ok(g.keeper==-1&&realm.authority==60,"return");
        days(c,1);act(c,SEAL,1);
        ok(g.handovers==2&&realm.authority==60&&realm.discord==13,"repeat effect");
        c=save(c);c.career.rank=6;c.household.observe(c);
        ok(Council.page(c,SEAL)==null&&c.household.growth.keeper<0,"crown lost");save(c);
    }
    private static void several(){
        var c=wed(4);var h=c.household;var g=h.growth;
        baby(c,0,0);act(c,GROWTH,3);
        days(c,220);baby(c,1,0);blocked(c,YOUNGER,3);act(c,YOUNGER,2);
        age(c,0,12);ok(g.children[0].craft==0&&g.children[1].craft==0,"family trade assigned without consent");
        age(c,1,16);
        for(int n=0;n<2;n++){
            var k=g.children[n];
            ok(k.craft==0&&k.trip==0&&!k.homeStudy&&k.letter==0,"a missed departure decided a career");
            act(c,page(n,SCHOOL),11);
            blocked(c,page(n,LIVELIHOOD),19);days(c,1);
            act(c,page(n,LIVELIHOOD),19);
        }
        days(c,YEAR+28);
        var elder=KinPortrait.of(c,0);var younger=KinPortrait.of(c,1);
        ok(elder!=null&&younger!=null&&elder.features()!=younger.features(),"indistinguishable siblings");
        String reply=act(c,SEAL,4);
        ok(g.keeper==1&&!reply.contains("冬麦：“")&&reply.contains("云雀"),"wrong child "+reply);
        for(var child:g.children)ok(child.letter==0&&child.farewell==0,"a home apprentice wrote from the road");
        for(int k=0;k<34;k++)own(c,k);
        var last=c.compact.congress.ending;last.week(c);
        ok(last.world()==Afterword.ONE&&last.valid(c),"unification with two adult children");
        c=save(c);last=c.compact.congress.ending;
        c.career.rank=6;c.household.observe(c);
        last.choose(c,Afterword.ID,1);
        String testimony=body(c,Afterword.ID);
        ok(testimony.contains(BookRows.line(FamilyGrowth.word("sitting"),"云雀"))&&!testimony.contains("一人占了"),
            "wrong appointee or age in the ending "+testimony);
        save(c);
        c=wed(7);h=c.household;g=h.growth;
        baby(c,0,1);baby(c,1,6);h.adoptions=2;
        g.arrived(c,h,1);String own=g.label(c,h,1);
        ok(byAge(h,0)==1&&g.children[1].given>=9&&body(c,YOUNGER).contains("原来的名字"),"adopted");
        for(var o:Council.page(c,YOUNGER).options())ok((o.packet()&31)>8,"adopted name changed");
        c=save(c);h=c.household;g=h.growth;
        age(c,1,9);ok(g.label(c,h,1).equals(own),"own name");
        act(c,page(1,SCHOOL),10);age(c,1,16);act(c,page(1,LIVELIHOOD),18);save(c);
    }
    private static void lateTrip(){
        for(int send=15;send<=17;send++){
            Campaign c=wed(1);baby(c,0,0);act(c,GROWTH,7);
            age(c,0,14);act(c,page(0,SCHOOL),10);days(c,2*YEAR-1);
            act(c,page(0,ROAD),send);
            c=save(c);
            var h=c.household;var g=h.growth;var child=g.children[0];
            ok(child.farewell==send-14&&!child.homeStudy,"parting lost");
            days(c,1);
            ok(years(c,h,0)==16&&g.stage(c,h,0)==0&&child.travelling(c.day()),"wanderer appeared at home");
            for(var option:Council.page(c,page(0,LIVELIHOOD)).options())
                ok((option.packet()&31)<18,"job offered while away");
            days(c,26);ok(child.letter==0,"premature letter");
            days(c,1);ok(child.letter==c.day()&&g.stage(c,h,0)==0,"home before letter");
            c=save(c);days(c,1);
            ok(c.household.growth.stage(c,c.household,0)==ADULT,"lost adult decision");
            act(c,page(0,LIVELIHOOD),18);days(c,1);save(c);
            var worker=c.household.growth.children[0];
            ok(worker.job==c.day()&&worker.letter+2==worker.job,"incorrect return date");
            int part=worker.farewell;
            worker.farewell=4;ok(!c.household.valid(c),"bad farewell accepted");worker.farewell=part;
            worker.homeStudy=true;ok(!c.household.valid(c),"absent and present");worker.homeStudy=false;
            ok(c.household.valid(c),"restoring history failed");
        }
    }
    public static void main(String[] args){
        for(int i=0;i<COUNT;i++)for(int skill=1;skill<=3;skill++)parent(i,skill);
        lateTrip();several();System.out.println("FAMILY_GROWTH_OK checks="+checks+" orders="+orders+" receipts="+replies);
    }
}

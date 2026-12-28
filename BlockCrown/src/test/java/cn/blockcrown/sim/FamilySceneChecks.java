package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Household.*;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.FamilyGrowth.*;
import static cn.blockcrown.sim.FamilyTableChecks.*;
import static cn.blockcrown.sim.ServiceSteps.choice;

/** Regression cases for the immediate audience, the dated record, and the
 * family member who is actually present. All decisions cross the public
 * command boundary. This test uses no network or art resources. */
public final class FamilySceneChecks {
    private static int tests,actions,archive,mentors,remote,grants;
    private static void ok(boolean pass,String issue){
        tests++;if(!pass)throw new AssertionError(issue);
    }
    private static void advance(Campaign c,int d){
        ok(d>0,"advance");
        var h=c.household;
        c.time+=d*PER_DAY;h.lastVisit=c.day();
        for(int i=0;i<h.issue;i++)if(years(c,h,i)>=6)h.steps[i]=4;
        h.growth.day(c,h);h.observe(c);
        ok(h.valid(c),"bad family "+c.day());
    }
    private static String published(Campaign c,int owner,String key){
        String template=FamilyWords.get(owner,key);
        ok(!template.isBlank(),"unwritten family entry "+owner+"/"+key);
        var h=c.household;var child=h.growth.children[0];
        String text=template.replace("{孩}",h.growth.title(c,h,0)).replace("{名}",Household.name(h.mother[0]))
            .replace("{岁}",Integer.toString(years(c,h,0))).replace("{业}",CRAFT[child.craft]);
        ok(!text.contains("{")&&!text.contains("}"),"unresolved family entry "+owner+"/"+key);
        return text;
    }
    private static void verifyWords(Campaign c,String note,int owner,String key){
        String exact=published(c,owner,key);
        ok(note.contains(exact),"receipt does not contain "+owner+"/"+key+" in "+note);
    }
    private static String issue(Campaign c,int id,int a){
        var choice=choice(c,id,a);
        var h=c.household;
        int version=h.version;
        ok(choice.available()&&!choice.label().isBlank(),id+" "+a+" "+choice.blocked());
        var proof=FamilyPages.review(c,id,choice);
        ok(proof!=null&&!proof.isEmpty(),"missing conditions");
        var original=save(c);
        c.command("council",id,choice.packet());
        ok(h.valid(c)&&h.version>version&&!c.message.isBlank(),"commit "+id+"/"+a);
        String reply=c.message;
        ok(!reply.contains("“”")&&!reply.contains("{")&&!reply.contains("}"),"malformed reply "+reply);
        if(id==SEAL)ok(reply.startsWith(proof.get(0)),"the player said something different");
        var memory=h.history().get(0);
        ok(memory.day()==c.day()&&memory.words().equals(reply),"family transcription "+a);
        var book=c.chronicle.pages.get(0);
        ok(book.day==c.day()&&book.answerRole==Chronicle.CHOICE&&choice.label().equals(book.answer)&&book.detail.equals(reply),
            "unattributed choice "+a);
        ok(java.util.Arrays.stream(reply.split("\n")).allMatch(t->KinPortrait.speaking(c,LETTERS,t)<0),
           "historical speaker "+a);
        if(original!=c){
            var answer=FamilyPages.response(original,c,id,choice);
            ok(answer!=null&&String.join("\n",answer.lines()).equals(reply),"receipt lost "+a);
            int old=book.answerRole;book.answerRole=Chronicle.RESULT;
            ok(FamilyPages.response(original,c,id,choice)==null,"unrelated result posing as a choice");
            book.answerRole=old;
            archive++;
        }
        actions++;return reply;
    }
    private static void household(int i,int craft,int route){
        Campaign c=wed(i);var h=c.household;
        baby(c,0,0);int name=i+1;
        boolean away=(i+route)%2==0;
        if(away)at(c,0);
        ok(h.present(c,i)!=away,"initial distance");
        ok(KinPortrait.of(c,0)==null,"infant carried an adult model");
        String named=issue(c,GROWTH,name);
        verifyWords(c,named,i,away?"namedPost":"named");
        ok(named.startsWith(Household.name(i)+(away?"的信":"")+"：“")&&named.contains(savedName(name)),"birth attribution");
        advance(c,(9+route)*YEAR);
        int teacher=new int[]{-1,4,2,0}[craft];c.tales.companion=teacher;
        var room=Council.page(c,page(0,SCHOOL));
        ok(room.speaker()==(away?-1:24+i)&&body(c,page(0,SCHOOL)).contains(savedName(name)),"teacher's location");
        verifyWords(c,body(c,page(0,SCHOOL)),i,away?"ninePost":"nine");
        int cash=c.gold;
        String talk=issue(c,page(0,SCHOOL),22+teacher);
        ok(c.gold==cash&&talk.contains(Roadfolk.ALL[teacher].name()+"：“"),"unpaid teacher missing "+talk);
        verifyWords(c,talk,8,(away?"learnPost":"learn")+craft);
        verifyWords(c,talk,teacher,away?"teachPost":"teach");
        var first=KinPortrait.of(c,0);
        ok(first!=null&&first.age()==9+route&&first.craft()==craft,"wrong apprentice");
        ok((KinPortrait.speaking(c,page(0,SCHOOL),talk.split("\n")[0])<0)==away,"animated a distant child");
        mentors++;if(away)remote++;
        c.tales.companion=-1;
        at(c,1);advance(c,(3-route)*YEAR);
        int old=h.affinity;
        verifyWords(c,body(c,page(0,CHAT)),i,"twelve");
        verifyWords(c,choice(c,page(0,CHAT),12+route).label(),i,route==0?"listen":route==1?"amend":"delegate");
        String answer=issue(c,page(0,CHAT),12+route);
        verifyWords(c,answer,route==2?i:8,route==0?"heard"+i:route==1?"sorry"+i:"handle");
        var child=h.growth.children[0];
        ok(child.heard&&child.close==(route==2?0:1)&&h.affinity==old-(route==2?1:0),"wrong relationship");
        if(route!=2)ok(KinPortrait.speaking(c,page(0,CHAT),answer)==KinPortrait.FIRST,"answer by another child");
        advance(c,2*YEAR);
        int send=(route+craft)%3;
        verifyWords(c,body(c,page(0,ROAD)),i,"fourteen");
        String goodbye=issue(c,page(0,ROAD),15+send);
        verifyWords(c,goodbye,8,"leave"+craft+"_"+(send+1));
        ok(child.farewell==send+1&&KinPortrait.speaking(c,page(0,ROAD),goodbye)==KinPortrait.FIRST,"parting");
        int departure=child.trip;
        advance(c,27);ok(child.letter==0,"letter arrived too soon");
        advance(c,1);
        var letter=h.history().get(0);
        verifyWords(c,letter.words(),8,"learnt"+craft+"_"+(send+1));
        ok(letter.day()==departure+28&&child.letter==letter.day()&&!letter.words().isBlank()&&!letter.words().contains("{"),"letter mismatch");
        ok(KinPortrait.speaking(c,LETTERS,letter.words())<0,"writer appears in archive");
        advance(c,2*YEAR-28);
        var adult=KinPortrait.of(c,0);
        ok(adult.age()==16&&adult.features()==first.features()&&adult.youth()==0&&first.youth()>0,"sitter changed at sixteen");
        ok(h.growth.stage(c,h,0)==ADULT&&body(c,page(0,LIVELIHOOD)).contains(savedName(name)+"：“"),"where to work");
        verifyWords(c,body(c,page(0,LIVELIHOOD)),i,"sixteen");
        verifyWords(c,body(c,page(0,LIVELIHOOD)),8,(child.close>=2?"grown":"cool")+craft);
        int purse=c.gold;
        String capital=issue(c,page(0,LIVELIHOOD),18);
        ok(c.gold==purse-120&&child.job==c.day()+1,"investment");
        verifyWords(c,capital,8,"fund");
        advance(c,1);String visit=issue(c,page(0,LIVELIHOOD),21);
        verifyWords(c,visit,8,"visit"+craft);
        advance(c,28);String next=issue(c,page(0,LIVELIHOOD),21);
        verifyWords(c,next,8,"repeatVisit"+craft);
        ok(!choice(c,page(0,LIVELIHOOD),21).available(),"two meals on the same day");
        advance(c,child.job+YEAR-c.day());
        var realm=c.war.nations[CROWN];realm.authority=99;realm.discord=2;
        int slot=choice(c,SEAL,1).packet();at(c,0);
        c.command("council",SEAL,slot);ok(h.growth.keeper==-1&&!body(c,SEAL).contains("：“"),"court followed the traveller");
        at(c,1);
        verifyWords(c,body(c,SEAL),8,"seal"+craft);
        String grant=issue(c,SEAL,1);
        verifyWords(c,grant,8,"grant");verifyWords(c,grant,8,"acceptseal"+craft);
        ok(h.growth.keeper==0&&realm.authority==100&&realm.discord==0,"out-of-range authority");
        for(String nameOfSoldier:Cohort.NAME)ok(!grant.contains(nameOfSoldier+"：“"),"outsider at court");
        at(c,0);
        String revoke=issue(c,SEAL,7);
        verifyWords(c,revoke,8,"remoteRecall");
        ok(!revoke.contains("：“")&&h.growth.keeper==-1&&realm.authority==95,"remote recall got a live answer");
        at(c,1);advance(c,1);
        String renewed=issue(c,SEAL,1);
        verifyWords(c,renewed,8,"reseal"+craft);
        ok(realm.authority==95&&realm.discord==0&&h.growth.handovers==2,"reward paid twice");
        grants+=2;
        var copy=save(c);
        ok(copy.household.history().get(0).words().equals(renewed),"saved wrong reply");
    }
    private static void sealedAddress(int n){
        Campaign c=wed(5);var h=c.household;var g=h.growth;
        baby(c,0,1);baby(c,1,0);advance(c,16*YEAR);
        issue(c,page(n,LIVELIHOOD),22+n);advance(c,YEAR+56);
        String original=g.title(c,h,n);
        issue(c,SEAL,1+3*n);
        for(int k=0;k<34;k++)own(c,k);
        var finalPage=c.compact.congress.ending;
        finalPage.week(c);ok(finalPage.world()==Afterword.ONE&&finalPage.valid(c),"incomplete coda");
        c=save(c);
        // No live given name, visit, or subsequent assignment can rename
        // the person holding the seal in an already dated historical record.
        c.household.growth.children[n].given=7;
        finalPage=c.compact.congress.ending;
        finalPage.choose(c,Afterword.ID,1);
        String entry=body(c,Afterword.ID);
        ok(entry.contains(original)&&!entry.contains(savedName(7)),"retrospective rename "+n);
        ok(c.household.valid(c)&&finalPage.valid(c),"assigned name to an adult");
    }
    /** The date of the decision and both home situations are historical.
     * A reload, a new marriage or a birthday must not substitute another age. */
    private static void coda(){
        int[] ages={0,1,5,6,11,12,15,16,23};
        int[] phase={0,1,1,2,2,3,3,4,4};
        String[] slots={"homeEnding","twoEnding","awayEnding","mixedEnding"};
        for(int kind=0;kind<4;kind++)for(int j=0;j<ages.length;j++){
            int years=ages[j];
            Campaign c=wed(j%8);c.time+=24*YEAR*PER_DAY;
            var h=c.household;h.lastVisit=c.day();
            boolean pair=kind%2==1;
            int oldest=pair?j%2:0;
            baby(c,0,oldest==0?years:0);
            if(pair)baby(c,1,oldest==1?years:0);
            if(kind==2)h.separate(c,28);
            if(kind==3)h.mother[1]=(h.pair+1)%8;
            for(int k=0;k<34;k++)own(c,k);
            boolean individual=kind==3||kind==2&&ChildResidence.present(c,h,0);
            String[] words={SideWords.END_FAMILY,SideWords.END_OTHER,years==6?SideWords.END_PART:SideWords.END_SMALL,
                SideWords.END_TEEN,SideWords.END_ADULT};
            String person=h.growth.title(c,h,oldest);
            String other=pair?h.growth.title(c,h,1-oldest):"";
            var book=c.compact.congress.ending;book.week(c);
            ok(book.world()==Afterword.ONE&&book.valid(c),"no family history");
            c=save(c);
            c.time+=17*YEAR*PER_DAY;
            c.compact.congress.ending.choose(c,Afterword.ID,1);
            var lines=java.util.Arrays.asList(Council.page(c,Afterword.ID).lines());
            String target=FamilyGrowth.word(slots[kind]+phase[j]);
            if(individual){
                ok(!lines.contains(target)&&lines.contains(words[phase[j]].replace(FamilyText.CHILD,person)),
                    "missing child at roll "+kind+"/"+years+" "+lines);
                if(pair)ok(lines.contains(SideWords.END_FAMILY.replace(FamilyText.CHILD,other)),"missing sibling");
            }else ok(lines.contains(target),"dated family line "+kind+"/"+years);
            ok(save(c).compact.congress.ending.valid(c),"bad saved coda");
        }
    }
    private static void pagination(){
        for(int size=1;size<=22;size++)for(int first=0;first<=60;first++)for(int length=1;length<=40;length++){
            int left=size-first%size;
            int pad=BookRows.padding(first,length,size);
            ok(pad>=0&&pad<size,"extra leaf");
            ok(pad==0||pad==left&&length<=size&&length>left,"unnecessary padding");
            if(length<=size)ok((first+pad)/size==(first+pad+length-1)/size,"split a short reply");
        }
    }
    private static void replies(){
        for(int room=82;room<340;room+=5)for(int lines=1;lines<=29;lines++)
            for(int pitch=11;pitch<=14;pitch++)for(int choice=1;choice<=4;choice++){
                int step=BookRows.choicePitch(room,lines,pitch,choice);
                boolean fits=choice<=3&&room>=lines*11+choice*25+5;
                ok(fits==(step>0),"inline answer space");
                if(fits){
                    ok(step>=11&&step<=pitch&&step*lines+BookRows.choiceStrip(choice)<=room,"no overlap");
                    ok(step==pitch||(step+1)*lines+BookRows.choiceStrip(choice)>room,"maximum legible pitch");
                }
            }
    }
    public static void main(String[] args){
        replies();
        pagination();coda();sealedAddress(0);sealedAddress(1);
        for(int i=0;i<COUNT;i++)for(int j=1;j<=3;j++)for(int r=0;r<=2;r++)household(i,j,r);
        System.out.println("FAMILY_SCENE_OK checks="+tests+" actions="+actions+" receipts="+archive+
            " tutors="+mentors+" remote="+remote+" seals="+grants);
    }
}

package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.FamilyGrowth.*;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.FamilyTableChecks.at;
import static cn.blockcrown.sim.FamilyTableChecks.baby;
import static cn.blockcrown.sim.FamilyTableChecks.save;
import static cn.blockcrown.sim.FamilyTableChecks.wed;
import static cn.blockcrown.sim.Household.YEAR;
import static cn.blockcrown.sim.KinPortrait.Location.ABSENT;
import static cn.blockcrown.sim.KinPortrait.Location.FOLLOWING;
import static cn.blockcrown.sim.KinPortrait.Location.MARKET;
import static cn.blockcrown.sim.ServiceSteps.choice;

/** Conversations read a live household. Only an explicitly confirmed, current
 * option on the private sheet may change the child or post a memory. */
public final class FamilyTalkChecks {
    private FamilyTalkChecks(){}
    private static final int FIRST=764,SEAT=1,PORT=4;
    private static int checks,reads,orders,rejections,reloads;
    private static Object gson;
    private static java.lang.reflect.Method encode;
    private static final String[] QUESTIONS={SideWords.CHAT_TAB,SideWords.QUERY_NOW,
        SideWords.QUERY_HOME,SideWords.QUERY_FUTURE,SideWords.QUERY_SECRET};
    private static final String[] BUTTONS={"",SideWords.ASK_NOW,SideWords.ASK_HOME,SideWords.ASK_FUTURE,SideWords.ASK_SECRET};
    private static final String[] STUDY={"",SideWords.DO_STUDY1,SideWords.DO_STUDY2,SideWords.DO_STUDY3};
    private static final String[] BACK={"",SideWords.DO_RET1,SideWords.DO_RET2,SideWords.DO_RET3};
    private static final String[] WORK={"",SideWords.DO_JOB1,SideWords.DO_JOB2,SideWords.DO_JOB3};
    private static final String[] PLAN={"",SideWords.AIM_JOB1,SideWords.AIM_JOB2,SideWords.AIM_JOB3};
    private static void check(boolean ok,String detail){
        if(!ok)throw new AssertionError(detail);
        checks++;
    }
    private static Child kid(Campaign c,int n){return c.household.growth.children[n];}
    /** No mandatory JSON dependency. If available, also compare the complete
     * saved campaign, including the random stream and distant ledgers. */
    private static String snapshot(Campaign c){
        if(gson!=null)try{return (String)encode.invoke(gson,c);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
        var h=c.household;
        var b=new StringBuilder(Arrays.asList(c.time,c.random,c.gold,c.renown,c.message,c.log,h.history(),
            c.chronicle.pages.size(),h.version,h.affinity,h.growth.keeper,h.growth.handovers).toString());
        for(var k:h.growth.children)b.append(Arrays.asList(k.heard,k.close,k.craft,k.given,k.decided,k.studied,
            k.post,k.job,k.trade,k.trip,k.letter,k.care,k.visit,k.moved,k.waitTo,k.root,k.refuge,k.escaped));
        return b.toString();
    }
    private static Campaign family(int parent,int... ages){
        var c=wed(parent);
        c.time+=20*YEAR*PER_DAY;
        for(int n=0;n<ages.length;n++)baby(c,n,ages[n]);
        check(c.household.valid(c),"bad fixture");
        return c;
    }
    private static void pass(Campaign c,int days){
        check(days>0,"backwards");
        for(int i=0;i<days;i++){c.time+=PER_DAY;c.household.growth.day(c,c.household);}
        check(c.household.valid(c),"invalid at "+c.day());
    }
    private static void commit(Campaign c,int id,Stories.Option o){
        int rev=c.household.version;
        check(o.available(),"blocked "+id+" / "+o);
        c.command("council",id,o.packet());
        check(c.household.valid(c)&&c.household.version>rev,"commit "+id+" / "+o+" "+c.message);
        orders++;
    }
    private static void sign(Campaign c,int id,int action){commit(c,id,choice(c,id,action));}
    private static void reject(Campaign c,int id,int packet){
        String before=snapshot(c);
        c.command("council",id,packet);
        check(snapshot(c).equals(before),"unexpected write "+id+"/"+packet+" on "+c.day());
        rejections++;
    }
    private static void tabs(Campaign c,int n,int... expected){
        int id=FIRST+n,root=page(n);
        check(child(id)==n&&topic(id)==CHAT&&page(n,CHAT)==id&&FamilyPages.childRoot(id)==root&&
            FamilyTalk.page(id)&&Council.personalSection(id)==Council.HOMES&&childTab(id).equals(SideWords.CHAT_TAB),
            "wrong page "+id);
        check(Arrays.equals(expected,childTabs(c,root))&&Arrays.equals(expected,childTabs(c,id)),
            "tabs "+id+" / "+Arrays.toString(childTabs(c,id)));
        for(var o:Council.page(c,root).options()){
            int a=o.packet()&31;
            check(a<12||a>14,"private answers on status page");
        }
    }
    private static void absent(Campaign c,int n){
        int id=FIRST+n;
        check(!FamilyTalk.available(c,n)&&FamilyTalk.count(c,id)==0&&Council.page(c,id)==null,"remote chat "+id);
        check(Arrays.stream(childTabs(c,page(n))).noneMatch(x->x==id),"remote tab");
        for(int q=0;q<=4;q++)check(FamilyTalk.ask(c,id,q)==null,"remote question "+q);
    }
    private static String read(Campaign c,int n,int q){
        int id=FIRST+n;
        var p=KinPortrait.of(c,n);
        var sheet=FamilyTalk.ask(c,id,q);
        check(sheet!=null&&p!=null&&sheet.title().equals(p.name())&&sheet.subtitle().equals(QUESTIONS[q]),
            "misaddressed "+id+" / "+q);
        check(sheet.options().length==0&&sheet.speaker()==-1&&sheet.lines().length==1,"not a private reading");
        String line=sheet.lines()[0];
        check(KinPortrait.speaking(c,id,line)==KinPortrait.FIRST+n&&KinPortrait.speaking(c,FIRST+1-n,line)<0&&
            KinPortrait.speaking(c,LETTERS,line)<0&&!line.contains("{")&&!line.contains("}"),"speaker "+line);
        reads++;
        return line;
    }
    private static void expect(Campaign c,int n,int q,String words){
        String line=read(c,n,q);
        check(line.equals(spoken(KinPortrait.nameOf(c,n),words)),"question "+q+" child "+n+" at "+c.day()+" / "+line);
    }
    private static Council.Sheet privateSheet(Campaign c,int n){
        int id=FIRST+n;
        var s=FamilyTalk.ask(c,id,FamilyTalk.PRIVATE);
        check(s!=null&&s.title().equals(KinPortrait.nameOf(c,n))&&s.subtitle().equals(QUESTIONS[4])&&
            Arrays.equals(Arrays.stream(s.options()).mapToInt(o->o.packet()&31).toArray(),new int[]{12,13,14}),
            "wrong private choices");
        check(Arrays.equals(s.options(),Council.page(c,id).options()),"wrong tickets");
        return s;
    }
    private static void silent(Campaign c,int n,int count){
        int id=FIRST+n;
        String before=snapshot(c);
        check(FamilyTalk.count(c,id)==count&&FamilyTalk.ask(c,id,-1)==null&&
            FamilyTalk.ask(c,id,count+1)==null,"bad question range");
        for(int q=1;q<=count;q++)check(FamilyTalk.label(q).equals(BUTTONS[q])&&
            FamilyTalk.hint(q).equals(q==4?SideWords.ASK_AGAIN:QUESTIONS[q]),"wrong control "+q);
        var open=read(c,n,0);
        for(int q=1;q<=3;q++)check(read(c,n,q).equals(read(c,n,q)),"unsteady answer "+q);
        if(count==4){
            var first=privateSheet(c,n);
            for(var o:first.options())if(o.available()){
                var review=FamilyPages.review(c,id,o);
                check(review!=null&&!review.isEmpty()&&FamilyPages.response(c,c,id,o)==null,"unsigned receipt");
            }
            // Drop the sheet without sending anything, open another tab and return.
            Council.page(c,page(n));
            check(Arrays.equals(first.options(),privateSheet(c,n).options()),"lost choice on close");
        }
        check(open.equals(read(c,n,0))&&snapshot(c).equals(before),"reading changed campaign "+id);
    }
    private static void thresholds(){
        var c=family(1,8);
        absent(c,0);absent(c,1);tabs(c,0,GROWTH);
        for(int id:new int[]{-1,0,GROWTH,SCHOOL,758,763,766,SEAL,LETTERS})
            check(!FamilyTalk.page(id)&&FamilyTalk.count(c,id)==0&&FamilyTalk.ask(c,id,0)==null,"wrong root");
        for(int i=0;i<2;i++)check(FamilyTalk.count(null,FIRST+i)==0&&FamilyTalk.ask(null,FIRST+i,0)==null,"null campaign");
        pass(c,YEAR);tabs(c,0,GROWTH,758,764);silent(c,0,3);
        check(KinPortrait.where(c,0,SEAT)==MARKET,"not in market");
        expect(c,0,0,SideWords.HELLO_C);expect(c,0,2,SideWords.HOME_STREETS);
        var original=KinPortrait.of(c,0);
        check(original.name().equals(savedName(ELDEST)),"unnamed first");
        String aim=read(c,0,3);
        sign(c,GROWTH,3);
        var named=KinPortrait.of(c,0);
        check(named.name().equals(savedName(3))&&named.features()==original.features()&&
            read(c,0,3).equals(aim.replace(original.name(),named.name())),"renaming changed personality");
        pass(c,3*YEAR-1);silent(c,0,3);
        pass(c,1);silent(c,0,4);expect(c,0,0,SideWords.HELLO_J);
        int expired=privateSheet(c,0).options()[0].packet();
        reject(c,GROWTH,expired);reject(c,764,12);
        pass(c,1);reject(c,764,expired);
        pass(c,2*YEAR-1);tabs(c,0,GROWTH,758,760,764);
        pass(c,2*YEAR-1);var last=privateSheet(c,0).options()[0];
        pass(c,1);reject(c,764,last.packet());silent(c,0,3);
        tabs(c,0,GROWTH,758,760,762,764);expect(c,0,0,SideWords.HELLO_A);
        check(!kid(c,0).heard&&kid(c,0).close==0&&kid(c,0).craft==0&&kid(c,0).job==0,
            "silence assigned a decision");
        sign(c,762,20);expect(c,0,3,SideWords.DAY_WAIT);
        pass(c,YEAR);check(!read(c,0,3).contains(SideWords.DAY_WAIT),"permanent delay");
    }
    private static void personal(Campaign c,int n,int a){
        var h=c.household;var k=kid(c,n);
        int id=FIRST+n,which=a-12,old=h.affinity;
        var first=privateSheet(c,n);
        String opening=spoken(KinPortrait.nameOf(c,n),n==0?SideWords.HIDDEN_CANE:SideWords.HIDDEN_BASKET);
        check(first.speaker()==-1&&Arrays.asList(first.lines()).contains(opening)&&
            KinPortrait.speaking(c,id,opening)==KinPortrait.FIRST+n,"private issue from wrong sibling");
        var accepted=first.options()[which];
        var before=save(c);
        commit(c,id,accepted);
        String[] answers=n==0?new String[]{SideWords.HEAR_ANSWER,SideWords.MEND_ANSWER,SideWords.OWN_ANSWER}:
            new String[]{SideWords.TEEN_EXPLAIN,SideWords.TEEN_HELP,SideWords.TEEN_SELF};
        check(c.message.equals(spoken(KinPortrait.nameOf(c,n),answers[which]))&&k.heard&&k.close==(a==14?0:1)&&
            k.decided==c.day()&&old==h.affinity&&KinPortrait.speaking(c,id,c.message)==KinPortrait.FIRST+n,
            "wrong private result "+n+"/"+a);
        if(before!=c){
            var receipt=FamilyPages.response(before,c,id,accepted);
            check(receipt!=null&&receipt.speaker()==-1&&Arrays.equals(receipt.lines(),new String[]{c.message})&&
                FamilyPages.response(before,c,id,first.options()[(which+1)%3])==null,"receipt mismatch");
            reloads++;
        }
        for(var o:first.options())reject(c,id,o.packet());
        silent(save(c),n,3);
    }
    private static void siblings(){
        for(int a=12;a<=14;a++){
            var c=Campaign.create(143748L);
            at(c,16);c.gold=180;sign(c,HOUSE,TownHouse.BUY);
            sign(c,HOUSE,SingleAdoption.ASK);sign(c,CHILDREN,FamilyPlanning.TEEN);
            c.time+=14*PER_DAY;SingleAdoption.day(c,c.household);
            check(c.household.mother[0]==-1&&kid(c,0).adoptedAt==14&&KinPortrait.where(c,0,16)==KinPortrait.Location.HOUSE,
                "unaccompanied adoption");
            expect(c,0,2,SideWords.NEW_ROOM);
            pass(c,13);expect(c,0,2,SideWords.HOME_FRESH);
            pass(c,1);expect(c,0,2,SideWords.HOME_ROOF);
            pass(c,13);silent(c,0,3);pass(c,1);silent(c,0,4);
            personal(c,0,a);

            c=family(1,12,14);
            var h=c.household;h.adoptions=2;kid(c,1).adoptedAt=10;h.growth.arrived(c,h,1);
            check(h.valid(c)&&byAge(h,0)==1&&KinPortrait.nameOf(c,0).equals(savedName(YOUNGEST))&&
                KinPortrait.nameOf(c,1).equals(savedName(kid(c,1).given))&&kid(c,1).given>=9,"reversed birth order");
            tabs(c,1,YOUNGER,759,761,765);silent(c,1,4);
            expect(c,1,2,SideWords.HOME_STREETS_2);
            int end=c.stayEnd;boolean frozen=c.paused;
            c.stayEnd=c.time+PER_DAY;c.paused=false;
            for(int child=0;child<2;child++)for(var blocked:privateSheet(c,child).options())
                check(!blocked.available()&&SideWords.CLOSE_HOME.equals(blocked.blocked()),"private study while resting");
            c.stayEnd=end;c.paused=frozen;
            int left=privateSheet(c,0).options()[0].packet(),right=privateSheet(c,1).options()[0].packet();
            reject(c,764,right);reject(c,765,left);
            personal(c,1,a);
            check(!kid(c,0).heard&&FamilyTalk.count(c,764)==4,"sibling lost the question");
            reject(c,764,left);
            sign(c,764,12);
            check(kid(c,0).heard&&kid(c,1).heard,"siblings shared a decision");
        }
    }
    private static void parents(){
        for(int i=0;i<8;i++){
            var c=family(i,12);
            if(i==0||i==5){
                silent(c,0,3);sign(c,758,9);
                var ticket=privateSheet(c,0).options()[0];
                check(!ticket.available()&&ticket.blocked().equals(SideWords.ACTIVE_DAY),"second choice today");
                int rev=c.household.version;
                c.command("council",764,ticket.packet());
                check(!kid(c,0).heard&&rev==c.household.version,"disabled choice");
                pass(c,1);reject(c,764,ticket.packet());
            }
            var s=privateSheet(c,0);
            var h=c.household;
            String words=FamilyWords.get(i,"twelve").replace(FamilyText.CHILD,KinPortrait.nameOf(c,0))
                .replace(FamilyText.CRAFT,CRAFT[kid(c,0).vocation()]);
            check(s.speaker()==24+i&&Arrays.asList(s.lines()).contains(spoken(Household.name(i),words)),
                "wrong adult "+i+" / "+Arrays.toString(s.lines()));
            int old=h.affinity,answer=i%3;
            commit(c,764,s.options()[answer]);
            check(kid(c,0).heard&&kid(c,0).close==(answer<2?1:0)&&h.affinity==old-(answer==2?1:0),
                "wrong parent relationship "+i);
            check(answer==2?c.message.startsWith(Household.name(i)+"："):
                KinPortrait.speaking(c,764,c.message)==KinPortrait.FIRST,"wrong voice "+c.message);
        }
    }
    private static void locations(){
        var c=family(1,12);
        var h=c.household;
        String greeting=read(c,0,0);
        int old=privateSheet(c,0).options()[1].packet();
        at(c,PORT);absent(c,0);reject(c,764,old);
        check(KinPortrait.speaking(c,764,greeting)<0&&KinPortrait.where(c,0,PORT)==ABSENT,"distant speaker");
        at(c,SEAT);
        c.encounter=1;absent(c,0);c.encounter=-1;
        c.domain.siege=PORT;absent(c,0);c.domain.siege=-1;
        h.held=PORT;absent(c,0);h.held=-1;
        ChildResidence.shelter(c,h,SEAT);
        int refuge=kid(c,0).refuge-1;
        check(refuge>=0&&refuge!=SEAT&&ChildResidence.escaped(h,SEAT),"no escape");
        absent(c,0);at(c,refuge);silent(c,0,3);
        expect(c,0,0,SideWords.HELLO_F);
        expect(c,0,1,SideWords.COME_WORK);expect(c,0,2,SideWords.HOME_SHELTER);
        reject(c,764,old);
        ChildResidence.clearRefuge(c,h,0);
        absent(c,0);at(c,SEAT);silent(c,0,4);
        check(c.mission.begin(c,FieldMission.TIMBER,0,SEAT)&&c.mission.active(),"no field operation");
        absent(c,0);check(KinPortrait.where(c,0,SEAT)==ABSENT,"speaker at a field operation");

        // At a separate address the child speaks without quoting the absent
        // parent. Returning to that parent invalidates the child's own sheet.
        c=family(0,13,10);h=c.household;
        at(c,PORT);sign(c,HOUSE,TownHouse.BUY);sign(c,GROWTH,ChildResidence.MOVE);
        check(h.place(c,0)==SEAT&&KinPortrait.where(c,0,PORT)==KinPortrait.Location.HOUSE,
            "parent moved with child");
        absent(c,1);expect(c,0,2,SideWords.NEW_ROOM);
        pass(c,1);expect(c,0,2,SideWords.DAY_SETTLED);silent(c,0,4);
        check(privateSheet(c,0).speaker()==-1,"absent parent speaks");
        old=privateSheet(c,0).options()[2].packet();
        at(c,SEAT);absent(c,0);silent(c,1,3);reject(c,764,old);
        at(c,PORT);pass(c,13);expect(c,0,2,SideWords.HOME_ROOF);
        old=privateSheet(c,0).options()[2].packet();
        sign(c,GROWTH,ChildResidence.BACK);absent(c,0);
        at(c,SEAT);silent(c,0,3);reject(c,764,old);

        c=family(1,16,10);sign(c,HOME_LIFE,1);pass(c,14);at(c,PORT);
        check(KinPortrait.where(c,0,PORT)==FOLLOWING&&KinPortrait.where(c,1,PORT)==FOLLOWING,"travelling family");
        expect(c,0,0,SideWords.WAY_OLD);expect(c,1,0,SideWords.WAY_SOON);
        expect(c,0,1,SideWords.ROAD_WORK);expect(c,0,2,SideWords.HOME_RIDE);expect(c,0,3,SideWords.KNOW_ONROAD);
        at(c,30);c.gold=1000;
        for(int code:new int[]{Naval.BUY,Naval.sail(35,Naval.PASSAGE)}){
            var q=c.naval.offer(c,code);check(q.enabled(),"cannot sail "+q);
            c.command("naval",q.code(),q.stamp());
        }
        for(int i=0;i<800&&c.naval.sailing()&&!c.naval.afloat();i++)c.naval.advance(c);
        check(c.naval.afloat()&&KinPortrait.where(c,0,c.here)==ABSENT,"not offshore");
        absent(c,0);absent(c,1);
    }
    private static void careers(){
        for(int craft=1;craft<=3;craft++){
            var c=family(1,14);
            var k=kid(c,0);
            sign(c,758,8+craft);pass(c,1);
            expect(c,0,1,SideWords.START_PIECE.replace(FamilyText.CRAFT,CRAFT[craft]));
            pass(c,1);expect(c,0,1,STUDY[craft]);expect(c,0,3,SideWords.AIM_FAR);
            sign(c,760,30);expect(c,0,3,SideWords.AIM_NEAR);
            pass(c,1);
            int pending=privateSheet(c,0).options()[2].packet();
            sign(c,760,16);absent(c,0);reject(c,764,pending);
            pass(c,28);check(k.letter==c.day(),"missed letter");absent(c,0);
            pass(c,1);expect(c,0,0,SideWords.HELLO_E);
            expect(c,0,1,BACK[craft]);expect(c,0,3,SideWords.AIM_TRIP);
            pass(c,28);expect(c,0,1,STUDY[craft]);
            pass(c,YEAR-28);expect(c,0,3,SideWords.NEW_VALID);
            pass(c,c.household.births[0]+16*YEAR-c.day());
            int role=craft%3+1;
            sign(c,762,21+role);
            check(k.vocation()==role&&k.craft==craft&&KinPortrait.of(c,0).craft()==role,"craft and job merged");
            expect(c,0,1,SideWords.DO_PREP.replace(FamilyText.ROLE,occupation(role)));
            expect(c,0,3,PLAN[role]);pass(c,56);
            expect(c,0,1,WORK[role]);expect(c,0,2,SideWords.HOME_ALONE);
            at(c,PORT);absent(c,0);sign(c,762,25);
            check(k.at()==PORT&&KinPortrait.where(c,0,PORT)==MARKET,"appointment");
            expect(c,0,2,SideWords.HOME_POST.replace(FamilyText.SITE,Folio.site(c,PORT)));expect(c,0,1,WORK[role]);
            at(c,SEAT);absent(c,0);at(c,PORT);
            c.sites.get(PORT).lord=-1;absent(c,0);c.sites.get(PORT).lord=Dominion.HOLDER;
            pass(c,7);sign(c,762,26);absent(c,0);at(c,SEAT);expect(c,0,2,SideWords.HOME_ALONE);
            pass(c,YEAR-7);sign(c,SEAL,1);
            check(c.household.growth.keeper==0,"not keeper");
            c=save(c);silent(c,0,3);
            expect(c,0,1,SideWords.DO_SEAL);expect(c,0,3,SideWords.PAPER_HOPE);
            pass(c,28);sign(c,SEAL,7);expect(c,0,1,WORK[role]);expect(c,0,3,PLAN[role]);
        }
    }
    public static void main(String[] args)throws ReflectiveOperationException{
        try{
            Class<?> type=Class.forName("com.google.gson.Gson");
            gson=type.getConstructor().newInstance();encode=type.getMethod("toJson",Object.class);
        }catch(ClassNotFoundException absent){/* Rules-only build. */}
        thresholds();parents();siblings();locations();careers();
        check(gson==null||reloads==6,"unverified receipts");
        System.out.println("FAMILY_TALK_OK checks="+checks+" readings="+reads+
            " commitments="+orders+" rejected="+rejections+" receipts="+reloads);
    }
}

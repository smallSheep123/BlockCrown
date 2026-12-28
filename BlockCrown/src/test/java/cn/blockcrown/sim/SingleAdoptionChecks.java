package cn.blockcrown.sim;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.FamilyTableChecks.*;
import static cn.blockcrown.sim.Household.*;
import static cn.blockcrown.sim.FamilyPlanning.*;
import static cn.blockcrown.sim.ServiceSteps.choice;

/** No compulsory spouse, no quest gates and no free worker for the owner
 * of a house. Exercise signed pages with an ordinary company and travel. */
public final class SingleAdoptionChecks {
    private static int count,orders,denials,reads,live;
    private static final int[] OFFERS={2,OLDER,TEEN};
    private static void test(boolean ok,String where){count++;if(!ok)throw new AssertionError(where);}
    private static boolean offered(Campaign c,int id,int a){
        var p=Council.page(c,id);
        return p!=null&&Arrays.stream(p.options()).anyMatch(o->(o.packet()&31)==a);
    }
    private static Campaign read(Campaign c){
        var q=save(c);if(q!=c)reads++;return q;
    }
    private static void days(Campaign c,int time){
        for(int m=0;m<time;m++){
            c.time+=PER_DAY;c.household.day(c);
            test(c.household.valid(c),"day "+c.day()+" "+c.message);
        }
    }
    private static void noChild(Campaign c){
        test(!FamilyPages.discussing(c)&&Council.page(c,CHILDREN)==null&&Council.page(c,GROWTH)==null&&
            Council.entries(c,Council.HOMES).stream().noneMatch(e->e.id()==CHILDREN||e.id()==GROWTH),"forced a family");
    }
    private static List<Integer> state(Campaign c){
        var h=c.household;
        return List.of(h.version,c.gold,h.pair,h.house,h.issue,h.enacted,h.adoptions,h.expect,h.plans.soloAt,
            h.plans.soloAge,h.plans.intention,h.plans.seeking?1:0,h.growth.children[0].given,h.growth.children[1].given);
    }
    private static void deny(Campaign c,int id,Stories.Option o){
        var old=state(c);var book=c.household.history();
        c.command("council",id,o.packet());
        test(old.equals(state(c))&&book.equals(c.household.history()),"replayed "+id+"/"+o.label());denials++;
    }
    private static void sign(Campaign c,int id,int a){
        var o=choice(c,id,a);int old=c.household.version;
        test(o.available()&&!o.label().contains("{"),"cannot sign "+id+"/"+a+" "+o.blocked());
        body(c,id);
        if(id==CHILDREN&&adoption(a)){
            String note=String.join(" ",FamilyPages.review(c,id,o));
            test(note.contains(Integer.toString(c.day()+14))&&!note.contains("{"),"unsigned date");
        }
        c.command("council",id,o.packet());
        test(c.household.version>old&&c.household.valid(c),"invalid action "+id+"/"+a+" "+c.message);orders++;
        deny(c,id,o);
    }
    private static Campaign town(){
        var c=Campaign.create(143748L);
        noChild(c);test(!offered(c,HOUSE,SingleAdoption.ASK),"without a home");
        c.command("visit",1,0);
        for(int n=0;!c.paused&&n<30000;n++){c.tick();live++;}
        test(c.here==1&&c.sites.get(1).town&&c.encounter<0,"cannot arrive "+c.here+" "+c.message);
        test(c.gold>=TownHouse.price(TownHouse.BUY)&&c.career.rank==0&&c.domain.held(c)==0,"not a commoner");
        int gold=c.gold;sign(c,HOUSE,TownHouse.BUY);
        test(c.gold==gold-180&&c.household.pair==-1&&c.household.plans.soloAt==0,"a deed became a marriage");
        noChild(c);
        return c;
    }
    private static String[] names(Campaign c){
        var h=c.household;var out=new String[3];var seen=new HashSet<String>();
        test(!offered(c,CHILDREN,1)&&!offered(c,CHILDREN,QUIET),"unexpected choice from a different conversation");
        for(int i=0;i<OFFERS.length;i++){
            int a=OFFERS[i],age=ageFor(a);
            var o=choice(c,CHILDREN,a);
            String label=FamilyGrowth.savedName(candidate(c,h,h.issue,-1,age));
            test(o.available()&&seen.add(label)&&o.label().contains(label)&&o.label().contains(Integer.toString(age)),"unstable offer "+i);
            out[i]=label;
        }
        return out;
    }
    private static void optional(){
        var c=town();days(c,YEAR*4);
        noChild(c);int gold=c.gold;
        var first=choice(c,HOUSE,SingleAdoption.ASK);
        test(FamilyPages.review(c,HOUSE,first).equals(java.util.List.of(SideWords.NO_SIGN))&&
            SideWords.NO_SIGN.contains("尚未签字")&&!SideWords.NO_SIGN.contains("夫妻"),"inquiry shows a separation");
        at(c,0);deny(c,HOUSE,first);
        test(!choice(c,HOUSE,SingleAdoption.ASK).available(),"remote registration");noChild(c);
        at(c,1);sign(c,HOUSE,SingleAdoption.ASK);
        var offers=names(c);var old=choice(c,CHILDREN,TEEN);
        c=read(c);days(c,3*YEAR);
        test(Arrays.equals(names(c),offers)&&c.household.issue==0&&c.household.plans.soloAt==0,"inquiry created an obligation");
        deny(c,CHILDREN,old);old=choice(c,CHILDREN,TEEN);
        at(c,0);deny(c,CHILDREN,old);
        test(!choice(c,CHILDREN,TEEN).available(),"signed away from home");
        sign(c,CHILDREN,3);c=read(c);noChild(c);
        test(SideWords.NO_SIGN.equals(c.message),"withdrawing an inquiry should not discuss a marriage");
        at(c,1);sign(c,HOUSE,SingleAdoption.ASK);deny(c,CHILDREN,old);
        c.domain.siege=1;test(!choice(c,CHILDREN,TEEN).available(),"siege ignored");
        deny(c,CHILDREN,choice(c,CHILDREN,3));c.domain.siege=-1;sign(c,CHILDREN,3);noChild(c);
        test(gold==c.gold&&!c.household.married()&&c.household.plans.soloAge==0,"decline cost");
    }
    private static void arrive(int ix,int second){
        var c=town();
        sign(c,HOUSE,SingleAdoption.ASK);String[] labels=names(c);
        var offerState=c;
        String[] notes=Arrays.stream(OFFERS).mapToObj(n->FamilyPages.review(offerState,CHILDREN,choice(offerState,CHILDREN,n)).get(2)).toArray(String[]::new);
        test(Arrays.stream(notes).distinct().count()==3&&Arrays.stream(notes).allMatch(q->q.contains("：“")),"missing interviews");
        int a=OFFERS[ix],date=c.day()+14,age=ageFor(a);
        sign(c,CHILDREN,a);c=read(c);
        test(!offered(c,HOUSE,SingleAdoption.ASK)&&!offered(c,CHILDREN,a)&&c.household.issue==0,"duplicate request");
        days(c,13);var h=c.household;test(h.issue==0&&h.plans.soloAt==date,"early arrival");
        c.domain.siege=h.house;days(c,8);c=read(c);h=c.household;
        test(h.issue==0&&body(c,CHILDREN).contains(labels[ix]),"soldier took child into a siege");
        c.domain.siege=-1;at(c,0);days(c,1);
        test(h.issue==1&&h.mother[0]==-1&&FamilyGrowth.years(c,h,0)==age&&h.plans.soloAt==0&&
            h.growth.title(c,h,0).equals(labels[ix])&&h.plans.soloAge==0&&ChildResidence.place(c,h,0)==1,"arrival lost");
        test(body(c,GROWTH).contains(SideWords.ALONE_SELF)&&Council.page(c,GROWTH).speaker()!=23,"fabricated parent");
        test(notes[ix].equals(ChildNotes.prior(c,h,0)),"siege changed the child");
        days(c,7);
        if(age==6){
            test(Council.page(c,CHILDREN).speaker()==-1&&body(c,CHILDREN).contains(labels[ix]),"phantom speaker");
            sign(c,CHILDREN,4);test(h.growth.children[0].care==64,"arrival letter");
        }else test(!offered(c,CHILDREN,4),"retold childhood");
        at(c,1);sign(c,HOUSE,SingleAdoption.ASK);var next=names(c);
        for(int t=0;t<3;t++)test((t!=ix)==labels[t].equals(next[t])&&!labels[ix].equals(next[t]),"the same person changed age");
        var secondNote=FamilyPages.review(c,CHILDREN,choice(c,CHILDREN,OFFERS[second])).get(2);
        sign(c,CHILDREN,OFFERS[second]);days(c,14);c=read(c);h=c.household;
        test(secondNote.equals(ChildNotes.prior(c,h,1))&&notes[ix].equals(ChildNotes.prior(c,h,0)),"lost an intake record");
        test(h.issue==2&&h.mother[1]==-1&&!offered(c,HOUSE,SingleAdoption.ASK)&&h.adoptions==3&&
            h.growth.title(c,h,1).equals(next[second]),"second adoption");
        test(!offered(c,GROWTH,ChildResidence.BACK)&&!offered(c,YOUNGER,ChildResidence.BACK),"return to missing person");
        days(c,11*YEAR);c=read(c);
        for(int n=0;n<2;n++){
            var k=c.household.growth.children[n];
            test(k.craft==0&&!k.heard&&k.trip==0&&k.job==0&&k.trade==0&&k.given>8,"determined a career");
            test(offered(c,762+n,22)&&offered(c,762+n,23)&&offered(c,762+n,24),"no way to earn a living");
            var review=FamilyTalk.ask(c,764+n,3);
            test(review!=null&&review.lines()[0].contains(ChildNotes.plan(c,c.household,n)),"mismatched wishes");
            int chosen=1+(ix+second+n)%3;
            c.gold=175;int before=c.gold;
            sign(c,758+n,chosen+8);
            test(c.gold==before-60&&k.craft==chosen&&k.job==0,"mandatory skill or hidden cost");
            String voice=ChildNotes.reaction(c,c.household,n);
            test(voice.isEmpty()||c.message.contains(voice),"wrong child's reaction");
            test(body(c,758+n).contains(n==0?notes[ix]:secondNote),"forgot interview");
            days(c,1);
        }
    }
    private static void liveWait(){
        var c=town();c.gold=700;c.sites.get(c.here).stock[0]=96;
        c.war.peace(c,0,2,112);c.war.peace(c,1,3,112);
        c.war.peace(c,4,5,112);c.war.peace(c,6,7,112);
        sign(c,HOUSE,SingleAdoption.ASK);sign(c,CHILDREN,TEEN);
        int due=c.household.plans.soloAt,start=c.day(),cash=c.gold;
        int paid=0,served=0;
        for(int stop=0;stop<15&&c.day()<due;stop++){
            int t=c.time;
            var o=choice(c,HOUSE,HomeStay.ACTION);test(o.available(),"home wait "+o.blocked());
            c.command("council",HOUSE,o.packet());test(c.residing(),"no visit");
            for(int n=0;!c.paused&&n<40000;n++){live++;c.tick();}
            test(c.time>t&&!c.residing()&&c.day()<=due,"interrupted visit "+c.day()+" "+c.message);
            var ledger=c.household.account;
            if(ledger!=null&&ledger.begin()==t){
                paid+=ledger.wages()+ledger.paid();served+=ledger.days();
                test(ledger.valid(c),"invalid bill");
            }
        }
        test(c.day()==due&&c.household.issue==1,"missed arrival "+c.message);
        test(served==due-start&&cash-c.gold==paid,"wages or grain "+paid+"/"+(cash-c.gold));
        int last=c.household.account.days();c=read(c);
        test(!c.residing()&&c.household.account.days()==last,"resumed a stay");
    }
    private static void noParent(){
        var c=town();sign(c,HOUSE,SingleAdoption.ASK);sign(c,CHILDREN,OLDER);
        var h=c.household;
        h.plans.soloAge=11;test(!h.valid(c),"unknown age");h.plans.soloAge=10;
        h.plans.soloAt++;test(!h.valid(c),"impossible due date");h.plans.soloAt--;
        h.plans.seeking=true;test(!h.valid(c),"two pending registrations");h.plans.seeking=false;
        days(c,14);h.adoptions=0;test(!h.valid(c),"unknown biological parent");h.adoptions=1;
        var k=h.growth.children[0];k.hereByChoice=false;test(!h.valid(c),"no destination");k.hereByChoice=true;
        test(!offered(c,GROWTH,12),"old trouble");
    }
    private static void stayOrGo(int i){
        var c=wed(i);sign(c,HOUSE,TownHouse.BUY);sign(c,HOME_LIFE,1);
        days(c,1);sign(c,HOME_LIFE,OPEN_TALK);sign(c,CHILDREN,TEEN);
        days(c,14);var h=c.household;
        test(h.travelling(i)&&ChildResidence.present(c,h,0),"not together");
        var old=choice(c,GROWTH,ChildResidence.MOVE);
        sign(c,GROWTH,ChildResidence.MOVE);at(c,0);
        test(ChildResidence.place(c,h,0)==h.house&&h.present(c,i)&&!ChildResidence.present(c,h,0),"forced march");
        days(c,7);deny(c,GROWTH,old);at(c,h.house);sign(c,GROWTH,ChildResidence.BACK);
        c=read(c);h=c.household;at(c,0);
        test(ChildResidence.present(c,h,0)&&ChildResidence.follows(h,0)&&h.growth.children[0].moved>0,"cannot travel again");
    }
    public static void main(String[] args){
        optional();liveWait();noParent();
        for(int i=0;i<3;i++)for(int j=0;j<3;j++)arrive(i,j);
        for(int i=0;i<8;i++)stayOrGo(i);
        System.out.println("SINGLE_ADOPTION_OK checks="+count+" signed="+orders+" rejected="+denials+
            " reads="+reads+" ticks="+live+" combinations=9 partners=8");
    }
}

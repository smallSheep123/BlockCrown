package cn.blockcrown.sim;

import java.util.List;

import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Campaign.PER_HOUR;
import static cn.blockcrown.sim.Dominion.CROWN;
import static cn.blockcrown.sim.Dominion.HOLDER;
import static cn.blockcrown.sim.Dominion.lord;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.FamilyTableChecks.at;
import static cn.blockcrown.sim.FamilyTableChecks.wed;
import static cn.blockcrown.sim.Household.*;

/**
 * An existing marriage, the second engagement and the invading army are fixtures.
 * Actual dated council decisions handle the deed, arrivals, divorce, guardians,
 * travel, work and the siege. Move the player between sites without advancing the
 * rest of the world. Only the household calendar runs, one day at a time.
 */
public final class ChildResidenceChecks {
    private ChildResidenceChecks(){}
    private static final int HOUSE_SITE=1,PORT=4,FOREIGN=16,ORIGINAL=3;
    private static final int HOME=27,BACK=28,SETTLE=27;
    private static final int SCHOOL=758,ROAD=760,WORKSHOP=762;
    private static int checks,orders,rejected,reads,receipts;

    private static void test(boolean ok,String why){
        if(!ok)throw new AssertionError(why);
        checks++;
    }
    private static void days(Campaign c,int amount){
        test(amount>=0,"reversed time");
        for(int i=0;i<amount;i++){
            c.time+=PER_DAY;c.household.day(c);
            test(c.household.valid(c),"invalid household on "+c.day());
        }
    }
    private static void age(Campaign c,int n,int years){
        days(c,c.household.births[n]+years*YEAR-c.day());
    }
    private static Council.Sheet page(Campaign c,int id){
        var sheet=Council.page(c,id);
        test(sheet!=null,"no page "+id+" on "+c.day());
        String body=String.join("\n",sheet.lines());
        test(!body.contains("{")&&!body.contains("}"),"unresolved detail on "+id);
        return sheet;
    }
    private static int place(Campaign c,int n){
        return page(c,FamilyGrowth.page(n)).place();
    }
    private static Stories.Option find(Campaign c,int id,int action){
        Stories.Option found=null;
        for(var option:page(c,id).options())if((option.packet()&31)==action){
            test(found==null&&!option.label().isBlank(),"duplicate or empty "+id+"/"+action);
            found=option;
        }
        return found;
    }
    private static Stories.Option offer(Campaign c,int id,int action){
        var o=find(c,id,action);
        test(o!=null,"missing "+id+"/"+action+" on "+c.day()+" at "+c.here);
        test(o.available(),"blocked "+id+"/"+action+" "+o.blocked());
        return o;
    }
    private static Campaign reload(Campaign c){
        Campaign copy=FamilyTableChecks.save(c);
        if(copy!=c){
            test(copy.household!=c.household,"shared household");
            test(Council.entries(c,Council.KINSHIP).equals(Council.entries(copy,Council.KINSHIP)),"register changed");
            test(Council.entries(c,Council.HOMES).equals(Council.entries(copy,Council.HOMES)),"register changed");
            for(int n=0;n<c.household.issue;n++)
                test(address(c,n).equals(address(copy,n))&&identity(c,n).equals(identity(copy,n)),"lost resident "+n);
            reads++;
        }
        return copy;
    }
    // A move must never recompute the original candidate or take a sibling's slot.
    private record Identity(int parent,int birth,int admitted,int given,String name,int face){}
    private record Address(int site,int root,int refuge,int origin,int moved,int post,boolean domestic){}
    private static Address address(Campaign c,int n){
        var k=c.household.growth.children[n];
        return new Address(place(c,n),k.root,k.refuge,k.escaped,k.moved,k.post,k.hereByChoice);
    }
    private static Identity identity(Campaign c,int n){
        var h=c.household;var k=h.growth.children[n];var look=KinPortrait.of(c,n);
        return new Identity(h.mother[n],h.births[n],k.adoptedAt,k.given,h.growth.title(c,h,n),look==null?-1:look.features());
    }
    private static void reject(Campaign c,int id,Stories.Option o){
        var h=c.household;
        int v=h.version,gold=c.gold,authority=c.war.nations[CROWN].authority;
        Address[] homes=new Address[h.issue];for(int n=0;n<h.issue;n++)homes[n]=address(c,n);
        var records=h.history();
        c.command("council",id,o.packet());
        test(v==h.version&&gold==c.gold&&authority==c.war.nations[CROWN].authority&&records.equals(h.history()),
            "stale decision "+id+"/"+(o.packet()&31));
        for(int n=0;n<h.issue;n++)test(address(c,n).equals(homes[n]),"moved by stale packet");
        rejected++;
    }
    private static void blocked(Campaign c,int id,int action){
        var o=find(c,id,action);
        if(o!=null){
            test(!o.available()&&!o.blocked().isBlank(),"unexpected offer "+id+"/"+action+" day "+c.day());
            reject(c,id,o);
        }
    }
    private static void sign(Campaign c,int id,int action){
        var o=offer(c,id,action);var h=c.household;
        int v=h.version,n=FamilyGrowth.child(id);
        if(n>=0){
            List<String> detail=FamilyPages.review(c,id,o);
            test(detail!=null&&!detail.isEmpty()&&!String.join("",detail).contains("{"),"bad preview "+id+"/"+action);
        }
        Campaign prior=n>=0?reload(c):null;
        c.command("council",id,o.packet());
        test(h.version>v&&h.valid(c),"ignored "+id+"/"+action+" on "+c.day());
        if(n>=0){
            var decision=c.chronicle.pages.get(0);
            test(!c.message.isBlank()&&decision.answerRole==Chronicle.CHOICE&&o.label().equals(decision.answer)&&
                c.message.equals(decision.detail)&&c.message.equals(h.history().get(0).words()),"unrecorded choice "+id+"/"+action);
            if(prior!=c){
                var receipt=FamilyPages.response(prior,c,id,o);
                test(receipt!=null&&c.message.equals(String.join("\n",receipt.lines())),"lost receipt "+id+"/"+action);
                int sibling=FamilyGrowth.page(1-n,FamilyGrowth.topic(id));
                test(FamilyPages.response(prior,c,sibling,o)==null,"sibling claimed receipt");
                receipts++;
            }
        }
        reject(c,id,o);
        orders++;
    }
    private static void adopt(Campaign c,int age){
        var h=c.household;int n=h.issue;
        sign(c,HOME_LIFE,FamilyPlanning.OPEN_TALK);
        int action=age==14?FamilyPlanning.TEEN:age==10?FamilyPlanning.OLDER:2;
        var signed=offer(c,CHILDREN,action);sign(c,CHILDREN,action);
        days(c,13);test(h.issue==n,"premature arrival");
        days(c,1);var child=identity(c,n);
        test(h.issue==n+1&&FamilyGrowth.adopted(h,n)&&child.admitted()==age&&child.parent()==ORIGINAL&&
            signed.label().contains(child.name())&&child.birth()==c.day()-YEAR*age,"wrong adoption");
    }
    private static Campaign household(boolean siblings){
        var c=wed(ORIGINAL);
        sign(c,HOUSE,TownHouse.BUY);
        sign(c,HOME_LIFE,TownHouse.JOIN);
        days(c,1);
        if(siblings){adopt(c,10);days(c,1);}
        adopt(c,14);
        test(c.household.deed&&c.household.house==HOUSE_SITE&&place(c,0)==HOUSE_SITE,"missing address");
        offer(c,GROWTH,HOME); // a stable home is also possible before the parents separate
        return reload(c);
    }
    private static Campaign divide(Campaign c){
        var h=c.household;
        int authority=c.war.nations[CROWN].authority;
        sign(c,CHILDREN,6);
        test(h.familyGuardian()==ORIGINAL&&c.war.nations[CROWN].authority==authority+3,"first guardianship");
        c.honour.withdraw(c);c.honour.withdraw(c);
        test(h.separated>0&&h.married(ORIGINAL),"no separation");
        blocked(c,HOME_LIFE,5);days(c,28);
        at(c,h.place(c,ORIGINAL));sign(c,HOME_LIFE,5);
        c=reload(c);h=c.household;
        test(!h.married()&&h.people[ORIGINAL].state==FORMER&&h.deed&&h.replaceGuardian(c),"divorce lost family");
        at(c,HOUSE_SITE);sign(c,CHILDREN,7);
        days(c,1);
        test(h.guardian==2&&!h.replaceGuardian(c)&&c.war.nations[CROWN].authority==authority+3,"duplicate guardianship");
        test(place(c,0)==h.place(c,ORIGINAL)&&place(c,0)!=HOUSE_SITE,"automatic relocation");
        return reload(c);
    }
    private static Campaign marryAgain(Campaign c){
        var h=c.household;int next=0;
        days(c,Math.max(0,h.reconsider-c.day()));at(c,HOUSE_SITE);
        // As in the wedding fixture, prepare consent, never a finished marriage.
        var partner=h.people[next];h.pair=next;
        partner.met=partner.disputed=partner.lastContact=c.day()-20;
        partner.jobs=2;partner.choice=1;partner.change(16);partner.reply=BLESSING;
        FamilyLife.promise(c,next,HOUSE_SITE);
        if(h.parents<0)sign(c,WEDDING,2);
        days(c,h.due-c.day());sign(c,WEDDING,9);sign(c,WEDDING,12);
        days(c,1);at(c,h.place(c,next));sign(c,HOME_LIFE,TownHouse.JOIN);at(c,HOUSE_SITE);
        test(h.married(next)&&h.present(c,next)&&h.guardian==2,"second household");
        int authority=c.war.nations[CROWN].authority;
        days(c,1);sign(c,CHILDREN,6);
        test(h.familyGuardian()==next&&c.war.nations[CROWN].authority==authority,"second spouse earned the first award");
        days(c,1);sign(c,CHILDREN,7);
        test(h.guardian==2&&c.war.nations[CROWN].authority==authority,"double guardianship after remarriage");
        return reload(c);
    }
    private static void siblings(){
        var c=divide(household(true));var h=c.household;
        var first=identity(c,0);var older=identity(c,1);int there=place(c,0);
        test(FamilyGrowth.byAge(h,0)==1&&!first.name().equals(older.name()),"age order");
        var invitation=offer(c,YOUNGER,HOME);
        reject(c,GROWTH,invitation);
        at(c,PORT);blocked(c,YOUNGER,HOME);reject(c,YOUNGER,invitation);
        at(c,HOUSE_SITE);c.domain.siege=HOUSE_SITE;blocked(c,YOUNGER,HOME);reject(c,YOUNGER,invitation);
        c.domain.siege=-1;
        sign(c,YOUNGER,HOME);
        test(place(c,1)==HOUSE_SITE&&place(c,0)==there,"age order redirected move");
        days(c,6);blocked(c,YOUNGER,BACK);
        days(c,1);sign(c,YOUNGER,BACK);test(place(c,1)==there,"return to parent");
        days(c,6);blocked(c,YOUNGER,HOME);
        days(c,1);sign(c,YOUNGER,HOME);
        c=marryAgain(c);
        test(first.equals(identity(c,0))&&older.equals(identity(c,1))&&place(c,0)==there&&place(c,1)==HOUSE_SITE,
            "marriage reassigned an existing adoptee");
        int affinity=c.household.affinity;
        days(c,1);sign(c,759,10);days(c,1);sign(c,761,15);
        test(c.household.growth.children[1].travelling(c.day())&&place(c,1)<0,"wrong apprentice");
        test(c.household.affinity==affinity,"change charged to new spouse");
        days(c,7);blocked(c,YOUNGER,BACK);
        days(c,21);c=reload(c);
        test(c.household.growth.children[1].letter==c.day()&&place(c,1)<0,"letter returned the child");
        days(c,1);
        test(place(c,1)==HOUSE_SITE&&place(c,0)==there&&older.equals(identity(c,1)),"wrong return home");
    }
    // Action 27 is also the sixth tutor on the school page. An old packet
    // copied to an equally available option must not sign the other contract.
    private static void mixedHouse(){
        Campaign c=divide(household(false));int former=place(c,0);
        var original=identity(c,0);
        sign(c,HOUSE,SingleAdoption.ASK);
        var entry=offer(c,CHILDREN,FamilyPlanning.OLDER);
        sign(c,CHILDREN,FamilyPlanning.OLDER);
        c=reload(c);days(c,13);test(c.household.issue==1,"early single adoption");
        c.domain.siege=HOUSE_SITE;days(c,1);
        test(c.household.issue==1&&SingleAdoption.pending(c.household),"unsafe home received a minor");
        c.domain.siege=-1;days(c,1);c=reload(c);
        var h=c.household;var solo=identity(c,1);
        test(h.issue==2&&solo.parent()==-1&&solo.admitted()==10&&solo.birth()==c.day()-10*YEAR&&
            entry.label().contains(solo.name())&&place(c,1)==HOUSE_SITE&&place(c,0)==former,"wrong single adoption");
        blocked(c,YOUNGER,BACK);
        int teacher=5;var p=Roadfolk.ALL[teacher];
        at(c,p.home());c.cargo[p.good()]=p.amount();
        for(int a:new int[]{Tales.VILLAGE,Tales.PROOF,Tales.PUBLIC,Tales.INVITE}){
            if(a==Tales.PROOF)at(c,p.refuge());
            c.command("talk",teacher,Tales.token(c.tales.links[teacher],a));
        }
        test(c.tales.with(teacher),"instructor not in company");
        at(c,HOUSE_SITE);int money=c.gold;
        var lesson=offer(c,SCHOOL,22+teacher);var movement=offer(c,GROWTH,HOME);
        reject(c,GROWTH,lesson);reject(c,SCHOOL,movement);
        sign(c,SCHOOL,22+teacher);reject(c,GROWTH,movement);
        test(place(c,0)==former&&h.growth.children[0].tutor==teacher+1&&c.gold==money,
            "teacher selection moved a child or took tuition");
        days(c,1);sign(c,GROWTH,HOME);
        test(place(c,0)==HOUSE_SITE&&h.growth.children[0].tutor==teacher+1,"lost teacher on transfer");
        days(c,7);sign(c,GROWTH,BACK);
        c=marryAgain(c);
        test(solo.equals(identity(c,1))&&original.equals(identity(c,0))&&place(c,1)==HOUSE_SITE&&place(c,0)==former,
            "new spouse acquired a child by marriage");
        blocked(c,YOUNGER,BACK);
        days(c,1);at(c,FOREIGN);sign(c,HOUSE,TownHouse.EXCHANGE);c=reload(c);
        test(place(c,1)==FOREIGN&&place(c,0)==former&&identity(c,1).equals(solo)&&identity(c,0).equals(original),
            "changing the deed moved both children");
        age(c,1,12);sign(c,765,14);
        test(c.household.growth.children[1].heard&&c.household.mother[1]<0,"no personal answer");
        days(c,1);sign(c,759,11);
        age(c,1,16);sign(c,763,19);
        at(c,PORT);days(c,27);blocked(c,763,SETTLE);
        days(c,1);sign(c,763,SETTLE);
        c=reload(c);days(c,1);sign(c,763,21);
        at(c,HOUSE_SITE);sign(c,HOUSE,TownHouse.EXCHANGE);c=reload(c);
        test(place(c,1)==PORT&&place(c,0)==former&&identity(c,1).equals(solo)&&
            c.household.growth.children[1].vocation()==3&&c.household.growth.children[1].at()==-1,
            "a later deed changed the adult's profession or independent address");
    }
    private static void independent(){
        Campaign c=divide(household(false));
        var who=identity(c,0);int former=place(c,0),theirSide=c.sites.get(former).faction;
        test(theirSide!=CROWN,"missing border");
        // Distance does not prevent tuition by letter. It does prevent putting
        // a parent who lives elsewhere into the room when the child answers.
        sign(c,SCHOOL,9);days(c,1);
        c.domain.war(CROWN,theirSide,true);
        blocked(c,ROAD,15);sign(c,GROWTH,HOME);days(c,1);
        test(place(c,0)==HOUSE_SITE&&!c.household.present(c,ORIGINAL),"did not move away from war");
        sign(c,ROAD,30);
        boolean speaks=false;
        for(String line:c.household.history().get(0).words().split("\n"))
            speaks|=KinPortrait.speaking(c,ROAD,line)==KinPortrait.FIRST;
        test(speaks,"absent parent suppressed the resident speaker");
        age(c,0,16);
        blocked(c,GROWTH,BACK);
        int gold=c.gold;sign(c,WORKSHOP,18);
        test(c.gold==gold-120,"start-up payment");
        blocked(c,WORKSHOP,SETTLE);
        days(c,1);at(c,PORT);
        var k=c.household.growth.children[0];int started=k.job;
        test(k.working(c.day())&&started==c.day(),"wrong start date");
        c.war.allegiance(PORT,40-c.war.loyalty(PORT));
        sign(c,WORKSHOP,25);
        days(c,6);
        test(place(c,0)==PORT&&c.war.loyalty(PORT)==41,"no work at assigned post");
        blocked(c,GROWTH,HOME);blocked(c,GROWTH,BACK);blocked(c,WORKSHOP,26);
        days(c,1);sign(c,WORKSHOP,26);
        days(c,7);
        at(c,FOREIGN);
        int side=c.sites.get(FOREIGN).faction;
        test(c.sites.get(FOREIGN).lord!=HOLDER&&side!=CROWN&&accessible(c,FOREIGN),"not an independent town");
        var old=offer(c,WORKSHOP,SETTLE);
        at(c,PORT);reject(c,WORKSHOP,old);
        at(c,FOREIGN);
        c.domain.war(CROWN,side,true);
        blocked(c,WORKSHOP,SETTLE);reject(c,WORKSHOP,old);
        c.domain.war(CROWN,side,false);
        sign(c,WORKSHOP,SETTLE);c=reload(c);
        k=c.household.growth.children[0];
        test(k.at()<0&&k.job==started&&k.vocation()==1&&who.equals(identity(c,0))&&
            place(c,0)==FOREIGN&&page(c,WORKSHOP).place()==FOREIGN,"independent work granted a fief or retrained the child");
        int port=c.war.loyalty(PORT);
        at(c,PORT);days(c,6);blocked(c,WORKSHOP,SETTLE);
        days(c,1);offer(c,WORKSHOP,SETTLE);
        test(c.war.loyalty(PORT)==port,"former post still benefited");
        at(c,HOUSE_SITE);blocked(c,WORKSHOP,21);
        at(c,FOREIGN);sign(c,WORKSHOP,21);
        test(c.household.growth.children[0].visit==c.day(),"could not visit at new address");
        c.domain.war(CROWN,theirSide,false);at(c,HOUSE_SITE);
        days(c,started+YEAR-1-c.day());blocked(c,SEAL,1);
        days(c,1);sign(c,SEAL,1);c=reload(c);
        test(c.household.growth.keeper==0&&who.equals(identity(c,0)),"lost appointee");
        days(c,7);at(c,PORT);blocked(c,WORKSHOP,SETTLE);
        at(c,HOUSE_SITE);sign(c,SEAL,7);
        days(c,1);at(c,PORT);offer(c,WORKSHOP,SETTLE);
    }
    private static Campaign estate(){
        var c=household(false);
        days(c,1);sign(c,HOME_LIFE,2);
        days(c,1);sign(c,SCHOOL,9);
        days(c,1);
        return c;
    }
    // Same siege entry and conquest path as FamilyTableChecks, now with an
    // actual adoptee rather than a fabricated age and a single residence.
    private static void invest(Campaign c){
        at(c,HOUSE_SITE);
        var p=lord(c,4);
        p.count=25;p.camp=HOUSE_SITE;p.readyAt=c.time+38*PER_HOUR;
        p.x=c.x;p.y=c.y;c.war.startWar(c,CROWN,p.faction);
        c.household.table.newCamp(c,c.household,HOUSE_SITE);
        c.household.observe(c);
        test(c.domain.besieger(c,HOUSE_SITE)==c.parties.indexOf(p),"missing besieger");
    }
    private static void capture(Campaign c){
        sign(c,SHELTER,2);
        c.domain.conquer(c,HOUSE_SITE,lord(c,4).faction,4,5);
        c.household.observe(c);
        test(c.household.held==HOUSE_SITE,"parent was not captured");
    }
    private static void siege(boolean away){
        Campaign c=estate();var who=identity(c,0);
        if(away){sign(c,ROAD,15);days(c,1);}
        invest(c);
        int to=FamilyTable.escape(c,HOUSE_SITE);
        test(to>=0&&to!=HOUSE_SITE,"no safe exit in fixture");
        String text=String.join("\n",page(c,SHELTER).lines());
        test(text.contains(FamilyWords.get(8,"kidsout"))!=away,"evacuation did not match who was home");
        test(place(c,0)==(away?-1:to),"wrong place during siege");
        capture(c);c=reload(c);at(c,PORT);
        test(place(c,0)==(away?-1:to)&&who.equals(identity(c,0)),"child captured along with parent");
        if(away)test(c.household.growth.children[0].travelling(c.day()),"ended study trip early");
    }
    private static void relief(){
        Campaign c=estate();var who=identity(c,0);
        invest(c);int to=FamilyTable.escape(c,HOUSE_SITE);
        test(to>=0&&place(c,0)==to&&ChildResidence.escaped(c.household,HOUSE_SITE),"no evacuation");
        sign(c,SHELTER,2);c=reload(c);
        days(c,1);test(place(c,0)==to,"child returned before the siege ended");
        lord(c,4).camp=-1;c.household.observe(c);
        days(c,1);c=reload(c);
        test(!ChildResidence.escaped(c.household,HOUSE_SITE)&&place(c,0)==HOUSE_SITE&&who.equals(identity(c,0)),
            "refuge persisted after relief");
    }
    private static void noExit(){
        Campaign c=estate();var who=identity(c,0);
        // The crown controls no other safe land. There must be no imaginary
        // destination in the letter, the family register or the child's page.
        for(var site:c.sites)if(site!=c.sites.get(HOUSE_SITE)&&(site.lord==HOLDER||site.faction==CROWN)){
            site.faction=0;site.lord=0;
        }
        invest(c);blocked(c,SHELTER,1);
        test(FamilyTable.escape(c,HOUSE_SITE)<0&&place(c,0)==HOUSE_SITE&&
            !String.join("\n",page(c,SHELTER).lines()).contains(FamilyWords.get(8,"kidsout")),"false escape");
        capture(c);c=reload(c);at(c,PORT);
        test(ChildResidence.held(c.household,0)&&place(c,0)==HOUSE_SITE,"unescorted child teleported away");
        blocked(c,ROAD,15);
        sign(c,HOUSE,TownHouse.EXCHANGE);days(c,1);
        sign(c,GROWTH,HOME);c=reload(c);
        test(c.household.held==HOUSE_SITE&&place(c,0)==PORT&&ChildResidence.present(c,c.household,0)&&
            who.equals(identity(c,0)),"personal move freed a parent or lost the child");
        days(c,7);blocked(c,GROWTH,BACK);
        sign(c,ROAD,30);
    }
    private static void adultDuringCapture(){
        Campaign c=estate();
        age(c,0,16);sign(c,WORKSHOP,18);days(c,1);
        at(c,PORT);sign(c,WORKSHOP,25);days(c,8);
        var who=identity(c,0);
        invest(c);capture(c);c=reload(c);at(c,PORT);
        test(place(c,0)==PORT&&FamilyGrowth.operating(c,PORT),"towns confused after conquest");
        sign(c,WORKSHOP,21);days(c,1);
        test(c.household.held==HOUSE_SITE,"released parent by visiting child");
        sign(c,WORKSHOP,26);c=reload(c);
        test(c.household.held==HOUSE_SITE&&c.household.growth.children[0].at()<0&&
            who.equals(identity(c,0)),"independent appointment tied to ransom");
        sign(c,HOME_LIFE,10);
        test(c.household.held<0&&c.household.growth.children[0].at()<0,"ransom restored a cancelled job");
    }
    public static void main(String[] args){
        siblings();mixedHouse();independent();siege(false);siege(true);relief();noExit();adultDuringCapture();
        System.out.println("CHILD_RESIDENCE_OK checks="+checks+" orders="+orders+
            " replay="+rejected+" reads="+reads+" receipts="+receipts);
    }
}

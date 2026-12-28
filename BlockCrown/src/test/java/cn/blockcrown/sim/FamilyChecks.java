package cn.blockcrown.sim;

import java.util.Arrays;
import java.lang.reflect.Method;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Household.*;
import static cn.blockcrown.sim.Courtship.*;
import static cn.blockcrown.sim.ServiceSteps.choice;

/** Replay the server-issued actions. Move the clock and parties independently
 * of world AI so a siege on the far end cannot make a script nondeterministic. */
public final class FamilyChecks {
    private static int tests,saves,orders,events;
    private static Object gson;
    private static Method encode,decode;
    private static void ok(boolean value,String key){
        tests++;
        if(!value)throw new AssertionError(key);
    }
    private static Campaign fresh(){
        Campaign c=Campaign.create(143748L);
        c.renown=60;c.gold=3000;Arrays.fill(c.cargo,6);
        for(int k=0;k<16;k++)c.audience.bonds[k].trust=16;
        return c;
    }
    private static String state(Campaign c){
        try{return gson==null?"":(String)encode.invoke(gson,c);}
        catch(Exception e){throw new AssertionError(e);}
    }
    static Campaign save(Campaign c){
        ok(c.household.valid(c)&&c.honour.valid(c),"before save "+c.message);
        if(gson==null)return c;
        try{
            String text=state(c);
            Campaign copy=(Campaign)decode.invoke(gson,text,Campaign.class);
            ok(state(copy).equals(text)&&copy.household.valid(copy)&&copy.honour.valid(copy),"save "+c.message);
            saves++;return copy;
        }catch(Exception e){throw new AssertionError(e);}
    }
    static void visit(Campaign c,int where){
        ok(site(where),"site "+where);
        c.halt();c.here=where;var s=c.sites.get(where);c.x=s.x;c.y=s.y;
    }
    static void see(Campaign c,int i){
        visit(c,c.household.place(c,i));ok(c.household.present(c,i),"absent "+i);
    }
    private static void hour(Campaign c){
        c.time+=PER_HOUR;
        c.household.hour(c);
        if(c.hour()==0){c.honour.day(c);c.household.day(c);}
    }
    static void days(Campaign c,int count){
        int end=c.day()+count;
        while(c.day()<end)hour(c);
        ok(c.household.valid(c)&&c.honour.valid(c),"day "+c.day()+" "+c.message);
    }
    static void pick(Campaign c,int page,int act){
        var x=choice(c,page,act);
        ok(x.available(),page+"/"+act+" "+x.blocked()+" d"+c.day()+" "+c.message);
        int v=c.household.version;
        c.command("council",page,x.packet());
        ok(c.household.version>v,"not applied "+page+"/"+act);
        int gold=c.gold,fame=c.renown,count=c.household.history().size(),ver=c.household.version;
        c.command("council",page,x.packet());
        ok(c.gold==gold&&c.renown==fame&&c.household.version==ver&&c.household.history().size()==count,
            "double execution "+page+"/"+act);
        ok(c.household.valid(c)&&c.honour.valid(c),"bad ledgers "+page+"/"+act+" "+c.message);
        orders++;
    }
    static void speak(Campaign c,int i,int act){pick(c,710+i,act);}
    private static void errand(Campaign c,int i,int act){
        var a=c.household.people[i];int page=710+i;
        int[] pass=c.compact.decrees.pass.clone();
        var before=Council.page(c,page);
        ok(before!=null&&Arrays.equals(pass,c.compact.decrees.pass),"preview changed diplomacy");
        speak(c,i,act);
        FamilyJob j=a.job;ok(j!=null,"no job");
        if(j.test()){
            if(j.kind==FamilyJob.FIRST){
                Party gate=new Party();gate.kind=GATE;
                c.household.battle(c,true,gate);
                ok(!j.finish(),"fort credited as field");
            }
            c.household.battle(c,false,new Party());ok(!j.finish(),"loss credited");
            c.household.battle(c,true,new Party());ok(j.achieved,"victory");
        }
        for(int guard=0;!j.finish()&&guard<8;guard++){
            visit(c,j.target);
            if(j.needsGoods()){
                int good=j.good,qty=j.amount;c.cargo[good]=qty-1;
                ok(!choice(c,page,PROCEED).available(),"missing materials");
                c.cargo[good]=qty;speak(c,i,PROCEED);ok(c.cargo[good]==0,"material deduction");
            }else if(j.duration(i)>0){
                int duration=j.waitLength(c,i),begin=c.time;
                speak(c,i,RESUME);
                ok(c.waitUntil==begin+duration*PER_HOUR,"promised wait");
                for(int n=0;n<duration;n++)hour(c);
                c.halt();
            }else speak(c,i,PROCEED);
        }
        ok(j.achieved,"itinerary "+j.title(i));
        days(c,1);see(c,i);speak(c,i,PROCEED);
        ok(a.job==null,"job still on file");
    }
    private static Campaign fork(int i){
        Campaign c=fresh();see(c,i);var a=c.household.people[i];
        c.renown=0;ok(!choice(c,710+i,INTRO).available(),"low renown");
        c.renown=60;speak(c,i,INTRO);speak(c,i,CHAT);speak(c,i,LETTER);
        ok(!choice(c,710+i,CHAT).available()&&!choice(c,710+i,LETTER).available(),"spam");
        days(c,3);speak(c,i,CHAT);ok(a.affinity==3,"early bond");
        errand(c,i,ACCEPT);days(c,3);errand(c,i,ACCEPT);
        ok(a.jobs==2&&a.affinity==9,"both errands "+i);
        String mark=Household.name(i)+"：“";
        var result=Council.page(c,710+i);
        ok(Arrays.stream(result.lines()).filter(s->s.startsWith(mark)).count()==1&&
            Arrays.stream(result.lines()).anyMatch(s->s.contains(FamilyWords.get(i,a.line))),"reply buried beneath next dispute "+i);
        days(c,1);
        var question=Council.page(c,710+i);
        String words=FamilyWords.at(c,i,"fork");
        ok(Arrays.stream(question.lines()).filter(s->s.startsWith(mark)).count()==1&&
            Arrays.asList(question.lines()).contains(mark+words+"”")&&Household.serious(i,words),"no dispute or extra greeting "+i);
        ok(!Household.serious(i,FamilyWords.get(i,"vow"))&&!Household.serious(i,""),"lost ordinary ceremony "+i);
        return c;
    }
    static Campaign choose(int i){
        Campaign c=fork(i);speak(c,i,ASK_A);days(c,1);var a=c.household.people[i];
        ok(a.choice==1&&a.affinity==13,"fork reward");
        return c;
    }
    static Campaign promise(int i){
        Campaign c=choose(i);speak(c,i,DECLARE);
        ok(c.household.people[i].state==CONSENT,"consent");
        days(c,1);speak(c,i,VISIT);
        ok(c.household.people[i].reply==BLESSING,"blessing "+i);
        days(c,1);speak(c,i,ENGAGE);
        ok(c.household.betrothed()&&c.household.weddingDay()==c.day()+14,"betrothal");
        return c;
    }
    private static Campaign wed(int i,int type){
        Campaign c=save(promise(i));Household h=c.household;
        pick(c,720,2);pick(c,720,9+type);
        ok(!choice(c,720,12).available(),"wedding too early");
        days(c,14);see(c,i);
        ok(h.outfit(c,i)==1,"ceremony outfit");
        int cash=c.gold,price=h.waiting;c.gold=price-1;
        ok(!choice(c,720,12).available(),"dowry on credit");
        c.gold=cash;pick(c,720,12);
        ok(c.gold==cash+240-price&&h.married(i)&&h.outfit(c,i)==1&&h.present(c,i),"wedding account");
        ok(Council.page(c,720)==null,"wedding may be repeated");
        ok(h.history().size()<=24,"history size");
        days(c,1);ok(h.outfit(c,i)==0,"ceremony did not end");
        return save(c);
    }
    private static void lettersAndVenues(){
        for(int i=0;i<COUNT;i++){
            Campaign c=fresh();see(c,i);speak(c,i,INTRO);speak(c,i,CHAT);
            days(c,3);speak(c,i,CHAT);speak(c,i,LETTER);c=save(c);
            Sheet page=Council.page(c,710+i);
            String name=Household.name(i);
            ok(page.speaker()==24+i&&choice(c,710+i,ACCEPT).available(),"lost speaker after letter "+i);
            ok(Arrays.stream(page.lines()).anyMatch(row->row.startsWith(name+"的信：“"))&&
                Arrays.stream(page.lines()).anyMatch(row->row.startsWith(name+"：“")),"two sources "+i);
            visit(c,0);page=Council.page(c,710+i);
            ok(page.speaker()==-1&&Arrays.stream(page.lines()).noneMatch(row->row.startsWith(name+"：“")),
                "remote speech "+i);
            see(c,i);speak(c,i,ACCEPT);
            ok(c.household.people[i].job!=null&&c.household.people[i].letters==1,"new job forgot letter "+i);
        }
        Campaign c=promise(0);
        int old=c.sites.get(0).lord,place=c.household.venue(),paid=c.gold;
        c.career.realm=0;c.career.rank=6;
        c.sites.get(0).lord=HOLDER;visit(c,0);c=save(c);
        var option=choice(c,720,6);
        ok(option.available()&&Arrays.stream(Council.page(c,720).options())
            .filter(o->o.label().equals(option.label())).count()==1,"duplicate wedding venue");
        c.sites.get(12).lord=HOLDER;c.sites.get(0).lord=old;
        ok(choice(c,720,6).available()&&!choice(c,720,6).label().equals(option.label()),"second estate");
        c.command("council",720,option.packet());
        ok(c.household.venue()==place&&c.gold==paid,"stale venue was redirected");
        pick(c,720,7);c=save(c);
        ok(c.household.venue()==0&&c.gold==paid,"home village still available");
        pick(c,720,6);
        ok(c.household.venue()==12&&c.gold==paid,"distinct estate still available");
    }
    private static void friendship(){
        for(int i=0;i<COUNT;i++){
            Campaign c=choose(i);speak(c,i,FRIENDSHIP);var h=c.household;
            days(c,28);speak(c,i,CHAT);
            ok(h.friend(i)&&h.fondness(i)>=14&&FamilyLife.available(c,i),"friendship "+i);
            ok(Arrays.stream(Council.page(c,710+i).options()).noneMatch(x->(x.packet()&31)==DECLARE),"renewed pursuit");
            if(i==6){
                ok(Council.page(c,756).options().length==0,"canal during war");
                c.domain.war(6,7,false);
            }
            int before=c.gold;pick(c,750+i,1);
            ok(h.people[i].wish==1&&h.people[i].until==c.day()+7&&c.gold==before-120,"funding "+i);
            days(c,6);ok(h.people[i].wish==1,"project finished early "+i);
            days(c,1);
            ok(h.people[i].wish==2&&c.gold==before-120&&Council.page(c,750+i).options().length==0,"wish "+i);
            save(c);
        }
        Campaign c=choose(3);
        c.honour.mark(c,Honour.VALOUR,-12,"test");c.household.people[3].change(2);
        speak(c,3,DECLARE);ok(!c.household.friend(3)&&c.household.partner()<0,"first no");
        days(c,28);speak(c,3,DECLARE);ok(c.household.friend(3)&&c.household.partner()<0,"second no");
        c=fork(2);speak(c,2,ASK_C);
        days(c,1);errand(c,2,REPAIR_JOB);
        ok(c.household.people[2].fixed&&c.household.fondness(2)==8,"repaired harm");
        c=choose(0);var other=c.household.people[1];
        other.met=other.lastContact=c.day();other.choice=1;other.jobs=2;other.change(16);
        Campaign honest=save(c);
        if(honest!=c){
            speak(honest,0,TELL);
            ok(honest.household.friend(1)&&!honest.household.friend(0),"platonic truth");
        }
        speak(c,0,LIE);ok(other.affinity==12&&other.retry==c.day()+28&&c.honour.value(c,0)==-2,"concealment");
    }
    private static void practiceWedding(){
        for(int i=0;i<COUNT;i++){
            Campaign c=choose(i);speak(c,i,DECLARE);days(c,1);
            int who=parent(i);c.audience.bonds[who].trust=0;
            while(FamilyLife.familyScore(c,i)<25)c.audience.bonds[who].trust++;
            speak(c,i,VISIT);ok(c.household.people[i].reply==TERMS,"terms");days(c,1);
            var old=choice(c,710+i,PAY);
            int home=c.here==1?16:1;
            visit(c,home);pick(c,FamilyPages.HOUSE,TownHouse.BUY);see(c,i);
            c.gold=60;var proof=choice(c,710+i,PAY);
            ok(proof.label().equals(SideWords.PROOF_LABEL)&&proof.available(),"house not recognised");
            c.command("council",710+i,old.packet());ok(c.household.people[i].reply==TERMS,"old commitment replay");
            c.war.burn(c,home,2);c.gold=300;
            c.command("council",710+i,proof.packet());
            ok(c.household.people[i].reply==TERMS&&c.gold==300,"proof converted to a cash payment");
            c.gold=60;days(c,2);see(c,i);speak(c,i,PAY);
            ok(c.gold==60&&c.household.deed&&c.household.people[i].reply==CONDITION,"deed cost");
            days(c,1);speak(c,i,ENGAGE);
            int due=c.household.due,prior=c.household.wedding;
            var order=choice(c,720,FamilyPages.VENUE_HOME);
            ok(order.label().contains(c.sites.get(home).name)&&order.available()&&prior!=home,"no voluntary change of venue");
            c.war.burn(c,home,2);
            c.command("council",720,order.packet());ok(c.household.wedding==prior,"besieged venue");
            days(c,2);pick(c,720,FamilyPages.VENUE_HOME);pick(c,720,2);pick(c,720,9);
            c=save(c);ok(c.household.wedding==home&&c.household.due==due,"venue day changed");
            days(c,12);visit(c,home);pick(c,720,12);
            ok(c.gold==0&&c.household.deed&&c.household.married(i)&&!c.household.plans.domestic,"unrequested cohabitation");
            save(c);
        }
        Campaign c=choose(0);speak(c,0,DECLARE);days(c,1);c.audience.bonds[0].trust=-5;
        speak(c,0,VISIT);days(c,1);speak(c,0,SECRET);days(c,1);c.gold=60;
        ok(!choice(c,710,ENGAGE).available(),"no residence or funds");
        visit(c,16);c.gold=240;pick(c,FamilyPages.HOUSE,TownHouse.BUY);see(c,0);
        speak(c,0,ENGAGE);ok(c.household.betrothed()&&c.gold==60,"home did not count for private vows");
    }
    private static void conditions(){
        for(int n=0;n<COUNT;n++){
            Campaign c=choose(n);speak(c,n,DECLARE);days(c,1);
            int who=parent(n);c.audience.bonds[who].trust=0;
            while(FamilyLife.familyScore(c,n)<25)c.audience.bonds[who].trust++;
            speak(c,n,VISIT);ok(c.household.people[n].reply==TERMS,"conditional response");
            days(c,1);errand(c,n,PARENT_JOB);
            ok(c.household.people[n].reply==CONDITION,"errand did not count");
            days(c,1);speak(c,n,ENGAGE);
            pick(c,720,1);pick(c,720,9);
            days(c,14);int price=c.gold;pick(c,720,12);
            ok(c.gold==price-60,"unearned dowry");
            save(c);
        }
        Campaign c=choose(0);speak(c,0,DECLARE);days(c,1);c.audience.bonds[0].trust=-5;
        speak(c,0,VISIT);ok(c.household.people[0].reply==OPPOSED,"opposition");
        days(c,1);speak(c,0,SECRET);days(c,1);speak(c,0,ENGAGE);
        ok(Arrays.stream(Council.page(c,720).options()).noneMatch(x->(x.packet()&31)==11),"private feast");
        c=choose(0);speak(c,0,DECLARE);days(c,1);c.compact.detain(c,0,4,60);
        speak(c,0,VISIT);ok(c.household.people[0].reply==NO_REPLY,"missing parent");
        ok(!choice(c,710,SECRET).available(),"no answer early");days(c,28);speak(c,0,SECRET);
        days(c,1);speak(c,0,ENGAGE);ok(c.household.betrothed(),"no answer resolution");
    }
    private static void host(){
        for(int i:new int[]{1,3})for(int mode:new int[]{Compact.HOUSE,Compact.RETIRED}){
            Campaign c=choose(i);speak(c,i,DECLARE);days(c,1);
            int who=parent(i);
            c.compact.absentUntil(c,who,mode,-1);
            int place=FamilyLife.parentSite(c,i);ok(site(place),"no parent address");
            visit(c,(place+8)%48);
            ok(!choice(c,710+i,VISIT).available(),"letter to confined parent");
            visit(c,place);speak(c,i,VISIT);
            ok(c.household.people[i].reply==BLESSING,"face visit");
            see(c,i);days(c,1);speak(c,i,ENGAGE);
            ok((FamilyLife.guests(c,c.household)&1<<who)==0,"ineligible guest");
            save(c);
        }
        Campaign c=choose(0);speak(c,0,DECLARE);days(c,1);
        c.compact.detain(c,0,4,12);speak(c,0,VISIT);
        days(c,28);ok(Arrays.stream(Council.page(c,710).options()).noneMatch(x->(x.packet()&31)==SECRET),"parent returned");
        speak(c,0,VISIT);ok(c.household.people[0].reply==BLESSING,"returning parent reply");
    }
    private static void interruptions(){
        Campaign c=promise(0);Household h=c.household;
        pick(c,720,1);pick(c,720,11);days(c,11);
        ok(h.guestMask!=0&&h.travelFlags!=0,"no guests");
        int side=Integer.numberOfTrailingZeros(h.travelFlags);
        ok(c.compact.decrees.passage(c,side),"no invitation");
        ok(!choice(c,720,9).available(),"cancelled dispatched guests");int funds=c.gold;c.gold=719;
        pick(c,720,9);ok(!c.compact.decrees.passage(c,side)&&h.guestMask==0,"retained invitation");
        c.gold=funds;
        pick(c,720,11);
        var town=c.sites.get(h.wedding);int realm=town.faction;town.faction=(realm+1)%8;
        days(c,11);
        ok(h.ceremonyShifted&&h.missed==0&&!c.compact.decrees.passage(c,side),"siege immunity");
        town.faction=realm;days(c,1);
        ok(!h.ceremonyShifted&&h.due>=c.day()+3,"moved date");
        days(c,h.due+8-c.day());ok(h.missed==1&&h.betrothed()&&h.guestMask==0,"first absence");
        days(c,h.due+8-c.day());ok(h.partner()==-1&&c.honour.value(c,0)==-5&&h.people[0].closed(),"second absence");
        c=promise(3);c.honour.withdraw(c);ok(c.household.betrothed(),"one withdrawal");
        c.honour.withdraw(c);ok(!c.household.betrothed()&&c.household.people[3].closed(),"warning ignored");
        c=wed(3,0);h=c.household;c.honour.withdraw(c);c.honour.withdraw(c);
        ok(h.married(3)&&h.separated>0&&!h.travelling(3),"separation");
        ok(!choice(c,732,5).available(),"immediate divorce");
        days(c,28);see(c,3);pick(c,732,5);
        ok(h.partner()<0&&h.people[3].state==FORMER&&h.reconsider==c.day()+YEAR,"marriage cooldown");
        save(c);
    }
    private static void openTalk(Campaign c){
        var h=c.household;
        int today=c.day(),enacted=h.enacted,children=h.issue;
        if(children==0)ok(Council.page(c,733)==null,"no automatic first invitation");
        pick(c,732,FamilyPlanning.OPEN_TALK);
        ok(Council.page(c,733)!=null&&h.plans.discussing()&&h.expect==0&&
            h.issue==children&&h.arrival==0&&h.enacted==enacted&&c.day()==today,"invitation is not a commitment");
    }

    /** The first day after a wedding is an invitation to choose, not a
     * deadline. A delay or a refusal never signs a proposal on a later day. */
    private static void planning(){
        Campaign c=wed(0,0);var h=c.household;
        int start=c.time,enacted=h.enacted,affinity=h.affinity;
        ok(c.day()==h.marriage+1&&h.plans.residencePending&&h.land<0&&h.plan==WORK&&
            Council.page(c,733)==null,"no default residence or children");
        for(int act:new int[]{1,3,FamilyPlanning.OPEN_TALK,FamilyPlanning.KEEP_QUIET})
            ok(choice(c,732,act).available(),"first day choice "+act);
        pick(c,732,FamilyPlanning.KEEP_QUIET);
        ok(h.plans.quiet()&&Council.page(c,733)==null,"quiet household");
        openTalk(c);
        ok(choice(c,733,1).available(),"birth locked behind an elapsed-marriage threshold");
        int stale=choice(c,733,1).packet();
        pick(c,733,3);
        ok(!h.plans.quiet()&&!h.plans.discussing()&&Council.page(c,733)==null,"pause not a refusal");
        openTalk(c);
        c.command("council",733,stale);
        ok(h.plans.discussing()&&h.expect==0&&h.arrival==0,"old invitation accepted");
        pick(c,733,FamilyPlanning.QUIET);
        ok(h.plans.quiet()&&h.plans.residencePending&&c.time==start&&h.enacted==enacted&&
            h.affinity==affinity&&h.childTalk==0&&h.expect==0&&h.arrival==0,"refusal cost a day or a relationship");
        c=save(c);h=c.household;
        days(c,84);see(c,0);
        ok(h.plans.quiet()&&h.children()==0&&h.expect==0&&Council.page(c,733)==null,
            "automatic offer or arrival");
        openTalk(c);h.affinity=11;
        for(int act:new int[]{1,2,16,17}){
            var o=choice(c,733,act);int version=h.version;
            ok(!o.available()&&!o.blocked().isBlank(),"affinity gate "+act);
            c.command("council",733,o.packet());ok(h.version==version&&h.expect==0,"forged proposal "+act);
        }
        ok(choice(c,733,3).available()&&choice(c,733,18).available(),"cannot decline while below threshold");
        h.affinity=12;pick(c,733,1);
        ok(h.expect==1&&h.arrival==c.day()+84&&h.enacted==c.day()&&!h.plans.discussing(),"birth date");
        pick(c,732,1);c.here=-1;
        days(c,55);ok(h.travelling(0)&&!h.plans.resting(),"prenatal shelter too early");
        days(c,1);c=save(c);h=c.household;
        ok(h.plans.resting()&&h.place(c,0)==h.plans.shelter&&safe(c,h.plans.shelter)&&h.plan==FOLLOW&&!h.travelling(0),
            "temporary shelter, not a career change");
        days(c,27);ok(h.issue==0&&h.plans.resting(),"early baby or late shelter");
        days(c,1);
        ok(h.issue==1&&h.births[0]==c.day()&&h.adoptions==0&&h.travelling(0)&&!h.plans.resting()&&
            !h.plans.discussing()&&h.plans.adoptedAt==0,"return after birth");
        save(c);

        c=wed(0,0);h=c.household;
        c.time=(45-age(0))*YEAR*PER_DAY-PER_DAY+60;
        see(c,0);openTalk(c);
        ok(age(c,0)==44&&choice(c,733,1).available(),"age boundary before birthday");
        stale=choice(c,733,1).packet();
        days(c,1);see(c,0);c.command("council",733,stale);
        ok(age(c,0)==45&&h.expect==0&&Arrays.stream(Council.page(c,733).options()).noneMatch(o->(o.packet()&31)==1),
            "old birth confirmation crossed a birthday");
        for(int act:new int[]{2,16,17,3,18})ok(choice(c,733,act).available(),"other choices lost on birthday "+act);
        visit(c,0);
        ok(!h.present(c,0)&&!choice(c,733,2).available()&&!choice(c,733,18).available(),"agreement by proxy");
        see(c,0);pick(c,733,FamilyPlanning.TEEN);
        days(c,14);save(c);ok(h.issue==1&&h.growth.children[0].adoptedAt==14,"adoption independent of birth");
    }

    private static void adoptees(){
        int[] options={2,FamilyPlanning.OLDER,FamilyPlanning.TEEN},years={6,10,14};
        for(int trial=0;trial<3;trial++){
            Campaign c=wed(0,0);var h=c.household;
            for(int n=0;n<2;n++){
                see(c,0);openTalk(c);
                int chosen=(trial+n)%3,age=years[chosen],code=options[chosen],when=c.day()+14;
                int[] names=new int[3];
                for(int j=0;j<3;j++){
                    int id=FamilyPlanning.candidate(c,h,n,0,years[j]);names[j]=id;
                    var o=choice(c,733,options[j]);String person=FamilyGrowth.savedName(id);
                    String review=String.join("",FamilyPages.review(c,733,o));
                    ok(o.available()&&o.label().contains(person)&&o.label().contains(Integer.toString(years[j]))&&
                        review.contains(person)&&review.contains(Integer.toString(when))&&
                        (n==0||id!=h.growth.children[0].given),"candidate or terms "+code);
                }
                ok(Arrays.stream(names).distinct().count()==3,"same name at three ages");
                int rival=choice(c,733,options[(chosen+1)%3]).packet();
                pick(c,733,code);
                c.command("council",733,rival);c=save(c);h=c.household;
                ok(h.expect==2&&h.arrival==when&&h.plans.adoptedAt==age&&h.issue==n&&
                    String.join("",Council.page(c,733).lines()).contains(FamilyGrowth.savedName(names[chosen])),"reservation");
                days(c,13);ok(h.issue==n,"adoption arrived early");
                if(trial==1&&n==0){
                    h.held=c.here;h.bail=c.day()+3;days(c,2);c=save(c);h=c.household;
                    ok(h.expect==2&&h.issue==0&&h.arrival<c.day()&&h.plans.adoptedAt==age,"unsafe arrival");
                }
                days(c,1);c=save(c);h=c.household;var child=h.growth.children[n];
                ok(h.issue==n+1&&h.expect==0&&h.arrival==0&&h.plans.adoptedAt==0&&h.mother[n]==0&&
                    child.adoptedAt==age&&child.given==names[chosen]&&h.births[n]==c.day()-age*YEAR&&
                    h.steps[n]==(age>6?4:3)&&child.care==0&&child.defeat==0,"wrong arrival or invented choices");
            }
            ok(Arrays.stream(Council.page(c,732).options()).noneMatch(o->(o.packet()&31)==FamilyPlanning.OPEN_TALK),
                "third child offer");
        }
    }
    private static void household(){
        for(int n=0;n<COUNT;n++){
            Campaign c=wed(n,n%3);var h=c.household;
            pick(c,732,1);ok(h.travelling(n)&&h.outfit(c,n)==2,"travel");
            visit(c,0);var village=c.sites.get(0);village.lord=HOLDER;
            days(c,14);pick(c,732,2);ok(h.steward(n,0)&&h.outfit(c,n)==3,"steward");
            int gold=c.gold;c.cargo[2]=24;c.cargo[5]=4;
            for(int j=0;j<3;j++)pick(c,731,1);
            ok(c.gold==gold-600&&h.estateLevel==3&&c.cargo[2]==0&&c.cargo[5]==0,"home");
            days(c,16);if(n==6)c.domain.war(6,7,false);
            pick(c,750+n,3);
            if(n==6){
                c.domain.war(6,7,true);days(c,8);
                ok(h.people[6].until==c.day()+28,"canal clock ran during war");
                c.domain.war(6,7,false);
            }
            days(c,28);
            ok(h.people[n].wish==2&&h.issue==0&&h.expect==0&&Council.page(c,733)==null,
                "wish resolution did not decide parenthood "+n);
            if(n==3)ok(h.trainingDiscount(1)>0,"training");
            village.lord=-1;days(c,1);
            ok(h.house<0&&h.estateLevel==0&&!h.steward(n,0),"lost estate");
            if(h.held>=0){
                c.company.prisoners=3;pick(c,732,11);ok(h.held<0&&c.company.prisoners==0,"exchange");
            }
            save(c);
        }
        Campaign c=wed(0,1);var h=c.household;days(c,56);see(c,0);
        openTalk(c);pick(c,733,1);days(c,83);ok(h.children()==0,"early birth");days(c,1);
        ok(h.children()==1&&h.mother[0]==0&&h.history().size()<=24,"first child");
        days(c,28);pick(c,733,4);ok(h.steps[0]==1,"milestone");
        days(c,1);openTalk(c);pick(c,733,2);pick(c,732,1);c.here=-1;days(c,10);
        ok(h.travelling(0)&&h.plan==FOLLOW&&!h.plans.resting(),"left before the agreed stop");
        days(c,1);ok(!h.travelling(0)&&h.plan==FOLLOW&&h.plans.resting()&&
            safe(c,h.place(c,0))&&h.children()==1,"three-day stop with the original plan");
        c=save(c);h=c.household;days(c,3);
        ok(h.children()==2&&h.expect==0&&h.steps[1]==3&&h.plan==FOLLOW&&h.travelling(0)&&
            !h.plans.resting()&&h.growth.children[1].adoptedAt==6,"adoption on road");
        pick(c,732,3);ok(!h.travelling(0)&&h.plan==WORK&&!h.present(c,0),"chosen return to work");
        days(c,6);ok(FamilyLife.milestone(c,h)<0,"premature letter");
        days(c,1);ok(choice(c,733,4).label().equals("写封信回去"),"distant visit");
        pick(c,733,4);ok(h.steps[1]==4&&h.issue==2&&h.history().get(0).words().contains("写封信回去"),"adopted child");
        c=save(c);c.household.day(c);ok(c.household.children()==2,"duplicate arrival");
    }
    private static void resolved(Campaign c,int key,int step,int pick,int mask,boolean failed,boolean order)throws Exception{
        var f=Stories.class.getDeclaredField("ledger");f.setAccessible(true);
        var ledgers=(Stories.Progress[])f.get(c.stories);
        var p=ledgers[key]=new Stories.Progress();
        p.completed=step;p.pick[step-1]=pick;p.date[step-1]=c.time;
        if(failed)p.failed=1<<step;
        if(order)p.order=pick;
        p.remember(step,mask);
        c.household.observe(c);events++;
    }
    private static void news()throws Exception{
        // The same numeric choice may be an ordinary chapter, a failure,
        // an order, or a displaced ruler's replacement dialogue.
        int[][] effects={
            {0,8,3,2,-4,1},{0,8,3,3,-2,0},{1,10,2,1,-4,1},
            {2,12,3,1,2,0},{2,12,3,2,-1,0},{2,12,3,3,-4,1},{2,13,3,1,-2,0},
            {3,15,2,1,-2,0},{3,15,2,3,2,0},{4,16,2,1,-4,1},{4,16,2,3,2,0},
            {4,16,3,2,-4,2},{5,19,1,1,-2,0},{5,19,1,2,2,0},
            {6,21,3,3,-4,1},{7,7,3,3,-4,1},{7,22,3,3,-4,2},{7,22,3,1,2,0}
        };
        for(int[] t:effects){
            int i=t[0],k=t[1],s=t[2],p=t[3];
            Campaign c=fresh();see(c,i);speak(c,i,INTRO);days(c,1);
            var a=c.household.people[i];a.change(11-a.affinity);
            int version=c.household.version;
            resolved(c,k,s,p,0,true,false);
            if(s==2&&k>=8)resolved(c,k,s,p,0,false,true);
            if(k==10||k==12)resolved(c,k,s,p,k==10?StoryVariants.THIRD:StoryVariants.FIRST,false,false);
            ok(a.notice==0&&a.grievance==0&&a.affinity==11&&c.household.version==version,"spurious news "+k);
            resolved(c,k,s,p,0,false,false);
            ok(a.notice!=0&&a.grievance==t[5]&&a.affinity==11+t[4],"missing "+Arrays.toString(t));
            int v=c.household.version,n=c.household.history().size();
            for(int j=0;j<4;j++)c.household.observe(c);
            c=save(c);c.household.observe(c);
            a=c.household.people[i];
            ok(a.affinity==11+t[4]&&a.grievance==t[5]&&c.household.version==v&&c.household.history().size()==n,"news repeated "+k);
            if(i==0&&p==2){
                speak(c,i,TRUTH);
                ok(a.affinity==10&&a.grievance==0&&a.line.equals("x14"),"truth");
                c.household.observe(c);ok(a.grievance==0,"truth not retained");
            }else if(t[5]!=0){
                errand(c,i,SPEAK);ok(a.credit==0&&a.grievance==0&&a.affinity==10&&!a.fixed,"specific redress "+i);
            }else if(i==0||i==3&&p==1){
                ok(!Courtship.baseBlock(c,i).isEmpty(),"wait after news");
                days(c,i==0?2:1);see(c,i);ok(Courtship.baseBlock(c,i).isEmpty(),"no end to wait");
            }
        }
        Campaign c=choose(3);var a=c.household.people[3];
        c.honour.withdraw(c);
        ok(a.affinity==9&&a.injury==1&&a.line.equals("x2")&&c.honour.value(c,2)==-2,"warning charged twice");
        c=save(c);c.honour.withdraw(c);ok(c.household.people[3].closed(),"second withdrawal");
        c=choose(0);a=c.household.people[0];
        for(int n=0;n<5;n++){
            if(n>0)days(c,14);
            a.lastContact=c.day();
            var before=c.honour.before(c);c.compact.kept++;c.honour.after(c,before);
            c.honour.after(c,before);
            ok(a.affinity==13+Math.min(n+1,4),"inherited witness "+n);
        }
        var before=c.honour.before(c);c.compact.broken++;c.honour.after(c,before);
        ok(a.affinity==16,"negative witness still counts after cap");
        save(c);
    }
    private static void accounts()throws Exception{
        for(int context:new int[]{0,StoryVariants.FIRST,StoryVariants.SECOND,StoryVariants.FOURTH}){
            Campaign c=fork(4);var a=c.household.people[4];
            resolved(c,16,3,2,context,false,false);
            boolean hid=context==0||context==StoryVariants.FOURTH;
            ok(a.affinity==(hid?5:11)&&a.grievance==(hid?2:0)&&a.line.equals(hid?"x19":"x18"),"levy "+context);
            c=save(c);c.fronts.ninth=true;c.household.observe(c);
            ok(c.household.people[4].affinity==a.affinity&&FamilyPast.hidGranary(c)==hid,"revised past");
            ok(FamilyWords.variant(c,4,"fork").equals("x3")&&FamilyWords.variant(c,4,"sayA").equals("x7"),"opened stores");
        }
        Campaign c=fork(5);var a=c.household.people[5];
        resolved(c,19,2,2,0,false,false);ok(a.line.equals("x9")&&a.affinity==9,"opened box");
        days(c,1);resolved(c,19,3,1,0,false,false);ok(a.line.equals("x10"),"returned seal");
        ok(FamilyWords.variant(c,5,"askB").equals("x4"),"seal branch");
        speak(c,5,ASK_B);ok(a.line.equals("x7"),"seal reply");
        for(int i:new int[]{4,5}){
            c=fork(i);c.compact.detain(c,parent(i),7,4);
            ok(!choice(c,710+i,ASK_C).available(),"parent detained");
        }
    }
    private static void crossing()throws Exception{
        for(int action:new int[]{CANCEL_ORDER,WOUNDED_ONLY,REQUISITION}){
            Campaign c=fork(1);speak(c,1,ASK_C);days(c,1);
            errand(c,1,REPAIR_JOB);days(c,1);
            ok(!FamilyPast.secondRequest(c,1),"second request without crown");
            c.career.rank=7;c.career.realm=CROWN;
            ok(!FamilyPast.secondRequest(c,1),"second request in peacetime");
            c.domain.enemies[CROWN]|=1;c.domain.enemies[0]|=1<<CROWN;
            see(c,1);ok(FamilyPast.secondRequest(c,1),"wartime request");
            var sheet=Council.page(c,711);ok(sheet.options().length==3,"choice count");
            String current=FamilyWords.get(1,"x6");
            ok(Arrays.stream(sheet.lines()).filter(v->v.startsWith(name(1)+"：“")).count()==1&&
                Arrays.asList(sheet.lines()).contains(name(1)+"：“"+current+"”")&&
                Household.serious(1,current)&&!Household.serious(1,FamilyWords.get(1,"home1")),
                "conflicting speech before the order");
            int packet=choice(c,711,action).packet();
            c.domain.enemies[CROWN]=0;c.command("council",711,packet);
            ok(!c.household.people[1].closed()&&(c.household.people[1].notice&8)==0,"order after truce");
            c.domain.enemies[CROWN]=1;speak(c,1,action);
            c=save(c);days(c,1);
            var a=c.household.people[1];
            ok(!FamilyPast.secondRequest(c,1)&&a.closed()==(action==REQUISITION),"decision repeated");
            ok(a.line.equals(action==REQUISITION?"hurt":action==CANCEL_ORDER?"x10":"x11"),"order response");
        }
        Campaign c=choose(2);ok(!FamilyPast.motherWrote(c,2),"letter too soon");
        days(c,2);c.compact.detain(c,4,3,10);ok(!FamilyPast.motherWrote(c,2),"letter from jail");
        days(c,11);see(c,2);speak(c,2,READ_BACK);c=save(c);days(c,1);
        ok(!FamilyPast.motherWrote(c,2)&&(c.household.people[2].notice&4)!=0,"letter twice");
        c=fork(2);int packet=choice(c,712,ASK_B).packet();
        resolved(c,12,3,1,0,false,false);
        c.command("council",712,packet);
        ok(c.household.people[2].choice==0,"used pre-verdict offer");
        ok(FamilyWords.variant(c,2,"fork").equals("x6")&&FamilyWords.variant(c,2,"askB").equals("x10"),"verdict");
        speak(c,2,ASK_B);ok(c.household.people[2].line.equals("x11"),"wrong reply");
    }
    private static String turn(Campaign c){
        int id=Afterword.ID;
        var choice=Council.page(c,id).options()[0];
        ok(choice.available(),"ending choice");
        c.command("council",id,choice.packet());
        ok(c.compact.congress.ending.valid(c),"invalid ending");
        return String.join("\n",Council.page(c,id).lines());
    }
    private static void closing(){
        for(int i=0;i<COUNT;i++){
            Campaign c=wed(i,0);
            var h=c.household;
            var book=c.compact.congress.ending;
            book.signed(c,true,true,6);
            ok(book.world()!=0,"open book");
            String text=turn(c);
            ok(text.contains(FamilyGrowth.word("chapterTitle").replace("{名}",name(i))),"missing family page "+i);
            String personal=FamilyWords.get(i,"ending"),voice=FamilyWords.get(i,"roll");
            if(!personal.isBlank())ok(text.contains(personal),"wrong family page "+i);
            String roll=turn(c);
            if(!voice.isBlank())ok(roll.contains(voice)&&roll.indexOf(voice)<roll.indexOf("最后念到"),"absent roll "+i);
            String archive=turn(c);h.separate(c,56);h.detach(c,FORMER);
            c=save(c);
            ok(archive.equals(String.join("\n",Council.page(c,Afterword.ID).lines())),"sealed book changed "+i);
        }
        for(int mode=1;mode<4;mode++){
            Campaign c=wed(0,0);var h=c.household;
            if(mode==1)h.separate(c,56);
            if(mode==2){h.held=1;h.bail=c.day()+28;}
            if(mode==3)h.homecoming=c.day();
            c.compact.congress.ending.signed(c,false,false,5);
            String story=turn(c),call=turn(c);
            ok(!call.contains(name(0))&&story.contains(name(0))&&story.contains(c.sites.get(h.place(c,0)).name),"false roll reply "+mode);
            save(c);
        }
        Campaign c=promise(0);c.compact.congress.ending.signed(c,false,false,5);
        turn(c);turn(c);String archive=turn(c);
        pick(c,720,2);pick(c,720,9);days(c,14);see(c,0);pick(c,720,12);
        ok(c.household.letterDue,"missing letter");
        c=save(c);days(c,1);ok(!c.household.letterDue&&c.household.people[0].line.equals("post"),"postscript receipt");
        int n=c.household.history().size();c=save(c);days(c,1);
        ok(c.household.history().size()==n&&archive.equals(String.join("\n",Council.page(c,Afterword.ID).lines())),"duplicate letter or amended book");
    }
    private static void canal()throws Exception{
        for(int before=0;before<2;before++){
            Campaign c=fresh();int i=6;see(c,i);
            speak(c,i,INTRO);speak(c,i,CHAT);speak(c,i,LETTER);days(c,3);speak(c,i,CHAT);
            errand(c,i,ACCEPT);days(c,3);
            if(before==1)resolved(c,6,3,3,0,false,false);
            speak(c,i,ACCEPT);
            ok(c.household.people[i].line.equals(before==1?"x8":"two"),"canal offer");
            if(before==0)resolved(c,6,3,3,0,false,false);
            c=save(c);var j=c.household.people[i].job;
            for(int step=0;step<4&&!j.finish();step++){
                visit(c,j.target);
                if(j.duration(i)==0)speak(c,i,PROCEED);
                else for(int n=0;n<j.duration(i);n++)hour(c);
            }
            ok(j.finish(),"canal route");days(c,1);see(c,i);speak(c,i,PROCEED);
            ok(c.household.people[i].line.equals(before==1?"x9":"twoend"),"altered task at report");
            days(c,1);c.fronts.deals[3].term=1;
            ok(FamilyWords.variant(c,i,"askC").equals("x4"),"wells");
            speak(c,i,ASK_C);ok(c.household.people[i].line.equals("x7"),"well response");
            days(c,3);var a=c.household.people[i];a.chats=6;
            resolved(c,20,2,1,0,false,true);ok((a.notice&4)==0,"orders are not the water ledger");
            resolved(c,20,2,1,0,false,false);ok(a.line.equals("x12")&&(a.notice&4)!=0,"water ledger");
            int start=a.affinity;
            if(before==0)c.compact.absentUntil(c,12,Compact.EXILE,28);
            else lord(c,12).faction=AMBER;
            days(c,1);resolved(c,20,3,4,0,false,false);
            ok(a.affinity==start-4&&a.line.equals(before==0?"x15":"x14")&&a.grievance==0,"Samir");
            c=save(c);c.household.observe(c);ok(a.affinity==c.household.fondness(i),"Samir twice");
        }
        Campaign c=fork(7);c.war.nations[7].ruler=15;
        ok(FamilyWords.variant(c,7,"fork").equals("x1")&&FamilyWords.variant(c,7,"wish").equals("x17"),"new ruler");
        speak(c,7,ASK_B);ok(c.household.people[7].line.equals("x6"),"steppe reply");
    }
    private static void generations(){
        Campaign c=wed(0,1);days(c,56);see(c,0);
        openTalk(c);pick(c,733,1);days(c,84);days(c,28);c=save(c);
        var h=c.household;
        var early=choice(c,733,4);
        ok(early.available()&&String.join("",Council.page(c,733).lines()).contains(FamilyWords.get(0,"month")),"infant event");
        c.encounter=0;
        ok(!choice(c,733,4).available()&&!String.join("",Council.page(c,733).lines()).contains(FamilyWords.get(0,"month")),"no letters in battle");
        c.encounter=-1;
        days(c,YEAR-28);
        ok(h.steps[0]==0&&h.growth.children[0].care==0&&FamilyLife.milestone(c,h,0)==1&&
            choice(c,733,4).packet()!=early.packet()&&String.join("",Council.page(c,733).lines()).contains(FamilyWords.get(0,"walk")),"walking, not infant");
        int before=h.version;
        c.command("council",733,early.packet());ok(h.version==before&&h.steps[0]==0&&h.growth.children[0].care==0,"outdated choice applied to new event");
        h.held=1;h.bail=c.day()+YEAR+2;days(c,YEAR);
        ok(h.steps[0]==0&&!choice(c,733,4).available()&&!String.join("",Council.page(c,733).lines()).contains(FamilyWords.get(0,"walk")),"hostage sends no letter");
        c=save(c);h=c.household;days(c,2);
        ok(h.held<0&&h.steps[0]==0&&FamilyLife.milestone(c,h,0)==2&&h.growth.children[0].care==0&&
            String.join("",Council.page(c,733).lines()).contains(FamilyWords.get(0,"talk")),"release advances age without inventing answers");
        pick(c,733,5);days(c,4*YEAR-2);
        ok(String.join("",Council.page(c,733).lines()).contains(FamilyWords.get(0,"six")),"sixth birthday");
        pick(c,733,4);c=save(c);h=c.household;
        ok(h.steps[0]==4&&h.issue==1&&FamilyLife.milestone(c,h)<0&&
            h.growth.children[0].care==((2<<4)|(1<<6)),"only the two signed decisions");
        h.adoptions=2;ok(!h.valid(c),"nonexistent adoption");h.adoptions=0;
        h.mother[1]=2;ok(!h.valid(c),"nonexistent child");h.mother[1]=-1;
        h.births[0]=-1;ok(!h.valid(c),"born before campaign");
    }
    private static boolean guardianAction(Campaign c,int action){
        return Arrays.stream(Council.page(c,733).options()).anyMatch(o->(o.packet()&31)==action&&o.available());
    }
    private static void guardians(){
        Campaign c=wed(0,1);
        days(c,56);see(c,0);openTalk(c);pick(c,733,2);days(c,14);
        c.career.realm=CROWN;c.career.rank=7;c.war.nations[CROWN].authority=44;
        var mate=c.tales.links[2];mate.phase=Tales.FRIEND;mate.trust=12;c.tales.companion=2;c.stories.joined(2);
        int first=choice(c,733,7).packet();
        pick(c,733,10);c=save(c);
        ok(c.household.guardian==5&&c.war.nations[CROWN].authority==47&&guardianAction(c,7),"first guardian");
        // An ordinary parting need not invalidate a trusted guardian.
        c.tales.remove(2);
        ok(!c.household.replaceGuardian(c)&&guardianAction(c,7),"ordinary parting revoked guardian");
        c.tales.companion=2;c.stories.warn(c,2);c.stories.warn(c,2);
        c=save(c);
        ok(c.stories.vanished(2)&&c.household.replaceGuardian(c)&&!guardianAction(c,10)&&
            entries(c,Council.HOMES).stream().anyMatch(e->e.id()==733&&e.hot()),"missing guardian still in office");
        c.command("council",733,first);
        ok(c.household.guardian==5&&choice(c,733,7).hint().contains("王权不变"),"stale choice or repeat authority");
        pick(c,733,6);c=save(c);
        var h=c.household;
        ok(h.guardian==1&&h.ward==0&&h.familyGuardian()==0&&c.war.nations[CROWN].authority==47,"second guardian");
        h.ward=-1;c=save(c);h=c.household; // early saves did not name a guardian spouse
        ok(h.familyGuardian()==0&&!h.replaceGuardian(c),"unambiguous family record lost");
        h.separate(c,28);days(c,28);see(c,0);
        ok(!h.replaceGuardian(c),"temporary separation treated as divorce");
        pick(c,732,5);c=save(c);h=c.household;
        ok(h.familyGuardian()==0&&h.replaceGuardian(c)&&guardianAction(c,7)&&!guardianAction(c,6),"divorce without vacancy");
        h.ward=-1;c=save(c);h=c.household;
        ok(h.familyGuardian()==-1&&h.replaceGuardian(c)&&h.history().stream().anyMatch(m->m.words().equals("由"+name(0)+"照料")),
            "anonymous guardian rewrote history");
        int post=choice(c,733,7).packet();
        c.career.rank=6;c.command("council",733,post);
        ok(h.guardian==1&&!guardianAction(c,7),"former ruler appointed a guardian");
        c.career.rank=7;pick(c,733,7);c=save(c);
        ok(c.war.nations[CROWN].authority==47&&c.household.guardian==2&&c.household.ward==-1&&
            !c.household.replaceGuardian(c)&&!guardianAction(c,7),"repeat appointment paid authority");
        ok(c.household.history().stream().filter(m->m.title().equals("监护安排")).count()==3,"appointment history");
    }
    private static void greetings(){
        Campaign c=fresh();c.career.realm=0;int town=-1,village=-1;
        for(int j=0;j<c.sites.size();j++)if(c.sites.get(j).faction==c.career.realm){
            if(c.sites.get(j).town)town=j;else village=j;
        }
        ok(town>=0&&village>=0,"home places");
        var h=c.honour;
        ok(h.salute(c,village,4,false,false,-1)==null,"no title");
        c.compact.care=3;c.career.contracts=10;c.compact.profit=3;
        h.battle(c,true,false,8,5,town);h.battle(c,true,true,8,5,town);h.rear(c);
        for(int title:new int[]{3,4,6,2,1,7}){
            if(title==7)h.raised(c,2);
            else{int seal=h.seal();h.address(c,title,seal);h.address(c,0,seal);}
            ok(h.nickname(c).equals(Honour.BYNAMES[title]),"title "+title);
            ok(h.salute(c,town,0,false,false,-1)==null,"wrong job");
            if(title==3)ok(h.salute(c,town,4,false,false,-1)==null,"wrong settlement");
            if(title==1)ok(h.salute(c,town,0,false,true,2)==null,"wrong comrade");
            int job=title==3?4:title==4?3:title==6?2:-1;
            boolean ours=title==1,guard=title==2||title==7;
            int at=title==3?village:town;
            int peer=ours&&ComradeLook.present(c,1)?1:-1;
            var hello=h.salute(c,at,job,guard,ours,peer);
            ok(hello!=null&&hello.words().equals(FamilyWords.get(8,"title"+title+(ours&&peer<0?"other":""))),"greet "+title);
            c=save(c);h=c.honour;
            ok(h.salute(c,at,job,guard,ours,peer)==null,"repeat greeting "+title);days(c,1);
        }
    }
    private static void honour(){
        Campaign c=fresh();var h=c.honour;
        h.mark(c,0,-8,"test");h.mark(c,1,8,"test");h.mark(c,2,8,"test");
        ok(h.proposal(c)==-5&&c.hirePrice()==HIRE-2&&h.resolve(c)==3,"standing effects");
        days(c,27);ok(h.value(c,0)==-8,"early relief");days(c,1);
        ok(h.value(c,0)==-7&&h.proposal(c)==0,"recovery");save(c);
        for(int i=0;i<3;i++){
            h.mark(c,i,20,"test");h.mark(c,i,20,"test");
            ok(h.value(c,i)<=20&&h.valid(c),"cap");
        }
    }
    private static boolean heard(Household h,int i,String key){
        String text=FamilyWords.get(i,key);
        return !text.isBlank()&&h.history().stream().anyMatch(o->o.who()==i&&o.words().contains(text));
    }
    private static String card(Campaign c,int id){
        int target=Council.personalSection(id);
        for(int section=0;section<Council.TABS.length;section++){
            long hits=entries(c,section).stream().filter(e->e.id()==id).count();
            ok(hits==(target==section?1:0),"wrong index for "+id+" on "+section);
        }
        return entries(c,target).stream().filter(e->e.id()==id).findFirst().orElseThrow().status();
    }
    private static void standingAndConsent(){
        Campaign c=choose(0);
        ok(card(c,FamilyPages.DEEDS).equals("还没有外号")&&card(c,FamilyPages.FAMILY).equals(c.household.houseName()),"unnamed entries");
        ok(Council.personalSection(FamilyPages.REPUTATION)==Council.HONOUR&&
            Council.personalSection(FamilyPages.DEEDS)==Council.HONOUR&&
            Council.personalSection(FamilyPages.FAMILY)==Council.HOMES&&
            Council.personalSection(FamilyPages.HOUSE)==Council.HOMES&&
            Council.personalSection(FamilyPages.CHILDREN)==Council.HOMES&&
            Council.personalSection(FamilyPages.LETTERS)==Council.HOMES&&
            java.util.stream.IntStream.rangeClosed(758,765).allMatch(id->Council.personalSection(id)==Council.HOMES)&&
            Council.HOMES!=Council.KINSHIP&&!card(c,FamilyPages.HOUSE).isBlank()&&
            Council.personalSection(FamilyPages.SEAL)==Council.POLICY,"council navigation");
        ok(!card(c,FamilyPages.REPUTATION).isEmpty(),"honour hidden");
        c.career.contracts=10;
        ok(card(c,FamilyPages.DEEDS).equals(Honour.BYNAMES[0]),"unselected nickname");
        c.honour.address(c,4,c.honour.seal());
        ok(card(c,FamilyPages.DEEDS).equals(Honour.BYNAMES[4]),"chosen nickname");
        c=choose(0);
        ok(c.household.parentReasons(c,0).length==0,"private judgement before consent");
        speak(c,0,DECLARE);days(c,1);
        ok(Council.page(c,FamilyPages.WEDDING)==null&&card(c,FamilyPages.FAMILY).equals(c.household.houseName()),"consent is not a betrothal");
        c.gold=800;c.renown=20;c.audience.bonds[0].trust=10;c.career.realm=0;
        for(int rank=1;rank<=6;rank++){
            c.career.rank=rank;
            var r=FamilyLife.regard(c,0);
            String details=String.join(" ",c.household.parentReasons(c,0));
            ok(r.total()==41+3*rank&&r.total()==c.household.progress(c,0).score()&&
               details.contains(BookRows.line("军阶（每阶 3 点）","+"+3*rank+" 点"))&&
               details.contains(BookRows.line("交情（10 × 3）","+30 点"))&&
               details.contains(BookRows.line("财力","+6 点")),
               "rank and family judgement "+rank+" "+details);
        }
        c.career.rank=2;var soldier=save(c);speak(soldier,0,VISIT);
        ok(soldier.household.people[0].reply==TERMS,"47 needs a condition");
        c=choose(0);speak(c,0,DECLARE);days(c,1);
        c.gold=800;c.renown=20;c.audience.bonds[0].trust=10;c.career.realm=0;c.career.rank=3;
        speak(c,0,VISIT);
        ok(c.household.people[0].reply==BLESSING&&c.household.parentReasons(c,0).length==0,"50 is approval");
        days(c,1);speak(c,0,ENGAGE);
        ok(card(c,FamilyPages.WEDDING).contains(Integer.toString(c.household.weddingDay()))&&
            Council.page(c,FamilyPages.WEDDING).title().contains(name(0))&&
            card(c,FamilyPages.FAMILY).equals(c.household.houseName()),"betrothal misplaced");

        c=choose(0);speak(c,0,DECLARE);days(c,1);c.compact.detain(c,0,4,30);
        speak(c,0,VISIT);days(c,27);c=save(c);
        ok(!choice(c,710,SECRET).available(),"early decision at 27 days");
        days(c,1);speak(c,0,SECRET);c=save(c);days(c,1);
        ok(!String.join("",Council.page(c,710).lines()).contains("等待回信")&&choice(c,710,ENGAGE).available(),"decision already made");
        days(c,1);c=save(c);
        ok(!noParent(c,0)&&Arrays.stream(Council.page(c,710).options()).noneMatch(x->(x.packet()&31)==VISIT)&&
           c.household.people[0].quiet&&c.household.parentReasons(c,0).length==0,"returning parent displaced decision");
        speak(c,0,ENGAGE);pick(c,720,2);pick(c,720,9);days(c,14);see(c,0);
        int cash=c.gold,trust=c.audience.bonds[0].trust;
        pick(c,720,12);
        ok(c.gold==cash-60&&c.audience.bonds[0].trust==trust&&Council.page(c,FamilyPages.HOME_LIFE).title().equals(name(0))&&card(c,FamilyPages.FAMILY).equals(c.household.houseName()),
            "dowry or penalty after 28 days");
        c=choose(0);speak(c,0,DECLARE);days(c,1);c.compact.detain(c,0,4,2);
        speak(c,0,VISIT);days(c,2);c=save(c);speak(c,0,VISIT);
        ok(c.household.people[0].reply==BLESSING,"parent back before her decision");
    }
    private static void residenceAndTruce(){
        Campaign c=wed(0,0);var h=c.household;
        c.sites.get(c.here).lord=HOLDER;h.house=c.here;h.estateLevel=1;
        h.affinity=4;h.stay=23;h.separate(c,28);c=save(c);days(c,27);
        ok(!choice(c,732,4).available()&&c.household.present(c,0)&&c.household.closeness()==4&&
            c.household.stay==0,"separated at the same place");
        c=save(c);days(c,1);pick(c,732,4);
        for(int n=0;n<23;n++)hour(c);
        ok(c.household.closeness()==8,"carried hours across reconciliation");
        c=save(c);hour(c);ok(c.household.closeness()==9,"full day at home");
        days(c,1);ok(c.household.closeness()==9,"daily gain before next week");

        c=wed(0,0);c.career.rank=7;c.career.realm=CROWN;
        c.war.relate(CROWN,0,90);c.domain.war(CROWN,0,false);c.audience.bonds[0].trust=18;
        var before=choice(c,735,1);ok(before.available(),"missing treaty before capture");
        c.compact.detain(c,0,4,3);c=save(c);
        int old=c.war.truce(CROWN,0);
        c.command("council",735,before.packet());
        ok(c.compact.absent(c,0)&&!choice(c,735,1).available()&&c.war.truce(CROWN,0)==old,"prisoner signed an agreement");
        days(c,2);c=save(c);ok(!choice(c,735,1).available(),"released a day early");
        days(c,1);pick(c,735,1);ok(c.war.truce(CROWN,0)==c.day()+112,"treaty after return");
    }
    private static void journal()throws Exception{
        Campaign c=wed(0,0);days(c,14);pick(c,750,1);days(c,7);
        var h=c.household;
        String completed=FamilyWords.get(0,h.people[0].wishLine);
        var news=h.history().stream().filter(m->m.words().equals(completed)).findFirst().orElseThrow();
        var wedding=h.history().stream().filter(m->"婚礼".equals(m.title())).findFirst().orElseThrow();
        days(c,h.marriage+YEAR-c.day());see(c,0);
        for(int n=0;n<25;n++){speak(c,0,CHAT);days(c,1);}
        c=save(c);h=c.household;String old=FamilyWords.get(0,"old");
        ok(h.history().stream().filter(m->m.words().equals(old)).count()==1&&
            h.history().get(0).day()==c.day()-1&&h.history().contains(wedding)&&h.history().contains(news),
            "routine greetings displaced family decisions");
        var field=Household.class.getDeclaredField("memories");field.setAccessible(true);
        var legacy=new java.util.ArrayList<>(java.util.Collections.nCopies(22,h.history().get(0)));
        legacy.add(news);legacy.add(wedding);field.set(h,legacy);
        c=save(c);ok(c.household.history().equals(legacy),"legacy history lost on load");
        speak(c,0,CHAT);
        ok(c.household.history().size()==3&&c.household.history().contains(news)&&c.household.history().contains(wedding),
            "old duplicate visits not merged");
        for(int j=0;j<8;j++){
            days(c,7);speak(c,0,LETTER);
        }
        c=save(c);
        ok(c.household.history().stream().filter(m->m.title().equals("来信")).count()==2&&c.household.history().contains(news),
            "routine letters evicted the wish");
    }
    private static void continuity()throws Exception{
        for(int i=0;i<COUNT;i++){
            Campaign c=wed(i,0);var h=c.household;
            // The wedding is over and escorting a spouse does not leave a second actor at home.
            c.troops[3]=0;pick(c,732,1);
            ok(!choice(c,710+i,LETTER).available(),"mailed the person beside us");
            ok(h.people[i].line.equals(i==0||i==2||i==7?"roadquiet":"road"),"empty escort "+i);
            days(c,14);
            visit(c,0);c.sites.get(0).lord=HOLDER;
            pick(c,732,2);
            ok(h.people[i].line.equals("settle")&&h.greeting(c,i).equals(FamilyWords.get(i,"settle")),"appointment "+i);
            days(c,1);ok(h.greeting(c,i).equals(FamilyWords.get(i,"job")),"duty "+i);
            days(c,13);pick(c,732,3);ok(h.people[i].line.equals("work"),"former work "+i);
            h.expect=1;h.arrival=c.day()+1;c.here=-1;days(c,1);
            ok(h.children()==1&&h.people[i].speaker==2&&h.people[i].line.equals("birthfar")&&heard(h,i,"birthfar"),"birth mail "+i);
            int before=h.affinity;
            h.burned(c,HOME[i]);
            ok(h.separated==c.day()&&h.affinity==Math.max(0,before-12)&&!heard(h,i,"drift"),"burned "+i);
            if(i!=2)ok(heard(h,i,"burnhome")&&heard(h,i,"burnleave"),"siege letters "+i);
            save(c);
        }
        Campaign c=wed(0,0);var h=c.household;
        h.change(c,-20);ok(h.separated>0&&heard(h,0,"drift"),"silent separation");
        days(c,1);visit(c,0);speak(c,0,LETTER);ok(h.people[0].line.equals("coldletter"),"warm mail during separation");
        days(c,28);see(c,0);h.expect=1;h.arrival=c.day()+12;
        ok(!choice(c,732,5).available()&&choice(c,732,5).blocked().contains("孩子"),"disappearing household");
        c=promise(0);h=c.household;h.burned(c,HOME[0]);
        ok(!h.betrothed()&&h.people[0].state==Household.CLOSED&&heard(h,0,"burnhome"),"burned engagement");
        c=choose(0);h=c.household;speak(c,0,FRIENDSHIP);
        int past=h.fondness(0);h.burned(c,HOME[0]);
        ok(h.friend(0)&&h.fondness(0)==Math.max(0,past-8),"burned friendship");
        c=promise(0);h=c.household;
        c.career.realm=1;c.domain.war(1,0,true);
        FamilyLife.marry(c,h,60);
        ok(h.inWar&&(h.flags&Household.FLAG)!=0&&Council.page(c,740)!=null,"pre-existing war");
        c.domain.war(1,0,false);h.observe(c);
        ok(!h.inWar&&(h.flags&Household.FLAG)==0&&Council.page(c,740)==null,"pre-existing conflict closed");
        c.domain.war(1,0,true);h.observe(c);
        ok((h.flags&Household.FLAG)!=0,"new war");
        days(c,1);pick(c,740,1);ok(h.homecoming>=0&&h.history().get(0).words().contains("暂回家乡"),"decision absent");
        h.plan=ESTATE;h.land=4;FamilyLife.lost(c,4);ok(h.held<0&&h.plan==WORK&&h.land<0,"captive without presence");
        days(c,1);visit(c,4);speak(c,0,LETTER);ok(h.people[0].line.equals("hometown"),"returned mail");
        c.domain.war(1,0,false);h.observe(c);ok(h.homecoming<0&&heard(h,0,"peaceback"),"postwar silence");
        c=wed(0,0);h=c.household;c.sites.get(1).lord=HOLDER;c.compact.detain(c,0,3,4);h.observe(c);
        ok((h.flags&Household.KIN)!=0&&!choice(c,741,1).available()&&choice(c,741,1).blocked().contains("脱身"),
            "took prisoner home");
        h.separate(c,28);var page=Council.page(c,741);
        ok(page.options().length==0&&page.speaker()==-1&&String.join("",page.lines()).contains("见了面"),"politics in separation");
        c=fresh();var a=c.household.people[2];see(c,2);speak(c,2,INTRO);a.change(6);c.compact.detain(c,4,3,10);
        ok(!choice(c,712,ACCEPT).available()&&choice(c,712,ACCEPT).blocked().contains("伊蕾娜"),"delivering to prison");
        c=fresh();see(c,0);speak(c,0,INTRO);resolved(c,8,3,2,0,false,false);
        ok(FamilyWords.variant(c,0,"two").equals("twoknown")&&FamilyWords.variant(c,0,"twoend").equals("x5")&&
            FamilyWords.variant(c,0,"fork").equals("forkknown")&&FamilyWords.variant(c,0,"askA").equals("x7")&&
            FamilyWords.variant(c,0,"sayC").equals("x12"),"contradictory second request");
        c=fork(4);h=c.household;
        var field=Stories.class.getDeclaredField("ledger");field.setAccessible(true);
        var ledger=(Stories.Progress[])field.get(c.stories);
        var stock=new ChapterResults();stock.phase=ChapterResults.CLOSED;stock.decision=ChapterResults.RESERVE;stock.remaining=20;
        ledger[16]=new Stories.Progress();ledger[16].reports=new ChapterResults[]{null,null,stock,null};
        c.fronts.ninth=true;
        ok(c.stories.stores(c)==2&&FamilyWords.variant(c,4,"askA").equals("x11"),"sealed granary");
        speak(c,4,ASK_A);int promise=h.fondness(4);
        days(c,13);ok(h.fondness(4)==promise,"premature grain accusation");
        days(c,1);ok(h.fondness(4)==promise-4&&heard(h,4,"grainwait"),"broken promise");
        days(c,3);ok(h.fondness(4)==promise-4,"penalty repeated");
        stock.warehouse(c,ChapterResults.SHARE);h.observe(c);
        ok(h.fondness(4)==promise&&heard(h,4,"graindone"),"late delivery");
        h.observe(c);ok(h.fondness(4)==promise,"restoration repeated");
    }
    static void codec()throws ReflectiveOperationException{
        try{
            var cls=Class.forName("com.google.gson.Gson");gson=cls.getConstructor().newInstance();
            encode=cls.getMethod("toJson",Object.class);decode=cls.getMethod("fromJson",String.class,Class.class);
        }catch(ClassNotFoundException absent){System.out.println("Gson unavailable");}
    }
    public static void main(String[] args)throws Exception{
        codec();
        standingAndConsent();residenceAndTruce();journal();guardians();planning();adoptees();
        practiceWedding();lettersAndVenues();continuity();generations();greetings();canal();closing();accounts();crossing();host();news();honour();friendship();conditions();interruptions();household();
        System.out.println("FAMILY_OK checks="+tests+" signed="+orders+" saves="+saves+" events="+events+" text="+FamilyWords.count());
    }
}

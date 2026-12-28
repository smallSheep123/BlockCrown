package cn.blockcrown.sim;

import java.lang.reflect.Method;
import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Courtship.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Household.*;

/** 家事与婚恋中长期裁定 §§三、四.1–2、七.1–4/8. Exercise only the
 * published action packets. Time, front lines and location are test fixtures. */
public final class LongContactChecks {
    private static final SignedEdition SIGNED=SignedEdition.read("Courtship","FamilyLife");
    private static String court(String prior){return SIGNED.text("Courtship",prior);}
    private static int checks,orders,saves,replies;
    private static Object gson;
    private static Method encode,decode;
    private static void check(boolean ok,String what){
        checks++;if(!ok)throw new AssertionError(what);
    }
    private static Campaign save(Campaign c){
        check(c.household.valid(c),"invalid before save");
        if(gson==null)return c;
        try{
            String text=(String)encode.invoke(gson,c);
            var copy=(Campaign)decode.invoke(gson,text,Campaign.class);
            check(copy.household.valid(copy)&&encode.invoke(gson,copy).equals(text),"save changed family ledger");
            saves++;return copy;
        }catch(Exception e){throw new AssertionError(e);}
    }
    private static void move(Campaign c,int site){
        check(site(site),"no destination "+site);
        var s=c.sites.get(site);c.x=s.x;c.y=s.y;c.here=site;c.halt();
    }
    private static void days(Campaign c,int n){
        for(int k=0;k<n;k++){c.time+=PER_DAY;c.household.day(c);}
        check(c.household.valid(c),"invalid after day "+c.day());
    }
    private static Campaign contact(int i,int state,int amount){
        Campaign c=Campaign.create(143748L);
        c.time+=70*PER_DAY;c.gold=2040;c.renown=60;
        var h=c.household;var a=h.people[i];
        a.met=1;a.lastContact=c.day();a.choice=1;a.jobs=2;a.disputed=2;
        a.state=state;a.seen=4;a.chats=6;a.change(amount);
        if(state==CONSENT){h.pair=i;a.reply=BLESSING;a.confessed=c.day()-1;}
        h.observe(c);move(c,h.place(c,i));
        check(h.valid(c)&&h.present(c,i),"meeting "+i);return c;
    }
    private static boolean has(Campaign c,int page,int code){
        var doc=Council.page(c,page);
        return doc!=null&&Arrays.stream(doc.options()).anyMatch(o->(o.packet()&31)==code);
    }
    private static Stories.Option option(Campaign c,int page,int code){
        return Arrays.stream(Council.page(c,page).options()).filter(o->(o.packet()&31)==code)
            .findFirst().orElseThrow(()->new AssertionError("missing "+page+"/"+code));
    }
    private static void sign(Campaign c,int page,int code){
        var o=option(c,page,code);int revision=c.household.version;
        check(o.available(),"blocked "+page+"/"+code+" "+o.blocked());
        c.command("council",page,o.packet());
        check(c.household.version>revision&&c.household.valid(c),"action "+page+"/"+code);
        int gold=c.gold,time=c.time,updated=c.household.version;
        var history=java.util.List.copyOf(c.household.history());
        c.command("council",page,o.packet());
        check(updated==c.household.version&&c.gold==gold&&time==c.time&&history.equals(c.household.history()),
            "reused "+page+"/"+code);
        orders++;
    }
    private static void friends(int i){
        int page=710+i;
        Campaign c=contact(i,FRIEND,8);
        c.household.people[i].lastContact=c.day()-42;
        var initial=option(c,page,CHAT);
        check(initial.hint().equals(court("情分增加 1 点，平日往来最高到 ")+14+SIGNED.slot(9355,"Courtship","string"," 点。")),"friend limit "+i);
        check(initial.equals(option(c,page,CHAT))&&c.household.people[i].line.isBlank(),"opening a page consumed the meeting");
        sign(c,page,CHAT);
        check(c.household.people[i].line.equals("longback"),"long absence "+i);
        sign(c,page,LETTER);
        check(c.household.fondness(i)==10&&!option(c,page,CHAT).available()&&!option(c,page,LETTER).available(),"initial visit");
        days(c,2);check(!option(c,page,CHAT).available(),"second day chat");
        days(c,1);sign(c,page,CHAT);check(!c.household.people[i].line.equals("longback"),"repeated long absence");
        days(c,3);sign(c,page,CHAT);check(c.household.fondness(i)==12&&!option(c,page,LETTER).available(),"day six");
        c=save(c);days(c,1);sign(c,page,LETTER);check(c.household.fondness(i)==13&&Council.page(c,750+i)==null,"premature wish");
        days(c,2);sign(c,page,CHAT);
        check(c.household.fondness(i)==14&&c.household.friend(i)&&Council.page(c,750+i)!=null,"wish on ninth day "+i);
        days(c,3);check(option(c,page,CHAT).hint().equals(SIGNED.slot(9356,"Courtship","string","听听近况")),"friend cap hint");
        sign(c,page,CHAT);check(c.household.fondness(i)==14&&!has(c,page,DECLARE),"renewed courtship");
    }
    private static void consent(int i){
        int page=710+i;
        Campaign c=contact(i,CONSENT,16);var a=c.household.people[i];
        a.chats=2;a.change(-4);
        check(!option(c,page,ENGAGE).available(),"early proposal");
        sign(c,page,LETTER);check(a.affinity==13,"old letter cap");
        sign(c,page,CHAT);
        check(a.chats==2&&a.affinity==14&&a.line.equals("uneasy")&&a.uneasy,"first return "+i);
        check(Household.serious(i,FamilyWords.get(i,a.line)),"wrong unease expression");
        c=save(c);a=c.household.people[i];days(c,3);sign(c,page,CHAT);
        check(a.chats==2&&a.affinity==15&&(a.line.equals("busy")||a.line.equals("late")),"repeated uneasy "+i);
        days(c,3);sign(c,page,CHAT);
        check(a.chats==2&&a.affinity==16&&a.line.equals("settled")&&!a.uneasy&&option(c,page,ENGAGE).available(),"sixth day "+i);
        a.change(-3);days(c,3);sign(c,page,CHAT);
        check(a.uneasy&&a.line.equals("uneasy")&&a.chats==2,"second loss not acknowledged");
    }
    private static void remedy(){
        Campaign c=contact(0,CONSENT,16);var a=c.household.people[0];
        a.notice|=FamilyPast.SILENCE;a.grievance=FamilyPast.SILENCE;a.change(-4);
        check(option(c,710,CHAT).hint().equals(court("旧事未了，情分不变。")),"repair condition");
        sign(c,710,CHAT);check(a.affinity==12,"old dispute bypass");
        sign(c,710,TRUTH);check(a.affinity==15&&a.grievance==0&&!option(c,710,ENGAGE).available(),"forgiven too soon");
        c=save(c);days(c,3);sign(c,710,CHAT);
        check(c.household.people[0].line.equals("settled")&&c.household.fondness(0)==16,"repair then recovery");
        sign(c,710,ENGAGE);check(c.household.betrothed(),"engagement unavailable");
        days(c,1);c.household.people[0].change(-4);sign(c,710,CHAT);
        check(c.household.fondness(0)==12,"betrothal changed by a visit");

        c=contact(2,OPEN,11);a=c.household.people[2];a.choice=3;
        sign(c,712,CHAT);check(a.affinity==11,"unrepaired third option");
        sign(c,712,REPAIR_JOB);move(c,a.job.target);
        for(int j=0;j<12;j++){c.time+=PER_HOUR;c.household.hour(c);}
        check(a.job.finish(),"repair not worked");
        days(c,1);move(c,c.household.place(c,2));sign(c,712,PROCEED);
        check(a.fixed&&a.affinity==14,"repair unrecorded");

        for(int closed:new int[]{CLOSED,FORMER}){
            c=contact(0,closed,6);a=c.household.people[0];
            check(!has(c,710,CHAT)&&!has(c,710,LETTER),"closed correspondence");
            c.command("council",710,Council.seal(710,Courtship.revision(c,0),CHAT));
            check(a.affinity==6,"reopened closed correspondence");
        }
        c=contact(0,OPEN,12);sign(c,710,CHAT);days(c,3);sign(c,710,CHAT);
        check(c.household.fondness(0)==13,"open friendship cap");
        c=contact(0,FRIEND,9);a=c.household.people[0];a.ashesDay=c.day()-27;
        sign(c,710,CHAT);sign(c,710,LETTER);check(a.affinity==9,"ashes");
        days(c,3);sign(c,710,CHAT);check(a.affinity==10,"ashes never cooled");
    }
    private static void dates(){
        for(int action:new int[]{FRIENDSHIP,LET_GO,TELL}){
            Campaign c=contact(0,action==LET_GO?CONSENT:OPEN,15);var a=c.household.people[0];
            a.lastContact=c.day()-41;
            if(action==TELL){
                var b=c.household.people[1];
                b.met=1;b.choice=1;b.jobs=2;b.change(15);b.lastContact=c.day()-41;
            }
            sign(c,710,action);
            var other=c.household.people[action==TELL?1:0];
            check(a.lastContact==c.day()&&other.friend()&&other.lastContact==c.day(),"old contact after "+action);
            days(c,41);check(other.affinity==15,"premature decay "+action);
            days(c,1);check(other.affinity==14,"no decay "+action);
        }
        Campaign c=contact(0,OPEN,12);var a=c.household.people[0];
        a.jobs=a.choice=a.disputed=0;
        sign(c,710,ACCEPT);days(c,42);
        check(a.affinity==12&&!a.job.finish(),"away on an errand");
        move(c,a.job.target);sign(c,710,PROCEED);
        move(c,a.job.target);sign(c,710,PROCEED);
        check(a.job.finish(),"return still due");days(c,14);
        check(a.affinity==11,"finished assignment forgave absence forever");
    }
    private static Campaign marriage(int i){
        Campaign c=contact(i,CONSENT,16);
        sign(c,710+i,ENGAGE);sign(c,720,2);sign(c,720,9);
        days(c,14);move(c,c.household.venue());sign(c,720,12);
        days(c,1);move(c,c.household.place(c,i));
        check(c.household.married(i)&&c.household.active(),"marriage "+i);return c;
    }
    private static void politics(int i,int page,int action,boolean nearby){
        Campaign c=marriage(i);var h=c.household;
        int homeSide=(i+3)%8;
        if(page==740){
            c.career.realm=homeSide;c.career.rank=4;c.gear.color=homeSide;
            c.domain.war(homeSide,i,true);
            FamilyLife.pass(c,i,c.day()+28);
        }else if(page==741){
            int parent=PARENT[i];
            c.compact.absentUntil(c,parent,Compact.RETIRED,-1);
            c.sites.get(1).lord=HOLDER;
        }else{
            c.career.realm=c.gear.color=CROWN;c.career.rank=7;
            c.sites.get(0).lord=HOLDER;c.sites.get(0).faction=CROWN;
        }
        h.observe(c);
        int place=h.place(c,i);move(c,nearby?place:(place+5)%48);
        var event=Council.page(c,page);var selected=option(c,page,action);
        check(event.speaker()==(nearby?24+i:-1),"question voice "+i+"/"+page);
        String prefix=page==740?"flag":page==741?"kin":"crown";
        String key=prefix+(char)('A'+action-1);
        String question=FamilyWords.at(c,i,page==741?FamilyLife.kinKey(c,i):prefix),answer=FamilyWords.get(i,key);
        check(!question.isBlank()&&!answer.isBlank()&&String.join("",event.lines()).contains(question),"missing text");
        int gold=c.gold,total=h.history().size(),affinity=h.affinity;
        int delta=switch(page){case 740->new int[]{0,-1,1,0}[action];case 741->new int[]{0,2,1,-3}[action];default->new int[]{0,1,2,-4}[action];};
        sign(c,page,action);
        check(h.affinity==affinity+delta&&c.gold==gold-(page==741&&action==2?120:0),"cost "+key);
        check(Council.page(c,page)==null&&h.history().size()==total+1,"repeated event or extra letter "+key);
        var message=h.history().get(0);
        check(message.who()==i&&message.words().length()<=600&&message.words().contains(question)&&
            message.words().contains(selected.label())&&message.words().contains(answer),"incomplete household memory "+key+" "+message);
        var a=h.people[i];
        check(a.line.equals(key)&&a.site==c.here&&a.day==c.day()&&a.speaker==(nearby?0:2),"wrong reply "+key);
        check(c.message.contains(answer),"no acknowledgement "+key);
        var visible=String.join("",Council.page(c,710+i).lines());
        check(visible.contains(answer)&& (nearby?visible.contains(name(i)+"：“"+answer+"”"):visible.contains(name(i)+court("的信")+"：“"+answer+"”")),"wrong person or message "+visible);
        if(page==742)check(h.table.crownChoice==action&&h.counsellor==(action==1),"coronation");
        if(page==741&&action==1)check(h.table.kinSite==1&&h.kinship==i+1,"no lodging");
        c=save(c);h=c.household;
        h.observe(c);
        check(h.history().contains(message)&&Council.page(c,page)==null&&h.people[i].line.equals(key),"lost reply on reload");
        check(page!=741||action!=1||h.table.kinSite==1&&FamilyLife.parentSite(c,i)==1,"parent address on reload");
        replies++;
    }
    private static void household(){
        Campaign c=marriage(0);var h=c.household;var p=lord(c,0);
        p.count=10;c.war.nations[0].ruler=1;h.observe(c);
        check(FamilyLife.inOffice(c,0)&&Council.page(c,741)==null,"a change of ruler turned an army commander into a retiree");
        p.count=0;h.observe(c);
        check(FamilyLife.inOffice(c,0)&&Council.page(c,741)==null,"replenishing a command");
        p.count=8;p.faction=CROWN;c.career.realm=CROWN;c.career.rank=6;c.sites.get(1).lord=HOLDER;
        for(var s:c.sites)if(s.faction==0)s.faction=CROWN;
        h.observe(c);check(Council.page(c,741)==null,"recruited relative");
        p.faction=0;h.observe(c);
        check(option(c,741,1).blocked().equals(SIGNED.slot(10541,"FamilyLife","string","他")+SIGNED.text("FamilyLife","身边还有残部"))&&option(c,741,2).available(),"remnants of a fallen realm");
        p.count=0;h.observe(c);
        var order=option(c,741,1);
        check(order.available(),"former lord lacks reception");
        p.faction=CROWN;int money=c.gold;
        check(Council.page(c,741)==null&&Council.entries(c,4).stream().noneMatch(e->e.id()==741),"stale regency page");
        c.command("council",741,order.packet());
        check(c.gold==money&&h.kinship==0,"changed parent accepted stale hospitality");
        h.observe(c);check((h.flags&KIN)==0,"stale family alert");
        for(int state:new int[]{Compact.HOUSE,Compact.PRISON,Compact.EXILE}){
            c=marriage(0);c.sites.get(1).lord=HOLDER;c.compact.absentUntil(c,0,state,20);
            c.household.observe(c);
            check(!option(c,741,1).available()&&option(c,741,2).available(),"confined parent "+state);
            sign(c,741,2);
        }
        c=marriage(0);h=c.household;
        c.compact.absentUntil(c,0,Compact.RETIRED,-1);h.observe(c);
        check(!option(c,741,1).available()&&h.kinship==0,"retiree without lodging");
        c.sites.get(1).lord=HOLDER;
        c.domain.siege=1;
        check(!option(c,741,1).available(),"besieged home");
        c.domain.siege=-1;
        var invite=option(c,741,1);
        check(invite.available()&&invite.hint().contains(c.sites.get(1).name),"normal invitation after siege");
        c.sites.get(1).lord=0;
        c.sites.get(4).lord=HOLDER;
        var moved=option(c,741,1);
        check(moved.available()&&moved.packet()!=invite.packet()&&moved.hint().contains(c.sites.get(4).name),
            "old invitation followed a different household");
        int before=h.affinity;
        c.command("council",741,invite.packet());
        check(h.kinship==0&&h.affinity==before&&h.table.kinSite==-1,"changed house accepted stale invitation");
        c.compact.absentUntil(c,0,Compact.HOUSE,3);
        check(option(c,741,2).available(),"even money blocked during house arrest");
        c.command("council",741,moved.packet());
        check(h.kinship==0&&h.affinity==before&&h.table.kinSite==-1,"confined relative appeared at home");
        var send=option(c,741,2);
        c.compact.absentUntil(c,0,Compact.RETIRED,-1);
        check(option(c,741,2).packet()!=send.packet(),"changed detention status retained order");
        int beforeGold=c.gold;
        c.command("council",741,send.packet());
        check(h.kinship==0&&h.affinity==before&&c.gold==beforeGold,"obsolete money order accepted");
        sign(c,741,1);check(h.table.kinSite==4,"destination ignored");
        h=save(c).household;check(h.table.kinSite==4,"invitation lost on reload");
        c=marriage(0);h=c.household;
        c.career.realm=CROWN;c.career.rank=7;c.compact.decrees.route=4;c.compact.decrees.inherited=0;
        for(var settlement:c.sites)if(settlement.faction==0){settlement.faction=CROWN;settlement.lord=HOLDER;}
        lord(c,0).faction=CROWN;c.compact.absentUntil(c,0,Compact.RETIRED,-1);
        h.observe(c);
        check(FamilyLife.kinKey(c,0).equals("kinrest")&&option(c,741,1).available(),"voluntary succession mistaken for recruitment");
        sign(c,741,1);
        check(h.table.kinSite==FamilyTable.home(c,h)&&c.sites.get(h.table.kinSite).town,"town preference");
        c=marriage(0);h=c.household;
        c.compact.absentUntil(c,0,Compact.RETIRED,-1);h.observe(c);
        check(Council.page(c,741)!=null,"retirement did not trigger");
        c.compact.ruler(c,0,0);
        check(FamilyLife.inOffice(c,0)&&Council.page(c,741)==null,"restored ruler still awaiting lodging");
        h.observe(c);check(!h.displaced&&(h.flags&KIN)==0,"restoration did not clear old offer");
        c=marriage(0);h=c.household;
        c.career.realm=CROWN;c.career.rank=7;
        h.affinity=9;h.observe(c);int lines=h.history().size();
        sign(c,742,3);
        check(h.separated==c.day()&&h.apartUntil==c.day()+28&&h.affinity==5&&h.table.crownChoice==3&&
            h.history().size()==lines+1&&h.people[0].line.equals("crownC"),"separation lost or substituted a second automatic letter");
        save(c);
    }
    public static void main(String[] args)throws Exception{
        try{
            var cls=Class.forName("com.google.gson.Gson");gson=cls.getConstructor().newInstance();
            encode=cls.getMethod("toJson",Object.class);decode=cls.getMethod("fromJson",String.class,Class.class);
        }catch(ClassNotFoundException ignored){System.out.println("Gson unavailable");}
        remedy();dates();household();
        for(int i=0;i<COUNT;i++){
            friends(i);consent(i);
            for(int page=740;page<=742;page++)for(int choice=1;choice<=3;choice++){
                politics(i,page,choice,true);politics(i,page,choice,false);
            }
        }
        check(replies==144,"missing family decisions");
        System.out.println("LONG_CONTACT_OK checks="+checks+" decisions="+orders+" replies="+replies+" saves="+saves);
    }
}

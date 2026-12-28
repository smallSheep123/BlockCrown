package cn.blockcrown.sim;

import java.util.Arrays;
import java.util.List;

import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Household.YEAR;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.FamilyTableChecks.at;
import static cn.blockcrown.sim.FamilyTableChecks.baby;
import static cn.blockcrown.sim.FamilyTableChecks.wed;

/**
 * Only prepare the family and the calendar. Decisions use the book's actual
 * numbered pages, dated packets, review, receipts and recorded history. Tick
 * the household daily, without unrelated AI sieges changing the control town.
 */
public final class FamilyFreedomChecks {
    private FamilyFreedomChecks(){}
    private static final int SEAT=1,VILLAGE=0,PORT=4;
    private static final int[] TOP={GROWTH,YOUNGER},SCHOOL={758,759},ROAD={760,761},WORK={762,763};
    private static final int[] SUBJECT={3,3,2,3,1,1,1,2};
    private static final String[] JOB={"",SideWords.TRADE_ONE,SideWords.TRADE_TWO,SideWords.TRADE_THREE};
    private static int checks,orders,loads,histories,stale,teachers,benefits;
    private static void test(boolean ok,String reason){
        if(!ok)throw new AssertionError(reason);
        checks++;
    }
    private static FamilyGrowth.Child kid(Campaign c,int n){return c.household.growth.children[n];}
    private static Campaign family(int mother,int count){
        Campaign c=wed(mother);
        for(int i=0;i<count;i++)baby(c,i,count-1-i);
        test(c.household.valid(c)&&c.compact.decrees.seat(c)==SEAT,"household setup");
        return c;
    }
    private static Campaign reload(Campaign c){
        test(c.tales.validSeats(c)&&c.household.valid(c),"bad pre-save on day "+c.day());
        Campaign restored=FamilyTableChecks.save(c);
        if(restored!=c){
            loads++;
            test(restored.household!=c.household&&restored.tales.validSeats(restored),"not a separate copy");
            test(Council.entries(c,Council.KINSHIP).equals(Council.entries(restored,Council.KINSHIP)),"changed register");
            test(Council.entries(c,Council.HOMES).equals(Council.entries(restored,Council.HOMES)),"changed register");
        }
        return restored;
    }
    private static void days(Campaign c,int days){
        test(days>=0,"date reversed");
        for(int i=0;i<days;i++){
            c.time+=PER_DAY;
            c.household.day(c);
            test(c.household.valid(c),"invalid household on day "+c.day());
        }
    }
    private static void age(Campaign c,int n,int years){
        days(c,c.household.births[n]+years*YEAR-c.day());
    }
    private static List<Integer> state(Campaign c,int n){
        var k=kid(c,n);
        return List.of(k.given,k.craft,k.tutor,k.studied,k.decided,k.trade,k.job,k.post,k.posted,
            k.heard?1:0,k.close,k.care,k.defeat,k.homeStudy?1:0,k.trip,k.letter,k.farewell,
            k.visit,k.waitTo,k.delayed?1:0,k.sealTo,k.beside?1:0);
    }
    private static Council.Sheet sheet(Campaign c,int id){
        var s=Council.page(c,id);
        test(s!=null,"missing page "+id+" on day "+c.day());
        String text=String.join("\n",s.lines());
        test(!text.contains("{")&&!text.contains("}"),"unfilled context on "+id);
        return s;
    }
    private static Stories.Option find(Campaign c,int id,int action){
        Stories.Option result=null;
        for(var o:sheet(c,id).options())if((o.packet()&31)==action){
            test(result==null,"duplicate action "+action+" on "+id);
            result=o;
        }
        return result;
    }
    private static Stories.Option choice(Campaign c,int id,int action){
        var answer=find(c,id,action);
        test(answer!=null,"no choice "+id+"/"+action+" on "+c.day());
        return answer;
    }
    private static Stories.Option offered(Campaign c,int id,int action){
        var answer=choice(c,id,action);
        test(answer.available()&&!answer.label().isBlank(),"blocked "+id+"/"+action+" "+answer.blocked());
        var preview=FamilyPages.review(c,id,answer);
        test(preview!=null&&!preview.isEmpty()&&!String.join("",preview).contains("{"),"incomplete review");
        return answer;
    }
    private static void reject(Campaign c,int id,Stories.Option ticket){
        var first=state(c,0);var second=state(c,1);
        var h=c.household;var g=h.growth;var nation=c.war.nations[CROWN];
        int version=h.version,coins=c.gold,keeper=g.keeper,handovers=g.handovers,
            authority=nation.authority,discord=nation.discord;
        var memory=List.copyOf(h.history());
        c.command("council",id,ticket.packet());
        test(h.version==version&&first.equals(state(c,0))&&second.equals(state(c,1))&&c.gold==coins&&
            keeper==g.keeper&&handovers==g.handovers&&nation.authority==authority&&discord==nation.discord&&
            memory.equals(h.history()),"unauthorized action "+id+"/"+(ticket.packet()&31));
        stale++;
    }
    private static void blocked(Campaign c,int id,int action){
        var option=choice(c,id,action);
        test(!option.available()&&!option.blocked().isBlank(),"unexplained lock "+id+"/"+action);
        reject(c,id,option);
    }
    private static Council.Sheet commit(Campaign c,int id,int action){
        var option=offered(c,id,action);
        int owner=id==SEAL?(action==7?c.household.growth.keeper:(action-1)/3):FamilyGrowth.child(id);
        int version=c.household.version;
        var sibling=state(c,1-owner);
        Campaign before=reload(c);
        c.command("council",id,option.packet());
        test(c.household.version>version&&c.household.valid(c),"ignored "+id+"/"+action+" "+c.message);
        test(sibling.equals(state(c,1-owner)),"sibling changed on "+id+"/"+action);
        String answer=c.message;
        test(!answer.isBlank()&&!answer.contains("{")&&answer.equals(c.household.history().get(0).words()),"not recorded");
        var entry=c.chronicle.pages.get(0);
        test(entry.answerRole==Chronicle.CHOICE&&entry.answer.equals(option.label())&&answer.equals(entry.detail),
            "wrong chronicle entry "+id+"/"+action);
        Campaign after=reload(c);
        Council.Sheet receipt=null;
        if(before!=c){
            receipt=FamilyPages.response(before,after,id,option);
            test(receipt!=null&&answer.equals(String.join("\n",receipt.lines())),"missing receipt "+id+"/"+action);
            if(id!=SEAL){
                int other=FamilyGrowth.page(1-owner,FamilyGrowth.topic(id));
                test(FamilyPages.response(before,after,other,option)==null,"sibling claimed receipt");
            }
            histories++;
        }
        reject(c,id,option);
        orders++;
        return receipt;
    }

    private static void passive(){
        for(int mother:new int[]{0,3,5}){
            Campaign c=family(mother,1);
            var blank=state(c,0);int cash=c.gold;
            for(int age:new int[]{8,9,12,13,14,15,16,25}){
                age(c,0,age);
                c=reload(c);
                int count=age<9?1:age<14?2:age<16?3:4;
                int[] topics={TOP[0],SCHOOL[0],ROAD[0],WORK[0]};
                int[] open=Arrays.copyOf(topics,count);
                boolean withChild=age>=9&&ChildResidence.present(c,c.household,0);
                if(withChild){open=Arrays.copyOf(open,count+1);open[count]=764;}
                test((Council.page(c,764)!=null)==withChild,"conversation away from home");
                test(Arrays.stream(sheet(c,TOP[0]).options()).noneMatch(o->(o.packet()&31)>=12&&(o.packet()&31)<=14),
                    "an age triggered an incident without a question");
                int version=c.household.version,clock=c.time;
                var entries=Council.entries(c,Council.HOMES);
                test(entries.stream().filter(e->childRoot(e.id())==TOP[0]).count()==1,"duplicate register rows");
                for(int j=0;j<topics.length;j++){
                    int id=topics[j];
                    test(Arrays.equals(childTabs(c,id),open)&&childRoot(id)==TOP[0],"tab set "+age);
                    test((Council.page(c,id)!=null)==(j<count),"unknown or premature page "+id);
                    test(Council.page(c,FamilyGrowth.page(1,j))==null,"unborn sibling");
                    if(j<count)for(var o:sheet(c,id).options())FamilyPages.review(c,id,o);
                }
                test(Council.page(c,SEAL)==null&&childTabs(c,TOP[1]).length==0,"premature appointment");
                if(age>=9)for(int skill=1;skill<=3;skill++)offered(c,SCHOOL[0],8+skill);
                if(age>=14)test(sheet(c,ROAD[0]).options().length==0,"invented trip");
                if(age>=16){
                    for(int trade=1;trade<=3;trade++)offered(c,WORK[0],21+trade);
                    test(find(c,WORK[0],18)==null&&find(c,WORK[0],19)==null,"trained without a lesson");
                    test(KinPortrait.of(c,0).craft()==0,"invented occupation");
                }
                test(c.time==clock&&version==c.household.version&&cash==c.gold&&state(c,0).equals(blank),
                    "silence or reading the book made a choice at "+age);
            }
        }
    }
    private static void talk(Campaign c,int k,int action){
        var line=Arrays.stream(c.tales.scene(c,k).options()).filter(o->o.code()==action).findFirst().orElseThrow();
        test(line.available(),"traveller unavailable "+k+" "+line.blocked());
        c.command("talk",k,Tales.token(c.tales.links[k],action));
    }
    private static void invite(Campaign c,int k){
        var p=Roadfolk.ALL[k];
        at(c,p.home());c.cargo[p.good()]=p.amount();
        talk(c,k,Tales.VILLAGE);at(c,p.refuge());talk(c,k,Tales.PROOF);
        talk(c,k,Tales.PUBLIC);talk(c,k,Tales.INVITE);
        test(c.tales.with(k)&&c.tales.validSeats(c),"did not join "+k);
    }
    private static void mentors(){
        for(int[] group:new int[][]{{4,5,6},{2,7},{0,1,3}}){
            Campaign team=family(3,1);
            age(team,0,9);
            for(int t:group)invite(team,t);
            at(team,SEAT);
            for(int t:group){
                Campaign c=reload(team);
                if(c==team){
                    c=family(3,1);age(c,0,9);
                    for(int p:group)invite(c,p);
                    at(c,SEAT);
                }
                int subject=SUBJECT[t],id=SCHOOL[0],action=22+t;
                var choice=offered(c,id,action);
                var review=FamilyPages.review(c,id,choice);
                test(review.get(0).contains(Roadfolk.ALL[t].name())&&review.get(1).contains(FamilyGrowth.CRAFT[subject]),
                    "wrong instructor in preview "+t);
                test(choice.label().equals(SideWords.ASK_VISIT.replace(FamilyText.TUTOR,Roadfolk.ALL[t].name())
                    .replace(FamilyText.CRAFT,FamilyGrowth.CRAFT[subject])),"wrong school option "+t);
                talk(c,t,Tales.PART);reject(c,id,choice);
                test(find(c,id,action)==null,"absent teacher listed");
                talk(c,t,Tales.INVITE);
                int money=c.gold;
                var receipt=commit(c,id,action);
                var k=kid(c,0);
                test(k.tutor==t+1&&k.studied==c.day()&&k.craft==subject&&k.trade==0&&k.job==0&&money==c.gold,
                    "lost selected teacher "+t);
                if(receipt!=null)test(receipt.speaker()==t&&c.message.contains(Roadfolk.ALL[t].name()),"wrong live teacher "+t);
                talk(c,t,Tales.PART);c=reload(c);
                test(kid(c,0).tutor==t+1&&Arrays.stream(sheet(c,id).lines()).anyMatch(l->l.equals(
                    BookRows.line(SideWords.TEACHER_TITLE,Roadfolk.ALL[t].name()))),"teacher replaced after departure "+t);
                teachers++;
            }
        }
    }

    private static void siblings(){
        Campaign c=family(3,2);
        age(c,1,14);
        int balance=c.gold;
        var a=offered(c,SCHOOL[0],9);
        var b=offered(c,SCHOOL[1],10);
        reject(c,SCHOOL[1],a);reject(c,SCHOOL[0],b);
        commit(c,SCHOOL[1],10);blocked(c,ROAD[1],30);
        commit(c,SCHOOL[0],9);blocked(c,ROAD[0],15);
        test(c.gold==balance-120&&kid(c,0).craft==1&&kid(c,1).craft==2&&
            kid(c,0).tutor==-1&&kid(c,1).tutor==-1,"different studies");
        days(c,1);
        commit(c,ROAD[0],15);commit(c,ROAD[1],30);
        int depart=c.day();
        c=reload(c);
        test(kid(c,0).travelling(c.day())&&!kid(c,1).travelling(c.day())&&kid(c,1).homeStudy,"directions swapped");
        days(c,27);
        test(kid(c,0).letter==0&&kid(c,1).letter==0,"premature letter");
        days(c,1);c=reload(c);
        test(kid(c,0).letter==depart+28&&kid(c,0).travelling(c.day())&&kid(c,1).letter==0,"letter assigned to wrong child");
        test(c.household.history().get(0).title().contains(c.household.growth.title(c,c.household,0)),"anonymous letter");
        int records=c.household.history().size();
        days(c,1);
        test(!kid(c,0).travelling(c.day())&&records==c.household.history().size(),"return or duplicate letter");
        offered(c,ROAD[1],16);
        age(c,1,16);
        commit(c,WORK[1],19);commit(c,WORK[0],18);
        int jobDay=c.day();
        test(c.gold==balance-240&&kid(c,0).job==jobDay+1&&kid(c,1).job==jobDay+28,"separate start dates");
        days(c,1);
        test(kid(c,0).working(c.day())&&!kid(c,1).working(c.day()),"early employment");
        days(c,27);c=reload(c);
        test(kid(c,1).working(c.day())&&kid(c,1).homeStudy&&kid(c,1).letter==0&&kid(c,0).letter==depart+28,"home student travelled");
        days(c,YEAR);
        test(offered(c,SEAL,1).label().contains(c.household.growth.title(c,c.household,0))&&
            offered(c,SEAL,4).label().contains(c.household.growth.title(c,c.household,1)),"royal candidate");
        var oldFirst=offered(c,SEAL,1);
        var futureJob=offered(c,WORK[1],22);
        commit(c,SEAL,4);
        reject(c,SEAL,oldFirst);reject(c,WORK[1],futureJob);
        blocked(c,WORK[1],22);blocked(c,WORK[1],25);
        test(c.household.growth.keeper==1,"wrong royal holder");
        var recall=offered(c,SEAL,7);
        reject(c,TOP[0],recall);reject(c,SEAL,offered(c,TOP[0],7));
        commit(c,WORK[0],24);
        test(c.household.growth.keeper==1&&kid(c,1).trade==2,"other child's job recalled seal");
        commit(c,SEAL,7);
        days(c,1);
        commit(c,SEAL,4);reject(c,SEAL,recall);
        c=reload(c);
        test(c.household.growth.keeper==1&&c.household.growth.handovers==2,"old recall applied to new appointment");
    }

    private static void changeOfMind(){
        Campaign c=family(3,1);age(c,0,16);
        commit(c,SCHOOL[0],11);days(c,1);
        commit(c,ROAD[0],30);blocked(c,ROAD[0],16);
        days(c,1);
        var plan=offered(c,WORK[0],18);
        commit(c,ROAD[0],16);reject(c,WORK[0],plan);
        int travel=c.day();
        for(int i=0;i<=28;i++){
            test(kid(c,0).travelling(c.day())&&!kid(c,0).homeStudy&&sheet(c,WORK[0]).options().length==0,
                "work from the road");
            days(c,1);
        }
        c=reload(c);
        test(kid(c,0).letter==travel+28&&!kid(c,0).travelling(c.day()),"no return from late trip");
        commit(c,WORK[0],19);
        test(kid(c,0).trade==3,"returned pupil lost trade");
    }
    private record Effect(int loyalty,int recruits,int logs,int iron){
        static Effect read(Campaign c,int id){
            var s=c.sites.get(id);
            return new Effect(c.war.loyalty(id),s.recruits,s.stock[2],s.stock[5]);
        }
        Effect plus(int trade){
            return new Effect(loyalty+(trade==1?1:0),recruits+(trade==2?1:0),logs+(trade==3?2:0),iron+(trade==3?1:0));
        }
    }
    private static void prepare(Campaign c,int id){
        var s=c.sites.get(id);
        c.war.allegiance(id,40-c.war.loyalty(id));
        s.recruits=1;s.stock[2]=2;s.stock[5]=1;
    }
    private static void settlement(Campaign c,int site,int trade,int wait){
        Effect before=Effect.read(c,site),home=Effect.read(c,SEAT);
        int balance=c.gold;
        days(c,wait-1);
        test(Effect.read(c,site).equals(before),"early settlement "+trade);
        days(c,1);
        test(Effect.read(c,site).equals(before.plus(trade))&&Effect.read(c,SEAT).equals(home)&&balance==c.gold,
            "incorrect settlement "+trade+" on "+c.day()+" at "+site+" "+Effect.read(c,site)+" after "+before);
        if(trade!=0)benefits++;
    }
    private static void occupation(int trade){
        Campaign c=family(3,1);
        age(c,0,16);
        invite(c,0);at(c,SEAT);
        c.gold=0;
        int page=WORK[0],swap=trade%3+1;
        var old=offered(c,page,21+trade);
        reject(c,SCHOOL[0],old);reject(c,page,offered(c,SCHOOL[0],22));
        test(old.label().contains(JOB[trade])&&old.hint().contains(Integer.toString(c.day()+56)),"missing independent start");
        commit(c,page,21+trade);
        int job=c.day()+56;
        test(kid(c,0).craft==0&&kid(c,0).tutor==0&&kid(c,0).vocation()==trade&&kid(c,0).job==job&&c.gold==0,
            "invented schooling or funds");
        test(sheet(c,SCHOOL[0]).options().length==0&&sheet(c,page).options().length==0,"changed direction during training");
        days(c,55);c=reload(c);
        test(!kid(c,0).working(c.day()),"independent work too early");
        days(c,1);
        test(kid(c,0).working(c.day())&&kid(c,0).at()==-1&&KinPortrait.of(c,0).craft()==trade,"no independent worker");
        test(kid(c,0).root==c.here+1&&Arrays.asList(sheet(c,page).lines()).contains(SideWords.SITE_BIND
            .replace(FamilyText.SITE,c.sites.get(c.here).name)),"not marked independent");
        for(int id:new int[]{SEAT,PORT,VILLAGE})prepare(c,id);
        settlement(c,VILLAGE,0,6);
        days(c,1);
        var wrongLocation=offered(c,page,25);
        at(c,VILLAGE);reject(c,page,wrongLocation);
        var appointment=offered(c,page,25);
        test(appointment.label().contains(c.sites.get(VILLAGE).name),"wrong destination");
        commit(c,page,25);
        at(c,SEAT);
        test(kid(c,0).at()==VILLAGE&&kid(c,0).nextPay(c.day())==c.day()+6,"shifted pay day");
        c=reload(c);settlement(c,VILLAGE,trade,6);
        blocked(c,page,25);blocked(c,page,26);blocked(c,page,21+swap);
        days(c,1);
        var release=offered(c,page,26);
        c.domain.conquer(c,VILLAGE,2,4,3);
        test(c.sites.get(VILLAGE).lord!=HOLDER&&!FamilyGrowth.operating(c,VILLAGE),"holding not lost");
        reject(c,page,release);
        test(sheet(c,page).place()==VILLAGE&&Arrays.asList(sheet(c,page).lines()).contains(
            SideWords.INVALID_POST.replace(FamilyText.SITE,c.sites.get(VILLAGE).name)),"not marked suspended");
        c=reload(c);
        var port=Effect.read(c,PORT);
        settlement(c,VILLAGE,0,6);
        test(kid(c,0).at()==VILLAGE&&Effect.read(c,PORT).equals(port)&&c.household.held<0,"fallback posting or custody");
        c.domain.conquer(c,VILLAGE,CROWN,HOLDER,3);
        test(FamilyGrowth.operating(c,VILLAGE),"holding not regained");
        prepare(c,VILLAGE);settlement(c,VILLAGE,trade,7);
        commit(c,page,26);
        at(c,PORT);blocked(c,page,25);
        days(c,6);blocked(c,page,25);
        days(c,1);commit(c,page,25);
        at(c,SEAT);
        test(kid(c,0).at()==PORT,"second assignment");
        days(c,7);
        var prior=Effect.read(c,PORT);
        commit(c,page,21+swap);
        test(kid(c,0).at()==-1&&kid(c,0).trade==swap&&kid(c,0).job==c.day()+56,"trade switch");
        c=reload(c);days(c,55);
        test(Effect.read(c,PORT).equals(prior)&&!kid(c,0).working(c.day()),"old trade kept paying");
        days(c,1);
        at(c,PORT);commit(c,page,25);at(c,SEAT);
        prepare(c,PORT);settlement(c,PORT,swap,6);
        test(kid(c,0).vocation()==swap&&kid(c,0).craft==0&&kid(c,0).tutor==0,"trade rewrote childhood");
        c=reload(c);
        test(c.gold==0&&c.household.growth.handovers==0,"unexpected profit or transfer");
    }
    public static void main(String[] args){
        passive();mentors();siblings();changeOfMind();
        for(int trade=1;trade<=3;trade++)occupation(trade);
        test(teachers==8&&benefits==9,"coverage");
        test(loads==0||histories==orders,"missing signed replies after reload");
        System.out.println("FAMILY_FREEDOM_OK checks="+checks+" decisions="+orders+" rejected="+stale+
            " saves="+loads+" receipts="+histories+" mentors="+teachers+" settlements="+benefits);
    }
}

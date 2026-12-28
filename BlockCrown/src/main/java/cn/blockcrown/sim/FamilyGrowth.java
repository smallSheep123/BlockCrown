package cn.blockcrown.sim;

import java.util.List;
import static cn.blockcrown.sim.Household.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.FamilyPages.*;

/** Childhood belongs to the child, not to the latest marriage. Slots in the
 * old family register never move. Birth order is only an ordering for display. */
final class FamilyGrowth {
    private static final String[] GIVEN={"榛子","云雀","冬麦","早早","晴川","南枝","松果","阿福"};
    private static final String[] OWN={"木叶","小雨","阿朴","七七","穗穗","安生","知了","雪团"};
    static final String[] CRAFT={"未选","算账","骑术","手艺"};
    // The coda can refer to a child who had not been given a name yet.
    // Codes 17/18 are frozen forms of address only, never valid given names.
    static final int ELDEST=17,YOUNGEST=18;
    static String savedName(int v){
        if(v==ELDEST||v==YOUNGEST)return v==ELDEST?"老大":"老二";
        return v==0?"孩子":v<=8?GIVEN[v-1]:OWN[v-9];
    }
    int frozenAddress(Household h,int n){
        return children[n].given!=0?children[n].given:n==byAge(h,0)?ELDEST:YOUNGEST;
    }
    private static final int[] MENTORS={3,3,2,3,1,1,1,2};
    static final int DAILY=0, SCHOOL=1, ROAD=2, LIVELIHOOD=3, CHAT=4;
    private static final int FIRST=758;
    private static final String[] TOPIC={SideWords.DAILY_TAB,SideWords.LEARN_TAB,SideWords.ROAD_TAB,SideWords.WORK_TAB,SideWords.CHAT_TAB};
    private static final String[] JOBS={"",SideWords.TRADE_ONE,SideWords.TRADE_TWO,SideWords.TRADE_THREE};
    static String occupation(int trade){return JOBS[trade];}
    static final int LEARN=1,TROUBLE=2,AWAY=3,ADULT=4,CALL=5;
    static final class Child {
        // Chosen names are 1..8. Adopted children keep a separate list (9..16).
        int given,craft,close,trip,letter,job,visit,waitTo,sealTo;
        int farewell;
        int adoptedAt,care,defeat;
        int moved,root,refuge,escaped;
        boolean hereByChoice;
        // tutor: 0 unknown/none, -1 paid, 1..8 the companion actually chosen.
        // post: 0 independent or legacy, 1..48 a specific holding. Losing
        // control suspends the appointment. No fallback holding is assigned.
        int tutor,studied,trade,post,posted,decided;
        int vocation(){return trade==0?craft:trade;}
        int at(){return post-1;}
        int nextPay(int day){return job+(day-job+1)/7*7+6;}
        int closeToFamily(){
            return close+(Integer.bitCount(care&85)>=2?1:0)+(defeat>0?1:0);
        }
        boolean heard,delayed,beside,homeStudy;
        boolean working(int day){return job>0&&day>=job;}
        // The day after writing home is the earliest that a late apprentice
        // may stand in the doorway and discuss work. Do not stage the meeting
        // while the apprentice is writing from another town.
        int returnDay(){return trip==0?0:trip+29;}
        boolean travelling(int day){return trip>0&&job==0&&(letter==0||day<returnDay());}
        boolean ready(int day){return working(day)&&day>=job+YEAR&&day>=sealTo;}
        boolean valid(Campaign c,Household h,int n){
            int day=c.day();
            if(!ChildResidence.valid(c,h,n,this))return false;
            if(given<0||given>16||craft<0||craft>3||close<0||close>3||trip<0||trip>day||
                letter<0||letter>day||job<0||job>day+56||visit<0||visit>day||
                farewell<0||farewell>3||waitTo<0||waitTo>day+YEAR||sealTo<0||sealTo>day+YEAR)return false;
            if((care&~255)!=0||((care>>>1)&care&85)!=0||defeat<0||defeat>2||
                defeat>0&&(h.table==null||(h.table.kidAsked&(1<<n))==0))return false;
            if(decided<0||decided>day||studied<0||studied>day||tutor< -1||tutor>MENTORS.length||
                tutor!=0&&(craft==0||studied==0)||tutor>0&&MENTORS[tutor-1]!=craft||
                trade<0||trade>3||trade>0&&job==0||job>0&&vocation()==0||
                post<0||post>48||posted<0||posted>day||post>0&&posted==0||
                posted>0&&(!working(day)||posted<job))return false;
            if(adoptedAt!=0&&(adoptedAt!=6&&adoptedAt!=10&&adoptedAt!=14||!adopted(h,n)||years(c,h,n)<adoptedAt))return false;
            if(n>=h.issue)return care==0&&defeat==0&&adoptedAt==0&&given==0&&craft==0&&close==0&&trip==0&&letter==0&&job==0&&
                tutor==0&&studied==0&&post==0&&posted==0&&trade==0&&decided==0&&
                visit==0&&waitTo==0&&sealTo==0&&farewell==0&&!homeStudy&&!heard&&!delayed&&!beside;
            int birth=h.births[n],age=years(c,h,n);
            if(adopted(h,n)?given!=adoptedName(c,h,n):given>8)return false;
            if(studied>0&&(craft==0||studied<birth+9*YEAR||studied>decided||trip>0&&studied>trip))return false;
            if(homeStudy&&(age<14||craft==0||trip>0)||farewell>0&&trip==0||
                trip>0&&(job>0&&(job<=returnDay()||letter==0)||
                        delayed&&waitTo-YEAR>=trip&&(waitTo-YEAR<returnDay()||letter==0)))return false;
            if(craft>0&&age<9||heard&&age<12||trip>0&&(craft==0||trip<birth+14*YEAR)||
                letter>0&&(trip==0||letter<trip+28)||delayed&&age<16||
                (waitTo>0)!=delayed||job>0&&(job<birth+16*YEAR||job<waitTo)||
                visit>0&&(job==0||visit<job)||sealTo>0&&job==0||
                beside&&sealTo==0||close>(heard?1:0)+(trip>0?1:0)+(beside?1:0))return false;
            return true;
        }
    }
    Child[] children={new Child(),new Child()};
    int keeper=-1,lastSeal,handovers;
    boolean rewarded;
    static boolean king(Campaign c){return c.career.rank==7&&c.career.realm==CROWN;}
    static boolean peaceful(Campaign c){
        int side=c.career.realm;
        if(side<0)return true;
        for(int i=0;i<=AMBER;i++)if(i!=side&&c.domain.hostile(side,i))return false;
        return true;
    }
    static int years(Campaign c,Household h,int n){return (c.day()-h.births[n])/YEAR;}
    static boolean adopted(Household h,int n){return (h.adoptions&(1<<n))!=0;}
    static int byAge(Household h,int order){return h.issue==2&&h.births[1]<h.births[0]?1-order:order;}
    static boolean minor(Campaign c,Household h){
        for(int i=0;i<h.issue;i++)if(years(c,h,i)<16)return true;
        return false;
    }
    private static int adoptedName(Campaign c,Household h,int n){
        int age=h.growth.children[n].adoptedAt;
        if(age>0)return FamilyPlanning.candidate(c,h,n,h.mother[n],age);
        int id=Math.floorMod(c.seed+31L*h.births[n]+h.mother[n]*17L+n,8);
        if(n==1&&adopted(h,0)&&adoptedName(c,h,0)==id+9)id=(id+1)%8;
        return id+9;
    }
    void arrived(Campaign c,Household h,int n){
        if(adopted(h,n))children[n].given=adoptedName(c,h,n);
    }
    void restore(Campaign c,Household h){
        if(h.issue<0||h.issue>2||h.births==null||h.births.length!=2||h.mother==null||h.mother.length!=2)return;
        for(int n=0;n<h.issue;n++)if(children[n].given==0)arrived(c,h,n);
    }
    String label(Campaign c,Household h,int n){
        if(n<0||n>=h.issue)return "孩子";
        int v=children[n].given;
        if(v==0&&adopted(h,n))v=adoptedName(c,h,n);
        return savedName(v);
    }
    String title(Campaign c,Household h,int n){
        if(children[n].given==0&&!adopted(h,n))return savedName(frozenAddress(h,n));
        return label(c,h,n);
    }
    int grandchild(Campaign c,Household h,int mother){
        for(int k=0;k<h.issue;k++){
            int n=byAge(h,k),age=years(c,h,n);
            if(h.mother[n]==mother&&age>=4&&age<=12)return n;
        }
        return -1;
    }
    static boolean teaches(Campaign c,int i){
        return i>=0&&i<MENTORS.length&&c.tales.with(i)&&!c.stories.silent(i)&&!c.stories.retired(i);
    }
    static int mentor(Campaign c,int craft){
        for(int i=0;i<MENTORS.length;i++)if(MENTORS[i]==craft&&teaches(c,i))return i;
        return -1;
    }
    static boolean operating(Campaign c,int site){
        return safe(c,site)&&!c.compact.decrees.autonomous(site)&&c.sites.get(site).lord==HOLDER;
    }
    static int page(int n){return n==0?GROWTH:YOUNGER;}
    static int child(int id){
        return id==GROWTH?0:id==YOUNGER?1:id>=FIRST&&id<FIRST+8?(id-FIRST)%2:-1;
    }
    static int page(int n,int topic){return topic==DAILY?page(n):FIRST+2*(topic-1)+n;}
    static int topic(int id){return id<FIRST?DAILY:1+(id-FIRST)/2;}
    static String tab(int id){return child(id)<0?"":TOPIC[topic(id)];}
    static boolean handles(int id){return id==SEAL||child(id)>=0;}
    static int tabs(int age){return age<9?1:age<14?2:age<16?3:4;}
    // The topics are independent. At sixteen even a child who has never
    // studied, travelled or had a name chosen has every topic available.
    int activity(Campaign c,Household h,int n,int topic){
        Child k=children[n];int age=years(c,h,n),day=c.day();
        if(k.travelling(day))return 0;
        return switch(topic){
            case SCHOOL->age>=9&&k.craft==0&&k.job==0?LEARN:0;
            case CHAT->age>=12&&age<16&&!k.heard&&k.refuge==0&&FamilyTalk.available(c,n)&&
                (FamilyTalk.alone(h,n)||(h.mother[n]!=0&&h.mother[n]!=5)||k.studied>0)&&
                (k.adoptedAt==0||day>=h.births[n]+k.adoptedAt*YEAR+28)?TROUBLE:0;
            case ROAD->age>=14&&k.craft!=0&&k.job==0&&k.trip==0?AWAY:0;
            case LIVELIHOOD->age<16||k.waitTo>day?0:k.job==0?ADULT:k.working(day)?CALL:0;
            default->0;
        };
    }
    int stage(Campaign c,Household h,int n){return activity(c,h,n,LIVELIHOOD);}
    boolean unnamed(Household h,int n){return !adopted(h,n)&&children[n].given==0;}
    static String word(String key){
        String text=FamilyWords.get(8,key);
        if(text.isBlank())throw new IllegalStateException("Missing family phrase "+key);
        return text;
    }
    private String line(Campaign c,Household h,int n,int person,String key){
        return FamilyWords.get(person,key).replace("{孩}",title(c,h,n)).replace("{名}",name(h.mother[n]))
            .replace("{岁}",Integer.toString(years(c,h,n))).replace("{业}",CRAFT[skill(h,n)]);
    }
    static String spoken(String who,String speech){return who+"：“"+speech+"”";}
    String out(Campaign c,Household h,int city){
        for(int j=0;j<h.issue;j++){
            int n=byAge(h,j);
            if(city>=0&&children[n].at()==city&&children[n].working(c.day()))return line(c,h,n,8,"grownout");
        }
        return "";
    }
    private void post(Campaign c,Household h,int n,String caption,String body){
        h.remember(c,-1,caption,body);
        c.note(RanksTalk.plus(caption,body));h.version++;
    }
    private void work(Campaign c,Household h,int n,int at){
        Child k=children[n];
        if(!k.working(c.day())||(c.day()-k.job+1)%7!=0||!operating(c,at))return;
        var town=c.sites.get(at);
        switch(k.vocation()){
            case 1->{if(c.war.loyalty(at)<80)c.war.allegiance(at,1);}
            case 2->{if(town.recruits<(town.town?6:9))town.recruits++;}
            case 3->{town.stock[2]+=Math.min(2,town.space(2));town.stock[5]+=Math.min(1,town.space(5));}
        }
    }
    static int lowest(Campaign c){
        int town=-1,low=50;
        for(int j=0;j<c.sites.size();j++){
            if(c.sites.get(j).faction!=CROWN||c.compact.decrees.autonomous(j)||!safe(c,j))continue;
            int loyalty=c.war.loyalty(j);
            if(loyalty<low){town=j;low=loyalty;}
        }
        return town;
    }
    void observe(Campaign c,Household h){
        if(keeper>=0&&!king(c)){keeper=-1;lastSeal=0;h.version++;}
    }
    void day(Campaign c,Household h){
        if(h.issue==0)return;
        int day=c.day();
        for(int n=0;n<h.issue;n++){
            Child k=children[n];
            ChildResidence.clearRefuge(c,h,n);
            int at=k.at();
            if(k.trip>0&&k.letter==0&&day>=k.trip+28){
                k.letter=day;
                if(k.job==0)
                    post(c,h,n,title(c,h,n)+"的信",line(c,h,n,8,"learnt"+k.craft+(k.farewell==0?"":"_"+k.farewell)));
            }
            if(k.job==day){
                post(c,h,n,line(c,h,n,8,"atWork"),workDate(k));
            }
            work(c,h,n,at);
        }
        observe(c,h);
        if(keeper>=0&&day-lastSeal>=28){
            lastSeal=day;
            int site=lowest(c);
            if(site>=0){
                var who=children[keeper];String place=Folio.site(c,site);
                int before=c.war.loyalty(site);c.war.allegiance(site,5);
                post(c,h,keeper,title(c,h,keeper)+"的信",line(c,h,keeper,8,"month"+who.vocation()).replace("{地}",place)+
                    "\n"+word("sealLoyalty").replace("{地}",place).replace("{前}",Integer.toString(before))
                        .replace("{后}",Integer.toString(c.war.loyalty(site))));
            }
        }
    }
    boolean valid(Campaign c,Household h){
        if(children==null||children.length!=2||keeper< -1||keeper>=h.issue||handovers<0||handovers>c.day()||
            rewarded!=(handovers>0)||lastSeal<0||lastSeal>c.day()||(keeper>=0)!=(lastSeal>0))return false;
        for(int n=0;n<2;n++)if(children[n]==null||!children[n].valid(c,h,n))return false;
        return !(children[0].given!=0&&children[0].given==children[1].given)&&
            (keeper<0||rewarded&&king(c)&&children[keeper].working(c.day())&&lastSeal>=children[keeper].job+YEAR);
    }
    void list(Campaign c,Household h,List<Entry> entries){
        for(int k=0;k<h.issue;k++){
            int n=byAge(h,k),age=years(c,h,n);
            String what=age>0?age+" 岁":SideWords.DAILY_TAB;
            entries.add(new Entry(page(n),title(c,h,n),what,c.career.realm,false));
        }
    }
    void listSeal(Campaign c,Household h,List<Entry> entries){
        if(king(c)&&h.issue>0&&(keeper>=0||children[0].job>0||children[1].job>0))
            entries.add(new Entry(SEAL,word("sealPage"),keeper<0?word("vacant"):title(c,h,keeper),CROWN,false));
    }
    int revision(Campaign c,Household h,int id,int base){
        if(id!=CHILDREN&&!handles(id))return base;
        int r=(base*3+h.issue)*5+keeper+1;
        for(int n=0;n<h.issue;n++){
            Child k=children[n];
            r=((r*13+h.mother[n])*31+h.births[n])*19+k.given;
            r=((r*11+k.tutor)*17+k.decided)*53+k.post;
            r=((r*5+k.trade)*97+k.posted)*2+(operating(c,k.at())?1:0);
            r=((r*3+k.defeat)*257+k.care)*17+k.adoptedAt;
            r=((r*5+k.craft)*13+k.trip)*113+k.job;
            r=((r*4+k.farewell)*2+(k.homeStudy?1:0))*113+k.letter;
            r=(((r*5+k.close)*113+k.sealTo)*113+k.waitTo)*29+k.visit;
            r=(r*53+h.place(c,h.mother[n]))*2+(h.present(c,h.mother[n])?1:0);
            r=ChildResidence.version(c,h,n,r);
            r=r*3+(h.married(h.mother[n])?h.table.elder(c,h)?2:1:0);
        }
        if(id==SEAL){
            var crown=c.war.nations[CROWN];
            return ((((r*53+c.compact.decrees.seat(c))*113+lastSeal)*101+crown.authority)*101+crown.discord)*53+lowest(c);
        }
        r=r*997+c.gold;
        for(int i=0;i<MENTORS.length;i++)r=r*3+(teaches(c,i)?1:0);
        return r*2+(operating(c,c.here)?1:0);
    }
    private static String trouble(Campaign c,Household h,int n,boolean letter){
        int parent=h.mother[n];
        if(ChildResidence.held(h,n))return "等"+name(parent)+"平安回来";
        if(c.encounter>=0||c.domain.underArms()||c.mission.active()||c.naval.afloat())return "等战斗或航行结束";
        if(h.growth.children[n].decided==c.day())return SideWords.ACTIVE_DAY;
        if(!letter&&!ChildResidence.present(c,h,n)){
            if(!ChildResidence.follows(h,n))return ChildResidence.why(c,h,n);
            int site=h.place(c,parent);
            if(site<0||!accessible(c,site))return "等家人在安全的地方安顿下来";
            return "去"+Folio.site(c,site)+"见"+name(parent);
        }
        return "";
    }
    private static String workDate(Child k){
        return SideWords.WORKDAY.replace(FamilyText.DAY,Integer.toString(k.job)).replace(FamilyText.ROLE,JOBS[k.vocation()]);
    }
    private static String location(Campaign c,Child k){
        int at=k.at();
        if(!k.working(c.day()))return SideWords.HINT_LATER.replace(FamilyText.DAY,Integer.toString(k.job));
        if(at<0&&k.root!=0)return (accessible(c,k.root-1)?SideWords.SITE_BIND:SideWords.SITE_BROKE)
            .replace(FamilyText.SITE,Folio.site(c,k.root-1));
        return at<0?SideWords.WHEN_ALONE:(operating(c,at)?SideWords.POST_AT:SideWords.INVALID_POST)
            .replace(FamilyText.SITE,Folio.site(c,at));
    }
    private static String benefit(int skill){
        return switch(skill){
            case 1->"每周忠诚提高 1 点，最多升到 80 点。";
            case 2->"每周添 1 名志愿兵，城镇最多 6 人，村庄最多 9 人。";
            case 3->"每周入库 2 份原木、1 份铁锭，仓满为止。";
            default->"";
        };
    }
    private void naming(Folio f,Campaign c,Household h,int n){
        f.line(word("nameLegend"));
        for(int j=0;j<GIVEN.length;j++){
            int number=j+1;
            f.add(number,word("callBtn").replace("{孩}",GIVEN[j]),line(c,h,n,8,"naming"),
                children[1-n].given==number?word("duplicateName"):trouble(c,h,n,true));
        }
    }
    private String consequence(Campaign c,Household h,int n,int delta){
        if(!ChildResidence.follows(h,n)||!h.married(h.mother[n]))return "记入家书";
        if(delta<0&&h.table.elder(c,h))return "长辈照应，相处不变";
        int actual=Math.min(20,Math.max(0,h.affinity+delta))-h.affinity;
        if(actual==0)return "相处不变";
        return "相处"+(actual>0?"增加":"减少")+" 1 点";
    }
    Sheet page(Campaign c,Household h,int id,int r){
        if(id==SEAL)return sealPage(c,h,r);
        int n=child(id);
        if(n<0||n>=h.issue)return null;
        Child k=children[n];
        int parent=h.mother[n],age=years(c,h,n),days=c.day()-h.births[n],view=topic(id);
        if(view==CHAT?!FamilyTalk.available(c,n):view>=tabs(age))return null;
        int task=activity(c,h,n,view);
        if(view==CHAT&&task!=TROUBLE)return FamilyTalk.ask(c,id,0);
        boolean local=ChildResidence.present(c,h,n),held=ChildResidence.held(h,n);
        boolean personal=view==CHAT?FamilyTalk.alone(h,n):!ChildResidence.follows(h,n);
        boolean naming=view==DAILY&&unnamed(h,n);
        String heading=view==CHAT?SideWords.QUERY_SECRET:tab(id);
        int site=ChildResidence.place(c,h,n);
        var f=new Folio(id,r,title(c,h,n),heading,site,c.career.realm,-1);
        if(view!=CHAT){
            f.line(BookRows.line("年纪",age>0?age+" 岁":days+" 天"))
                .line(parent<0?SideWords.ALONE_SELF:BookRows.line("母亲",name(parent)))
                .line(k.travelling(c.day())?word("tripTitle"):BookRows.line(k.post!=0?"做事的地方":"住处",Folio.site(c,site)));
            if(adopted(h,n)){
                if(k.adoptedAt>6)f.line(SideWords.ADOPTED_RECORD.replace(FamilyText.CHILD,title(c,h,n)).replace(FamilyText.YEARS,Integer.toString(k.adoptedAt)));
                else f.line("到家时已经六岁，沿用原来的名字。");
            }
            if(age<9)f.line(SideWords.SELF_NOTICE);
            if(k.craft>0)f.line(BookRows.line("所长",CRAFT[k.craft]));
            if(view==SCHOOL&&k.adoptedAt>0&&task!=LEARN){
                f.line(SideWords.LESS_INK+"    "+ChildNotes.prior(c,h,n));
            }
            if(view==SCHOOL&&k.tutor!=0)f.line(BookRows.line(SideWords.TEACHER_TITLE,
                k.tutor<0?SideWords.LOCAL_TEACHER:Roadfolk.ALL[k.tutor-1].name()));
            if(view==DAILY){
                if(k.closeToFamily()>0&&task!=TROUBLE)f.line(BookRows.line(word("troubleBond"),k.closeToFamily()+" "+SideWords.PLAINPOINT));
                int time=Integer.bitCount(k.care&85),busy=Integer.bitCount(k.care&170);
                if(time>0)f.line(SideWords.REMEMBER_STAY.replace(FamilyText.COUNT,Integer.toString(time)));
                if(busy>0)f.line(SideWords.REMEMBER_BUSY.replace(FamilyText.COUNT,Integer.toString(busy)));
                if(k.job>0)f.line(workDate(k)).line(location(c,k));
                ChildResidence.homeOptions(c,h,n,f);
                if(age>=9&&!k.travelling(c.day())&&k.refuge==0&&!held){
                    if(ChildResidence.follows(h,n)&&h.travelling(parent))f.line(SideWords.COMING_ALONG);
                    else if(site>=0&&accessible(c,site)&&(k.post==0||operating(c,site))){
                        if(h.settledAt(c,site)&&(k.hereByChoice||k.root!=0||h.sharing(c,site,parent)))
                            f.line(SideWords.HOUSE_INNER);
                        else f.line(SideWords.COME_MARKET);
                    }
                }
                if(k.defeat>0&&age>=16&&local&&k.post==0&&!k.travelling(c.day()))
                    f.line(spoken(title(c,h,n),k.defeat==1?SideWords.CHEER_YES:SideWords.CHEER_WAIT));
            }
        }
        boolean canRead=task==LEARN?!held&&c.encounter<0&&!c.mission.active():local;
        if(task>0&&task<CALL&&canRead){
            String key=switch(task){case LEARN->local?"nine":"ninePost";case TROUBLE->"twelve";case AWAY->"fourteen";default->"sixteen";};
            if(task==LEARN&&local&&k.adoptedAt>0)f.line(spoken(title(c,h,n),ChildNotes.plan(c,h,n))).line(SideWords.FLEXIBLE_STUDY);
            else if(task==LEARN&&personal&&age<12)f.line(spoken(title(c,h,n)+(local?"":Household.INCOMING),
                local?SideWords.READ_SCHOOL:SideWords.STUDY_LETTER));
            else if(task==TROUBLE&&personal)f.line(spoken(title(c,h,n),n==0?SideWords.HIDDEN_CANE:SideWords.HIDDEN_BASKET));
            else if(task==LEARN&&age>=12)f.line(spoken(title(c,h,n)+(local?"":Household.INCOMING),
                !local?SideWords.STUDY_LETTER:age>=16?SideWords.TRAIN_ADULT:SideWords.TRAIN_LATE));
            else if(task==AWAY&&(personal||k.homeStudy||age>=16))f.line(spoken(title(c,h,n),
                (k.homeStudy?SideWords.TRAVEL_AFTER:personal?SideWords.SOLO_DIRECT:SideWords.TEEN_FOUR_TRAVEL).replace(FamilyText.CRAFT,CRAFT[k.craft])));
            else if(task==ADULT&&(personal||age>16||k.craft==0||k.studied!=0&&c.day()-k.studied<28||parent==5&&(k.studied<=0||c.day()-k.studied<2*YEAR))){
                if(age>16&&k.trip!=0)f.line(line(c,h,n,8,"grownlate"));
            }else{
                f.actor=local?24+parent:-1;
                f.line(spoken(name(parent)+(local?"":"的信"),line(c,h,n,parent,key)));
            }
        }
        String block=trouble(c,h,n,task==LEARN);
        switch(task){
            case LEARN->{
                for(int t=0;t<MENTORS.length;t++)if(teaches(c,t)){
                    String name=Roadfolk.ALL[t].name();
                    f.add(22+t,SideWords.ASK_VISIT.replace(FamilyText.TUTOR,name)
                        .replace(FamilyText.CRAFT,CRAFT[MENTORS[t]]),word("teachFree").replace("{师}",name),block);
                }
                f.line(SideWords.TRAIN_GAIN);
                for(int j=1;j<=3;j++){
                    f.add(8+j,word("studyBtn"+j),word("learnCost"),block.isEmpty()?missing(c,60):block);
                    f.line(BookRows.line(CRAFT[j],benefit(j))); /* @retired 10358 */
                }
            }
            case AWAY->{
                if(!k.homeStudy)f.add(30,SideWords.STAY_BTN,SideWords.STAY_HINT,block);
                else f.line(SideWords.STAY_LOCAL.replace(FamilyText.CHILD,title(c,h,n)).replace("{业}",CRAFT[k.craft]));
                f.line(word("sendNote"));
                f.add(15,word("sendBtn1"),consequence(c,h,n,1),block)
                    .add(16,word("sendBtn2"),word("writeHint"),block)
                    .add(17,word("sendBtn3"),consequence(c,h,n,-1),block);
            }
            case TROUBLE->{
                if(!canRead)f.line(personal?ChildResidence.why(c,h,n):line(c,h,n,8,"troubleWait"));
                f.line(BookRows.line(word("troubleBond"),k.closeToFamily()+" 点")).line(word("troubleLimit"));
                if(personal)f.add(12,SideWords.HEAR_ONE,SideWords.CHOSE_HOME,block)
                    .add(13,n==0?SideWords.MEND_ONE:SideWords.TEEN_BRING,n==0?SideWords.MEND_HELP:SideWords.TEEN_HINT,block)
                    .add(14,SideWords.OWN_ONE,SideWords.DEAL_SOLO,block);
                else f.add(12,line(c,h,n,parent,"listen"),word("troubleListen"),block)
                 .add(13,line(c,h,n,parent,"amend"),word("troubleMend"),block)
                 .add(14,line(c,h,n,parent,"delegate"),line(c,h,n,8,"troubleWith")+"  "+consequence(c,h,n,-1),block);
            }
            case ADULT->{
                if(canRead){
                    String words=k.craft==0?SideWords.LIFE_READY:k.trip>0?
                        line(c,h,n,8,(k.closeToFamily()>=2?"grown":"cool")+k.craft):
                        k.homeStudy&&k.studied>0&&c.day()-k.studied>=2*YEAR?line(c,h,n,8,"coolHome"+k.craft):
                        SideWords.GROWN_TRADE.replace(FamilyText.CRAFT,CRAFT[k.craft]);
                    f.line(spoken(title(c,h,n),words));
                }
                f.line(SideWords.NOTE_WORK);
                if(k.craft!=0){
                    f.line(BookRows.line(JOBS[k.craft],benefit(k.craft)));
                    f.add(18,word("workBtn1"),word("fundHint"),block.isEmpty()?missing(c,120):block)
                        .add(19,word("workBtn2"),word("payHint"),block);
                }
                offerTrade(c,k,f,block,false);
                if(!k.delayed)f.add(20,word("workBtn3"),word("waitHint"),block);
            }
            case CALL->{
                f.line(BookRows.line("开工", "第 "+k.job+" 日")).line(BookRows.line(SideWords.BREAD_TITLE,JOBS[k.vocation()]));
                f.line(location(c,k));
                if(k.post!=0&&operating(c,k.at())){
                    f.line(benefit(k.vocation()));
                    f.line(BookRows.line("下次帮忙","第 "+k.nextPay(c.day())+" 日"));
                }
                f.add(21,word("visitBtn"),word("repeatLater"),!accessible(c,site)||k.post==0&&held||k.post!=0&&!operating(c,site)?"孩子住处不明或不够安全，眼下暂无法探望":
                    c.here!=site||!FamilyLife.eligible(c)?"前往"+Folio.site(c,site):k.visit>0?Folio.delay(c,k.visit+28):"");
                offerPost(c,h,n,k,f);
            }
            default->{
                if(k.travelling(c.day())){
                    f.line(k.letter>0?word("saveLink"):Folio.delay(c,k.trip+28));
                    f.line(BookRows.line("再议","第 "+k.returnDay()+" 日"));
                    /* @retired 10382 */ /* @retired 10383 */
                }else if(view==LIVELIHOOD&&k.waitTo>c.day())
                    f.line(SideWords.PREPARE_DATE.replace(FamilyText.DAY,Integer.toString(k.waitTo)));
                else if(view==LIVELIHOOD&&k.job>0)f.line(workDate(k));
                else if(view==SCHOOL&&k.craft==0)f.line(SideWords.NO_STUDY);
                else if(view==ROAD&&k.trip!=0)f.line(SideWords.BACK_STUDY.replace(FamilyText.CHILD,title(c,h,n))
                    .replace(FamilyText.CRAFT,CRAFT[k.craft]));
                else if(view==ROAD&&k.craft==0&&k.job==0)f.line(SideWords.AWAY_TRADE);
                else if(view==ROAD&&k.homeStudy)f.line(word("apprentice"));
                else if(view==ROAD&&k.job!=0)f.line(workDate(k));
            }
        }
        if(naming)naming(f,c,h,n);

        return f.sheet();
    }
    private int skill(Household h,int n){
        return children[n].vocation();
    }
    private void offerTrade(Campaign c,Child k,Folio f,String block,boolean working){
        for(int j=1;j<=3;j++){
            if(k.vocation()==j)continue;
            f.add(21+j,SideWords.NEW_POST.replace(FamilyText.ROLE,JOBS[j]),
                working?SideWords.CHANGE_TRADE:SideWords.NEW_POST_HINT.replace(FamilyText.DAY,Integer.toString(c.day()+56)),block);
        }
    }
    private void offerPost(Campaign c,Household h,int n,Child k,Folio f){
        String status=trouble(c,h,n,true);
        if(status.isBlank()&&k.posted>0)status=Folio.delay(c,k.posted+7);
        if(status.isBlank()&&h.growth.keeper==n)status=SideWords.SEAL_LOCK;
        ChildResidence.workOption(c,h,n,f,status);
        if(operating(c,c.here)&&k.at()!=c.here){
            String place=Folio.site(c,c.here);
            f.add(25,SideWords.FIELD_POST.replace(FamilyText.SITE,place),
                SideWords.FIELD_POST_HINT.replace(FamilyText.SITE,place),status);
        }else if(!operating(c,c.here))f.line(SideWords.ASK_TO_POST);
        if(k.post!=0)f.add(26,SideWords.RELEASE_BTN,SideWords.POST_CHANGED,status);
        if(k.post==0)f.line(BookRows.line(JOBS[k.vocation()],benefit(k.vocation()))).line(SideWords.CRAFT_FREE);
        offerTrade(c,k,f,status,true);
    }
    static List<String> preview(Campaign c,int id,int a){
        if(child(id)<0||child(id)>=c.household.issue)return null;
        if(topic(id)==SCHOOL&&a>=22&&a<=29)
            return List.of(BookRows.line(SideWords.TEACHER_TITLE,Roadfolk.ALL[a-22].name()),
                BookRows.line(SideWords.LEARN_TAB,CRAFT[MENTORS[a-22]]));
        if((topic(id)==DAILY||topic(id)==LIVELIHOOD)&&(a==ChildResidence.MOVE||a==ChildResidence.BACK)){
            int n=child(id);var h=c.household;
            String who=h.growth.title(c,h,n);
            String to=topic(id)==LIVELIHOOD?Folio.site(c,c.here):a==ChildResidence.MOVE?Folio.site(c,h.house):
                SideWords.OTHER_HOME.replace(FamilyText.PERSON,name(h.mother[n]));
            return List.of(BookRows.line(who,to),topic(id)==LIVELIHOOD?
                SideWords.SITE_MOVE.replace(FamilyText.SITE,to):a==ChildResidence.MOVE?
                ChildResidence.atHouse(c,h,n)?SideWords.STAY_WITH_INFO:SideWords.COME_HINT:
                SideWords.FOLLOW_HINT.replace(FamilyText.PERSON,name(h.mother[n])));
        }
        if(topic(id)!=LIVELIHOOD)return null;
        if(a==25)return List.of(BookRows.line(SideWords.POST_TITLE,Folio.site(c,c.here)),benefit(c.household.growth.children[child(id)].vocation()));
        if(a>=22&&a<=24)return List.of(SideWords.NEW_SKILL_HINT,SideWords.WORKDAY
            .replace(FamilyText.DAY,Integer.toString(c.day()+56)).replace(FamilyText.ROLE,JOBS[a-21]));
        return null;
    }
    private Sheet sealPage(Campaign c,Household h,int r){
        if(!king(c)||h.issue==0||children[0].job==0&&children[1].job==0)return null;
        int at=c.compact.decrees.seat(c),day=c.day();
        String lock=!safe(c,at)?"王庭须在安全的城镇":at!=c.here?word("atCourt").replace("{地}",Folio.site(c,at)):
            !peaceful(c)?"本国仍在交战":!FamilyLife.eligible(c)||c.naval.afloat()?"先回王庭":"";
        var f=new Folio(SEAL,r,word("sealPage"),keeper<0?word("king"):line(c,h,keeper,8,"keeper"),at,CROWN,-1);
        var realm=c.war.nations[CROWN];
        // Only open the audience if at least one candidate can actually answer.
        // On a small screen the request has to precede the rules and ledger.
        if(keeper<0&&lock.isEmpty()&&h.enacted!=day){
            boolean open=false;
            for(int order=0;order<h.issue;order++){
                int n=byAge(h,order);
                var who=children[n];
                if(!who.ready(day))continue;
                if(!open)f.line(FamilyWords.get(8,"sealroom"));
                String voice=line(c,h,n,8,(open?"secondseal":"seal")+who.vocation());
                f.line(spoken(title(c,h,n),voice));
                open=true;
            }
        }
        f.line(BookRows.line("王庭",Folio.site(c,at))).line(BookRows.line("王权",realm.authority+" 点"))
            .line(BookRows.line("离心",realm.discord+" 点"))
            .line(word("mandate"));
        if(keeper>=0){
            int target=lowest(c);
            return f.line(BookRows.line(word("reviewDate"),"第 "+(lastSeal+28)+" 日"))
                .line(target<0?word("noSealTarget"):word("sealTarget").replace("{地}",Folio.site(c,target)))
                .add(7,word("revokeBtn"),word("recallHint").replace("{值}",Integer.toString(Math.min(5,realm.authority)))).sheet();
        }
        if(!lock.isEmpty())f.line(lock);
        else if(h.enacted==day)f.line(word("waitFamily"));
        else if(!children[0].ready(day)&&!children[1].ready(day))f.line(word("atHome"));
        for(int order=0;order<h.issue;order++){
            int n=byAge(h,order);Child who=children[n];
            if(who.job==0)continue;
            int start=Math.max(who.sealTo,who.job+YEAR);
            String date=line(c,h,n,8,"appointmentDate").replace("{日}",Integer.toString(start));
            String reason=day<start?date:!lock.isEmpty()?lock:
                h.enacted==day?word("waitFamily"):"";
            f.line(BookRows.line(line(c,h,n,8,"atWorkLabel"),Math.max(0,day-who.job)+" 天"));
            if(!who.ready(day))f.line(date);
            int slot=1+n*3;
            f.add(slot,line(c,h,n,8,"giveBtn"),rewarded?line(c,h,n,8,"giveLater"):word("giveFirst"),reason)
             .add(slot+1,line(c,h,n,8,"admitBtn"),word("attendHint"),reason)
             .add(slot+2,line(c,h,n,8,"postponeBtn"),word("postponeHint"),reason);
        }
        return f.sheet();
    }
    private String labelOf(Campaign c,Household h,int id,int action){
        int n=child(id);
        return action<=8?line(c,h,n,8,"naming"):title(c,h,n)+"（"+tab(id)+"）";
    }
    /** No hidden effect on the current marriage from visiting a former partner's child. */
    private void relate(Campaign c,Household h,int n,int delta,boolean covered){
        if(ChildResidence.follows(h,n)&&h.married(h.mother[n])&&(!covered||!h.table.elder(c,h)))h.change(c,delta);
    }
    private static String append(String head,String line){return head.isBlank()?line:head+"\n"+line;}
    /** One audience, one decision. A travelling soldier, a spouse at home and
     * another adult child have not taken part just because they exist in the save.
     * Keep the decree and its effects in the same order in every written record. */
    private static boolean audience(Campaign c){
        int seat=c.compact.decrees.seat(c);
        return seat==c.here&&safe(c,seat)&&FamilyLife.eligible(c)&&!c.naval.afloat();
    }
    /** The preview and the resulting entry must concern the same child. */
    String declaration(Campaign c,Household h,int action){
        int n=action==7?keeper:(action-1)/3;
        if(action<1||action>7||n<0||n>=h.issue)return "";
        if(action==7&&!audience(c))return line(c,h,n,8,"remoteRecall");
        String key=action==7?"recall":switch((action-1)%3){
            case 0->"grant";case 1->"admit";default->"postpone";
        };
        return spoken("你",line(c,h,n,8,key));
    }
    private String handover(Campaign c,Household h,int action){
        String answer=declaration(c,h,action);
        int n=action==7?keeper:(action-1)/3;
        Child k=children[n];String who=title(c,h,n);
        var realm=c.war.nations[CROWN];int old=realm.authority,discord=realm.discord;
        if(action==7){
            keeper=-1;lastSeal=0;
            realm.authority=bound(old-5);
            if(audience(c))answer=append(answer,spoken(who,line(c,h,n,8,k.closeToFamily()>=2?"back":"backcool")));
            return append(answer,BookRows.line("王权",FamilyPages.points(old,-5)));
        }
        if((action-1)%3!=0){
            boolean attend=(action-1)%3==1;
            if(attend&&!k.beside){k.close++;k.beside=true;}
            k.sealTo=c.day()+(attend?YEAR:28);
            answer=append(answer,spoken(who,line(c,h,n,8,attend?"beside":"notyet")));
            return append(answer,
                BookRows.line("再议","第 "+k.sealTo+" 日"));
        }
        keeper=n;lastSeal=c.day();
        int change=rewarded?0:5;
        rewarded=true;
        realm.authority=bound(old+change);
        realm.discord=bound(discord-change);
        // The child's background and reappointment are distinct conversations.
        String key=(handovers>0?"reseal":"acceptseal")+k.vocation();
        String words=line(c,h,n,8,key);
        answer=append(answer,spoken(who,words));
        answer=append(answer,BookRows.line(word("sitting"),who));
        answer=append(answer,BookRows.line("王权",FamilyPages.points(old,change)));
        answer=append(answer,BookRows.line("离心",FamilyPages.points(discord,-change)));
        answer=append(answer,BookRows.line(word("reviewDate"),"第 "+(lastSeal+28)+" 日"));
        handovers++;
        return answer;
    }
    private String decide(Campaign c,Household h,int n,int id,int a){
        int parent=h.mother[n],day=c.day();Child k=children[n];
        if(a>=1&&a<=8){
            k.given=a;String given=label(c,h,n);
            if(years(c,h,n)>0||!ChildResidence.follows(h,n))return word("lateName").replace("{孩}",given);
            boolean local=h.present(c,parent)&&FamilyLife.eligible(c);
            return spoken(name(parent)+(local?"":"的信"),line(c,h,n,parent,local?"named":"namedPost"));
        }
        String who=title(c,h,n);
        if(topic(id)==SCHOOL){
            int teacher=a>=22?a-22:-1;
            k.tutor=teacher<0?-1:teacher+1;k.studied=day;
            k.craft=teacher<0?a-8:MENTORS[teacher];
            boolean local=ChildResidence.present(c,h,n);
            String reaction=ChildNotes.reaction(c,h,n);
            String answer=spoken(who+(local?"":"的信"),!reaction.isBlank()?reaction:years(c,h,n)>=16?
                SideWords.PAID_LATE.replace(FamilyText.CRAFT,CRAFT[k.craft]):
                line(c,h,n,8,(local?"learn":"learnPost")+k.craft));
            if(teacher<0){
                c.gold-=60;answer=append(answer,"交了 60 银学费，还剩 "+c.gold+" 银。");
            }else answer=append(answer,spoken(Roadfolk.ALL[teacher].name(),
                line(c,h,n,teacher,local&&years(c,h,n)<16?"teach":"teachPost")));
            return answer;
        }
        if(a==ChildResidence.MOVE||a==ChildResidence.BACK)return ChildResidence.move(c,h,n,id,a);
        if(a<=14){
            k.heard=true;
            if(FamilyTalk.alone(h,n)){
                if(a!=14)k.close++;
                if(n!=0)return spoken(who,a==12?SideWords.TEEN_EXPLAIN:a==13?SideWords.TEEN_HELP:SideWords.TEEN_SELF);
                return spoken(who,a==12?SideWords.HEAR_ANSWER:a==13?SideWords.MEND_ANSWER:SideWords.OWN_ANSWER);
            }
            if(a==14){
                relate(c,h,n,-1,true);
                return spoken(name(parent),line(c,h,n,parent,"handle"));
            }
            k.close++;
            return spoken(who,line(c,h,n,8,(a==12?"heard":"sorry")+parent));
        }
        if(a<=17){
            k.homeStudy=false;k.trip=day;k.farewell=a-14;
            if(a!=17)k.close++;
            if(a!=16)relate(c,h,n,a==15?1:-1,a==17);
            String words=line(c,h,n,8,"leave"+k.craft+"_"+k.farewell);
            return spoken(who,words);
        }
        if(a==30){k.homeStudy=true;return spoken(who,SideWords.STAY_REPLY);}
        if(a==21){
            String key=k.visit>0?"repeatVisit":"visit";
            k.visit=day;
            return spoken(who,line(c,h,n,8,key+k.vocation()));
        }
        if(a==25||a==26){
            boolean local=ChildResidence.present(c,h,n);
            if(k.root==0)ChildResidence.establish(c,h,n);
            k.post=a==25?c.here+1:0;k.posted=day;
            String answer=a==25?SideWords.APPOINT_SAY.replace(FamilyText.SITE,Folio.site(c,c.here)):SideWords.INDEPENDENT_SAY;
            return append(spoken(who+(local?"":Household.INCOMING),answer),location(c,k));
        }
        if(a>=22&&a<=24){
            boolean local=ChildResidence.present(c,h,n);
            ChildResidence.establish(c,h,n);
            k.trade=a-21;k.job=day+56;k.post=k.posted=k.visit=0;
            String answer=switch(k.trade){
                case 1->SideWords.NEW_POST_ONE;
                case 2->SideWords.NEW_POST_TWO;
                default->SideWords.NEW_POST_THREE;
            };
            return append(spoken(who+(local?"":Household.INCOMING),answer),workDate(k));
        }
        if(a==20){
            k.waitTo=day+YEAR;k.delayed=true;
            return append(spoken(who,line(c,h,n,8,"delay")),"第 "+k.waitTo+" 日起可以再谈。");
        }
        ChildResidence.establish(c,h,n);
        if(a==18)c.gold-=120;
        k.trade=k.craft;k.job=day+(a==18?1:28);
        return append(spoken(who,line(c,h,n,8,a==18?"fund":"free")),
            (a==18?"支付 120 银，还剩 "+c.gold+" 银。":"")+"第 "+k.job+" 日开工。");
    }
    void choose(Campaign c,Household h,int id,int a,String selected){
        String title=id==SEAL?selected:labelOf(c,h,id,a);
        String body=id==SEAL?handover(c,h,a):decide(c,h,child(id),id,a);
        if(id==SEAL){if(a!=7)h.enacted=c.day();}
        else if(a!=21)children[child(id)].decided=c.day();
        h.remember(c,-1,title,body);
        c.message=body;
        c.chronicle.choice(c,0,title,body,selected);
    }
    static Sheet response(Campaign before,Campaign c,int id,Stories.Option choice){
        var old=before.household;var h=c.household;
        if(before.day()!=c.day()||old.version==h.version||h.history().isEmpty())return null;
        var offered=FamilyPages.page(before,id);
        if(offered==null||!choice.available()||!java.util.Arrays.asList(offered.options()).contains(choice))return null;
        int a=choice.packet()&31;
        String caption=id==SEAL?choice.label():old.growth.labelOf(before,old,id,a);
        var memory=h.history().get(0);
        if(memory.day()!=c.day()||memory.who()!=-1||!memory.title().equals(caption)||!memory.words().equals(c.message))return null;
        var signed=c.chronicle.pages.isEmpty()?null:c.chronicle.pages.get(0);
        if(signed==null||signed.day!=c.day()||signed.answerRole!=Chronicle.CHOICE||
            !choice.label().equals(signed.answer)||!memory.words().equals(signed.detail))return null;
        if(id==SEAL){
            String place=memory.site()>=0?Folio.site(c,memory.site())+"，":"";
            return new Sheet(caption,place+"第 "+memory.day()+" 日",memory.words().split("\n"),memory.site(),CROWN,-1,NONE);
        }
        int actor=-1;
        if(a<=8||a==14){
            int parent=h.mother[child(id)];
            if(memory.words().startsWith(name(parent)+"：“")&&h.present(c,parent))actor=24+parent;
        }else if(topic(id)==SCHOOL&&a>=22&&a<=29){
            int teacher=a-22;
            if(teaches(before,teacher)&&teaches(c,teacher))actor=teacher;
        }
        return new Sheet(caption,choice.label(),memory.words().split("\n"),-1,c.career.realm,actor,NONE);
    }
}

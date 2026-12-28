package cn.blockcrown.sim;

import java.lang.reflect.Field;
import java.util.Arrays;
import static cn.blockcrown.sim.Afterword.*;
import static cn.blockcrown.sim.Dominion.*;

/** Small campaign fixtures. All responses go through the current council sheet
 * and the same sealed packets as the map screen. No artificial victories. */
public final class AfterwordChecks {
    private AfterwordChecks(){}
    private static final SignedEdition EDITION=SignedEdition.read("Afterword");
    private static String text(String prior){return EDITION.text("Afterword",prior);}
    // Repeated labels and repeated speech may be revised independently. Only
    // these use their specific numbered occurrence in the signed volume.
    private static String slot(int n,String prior){return EDITION.slot(n,"Afterword","string",prior);}
    private static String q(int n){
        String line=EDITION.original("Afterword",n<100?"Q0"+n:"Q"+n);
        // 全书一审与触发定稿 §7 was applied before the current volumes.
        if(n==45||n==110)line=line.replace("——到。","“到！”");
        else if(n==47)line="赫娅。“到。九把钥匙都在各家手里，我刚问过，一把不少。”";
        else if(n>=38&&n<=53||n==108||n==111){
            if(line.contains("。——到。"))line=line.replace("——到。","“到。")+"”";
        }else if(n==90||n==95||n==102)line=line.replace("主角：","你：");
        else if(n==112)line="三个人的声音，都比从前老了些。";
        return switch(n){
            case 93->slot(6517,line); // ending, not the chronicle
            case 122->slot(6557,line); // last page, not the closing toast
            default->text(line);
        };
    }
    private static String cohortLine(int peer,int status){
        String line=switch(status){
            case 0->"“"+q(29+peer)+"”";case 1->"“"+q(32+peer)+"”";
            case 2->q(113);case 3->q(114);case 4->q(115)+q(35+peer);
            default->throw new AssertionError("unknown cohort state "+status);
        };
        return Cohort.NAME[peer]+"。"+line;
    }
    private static String approvedLabel(String key,int action){
        return switch(key){
            case "主角尾声"->slot(action==7?6577:6569,key);
            case "最后点名"->slot(6586,key);
            case "执剑之臣"->slot(6572,key);
            case "账外之人"->slot(6575,key);
            case "辞去官职"->slot(6582,key);
            default->text(key);
        };
    }
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static Campaign fresh(){
        Campaign c=Campaign.create(143748);c.playerName="旅者";
        check(Council.page(c,ID)==null&&!ending(c).attention()&&ending(c).valid(c),"empty book");return c;
    }
    private static Campaign reload(Campaign c) throws ReflectiveOperationException {
        Class<?> type;
        try{type=Class.forName("com.google.gson.Gson");}catch(ClassNotFoundException e){return c;}
        Object gson=type.getConstructor().newInstance();
        String text=(String)type.getMethod("toJson",Object.class).invoke(gson,c);
        Campaign loaded=(Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(gson,text,Campaign.class);
        check(ending(loaded).valid(loaded)&&lines(loaded).equals(lines(c)),"mid-page save");
        return loaded;
    }
    private static Afterword ending(Campaign c){return c.compact.congress.ending;}
    private static String lines(Campaign c){return String.join("\n",Council.page(c,ID).lines());}
    private static int packet(Campaign c,String label){
        for(var opt:Council.page(c,ID).options())if(opt.label().equals(approvedLabel(label,opt.packet()&31))&&opt.available())return opt.packet();
        return -1;
    }
    private static void press(Campaign c,String label){
        int value=packet(c,label);check(value>=0,label+" unavailable");
        c.command("council",ID,value);
        check(ending(c).valid(c)&&packet(c,label)!=value,"advance "+label);
        String first=lines(c);int fame=c.renown;
        c.command("council",ID,value);
        check(first.equals(lines(c))&&fame==c.renown,"repeat "+label);
    }
    private static void date(Campaign c,int week){
        c.time=(week-1)*7*Campaign.PER_DAY+60;
        ending(c).week(c);check(ending(c).valid(c),"week "+week);
    }
    private static void royal(Campaign c){c.career.rank=7;c.career.realm=CROWN;}
    private static void own(Campaign c,int site,int side){
        var s=c.sites.get(site);s.faction=side;s.lord=side==CROWN?HOLDER:-1;
    }
    private static void proof(Campaign c){
        c.renown=60;
        for(int side=0;side<8;side++){
            c.compact.copy(side);c.compact.trace(side,2);
        }
        for(int f=0;f<3;f++)check(c.compact.publish(c,f),"public hearing "+f);
    }
    private static void stones(Campaign c,int offered,int seized){
        for(int i=0;i<offered+seized;i++){
            own(c,i,CROWN);c.compact.localAid(c,i,20);
            int kind=i<offered?1:2;c.compact.collect(c,i,kind);
            check(c.compact.stone(i)==kind,"stone "+i);
        }
    }
    private static void unification(){
        Campaign c=fresh();royal(c);
        for(int i=0;i<31;i++)own(c,i,CROWN);
        date(c,1);check(ending(c).world()==0,"31 sites");
        own(c,24,4);own(c,30,5);
        for(int i=31;i<=33;i++)own(c,i,CROWN);
        date(c,2);check(ending(c).world()==0,"32 sites, four capitals");
        c.war.pause(c,0,2,28);own(c,24,CROWN);own(c,33,5);
        c.compact.decrees.autonomy(c,14);date(c,2);
        check(ending(c).world()==0,"autonomous site does not count");
        own(c,34,CROWN);stones(c,2,2);c.compact.profit=1;
        date(c,3);
        check(ending(c).title().equals(text("一冠"))&&lines(c).contains(q(71))&&
            !c.war.suspended(0,2)&&Arrays.stream(c.domain.enemies).sum()==0,"ordinary crown and peace");
        c=fresh();
        for(int i=0;i<32;i++)own(c,i,0);
        proof(c);ending(c).signed(c,true,false,5);
        check(ending(c).world()==ONE&&lines(c).contains(q(69)),"AI unification outranks pact");
        c=fresh();royal(c);
        for(int i=0;i<32;i++)own(c,i,CROWN);
        stones(c,1,2);
        c.war.allegiance(4,-31);c.war.allegiance(3,-33);
        c.compact.congress.adopt(3,2);date(c,7);
        check(ending(c).title().equals(slot(6472,"铁冠"))&&lines(c).contains(q(70))&&
            lines(c).contains(q(72))&&c.domain.hostile(0,2),"iron crown");
        date(c,14);check(c.sites.get(3).faction==CROWN,"early revolt");
        date(c,15);date(c,15);
        check(c.sites.get(3).faction==2&&c.sites.get(4).faction==CROWN,"one revolt, according to current law");
        c.compact.congress.adopt(4,CROWN);date(c,23);
        check(c.compact.decrees.autonomous(4),"no foreign claimant");
    }
    private static void fractured(){
        Campaign c=fresh();var a=c.compact.congress.assembly;
        a.failures=1;date(c,64);
        int n=c.log.size();
        check(ending(c).world()==0&&c.message.contains(q(54)),"week 64 stays open");
        date(c,64);check(c.log.size()==n,"week 64 once");
        c.domain.war(0,2,false);c.domain.war(4,5,false);a.failures=2;date(c,65);
        check(ending(c).world()==0,"two wars");
        c.domain.war(0,2,true);date(c,66);
        check(ending(c).world()==BROKEN&&lines(c).contains(q(83)),"three wars after week 64");
        for(int i=0;i<48;i++){
            if(c.sites.get(i).faction==7&&i!=43)own(c,i,6);
            c.war.allegiance(i,-26);
        }
        c.war.allegiance(1,-30);c.war.allegiance(2,-15);
        date(c,73);check(!c.compact.decrees.autonomous(2),"before eight weeks");
        date(c,74);date(c,74);
        check(!c.compact.decrees.autonomous(1)&&c.compact.decrees.autonomous(2)&&
            !c.compact.decrees.autonomous(43),"capitals, lowest loyalty and last site");
        for(int w:new int[]{82,90,98,106})date(c,w);
        int count=0;
        for(int i=0;i<48;i++)if(Realm.PLACES[i].side()==0&&c.compact.decrees.autonomous(i))count++;
        check(count==3,"autonomy cap");
        ending(c).signed(c,false,true,9);
        check(ending(c).world()==BROKEN&&ending(c).sealedWeek()==66,"one formal ending");
    }
    private static void pact() throws ReflectiveOperationException {
        Campaign c=fresh();ending(c).signed(c,false,false,4);
        check(ending(c).world()==0,"regional armistice");
        proof(c);check(c.compact.reveal(c,3,7),"destruction");
        c.compact.copy(7);ending(c).signed(c,true,false,8);
        check(ending(c).world()==NEW&&lines(c).contains(q(79)),"burned copy cannot be restored");
        c=fresh();proof(c);ending(c).signed(c,true,true,5);
        check(ending(c).world()==TRUE&&ending(c).epilogue()==ROLL&&lines(c).contains(q(76)),"complete proof");
        int next=packet(c,"主角尾声");
        c.encounter=0;c.command("council",ID,next);c.encounter=-1;
        c.domain.siege=1;c.command("council",ID,next);c.domain.siege=-1;
        check(next==packet(c,"主角尾声"),"cannot act during combat");
        press(c,"主角尾声");
        check(lines(c).contains(q(104))&&lines(c).contains(q(106)),"anonymous witness");
        c=reload(c);press(c,"最后点名");press(c,"继续上路");
        check(!ending(c).attention()&&Council.page(c,ID).options().length==0&&
            lines(c).contains(q(59))&&lines(c).contains(q(119)+"旅者"+q(120)),"read-only archive");
    }

    private static Field field(Object object,String name)throws ReflectiveOperationException{
        Field f=object.getClass().getDeclaredField(name);f.setAccessible(true);return f;
    }
    private static void recognize(Campaign c,int supporters)throws ReflectiveOperationException{
        var decrees=c.compact.decrees;field(decrees,"acknowledged").setInt(decrees,(1<<supporters)-1);
        check(decrees.recognized()==supporters,"recognition fixture");
    }
    private static void golden() throws ReflectiveOperationException {
        Campaign c=fresh();royal(c);recognize(c,4);ending(c).signed(c,false,true,7);
        check(ending(c).world()==NEW,"fewer than five recognitions");
        c=fresh();royal(c);recognize(c,5);ending(c).signed(c,false,false,7);
        check(ending(c).world()==NEW,"not chair");
        c=fresh();royal(c);recognize(c,5);stones(c,14,6);
        ending(c).signed(c,false,true,5);
        check(ending(c).world()==GOLD&&ending(c).title().equals(text("众石之冠"))&&lines(c).contains(q(66)),"exactly 70%");
        c=fresh();royal(c);recognize(c,5);stones(c,14,6);own(c,0,0);
        ending(c).signed(c,false,true,5);
        check(ending(c).title().equals(text("金穗")),"lost land excluded");
        c=fresh();royal(c);recognize(c,5);stones(c,9,0);
        var d=c.compact.decrees;d.inherited=4;field(d,"keptName").setBoolean(d,true);
        ending(c).signed(c,false,true,5);
        check(ending(c).title().equals(d.name()+text("之冠"))&&lines(c).contains(d.name()+text("重入史册")+q(65)),"inherited kingdom");
        c=fresh();royal(c);recognize(c,5);stones(c,10,0);proof(c);
        ending(c).signed(c,true,true,5);
        check(ending(c).world()==TRUE&&ending(c).epilogue()==CROWNED&&!lines(c).contains(text("众石之冠")),"true pact first");
        press(c,"主角尾声");
        check(lines(c).contains(text("众石之冠"))&&lines(c).contains(q(87))&&lines(c).contains(q(90)),"overlapping royal ending");
    }
    private static void partners(Campaign c,int count)throws ReflectiveOperationException{
        var ledger=(Stories.Progress[])field(c.stories,"ledger").get(c.stories);
        for(int i=0;i<count;i++){
            var p=new Stories.Progress();
            p.completed=4;Arrays.fill(p.pick,1);Arrays.fill(p.date,c.time);
            ledger[i]=p;c.stories.joined(i);
        }
        check(c.stories.valid(c),"partner fixture");
    }
    private static Campaign officer(){
        Campaign c=fresh();c.career.realm=0;c.career.rank=5;
        c.renown=60;c.career.patron=1;return c;
    }
    private static void sword() throws ReflectiveOperationException{
        Campaign c=officer();partners(c,4);
        ending(c).signed(c,false,false,5);press(c,"主角尾声");
        int previous=packet(c,"继续效忠");
        check(previous>=0,"active sovereign");
        c.war.nations[0].ruler=1;
        int prior=c.audience.bonds[1].trust;
        c.command("council",ID,previous);
        check(c.audience.bonds[1].trust==prior&&packet(c,"继续效忠")!=previous,"stale signature");
        check(java.util.Arrays.stream(Council.page(c,ID).options()).anyMatch(o->o.label().equals(text("继续效忠"))&&
            o.hint().equals(text("与")+LORDS[1]+text("的交情增加 3 点"))),"loyalty preview for current sovereign");
        press(c,"继续效忠");
        check(c.audience.bonds[1].trust==prior+3&&lines(c).contains(q(92)),"single relationship change");
        c=officer();partners(c,5);c.career.rank=6;c.war.nations[0].ruler=-1;
        ending(c).signed(c,false,false,6);press(c,"主角尾声");
        check(packet(c,"账外之人")>=0&&packet(c,"执剑之臣")>=0,"two possible epilogues");
        press(c,"执剑之臣");
        check(packet(c,"继续效忠")==-1&&Council.page(c,ID).options().length==2,"no ruler");
        c=reload(c);press(c,"辞去官职");
        check(c.career.rank==0&&c.career.realm==FREE&&c.renown==60&&lines(c).contains(q(94)),"resignation");
        c=officer();c.compact.congress.assembly.failures=2;date(c,64);press(c,"主角尾声");
        check(lines(c).contains(q(84)),"officer under a broken treaty");
        var n=c.war.nations[0];n.authority=48;n.discord=56;
        press(c,"接管军权");check(n.authority==28&&n.discord==86&&c.career.rank==5,"limited transfer of command");
        c=officer();partners(c,5);ending(c).signed(c,false,false,6);press(c,"主角尾声");press(c,"账外之人");
        check(ending(c).epilogue()==OUTSIDE&&lines(c).contains(q(102)),"named companions before rank");
    }
    private static void changedOffice() throws ReflectiveOperationException {
        for(int change=0;change<4;change++){
            Campaign c=officer();
            ending(c).signed(c,false,false,5);press(c,"主角尾声");
            int swear=packet(c,"继续效忠"),lead=packet(c,"接管军权"),release=packet(c,"辞去官职");
            check(swear>=0&&lead>=0&&release>=0,"missing officer powers");
            if(change==0){c.career.rank=0;c.career.realm=FREE;}
            if(change==1){c.career.rank=6;c.career.realm=1;}
            if(change==2){c.career.rank=7;c.career.realm=CROWN;}
            if(change==3)c.career.rank=2;
            c=reload(c);
            int realm=c.career.realm,rank=c.career.rank;
            var old=c.war.nations[0];old.discord=40;old.authority=60;
            var bond=c.audience.bonds[old.ruler];int trust=bond.trust;
            check(packet(c,"继续效忠")<0&&packet(c,"接管军权")<0&&packet(c,"辞去官职")<0,
                "old powers still offered");
            for(int sent:new int[]{swear,lead,release}){
                c.command("council",ID,sent);
                ending(c).choose(c,ID,sent&31); // same guard for a direct dispatch
                check(c.career.realm==realm&&c.career.rank==rank&&old.authority==60&&old.discord==40&&
                    trust==bond.trust&&packet(c,"主角尾声")>=0,"old office affected the live campaign");
            }
            int view=packet(c,"主角尾声");
            c.career.realm=0;c.career.rank=5;
            c.command("council",ID,view);
            check(packet(c,"接管军权")==lead,"past review displaced a current commission");
            c.career.realm=realm;c.career.rank=rank;
            press(c,"主角尾声");c=reload(c);
            press(c,"最后点名");press(c,"继续上路");
            String archive=lines(c);
            c=reload(c);c.career.rank=6;c.career.realm=0;
            c.command("council",ID,lead);
            check(!ending(c).attention()&&archive.equals(lines(c))&&
                !archive.contains(q(96))&&!archive.contains(q(93))&&
                c.war.nations[0].authority==60&&c.war.nations[0].discord==40,"false retrospective power");
        }
        Campaign c=officer();ending(c).signed(c,false,false,5);press(c,"主角尾声");
        int swear=packet(c,"继续效忠"),king=c.war.nations[0].ruler,trust=c.audience.bonds[king].trust;
        c.compact.detain(c,king,2,14);c=reload(c);c.command("council",ID,swear);
        check(packet(c,"继续效忠")<0&&packet(c,"接管军权")>=0&&c.audience.bonds[king].trust==trust,"captured king accepted oath");
    }
    private static void names() throws ReflectiveOperationException {
        Campaign c=fresh();var e=ending(c);partners(c,5);
        c.tales.companion=0;c.stories.joined(7);
        int[] fought={3,4,4,1,2,6,5};
        for(int i=0;i<fought.length;i++)e.fallen("卫士"+i,i,fought[i]);
        e.fallen("卫士5",0,12);e.fallen("桑禾",0,12);e.fallen("石满",0,12);e.fallen("",-1,1);
        c.roll.ration=c.roll.alias=true;
        for(int i=0;i<3;i++)c.roll.cohort.status[i]=i+1;
        e.signed(c,false,false,5);
        c.roll.ration=c.roll.alias=false;Arrays.fill(c.roll.cohort.status,0);
        c.tales.companion=1;c.playerName="后来者";e.fallen("后来者",0,10);
        press(c,"主角尾声");press(c,"最后点名");c=reload(c);e=ending(c);
        String words=lines(c);
        int cursor=-1;
        for(String who:new String[]{cohortLine(0,1),cohortLine(1,2),cohortLine(2,3),q(39),q(41),q(52),
            "卫士5","卫士6","卫士1","卫士2","卫士0",q(117),q(118),q(119)+"旅者"+q(120),q(122)}){
            int hit=words.indexOf(who,cursor+1);check(hit>cursor,"order "+who);cursor=hit;
        }
        check(!words.contains("卫士4")&&!words.contains("卫士3")&&!words.contains("弥罗")&&!words.contains("后来者"),"skip absent people");
        press(c,"继续上路");
        field(e,"cohort").set(e,new int[]{4,4,5});check(!e.valid(c),"invalid cohort state");
        c=fresh();Arrays.fill(c.roll.cohort.status,4);
        ending(c).signed(c,false,false,5);press(c,"主角尾声");
        check(lines(c).contains(text("名册上有")+"阿粟、石满、小杵"+q(105)),"fallen cohort");
        press(c,"最后点名");
        check(lines(c).contains(text("文书点名"))&&lines(c).contains(cohortLine(0,4))&&
            lines(c).contains(cohortLine(1,4))&&lines(c).contains(cohortLine(2,4)),"scribe and relics");
    }
    private static void answer(Campaign c,int k,int n){
        PersonStoryChecks.choose(c,k,PersonStoryChecks.option(c,k,n));
    }
    private static Campaign searchParty(){
        Campaign c=PersonStoryChecks.prior(0,3,1);
        PersonStoryChecks.turn(c,0,3);answer(c,0,1);
        c.stories.battle(c,lord(c,5),false,-1,-1,null,1,0);
        answer(c,0,10);
        return PersonStoryChecks.play(c,0,4,3,true);
    }
    private static String roll(Campaign c) throws ReflectiveOperationException {
        ending(c).signed(c,false,false,5);
        c=reload(c);press(c,"主角尾声");press(c,"最后点名");
        String words=lines(c);press(c,"继续上路");
        c=reload(c);
        String archive=lines(c);
        check(archive.contains(words)&&!ending(c).attention(),"incomplete archive");
        // No refresh from later warnings, recruitment, deployment or postwar decisions.
        for(int k=0;k<8;k++){c.stories.warn(c,k);c.stories.warn(c,k);}
        Arrays.fill(c.roll.cohort.status,4);
        c.playerName="别名";ending(c).signed(c,true,true,9);
        check(lines(c).equals(archive)&&lines(reload(c)).equals(archive),"roll call rewritten");
        return words;
    }
    private static void fourthChapters() throws Exception {
        PersonStoryChecks.gson();
        int endings=0;
        for(int k=0;k<8;k++)for(int n=1;n<=StoryText.ALL[k].chapters()[3].answers().length;n++){
            int code=k*100+40+n;
            Campaign c=PersonStoryChecks.play(PersonStoryChecks.prior(k,4,n),k,4,n,true);
            boolean leave=switch(code){case 43,143,243,443,643,743->true;default->false;};
            boolean remain=switch(code){case 41,141,241,441,542,544,641->true;default->false;};
            check(c.stories.completed(k)!=leave&&c.stories.retained(k)==remain&&
                    c.tales.with(k)==(!leave&&!remain),"party outcome "+code);
            check(Compact.has(c.compact.copies,k)!=leave,"copy "+code);
            if(remain){
                c.compact.copies&=~(1<<k);
                check(c.stories.restoreCopies(c)&&Compact.has(c.compact.copies,k),"legacy retained copy "+code);
            }
            check(!c.stories.restoreCopies(c),"duplicate grant "+code);
            String line=call(roll(c),k);
            int key=switch(code){case 342->109;case 343->110;case 442->111;default->38+2*k+(leave?0:1);};
            check(line.equals(q(key)),"branch "+code+" requires Q"+key+" / "+line);
            endings++;
        }
        check(endings==25,"missing fourth chapter");
        Campaign c=searchParty();
        check(c.stories.searching(0)&&c.stories.retained(0)&&Compact.has(c.compact.copies,0),"missing person");
        String call=call(roll(c),0);
        check(call.equals(q(108)),"missing person called dead");
        c=PersonStoryChecks.play(PersonStoryChecks.prior(0,4,2),0,4,2,true);
        c.stories.warn(c,0);c.stories.warn(c,0);
        check(Compact.has(c.compact.copies,0)&&!c.stories.completed(0)&&call(roll(c),0).equals(q(38)),"later breach");
    }
    private static String call(String lines,int k){
        return lines.lines().filter(s->s.startsWith(Stories.name(k))).findFirst().orElseThrow();
    }
    private static void inheritance() throws ReflectiveOperationException{
        Campaign c=fresh();partners(c,5);
        check(c.stories.restoreCopies(c)&&c.compact.copies==31,"legacy papers");
        check(c.compact.reveal(c,3,1)&&!c.stories.restoreCopies(c)&&c.compact.copies==29,"burned paper revived");
        var ledger=(Stories.Progress[])field(c.stories,"ledger").get(c.stories);
        ledger[4].warnings=2;
        ending(c).signed(c,false,false,5);
        check(ending(c).epilogue()==ROLL&&c.stories.completePartners()==4&&c.compact.copies==29,
            "separated companion incorrectly unlocked fifth seat");
        press(c,"主角尾声");press(c,"最后点名");
        check(lines(c).contains(q(46))&&lines(c).contains(q(41)),"improper separation");
        c=fresh();partners(c,5);
        var e=ending(c);
        e.fieldLoss("守营兵",9,5);
        e.fallen("关门卫士",10,4);
        e.signed(c,false,false,5);press(c,"主角尾声");press(c,"最后点名");
        String recorded=lines(c);
        check(recorded.contains("守营兵，"+Folio.site(c,9)+text("附近")+q(116))&&
            recorded.contains("关门卫士，"+Folio.site(c,10)+q(116)),"battle location");
        // A previous build stored only the bitsets. Do not infer any missing
        // lines from companions' present-day appointments when reopening it.
        field(e,"answered").setInt(e,1);
        String legacy=lines(c);
        check(legacy.contains(q(40))&&legacy.contains(q(39)),"legacy bits");
        c=reload(legacy(c));check(lines(c).equals(legacy),"rewrote old archive");
        field(ending(c),"variants").setInt(ending(c),8);
        check(!ending(c).valid(c),"invalid key keeper variant");
    }
    private static void keepsakes()throws ReflectiveOperationException{
        String[] back={text("木勺早送回青禾村了。"),text("断矛早送回青禾村了。"),text("那半封家书早送回青禾村了。")};
        for(int bits=1;bits<8;bits++){
            Campaign c=fresh();var e=ending(c);var group=c.roll.cohort;
            Arrays.fill(group.status,4);
            for(int i=0;i<3;i++)group.keepsake[i]=(bits&1<<i)==0?2:3;
            e.signed(c,false,false,5);
            Arrays.fill(group.keepsake,2);
            c=reload(c);press(c,"主角尾声");press(c,"最后点名");
            String text=lines(c);
            for(int i=0;i<3;i++){
                boolean returned=(bits&1<<i)!=0;
                check(text.contains(Cohort.NAME[i]+"。"+q(115)+(returned?back[i]:q(35+i)))&&
                    text.contains(back[i])==returned,"unsealed relic "+bits+" / "+i+" "+text);
            }
        }
    }
    private static void cohortStates() {
        for(int set=0;set<125;set++){
            Campaign c=fresh();royal(c);
            int[] status={set%5,set/5%5,set/25};
            System.arraycopy(status,0,c.roll.cohort.status,0,3);
            ending(c).signed(c,false,false,5);
            Arrays.fill(c.roll.cohort.status,0);
            press(c,"主角尾声");
            String caller=text("文书");
            for(int i=0;i<3;i++)if(status[i]==0)caller=Cohort.NAME[i];
            check(lines(c).contains(caller+q(89)),"caller "+set);
            press(c,"最后点名");
            String[] names=lines(c).lines().toArray(String[]::new);
            check(lines(c).contains(q(112))== (set==0),"chorus "+set);
            boolean scribe=set==124;
            check(names[0].equals(text("文书点名"))==scribe,"scribe "+set);
            for(int i=0;i<3;i++){
                String line=names[(scribe?1:0)+i];
                check(line.equals(cohortLine(i,status[i])),
                    "comrade "+i+" · "+set+" · "+line);
            }
        }
    }
    private static Campaign legacy(Campaign c) throws ReflectiveOperationException {
        Class<?> type;
        try{type=Class.forName("com.google.gson.Gson");}catch(ClassNotFoundException e){return c;}
        Object gson=type.getConstructor().newInstance();
        String json=(String)type.getMethod("toJson",Object.class).invoke(gson,c);
        String clean=json.replace("\"variants\":0,","").replace(",\"nearby\":false","");
        check(clean.length()<json.length(),"no legacy fields removed");
        Campaign saved=(Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(gson,clean,Campaign.class);
        check(ending(saved).valid(saved)&&lines(saved).equals(lines(c)),"unreadable legacy snapshot");
        return saved;
    }
    public static void main(String[] args) throws Exception {
        unification();fractured();pact();golden();sword();changedOffice();names();fourthChapters();inheritance();cohortStates();keepsakes();
        System.out.println("AFTERWORD five outcomes, crown variants, officer choices, recurring crises, 25 fourth-chapter choices, 125 comrade states, search party and sealed roll call passed");
    }
}

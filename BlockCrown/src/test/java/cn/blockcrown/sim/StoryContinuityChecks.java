package cn.blockcrown.sim;

import java.util.Arrays;
import java.nio.file.*;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.PersonStoryChecks.*;
import static cn.blockcrown.sim.ChapterResults.CANCEL;

/** Replay real offers, changes of office, personal outcomes and cancelled
 * commitments. Only public campaign facts (time, allegiance, stock, war)
 * are prepared. No story ledger or verdict is injected. */
public final class StoryContinuityChecks {
    private static int checks,loads;
    private static String scene="";
    private static String manuscript="";
    private static void expect(boolean test,String what){
        checks++;
        if(!test)throw new AssertionError(scene+" · "+what);
    }
    private static void quoted(String words){
        expect(!words.isEmpty()&&manuscript.contains(words),"unattributed speech "+words);
    }
    private static Campaign save(Campaign c){
        expect(c.stories.valid(c)&&c.compact.valid(c)&&c.routes.valid(c),"invalid campaign");
        loads++;return reload(c);
    }
    private static boolean shows(Campaign c,int k,int action){
        return Arrays.stream(c.stories.page(c,k).options()).anyMatch(o->(o.packet()&31)==action);
    }
    private static void act(Campaign c,int k,int n){choose(c,k,option(c,k,n));}
    private static void closed(Campaign c,int k,int n,String reason){
        var button=option(c,k,n);
        expect(!button.available()&&button.blocked().contains(reason),button.toString());
        int gold=c.gold,stage=c.stories.stage(k);
        c.command("story",k,button.packet());
        expect(c.gold==gold&&!c.stories.busy(k)&&stage==c.stories.stage(k),"locked choice "+button);
    }
    // These two notices each occur in two distinct plans. A partial publication can
    // change one occurrence only. Neither draft order nor an editor's row ID is a key.
    private static void repeat(Campaign c,int k,int n,String before){
        String actual=option(c,k,n).blocked();
        var changes=EDITION.entries("StoryWork").stream().filter(row->
                row.tag().equals("string")&&row.original().equals(before)).toList();
        expect(!actual.isBlank()&&changes.size()<=2&&(changes.size()<2&&actual.equals(before)||
                changes.stream().anyMatch(row->row.text().equals(actual))),"unapproved refusal "+actual);
        closed(c,k,n,actual);
    }
    private static void settle(Campaign c,int side){
        visit(c,side==0?32:0);
        pass(c,PER_DAY*7);
        c.compact.estates.week(c);
        expect(c.compact.estates.acted(side),"council "+side);
    }
    private static void inherit(Campaign c,int side){
        c.career.realm=side;c.career.rank=6;c.career.influence=95;
        c.compact.decrees.choose(c,Decrees.FOUND,2);
        expect(c.career.realm==CROWN&&c.compact.decrees.effective(side)==CROWN&&
            c.domain.lands(c,side)==0&&c.domain.lands(c,CROWN)>0,"succession "+side);
    }

    private static void transfer(){
        scene="Sair";
        for(int answer=1;answer<=3;answer++){
            Campaign c=world();
            expect(c.stories.militaryOrder(c,5,answer,true),"military settlement");
            c=save(c);
            expect(c.stories.sairWhere()==(answer==2?2:0)&&c.stories.heldSair()==(answer!=2),"custody "+answer);
            c.war.nations[2].wear=81;settle(c,2);
            expect(c.compact.estates.sairDelivered()==(answer!=2),"release "+answer);
        }
        for(int action:new int[]{1,3}){
            Campaign c=prior(13,2,action);
            c.war.nations[2].wear=81;settle(c,2);
            c=save(c);expect(c.compact.estates.sairDelivered(),"silver court");
            turn(c,13,2);quoted(c.stories.page(c,13).speech());
            expect(option(c,13,1).label().equals(variantLine("托人照看赛尔")),"wrong offer");
            repeat(c,13,2,"赛尔已交赤岭");
            c.renown=20;expect(option(c,13,3).available(),"old fame check");
            int gold=c.gold,men=c.count(),xp=c.xp;
            act(c,13,action);c=save(c);
            expect(c.stories.stage(13)==2&&c.gold==gold-(action==1?60:0)&&
                c.count()==men&&c.xp==xp&&c.compact.estates.sairDelivered(),"changed prisoner destination");
            expect(!c.stories.canTrap(c),"reopened ambush");
        }
        for(int action=1;action<=2;action++){
            Campaign c=prior(12,3,action);c.war.nations[2].wear=81;settle(c,2);
            turn(c,12,3);repeat(c,12,3,"赛尔已交赤岭");
            expect(option(c,12,1).hint().contains("赤脊镇 → 银杉镇"),"destination order");
            c=play(c,12,3,action,true);
            expect(c.stories.stage(12)==3&&c.compact.estates.sairDelivered(),"trial");
        }
        Campaign c=prior(2,2,2);c.war.nations[2].wear=81;settle(c,2);
        turn(c,2,2);closed(c,2,2,revised("StoryWork","赛尔已不在林子里"));
        c=prior(13,2,2);turn(c,13,2);act(c,13,2);
        expect(c.stories.sairWhere()==1,"on the road");
        c.war.nations[2].wear=90;settle(c,2);
        expect(!c.compact.estates.sairDelivered()&&c.compact.estates.outcome(2)==5,"stolen in transit");
    }

    private static void storage(){
        scene="granary";
        Campaign c=play(prior(4,2,1),4,2,1,true);
        expect(!c.fronts.ninth&&c.stories.lastReply(4).endsWith(CompanionLines.INSPECTED),"an inspection is not an opening");
        var report=c.stories.page(c,4);
        String own=StoryText.ALL[4].chapters()[1].answers()[0].reply();
        expect(report.reading().spoken().equals(own)&&report.reading().before().isEmpty()&&
                report.reading().after().equals(CompanionLines.INSPECTED)&&c.stories.salute(c,4).equals(own),
                "inspection appended to greeting");
        legacyReading(c,4,2,1);
        int food=c.war.nations[4].food;
        expect(c.fronts.ninth(c)&&!c.fronts.ninth(c)&&c.war.nations[4].food==food+30,"double relief");
        c=save(c);
        expect(c.stories.page(c,4).reading().equals(report.reading())&&
                c.stories.page(c,4).history()[1].contains(report.speech()),"inspection changed after opening");
        turn(c,4,3);expect(c.stories.page(c,4).speech().startsWith(revised("CompanionLines","第九仓的粮分过一轮，撑到今天，又见底了。")),"release preface");
        c=prior(4,4,3);c.fronts.ninth(c);turn(c,4,4);closed(c,4,3,revised("StoryWork","第九仓已经开放，无粮可占"));
        c=prior(4,4,3);food=c.war.nations[4].food;
        c=play(c,4,4,3,true);
        expect(c.stories.stores(c)==4&&c.war.nations[4].food==Math.max(0,food-10)&&!c.fronts.ninth(c),"private hoard");
        c=play(c,16,1,1,true);c=play(c,16,2,3,true);
        turn(c,16,3);expect(c.stories.page(c,16).speech().startsWith(
                variantLine("仓门是开了，粮可没到他们手里。你搬的粮，我上的锁，在他们眼里咱俩是一伙的。你还来干什么，问往后谁管钥匙？")),"private release");
        closed(c,16,2,revised("StoryWork","抵命粮早已废除"));closed(c,16,3,revised("StoryWork","第九仓已开"));
        food=c.war.nations[4].food;
        int discord=c.war.nations[4].discord;
        act(c,16,1);c=save(c);
        expect(c.war.nations[4].food==food&&c.war.nations[4].discord==Math.max(0,discord-20),"second distribution");

        c=play(prior(4,4,1),4,4,1,true);
        c.war.cede(c,24,3);pass(c,1);
        expect(!ChapterTasks.heldPass(c)&&c.tales.where(4)==27,"lost pass");
        quoted(c.stories.recent(c,4));
        c.sites.get(24).lord=HOLDER;pass(c,1);
        expect(ChapterTasks.heldPass(c)&&c.tales.where(4)==24&&c.stories.tasks.shortage(c,24)==.5,"holder");
        c.war.cede(c,24,4);inherit(c,4);pass(c,1);
        expect(ChapterTasks.heldPass(c)&&c.stories.tasks.shortage(c,29)==.5,"heir");
        c.war.nations[CROWN].food=9;c.stories.day(c);
        expect(c.stories.page(c,4).guide().contains(
                revised("ChapterDocket","仓里还有四十一袋麦子，九袋受了潮，筛一筛还能吃。一天出三袋，撑不过十四天。数是九户人一起点的，我那份也在里头。")),"letter");
        visit(c,24);c.cargo[1]=60;act(c,4,ChapterDocket.WHEAT30);c=save(c);
        c.war.nations[CROWN].food=9;
        pass(c,14*PER_DAY-1);c.stories.day(c);expect(!c.stories.tasks.requests,"duplicate request");
        pass(c,1);c.stories.day(c);expect(c.stories.tasks.requests,"second request");
    }

    private static void succession(){
        for(int k=8;k<24;k++){
            int side=(k-8)/2;
            scene="inherit "+Stories.name(k);
            Campaign c=prior(k,3,1);
            inherit(c,side);c=save(c);
            turn(c,k,3);
            expect(!c.stories.page(c,k).guide().contains(revised("Stories","流亡至")),"lost title");
            int word=c.stories.context(c,k,3);
            expect((word&StoryVariants.INHERITED)!=0,"missing title");
            if(k!=17&&k!=19)quoted(c.stories.page(c,k).speech());
            switch(k){
                case 8->closed(c,k,3,revised("StoryWork","王冠已在你头上"));
                case 9,15,18,23->closed(c,k,2,revised("StoryWork","王冠已在你头上"));
                case 10,19->closed(c,k,3,revised("StoryWork","已在你麾下"));
                case 20->{closed(c,k,3,revised("StoryWork","王冠已在你头上"));closed(c,k,4,revised("StoryWork","王冠已在你头上"));}
            }
            int oldDiscord=c.war.nations[side].discord,newDiscord=c.war.nations[CROWN].discord;
            String first=c.stories.page(c,k).speech();
            c=play(c,k,3,1,true);c=save(c);
            expect(c.stories.page(c,k).history()[2].contains(first),"wrong historical speech");
            expect(c.war.nations[side].discord==oldDiscord,"effect on old realm");
            if(k==9||k==10||k==15||k==23)
                expect(c.war.nations[CROWN].discord==Math.max(0,newDiscord-10),"no heir standing");
            expect(c.stories.stage(k)==3&&c.compact.choice(k-8,3)==1,"choice on successor instead of person");
            expect(Compact.has(c.compact.copies,side),"missing old manuscript");
        }
    }
    private static void councils(){
        scene="weekly decision";
        Campaign c=prior(11,3,2);
        turn(c,11,3);int gold=c.gold;
        act(c,11,2);int paid=gold-c.gold;
        expect(paid>0&&c.stories.holdCouncil(c,1),"no suspended council");
        c.war.nations[1].wear=80;
        visit(c,0);c.compact.estates.week(c);
        pass(c,14*PER_DAY-1);c=save(c);c.compact.estates.day(c);
        expect(c.stories.holdCouncil(c,1)&&!c.compact.estates.acted(1),"early election");
        pass(c,1);c.compact.estates.day(c);
        expect(!c.stories.holdCouncil(c,1)&&c.compact.estates.acted(1),"stuck election");
        expect(option(c,11,CANCEL).hint().contains(Integer.toString(paid)),"missing reimbursement");
        act(c,11,CANCEL);c=save(c);
        expect(c.gold==gold&&!c.stories.busy(11),"unpaid advance");
        turn(c,11,3);
        expect(c.stories.page(c,11).speech().contains(
                variantLine("票投完了，账还没完。第七辆车压根没有过。守关缺钱，我就在账上多写了一辆。你说，这页账该往哪儿送？")),"version after election");
        scene="armistice";
        for(int k:new int[]{3,8}){
            int act=k==3?3:2;
            c=prior(k,act,1);turn(c,k,act);act(c,k,1);
            expect(c.stories.busy(k),"no active duty");
            c.war.pause(c,k==3?1:0,k==3?3:2,30);
            expect(c.stories.ready(c,k)&&shows(c,k,CANCEL),"no release after truce");
            act(c,k,CANCEL);c=save(c);
            expect(!c.stories.busy(k)&&c.stories.stage(k)==act-1,"truce counted as victory");
            if(k==3)closed(c,k,1,revised("StoryWork","停战期间无法从暮砧军缴获"));
            else repeat(c,k,1,"两国已停战，另择他法");
        }
        scene="recalled general";
        c=prior(9,2,2);turn(c,9,2);int stale=option(c,9,2).packet();
        c.compact.ruler(c,0,1);c.command("story",9,stale);
        expect(!c.stories.busy(9)&&option(c,9,2).label().equals(variantLine("把征令撤了")),"stale second act");
        quoted(c.stories.page(c,9).speech());
        int suspicion=c.compact.suspicion[0];
        c=play(c,9,2,2,true);
        expect(c.compact.suspicion[0]==suspicion,"accusing the wrong office");
        String signed=c.stories.page(c,9).history()[1],salute=c.stories.lastReply(9);
        c.compact.ruler(c,0,0);c=save(c);
        expect(c.stories.page(c,9).history()[1].equals(signed)&&c.stories.lastReply(9).equals(salute)&&
            c.stories.salute(c,9).equals(salute),"retroactive reply");
        scene="petition";
        c=prior(11,2,2);c.war.nations[1].wear=85;settle(c,1);
        turn(c,11,2);closed(c,11,3,revised("StoryWork","推举已结束"));
        c=play(c,11,2,2,true);
        expect(c.compact.proof(1)>=1&&Compact.has(c.compact.copies,1),"petition record");
    }

    private static void publication(){
        scene="paired proof";
        for(int k:new int[]{8,11,12,14,18,22}){
            Campaign c=prior(k,3,1);
            int side=(k-8)/2,front=Council.front(side);
            c.compact.trace(side,2);c.compact.trace(Council.rival(side),1);
            turn(c,k,3);
            expect(option(c,k,1).hint().contains(revised("Stories","\n证物已齐时，将一并公开对证。")),"missing warning "+k);
            c=play(c,k,3,1,true);
            expect(c.compact.publicCase(front),"unpublished "+k);
        }
        Campaign c=prior(8,3,1);
        c.compact.trace(2,2);expect(c.compact.publish(c,0),"first publication");
        c=play(c,8,3,1,true);
        expect(c.compact.publicCount()==1,"repeated publication");
        c=prior(11,3,1);c.compact.trace(3,2);c.compact.suppress(1);
        c=play(c,11,3,1,true);
        expect(!c.compact.publicCase(1),"suppressed evidence revived");
        c=world();c.compact.trace(2,2);c.stories.tasks.testify(c);
        expect(save(c).compact.weight(0)==4,"testimony swallowed by original evidence");
    }

    private static void water(){
        scene="canal";
        Campaign c=prior(6,4,3);turn(c,6,4);
        c.sites.get(41).lord=-1;closed(c,6,3,revised("StoryWork","须控制陶渠村，或任琥砂校尉以上"));
        c.sites.get(41).lord=HOLDER;
        c.fronts.deals[3].term=1;closed(c,6,3,revised("StoryWork","水闸已有约定"));c.fronts.deals[3].term=0;
        int score=c.war.score(6,7);
        act(c,6,3);c=save(c);
        expect(c.war.score(6,7)==score+10&&c.stories.estranged(6),"wrong score");
        c=prior(6,4,3);turn(c,6,4);c.war.peace(c,6,7,28);closed(c,6,3,revised("StoryWork","琥砂与枫原须正在交战"));
        c=prior(6,4,3);inherit(c,6);turn(c,6,4);
        score=c.war.score(CROWN,7);act(c,6,3);
        expect(c.war.score(CROWN,7)==score+10,"credit to the former flag");
    }

    private static void companions(){
        scene="search party";
        Campaign c=prior(0,3,1);turn(c,0,3);act(c,0,1);
        c.stories.battle(c,lord(c,5),false,-1,-1,null,1,0);
        act(c,0,10);c=save(c);
        expect(c.stories.failed(0,3),"missing person");
        c=play(c,0,4,3,true);
        expect(c.stories.searching(0)&&c.stories.retained(0)&&c.stories.completed(0)&&
            c.stories.completePartners()==1&&Compact.has(c.compact.copies,0),"lost search party");
        quoted(c.stories.recent(0));
        c=play(prior(0,4,3),0,4,3,true);
        expect(c.stories.estranged(0)&&!c.stories.completed(0)&&!c.stories.searching(0)&&
            !Compact.has(c.compact.copies,0),"betrayal counted");
        for(int k=0;k<8;k++){
            scene="companion "+k;
            for(int n=1;n<=StoryText.ALL[k].chapters()[3].answers().length;n++){
                c=play(prior(k,4,n),k,4,n,true);c=save(c);
                expect(c.stories.completed(k)!=c.stories.estranged(k),"ambiguous ending "+n);
                quoted(c.stories.recent(k));
                if(c.stories.retained(k)){
                    int place=c.tales.where(k);
                    visit(c,place);
                    String clear=c.stories.recent(c,k);
                    expect(!clear.isBlank()&&!c.stories.wartimeReport(c,k),"report before any damage");
                    c.domain.siege=place;
                    captions(c,k);
                    expect(c.tales.narrated(c,k)&&c.tales.scene(c,k).speech().equals(revised("Stories","当地正受战事")),"casual speech in siege");
                    expect(c.stories.recent(c,k).equals(revised("Stories","外头还打着呢，回头再说。你也当心点。"))&&
                        Courtesy.answer(c,Courtesy.WAVE,6,k,false).words().equals(c.stories.recent(c,k)),"narrator spoke in the street");
                    c.war.burn(c,place,1);
                    expect(c.tales.scene(c,k).speech().equals(revised("Stories","当地正受战事")),"fire hid an active siege");
                    c.domain.siege=-1;
                    captions(c,k);
                    expect(c.tales.narrated(c,k)&&c.tales.scene(c,k).speech().equals(
                            revised("Stories","当地房屋焚毁，正在修整")),"missing fire report");
                    expect(c.stories.recent(c,k).equals(revised("Stories","屋子烧了，人没事。等我收拾完再说吧。"))&&
                        Courtesy.answer(c,Courtesy.SALUTE,6,k,false).words().equals(c.stories.recent(c,k)),"fire speech");
                    c.time+=PER_DAY;
                    expect(!c.stories.wartimeReport(c,k)&&clear.equals(c.stories.recent(c,k)),"fire report outlived repairs");
                }
                if(!c.tales.with(k))continue;
                c.stories.warn(c,k);c=save(c);expect(c.tales.with(k),"early departure");
                c.stories.warn(c,k);c=save(c);
                if(k==3)expect(c.tales.with(k),"inactive offense");
                else expect(c.stories.estranged(k)&&!c.tales.with(k)&&c.stories.completePartners()==0&&
                    Compact.has(c.compact.copies,k),"lost copy or retained appointment");
            }
        }
    }

    private static void bellsAndWitnesses(){
        for(int bell=1;bell<=3;bell++){
            scene="bell "+bell;
            Campaign c=play(prior(3,4,bell),3,4,bell,true);
            if(bell==1){
                turn(c,14,1);
                quoted(c.stories.page(c,14).speech());
                expect(option(c,14,3).label().equals(variantLine("当众敲响警钟")),"silent bell");
            }
            c.compact.ruler(c,3,7);
            c=save(c);
            if(bell==1){
                turn(c,14,1);
                String opening=c.stories.page(c,14).speech();
                quoted(opening);expect(opening.equals(variantLine("钟又响了，我听见了。锁是我叫人上的，钥匙现在在格兰那儿。那天夜里的事，你最好别问。")),"missing merged speech");
            }
            c=play(c,15,1,2,true);
            c=play(c,15,2,1,true);
            c=save(play(c,15,3,2,true));
            String reply=c.stories.lastReply(15);
            quoted(reply);
            String decision=switch(bell){
                case 1->variantLine("那我就戴着。钟挂得好好的，谁也别去动。哪个想再熔它，叫他先来见我。");
                case 2->variantLine("行，我戴着。钟里头空了，也给我挂上去。往后有人问怎么不响，就把那年的事告诉他。");
                default->variantLine("行，我戴着。楼上那三支矛谁也别碰，刮风的时候叮当响，我在屋里听得见。");
            };
            expect(reply.equals(decision),"wrong bell");
            c.compact.ruler(c,3,6);
            c=save(c);
            expect(c.stories.page(c,15).history()[2].contains(reply),"rewritten testimony");
        }
        scene="reserved guard";
        Campaign c=prior(15,3,3);
        Party officer=lord(c,7);
        int men=officer.count,formation=c.troops[1];
        c.compact.absentUntil(c,7,Compact.HOUSE,-1);
        expect(men>=3&&officer.count==0,"lost household");
        c=play(save(c),15,3,3,true);c=save(c);
        expect(c.troops[1]-formation==3&&c.war.drawExile(7,men)==men-3,"duplicated retinue");
        scene="closed but never summoned";
        c=play(prior(22,3,2),22,3,2,true);
        settle(c,7);
        c=play(save(c),23,1,1,true);
        turn(c,23,2);
        expect(c.stories.page(c,23).speech().equals(StoryText.ALL[23].chapters()[1].speech()),"fictitious first meeting");
        scene="election after personal verdict";
        for(int n=1;n<=2;n++){
            c=play(prior(10,3,n),10,3,n,true);
            settle(c,1);
            c=play(save(c),11,1,1,true);
            turn(c,11,2);
            expect(c.stories.page(c,11).speech().contains(
                    variantLine("票都投完了，那摞请愿书还堆在我桌上。外头打着仗，谁有空念它。你拿走吧，压箱底也好，送回双桅镇也好，随你。"))==(n==1),"election result");
        }
    }

    public static void main(String[] args)throws Exception{
        gson();
        Path files=Path.of("design","claude");
        if(!Files.exists(files))files=Path.of("BlockCrown").resolve(files);
        for(String title:new String[]{"跨线裁定","八位伙伴","八国战线"})
            manuscript+=Files.readString(files.resolve(title+"_对照项目复审.md"))+"\n";
        for(String row:Files.readAllLines(files.resolve("人物对白_定稿.tsv")))
            manuscript+=row.substring(row.lastIndexOf('\t')+1)+"\n";
        // The original publication remains the source for unchanged variants.
        // A superseding reading must also have a signed receipt for that owner.
        String original=manuscript;
        for(String file:new String[]{"Stories","CompanionLines","StoryVariants"})
            for(var change:EDITION.entries(file))
                if(change.tag().equals("string")&&original.contains(change.original()))
                    manuscript+=change.text()+"\n";
        transfer();storage();succession();councils();publication();water();companions();bellsAndWitnesses();
        System.out.println("STORY_CONTINUITY_OK realms=8 checks="+checks+" loads="+loads+captionReport());
    }
}

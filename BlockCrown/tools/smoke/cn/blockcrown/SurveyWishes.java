package cn.blockcrown;

import cn.blockcrown.sim.*;
import cn.blockcrown.client.VisagePaint;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import java.util.Arrays;
import java.util.function.Consumer;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.FamilyPages.*;
import static org.lwjgl.glfw.GLFW.*;

/** Actual P / U routes in a disposable world. Inspect visible ink and hit
 * boxes, then use the signed server reply and the normal NBT loader. */
final class SurveyWishes {
    private static CompoundTag opening;
    private static volatile String fault;
    private static Campaign prior;
    private static String unchanged;
    private static int decisions,readings,restores,turns;

    private static String stamp(Campaign c){
        return c.here+"/"+c.time+"/"+c.gold+"/"+Net.JSON.toJson(c.household)+"/"+Net.JSON.toJson(c.honour);
    }
    private static void clean(View v){check(unchanged.equals(stamp(v.c)),"navigation changed the campaign");}
    private static void load(ServerPlayer p,boolean reset,Consumer<Campaign> change){
        try{
            var server=p.getServer();
            check(server!=null&&"wishes".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"unsafe save");
            var current=CampaignData.get(p);var c=current.state;
            check(c.seed==143748L&&c.paused&&c.battles==0&&c.encounter<0&&!c.mission.active(),"wrong campaign");
            if(opening==null){
                check(c.time==60&&c.household.partner()<0,"not a new game");
                opening=current.save(new CompoundTag()).copy();
            }
            var copy=CampaignData.load(reset?opening.copy():current.save(new CompoundTag()));
            change.accept(copy.state);
            var restored=CampaignData.load(copy.save(new CompoundTag()));
            check(stamp(copy.state).equals(stamp(restored.state)),"lost receipt");
            for(int i=0;i<8;i++)check(Net.JSON.toJson(Council.page(copy.state,WISHES+i))
                .equals(Net.JSON.toJson(Council.page(restored.state,WISHES+i))),"moved project "+i);
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),restored);
            check(CampaignData.get(p)==restored,"NBT install");
            restored.setDirty();Net.sendView(p,restored.state,0);
        }catch(RuntimeException|AssertionError e){fault=e.toString();}
    }
    private static void stage(String title,boolean reset,Consumer<Campaign> change){
        act(title,v->{prior=v.c;SurveyTowns.drive(v.mc,p->load(p,reset,change));});
        waitFor("load "+title,v->{
            check(fault==null,fault);if(v.c==prior)return false;
            unchanged=stamp(v.c);restores++;return true;
        });
    }
    private static void start(int i,boolean married){stage("family "+i+" married="+married,true,c->WishStage.start(c,i,married));}
    private static void days(int n){stage("days "+n,false,c->TiesStage.move(c,c.here,n*24));}
    private static Object pane(View v){return read(v.people,"parley");}
    private static boolean personal(int page){return page>=KIN&&page<KIN+8;}
    private static void page(View v,int id){
        clean(v);
        if(personal(id))check(tab(v.map,"PEOPLE")&&number(pane(v),"address")==id&&
            (boolean)read(v.people,"family")&&!((boolean)read(v.people,"index")),"wrong family "+id);
        else check(tab(v.map,"REALM")&&number(v.council,"section")==Council.personalSection(id)&&
            Integer.valueOf(id).equals(read(v.council,"selected")),"wrong household item "+id);
    }
    private static void flip(View v){v.click(v.find("下页")!=null?"下页":">");turns++;}
    private static void open(int i){
        act("P "+i,v->{clean(v);if(tab(v.map,"PEOPLE"))press(v.map,GLFW_KEY_P);press(v.map,GLFW_KEY_P);});
        act("kin "+i,v->v.click("亲友"));
        waitFor("find "+i,v->{
            if(number(v.people,"id")!=i){press(v.map,GLFW_KEY_RIGHT);return false;}
            page(v,KIN+i);return true;
        });
    }
    private static void reach(int i,int id){
        open(i);
        act("contacts "+i,v->v.click("来往"));
        String link=id==HOME_LIFE?"家中近况":id==LETTERS?Council.kinArchive():"心愿";
        var trail=new StringBuilder();
        waitFor("link "+i+"/"+id,v->{
            page(v,KIN+i);
            String status=id==WISHES+i?v.c.household.wishStatus(v.c,i):"";
            if(!status.isEmpty()){
                int x=number(pane(v),"body")+2;
                for(var row:v.ink)if(row.box().x()==x)trail.append(row.text());
            }
            if(v.find(link)==null){check(v.find("下页")!=null,"missing link "+link);flip(v);return false;}
            if(!status.isEmpty()){
                check(flatten(trail.toString()).contains(flatten("心愿"+status)),"missing P status "+status+" in "+trail);
                if(status.startsWith("客船还在军中"))photo("ships-trail-small");
                else if(status.contains("没有停手")&&!serif())photo("project-trail-small");
            }
            v.click(link);return true;
        });
        act("read "+id,v->page(v,id));
    }
    private static boolean more(View v,int id){
        Object page=personal(id)?pane(v):v.council;
        return number(page,"leaf")+1<number(page,"leaves");
    }
    private static String flatten(String text){return text.replaceAll("[\\s　]+","");}
    private static void delivery(int id,String words){
        String voice=(String)read("ConversationPortrait","sentence");
        check(words.equals(voice)&&Household.serious(id,voice)&&
            (boolean)read("ConversationPortrait","serious"),"wrong decision voice "+voice);
        int tone=(int)read("ConversationPortrait","tone");
        int gesture=(int)read("ConversationPortrait","gesture");
        check(tone==VisagePaint.CONCERN&&(gesture==Motion.CALM||gesture==Motion.PONDER),"light-hearted delivery "+gesture);
        int[] lips=(int[])read("ConversationPortrait","accent");
        int n=(int)(((long)read("ConversationPortrait","until")-(long)read("ConversationPortrait","began"))/50)-4;
        boolean heard=false;
        for(int j=0;j<n;j++){
            check(lips[j]==VisagePaint.SOFT_REPLY||lips[j]==tone,"wrong lip "+j+" on "+id);
            heard|=lips[j]==VisagePaint.SOFT_REPLY;
        }
        check(heard,"no voiced frames");
    }
    private static void inspect(int id,String label,int who,String contains){
        var ink=new StringBuilder();
        waitFor("read "+label,v->{
            page(v,id);
            var sheet=Council.page(v.c,id);
            check(sheet!=null&&sheet.speaker()==who,"wrong speaker "+label);
            if((label.startsWith("ships-order")||label.equals("ashes-small")||label.equals("stop-voice"))&&
                ink.isEmpty())delivery(who-24,contains);
            if(ink.isEmpty())photo(label);
            int x;
            if(personal(id))x=number(pane(v),"body")+2;
            else{
                var ui=v.council;
                int a=(boolean)read(ui,"narrow")?number(ui,"x"):number(ui,"split")+8,w=number(ui,"right")-a;
                int cw=(boolean)read(ui,"tight")?Math.min(79,w*3/10):Math.min(108,Math.max(98,w*34/100));
                x=a+(who>=24?cw+9:0)+1;
            }
            for(var row:v.ink)if(row.box().x()==x)ink.append(row.text());
            if(more(v,id)){flip(v);return false;}
            String shown=flatten(ink.toString());
            for(String line:sheet.lines())check(shown.contains(flatten(line)),"clipped "+label+" "+line+" in "+shown);
            check(shown.contains(flatten(contains)),"no "+contains);
            if(!personal(id)&&sheet.options().length==0)check(v.find("回应")==null,"closed project can be restarted");
            readings++;
            Survey.trace("WISHES_READ "+label+" page="+id+" day="+v.c.day()+" actor="+who+" width="+v.map.width+" serif="+serif());
            return true;
        });
    }
    private static Stories.Option offer(View v,int page,int action){
        return Arrays.stream(Council.page(v.c,page).options()).filter(o->(o.packet()&31)==action).findFirst()
            .orElseThrow(()->new AssertionError(page+"/"+action));
    }
    private static void submit(int id,int action,int silver,String image){
        boolean p=personal(id);
        act("respond "+id+"/"+action,v->{
            page(v,id);
            v.click(p?"选项 "+Council.page(v.c,id).options().length:id==HOME_LIFE?"商量":"回应");
        });
        waitFor("button "+id+"/"+action,v->{
            page(v,id);var option=offer(v,id,action);
            check(option.available(),option.blocked());
            String label=option.label();
            if(v.find(label)==null&&v.ink.stream().noneMatch(row->row.text().endsWith("…")&&
                row.text().length()>=3&&label.startsWith(row.text().substring(0,row.text().length()-1)))){
                check(p?v.find("下页")!=null:number(v.council,"choicePage")+1<number(v.council,"choicePages"),
                    "unreachable "+label);flip(v);return false;
            }
            v.option(label).hit(v.map);return true;
        });
        waitFor("confirm "+id+"/"+action,v->{
            page(v,id);
            check(offer(v,id,action).equals(p?read(pane(v),"choice"):read(v.council,"review")),"different offer");
            if(p?v.find("下页")!=null:more(v,id)){flip(v);return false;}
            if(image!=null)photo(image);
            prior=v.c;var box=v.button(p?"确认":"就这么办");
            box.hit(v.map);box.hit(v.map);return true;
        });
        waitFor("receipt "+id+"/"+action,v->{
            if(v.c==prior)return false;
            check(v.c.time==prior.time&&v.c.gold==prior.gold+silver&&TiesStage.revision(v.c)>TiesStage.revision(prior),
                "rejected or repeated "+v.c.message);
            unchanged=stamp(v.c);decisions++;return true;
        });
    }
    private static void town(boolean fire){
        int due=fire?57:60;
        // The wish has already been accepted. The pre-contract refusal is
        // a different signed line (11002), even though the same site burns.
        String status=fire?Realm.PLACES[16].name()+SurveyCopy.text(11001,"FamilyWishes","眼下进不去人，这件事先停着"):
            Household.name(2)+SurveyCopy.text("FamilyWishes","没有停手，自己接着办，")+"第 "+due+" 日可办成";
        String label=fire?"town-blocked-serif":"town-reopens-serif";
        act("status "+label,v->{
            var c=v.c;var p=c.household.progress(c,2);
            check(c.day()==(fire?29:33)&&c.war.burned(c,16)==fire&&c.gold==800&&p.met()&&p.closed()&&p.wish()==1&&
                WishStage.deadline(c,2)==due&&status.equals(c.household.wishStatus(c,2)),"town project clock "+label);
            var sheet=Council.page(c,WISHES+2);
            check(sheet.options().length==0&&Arrays.stream(sheet.lines()).filter(status::equals).count()==1,
                "town status "+label);
        });
        inspect(WISHES+2,label,-1,status);
    }
    private static void silver(){
        size(true,false);start(2,false);reach(2,752);
        inspect(752,"silver-start-small",26,WishStage.words(2,"wish"));
        submit(752,1,-120,"fund-small");
        inspect(752,"silver-paid-small",-1,"今天刚定下");
        days(1);inspect(752,"silver-progress-small",26,WishStage.words(2,"wishwait"));
        stage("fire elsewhere",false,c->WishStage.fire(c,9));
        open(2);inspect(712,"closed-letter-small",-1,WishStage.words(2,"hurt"));
        reach(2,752);inspect(752,"independent-small",-1,"没有停手");
        days(6);size(false,false);
        inspect(752,"independent-result",-1,WishStage.words(2,"wishshut"));
        reach(2,LETTERS);inspect(LETTERS,"independent-record",-1,"旁人捎来的话");
        act("day 36",v->check(v.c.day()==36&&v.c.gold==680&&v.c.household.progress(v.c,2).wish()==2,"receipt"));
        size(true,true);start(2,false);reach(2,752);submit(752,3,0,null);
        stage("fire here",false,c->{WishStage.fire(c,16);TiesStage.move(c,0,0);});
        town(true);open(2);
        inspect(712,"town-letter-serif",-1,WishStage.words(2,"burntown"));
        days(4);reach(2,752);town(false);
        stage("unmet",true,c->{c.renown=60;WishStage.fire(c,9);TiesStage.move(c,16,0);});
        open(2);inspect(712,"turned-away-serif",-1,Household.name(2)+SurveyCopy.text("Courtship","没有见你。守门的说，她知道你是谁。"));
        act("unmet refusal",v->{
            var p=v.c.household.progress(v.c,2);
            check(!p.met()&&p.closed()&&!v.c.household.present(v.c,2)&&Council.page(v.c,712).options().length==0,
                "unmet visitor admitted");
        });
    }
    private static void boats(boolean married){
        size(married,!married);start(1,married);reach(1,751);
        submit(751,married?3:1,married?0:-120,null);
        stage("wartime",false,WishStage::wartime);
        open(1);inspect(711,married?"ships-order-small":"ships-order",25,WishStage.words(1,"x6"));
        submit(711,30,0,married?"ships-review-small":null);
        reach(1,751);
        if(!married){
            inspect(751,"ships-seized",-1,WishStage.words(1,"wishseized"));
            act("no refund",v->check(v.c.gold==680&&v.c.household.progress(v.c,1).wish()==3,"project revived"));
            return;
        }
        inspect(751,"ships-pause-small",-1,"客船还在军中");
        days(28);reach(1,HOME_LIFE);
        act("return must be shown",v->check(offer(v,HOME_LIFE,4).hint().contains("归还客船")&&
            WishStage.deadline(v.c,1)==v.c.day()+27,"ships not held"));
        submit(HOME_LIFE,4,0,"ships-return-small");
        act("reconciliation",v->check(WishStage.returned(v.c),"ships not returned"));
        reach(1,751);inspect(751,"ships-resume-small",25,WishStage.words(1,"wishwait"));
        days(27);size(false,false);inspect(751,"ships-sail",25,WishStage.words(1,"wishend"));
    }
    private static void work(){
        start(0,true);reach(0,750);
        submit(750,2,0,"help");
        days(2);open(0);submit(710,5,0,"help-report");
        reach(0,750);inspect(750,"help-wait",24,WishStage.words(0,"wishwait"));
        act("five days",v->check(WishStage.deadline(v.c,0)==v.c.day()+5&&v.c.household.closeness()==18,"premature award"));
        days(5);inspect(750,"help-finished",24,WishStage.words(0,"wishend"));
        start(4,true);reach(4,754);submit(754,4,0,"stop-review");
        open(4);inspect(714,"stop-voice",28,WishStage.words(4,"wishstop"));
        reach(4,754);inspect(754,"stopped",-1,"已搁置");
        size(true,false);start(0,false);
        stage("ashes",false,c->{WishStage.fire(c,1);TiesStage.move(c,0,4*24);TiesStage.move(c,1,0);});
        open(0);inspect(710,"ashes-small",24,WishStage.words(0,"ashes"));
        submit(710,2,0,"ashes-chat-small");submit(710,3,0,null);
        inspect(710,"ashes-letter-small",-1,WishStage.words(0,"ashes"));
        act("no easy points",v->check(v.c.household.fondness(0)==8&&WishStage.chats(v.c,0)==0,"ash-day points"));
    }
    private static void plan(){
        opening=null;unchanged=fault=null;prior=null;decisions=readings=restores=turns=0;
        silver();boats(false);boats(true);work();
        stage("restore",true,c->{});
        act("fresh world",v->{
            check(v.c.time==60&&v.c.household.partner()<0&&!v.c.household.progress(v.c,0).met()&&
                decisions==12&&readings>=20,"missing decisions "+decisions+" readings="+readings);
            opening=null;unchanged=null;prior=null;
        });
    }
    static void tick(Minecraft mc){
        SurveyChapters.run(mc,"wishes",SurveyWishes::plan,()->"signatures="+decisions+" readings="+readings+
            " turns="+turns+" reloads="+restores);
    }
}

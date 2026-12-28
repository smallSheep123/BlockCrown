package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.util.Arrays;
import java.util.function.Consumer;

import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.FamilyPages.*;
import static cn.blockcrown.sim.HomesteadStage.*;
import static org.lwjgl.glfw.GLFW.*;

/** Take a landless civilian from a failed quote through an actual house
 * purchase, a paid stay, a move and a separate decision by the newlyweds.
 * Only the disposable survey world can be staged. No clicked choice is
 * simulated in the fixture, including the wedding and the order to follow. */
final class SurveyHomestead {
    private static CompoundTag opening;
    private static Campaign prior;
    private static volatile String fault,expected;
    private static int signed,refused,loads,started,purse,loaves;

    private static String snapshot(Campaign c){
        return c.here+"/"+c.time+"/"+c.gold+"/"+Arrays.toString(c.cargo)+"/"+Net.JSON.toJson(c.household);
    }
    private static void server(ServerPlayer p,String name,Consumer<Campaign> fixture,boolean reset){
        try{
            var server=p.getServer();
            check(server!=null&&"homestead".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"outside survey");
            var data=CampaignData.get(p);
            check(data!=null&&data.state.seed==143748L&&data.state.paused&&!data.state.residing()&&
                !data.state.mission.active()&&data.state.encounter<0,"not at rest");
            if(opening==null){
                check(!reset&&data.state.time==60&&data.state.household.houseSite()<0,"no fresh save");
                opening=data.save(new CompoundTag()).copy();
            }
            var staged=CampaignData.load(reset?opening.copy():data.save(new CompoundTag()));
            if(!reset)check(snapshot(staged.state).equals(snapshot(data.state)),"lost data on load "+name);
            fixture.accept(staged.state);
            String goal=snapshot(staged.state);
            var saved=staged.save(new CompoundTag());
            check(saved.getInt("version")==CampaignData.FORMAT,"wrong campaign version");
            var copy=CampaignData.load(saved);
            check(goal.equals(snapshot(copy.state))&&copy.state.household.valid(copy.state)&&
                Council.entries(copy.state,Council.KINSHIP).equals(Council.entries(staged.state,Council.KINSHIP))&&
                Council.entries(copy.state,Council.HOMES).equals(Council.entries(staged.state,Council.HOMES)),
                "unstable ledger "+name);
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),copy);
            check(CampaignData.get(p)==copy,"wrong ledger installed");
            expected=goal;copy.setDirty();Net.sendView(p,copy.state,0);
        }catch(AssertionError|RuntimeException e){fault=e.toString();}
    }
    private static void stage(String name,Consumer<Campaign> fixture){
        stage(name,fixture,false);
    }
    private static void stage(String name,Consumer<Campaign> fixture,boolean reset){
        act(name,v->{prior=v.c;expected=null;SurveyTowns.drive(v.mc,p->server(p,name,fixture,reset));});
        waitFor("reload "+name,v->{
            check(fault==null,fault);
            if(expected==null||prior==v.c)return false;
            check(snapshot(v.c).equals(expected)&&v.c.paused&&!v.c.residing(),"wrong snapshot "+name);
            loads++;return true;
        });
    }
    private static Stories.Option option(Campaign c,int page,int act){
        return Arrays.stream(Council.page(c,page).options()).filter(o->(o.packet()&31)==act).findFirst()
            .orElseThrow(()->new AssertionError("missing action "+page+"/"+act));
    }
    private static String mode(View v){return read(v.council,"view").toString();}
    private static void next(View v){
        int left=(boolean)read(v.council,"narrow")?number(v.council,"x"):number(v.council,"split")+8;
        for(var row:v.ink)if(row.box().x()>=left&&(row.text().equals("下页")||row.text().equals(">")))
            for(var b:v.buttons)if(b.contains(row.box())){b.hit(v.map);return;}
        throw new AssertionError("missing page control");
    }
    private static String flat(CharSequence text){return text.toString().replaceAll("[\\s　]+","");}
    private static void contract(int page,int action,int charge,boolean allowed,String image){
        var terms=new StringBuilder();
        String seal=page==WEDDING?"签下婚书":"就这么办";
        act("open options "+page+"/"+action,v->{
            check(number(v.council,"selected")==page&&mode(v).equals("LETTER"),"not reading "+page);
            var all=Council.page(v.c,page).options();
            String key=Arrays.stream(all).noneMatch(Stories.Option::available)?"查看条件":
                page==HOUSE?"料理家宅":page==WEDDING?"筹办婚礼":"商量";
            prior=v.c;v.click(key);
        });
        waitFor("pick "+page+"/"+action,v->{
            check(v.c==prior&&mode(v).equals("ACTIONS"),"not on options");
            var choice=option(v.c,page,action);
            check(choice.available()==allowed,"availability "+choice);
            String label=choice.label();
            if(v.find(label)==null&&v.ink.stream().noneMatch(i->i.text().endsWith("…")&&i.text().length()>2&&
                label.startsWith(i.text().substring(0,i.text().length()-1)))){
                check(number(v.council,"choicePage")+1<number(v.council,"choicePages"),"no button "+label);
                next(v);return false;
            }
            v.option(label).hit(v.map);return true;
        });
        waitFor("review "+page+"/"+action,v->{
            var o=option(v.c,page,action);
            check(v.c==prior&&mode(v).equals("CHECK")&&o.equals(read(v.council,"review")),"terms changed");
            for(var ink:v.ink)terms.append(ink.text());
            if(number(v.council,"leaf")+1<number(v.council,"leaves")){
                check(v.find(seal)==null,"premature signature");next(v);return false;
            }
            String shown=flat(terms);
            check(shown.contains(flat(o.label()))&&shown.contains(flat(o.hint())),"incomplete terms "+shown);
            if(charge>0)check(shown.contains(charge+"银"),"missing purchase price "+charge);
            if(!allowed)check(!o.blocked().isBlank()&&shown.contains(flat(o.blocked()))&&v.find(seal)==null,
                "unsigned decision available "+o);
            else v.button(seal);
            photo(image);return true;
        });
        act((allowed?"sign ":"deny ")+image,v->{
            check(v.c==prior&&v.c.paused&&mode(v).equals("CHECK"),"premature click");
            if(!allowed){v.click("×");refused++;return;}
            var button=v.button(seal);button.hit(v.map);
            if(page!=HOUSE||action!=STAY)button.hit(v.map);
        });
        if(!allowed)act("no cost "+image,v->{
            check(tab(v.map,"MAP")&&prior==v.c&&v.c.paused,"denied action changed the campaign");
        });
    }
    private static void sign(int page,int act,int delta,String shot,Consumer<Campaign> verify){
        contract(page,act,page==HOUSE?-delta:0,true,shot);
        waitFor("receipt "+shot,v->{
            if(v.c==prior)return false;
            check(v.c.paused&&v.c.time==prior.time&&v.c.here==prior.here&&v.c.gold==prior.gold+delta&&
                Arrays.equals(v.c.cargo,prior.cargo)&&TiesStage.revision(v.c)>TiesStage.revision(prior),
                "wrong price, clock, materials or duplicate "+shot);
            verify.accept(v.c);signed++;
            Survey.trace("HOMESTEAD_SIGN page="+page+" action="+act+" day="+v.c.day()+" here="+v.c.here+
                " house="+v.c.household.houseSite()+" delta="+delta+" gold="+v.c.gold+" partner="+v.c.household.partner());
            return true;
        });
    }
    private static void stay(){
        SurveyTable.show(HOUSE,"title");
        act("ready at home",v->{
            single(v.c,FIRST);started=v.c.time;purse=v.c.gold;loaves=v.c.cargo[0];
        });
        contract(HOUSE,STAY,0,true,"resident-review");
        waitFor("private stay",v->{
            if(prior==v.c)return false;
            check(tab(v.map,"MAP")&&v.c.residing()&&v.c.stayEnd==started+28*Campaign.PER_DAY&&
                v.c.here==FIRST&&v.c.household.houseSite()==FIRST,"not staying "+v.c.message);
            if(v.c.day()==prior.day())return false;
            signed++;photo("resident");return true;
        });
        act("return to the road",v->{check(v.c.residing(),"stopped before space");press(v.map,GLFW_KEY_SPACE);});
        waitFor("paid and stopped",v->{
            if(v.c.residing())return false;
            rested(v.c,started,purse,loaves);
            Survey.trace("HOMESTEAD_STAY elapsed="+(v.c.time-started)+" wages="+(purse-v.c.gold)+
                " consumed="+(loaves-v.c.cargo[0])+" site="+v.c.here);
            return true;
        });
        stage("lodging account",c->rested(c,started,purse,loaves));
    }
    private static void reply(View v){
        var actor=(Soldier)read("ConversationActor","current");
        var receipt=(Council.Sheet)read(v.council,"receipt");
        var memory=v.c.household.history().get(0);
        String line=memory.words();
        check(mode(v).equals("CLOSED")&&receipt!=null&&receipt.speaker()==24&&receipt.place()==WEDDING_SITE&&
            memory.site()==WEDDING_SITE&&memory.who()==0&&memory.day()==v.c.day()&&memory.title().equals(receipt.title())&&
            line.contains(v.c.sites.get(NEXT).name)&&String.join("",receipt.lines()).contains(line),"wrong relocation reply");
        check(actor!=null&&actor.getId()<0&&actor.houseId()==0&&v.mc.level.getEntity(actor.getId())==null&&
            line.equals(read(v.council,"voice"))&&line.equals(read("ConversationPortrait","sentence")),"silent or substituted partner");
        photo("accepted");
    }
    private static void plan(){
        opening=null;prior=null;fault=expected=null;signed=refused=loads=0;
        size(true,false);
        stage("independent civilian",HomesteadStage::prepare);
        SurveyTable.show(HOUSE,null);contract(HOUSE,BUY,180,false,"short");
        stage("earnings",c->{single(c,-1);check(c.gold==179,"charged despite shortfall");c.gold=900;});
        SurveyTable.show(HOUSE,"first-town");sign(HOUSE,BUY,-180,"purchase",c->single(c,FIRST));
        stage("registered deed",c->single(c,FIRST));
        stay();
        size(false,true);
        stage("second town",c->{move(c,NEXT,0);single(c,FIRST);check(!option(c,HOUSE,STAY).available(),"stayed from afar");});
        SurveyTable.show(HOUSE,"old-account");sign(HOUSE,EXCHANGE,-90,"move",c->single(c,NEXT));
        stage("new address",c->single(c,NEXT));
        stage("morning of the wedding",HomesteadStage::engagement);
        SurveyTable.show(WEDDING,null);sign(WEDDING,12,180,"wedding",c->residence(c,false));
        stage("still separate",c->{move(c,NEXT,1);separate(c);});
        act("no remote relocation",v->separate(v.c));
        stage("meet in person",c->{move(c,WEDDING_SITE,0);residence(c,false);});
        SurveyTable.show(HOME_LIFE,"before-invitation");sign(HOME_LIFE,INVITE,0,"invitation",HomesteadStage::invited);
        act("answer at departure",SurveyHomestead::reply);
        stage("relocated",c->{invited(c);move(c,NEXT,0);invited(c);});
        SurveyTable.show(HOME_LIFE,"together");
        stage("day thirteen",c->{move(c,NEXT,13);residence(c,true);});
        SurveyTable.show(HOME_LIFE,null);contract(HOME_LIFE,FOLLOW_ORDER,0,false,"not-yet");
        stage("day fourteen",c->{move(c,NEXT,1);residence(c,true);});
        SurveyTable.show(HOME_LIFE,null);sign(HOME_LIFE,FOLLOW_ORDER,0,"travel",HomesteadStage::together);
        stage("leave town",c->{move(c,FIRST,0);together(c);});
        SurveyTable.show(HOME_LIFE,"on-road");
        stage("restore original",c->{single(c,-1);check(c.time==60&&c.here==0,"not restored");},true);
        act("clean exit",v->{
            check(v.c.household.houseSite()<0&&v.c.household.partner()<0&&signed==6&&refused==2&&loads==14,
                "incomplete route "+signed+"/"+refused+"/"+loads);
            prior=null;opening=null;expected=null;
        });
    }
    static void tick(Minecraft mc){
        SurveyChapters.run(mc,"homestead",SurveyHomestead::plan,()->"signatures="+signed+" denied="+refused+" reloads="+loads);
    }
}

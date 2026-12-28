package cn.blockcrown;

import cn.blockcrown.sim.*;
import com.google.gson.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;

// Net's normal static initializer registers a Forge channel and all entities.
// Headless tests expose only the persistence codec. The launcher checks the
// initializer in both JARs, and no product class below is compiled from source.
final class Net {
    static final Gson JSON=new GsonBuilder().disableHtmlEscaping().create();
}

/** Standalone release test. The two VMs share only compressed SavedData files.
 * SRG names below are Minecraft 1.20.1's release names. Never run in a user save. */
public final class CheckHouseUpgrade {
    private static String sample="initialization";
    private static void check(boolean ok,String why){
        if(!ok)throw new AssertionError(sample+" / "+why);
    }
    private static final String[] CASES={"new","march","pending","veteran","friend","lord","history","companion"};
    private static File file(){return new File(sample+".dat");}

    private static void arrival(Campaign c,int site){
        var p=Realm.PLACES[site];
        c.setFoot(p.bx(),p.bz(),true);
        check(c.here==site,"arrival "+site);
    }
    private static void meeting(Campaign c,int page,int code){
        var sheet=Council.page(c,page);
        check(sheet!=null,"missing council "+page);
        for(var o:sheet.options())if((o.packet()&31)==code){
            check(o.available(),"council "+page+"/"+code+" "+o.blocked());
            c.command("council",page,o.packet());
            return;
        }
        throw new AssertionError(sample+" council "+page+"/"+code+" "+Arrays.toString(sheet.options()));
    }
    private static void talk(Campaign c,int code){
        var link=c.tales.links[0];int old=link.revision;
        c.command("talk",0,Tales.token(link,code));
        check(link.revision==old+1,"talk "+code+" "+c.message);
    }
    private static void story(Campaign c,int person,int action){
        var page=c.stories.page(c,person);
        for(var o:page.options())if((o.packet()&31)==action){
            check(o.available(),"chapter "+person+"/"+action+" "+o.blocked());
            c.command("story",person,o.packet());
            return;
        }
        throw new AssertionError(sample+" missing chapter "+person+"/"+action+" "+page.guide()+" "+Arrays.toString(page.options()));
    }
    private static void waitHours(Campaign c,int hours){
        check(hours>0&&hours<=24,"wait");
        int when=c.time+hours*Campaign.PER_HOUR;
        c.command("wait",hours,0);
        for(int i=0;i<1500&&c.time<when&&c.encounter<0;i++)c.tick();
        check(c.time==when,"clock "+c.time+"/"+when+" "+c.message);
    }
    private static void enlist(Campaign c){
        meeting(c,MusterRoll.INTRO,1);
        meeting(c,MusterRoll.OATH,2);
        check(c.career.rank==1&&c.roll.falseName(),"enlist");
    }
    private static void fight(Campaign c){
        var foe=c.parties.stream().filter(p->p.kind==1&&p.count>0).findFirst().orElseThrow();
        foe.x=c.x;foe.y=c.y;
        c.meet(c.parties.indexOf(foe));
        check(c.encounter>=0,"encounter");
        c.roll.fieldLoss(1);
        c.finishBattle(true,new int[]{1,0,0,0},2,0);
        check(c.battles==1&&c.victories==1&&c.roll.status(0)==1&&c.roll.rollPending(),
              "first battle "+c.battles+"/"+c.victories+"/"+c.roll.status(0)+"/"+c.roll.rollPending());
    }
    private static Campaign create(){
        var c=Campaign.create(143748L);
        switch(sample){
            case "new"->{}
            case "march"->{
                c.command("visage",Visage.preset(13),0);
                c.command("wear",0,2);
                c.command("hire",2,0);
                c.command("buy",0,1);
                check(c.count()==5&&c.cargo[0]==11&&c.gear.visage!=0&&c.gear.worn[0]==2,"market "+c.message);
                c.command("visit",1,0);
                for(int i=0;i<35;i++)c.tick();
                check(!c.path.isEmpty()&&!c.paused&&c.time>60,"march");
            }
            case "pending","veteran"->{
                enlist(c);
                fight(c);
                if(sample.equals("veteran")){
                    meeting(c,MusterRoll.ROLL,1);
                    check(!c.roll.rollPending(),"roll");
                }
            }
            case "friend","companion"->{
                if(sample.equals("companion"))enlist(c);
                var k=Roadfolk.ALL[0];
                arrival(c,k.home());talk(c,Tales.VILLAGE);
                c.command("buy",3,4);
                check(c.cargo[3]>=4,"wool "+c.message);
                arrival(c,k.refuge());talk(c,Tales.PROOF);talk(c,Tales.PUBLIC);
                if(c.tales.links[0].trust<3)talk(c,Tales.MAKE_GOOD);
                talk(c,Tales.INVITE);
                check(c.tales.with(0),"companion");
                if(sample.equals("companion")){
                    // Enlisted in the other faction, so meet only after dark.
                    waitHours(c,19-c.hour());
                    arrival(c,9);
                    fight(c);
                    check(c.tales.pending(0),"missing companion memory");
                    talk(c,Tales.AID);
                    story(c,0,2);
                    check(c.stories.stage(0)==1&&c.stories.choice(0,1)==2,"first companion chapter");
                }
            }
            case "lord","history"->{
                // Honest reachability setup: enough standing for an audience.
                // Never assign a choice, chapter stage, recruit or task result.
                c.renown=40;
                c.audience.bonds[11].trust=12;
                arrival(c,Dominion.SEATS[11]);
                story(c,19,1);
                check(c.stories.stage(19)==1&&c.stories.choice(19,1)==1,"lord act I "+c.message);
                waitHours(c,6);
                story(c,19,3);
                check(c.stories.busy(19)&&c.stories.stage(19)==1,"unfinished task "+c.message);
                if(sample.equals("history")){
                    arrival(c,30);story(c,19,10);
                    check(c.stories.stage(19)==2&&c.stories.choice(19,2)==3&&!c.stories.failed(19,2),"lord act II");
                }
            }
            default->throw new AssertionError(sample);
        }
        return c;
    }
    private static CompoundTag read(File file,int format)throws Exception{
        CompoundTag top=NbtIo.m_128937_(file);
        check(top.m_128451_("DataVersion")==3465,"not Minecraft 1.20.1");
        var data=top.m_128469_("data");
        check(data.m_128451_("version")==format,"ledger format "+format);
        check(data.m_128425_("state",7),"expected byte array");
        return data;
    }
    private static JsonObject state(CompoundTag tag){
        return JsonParser.parseString(new String(tag.m_128463_("state"),StandardCharsets.UTF_8)).getAsJsonObject();
    }
    private static void save(CampaignData record,File target)throws Exception{
        record.m_77762_();
        record.m_77757_(target);
        check(!record.m_77764_()&&target.isFile(),"save failed");
    }
    private static void write()throws Exception{
        check(!file().exists(),"refuse to replace existing file");
        Campaign original=create();
        save(new CampaignData(original),file());
        var tag=read(file(),4);
        JsonObject old=state(tag);
        check(old.has("storyVersion")&&old.has("roll")&&old.has("stories")&&!old.has("household")&&!old.has("honour"),"expected release v4");
        check(Net.JSON.toJsonTree(original).equals(old),"write mismatch");
        var decoded=CampaignData.load(tag);
        old.addProperty("paused",true);
        check(Net.JSON.toJsonTree(decoded.state).equals(old),"old reload mismatch");
        System.out.println("wrote "+sample+" v4 day="+original.day()+" bytes="+file().length());
    }
    private static int fields;
    /** New keys are permitted. No pre-existing value may silently disappear or
     * change, even deep inside a roster, former chapter or marching order. */
    private static void covered(String path,JsonElement old,JsonElement now){
        check(now!=null,"dropped "+path);
        if(old.isJsonObject()){
            check(now.isJsonObject(),"object "+path);
            for(var e:old.getAsJsonObject().entrySet())
                covered(path+"."+e.getKey(),e.getValue(),now.getAsJsonObject().get(e.getKey()));
        }else if(old.isJsonArray()){
            check(now.isJsonArray()&&old.getAsJsonArray().size()==now.getAsJsonArray().size(),"array "+path);
            for(int i=0;i<old.getAsJsonArray().size();i++)
                covered(path+"["+i+"]",old.getAsJsonArray().get(i),now.getAsJsonArray().get(i));
        }else{
            check(old.equals(now),"changed "+path+" "+old+" -> "+now);
            fields++;
        }
    }
    private static JsonObject json(Object o){return Net.JSON.toJsonTree(o).getAsJsonObject();}
    private static void familyIdle(Campaign c,boolean barred){
        var home=c.household;
        var old=json(c);
        check(home.valid(c)&&home.partner()==-1&&!home.openDate()&&!c.residing(),"unexpected partner or stay");
        var h=old.getAsJsonObject("household");
        for(String field:new String[]{"issue","adoptions","pledged","due","waiting","marriage","expect","arrival","flags","childTalk","guestMask"})
            check(h.get(field).getAsInt()==0,"automatic "+field);
        check(!h.get("deed").getAsBoolean()&&h.get("house").getAsInt()==-1,"automatic housing");
        var plans=h.getAsJsonObject("plans");
        check(!plans.get("seeking").getAsBoolean()&&plans.get("intention").getAsInt()==0&&
            plans.get("soloAt").getAsInt()==0&&!plans.get("domestic").getAsBoolean(),"automatic family decision");
        check(home.history().isEmpty()&&c.honour.history().isEmpty(),"invented family history or penalties");
        check(Council.page(c,720)==null&&Council.page(c,732)==null&&Council.page(c,733)==null,"unearned household pages");
        var people=Council.entries(c,Council.KINSHIP);
        for(int i=0;i<8;i++){
            int page=FamilyPages.KIN+i;
            var bond=home.progress(c,i);
            check(people.stream().filter(e->e.id()==page).count()==1,"directory "+i);
            check(bond.closed()==(barred&&i==5)&&!bond.met()&&bond.jobs()==0&&bond.wish()==0&&
                bond.choice()==0&&home.fondness(i)==0&&!home.friend(i),"wrong first meeting "+i);
            var sheet=Council.page(c,page);
            check(sheet!=null,"missing first contact "+i);
            if(bond.closed())check(sheet.speaker()<0&&sheet.options().length==0,"absent actor spoke");
        }
        check(json(c).equals(old),"opening pages changed state");
    }
    private static Campaign checkpoint(CampaignData data,boolean migrate)throws Exception{
        var expected=json(data.state);
        byte[] prior=Files.readAllBytes(file().toPath());
        if(migrate)check(data.m_77764_(),"upgrade not marked dirty");
        else data.m_77762_();
        data.m_77757_(file());
        check(!data.m_77764_(),"save failed");
        File backup=new File(file()+".bak");
        check(Arrays.equals(prior,Files.readAllBytes(backup.toPath())),"backup mismatch");
        read(backup,migrate?4:8);
        var fresh=read(file(),8);
        check(state(fresh).equals(expected),"resave lost fields");
        var clean=CampaignData.load(fresh);
        check(!clean.m_77764_()&&json(clean.state).equals(expected),"v8 reload replayed history");
        return clean.state;
    }
    private static void continuePlay(Campaign c){
        switch(sample){
            case "new"->{
                int money=c.gold,bread=c.cargo[0];
                c.command("buy",0,1);
                check(c.gold<money&&c.cargo[0]==bread+1,"market after upgrade");
                for(int i=0;i<3;i++)waitHours(c,24);
                check(c.day()==4,"time after upgrade");
                familyIdle(c,false);
            }
            case "march"->{
                check(c.count()==5&&c.gear.visage==Visage.preset(13)&&!c.path.isEmpty(),"formation");
                int when=c.time;double x=c.x,y=c.y;
                c.command("pause",0,0);
                for(int i=0;i<20;i++)c.tick();
                check(c.time>when&&(c.x!=x||c.y!=y),"stalled route");
                c.command("pause",0,0);
            }
            case "pending","veteran"->{
                boolean pending=sample.equals("pending");
                check(c.career.rank==1&&c.roll.falseName()&&c.roll.status(0)==1&&c.roll.rollPending()==pending,"service record");
                if(pending)meeting(c,MusterRoll.ROLL,1);
                check(!c.roll.rollPending(),"stale roll");
                for(int i=0;i<7;i++)waitHours(c,24);
                check(c.roll.status(0)==0&&c.count()==3&&c.roll.member(c,0,0)==0,"recovery");
                familyIdle(c,false);
            }
            case "friend"->{
                check(c.tales.with(0)&&c.tales.seats()==1&&c.stories.ever(0),"lost companion");
                talk(c,Tales.PART);
                check(!c.tales.with(0)&&c.tales.seats()==0,"cannot part with companion");
            }
            case "companion"->{
                check(c.tales.with(0)&&!c.tales.pending(0)&&c.stories.stage(0)==1&&
                    c.stories.choice(0,1)==2&&c.stories.page(c,0).history().length==1,"companion chapter or memory");
                check(c.roll.rollPending(),"lost first roll after companion reply");
                meeting(c,MusterRoll.ROLL,1);
                check(c.roll.rollDecision()==1&&!c.tales.pending(0),"replayed companion request");
                familyIdle(c,false);
            }
            case "lord"->{
                check(c.stories.busy(19)&&c.stories.stage(19)==1,"missing task");
                arrival(c,30);story(c,19,10);
                check(c.stories.stage(19)==2&&c.stories.choice(19,2)==3,"could not complete imported task");
                familyIdle(c,true);
            }
            case "history"->{
                check(!c.stories.busy(19)&&c.stories.stage(19)==2&&c.stories.choice(19,2)==3,"old decision");
                check(c.here==30,"expected a safe town");
                int before=c.gold;
                meeting(c,731,19);
                check(c.gold==before-180&&c.household.address(c,30)!=null,"deed");
                meeting(c,731,21);
                check(Council.page(c,733)!=null,"no voluntary adoption");
                meeting(c,733,3);
                check(Council.page(c,733)==null,"involuntary adoption");
                int at=c.household.place(c,0);
                arrival(c,at);
                meeting(c,710,1);
                meeting(c,710,2);
                meeting(c,710,13);
                check(c.household.friend(0)&&c.household.partner()<0&&c.household.progress(c,0).jobs()==0&&
                    c.household.progress(c,5).closed()&&!c.household.progress(c,5).met(),"optional friendship");
            }
            default->throw new AssertionError(sample);
        }
        check(c.paused,"expected a safe save point");
    }
    private static void test()throws Exception{
        var raw=read(file(),4);
        var old=state(raw);
        var record=CampaignData.load(raw);
        check(record.state.paused,"import must pause");
        old.addProperty("paused",true);
        fields=0;
        covered("",old,json(record.state));
        familyIdle(record.state,sample.equals("history"));
        var c=checkpoint(record,true);
        var before=json(c.household);
        c.household.restoreFirstMeetings(c);
        check(before.equals(json(c.household)),"replayed first meetings");
        continuePlay(c);
        var again=checkpoint(new CampaignData(c),false);
        check(again.household.valid(again),"invalid household after playing");
        System.out.println("PASS "+sample+" v4 -> v8, verified "+fields+" legacy values, played to day "+again.day()+", two backups and reloads");
    }
    public static void main(String[] args)throws Exception{
        check(args.length==2&&(args[0].equals("write")||args[0].equals("read")),"use tools/upgrade_house.py");
        Path dir=Path.of("").toRealPath();
        check(dir.getFileName().toString().startsWith("house-upgrade-")&&
            dir.getParent().getFileName().toString().equals("seaport36"),"dedicated test directory required");
        for(var type:new Class<?>[]{Campaign.class,CampaignData.class,Stories.class}){
            var source=Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
            check(Files.isSameFile(source,Path.of(args[1])),"wrong artifact "+type);
        }
        SharedConstants.m_142977_(); // Detect data version. No Minecraft bootstrap.
        int total=0;
        for(String key:CASES){
            sample=key;
            if(args[0].equals("write"))write();else test();
            total+=fields;
        }
        if(total>0)System.out.println("PASS house upgrade: "+CASES.length+" campaigns, "+total+" original leaf values");
    }
}

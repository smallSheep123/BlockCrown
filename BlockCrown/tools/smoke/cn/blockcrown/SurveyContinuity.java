package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;

import static cn.blockcrown.sim.Tales.*;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Reads only explicit, SHA-tagged copies of old demo ledgers. Never touches saves.
 * After the old state comparison, all staging and reloading happens in memory. */
final class SurveyContinuity {
    private static int facts,reloads;
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }
    private static JsonElement tree(CompoundTag data){
        check(data.getInt("version")==3||data.getInt("version")==CampaignData.FORMAT,"unexpected campaign version");
        return JsonParser.parseString(new String(data.getByteArray("state"),StandardCharsets.UTF_8));
    }
    private static CompoundTag save(Campaign c){
        return new CampaignData(c).save(new CompoundTag());
    }
    // Normalize only the explicit 0.3.5 service credit and load-time pause.
    // Everything else, including paths, equipment and old letters, stays exact.
    private static JsonElement expected(JsonElement original){
        var old=original.deepCopy().getAsJsonObject();
        var life=old.getAsJsonObject("career");
        int rank=life.get("rank").getAsInt(),realm=life.get("realm").getAsInt();
        int merit=life.get("merit").getAsInt(),fame=old.get("renown").getAsInt();
        int[] earned={0,0,2,6,11,18},standing={0,0,2,6,12,20};
        if(realm>=0&&realm<Dominion.CROWN&&rank>=1&&rank<5&&merit>=earned[rank+1]&&
            fame>=standing[rank+1]&&(rank<4||life.get("distinctions").getAsInt()>0))rank++;
        if(rank>=2){
            int band=Math.min(5,rank);
            life.addProperty("rank",rank);
            life.addProperty("merit",Math.max(merit,Career.NEED[band]));
            old.addProperty("renown",Math.max(fame,band==2?5:Career.STANDING[band]));
        }
        var tales=old.getAsJsonObject("tales");
        var links=tales.getAsJsonArray("links");
        for(int i=0;i<links.size();i++){
            var link=links.get(i).getAsJsonObject();
            int trust=Math.min(20,link.get("trust").getAsInt());
            link.addProperty("trust",i==tales.get("companion").getAsInt()?Math.max(3,trust):trust);
        }
        old.addProperty("paused",true);
        return old;
    }
    private static void retained(JsonElement old,JsonElement now,String key){
        check(now!=null,"missing "+key);
        if(old.isJsonObject()){
            check(now.isJsonObject(),"not object "+key);
            for(var entry:old.getAsJsonObject().entrySet())
                retained(entry.getValue(),now.getAsJsonObject().get(entry.getKey()),key+"."+entry.getKey());
        }else if(old.isJsonArray()){
            check(now.isJsonArray()&&old.getAsJsonArray().size()==now.getAsJsonArray().size(),"length "+key);
            int i=0;
            for(var v:old.getAsJsonArray()){
                retained(v,now.getAsJsonArray().get(i),key+"["+i+"]");
                i++;
            }
        }else{
            check(old.toString().equals(now.toString()),"changed "+key);
            facts++;
        }
    }
    private static Campaign reload(Campaign c)throws IOException{
        var boot=save(c);
        check(boot.getInt("version")==CampaignData.FORMAT,"new data still writable by older readers");
        var root=new CompoundTag();
        root.put("data",boot);
        var out=new ByteArrayOutputStream();
        NbtIo.writeCompressed(root,out);
        var tag=NbtIo.readCompressed(new ByteArrayInputStream(out.toByteArray())).getCompound("data");
        var loaded=CampaignData.load(tag).state;
        check(java.util.Arrays.equals(boot.getByteArray("state"),save(loaded).getByteArray("state")),
            "unstable state after save and load");
        reloads++;
        return loaded;
    }
    private static Campaign register(Campaign c)throws IOException{
        check(c.storyVersion==1&&c.roll.valid(c)&&c.roll.urgent()==317,"missing record");
        var before=tree(save(c));
        c.roll.migrate(c);
        check(before.equals(tree(save(c))),"repeat migration changed the ledger");
        var option=java.util.Arrays.stream(Council.page(c,317).options())
            .filter(o->(o.packet()&31)==2&&o.available()).findFirst().orElseThrow();
        c.command("council",317,option.packet());
        check(c.roll.urgent()!=317&&!c.roll.falseName()&&!c.roll.ghost(),"record not completed");
        c=reload(c);
        var done=tree(save(c));
        for(String key:new String[]{"gold","renown","troops","cargo","gear","company","career","tales"})
            check(before.getAsJsonObject().get(key).equals(done.getAsJsonObject().get(key)),"record changed "+key);
        c.command("council",317,option.packet());
        check(done.equals(tree(save(c))),"record packet replayed");
        return c;
    }
    private static void speak(Campaign c,int id,int action){
        var link=c.tales.links[id];
        int old=link.revision;
        c.command("talk",id,Tales.token(link,action));
        check(link.revision==old+1,"unavailable choice "+action+" for "+id+" / "+c.message);
    }
    private static void fight(Campaign c,FieldDeeds deeds){
        var foe=c.parties.stream().filter(p->p.kind==1).findFirst().orElseThrow();
        foe.x=c.x;foe.y=c.y;foe.inactiveUntil=0;foe.count=4;foe.camp=-1;
        c.meet(c.parties.indexOf(foe));
        check(c.encounter>=0,"cannot meet");
        c.finishBattle(true,new int[]{1,0,0,0},1,0,null,deeds);
    }
    private static void continueStory(Campaign c,int id,int option)throws IOException{
        var who=Roadfolk.ALL[id];
        var home=Realm.PLACES[who.home()];
        var refuge=Realm.PLACES[who.refuge()];
        // The comparison above includes the original wars. Only the disposable
        // follow-up scene needs passage to both ends of this companion's route.
        for(int place:new int[]{who.home(),who.refuge()}){
            int side=c.sites.get(place).faction;
            if(c.domain.hostile(c.career.realm,side))
                check(c.war.pause(c,c.career.realm,side,28),"cannot arrange passage");
        }
        c.cargo=new int[]{12,0,3,2,3,2};
        c.cargo[who.good()]+=who.amount();
        // Keep every named troop's seat when staging the two later fights.
        for(int arm=0;arm<3;arm++)c.troops[arm]=Math.max(c.troops[arm],arm==0?3:1);
        c.gold=300;c.morale=65;
        c.setFoot(home.bx(),home.bz(),true);
        speak(c,id,VILLAGE);
        c.setFoot(refuge.bx(),refuge.bz(),true);
        for(int action:new int[]{PROOF,PUBLIC,INVITE})speak(c,id,action);
        check(c.tales.with(id),"recruit");
        fight(c,new FieldDeeds(1,1,1,1,-1,-1));
        check(c.tales.waiting()==id,"missing first question");
        speak(c,id,LATER);
        c=reload(c);
        var memory=Aftermath.journal(c,id);
        check(c.tales.pending(id)&&c.tales.waiting()<0&&memory!=null&&!memory.quote().isBlank(),"lost bookmark");
        speak(c,id,LATER);
        check(c.tales.waiting()==id,"missing deferred question");
        int ticket=Tales.token(c.tales.links[id],option);
        speak(c,id,option);
        var committed=Aftermath.journal(c,id);
        c=reload(c);
        check(c.tales.links[id].aftermath.choice==option&&committed!=null&&committed.equals(Aftermath.journal(c,id)),
            "changed choice or note");
        // A stale click from before the save cannot charge the new ledger again.
        var current=tree(save(c));
        c.command("talk",id,ticket);
        check(current.equals(tree(save(c))),"answer replayed");
        c.time++;
        fight(c,null);
        c=reload(c);
        var echo=Aftermath.journal(c,id);
        check(echo!=null&&c.tales.links[id].aftermath.echoed==c.time&&echo.event().equals(memory.event())&&
            echo.note().equals(committed.note())&&!echo.quote().equals(committed.quote()),"echo/first battle mixed");
        var life=c.career;
        check(life.parries==1&&life.replies==1&&life.lanceHits==1&&life.covered==1,"lost or doubled deeds");
    }
    private static void run(Path base)throws Exception{
        Path dir=base.resolve("continuity");
        check(Files.isDirectory(dir,NOFOLLOW_LINKS)&&dir.toRealPath().getParent().equals(base.toRealPath()),
            "copy the old demo fixtures to continuity first");
        Path[] samples;
        try(var stream=Files.list(dir)){
            samples=stream.filter(p->p.getFileName().toString().matches("prior-[0-9a-f]{20}[.]dat"))
                .sorted().toArray(Path[]::new);
        }
        check(samples.length>0,"no fixtures");
        int branches=0,custom=0,veterans=0;
        for(Path p:samples){
            check(Files.isRegularFile(p,NOFOLLOW_LINKS)&&Files.size(p)<500000,"invalid fixture");
            byte[] bytes=Files.readAllBytes(p);
            String sha=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
            check(p.getFileName().toString().equals("prior-"+sha.substring(0,20)+".dat"),"wrong hash");
            var tag=NbtIo.readCompressed(new ByteArrayInputStream(bytes)).getCompound("data");
            check(tag.getInt("version")==3,"expected a v3 fixture");
            var old=tree(tag);
            check(!old.getAsJsonObject().getAsJsonObject("career").has("parries"),"expected 0.3.3");
            var migrated=CampaignData.load(tag);
            check(migrated.isDirty(),"upgraded V3 ledger not marked for saving");
            var c=migrated.state;
            retained(expected(old),tree(save(c)),"state");
            if(c.battles>0)veterans++;
            if(c.gear.visage!=0)custom++;
            var life=c.career;
            check(life.parries==0&&life.replies==0&&life.lanceHits==0&&life.covered==0,"invented deeds");
            for(var l:c.tales.links)check(l.aftermath==null,"invented aftermath");
            c=register(reload(c));
            int n=Roadfolk.ALL.length;
            continueStory(c,branches%n,branches/n%2==0?AID:ALTERNATIVE);
            branches++;
        }
        Survey.trace("CONTINUITY_OK ledgers="+samples.length+" facts="+facts+" veterans="+veterans+
            " custom="+custom+" branches="+branches+" reloads="+reloads+" stale="+branches+" registered="+branches);
    }
    static void tick(Minecraft mc){
        if(!(mc.screen instanceof CampaignScreen))return;
        try{
            run(mc.gameDirectory.toPath());
            Survey.complete(mc);
        }catch(Exception|AssertionError e){
            Survey.trace("CONTINUITY_ERROR "+e);
            e.printStackTrace();
            mc.stop();
        }
    }
}

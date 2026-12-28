package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Realm;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static cn.blockcrown.Survey.trace;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardOpenOption.CREATE_NEW;

/** Development-only. Exercises the real open request twice in a fresh disposable world.
 * Refuse to touch any ledger until the new-world identity and absent paths are proven. */
final class SurveyLedger {
    private static final long SEED=143748L;
    private static int age,stage;
    private static volatile int ready;
    private static volatile String failure;
    private static Path ledger,backup;
    private static byte[] futureBytes,goodBytes;
    private static Vec3 start;
    private static ListTag inventory;
    private static float health;
    private static int slot,xp;

    private static void require(boolean ok,String why){
        if(!ok)throw new AssertionError(why);
    }
    private static Path sandbox(ServerPlayer p,Path saves) throws IOException {
        var server=p.getServer();
        var name=Survey.scratch;
        require("ledger".equals(System.getProperty("blockcrown.survey"))&&
            name!=null&&name.matches("Survey[0-9]{13}"),"no fresh survey id");
        var world=server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        require(world.getFileName().toString().equals(name)&&!Files.isSymbolicLink(world)&&
            world.toRealPath().equals(saves.toRealPath().resolve(name))&&
            server.getWorldData().getLevelName().equals("Marches Test")&&
            server.overworld().getSeed()==SEED,"wrong world");
        require(p.level()==server.overworld()&&server.isSingleplayerOwner(p.getGameProfile())&&
            p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&p.isAlive()&&p.onGround()&&
            !p.isPassenger()&&!p.getPersistentData().contains(Battle.BACKUP),"unsafe starting player");
        Path data=world.resolve("data");
        if(Files.notExists(data,NOFOLLOW_LINKS))Files.createDirectory(data);
        require(Files.isDirectory(data,NOFOLLOW_LINKS)&&data.toRealPath().equals(world.toRealPath().resolve("data")),
            "unexpected data folder");
        return data;
    }
    private static CampaignData read(Path file) throws IOException {
        return CampaignData.load(NbtIo.readCompressed(file.toFile()).getCompound("data"));
    }
    private static void legacy(int version){
        Campaign c=Campaign.create(SEED);
        c.sites.subList(version==1?8:24,c.sites.size()).clear();
        c.parties.subList(version==1?11:24,c.parties.size()).clear();
        c.gold=1865;
        c.domain.enemies=new int[]{16,0,16,0,5};
        c.career.realm=4;
        var json=Net.JSON.toJsonTree(c).getAsJsonObject();
        for(var row:json.getAsJsonArray("parties"))row.getAsJsonObject().remove("deserters");
        for(String key:new String[]{"tales","audience","war","fronts","roll","mission","compact","stories","storyVersion"})
            json.remove(key);
        var tag=new CompoundTag();
        tag.putInt("version",version);
        tag.putString("state",json.toString());
        var upgraded=CampaignData.load(tag);
        require(upgraded.isDirty()&&upgraded.state.paused&&upgraded.state.gold==1865&&
            upgraded.state.sites.size()==Realm.PLACES.length&&upgraded.state.parties.size()==48,
            "lost progress migrating v"+version);
        require(upgraded.state.storyVersion==1&&upgraded.state.roll.urgent()==317,"missing service upgrade");
        require(upgraded.state.parties.stream().filter(b->b.deserters).count()==2,"missing old warband v"+version);
        if(version==2)require(upgraded.state.career.realm==Dominion.CROWN,"old crown index");
    }
    private static void bands(Campaign c){
        var old=Net.JSON.toJsonTree(c).getAsJsonObject();
        var parties=old.getAsJsonArray("parties");
        int first=-1,ordinary=-1;
        for(int i=0;i<parties.size();i++){
            parties.get(i).getAsJsonObject().remove("deserters");
            var p=c.parties.get(i);
            if(p.deserters)first=i;
            else if(p.kind==1)ordinary=i;
        }
        require(first>=0&&ordinary>=0,"missing outlaw fixtures");
        var tag=new CompoundTag();
        for(int v:new int[]{3,CampaignData.FORMAT}){
            tag.putInt("version",v);tag.putString("state",old.toString());
            var restored=CampaignData.load(tag);
            require(restored.isDirty()&&restored.state.parties.stream().filter(p->p.deserters).count()==2&&
                restored.state.parties.get(first).deserters&&!restored.state.parties.get(ordinary).deserters,
                "legacy warband not migrated v"+v);
            var marked=restored.state.parties.get(first);
            var plain=restored.state.parties.get(ordinary);
            String name=marked.name;marked.name=plain.name;plain.name=name;
            var second=CampaignData.load(restored.save(new CompoundTag())).state;
            require(second.parties.get(first).deserters&&!second.parties.get(ordinary).deserters,
                "renaming changed a signed warband v"+v);
        }
        var sample=parties.get(first).getAsJsonObject();
        sample.addProperty("deserters",false);
        tag.putString("state",old.toString());
        require(CampaignData.load(tag).state.parties.stream().noneMatch(p->p.deserters),"mixed ledger inferred names");
        sample.addProperty("deserters","true");expectFailure(old,"deserters string");
        sample.addProperty("deserters",1);expectFailure(old,"deserters number");
        sample.add("deserters",com.google.gson.JsonNull.INSTANCE);expectFailure(old,"deserters null");
        sample.addProperty("deserters",true);sample.addProperty("faction",1);expectFailure(old,"deserters with a lord");
        sample.addProperty("faction",-1);sample.addProperty("kind",0);expectFailure(old,"merchant enlistment");
    }
    private static void prepare(Path data,ServerPlayer p) throws IOException {
        String base="blockcrown_"+p.getStringUUID()+".dat";
        ledger=data.resolve(base);backup=data.resolve(base+".bak");
        require(Files.notExists(ledger,NOFOLLOW_LINKS)&&Files.notExists(backup,NOFOLLOW_LINKS),"ledger already exists");
        start=p.position();inventory=p.getInventory().save(new ListTag());slot=p.getInventory().selected;
        health=p.getHealth();xp=p.totalExperience;
        legacy(1);legacy(2);
        var malformed=new CompoundTag();
        malformed.putInt("version",3);malformed.putString("state","{}");
        try{CampaignData.load(malformed);throw new AssertionError("empty JSON accepted");}
        catch(IllegalArgumentException expected){/* An empty object is not a new player. */}

        var c=Campaign.create(SEED);
        bands(c);
        c.paused=false;c.gold=1847;c.message="风帆港".repeat(9000);
        var tag=new CompoundTag();
        tag.putInt("version",3);tag.putString("state",Net.JSON.toJson(c));
        var sample=CampaignData.load(tag);
        require(sample.isDirty(),"version 3 upgrade should be saved");
        var record=sample.save(new CompoundTag());
        var fields=Net.JSON.toJsonTree(c).getAsJsonObject();
        for(String key:new String[]{"storyVersion","roll","war","stories","mission","fronts","domain","compact"}){
            var cut=fields.deepCopy();cut.remove(key);
            var bad=new CompoundTag();bad.putInt("version",4);bad.putString("state",cut.toString());
            try{CampaignData.load(bad);throw new AssertionError("missing "+key+" was accepted");}
            catch(IllegalArgumentException expected){/* No default history for a truncated V4. */}
        }
        int length=record.getByteArray("state").length;
        require(record.contains("state",Tag.TAG_BYTE_ARRAY)&&length>65535&&record.getInt("version")==CampaignData.FORMAT,
            "long ledger was not stored as bytes");
        // Never place a normal ledger under the live key. Verify the production file
        // writer in its own new subdirectory, including rotation on the second save.
        Path temp=Files.createTempDirectory(data,"ledger-check-");
        Path file=temp.resolve(base),prior=temp.resolve(base+".bak");
        sample.setDirty();sample.save(file.toFile());
        require(!sample.isDirty()&&Files.notExists(prior,NOFOLLOW_LINKS),"first save");
        goodBytes=Files.readAllBytes(file);
        var loaded=read(file);
        require(loaded.state.paused&&loaded.state.gold==1847&&loaded.state.message.equals(c.message),"round trip");
        loaded.state.gold=2491;loaded.setDirty();loaded.save(file.toFile());
        require(!loaded.isDirty()&&read(file).state.gold==2491&&read(prior).state.gold==1847&&
            Arrays.equals(goodBytes,Files.readAllBytes(prior)),"backup did not preserve previous ledger");
        var old=fields.deepCopy();
        for(String key:new String[]{"honour","household","relations","naval","siegeTrain"}){
            var cut=fields.deepCopy();
            if(key.equals("siegeTrain")){
                cut.getAsJsonObject("domain").remove(key);old.getAsJsonObject("domain").remove(key);
            }else{cut.remove(key);old.remove(key);}
            var bad=new CompoundTag();bad.putInt("version",CampaignData.FORMAT);bad.putString("state",cut.toString());
            try{CampaignData.load(bad);throw new AssertionError("missing "+key+" was accepted");}
            catch(IllegalArgumentException expected){/* A damaged V5 must not reset a household or fleet. */}
        }
        var priorTag=new CompoundTag();priorTag.putInt("version",4);priorTag.putString("state",old.toString());
        var migrated=CampaignData.load(priorTag);
        require(migrated.isDirty()&&migrated.state.gold==1847&&migrated.state.household!=null&&
            !migrated.state.naval.sailing()&&migrated.state.domain.siegeTrain!=null,"migrating a v4 ledger");
        LegacyFamilyChecks.run();
        trace("LEDGER_FAMILY v4 firstContact=true failed=true order=true deadline=true idempotent=true");
        // v5 has the original solitary travelling specialist, with no wagon fields yet.
        var v5=fields.deepCopy();
        // A real v5 did not own the new histories. Do not let a v6-shaped
        // fixture mask a broken old-save constructor or a missing migration.
        earlyHistory(v5);
        var events=v5.getAsJsonObject("relations");
        events.remove("oar");events.remove("wall");
        for(String key:new String[]{"original","freeDay","freeAt","brokenDay","brokenAt"})
            events.getAsJsonObject("gates").remove(key);
        var statecraft=v5.getAsJsonObject("compact");
        statecraft.getAsJsonObject("bulletins").remove("dispatches");
        statecraft.getAsJsonObject("decrees").getAsJsonObject("orders").remove("council");
        v5.getAsJsonObject("naval").remove("calls");
        v5.getAsJsonObject("domain").getAsJsonObject("siegeTrain").remove("supply");
        v5.remove("wagon");var lead=v5.getAsJsonObject("tales");
        lead.remove("riders");lead.addProperty("companion",3);
        var relation=lead.getAsJsonArray("links").get(3).getAsJsonObject();
        relation.addProperty("phase",cn.blockcrown.sim.Tales.FRIEND);
        relation.addProperty("trust",11);
        var mid=new CompoundTag();mid.putInt("version",5);mid.putString("state",v5.toString());
        var single=CampaignData.load(mid);
        require(single.isDirty()&&single.state.tales.with(3)&&single.state.tales.seats()==1&&
            single.state.tales.links[3].trust==11&&single.state.wagon.pages(single.state).isEmpty(),"v5 lost traveller");
        var party=single.state.tales;
        for(int id:new int[]{0,1,2}){
            var link=party.links[id];link.site=single.state.here;
            link.phase=cn.blockcrown.sim.Tales.FRIEND;link.trust=6;
            single.state.command("talk",id,cn.blockcrown.sim.Tales.token(link,cn.blockcrown.sim.Tales.INVITE));
        }
        var four=CampaignData.load(single.save(new CompoundTag()));
        require(four.state.tales.companion==3&&four.state.tales.riders==7&&four.state.tales.seats()==4,"v7 lost party");
        for(int variant=0;variant<23;variant++){
            var cut=Net.JSON.toJsonTree(four.state).getAsJsonObject();
            var wagon=cut.getAsJsonObject("wagon");var crew=cut.getAsJsonObject("tales");
            switch(variant){
                case 0->cut.remove("wagon");
                case 1->crew.remove("riders");
                case 2->crew.addProperty("riders",15);
                case 3->crew.addProperty("riders",23);
                case 4->crew.addProperty("companion",-1);
                case 5->crew.addProperty("active",0);
                case 6->wagon.remove("answer");
                case 7->wagon.getAsJsonArray("when").remove(0);
                case 8->wagon.addProperty("last",10);
                case 9->wagon.addProperty("flags",Double.valueOf(0.5));
                case 10->wagon.remove("chatAnswer");
                case 11->wagon.getAsJsonArray("chatWhen").remove(1);
                case 12->wagon.getAsJsonArray("chatAnswer").set(1,new com.google.gson.JsonPrimitive(2));
                case 13->wagon.getAsJsonArray("rested").set(0,new com.google.gson.JsonPrimitive(99999999));
                case 14->wagon.getAsJsonArray("boarded").set(4,new com.google.gson.JsonPrimitive(9));
                case 15->wagon.getAsJsonArray("boarded").set(2,new com.google.gson.JsonPrimitive("1"));
                case 16->crew.getAsJsonArray("links").get(0).getAsJsonObject().addProperty("parted",2);
                case 17->crew.getAsJsonArray("links").get(7).getAsJsonObject().remove("parted");
                case 18->wagon.addProperty("lossWitnesses",256);
                case 19->wagon.addProperty("lossId",0);
                case 20->wagon.addProperty("defeatWitnesses",1);
                case 21->wagon.addProperty("lossAt",-1);
                case 22->{ // one answer in each ledger at the same instant
                    wagon.addProperty("last",1);
                    for(String name:new String[]{"answer","chatAnswer","when","chatWhen"})
                        wagon.getAsJsonArray(name).set(1,new com.google.gson.JsonPrimitive(name.toLowerCase(java.util.Locale.ROOT).endsWith("when")?2:1));
                }
            }
            var bad=new CompoundTag();bad.putInt("version",CampaignData.FORMAT);bad.putString("state",cut.toString());
            try{CampaignData.load(bad);throw new AssertionError("bad wagon accepted "+variant);}
            catch(IllegalArgumentException expected){/* Never reset a paid or remembered choice. */}
        }
        var good=Net.JSON.toJsonTree(four.state).getAsJsonObject();
        int damaged=0;
        String[] missing={"relations.oar","relations.oar.phase","relations.oar.voided","relations.oar.repairedOn",
            "relations.gates.original","relations.gates.freeAt","relations.gates.brokenDay","relations.wall",
            "relations.wall.stays","relations.wall.serial","compact.decrees.orders.council","compact.decrees.orders.council.rotation",
            "compact.bulletins.dispatches","compact.bulletins.dispatches.clashed","compact.bulletins.dispatches.held",
            "domain.siegeTrain.supply","domain.siegeTrain.supply.gate","domain.siegeTrain.stores",
            "naval.calls","naval.calls.escorts","naval.traffic","naval.traffic.bonded","naval.traffic.manifests",
            "naval.salvage.taken","naval.fleet.vessels","roll.colours","roll.colours.fiefs","relations.field.familiar",
            "household.growth","household.growth.children","household.growth.rewarded",
            "compact.congress.ending.childEnding","compact.congress.ending.sealName","career.roadCall","career.passedOrder"};
        for(String key:missing){
            var cut=good.deepCopy();
            var parent=cut;
            String[] chain=key.split("\\.");
            for(int step=0;step<chain.length-1;step++)parent=parent.getAsJsonObject(chain[step]);
            require(parent.remove(chain[chain.length-1])!=null,"no fixture "+key);
            expectFailure(cut,key);
            damaged++;
        }
        var first=good.deepCopy();
        earlyHistory(first);
        var legacyFleet=first.getAsJsonObject("naval").getAsJsonObject("traffic");
        legacyFleet.remove("paid");legacyFleet.remove("tolls");
        for(var row:first.getAsJsonObject("war").getAsJsonArray("nations"))row.getAsJsonObject().remove("reportDay");
        var oldWagon=first.getAsJsonObject("wagon");
        oldWagon.getAsJsonArray("when").set(3,new com.google.gson.JsonPrimitive(2));
        oldWagon.getAsJsonArray("answer").set(3,new com.google.gson.JsonPrimitive(1));
        oldWagon.addProperty("last",1);
        var oldSix=new CompoundTag();
        oldSix.putInt("version",6);oldSix.putString("state",first.toString());
        var six=CampaignData.load(oldSix);
        require(six.isDirty()&&six.state.tales.seats()==4,"missing early-v6 fields");
        String oldStory=six.state.wagon.pages(six.state).stream().filter(e->e.id()==3&&e.day()==1)
            .findFirst().orElseThrow().selected();
        require(!oldStory.isEmpty(),"v6 answer lost");
        var seven=CampaignData.load(six.save(new CompoundTag()));
        require(seven.state.wagon.pages(seven.state).stream().anyMatch(e->e.id()==3&&e.day()==1&&e.selected().equals(oldStory)),
            "night story changed on second load");
        var oldFamily=good.deepCopy();
        var family=oldFamily.getAsJsonObject("household");
        family.remove("growth");family.addProperty("issue",1);family.addProperty("adoptions",1);
        family.getAsJsonArray("mother").set(0,new com.google.gson.JsonPrimitive(0));
        family.getAsJsonArray("births").set(0,new com.google.gson.JsonPrimitive(four.state.day()-6*112));
        family.getAsJsonArray("steps").set(0,new com.google.gson.JsonPrimitive(4));
        var ending=oldFamily.getAsJsonObject("compact").getAsJsonObject("congress").getAsJsonObject("ending");
        ending.remove("childEnding");ending.remove("sealName");
        var oldTag=new CompoundTag();oldTag.putInt("version",7);oldTag.putString("state",oldFamily.toString());
        var inherited=CampaignData.load(oldTag);
        require(inherited.isDirty()&&inherited.state.household.children()==1,"v7 lost adopted child");
        var familyPage=cn.blockcrown.sim.Council.page(inherited.state,747);
        require(familyPage!=null&&!familyPage.title().isBlank()&&familyPage.title().equals(cn.blockcrown.sim.KinPortrait.nameOf(inherited.state,0))&&familyPage.options().length==0,"orphan first name lost");
        var resumed=CampaignData.load(inherited.save(new CompoundTag()));
        require(familyPage.title().equals(cn.blockcrown.sim.Council.page(resumed.state,747).title()),"adoption name changed on second load");
        for(int variant=0;variant<88;variant++){
            var cut=good.deepCopy();var rel=cut.getAsJsonObject("relations");
            var gates=rel.getAsJsonObject("gates");
            var wall=rel.getAsJsonObject("wall");
            var naval=cut.getAsJsonObject("naval");
            var table=cut.getAsJsonObject("household").getAsJsonObject("table");
            var pirates=naval.getAsJsonObject("traffic");
            var household=cut.getAsJsonObject("household").getAsJsonArray("people").get(0).getAsJsonObject();
            var politics=cut.getAsJsonObject("compact").getAsJsonObject("congress");
            var state=cut.getAsJsonObject("war").getAsJsonArray("nations").get(1).getAsJsonObject();
            switch(variant){
                case 0->gates.getAsJsonArray("original").remove(0);
                case 1->gates.getAsJsonArray("freeDay").set(0,new com.google.gson.JsonPrimitive(0.75));
                case 2->gates.getAsJsonArray("brokenAt").set(0,new com.google.gson.JsonPrimitive("0"));
                case 3->wall.addProperty("serial",4294967296L);
                case 4->wall.getAsJsonArray("stays").set(0,Net.JSON.toJsonTree(java.util.Map.of("side",1,"until",Campaign.PER_DAY)));
                case 5->wall.getAsJsonArray("stays").remove(1);
                case 6->rel.getAsJsonObject("oar").addProperty("scorched","true");
                case 7->cut.getAsJsonObject("naval").getAsJsonObject("calls").addProperty("won",1);
                case 8->cut.getAsJsonObject("compact").getAsJsonObject("bulletins").getAsJsonObject("dispatches").getAsJsonArray("lost").add(0);
                case 9->cut.getAsJsonObject("compact").getAsJsonObject("decrees").getAsJsonObject("orders")
                    .getAsJsonObject("council").addProperty("revision",1.25);
                case 10->naval.getAsJsonObject("traffic").getAsJsonArray("screens").set(0,new com.google.gson.JsonPrimitive("false"));
                case 11->naval.getAsJsonObject("fleet").addProperty("watch","0");
                case 12->naval.getAsJsonObject("fleet").addProperty("watch",3);
                case 13->naval.add("invoice",new com.google.gson.JsonObject());
                case 14->naval.getAsJsonArray("released").remove(2);
                case 15->naval.getAsJsonArray("released").set(1,new com.google.gson.JsonPrimitive("0"));
                case 16->household.addProperty("wishDay",0.0);
                case 17->household.addProperty("ashesDay",4294967296L);
                case 18->household.addProperty("boatsBack","false");
                case 19->household.addProperty("wishLine",false);
                case 20->politics.getAsJsonObject("ending").addProperty("returned","0");
                case 21->politics.getAsJsonObject("ending").addProperty("returned",8);
                case 22->state.add("shipment",new com.google.gson.JsonObject());
                case 23->state.add("shipment",Net.JSON.toJsonTree(java.util.Map.of("day",1,"seller",0,"bread",4,
                    "from",0,"item",1,"quantity",2,"value",8,"sponsored","false")));
                case 24->rel.getAsJsonArray("ties").get(7).getAsJsonObject().addProperty("receipt",0);
                case 25->politics.getAsJsonObject("crises").getAsJsonArray("events").set(1,
                    Net.JSON.toJsonTree(java.util.Map.of("withdrew","false")));
                case 26->household.addProperty("uneasy",1);
                case 27->table.remove("kinSite");
                case 28->table.addProperty("kidAsked",2);
                case 29->table.addProperty("lastDefeat",1.5);
                case 30->table.addProperty("castle",0);
                case 31->table.addProperty("counselDay","1");
                case 32->table.addProperty("reunited","false");
                case 33->table.addProperty("alarm",2);
                case 34->table.addProperty("kinSite",1);
                case 35->politics.getAsJsonObject("ending").addProperty("childrenAway","true");
                case 36->politics.getAsJsonObject("ending").addProperty("children",3);
                case 37->politics.getAsJsonObject("ending").remove("childAge");
                case 38->pirates.getAsJsonArray("breach").set(0,new com.google.gson.JsonPrimitive(1.1));
                case 39->pirates.getAsJsonArray("hands").remove(1);
                case 40->pirates.remove("yard");
                case 41->naval.addProperty("beacon",true);
                case 42->naval.addProperty("lookout","1");
                case 43->cut.getAsJsonObject("fieldRecord").addProperty("settlement",false);
                case 44->cut.getAsJsonObject("household").addProperty("table",false);
                case 45->cut.getAsJsonObject("roll").getAsJsonObject("colours").addProperty("served","1");
                case 46->cut.getAsJsonObject("roll").getAsJsonObject("colours").addProperty("defended",0.5);
                case 47->rel.getAsJsonObject("field").addProperty("familiar",true);
                case 48->rel.getAsJsonObject("field").addProperty("familiar",65536);
                case 49->state.addProperty("reportDay","0");
                case 50->state.addProperty("reportDay",-1);
                case 51->state.addProperty("reportDay",Integer.MAX_VALUE);
                case 52->pirates.addProperty("paid","0");
                case 53->pirates.addProperty("tolls",1.5);
                case 54->pirates.add("tolls",new com.google.gson.JsonArray());
                case 55->cut.getAsJsonObject("career").addProperty("passedOrder","false");
                case 56->cut.getAsJsonObject("career").addProperty("roadCall",42);
                case 57->cut.getAsJsonObject("fieldRecord").addProperty("repulsed","true");
                case 58->cut.getAsJsonObject("professions").addProperty("sales","1");
                case 59->cut.getAsJsonObject("professions").remove("days");
                case 60->cut.getAsJsonObject("professions").getAsJsonArray("chosen").set(1,new com.google.gson.JsonPrimitive(1));
                case 61->cut.getAsJsonObject("professions").getAsJsonArray("credited").set(3,new com.google.gson.JsonPrimitive(2));
                case 62->cut.getAsJsonObject("domain").getAsJsonObject("siegeTrain").addProperty("masonry",true);
                case 63->cut.getAsJsonObject("career").getAsJsonObject("roads").addProperty("due","0");
                case 64->cut.getAsJsonObject("career").getAsJsonObject("roads").getAsJsonArray("reopen").remove(1);
                case 65->cut.getAsJsonArray("parties").get(0).getAsJsonObject().addProperty("hardened","false");
                case 66->cut.getAsJsonObject("career").getAsJsonObject("roads").getAsJsonArray("frontUntil").remove(1);
                case 67->cut.getAsJsonObject("professions").addProperty("greeted","true");
                case 68->cut.getAsJsonObject("professions").addProperty("greeted",true);
                case 69->cut.getAsJsonObject("household").getAsJsonObject("growth").addProperty("keeper",0);
                case 70->cut.getAsJsonObject("household").getAsJsonObject("growth").addProperty("lastSeal","0");
                case 71->cut.getAsJsonObject("household").getAsJsonObject("growth").getAsJsonArray("children").remove(0);
                case 72->cut.getAsJsonObject("household").getAsJsonObject("growth").getAsJsonArray("children").get(0).getAsJsonObject().remove("trip");
                case 73->cut.getAsJsonObject("household").getAsJsonObject("growth").getAsJsonArray("children").get(0).getAsJsonObject().addProperty("beside",1);
                case 74->cut.getAsJsonObject("household").getAsJsonObject("growth").getAsJsonArray("children").get(0).getAsJsonObject().addProperty("given",17);
                case 75->cut.getAsJsonObject("household").getAsJsonObject("growth").getAsJsonArray("children").get(0).getAsJsonObject().addProperty("craft",1);
                case 76->cut.getAsJsonObject("naval").add("voyage",new com.google.gson.JsonObject());
                case 77->cut.getAsJsonObject("compact").getAsJsonObject("congress").getAsJsonObject("ending").addProperty("sealName",18);
                case 78->naval.getAsJsonObject("calls").remove("dismissed");
                case 79->naval.getAsJsonObject("calls").getAsJsonArray("dauntedAt").remove(1);
                case 80->naval.getAsJsonObject("calls").getAsJsonArray("daunts").set(0,new com.google.gson.JsonPrimitive("0"));
                case 81->naval.getAsJsonObject("calls").getAsJsonArray("dauntedAt").set(0,new com.google.gson.JsonPrimitive(-1));
                case 82->rel.getAsJsonArray("ties").get(3).getAsJsonObject().addProperty("paidLoanDay","0");
                case 83->rel.getAsJsonArray("ties").get(3).getAsJsonObject().add("practice",new com.google.gson.JsonArray());
                case 84->rel.getAsJsonArray("ties").get(1).getAsJsonObject().remove("paidLoanDay");
                case 85->cut.getAsJsonObject("enterprise").remove("shops");
                case 86->cut.getAsJsonObject("enterprise").getAsJsonArray("shops").remove(1);
                case 87->cut.getAsJsonObject("enterprise").getAsJsonArray("shops").set(0,new com.google.gson.JsonObject());
            }
            expectFailure(cut,"campaign "+variant);
            damaged++;
        }
        require(damaged==123,"damaged count");
        trace("LEDGER_ROUNDTRIP version="+CampaignData.FORMAT+" bytes="+length+" migrated=1,2,3,4,5,6,7 travellers=4 nightStory=true brokenWagons=23 histories="+damaged+" rejectedEmpty=true required=13 backup=true");

        record.putInt("version",CampaignData.FORMAT+1);
        var root=new CompoundTag();
        root.put("data",record);
        NbtUtils.addCurrentDataVersion(root);
        try(var out=Files.newOutputStream(ledger,CREATE_NEW)){NbtIo.writeCompressed(root,out);}
        futureBytes=Files.readAllBytes(ledger);
        require(NbtIo.readCompressed(ledger.toFile()).getCompound("data").getInt("version")==CampaignData.FORMAT+1,"fixture version");
    }
    private static void earlyHistory(com.google.gson.JsonObject root){
        var naval=root.getAsJsonObject("naval");
        for(String key:new String[]{"chatAnswer","chatWhen","rested","boarded","lossAt","lossId","lossWitnesses","defeatWitnesses"})
            root.getAsJsonObject("wagon").remove(key);
        for(var link:root.getAsJsonObject("tales").getAsJsonArray("links"))link.getAsJsonObject().remove("parted");
        root.remove("professions");
        root.getAsJsonObject("career").remove("roads");
        for(var x:root.getAsJsonArray("parties"))x.getAsJsonObject().remove("hardened");
        root.getAsJsonObject("career").remove("roadCall");
        root.getAsJsonObject("career").remove("passedOrder");
        root.getAsJsonObject("roll").remove("colours");
        root.getAsJsonObject("relations").getAsJsonObject("field").remove("familiar");
        naval.getAsJsonObject("fleet").remove("watch");
        naval.remove("invoice");naval.remove("released");naval.remove("beacon");naval.remove("lookout");
        for(var extra:new String[]{"breach","hands","yard"})naval.getAsJsonObject("traffic").remove(extra);
        root.getAsJsonObject("household").remove("table");
        root.getAsJsonObject("household").remove("growth");
        if(root.has("fieldRecord"))root.getAsJsonObject("fieldRecord").remove("settlement");
        for(var person:root.getAsJsonObject("household").getAsJsonArray("people"))
            for(var key:new String[]{"wishDay","ashesDay","boatsBack","wishLine","uneasy"})
                person.getAsJsonObject().remove(key);
        var council=root.getAsJsonObject("compact").getAsJsonObject("congress");
        for(var extra:new String[]{"returned","children","childAge","childrenAway","childEnding","sealName"})
            council.getAsJsonObject("ending").remove(extra);
        for(var event:council.getAsJsonObject("crises").getAsJsonArray("events"))
            if(!event.isJsonNull())event.getAsJsonObject().remove("withdrew");
        for(var nation:root.getAsJsonObject("war").getAsJsonArray("nations"))
            nation.getAsJsonObject().remove("shipment");
        for(var deal:root.getAsJsonObject("relations").getAsJsonArray("ties"))
            deal.getAsJsonObject().remove("receipt");
    }
    private static void expectFailure(com.google.gson.JsonObject cut,String id){
        var bad=new CompoundTag();
        bad.putInt("version",CampaignData.FORMAT);bad.putString("state",cut.toString());
        try{CampaignData.load(bad);throw new AssertionError("bad current history accepted "+id);}
        catch(IllegalArgumentException expected){/* Corrupt history, not a new encounter. */}
    }
    private static void verify(ServerPlayer p,boolean withBackup) throws IOException {
        require(CampaignData.get(p)==null,"unreadable ledger replaced with a playable campaign");
        p.serverLevel().getDataStorage().save();
        require(Arrays.equals(futureBytes,Files.readAllBytes(ledger)),"future ledger overwritten");
        require(withBackup?Arrays.equals(goodBytes,Files.readAllBytes(backup)):Files.notExists(backup,NOFOLLOW_LINKS),
            "unexpected backup rotation or recovery");
        require(p.position().distanceToSqr(start)<.001&&p.getHealth()==health&&p.totalExperience==xp&&
            p.getInventory().selected==slot&&inventory.equals(p.getInventory().save(new ListTag())),"player changed");
        trace("LEDGER_REFUSED version="+(CampaignData.FORMAT+1)+" backup="+withBackup+" unchanged=true player=true");
        if(!withBackup)Files.write(backup,goodBytes,CREATE_NEW);
    }
    private static void server(Minecraft mc,int pass){
        Path saves=mc.gameDirectory.toPath().resolve("saves");
        SurveyTowns.drive(mc,p->{
            try{
                var data=sandbox(p,saves);
                if(pass==1)prepare(data,p);
                else{
                    require(ledger.getParent().equals(data),"world changed");
                    verify(p,pass==3);
                }
                ready=pass;
            }catch(IOException|RuntimeException|AssertionError ex){
                failure=ex instanceof AssertionError?ex.getMessage():ex.getClass().getSimpleName();
            }
        });
    }
    static void tick(Minecraft mc){
        if(++age>350)failure="timeout stage "+stage;
        if(mc.screen instanceof CampaignScreen||mc.level==null||mc.level.dimension()!=Level.OVERWORLD)
            failure="campaign opened or dimension changed";
        if(failure!=null){
            trace("LEDGER_ERROR "+failure);trace("LEDGER_END errors=1");mc.stop();return;
        }
        if(stage==0){stage=1;server(mc,1);return;}
        if((stage==1||stage==3)&&ready==(stage+1)/2){
            Net.send("open",0,0);stage++;age=0;return;
        }
        if((stage==2||stage==4)&&age>=20){stage++;server(mc,(stage+1)/2);return;}
        if(stage==5&&ready==3){
            trace("LEDGER_END attempts=2 unopened=true preserved=true errors=0");
            stage++;Survey.complete(mc);
        }
    }
}

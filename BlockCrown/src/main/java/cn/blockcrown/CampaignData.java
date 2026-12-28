package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Chronicle;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Frontier;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Roadfolk;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.Visage;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** One account per player per world. Only the integrated server owns the ledger. */
final class CampaignData extends SavedData {
    // Version 3 readers must not silently drop the new cast and war histories on save.
    static final int FORMAT=8;
    final Campaign state;
    CampaignData(Campaign state) { this.state = state; }

    // DimensionDataStorage.get also returns null when deserialization throws. Never use
    // computeIfAbsent here: it would replace an existing damaged or newer campaign.
    @javax.annotation.Nullable
    static CampaignData get(ServerPlayer p) {
        var world=p.getServer().overworld();
        var storage=world.getDataStorage();
        String key="blockcrown_"+p.getStringUUID();
        CampaignData data=storage.get(CampaignData::load,key);
        if(data!=null)return data;
        Path folder=p.getServer().getWorldPath(LevelResource.ROOT).resolve("data");
        if(!Files.notExists(folder.resolve(key+".dat"),LinkOption.NOFOLLOW_LINKS)||
           !Files.notExists(folder.resolve(key+".dat.bak"),LinkOption.NOFOLLOW_LINKS)){
            p.sendSystemMessage(Component.literal("§c战役账本读取失败，已停止开图。请退出世界，备份存档并核对版本与账本。"));
            return null;
        }
        data=new CampaignData(Campaign.create(world.getSeed()));
        storage.set(key,data);
        return data;
    }

    static CampaignData load(CompoundTag t) {
        int version=t.getInt("version");
        if(version<1||version>FORMAT)throw new IllegalArgumentException("Unsupported campaign format "+version);
        String json=t.contains("state",Tag.TAG_BYTE_ARRAY)
                ?new String(t.getByteArray("state"),StandardCharsets.UTF_8):t.getString("state");
        var root=JsonParser.parseString(json);
        if(!root.isJsonObject())throw new IllegalArgumentException("Invalid campaign data");
        var fields=root.getAsJsonObject();
        if(version>=4){
            // Gson's constructors have defaults for pre-history saves. A missing section
            // in a new ledger is corruption, never permission to start that arc over.
            for(String name:new String[]{"career","domain","chronicle","gear","company","tales","audience","stories",
                    "war","fronts","compact","roll","mission","storyVersion","troops","cargo","sites","parties","path"})
                if(!fields.has(name)||fields.get(name).isJsonNull())throw new IllegalArgumentException("Missing "+name);
            if(version>=5){
                for(String name:new String[]{"honour","household","relations","naval","enterprise","governor","smithy","spoils","talents","tourney","lineup","fieldRecord"})
                    if(!fields.has(name)||!fields.get(name).isJsonObject())throw new IllegalArgumentException("Missing "+name);
                // A missing ledger is not an empty one. This also rejects truncated arrays before constructor defaults run.
                for(String[] section:new String[][]{{"lineup","leaders","orders"},{"talents","earned","chosen","last"},
                        {"fieldRecord","proficiency","roll","changes","acquired"},{"household","people","memories","births","steps","mother"},
                        {"smithy","rack","supplied","receipts"},{"governor","posts"},{"honour","gains","debts","restore","recent"}}){
                    var entry=fields.getAsJsonObject(section[0]);
                    for(int i=1;i<section.length;i++)if(!entry.has(section[i])||!entry.get(section[i]).isJsonArray())
                        throw new IllegalArgumentException("Missing "+section[0]+"."+section[i]);
                }
                for(String[] section:new String[][]{{"spoils","action","day","place","paid","experience","morale"},
                        {"smithy","revision","practice","ready","made","delivered","broken","worn"}}){
                    var entry=fields.getAsJsonObject(section[0]);
                    for(int i=1;i<section.length;i++)if(!entry.has(section[i])||!entry.get(section[i]).isJsonPrimitive()||
                            !entry.getAsJsonPrimitive(section[i]).isNumber()||!entry.get(section[i]).getAsString().matches("-?[0-9]{1,10}"))
                        throw new IllegalArgumentException("Malformed "+section[0]+"."+section[i]);
                }
                if(!fields.get("company").isJsonObject()||!fields.getAsJsonObject("company").has("parole")||
                        !fields.getAsJsonObject("company").get("parole").isJsonObject())
                    throw new IllegalArgumentException("Missing company.parole");
                var escort=fields.getAsJsonObject("company").getAsJsonObject("parole");
                if(!escort.has("people")||!escort.get("people").isJsonArray()||!escort.has("serial")||!escort.has("revision"))
                    throw new IllegalArgumentException("Missing company.parole.people");
                if(!fields.get("domain").isJsonObject()||!fields.getAsJsonObject("domain").has("siegeTrain"))
                    throw new IllegalArgumentException("Missing siege reserve");
            }
            if(version>=6)LedgerFields.verify(fields,version);
            else LedgerFields.family(fields,version);
        }
        boolean bands=LedgerFields.legacyWarbands(fields);
        var state=Net.JSON.fromJson(fields,Campaign.class);
        if(state==null)throw new IllegalArgumentException("Missing campaign state");
        if(bands)LedgerFields.restoreLegacyWarbands(state);
        if(version==1)state=Campaign.migrate(state);
        if(version==2)state=Frontier.expand(state);
        if(version<8&&state.household!=null)state.household.restoreChildren(state);
        if(state.storyVersion<0||state.storyVersion>1||version>=4&&state.storyVersion==0)
            throw new IllegalArgumentException("Unsupported campaign history "+state.storyVersion);
        boolean upgrade=state.storyVersion==0;
        if(upgrade){
            validate(state);
            state.roll.migrate(state);
        }
        validate(state);
        boolean serviceUpgrade=state.roll.restoreService(state);
        if(version<5)state.honour.inherit(state);
        boolean rosterUpgrade=state.roster.upgradeLegacy(state);
        boolean escorted=state.company.parole.restore(state);
        boolean successionUpgrade=state.compact.decrees.resumeSuccession(state);
        if(version>=6&&!state.tales.validSeats(state))throw new IllegalArgumentException("Invalid traveller list");
        boolean departures=state.stories.restoreDepartures(state);
        if(!state.tales.validSeats(state))throw new IllegalArgumentException("Invalid migrated traveller list");
        boolean restoredCopies=state.compact.congress.ending.world()==0&&state.stories.restoreCopies(state);
        if(version<5&&!fields.has("household"))state.household.restoreFirstMeetings(state);
        if(!Visage.valid(state.gear.visage))state.gear.visage=0;
        Chronicle.resume(state);
        state.paused=true;
        CampaignData data=new CampaignData(state);
        if(version<FORMAT||upgrade||serviceUpgrade||escorted||rosterUpgrade||successionUpgrade||departures||restoredCopies||bands)data.setDirty();
        return data;
    }
    // A syntactically valid, truncated JSON object can contain Gson's default empty lists.
    // Check the dimensions used for direct indexing by the first screen and the simulation.
    private static void validate(Campaign c){
        if(c.sites==null||c.sites.size()!=Realm.PLACES.length||c.parties==null||c.parties.isEmpty()||
           c.here< -1||c.here>=c.sites.size()||c.encounter< -1||c.encounter>=c.parties.size()||
           c.domain==null||c.domain.enemies==null||c.domain.enemies.length!=Dominion.CROWN+1||
           c.career==null||c.career.roads==null||!c.career.roads.valid(c)||c.career.rank<0||c.career.rank>7||c.career.realm<Dominion.FREE||c.career.realm>Dominion.CROWN||
           c.career.attached< -1||c.career.attached>=c.parties.size()||c.career.join< -1||c.career.join>=c.parties.size()||
           c.domain.marshal< -1||c.domain.marshal>=c.parties.size()||c.domain.siege< -1||c.domain.siege>=c.sites.size()||
           c.company==null||c.gear==null||
           c.troops==null||c.troops.length!=Campaign.UNITS.length||c.cargo==null||c.cargo.length!=Campaign.GOODS.length||
           c.company.wounded==null||c.company.wounded.length!=Campaign.UNITS.length||
           c.tales==null||c.tales.links==null||c.tales.links.length!=Roadfolk.ALL.length||
           c.audience==null||c.audience.bonds==null||c.audience.bonds.length!=Dominion.LORDS.length||
           c.log==null||c.path==null||!Double.isFinite(c.x)||!Double.isFinite(c.y))
            throw new IllegalArgumentException("Incomplete campaign record");
        for(var s:c.sites)if(s==null||s.name==null||s.faction<0||s.faction>Dominion.AMBER||
           s.faction==Dominion.AMBER&&s!=c.sites.get(Dominion.AMBER_GATE)||
            s.stock==null||s.stock.length!=Campaign.GOODS.length||s.production==null||
            s.production.length!=Campaign.GOODS.length||s.watch==null||s.watch.length!=Campaign.UNITS.length)
            throw new IllegalArgumentException("Invalid town record");
        for(var p:c.parties)if(p==null||p.path==null||p.denUntil<0||p.denUntil>0&&p.kind!=1||
                p.deserters&&(p.kind!=1||p.faction!=-1)||!Double.isFinite(p.x)||!Double.isFinite(p.y))
            throw new IllegalArgumentException("Invalid party record");
        if(c.domain.marshal>=0){
            var leader=c.parties.get(c.domain.marshal);
            if(leader.kind!=Dominion.NOBLE||leader.hero<0||leader.hero>=Dominion.LORDS.length)
                throw new IllegalArgumentException("Invalid siege commander");
        }
        for(Integer tile:c.path)if(tile==null||tile<0||tile>=Terrain.W*Terrain.H)
            throw new IllegalArgumentException("Invalid march route");
        for(var link:c.tales.links)if(link==null)throw new IllegalArgumentException("Missing relationship");
        for(var bond:c.audience.bonds)if(bond==null)throw new IllegalArgumentException("Missing audience");
        if(c.household==null||c.honour==null||c.relations==null||c.naval==null||c.enterprise==null||c.governor==null||c.smithy==null||c.spoils==null||c.talents==null||c.tourney==null||c.lineup==null||c.fieldRecord==null||c.domain.siegeTrain==null||
           c.company.parole==null||!c.company.parole.valid(c)||c.roster==null||!c.roster.valid(c)||c.mission==null||!c.mission.valid(c)||c.routes==null||!c.routes.valid(c)||
           c.postTerms==null||!c.postTerms.valid(c)||
           c.stories==null||c.war==null||c.compact==null||c.fronts==null||c.roll==null||
           c.wagon==null||!c.wagon.valid(c)||!c.stories.valid(c)||!c.war.valid(c)||!c.compact.valid(c)||!c.fronts.valid(c)||!c.roll.valid(c)||
           !c.honour.valid(c)||!c.household.valid(c)||!c.relations.valid(c)||!c.naval.valid(c)||!c.enterprise.valid(c)||!c.governor.valid(c)||!c.smithy.valid(c)||!c.talents.valid()||c.professions==null||!c.professions.valid(c)||!c.tourney.valid(c)||!c.lineup.valid()||!c.fieldRecord.valid()||!c.spoils.valid(c)||!c.domain.siegeTrain.valid(c))
            throw new IllegalArgumentException("Invalid campaign history");
    }
    @Override public CompoundTag save(CompoundTag t) {
        t.putInt("version",FORMAT);
        // Long multi-army routes can exceed the modified UTF-8 limit of a single NBT string.
        t.putByteArray("state",Net.JSON.toJson(state).getBytes(StandardCharsets.UTF_8));
        return t;
    }

    /** Stage a complete Minecraft-format tag beside the target. Keep the last good file
     * under a distinct name, and leave the dirty flag set after any failed write. */
    @Override public void save(File file){
        if(!isDirty())return;
        Path dest=file.toPath(),dir=dest.toAbsolutePath().getParent(),tmp=null,copy=null;
        try{
            CompoundTag tag=new CompoundTag();
            tag.put("data",save(new CompoundTag()));
            NbtUtils.addCurrentDataVersion(tag);
            tmp=Files.createTempFile(dir,"blockcrown-",".tmp");
            NbtIo.writeCompressed(tag,tmp.toFile());
            if(!Files.notExists(dest,LinkOption.NOFOLLOW_LINKS)){
                if(!Files.isRegularFile(dest,LinkOption.NOFOLLOW_LINKS))throw new IOException("Expected regular campaign file");
                copy=Files.createTempFile(dir,"blockcrown-prior-",".tmp");
                Files.copy(dest,copy,StandardCopyOption.REPLACE_EXISTING);
                replace(copy,dir.resolve(file.getName()+".bak"));
                copy=null;
            }
            replace(tmp,dest);
            tmp=null;
            setDirty(false);
        }catch(IOException|RuntimeException e){
            LogUtils.getLogger().error("Failed to save campaign {}. Will retry at next save.",file,e);
        }finally{
            discard(tmp);discard(copy);
        }
    }
    private static void replace(Path from,Path to)throws IOException{
        try{Files.move(from,to,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
        catch(AtomicMoveNotSupportedException ex){Files.move(from,to,StandardCopyOption.REPLACE_EXISTING);}
    }
    private static void discard(Path tmp){
        if(tmp==null)return;
        try{Files.deleteIfExists(tmp);}catch(IOException e){LogUtils.getLogger().warn("Unable to clear staging file {}",tmp,e);}
    }
}

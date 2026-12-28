package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Chronicle;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalTraffic;
import cn.blockcrown.sim.Realm;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Version 6 writes whole campaign ledgers. Check the actual JSON before Gson
 * can turn an omitted section into a new, playable default. Older saves are
 * upgraded by CampaignData instead. Domain validators still check the values
 * and relationships after decoding.
 */
final class LedgerFields {
    private LedgerFields(){}
    /** This distinction predates version eight in the world but not in the
     * save schema. Once any party has the marker, unmarked rows stay false.
     * No renamed or newly added band can then gain an enlistment offer. */
    static boolean legacyWarbands(JsonObject root){
        var parties=root.get("parties");
        if(parties==null||!parties.isJsonArray())return false;
        boolean old=true;
        for(var item:parties.getAsJsonArray()){
            var row=object(item,"party");
            if(row.has("deserters")){
                flags(row,"deserters");
                old=false;
            }
        }
        return old;
    }
    static void restoreLegacyWarbands(Campaign c){
        for(var p:c.parties)
            p.deserters=p.kind==1&&p.faction==-1&&("鹿角逃兵".equals(p.name)||"雪口逃兵".equals(p.name)); // legacy-entry
    }
    static void verify(JsonObject root,int version){
        int sites=Realm.PLACES.length,sides=Dominion.CROWN+1;
        // Earlier records stored an untyped tail in 'answer'. Keep that original
        // sentence neutral instead of guessing the speaker from punctuation.
        var history=section(root,"chronicle");
        if(history.has("pages")){
            JsonElement source=history.get("pages");
            if(!source.isJsonArray()||source.getAsJsonArray().size()>Chronicle.LIMIT)
                throw new IllegalArgumentException("Malformed chronicle.pages");
            for(var raw:source.getAsJsonArray()){
                var row=object(raw,"chronicle.page");
                if(!row.has("answerRole"))continue;
                long role=number(row.get("answerRole"),"chronicle.answerRole");
                if(role<Chronicle.ORIGINAL||role>Chronicle.RESULT)
                    throw new IllegalArgumentException("Unknown chronicle.answerRole");
                if(role!=Chronicle.ORIGINAL){
                    string(row,"answer");
                    if(row.get("answer").getAsString().isBlank())
                        throw new IllegalArgumentException("Missing chronicle.answer");
                }
            }
        }
        if(root.has("professions")){
            var work=section(root,"professions");
            integers(work,"sales");
            if(work.has("greeted"))flags(work,"greeted");
            columns(work,cn.blockcrown.sim.Talents.COUNT,"earned","chosen","days","credited");
        }
        var service=section(root,"career");
        if(service.has("roads")){
            var duty=section(service,"roads");
            integers(duty,"kind","to","realm","merit","due","revision","line","told","local","notice");
            columns(duty,sites,"reopen","frontUntil","grainUntil");
        }
        JsonElement parties=root.get("parties");
        if(parties==null||!parties.isJsonArray())throw new IllegalArgumentException("Malformed parties");
        for(var item:parties.getAsJsonArray()){
            var party=object(item,"party");
            if(party.has("hardened"))flags(party,"hardened");
        }
        if(version>=7||service.has("roadCall"))string(service,"roadCall");
        if(version>=7||service.has("passedOrder"))flags(service,"passedOrder");
        var wagon=section(root,"wagon");
        integers(wagon,"flags","last");
        flags(wagon,"watch");
        columns(wagon,9,"when","answer");
        var tales=section(root,"tales");
        integers(tales,"riders","companion","active");
        if(version>=7||wagon.has("boarded")||wagon.has("rested")||wagon.has("chatWhen")||wagon.has("chatAnswer")){
            columns(wagon,8,"boarded","rested","chatWhen","chatAnswer");
            integers(wagon,"lossAt","lossId","lossWitnesses","defeatWitnesses");
            for(var link:array(tales,"links",8))integers(object(link,"traveller"),"parted");
        }

        var oar=section(root,"relations.oar");
        integers(oar,"phase","port","first","second","remaining","day","ended","revision","repairedOn");
        flags(oar,"paid","voided","homePort","away","spoke","heard");
        // Early v6 stories did not track a prior fire. Never coerce "false" or 0.
        for(String key:new String[]{"scorched","denied","receipt"})if(oar.has(key))flags(oar,key);
        // Fields added during v6 are absent in the first v6 ledgers. If present
        // preserve their actual JSON types instead of accepting lossy coercion.
        if(root.has("audience")&&section(root,"audience").has("bonds")){
            for(var row:array(section(root,"audience"),"bonds",Dominion.LORDS.length)){
                var bond=object(row,"bonds");
                if(bond.has("recallAid"))flags(bond,"recallAid");
            }
        }
        for(var row:array(section(root,"relations"),"ties",Dominion.HOLDER)){
            var deal=object(row,"ties");
            if(deal.has("receipt"))string(deal,"receipt");
            if(version>=8||deal.has("paidLoanDay"))integers(deal,"paidLoanDay");
            if(deal.has("practice"))columns(deal,40,"practice");
        }
        if(version>=8||root.has("enterprise")){
            for(var cell:array(section(root,"enterprise"),"shops",cn.blockcrown.sim.Enterprise.LIMIT)){
                if(cell.isJsonNull())continue;
                var shop=object(cell,"shop");
                integers(shop,"site","kind","funds","stock","opening","runs","paid","sold");
                flags(shop,"resting","hold");number(shop.get("revenue"),"revenue");number(shop.get("outlay"),"outlay");
                if(version>=8||shop.has("last")||shop.has("idle")||shop.has("moved")){
                    integers(shop,"lastCost","lastGross","lastItem","lastAccepted","moved","idle");
                    if(shop.has("last")){
                        string(shop,"last");
                        cn.blockcrown.sim.Enterprise.Workshop.valueOf(shop.get("last").getAsString());
                    }
                }
            }
        }
        var roll=section(root,"roll");
        if(version>=7||roll.has("colours")){
            var flags=section(roll,"colours");
            integers(flags,"first","served","seen","turn","revision","post","destination","warAt",
                "sovereign","outset","refuge","deadline","choice","fallen","lastWar","claims","letterDay","liege");
            number(flags.get("fiefs"),"fiefs");number(flags.get("defended"),"defended");
        }
        var field=section(root,"relations.field");
        if(version>=7||field.has("familiar"))integers(field,"familiar");
        family(root,version);
        if(root.has("fieldRecord")){
            var record=section(root,"fieldRecord");
            if(record.has("repulsed"))flags(record,"repulsed");
            if(record.has("settlement"))string(record,"settlement");
            if(record.has("commands")){
                var commands=record.get("commands");
                if(!commands.isJsonArray()||commands.getAsJsonArray().size()>3)throw new IllegalArgumentException("Malformed commands");
                for(var element:commands.getAsJsonArray()){
                    var command=object(element,"commands");
                    integers(command,"group","id","relayed","steadied");flags(command,"acting");
                    if(command.has("advanced"))integers(command,"advanced");
                }
            }
        }
        for(var row:array(section(root,"war"),"nations",sides)){
            var nation=object(row,"nations");
            if(nation.has("reportDay"))integers(nation,"reportDay");
            if(nation.has("shipment")){
                var receipt=section(nation,"shipment");
                integers(receipt,"day","seller","bread","from","item","quantity","value");
                flags(receipt,"sponsored");
            }
        }
        var crises=section(root,"compact.congress.crises");
        for(var entry:array(crises,"events",4)){
            if(entry.isJsonNull())continue;
            var incident=object(entry,"events");
            if(incident.has("withdrew"))flags(incident,"withdrew");
        }
        var gates=section(root,"relations.gates");
        integers(gates,"edition","last","at");
        columns(gates,sites,"next","until","owner","original");
        columns(gates,Dominion.AMBER+1,"freeDay","freeAt","brokenDay","brokenAt");
        var wall=section(root,"relations.wall");
        integers(wall,"serial");
        flags(wall,"spent");
        for(var it:array(wall,"stays",sites)){
            if(it.isJsonNull())continue;
            if(!it.isJsonObject())throw new IllegalArgumentException("Malformed stay");
            integers(it.getAsJsonObject(),"hero","side","until");
            flags(it.getAsJsonObject(),"broken");
        }

        var papers=section(root,"compact.bulletins.dispatches");
        integers(papers,"change","field","stand");
        columns(papers,sides*(sides-1)/2,"clashed");
        columns(papers,sites,"changed","held","lost");
        var council=section(root,"compact.decrees.orders.council");
        integers(council,"revision","rotation","service","lastNotice","lastTent");
        for(String key:new String[]{"live","last"})if(council.has(key)){
            var march=section(council,key);
            integers(march,"side","foe","goal","chief","wing","rank","opened","departure",
                "answer","actor","scout","result","end","notice","credit","attended","mainLoss","wingLoss");
            flags(march,"direct","names","alias","recalled","tomorrow","surrendered","urgent","wheel");
        }

        var train=section(root,"domain.siegeTrain");
        if(train.has("masonry"))flags(train,"masonry");
        integers(train,"equipped","building","finish","repairAt","repairDue","approach","sortieAt");
        number(train.get("stores"),"stores");
        columns(section(train,"supply"),Dominion.CROWN,"gate","placed");

        var calls=section(root,"naval.calls");
        integers(calls,"passes","escorts","refused","said","valour","landed","attendees");
        flags(calls,"named","second","patched","boarded","won","missing");
        if(version>=8||calls.has("daunts")||calls.has("dauntedAt")||calls.has("dismissed"))
            columns(calls,2,"daunts","dauntedAt","dismissed");
        if(calls.has("memory")){
            var memory=section(calls,"memory");
            integers(memory,"prior","arrows","trip","tick","from","to","port","aboard","outcome","damage","cargo","gained","lost","dead");
            flags(memory,"joined","fled","timedOut","verified","aimed","struck","sunk");
            columns(memory,11,"battles");
        }
        var fleet=section(root,"naval.fleet");
        flags(fleet,"bow","belt","together");
        columns(fleet,2,"vessels");
        if(fleet.has("watch"))integers(fleet,"watch");
        var naval=section(root,"naval");
        if(naval.has("voyage"))integers(section(naval,"voyage"),"trip","from","to","kind","opening","paid","toll",
            "wages","loot","received","closing","port");
        for(String key:new String[]{"beacon","lookout"})if(naval.has(key))integers(naval,key);
        if(naval.has("invoice"))integers(section(naval,"invoice"),"day","from","to","item","count",
            "stock","cash","source","issuer","target","receiver");
        if(naval.has("released"))columns(naval,Naval.ports().length,"released");
        var trade=section(root,"naval.traffic");
        int ports=Naval.ports().length,ships=NavalTraffic.SHIPS,merchants=NavalTraffic.TRADERS;
        array(trade,"legs",ships);array(trade,"manifests",merchants);
        columns(trade,ships-merchants,"refit","loot");
        if(trade.has("paid")||trade.has("tolls")){
            integers(trade,"paid");
            columns(trade,ships-merchants,"tolls");
        }
        if(trade.has("breach")||trade.has("hands")||trade.has("yard"))
            columns(trade,ships-merchants,"breach","hands","yard");
        columns(trade,ships,"retry");
        columns(trade,ports,"risk","huntedUntil");
        columns(trade,ports*Campaign.GOODS.length,"bonded");
        columns(trade,Dominion.CROWN,"guardDay","supplyWeek");
        for(String key:new String[]{"screens","covered"})
            for(var v:array(trade,key,merchants))requireFlag(v,key);
        var salvage=section(root,"naval.salvage");
        array(salvage,"taken",ships-merchants);
        integers(salvage,"lastCredit","returned","resold","recovered");
    }
    /** Pre-v5 books need not have a household, and several v8 revisions predate
     * independent homes and individual codas. Missing additions retain their
     * historical defaults. An explicit null or a coercible string is not a
     * missing field. Household.valid and Afterword.valid enforce relationships. */
    static void family(JsonObject root,int version){
        if(version>=5||root.has("household")){
            integer(root.get("time"),"time");
            int today=root.get("time").getAsInt()/Campaign.PER_DAY+1;
            household(section(root,"household"),version,today);
        }
        if(version>=6)familyEnding(section(root,"compact.congress.ending"),version);
        else if(root.has("compact")){
            var compact=section(root,"compact");
            if(compact.has("congress")){
                var congress=section(compact,"congress");
                if(congress.has("ending"))familyEnding(section(congress,"ending"),version);
            }
        }
    }
    private static void household(JsonObject family,int version,int today){
        optionalInts(family,"pair","pledged","wedding","realm","due","missed","marriage","waiting","reconsider",
            "affinity","lastLetter","lastVisit","nearDays","plan","land","move","homecoming","held","bail",
            "separated","apartUntil","flags","reported","rumour","visitors","chosenHouse","parents","house",
            "estateLevel","travelFlags","partyMask","changeName","stay","lastStay","lastFeast","enacted",
            "version","signed","guestMask","cohabit","kinship","ward","expect","arrival","issue","childTalk",
            "guardian","adoptions");
        optionalFlags(family,"deed","letterDue","inWar","displaced","hadThrone","formerlyDisplaced",
            "counsellor","knows","ceremonyShifted");
        for(String key:new String[]{"births","mother","steps"})
            if(version>=5||family.has(key))columns(family,2,key);
        if(version>=5||family.has("memories"))for(var row:list(family,"memories",24)){
            var event=object(row,"memory");
            integers(event,"day","who","site");string(event,"title");string(event,"words");
        }
        if(family.has("account"))integers(section(family,"account"),"house","begin","last","days","wages","consumed","bought","paid","limit");
        if(family.has("plans")){
            var plan=section(family,"plans");
            optionalInts(plan,"intention","shelter","adoptedAt","soloAge","soloAt","invitationDay");
            optionalFlags(plan,"seeking","domestic","residencePending","openDate","trial");
        }
        if(version>=8||family.has("growth")){
            var growth=section(family,"growth");
            integers(growth,"keeper","lastSeal","handovers");flags(growth,"rewarded");
            for(var row:array(growth,"children",2)){
                var child=object(row,"child");
                integers(child,"given","craft","close","trip","letter","job","visit","waitTo","sealTo");
                flags(child,"heard","delayed","beside");
                optionalInts(child,"farewell","adoptedAt","care","defeat","moved","root","refuge","escaped",
                    "tutor","studied","trade","post","posted","decided");
                optionalFlags(child,"homeStudy","hereByChoice");
            }
        }
        if(version>=8||family.has("table")){
            var table=section(family,"table");
            integers(table,"kinSite","kinVoice","kinDay","kinVisits","counselDay","crownChoice","alarm",
                "kidAsked","lastDefeat","castle","besieger","opened","answerDay","lastQuestion");
            flags(table,"reunited");
        }
        if(version>=5||family.has("people"))for(var row:array(family,"people",8)){
            var bond=object(row,"people");
            optionalInts(bond,"state","affinity","met","chats","letters","lastTalk","lastLetter","lastContact",
                "lastWitness","seen","jobs","lastJob","choice","declined","reply","termsAt","unavailable",
                "updated","visits","kinDays","home","wish","promised","until","grainDue","wishDay","ashesDay",
                "notice","grievance","speaker","day","site");
            optionalFlags(bond,"boatsBack","uneasy","fixed","seized","quiet","restored","parentLetter");
            if(bond.has("wishLine"))string(bond,"wishLine");
            if(bond.has("line"))string(bond,"line");
            // Dates and former high-water marks can unlock social choices
            // even when the corresponding relationship has since changed.
            bounded(bond,0,today,"disputed","confessed","friendDay","replyDay");
            bounded(bond,0,today+28,"retry");
            bounded(bond,0,cn.blockcrown.sim.Household.AFFINITY_LIMIT,"best");
            bounded(bond,0,255,"credit","truth");
            bounded(bond,0,1,"injury");
            bounded(bond,0,2,"limits");
            if(bond.has("job")){
                var job=section(bond,"job");
                optionalInts(job,"kind","started","until","cursor","hours","target","blocked","amount","good");
                optionalFlags(job,"achieved","expired","paid");
                if(job.has("response"))string(job,"response");
                for(var stop:list(job,"stops",3))integer(stop,"stops");
            }
        }
    }
    private static void familyEnding(JsonObject ending,int version){
        if(version>=8||ending.has("childEnding")||ending.has("sealName"))integers(ending,"childEnding","sealName");
        optionalInts(ending,"returned","family","apart");
        if(ending.has("cityAtSeal"))string(ending,"cityAtSeal");
        if(ending.has("children")||ending.has("childAge")||ending.has("childrenAway")){
            integers(ending,"children","childAge");
            flags(ending,"childrenAway");
        }
        if(ending.has("personal")){
            // A single keeper has no additional rows. A missing list also
            // carries meaning: older seals recorded no individual outcomes.
            var entries=list(ending,"personal",2);
            for(var row:entries){
                var record=object(row,"personal");
                integers(record,"address","years","craft","trade","kind","date");
                string(record,"town");
            }
        }
    }
    private static void bounded(JsonObject row,int min,int max,String... keys){
        for(String key:keys)if(row.has(key)){
            long value=number(row.get(key),key);
            if(value<min||value>max)throw new IllegalArgumentException("Out of range "+key);
        }
    }
    private static void optionalInts(JsonObject row,String... keys){
        for(String key:keys)if(row.has(key))integer(row.get(key),key);
    }
    private static void optionalFlags(JsonObject row,String... keys){
        for(String key:keys)if(row.has(key))requireFlag(row.get(key),key);
    }
    private static JsonArray list(JsonObject obj,String key,int max){
        var list=obj.get(key);
        if(list==null||!list.isJsonArray()||list.getAsJsonArray().size()>max)
            throw new IllegalArgumentException("Malformed list "+key);
        return list.getAsJsonArray();
    }
    private static JsonObject object(JsonElement row,String name){
        if(row==null||!row.isJsonObject())throw new IllegalArgumentException("Malformed "+name);
        return row.getAsJsonObject();
    }
    private static void string(JsonObject row,String name){
        JsonElement value=row.get(name);
        if(value==null||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("Expected string "+name);
    }
    private static JsonObject section(JsonObject root,String path){
        for(String key:path.split("\\.")){
            JsonElement child=root.get(key);
            if(child==null||!child.isJsonObject())throw new IllegalArgumentException("Missing "+path);
            root=child.getAsJsonObject();
        }
        return root;
    }
    private static JsonArray array(JsonObject obj,String key,int size){
        JsonElement list=obj.get(key);
        if(list==null||!list.isJsonArray()||list.getAsJsonArray().size()!=size)
            throw new IllegalArgumentException("Malformed array "+key);
        return list.getAsJsonArray();
    }
    private static long number(JsonElement value,String key){
        if(value==null||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException("Malformed "+key);
        try{return Long.parseLong(value.getAsString());}
        catch(NumberFormatException invalid){throw new IllegalArgumentException("Expected integer "+key,invalid);}
    }
    private static void integer(JsonElement value,String key){
        long n=number(value,key);
        if(n!=(int)n)throw new IllegalArgumentException("Overflow "+key);
    }
    private static void integers(JsonObject obj,String... keys){
        for(String key:keys)integer(obj.get(key),key);
    }
    private static void columns(JsonObject obj,int n,String... keys){
        for(String key:keys)for(var value:array(obj,key,n))integer(value,key);
    }
    private static void requireFlag(JsonElement value,String key){
        if(value==null||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isBoolean())
            throw new IllegalArgumentException("Expected flag "+key);
    }
    private static void flags(JsonObject obj,String... keys){
        for(String key:keys)requireFlag(obj.get(key),key);
    }
}

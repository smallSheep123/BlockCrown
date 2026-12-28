package cn.blockcrown;

import cn.blockcrown.sim.Afterword;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Council;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.FamilyPages;
import cn.blockcrown.sim.KinPortrait;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.util.List;
import java.util.function.Consumer;

/** JSON boundary of CampaignData.load. No world, NBT file, or game process. */
public final class FamilyLedgerChecks {
    private FamilyLedgerChecks(){}
    private static final Gson JSON=new GsonBuilder().disableHtmlEscaping().create();
    private static final int FORMAT=8;
    private static int reads,legacy,raw,rejected,orders;

    private static void check(boolean yes,String message){
        if(!yes)throw new AssertionError(message);
    }
    private static JsonObject snapshot(Campaign c){
        return JsonParser.parseString(JSON.toJson(c)).getAsJsonObject();
    }
    private static JsonObject home(JsonObject state){return state.getAsJsonObject("household");}
    private static JsonObject plans(JsonObject state){return home(state).getAsJsonObject("plans");}
    private static JsonObject child(JsonObject state,int n){
        return home(state).getAsJsonObject("growth").getAsJsonArray("children").get(n).getAsJsonObject();
    }
    private static JsonObject person(JsonObject state,int n){
        return home(state).getAsJsonArray("people").get(n).getAsJsonObject();
    }
    private static JsonObject book(JsonObject state){
        return state.getAsJsonObject("compact").getAsJsonObject("congress").getAsJsonObject("ending");
    }
    private static Campaign read(JsonObject input,int version){
        if(version>=6)LedgerFields.verify(input,version);
        else LedgerFields.family(input,version);
        Campaign c=JSON.fromJson(input,Campaign.class);
        if(version<8)c.household.restoreChildren(c);
        if(!c.household.valid(c)||!c.compact.congress.ending.valid(c))throw new IllegalArgumentException("invalid family history");
        return c;
    }
    private static Campaign round(Campaign c){
        var saved=snapshot(c);
        var copy=read(saved,FORMAT);
        check(snapshot(copy).equals(saved),"round trip changed data");
        reads++;
        return copy;
    }
    private static void bad(JsonObject source,String label,Consumer<JsonObject> edit){
        JsonObject test=source.deepCopy();edit.accept(test);
        try{read(JsonParser.parseString(test.toString()).getAsJsonObject(),FORMAT);throw new AssertionError("accepted "+label);}
        catch(IllegalArgumentException expected){rejected++;}
    }
    private static void wrong(JsonObject root,String path,Consumer<JsonElement> set,JsonElement old,JsonElement value){
        set.accept(value);
        try{
            LedgerFields.family(root,FORMAT);
            throw new AssertionError("coerced "+path+" from "+value+" to "+old);
        }catch(IllegalArgumentException expected){raw++;}
        finally{set.accept(old);}
    }
    // Deliberately change only a JSON type. Walking the serialized tree also
    // catches newly added fields which would otherwise miss the strict check.
    private static void types(JsonObject root,String path,JsonElement row,Consumer<JsonElement> set){
        if(row.isJsonObject()){
            JsonObject object=row.getAsJsonObject();
            for(String key:List.copyOf(object.keySet()))
                types(root,path+"."+key,object.get(key),x->object.add(key,x));
        }else if(row.isJsonArray()){
            JsonArray list=row.getAsJsonArray();
            for(int i=0;i<list.size();i++){
                int index=i;
                types(root,path+"["+i+"]",list.get(i),x->list.set(index,x));
            }
        }else{
            var field=row.getAsJsonPrimitive();
            wrong(root,path,set,row,JsonNull.INSTANCE);
            if(field.isString())wrong(root,path,set,row,new JsonPrimitive(0));
            else{
                wrong(root,path,set,row,new JsonPrimitive(field.getAsString()));
                if(field.isNumber()){
                    wrong(root,path,set,row,new JsonPrimitive(field.getAsDouble()));
                    wrong(root,path,set,row,new JsonPrimitive(4294967296L));
                }
            }
        }
    }
    private static void at(Campaign c,int id){
        var site=c.sites.get(id);c.here=id;c.x=site.x;c.y=site.y;
    }
    private static void choose(Campaign c,int page,int code){
        var sheet=Council.page(c,page);
        check(sheet!=null,"no page "+page);
        for(var option:sheet.options())if((option.packet()&31)==code){
            check(option.available(),"blocked "+page+"/"+code+" "+option.blocked());
            c.command("council",page,option.packet());
            check(c.household.valid(c),"invalid result "+page+"/"+code);
            orders++;return;
        }
        throw new AssertionError("missing "+page+"/"+code+" on "+c.day());
    }
    private static Campaign fresh(){
        Campaign c=Campaign.create(143748L);c.gold=1000;c.renown=60;c.cargo[0]=60;
        at(c,1);return c;
    }
    private static void days(Campaign c,int n){
        int start=c.day();
        while(n>0){
            int d=Math.min(7,n);c.spendHours(24*d);n-=d;
            check(c.day()==start+d,"interrupted calendar");start=c.day();
        }
    }
    private static void relationships(){
        Campaign c=fresh();
        choose(c,FamilyPages.KIN,1);choose(c,FamilyPages.KIN,13);
        c=round(c);
        check(c.household.friend(0),"friendship not saved");
        days(c,1);at(c,4);
        choose(c,FamilyPages.KIN+1,1);
        for(int n=0;n<3;n++){choose(c,FamilyPages.KIN+1,2);days(c,3);}
        choose(c,FamilyPages.KIN+1,4);
        var state=snapshot(round(c));
        check(person(state,1).has("job"),"missing family errand");
        types(state,"household",home(state),x->state.add("household",x));
        check(state.equals(snapshot(c)),"type probe changed a live relationship");
        bad(state,"friend date",x->person(x,0).addProperty("friendDay",Integer.MAX_VALUE));
        bad(state,"confession date",x->person(x,0).addProperty("confessed",Integer.MAX_VALUE));
        bad(state,"past regard",x->person(x,1).addProperty("best",21));
        bad(state,"extra commission",x->person(x,1).addProperty("jobs",3));
        bad(state,"job itinerary",x->person(x,1).getAsJsonObject("job").addProperty("stops",1));
        bad(state,"commission for an invalid site",x->person(x,1).getAsJsonObject("job").getAsJsonArray("stops").set(0,new JsonPrimitive(-1)));
    }
    private static void married(){
        Campaign c=fresh();
        c.audience.bonds[0].trust=16;
        at(c,4);choose(c,FamilyPages.HOUSE,19);
        at(c,1);choose(c,FamilyPages.KIN,1);
        for(int n=0;n<13;n++){
            if(n!=0)days(c,3);
            at(c,c.household.place(c,0));choose(c,FamilyPages.KIN,2);
        }
        choose(c,FamilyPages.KIN,14);c=round(c);
        var accepted=snapshot(c);
        check(person(accepted,0).get("confessed").getAsInt()==c.day()&&c.household.partner()==0,"lost consent");
        bad(accepted,"forgot consent",x->person(x,0).remove("confessed"));
        bad(accepted,"future refusal",x->person(x,0).addProperty("retry",Integer.MAX_VALUE));
        days(c,1);choose(c,FamilyPages.KIN,17);
        days(c,1);choose(c,FamilyPages.KIN,22);
        c=round(c);
        var date=snapshot(c);
        bad(date,"arbitrary window",x->plans(x).addProperty("invitationDay",Integer.MAX_VALUE));
        bad(date,"hidden deadline",x->plans(x).addProperty("openDate",true));
        choose(c,FamilyPages.WEDDING,15);c=round(c);
        check(c.household.openDate()&&c.household.weddingDay()==0,"forced date");
        choose(c,FamilyPages.WEDDING,17);c=round(c);
        choose(c,FamilyPages.WEDDING,14);choose(c,FamilyPages.WEDDING,2);choose(c,FamilyPages.WEDDING,9);
        c=round(c);
        check(c.household.venue()==4&&c.household.weddingDay()>c.day(),"wedding reset");
        days(c,c.household.weddingDay()-c.day());at(c,4);choose(c,FamilyPages.WEDDING,12);
        c=round(c);
        check(c.household.married(0)&&plans(snapshot(c)).get("residencePending").getAsBoolean(),"marriage missing");
        var spouse=snapshot(c);
        bad(spouse,"invalid separation",x->plans(x).addProperty("trial",true));
        Campaign apart=read(spouse.deepCopy(),FORMAT);days(apart,1);at(apart,apart.household.place(apart,0));
        choose(apart,FamilyPages.HOME_LIFE,15);apart=round(apart);
        var split=snapshot(apart);
        bad(split,"negative start",x->home(x).addProperty("separated",-1));
        bad(split,"early return",x->home(x).addProperty("apartUntil",home(split).get("separated").getAsInt()+6));
        days(c,1);at(c,c.household.place(c,0));choose(c,FamilyPages.HOME_LIFE,14);at(c,4);
        days(c,1);choose(c,FamilyPages.HOME_LIFE,12);choose(c,FamilyPages.CHILDREN,2);
        c=round(c);
        var pending=snapshot(c);
        check(plans(pending).get("domestic").getAsBoolean()&&home(pending).get("expect").getAsInt()==2,"family decision reset");
        bad(pending,"invalid shelter",x->plans(x).addProperty("shelter",48));
        bad(pending,"different intents",x->plans(x).addProperty("residencePending",true));
        bad(pending,"two agreements",x->{
            plans(x).addProperty("soloAt",home(x).get("arrival").getAsInt());
            plans(x).addProperty("soloAge",10);
        });
        days(c,14);
        c.career.realm=Dominion.CROWN;c.career.rank=7;
        choose(c,FamilyPages.CHILDREN,6);
        int authority=c.war.nations[Dominion.CROWN].authority;
        c=round(c);
        check(home(snapshot(c)).get("ward").getAsInt()==0,"guardian zero mistaken for unknown");
        choose(c,FamilyPages.CHILDREN,7);c=round(c);
        check(c.war.nations[Dominion.CROWN].authority==authority,"guardian reward repeated");
    }
    private static void early(){
        var base=snapshot(fresh());
        for(int version:new int[]{4,5,6,7,8}){
            var row=base.deepCopy();
            var family=home(row);
            for(String key:new String[]{"plans","deed","account","ward"})family.remove(key);
            for(var candidate:family.getAsJsonArray("people"))
                for(String key:new String[]{"friendDay","wishLine","boatsBack","uneasy","ashesDay","wishDay"})
                    candidate.getAsJsonObject().remove(key);
            if(version<8){
                family.remove("growth");family.remove("table");
                for(String key:new String[]{"children","childAge","childrenAway","childEnding","sealName","personal",
                    "family","apart","cityAtSeal","returned"})book(row).remove(key);
            }else{
                for(int n=0;n<2;n++)for(String key:new String[]{"farewell","homeStudy","adoptedAt","moved","root",
                    "refuge","escaped","hereByChoice","care","defeat","tutor","studied","trade","post","posted","decided"})
                    child(row,n).remove(key);
            }
            if(version==4)row.remove("household");
            Campaign loaded=round(read(row,version));legacy++;
            check(Council.page(loaded,FamilyPages.GROWTH)==null,"fabricated child v"+version);
            if(version==4||version==8)continue;
            family.addProperty("issue",1);family.addProperty("adoptions",1);
            family.getAsJsonArray("mother").set(0,new JsonPrimitive(0));
            family.getAsJsonArray("births").set(0,new JsonPrimitive(loaded.day()-6*112));
            family.getAsJsonArray("steps").set(0,new JsonPrimitive(4));
            loaded=read(row,version);
            var page=Council.page(loaded,FamilyPages.GROWTH);
            check(page!=null&&!page.title().isBlank()&&page.options().length==0,"old adoptee");
            var restored=round(loaded);legacy++;
            int given=child(snapshot(restored),0).get("given").getAsInt();
            check(given>=9&&given<=16&&page.title().equals(Council.page(restored,FamilyPages.GROWTH).title()),
                "name changed across upgrade v"+version);
            family.getAsJsonArray("mother").set(0,new JsonPrimitive("0"));
            try{read(row,version);throw new AssertionError("coerced early mother v"+version);}
            catch(IllegalArgumentException expected){rejected++;}
        }
    }
    private static void adopted(){
        Campaign c=fresh();
        choose(c,FamilyPages.HOUSE,19);choose(c,FamilyPages.HOUSE,21);
        c=round(c);
        check(plans(snapshot(c)).get("seeking").getAsBoolean(),"lost inquiry");
        choose(c,FamilyPages.CHILDREN,17);
        c=round(c);
        var pending=snapshot(c);
        check(plans(pending).get("soloAt").getAsInt()==c.day()+14,"lost arrival date");
        bad(pending,"pending age",x->plans(x).addProperty("soloAge",9));
        bad(pending,"arrival overflow",x->plans(x).addProperty("soloAt",Integer.MAX_VALUE));
        bad(pending,"pending parent",x->plans(x).addProperty("seeking",true));
        bad(pending,"partial commitment",x->plans(x).remove("soloAge"));
        days(c,14);c=round(c);
        var look=KinPortrait.of(c,0);
        check(look!=null&&look.age()==14&&home(snapshot(c)).getAsJsonArray("births").get(0).getAsInt()<0,
            "negative birth date must survive early adoption");
        keeper(round(c));
        choose(c,758,10);choose(c,FamilyPages.HOUSE,21);choose(c,FamilyPages.CHILDREN,16);
        days(c,14);c=round(c);
        check(KinPortrait.of(c,0).name().equals(look.name())&&KinPortrait.of(c,1).age()==10,"mixed adoption order");
        c.time+=2*112*Campaign.PER_DAY;
        choose(c,762,18);days(c,1);at(c,4);choose(c,762,27);
        c=round(c);
        check(Council.page(c,762).place()==4,"lost independent address");
        c.career.realm=Dominion.CROWN;c.career.rank=7;
        for(int id=0;id<34;id++){c.sites.get(id).faction=Dominion.CROWN;c.sites.get(id).lord=Dominion.HOLDER;}
        choose(c,FamilyPages.CHILDREN,7);
        c.compact.congress.ending.week(c);c=round(c);
        var state=snapshot(c);
        check(c.compact.congress.ending.world()==Afterword.ONE&&book(state).getAsJsonArray("personal").size()==2,
            "incomplete ending");
        check(home(state).get("guardian").getAsInt()==2,"guardian not saved");
        types(state,"household",home(state),x->state.add("household",x));
        types(state,"ending.personal",book(state).get("personal"),x->book(state).add("personal",x));
        check(state.equals(snapshot(c)),"type probe changed a child");
        bad(state,"adoptions",x->home(x).addProperty("adoptions",0));
        bad(state,"guardian",x->home(x).addProperty("guardian",11));
        bad(state,"inconsistent guardian",x->home(x).addProperty("ward",3));
        bad(state,"age",x->child(x,0).addProperty("adoptedAt",13));
        bad(state,"name",x->child(x,1).addProperty("given",child(x,0).get("given").getAsInt()));
        bad(state,"invalid site",x->child(x,0).addProperty("root",49));
        bad(state,"impossible move",x->child(x,0).addProperty("moved",Integer.MAX_VALUE));
        bad(state,"two homes",x->child(x,0).addProperty("hereByChoice",true));
        bad(state,"orphaned refuge",x->child(x,1).addProperty("refuge",1));
        bad(state,"lost parent",x->home(x).getAsJsonArray("mother").set(0,new JsonPrimitive(-2)));
        bad(state,"lost residence",x->child(x,1).remove("hereByChoice"));
        bad(state,"lost growth",x->home(x).remove("growth"));
        bad(state,"missing sealed child",x->book(x).getAsJsonArray("personal").remove(1));
        bad(state,"erased seal",x->book(x).add("personal",JsonNull.INSTANCE));
        bad(state,"broken address",x->book(x).getAsJsonArray("personal").get(1).getAsJsonObject().addProperty("address",0));
        bad(state,"mismatched trade",x->book(x).getAsJsonArray("personal").get(0).getAsJsonObject().addProperty("trade",0));
        for(String key:List.of("address","years","craft","trade","kind","town","date"))
            bad(state,"missing "+key,x->book(x).getAsJsonArray("personal").get(1).getAsJsonObject().remove(key));
        book(state).remove("personal"); // earlier v8: retain the old combined entry
        check(!book(snapshot(round(read(state,FORMAT)))).has("personal"),"retrospective ending");
        legacy++;
    }
    private static void keeper(Campaign c){
        // The only child is recorded by the existing seal line. Its empty
        // remainder is a real array, distinct from old books with no field.
        c.time+=2*112*Campaign.PER_DAY;
        choose(c,762,22);
        c.time+=(56+112)*Campaign.PER_DAY;
        c.career.realm=Dominion.CROWN;c.career.rank=7;
        for(int id:new int[]{1,0,4}){c.sites.get(id).faction=Dominion.CROWN;c.sites.get(id).lord=Dominion.HOLDER;}
        choose(c,FamilyPages.SEAL,1);
        for(int id=0;id<34;id++){c.sites.get(id).faction=Dominion.CROWN;c.sites.get(id).lord=Dominion.HOLDER;}
        c.compact.congress.ending.week(c);
        JsonObject state=snapshot(round(c));
        check(book(state).get("sealName").getAsInt()==child(state,0).get("given").getAsInt()&&
            book(state).getAsJsonArray("personal").size()==0,"lost sole keeper");
        bad(state,"extra keeper row",x->book(x).getAsJsonArray("personal").add(new JsonObject()));
        bad(state,"false second child",x->book(x).addProperty("sealName",18));
    }
    public static void main(String[] args){
        early();relationships();married();adopted();
        System.out.println("FAMILY_LEDGER_OK roundtrips="+reads+" orders="+orders+" legacy="+legacy+
            " typeChecks="+raw+" damaged="+rejected);
    }
}

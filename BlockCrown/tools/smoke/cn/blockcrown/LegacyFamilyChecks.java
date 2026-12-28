package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Council;
import cn.blockcrown.sim.FamilyPages;
import cn.blockcrown.sim.Stories;
import com.google.gson.JsonObject;
import net.minecraft.nbt.CompoundTag;

import java.nio.charset.StandardCharsets;

/** In-memory v4 ledgers only. A completed choice must not first become effective
 * on the command that introduces a resident to the player. */
final class LegacyFamilyChecks {
    private static final int INTRO=1,CHAT=2;
    private LegacyFamilyChecks(){}
    private static void check(boolean actual,String why){
        if(!actual)throw new AssertionError("v4 family: "+why);
    }
    private static CompoundTag ledger(Campaign c,boolean keepFamily){
        var old=Net.JSON.toJsonTree(c).getAsJsonObject();
        if(!keepFamily)old.remove("household");
        for(String key:new String[]{"honour","relations","naval"})old.remove(key);
        old.getAsJsonObject("domain").remove("siegeTrain");
        CompoundTag t=new CompoundTag();
        t.putInt("version",4);
        t.putByteArray("state",old.toString().getBytes(StandardCharsets.UTF_8));
        return t;
    }
    private static int packet(Campaign c,int person,int action){
        for(var o:Council.page(c,FamilyPages.KIN+person).options())
            if((o.packet()&31)==action&&o.available())return o.packet();
        throw new AssertionError("missing choice "+person+"/"+action);
    }
    // The two forms of chapter two use the same answer numbers. An army
    // order, a failure, and a signed decision must remain distinct on import.
    private static Campaign prior(int key,int act,boolean failed,boolean order,int elapsed){
        Campaign c=Campaign.create(143748L);
        c.renown=50;c.gold=1847;c.time+=32*Campaign.PER_DAY;
        int person=key==0?0:5;
        c.here=c.household.place(c,person);
        var s=c.sites.get(c.here);c.x=s.x;c.y=s.y;
        if(act==0)return c;
        var stories=Net.JSON.toJsonTree(c.stories).getAsJsonObject();
        var row=new JsonObject();
        int[] pick=new int[4],date=new int[4];
        for(int n=0;n<act;n++){
            pick[n]=n==act-1?3:1;
            date[n]=c.time-elapsed-3*Campaign.PER_DAY*(act-1-n);
        }
        row.addProperty("completed",act);row.add("pick",Net.JSON.toJsonTree(pick));
        row.add("date",Net.JSON.toJsonTree(date));row.addProperty("failed",failed?1<<act:0);
        if(order)row.addProperty("order",3);
        stories.getAsJsonArray("ledger").set(key,row);
        c.stories=Net.JSON.fromJson(stories,Stories.class);
        check(c.stories.valid(c)&&c.stories.choice(key,act)==3,"old story fixture");
        return c;
    }
    private static CampaignData migrate(Campaign prior,int person,boolean closed){
        int stale=packet(prior,person,INTRO);
        CampaignData data=CampaignData.load(ledger(prior,false));Campaign c=data.state;
        var h=c.household;var p=h.progress(c,person);
        check(data.isDirty()&&!p.met()&&p.closed()==closed&&h.present(c,person)!=closed,"first screen "+person);
        check(c.gold==prior.gold&&c.time==prior.time&&c.renown==prior.renown&&
            c.message.equals(prior.message)&&c.log.equals(prior.log)&&c.honour.history().isEmpty()&&
            h.history().isEmpty()&&h.fondness(person)==0&&h.partner()<0,"unexpected consequence");
        check(Net.JSON.toJsonTree(c.stories).equals(Net.JSON.toJsonTree(prior.stories))&&
            Net.JSON.toJsonTree(c.chronicle).equals(Net.JSON.toJsonTree(prior.chronicle)),"history changed");
        if(closed){
            var sheet=Council.page(c,FamilyPages.KIN+person);
            check(sheet.speaker()<0&&sheet.options().length==0,"phantom portrait or invitation");
            var stable=Net.JSON.toJsonTree(h);
            c.command("council",FamilyPages.KIN+person,stale);
            check(stable.equals(Net.JSON.toJsonTree(h))&&c.honour.history().isEmpty(),"replayed on first input");
        }else{
            int page=FamilyPages.KIN+person;
            c.command("council",page,packet(c,person,INTRO));
            c.command("council",page,packet(c,person,CHAT));
            check(h.progress(c,person).met()&&!h.progress(c,person).closed()&&h.fondness(person)==1,"normal contact");
        }
        var next=CampaignData.load(data.save(new CompoundTag()));
        check(Net.JSON.toJsonTree(h).equals(Net.JSON.toJsonTree(next.state.household)),"replayed on reload");
        return next;
    }
    static void run(){
        Campaign met=migrate(prior(19,0,false,false,0),5,false).state;
        migrate(prior(19,2,true,false,0),5,false);
        migrate(prior(19,2,false,true,0),5,false);
        Campaign barred=prior(19,2,false,false,0);
        migrate(barred,5,true);
        migrate(prior(0,3,false,false,14*Campaign.PER_DAY-1),0,false);
        migrate(prior(0,3,false,false,14*Campaign.PER_DAY),0,true);
        // Preserve an existing household even if a development ledger still
        // carries the old envelope version. Never synthesize a second meeting.
        var saved=Net.JSON.toJsonTree(met.household);
        met.stories=barred.stories;
        var restored=CampaignData.load(ledger(met,true));
        check(saved.equals(Net.JSON.toJsonTree(restored.state.household)),"existing household overwritten");
        restored.state.household.restoreFirstMeetings(restored.state);
        check(saved.equals(Net.JSON.toJsonTree(restored.state.household)),"existing contact replayed");
    }
}

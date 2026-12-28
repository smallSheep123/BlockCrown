package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import java.util.Arrays;
import java.util.List;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;

/** Three actual settlements, one read-only receipt per battle. The fixture
 * supplies the battlefield witnesses; the game chooses losses and salvage. */
final class SurveyReceipts {
    private enum Stage { VICTORY, REOPEN, DEFEAT, AUTO, RESTORE }
    private static volatile String failure;
    private static volatile int loads;
    private static CompoundTag initial;
    private static Campaign prior;
    private static int leaves,people,awards,distributed,rejected;
    private static void battle(Campaign c,Stage scene){
        c.troops=new int[]{3,6,4,1};c.cargo=new int[]{9,7,5,3,2,4};c.gold=143;c.xp=11;
        var members=c.roster.people(c);
        for(var m:members){m.fights=m.together=2;}
        c.battles=2;
        for(int id=0;id<c.parties.size();id++)if(c.parties.get(id).kind==1&&c.parties.get(id).count>0){
            c.encounter=id;c.parties.get(id).count=scene==Stage.AUTO?3:12;break;
        }
        check(c.encounter>=0,"no encounter");
        if(scene==Stage.AUTO){c.command("auto",0,0);return;}
        int[] ids=members.stream().mapToInt(m->m.id).toArray();
        int[] kills=new int[ids.length];kills[9]=2;kills[10]=1;
        boolean won=scene==Stage.VICTORY;
        if(!won)c.company.prisoners=4;
        c.roster.field(ids,new int[]{ids[3],ids[4],ids[5],ids[9]},kills);
        var sortie=new Talents.Sortie();
        sortie.hit(Talents.BOW,11,10,20,4);sortie.hit(Talents.RIDE,13,31,2,7);
        var deeds=new FieldDeeds(2,1,1,1,-1,-1);
        c.talents.settle(c,sortie,deeds);
        c.finishBattle(won,new int[]{0,3,1,0},3,0,null,deeds,!won);
        check(c.fieldRecord.present()&&c.fieldRecord.roll().size()==ids.length,"no field record");
    }
    private static void cut(CompoundTag clean,String book,String key){
        var t=clean.copy();
        var root=com.google.gson.JsonParser.parseString(new String(t.getByteArray("state"),java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        check(root.getAsJsonObject(book).remove(key)!=null,"unknown field "+key);
        t.putByteArray("state",root.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        try{CampaignData.load(t);throw new AssertionError("accepted missing "+key);}
        catch(IllegalArgumentException expected){check(expected.getMessage().contains(book+"."+key),"wrong refusal");rejected++;}
    }
    private static void server(ServerPlayer p,Stage stage){
        try{
            var server=p.getServer();
            check(server!=null&&"receipts".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a disposable survey world");
            var data=CampaignData.get(p);
            check(data!=null&&data.state.paused&&data.state.seed==143748L&&data.state.encounter<0&&
                !data.state.mission.active(),"unexpected campaign");
            if(initial==null){
                check(data.state.battles==0,"expected a fresh save");initial=data.save(new CompoundTag());
            }
            var copy=CampaignData.load(stage==Stage.REOPEN?data.save(new CompoundTag()):initial.copy());
            if(stage!=Stage.REOPEN&&stage!=Stage.RESTORE)battle(copy.state,stage);
            var tag=copy.save(new CompoundTag());
            if(stage==Stage.REOPEN&&copy.state.spoils.choice()!=0){
                cut(tag,"spoils","action");cut(tag,"spoils","day");cut(tag,"smithy","worn");cut(tag,"smithy","ready");
            }
            var saved=CampaignData.load(tag);
            check(Net.JSON.toJson(copy.state.spoils).equals(Net.JSON.toJson(saved.state.spoils)),"lost distribution");
            check(Net.JSON.toJson(copy.state.fieldRecord).equals(Net.JSON.toJson(saved.state.fieldRecord)),"changed receipt on load");
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),saved);
            check(CampaignData.get(p)==saved,"missing reopened save");
            saved.setDirty();loads++;Net.sendView(p,saved.state,0);
        }catch(AssertionError|RuntimeException ex){failure=ex.toString();}
    }
    private static void stage(Stage stage){
        act("prepare "+stage,v->{prior=v.c;SurveyTowns.drive(v.mc,p->server(p,stage));});
        waitFor("view "+stage,v->{check(failure==null,failure);return prior!=v.c;});
    }
    private static void journal(){
        act("open journal",v->{
            var rows=((List<?>)read(v.map,"actions")).stream().map(a->new Box(read(a,"box")))
                .filter(a->a.y()==21&&a.h()==18).sorted(java.util.Comparator.comparingInt(Box::x)).toList();
            check(rows.size()>=10&&!tab(v.map,"LOG"),"no tab bar");
            rows.get(4).hit(v.map);
        });
        act("open receipt",v->{check(tab(v.map,"LOG"),"no journal");v.click("本战清册");});
    }
    private static void unchanged(View v){
        check(v.c.gold==prior.gold&&v.c.xp==prior.xp&&Arrays.equals(v.c.cargo,prior.cargo)&&
            Arrays.equals(v.c.gear.own,prior.gear.own)&&Arrays.equals(v.c.gear.worn,prior.gear.worn)&&
            v.c.company.prisoners==prior.company.prisoners&&v.c.company.injured(v.c)==prior.company.injured(prior)&&
            Net.JSON.toJson(v.c.fieldRecord).equals(Net.JSON.toJson(prior.fieldRecord)),"opening paid twice");
    }
    private static void bins(View v,int action){
        var c=v.c;var pile=c.spoils;var receipt=c.fieldRecord;
        var offer=pile.offer(c,action);
        boolean store=action==Spoils.STORE;
        var amounts=v.require("可回收").box();
        var stock=v.require(store?"当地库存":"随军行囊").box();
        var date=v.require("第 "+pile.expires(receipt)+" 日止").box();
        check(stock.x()==amounts.x()&&stock.y()>amounts.y()&&date.y()==amounts.y(),"missing material headers");
        int end=Math.max(stock.x()+stock.w(),amounts.x()+amounts.w());
        Boolean projected=null;
        for(int id:new int[]{Smithy.IRON,Smithy.WOOD,Smithy.HIDE}){
            int n=id==Smithy.IRON?pile.iron(receipt):id==Smithy.WOOD?pile.wood(receipt):pile.hides(receipt);
            String recovered=Campaign.GOODS[id]+" "+n+" 份";
            check(pile.contents(receipt).contains(recovered),"receipt units "+recovered);
            var cell=v.require(recovered).box();
            check(cell.x()>=end+2&&cell.y()==amounts.y(),"mixed material columns "+recovered);
            var value=v.ink.stream().filter(t->t.box().x()==cell.x()&&t.box().y()==stock.y()).findFirst()
                .orElseThrow(()->new AssertionError("no current stock for "+recovered));
            int before=store?(c.here<0?-1:c.sites.get(c.here).stock[id]):c.cargo[id];
            String start=before<0?"—":before+" 份";
            boolean changes=before>=0&&offer.enabled()&&n>0;
            String after=changes?start+" → "+(before+n)+" 份":start;
            check(value.text().equals(after)||v.map.width<500&&value.text().equals(start),
                "wrong current or future stock "+value+" / "+after);
            if(changes){
                boolean arrow=value.text().equals(after);
                check(projected==null||projected==arrow,"inconsistent projection across materials");
                projected=arrow;
            }
            end=cell.x()+Math.max(cell.w(),value.box().w());
        }
        check(end<=date.x()-2,"amounts cover expiry");
    }
    private static void all(int section,String image){
        StringBuilder seen=new StringBuilder();
        waitFor("read "+image,v->{
            check(tab(v.map,"FIELD_RECORD")&&number(read(v.map,"fieldRecord"),"section")==section,"wrong section");
            v.require("本战清册");
            var report=v.c.fieldRecord;
            if(seen.length()==0)photo(image);
            for(var part:v.ink)seen.append(part.text());
            if(v.find("下页")!=null){v.click("下页");leaves++;return false;}
            String text=seen.toString().replaceAll("\\s+","");
            if(section==0)for(var row:report.summary())
                check(text.contains(row.replaceAll("\\s+","")),"summary lost "+row);
            if(section==1)for(var row:report.roll()){
                check(text.contains(row.name()),"missing soldier "+row.name());people++;
            }
            if(section==2){
                for(var row:report.changes()){
                    check(text.contains(row.label())&&text.contains(String.valueOf(row.delta())),"missing change "+row);
                    awards++;
                }
                for(var row:report.acquired())check(text.contains(row.name()),"missing item "+row.name());
            }
            return true;
        });
    }
    private static void plan(){
        initial=null;failure=null;loads=leaves=people=awards=distributed=rejected=0;
        size(true,false);journal();
        act("empty record",v->{
            check(!v.c.fieldRecord.present(),"old victory invented");
            v.require("还没有可查的战斗。");v.click("战报");
        });
        act("close",v->v.click("×"));
        stage(Stage.VICTORY);journal();
        all(0,"victory-small");
        act("roll",v->{prior=v.c;v.click("本队名册");});
        all(1,"company-small");
        size(true,true);
        act("account",v->v.click("收支明细"));
        all(2,"accounts-serif");
        act("preview",v->{
            unchanged(v);var piece=v.c.fieldRecord.acquired().get(0);
            v.click("试穿"+piece.name());
        });
        act("actual wardrobe",v->{
            var item=v.c.fieldRecord.acquired().get(0);
            check(tab(v.map,"GEAR")&&number(v.map,"fittingSlot")==item.slot()&&number(v.map,"fittingChoice")==item.item(),
                "did not preview the acquired piece");
            unchanged(v);photo("salvage");
        });
        size(false,false);journal();
        all(0,"victory");
        act("see names",v->v.click("本队名册"));
        act("read first person",v->{
            photo("company");v.click(ComradeLook.name(0));
        });
        act("live roster",v->{
            check(tab(v.map,"ARMY")&&number(read(v.map,"army"),"selected")==1,"wrong soldier link");unchanged(v);
        });
        journal();
        act("care",v->v.click("伤兵俘虏"));
        act("real hospital",v->{
            check(tab(v.map,"ARMY")&&number(read(v.map,"army"),"page")==3,"wrong hospital");unchanged(v);
        });
        stage(Stage.REOPEN);
        act("no duplicate rewards",SurveyReceipts::unchanged);
        size(true,false);journal();
        act("new collection",v->v.click("分配残械"));
        act("preview cargo",v->{
            check(v.c.spoils.pending(v.c),"no salvage");
            bins(v,Spoils.PACK);v.button("确认分配");
            photo("spoils-small");v.click("拨给驻地");
        });
        size(true,true);
        act("not our fief",v->{
            bins(v,Spoils.STORE);
            v.require("无法分配");check(v.find("确认分配")==null,"unauthorised");
            photo("spoils-store-serif");v.click("分给弟兄");
        });
        act("morale option",v->{v.button("确认分配");v.click("换发骑兵");});
        act("cavalry contract",v->{v.require("换发骑兵");photo("spoils-arm-serif");v.click("换发步兵");});
        size(false,false);
        act("issue infantry",v->{
            unchanged(v);prior=v.c;
            check(v.c.spoils.offer(v.c,Spoils.KIT+1).enabled(),"infantry offer "+v.c.here);
            photo("spoils-issue");v.click("确认分配");
        });
        waitFor("committed infantry",v->{
            if(prior==v.c)return false;
            var deal=prior.spoils.offer(prior,Spoils.KIT+1);
            check(v.c.company.uses(1)&&v.c.spoils.choice()==Spoils.KIT+1&&v.c.gold==prior.gold-deal.silver()&&
                v.c.xp==prior.xp-deal.experience()&&Arrays.equals(v.c.cargo,prior.cargo)&&
                v.c.wages()==prior.wagesWith(prior.company.defaultPaid(prior,1))&&
                Net.JSON.toJson(v.c.fieldRecord).equals(Net.JSON.toJson(prior.fieldRecord)),"contract drift");
            v.require(v.c.spoils.receipt(v.c));check(v.find("确认分配")==null,"another payment");
            photo("spoils-paid");distributed++;return true;
        });
        stage(Stage.REOPEN);journal();
        act("revisit",v->v.click("分配残械"));
        act("retained",v->{
            unchanged(v);
            check(v.c.spoils.choice()==Spoils.KIT+1&&v.find("确认分配")==null,"lost claim");
            v.require(v.c.spoils.receipt(v.c));v.click("军伍");
        });
        act("issued in roster",v->check(tab(v.map,"ARMY")&&v.c.company.equipped(v.c,1,99)>0,"not issued"));
        stage(Stage.DEFEAT);journal();
        all(0,"withdrawal");
        act("check defeat",v->{
            check(v.c.fieldRecord.title().equals("撤军")&&v.c.fieldRecord.acquired().isEmpty(),"withdrawal receipt");
            v.click("收支明细");
        });
        all(2,"losses");
        act("no retreat award",v->v.click("分配残械"));
        act("no distribution",v->{v.require(v.c.spoils.reason(v.c));check(v.find("确认分配")==null,"defeat rewards");});
        act("back",v->v.click("战报"));act("close",v->v.click("×"));
        stage(Stage.AUTO);journal();
        all(0,"automatic");
        act("automation",v->{
            check(!v.c.fieldRecord.personal()&&v.c.fieldRecord.gain(0)==0&&v.c.fieldRecord.kills()==0,
                "simulation invented field kills");
            v.click("分配残械");
        });
        act("take material",v->{
            bins(v,Spoils.PACK);photo("spoils-pack");prior=v.c;v.click("确认分配");
        });
        waitFor("real cargo",v->{
            if(prior==v.c)return false;
            check(v.c.spoils.choice()==Spoils.PACK&&v.c.load()==prior.load()+v.c.spoils.burden(v.c.fieldRecord)&&
                prior.gold==v.c.gold&&prior.xp==v.c.xp,"material transfer");
            distributed++;v.click("锻造");return true;
        });
        act("forging",v->{check(tab(v.map,"FORGE"),"not forge");v.require("开炉");});
        stage(Stage.RESTORE);
        act("complete",v->check(loads==6&&distributed==2&&rejected==4&&leaves>=3&&people==14&&awards>=10&&!v.c.fieldRecord.present(),
            "coverage incomplete"));
    }
    static void tick(Minecraft mc){
        run(mc,"receipts",SurveyReceipts::plan,()->"loads="+loads+" turns="+leaves+" people="+people+" changes="+awards+" payouts="+distributed+" corrupt="+rejected);
    }
}

package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Smithy;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.ForgeMod;

import java.util.HashSet;
import java.util.function.Consumer;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.sim.Smithy.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.lwjgl.glfw.GLFW.*;

final class SurveySmith {
    private static volatile String fault;
    private static volatile boolean pending;
    private static volatile int loads,rejects,hits;
    private static Campaign before;
    private static CompoundTag opening;
    private static ListTag pack;
    private static int stage,t,forms,clicksDone,shields;
    private static int startSilver,cost;
    private static boolean raised;
    private static final int BUILD=0, REOPEN=1, REST=2, BATTLE=3, RESTORE=4, TOWN=5;
    private static void job(Minecraft mc,Consumer<ServerPlayer> task){
        pending=true;
        SurveyTowns.drive(mc,p->{
            try{
                var server=p.getServer();
                check(server!=null&&"smith".equals(System.getProperty("blockcrown.survey"))&&
                    scratch!=null&&scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                    server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(scratch)&&
                    server.overworld().getSeed()==143748L,"not a scratch world");
                task.accept(p);
            }catch(RuntimeException|AssertionError e){fault=e.toString();}
            finally{pending=false;}
        });
    }
    private static void server(ServerPlayer p,int step){
        check(p.level()==p.getServer().overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"wrong dimension or pack");
        var data=CampaignData.get(p);
        check(data!=null&&data.state.seed==143748L&&data.state.paused,"unsafe test");
        if(step==BUILD){
            check(opening==null&&data.state.battles==0,"dirty survey");
            opening=data.save(new CompoundTag());
            pack=p.getInventory().save(new ListTag());
            reject(opening);
        }
        check(pack.equals(p.getInventory().save(new ListTag())),"original gear changed");
        var copy=CampaignData.load(step==RESTORE?opening.copy():data.save(new CompoundTag()));
        Campaign c=copy.state;
        if(step==BUILD||step==TOWN){
            if(step==BUILD)c.gold=2200;
            for(int i=0;i<c.sites.size();i++)if(c.sites.get(i).town){
                c.here=i;c.x=c.sites.get(i).x;c.y=c.sites.get(i).y;break;
            }
            if(step==BUILD){c.cargo[WOOD]=1;c.cargo[IRON]=1;c.cargo[HIDE]=1;}
        }
        if(step==REST)c.time+=240;
        if(step==BATTLE){
            c.here=-1;
            for(int i=0;i<c.parties.size();i++){
                var party=c.parties.get(i);
                if(party.kind==1&&party.count>0){
                    party.x=c.x;party.y=c.y;c.meet(i);break;
                }
            }
            check(c.encounter>=0,"encounter");
        }
        var loaded=CampaignData.load(copy.save(new CompoundTag()));
        p.getServer().overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),loaded);
        check(CampaignData.get(p)==loaded&&loaded.state.smithy.valid(loaded.state),"load");
        loaded.setDirty();loads++;Net.sendView(p,loaded.state,0);
        trace("SMITH_SAVE step="+step+" silver="+c.gold+" made="+c.smithy.forged()+" hand="+c.smithy.worn()+" orders="+c.smithy.orders());
    }
    private static void reject(CompoundTag t){
        for(String key:new String[]{"rack","supplied","receipts","smithy","worn"}){
            var fake=t.copy();
            var root=JsonParser.parseString(new String(fake.getByteArray("state"),UTF_8)).getAsJsonObject();
            if(key.equals("smithy"))root.remove(key);
            else if(key.equals("worn"))root.getAsJsonObject("smithy").addProperty("worn",3);
            else root.getAsJsonObject("smithy").remove(key);
            fake.putByteArray("state",root.toString().getBytes(UTF_8));
            try{CampaignData.load(fake);throw new AssertionError("accepted "+key);}
            catch(IllegalArgumentException e){rejects++;}
            if(key.equals("smithy")){
                fake.putInt("version",4);var migrated=CampaignData.load(fake);
                check(migrated.isDirty()&&migrated.state.smithy.worn()<0&&migrated.state.smithy.valid(migrated.state),"pre-forge");
            }
        }
    }
    private static void load(int step){
        act("save "+step,v->{before=v.c;job(v.mc,p->server(p,step));});
        waitFor("reload "+step,v->{check(fault==null,fault);return !pending&&v.c!=before;});
    }
    private static void stock(Minecraft mc,Campaign c){
        var models=new HashSet<Object>();
        var plain=new HashSet<Object>();
        var ir=mc.getItemRenderer();
        for(int type=0;type<3;type++){
            var raw=Armoury.weapon(type);
            check(SmithSteel.read(raw)==null,"ordinary mark");
            plain.add(ir.getModel(raw,mc.level,mc.player,0));
        }
        for(int i=0;i<FORMS;i++){
            var w=c.smithy.preview(c,i);var stack=SmithSteel.issue(w);
            var model=ir.getModel(stack,mc.level,mc.player,0);
            check(model!=mc.getModelManager().getMissingModel()&&!plain.contains(model)&&models.add(model),"missing or shared model "+i);
            var blade=SmithSteel.read(stack);
            check(blade!=null&&blade.form()==i&&stack.getHoverName().getString().equals(w.name()),"lost mark");
            var off=stack.getAttributeModifiers(EquipmentSlot.OFFHAND);
            check(!off.containsKey(Attributes.ATTACK_DAMAGE)&&!off.containsKey(Attributes.ATTACK_SPEED),"offhand stats");
            if(i==0){
                var fake=Items.STICK.getDefaultInstance();fake.setTag(stack.getTag().copy());
                check(SmithSteel.read(fake)==null,"mark on stick");
            }
            forms++;
        }
        check(plain.size()==3&&models.size()==FORMS,"model count");
    }
    private static void click(String label){act("click "+label,v->v.click(label));}
    private static void post(String label){
        act("first "+label,v->{
            before=v.c;var b=v.button(label);b.hit(v.map);b.hit(v.map);
        });
        waitFor("receipt "+label,v->{
            if(v.c==before)return false;
            check(v.c.smithy.valid(v.c),"invalid after "+label);
            clicksDone++;return true;
        });
    }
    private static void visible(View v,String text){
        String tight=text.replace(" ","");
        check(v.ink.stream().anyMatch(i->i.text().replace(" ","").equals(tight)),"incomplete price "+text);
    }
    private static void verifyBill(View v,int action,int form){
        var smith=v.c.smithy;
        var q=smith.quote(v.c,action,form);
        check(q.allowed(),"invalid invoice "+q.lock());
        var w=q.weapon();
        var bill=smith.bill(v.c,w);
        int[] needs={w.iron(),w.wood(),w.hide()};
        int[] goods={IRON,WOOD,HIDE};
        String[] names={"铁锭","原木","皮革"};
        for(int i=0;i<goods.length;i++){
            int own=Math.min(v.c.cargo[goods[i]],needs[i]);
            visible(v,names[i]+"需 "+needs[i]+" 份，自带 "+own+" 份，补买 "+(needs[i]-own)+" 份");
        }
        visible(v,"炉钱 "+w.fee()+" 银，补料 "+bill.silver()+" 银，体力 "+q.fuel()+" 点");
        visible(v,"支出 "+q.cost()+" 银，收入 "+q.pay()+" 银");
        visible(v,"现银从 "+v.c.gold+" 银变为 "+(v.c.gold+q.pay()-q.cost())+" 银");
    }
    private static void plan(){
        stage=t=loads=forms=rejects=hits=clicksDone=shields=0;
        opening=null;fault=null;pending=raised=false;
        size(true,false);
        act("armor",v->press(v.map,GLFW_KEY_I));
        act("smith shortcut",v->{v.click("锻造 Y");});
        act("outside town",v->{check(tab(v.map,"FORGE"),"missed smith");v.require("到城镇的铁匠铺");photo("village-small");});
        load(BUILD);
        act("all stamps",v->{stock(v.mc,v.c);startSilver=v.c.gold;v.click("长柄");});
        act("cost",v->{
            var q=v.c.smithy.quote(v.c,MAKE,2);cost=q.cost();
            photo("sword-small");v.click("锻造需 "+cost+" 银");
        });
        act("review",v->{verifyBill(v,MAKE,2);photo("bill-small");v.click("返回");});
        act("cancelled",v->{check(v.c.gold==startSilver,"cancel cost");v.click("锻造需 "+cost+" 银");});
        post("确认锻造");
        act("result",v->{
            check(v.c.gold==startSilver-cost&&v.c.smithy.forged()==1&&v.c.smithy.get(0).form()==2,"cost mismatch");
            v.require("佩带");photo("rack-small");
        });
        post("佩带");
        act("hand",v->{check(v.c.smithy.worn()==0,"wrong hand");v.click("行装");});
        click("兵刃");
        act("fitting",v->{photo("fitting-small");v.click("查看兵器架");});
        size(true,true);
        click("委托");
        act("contract",v->{
            var task=v.c.smithy.offer(v.c);
            v.button(task.sample().part(task.spare())+"，多得 20 银");
            photo("order-serif");v.click("锻好交货");
        });
        act("commission charge",v->{verifyBill(v,ORDER,v.c.smithy.offer(v.c).sample().form());photo("bill-small-serif");});
        post("确认照单打造");
        act("one payment",v->{
            check(v.c.smithy.orders()==1&&v.c.smithy.forged()==2,"contract receipt");v.require("本期委托已经交付");
            clickNothing(v);
        });
        load(REOPEN);
        act("book",v->{check(v.c.smithy.held().form()==2&&v.c.smithy.offer(v.c).closed(),"stale order");v.click("账簿");});
        act("fees",v->{
            var rows=v.c.smithy.history();
            check(rows.size()==2&&rows.get(0).action()==ORDER&&rows.get(1).action()==MAKE,"ledger movements");
            int net=rows.get(0).earned()-rows.get(0).paid();
            check(net>0&&rows.get(1).paid()>0&&rows.get(1).earned()==0,"expected opposing cash flows");
            visible(v,"净收 "+net+" 银");visible(v,"净付 "+rows.get(1).paid()+" 银");
            photo("ledger-serif");
        });
        size(false,false);
        load(REST);click("开炉");click("战斧");click("重钺刃");click("铁箍柄");
        act("axe",v->{photo("axe");v.click("骑枪");});
        click("长杆");click("翼尖");click("铁护手");
        act("lance",v->{var q=v.c.smithy.quote(v.c,MAKE,23);photo("lance");v.click("锻造需 "+q.cost()+" 银");});
        act("invoice",v->{verifyBill(v,MAKE,23);photo("invoice");});post("确认锻造");post("佩带");
        act("spear",v->{check(v.c.smithy.held().form()==23&&v.c.smithy.worn()==1,"spear");photo("rack");v.click("行装");});
        act("full portrait",v->{photo("portrait");press(v.map,GLFW_KEY_I);});
        load(BATTLE);
        act("battle",v->{before=v.c;stage=1;t=0;Net.send("fight",0,0);});
        waitFor("battle return",v->{check(fault==null,fault);return !pending&&v.c.encounter<0;});
        load(TOWN);
        act("exercise",v->{check(v.c.smithy.held()!=null&&hits==1,"missing combat trial");press(v.map,GLFW_KEY_Y);});
        click("兵器架");click("军剑");click("拆解");
        act("smelt",v->{var w=v.c.smithy.get(0);visible(v,"取回铁锭 "+w.recoverIron()+" 份、原木 "+w.recoverWood()+" 份");photo("smelt");});post("确认拆解");
        act("salvage",v->{
            check(v.c.smithy.get(0)==null&&v.c.smithy.held().form()==23,"changed held instead of highlighted weapon");
            v.click("账簿");
        });
        act("entries",v->{photo("ledger");press(v.map,GLFW_KEY_Y);});
        load(RESTORE);
    }
    private static void clickNothing(View v){
        check(v.find("锻好交货")==null,"can fulfill again");
    }
    private static void measure(ServerPlayer p){
        check(p.level().dimension()==Battle.DIM&&p.getPersistentData().contains(Battle.BACKUP),"untracked gear");
        var w=SmithSteel.read(p.getMainHandItem());
        check(w!=null&&w.form()==23,"real weapon not deployed");
        double damage=p.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double speed=p.getAttributeValue(Attributes.ATTACK_SPEED);
        double reach=p.getAttributeValue(ForgeMod.ENTITY_REACH.get());
        trace("SMITH_FIELD stamp="+w+" damage="+damage+" speed="+speed+" reach="+reach);
        check(Math.abs(damage-w.damage()*.01)<.0001&&Math.abs(speed-w.speed()*.01)<.0001&&
            Math.abs(reach-w.distance()*.01)<.0001,"combat stats");
        hits++;
    }
    private static void field(Minecraft mc){
        if(++t>350&&fault==null)fault="field timeout "+stage;
        if(fault!=null){
            if(raised){mc.options.keyUse.setDown(false);raised=false;}
            if(mc.screen instanceof CampaignScreen){stage=0;return;}
            if(t%15==0)Net.send("open",0,0);
            if(t>470){trace("SMITH_END errors=1 "+fault);Survey.complete(mc);}return;
        }
        if(stage==4){
            if(mc.screen instanceof CampaignScreen){stage=0;return;}
            if(t%30==0&&live(mc))Net.send("open",0,0);
            return;
        }
        if(!live(mc)||pending)return;
        if(stage==1){
            var w=SmithSteel.read(mc.player.getMainHandItem());
            if(w==null||t<28)return;
            check(w.form()==23,"client received the wrong weapon");
            job(mc,SurveySmith::measure);stage=2;t=0;
        }else if(stage==2&&t>=14){
            photo("combat");mc.options.keyUse.setDown(true);raised=true;stage=3;t=0;
        }else if(stage==3&&t>=12){
            if(!mc.player.isBlocking()&&t<30)return;
            if(mc.player.isBlocking()){shields++;photo("guard");}
            mc.options.keyUse.setDown(false);raised=false;
            Net.send("open",0,0);stage=4;t=0;
        }
    }
    static void tick(Minecraft mc){
        if(stage!=0){
            try{field(mc);}catch(RuntimeException|AssertionError e){fault=e.toString();}
            return;
        }
        run(mc,"smith",SurveySmith::plan,()->"forms="+forms+" signed="+clicksDone+" loaded="+loads+
            " rejected="+rejects+" deployed="+hits+" shield="+shields);
    }
}

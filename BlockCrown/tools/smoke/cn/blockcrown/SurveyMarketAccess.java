package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.Enterprise.*;
import static org.lwjgl.glfw.GLFW.*;

/** Reuse the same open trading folio as a siege starts and ends. Never buy
 * from the fixture: player orders come from rendered buttons and hotkeys. */
final class SurveyMarketAccess {
    private static final int START=0,CAMP=1,REMOTE=2,LIFT=3,ENEMY=4,PASS=5,FIRE=6,RESTORE=7;
    private static CompoundTag opening;
    private static Campaign before;
    private static volatile String fault;
    private static volatile int loads;
    private static int trades,posts,locked;
    private static Box oldButton;

    private static void arrange(Campaign c,int phase){
        switch(phase){
            case START->{
                travel(c,1);c.gold=800;c.xp=32;c.career.realm=0;c.career.rank=3;c.gear.color=0;
            }
            case CAMP->{
                var home=c.sites.get(1);
                var army=c.parties.stream().filter(p->p.kind==Dominion.NOBLE&&p.count>0&&
                    c.domain.hostile(home.faction,p.faction)).findFirst().orElseThrow();
                army.path.clear();army.camp=army.destination=1;army.x=home.x;army.y=home.y;
                army.readyAt=c.time+Campaign.PER_DAY;home.protectedUntil=0;
                check(c.domain.besieger(c,1)>=0&&c.enterprise.count()==1,"missing workshop or besieger");
            }
            case REMOTE->travel(c,0);
            case LIFT->{
                var army=c.parties.get(c.domain.besieger(c,1));
                army.camp=-1;army.destination=-1;army.path.clear();
            }
            case ENEMY->{
                travel(c,8);
                check(c.domain.hostile(c.career.realm,c.sites.get(c.here).faction),"expected hostile market");
            }
            case PASS->c.compact.decrees.pass[c.sites.get(c.here).faction]=c.day()+14;
            case FIRE->c.war.burn(c,c.here,3);
        }
    }
    private static void server(ServerPlayer p,int phase){
        try{
            var server=p.getServer();
            check(server!=null&&"marketaccess".equals(System.getProperty("blockcrown.survey"))&&
                Survey.scratch!=null&&Survey.scratch.startsWith("Survey")&&server.isSingleplayerOwner(p.getGameProfile())&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(Survey.scratch)&&
                p.level()==server.overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a disposable world");
            var data=CampaignData.get(p);
            check(data!=null&&data.state.seed==143748L&&data.state.paused&&data.state.encounter<0&&
                !data.state.mission.active(),"unexpected campaign");
            if(phase==START){
                check(data.state.gold==200&&data.state.enterprise.count()==0&&data.state.battles==0,"not a fresh campaign");
                opening=data.save(new CompoundTag());
            }
            var copy=CampaignData.load(phase==RESTORE?opening.copy():data.save(new CompoundTag()));
            arrange(copy.state,phase);
            var restored=CampaignData.load(copy.save(new CompoundTag()));
            var c=copy.state;var d=restored.state;
            check(c.here==d.here&&c.gold==d.gold&&c.time==d.time&&TradeGuide.block(c,c.here).equals(TradeGuide.block(d,d.here))&&
                Net.JSON.toJson(c.enterprise).equals(Net.JSON.toJson(d.enterprise))&&
                java.util.Arrays.equals(c.cargo,d.cargo),"ledger or permit changed on reload");
            server.overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),restored);
            check(CampaignData.get(p)==restored,"failed to install campaign");
            restored.setDirty();loads++;Net.sendView(p,d,0);
        }catch(AssertionError|RuntimeException ex){fault=ex.toString();}
    }
    private static void stage(int phase){
        act("stage "+phase,v->{before=v.c;SurveyTowns.drive(v.mc,p->server(p,phase));});
        waitFor("loaded "+phase,v->{check(fault==null,fault);return loads==phase+1&&v.c!=before;});
    }
    private static void key(int code,String page){
        act("open "+page,v->{if(!tab(v.map,page))press(v.map,code);});
        act("page "+page,v->check(tab(v.map,page),"wrong hotkey"));
    }
    private static void menu(int entry,String page){
        act("click "+page,v->{
            if(tab(v.map,page))return;
            var bars=((List<?>)read(v.map,"actions")).stream().map(a->new Box(read(a,"box")))
                .filter(a->a.y()==21&&a.h()==18).sorted(Comparator.comparingInt(Box::x)).toList();
            check(bars.size()==10,"no campaign tab bar");
            bars.get(entry).hit(v.map);
        });
        act("show "+page,v->check(tab(v.map,page),"wrong tab"));
    }
    private static void receipt(String action,Consumer<View> verify){
        waitFor(action,v->{if(v.c==before)return false;verify.accept(v);return true;});
    }
    private static List<Box> prices(View v){
        Box bread=v.require(Campaign.GOODS[0]).box();
        return v.buttons.stream().filter(b->b.w()==44&&b.h()==14&&b.y()<=bread.y()&&
            bread.y()+bread.h()<=b.y()+b.h()).sorted(Comparator.comparingInt(Box::x)).toList();
    }
    private static void trade(boolean buy,String shot){
        act(buy?"buy":"sell",v->{
            check(TradeGuide.open(v.c,v.c.here)&&prices(v).size()==2,"no prices");
            if(shot!=null)photo(shot);
            before=v.c;oldButton=prices(v).get(buy?0:1);oldButton.hit(v.map);
        });
        receipt("trade settled",v->{
            var a=before.sites.get(before.here);var b=v.c.sites.get(v.c.here);
            int amount=buy?1:-1,cost=buy?a.buy(0):-a.sell(0);
            check(v.c.cargo[0]==before.cargo[0]+amount&&a.stock[0]-b.stock[0]==amount&&
                v.c.gold==before.gold-cost&&b.cash-a.cash==cost,"silver or food mismatch");
            trades++;
        });
    }
    private static String reason(View v){
        String why=TradeGuide.block(v.c,v.c.here);check(!why.isEmpty(),"market open");
        check(v.ink.stream().anyMatch(i->i.text().contains(why)),"hidden reason "+why+" "+v.ink);
        return why;
    }
    private static void closed(String shot,boolean retry){
        act("closed "+shot,v->{
            reason(v);check(prices(v).isEmpty()&&TradeGuide.supplyAt(v.c,v.c.here)==null,"prices on shuttered market");
            locked++;photo(shot);
            if(retry){
                check(v.panel.contains(oldButton)&&v.buttons.stream().noneMatch(b->b.overlaps(oldButton)),"stale price button");
                before=v.c;
                int x=oldButton.x()+oldButton.w()/2,y=oldButton.y()+oldButton.h()/2;
                v.map.mouseClicked(x,y,0);v.map.mouseReleased(x,y,0);
            }
        });
        if(retry)act("no stale sale",v->check(before.gold==v.c.gold&&before.sales==v.c.sales&&
            before.cargo[0]==v.c.cargo[0]&&tab(v.map,"TRADE"),"sale after closure"));
    }
    private static void blockedDesks(){
        menu(3,"QUEST");
        act("no new post",v->{
            reason(v);
            check(v.find("接下委托")==null&&v.ink.stream().noneMatch(i->i.text().endsWith("做短工")),"posting under siege");
            photo("post-small");locked++;
        });
        key(GLFW_KEY_B,"ARMY");
        act("barracks",v->v.click("征兵升级"));
        act("enlistment closed",v->{
            reason(v);photo("barracks-small");locked++;
            check(v.c.sites.get(v.c.here).recruits>0&&v.c.gold>=v.c.hirePrice()&&
                v.c.company.occupied(v.c)<v.c.limit(),"no room, volunteers or pay for hire");
            before=v.c;v.click("暂不可征");
            check(number(read(v.map,"army"),"afterId")==0,"disabled hire dispatched");
        });
        act("no recruits",v->check(tab(v.map,"ARMY")&&v.c.here==before.here&&before.gold==v.c.gold&&
            v.c.count()==before.count()&&v.c.sites.get(v.c.here).recruits==before.sites.get(before.here).recruits,
            "hired in siege"));
        key(GLFW_KEY_I,"GEAR");
        act("inspect helmet category",v->v.click("头盔"));
        act("inspect helmet",v->v.click(Wardrobe.PIECES[0][2]));
        act("merchant closed",v->{
            String cause=reason(v);
            check(number(v.map,"fittingChoice")==2&&!v.c.gear.owns(0,2)&&v.buttons.stream().noneMatch(b->b.contains(v.require(cause).box())),
                "still clickable");
            photo("armour-small");locked++;
        });
        key(GLFW_KEY_Y,"FORGE");
        act("closed forge",v->{
            String why=reason(v);
            check(!v.c.smithy.quote(v.c,Smithy.MAKE,0).allowed(),"forge has an offer");
            before=v.c;photo("smith-small");locked++;v.click(why);
        });
        act("no order",v->check(before.gold==v.c.gold&&v.c.smithy.forged()==0,"forged through closed gate"));
    }
    private static void cash(boolean put){
        act(put?"deposit":"withdraw",v->{
            before=v.c;
            v.click((put?"注资 ":"收回 ")+FLOAT+" 银");
        });
        receipt("funds",v->{
            int amt=put?FLOAT:-FLOAT;
            check(before.gold-v.c.gold==amt&&v.c.enterprise.shop(0).funds()-before.enterprise.shop(0).funds()==amt,
                "transfer not balanced");
            posts++;
        });
    }
    private static void materialQuotes(View v){
        var town=v.c.sites.get(v.c.here);
        check(town.town,"need a town quotation");
        int previousY=-1,previousEdge=-1;
        for(int item:new int[]{2,5}){
            var title=v.require(Campaign.GOODS[item]).box();
            String stock="库存"+town.stock[item]+"份",price="首份买价"+town.buy(item)+"银";
            var quantity=v.ink.stream().filter(r->r.box().y()==title.y()&&r.text().replace(" ","").equals(stock))
                .findFirst().orElseThrow(()->new AssertionError("missing "+stock+" "+v.ink)).box();
            var unit=v.ink.stream().filter(r->r.box().y()==title.y()&&r.text().replace(" ","").equals(price))
                .findFirst().orElseThrow(()->new AssertionError("missing "+price+" "+v.ink)).box();
            check(title.y()>previousY&&quantity.x()>title.x()&&unit.x()>quantity.x()&&
                (previousEdge<0||previousEdge==unit.x()+unit.w()),"crossed material quotes "+v.ink);
            previousY=title.y();previousEdge=unit.x()+unit.w();
        }
    }
    private static void plan(){
        fault=null;opening=null;loads=trades=posts=locked=0;
        size(false,false);stage(START);menu(2,"TRADE");
        trade(true,"open");trade(false,null);
        act("shop",v->v.click("商行"));
        act("fort supplies",v->v.click("军需"));
        act("local supplies",v->v.click("本地"));
        act("market quotes",SurveyMarketAccess::materialQuotes);
        size(true,false);
        act("market quotes small",v->{materialQuotes(v);photo("materials-small");});
        size(true,true);
        act("market quotes small serif",SurveyMarketAccess::materialQuotes);
        size(false,false);
        act("return to workshops",v->v.click("开工坊"));
        act("buy bakery",v->{
            var offer=v.c.enterprise.offer(v.c,OPEN);
            check(offer.enabled(),"no lease");before=v.c;
            v.click("开"+NAME[BAKER]+"，付 "+offer.cost()+" 银");
        });
        receipt("shop registered",v->{
            check(v.c.enterprise.count()==1&&v.c.enterprise.find(1)==0&&before.gold-v.c.gold==before.enterprise.offer(before,OPEN).cost(),
                "wrong bakery");
            v.click("市场");posts++;
        });
        stage(CAMP);closed("besieged",true);
        size(true,false);closed("besieged-small",false);blockedDesks();
        stage(REMOTE);menu(2,"TRADE");
        act("holdings",v->v.click("商行"));
        act("remote register",v->v.click("账房 1"));
        act("deposit unavailable",v->{
            var denied=v.require("注资 "+FLOAT+" 银");
            check(!v.c.enterprise.offer(v.c,DEPOSIT).enabled()&&v.buttons.stream().noneMatch(b->b.contains(denied.box())),
                "remote deposit remains enabled");
            photo("sealed-small");v.click("撤铺");locked++;
        });
        act("protected closing",v->{
            v.require("封市时无法收回账款");v.require("撤铺收回 0 银");
            photo("cancel-small");v.click("保留");
        });
        stage(LIFT);size(false,false);
        cash(true);
        act("restored capital",v->photo("investment"));
        cash(false);
        act("markets",v->v.click("市场"));
        stage(ENEMY);size(true,true);
        closed("hostile-serif",false);
        stage(PASS);
        trade(true,"permit-serif");
        stage(FIRE);closed("burned-serif",true);
        stage(RESTORE);
        act("original campaign",v->{
            check(v.c.here==0&&v.c.gold==200&&v.c.count()==3&&v.c.enterprise.count()==0&&
                trades==3&&posts==3&&locked==9&&loads==8,"incomplete restoration");
        });
    }
    static void tick(Minecraft mc){
        run(mc,"marketaccess",SurveyMarketAccess::plan,()->"trades="+trades+" banking="+posts+" barred="+locked+" loads="+loads);
    }
}

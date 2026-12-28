package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import net.minecraft.client.Minecraft;

import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.sim.Tourney.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_L;

/** The field tournament is covered by SurveyTourney. Here the ordinary L
 * screen, calendar, sign-up and wager use actual hot areas and server sync. */
final class SurveyTourneyDesk {
    private static final int HOST=1,SILVER=250;
    private static Campaign prior;
    private static int charges,locks,dates;

    private static void venue(View v,int money){
        check(tab(v.map,"TOURNEY")&&v.c.here==HOST&&v.c.gold==money,"venue or balance "+v.c.gold);
        v.require(v.c.sites.get(HOST).name+"大会");
        v.require("现银 "+money+" 银");
        for(int n=0;n<3;n++)v.require(roundName(n));
        v.button("观赛");v.button("赛程");
    }
    private static void terms(View v,int money){
        venue(v,money);
        check(v.c.tourney.host()<0,"unexpected registration");
        v.require("报名费");v.require(FEE+" 银");v.require("冠军赏银");v.require(PRIZE+" 银");
        v.require("夺冠声望");v.require("+"+FAME+" 点");
        v.button("报名");v.button("地图");
    }
    private static void placed(View v){
        int amount=wager(LARGE);
        venue(v,SILVER-FEE-amount);
        check(v.c.tourney.bet()==amount&&v.c.tourney.host()==HOST,"wager not retained");
        v.require("本轮对手");v.require(v.c.tourney.rival(v.c,HOST,0));
        v.require("本轮已押 "+amount+" 银");v.require("胜后领回 "+(2*amount)+" 银");
        v.require("已含押金。败北、超时或退场都不退押金。");
        v.button("弃赛");v.button("上场");
    }
    private static void plan(){
        charges=locks=dates=0;
        size(true,false);
        change("open season",c->{
            travel(c,HOST);
            c.renown=2;c.gold=SILVER;
            check(c.tourney.open(c,HOST)&&c.tourney.blocked(c,JOIN).isEmpty(),"closed tournament");
        });
        act("school",v->press(v.map,GLFW_KEY_L));
        act("desk",v->{v.require("演武场");v.click("大会");});
        act("entry terms",v->{terms(v,SILVER);photo("entry-small");v.click("赛程");});
        act("first dates",v->{
            v.require("各城赛程");v.require(v.c.sites.get(HOST).name);v.require(v.c.tourney.hint(v.c,HOST));
            photo("dates-small");v.click("下一页");dates++;
        });
        act("more dates",v->{
            v.require("各城赛程");
            check(v.find(v.c.sites.get(HOST).name)==null,"calendar did not advance");
            v.button("上一页");v.click("会场");dates++;
        });
        act("register",v->{terms(v,SILVER);prior=v.c;v.click("报名");});
        waitFor("fee receipt",v->{
            if(v.c==prior)return false;
            venue(v,SILVER-FEE);
            check(v.c.tourney.host()==HOST&&v.c.tourney.bet()==0&&v.c.message.contains("交报名费 "+FEE+" 银"),"fee");
            v.require("可不下注，直接上场");v.require("仅可押自己一次");
            v.button("上场");charges++;return true;
        });
        size(true,true);
        act("own wager",v->{venue(v,SILVER-FEE);prior=v.c;v.click("押 "+wager(LARGE)+" 银");});
        waitFor("wager receipt",v->{
            if(v.c==prior)return false;
            placed(v);charges++;photo("wager-serif-small");return true;
        });
        act("prevent double wager",v->{prior=v.c;v.click("押 "+wager(SMALL)+" 银");});
        act("same receipt",v->{placed(v);check(prior==v.c,"disabled bet sent a command");locks++;});
        change("save paid wager",c->check(c.tourney.bet()==wager(LARGE)&&c.gold==SILVER-FEE-wager(LARGE),"server wager"));
        size(false,false);
        act("full venue",v->{placed(v);photo("wager");prior=v.c;v.click("弃赛");});
        waitFor("forfeit",v->{
            if(v.c==prior)return false;
            terms(v,SILVER-FEE-wager(LARGE));v.require("本届已参赛");
            check(v.c.message.contains("报名费 "+FEE+" 银和本轮押金 "+wager(LARGE)+" 银不退"),"withdrawal receipt");
            photo("forfeit");v.click("报名");locks++;return true;
        });
        change("next season short by one",c->{
            check(c.tourney.host()<0&&c.gold==SILVER-FEE-wager(LARGE),"repeat entry");
            c.time+=PERIOD*Campaign.PER_DAY;c.gold=FEE-1;
            check(c.tourney.blocked(c,JOIN).equals("报名还差 1 银"),"no shortfall");
        });
        size(true,false);
        act("shortfall",v->{terms(v,FEE-1);v.require("报名还差 1 银");photo("short-small");v.click("报名");});
        act("blocked",v->{terms(v,FEE-1);v.require("报名还差 1 银");v.click("演武");locks++;});
        act("back to school",v->{v.require("演武场");v.button("大会");v.click("×");});
        act("map",v->check(tab(v.map,"MAP")&&v.c.gold==FEE-1&&charges==2&&locks==3&&dates==2,"unfinished desk"));
    }
    static void tick(Minecraft mc){
        run(mc,"tourdesk",SurveyTourneyDesk::plan,()->"charges="+charges+" locks="+locks+" dates="+dates);
    }
}

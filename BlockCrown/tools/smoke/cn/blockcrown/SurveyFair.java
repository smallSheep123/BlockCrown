package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import java.util.Comparator;
import java.util.List;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_4;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_G;

/** From the gazetteer to a paid order, actual march and resale in a fresh survey world. */
final class SurveyFair {
    private static int legs,first;
    private static void quotation(View v){
        check(tab(v.map,"ATLAS"),"G did not open the gazetteer");
        v.require("青禾村 → 赤脊镇");v.require("羊毛 10 份");
        v.require("买 50 银，估收 76 银");v.require("货价差 +26 银");
        check(v.c.gold==200&&v.c.cargo[3]==0&&v.c.here==0,"preview placed an order");
    }
    private static void cumulative(View v){
        var receipt=v.ink.stream().filter(i->i.text().replace(" ","").equals("共售10份，共收76银")).findFirst().orElseThrow();
        var spread=v.require("货价差 +26 银");
        check(receipt.box().y()==spread.box().y()&&!receipt.box().overlaps(spread.box()),"cumulative proceeds overlap the spread");
    }
    private static void counter(View v){
        check(tab(v.map,"TRADE")&&v.c.cargo[3]==0&&v.c.gold==200,"unexpected existing wool");
        v.require("羊毛至赤脊镇");v.button("整单买 10 份 50 银");v.require("买一份");
        var wool=v.require("羊毛").box();
        var empty=v.ink.stream().filter(i->i.text().equals("无货")&&i.box().y()==wool.y()).findFirst().orElseThrow();
        check(v.buttons.stream().noneMatch(b->b.contains(empty.box())),"empty sale active");
    }
    private static void plan(){
        legs=0;
        size(true,false);
        act("opening purse",v->{
            check(v.c.seed==143748L&&v.c.here==0&&v.c.gold==200,"expected a new world");
            check(TradeGuide.best(v.c,v.c.here)!=null,"no opening offer");
            press(v.map,GLFW_KEY_G);
        });
        act("atlas",v->{quotation(v);v.button("进市场");photo("route");v.click("赤脊镇");});
        size(true,true);
        act("destination",v->{quotation(v);v.button("只行军");photo("destination");v.click("本地买货");});
        act("order",v->{counter(v);photo("order");});
        size(true,false);
        act("buy",v->{counter(v);photo("buy");v.click("整单买 10 份 50 银");});
        waitFor("bought",v->{
            if(v.c.gold==200)return false;
            check(v.c.gold==150&&v.c.cargo[3]==10&&v.c.sales==0&&v.c.here==0,"wrong exact price or dispatch");
            v.require("羊毛已装 10 份");v.button("去赤脊镇");photo("loaded");legs++;
            press(v.map,GLFW_KEY_4);return true;
        });
        waitFor("go",v->{if(v.c.speed!=4)return false;v.click("去赤脊镇");return true;});
        waitFor("arrive",v->{
            check(v.c.encounter<0&&v.c.cargo[3]==10,"cargo changed");
            if(v.c.here!=1||!v.c.paused)return false;
            check(v.c.gold==150&&v.c.sales==0,"automatic sale");
            var bars=((List<?>)read(v.map,"actions")).stream().map(a->new Box(read(a,"box")))
                .filter(a->a.y()==21&&a.h()==18).sorted(Comparator.comparingInt(Box::x)).toList();
            check(bars.size()==10,"market tab");bars.get(2).hit(v.map);legs++;return true;
        });
        size(true,true);
        act("reprice",v->{
            v.require("羊毛余 10 份");v.button("全卖 10 份 76 银");photo("resale");v.click("改为五份");
        });
        act("partial",v->{
            var q=TradeGuide.order(v.c,3,5,false);first=q.total();
            var wool=v.require("羊毛").box();
            var sale=v.buttons.stream().filter(b->b.w()==44&&b.h()==14&&b.y()<=wool.y()&&b.y()+b.h()>wool.y())
                .max(Comparator.comparingInt(Box::x)).orElseThrow();
            check(v.ink.stream().anyMatch(i->sale.contains(i.box())&&i.text().replace(" ","").equals("5份"+first+"银")),"missing exact batch price");
            sale.hit(v.map);
        });
        waitFor("final sale",v->{
            if(v.c.sales==0)return false;
            check(v.c.gold==150+first&&v.c.cargo[3]==5&&v.c.sales==first,"partial receipt");
            v.require("羊毛余 5 份");photo("partial");legs++;
            v.click("全卖 5 份 "+(76-first)+" 银");return true;
        });
        waitFor("actual difference",v->{
            if(v.c.sales==first)return false;
            check(v.c.cargo[3]==0&&v.c.sales==76&&v.c.gold==226&&v.c.here==1,"wrong cash credit");
            cumulative(v);photo("settled");legs++;return true;
        });
        size(true,false);
        act("pixel receipt",v->{cumulative(v);photo("profit");});
        size(false,false);
        act("final receipt",v->{check(legs==4,"skipped order");cumulative(v);photo("book");});
    }
    static void tick(Minecraft mc){
        run(mc,"fair",SurveyFair::plan,()->"legs="+legs);
    }
}

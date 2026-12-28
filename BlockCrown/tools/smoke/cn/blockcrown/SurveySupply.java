package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.TradeGuide;
import java.util.List;
import net.minecraft.client.Minecraft;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;

/** Drive the actual clickable bread icon. Never inject an order or a movement. */
final class SurveySupply {
    private static Campaign before;
    private static int routes;
    private static void bread(View v){
        var targets=((List<?>)read(v.map,"actions")).stream().map(a->new Box(read(a,"box")))
            .filter(box->box.y()==2&&box.h()==16).toList();
        check(targets.size()==1,"missing ration button "+targets);
        before=v.c;targets.get(0).hit(v.map);routes++;
    }
    private static void selection(View v,int place,String page,String name){
        var offer=TradeGuide.supply(v.c);
        check(tab(v.map,page)&&before==v.c&&v.c.here==0&&v.c.paused,"selection spent money or moved party");
        check(place<0?offer==null:offer!=null&&offer.site()==place,"wrong target "+offer);
        if(page.equals("ATLAS")){
            var atlas=read(v.map,"atlas");
            check(number(atlas,"selected")==Math.max(place,0)&&(boolean)read(atlas,"provisions"),"wrong atlas entry");
            check(java.util.Objects.equals(offer,read(atlas,"bread"))&&read(atlas,"quote")==null,"unrelated price");
        }
        Survey.trace("SUPPLY_UI "+name+" "+page+" "+offer+" gold="+v.c.gold+" bread="+v.c.cargo[0]);
        photo(name);v.map.showPage(0);
    }
    private static void plan(){
        routes=0;before=null;
        size(false,false);
        change("out of stock",c->{
            travel(c,0);c.cargo[0]=0;
            for(var s:c.sites)s.stock[0]=0;
            c.sites.get(1).stock[0]=36;
        });
        act("find market",SurveySupply::bread);
        act("remote",v->selection(v,1,"ATLAS","remote"));
        change("replenish",c->c.sites.get(0).stock[0]=30);
        act("current market",SurveySupply::bread);
        act("local",v->selection(v,0,"TRADE","home"));
        size(true,true);
        change("depletion",c->c.sites.get(0).stock[0]=0);
        act("find again",SurveySupply::bread);
        act("compact market",v->selection(v,1,"ATLAS","remote-small"));
        change("out of stock everywhere",c->c.sites.get(1).stock[0]=0);
        act("no market",SurveySupply::bread);
        act("no stock",v->selection(v,-1,"ATLAS","empty-small"));
        size(false,false);
    }
    static void tick(Minecraft mc){
        SurveyChapters.run(mc,"supply",SurveySupply::plan,()->"routes="+routes);
    }
}

package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.TradeGuide;
import cn.blockcrown.sim.Wardrobe;
import net.minecraft.client.Minecraft;
import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_I;

/** Read the actual glyphs, tooltips and buttons, including both F7 fonts.
 * Inject the pointer into the detached test frame only. Never move the OS mouse. */
final class SurveyLegibility {
    static int mx=-1,my=-1;
    private static int hints,orders,labels,armours;
    private static int expectedCoin,expectedGoods;
    private static Campaign before;
    private static Box buy;
    private static String last;
    private static void reset(){mx=my=-1;}
    private static void point(Ink i){mx=i.box().x()+1;my=i.box().y()+2;}
    private static void point(Box b){mx=b.x()+b.w()/2;my=b.y()+b.h()/2;}
    private static List<Ink> words(){return SurveyChapters.pageInk();}
    private static void clean(View v,List<Ink> rows){
        var screen=new Box(0,0,v.map.width,v.map.height);
        var seen=new ArrayList<Ink>();
        for(var r:rows){
            check(screen.contains(r.box()),"off screen "+r);
            check(!r.text().contains("·")&&!r.text().contains("…"),"incomplete attribute "+r);
            for(var prev:seen)check(!prev.box().overlaps(r.box()),"overprint "+prev+" "+r);
            seen.add(r);labels++;
        }
        check(!seen.isEmpty(),"empty screen");
    }
    private static List<Ink> head(View v){
        var rows=words().stream().filter(i->i.box().y()==5).toList();
        check(rows.size()>=6&&rows.size()<=7,"header "+rows);
        var tiles=rows.subList(rows.size()-5,rows.size());
        clean(v,rows);
        for(int i=0;i<5;i++)check(tiles.get(i).text().contains(new String[]{"银","可战","军粮","士气","声望"}[i]),"missing label "+rows);
        return tiles;
    }
    private static void panel(View v,String title){
        var p=v.panel;
        var all=words();int n=-1;
        for(int i=0;i<all.size();i++)if(all.get(i).text().contains(title)&&p.contains(all.get(i).box())){n=i;break;}
        check(n>=0,"no heading "+title);
        clean(v,all.subList(n,all.size()));
    }
    private static void hint(View v,String... marks){
        var tip=(String[])read(v.map,"tip");
        check(tip!=null,"no tooltip at "+mx+","+my);
        String expected=String.join("",tip).replaceAll("\\s+","");
        for(String mark:marks)check(expected.contains(mark),"absent "+mark+" in "+expected);
        int index=words().size();String printed="";
        while(index>0&&printed.length()<expected.length())printed=words().get(--index).text().replaceAll("\\s+","")+printed;
        check(printed.equals(expected),"truncated hint "+printed);
        clean(v,words().subList(index,words().size()));hints++;
    }
    private static void headers(int width,int height,boolean serif){
        String tag=width+"-"+(serif?"book":"pixel");
        size(width,height,serif);
        for(int i=0;i<5;i++){
            int which=i;
            act(tag+" point "+i,v->point(head(v).get(which)));
            act(tag+" label "+i,v->{
                switch(which){
                    case 0->hint(v,"全队每日发饷"+v.c.wages()+"银","持有"+v.c.gold+"银");
                    case 1->hint(v,"可出战的部下"+v.c.count()+"人","养伤"+v.c.company.injured(v.c)+"人","编制上限"+v.c.limit()+"人","俘虏");
                    case 2->hint(v,"面包库存"+v.c.cargo[0]+"份","每天消耗"+v.c.dailyFood()+"份");
                    case 3->hint(v,"断粮","欠饷","低于"+v.c.desertionThreshold()+"点");
                    case 4->hint(v,"声望"+v.c.renown+"点","每10点声望");
                }
                if((width==320&&which==1)||(width==720&&which<3))photo(tag+"-"+which);
                reset();
            });
        }
    }
    private static void trade(boolean small,boolean serif){
        String tag=(small?"small":"full")+(serif?"-book":"-pixel");
        size(small,serif);
        change(tag+" trade",c->{
            travel(c,0);c.gold=200;c.sites.get(0).stock[5]=3;c.sites.get(0).cash=350;
            c.cargo[0]=10;c.cargo[5]=0;
        });
        act("market",v->v.map.showPage((int)read("CampaignScreen","TRADE")));
        act("single",v->{
            check(tab(v.map,"TRADE"),"wrong page");
            panel(v,"市场");v.click("改为五份");
        });
        act("batch",v->{
            panel(v,"市场");
            v.require("改为一份");v.require("批量买");
            var price=TradeGuide.order(v.c,5,5,true);
            check(price.units()==3&&price.limit()==TradeGuide.Limit.STOCK&&!price.stop().isBlank(),"bad test stock");
            String label=price.units()+"份 "+price.total()+"银";
            buy=v.button(label);
            expectedCoin=v.c.gold-price.total();expectedGoods=v.c.cargo[5]+price.units();
            photo(tag+"-market");point(buy);before=v.c;
        });
        act("confirm",v->{
            hint(v,"铁锭","买入3份","共付"+(before.gold-expectedCoin)+"银","只剩这几份");
            photo(tag+"-partial");reset();buy.hit(v.map);
        });
        waitFor("check payment",v->{
            if(v.c==before)return false;
            check(v.c.gold==expectedCoin&&v.c.cargo[5]==expectedGoods&&v.c.sites.get(0).stock[5]==0,"actual price");
            check(v.c.message.contains("共付 "+(before.gold-expectedCoin)+" 银")&&!v.c.message.contains("·"),"bad receipt "+v.c.message);
            last=v.c.message;before=v.c;orders++;point(buy);return true;
        });
        act("sold out",v->{hint(v,"无法买入","已售罄");photo(tag+"-sold");reset();});
        act("unit mode",v->v.click("改为一份"));
        act("unit price",v->{v.require("买一份");v.click("×");});
    }
    private static void gearTotals(int armor,int weight){
        String words="护甲"+armor+"点，负重"+weight+"点";
        check(words().stream().anyMatch(row->row.text().replace(" ","").equals(words)),"missing total "+words);
    }
    private static void gear(boolean small,boolean serif){
        String tag=(small?"small":"full")+(serif?"-book":"-pixel");
        size(small,serif);
        act("open gear",v->press(v.map,GLFW_KEY_I));
        act("before",v->{
            check(tab(v.map,"GEAR"),"gear");
            panel(v,"行装");
            gearTotals(v.c.gear.armor(),v.c.smithy.weight(v.c));
            before=v.c;v.click("分片板甲");
        });
        act("preview",v->{
            check(v.c==before&&v.c.gear.worn[1]==1,"fitting spent currency");
            var gear=v.c.gear;
            gearTotals(gear.armor()+Wardrobe.DEFENCE[1][4]-Wardrobe.DEFENCE[1][1],
                v.c.smithy.weight(v.c)+Wardrobe.MASS[1][4]-Wardrobe.MASS[1][1]);
            var fitting=v.require("试穿").box();
            check(fitting.y()>=v.panel.y()+v.panel.h()-43&&v.panel.contains(fitting),"preview overlaps boots");
            check(words().stream().anyMatch(i->i.text().replace(" ","").equals("护甲8点，重量13点")),"missing item units");
            int price=Wardrobe.PRICE[1][4];
            v.button(v.c.gold<price?"还差 "+(price-v.c.gold)+" 银":"购置并穿戴 "+price+" 银");
            point(v.require("分片板甲"));photo(tag+"-armour");
        });
        act("detail",v->{
            hint(v,"售价340银","这件护甲提供8点防护","单件重量13点","换装后护甲从4点变为9点","负重从5点变为15点");photo(tag+"-fitting");
            armours++;reset();press(v.map,GLFW_KEY_I);
        });
    }
    private static void plan(){
        reset();hints=orders=labels=armours=0;
        change("roster",c->{travel(c,0);c.company.prisoners=2;c.company.wounded[1]=2;c.roster.people(c);});
        headers(320,240,false);headers(320,240,true);headers(720,450,false);headers(720,450,true);
        trade(true,true);trade(false,false);
        gear(true,true);gear(true,false);gear(false,true);gear(false,false);
        act("done",v->check(hints==28&&orders==2&&armours==4,"missing proof "+last));
    }
    static void tick(Minecraft mc){
        run(mc,"legibility",SurveyLegibility::plan,()->"labels="+labels+" hints="+hints+" orders="+orders+" fittings="+armours);
    }
}

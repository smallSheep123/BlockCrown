package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.List;
import static java.lang.Math.*;
import static cn.blockcrown.sim.Enterprise.*;

/** Market folio. Quoting and settling use the same server-side rules. */
final class EnterpriseBook {
    private static final int INK=0xff382619,DIM=0xff754423,EDGE=0xff9e703c,DARK=0xff332117;
    private static final int RED=0xff883d29,GREEN=0xff284e40,CREAM=0xfffae9c5,GOLD=0xfff5c26f;
    private static final String[] TABS={"开工坊","账房","车队"};
    private static final String[] PURPOSE={"面包可在本地出售，或留给队伍","军料可抵军械契约，也可交付守具","每份修补船体 54 点，先修旗舰"};
    private static final ItemStack[] ITEMS={
        new ItemStack(Items.BREAD),new ItemStack(Items.IRON_CHESTPLATE),new ItemStack(Items.OAK_BOAT)};
    private static final ItemStack[] INPUTS={new ItemStack(Items.WHEAT),new ItemStack(Items.OAK_LOG),
        new ItemStack(Items.WHITE_WOOL),new ItemStack(Items.LEATHER),new ItemStack(Items.IRON_INGOT)};
    private final CampaignScreen page;
    private final CargoBook lots;
    private boolean open,confirm,details;
    private int tab,kind,selected=-1,row,choice,filter=-1,depot=-1;
    private int backItem=-1;
    private Campaign priced;
    private List<Offer> routes=List.of();
    EnterpriseBook(CampaignScreen page){this.page=page;lots=new CargoBook(page);}
    void open(){open=true;tab=-1;confirm=details=false;priced=null;selected=-1;backItem=-1;lots.reset();}
    void leave(){open=confirm=false;priced=null;routes=List.of();lots.reset();}
    private void split(GuiGraphics g,int x,int y,int w,String left,String right,int ink){
        int a=page.measure(left),b=page.measure(right);
        if(a+b+9<=w){
            page.text(g,left,x,y,ink);
            page.text(g,right,x+w-b,y,ink);
        }else{
            put(g,left,x,y,w,ink);
            page.info(x,y,w,11,left,right);
        }
    }
    private static String outcome(long n){
        return n>0?"赚 "+n+" 银":n<0?"亏 "+(-n)+" 银":"收支相抵";
    }
    private void put(GuiGraphics g,String text,int x,int y,int w,int ink){
        page.text(g,page.fit(text,w),x,y,ink);
        if(page.measure(text)>w)page.info(x,y,w,11,text);
    }
    private void center(GuiGraphics g,String text,int x,int y,int w,int ink){
        page.middle(g,page.fit(text,w),x+w/2,y,ink);
    }
    private void press(GuiGraphics g,int x,int y,int w,String label,String hint,Runnable act){
        page.button(g,x,y,w,16,label,false,hint,act);
    }
    private void order(GuiGraphics g,int x,int y,int w,Offer q,String label,String hint,Runnable after){
        if(q.enabled()){
            page.button(g,x,y,w,16,label,true,hint,()->{
                Net.send("enterprise",q.code(),q.stamp());
                if(after!=null)after.run();
            });
        }else{
            g.fill(x,y,x+w,y+16,0x74654a2a);
            g.fill(x+1,y+1,x+w-1,y+15,0x7ee0d4b8);
            center(g,label,x+2,y+3,w-4,DIM);
            page.info(x,y,w,16,q.block(),hint);
        }
    }
    private void order(GuiGraphics g,int x,int y,int w,Offer q,String label,String hint){
        order(g,x,y,w,q,label,hint,null);
    }
    private static String sign(long n){return (n>0?"+":"")+n;}
    private static String risk(OverlandContract t){
        if(t.threatened())return "车队遇袭，续程时清点损失";
        if(t.lost()+t.plunder()>0)return "遇劫丢货 "+t.lost()+" 份，丢了 "+t.plunder()+" 银";
        if(t.barred())return "目的地封市，未售出的货已运回";
        if(!t.moving())return t.protectedOnce()?"车队已平安返回":"车队已返回，沿途无损";
        return t.protectedOnce()?"已护住一程，仍需提防劫货":"途中可能遇劫，可随车押运";
    }
    private String reserve(Campaign c,Offer q){
        int left=c.gold-q.cost();
        return "付款后剩 "+left+" 银，"+(left<c.wages()?"不够发一天军饷":"全队日饷 "+c.wages()+" 银");
    }
    void fleets(GuiGraphics g,Campaign c,HarbourBook.Axis ax,HarbourBook.Axis ay){
        var f=c.enterprise.freight();
        if(f==null||!f.moving())return;
        int x=ax.project(f.x(),f.y()),y=ay.project(f.x(),f.y());
        if(x<-9||y<31||x>g.guiWidth()+9||y>g.guiHeight()-27)return;
        int a=ax.project(c.x,c.y),b=ay.project(c.x,c.y);
        if(abs(a-x)<13&&abs(b-y)<11)x+=x<a?-12:12;
        g.fill(x-6,y+5,x+7,y+7,DARK);
        g.fill(x-5,y+5,x+6,y+6,GOLD);
        Heraldries.party(g,x,y-1,0,0,17);
        if(page.over(x-8,y-9,17,18))page.tip("商行车队"+f.status(c),
            "车上有 "+f.cargo()+" 份"+Campaign.GOODS[f.item()],"随车货款 "+f.balance()+" 银",risk(f));
    }
    boolean show(GuiGraphics g,Campaign c,int x,int y,int w,int h,Runnable map){
        if(!open||c.naval.sailing())return false;
        Enterprise e=c.enterprise;
        if(tab<0){selected=e.find(c.here);tab=selected>=0?1:e.freight()!=null?2:e.count()==LIMIT?1:0;}
        if(g.guiWidth()<480)g.fill(0,40,g.guiWidth(),g.guiHeight()-37,0x72130e0c);
        g.fill(x+2,y+2,x+w+3,y+h+3,0x62291a11);
        g.fill(x,y,x+w,y+h,EDGE);
        Heraldries.vellum(g,x+1,y+1,w-2,h-2);
        g.fill(x+1,y+1,x+w-1,y+21,GREEN);
        g.fill(x+1,y+20,x+w-1,y+21,0xffcc9b5b);
        Heraldries.party(g,x+12,y+10,0,0,18);
        var supply=c.domain.siegeTrain.supply;
        int notice=supply.next(c,-1);
        boolean returned=e.latest()!=null;
        if(tab==4&&!returned)tab=2;
        String heading=c.here<0?"商行（在途）":c.sites.get(c.here).name+"商行";
        int space=w-(returned?170:130);
        put(g,page.measure(heading)<=space?heading:"商行",x+24,y+6,space,CREAM);
        page.info(x+24,y+3,space,15,heading);
        if(returned)page.button(g,x+w-143,y+3,38,15,"运账",tab==4,
            "最近一车的进货、转售和损失",()->{tab=4;confirm=false;backItem=-1;lots.reset();});
        page.button(g,x+w-102,y+3,41,15,"军需",tab==3,
            notice<0?"交付或调拨守具":"有城镇征购守具，点击查看市价与期限",
            ()->{tab=3;confirm=false;lots.reset();depot=supply.posted(c,c.here)||supply.domestic(c,c.here)?c.here:notice;});
        if(notice>=0&&tab!=3)Heraldries.shine(g,x+w-68,y+8,2,GOLD);
        page.button(g,x+w-58,y+3,36,15,"市场",false,"返回市场",this::leave);
        page.button(g,x+w-19,y+3,16,15,"×",false,"返回舆图",()->{leave();map.run();});
        int root=x+6,wide=w-12;
        for(int i=0;i<3;i++){
            int to=i;
            page.button(g,root+i*(wide+3)/3,y+24,(wide-6)/3,16,
                i==1?"账房 "+e.count():TABS[i],tab==to,
                i==0?"选择工坊，核对原料成本":i==1?"各地工坊的账款、存货与经营方式":"雇车发货、沿途位置与回款",
                ()->{tab=to;confirm=details=false;backItem=-1;lots.reset();});
        }
        int top=y+44,height=h-49;
        if(tab==0)found(g,c,root,top,wide,height);
        else if(tab==1)manage(g,c,root,top,wide,height);
        else if(tab==3)fort(g,c,root,top,wide,height,map);
        else if(tab==4){
            lots.road(g,c,e.latest(),root,top,wide,height);
            press(g,root,top+height-16,wide,e.arrived()!=null?"查看回款":"返回车队","查看当前车队或按市价重新雇车",()->tab=2);
        }
        else if(lots.packing(g,c,root,top,wide,height,()->priced=null))return true;
        else if(e.freight()==null)hire(g,c,root,top,wide,height);
        else trace(g,c,root,top,wide,height,map);
        return true;
    }
    private void fort(GuiGraphics g,Campaign c,int x,int y,int w,int h,Runnable map){
        var supply=c.domain.siegeTrain.supply;
        if(depot<0||depot>=c.sites.size())depot=c.here;
        int i=depot,other=supply.next(c,i);
        boolean here=i==c.here,open=supply.posted(c,i),donate=supply.domestic(c,i);
        press(g,x,y,38,"本地","查看队伍所在地",()->depot=c.here);
        if(other>=0&&other!=i)press(g,x+w-45,y,45,"换城","查看下一座征购军械的城镇",()->depot=other);
        if(i<0){
            center(g,"军需",x+41,y+3,w-90,INK);
            put(g,"到城镇交货或调拨",x,y+23,w,DIM);return;
        }
        var s=c.sites.get(i);
        center(g,s.name+(here?"（本地）":""),x+39,y+3,w-86,INK);
        page.info(x+39,y,w-86,16,c.country(s.faction)+ "的"+s.name,supply.brief(c,i));
        boolean hostile=c.domain.hostile(c.career.realm,s.faction);
        String cost="要 5 份原木，另加 2 份铁锭或军料";
        int row=y+21,b=y+h-16,half=(w-3)/2,r=x+w-half;
        String reason=supply.brief(c,i);
        var notice=MarketReadout.supply(supply.detail(c,i),w,h,page::measure);
        put(g,reason,x,row,w,open?GREEN:INK);
        page.info(x,row,w,12,reason,notice.full());
        if(!s.town){
            put(g,"城墙受损或邻地失守，城镇会征购守具",x,row+16,w,DIM);
            if(h>=121)put(g,"须到城镇交货，围城时封市",x,row+31,w,DIM);
            put(g,other<0?"各地暂无征购":"点“换城”看征购地",x,b,w,GREEN);
            return;
        }
        int bid=supply.price(c,i,false),parts=supply.price(c,i,true);
        if(h>=180){
            plaque(g,x,row+14,w,ARMOURER,"城防 "+s.wall+"%，守军 "+s.guards()+" 人",
                open?notice:MarketReadout.supply("下场守城，指挥战力提高 15%",w,h,page::measure));
            row+=44;
        }else if(open&&!notice.rows().isEmpty()){
            readout(g,notice,x,row,w,DIM);
            row+=notice.hoverHeight();
        }
        put(g,cost,x,row+14,w,INK);
        page.info(x,row+14,w,12,"每次交原木 5，另选铁锭 2 或甲作坊军料 2",
            "守军装备投石车、石弹和火罐，交战后耗尽");
        // A market price is for the first unit, not the entire stock or
        // the five logs/two ingots requested above. Never elide the second item.
        for(int line=0;line<2;line++){
            int item=line==0?2:5,at=row+28+line*12;
            String name=Campaign.GOODS[item],stock="库存 "+s.stock[item]+" 份",price="首份买价 "+s.buy(item)+" 银";
            int inset=page.measure(name)+7,span=page.measure(price);
            if(inset+page.measure(stock)+span+5>w){
                stock=stock.replace(" ","");price=price.replace(" ","");span=page.measure(price);
            }
            int col=x+w-span;
            put(g,name,x,at,inset-2,INK);
            put(g,stock,x+inset,at,col-x-inset-3,DIM);
            put(g,price,col,at,span,DIM);
            page.info(x,at,w,12,"市集库存及首份买价",name+" "+stock,price,
                "逐件计价，仓内须留 12 份原木和 9 份铁锭");
        }
        row+=12;
        if(hostile&&open){
            put(g,"交战中，敌国不能承接军需",x,b-16,w,RED);
            put(g,other>=0&&other!=i?"点“换城”查看其他征购":"不能承接本城军需",x,b,w,DIM);
            return;
        }
        if(row+54<=b-18){
            if(!here&&open){
                int pay=supply.estimate(c,c.here);
                boolean loaded=c.cargo[2]>=5&&c.cargo[5]>=2;
                put(g,loaded?"铁木已备齐，到城后亲自交货":pay<0?"所在地备料不足，需另觅货源":
                    "本地备货 "+pay+" 银，预计"+outcome(bid-pay),x,row+42,w,loaded||pay>=0&&bid>=pay?GREEN:RED);
                page.info(x,row+42,w,12,"按现价从队伍所在地买齐一批原料，未扣途中开支",
                    "守军会自行采购，出发前留意余期和货量");
            }else put(g,open?"按到货时的本城物价结算，至多 80 银":"围城停运，交战国不能承接军需",x,row+42,w,DIM);
        }
        if(row+70<=b-18&&open)put(g,"满两日可就地采购，缺料或超价则等货",x,row+58,w,DIM);
        if(row+86<=b-18&&open)put(g,"就市采购后须留原木 12、铁锭 9",x,row+74,w,DIM);
        if(row+102<=b-18&&open)put(g,"增配投石车，指挥战力提高 15%",x,row+90,w,DIM);
        if((open||donate)&&!c.domain.siegeTrain.fortified(i)){
            if(here){
                var shop=c.enterprise.shop(c.enterprise.find(i));
                String have="随身原木 "+c.cargo[2]+" 份，铁锭 "+c.cargo[5]+" 份。作坊军料 "+
                    (shop!=null&&shop.kind()==ARMOURER?shop.stock():0)+" 份";
                put(g,have,x,b-16,w,GREEN);
                order(g,x,b,half,c.enterprise.offer(c,SUPPLY),donate?"拨铁木":"交铁木 "+bid+"银",
                    "交 5 份原木和 2 份铁锭"+(donate?"，自领地不收银":"，由国库付银"));
                order(g,r,b,half,c.enterprise.offer(c,WORKSHOP),donate?"拨军料":"交军料 "+parts+"银",
                    "交 5 份原木和本城甲作坊的 2 份军料"+(donate?"，自领地不收银":"，货款直接付给你"));
            }else{
                if(donate)put(g,"驻地调拨，不付银",x,b-16,w,GREEN);
            else split(g,x,b-16,w,"交铁木收 "+bid+" 银","交军料收 "+parts+" 银",GREEN);
                press(g,x,b,w,"前往"+s.name,"到达时按实际库存重新报价，封城时交货中止",
                    ()->{Net.send("visit",i,0);leave();map.run();});
            }
        }else{
            if(here&&!c.enterprise.receipt().isEmpty()){
                String bill=c.enterprise.receipt();
                int split=bill.lastIndexOf("，");
                if(split>0&&!bill.equals(page.fit(bill,w))){
                    if(h>=145&&!open)put(g,bill.substring(0,split),x,b-31,w,INK);
                    put(g,bill.substring(split+1),x,b-16,w,GREEN);
                }else put(g,bill,x,b-16,w,GREEN);
                page.info(x,b-16,w,13,bill);
            }
            put(g,other<0?"各地暂无征购":"点“换城”看征购地",x,b,w,DIM);
        }
    }
    private void plaque(GuiGraphics g,int x,int y,int w,int kind,String title,String line){
        plaque(g,x,y,w,kind,title,new MarketReadout(line,List.of(line),23,12));
    }
    private void plaque(GuiGraphics g,int x,int y,int w,int kind,String title,MarketReadout detail){
        g.fill(x,y,x+w,y+40,EDGE);
        g.fillGradient(x+1,y+1,x+w-1,y+39,0xff503922,0xff31281d);
        g.fill(x+5,y+5,x+35,y+35,0xffac8757);
        g.fill(x+6,y+6,x+34,y+34,0xff735533);
        g.renderItem(ITEMS[kind],x+12,y+12);
        put(g,title,x+40,y+(detail.rows().size()>1?4:8),w-44,GOLD);
        readout(g,detail,x+40,y,w-44,CREAM);
    }
    private void readout(GuiGraphics g,MarketReadout detail,int x,int y,int w,int ink){
        var rows=detail.rows();
        for(int i=0;i<rows.size();i++)put(g,rows.get(i),x,y+detail.row(i),w,ink);
        if(rows.size()>1&&detail.hovered(page::over,x,y,w))page.tip(detail.full());
    }
    /** Show live stock and the whole batch cost. Buying the fifth sack
     * need not cost the same as buying the first one. */
    private void supplies(GuiGraphics g,Campaign.Site s,int k,int x,int y,int w){
        int n=0;
        for(int id=1;id<Campaign.GOODS.length;id++)if(ingredient(k,id)>0)n++;
        int j=0;
        for(int id=1;id<Campaign.GOODS.length;id++){
            int amount=ingredient(k,id);
            if(amount==0)continue;
            int left=x+(w+3)*j/n,width=(w+3)/n-3,price=materialCost(s,k,id);
            g.fill(left,y,left+width,y+37,0x738e6438);
            g.fillGradient(left+1,y+1,left+width-1,y+36,0xffeddbb0,0xffc6a775);
            g.renderItem(INPUTS[id-1],left+2,y+2);
            put(g,Campaign.GOODS[id]+"×"+amount,left+21,y+5,width-22,INK);
            center(g,"存 "+s.stock[id]+" 份"+(price<0?"，缺货":"，共 "+price+" 银"),left+1,y+21,width-2,price<0?RED:GREEN);
            page.info(left,y,width,37,s.name+"市场还有 "+s.stock[id]+" 份",
                "每批用 "+amount+" 份"+Campaign.GOODS[id]+(price<0?"，缺货":"，共需 "+price+" 银"));
            j++;
        }
    }
    private void itinerary(GuiGraphics g,Campaign c,OverlandContract f,int x,int y,int w){
        boolean home=f.back()||!f.moving();
        var from=c.sites.get(home?f.market():f.home());var to=c.sites.get(home?f.home():f.market());
        int start=x+26,end=x+w-26,pos=start+f.percent()*(end-start)/100;
        g.fill(x,y,x+w,y+43,0x438d602d);
        g.fill(x,y,x+w,y+1,EDGE);g.fill(x,y+42,x+w,y+43,EDGE);
        for(int j=start;j<end;j+=5)g.fill(j,y+14,j+3,y+16,j<pos?GREEN:DIM);
        Heraldries.fort(g,x+13,y+14,from.town,from.faction,24);
        Heraldries.fort(g,x+w-13,y+14,to.town,to.faction,24);
        Heraldries.party(g,pos,y+13,0,0,22);
        put(g,from.name,x+4,y+28,(w-44)/2,INK);
        center(g,(home?"返程 ":"去程 ")+f.percent()+"%",x+w/2-30,y+28,60,GREEN);
        int n=page.measure(to.name);
        put(g,to.name,x+w-4-n,y+28,n,INK);
    }
    private void found(GuiGraphics g,Campaign c,int x,int y,int w,int h){
        Enterprise e=c.enterprise;
        for(int i=0;i<3;i++){
            int k=i;
            page.button(g,x+i*(w+3)/3,y,(w-6)/3,16,NAME[i],kind==i,PURPOSE[i],()->kind=k);
        }
        Offer q=e.offer(c,OPEN+kind);
        Terms t=e.terms(c,c.here,kind);
        String fees="铺价 "+key(kind)+" 银，本钱 "+capital(kind)+" 银";
        String out="每批成本 "+t.cost()+" 银，估收 "+t.gross()+" 银";
        int demand=e.demand(c,c.here,kind);
        String estimate=t.estimate(kind,demand);
        String shortView=estimate.replace("按现价","").replace("当地眼下没有买家，做好只能留用","没有买家，只能留用")
            .replace("买家现银不足，出售会停工","买家缺钱，出售会停工");
        boolean splitLot=kind!=BAKER&&demand==1&&t.accepted()==2;
        String plan=splitLot?"每天收 1 份，分两天卖完":PURPOSE[kind];
        int a=y+21;
        if(h>=155){
            plaque(g,x,a,w,kind,NAME[kind]+"，现银 "+c.gold+" 银",fees);a+=45;
        }else{put(g,fees,x,a,w,DIM);a+=14;}
        put(g,recipe(kind),x,a,w,INK);
        page.info(x,a,w,12,recipe(kind),"每日零时从当地市场购买，银钱不足时停工");
        if(t.cause().isEmpty()){
            put(g,(splitLot?"成本 "+t.cost()+" 银，分两天收 "+t.gross()+" 银":out),x,a+14,w,INK);
            page.info(x,a+14,w,12,out,plan,"留货不作销售，铺价另计");
        }else put(g,t.cause(),x,a+14,w,RED);
        put(g,t.cause().isEmpty()?(page.measure(estimate)<=w?estimate:shortView):PURPOSE[kind],x,a+28,w,
            !t.cause().isEmpty()?INK:t.gross()>t.cost()?GREEN:RED);
        if(h>=168&&t.cause().isEmpty())put(g,PURPOSE[kind],x,a+43,w,INK);
        if(h>=185)put(g,kind==BAKER?"每天一批，缺料或封市时停工":
            (kind==ARMOURER?"守军":"船坞")+"每日收 "+demand+" 份，每份 "+e.bid(c,c.here,kind)+" 银",x,a+57,w,DIM);
        if(h>=204)put(g,"每处一坊，最多三坊。撤铺不退铺价",x,a+71,w,DIM);
        if(h>=226)put(g,kind==BAKER?"市价无利时，自动售货的炉灶不开工":kind==ARMOURER?
            "每份抵 24 银，最多抵一半契约价":"本港可用，先修旗舰再修护卫艇",x,a+85,w,DIM);
        if(h>=264&&c.here>=0)supplies(g,c.sites.get(c.here),kind,x,y+h-80,w);
        boolean shortPay=q.enabled()&&c.gold-q.cost()<c.wages();
        boolean lacks=t.cause().isEmpty()&&t.cost()>capital(kind)&&(kind!=BAKER||t.gross()>t.cost());
        put(g,!q.enabled()?q.block():shortPay?reserve(c,q):lacks?"本钱差 "+(t.cost()-capital(kind))+" 银，留货前需注资":
            kind==BAKER?"默认出售，账房可改为留货":"默认留货，账房可改为出售",
            x,y+h-32,w,q.enabled()&&!shortPay&&!lacks?GREEN:RED);
        order(g,x,y+h-16,w,q,"开"+NAME[kind]+"，付 "+q.cost()+" 银",fees,()->{selected=-1;tab=1;});
    }
    private void change(Enterprise e,int delta){
        confirm=false;
        if(e.count()>0)do{selected=floorMod(selected+delta,LIMIT);}while(e.shop(selected)==null);
    }
    private void manage(GuiGraphics g,Campaign c,int x,int y,int w,int h){
        Enterprise e=c.enterprise;
        if(e.count()==0){
            center(g,"尚未开办工坊",x,y+12,w,DIM);
            put(g,e.receipt(),x,y+31,w,INK);
            press(g,x,y+h-16,w,"查看工坊","选择本地工坊",()->tab=0);return;
        }
        if(e.shop(selected)==null){selected=e.find(c.here);if(selected<0)change(e,1);}
        Shop s=e.shop(selected);
        int k=s.kind(),a=y+21,b=y+h-16,half=(w-3)/2,r=x+w-half;
        String title=c.sites.get(s.site()).name+NAME[k];
        press(g,x,y,22,"‹","上一处工坊",()->change(e,-1));
        center(g,title,x+24,y+3,w-(confirm?48:106),INK);
        press(g,x+w-22,y,22,"›","下一处工坊",()->change(e,1));
        if(!confirm)press(g,x+w-82,y,57,details?"管工坊":"查细账","查看今日账款与明早行情",()->details=!details);
        if(confirm){
            var close=e.offer(c,CLOSE+selected);
            center(g,"撤铺收回 "+close.gross()+" 银",x,a+4,w,RED);
            center(g,"铺价不退，库存 "+s.stock()+" 件清空",x,a+19,w,INK);
            if(close.gross()<s.funds())center(g,"封市时无法收回账款",x,a+34,w,RED);
            press(g,x,b,half,"保留","取消撤铺",()->confirm=false);
            order(g,r,b,half,close,"确认撤铺","此项不可撤销",()->{selected=-1;confirm=false;});
            return;
        }
        String money="本钱 "+s.funds()+" 银，存"+PRODUCT[k]+" "+s.stock()+" 份";
        var state=e.state(c,s);var terms=state.quote();
        String reported=s.today(),outlook=state.outlook();
        String buyers=k==BAKER?"账上留 "+capital(k)+" 银，歇业可取清":
            (k==ARMOURER?"守军":"船坞")+"每日收 "+e.demand(c,s.site(),k)+" 份，每份 "+e.bid(c,s.site(),k)+" 银";
        String idle=s.idle()>=3?"已连续停工 "+s.idle()+" 天":"共开工 "+s.runs()+" 批";
        String note=s.last()==null?"今日没有记录":s.last().running()?"今日开工，支 "+s.paid()+" 银，收 "+s.sold()+" 银":
            s.last()==Workshop.SATED?"今售旧货 "+s.moved()+" 份，收 "+s.sold()+" 银":reported.replace("今日停工，成本 ","停工，成本 ");
        String settled="扣除铺价 "+key(k)+" 银，累计"+outcome(s.margin());
        String turnover=s.last()==null?"未开工":s.sold()>s.paid()?"今日净收 "+(s.sold()-s.paid())+" 银":
            s.sold()<s.paid()?"今日净支 "+(s.paid()-s.sold())+" 银":"今日收支相抵";
        int tone=state.reason().running()?GREEN:RED;
        if(details){
            int stride=max(11,min(17,(b-a-2)/7));
            put(g,s.last()==null?reported:s.last().running()?"今日开工，支出 "+s.paid()+" 银":s.last()==Workshop.SATED?"今日只卖旧货，没有开工":note,x,a,w,INK);
            page.info(x,a,w,11,reported);
            put(g,s.last()==null?"有新账时会记在这里":"今日卖出 "+s.moved()+" 份，收入 "+s.sold()+" 银",x,a+stride,w,DIM);
            put(g,page.measure(outlook)<=w?outlook:outlook.replace("照眼下行情，",""),x,a+2*stride,w,tone);
            put(g,terms.estimate(k,e.demand(c,s.site(),k)).replace("按现价",""),x,a+3*stride,w,INK);
            put(g,money,x,a+4*stride,w,DIM);
            put(g,settled,x,a+5*stride,w,INK);
            put(g,idle+"，"+turnover,x,a+6*stride,w,DIM);
            if(h>=185)put(g,"累计收支已扣铺价、工钱、原料，留货不折价。",x,a+7*stride,w,INK);
            if(h>=211)put(g,recipe(k),x,a+8*stride,w,DIM);
            if(h>=227)put(g,PURPOSE[k],x,a+9*stride,w,DIM);
            if(h>=274)supplies(g,c.sites.get(s.site()),k,x,b-43,w);
            press(g,x,b,w,"返回工坊","回到账房",()->details=false);
            return;
        }
        if(h>=153){
            plaque(g,x,a,w,k,money,outlook);a+=45;
        }else{
            put(g,outlook.replace("照眼下行情，",""),x,a,w,tone);
            put(g,money,x,a+12,w,INK);a+=24;
        }
        put(g,page.measure(reported)<=w?reported:note,x,a,w,s.last()!=null&&s.last().running()?GREEN:DIM);
        page.info(x,a,w,12,reported,turnover,settled,"留货不折价，注资和取回本金不计收支");
        if(h>=165)put(g,settled,x,a+14,w,INK);
        if(h>=181)put(g,idle+"，"+turnover,x,a+29,w,INK);
        if(h>=197)put(g,recipe(k),x,a+44,w,DIM);
        if(h>=214)put(g,buyers,x,a+59,w,DIM);
        if(h>=231)put(g,PURPOSE[k],x,a+74,w,INK);
        if(h>=259)supplies(g,c.sites.get(s.site()),k,x,y+h-99,w);
        int top=b-38;
        if(k==BAKER){
            order(g,x,top,half,e.offer(c,KEEP+selected),s.hold()?"改为出售":"改为留货","每日只选其一，售货模式无利时停炉");
            var take=e.offer(c,TAKE+selected);
            order(g,r,top,half,take,"装粮 "+take.amount()+" 份","在本地把库存面包转入行囊");
        }else if(k==RIGGER){
            var fix=e.offer(c,REPAIR+selected);
            order(g,x,top,w,fix,"用一份船材，修补 "+fix.amount()+" 点船体","旗舰优先，余量用于护卫艇");
        }else for(int role=0;role<4;role++){
            var q=e.offer(c,issue(selected,role));
            String label=c.company.owns(role)?"已签"+Campaign.UNITS[role]:Campaign.UNITS[role]+q.cost()+"银";
            String help=Company.ISSUE[role]+"可抵 "+q.fee()+" 银，还需 "+q.cost()+" 银和 "+Company.TRAIN[role]+" 点部队经验";
            order(g,x+role*(w+3)/4,top,(w-9)/4,q,label,help);
        }
        order(g,x,b-19,half,e.offer(c,DEPOSIT+selected),"注资 "+FLOAT+" 银","从钱袋转入工坊本钱");
        var take=e.offer(c,DRAW+selected);
        order(g,r,b-19,half,take,"收回 "+take.gross()+" 银","经营时留原始本钱，歇业时可取清");
        int end=k==BAKER?half:(w-6)/3;
        order(g,x,b,end,e.offer(c,REST+selected),s.resting()?"复业":"歇业","歇业时暂停采购和售货");
        if(k!=BAKER)order(g,x+end+3,b,end,e.offer(c,KEEP+selected),s.hold()?"改出售":"改留货",buyers+"，无利时停工");
        press(g,x+w-end,b,end,"撤铺","核对要收回的账款",()->confirm=true);
    }
    private void hire(GuiGraphics g,Campaign c,int x,int y,int w,int h){
        Enterprise e=c.enterprise;
        if(priced!=c){
            var all=e.routes(c);
            routes=filter<0?all:all.stream().filter(q->q.item()==filter).toList();
            priced=c;
        }
        int rows=max(1,(h-(h>=155?93:77))/17),chunks=max(1,(routes.size()+rows-1)/rows);
        row=floorMod(row,chunks);
        int first=row*rows,end=min(routes.size(),first+rows);
        int mid=(w-55)/2;
        press(g,x,y,mid,filter<0?"全部货种":Campaign.GOODS[filter],"逐项查看货种",()->{
            filter=filter>=Campaign.GOODS.length-1?-1:filter+1;priced=null;choice=row=0;
        });
        press(g,x+mid+3,y,21,"‹","上一页",()->{row=floorMod(row-1,chunks);choice=row*rows;});
        center(g,(row+1)+" / "+chunks,x+mid+25,y+3,w-mid-49,INK);
        press(g,x+w-21,y,21,"›","下一页",()->{row=(row+1)%chunks;choice=row*rows;});
        if(routes.isEmpty()){
            center(g,c.here<0?"请到聚落市场雇车":"暂无可运货物",x,y+29,w,RED);
            if(e.returns()>0)center(g,"已返 "+e.returns()+" 车，累计"+outcome(e.margins()),x,y+47,w,INK);
            return;
        }
        if(choice<first||choice>=end)choice=first;
        for(int i=first;i<end;i++){
            Offer q=routes.get(i);
            int a=y+20+(i-first)*17,n=i;
            String title=c.sites.get(q.market()).name+"    "+Campaign.GOODS[q.item()]+" "+q.amount()+" 份";
            boolean hover=page.link(x,a,w,16,()->choice=n);
            g.fill(x,a,x+w,a+16,i==choice?GREEN:hover?0x3991612c:0x15884c11);
            int coin=i==choice?GOLD:q.profit()>0?GREEN:RED;
            String money="预计"+outcome(q.profit());
            int amount=page.measure(money);
            put(g,title,x+4,a+3,w-amount-10,i==choice?CREAM:INK);
            page.text(g,money,x+w-amount-4,a+3,coin);
            if(hover)page.tip(title,"需付 "+q.cost()+" 银，含往返车费 "+q.fee()+" 银",
                "预计收 "+q.gross()+" 银，抵达时按实价成交","途中可能遇劫");
        }
        var q=routes.get(choice);
        int b=y+h-16;
        boolean shortPay=q.enabled()&&c.gold-q.cost()<c.wages();
        if(h>=155){
            if(q.enabled())put(g,reserve(c,q),x,b-52,w,shortPay?RED:DIM);
            else put(g,"已返 "+e.returns()+" 车，累计"+outcome(e.margins()),x,b-52,w,DIM);
        }
        if(h<155&&shortPay)put(g,reserve(c,q),x,b-36,w,RED);
        else split(g,x,b-36,w,"总支出 "+q.cost()+" 银","含车费 "+q.fee()+" 银",INK);
        String line=q.enabled()?"估收 "+q.gross()+" 银，预计"+outcome(q.profit()):q.block();
        put(g,line,x,b-20,w,q.enabled()&&q.profit()>0?GREEN:RED);
        press(g,x,b,43,"配货","自选 1–16 份，按当前行情逐件计价",()->lots.open(c,false,q.market(),q.item(),q.amount()));
        order(g,x+46,b,w-46,q,"雇车去"+c.sites.get(q.market()).name+"，付 "+q.cost()+" 银",
            "不抽调士兵，按到货时的价格成交，余货运回");
    }
    /** The driver starts with the outgoing goods, never a second purse. */
    private void returnOrder(GuiGraphics g,Campaign c,int x,int y,int w,int h){
        var e=c.enterprise;var f=e.freight();
        int b=y+h-16,half=(w-3)/2;
        var q=e.offer(c,RETURN+backItem);
        press(g,x,y,25,"‹","上项",()->backItem=floorMod(backItem-1,Campaign.GOODS.length));
        press(g,x+w-25,y,25,"›","下项",()->backItem=(backItem+1)%Campaign.GOODS.length);
        center(g,"返程代买"+Campaign.GOODS[backItem],x+26,y+3,w-52,INK);
        var far=c.sites.get(f.market());var home=c.sites.get(f.home());
        split(g,x,y+21,w,far.name+"买价 "+far.buy(backItem)+" 银",home.name+"收价 "+home.sell(backItem)+" 银",INK);
        String cap="最多买 "+q.amount()+" 份，每份至多 "+q.fee()+" 银";
        put(g,q.amount()>0?cap:q.block(),x,y+36,w,q.amount()>0?GREEN:RED);
        String rule="先售清去货，只用车上货款";
        put(g,rule,x,y+51,w,DIM);
        if(h>=127){
            int gain=e.estimateBack(c,q);
            put(g,q.amount()>0?"按现价估返程盈亏 "+sign(gain)+" 银":"缺货、超价或封市便不买",x,y+66,w,gain<0?RED:DIM);
        }
        if(h>=149)put(g,"回到起运地自行取货或就地售出",x,y+82,w,DIM);
        if(h>=169)put(g,"单价上涨时少买或停购，余款随车返还",x,y+98,w,DIM);
        var existing=f.order();
        if(existing!=null){
            String prev="已托购 "+Campaign.GOODS[existing.item()]+" ×"+existing.limit();
            put(g,prev,x,b-17,half,DIM);
            order(g,x+half+3,b-19,half,e.offer(c,CANCEL_RETURN),"取消托购","只收货款，原车照常行驶",()->backItem=-1);
        }
        press(g,x,b,half,"返回","保留现在的货单",()->backItem=-1);
        order(g,x+half+3,b,half,q,existing==null?"交代托购":"改换货单",rule+"。剩货优先运回",()->backItem=-1);
    }
    private void trace(GuiGraphics g,Campaign c,int x,int y,int w,int h,Runnable map){
        Enterprise e=c.enterprise;var f=e.freight();
        int b=y+h-16,half=(w-3)/2,r=x+w-half,a=y;
        if(!f.waiting(c))backItem=-1;
        if(backItem>=0){returnOrder(g,c,x,y,w,h);return;}
        if(confirm&&!f.moving()&&f.cargo()>0){
            center(g,"放弃 "+Campaign.GOODS[f.item()]+" ×"+f.cargo()+"？",x,y+17,w,RED);
            center(g,"不收回货物，已售的银钱照付",x,y+34,w,INK);
            press(g,x,b,half,"保留","取消放弃",()->confirm=false);
            order(g,r,b,half,e.offer(c,ABANDON),"确认放弃","清空余货，不返银钱",()->confirm=false);
            return;
        }
        if(h>=160){
            g.fillGradient(x,y,x+w,y+40,DARK,0xff533924);
            Heraldries.party(g,x+20,y+20,0,0,36);
            put(g,c.sites.get(f.home()).name+" → "+c.sites.get(f.market()).name,x+41,y+7,w-45,GOLD);
            put(g,f.status(c)+"，已用 "+f.hours()+" 小时",x+41,y+22,w-45,CREAM);
            a+=45;
        }else{put(g,f.status(c)+"，已用 "+f.hours()+" 小时",x,a,w,GREEN);a+=14;}
        String goods=f.loadedBack()?"卖出 "+f.sold()+" 份"+Campaign.GOODS[f.original()]+"，回购 "+f.cargo()+" 份"+Campaign.GOODS[f.item()]:
            Campaign.GOODS[f.item()]+"发出 "+f.sent()+" 份，售出 "+f.sold()+" 份，余 "+f.cargo()+" 份";
        put(g,goods,x,a,w,INK);
        int paid=f.cost()+(f.loadedBack()?f.order().paid():0);
        split(g,x,a+14,w,f.moving()?"已付 "+paid+" 银":"本车"+outcome(f.net()),"待收 "+f.balance()+" 银",INK);
        page.info(x,a+14,w,12,"车费与进货共支出 "+paid+" 银","可领回的货款 "+f.balance()+" 银",
            f.moving()?"回程结束后核算盈亏":"已成交部分扣除全程支出后"+outcome(f.net()),"剩货售出后另计");
        put(g,e.accompanying(c)&&!f.threatened()?"正在随车押运，改道即结束":risk(f),x,a+28,w,f.lost()+f.plunder()==0?DIM:RED);
        page.info(x,a+28,w,12,f.moving()?"车队旁 2.4 格内，人数不少于匪徒可护货":"已扣往返车费及货本，余货卖出后再计入");
        if(h>=164)put(g,f.moving()?"距本程终点还要走 "+f.steps()+" 格":"在各地市场均可收款",x,a+45,w,GREEN);
        if(h>=185)put(g,"往返车费 "+f.fee()+" 银，不抽调士兵",x,a+61,w,DIM);
        if(h>=204)put(g,"余货在起运地装车，封市时停售",x,a+77,w,DIM);
        if(h>=225)put(g,"已返 "+e.returns()+" 车，累计"+outcome(e.margins()),x,a+93,w,INK);
        if(h>=245)put(g,e.receipt(),x,a+109,w,DIM);
        if(h>=258)itinerary(g,c,f,x,y+h-88,w);
        if(f.moving()){
            var ticket=f.order();
            String plan=ticket==null?"返程托购":f.back()?f.loadedBack()?"回购支 "+ticket.paid()+" 银":"未购回程货":
                "托购 "+Campaign.GOODS[ticket.item()]+" ×"+ticket.limit()+" 份，每份至多 "+ticket.ceiling()+" 银";
            if(f.waiting(c)){
                press(g,x,b-19,w,plan,"出发前可约定返程货物，售清去货后用车上的银子购买",()->{
                    backItem=ticket==null?(f.item()+1)%Campaign.GOODS.length:ticket.item();
                });
            }else if(h>=130||ticket!=null)put(g,ticket==null?"行军或等待时，车队继续赶路":plan,x,b-18,w,GREEN);
            order(g,x,b,half,e.offer(c,ESCORT),f.back()?"随车返程":"随车押运","同速走完本程，遇袭可亲战，改道即结束",()->{leave();map.run();});
            press(g,r,b,half,"定位车队","在地图查看车队位置",()->{leave();page.locateCarrier();});
            return;
        }
        var unload=e.offer(c,UNPACK);var resale=e.offer(c,RESALE);
        order(g,x,b-19,half,unload,"取余货 ×"+unload.amount(),"在起运地把余货装入行囊");
        order(g,r,b-19,half,resale,"售余货 "+resale.gross()+"银","按起运地实时收购价结算");
        order(g,x,b,f.cargo()==0?w:half,e.offer(c,COLLECT),"收货款 "+f.balance()+" 银","计入钱袋，余货另行处理");
        if(f.cargo()>0)press(g,r,b,half,"放弃余货","长期封市时可弃货释放车队",()->confirm=true);
    }
}

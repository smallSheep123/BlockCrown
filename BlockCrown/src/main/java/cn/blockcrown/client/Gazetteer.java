package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.*;
import net.minecraft.client.gui.GuiGraphics;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;

/** Keep a stable regional index. A captured village changes colours, not its address. */
final class Gazetteer {
    private static final int INK=0xff39291b,BROWN=0xff744f32,GREEN=0xff2e5139,RED=0xff852f24,
        BRASS=0xffaa8149,GOLD=0xfff2ce83,CREAM=0xfff6eacf;
    private static final String[] LANDS={"赤岭","河誓","银杉","暮砧","霜隘","碧湾","琥砂","枫原"};
    private static final String[] LOCAL={
        "赤脊山下的人靠打铁过日子。青禾村的庄稼一收，磨坊湾的水车就得通宵转。",
        "河港里桅杆挤得密密麻麻，船主都按潮汐排日子。过关的货，一律重新过秤。",
        "南坡林子里养鹿，北坡石缝里还有雪。山民常拿一张好皮子，换一冬天的盐。",
        "铸钟的手艺父子相传。一打起仗来，新铸的头一口钟往往先给熔了做矛头。",
        "山口风大，火盆一灭，驿路就断了。冰湖开裂的时候，隔着老远都听得见。",
        "码头上的水手涨潮时从不签字，船行却偏爱挑这时候拿契约来盖印。",
        "路桩上刻着下一口井在哪边。关外的牧人看影子找水，也看影子算时辰。",
        "春天放马，秋天酿蜜。各部每年在红栎树下交出旧旗，再选一个新的带路人。"
    };
    private final CampaignScreen book;
    private int side,selected;
    private GuiGraphics g;
    private Campaign c;
    private TradeGuide.Quote quote;
    private TradeGuide.Supply bread;
    private boolean provisions;
    private Campaign quoted;
    private int quotedAt=-1;
    Gazetteer(CampaignScreen book){this.book=book;}
    void open(Campaign c){
        provisions=false;quoted=null;
        focus(c.here>=0?c.here:nearest(c));
    }
    void provisions(int id){
        provisions=true;
        if(id>=0)focus(id);
    }
    private void focus(int id){
        selected=id;side=Realm.PLACES[selected].side();
    }
    void turn(int delta){choose(Math.floorMod(side+delta,CROWN));}
    private void choose(int n){side=n;selected=SEATS[n*2];}
    private void row(String s,int a,int b,int w,int ink){book.text(g,book.fit(s,w),a,b,ink);}
    private static String marketPrice(Site s,int item,boolean buying){
        if(buying)return s.stock[item]<=0?"售罄":s.buy(item)+"银";
        return s.space(item)==0?"仓满":s.cash<s.sell(item)?"缺银":s.sell(item)+"银";
    }
    private void quoteRow(String left,String right,int a,int b,int w,int ink){
        int offset=w-book.measure(right);
        row(left,a,b,offset-4,ink);
        row(right,a+offset,b,w-offset,ink);
    }
    private void act(int a,int b,int width,int height,String s,boolean on,String hint,Runnable visit){
        book.button(g,a,b,width,height,s,on,hint,visit);
    }
    void draw(GuiGraphics gui,Campaign state,int x,int y,int w,int h){
        g=gui;c=state;
        boolean small=h<205||w<385;
        g.fill(x+2,y+2,x+w+3,y+h+3,0x6724170d);
        g.fill(x,y,x+w,y+h,BRASS);
        Heraldries.vellum(g,x+1,y+1,w-2,h-2);
        Heraldries.wood(g,x+1,y+1,w-2,22);
        // Regional tabs retain their origins. The current seat and its holdings can change hands.
        int stateSide=c.compact.decrees.effective(side);
        Heraldries.shield(g,x+14,y+11,stateSide,18);
        String title=(provisions?"军粮补给    ":"八方风土    ")+c.country(stateSide),lands="现辖 "+c.domain.lands(c,stateSide)+" 处领地";
        int status=Math.min(w/3,book.measure(lands)+8);
        row(title,x+27,y+6,w-status-58,GOLD);
        row(lands,x+w-status-26,y+6,status,CREAM);
        book.info(x+25,y+3,w-50,17,title,LOCAL[side]);
        act(x+w-22,y+4,16,15,"×",false,"收起",()->book.showPage(0));
        int slot=(w-12)/CROWN;
        for(int i=0;i<CROWN;i++){
            int n=i;
            act(x+6+i*slot,y+25,slot-1,16,LANDS[i],side==i,FACTIONS[i]+"的"+TROOP[i],()->choose(n));
        }
        int left=x+8,top=y+45,bottom=y+h-7;
        if(!small){
            row(LOCAL[side],left,top+1,w-16,BROWN);
            book.info(left,top,w-16,12,LOCAL[side]);
            top+=16;
        }
        int list=small?81:Math.min(146,w/4+10);
        int step=(bottom-top)/6,n=0;
        for(int pass=0;pass<2;pass++)for(int i=0;i<Realm.PLACES.length;i++){
            Realm.Place place=Realm.PLACES[i];
            if(place.side()!=side||place.town()!=(pass==0))continue;
            Site site=c.sites.get(i);int id=i,b=top+n*step;
            boolean hover=book.link(left,b,list-2,step-1,()->selected=id);
            if(hover||selected==id)g.fill(left,b,left+list-2,b+step-1,selected==id?0xff493326:0x3374532a);
            else g.fill(left,b+step-1,left+list-3,b+step,0x3d593a2a);
            int icon=Math.min(25,step+1);
            Heraldries.fort(g,left+icon/2+2,b+step/2,site.town,site.faction,icon);
            row(site.name,left+icon+6,b+(step-10)/2,list-icon-6,selected==id?CREAM:Heraldries.color(site.faction));
            if(!small&&list>105)Heraldries.shield(g,left+list-14,b+step/2,site.faction,16);
            if(hover)book.tip(site.name+"（"+c.country(site.faction)+"）","领主 "+owner(site),"驻军 "+site.guards()+" 人");
            n++;
        }
        int a=left+list+9,bb=x+w-a-9;
        g.fill(a-5,top,a-4,bottom,0x55805c30);
        Site s=c.sites.get(selected);
        int base=top;
        int stepY=Math.max(11,Math.min(19,(bottom-top-18)/8));
        String intro=s.name+"（"+c.country(s.faction)+"）  "+(s.town?Realm.landmark(selected):"村落");
        Heraldries.shield(g,a+7,base+Math.min(6,stepY/2),s.faction,Math.min(15,stepY));
        row(intro,a+19,base+1,bb-19,Heraldries.color(s.faction));
        int danger=c.domain.besieger(c,selected);
        String facts="领主 "+owner(s)+"    驻军 "+s.guards()+" 人"+(danger>=0?"   遭围攻":"   可募 "+s.recruits+" 人");
        row(facts,a,base+stepY+1,bb,danger>=0?RED:INK);
        book.info(a,base,bb,stepY*2,intro,facts,"繁荣度 "+s.prosperity+" 点，可募 "+s.recruits+" 人","市场余款 "+s.cash+" 银","与你相距 "+Math.round(Math.hypot(c.x-s.x,c.y-s.y))+" 格");
        base+=stepY*2;
        // Both halves have their own headings. Centre each price in its cell so
        // 1- and 3-digit prices line up for both pixel and proportional type.
        int half=bb/2,columns=half>=118?4:3,priceWidth=half/columns;
        String closed=TradeGuide.block(c,selected);
        g.fill(a,base,a+bb,base+stepY,0x28532c0e);
        g.fill(a+half-1,base,a+half,base+stepY*4,0x4d805c30);
        int hovered=-1;
        for(int col=0;col<2;col++)for(int j=-1;j<3;j++){
            int i=col*3+j,start=a+col*half,r=base+stepY*(1+j);
            int color=j<0?BROWN:s.production[i]>0?GREEN:INK;
            if(provisions&&i==0&&j>=0)g.fill(start,r,start+half-1,r+stepY,0x45886227);
            if(j>=0&&book.over(start,r,half,stepY)){
                hovered=i;
                g.fill(start,r,start+half-1,r+stepY,0x2d886126);
            }
            for(int k=0;k<columns;k++){
                String value=switch(k){
                    case 0 -> j<0?"货物":GOODS[i];
                    case 1 -> j<0?"买价":closed.isEmpty()?marketPrice(s,i,true):"—";
                    case 2 -> j<0?"卖价":closed.isEmpty()?marketPrice(s,i,false):"—";
                    default -> j<0?"库存":Integer.toString(s.stock[i]);
                };
                book.middle(g,book.fit(value,priceWidth-2),start+k*priceWidth+priceWidth/2,r+(stepY-10)/2,color);
            }
        }
        if(quoted!=c||quotedAt!=selected){
            quote=provisions?null:TradeGuide.best(c,selected);
            bread=provisions?TradeGuide.supplyAt(c,selected):null;
            quoted=c;quotedAt=selected;
        }
        int ry=base+stepY*4;
        String deal=quote==null?(closed.isEmpty()?"暂时没有合算的现货":closed):quote.describe(c);
        String info=quote==null?"价格会随商队往来改变":"买入共付 "+quote.cost()+" 银，按现价估收 "+quote.receipts()+" 银。未计军饷、口粮和路上变价";
        if(provisions){
            deal=bread!=null?"买 "+bread.quantity()+" 份面包共需 "+bread.cost()+" 银":
                !TradeGuide.open(c,selected)?"此地暂不可通商":s.stock[0]==0?"面包售罄":c.capacity()<=c.load()?"行囊已满":"银币不足";
            info="现有 "+c.cargo[0]+" 份，每天吃掉 "+c.dailyFood()+" 份。报价随库存变化";
        }
        boolean second=ry+stepY+11<=bottom-16;
        if(hovered>=0){
            String price=closed.isEmpty()?"买 "+marketPrice(s,hovered,true)+"，卖 "+marketPrice(s,hovered,false):closed;
            quoteRow(GOODS[hovered]+"余 "+s.stock[hovered]+" 份",price,a,ry+1,bb,INK);
            if(second)row(closed.isEmpty()?"每份成交后，按新库存重算单价":"市场关闭，库存暂不可交易",a,ry+stepY+1,bb,BROWN);
        }else if(quote!=null){
            String route=c.sites.get(quote.start()).name+" → "+c.sites.get(quote.end()).name;
            quoteRow(route,GOODS[quote.good()]+" "+quote.quantity()+" 份",a,ry+1,bb,GREEN);
            if(second)quoteRow("买 "+quote.cost()+" 银，估收 "+quote.receipts()+" 银","货价差 +"+quote.profit()+" 银",a,ry+stepY+1,bb,BROWN);
            book.info(a,ry,bb,bottom-18-ry,deal,info,"进入市场再买货，行军不会自动下单");
        }else{
            row(deal,a,ry+1,bb,bread==null?BROWN:GREEN);
            if(second)row(info,a,ry+stepY+1,bb,BROWN);
            book.info(a,ry,bb,bottom-18-ry,deal,info);
        }
        boolean buyHere=quote!=null&&quote.start()==c.here&&c.here!=selected;
        int b=bottom-16,cell=bb/(buyHere?4:3),id=selected;
        act(a,b,cell-2,16,"定位",false,"在舆图上标记"+s.name,()->book.locate(id));
        act(a+cell,b,cell-2,16,"察看",false,"实地察看，不移动队伍",()->{
            if(c.here==id)Net.send("enter",0,0);
            else Net.send("foot",Terrain.blockX(s.x),Terrain.blockZ(s.y));
        });
        var offer=quote;
        if(buyHere)act(a+cell*2,b,cell-2,16,"本地买货",true,"在"+c.sites.get(c.here).name+"市场核价，尚不付款",()->book.marketOffer(offer));
        int last=buyHere?3:2;
        act(a+cell*last,b,bb-cell*last,16,c.here==selected?"进市场":"只行军",!buyHere,c.here==selected?"查看当地报价，点击买入才付款":"不买货，带队前往"+s.name,()->{
            if(c.here==id)book.marketOffer(offer);else book.go(id);
        });
    }
    private static int nearest(Campaign c){
        int next=0;double best=Double.MAX_VALUE;
        for(int i=0;i<c.sites.size();i++){
            Site s=c.sites.get(i);double v=Math.hypot(c.x-s.x,c.y-s.y);
            if(v<best){next=i;best=v;}
        }
        return next;
    }
}

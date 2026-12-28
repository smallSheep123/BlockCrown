package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Enterprise;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalVoyage;
import cn.blockcrown.sim.TradeReceipt;
import net.minecraft.client.gui.GuiGraphics;

import static java.lang.Math.*;

/** A count selector and two read-only receipts, shared by the two market panels. */
final class CargoBook {
    private static final int INK=0xff392718,DIM=0xff715139,TEAL=0xff275448,RED=0xff893628;
    private static final int CREAM=0xfffae9c5,GOLD=0xffdfbe7a;
    private final CampaignScreen page;
    private int origin=-1,dest,item,amount;
    private boolean water;

    CargoBook(CampaignScreen page){this.page=page;}
    void reset(){origin=-1;}
    void open(Campaign c,boolean sea,int target,int good,int qty){
        origin=c.here;dest=target;item=good;water=sea;
        amount=max(1,min(qty,sea?c.naval.capacity():Enterprise.LOAD));
    }
    private static String sign(long n){return (n>0?"+":"")+n;}
    private void line(GuiGraphics g,int x,int y,int w,String s,int ink,String... hints){
        page.text(g,page.fit(s,w),x,y,ink);
        page.info(x,y,w,12,hints.length==0?new String[]{s}:hints);
    }
    private void row(GuiGraphics g,int x,int y,int w,String a,String b,int ink,String... notes){
        int width=min(w/2+10,page.measure(b));
        String left=page.fit(a,w-width-7),right=page.fit(b,w-page.measure(left)-6);
        page.text(g,left,x,y,ink);
        page.text(g,right,x+w-page.measure(right),y,ink);
        if(page.over(x,y,w,12)){
            String[] full=new String[notes.length+2];
            full[0]=a;full[1]=b;System.arraycopy(notes,0,full,2,notes.length);
            page.tip(full);
        }
    }
    private void heading(GuiGraphics g,int x,int y,int w,String s){
        g.fillGradient(x,y,x+w,y+15,0xff233932,0xff34514a);
        g.fill(x,y+14,x+w,y+15,GOLD);
        page.middle(g,page.fit(s,w-4),x+w/2,y+2,CREAM);
        page.info(x,y,w,15,s);
    }
    private void key(GuiGraphics g,int x,int y,int w,String s,String hint,Runnable act){
        page.button(g,x,y,w,16,s,false,hint,act);
    }
    private void unavailable(GuiGraphics g,int x,int y,int w,String s,String hint){
        g.fill(x,y,x+w,y+16,0x28674022);
        page.middle(g,page.fit(s,w-5),x+w/2,y+3,DIM);
        page.info(x,y,w,16,hint);
    }
    /** Never change a chosen destination or silently shrink a signed load if a
     * new market snapshot arrives. The current offer can instead be blocked. */
    boolean packing(GuiGraphics g,Campaign c,int x,int y,int w,int h,Runnable after){
        if(origin<0)return false;
        if(origin!=c.here||water&&(c.naval.hold()>0||c.naval.moored()!=origin||c.naval.sailing())
            ||!water&&c.enterprise.freight()!=null){reset();return false;}
        int cap=water?c.naval.capacity():Enterprise.LOAD;
        String goods=Campaign.GOODS[item];
        String title=goods+"从"+c.sites.get(origin).name+"运至"+c.sites.get(dest).name;
        heading(g,x,y,w,title);
        int r=y+17;
        key(g,x,r,36,"一份","只装一份",()->amount=1);
        key(g,x+38,r,24,"−1","少装一份",()->amount=max(1,amount-1));
        key(g,x+w-62,r,24,"+1","多装一份",()->amount=min(cap,amount+1));
        key(g,x+w-36,r,36,"装满","查看满载 "+cap+" 份的报价",()->amount=cap);
        page.middle(g,amount+"/"+cap+" 份",x+w/2,r+3,INK);
        page.info(x+62,r,w-124,16,"本次装 "+amount+" 份，最多 "+cap+" 份");
        int cost,income,accepted,fee,code,stamp,advised=0,spread=0;
        String why;
        if(water){
            var q=c.naval.offer(c,Naval.consignment(dest,item,amount));
            code=q.code();stamp=q.stamp();cost=q.cost();income=q.income();accepted=q.accepted();fee=0;why=q.block();
            var pick=c.naval.prospect(c,dest,item);
            if(pick!=null){advised=pick.quantity();spread=pick.income()-pick.cost();}
        }else{
            var q=c.enterprise.offer(c,Enterprise.hire(dest,item,amount));
            code=q.code();stamp=q.stamp();cost=q.cost();income=q.gross();accepted=q.amount();fee=q.fee();why=q.block();
            var pick=c.enterprise.offer(c,Enterprise.hire(dest,item));
            if(pick.enabled()&&pick.profit()>0){advised=pick.amount();spread=pick.profit();}
        }
        int silver=c.gold-cost,delta=income-cost,salary=c.wages();
        boolean poor=silver<salary,available=why.isEmpty();
        String rule=water?"到港按实价出售，余货留舱":"已计入往返车费 "+fee+" 银，余货带回起运地";
        int toll=water?c.naval.calls.maxToll(c):0;
        String risk=water?"若遇拦截，可选择付过路费，最多 "+toll+" 银":"途中可能遇劫，可随车押运";
        String difference=water?"预计货价差 ":"预计差额 ";
        if(available){
            row(g,x,y+36,w,"支出 "+cost+" 银","预计收入 "+income+" 银",INK,rule,"按现价最多可售 "+accepted+" 份");
            String forecast=accepted<amount?"预计余货 "+(amount-accepted)+" 份":water?"到港核价":"含车费 "+fee+" 银";
            row(g,x,y+49,w,difference+sign(delta)+" 银",forecast,delta>0?TEAL:RED,
                water?"只算预计货款减货本，过路费、军饷和修船费另计":"差额为预计收入减本次支出，未计日饷和修理费",risk);
        }else{
            line(g,x,y+36,w,why,RED);
            row(g,x,y+49,w,"存货 "+c.sites.get(origin).stock[item]+" 份","现银 "+c.gold+" 银",DIM);
        }
        if(available)row(g,x,y+62,w,"付款后余 "+silver+" 银",poor?"不够一天军饷":"日饷 "+salary+" 银",poor?RED:DIM,
                "现有 "+c.gold+" 银，每天军饷 "+salary+" 银",risk);
            else line(g,x,y+62,w,risk,DIM);
        if(advised>0&&amount==advised){
            line(g,x,y+78,w,"按两地现价，建议装 "+advised+" 份",TEAL,"这是按当前报价差额最大的数量。到货时重新核价");
        }else if(advised>0){
            int choice=advised;
            key(g,x,y+75,w,"装 "+choice+" 份，"+difference+"+"+spread+" 银","按现价估算收入减支出。只调整数量，不发货",()->amount=choice);
        }else unavailable(g,x,y+75,w,"本项暂无赚头","以本地存货、现银与目的地收购能力估算");
        if(h>=125&&water){
            boolean low=available&&silver<toll;
            row(g,x,y+94,w,"过路费最多 "+toll+" 银",low?"余钱可能不足":"遇拦截时可选",low?RED:DIM,risk,"不计入预计货价差");
        }else if(h>=125)line(g,x,y+94,w,risk,DIM);
        if(h>=141)row(g,x,y+109,w,"本地有货 "+c.sites.get(origin).stock[item]+" 份","对方有 "+c.sites.get(dest).cash+" 银",DIM);
        if(h>=158)line(g,x,y+125,w,"运抵后按实价结清，未售货物"+(water?"留舱":"带回"),DIM);
        int b=y+h-16;
        key(g,x,b,50,"返回","不购买，返回报价",this::reset);
        String label=water?"购入并启航":"雇车发货";
        if(!available)unavailable(g,x+53,b,w-53,label,why);
        else page.button(g,x+53,b,w-53,16,label+"需 "+cost+" 银",true,rule+"。"+risk,()->{
            Net.send(water?"naval":"enterprise",code,stamp);reset();after.run();
        });
        return true;
    }

    private void balance(GuiGraphics g,int x,int y,int w,int revenue,int cost,String units,boolean sea){
        String cash=cost>0?(sea?"仅货价差 ":"收支差 ")+sign(revenue-cost)+" 银":"未记购价";
        String detail=cost>0?"实收 "+revenue+" 银 − 支出 "+cost+" 银":"自备货物未计购价，实收 "+revenue+" 银";
        row(g,x,y,w,cash,units,cost>0&&revenue<cost?RED:TEAL,detail,
            sea?"未售货物不折价，过路费、军饷和修船费另计":"未售货物不折价，未计日饷和修理费");
    }
    void road(GuiGraphics g,Campaign c,TradeReceipt.Road r,int x,int y,int w,int h){
        heading(g,x,y,w,"第 "+r.day()+" 日，"+c.sites.get(r.from()).name+" → "+c.sites.get(r.to()).name);
        int at=y+18;
        row(g,x,at,w,Campaign.GOODS[r.item()]+" "+r.sent()+" 份","支出 "+r.cost()+" 银",INK,
            "货本 "+(r.cost()-r.fee())+" 银，车费 "+r.fee()+" 银",r.estimate()>0?"估收 "+r.estimate()+" 银":"旧货单未记估价");
        row(g,x,at+14,w,r.closed()?"封市未售":"已售 "+r.sold()+" 份","实收 "+r.revenue()+" 银",r.closed()?RED:INK);
        String back=r.bought()>0?"回购"+Campaign.GOODS[r.ordered()]+" "+r.bought()+" 份":
            r.remainder()>0?"原货带回 "+r.remainder()+" 份":"未回购";
        row(g,x,at+28,w,back,r.bought()>0?"支出 "+r.paid()+" 银":"转售 "+r.resale()+" 银",DIM,"起运地转售 "+r.resale()+" 银");
        boolean raided=r.lostCargo()+r.stolen()>0;
        String note=raided?"失货 "+r.lostCargo()+" 份":r.guarded()?"护住车货":"途中无损";
        row(g,x,at+42,w,note,raided?"被劫货款 "+r.stolen()+" 银":"货款无损",raided?RED:DIM,
            "去程失货 "+r.lost()+" 份，回程失货 "+r.missing()+" 份","起运地转售 "+r.resale()+" 银");
        balance(g,x,at+56,w,r.revenue()+r.resale()-r.stolen(),r.cost()+r.paid(),"待取 "+r.stock()+" 份",false);
        if(h>=119)row(g,x,at+72,w,"车费 "+r.fee()+" 银","转售 "+r.resale()+" 银",DIM);
        if(h>=135)row(g,x,at+87,w,"已回 "+c.enterprise.returns()+" 车","总差额 "+c.enterprise.margins()+" 银",DIM);
        if(h>=151)line(g,x,at+102,w,"留货不折价，日饷另计",DIM);
        if(h>=170&&r.estimate()>0)line(g,x,at+119,w,"起运时估收 "+r.estimate()+" 银",DIM);
    }
    void sea(GuiGraphics g,Campaign c,TradeReceipt.Sea s,int x,int y,int w,int h){
        heading(g,x,y,w,"第 "+s.day()+" 日，"+c.sites.get(s.from()).name+" → "+c.sites.get(s.to()).name);
        int at=y+18;
        String price=s.priced()?"支出 "+s.cost()+" 银":"自备货物";
        row(g,x,at,w,Campaign.GOODS[s.item()]+" "+s.sent()+" 份",price,INK);
        row(g,x,at+14,w,"预计售出 "+s.expected()+" 份","预计收入 "+s.estimate()+" 银",DIM,"按出航时的对岸报价估算");
        String state=s.returned()?s.closed()?"封市返航":"中途返航":s.closed()?"到港封市":"已到港";
        row(g,x,at+28,w,state,"失货 "+s.lost()+" 份",s.returned()||s.closed()||s.lost()>0?RED:DIM,"实际停靠 "+c.sites.get(s.port()).name);
        row(g,x,at+42,w,"已售 "+s.sold()+" 份","实收 "+s.revenue()+" 银",INK);
        balance(g,x,at+56,w,s.revenue(),s.cost(),"结单余 "+s.stock()+" 份",true);
        row(g,x,at+70,w,"卸入行囊 "+s.unloaded()+" 份","未售不计收入",DIM);
        if(h>=132)line(g,x,at+85,w,"过路费、军饷和修船费另计",DIM);
        if(h>=151)line(g,x,at+100,w,"本港余货售出后更新货价差",DIM);
        if(h>=166)line(g,x,at+115,w,"混装或转港后，按原单留账",DIM);
    }
    void voyage(GuiGraphics g,Campaign c,NavalVoyage v,int x,int y,int w,int h){
        String route=c.sites.get(v.from()).name+" → "+c.sites.get(v.to()).name;
        heading(g,x,y,w,"第 "+v.trip()+" 航，"+route+(v.port()==v.from()?"（返航）":""));
        int at=y+18;
        row(g,x,at,w,"出发前 "+v.opening()+" 银","抵港后 "+v.closing()+" 银",INK,v.summary());
        String cost=v.trade()?"进货":v.kind()==Naval.PASSAGE?"直航费":"出港支出";
        String revenue=v.kind()==Naval.CONVOY?"护航实收":v.trade()?"自动售货":"抵港收入";
        row(g,x,at+14,w,cost+" "+sign(-v.paid())+" 银",revenue+" "+sign(v.received())+" 银",INK,
            v.kind()==Naval.CONVOY?"护航只记实际到手的酬金":"出发前已购的货物和靠岸后手动售货均不计入本航");
        row(g,x,at+28,w,"过路费 "+sign(-v.toll())+" 银","军饷 "+sign(-v.wages())+" 银",DIM,"只记本航实付的过路费和军饷");
        row(g,x,at+42,w,"缴获 "+sign(v.loot())+" 银","其他收支 "+sign(v.other())+" 银",DIM,
            "其他收支是同期未单列的银币净变化，含领地收入、薪俸等");
        g.fill(x,at+55,x+w,at+56,0x75593218);
        row(g,x,at+59,w,"本航现银变化",sign(v.change())+" 银",v.change()<0?RED:TEAL,v.summary(),"抵港后现银减去出发前现银");
        line(g,x,at+74,w,"含同期其他收支，靠岸后不再更新",DIM);
        if(h>=146)line(g,x,at+90,w,"不计事先备货和靠岸后的买卖",DIM);
        if(h>=161)line(g,x,at+105,w,"未售船货留舱，不折算成现银",DIM);
    }
}

package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Honour;
import cn.blockcrown.sim.Naval;
import cn.blockcrown.sim.NavalTraffic;
import cn.blockcrown.sim.NavalText;
import cn.blockcrown.sim.NavalFleet;
import cn.blockcrown.sim.NavalCrew;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.Roster;
import cn.blockcrown.sim.Terrain;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphics;
import static cn.blockcrown.sim.Naval.*;
import static java.lang.Math.*;

/** Compact harbour folio inside the market. All prices and action tokens are
 * computed by the same rules the authoritative campaign will check. */
final class HarbourBook {
    private static final int INK=0xff34251c,BLUE=0xff1e3a40,TEAL=0xff315b59,GOLD=0xffedc879;
    private static final int COPPER=0xff956233,CREAM=0xffffeccc,DIM=0xff725037,WARN=0xff8a3724;
    private static final int[] PORTS=Naval.ports();
    private static final String[] JOBS={"直航","运货","护航","巡缉"};
    interface Axis {int project(double x,double y);}
    private final CampaignScreen page;
    private final CargoBook lots;
    private boolean receipt,wallet;
    private Campaign priced;
    private Offer bargain;
    private boolean open,yard,dock,cargo,claims,chartering,prizeBoat,muster,signals,roads;
    private Offer disposal,unseal,contractQuote;
    private NavalTraffic.Tender chosenTender;
    private int commodity,quantity=1;
    private long waters;
    private CompletableFuture<Void> prepared;
    private int port=35,job=CONVOY,item=0,anchor=-1,prey=NavalTraffic.TRADERS;
    HarbourBook(CampaignScreen page){this.page=page;lots=new CargoBook(page);}
    private int speaking=-1,lastVoice=-1;
    private String words="";
    private long until;

    /** Draw inside the map's existing field confirmation. The signed
     * mission packet remains the only way to enter, hail or withdraw. */
    void encounter(GuiGraphics g,Campaign c,int x,int y,int w,int h){
        var m=c.mission;
        var n=c.naval;
        var calls=n.calls;
        int ticket=m.serial,type=m.type;
        boolean aid=n.responding(),hail=calls.available(c),asking=hail&&speaking==ticket;
        if(!hail)speaking=-1;
        int left=x+10,room=w-20;
        g.fill(x+1,y+1,x+w-1,y+22,BLUE);
        g.fill(x+1,y+21,x+w-1,y+22,COPPER);
        ship(g,x+15,y+13,1,GOLD,0xff18100d);
        String ship=n.contact()<0?"海寇"+(n.heavyRaider(c)?"重弩船":"快袭桨艇"):
                Naval.raiderName(n.contact())+" "+(n.contact()-NavalTraffic.TRADERS+1)+" 号";
        String conflict=aid?"商船遇袭":m.action==PATROL?"巡缉"+ship:ship+"拦路";
        center(g,(asking?"向"+ship+"喊话":conflict)+"，敌军 "+m.forecast(c)+" 人",x+25,y+7,w-50,CREAM);
        if(asking){
            var speech=page.spokenLines("海寇："+calls.opening(c),room-4);
            for(int i=0;i<speech.size();i++)center(g,speech.get(i),left,y+27+i*12,room,INK);
            var quote=calls.terms(c);
            var standing=quote.standing();
            int price=quote.price(),nerve=standing.total(),need=calls.need(c),label=room*52/100;
            boolean name=c.relations.oar.spared();
            String wins="海战胜利 "+n.victories()+" 场",valour="勇武 "+c.honour.value(c,Honour.VALOUR)+" 点";
            String crews="在役僚舰 "+standing.crews()+" 艘",bow=n.fleet.bow()?"已装绞盘弩":"未装绞盘弩";
            String balance=quote.remaining()<0?"差 "+(-quote.remaining())+" 银":"余 "+quote.remaining()+" 银";
            String passage=quote.onDelivery()>0?"送达酬金 "+quote.onDelivery()+
                    " 银，扣过路费后"+(quote.afterFee()<0?"倒贴 ":"余 ")+abs(quote.afterFee())+" 银":"付费放行，不计海战胜场";
            String cargo=quote.unclaimed()!=null?"放行不追回 "+quote.unclaimed().goods():"";
            for(int i=0;i<3;i++){
                int choice=i+1,row=y+52+19*i;
                if(choice==3&&!name)continue;
                boolean enabled=choice==1?quote.remaining()>=0:choice==2||calls.canName(c);
                String cost=choice==1?(calls.discount(c)?"折后 ":"付 ")+price+" 银，"+balance:
                        choice==2?"底气 "+nerve+" 点，需 "+need+" 点":enabled?"仅能用 1 次":"已用过";
                String hint=switch(choice){
                    case 1->"12 银，另加敌方每人 3 银。老温同行打八折";
                    case 2->calls.challenge(c);
                    default->"放走过瑞夫，只能用一次";
                };
                if(enabled)page.button(g,left,row,label,17,NavalText.option(choice),choice==2&&nerve>=need,hint,
                    ()->Net.send("hail",ticket,choice));
                else{
                    g.fill(left,row,left+label,row+17,0x42634a2c);
                    center(g,NavalText.option(choice),left,row+4,label,DIM);
                }
                center(g,cost,left+label+2,row+4,room-label-2,!enabled||choice==2&&nerve<need?WARN:TEAL);
                if(choice==1)page.info(left,row,room,17,hint,"现有 "+c.gold+" 银，"+cost,passage);
                else if(choice==2)page.info(left,row,room,17,hint,calls.memory(c),
                    (n.heavyRaider(c)?"重弩船":"快袭桨艇")+"拦路，底气不足会谈崩。",
                    wins+"，底气 +"+standing.wins()+" 点。每胜一场加 1 点，最多 2 点。",
                    valour+"，底气 +"+standing.valour()+" 点。勇武达到 8 点加 1 点。",
                    crews+"，底气 +"+standing.crews()+" 点。每艘需 2 名船员。",
                    bow+"，底气 +"+standing.winch()+" 点。");
                else page.info(left,row,room,17,cost,hint);
            }
            if(!name){
                int half=(room-12)/2;
                pair(g,left,y+90,half,wins,"+"+standing.wins()+" 点",DIM);
                pair(g,left+room-half,y+90,half,valour,"+"+standing.valour()+" 点",DIM);
                pair(g,left,y+100,half,crews,"+"+standing.crews()+" 点",DIM);
                pair(g,left+room-half,y+100,half,bow,"+"+standing.winch()+" 点",DIM);
            }
            String terms=cargo.isEmpty()?passage:quote.onDelivery()==0?cargo:
                    "扣费后"+(quote.afterFee()<0?"倒贴 ":"余 ")+abs(quote.afterFee())+" 银，"+cargo;
            center(g,terms,left,y+111,room,!cargo.isEmpty()||quote.afterFee()<0&&n.escort()?WARN:INK);
            if(!cargo.isEmpty())page.info(left,y+108,room,15,quote.unclaimed().label(c),cargo,passage);
            int row=y+h-24;
            key(g,left,row,label,NavalText.option(4),"回到开战页",()->speaking=-1);
            center(g,"谈崩后只能迎战或撤回",left+label+2,row+3,room-label-2,WARN);
            return;
        }
        center(g,aid?n.call(c):calls.refused(c)?"海寇："+calls.opening(c):m.goal(),left,y+29,room,calls.refused(c)?WARN:INK);
        pair(g,left,y+44,room,"驶向"+c.sites.get(m.site).name+"，出战 "+m.allowed(c)+" 人",n.weather(c),TEAL);
        int cell=hail?(room-4)*2/3:room;
        int hours=n.reliefHours(c);
        String trip=hours==0?"近援不绕航":"绕航往返 "+hours+" 小时";
        page.button(g,left,y+61,cell,18,aid?"驰援商船，"+trip:"亲自上阵",true,
            aid?trip+"，战后返回原航线。商船自运，无雇金":NavalHud.controls(room),
            ()->Net.send("fight",ticket,type));
        if(hail)page.button(g,left+cell+4,y+61,room-cell-4,18,"喊话",false,"每次遭遇一回。谈崩后只能迎战或撤回。",()->speaking=ticket);
        page.button(g,left,y+83,room,17,aid?"绕开并继续直航":"撤回港口",false,
            aid?"商船自行应敌。不绕航，我军不记战绩、不损船货":"未开打撤回不记负"+(n.escort()?"，护航无酬":""),
            ()->Net.send("withdraw",ticket,type));
        var lost=n.salvage.taken(n.contact());
        String guide=aid?"获胜可缴获，无雇金，船货损失自负":NavalHud.controls(room);
        if(lost==null)center(g,guide,left,y+107,room,DIM);
        else{
            boolean full=n.salvage.prize()!=null;
            String salvage=full?"甲板已满，"+lost.goods()+" 无法带回":"接舷可取 "+lost.goods()+"，击沉则失";
            center(g,salvage,left,y+107,room,full?WARN:TEAL);
            page.info(left,y+105,room,15,lost.label(c),full?"甲板仅容一批，保留原失货":salvage,guide);
        }
        key(g,left,y+h-23,room,"返回游戏","保留本次行动",page::onClose);
    }

    /** One short, non-modal caption in the open part of the chart. The
     * text is also recorded for later reading. No packet or timer runs
     * outside a visible campaign screen. */
    void speech(GuiGraphics g,Campaign c,int right){
        var calls=c.naval.calls;
        String line=calls.speech(c);
        // The chart otherwise shows sailing progress in place of the result.
        // Keep the statement under the captain's response when both arrive.
        String report=c.naval.outcome(c);
        if(line.isEmpty())line=report;
        else if(!report.isEmpty())line+="\n"+report;
        if(line.isEmpty())return;
        long now=net.minecraft.Util.getMillis();
        if(lastVoice!=calls.spokenAt()||!line.equals(words)){
            words=line;lastVoice=calls.spokenAt();until=now+5200;
        }
        if(now>=until)return;
        int w=min(376,right-18),x=(right-w)/2,y=47;
        if(w<185){
            // A narrow market has no side margin. Use only the top two
            // information lines of the dock card, never a control.
            if(roads||prizeBoat||cargo||dock||chartering||!yard&&!c.naval.sailing())return;
            w=min(254,max(207,g.guiWidth()/3))-12;
            x=right+6;
            y=40+(g.guiHeight()-77-min(312,g.guiHeight()-81))/2+25;
        }
        int split=line.indexOf('\n');
        var rows=page.spokenLines(split<0?line:line.substring(0,split),w-16);
        var detail=split<0||right<203?java.util.List.<String>of():page.spokenLines(report,w-16);
        int height=7+(rows.size()+detail.size())*13+(detail.isEmpty()?0:4);
        if(right<203&&height>34)return;
        g.fill(x,y,x+w,y+height,COPPER);
        g.fillGradient(x+1,y+1,x+w-1,y+height-1,0xff233f41,0xff152c31);
        for(int i=0;i<rows.size();i++)center(g,rows.get(i),x+5,y+4+i*13,w-10,CREAM);
        if(!detail.isEmpty()){
            int top=y+4+rows.size()*13;
            g.fill(x+11,top,x+w-11,top+1,0x777f9a89);
            for(int i=0;i<detail.size();i++)center(g,detail.get(i),x+5,top+4+i*13,w-10,GOLD);
        }
    }
    private boolean prepared(Campaign c){
        long seed=c.seed;
        if(prepared==null||waters!=seed){
            waters=seed;
            prepared=CompletableFuture.runAsync(()->NavalTraffic.prepare(seed));
        }
        return prepared.isDone()&&!prepared.isCompletedExceptionally();
    }
    void fleets(GuiGraphics g,Campaign c,Axis ax,Axis ay){
        if(!prepared(c))return;
        int heroX=ax.project(c.x,c.y),heroY=ay.project(c.x,c.y);
        for(int i=0;i<NavalTraffic.SHIPS;i++){
            if(i==c.naval.hired())continue; // The chart draws it alongside the flagship.
            var n=c.naval.traffic.at(c,i);if(n==null)continue;
            int x=ax.project(n.x(),n.y()),y=ay.project(n.x(),n.y());
            if(x<0||y<39||x>g.guiWidth()||y>g.guiHeight()-35)continue;
            var guard=c.naval.traffic.guard(c,i);
            boolean wanted=i==c.naval.quarry()&&c.naval.sighted(c);
            if(guard!=null){
                int sx=ax.project(guard.x(),guard.y()),sy=ay.project(guard.x(),guard.y());
                if(abs(sx-x)>=7||abs(sy-y)>=7){
                    g.fill(sx-4,sy,sx+5,sy+2,INK);
                    g.fill(sx-2,sy-5,sx+3,sy,BLUE);
                    g.fill(sx-1,sy-4,sx+2,sy-1,GOLD);
                    if(page.over(sx-4,sy-5,9,8))page.tip("护航艇",c.sites.get(n.from()).name+" 至 "+c.sites.get(n.to()).name);
                }
            }
            if(abs(heroX-x)<10&&abs(heroY-y)<9)continue;
            if(wanted){
                Heraldries.shine(g,x,y,9,GOLD);
                Heraldries.shine(g,x,y,8,WARN);
            }
            int ink=n.raider()?0xffb3462c:0xff50a89f;
            g.fill(x-5,y+1,x+6,y+3,INK);
            g.fill(x-4,y+2,x+5,y+4,0xff643f27);
            g.fill(x-1,y-6,x,y+2,INK);
            g.fill(x-4,y-5,x+4,y+1,INK);
            g.fill(x-3,y-4,x+3,y,n.raider()?ink:n.loaded()?CREAM:ink);
            g.fill(x,y-4,x+1,y,n.raider()?CREAM:TEAL);
            if(n.raider()){
                g.fill(x-2,y-3,x+2,y-2,CREAM);
                if(heavyRaider(i)){
                    g.fill(x-6,y-4,x-5,y+2,INK);
                    g.fill(x-5,y-3,x-3,y,ink);
                }
            }
            var lost=c.naval.salvage.taken(i);
            if(lost!=null)g.fill(x+3,y-6,x+6,y-3,GOLD);
            if(guard!=null)g.fill(x+3,y-5,x+6,y-2,GOLD);
            if(page.over(x-6,y-6,13,12)){
                String type=n.raider()?"海寇 "+(i-NavalTraffic.TRADERS+1)+" 号"+raiderName(i)+"，"+
                    (wanted?"追击中":c.naval.traffic.retreating(i)?"避战返修":"袭掠商船"):
                        "商船 "+(i+1)+" 号，"+(n.loaded()?"载有"+Campaign.GOODS[n.goods()]+(guard==null?"":"，有护航艇"):"空载");
                String lane=c.sites.get(n.from()).name+" 至 "+c.sites.get(n.to()).name;
                if(lost!=null)page.tip(type,lane,c.naval.traffic.condition(i),"失货为"+lost.label(c),
                    c.naval.salvage.prize()==null?"接舷获胜可追回并拖船回港":"甲板已满，先到港处置原失货");
                else if(n.raider())page.tip(type,lane,c.naval.traffic.condition(i),"接舷夺船，可在港口改艇或拆料");
                else page.tip(type,lane);
            }
        }
    }
    private void resetTrade(){
        receipt=wallet=false;lots.reset();priced=null;bargain=null;unseal=null;
        chosenTender=null;contractQuote=null;
    }
    void open(){open=true;roads=signals=muster=yard=dock=cargo=chartering=prizeBoat=false;disposal=null;resetTrade();}
    void leave(){roads=signals=muster=open=yard=dock=cargo=chartering=prizeBoat=false;disposal=null;resetTrade();}
    private void close(Runnable map){leave();map.run();}
    private void text(GuiGraphics g,String s,int x,int y,int w,int color){
        String shown=page.fit(s,w);
        page.text(g,shown,x,y,color);
        if(!shown.equals(s))page.info(x,y,w,12,s);
    }
    private void readout(GuiGraphics g,MarketReadout note,int x,int y,int w,int color){
        for(int i=0;i<note.rows().size();i++)text(g,note.rows().get(i),x,y+note.row(i),w,color);
        if(note.hovered(page::over,x,y,w))page.tip(note.full());
    }
    /** Spend spare room on the longer column. A clipped row always has both figures on hover. */
    private void pair(GuiGraphics g,int x,int y,int w,String left,String right,int color){
        int last=min(w/2+14,page.measure(right));
        String a=page.fit(left,w-last-6),b=page.fit(right,w-page.measure(a)-6);
        page.text(g,a,x,y,color);
        page.text(g,b,x+w-page.measure(b),y,color);
        if(!a.equals(left)||!b.equals(right))page.info(x,y,w,12,left,right);
    }
    private void center(GuiGraphics g,String s,int x,int y,int w,int color){
        String shown=page.fit(s,w);
        page.middle(g,shown,x+w/2,y,color);
        if(!shown.equals(s))page.info(x,y,w,12,s);
    }
    private void key(GuiGraphics g,int x,int y,int w,String s,String hint,Runnable action){
        page.button(g,x,y,w,16,s,false,hint,action);
    }
    private void action(GuiGraphics g,int x,int y,int w,String s,String hover,Offer q,Runnable after){
        if(q.enabled()){
            page.button(g,x,y,w,17,s,true,hover,()->{
                Net.send("naval",q.code(),q.stamp());if(after!=null)after.run();
            });
        }else{
            g.fill(x,y,x+w,y+17,0x70654b35);
            g.fill(x+1,y+1,x+w-1,y+16,0x5ee0d6ba);
            center(g,s,x+2,y+3,w-4,DIM);
            page.info(x,y,w,17,q.block());
        }
    }
    private void stepPort(int here,int n){
        int field=0;
        for(int i=0;i<PORTS.length;i++)if(PORTS[i]==port){field=i;break;}
        do{field=floorMod(field+n,PORTS.length);}while(PORTS[field]==here);
        port=PORTS[field];
    }
    private static void ship(GuiGraphics g,int x,int y,int scale,int sail,int outline){
        int s=scale;
        for(int i=0;i<3;i++)g.fill(x+(i-8)*s,y+(i+2)*s,x+(9-i)*s,y+(i+3)*s,i==0?outline:0xff643f27);
        g.fill(x-8*s,y,x-7*s,y+3*s,outline);
        g.fill(x+8*s,y+s,x+9*s,y+3*s,outline);
        g.fill(x-s,y-10*s,x,y+3*s,outline);
        g.fill(x-5*s,y-7*s,x+4*s,y-6*s,outline);
        g.fill(x-s,y-10*s,x+4*s,y-9*s,sail);
        g.fill(x-s,y-9*s,x+2*s,y-8*s,sail);
        for(int i=0;i<7;i++){
            int d=i<2||i>4?0:1;
            g.fill(x-(5+d)*s,y+(i-6)*s,x+(4+d)*s,y+(i-5)*s,outline);
            g.fill(x-(4+d)*s,y+(i-6)*s,x+(3+d)*s,y+(i-5)*s,sail);
            g.fill(x-2*s,y+(i-6)*s,x+s,y+(i-5)*s,0xffe8d7ac);
        }
        g.fill(x-6*s,y+5*s,x+6*s,y+6*s,0xff78a4a1);
        g.fill(x-4*s,y+6*s,x+9*s,y+7*s,0xff487773);
    }
    /** Called under the existing campaign-map scissor; both projections use
     * the same world coordinates as land markers and the real 3-D encounter. */
    void chart(GuiGraphics g,Campaign c,int px,int py,Axis ax,Axis ay){
        Naval n=c.naval;
        int x=px,y=py,step=n.returning()?-1:1;
        double offset=0;
        for(int i=n.next();i>=0&&i<n.steps();i+=step){
            int tile=n.tile(i),u=tile%Terrain.W,v=tile/Terrain.W;
            int tx=ax.project(u,v),ty=ay.project(u,v);
            double d=hypot(tx-x,ty-y);
            for(;offset<d;offset+=4.4){
                int bx=(int)round(x+(tx-x)*offset/d),by=(int)round(y+(ty-y)*offset/d);
                Heraldries.shine(g,bx,by,1,0xeb221c17);
                g.fill(bx,by,bx+1,by+1,n.water(i)?0xffc4f4e7:GOLD);
            }
            offset-=d;x=tx;y=ty;
        }
        // A captain can plot an observed interception point. An encounter
        // rolled privately by the server is not a charted object.
        if(n.sighted(c)){
            int station=n.station(),u=station%Terrain.W,v=station/Terrain.W;
            int tx=ax.project(u,v),ty=ay.project(u,v);
            Heraldries.shine(g,tx,ty,6,INK);
            Heraldries.shine(g,tx,ty,5,TEAL);
            page.middle(g,"×",tx,ty-5,CREAM);
            if(page.over(tx-6,ty-6,13,13))page.tip("截击点",n.waiting(c)?"正在候敌":"海寇经过此处时近身可截击");
        }
        int aid=n.reliefCell(c);
        if(aid>=0){
            int u=aid%Terrain.W,v=aid/Terrain.W;
            int tx=ax.project(u,v),ty=ay.project(u,v);
            double span=hypot(tx-px,ty-py);
            for(double i=6;i<span-4;i+=5){
                int bx=(int)round(px+(tx-px)*i/span),by=(int)round(py+(ty-py)*i/span);
                Heraldries.shine(g,bx,by,1,INK);
                g.fill(bx,by,bx+1,by+1,GOLD);
            }
            Heraldries.shine(g,tx,ty,6,INK);
            Heraldries.shine(g,tx,ty,5,WARN);
            page.middle(g,"!",tx,ty-5,CREAM);
        }
        if(n.afloat()){
            if(n.escort())ship(g,px-13,py+7,1,TEAL,INK);
            if(n.tow()!=null){
                for(int i=0;i<11;i++)g.fill(px+3+i,py+1+i/2,px+4+i,py+2+i/2,0xffc9a968);
                ship(g,px+16,py+8,1,0xffb6714b,INK);
                if(page.over(px+10,py+6,13,14))page.tip("拖带 "+n.tow().label(),"俘船耐久 "+n.tow().hp()+"/"+n.tow().maximum(),"海上航速降低 28%");
            }
            ship(g,px,py,1,GOLD,INK);
        }else Heraldries.player(g,px,py);
    }
    boolean show(GuiGraphics g,Campaign c,int x,int y,int w,int h,Runnable map){
        var n=c.naval;
        if(!open&&!n.sailing())return false;
        if(n.sailing()||!dock||n.moored()!=c.here)muster=false;
        if(n.sailing())roads=false;
        if(c.here!=anchor&&Naval.port(c.here)){
            anchor=c.here;
            resetTrade();
            if(port==c.here)stepPort(c.here,1);
            yard=n.boat()>0&&n.moored()!=c.here;
        }
        if(g.guiWidth()<480)g.fill(0,40,g.guiWidth(),g.guiHeight()-37,0x72130e0c);
        g.fill(x+2,y+2,x+w+3,y+h+3,0x62291a11);
        g.fill(x,y,x+w,y+h,COPPER);
        Heraldries.vellum(g,x+1,y+1,w-2,h-2);
        g.fill(x+1,y+1,x+w-1,y+21,BLUE);
        g.fill(x+1,y+20,x+w-1,y+21,0xffce9a56);
        boolean local=!n.sailing()&&Naval.port(c.here);
        if(local)page.button(g,x+4,y+3,35,15,roads?"本港":"陆路",roads,
            roads?"回到本港海务":"查看各港近况，沿陆路前往，船货留在泊地",()->roads=!roads);
        else ship(g,x+12,y+12,1,GOLD,0xff18100d);
        String portName=n.sailing()?n.afloat()?"在海上":"接驳中":Naval.port(c.here)?c.sites.get(c.here).name:"沿岸港市";
        boolean alongside=local&&!roads&&n.boat()!=0&&n.moored()==c.here;
        boolean attached=n.tow()!=null&&(alongside||n.sailing());
        if(!attached&&!roads){prizeBoat=false;disposal=null;}
        int room=w-(alongside?133:93)-(attached&&alongside?41:0)-(local?19:0);
        String title=Naval.blockaded(c,c.here)?"封港":"海务";
        if(room>=page.measure(title))text(g,roads?"各港近况":page.measure(title+"（"+portName+"）")>room?title:title+"（"+portName+"）",x+(local?44:25),y+6,room,CREAM);
        if(attached)page.button(g,x+w-(alongside?140:58),y+3,37,15,"俘船",prizeBoat,
            "拖带 "+n.tow().label()+"，改艇、修补或拆售",()->{
                prizeBoat=!prizeBoat;disposal=null;resetTrade();
            });
        boolean prize=n.salvage.prize()!=null;
        if(!prize||!alongside||!cargo||!claims)unseal=null;
        if(alongside)page.button(g,x+w-99,y+3,37,15,prize?"失货":"船舱",cargo,
            prize?"失货待处置，可切换查看其他船货":"自备货物或按量买货，抵港后自行处理",()->{
            cargo=!cargo;chartering=prizeBoat=false;disposal=null;resetTrade();claims=prize;quantity=1;commodity=n.hold()>0?n.good():item;
        });
        if(!n.sailing())page.button(g,x+w-58,y+3,36,15,"市场",false,"返回市场",()->muster=open=yard=dock=cargo=false);
        page.button(g,x+w-19,y+3,16,15,"×",false,"返回舆图",()->close(map));
        int a=x+7,b=y+25,r=w-14,height=h-30;
        if(roads||!local&&!n.sailing())ports(g,c,a,b,r,height,map);
        else if(prizeBoat)prize(g,c,a,b,r,height);
        else if(n.sailing())aboard(g,c,a,b,r,height,map);
        else if(n.boat()==0)purchase(g,c,a,b,r,height);
        else if(alongside&&cargo&&prize&&claims)recovered(g,c,a,b,r,height);
        else if(alongside&&cargo)manifest(g,c,a,b,r,height);
        else if(alongside&&chartering)charters(g,c,a,b,r,height,map);
        else if(dock&&muster&&alongside)watch(g,c,a,b,r,height);
        else if(dock&&n.moored()==c.here)shipyard(g,c,a,b,r,height);
        else if(yard||n.moored()!=c.here)workshop(g,c,a,b,r,height,map);
        else contract(g,c,a,b,r,height,map);
        return true;
    }
    private void walk(Campaign c,int id,Runnable map){
        if(c.here==id){roads=false;return;}
        Net.send("visit",id,0);
        close(map);
    }
    private static String seaNotice(Campaign c,int id){
        int left=c.naval.traffic.patrolHours(c,id),risk=c.naval.traffic.danger(id);
        return (left>0?"清剿还剩 "+left+" 小时":"")+(left>0&&risk>0?"，":"")+(risk>0?"遭劫记点 "+risk+"/6":"");
    }
    private String coming(Campaign c,int id){
        if(!prepared(c))return "正在核对航路";
        var call=c.naval.traffic.calls(c,id);
        int n=call.docked(),eta=call.hours();
        return (n>0?"靠泊 "+n+" 艘":"")+(n>0&&eta>0?"，":"")+
                (eta>0?"约 "+eta+" 小时后来船":n>0?"":"暂无来船");
    }
    private void ports(GuiGraphics g,Campaign c,int x,int y,int w,int h,Runnable map){
        int count=PORTS.length;
        int heading=h>=count*17+16?16:0;
        int footer=h>=count*17+47?29:h>=count*17+32?14:0;
        int step=min(39,(h-heading-footer)/count);
        boolean detail=step>=29;
        if(heading!=0)text(g,"走陆路，船和船货留在泊地",x+1,y+1,w-2,INK);
        for(int i=0;i<count;i++){
            int id=PORTS[i],top=y+heading+i*step;
            var s=c.sites.get(id);
            if((i&1)==0)g.fill(x,top,x+w,top+step,0x27643d1e);
            int a=top+(detail?2:max(0,(step-16)/2));
            Heraldries.shield(g,x+9,a+8,s.faction,15);
            String block=barrier(c,id),news=seaNotice(c,id),eta=coming(c,id);
            String side=c.country(s.faction);
            boolean moored=c.naval.moored()==id,shut=!block.isEmpty(),here=c.here==id;
            String state=shut?block:side;
            String label=s.name+(moored?"（泊船）":"");
            String tip=id==NORTH?"北岸港市，从霜镜城转陆路":id==30?"风帆港南门外有船坞":"在本港市场使用海务";
            String report=news.isEmpty()?eta:news+(eta.isEmpty()?"":"，"+eta);
            if(page.over(x,top,w-44,step)){
                String info=shut?block:tip;
                String port=s.name+"（"+side+"）"+(moored?"，船泊此处":"");
                if(news.isEmpty())page.tip(port,info,eta,"商船仅停 3 小时，货款与委托到港核算");
                else page.tip(port,info,report,"遭劫记点随商货交付降低，清剿后海寇较少来此");
            }
            pair(g,x+21,a+3,w-68,label,shut?"已封港":state,shut?WARN:moored?TEAL:INK);
            if(detail)text(g,report,x+21,a+16,w-26,DIM);
            key(g,x+w-43,a,43,here?"本港":"前往",here?"回到本港海务":
                (shut?block+"，":"")+"在舆图中走到"+s.name,()->walk(c,id,map));
        }
        if(footer>=14)text(g,"到港后从市场进入海务",x+1,y+h-11,w-2,DIM);
        if(footer>=29)text(g,"风帆港南门可步行前往码头",x+1,y+h-26,w-2,DIM);
    }
    private void card(GuiGraphics g,int x,int y,int w,int height,String title,String body,int hull,int max){
        g.fill(x,y,x+w,y+height,0xff462e1f);
        g.fillGradient(x+1,y+1,x+w-1,y+height-1,0xff29464a,0xff18363a);
        int s=height>=51?2:1;
        ship(g,x+(s==2?26:17),y+height/2+s*2,s,GOLD,0xff1c1612);
        int start=x+(s==2?51:33),room=x+w-start-5;
        text(g,title,start,y+5,room,GOLD);
        text(g,body,start,y+19,room,CREAM);
        if(height>=39&&max>0){
            int b=y+height-6;
            g.fill(start,b,start+room,b+3,0xff19110e);
            if(hull>0)g.fill(start,b,start+(hull*room)/max,b+3,hull*3<max?0xffde7555:0xff8fcbab);
        }
    }
    private static String deck(Campaign c){
        var f=c.naval.fleet;
        return "全队同行，甲板出战 "+f.aboard(c)+" 人，上限 "+f.deckLimit(c)+" 人";
    }
    private static String crew(Campaign c){
        var f=c.naval.fleet;
        return "在队 "+c.company.occupied(c)+" 人，健康 "+c.count()+" 人。旗舰限 "+c.naval.crewLimit()+" 人，参战僚舰 "+f.manned(c)+" 艘，每艘 2 人";
    }
    private static String vessel(Naval n){
        return n.boatName()+"，耐久 "+n.hp()+"/"+n.maxHull()+" 点";
    }
    private static String toll(Campaign c){
        return "若遇拦截，可选择付过路费，最多 "+c.naval.calls.maxToll(c)+" 银";
    }
    private void purchase(GuiGraphics g,Campaign c,int x,int y,int w,int h){
        var buy=c.naval.offer(c,BUY);
        int height=h>145?52:40;
        card(g,x,y,w,height,"快桨帆船，耐久 96 点","甲板上限 "+c.naval.crewLimit()+" 人，货舱可装 14 份",96,96);
        int t=y+height+5;
        int left=c.gold-LAUNCH_PRICE;
        pair(g,x+2,t,w-4,"现有 "+c.gold+" 银",left<0?"还差 "+(-left)+" 银":"购船后余 "+left+" 银",left<0?WARN:INK);
        text(g,deck(c),x+2,t+15,w-4,TEAL);
        page.info(x+1,t+14,w-2,13,deck(c),crew(c),"超出甲板上限的部下随船待命，航行照常耗粮、发饷");
        text(g,"直航、运货、护航或巡缉海寇",x+2,t+30,w-4,DIM);
        if(h>=165)text(g,"改装后甲板限 10 人，载货 28 份",x+2,t+46,w-4,DIM);
        if(h>=204){
            g.fill(x+1,t+65,x+w-1,t+66,0x75593218);
            text(g,"掌舵",x+2,t+74,w-4,TEAL);
            text(g,NavalHud.controls(w-4),x+2,t+90,w-4,INK);
            if(h>=222)text(g,"顺风张帆加速，收帆后仍有余速",x+2,t+107,w-4,DIM);
            if(h>=239)text(g,"松舵会回正，转弯要提前些",x+2,t+124,w-4,DIM);
            if(h>=256)text(g,"船头对敌射弩，近到 23 格可接舷",x+2,t+141,w-4,DIM);
        }
        if(!buy.enabled())text(g,buy.block(),x+1,y+h-34,w-2,WARN);
        action(g,x,y+h-18,w,"购船需 "+LAUNCH_PRICE+" 银","购入快桨帆船，停泊本港。上岸后船和余货留在泊地",buy,null);
    }
    private void choose(GuiGraphics g,int x,int y,int w,String name,String hint,Offer q){
        if(q.enabled())key(g,x,y,w,name,hint,()->disposal=q);
        else action(g,x,y,w,name,hint,q,null);
    }
    private void prize(GuiGraphics g,Campaign c,int x,int y,int w,int h){
        var n=c.naval;var p=n.tow();
        int height=h>=172?52:40,a=y+height+5,half=(w-4)/2,right=x+w-half,b=y+h-18;
        card(g,x,y,w,height,p.label()+ "，耐久 "+p.hp()+"/"+p.maximum()+" 点",p.material(),p.hp(),p.maximum());
        var convert=n.offer(c,CONVERT);var mend=n.offer(c,DISMANTLE);
        var sale=n.offer(c,SCRAP);var drop=n.offer(c,CAST_OFF);
        if(disposal!=null){
            var q=n.offer(c,disposal.code());
            String label=switch(q.code()){
                case CONVERT->"改装护卫艇，耐久 "+p.frame()+"/68";
                case DISMANTLE->"拆船修补舰队，恢复 "+q.quantity()+" 点";
                case SCRAP->"按本港收购价整批出售";
                default->"放弃俘船，无收益";
            };
            String terms=switch(q.code()){
                case CONVERT->"工钱 "+q.cost()+" 银，需 2 人随艇";
                case DISMANTLE->"先修旗舰，再补僚舰，余料耗尽";
                case SCRAP->p.material()+"，收入 "+q.income()+" 银";
                default->"船体与拆船料将一并失去";
            };
            boolean same=q.enabled()&&q.equals(disposal);
            text(g,label,x,a+1,w,INK);
            text(g,same?terms:q.enabled()?"报价有变，请重新选择":q.block(),x,a+17,w,same?TEAL:WARN);
            text(g,"不影响船舱货物及已追回的失货",x,a+33,w,DIM);
            if(h>=161)text(g,"处置后不能再取回这艘船",x,a+50,w,WARN);
            key(g,x,b,half,"返回","保留俘船",()->disposal=null);
            if(same)action(g,right,b,half,"确认处置",terms,q,()->{
                disposal=null;prizeBoat=cargo=chartering=false;yard=dock=q.code()==CONVERT;
            });
            return;
        }
        if(n.sailing()){
            text(g,"海上减速 28%，靠港后处置",x,a+1,w,TEAL);
            text(g,"改为护卫艇，或拆料修船、出售",x,a+17,w,INK);
            text(g,c.paused?"放弃拖船将失去船体与拆船料":"暂停后可放弃拖船",x,a+33,w,DIM);
            key(g,x,b,half,"回到航程","保留拖带",()->prizeBoat=false);
            choose(g,right,b,half,"放弃拖带","放弃船体，不获银币",drop);
            return;
        }
        pair(g,x,a,w,"现有 "+c.gold+" 银","改艇耐久 "+p.frame()+"/68",INK);
        choose(g,x,a+15,half,"改艇 "+p.labour(n)+" 银","折抵造价，保留现有船况。须从军伍抽调两人出海",convert);
        choose(g,right,a+15,half,"修复 "+p.repairs(n)+" 点","拆解俘船，优先修复旗舰，最多 "+p.timberWork()+" 点",mend);
        choose(g,x,a+36,half,sale.enabled()?"拆售 "+sale.income()+" 银":"拆售船料","缺料的港口可整批收购",sale);
        choose(g,right,a+36,half,"放弃拖带","仅放弃拖带的船体，不获银币",drop);
        if(h>=166)text(g,"可拖往别港，仅限直航",x,a+60,w,TEAL);
        if(h>=188)text(g,"海上减速 28%，另付 "+p.freight()+" 银",x,a+76,w,DIM);
        if(h>=206)text(g,"僚舰 "+n.fleet.count()+"/2 艘，每艇需 2 人",x,a+92,w,INK);
        if(h>=226)text(g,"拆料先补旗舰，再补僚舰",x,a+109,w,DIM);
        if(h>=246&&!sale.enabled())text(g,sale.block(),x,a+126,w,WARN);
        key(g,x,b,w,"返回海务","可在直航时拖往别港",()->prizeBoat=false);
    }
    private void recovered(GuiGraphics g,Campaign c,int x,int y,int w,int h){
        var log=c.naval.salvage;var lot=log.prize();
        var restore=c.naval.offer(c,RESTORE);var sale=c.naval.offer(c,AUCTION);
        int b=y+h-18,half=(w-4)/2,owner=log.recipient(c);
        String source=c.sites.get(lot.source()).name;
        text(g,"追回 "+lot.goods(),x,y+3,w-48,INK);
        key(g,x+w-45,y,45,"船舱","查看、装卸其他货物",()->{claims=false;unseal=null;});
        String claim=source+(owner>=0?"的"+Dominion.LORDS[owner]:"市仓");
        text(g,"原主 "+claim,x,y+22,w,TEAL);
        page.info(x,y+21,w,13, "失货原从"+source+"运往"+c.sites.get(lot.destination()).name,
            "由 "+(lot.raider()-NavalTraffic.TRADERS+1)+" 号海寇所劫，接舷追回");
        boolean eligible=log.credit(c);
        boolean care=eligible&&c.honour.addsPoint(c,Honour.CARE);
        boolean trust=eligible&&owner>=0&&c.audience.bonds[owner].trust<20;
        String credit=care?(trust?"体恤和原主交情各加 1 点":"体恤增加 1 点"):trust?"原主交情增加 1 点":"仅回补原港库存";
        var move=c.naval.offer(c,UNSEAL);
        String room="货舱 "+c.naval.hold()+"/"+c.naval.capacity()+" 份";
        if(unseal!=null){
            boolean same=move.enabled()&&move.equals(unseal);
            text(g,"拆封整批转舱，不收货银",x,y+39,w,INK);
            text(g,"不能再归还，体恤与交情不增",x,y+55,w,WARN);
            text(g,same?"转舱后装 "+(c.naval.hold()+lot.count())+" 份，上限 "+c.naval.capacity()+" 份":
                move.enabled()?"货况已变，请重选":move.block(),x,y+71,w,same?TEAL:WARN);
            text(g,"转为自有货物，自负损耗与涨跌",x,y+87,w,DIM);
            if(h>=142)text(g,sale.enabled()?"本港此时整批可售 "+sale.income()+" 银":sale.block(),x,y+103,w,INK);
            if(h>=159)text(g,"运账停止追记，混舱不计差额",x,y+119,w,DIM);
            key(g,x,b,half,"保留封签","留在甲板，仍可归还",()->unseal=null);
            if(same)action(g,x+w-half,b,half,"确认拆封","整批入舱，不可撤销",move,()->{
                unseal=null;claims=false;commodity=lot.item();quantity=lot.count();
            });
            return;
        }
        text(g,"归还后"+credit,x,y+39,w,TEAL);
        text(g,"每 7 天归还记功一次，出售不记功",x,y+55,w,DIM);
        if(c.here!=lot.source()){
            key(g,x,y+72,w-70,"选航线至"+source,"切换至本港的直航报价，不直接出发",()->{
                port=lot.source();job=PASSAGE;cargo=yard=dock=false;
            });
        }else text(g,restore.enabled()?"已到原港，可归还":restore.block(),x,y+75,w-70,restore.enabled()?INK:WARN);
        if(move.enabled())key(g,x+w-66,y+72,66,"转入货舱",room+"。拆封后不能归还，体恤与交情不增加。",()->unseal=move);
        else action(g,x+w-66,y+72,66,"转入货舱",room,move,null);
        if(h>=126)text(g,move.enabled()?"甲板仅容一批，船沉则丢失":room+"，"+move.block(),x,y+94,w,move.enabled()?DIM:WARN);
        if(h>=153)pair(g,x,y+113,w,"已归还 "+log.returned()+" 批","已售出 "+log.resold()+" 批",DIM);
        if(h>=176)text(g,sale.enabled()?"本市整批收购 "+sale.income()+" 银":sale.block(),x,y+132,w,INK);
        action(g,x,b,half,"整批归还","归还无货款，"+credit,restore,()->cargo=false);
        action(g,x+w-half,b,half,sale.enabled()?"卖得 "+sale.income()+" 银":"整批出售","按本市实价出售，不能再归还",sale,()->cargo=false);
    }
    private void manifest(GuiGraphics g,Campaign c,int x,int y,int w,int h){
        var n=c.naval;var s=c.sites.get(c.here);
        int max=n.capacity();
        quantity=min(max,max(1,quantity));
        if(n.hold()>0)commodity=n.good();
        int gds=commodity,amount=quantity;
        String label=Campaign.GOODS[gds];
        var pack=n.offer(c,batch(STOW,gds,amount));
        var buy=n.offer(c,batch(PURCHASE,gds,amount));
        var unpack=n.offer(c,batch(OFFLOAD,gds,amount));
        int button=(w-6)/3,r=x+w-button,mid=x+button+3,b=y+h-18;
        String aboard=label+"已装 "+n.hold()+"/"+max+" 份";
        text(g,aboard,x,y+2,w-49,INK);
        key(g,x+w-45,y,45,"海路","选择目的港",()->{cargo=yard=dock=false;job=n.hold()>0?TRADE:PASSAGE;});
        if(n.hold()==0){
            key(g,x,y+20,33,"上项","切换货种",()->{commodity=floorMod(gds-1,Campaign.GOODS.length);quantity=1;});
            key(g,x+w-33,y+20,33,"下项","切换货种",()->{commodity=(gds+1)%Campaign.GOODS.length;quantity=1;});
        }
        String stock="行囊 "+c.cargo[gds]+" 份，市场 "+s.stock[gds]+" 份";
        center(g,page.measure(stock)<=w-68?stock:stock.replace(" ",""),x+34,y+23,w-68,TEAL);
        page.info(x+34,y+19,w-68,17,"行囊有 "+c.cargo[gds]+" 份"+label,"本地市场有 "+s.stock[gds]+" 份"+label);
        key(g,x,y+40,25,"−","减少一份",()->quantity=max(1,amount-1));
        key(g,x+28,y+40,28,"−5","减少五份",()->quantity=max(1,amount-5));
        center(g,amount+" 份",x+58,y+43,w-116,INK);
        key(g,x+w-56,y+40,28,"+5","增加五份",()->quantity=min(max,amount+5));
        key(g,x+w-25,y+40,25,"+","增加一份",()->quantity=min(max,amount+1));
        pair(g,x,y+61,w,"现有 "+c.gold+" 银",buy.enabled()?"买入需 "+buy.cost()+" 银":buy.block(),buy.enabled()?INK:DIM);
        boolean rations=gds==0&&c.cargo[gds]-amount<c.dailyFood();
        text(g,rations&&pack.enabled()?"装船后行囊口粮将不足一天":"一舱一货，船上面包不抵日粮",x,y+77,w,rations&&pack.enabled()?WARN:DIM);
        if(h>=145)text(g,"到港留舱，直航每份另收 2 银",x,y+94,w,DIM);
        if(h>=165)text(g,"船坞可整舱出售，市库不足时只售部分",x,y+110,w,DIM);
        var note=MarketReadout.hold(n.receipt(),w,h,page::measure);
        if(!note.rows().isEmpty())readout(g,note,x,y,w,TEAL);
        else if(note.hovered(page::over,x,y,w-49))page.tip(aboard,note.full());
        if(h>=229)card(g,x,y+note.cargoCard(),w,40,"行囊 "+c.load()+"/"+c.capacity()+" 份","取出留给军需、商行或部队",c.load(),c.capacity());
        action(g,x,b,button,"囊入舱","从行囊装船 "+label+" "+amount+" 份",pack,null);
        action(g,mid,b,w-2*button-6,"购入舱","按本市逐件售价购买并装船",buy,null);
        action(g,r,b,button,"卸入囊","卸入行囊 "+label+" "+amount+" 份",unpack,null);
    }
    private void seaRecord(GuiGraphics g,Naval n,int x,int y,int w){
        String activity="海战出场 "+n.battles()+" 次";
        String record=n.victories()+" 胜，"+n.defeats()+" 负";
        pair(g,x,y,w,activity,record,INK);
        page.info(x,y-1,w,13,activity+"，"+record,"交战后撤退计负，战前离开不计",
            "喊话放行 "+n.calls.passed()+" 次，不计海战",
            "出航 "+n.trips()+" 次，完成护航 "+n.deliveries()+" 次");
    }
    private void workshop(GuiGraphics g,Campaign c,int x,int y,int w,int h,Runnable map){
        var n=c.naval;
        var repair=n.offer(c,REPAIR);var careen=n.offer(c,CAREEN);var fetch=n.offer(c,FETCH);
        var sale=n.offer(c,SELL);var unload=n.offer(c,UNLOAD);var upgrade=n.offer(c,n.hasWideRig()?REFIT:UPGRADE);
        boolean remote=n.moored()!=c.here;
        int half=(w-4)/2;
        pair(g,x,y+2,w,vessel(n),"现有 "+c.gold+" 银",INK);
        String berth="停泊于"+c.sites.get(n.moored()).name;
        pair(g,x,y+17,w,berth,n.manifest(),TEAL);
        boolean voucher=repair.enabled()&&repair.cost()==0;
        var note=MarketReadout.dock(voucher?NavalText.VOUCHER:n.receipt(),w,h,remote,page::measure);
        if(remote){
            int to=n.moored();
            text(g,"船货随船，按件收取调船费",x,y+36,w,DIM);
            String block=barrier(c,to);
            key(g,x,y+55,w,"步行至"+c.sites.get(to).name,block.isEmpty()?"沿陆路取船，照常耗粮发饷":block+"，仅沿陆路前往",()->walk(c,to,map));
            action(g,x,y+76,w,fetch.enabled()?"调船需 "+n.recallHours(c)+" 小时，付 "+fetch.cost()+" 银":"调船到本港",
                "船货每份 2 银"+(n.tow()!=null?"，拖船 "+n.tow().freight()+" 银":"")+"。途中闭港则退费，船货留在原港",fetch,()->yard=false);
        }else{
            action(g,x,y+34,half,voucher?"免费修补":repair.enabled()?"修补 "+repair.cost()+" 银":"修补船体",
                voucher?NavalText.VOUCHER:"修复旗舰与全部僚舰",repair,null);
            action(g,x+half+4,y+34,half,"自行修 24 小时","耗时一日，照常发饷耗粮。受围停工，完工才修复",careen,null);
            action(g,x,y+55,half,"装入行囊","转入行囊 "+unload.quantity()+" 份",unload,null);
            action(g,x+half+4,y+55,half,sale.enabled()?"售货得 "+sale.income()+" 银":"整舱售货","按本地收购价售出 "+sale.quantity()+" 份",sale,null);
            boolean light=n.boat()==2;
            String label=n.hasWideRig()?"换回"+(light?"快桨帆船":"宽舷帆船")+ "，付 "+LABOUR+" 银":"改装宽舷帆船，付 118 银";
            String refit=light?"耐久 96 点，旗舰甲板上限 7 人，货舱 14 份。转向和装填快":"耐久 132 点，旗舰甲板上限 10 人，货舱 28 份。转向慢，船弩更重";
            action(g,x,y+76,w,label,refit,upgrade,null);
            if(h>=188)text(g,(n.hasWideRig()?"装具已备":"改装后保留两套装具")+"，换装费 "+LABOUR+" 银",x,y+note.rig(0),w,DIM);
            if(h>=207)text(g,"快桨操舵灵活，船弩装填快",x,y+note.rig(1),w,TEAL);
            if(h>=226)text(g,"宽舷航速偏慢，弩重舱深",x,y+note.rig(2),w,TEAL);
        }
        seaRecord(g,n,x,y+98,w);
        if(h>=147)pair(g,x,y+113,w,"出航 "+n.trips()+" 次","护航交付 "+n.deliveries()+" 次",INK);
        if(!note.rows().isEmpty())readout(g,note,x,y,w,voucher?TEAL:DIM);
        else if(note.hovered(page::over,x,y,w))page.tip(berth,n.manifest(),note.full());
        if(remote)text(g,fetch.enabled()?"沿陆路取船，或付银调船到本港":fetch.block(),x,y+h-15,w,fetch.enabled()?DIM:WARN);
        else{
            key(g,x,y+h-17,half,"装具与僚舰","装配船弩、加固船舷或建造护卫艇",()->dock=true);
            key(g,x+half+4,y+h-17,half,"返回海路","选择目的港",()->yard=false);
        }
    }
    private void shipyard(GuiGraphics g,Campaign c,int x,int y,int w,int h){
        var n=c.naval;var f=n.fleet;
        var bow=n.offer(c,NavalFleet.BOW);var belt=n.offer(c,NavalFleet.BELT);
        var make=n.offer(c,NavalFleet.BUILD);var join=n.offer(c,NavalFleet.ROSTER);
        int half=(w-4)/2,b=x+half+4;
        pair(g,x,y+1,w,"现有 "+c.gold+" 银","出战僚舰 "+f.manned(c)+"/"+f.count()+" 艘",INK);
        text(g,"每艇需 2 名士兵",x,y+16,w-68,TEAL);
        key(g,x+w-68,y+12,68,"登舰分派","旗舰优先的兵种、分艇领队和接舷军令",()->muster=true);
        action(g,x,y+32,half,f.bow()?"绞盘弩已装":"绞盘弩 46 银","旗舰每发多造成 6 点伤害，装填缩短 0.35 秒",bow,null);
        action(g,b,y+32,half,f.belt()?"船舷已加固":"护板 38 银","旗舰中弩伤害约减四分之一，航速减 8%",belt,null);
        action(g,x,y+53,half,f.count()==2?"护卫艇已满":"造艇 "+make.cost()+" 银","耐久 68 点，低于 22 点须修补。跟随或盾墙时可救人",make,null);
        action(g,b,y+53,half,f.together()?"僚舰留后":"僚舰参战","留后可让人员回旗舰作战",join,null);
        for(int i=0;i<2;i++){
            int hp=f.hull(i);
            String s=hp<0?"未造":hp<NavalFleet.MINIMUM?"待修 "+hp+"/68":"耐久 "+hp+"/68";
            text(g,(i==0?"一艇 ":"二艇 ")+s,i==0?x:b,y+75,half,hp>=0&&hp<NavalFleet.MINIMUM?WARN:TEAL);
        }
        String state=!f.together()?"僚舰留后，不抽调士兵":f.manned(c)<f.ready()?"人手不足，先补充士兵":
            "旗舰 "+(f.aboard(c)-f.manned(c)*2)+" 人，分艇 "+f.manned(c)*2+" 人";
        text(g,state,x,y+90,w,INK);
        if(h>=150){
            text(g,deck(c),x,y+108,w,TEAL);
            page.info(x,y+107,w,14,deck(c),crew(c),"僚舰按领队所属兵种的军令行动");
        }
        if(h>=169)text(g,"冲锋逼近射击，盾墙护商救人",x,y+124,w,DIM);
        if(h>=186)text(g,"跟随或盾墙时每艇可救 2 人",x,y+140,w,DIM);
        if(h>=228)card(g,x,y+160,w,40,"商船交货 "+n.traffic.sales()+" 次，遇劫 "+n.traffic.raids()+" 次",n.traffic.notice(),0,0);
        key(g,x,y+h-17,half,"返回船坞","修补船体与处理船货",()->dock=false);
        key(g,b,y+h-17,half,"选择海路","选择目的港",()->dock=yard=false);
    }
    /** Same field ranks, same leading passenger as the server. Empty ships
     * keep their actual dock number even if the earlier hull needs repairs. */
    private void watch(GuiGraphics g,Campaign c,int x,int y,int w,int h){
        var n=c.naval;var f=n.fleet;
        var list=new NavalCrew(c);
        var members=list.manifest(c);
        int col=(w-4)/3;
        pair(g,x,y+1,w,"登舰 "+list.size()+"/"+c.count()+" 人",NavalCrew.name(f.watch()),INK);
        for(int i=0;i<3;i++){
            String hint=switch(i){
                case 1->"优先守住两端跳板，余位留一至两名射手";
                case 2->"优先让射手在旗舰远射，接舷时盾手可能不足";
                default->"恢复原编制。三种分派均保留在队同袍，出战前按实员安排";
            };
            int left=x+i*(col+2),width=i==2?x+w-left:col;
            if(f.watch()==i){
                g.fill(left,y+15,left+width,y+32,TEAL);
                center(g,NavalCrew.name(i),left+1,y+18,width-2,CREAM);
                page.info(left,y+15,width,17,hint);
            }else action(g,left,y+15,width,NavalCrew.name(i),hint,n.offer(c,NavalFleet.AUTO+i),null);
        }
        int shields=list.flagship(0)+list.flagship(1),bows=list.flagship(2);
        pair(g,x,y+38,w,"旗舰 "+list.aboard()+" 人", "盾手"+shields+"人，弓手"+bows+"人，枪手"+list.flagship(3)+"人",
            shields<2?WARN:TEAL);
        int row=y+54;
        for(int i=0;i<2;i++){
            int file=list.leader(i);
            if(file<0)break;
            var lead=members[file];
            String name=lead==null?"":lead.name;
            String wing=(f.slot(c,i)==0?"一艇":"二艇")+"由"+name+"（"+Campaign.UNITS[list.role(file)]+"）领队";
            text(g,wing,x,row,w,INK);
            page.info(x,row-2,w,14,wing,"按领队所属兵种的军令行动",
                "舷标和横帆纹数对应艇号","蓝方旗护卫，红燕尾突击，黄白双旗救人");
            row+=14;
        }
        if(list.leader(0)<0){
            text(g,!f.together()?"僚舰留后":f.ready()>0?"每艇需 2 人，旗舰至少留 1 人":"没有可用僚舰",x,row,w,DIM);
            row+=14;
        }
        String wall=ClientEvents.key('Z')+" 盾墙守跳板，分艇护商救人";
        String chase=ClientEvents.key('X')+" 冲锋过板，分艇逼近射击";
        if(row+11<=y+h-19)text(g,wall,x,row,w,TEAL);
        if(row+26<=y+h-19)text(g,chase,x,row+15,w,TEAL);
        if(row+44<=y+h-19)text(g,"分艇按领队军令，按实员分派",x,row+32,w,DIM);
        crew(g,c,list,members,x,row+49,w,y+h-21);
        int half=(w-4)/2;
        key(g,x,y+h-17,half,"返回船坞",wall,()->muster=false);
        key(g,x+half+4,y+h-17,half,"选择海路",chase,()->muster=dock=yard=false);
    }
    /** A short screen keeps the command summary. Only add this roll when
     * every combatant fits. The standby count always includes the whole reserve. */
    private void crew(GuiGraphics g,Campaign c,NavalCrew plan,Roster.Man[] men,int x,int top,int w,int bottom){
        int rows=(bottom-top-17)/14;
        if(plan.size()==0||rows<1||rows*2<plan.size())return;
        int count=min(men.length,rows*2),spare=men.length-plan.size();
        int pitch=min(18,(bottom-top-17)/((count+1)/2)),cell=(w-4)/2;
        g.fill(x,top,x+w,top+1,0x8856361c);
        text(g,"上阵名册",x+1,top+4,cell,TEAL);
        if(spare>0)text(g,"预备 "+spare+" 人",x+w-cell,top+4,cell,DIM);
        int slot=0;
        for(int group=0;group<=3&&slot<count;group++){
            boolean reserve=group==3;
            int vessel=group==0?NavalDuel.OWN:NavalDuel.CUTTER+group-1;
            int dock=group==0||reserve?-1:c.naval.fleet.slot(c,group-1);
            String label=reserve?"预备":group==0?"旗舰":dock==0?"一艇":"二艇";
            int tint=reserve?DIM:group==0?TEAL:BLUE;
            for(int i=reserve?plan.size():0;i<(reserve?men.length:plan.size())&&slot<count;i++){
                if(!reserve&&plan.vessel(i)!=vessel)continue;
                var m=men[i];
                int a=x+((slot&1)==0?0:w-cell),b=top+17+pitch*(slot/2);slot++;
                if((slot-1)/2%2==0)g.fill(a,b-1,a+cell,b+pitch-1,0x1556331a);
                String role=Campaign.UNITS[m.role];
                text(g,label,a+2,b+1,23,tint);
                text(g,m.name,a+28,b+1,cell-59,reserve?DIM:INK);
                text(g,role,a+cell-27,b+1,26,DIM);
                if(page.over(a,b-1,cell,pitch))page.tip(label+"，"+m.name+"（"+role+"）",
                        "参战 "+m.fights+" 次，斩获 "+m.kills+" 人，负伤 "+m.wounds+" 次");
            }
        }
    }
    private void examine(Campaign c,NavalTraffic.Tender t){
        chosenTender=t;
        contractQuote=t==null?null:c.naval.offer(c,charter(t.vessel()));
    }
    private void charters(GuiGraphics g,Campaign c,int x,int y,int w,int h,Runnable map){
        var n=c.naval;
        var charter=chosenTender!=null?chosenTender:n.traffic.best(c);
        int eta=n.traffic.arriving(c),bottom=y+h-18;
        text(g,"随船护运（"+c.sites.get(c.here).name+"）",x,y+3,w-50,INK);
        key(g,x+w-45,y,45,"海路","返回常规海路",()->{chartering=false;examine(c,null);});
        String next=eta<0?charter==null?"暂无来船":"暂无后续来船":"来船约 "+eta+" 小时后到港";
        if(charter==null){
            text(g,next,x,y+22,w,TEAL);
            text(g,"商船停 3 小时，护运需 1 名部下",x,y+39,w,INK);
            text(g,"交战、封港或市库不足时停运",x,y+55,w,DIM);
            text(g,"可换港找船，或改接常规护航",x,y+71,w,DIM);
            if(h>=128)pair(g,x,y+89,w,"日耗面包 "+c.dailyFood()+" 份","日饷 "+c.wages()+" 银",DIM);
            if(h>=151)text(g,n.traffic.notice(),x,y+108,w,TEAL);
            if(c.paused&&c.waitUntil<0&&c.path.isEmpty()&&c.tracking<0&&c.career.attached<0&&!c.domain.underArms()){
                int wait=max(1,min(24,eta));
                key(g,x,bottom,w,"在港等 "+wait+" 小时","按战役时钟等待，照常发饷耗粮，来船不一定有货",()->Net.send("wait",wait,0));
            }else center(g,c.waitUntil>=0?"等待商船靠港":"请先停止行军或离开军团",x,bottom+3,w,DIM);
            return;
        }
        var q=n.offer(c,charter(charter.vessel()));
        int number=charter.vessel()+1;
        String route=number+" 号商船前往"+c.sites.get(charter.port()).name;
        // Once a payable contract is displayed, a different ship or price
        // must never inherit the signature button across campaign updates.
        if(chosenTender!=null){
            var live=n.traffic.tender(c,charter.vessel());
            if(!chosenTender.equals(live)||!q.equals(contractQuote)){
                text(g,route,x,y+21,w,DIM);
                text(g,live==null?"原船单已失效":"原报价已变",x,y+39,w,WARN);
                var replacement=live!=null?live:n.traffic.best(c);
                String label=replacement==null?"查看来船":"重查 "+(replacement.vessel()+1)+" 号商船，前往"+c.sites.get(replacement.port()).name;
                key(g,x,y+58,w,label,"核对新船单后方可签约",()->examine(c,replacement));
                return;
            }
        }else if(q.enabled())examine(c,charter);
        var other=n.traffic.nextTender(c,charter.vessel());
        text(g,route,x,y+21,other==null?w:w-49,TEAL);
        if(other!=null)key(g,x+w-45,y+18,45,"下艘",
            (other.vessel()+1)+" 号商船前往"+c.sites.get(other.port()).name+"，酬金 "+other.fee()+" 银",
            ()->examine(c,other));
        pair(g,x,y+37,w,Campaign.GOODS[charter.item()]+" "+charter.count()+" 份","货款 "+charter.cash()+" 银",INK);
        pair(g,x,y+53,w,charter.allied()?"盟约分成 50%":"随船分成 30%","送达得 "+charter.fee()+" 银",TEAL);
        page.info(x,y+51,w,14,"对岸已报价 "+charter.cash()+" 银，酬金从中分出",
            "按货款分成，至少 1 银。重损减酬，可用原木补修","护航酬金不计入经商熟练");
        text(g,q.enabled()?"交货后分账，过路费最多 "+n.calls.maxToll(c)+" 银":q.block(),x,y+69,w,q.enabled()?INK:WARN);
        if(q.enabled())page.info(x,y+68,w,14,toll(c),"海寇靠近才交战。交货后分账，过路费另计",deck(c));
        if(h>=129)text(g,n.hold()>0?"自带 "+Campaign.GOODS[n.good()]+" "+n.hold()+" 份，到港自售":"本舰可另带船货，靠岸另行出售",x,y+88,w,DIM);
        if(h>=147)text(g,"商船重损减酬，沉没或退单无酬",x,y+105,w,DIM);
        if(h>=168)pair(g,x,y+123,w,"对岸可收 "+c.sites.get(charter.port()).space(charter.item())+" 份",
                "市库 "+c.sites.get(charter.port()).cash+" 银",TEAL);
        if(h>=190)pair(g,x,y+142,w,"已交货 "+n.contracts()+" 次",next,DIM);
        action(g,x,bottom,w,"受雇护送 "+number+" 号商船启航","护运须一名可出战部下。酬金由货款分出，港口易主退单",q,()->close(map));
    }
    private void contract(GuiGraphics g,Campaign c,int x,int y,int w,int h,Runnable map){
        Naval n=c.naval;
        boolean cash=n.voyage()!=null&&n.voyage().settled(),cargoAccount=n.latest()!=null;
        if(receipt&&(cash||cargoAccount)){
            boolean showCash=cash&&(wallet||!cargoAccount);
            if(showCash)lots.voyage(g,c,n.voyage(),x,y,w,h);
            else lots.sea(g,c,n.latest(),x,y,w,h);
            int offset=0;
            if(cash&&cargoAccount){
                offset=w/2;
                key(g,x,y+h-16,offset-3,showCash?"货账":"航账",showCash?"上次运货的采购、成交和损失":"最近一航的现银变化与收支",()->wallet=!showCash);
            }
            key(g,x+offset,y+h-16,w-offset,"返回海路","查看航道与报价",()->receipt=wallet=false);
            return;
        }
        if(lots.packing(g,c,x,y,w,h,()->close(map)))return;
        String vessel=vessel(n),health="耐久 "+n.hp()+"/"+n.maxHull()+" 点";
        int room=w-(cash||cargoAccount?125:87);
        text(g,page.measure(vessel)<=room?vessel:page.measure(health)<=room?health:health.replace(" ",""),x,y+3,room,INK);
        page.info(x,y,room,16,vessel,deck(c),crew(c));
        if(cash||cargoAccount)key(g,x+w-123,y,38,cash?"航账":"货账",cash?n.voyage().summary()+(cargoAccount?"，可切换货账":""):"查看上次运货的支出、成交和损失",()->{receipt=true;wallet=cash;});
        key(g,x+w-82,y,39,"舰队","装配船弩、加固船舷和建造护卫艇",()->dock=true);
        key(g,x+w-39,y,39,"船坞","修船、改装与船货",()->yard=true);
        key(g,x,y+20,45,"上一港","切换目的港",()->stepPort(c.here,-1));
        key(g,x+w-45,y+20,45,"下一港","切换目的港",()->stepPort(c.here,1));
        var far=c.sites.get(port);
        String block=barrier(c,port),news=seaNotice(c,port);
        String destination=far.name+"（"+c.country(far.faction)+"）";
        center(g,!block.isEmpty()?far.name+"（封港）":far.faction!=c.sites.get(c.here).faction&&page.measure(destination)<=w-92?destination:far.name,x+46,y+23,w-92,block.isEmpty()?TEAL:WARN);
        page.info(x+46,y+20,w-92,16,destination,
            block.isEmpty()?"航行时原船与船货同时抵港":block,news.isEmpty()?coming(c,port):news);
        int span=(w-6)/4;
        for(int i=0;i<JOBS.length;i++){
            int pick=i==0?PASSAGE:i==1?TRADE:i==2?CONVOY:PATROL;
            page.button(g,x+(span+2)*i,y+40,span,16,i==1&&n.hold()>0?"自运":JOBS[i],job==pick,
                switch(i){case 0->n.tow()!=null?"拖带俘船需另付 "+n.tow().freight()+" 银，水上减速 28%":"缴纳直航费，沿安全水道直达";case 1->n.hold()>0?"运送船上现货，到港留舱":"按本地市场购入一舱货物，到港自动出售。分批装货点船舱";
                    case 2->"常规单每港每日一单，须一名健康部下。退单当日不再派发。随船单另计";default->"选择海寇与目的港。接舷取胜可拖船回港，错过后继续进港";},()->{if(job!=pick)signals=false;job=pick;});
        }
        boolean own=job==TRADE&&n.hold()>0;
        boolean listen=job==PASSAGE&&signals;
        Offer q=n.offer(c,listen?listen(port):job==PATROL?patrol(port,prey):sail(port,own?CARRY:job==TRADE?TRADE+item:job));
        String route="";
        if(job==PATROL){
            key(g,x,y+60,33,"上艘","切换追击目标",()->changePrey(-1));
            key(g,x+w-33,y+60,33,"下艘","切换追击目标",()->changePrey(1));
            var hull=n.traffic.at(c,prey);
            String mark=raiderName(prey)+" "+(prey-NavalTraffic.TRADERS+1)+" 号";
            center(g,mark+(hull==null?"已离海":" 往"+c.sites.get(hull.to()).name),x+35,y+63,w-70,WARN);
            if(hull!=null){
                page.info(x+34,y+59,w-68,18,mark,n.traffic.condition(prey),"抵岸后修补和招人，至少需 1 天");
                int ticks=n.traffic.linger(c,prey);
                route=c.sites.get(hull.from()).name+"出航，"+(ticks>0?"约 "+((ticks+9)/10)+" 小时后到截击点":"已过截击点，须追赶");
            }
        }else if(own)text(g,n.manifest()+"，到港自取",x+1,y+63,w-2,INK);
        else if(job==TRADE){
            key(g,x,y+60,33,"上项","切换货种",()->item=floorMod(item-1,Campaign.GOODS.length));
            key(g,x+w-33,y+60,33,"下项","切换货种",()->item=(item+1)%Campaign.GOODS.length);
            key(g,x+36,y+60,w-72,"配货 "+Campaign.GOODS[item]+" "+q.quantity()+" 份","按份购买并启航，比较本航线的价差",
                ()->lots.open(c,true,port,item,q.quantity()));
        }else if(job==CONVOY){
            var tender=n.traffic.best(c);
            String reward=n.issued(c,c.here)?"本港今日已派单":!q.enabled()?"常规护航":Campaign.GOODS[q.good()]+" "+q.quantity()+" 份，酬金 "+q.income()+" 银";
            text(g,reward,x+1,y+63,w-62,INK);
            page.button(g,x+w-57,y+60,57,16,"随船单",tender!=null,tender!=null?"有船可受雇，交货后从货款分账":"查看靠港商船的雇佣和到港时间",()->{examine(c,null);chartering=true;});
        }else{
            text(g,q.enabled()?"直航费 "+q.cost()+" 银":"直航",x+1,y+63,w-62,INK);
            page.button(g,x+w-57,y+60,57,16,listen?"听号中":"听号",listen,
                "本程听号一次，最多等 1 小时。近援不绕航，远援往返需 1–3 小时",()->signals=!signals);
        }
        int cost=own?n.purchaseCost():q.cost(),difference=q.income()-cost;
        String estimate=own&&cost==0?"自备 "+q.quantity()+" 份":"货本 "+cost+" 银";
        String revenue="预计收入 "+q.income()+" 银";
        int left=c.gold-q.cost(),reserve=n.calls.maxToll(c);
        boolean charge=job==TRADE||job==CONVOY;
        String line=job==PATROL?route:job==TRADE?estimate:
                job==CONVOY?"对岸预留 "+q.escrow()+" 银":listen?"本程只听号一次，最多等 1 小时":n.manifest();
        if(!q.enabled())line=q.block();
        if(q.enabled()&&job==TRADE)pair(g,x+1,y+80,w-2,line,revenue,difference<0?WARN:DIM);
        else if(q.enabled()&&job==CONVOY)pair(g,x+1,y+80,w-2,line,"货款 "+q.cargoValue()+" 银",DIM);
        else text(g,line,x+1,y+80,w-2,!q.enabled()?WARN:DIM);
        if(job==CONVOY&&q.enabled())page.info(x,y+79,w,13,
            "对岸市库预留 "+q.escrow()+" 银，其中发港货款 "+q.cargoValue()+" 银，护航酬金 "+q.income()+" 银",
            "交货才结算。商船重损减酬，沉没、易主或撤回无酬","护航酬金不计入经商熟练",toll(c),deck(c));
        else if(job==TRADE&&q.enabled())page.info(x,y+79,w,13,
            "对岸现价可收 "+q.accepted()+"/"+q.quantity()+" 份，预计收入 "+q.income()+" 银",
            own?"到港另行出售，货物仍在船上":"抵港按实价出售，预计留舱 "+(q.quantity()-q.accepted())+" 份",toll(c),deck(c));
        else page.info(x,y+79,w,13,line);
        var stolen=job==PATROL?n.salvage.taken(prey):null;
        if(stolen!=null){
            boolean full=n.salvage.prize()!=null;
            String cargoHint=full?"甲板已满，"+stolen.goods()+" 无法带回":"失货来自"+stolen.label(c);
            if(h>=131)text(g,cargoHint,x+1,y+95,w-2,full?WARN:TEAL);
            page.info(x+34,y+59,w-68,18,cargoHint,full?"先归还、出售或转舱原失货":"接舷取胜可追回，击沉即失");
        }else if(job==TRADE&&!own){
            if(priced!=c){bargain=n.prospect(c);priced=c;}
            String payer=!q.enabled()?"现有 "+c.gold+" 银":"付款后余 "+left+" 银";
            if(h<147&&q.enabled())pair(g,x+1,y+95,w-62,"余 "+left+" 银","过路费最多 "+reserve+" 银",left<reserve||left<c.wages()?WARN:TEAL);
            else text(g,payer,x+1,y+95,w-62,left<c.wages()||left<reserve?WARN:TEAL);
            page.info(x,y+94,w-60,14,payer,"军饷每天 "+c.wages()+" 银"+(left<c.wages()?"，余额不足 1 天":""),
                "预计货价差 "+difference+" 银，不计修船、军饷及途中损失",toll(c));
            if(bargain!=null){
                Offer best=bargain;
                page.button(g,x+w-59,y+93,59,15,"各港比价",false,
                    c.sites.get(best.destination()).name+"收"+Campaign.GOODS[best.good()]+" "+best.quantity()+" 份，预计货价差 +"+(best.income()-best.cost())+" 银。点击仅查看报价",
                    ()->lots.open(c,true,best.destination(),best.good(),best.quantity()));
            }else{
                text(g,"暂无正差",x+w-57,y+95,56,DIM);
                page.info(x+w-59,y+93,59,15,"按各港现价、舱位和现银，暂未找到正价差");
            }
        }else if(h>=123){
            if(charge&&h<147){
                pair(g,x+1,y+95,w-2,"现有 "+c.gold+" 银","过路费最多 "+reserve+" 银",left<reserve?WARN:TEAL);
                page.info(x,y+94,w,14,toll(c),deck(c));
            }else{
                text(g,deck(c),x+1,y+95,w-2,TEAL);
                page.info(x,y+94,w,14,deck(c),crew(c),"其余部下随船待命，军饷与口粮照常消耗");
            }
        }
        if(h>=147&&charge){
            pair(g,x+1,y+112,w-2,"过路费最多 "+reserve+" 银",left<reserve?"余钱或不足":"遇拦截时可选",left<reserve?WARN:DIM);
            page.info(x,y+111,w,14,toll(c),"过路费、军饷和修船费另计",n.weather(c),deck(c));
        }else if(h>=147)pair(g,x+1,y+112,w-2,n.weather(c),job==PATROL?n.traffic.at(c,prey)!=null&&
            (n.traffic.hull(prey)<NavalTraffic.frame(prey)||n.traffic.crew(prey)!=NavalTraffic.full(prey))?
            n.traffic.condition(prey):(heavyRaider(prey)?"重弩远射，装填慢":"快桨近袭，转舵快"):
            job==PASSAGE?listen?"听号":"安全通行":"提防海寇",job==CONVOY?WARN:DIM);
        if(h>=166&&(job==CONVOY||job==TRADE)&&q.good()>=0){
            pair(g,x+1,y+131,w-2,"对岸空位 "+far.space(q.good())+" 份","市库 "+far.cash+" 银",DIM);
        }else if(h>=180)text(g,job==PATROL?stolen!=null?(n.salvage.prize()==null?"接舷取胜可追回失货":"可先归还、出售或转舱原失货"):"接舷取胜可拖船回港，击沉无船体":listen?"近援不绕航，远援往返 1–3 小时":"陆路接驳港市，海上按风向变速",x+1,y+131,w-2,DIM);
        if(h>=201)text(g,listen?"可绕开。驰援无酬，有缴获和战损":own?"自行卸货或出售，未卸货物留在舱内":job==TRADE?"到港按实价出售，余货留在船舱":job==CONVOY?"每港每日一单，商船重损可补修":job==PATROL?NavalHud.controls(w-2):"货物与行囊分开存放",x+1,y+149,w-2,DIM);
        if(h>=243)card(g,x,y+174,w,39,"海战出场 "+n.battles()+" 次，"+n.victories()+" 胜 "+n.defeats()+" 负",
            "护航交付 "+n.deliveries()+" 次，放行 "+n.calls.passed()+" 次",n.hp(),n.maxHull());
        if(h>=255)pair(g,x+1,y+219,w-2,"商船交货 "+n.traffic.sales()+" 次","遇劫 "+n.traffic.raids()+" 次",TEAL);
        if(h>=271){
            String detail=news.isEmpty()?n.traffic.report():far.name+"，"+news;
            text(g,detail,x+1,y+234,w-2,DIM);
            page.info(x,y+231,w,16,"各港近况可在左上角陆路查看",n.traffic.report(),"官府护航 "+n.traffic.screened()+" 次","实售军粮 "+n.traffic.landed()+" 份，各国每周至多采购一次");
        }
        String label=own?"自运启航":job==TRADE?"购入并启航":"启航";
        String trade=own&&cost==0?"到港自售":"预计货价差 "+(difference>0?"+":"")+difference+" 银";
        if(!q.enabled())label=job==PATROL?"启航巡缉":label;
        else if(job==TRADE)label+="，"+trade;
        else if(job==PATROL)label="启航巡缉，近身截敌";
        else if(job==PASSAGE)label=listen?"直航并听号":"直航，走安全航道";
        else label="启航护送，留意海寇";
        action(g,x,y+h-18,w,label,
            listen?"遇袭可绕开或驰援。近援不绕航，远援需 1–3 小时。无雇金，可缴获，可能损兵失货":
            job==PATROL?"只追击本航次的目标。提早到达会等候，错过则继续进港":job==CONVOY?"商船耐久至少 34 点时全酬，17–33 点时付 75%，1–16 点时付 50%。可用原木补修。"+toll(c):job==TRADE?"按现价估算货款减货本，修补、军饷另计。"+toll(c):"航行也照常耗粮、发饷",q,()->close(map));
    }
    private void changePrey(int delta){
        prey=NavalTraffic.TRADERS+floorMod(prey-NavalTraffic.TRADERS+delta,NavalTraffic.SHIPS-NavalTraffic.TRADERS);
    }
    private void aboard(GuiGraphics g,Campaign c,int x,int y,int w,int h,Runnable map){
        Naval n=c.naval;
        int height=h>=161?52:40;
        card(g,x,y,w,height,vessel(n),n.manifest(),n.hp(),n.maxHull());
        int a=y+height+5;
        pair(g,x,a,w,(n.returning()?"返往":"前往")+c.sites.get(n.destination()).name,n.weather(c),INK);
        String state=n.progress(c);
        text(g,page.measure(state)<=w?state:n.transit(c),x,a+15,w,TEAL);
        page.info(x,a+14,w,14,state);
        int planks=n.planks();
        boolean full=n.waitingForRoom()&&n.shortfall(c)>0;
        String line=planks>0?"商船耐久 "+n.transport()+"/68，酬金从 "+n.promised()+" 银降至 "+n.due()+" 银":
                full?"整单未卸，可等 3 小时或返港":
                n.listening()?"近援不绕航，远援往返 1–3 小时":
                n.pursuing()?n.sighted(c)?"靠近海寇可截敌，错过则进港":"已错过海寇，继续进港":
                n.escort()&&!n.returning()?"商船耐久 "+n.transport()+"/68，到港得 "+n.due()+" 银":n.receipt();
        text(g,line,x,a+30,w,planks>0||full?WARN:DIM);
        if(planks>0){
            var q=n.offer(c,SHORE_UP);
            String terms=planks+" 份原木，需 "+(2*planks)+" 小时";
            action(g,x,a+43,w,q.enabled()?"补修用 "+terms:q.block(),"行囊有 "+c.cargo[2]+" 份原木。需 "+terms+
                "，交付多得 "+(n.promised()-n.due())+" 银。修理时照常耗粮发饷",q,null);
        }else if(h>=150)pair(g,x,a+46,w,"日耗面包 "+c.dailyFood()+" 份","日饷 "+c.wages()+" 银",INK);
        if(h>=185)pair(g,x,a+62,w,"现有 "+c.gold+" 银","口粮够 "+c.foodDays()+" 天",INK);
        if(h>=212)text(g,n.escort()&&n.cargoValue()>0?
                "预留 "+n.escrow()+" 银，"+(n.hired()>=0?"含分账 ":"含护航酬金 ")+n.promised()+" 银":
                "在役僚舰 "+n.fleet.manned(c)+" 艘，清剿 "+n.traffic.cleared()+" 次",x,a+80,w,TEAL);
        if(h>=235)text(g,n.traffic.notice(),x,a+98,w,DIM);
        if(planks==0||h>=150)seaRecord(g,n,x,y+h-33,w);
        int half=(w-4)/2;
        key(g,x,y+h-18,half,c.paused?full?"等 3 小时":"继续航行":full?"暂停候仓":"暂停航程",
            full?"按战役时钟候仓，货位够用即整批交付。仍需口粮、军饷":"空格切换暂停",()->Net.send("pause",0,0));
        action(g,x+half+4,y+h-18,half,n.returning()?"返港中":"中止并返港","沿原路返航，护航无酬",
            n.offer(c,REVERSE),()->close(map));
    }
}

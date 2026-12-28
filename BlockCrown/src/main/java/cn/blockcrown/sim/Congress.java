package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.S;
import static cn.blockcrown.sim.WarCouncil.week;
import static cn.blockcrown.sim.Compact.has;

/**
 * Owns the global calendar. Decisions are saved independently of the pop-up currently
 * on screen. A war ending in one system cannot start an extra crisis in another.
 */
public final class Congress {
    public boolean pact;
    public SecondCrises crises=new SecondCrises();
    public Coalitions blocs=new Coalitions();
    public Assembly assembly=new Assembly();
    public Afterword ending=new Afterword();
    private int winter,donated,worked;
    private int[] law;
    private int lastPeace;
    public int legal(int site){
        return law==null?Realm.PLACES[site].side():law[site];
    }
    void adopt(int site,int side){
        if(law==null){
            law=new int[48];
            for(int i=0;i<48;i++)law[i]=Realm.PLACES[i].side();
        }
        law[site]=side;
    }
    public boolean allied(int a,int b){return blocs.allied(a,b);}
    public boolean session(Campaign c){return assembly.sitting(c);}
    public boolean warAllowed(Campaign c,int a,int b){
        if(a==AMBER||b==AMBER)return !session(c)&&(c.domain.hostile(a,b)||!pact);
        return !pact&&!session(c)&&blocs.allowed(a,b);
    }
    public boolean limited(int a,int b){return crises.limited(a,b);}
    public boolean limited(Campaign c,int a,int b){return crises.limited(c,a,b);}
    public void peace(Campaign c,int a,int b){
        if(lastPeace==0)lastPeace=c.day();
        crises.peace(c,a,b);blocs.peace(c,a,b);
    }
    int ended(Campaign c){
        int count=0;
        for(int f=0;f<4;f++)if(c.fronts.ended(c,f))count++;
        return count;
    }
    public boolean famine(Campaign c){int w=WarCouncil.week(c);return w>=13&&w<17;}
    public int grain(Campaign c,int side){return famine(c)?50:100;}
    private void winter(Campaign c){
        int w=WarCouncil.week(c);
        if(w<13||winter>=17)return;
        if(winter==0&&w<17){
            for(int i:new int[]{2,4}){
                var court=c.war.nations[c.compact.decrees.effective(i)];
                court.food=Math.max(0,court.food-10);
            }
            c.compact.news(c,-1,-1,"灰穗之冬","今年麦子遭了灾，麦穗发灰，磨不出多少面粉。");
        }
        if(w==14&&winter<14)c.compact.news(c,-1,-1,"灰穗之冬","面包铺改成隔日开门。天没亮就有人排队，去晚了只能空手回家。");
        if(w>=17&&winter!=0)c.compact.news(c,-1,-1,"灰穗之冬",worked==0?
            "灰穗之冬过去了。各国都说撑住了，问起饿死多少人，没人肯细说。":"新芽出来了。村里人先数了数家里还剩几口，再商量种什么。");
        winter=Math.min(17,w);
    }
    private boolean need(Campaign c){
        if(!famine(c)||c.here<0)return false;
        var s=c.sites.get(c.here);
        return s.town&&WarCouncil.side(s.faction)&&c.war.nations[s.faction].food<40&&!has(worked,s.faction);
    }
    private record Provision(int wheat,int bread,int value){}
    private static Provision provision(Campaign c){
        // Match the ordinary local sale of each unit. Keep marching rations until wheat runs out.
        var s=c.sites.get(c.here);
        int wheat=0,bread=0,value=0;
        while(value<S&&wheat<c.cargo[1])value+=s.price(1,s.stock[1]+wheat++,false);
        while(value<S&&bread<c.cargo[0])value+=s.price(0,s.stock[0]+bread++,false);
        return new Provision(wheat,bread,value);
    }
    private Sheet grainPage(Campaign c){
        if(!famine(c))return null;
        int site=c.here,side=site<0?-1:c.sites.get(site).faction;
        int town=site*9+side;
        Folio f=new Folio(620,town*512+worked,"灰穗之冬","第 13 至 16 周各国粮产减半",site,side,-1)
            .line("麦穗发灰，磨坊主筛了半天也没筛出几袋面粉。各处都在省着吃。");
        for(int i=0;i<9;i++)if(c.war.nations[i].food<40&&c.domain.lands(c,i)>0)
            f.line(BookRows.line(c.country(i)+"粮储"+(has(worked,i)?"（已处置）":""),Folio.tenths(c.war.nations[i].food)+" 周"));
        if(!need(c))return f.line("前往粮储不足四周的国家，进城处置当地粮务。").sheet();
        f.line("送银或交付粮食均能补足 1 周粮储，声望 +5 点，体恤 +1 次。");
        f.add(1,"送去一周口粮","支付 120 银，粮储 +1 周",missing(c,S));
        Provision p=provision(c);
        // A price or inventory change must not silently substitute bread for wheat on confirmation.
        int quote=(town*(S+1)+p.wheat)*(S+1)+p.bread;
        f.line(BookRows.line("按本城收购价折算",p.value+" 银"));
        f.line(BookRows.line("拟交小麦",p.wheat+" 份")).line(BookRows.line("拟交面包",p.bread+" 份"));
        f.orders.add(option(620,quote,5,"交付等值粮食",
            "小麦 "+p.wheat+" 份，面包 "+p.bread+" 份，折价须达 120 银",
            p.value<S?"随军粮食折价还差 "+(S-p.value)+" 银":""));
        f.add(2,"帮着分粮","当地民心 +5 点，声望 +2 点");
        // Only profiteering is a market sale. Relief and donations must still
        // be available inside a blockade. Never swap the quoted lot on submit.
        int sold=sale(c,site),kind=sold&1,qty=sold>0?c.cargo[kind]:0;
        String gate=TradeGuide.block(c,site);
        String detail=sold>0?"售出"+GOODS[kind]+" "+qty+" 份，按双倍收购价得 "+(sold>>1)+" 银，当地民心 −8 点":"以双倍价格售出整批小麦或面包";
        int revision=(int)Terrain.mix(((long)town<<32)|((long)qty<<16)|sold);
        f.orders.add(option(620,revision,3,"囤粮待涨",detail,!gate.isEmpty()?gate:sold<1?"须持有粮食，且市场能收下整批货物":""));
        f.add(4,"开本军军粮","本军士气 −10 点，当地忠诚 +8 点",c.career.rank<5?"须为将军或更高军阶":"");
        return f.sheet();
    }
    private int sale(Campaign c,int site){
        var s=c.sites.get(site);
        for(int g=0;g<=1;g++)if(c.cargo[g]>0&&s.space(g)>=c.cargo[g]){
            int price=0;
            for(int n=0;n<c.cargo[g];n++)price+=2*s.price(g,s.stock[g]+n,false);
            if(price<=s.cash)return (price<<1)|g;
        }
        return 0;
    }
    private void tend(Campaign c,int action){
        if(!need(c))return;
        var s=c.sites.get(c.here);int side=s.faction;
        String reply;
        switch(action){
            case 1,5->{
                if(action==1){
                    if(c.gold<S)return;
                    c.gold-=S;
                }else{
                    Provision p=provision(c);if(p.value<S)return;
                    c.cargo[1]-=p.wheat;c.cargo[0]-=p.bread;
                }
                donated|=1<<side;c.war.nations[side].food+=10;
                c.gainRenown(5);c.compact.care++;reply="粮车进了城。孩子们跟在车后跑，又被母亲一个个拽了回去。";}
            case 2->{c.gainRenown(2);c.compact.localAid(c,c.here,5);reply="粥越分越稀，好在排在最后的人也端上了一碗。";}
            case 3->{
                int sold=sale(c,c.here);if(sold==0||!TradeGuide.open(c,c.here))return;
                int amount=sold>>1,good=sold&1;
                s.cash-=amount;c.gold+=amount;
                s.stock[good]+=c.cargo[good];c.sales+=amount;c.cargo[good]=0;
                c.stories.warn(c,4);c.compact.profit++;c.compact.localAid(c,c.here,-8);
                reply="粮卖出了双倍的价钱。买粮的人数了数剩下的零钱，没跟你说一句话。";
            }
            case 4->{c.war.allegiance(c.here,8);c.morale=bound(c.morale-10);reply="你开了军粮。士兵少吃一顿，营里骂声不断，城里人总算吃上了饭。";}
            default->{return;}
        }
        worked|=1<<side;
        Folio.reply(c,side,c.here,"灰穗之冬",reply);
    }
    public void arrived(Campaign c){crises.arrived(c);blocs.arrived(c);}
    public void day(Campaign c){
        assembly.day(c);blocs.day(c);crises.day(c);
    }
    public void week(Campaign c){
        winter(c);assembly.week(c);blocs.week(c);
        crises.week(c,!pact&&lastPeace>0&&c.day()>=lastPeace+21&&blocs.hegemon<0&&assembly.clear(c));
        ending.week(c);
    }
    void treaty(Campaign c){
        pact=true;
        c.fronts.dismissTalks(c);
        crises.pact(c);blocs.dissolve(c);
    }
    public boolean attention(Campaign c){
        return need(c)||blocs.attention(c)||assembly.attention(c)||crises.attention(c)||ending.attention();
    }
    void list(Campaign c,List<Entry> list){
        if(famine(c))list.add(new Entry(620,"灰穗之冬","粮产减半", -1,need(c)));
        blocs.list(c,list);crises.list(c,list);assembly.list(c,list);ending.list(c,list);
    }
    Sheet page(Campaign c,int id){
        if(id==620)return grainPage(c);
        if(id<640)return blocs.page(c,id);
        if(id<650)return crises.page(c,id);
        if(id<680)return assembly.page(c,id);
        return ending.page(c,id);
    }
    void choose(Campaign c,int id,int choice){
        if(id==620)tend(c,choice);
        else if(id<640)blocs.choose(c,id,choice);
        else if(id<650)crises.choose(c,id,choice);
        else if(id<680)assembly.choose(c,id,choice);
        else ending.choose(c,id,choice);
    }
    boolean valid(Campaign c){
        if(law!=null){
            if(law.length!=48)return false;
            for(int n:law)if(n<0||n>8)return false;
        }
        return winter>=0&&winter<=17&&lastPeace>=0&&lastPeace<=c.day()&&(donated&~worked)==0&&
            (worked&~511)==0&&blocs!=null&&blocs.valid(c)&&crises!=null&&crises.valid(c)&&
            assembly!=null&&assembly.valid(c)&&ending!=null&&ending.valid(c);
    }
}

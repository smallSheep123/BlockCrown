package cn.blockcrown.sim;

import java.util.Arrays;
import java.util.Random;
import static cn.blockcrown.sim.Campaign.*;

/** The runner checks against a one-at-a-time reference, not the quote helper. */
public final class MarketQuoteChecks {
    private static int checks,orders,partial,repriced,empty;
    private static void check(boolean ok,String reason){checks++;if(!ok)throw new AssertionError(reason);}
    public static void main(String[] args){
        Random rng=new Random(275156L);
        for(int site:new int[]{0,1}){
            var c=Campaign.create(143748);
            c.setFoot(Realm.PLACES[site].bx(),Realm.PLACES[site].bz(),true);
            var market=c.sites.get(site);
            check(TradeGuide.open(c,site),"closed fixture");
            for(int j=0;j<900;j++){
                int good=j%GOODS.length;
                int wanted=new int[]{1,5,100,5,5}[j%5];
                boolean buy=rng.nextBoolean();
                Arrays.fill(c.cargo,0);
                int load=c.capacity();
                c.cargo[good]=rng.nextInt(load+1);
                c.gold=rng.nextInt(295);
                market.stock[good]=rng.nextInt(160);
                market.cash=rng.nextInt(320);
                market.premiumUntil=rng.nextBoolean()?c.time+300:0;
                int cash=market.cash,silver=c.gold,bag=c.cargo[good],items=market.stock[good],first=buy?market.buy(good):market.sell(good);
                int sales=c.sales,day=c.professions.today(c,0),practice=c.professions.points(0);
                long seed=c.random;
                int before=market.space(good);
                int q=0,total=0;
                while(q<wanted){
                    int price=buy?market.buy(good):market.sell(good);
                    if(buy?(market.stock[good]<=0||price>silver-total||bag+q>=load):
                        (q>=bag||price>cash-total||market.space(good)<=0))break;
                    market.stock[good]+=buy?-1:1;
                    total+=price;q++;
                }
                TradeGuide.Limit expected=q==wanted?TradeGuide.Limit.NONE:
                    buy?(market.stock[good]<=0?TradeGuide.Limit.STOCK:
                        market.buy(good)>silver-total?TradeGuide.Limit.PURSE:TradeGuide.Limit.PACK):
                        q>=bag?TradeGuide.Limit.EMPTY:
                        market.sell(good)>cash-total?TradeGuide.Limit.CASH:TradeGuide.Limit.STORE;
                market.stock[good]=items;
                var quote=TradeGuide.order(c,good,wanted,buy);
                check(q==quote.units()&&total==quote.total(),"marginal price "+j);
                check(quote.stop().isEmpty()==(q==wanted),"missing reason "+j);
                check(quote.limit()==expected,"wrong limit "+j);
                check(!quote.summary(good,buy).contains("·")&&(q==0||
                    quote.summary(good,buy).contains(q+" 份")&&quote.summary(good,buy).contains((buy?"共付 ":"共收 ")+total+" 银")),"labels");
                check(c.random==seed&&c.gold==silver&&c.cargo[good]==bag&&c.sales==sales&&
                    c.professions.points(0)==practice&&c.professions.today(c,0)==day&&
                    market.cash==cash&&market.space(good)==before&&market.stock[good]==items,"preview mutation");
                if(q>0&&q<wanted)partial++;
                if(q==0)empty++;
                if(q>1&&total!=q*first)repriced++;
                c.command(buy?"buy":"sell",good,wanted);
                int sign=buy?1:-1;
                check(c.gold==silver-sign*total&&market.cash==cash+sign*total&&
                    c.cargo[good]==bag+sign*q&&market.stock[good]==items-sign*q&&
                    c.sales==sales+(buy?0:total),"execution diverged "+j);
                check(c.message.equals(quote.summary(good,buy)),"receipt "+c.message);
                orders++;
            }
            for(int n:new int[]{-5,0,101,Integer.MAX_VALUE})check(TradeGuide.order(c,1,n,false).units()==0,"size");
            for(int g:new int[]{-1,GOODS.length})check(TradeGuide.order(c,g,2,true).units()==0,"index");
            c.domain.siege=1-site;
            check(!TradeGuide.order(c,0,5,true).stop().isBlank()&&TradeGuide.order(c,0,5,true).units()==0,"siege");
            check(TradeGuide.order(c,0,5,true).limit()==TradeGuide.Limit.CLOSED&&
                TradeGuide.order(c,0,0,true).limit()==TradeGuide.Limit.INVALID,"closed vs invalid");
            c.here=-1;c.domain.siege=-1;
            check(TradeGuide.order(c,0,5,true).units()==0,"outside");
        }
        check(partial>60&&empty>30&&repriced>90,"insufficient coverage");
        System.out.println("MARKET_QUOTE_OK orders="+orders+" partial="+partial+" out="+empty+" repriced="+repriced+" checks="+checks);
    }
}

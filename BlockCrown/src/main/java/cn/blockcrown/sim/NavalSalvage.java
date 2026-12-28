package cn.blockcrown.sim;

import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.NavalTraffic.*;

/**
 * One identifiable lot in each raider's hold and one sealed lot on the
 * player's deck. Only a real outgoing shipment can become a salvage lot.
 * Never rebuild the title of a pre-existing cargo from today's ownership.
 */
public final class NavalSalvage {
    public record Title(int side,int lord){
        boolean valid(){return side>=FREE&&side<=9&&lord>=-1&&lord<=HOLDER;}
    }
    public record Lot(int source,int destination,int item,int count,int raider,int lostAt,Title title){
        public String goods(){return Campaign.GOODS[item]+" "+count+" 份";}
        public String label(Campaign c){return c.sites.get(source).name+"的"+goods();}
        boolean valid(Campaign c){
            return Naval.port(source)&&Naval.port(destination)&&source!=destination&&
                item==Realm.PLACES[source].produce()&&count>=1&&count<=4&&
                raider>=TRADERS&&raider<SHIPS&&lostAt>=0&&lostAt<=c.time&&title!=null&&title.valid();
        }
    }
    private Lot[] taken=new Lot[SHIPS-TRADERS];
    private Lot prize;
    private int lastCredit=-1,returned,resold,recovered;
    public Lot prize(){return prize;}
    public Lot taken(int id){return id>=TRADERS&&id<SHIPS?taken[id-TRADERS]:null;}
    public int returned(){return returned;}
    public int resold(){return resold;}
    public int recovered(){return recovered;}
    void seize(Campaign c,int pirate,int from,int to,int item,int n,Title title){
        if(title!=null&&taken(pirate)==null)taken[pirate-TRADERS]=new Lot(from,to,item,n,pirate,c.time,title);
    }
    boolean board(int pirate,boolean intact){
        Lot lot=taken(pirate);if(lot==null)return false;
        taken[pirate-TRADERS]=null;
        if(!intact||prize!=null)return false;
        prize=lot;recovered++;return true;
    }
    /** Removing the seal spends the right to restoration. This is a
     * physical transfer, never a market sale or an act of restitution. */
    Lot unseal(){
        Lot lot=prize;
        prize=null;
        return lot;
    }
    void sink(){prize=null;}
    private boolean original(Campaign c){
        if(prize==null)return false;
        var s=c.sites.get(prize.source);
        return s.lord!=HOLDER&&prize.title.lord!=HOLDER&&s.faction==prize.title.side&&
            !c.domain.hostile(c.career.realm,s.faction);
    }
    /** A missing lord, a new government or a captor cannot inherit gratitude. */
    public int recipient(Campaign c){
        if(!original(c))return -1;
        int hero=prize.title.lord;
        if(hero<0||hero>=LORDS.length||c.sites.get(prize.source).lord!=hero)return -1;
        var p=Dominion.lord(c,hero);
        return p!=null&&p.faction==prize.title.side&&p.inactiveUntil<=c.time&&WarCouncil.available(c,p)?hero:-1;
    }
    public boolean credit(Campaign c){
        return original(c)&&(lastCredit<0||c.day()-lastCredit>=7);
    }
    /** Quoted at delivery so a change of lord cannot redirect the order. */
    int seal(Campaign c){
        int hero=recipient(c);
        return ((hero+1)*64+(hero<0?0:Relations.trust(c,hero)+11))*2+(credit(c)?1:0);
    }
    String blocked(Campaign c,boolean restore){
        if(prize==null)return "没有追回的失货";
        var s=c.sites.get(c.here);
        if(restore&&c.here!=prize.source)return "送回"+c.sites.get(prize.source).name;
        if(s.space(prize.item)<prize.count)return "本港仓位不足";
        if(!restore&&Enterprise.sale(s,prize.item,prize.count,s.cash).n()!=prize.count)return "本港无力整批收购";
        return "";
    }
    String settle(Campaign c,boolean restore,int gross){
        var s=c.sites.get(c.here);String goods=prize.goods();
        s.stock[prize.item]+=prize.count;
        String result;
        if(restore){
            returned++;
            int hero=recipient(c);
            result="向"+s.name+"归还失货 "+goods;
            if(credit(c)){
                lastCredit=c.day();
                int old=c.honour.value(c,Honour.CARE);
                c.honour.mark(c,Honour.CARE,1,"归还失货给"+s.name);
                if(c.honour.value(c,Honour.CARE)>old)result+="，"+Honour.VALUES[Honour.CARE]+"增加 1 点";
                if(hero>=0&&Relations.trust(c,hero)<20){
                    Relations.adjust(c,hero,1);
                    result+="，与"+LORDS[hero]+"交情增加 1 点";
                }
            }
        }else{
            resold++;s.cash-=gross;
            Enterprise.sell(c,c.here,prize.item,prize.count,gross);
            result="在"+s.name+"售出失货 "+goods+"，收入 "+gross+" 银";
        }
        prize=null;return result;
    }
    boolean valid(Campaign c,int raids,int wins){
        if(taken==null||taken.length!=SHIPS-TRADERS||lastCredit< -1||lastCredit>c.day()||
            recovered<0||recovered>wins||recovered>raids||returned<0||resold<0||
            (long)returned+resold+(prize==null?0:1)>recovered||returned==0&&lastCredit>=0||
            prize!=null&&!prize.valid(c))return false;
        int holds=0;
        for(int i=0;i<taken.length;i++)if(taken[i]!=null){
            if(!taken[i].valid(c)||taken[i].raider!=TRADERS+i||taken[i].equals(prize))return false;
            holds++;
        }
        return (long)holds+recovered<=raids;
    }
}

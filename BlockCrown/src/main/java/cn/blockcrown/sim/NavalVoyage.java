package cn.blockcrown.sim;

import static cn.blockcrown.sim.Naval.*;

/** One wallet interval, from before the sailing ticket through automatic
 * delivery. A cargo receipt can keep changing after this interval closes.
 * This book never pays money, guesses a past balance, or creates a claim. */
public final class NavalVoyage {
    private int trip,from,to,kind,opening,paid,toll,wages,loot,received,closing=-1,port=-1;

    NavalVoyage(int trip,int from,int to,int kind,int opening,int paid){
        this.trip=trip;this.from=from;this.to=to;this.kind=kind;this.opening=opening;this.paid=paid;
    }
    public int trip(){return trip;}
    public int from(){return from;}
    public int to(){return to;}
    public int kind(){return kind;}
    public int opening(){return opening;}
    public int paid(){return paid;}
    public int toll(){return toll;}
    public int wages(){return wages;}
    public int loot(){return loot;}
    public int received(){return received;}
    public int closing(){return closing;}
    public int port(){return port;}
    public boolean settled(){return port>=0;}
    public boolean trade(){return kind>=TRADE&&kind<PATROL;}
    public int change(){return settled()?closing-opening:0;}
    /** Includes any unrelated income or spending that actually changed the wallet. */
    public long other(){return settled()?(long)change()+paid+toll+wages-loot-received:0;}

    void payCrew(int silver){if(!settled())wages+=silver;}
    void passage(int silver){if(!settled())toll+=silver;}
    void capture(int silver){if(!settled())loot+=silver;}
    void close(int site,int silver,int balance){
        if(settled())return;
        port=site;received=silver;closing=balance;
    }
    public String summary(){
        return !settled()?"":"本航现银从 "+opening+" 银到 "+closing+" 银（"+(change()>0?"+":"")+change()+" 银）";
    }
    boolean valid(int trips,int start,int goal,int mode,boolean sailing,TradeReceipt.Sea cargo){
        if(trip<1||trip!=trips||!Naval.port(from)||!Naval.port(to)||from==to||kind<PASSAGE||kind>CARRY||
            opening<0||paid<0||paid>opening||wages<0||received<0||loot<0||loot>41||
            toll<0||toll>42||toll>0&&(kind==PASSAGE||kind==PATROL||loot>0))return false;
        if(trade()||kind==CARRY){
            if(cargo==null||cargo.trip()!=trip||cargo.from()!=from||cargo.to()!=to||
                (trade()?kind!=TRADE+cargo.item()||paid!=cargo.cost()||!cargo.priced():paid!=0)||
                received>cargo.revenue()||kind==CARRY&&received>0)return false;
        }else if((kind==PASSAGE?paid<4||paid>128:paid!=0)||received>(kind==CONVOY?160:0))return false;
        return sailing?closing==-1&&port==-1&&received==0&&from==start&&to==goal&&kind==mode:
            closing>=0&&(port==to||port==from&&received==0);
    }
}

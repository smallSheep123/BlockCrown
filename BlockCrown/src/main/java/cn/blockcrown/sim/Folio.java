package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.S;
import static cn.blockcrown.sim.WarCouncil.week;
import static cn.blockcrown.sim.Compact.has;

/** Short-lived view builder. Retain none of this data in the server save. */
final class Folio {
    final int node,edition;
    final String title;
    String sub;
    int place,side,actor;
    final List<String> body=new ArrayList<>();
    final List<Stories.Option> orders=new ArrayList<>();
    Folio(int id,int rev,String title,String heading,int site,int faction,int speaker){
        node=id;edition=rev;this.title=title;sub=heading;place=site;side=faction;actor=speaker;
    }
    Folio line(String text){if(text!=null&&!text.isBlank())body.add(text);return this;}
    Folio add(int action,String label,String detail,String reason){
        orders.add(option(node,edition,action,label,detail,reason));return this;
    }
    Folio add(int action,String label,String detail){return add(action,label,detail,"");}
    Sheet sheet(){
        return new Sheet(title,sub,body.toArray(String[]::new),place,side,actor,orders.toArray(Stories.Option[]::new));
    }
    static String site(Campaign c,int i){
        return i<0||i>=c.sites.size()?"未定":c.sites.get(i).name;
    }
    static String officer(Campaign c,int side){
        int hero=c.war.nations[side].ruler;
        return hero<0?(side==CROWN?c.career.rank==7?"君主":"义军":side==5?"行会代理":"临时执政"):LORDS[hero];
    }
    static String delay(Campaign c,int day){return day<=c.day()?"":"还需 "+(day-c.day())+" 天";}
    static boolean witness(Campaign c,int site,int... sides){
        if(here(c,site))return true;
        if(c.career.rank>=5)for(int side:sides)if(c.career.realm==side)return true;
        return false;
    }
    static String tenths(int score){return score/10+"."+Math.abs(score%10);}
    static void reply(Campaign c,int side,int site,String title,String text){
        c.compact.news(c,side,site,title,text);
        c.note(RanksTalk.plus(title,text));
    }
}

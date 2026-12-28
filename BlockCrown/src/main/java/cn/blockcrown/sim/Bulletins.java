package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;

/** An occurrence and the day on which the player could have heard it are separate.
 * Rerouting an army or switching allegiance cannot retrospectively reveal a dispatch. */
public final class Bulletins {
    static final int LIMIT=48;
    Dispatches dispatches=new Dispatches();
    private static final class Letter {
        int serial,day,arrives,side,site;
        String title,text,polity;
        boolean ordinary;
    }
    private int serial;
    private List<Letter> mail=new ArrayList<>();

    void post(Campaign c,int side,int site,String title,String text){
        post(c,side,site,title,text,-1,false,false);
    }
    private static boolean neighbor(Campaign c,int source,int home,int visiting){
        return source>=0&&(home>=0&&c.war.adjacent(c,home,source)||
            visiting>=0&&c.war.adjacent(c,visiting,source));
    }
    void post(Campaign c,int side,int site,String title,String text,int other,boolean seen,boolean ordinary){
        if(title==null||text==null||title.isBlank()||text.isBlank())return;
        if(site<0||site>=c.sites.size())site=-1;
        if(side<0||side>Dominion.CROWN)side=-1;
        if(!mail.isEmpty()){
            Letter recent=mail.get(0);
            if(recent.day==c.day()&&recent.side==side&&recent.site==site&&
                recent.title.equals(title)&&recent.text.equals(text))return;
        }
        Letter l=new Letter();
        l.serial=++serial;l.day=c.day();l.side=side;l.site=site;
        if(side==Dominion.CROWN&&site<0)l.polity=c.country(side);
        int home=c.career.realm;
        int visiting=c.here>=0?c.sites.get(c.here).faction:-1;
        l.ordinary=ordinary;
        boolean firsthand=seen||side<0||here(c,site)||side==home||side==visiting||
            other>=0&&(other==home||other==visiting);
        boolean neighbor=!firsthand&&(neighbor(c,side,home,visiting)||neighbor(c,other,home,visiting));
        l.arrives=l.day+(firsthand?0:neighbor?2:5);
        l.title=title;l.text=text;
        mail.add(0,l);
        if(mail.size()>LIMIT){
            int oldest=mail.size()-1;
            for(int i=oldest;i>=0;i--)if(mail.get(i).ordinary){oldest=i;break;}
            mail.remove(oldest);
        }
    }
    String replyToday(Campaign c,int site,String title){
        for(Letter l:mail)if(l.day==c.day()&&l.arrives<=l.day&&l.site==site&&title.equals(l.title))return l.text;
        return "";
    }
    String latest(Campaign c,int side){
        for(Letter l:mail)if(l.arrives<=c.day()&&(side<0||l.side==side||l.side<0))return RanksTalk.plus(l.title,l.text);
        return "";
    }
    void list(Campaign c,List<Entry> out){
        for(Letter l:mail)if(l.arrives<=c.day()){
            out.add(new Entry(1000+l.serial,l.title,"第 "+l.day+" 日",l.side,false));
        }
    }
    Sheet page(Campaign c,int id){
        for(Letter l:mail)if(l.serial==id-1000&&l.arrives<=c.day()){
            String from=l.site>=0?c.sites.get(l.site).name:l.polity!=null?l.polity:l.side>=0?nation(l.side):"八国";
            String date="第 "+l.day+" 日，来自"+from;
            String delay=l.arrives==l.day?"当日获悉":"驿报于第 "+l.arrives+" 日抵达";
            return new Sheet(l.title,date,paragraphs(l.text,delay),l.site,l.side,-1,NONE);
        }
        return null;
    }
    private static String[] paragraphs(String text,String delay){
        String[] lines=text.split("\n");
        String[] parts=java.util.Arrays.copyOf(lines,lines.length+1);
        parts[lines.length]=delay;
        return parts;
    }
    boolean valid(Campaign c){
        if(dispatches==null||!dispatches.valid(c)||mail==null||mail.size()>LIMIT||serial<0||serial>Integer.MAX_VALUE-1000)return false;
        int last=serial+1;
        for(Letter l:mail){
            if(l==null||l.serial<=0||l.serial>=last||l.day<1||l.day>c.day()||
               l.arrives<l.day||l.arrives-l.day>5||l.side< -1||l.side>8||
               l.site< -1||l.site>=c.sites.size()||l.title==null||l.text==null||
               l.title.length()>110||l.text.length()>260||
               l.polity!=null&&(l.side!=Dominion.CROWN||l.polity.length()>12))return false;
            last=l.serial;
        }
        return true;
    }
}

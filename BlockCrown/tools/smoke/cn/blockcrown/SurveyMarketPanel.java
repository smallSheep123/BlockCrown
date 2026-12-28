package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import java.util.Comparator;
import java.util.List;

import static cn.blockcrown.SurveyChapters.Box;
import static cn.blockcrown.SurveyChapters.check;
import static cn.blockcrown.SurveyChapters.tab;
import static cn.blockcrown.SurveyFaces.read;

/** Read the actual market card and its current controls. No synthetic layout. */
final class SurveyMarketPanel {
    private SurveyMarketPanel(){}

    static boolean painted(CampaignScreen s){
        return read(s,"panel")!=null&&!((List<?>)read(s,"actions")).isEmpty();
    }

    static Box bounds(CampaignScreen s){
        var panel=new Box(read(s,"panel"));
        check(new Box(0,0,s.width,s.height).contains(panel),"off-screen panel "+panel);
        return panel;
    }

    static boolean enterprise(CampaignScreen s){
        return header(s,"CampaignScreen","商行",false,true);
    }

    static boolean harbour(CampaignScreen s){
        return header(s,"CampaignScreen","海务",false,false);
    }

    static boolean leaveEnterprise(CampaignScreen s){
        // The global market tab bears the same label as the in-book return
        // button. Anchor on the unique supply control on this exact card.
        return header(s,"EnterpriseBook","军需",true,true);
    }

    private static boolean active(CampaignScreen s,String book){
        return (boolean)read(read(s,book),"open");
    }

    // The existing one-frame reader matches the complete painted label to
    // exactly one live action. Wait for that frame before advancing the test.
    private static boolean header(CampaignScreen s,String owner,String original,boolean back,boolean land){
        var label=SurveyCopy.text(owner,original);
        check(tab(s,"TRADE")&&active(s,"enterprise")==back&&!active(s,"harbour"),
            "wrong market page before "+label);
        var button=SurveyChapters.battleButton(s,(Campaign)read(s,"c"),label);
        if(button==null)return false;
        var panel=bounds(s);
        check(panel.contains(button)&&button.y()+button.h()<=panel.y()+21,
            "not a market header "+label+" "+button+" in "+panel);
        if(back){
            var supply=button;
            var adjacent=((List<?>)read(s,"actions")).stream().map(a->new Box(read(a,"box")))
                .filter(b->panel.contains(b)&&b.y()==supply.y()&&b.x()>=supply.x()+supply.w())
                .sorted(Comparator.comparingInt(Box::x)).toList();
            check(adjacent.size()==2&&adjacent.get(0).w()>adjacent.get(1).w()
                &&!adjacent.get(0).overlaps(adjacent.get(1)),"missing return or close control "+adjacent);
            button=adjacent.get(0);
        }
        button.hit(s);
        check(tab(s,"TRADE")&&active(s,"enterprise")==(!back&&land)&&active(s,"harbour")==(!back&&!land),
            "wrong market page after "+label);
        return true;
    }
}

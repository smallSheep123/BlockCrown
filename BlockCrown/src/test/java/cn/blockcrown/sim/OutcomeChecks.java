package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.PersonStoryChecks.*;
import static cn.blockcrown.sim.StoryVariants.*;

/** Outcomes decided after a signature must be identical in the toast,
 * chronicle, conversation and a later re-read, even after a change of regime. */
public final class OutcomeChecks {
    private static int checks,loads,verdicts;
    private static void need(boolean ok,String detail){
        checks++;
        if(!ok)throw new AssertionError(detail);
    }
    private static Campaign saved(Campaign c){loads++;return reload(c);}
    private static Campaign receipt(Campaign c,int k,int act,String expected,boolean settled){
        verdicts++;
        int choice=c.stories.choice(k,act);
        int bits=c.stories.context(c,k,act);
        String line=c.stories.lastReply(k);
        String where=k+"/"+act+"/"+choice+" bits="+bits+" "+line;
        need(has(bits,SETTLED)==settled,where);
        need(line.equals(expected),where);
        need(c.stories.page(c,k).speech().equals(line),where+" conversation "+c.stories.page(c,k).speech());
        need(c.chronicle.pages.stream().anyMatch(e->e.detail.equals(line)),where+" chronicle");
        c=saved(c);
        String history=c.stories.page(c,k).history()[act-1];
        need(history.contains(line),where+" page "+history);
        int side=(k-8)/2;
        int before=c.war.nations[side].ruler;
        c.compact.ruler(c,side,before^1);
        pass(c,5*PER_DAY);
        c=saved(c);
        need(line.equals(c.stories.lastReply(k)),where+" changed after coronation");
        need(history.equals(c.stories.page(c,k).history()[act-1]),where+" rewritten chapter");
        need(c.chronicle.pages.stream().anyMatch(e->e.detail.equals(line)),where+" lost entry");
        return c;
    }
    private static void election(){
        for(boolean defeated:new boolean[]{false,true}){
            Campaign c=prior(10,3,1);
            if(defeated)c.war.repulsed(c,c.sites.get(15),lord(c,2));
            need((c.war.losses(c,1)>c.war.wins(c,1))==defeated,"rounds in office");
            c=play(c,10,3,1,true);
            need(c.war.nations[1].ruler==(defeated?2:3),"election did not follow losses");
            receipt(c,10,3,defeated?
                variantLine("三个地方跑下来，嗓子都喊哑了。……真选上了？票箱开了三遍，还是我。行，明天我去拿钥匙。"):
                story("G1 灰帆·莫德/3/1/结果","三个地方跑下来，嗓子都喊哑了。输了就输了，有什么丢人的？连票箱都不敢开，那才丢人。"),defeated);
        }
    }
    private static void pretender(){
        for(int authority:new int[]{49,50,75}){
            Campaign c=prior(15,2,2);
            c.war.nations[3].authority=authority;
            c=play(c,15,2,2,true);
            boolean won=authority<50;
            need(c.war.nations[3].ruler==(won?7:6),"coup authority "+authority);
            String before=story("G3 老狮·格兰/2/2/结果","我还没点头，你们倒先拔了刀。真闹起来，我先护着城里百姓，谁也不许动他们。");
            receipt(c,15,2,before+(won?
                variantLine("……冠都塞我手里了，还能怎么着？别喊，城里人还睡着呢。"):
                variantLine("没闹成也好。那几个动刀的得连夜走，我去送送。")),true);
        }
    }
    private static void crown(Campaign c){
        c.career.realm=CROWN;
        c.sites.get(4).faction=CROWN;
        c.sites.get(4).lord=HOLDER;
    }
    private static void retainers(){
        for(int k:new int[]{10,19})for(boolean established:new boolean[]{false,true}){
            Campaign c=prior(k,3,3);
            int id=k-8,side=id/2;
            if(established)crown(c);
            need(lord(c,id).faction==side,"missing admiral or treasurer");
            c=play(c,k,3,3,true);
            need(lord(c,id).faction==(established?CROWN:side),"actual allegiance "+k);
            need(Compact.has(c.compact.decrees.pledged,id)!=established,"retainer before a crown "+k);
            String word=established?(k==10?
                story("G1 灰帆·莫德/3/3/结果","船我带来了，河誓的旗叠好留在码头了。丑话说在前头，哪天你也锁了票箱，我照样走。"):
                story("G5 老陶·安瑟/3/3/结果","行，账册我抱着，家当不要了。丑话说在前头，到了你那儿，我头一个查的就是你的账。")):(k==10?
                variantLine("行，我跟你。可你还没自己的旗，船先停在双桅镇。哪天你立了旗，捎个话，我当天就起锚。"):
                variantLine("行，哪天你立了门户，叫人来接我。账册我先抱着。丑话说在前头，我头一个查的就是你的账。"));
            c=receipt(c,k,3,word,!established);
            String old=c.stories.lastReply(k);
            if(!established)crown(c);
            CourtActs.acceptRetainers(c);
            c=saved(c);
            need(lord(c,id).faction==CROWN&&!Compact.has(c.compact.decrees.pledged,id),"pledge never called "+k);
            need(c.stories.lastReply(k).equals(old),"new realm rewrote old vow "+k);
        }
    }
    private static void veterans(){
        for(int room:new int[]{0,1,4}){
            Campaign c=prior(15,3,3);
            c.troops[0]+=c.limit()-c.company.occupied(c)-room;
            int old=c.count();
            c=play(c,15,3,3,true);
            need(c.count()==old+Math.min(3,room),"lost veterans "+room+" "+old+" -> "+c.count());
            receipt(c,15,3,room==0?
                variantLine("剑挂墙上，锅我带走，用惯了。弟兄们也各回各家，别去叫他们了。"):
                story("G3 老狮·格兰/3/3/结果","剑挂墙上，锅我带走，用惯了。有几个弟兄想跟你，让他们吃饱，别叫他们白白送命。"),room==0);
        }
    }
    private static void lostLand(){
        for(int k:new int[]{9,10,15,19,23})for(boolean flag:new boolean[]{false,true}){
            Campaign c=world();
            int id=k-8,side=id/2;
            if(flag)crown(c);
            for(var site:c.sites)if(site.faction==side){site.faction=side^1;site.lord=-1;}
            need(c.domain.lands(c,side)==0,"test exile");
            int n=k==10||k==19?3:2;
            Stories.Progress p=new Stories.Progress();
            CourtActs.finish(c,id,3,n,p);
            int mask=p.variant(3);
            String reply=StoryVariants.chapter(k,3,mask).answers()[n-1].reply();
            if(n==2){
                need(reply.equals(variantLine("好，我应下了。可眼下连张椅子都没有，等回了家再说。")),"exile promise "+k+" "+reply);
                need(c.domain.lands(c,side)==0,"conversation restored lost town "+k);
            }else{
                need((lord(c,id).faction==CROWN)==flag,"arrived after court lost its land "+k);
                need(Compact.has(c.compact.decrees.pledged,id)!=flag,"promise while exiled "+k);
                need(has(mask,SETTLED)!=flag,"no pledge reply while exiled "+k);
            }
        }
    }
    private static void corrupt(){
        need(!canSettle(0,3,1,SETTLED),"unexpected companion receipt");
        need(!canSettle(10,3,3,SETTLED),"admiral's election and pledge confused");
        need(!canSettle(10,3,1,SETTLED|THIRD),"admiral's promise while elected");
        need(!canSettle(15,2,2,SETTLED|FIRST),"coup by reigning duke");
        for(int bells=0;bells<4;bells++)for(int n=2;n<=3;n++)
            need(canSettle(15,3,n,SETTLED|(bells<<2)),"lost bell variant");
    }
    public static void main(String[] args)throws Exception{
        gson();election();pretender();retainers();veterans();lostLand();corrupt();
        System.out.println("OUTCOME_CHECKS_OK verdicts="+verdicts+" reloads="+loads+" checks="+checks);
    }
}

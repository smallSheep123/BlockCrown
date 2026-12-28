package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Dominion;
import net.minecraft.client.gui.GuiGraphics;

import static cn.blockcrown.sim.Tourney.*;

/** Local sign-up, wager receipt and the rolling calendar share a single leaf. */
final class TourneyBook {
    private static final int INK=0xff392616,DIM=0xff774626,GREEN=0xff344e2a,BAD=0xff822f22;
    private final CampaignScreen page;
    private final net.minecraft.world.item.ItemStack sword=net.minecraft.world.item.Items.IRON_SWORD.getDefaultInstance();
    private boolean calendar;
    private int sheet;
    private final int[] ordered=new int[64];
    TourneyBook(CampaignScreen b){page=b;}
    private void line(GuiGraphics g,String words,int x,int y,int w,int ink){
        page.text(g,page.fit(words,w),x,y,ink);
        if(page.measure(words)>w)page.info(x,y,w,10,words);
    }
    private void pair(GuiGraphics g,int x,int y,int w,String subject,String value,int color){
        int span=Math.min(page.measure(value),w/2);
        line(g,subject,x,y,w-span-8,INK);
        line(g,value,x+w-span,y,span,color);
    }
    private void act(GuiGraphics g,Campaign c,int x,int y,int w,String label,int action,String hint){
        var t=c.tourney;
        String stop=t.blocked(c,action);
        if(stop.isEmpty()){
            int token=t.packet(c,action==LEAVE?t.host():c.here);
            page.button(g,x,y,w,17,label,true,hint,()->Net.send("tourney",action,token));
        }else{
            g.fill(x,y,x+w,y+17,0x24573319);
            page.middle(g,page.fit(label,w-3),x+w/2,y+3,DIM);
            if(page.link(x,y,w,17,()->{}))page.tip(stop);
        }
    }
    void draw(GuiGraphics g,Campaign c,int x,int y,int w,int h){
        var t=c.tourney;
        g.fill(x+2,y+3,x+w+3,y+h+3,0x75352418);
        g.fill(x,y,x+w,y+h,0xffad8a50);
        Heraldries.vellum(g,x+1,y+1,w-2,h-2);
        Heraldries.wood(g,x+1,y+1,w-2,23);
        x+=8;w-=16;y+=4;h-=8;
        int end=y+h,centre=x+w/2;
        boolean local=town(c.here);
        String where=local?c.sites.get(c.here).name:"各地";
        String heading=calendar?"各城赛程":where+"大会";
        int sw=page.measure(heading)/2+14;
        page.middle(g,heading,centre,y+3,0xffffd989);
        Heraldries.shine(g,centre-sw,y+8,3,0xffc39554);
        Heraldries.shine(g,centre+sw,y+8,3,0xffc39554);
        page.button(g,x,y,53,16,"演武",false,"返回演武场",()->page.showPage(CampaignScreen.SCHOOL));
        page.button(g,x+w-57,y,57,16,calendar?"会场":"赛程",calendar,"各城大会日期与前往路线",()->calendar=!calendar);
        g.fill(x,y+19,x+w,y+20,0x7a774728);
        if(calendar){dates(g,c,x,y+23,w,end);return;}
        boolean entered=t.host()>=0,here=entered&&t.host()==c.here;
        int host=entered?t.host():c.here;
        String date=entered?"第 "+(t.first(c,host)+DAYS-1)+" 日闭幕":local?t.hint(c,c.here):"到开赛城镇后可报名";
        pair(g,x,y+25,w,date,"现银 "+c.gold+" 银",INK);
        int wins=t.wins(c,host),row=y+39;
        for(int i=0;i<3;i++){
            int left=x+w*i/3,span=w*(i+1)/3-w*i/3-2;
            boolean next=entered&&t.round()==i,done=wins>i;
            g.fill(left,row,left+span,row+19,next?0xff495637:done?0x484c652d:0x1b674629);
            page.middle(g,page.fit((done?"胜  ":"")+roundName(i),span-4),left+span/2,row+5,next?0xffffe5ad:done?GREEN:INK);
        }
        boolean champion=local&&t.wins(c,c.here)==3;
        int controls=end-53,info=y+61,step=Math.max(10,Math.min(15,(controls-info)/3));
        String why=t.blocked(c,here?ENTER:JOIN);
        if(entered&&!here){
            pair(g,x,info,w,"报名地点",c.sites.get(host).name,GREEN);
            pair(g,x,info+step,w,"下轮",roundName(t.round()),INK);
            line(g,"请在闭幕前赶回。弃赛不退报名费和押金。",x,info+2*step,w,BAD);
        }else if(here){
            pair(g,x,info,w,"本轮对手",t.rival(c,host,t.round()),INK);
            pair(g,x,info+step,w,t.bet()==0?"可不下注，直接上场":"本轮已押 "+t.bet()+" 银",
                    t.bet()==0?"仅可押自己一次":"胜后领回 "+(t.bet()*2)+" 银",GREEN);
            line(g,!why.isEmpty()?why:t.bet()>0?"已含押金。败北、超时或退场都不退押金。":
                "获胜领回双倍押金。超时或退场判负。",x,info+2*step,w,why.isEmpty()?DIM:BAD);
        }else{
            pair(g,x,info,w,champion?"本届冠军":"报名费",champion?c.playerName:FEE+" 银",champion?GREEN:INK);
            pair(g,x,info+step,w,"冠军赏银",PRIZE+" 银",GREEN);
            pair(g,x,info+2*step,w,"夺冠声望","+"+FAME+" 点",GREEN);
        }
        if(h>=177)line(g,"每 "+PERIOD+" 日一届，连开 "+DAYS+" 日。每城每届限报一次。",x,y+103,w,DIM);
        if(h>=202&&town(host))card(g,c,x,y+113,w,controls-y-119,host);
        else if(h>=202)line(g,"点右上角的赛程，选择要去的城镇。",x,y+115,w,INK);
        if(here){
            int half=(w-3)/2,small=wager(SMALL),large=wager(LARGE);
            act(g,c,x,controls,half,"押 "+small+" 银",SMALL,"本轮付 "+small+" 银，胜后领回 "+(2*small)+" 银，败则不退。");
            act(g,c,x+half+3,controls,half,"押 "+large+" 银",LARGE,"本轮付 "+large+" 银，胜后领回 "+(2*large)+" 银，败则不退。");
        }else if(entered){
            int id=t.host();
            page.button(g,x,controls,w,17,"前往 "+c.sites.get(id).name,true,"回到已报名的赛场",()->page.go(id));
        }else{
            if(!why.isEmpty()&&!champion&&!why.equals(date))line(g,why,x,controls+3,w,BAD);
            else{
                String who=local?c.country(c.sites.get(host).faction)+"（"+Dominion.owner(c.sites.get(host))+"）":"不动用本队兵马";
                pair(g,x,controls+3,w,who,"累计夺冠 "+t.championships()+" 次",DIM);
            }
        }
        if(here)act(g,c,x,controls+20,w/3-2,"上场",ENTER,"亲自参赛，按 "+ClientEvents.key('M')+" 退场判负。");
        else act(g,c,x,controls+20,w/3-2,"报名",JOIN,"报名扣 "+FEE+" 银，弃赛或过期不退。");
        act(g,c,x+w/3,controls+20,w/3-2,"观赛",WATCH,"场边观赛，按 "+ClientEvents.key('M')+" 返回。");
        if(entered)act(g,c,x+w*2/3,controls+20,w/3,"弃赛",LEAVE,"立即退出本届，不退报名费与押金");
        else page.button(g,x+w*2/3,controls+20,w/3,17,"地图",false,"返回大地图",()->page.showPage(CampaignScreen.MAP));
        line(g,t.lastHost()<0?"比武借用剑盾和马枪，不折损本队兵马。":t.result(c),x,end-12,w,GREEN);
    }
    private void card(GuiGraphics g,Campaign c,int x,int y,int w,int h,int host){
        int side=c.sites.get(host).faction;
        g.fill(x,y,x+w,y+h,0x185c3d27);
        g.fill(x,y,x+w,y+1,0x81644328);
        g.fill(x,y+h-1,x+w,y+h,0x81644328);
        int size=Math.max(13,Math.min(44,h-15));
        int mid=y+h/2;
        for(int i=0;i<3;i++){
            int left=x+w*i/3,span=w*(i+1)/3-w*i/3;
            if(i>0)g.fill(left, y+4,left+1,y+h-4,0x72644328);
            int cx=left+span/2;
            if(h>=54){
                int by=mid-(h>=88?14:7);
                if(i==0){
                    float scale=size/18f;
                    g.pose().pushPose();g.pose().translate(cx-8*scale,by-8*scale,0);
                    g.pose().scale(scale,scale,1);
                    g.renderItem(sword,0,0);
                    g.pose().popPose();
                }else if(i==1)Heraldries.party(g,cx,by,2,side,size);
                else Heraldries.shield(g,cx,by,side,size);
            }
            String label=c.tourney.rival(c,host,i);
            int textY=h<54?mid-5:y+h-(h>=88?33:15);
            page.middle(g,page.fit(label,span-6),cx,textY,INK);
            if(h>=88)page.middle(g,page.fit(i==1?ClientEvents.key('R')+" 架枪  120 秒":"剑盾  90 秒",span-7),cx,textY+15,DIM);
        }
    }
    private void dates(GuiGraphics g,Campaign c,int x,int y,int w,int end){
        var t=c.tourney;
        int n=0;
        for(int id=0;id<c.sites.size();id++)if(town(id)){
            int k=n++;
            int wait=t.waitDays(c,id);
            while(k>0&&t.waitDays(c,ordered[k-1])>wait){ordered[k]=ordered[k-1];k--;}
            ordered[k]=id;
        }
        int count=Math.max(1,(end-y-24)/21),pages=Math.max(1,(n+count-1)/count);
        if(sheet>=pages)sheet=0;
        for(int i=0;i<count&&sheet*count+i<n;i++){
            int id=ordered[sheet*count+i],yy=y+i*21;
            if(i%2==0)g.fill(x,yy,x+w,yy+20,0x17674321);
            boolean own=id==t.host();
            Heraldries.shield(g,x+10,yy+10,c.sites.get(id).faction,17);
            int nameWidth=Math.max(w/3,Math.min(116,w*2/5));
            line(g,c.sites.get(id).name,x+22,yy+5,nameWidth-23,own?GREEN:INK);
            line(g,t.hint(c,id),x+nameWidth,yy+5,w-nameWidth-57,t.open(c,id)?GREEN:DIM);
            boolean here=id==c.here;
            page.button(g,x+w-50,yy+1,50,17,here?"会场":"前往",here,c.country(c.sites.get(id).faction),
                    ()->{calendar=false;if(!here)page.go(id);});
        }
        page.button(g,x,end-19,56,17,"上一页",false,"按开赛日排序",()->sheet=(sheet+pages-1)%pages);
        page.button(g,x+w-56,end-19,56,17,"下一页",false,"按开赛日排序",()->sheet=(sheet+1)%pages);
        page.middle(g,(sheet+1)+" / "+pages,x+w/2,end-15,INK);
    }
}

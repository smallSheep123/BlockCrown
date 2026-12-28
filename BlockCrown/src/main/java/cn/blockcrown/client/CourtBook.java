package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.Soldier;
import cn.blockcrown.sim.*;
import net.minecraft.client.gui.GuiGraphics;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;

/** Interactive orders, military register and realm ledger. The client submits decisions, never results. */
final class CourtBook {
    private static final int INK=0xff3c2b1d,MUTED=0xff755535,RED=0xff852e24,DARK=0xff30241c,
        GOLD=0xffedc678,CREAM=0xffffedc1,GREEN=0xff2e5739;
    private final CampaignScreen book;
    private final CouncilBook council;
    private final CareerBook career;
    private final RoadBook roads;
    private final GovernorBook governor;
    private final SiegeBook engines=new SiegeBook();
    private GuiGraphics g;
    private Campaign c;
    private Career life;
    private Dominion d;
    private int x,y,w,h,base,end,rolePage,landPage,folio,roster,warPage,land=-1;
    private int journalLeaf,journalIndex=-1;
    private String journalTitle;
    private boolean small;
    private int beforeCouncil;
    private int grade=1;
    private boolean fromService;
    private Campaign indexed;
    private java.util.List<ServicePath.Meter> promotion=java.util.List.of();
    private String revenue="";
    private Campaign ordersAt;
    private record Order(int site,String blocked){}
    private final Order[] targets=new Order[CROWN];
    private Council.Entry dispatch;
    private java.util.List<Council.Entry> campaigns=java.util.List.of();
    private final Council.Entry[] comrades=new Council.Entry[3];
    private String confirm="";
    CourtBook(CampaignScreen screen){
        book=screen;council=new CouncilBook(screen);governor=new GovernorBook(screen);career=new CareerBook(screen);
        roads=new RoadBook(screen);
    }
    boolean showingService(){return landPage==3&&council.military();}
    void openCareer(Campaign state){
        rolePage=4;confirm="";
        grade=ServicePath.suggested(state);
    }
    private void careerLink(ServicePath.Link link){
        confirm="";
        switch(link.kind()){
            case COUNCIL->servicePage(link.id());
            case CAMP->rolePage=0;
            case OFFICER->{roster=link.id();rolePage=2;}
            case SITE->book.locate(link.id());
            case COMPANY->book.locateParty(link.id());
            case LAND->{landPage=0;book.showPage(CampaignScreen.REALM);}
            case JOURNAL->{rolePage=3;folio=0;journalLeaf=0;}
            case RECORD->book.showPage(CampaignScreen.FIELD_RECORD);
        }
    }
    boolean familyReceipt(){return landPage==3&&council.answeredAtHome();}
    boolean readingRegister(){return landPage==3;}
    boolean repeating(String words){return showingService()&&council.repeated(words);}
    void openCouncil(){openCouncil(false,-1);}
    void governors(int place,int man){
        land=place;landPage=1;confirm="";engines.close();
        governor.open(place,man);
    }
    void openService(){
        if(dispatch!=null)servicePage(dispatch.id());
        else openCouncil(true,-1);
    }
    void affairs(int section,int id){
        if(landPage!=3)beforeCouncil=landPage;
        fromService=false;landPage=3;confirm="";council.target(section,id);book.showPage(7);
    }
    void servicePage(int id){
        if(landPage!=3)beforeCouncil=landPage;
        fromService=true;landPage=3;confirm="";
        if(id<0)council.fronts();
        else council.target(id<300?1:2,id);
        book.showPage(7);
    }
    private void register(){
        if(indexed==c)return;
        indexed=c;dispatch=null;revenue=Payroll.estates(c);
        promotion=life.realm>=0&&life.realm<CROWN&&life.rank>=1&&life.rank<5
            ?ServicePath.read(c,life.rank+1).marks():java.util.List.of();
        java.util.Arrays.fill(comrades,null);
        campaigns=ServicePath.dispatches(c);
        int urgent=c.roll.commission(c);
        if(urgent<0)urgent=c.roll.urgent();
        for(var item:Council.entries(c,2)){
            int id=item.id();
            if(id>=350&&id<350+comrades.length)comrades[id-350]=item;
            if(id==urgent||item.hot()&&(dispatch==null||!dispatch.hot())||
                id==MusterRoll.ERRAND&&dispatch==null)dispatch=item;
        }
    }
    private void openCouncil(boolean service,int faction){
        if(landPage!=3)beforeCouncil=landPage;
        fromService=service;landPage=3;confirm="";
        council.open(service?2:faction>=0?1:0,faction);
        if(service)book.showPage(7);
    }
    private void leaveCouncil(boolean close){
        landPage=beforeCouncil;
        if(close)book.showPage(0);
        else if(fromService)book.showPage(6);
    }
    boolean turnCouncil(double amount){
        if(landPage==1&&governor.active())return governor.turn(amount);
        return landPage==3&&council.turn(amount);
    }
    private void row(String s,int xx,int yy,int width,int c){book.text(g,book.fit(s,width),xx,yy,c);}
    private void center(String s,int xx,int yy,int width,int c){book.middle(g,book.fit(s,width),xx,yy,c);}
    private void action(int x,int y,int w,int h,String label,boolean highlight,String hint,Runnable handler){
        book.button(g,x,y,w,h,label,highlight,hint,handler);
    }
    private int pendingOrder;
    private Campaign beforeService;
    private void direct(String code){
        beforeService=("oath".equals(code)||"release".equals(code))?c:null;
        pendingOrder=switch(code){
            case "release"->MusterRoll.SERVICE;
            case "oath"->MusterRoll.OATH;
            case "grant"->MusterRoll.GRANT;
            case "rebel"->MusterRoll.BANNER;
            case "crown"->220;
            default->0;
        };
        Net.send(code,0,0);
    }
    void received(Campaign state){
        if(pendingOrder==0)return;
        int id=pendingOrder;pendingOrder=0;
        var answer=MusterRoll.answer(beforeService,state,id,0);
        beforeService=null;
        if(answer!=null){
            servicePage(id);council.reply(id,answer);return;
        }
        if(id==MusterRoll.SERVICE)return;
        if(state.roll.urgent()==MusterRoll.RECORD)id=MusterRoll.RECORD;
        var reply=Council.page(state,id);
        if(reply==null||reply.options().length==0)return;
        servicePage(id);
    }
    private void risk(int x,int y,int w,int h,String title,String cmd,String explanation){
        action(x,y,w,h,confirm.equals(cmd)?"确认"+title:title,confirm.equals(cmd),explanation,()->{
            if(confirm.equals(cmd)){direct(cmd);confirm="";}else confirm=cmd;
        });
    }
    private void go(int site){
        if(site<0)return;
        book.showPage(0);Net.send("visit",site,0);
    }
    void draw(GuiGraphics g,Campaign c,int left,int top,int width,int height,boolean military){
        this.g=g;this.c=c;life=c.career;d=c.domain;
        x=left;y=top;w=width;h=height;small=h<225||w<375;
        if(!military||rolePage!=0)roads.close();
        if(!military&&landPage==3){
            council.draw(g,c,x,y,w,h,fromService,()->leaveCouncil(false),()->leaveCouncil(true));
            return;
        }
        if(military){
            register();
            if(rolePage==1&&life.story==0)rolePage=0;
        }
        int page=military?rolePage:landPage;
        g.fill(x+2,y+2,x+w+3,y+h+3,0x6324190f);
        g.fill(x,y,x+w,y+h,0xff967347);
        Heraldries.vellum(g,x+1,y+1,w-2,h-2);
        Heraldries.wood(g,x+1,y+1,w-2,21);
        Heraldries.shield(g,x+13,y+11,life.realm,18);
        String rank=life.rebel()?life.position():life.allegiance(c)+" "+life.position();
        String fame="声望 "+c.renown,funds="余银 "+c.gold+" 银";
        int story=military?(w<380?53:69):0,room=w-55-story;
        int cashWidth=Math.min(room*2/5,book.measure(funds)),fameWidth=Math.min(room/3,book.measure(fame));
        int leftWidth=room-cashWidth-fameWidth-12;
        row(book.measure(rank)>leftWidth?life.position():rank,x+27,y+6,leftWidth,GOLD);
        row(fame,x+33+leftWidth,y+6,fameWidth,CREAM);
        row(funds,x+27+room-cashWidth,y+6,cashWidth,CREAM);
        book.info(x+27,y+3,room,16,rank,fame+" 点，"+funds,"声望可扩大编制，也是晋升和受封条件。","威望可用于调兵，与声望分开计算。");
        if(military)action(x+w-story-23,y+4,story,15,"军旅故事",dispatch!=null,
            dispatch==null?"按 U 打开议事簿，查看军旅":"军旅「"+dispatch.title()+"」，"+dispatch.status(),this::openService);
        action(x+w-20,y+4,16,15,"×",false,"收起",()->{roads.close();book.showPage(0);});
        if(military&&rolePage==0&&roads.draw(g,c,x+7,y+25,w-14,h-31))return;
        if(!military&&landPage==1&&governor.active()){
            governor.draw(g,c,x+7,y+25,w-14,h-31);return;
        }
        String[] sections=military?new String[]{"军籍","军阶",life.story>0?"旧信待答":"军旅名册","领主名册","军旅年表"}:
                new String[]{"驻地与围城","封地治理","诸国战况"};
        int last=military?0:w<410?54:76;
        int cell=(w-14-last)/sections.length;
        for(int i=0;i<sections.length;i++){
            int id=!military||i==0?i:i==1?4:i-1;
            boolean register=military&&id==1&&life.story==0;
            action(x+7+i*cell,y+25,cell-1,16,sections[i],page==id,
                register?"按 U 进入军旅名册，查看军阶、指挥权限与往事":id==4?"晋升条件、军饷、赏赐和军令":null,()->{
                if(register){servicePage(MusterRoll.SERVICE);return;}
                engines.close();
                if(id==4){openCareer(c);return;}
                if(military){rolePage=id;folio=0;journalLeaf=0;}else landPage=id;
                confirm="";
            });
            if(military&&id==1&&life.story>0)Heraldries.shine(g,x+10+i*cell,y+32,2,GOLD);
        }
        if(!military){
            int start=x+7+sections.length*cell;
            boolean hot=Council.attention(c);
            action(start,y+25,x+w-8-start,16,"天下",hot,"按 U 查看"+String.join("、",cn.blockcrown.sim.Council.TABS),this::openCouncil);
            if(hot)Heraldries.shine(g,start+6,y+32,2,GOLD);
        }
        base=y+46;end=y+h-6;
        if(military){
            switch(page){
                case 0->service();case 1->letter();case 2->nobles();
                case 4->career.draw(g,c,x+8,base,w-16,end-base,grade,n->grade=n,this::careerLink);
                default->journal();
            }
        }else{
            switch(page){case 0->camp();case 1->estate();default->powers();}
        }
    }
    private static final String GRANT="在本国聚落受封，须为将军且声望满 40 点，另须获许封地、君主交情满 12 点或捐军费 720 银。";
    private static final String REGRANT="失地封臣可在本国聚落申请复封，补领印契须 120 银。";
    private static final String CROWN_RULES="自立须有一镇一村、28 日粮饷，以及声望 60 点（或声望 40 点且持银 1200 银）。"+
        "另须与领主决裂、封地遭弃守或公开 4 份抄本。受让、夺位、推举另议。";
    private void banner(int left,int top,int width){
        action(left,top,width,17,"举义",false,"老兵以上，或自由身历战三场，可在军旅簿选择如何举旗",()->direct("rebel"));
    }
    private void comrades(int top,int height){
        for(int i=0;i<comrades.length;i++){
            var person=comrades[i];
            if(person==null)continue;
            int left=x+8+i*(w-15)/3,right=x+8+(i+1)*(w-15)/3-1;
            String full=person.title()+" "+person.status();
            String compact=person.title()+" "+Cohort.stateName(c.roll.status(i));
            String label=book.measure(full)<=right-left-4?full:compact;
            action(left,top,right-left,height,label,person.hot(),"同期同袍，"+full,()->servicePage(person.id()));
        }
    }
    private void dispatches(int top,int height){
        int left=x+8,right=x+w-8;
        int wounded=c.company.injured(c),captives=c.company.prisoners,missing=Payroll.reserved(c);
        if(wounded+captives+missing>0){
            int width=small?55:74;
            action(right-width,top,width,height,"伤兵俘虏",wounded+missing>0,
                "伤员 "+wounded+" 人，押送俘虏 "+captives+" 人，待救同袍 "+missing+" 人",book::medical);
            right-=width+2;
        }
        for(int i=campaigns.size()-1;i>=0;i--){
            var item=campaigns.get(i);
            int width=small?40:58;
            String title=ServicePath.shortTitle(item);
            action(right-width,top,width,height,title,item.hot(),item.title()+"，"+item.status(),()->servicePage(item.id()));
            if(item.hot())Heraldries.shine(g,right-width+4,top+height/2,2,GOLD);
            right-=width+2;
        }
        if(dispatch!=null){
            int id=dispatch.id();
            String lead=id==MusterRoll.ERRAND?"差事":id==MusterRoll.RECORD?"继续":"待答";
            action(left,top,right-left,height,lead+"："+dispatch.title(),true,
                "军旅「"+dispatch.title()+"」，"+dispatch.status(),()->servicePage(id));
        }else if(life.story>0){
            action(left,top,right-left,height,"军旅名册",false,"查阅军阶、指挥权限与往事",()->servicePage(MusterRoll.SERVICE));
        }else{
            int active=0;
            for(int i=0;i<comrades.length;i++)if(ComradeLook.present(c,i))active++;
            center("同期有 "+active+" 人在队",(left+right)/2,top+(height-10)/2,right-left-4,MUTED);
        }
    }
    private boolean duty(){
        return life.duty>=0&&life.duty<c.parties.size()&&c.parties.get(life.duty).count>0;
    }
    private String orders(){
        if(d.siege>=0)return "围城期间须留营。可在领地簿查看攻城进度。";
        if(life.roads.carrying())return life.roads.summary(c,false);
        if(!c.roll.nextSignal(c).isEmpty())return c.roll.nextSignal(c);
        if(life.attached>=0){
            String lead="跟随"+c.parties.get(life.attached).name+"，可支援 "+life.support(c)+" 人";
            return duty()?dutyTarget()+"，"+lead:lead;
        }
        if(life.realm==FREE){
            if(life.cooldown>c.time)return "离队后须等一日，方可重新投军。";
            if(c.here<0||c.sites.get(c.here).faction>=CROWN)return "前往王国聚落，向当地募兵官报名。";
            return c.sites.get(c.here).name+"属"+FACTIONS[c.sites.get(c.here).faction]+"，可在当地投军";
        }
        if(duty())return life.dispatch+"，敌军 "+c.parties.get(life.duty).count+" 人";
        if(life.wounds>0)return "带伤行军，还需 "+life.wounds+" 日休养";
        if(life.realm==CROWN)return c.roll.tactic(c)+"。封地库存可作军粮";
        if(c.roll.eligible(c))
            return "扎营或回到本国聚落，在军旅簿办理晋升。";
        return preview()+"。"+c.roll.tactic(c);
    }
    private String preview(){
        return "下一道军令为"+(life.nextExpedition()?"远征":"巡防")+"，预计敌军 "+life.nextDetachment()+" 人";
    }
    private String dutyTarget(){
        var target=c.parties.get(life.duty);
        return (target.expedition?"远征目标为":"")+target.name+"，共 "+target.count+" 人";
    }
    private String roadHint(){
        return "本国无战事时，驻军可沿粮道巡防，至少间隔 "+life.patrolInterval()+" 日。远征接战计入攻守。";
    }
    private void patrol(int top,int width,boolean home){
        int left=x+8,right=left+width+1;
        int army=life.appointment(c),target=life.duty;
        var trip=life.roads;
        if(trip.carrying()){
            int site=trip.destination();
            boolean present=c.here==site;
            String tip=trip.summary(c,false);
            int main=present?width:width-Math.min(54,width/3)-2;
            action(left,top,main,17,present?"交粮":"交粮定位",true,tip+(present?"。查看收粮条件":"。只查看，不出发"),()->{
                if(present)roads.inspect(c,RoadDuty.DELIVER);else book.locate(site);
            });
            if(!present)action(left+main+2,top,width-main-2,17,"详情",false,
                    "查看条件、前往目的地或取消送粮",()->roads.inspect(c,RoadDuty.DELIVER));
        }else if(duty()){
            int jump=Math.min(63,width/3);
            String words=life.roadNotice(c);
            String message=words.isEmpty()?"":" "+words;
            if(life.passed(target,c.parties.get(target)))message+=" 已脱离，不会再被这队人拦下。追击可重新接战。";
            if(life.attached>=0){
                int escort=life.attached;
                action(left,top,width-jump-2,17,"随军定位",false,"随军行进，"+life.dispatch+"。离队后可单独追击。"+message,
                    ()->book.locateParty(escort));
            }else action(left,top,width-jump-2,17,"继续军令",true,"出发追击"+dutyTarget()+Career.columnEstimate(c.parties.get(target))+message,()->{
                book.showPage(0);direct("patrol");
            });
            action(left+width-jump,top,jump,17,life.attached>=0?"敌军":"定位",false,"只定位军令目标，不追击。目标为"+dutyTarget()+Career.columnEstimate(c.parties.get(target)),
                ()->book.locateParty(target));
        }else if(life.attached>=0){
            int escort=life.attached;
            action(left,top,width,17,"随军定位",false,"查看所在军团的位置。"+roadHint(),()->book.locateParty(escort));
        }else if(!home){
            int baseCamp=Dominion.closest(c,c.x,c.y,life.realm,false);
            if(baseCamp>=0)action(left,top,width,17,"回营至"+c.sites.get(baseCamp).name,true,
                "前往最近的本国聚落领令",()->go(baseCamp));
            else action(left,top,width,17,"查看战线",false,"本国暂无可领令的驻地",()->servicePage(-1));
        }else if(life.lastDuty==c.day()){
            if(c.waitUntil<0&&c.paused){
                int hours=24-c.hour();
                action(left,top,width,17,"休整至次日",true,"等待 "+hours+" 小时。照常消耗粮饷，途中可能遇敌",()->{
                    book.showPage(0);Net.send("wait",hours,0);
                });
            }else action(left,top,width,17,"返回舆图",false,"今日军令已领，明日可再领令",()->book.showPage(0));
        }else{
            boolean choose=RoadDuty.choices(c)&&roads.optional(c);
            boolean hungry=!choose&&RoadDuty.choices(c)&&roads.hungry(c);
            int main=hungry?width-Math.min(60,width/3)-2:width;
            action(left,top,main,17,"领令出战",true,preview()+life.nextEstimate()+
                (choose?"。查看可选差事与报酬，确认后出发。":"。每日一令，每完成三次军令有一次远征。"),()->{
                    if(choose)roads.inspect(c,RoadDuty.LOCAL);
                    else{book.showPage(0);direct("patrol");}
                });
            if(hungry)action(left+main+2,top,width-main-2,17,"押粮",false,
                    roads.shortage(c),()->roads.inspect(c,RoadDuty.GRAIN));
        }
        if(life.attached>=0)
            action(right,top,width,17,"离开行军队列",false,"驻足并脱离当前军团",()->{direct("stop");book.showPage(0);});
        else if(trip.passedBy(c))
            action(right,top,width,17,"交粮",false,"先到仓前询问",()->{
                int ticket=trip.askToken(c);book.showPage(0);Net.send("road",RoadDuty.ASK,ticket);
            });
        else if(army>=0)
            action(right,top,width,17,"跟随"+c.parties.get(army).name,false,"前往最近的本国军团会合。"+roadHint(),
                ()->{direct("attach");book.showPage(0);});
        else action(right,top,width,17,"查看本国军情",false,"本国军团整补中，查看" + Council.TABS[Council.POLICY] + "与部署",()->servicePage(200+life.realm));
    }
    // Same criteria as the career card. Keep the threshold and the player's
    // actual count in the same column, without capping either at the other.
    private void promotionTable(int left,int top,int width,int step,String rank){
        String goal="升"+Career.RANK[life.rank+1]+"需",actual="已有";
        int edge=book.measure(goal)+6,columns=promotion.size();
        String[] need=new String[columns],have=new String[columns];
        int[] spans=new int[columns];
        int room=width-edge,used=0;
        for(int pass=0;pass<3;pass++){
            used=0;
            for(int i=0;i<columns;i++){
                var m=promotion.get(i);
                String name=m.stat()==ServicePath.Stat.SIEGES&&pass<2?"攻守或远征":m.label();
                String unit=pass==0?m.unit():m.unit().strip();
                need[i]=name+(pass==0?" ":"")+m.need()+unit;
                have[i]=m.have()+unit;
                spans[i]=Math.max(book.measure(need[i]),book.measure(have[i]))+3;
                used+=spans[i];
            }
            if(used<=room)break;
        }
        if(used>room){
            // Spend the unused margins before shortening a number or unit.
            int grow=Math.min(14,used-room);
            left-=grow/2;width+=grow;room+=grow;
        }
        g.fill(left-2,top-1,left+width,top+step-1,0x18815734);
        row(goal,left,top,edge-2,RED);
        row(actual,left,top+step,edge-2,INK);
        book.info(left,top,edge,step*2,rank,"按 U 查看军旅名册",
            "队正可领军围攻。将军起，亲自领兵攻下的聚落归你治理。","随军受主将指挥，攻下的聚落由主将接管。");
        int at=left+edge;
        for(int i=0;i<columns;i++){
            var m=promotion.get(i);
            int w=used<=room?spans[i]+(room-used)/(columns-i):spans[i]*room/used;
            center(need[i],at+w/2,top,w-2,INK);
            center(have[i],at+w/2,top+step,w-2,m.met()?GREEN:RED);
            if(book.over(at,top,w,step*2)){
                String label=m.stat()==ServicePath.Stat.SIEGES?"攻守或远征":m.label();
                book.tip(rank,label+"已有 "+m.have()+m.unit()+"，要求 "+m.need()+m.unit()+
                    (m.met()?"，已达成":"，还差 "+(m.need()-m.have())+m.unit()));
            }
            used-=spans[i];room-=w;at+=w;
        }
    }
    private void service(){
        int half=(w-17)/2,b=end-37,line=small?15:17;
        int rosterY=b-line-3,entryY=rosterY-line-2,room=entryY-base;
        boolean comparing=!promotion.isEmpty();
        if(comparing&&room<40){
            line=12;rosterY=b-line-2;entryY=rosterY-line-1;room=entryY-base;
        }
        boolean feats=room>=(comparing?51:47),arms=room>=69,steps=room>=107;
        int rows=(comparing?4:3)+(feats?1:0)+(arms?1:0),space=room-(steps?28:0);
        int gap=Math.min(18,space/rows),xx=x+12,ww=w-24,yy=base+(space-rows*gap)/2;
        String rank=c.roll.requirement(c),order=orders();
        if(space>=80&&w>=390&&book.measure(rank)<=ww-82){
            Heraldries.stamp(g,life.rank>=6?4:1,life.rank>=6?5:6,x+48,yy+gap*2+4,63);
            xx+=82;ww-=82;
        }
        String merit="军功 "+life.merit,service="历战 "+c.roll.battles+" 场",standing="威望 "+life.influence;
        String income="日领 "+life.stipend(c)+" 银",cost="日付 "+c.wages()+" 银";
        String pay=merit+"，"+service+"，"+standing+"。"+income+"，"+cost;
        String record="亲击 "+life.personalKills+" 人，获胜 "+c.victories+" 场，完成军令 "+life.missions+" 道。忠诚 "+life.loyalty+"/100"+
            (life.debts>0?"，私债 "+life.debts+" 银":"");
        int payWidth=ww;
        if(c.roll.owed()>0){
            String label="欠饷 "+c.roll.owed()+" 银";
            int span=book.measure(label)+9;
            payWidth-=span+4;
            action(xx+ww-span,yy-2,span,Math.min(16,gap+2),label,true,c.roll.payStatus(),()->servicePage(c.roll.paySheet()));
        }
        String[] columns={merit,service,standing,income,cost};
        int used=0;
        for(String value:columns)used+=book.measure(value);
        if(used+16>payWidth){columns=new String[]{merit,standing,income,cost};used-=book.measure(service);}
        if(used+12>payWidth){columns=new String[]{merit,income,cost};used-=book.measure(standing);}
        int cursor=xx,spacing=Math.max(3,(payWidth-used)/(columns.length-1));
        for(String value:columns){
            row(value,cursor,yy,Math.max(0,xx+payWidth-cursor),value.equals(income)?GREEN:INK);
            cursor+=book.measure(value)+spacing;
        }
        String account=c.roll.payStatus()+(life.debts>0?"。"+Payroll.oldDebt(c):"");
        book.info(xx,yy,payWidth,gap,pay,Payroll.remit(c),revenue.isEmpty()?account:revenue, revenue.isEmpty()?Payroll.rations(c):account,record,
            "战役勋绩 "+life.distinctions+" 次，攻守城与远征 "+c.roll.sieges+" 场",life.recordOfArms(),"军功用于晋升。威望可用于调兵，与声望分开计算。");
        yy+=gap;
        if(feats){
            row(record,xx,yy,ww,MUTED);
            book.info(xx,yy,ww,gap,record,life.recordOfArms(),"胜场与军令含自动指挥。亲击与招架只记亲战。");
            yy+=gap;
        }
        if(comparing){
            promotionTable(xx,yy,ww,gap,rank);
            yy+=gap;
        }else{
            row(rank,xx,yy,ww,RED);
            book.info(xx,yy,ww,gap,rank,life.rank==5&&life.realm>=0&&life.realm<CROWN?GRANT:"按 U 查看军旅名册",
                "队正可领军围攻。将军起，亲自领兵攻下的聚落归你治理。","随军受主将指挥，攻下的聚落由主将接管。");
        }
        yy+=gap;
        row(order,xx,yy,ww,GREEN);
        if(book.measure(order)>ww)book.info(xx,yy,ww,gap,order);
        if(arms){
            yy+=gap;
            row(life.recordOfArms(),xx,yy,ww,INK);
            book.info(xx,yy,ww,gap,life.recordOfArms(),"临阵打断攻向友军的兵刃。入伍后获胜，每仗至多加一分军功。");
        }
        if(steps){
            int axis=entryY-22;
            g.fill(x+11,axis,x+w-11,axis+1,0x60815a32);
            int stride=(w-22)/7;
            for(int i=1;i<=7;i++){
                int cx=x+11+(i-1)*stride+stride/2;
                Heraldries.shine(g,cx,axis,i==life.rank?5:3,life.rank>=i?RED:MUTED);
                if(life.rank>=i)Heraldries.shine(g,cx,axis,1,GOLD);
                String label=i==life.rank&&life.rebel()?life.allegiance(c):Career.RANK[i];
                center(label,cx,axis+7,stride-1,i==life.rank?RED:INK);
                book.info(cx-stride/2,axis-5,stride,22,label,MusterRoll.rights(i));
            }
        }
        dispatches(entryY,line);
        comrades(rosterY,line);
        if(d.siege>=0){
            action(x+8,b,half,17,"查看围城",true,"返回领地簿查看攻城进度",()->{landPage=0;book.showPage(7);});
            action(x+9+half,b,half,17,"定位",false,"查看围城地点",()->book.locate(d.siege));
            action(x+8,b+19,w-16,17,"返回舆图",false,"查看围城部队",()->book.showPage(0));
        }else if(life.realm==FREE){
            boolean ready=c.here>=0&&c.sites.get(c.here).faction<CROWN&&c.time>=life.cooldown;
            String nation=ready?"向"+FACTIONS[c.sites.get(c.here).faction]+"报名":"查看投军条件";
            action(x+8,b,w-16,17,nation,ready,"报名后在军旅簿应名",()->{
                if(ready)direct("oath");else servicePage(MusterRoll.SERVICE);
            });
            int gapRight=life.rank>=2||c.roll.battles>=3?72:0;
            action(x+8,b+19,w-16-gapRight,17,"返回舆图，保持自由身",false,"自由行商或率众围攻城镇",()->book.showPage(0));
            if(gapRight>0)banner(x+w-77,b+19,69);
        }else if(life.realm!=CROWN){
            boolean home=c.here>=0&&c.sites.get(c.here).faction==life.realm;
            patrol(b,half,home);
            // Leave the two duty controls in place. Veterans may raise a banner before they own land.
            if(life.rank==6&&d.held(c)>0){
                banner(x+8,b+19,half);
                action(x+9+half,b+19,half,17,"建国",false,CROWN_RULES,()->direct("crown"));
            }else{
                int cell=life.rank>=2?(w-20)/3:half,right=x+9+cell;
                if(life.rank>=5)action(x+8,b+19,cell,17,life.rank==6?"请求复封":"请求授封",true,
                    life.rank==6?REGRANT:GRANT,()->direct("grant"));
                else risk(x+8,b+19,cell,17,"退役","release","保留财物、战绩和部下，解除军籍");
                if(life.rank>=5&&d.held(c)<1)risk(right,b+19,cell,17,"退役","release","保留财物、战绩和部下，解除军籍");
                else if(home&&d.siege<0)action(right,b+19,cell,17,"补给与集市",false,"在本地买卖粮食和物资",()->book.showPage(2));
                else action(right,b+19,cell,17,"回顾经历",false,"回顾军功与选择",()->{rolePage=3;folio=0;journalLeaf=0;});
                if(life.rank>=2)banner(right+cell+1,b+19,w-18-2*cell);
            }
        }else{
            action(x+8,b,half,17,"检视封地",false,"调防、税赋与工事",()->{landPage=1;book.showPage(7);});
            if(life.rank<7)action(x+9+half,b,half,17,"建国",true,CROWN_RULES,()->direct("crown"));
            else action(x+9+half,b,half,17,"接见使团",true,"决定战争与和平",()->{landPage=2;book.showPage(7);});
            int seat=c.compact.decrees.seat(c),home=seat>=0?seat:d.home(c);
            if(home>=0)action(x+8,b+19,w-16,17,seat>=0?"前往王庭":"前往领地",false,"行军至"+c.sites.get(home).name,()->go(home));
            else action(x+8,b+19,w-16,17,"查看战线",false,"查看天下战局",()->servicePage(-1));
        }
    }
    private void letter(){
        String[] page=life.letter(c);
        int cx=x+w/2,indent=small?12:36;
        center("《"+page[0]+"》",cx,base+(small?0:11),w-20,RED);
        int yy=base+(small?16:40);
        if(!small){
            Heraldries.stamp(g,6,5,x+27,base+16,27);
            g.fill(x+indent,base+29,x+w-indent,base+30,0x5d80562b);
        }
        int letterY=yy;
        for(String line:book.lines(page[1],w-indent*2)) {
            if(yy>end-32){
                book.info(x+indent,letterY,w-indent*2,end-letterY-20,page[0],page[1]);
                break;
            }
            row(line,x+indent,yy,w-indent*2,INK);
            yy+=small?12:16;
        }
        if(!small&&end-yy>55){
            row("已作答 "+life.annals+" 封，选择已收入军旅年表",x+indent,end-52,w-2*indent,MUTED);
            Heraldries.shield(g,x+w-indent-17,end-56,life.realm,35);
        }
        final int story=life.story;
        int half=(w-20)/2;
        for(int i=0;i<2;i++){
            int answer=i;
            action(x+9+(half+2)*i,end-20,half,19,page[i+2],false,page[i+2],()->Net.send("reply",story,answer));
        }
    }
    boolean turnJournal(double wheel) {
        if(roads.active())return roads.scroll(wheel);
        if(rolePage==4){grade=Math.max(1,Math.min(7,grade-(int)Math.signum(wheel)));return true;}
        if(rolePage!=3||c==null)return false;
        folio=Math.min(c.chronicle.pages.size()-1,Math.max(0,folio-(int)Math.signum(wheel)));
        return true;
    }
    private void journal(){
        var pages=c.chronicle.pages;
        int n=pages.size();
        if(n==0){center("暂无记事",x+w/2,base+8,w-10,MUTED);return;}
        folio=Math.max(0,Math.min(folio,n-1));
        int left=x+8,split=x+w*37/100,ww=split-left-4,xx=split+8,right=x+w-9-xx;
        int room=end-base,step=small?15:19,
            rows=Math.max(1,(room-21)/step),from=folio/rows*rows;
        g.fill(split,base,split+1,end,0x61805832);
        g.fill(left+4,base+3,left+5,base+Math.min(rows,n-from)*step-4,0x70805832);
        for(int j=0;j<rows&&from+j<n;j++){
            int index=from+j,yy=base+step*j,cy=yy+step/2;
            Chronicle.Entry entry=pages.get(index);
            boolean selected=index==folio;
            boolean hover=book.link(left,yy,ww,step,()->folio=index);
            if(selected)g.fill(left+9,yy,left+ww,yy+step-1,0xff5b3827);
            else if(hover)g.fill(left+9,yy,left+ww,yy+step-1,0x36995627);
            Heraldries.shine(g,left+4,cy,selected?4:2,entry.key>0?RED:MUTED);
            if(selected)Heraldries.shine(g,left+4,cy,1,GOLD);
            row((small?"":"第")+entry.day+"日 "+entry.title,left+12,cy-5,ww-14,selected?CREAM:INK);
        }
        int cell=ww/4;
        action(left,end-16,cell-1,16,"近",false,"最近的记事",()->folio=0);
        action(left+cell,end-16,cell-1,16,"＜",false,"翻向近事",()->folio=Math.max(0,from-rows));
        action(left+cell*2,end-16,cell-1,16,"＞",false,"翻向旧事",()->folio=from+rows<n?from+rows:n-1);
        action(left+cell*3,end-16,ww-cell*3,16,"初",false,"最早的记事",()->folio=n-1);

        var entry=pages.get(folio);
        boolean tight=room<145;
        int header=tight?25:small?32:46,offset=tight?23:36;
        int footer=room<125?22:small?33:43,bottom=end-footer,yy=base+header+(tight?3:small?7:13);
        int cadence=tight?11:small?13:16,capacity=Math.max(1,(bottom-yy-11)/cadence+1);
        boolean picked=entry.answerRole==Chronicle.CHOICE;
        String tail=entry.answer==null||entry.answer.isEmpty()?"":picked?"选择："+entry.answer:entry.answer;
        var detail=book.spokenLines(entry.detail,right);
        var response=tail.isEmpty()?java.util.List.<String>of():book.spokenLines(tail,right);
        // A short player decision stays in view while its context turns. Other
        // paragraphs flow onto subsequent leaves, including pre-role save data.
        boolean fixed=picked&&response.size()<=2&&response.size()<capacity;
        int roomRows=capacity-(fixed?response.size():0);
        int count=detail.size()+(fixed?0:response.size());
        int leaves=Math.max(1,(count+roomRows-1)/roomRows);
        if(journalIndex!=folio||!entry.title.equals(journalTitle)){
            journalIndex=folio;journalTitle=entry.title;journalLeaf=0;
        }
        journalLeaf=Math.max(0,Math.min(journalLeaf,leaves-1));
        Heraldries.shield(g,xx+(tight?9:16),base+header/2,entry.realm,tight?20:small?27:33);
        campNote(entry.title,xx+offset,base+(tight?0:small?2:6),right-offset,RED);
        String date="第"+entry.day+"日 "+entry.hour+"时"+(entry.minute>0?entry.minute+"分":"");
        String when=date+"（"+entry.position()+"）";
        int dateY=base+header-(tight?13:16),pager=0;
        if(leaves>1){
            String position=(journalLeaf+1)+" / "+leaves;
            int bw=tight?14:17,ph=tight?12:15,num=book.measure(position)+6;
            pager=bw*2+num+4;
            int px=xx+right-pager+4;
            action(px,dateY-1,bw,ph,"<",false,null,()->journalLeaf=Math.floorMod(journalLeaf-1,leaves));
            center(position,px+bw+num/2,dateY,num,MUTED);
            action(px+bw+num,dateY-1,bw,ph,">",false,null,()->journalLeaf=(journalLeaf+1)%leaves);
        }
        campNote(when,xx+offset,dateY,right-offset-pager,MUTED);
        g.fill(xx,base+header,xx+right,base+header+1,0x70805832);
        int tone=switch(entry.answerRole){
            case Chronicle.CHOICE->GREEN;
            case Chronicle.WITNESS->RED;
            case Chronicle.RESULT->MUTED;
            default->INK;
        };
        int start=journalLeaf*roomRows;
        for(int i=start;i<Math.min(start+roomRows,count);i++){
            if(i<detail.size())row(detail.get(i),xx,yy,right,INK);
            else row(response.get(i-detail.size()),xx,yy,right,tone);
            yy+=cadence;
        }
        if(fixed)for(int i=0;i<response.size();i++)
            row(response.get(i),xx,bottom-1-(response.size()-i)*cadence,right,tone);
        g.fill(xx,bottom,xx+right,bottom+1,0x70805832);
        int top=bottom+(footer<30?2:small?5:8);
        String nation=entry.country();
        String standing=nation+"，军功 "+entry.merit+"，声望 "+entry.renown;
        String supply="余银 "+entry.gold+" 银，部下 "+entry.men+" 人，胜 "+entry.wins+" 场";
        row(standing,xx,top,right,MUTED);
        row(supply,xx,top+(footer<30?10:small?13:16),right,INK);
        if(book.measure(standing)>right||book.measure(supply)>right)book.info(xx,bottom,right,footer,standing,supply);
    }
    private void nobles(){
        int id=roster;
        Party p=lord(c,id);
        if(p==null)return;
        int left=x+9,right=x+w-9;
        int art=Math.min(108,end-base-64);
        String plan=Strategy.plan(c,p),reason=Strategy.reason(c,p);
        boolean voiced=art>=68&&Strategy.spokenReason(c,p);
        String figures=voiced?Strategy.figures(c,p):"";
        ConversationPortrait.draw(g,c,true,id,left+2,base+3,art,art,voiced?reason:"");
        ConversationPortrait.emblem(g,left+art,base+art-4,p.faction,Math.min(23,art/2));
        int xx=left+art+14,wide=right-xx;
        String title=LORDS[id]+"（"+TITLES[id]+"），"+HOUSE[id]+"家族";
        int titleWidth=wide-40;
        for(int i=0;i<Soldier.HOUSE_COUNT;i++)if(Household.parent(i)==id){
            int kin=i;
            String name=Household.name(i);
            String label="亲友 "+name;
            int link=Math.max(56,book.measure(label)+9);
            titleWidth-=link+3;
            action(right-39-link,base+1,link,15,label,c.household.present(c,i),
                name+"（"+Household.trade(kin)+"）\n"+c.household.stage(c,kin)+"，"+c.household.where(c,kin),()->book.showPage(710+kin));
            break;
        }
        String shortName=LORDS[id]+"（"+TITLES[id]+"）";
        row(book.measure(title)<=titleWidth?title:book.measure(shortName)<=titleWidth?shortName:LORDS[id],xx,base+3,titleWidth,INK);
        book.info(xx,base+1,titleWidth,15,title);
        int page=id/PeopleBook.PER_PAGE;
        action(right-36,base+1,36,15,(page+1)+"/"+PeopleBook.pages(LORDS.length),false,"查看下一页领主",
            ()->roster=PeopleBook.flip(id,1,LORDS.length));
        int trust=c.audience.bonds[id].trust;
        String tie=Relations.standing(trust)+"（交情 "+trust+" 点）";
        String traits=Relations.trait(id);
        String forces=c.country(p.faction)+"军团 "+p.count+" 人，"+plan;
        row(tie,xx,base+19,wide,trust<0?RED:GREEN);
        int ty=base+34;
        if(book.measure(tie)+book.measure(traits)+8<=wide)row(traits,right-book.measure(traits),base+19,book.measure(traits),INK);
        else if(ty+11<=end-57){row(traits,xx,ty,wide,INK);ty+=13;}
        if(ty+11<=end-57){row(forces,xx,ty,wide,MUTED);ty+=14;}
        StringBuilder fiefs=new StringBuilder();
        for(var s:c.sites)if(s.lord==p.hero){if(!fiefs.isEmpty())fiefs.append("、");fiefs.append(s.name);}
        String disposition=Strategy.mind(id).name()+"，"+(fiefs.isEmpty()?"暂无领地":"领地有"+fiefs);
        if(art>=88&&ty+11<=end-57){row(disposition,xx,ty,wide,MUTED);ty+=14;}
        if(art>=68&&!reason.equals(plan)){
            for(String line:book.lines(voiced?"“"+reason+"”":reason,wide)){
                if(ty+11>end-57)break;
                row(line,xx,ty,wide,INK);ty+=13;
            }
            if(!figures.isEmpty()&&ty+11<=end-57)row(figures,xx,ty,wide,MUTED);
        }
        book.info(xx,base+17,wide,Math.max(15,art-8),tie,"性格为"+traits+"。","说法对谈判分的影响",c.relations.personality(c,id),
            forces,disposition,reason,figures);
        int width=(w-18)/4;
        int start=page*PeopleBook.PER_PAGE;
        for(int i=0;i<PeopleBook.PER_PAGE&&start+i<LORDS.length;i++){
            int who=start+i;
            action(left+(i%4)*width,end-54+(i/4)*18,width-2,16,LORDS[who],id==who,TITLES[who],()->roster=who);
        }
        int number=c.parties.indexOf(p);
        if(!PeopleBook.inField(c,p)){
            int cell=(right-left)/3;
            action(left,end-17,cell-1,17,"人物簿",false,"查看人物线与往事",()->book.showPage(20+id));
            center(Strategy.plan(c,p),left+2*cell,end-14,2*cell-4,MUTED);
            return;
        }
        int cell=(right-left)/4;
        action(left,end-17,cell-1,17,"交谈与请援",true,"送军需、请援或招揽领主",()->book.showPage(20+id));
        action(left+cell,end-17,cell-1,17,"交涉",false,"先看条件和偏好，性格为"+c.relations.personality(c,id),()->book.showPage(800+id));
        action(left+cell*2,end-17,cell-1,17,"实地察看",false,"观看军团当前位置",()->Net.send("inspect",number,0));
        if(d.siege>=0){
            action(left+cell*3,end-17,cell,17,"军团定位",false,"围城期间只查看位置",()->book.locateParty(number));
            return;
        }
        boolean enlist=p.faction==life.realm&&life.realm<CROWN&&p.count>0;
        action(left+cell*3,end-17,cell,17,enlist?life.attached==number?"离开队列":"加入军团":"追踪军团",false,
                enlist?"赶赴该军团，随主将出征，参与野战和攻城":"追踪敌军会触发战斗",
                ()->{Net.send(enlist?life.attached==number?"stop":"enrol":"chase",number,0);book.showPage(0);});
    }
    private void heading(Site s){
        Heraldries.fort(g,x+27,base+16,s.town,s.faction,32);
        String mark=s.town?"，地标为"+cn.blockcrown.sim.Realm.landmark(c.sites.indexOf(s)):"";
        String keeper=(s.lord>=0&&s.lord<Dominion.LORDS.length?"领主 ":"")+Dominion.owner(s);
        campNote(s.name+"（"+c.country(s.faction)+"），"+keeper+mark,x+51,base+2,w-62,INK);
        int left=x+51,space=w-62,room=space-78,cols=s.town?3:2;
        row("守军 "+s.guards()+"/"+c.guardLimit(s)+" 人",left,base+17,77,MUTED);
        book.info(left,base+15,77,14,"驻守 "+s.guards()+" 人，最多可驻 "+c.guardLimit(s)+" 人");
        campNote("繁荣 "+s.prosperity,left+78,base+17,room/cols-2,MUTED);
        if(s.town)campNote("城防 "+s.wall+"%",left+78+room/cols,base+17,room/cols-2,MUTED);
        campNote("工事 "+s.work+" 级",left+space-room/cols,base+17,room/cols,MUTED);
    }
    private void military(){
        rolePage=0;book.showPage(6);
    }
    private void campNote(String text,int left,int yy,int width,int ink){
        row(text,left,yy,width,ink);
        if(book.measure(text)>width)book.info(left,yy-1,width,12,text);
    }
    private void camp(){
        int id=c.here;
        int left=x+9,ww=w-18,half=ww/2;
        if(engines.draw(book,c,g,left,base,ww,end))return;
        if(id<0){
            int nearest=0;double best=1e20;
            for(int i=0;i<c.sites.size();i++){
                Site s=c.sites.get(i);
                double dist=Math.hypot(c.x-s.x,c.y-s.y);
                if(dist<best){best=dist;nearest=i;}
            }
            heading(c.sites.get(nearest));
            final int place=nearest;
            row("当前驻扎在野外。到达聚落后可查看城防与作战选项。",left,base+39,ww,INK);
            action(left,end-20,ww,18,"去最近的聚落",true,"前往"+c.sites.get(place).name,()->go(place));return;
        }
        Site s=c.sites.get(id);heading(s);
        int attacker=d.besieger(c,id);
        boolean siege=d.siege==id;
        String respite=c.relations.wall.warning(c,id);
        boolean relief=attacker>=0&&(!respite.isEmpty()||d.enemy(c,c.parties.get(attacker)));
        boolean canCamp=!siege&&!relief&&d.canAttack(c,id);
        String lock=canCamp?d.siegeRequirement(c,id):"";
        boolean protectedSite=canCamp&&!Dominion.assaultDelay(c,id).isEmpty();
        boolean join=canCamp&&attacker>=0&&d.canJoinCamp(c,attacker);
        boolean occupied=canCamp&&attacker>=0&&life.attached!=attacker;
        String treaty=siege?c.relations.gates.requirement(c):null;
        String desc=siege?"包围 "+(c.time-d.invested)/10+" 小时，"+(!s.town?"已切断粮道":d.ram==2?"撞车已就位":d.ram==1?
                "撞车还需 "+Math.max(0,(d.buildUntil-c.time+9)/10)+" 小时":"可造撞车破门"):
            attacker>=0?c.parties.get(attacker).name+"正在围攻此地":
            s.lord==HOLDER?"这是你的封地，可以调动守军。":s.faction==life.realm?"本国聚落，可加入军团或承接军令。":
            protectedSite?"易主保护期间不能发起新的围攻。":canCamp?"围攻满一日后，守军开始减员。":"当前不可进攻此地。";
        if(siege&&s.town)desc=engines.report(c);
        boolean vacant=siege&&s.guards()==0;
        String control=siege||canCamp?d.control(c,id):"";
        String note=treaty!=null?(treaty.isEmpty()?"可劝降，劝降值与条件合计须达 50 点":vacant?treaty:"暂不能劝降，"+treaty):
            occupied?(join?"入伍后随军攻城，队正以上可提前强攻。":""):protectedSite?"":
            canCamp?(life.realm==FREE||life.rebel()?"起兵需声望 10 点、部下 5 人。现有声望 "+c.renown+"点、部下 "+c.count()+" 人":
            !lock.isEmpty()?c.roll.requirement(c):control):siege?control:"";
        int shade=!lock.isEmpty()||treaty!=null&&!treaty.isEmpty()?RED:GREEN;
        campNote(desc,left,base+37,ww,siege||attacker>=0||protectedSite?RED:GREEN);
        if(small&&end-base>=103&&!note.isEmpty())campNote(note,left,base+51,ww,shade);
        if(!small){
            g.fill(left,base+56,left+ww,base+57,0x6c916238);
            int cell=ww/4;
            for(int k=0;k<4;k++){
                int center=left+cell*k+cell/2;
                Heraldries.stamp(g,k==3?s.faction:k==1?1:k==2?5:6,k==3?3:6,center,base+76,28);
                center(UNITS[k]+" "+s.watch[k]+" 人",center,base+94,cell-3,INK);
            }
            if(!note.isEmpty())campNote(note,left,base+110,ww,shade);
            if(end-base>=178)campNote((s.town?"城内存粮 ":"村中存粮 ")+s.stock[0]+" 份，驻军 "+s.guards()+" 人，我方出战 "+(c.count()+1+(siege||canCamp?d.campSupport(c,id):life.support(c)))+" 人",left,base+126,ww,MUTED);
        }
        if(siege){
            boolean parley=treaty!=null;
            int columns=1+(s.town?1:0)+(parley?1:0),cell=ww/columns;
            int start=s.town?left+cell:left;
            if(s.town)action(left,end-38,cell-1,17,"军械营",false,"准备撞车、投石车、云梯和火罐",()->engines.open(id,true));
            int leftHours=engines.hours(c);
            action(start,end-38,cell-1,17,leftHours>0?"继续建造":"围困 8 小时",false,
                "等待 "+(leftHours>0?leftHours:8)+" 小时。围困越久，守军越弱，援军也可能赶到",()->Net.send("wait",leftHours>0?leftHours:8,0));
            if(parley)action(start+cell,end-38,left+ww-start-cell,17,"劝降",treaty.isEmpty(),note+"。"+control,book::parleyGate);
            String enter=vacant?s.town?"直接进城":"直接进村":"发起强攻";
            action(left,end-18,half-1,17,enter,leftHours==0,leftHours>0?desc:vacant?control:"可亲战或自动结算。"+control,()->direct("storm"));
            action(left+half+1,end-18,half-1,17,"撤围",false,s.town?"撤走营地，放弃攻城军械":"撤走营地，解除包围",()->direct("lift"));
            return;
        }
        if(relief){
            action(left,end-38,ww,17,!respite.isEmpty()?"撕毁约定出战（守信降低 2 点）":d.siegeTrain.holdsWall(c)?"登城固守":s.town?"出城迎击":"出村迎击",respite.isEmpty(),respite.isEmpty()?"救援受攻聚落":respite,()->Net.send("relieve",id,0));
        }else if(join&&!protectedSite){
            action(left,end-38,ww,17,"加入"+c.parties.get(attacker).name,true,lock,
                ()->{Net.send("enrol",attacker,0);book.showPage(0);});
        }else if(protectedSite||occupied){
            campNote(lock,left+2,end-34,ww-4,RED);
        }else if(!lock.isEmpty()){
            int jump=Math.min(84,ww/3);
            campNote(lock,left+2,end-34,ww-jump-5,RED);
            action(left+ww-jump,end-38,jump,17,"查看军籍",false,"前往军旅簿查看晋升条件",this::military);
        }else if(canCamp){
            boolean follow=d.campSupport(c,id)>0;
            action(left,end-38,ww,17,follow?"随军围攻"+s.name:"扎营包围"+s.name,true,
                control+(follow?"":"。队正可领军围攻，将军起可接管"),()->direct("invest"));
        }else {
            action(left,end-38,ww,17,"军籍与军令",true,"打开军旅簿",this::military);
        }
        if(d.siegeTrain.canSupply(c)){
            int third=ww/3;
            action(left,end-18,third-1,17,"进入街道",false,"前往当地街道",()->direct("enter"));
            action(left+third,end-18,third-1,17,d.siegeTrain.fortified(id)?"守具已齐":"守城备械",false,
                    "储备军械，供下一次守城使用",()->engines.open(id,false));
            action(left+third*2,end-18,ww-third*2,17,"前往市场",false,"买卖货物",()->book.showPage(2));
        }else{
            action(left,end-18,half-1,17,"进入街道",false,"前往当地街道",()->direct("enter"));
            action(left+half+1,end-18,half-1,17,"前往市场",false,"买卖货物",()->book.showPage(2));
        }
    }
    private int nextEstate(int current,int delta) {
        int n=c.sites.size();
        for(int k=1;k<=n;k++){
            int i=Math.floorMod(current+delta*k,n);
            if(c.sites.get(i).lord==HOLDER)return i;
        }
        return -1;
    }
    private void landless(int left,int ww){
        var petition=c.roll.petition(c);
        boolean crown=life.realm==CROWN,own=life.realm==FREE||life.rebel();
        boolean restore=petition!=null&&petition.renewal();
        String title=restore?"复封":"授封";
        String first,second,third;
        int color=MUTED;
        if(petition!=null){
            first=petition.place()<0?"暂无可封村庄":title+c.sites.get(petition.place()).name+
                "（"+(petition.cost()==0?"免缴军费":(restore?"印契费 ":"军费 ")+petition.cost()+" 银")+"）";
            second=restore?"封地丢失后，可在本国聚落申请复封。":
                "声望 "+c.renown+"/40 点。获许封地或君主交情满 12 点可免捐军费。";
            third=petition.requirement().isEmpty()?(petition.pending()?"待答复，选择后确认":"可提出申请，选择后确认"):petition.requirement();
            color=petition.requirement().isEmpty()?GREEN:RED;
        }else{
            first=crown?life.position()+"可从驻地查看围城条件。":"晋升将军并获得 40 点声望后，回本国聚落受封。";
            second=crown?"攻下聚落后，可在这里治理封地。":"需君主许封、与君主交情满 12 点或捐军费 720 银。";
            third=own?"自行围城需声望 10 点、部下 5 人。现有声望 "+c.renown+" 点、部下 "+c.count()+" 人。":c.roll.requirement(c);
        }
        int gap=Math.min(21,(end-base-31)/4);
        int top=base+Math.max(2,(end-base-23-gap*3-11)/2);
        center("尚无封地",x+w/2,top,ww,RED);
        int panel=left+2,span=ww-4;
        if(!small&&book.measure(first)<=ww-86&&book.measure(second)<=ww-86&&book.measure(third)<=ww-86){
            Heraldries.fort(g,x+44,top+gap*2+4,true,-1,59);panel+=78;span-=78;
        }
        campNote(first,panel,top+gap,span,INK);
        campNote(second,panel,top+gap*2,span,MUTED);
        campNote(third,panel,top+gap*3,span,color);
        int half=(ww-3)/2,other=left+half+3,space=ww-half-3;
        action(left,end-18,half,17,"查看军籍",false,"查看晋升条件和军令",this::military);
        if(d.siege>=0)action(other,end-18,space,17,"查看围城",true,"返回驻地与围城",()->landPage=0);
        else if(petition!=null&&petition.pending())
            action(other,end-18,space,17,"查看"+title,true,"前往军旅，查看条件与选择。",()->servicePage(MusterRoll.GRANT));
        else if(petition!=null&&petition.requirement().isEmpty())
            action(other,end-18,space,17,"请求"+title,true,restore?REGRANT:GRANT,()->direct("grant"));
        else if(petition!=null&&petition.place()>=0&&petition.place()!=c.here)
            action(other,end-18,space,17,"定位村庄",false,"查看可封村庄，不出发",()->book.locate(petition.place()));
        else action(other,end-18,space,17,"查看驻地",false,"查看城防与围城条件",()->landPage=0);
    }
    private void estate(){
        if(land<0||land>=c.sites.size()||c.sites.get(land).lord!=HOLDER)land=d.home(c);
        int left=x+9,ww=w-18;
        if(land<0){landless(left,ww);return;}
        int place=land;Site s=c.sites.get(place);
        var officer=c.governor.officer(c,place);
        var duty=c.governor.job(place);
        action(left,base,18,16,"＜",false,"上一处封地",()->land=nextEstate(place,-1));
        action(x+w-28,base,18,16,"＞",false,"下一处封地",()->land=nextEstate(place,1));
        String tax=switch(d.collection(c,place)){
            case BESIEGED->"围城停征";
            case NEUTRAL->"中立停征";
            case AUTONOMOUS->"自治免税";
            case WAIVED->"免税中";
            case NORMAL->"可征 "+d.collectible(c,place)+" 银";
        };
        String balance=small?tax:"上次收支 "+(s.net>0?"+":"")+s.net+" 银";
        String overview=s.name+"守军 "+s.guards()+"/"+c.guardLimit(s)+" 人，繁荣 "+s.prosperity+" 点，"+balance;
        String summary=book.measure(overview)<=w-64?overview:s.name+"守军 "+s.guards()+"/"+c.guardLimit(s)+" 人，"+balance;
        center(summary,x+w/2,base+3,w-64,INK);
        book.info(x+28,base,w-56,15,s.name,"守军 "+s.guards()+"/"+c.guardLimit(s)+" 人","繁荣 "+s.prosperity+" 点",tax,"上次净收入 "+s.net+" 银");
        int line=small?base+19:base+29;
        if(!small){
            campNote(tax+"，驻防每日花费 "+upkeep(s)+" 银，工事 "+s.work+" 级。"+(c.here==place?"驻地可调兵和扩建":"前往驻地可调兵和扩建"),left,line,ww,MUTED);
            line+=19;
        }
        int cell=ww/4;
        for(int i=0;i<4;i++){
            int k=i,xx=left+i*cell;
            center(UNITS[i]+" "+s.watch[i]+" 人",xx+cell/2,line,cell,INK);
            if(c.here==place){
                action(xx,line+13,cell/2-1,15,"派驻",false,"派驻一名"+UNITS[i],()->Net.send("garrison",k,1));
                if(officer!=null&&officer.role==k&&s.watch[k]==1)
                    action(xx+cell/2,line+13,cell/2-1,15,"任免",true,"最后一人为总督，可查看卸任与召回。",()->governors(place,officer.id));
                else action(xx+cell/2,line+13,cell/2-1,15,"调回",false,"调回一名"+UNITS[i],()->Net.send("garrison",k,-1));
            }
        }
        int office=Math.min(105,ww/4),other=ww-office-3;
        String post=officer==null?"总督空缺，可从驻军中选任历战满 3 场的人选。":
            "总督"+officer.name+"，"+(duty==null?"暂无差遣。":Governor.name(duty.task())+"已办 "+duty.progress()+"/"+Governor.DAYS+" 天。");
        if(end-line>=81){
            var home=Governor.household(c,place);
            String detail=home.isEmpty()?post:post+home;
            boolean tight=book.measure(detail)>ww;
            if(tight){
                String smallPost=officer==null?"总督空缺，须历战 3 场。":post;
                detail=smallPost+home;
                if(book.measure(detail)>ww)detail=post;
                book.info(left,line+32,ww,12,post,home);
            }
            row(detail,left,line+33,ww,officer==null?MUTED:GREEN);
        }
        if(!small&&end-line>=109){
            row("薄税恢复民生。重税提高当前收入，长期征收可能引发抗税。",left,line+53,ww,MUTED);
            if(end-line>=131)row((s.town?"由北路入城":"由北路进村")+"可见烽灯、军需工棚和哨塔。工事改善繁荣和防务。",left,line+71,ww,MUTED);
        }
        action(left+other+3,end-18,office,17,"留守总督",true,post,()->governors(place,0));
        if(c.here!=place){action(left,end-18,other,17,"前往"+s.name,true,"行军至封地",()->go(place));return;}
        for(int i=0;i<3;i++){
            int rate=i;
            action(left+i*(ww/3),end-36,ww/3-1,16,new String[]{"薄税","常税","重税"}[i],s.tax==i,"调整税率",()->Net.send("tax",rate,0));
        }
        String works=s.work<3?"修建"+WORKS[s.work]+"，需 8 份原木、3 份铁锭和 55 银。":"工事已完备。";
        String label=works.substring(0,works.length()-1);
        if(book.measure(label)>other-8&&s.work<3)label="修建"+WORKS[s.work]+"，付 55 银";
        String stock="现有原木 "+c.cargo[2]+" 份、铁锭 "+c.cargo[5]+" 份和 "+c.gold+" 银。";
        action(left,end-18,other,17,label,false,works+(s.work<3?"\n"+stock:"")+"\n"+(s.town?"从北门可见工事。":"从村北可见工事。"),()->direct("works"));
    }
    // Frontier eligibility can involve a route query. Resolve once per campaign packet,
    // retaining the old preference for a nearby town over a village.
    private Order target(int side){
        if(ordersAt!=c){ordersAt=c;java.util.Arrays.fill(targets,null);}
        if(targets[side]==null)targets[side]=availableOrder(side);
        return targets[side];
    }
    private Order availableOrder(int side){
        if(life.influence<5)return new Order(-1,"调兵需 5 点威望");
        if(!c.compact.congress.warAllowed(c,life.realm,side))return new Order(-1,"须先在议事簿处置盟约");
        int hero=life.rank==7?-1:Dominion.commander(c);
        if(life.rank==7){
            if(c.parties.stream().noneMatch(p->p.kind==NOBLE&&p.faction==life.realm&&
                p.count>0&&!c.compact.absent(c,p.hero)))return new Order(-1,"尚无可调动的领主");
            // An active order must not turn into a second destination under the same button.
            if(d.armyOrder>=0&&d.armyOrder<c.sites.size()&&d.orderUntil>c.time&&c.sites.get(d.armyOrder).faction==side)
                return new Order(-1,"正在集结攻打"+c.sites.get(d.armyOrder).name);
        }else if(hero<0)return new Order(-1,"没有可调动的主将");
        int best=-1;
        String reason="对方暂无据点";
        double distance=Double.POSITIVE_INFINITY;
        for(int i=0;i<c.sites.size();i++){
            Site s=c.sites.get(i);
            if(s.faction!=side)continue;
            double score=Math.hypot(s.x-c.x,s.y-c.y);
            if(best>=0&&(s.town==c.sites.get(best).town?score>=distance:!s.town))continue;
            if(c.compact.estates.neutral(c,i)){reason="琥珀关中立，不能进攻";continue;}
            String delay=Dominion.assaultDelay(c,i);
            if(!delay.isEmpty()){reason=delay;continue;}
            if(life.rank<7){
                reason=Dominion.orderBlock(c,hero,i);
                if(!reason.isEmpty())continue;
            }
            best=i;distance=score;
        }
        return new Order(best,best<0?reason:"");
    }
    private void inactive(int left,int top,int width,String status,String reason){
        center(status,left+width/2,top+3,width-2,MUTED);
        book.info(left,top,width,16,reason);
    }
    private void powers(){
        int left=x+8,ww=w-16;
        int rows=end-base>=CROWN*19+18?CROWN:Math.min(CROWN,4);
        int pages=(CROWN+rows-1)/rows,step=Math.min(41,(end-base-18)/rows);
        int offset=pages==1?0:warPage*rows;
        for(int i=offset;i<Math.min(CROWN,offset+rows);i++){
            int side=c.compact.decrees.effective(i),yy=base+step*(i-offset);
            if(book.over(left,yy,ww,step))g.fill(left,yy,left+ww,yy+step-1,0x21865c25);
            Heraldries.shield(g,left+10,yy+step/2,side,Math.min(step,24));
            int ty=yy+(step-10)/2;
            String title=c.country(side)+"辖 "+d.lands(c,side)+" 处";
            row(title,left+24,ty,83,INK);
            boolean hostile=d.hostile(life.realm,side);
            var war=new java.util.StringJoiner("、");
            for(int b=0;b<=CROWN;b++)if(d.hostile(side,b))war.add(c.country(b));
            String desc=war.length()==0?"暂无战事":"与"+war+"交战";
            int ops=life.rank==7&&hostile?128:80;
            String status=book.measure(desc)>ww-114-ops&&war.length()>0?"正在交战":desc;
            row(status,left+110,ty,ww-114-ops,war.length()==0?GREEN:RED);
            if(book.link(left,yy,ww-ops-2,step-1,()->openCouncil(false,side)))
                book.tip(c.country(side),"控制 "+d.lands(c,side)+" 处聚落",desc,"查看" + Council.TABS[Council.POLICY] + "与军情");
            if(side==CROWN){
                row("本国",x+w-67,ty,55,MUTED);
                continue;
            }
            if(life.rank==7){
                int ax=x+w-81,ay=yy+(step-16)/2;
                if(hostile)action(ax,ay,72,16,"派使者",false,"商议停战条件",()->book.peaceTable(side));
                else if(!c.compact.congress.warAllowed(c,CROWN,side))
                    inactive(ax,ay,72,"盟约约束","须先在议事簿处置盟约");
                else action(ax,ay,72,16,"宣战",false,
                    c.war.truce(CROWN,side)>c.day()?"撕毁停战约，与各国的关系减少 15 点。":"允许攻城，敌军也会追击你",
                    ()->Net.send("treaty",side,1));
            }
            if(life.rank>=5&&hostile){
                Order order=target(side);
                int mark=order.site(),ax=life.rank==7?x+w-134:x+w-81,ay=yy+(step-16)/2,aw=life.rank==7?51:72;
                if(mark<0)inactive(ax,ay,aw,"暂缓",order.blocked());
                else action(ax,ay,aw,16,life.rank==7?"调兵":"攻"+c.sites.get(mark).name,false,
                    (life.rank==7?cn.blockcrown.sim.Statecraft.immediateHint():cn.blockcrown.sim.Statecraft.fieldHint())+"\n目标为"+c.sites.get(mark).name,()->Net.send("decree",mark,0));
            }else if(life.rank!=7){
                row(i==life.realm?"本国":hostile?"敌国":"中立",x+w-67,ty,55,hostile?RED:GREEN);
            }
            g.fill(left,yy+step-1,left+ww,yy+step,0x45806743);
        }
        campNote("下次军议在第 "+d.nextTreaty+" 日。封地易手 "+d.conquests+" 次",left,end-12,ww-(pages>1?64:0),MUTED);
        if(pages>1)action(x+w-69,end-16,60,16,(warPage+1)+" / "+pages+" >",false,"查看下一页诸国",()->warPage=(warPage+1)%pages);
    }
}

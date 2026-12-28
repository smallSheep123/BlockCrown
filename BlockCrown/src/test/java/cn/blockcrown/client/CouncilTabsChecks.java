package cn.blockcrown.client;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Council;
import cn.blockcrown.sim.FamilyPages;
import cn.blockcrown.sim.FamilyTalk;
import cn.blockcrown.sim.Household;
import cn.blockcrown.sim.KinPortrait;
import cn.blockcrown.sim.SideWords;
import com.google.gson.Gson;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Arrays;

/** Pure client arithmetic. No graphics context, game, network or saved world. */
public final class CouncilTabsChecks {
    private static int checks, layouts, stacked;
    private static int bars,dialogues,pointers,questions;
    private static final int[][] PAGES={
        {FamilyPages.GROWTH,758,760,762,764},
        {FamilyPages.YOUNGER,759,761,763,765}
    };
    private static final String[] LABELS={SideWords.DAILY_TAB,SideWords.LEARN_TAB,SideWords.ROAD_TAB,
        SideWords.WORK_TAB,SideWords.CHAT_TAB};
    private static final String[] ASK={SideWords.ASK_NOW,SideWords.ASK_HOME,SideWords.ASK_FUTURE,SideWords.ASK_SECRET};
    private static final String[] FULL={SideWords.QUERY_NOW,SideWords.QUERY_HOME,SideWords.QUERY_FUTURE,SideWords.QUERY_SECRET};
    private static final Constructor<?> BOX;
    private static final Method HAS;
    static {
        try{
            // Resolve only the static rectangle, never create a screen or window.
            Class<?> type=Class.forName("cn.blockcrown.client.CampaignScreen$Box");
            BOX=type.getDeclaredConstructor(int.class,int.class,int.class,int.class);
            HAS=type.getDeclaredMethod("has",double.class,double.class);
            BOX.setAccessible(true);HAS.setAccessible(true);
        }catch(ReflectiveOperationException e){throw new ExceptionInInitializerError(e);}
    }

    private static void check(boolean ok,String reason){
        if(!ok)throw new AssertionError(reason);
        checks++;
    }

    private static void navigation(){
        for(int[] person:PAGES){
            for(int count=1;count<=person.length;count++){
                int[] visible=Arrays.copyOf(person,count);
                for(int j=0;j<person.length;j++){
                    int page=person[j];
                    check(CouncilBook.child(page),"unrecognised child");
                    check(FamilyPages.childRoot(page)==person[0],"different register entry");
                    check(FamilyPages.childTab(page).equals(LABELS[j]),"wrong tab");
                    check(CouncilBook.visiblePage(page,visible)==(j<count?page:person[0]),"hidden topic or lost selection");
                }
            }
            int[] sparse={person[0],person[3]};
            check(CouncilBook.visiblePage(person[3],sparse)==person[3],"non-consecutive topics");
            check(CouncilBook.visiblePage(person[1],sparse)==person[0],"hidden topic exposed");
        }
        for(int id=0;id<900;id++){
            if(id==747||id==749||id>=758&&id<=765)continue;
            check(!CouncilBook.child(id)&&CouncilBook.visiblePage(id,new int[0])==id,"unrelated page redirected");
        }
        for(int id:new int[]{FamilyPages.HOUSE,FamilyPages.HOME_LIFE,FamilyPages.CHILDREN,747,749,758,759,760,761,762,763,764,765}){
            for(int p=0;p<32;p++)for(int state=0;state<4;state++){
                boolean opened=CouncilBook.discussionStarted(id,0x607dc00|p,(state&2)!=0,(state&1)!=0);
                check(opened==(id==FamilyPages.HOME_LIFE&&p==12&&state==1||
                    id==FamilyPages.HOUSE&&p==21&&(state&1)!=0),"wrong discussion redirect");
            }
        }
    }

    /** Two siblings at different addresses. Change the current day and doorstep
     * without running any world ticks. Ordinary questions never issue a choice. */
    private static void family() throws ReflectiveOperationException {
        var period=Household.class.getDeclaredField("YEAR");period.setAccessible(true);
        int year=period.getInt(null);
        var c=Campaign.create(143748L);
        var json=new Gson();
        c.household=json.fromJson("""
            {"issue":2,"adoptions":3,"births":[1,2],"growth":{"children":[
              {"given":9,"root":1},{"given":10,"root":2}]}}
            """,Household.class);
        for(int slot=0;slot<2;slot++)for(int age:new int[]{8,9,11,12,13,14,15,16,25}){
            c.time=(age*year+slot)*Campaign.PER_DAY+60;
            int[] person=PAGES[slot];
            int chat=person[4],main=person[0];
            int basic=age<9?1:age<14?2:age<16?3:4;
            for(int place:new int[]{1-slot,slot}){
                c.here=place;
                var site=c.sites.get(place);c.x=site.x;c.y=site.y;
                boolean meet=slot==place&&age>=9;
                int count=meet?(age>=12&&age<16?4:3):0;
                int[] expected=Arrays.copyOf(person,basic+(meet?1:0));
                if(meet)expected[basic]=chat;
                for(int id:person)check(Arrays.equals(FamilyPages.childTabs(c,id),expected),"wrong visible tabs "+age+"/"+slot);
                check(CouncilBook.visiblePage(chat,expected)==(meet?chat:main),"remote conversation");
                check(FamilyTalk.count(c,chat)==count,"wrong question count");
                check(FamilyTalk.ask(c,chat,count+1)==null,"hidden question");
                if(!meet){
                    check(FamilyTalk.ask(c,chat,0)==null,"spoke in absence");
                    continue;
                }
                int started=c.time;
                String before=json.toJson(c.household);
                String name=KinPortrait.nameOf(c,slot);
                int speaker=KinPortrait.FIRST+slot;
                for(int q=0;q<=count;q++){
                    var sheet=FamilyTalk.ask(c,chat,q);
                    check(sheet!=null&&sheet.title().equals(name),"wrong child");
                    check(sheet.subtitle().equals(q==0?SideWords.CHAT_TAB:FULL[q-1]),"wrong question");
                    check(Arrays.stream(sheet.lines()).anyMatch(line->KinPortrait.speaking(c,chat,line)==speaker),
                        "missing speaker");
                    check(sheet.options().length==(q==FamilyTalk.PRIVATE?3:0),"wrong signed choices");
                    check(before.equals(json.toJson(c.household))&&started==c.time,"reading had a side effect");
                    questions++;
                }
            }
        }
    }

    private static int measure(String s,double advance){
        return (int)Math.ceil(s.codePointCount(0,s.length())*advance);
    }

    private static void hit(int x,int y,int w,int h) throws ReflectiveOperationException {
        Object box=BOX.newInstance(x,y,w,h);
        for(int dx:new int[]{-1,0,w/2,w-1,w})for(int dy:new int[]{-1,0,h/2,h-1,h}){
            boolean active=(boolean)HAS.invoke(box,x+dx+.5,y+dy+.5);
            check(active==(dx>=0&&dx<w&&dy>=0&&dy<h),"pointer accepted adjacent gap");
            pointers++;
        }
    }

    private static void header(int left,int top,int panel,double advance) throws ReflectiveOperationException {
        check(Council.TABS.length==8&&Council.TABS[Council.HOMES].equals(SideWords.RESIDENT_TAB),"missing household tab");
        int start=left+49,span=panel-74;
        int previous=left+6+39;
        for(int i=0;i<Council.TABS.length;i++){
            int x=start+span*i/Council.TABS.length,next=start+span*(i+1)/Council.TABS.length,w=next-x-2;
            int caption=measure(Council.TABS[i],advance);
            check(x>=previous+2&&x+w<=left+panel-24&&caption<=w-3,"clipped ledger tab");
            int mark=CouncilBook.hotY(top,w,caption);
            int cx=mark==top+20?x+w/2:x+5;
            int tx=x+w/2-caption/2;
            check(cx-2>=x&&cx+2<x+w&&mark-2>top&&mark+2<top+24,"badge outside wooden strip");
            check(cx+2<tx||cx-2>=tx+caption||mark-2>=top+17,"badge covers first glyph");
            hit(x,top+4,w,16);previous=x+w;
        }
        bars++;
    }

    private static void questions(int width,int height,boolean service,double advance) throws ReflectiveOperationException {
        int panel=Math.min(width-12,service?544:462),h=Math.min(height-83,service?322:277);
        int x=(width-panel)/2,y=40+(height-77-h)/2;
        header(x,y,panel,advance);
        boolean narrow=panel<418||h<222,tight=h<201;
        int a=x+9+(narrow?0:panel*31/100+8),w=x+panel-9-a;
        int footer=y+h-7-(tight?15:18),top=y+29;
        int size=tight?15:17;
        int pitch=tight?11:h<230?13:14;
        int widest=Arrays.stream(LABELS).mapToInt(s->measure(s,advance)).max().orElseThrow();
        // Topics need not be contiguous. A private question can appear only
        // before adulthood, so exercise the four- and five-tab cases separately.
        for(int tabs=2;tabs<=5;tabs++){
            var row=CouncilBook.TabRow.place(w,tight,(int)Math.ceil(2*advance),widest,tabs);
            int previous=-1;
            for(int i=0;i<tabs;i++){
                int pos=a+row.left(i);
                check(pos>=a&&pos>=previous+2&&pos+row.width()<=a+w&&widest<=row.width()-3,"topic overlap");
                hit(pos,top+row.y(),row.width(),row.height());
                previous=pos+row.width();
            }
            for(int n=3;n<=4;n++){
                int qy=top+row.ruleY()+(tight?4:6);
                check(qy>=top+row.y()+row.height()+2,"rows overlap");
                previous=-1;
                for(int i=0;i<n;i++){
                    int left=a+CouncilBook.questionEdge(w,n,i),right=a+CouncilBook.questionEdge(w,n,i+1);
                    String caption=FamilyTalk.label(i+1);
                    check(ASK[i].equals(caption)&&!FamilyTalk.hint(i+1).isBlank(),"bad question caption");
                    check(left>=a&&left>=previous+2&&right<=a+w,"question outside card");
                    check(right-left-5>=measure(caption,advance),"question text clipped");
                    hit(left,qy,right-left-2,size);
                    previous=right-2;
                }
                int begin=qy+size+(tight?3:5);
                check((footer-begin-3)/pitch>=5&&footer-begin-20>=42,"lost reader or portrait");
                if(n==FamilyTalk.PRIVATE){
                    // If the answer and three possible decisions cannot fit
                    // together, the separate decision page has no question bar.
                    int start=a+(narrow?37:0)+33,action=a+w-77;
                    check(action-3-start>=108,"paging crosses the decision button");
                    hit(action,footer,77,tight?15:18);
                    int space=footer-qy-2,slots=space/(tight?26:34);
                    check(slots>=3,"private answers need an extra leaf");
                    int step=Math.min(41,space/slots);
                    for(int i=0;i<3;i++){
                        int line=qy+i*step;
                        check(step-2>=24&&line+step<=footer-2,"decision row reaches footer");
                        hit(a,line,w,step-2);
                    }
                    check(w-135>=108,"confirmation and paging overlap");
                    hit(a+w-68,footer,68,tight?15:18);
                }
                dialogues++;
            }
        }
    }

    private static void layout(int screenW,int screenH,int advance,int count,int title){
        int panelW=Math.min(screenW-12,462),panelH=Math.min(screenH-40-37-6,277);
        boolean narrow=panelW<418||panelH<222,tight=panelH<201;
        int width=panelW-18-(narrow?0:panelW*31/100+8);
        int head=tight?18:23,footer=panelH-7-(tight?15:18);
        int textHeight=10,widest=0;
        for(int i=0;i<count;i++)widest=Math.max(widest,LABELS[i].length()*advance);
        var row=CouncilBook.TabRow.place(width,tight,title,widest,count);
        int previous=-1;
        for(int i=0;i<count;i++){
            int x=row.left(i);
            check(x>=0&&x>previous&&x+row.width()<=width,"buttons collide or escape");
            check(row.y()>=0&&row.y()+row.height()<=row.ruleY(),"tab crosses the body");
            check(row.height()>=textHeight+4&&row.width()>=widest+3,"tab text clipped");
            check(row.headingWidth()<=x||row.y()>=head,"button covers title");
            previous=x+row.width();
        }
        check(row.headingWidth()-head-5>=Math.min(title,width-head-5),"title shortened by tabs");
        int body=29+row.ruleY()+(tight?4:6);
        check(footer-body>=44,"not enough space for the reader");
        check(footer-body-20>=42,"no room for portrait and name");
        check((footer-body-3)/(tight?11:panelH<230?13:14)>=5,"not enough text rows");
        if(row.y()>=head)stacked++;
        layouts++;
    }
    public static void main(String[] args) throws ReflectiveOperationException {
        navigation();
        family();
        for(int w:new int[]{320,360,384,429,430,431,440,474,480,720,1440})
            for(int h:new int[]{240,283,284,304,305,312,313,359,360,450,900})
                for(int advance:new int[]{8,9,10,11,12})
                    for(int count=1;count<=5;count++)
                        for(int glyphs:new int[]{2,4,6,9,12,16,23,42})layout(w,h,advance,count,glyphs*advance);
        // Font advances for full-width Han glyphs. Unihex uses 16/2 + 1;
        // the book uses 1000 units at 13.6 px with ascent 1151 and descent -286.
        for(int w:new int[]{320,384,429,430,431,474,480,556,720,960,1440})
            for(int h:new int[]{240,283,284,304,305,312,313,360,450,540,900})
                for(double advance:new double[]{8,9,13600.0/1437.0,10,11,12})
                    for(boolean service:new boolean[]{false,true})questions(w,h,service,advance);
        check(stacked>0&&stacked<layouts,"must cover both header layouts");
        System.out.println("COUNCIL_TABS_OK checks="+checks+" layouts="+layouts+" stacked="+stacked+
            " bars="+bars+" dialogues="+dialogues+" questions="+questions+" pointers="+pointers);
    }
}

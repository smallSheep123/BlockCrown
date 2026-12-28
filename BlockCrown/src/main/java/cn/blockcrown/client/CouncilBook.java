package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.Soldier;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.KinPortrait;
import cn.blockcrown.sim.FamilyPages;
import cn.blockcrown.sim.FamilyTalk;
import cn.blockcrown.sim.SideWords;
import cn.blockcrown.sim.ReportLines;
import cn.blockcrown.sim.ComradeLook;
import cn.blockcrown.sim.Council;
import cn.blockcrown.sim.Commons;
import cn.blockcrown.sim.Cohort;
import cn.blockcrown.sim.Discipline;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Household;
import cn.blockcrown.sim.MusterRoll;
import cn.blockcrown.sim.Oarsman;
import cn.blockcrown.sim.Roadfolk;
import cn.blockcrown.sim.Stories;
import cn.blockcrown.sim.TroopKit;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/** A register of dispatches visible to the player. Rows are addressed by their permanent
 * server id. A desk wide enough for two columns keeps the register beside the open letter. */
final class CouncilBook {
    private static final int INK=0xff35271c,BROWN=0xff715035,BRASS=0xff9d7845,GREEN=0xff264f3b,
        RED=0xff843825,GOLD=0xffefd08b,LIGHT=0xffffefc9;
    private enum View { LIST, LETTER, ACTIONS, CHECK, CLOSED }
    private static final int FIRST_MATE=350;
    private static final int FIRST_KIN=24;
    private static boolean family(int speaker){return speaker>=FIRST_KIN&&speaker<FIRST_KIN+Soldier.HOUSE_COUNT;}
    private record Quote(int id,String words){}
    private record Line(String text,int color,Quote quote,int panelWidth){}
    private final CampaignScreen book;
    private record TextKey(String text,int width,boolean serif){}
    private final java.util.Map<TextKey,List<String>> wrapped=new java.util.HashMap<>();
    private final List<List<Council.Entry>> registers=new ArrayList<>();
    private final boolean[] hot=new boolean[Council.TABS.length];
    private GuiGraphics g;
    private Campaign c,pending,farewell;
    private long sent;
    private int x,top,right,end,split,pitch,section,edition;
    private boolean narrow,tight,landing,focus;
    private int indexPage,indexPages,choicePage,choicePages,leaf,leaves,bookmark;
    private Integer selected,requested;
    private int sheetId=-1;
    private int question,questionCount;
    // The register holds one row per person. Only selected, never the
    // register row, determines which sheet is read or signed.
    private static final int[] NO_TABS=new int[0];
    private int tabRoot=-1;
    private int[] childTabs=NO_TABS;
    static boolean child(int id){
        int root=FamilyPages.childRoot(id);
        return root==FamilyPages.GROWTH||root==FamilyPages.YOUNGER;
    }
    private int[] tabs(int id){
        if(!child(id))return NO_TABS;
        int root=FamilyPages.childRoot(id);
        if(tabRoot!=root){
            childTabs=FamilyPages.childTabs(c,root);
            tabRoot=root;
        }
        return childTabs;
    }
    static int visiblePage(int id,int[] tabs){
        for(int page:tabs)if(page==id)return id;
        return FamilyPages.childRoot(id);
    }
    static boolean discussionStarted(int id,int packet,boolean before,boolean after){
        return id==FamilyPages.HOME_LIFE&&(packet&31)==12&&!before&&after||id==FamilyPages.HOUSE&&(packet&31)==21&&after;
    }
    // Present voices belong to the decision that created the record. Leaving
    // that page (even to select the same row) turns it into a silent entry.
    private int liveAnswer=-1;
    private Council.Sheet document,receipt;
    private Oarsman.Stage oar;
    private String voice="";
    private Quote[] quotes;
    private int comrade=-1,firstYoung=-1;
    private final KinPortrait[] relatives=new KinPortrait[2];
    private Campaign actorState;
    private KinPortrait sitter(int speaker){
        if(actorState!=c){
            actorState=c;relatives[0]=relatives[1]=null;
        }
        int n=speaker-KinPortrait.FIRST;
        if(relatives[n]==null)relatives[n]=KinPortrait.of(c,n);
        return relatives[n];
    }
    private Quote relativeLine(int id,String line){
        int speaker=KinPortrait.speaking(c,id,line);
        if(!KinPortrait.speaker(speaker))return null;
        int begin=line.indexOf('“')+1,end=line.lastIndexOf('”');
        return end>begin?new Quote(speaker,line.substring(begin,end)):null;
    }
    private String heading="",notice="";
    private View view=View.LIST;
    private Stories.Option review;
    // The post desk reuses the council's signed choices and responses
    // without borrowing its unrelated national treaty list.
    private Runnable returnToDesk;
    void petition(Runnable done){
        show(3);landing=false;selected=Commons.LOCAL;view=View.LETTER;
        returnToDesk=done;
    }
    void drawPetition(GuiGraphics gui,Campaign state,int left,int y,int width,int height){
        edition++;g=gui;x=left+9;right=left+width-9;top=y+24;end=y+height-7;
        narrow=true;tight=height<201;pitch=tight?11:height<230?13:14;split=x;
        if(c!=state){c=state;sheetId=-1;document=null;}
        detail(x,right-x,0);
    }
    String deskHint(){
        int total=view==View.ACTIONS?choicePages:leaves;
        return (total>1?"左右键翻页    ":"")+(pending!=null?"等待回音":"Esc 返回差事簿");
    }
    private boolean localHeading(Council.Sheet sheet){
        return returnToDesk!=null&&sheet.place()>=0&&sheet.place()==c.here;
    }
    private void returnButton(int a){
        if(returnToDesk==null)foot(a,60,"返回目录",true,"查看本栏全部事项",this::list);
        else foot(a,60,"返回差事",true,"回到当地的委托簿",returnToDesk);
    }

    CouncilBook(CampaignScreen screen){book=screen;}
    void open(int tab,int faction){
        show(tab);
        focus=tab==0;
        if(faction>=0)requested=200+faction;
    }
    boolean military(){return section==2;}
    void target(int tab,int id){show(tab);if(id<0)landing=false;else requested=id;}
    void fronts(){show(0);}
    void reply(int id,Council.Sheet answer){
        show(2);landing=false;selected=id;view=View.CLOSED;receipt=answer;
    }
    private void show(int tab){
        section=tab;indexPage=0;landing=true;focus=false;requested=null;list();
    }
    private void list(){
        edition++;view=View.LIST;selected=null;receipt=null;farewell=null;notice="";heading="";
        if(FamilyTalk.page(sheetId))sheetId=-1;
        question=questionCount=0;
        review=null;pending=null;leaf=bookmark=choicePage=0;
        reading=null;utterance=0;
        oar=null;if(sheetId==Oarsman.PAGE||sheetId==liveAnswer)sheetId=-1;
        liveAnswer=-1;
    }
    private void read(Council.Entry entry){
        list();selected=entry.id();heading=entry.title();view=View.LETTER;
    }
    private void turnChild(int id){
        if(pending!=null||selected==null||!child(id)||
            FamilyPages.childRoot(selected)!=FamilyPages.childRoot(id)||visiblePage(id,tabs(id))!=id)return;
        list();selected=id;view=View.LETTER;
    }
    private Council.Sheet sheet(int id){
        if(sheetId!=id){
            if(FamilyTalk.page(id)){
                questionCount=FamilyTalk.count(c,id);
                if(question>questionCount)question=0;
                document=FamilyTalk.ask(c,id,question);
            }else document=Council.page(c,id);
            sheetId=id;
            voice="";
            quotes=null;comrade=-1;firstYoung=-1;
            if(id==Oarsman.PAGE&&document!=null){
                // A quoted judgement may have been made weeks ago. Only
                // the present encounter is allowed to animate this visitor.
                var appearance=oar==null?Oarsman.stage(null,c,0):oar;
                document=appearance.sheet();
                quotes=new Quote[document.lines().length];
                for(int i=0;i<quotes.length;i++)if(appearance.words()[i]!=null)
                    quotes[i]=new Quote(document.speaker(),appearance.words()[i]);
                return document;
            }
            if(document!=null&&family(document.speaker())){
                // Keep the attribution on the original line through wrapping.
                // Pages of narration and a parent's reply stay silent.
                int speaker=document.speaker();
                var lines=document.lines();
                String mark=Household.name(speaker-FIRST_KIN)+"：“";
                for(int i=0;i<lines.length;i++){
                    String line=lines[i];
                    if(!line.startsWith(mark))continue;
                    int end=line.indexOf('”',mark.length());
                    if(end<=mark.length())continue;
                    if(quotes==null)quotes=new Quote[lines.length];
                    quotes[i]=new Quote(speaker,line.substring(mark.length(),end));
                }
            }else if(document!=null&&document.speaker()>=0){
                var lines=document.lines();
                for(int i=0;i<lines.length;i++){
                    Quote q=attributed(document.speaker(),lines[i]);
                    if(q==null)continue;
                    if(quotes==null)quotes=new Quote[lines.length];
                    quotes[i]=q;
                }
            }else if(document!=null){
                if(profile(id)){
                    // A survivor can speak in a fallen friend's entry. Leave that page a written record.
                    if(ComradeLook.present(c,id-FIRST_MATE))comrade=id-FIRST_MATE;
                }else if(id>MusterRoll.SERVICE&&(id<=MusterRoll.ERRAND||id==MusterRoll.EXILE)&&
                        (liveAnswer==id||!c.roll.archived(id))){
                    var lines=document.lines();
                    for(int i=0;i<lines.length;i++){
                        Quote quote=quote(lines[i]);
                        if(quote==null)continue;
                        if(quotes==null){quotes=new Quote[lines.length];comrade=quote.id();}
                        quotes[i]=quote;
                    }
                }
            }
            if(document!=null&&(id==FamilyPages.SEAL||child(id))){
                // A child may be in the room without speaking. Never animate
                // an archived letter or project someone who is away.
                if(id==FamilyPages.GROWTH||id==FamilyPages.YOUNGER){
                    int slot=id==FamilyPages.GROWTH?0:1;
                    if(KinPortrait.where(c,slot,c.here)!=KinPortrait.Location.ABSENT)firstYoung=KinPortrait.FIRST+slot;
                }
                var lines=document.lines();
                for(int i=0;i<lines.length;i++){
                    Quote q=relativeLine(id,lines[i]);
                    if(q==null)continue;
                    if(firstYoung<0)firstYoung=q.id();
                    if(quotes==null)quotes=new Quote[lines.length];
                    quotes[i]=q;
                }
            }
        }
        return document;
    }
    private static boolean profile(int id){return id>=FIRST_MATE&&id<FIRST_MATE+ComradeLook.COUNT;}
    private Quote quote(String line){
        for(int i=0;i<ComradeLook.COUNT;i++){
            if(!ComradeLook.present(farewell!=null?farewell:c,i))continue;
            String mark=ComradeLook.name(i)+"：“";
            int at=line.indexOf(mark);
            if(at<0)continue;
            int from=at+mark.length(),end=line.indexOf('”',from);
            if(end>from)return new Quote(i,line.substring(from,end));
        }
        return null;
    }
    // The signed leave, recall, ransom and exchange actions have one known
    // speaker. Punctuation can delimit their words, never select a different face.
    private static Quote signedMate(int id,String line){
        if(id<0||line.isBlank())return null;
        String words=line.strip();
        if(!words.startsWith("“")){
            int split=words.indexOf('：');
            if(split<0)split=words.indexOf(':');
            if(split>=0){
                if(!ComradeLook.name(id).equals(words.substring(0,split).strip()))return null;
                words=words.substring(split+1).strip();
            }
        }
        if(words.startsWith("“")&&words.endsWith("”"))words=words.substring(1,words.length()-1);
        return words.isBlank()?null:new Quote(id,words);
    }
    // A dispatch can begin with a description and quote two different speakers. Drive
    // the portrait only with that person's words, never the narrator or the other voice.
    private static Quote attributed(int speaker,String line){
        int start=0;
        if(!line.startsWith("“")){
            int colon=line.indexOf('：');
            if(colon<1)return null;
            String name=Stories.name(speaker),who=line.substring(0,colon);
            if(!name.equals(who)&&!name.endsWith("·"+who))return null;
            start=colon+1;
        }
        if(start>=line.length())return null;
        int end=line.length();
        if(line.charAt(start)=='“'){
            int closing=line.indexOf('”',++start);
            if(closing>start)end=closing;
        }
        return end>start?new Quote(speaker,line.substring(start,end)):null;
    }
    private void refresh(Campaign state){
        // Server snapshots are immutable while the chart is open. Reuse the indices while
        // paused, but never reuse list positions or an old price to submit a decision.
        if(c!=state){
            c=state;sheetId=-1;document=null;oar=null;registers.clear();wrapped.clear();
            tabRoot=-1;childTabs=NO_TABS;
            for(int i=0;i<Council.TABS.length;i++){
                var entries=Council.entries(c,i);
                registers.add(entries);
                hot[i]=entries.stream().anyMatch(Council.Entry::hot);
            }
        }
        if(!landing)return;
        landing=false;
        if(focus&&requested==null){
            for(var e:registers.get(2))if((e.id()==MusterRoll.EXILE||e.id()==MusterRoll.ORDERS||e.id()==MusterRoll.CHEERS)&&e.hot()){
                var page=sheet(e.id());
                if(page!=null&&available(page.options())>0){section=2;read(e);return;}
            }
            // A distant report never takes precedence over an action on a current front.
            for(int tab=0;tab<Council.TABS.length;tab++){
                if(tab==Council.NEWS||!hot[tab])continue;
                for(var entry:registers.get(tab))if(entry.hot()){
                    var page=sheet(entry.id());
                    if(page!=null&&available(page.options())>0){
                        section=tab;read(entry);return;
                    }
                }
            }
        }
        var entries=registers.get(section);
        if(entries.isEmpty())return;
        if(requested!=null){
            int root=FamilyPages.childRoot(requested);
            for(var entry:entries)if(entry.id()==root){
                read(entry);
                selected=visiblePage(requested,tabs(root));
                return;
            }
            return;
        }
        if(section==2){
            // A new service application can arrive behind a locked item or older letters.
            for(int pass=0;pass<2;pass++)for(var entry:entries)if(entry.hot()==(pass==0)){
                var page=sheet(entry.id());
                if(page!=null&&available(page.options())>0){read(entry);return;}
            }
        }
        for(var entry:entries)if(entry.hot()){read(entry);return;}
        if(!narrow||section==2||entries.size()==1)read(entries.get(0));
    }
    private boolean besieging(){
        return c.domain.siege>=0&&(selected==null||selected!=cn.blockcrown.sim.Relations.GATES);
    }
    private int available(Stories.Option[] choices){
        if(besieging())return 0;
        int count=0;
        for(var o:choices)if(o.available())count++;
        return count;
    }

    private Runnable guard(Runnable action){
        int frame=edition;
        return ()->{if(frame==edition){edition++;action.run();}};
    }
    private void button(int a,int b,int w,int h,String label,boolean active,String hint,Runnable action){
        book.button(g,a,b,w,h,label,active,hint,guard(action));
    }
    private void text(String s,int a,int b,int w,int ink){book.text(g,book.fit(s,w),a,b,ink);}
    private void center(String s,int a,int b,int w,int ink){book.middle(g,book.fit(s,w),a,b,ink);}
    private void rowSeal(int key,int side,int x,int y,int size){
        if(section==Council.KINSHIP||section==Council.HOMES||section==Council.HONOUR){
            int person=key>=710&&key<718?key-710:key>=750&&key<758?key-750:
                key==720||key==732?c.household.partner():-1;
            int relative=key==FamilyPages.GROWTH?0:key==FamilyPages.YOUNGER?1:-1;
            var child=relative<0?null:cn.blockcrown.sim.KinPortrait.of(c,relative);
            if(child!=null||person>=0&&person<Soldier.HOUSE_COUNT){
                int n=Math.min(size,22),a=x-n/2,b=y-n/2,edge=n>=22?3:2;
                g.fill(a,b,a+n,b+n,0xff503723);
                g.fill(a+1,b+1,a+n-1,b+n-1,Heraldries.color(child==null?person:child.side()));
                if(edge==3)g.fill(a+2,b+2,a+n-2,b+n-2,0xffdbbf87);
                if(child==null)ConversationPortrait.householdIcon(g,person,a+edge,b+edge,n-2*edge);
                else ConversationPortrait.relativeIcon(g,child,a+edge,b+edge,n-2*edge);
                return;
            }
            if(key==700){Heraldries.stamp(g,8,7,x,y,size);return;}
            if(key==701||key==734){Heraldries.stamp(g,6,5,x,y,size);return;}
            if(key==730){Heraldries.shield(g,x,y,c.gear.color,size);return;}
            if(key==731){Heraldries.stamp(g,5,7,x,y,size);return;}
            if(key==FamilyPages.CHILDREN){Heraldries.shield(g,x,y,c.gear.color,size);return;}
        }
        seal(side,x,y,size);
    }
    private void seal(int side,int a,int b,int size){
        if(side>=0)Heraldries.shield(g,a,b,side,size);
        else switch(section){
            case 0->Heraldries.stamp(g,1,5,a,b,size);
            case 1->Heraldries.stamp(g,4,5,a,b,size);
            case 2->Heraldries.stamp(g,1,6,a,b,size);
            case 3->Heraldries.stamp(g,5,5,a,b,size);
            case 4->Heraldries.stamp(g,5,7,a,b,size);
            default->Heraldries.stamp(g,7,5,a,b,size);
        }
    }
    private void rule(int a,int b,int w){
        g.fill(a,b,a+w,b+1,0x908b633c);
        g.fill(a,b+1,a+w,b+2,0x70fff1c7);
    }
    private static int clamp(int page,int count){return Math.max(0,Math.min(page,count-1));}
    boolean turn(double amount){
        if(landing||amount==0)return false;
        int dir=amount>0?-1:1;
        edition++;
        if(view==View.LIST||!narrow&&book.over(x,top,split-x,end-top))
            indexPage=clamp(indexPage+dir,indexPages);
        else if(view==View.ACTIONS)choicePage=clamp(choicePage+dir,choicePages);
        else leaf=clamp(leaf+dir,leaves);
        return true;
    }

    static int hotY(int top,int width,int caption){return top+(width-caption<18?20:11);}
    void draw(GuiGraphics gui,Campaign state,int left,int y,int width,int height,boolean service,Runnable back,Runnable close){
        edition++;g=gui;x=left+9;right=left+width-9;top=y+29;end=y+height-7;
        narrow=width<418||height<222;
        tight=height<201;
        pitch=tight?11:height<230?13:14;
        split=narrow?x:x+width*31/100;
        if(pending!=null&&pending!=state&&review!=null&&selected!=null&&
            discussionStarted(selected,review.packet(),FamilyPages.discussing(pending),FamilyPages.discussing(state)))
            target(Council.HOMES,FamilyPages.CHILDREN);
        boolean first=landing;
        refresh(state);
        g.fill(left+2,y+3,left+width+3,y+height+3,0x66331e11);
        g.fill(left,y,left+width,y+height,0xff987247);
        Heraldries.vellum(g,left+1,y+1,width-2,height-2);
        Heraldries.wood(g,left+1,y+1,width-2,23);
        button(left+6,y+4,39,16,service?"军役":"领地",false,service?"返回军役簿":"返回领地簿",back);
        int start=left+49,span=width-74;
        for(int i=0;i<Council.TABS.length;i++){
            int tab=i,a=start+span*i/Council.TABS.length,next=start+span*(i+1)/Council.TABS.length;
            button(a,y+4,next-a-2,16,Council.TABS[tab],section==tab,Council.tabHint(tab),()->show(tab));
            if(hot[i]){
                int mark=hotY(y,next-a-2,book.measure(Council.TABS[tab]));
                Heraldries.shine(g,mark==y+20?(a+next-2)/2:a+5,mark,2,GOLD);
            }
        }
        button(left+width-22,y+4,16,16,"×",false,"返回舆图",close);
        var entries=registers.get(section);
        int found=-1;
        if(selected!=null){
            int row=FamilyPages.childRoot(selected);
            for(int i=0;i<entries.size();i++)if(entries.get(i).id()==row){found=i;break;}
        }
        if(!narrow||view==View.LIST)index(entries,found,first);
        if(narrow&&view==View.LIST)return;
        int a=narrow?x:split+8,w=right-a;
        if(!narrow){
            g.fill(split,top,split+1,end,0x768d6338);
            g.fill(split+1,top,split+2,end,0x60fff1c4);
        }
        if(view==View.LIST){
            seal(-1,a+w/2,(top+end)/2-13,44);
            center(entries.isEmpty()?"暂无记录":"选择一项查看",a+w/2,(top+end)/2+18,w,BROWN);
            return;
        }
        detail(a,w,found);
    }
    private void detail(int a,int w,int found){
        if(pending!=null&&(pending!=c||Util.getMillis()-sent>4000)){
            if(pending!=c&&selected!=null&&review!=null&&
                (selected==MusterRoll.EXILE&&(review.packet()&31)==3||
                 selected==MusterRoll.SERVICE&&(review.packet()&31)==1)){
                int next=selected==MusterRoll.EXILE?MusterRoll.BANNER:MusterRoll.OATH;
                var reply=Council.page(c,next);
                if(reply!=null&&reply.options().length>0){target(2,next);return;}
            }
            if(pending!=c&&selected!=null&&selected==211&&review!=null&&(review.packet()&31)==3&&
                pending.career.rank==4&&cn.blockcrown.sim.Statecraft.referred(c)){
                target(1,209);return;
            }
            if(pending!=c&&selected!=null&&selected==Oarsman.PAGE&&review!=null){
                oar=Oarsman.stage(pending,c,review.packet()&31);
                sheetId=-1;
            }
            farewell=null;
            if(pending!=c&&selected!=null&&military()&&review!=null){
                int choice=review.packet()&31;
                receipt=MusterRoll.answer(pending,c,selected,choice);
                if(receipt==null&&!pending.roll.archived(selected)&&c.roll.archived(selected)){
                    liveAnswer=selected;
                    sheetId=-1;
                }
                // This signed line is spoken before the soldier walks away.
                // Use that one departing speaker's actual pre-order uniform,
                // never relax the presence rules for witnesses or other pages.
                if(receipt!=null&&profile(selected)&&choice==1&&c.roll.status(selected-FIRST_MATE)==Cohort.HOME)
                    farewell=pending;
            }
            if(pending!=c&&selected!=null&&selected==Commons.LOCAL)
                receipt=Commons.response(pending,c,review);
            if(pending!=c&&selected!=null&&familyPage())
                receipt=cn.blockcrown.sim.FamilyPages.response(pending,c,selected,review);
            notice=pending==c?"尚未收到回音":c.message.equals(pending.message)?"":c.message;
            pending=null;review=null;leaf=0;view=View.LETTER;
        }
        if(found>=0&&receipt==null&&view!=View.CLOSED&&pending==null&&selected!=null&&
            child(selected)&&visiblePage(selected,tabs(selected))!=selected){
            // The stage can end while the action list is open. Never carry
            // the action or the old page number onto the new chapter.
            selected=FamilyPages.childRoot(selected);review=null;view=View.LETTER;
            leaf=bookmark=choicePage=0;
        }
        var page=found<0||receipt!=null||view==View.CLOSED?null:sheet(selected);
        if(page==null){
            if(view!=View.CLOSED){view=View.CLOSED;leaf=0;review=null;pending=null;}
            closed(a,w);return;
        }
        heading=page.title();
        switch(view){
            case LETTER->letter(page,a,w);
            case ACTIONS->actions(page,a,w);
            case CHECK->check(page,a,w);
            default->throw new IllegalStateException("No active council entry");
        }
    }

    private void index(List<Council.Entry> entries,int found,boolean first){
        int w=narrow?right-x:split-x-6;
        int count=entries.size(),begin=top+17,room=end-19-begin;
        int rows=Math.max(1,room/(narrow&&tight?20:31));
        int step=Math.min(40,room/rows);
        indexPages=Math.max(1,(count+rows-1)/rows);
        indexPage=clamp(first&&found>=0?found/rows:indexPage,indexPages);
        text(Council.TABS[section],x+1,top+1,w-31,RED);
        String total=Integer.toString(count);
        text(total,x+w-book.measure(total)-3,top+1,book.measure(total),BROWN);
        rule(x,top+13,w);
        if(entries.isEmpty()){
            if(narrow){
                seal(-1,x+w/2,(begin+end)/2-14,31);
                center("暂无记录",x+w/2,(begin+end)/2+10,w,BROWN);
            }
            return;
        }
        int from=indexPage*rows;
        for(int j=0;j<rows&&from+j<count;j++){
            var item=entries.get(from+j);
            int y=begin+j*step,h=step-2,cy=y+h/2;
            boolean active=from+j==found&&(view!=View.CLOSED||receipt!=null&&child(item.id()));
            boolean hover=book.link(x,y,w,h,guard(()->read(item)));
            if(active||hover)g.fill(x,y,x+w,y+h,active?0xff59402d:0x36875a32);
            int size=Math.min(26,h);
            rowSeal(item.id(),item.faction(),x+size/2+1,cy,size);
            if(item.hot()){
                Heraldries.shine(g,x+size-1,y+4,4,INK);
                Heraldries.shine(g,x+size-1,y+4,3,GOLD);
            }
            int a=x+size+5,span=w-size-8;
            String title=item.title(),state=item.status();
            int ink=active?LIGHT:item.hot()?RED:INK,shade=active?GOLD:BROWN;
            if(narrow&&h<25){
                int stateWidth=Math.min(span*2/5,book.measure(state));
                text(title,a,cy-5,span-stateWidth-5,ink);
                text(state,a+span-stateWidth,cy-5,stateWidth,shade);
            }else{
                text(title,a,cy-11,span,ink);
                text(state,a,cy+2,span,shade);
            }
            if(hover)book.tip(title,state);
        }
        if(indexPages>1)paging(x,w,indexPage,indexPages,true,p->indexPage=p);
    }
    private int footer(){return end-(tight?15:18);}
    private void foot(int a,int w,String label,boolean active,String hint,Runnable action){
        button(a,footer(),w,end-footer(),label,active,hint,action);
    }
    private void paging(int a,int w,int page,int count,boolean index,java.util.function.IntConsumer go){
        if(count<2)return;
        int total=Math.min(w,index?86:108);
        int left=a+(w-total)/2,edge=index||total<85?17:26;
        String prev=edge==17?"<":"上页",next=edge==17?">":"下页";
        int right=left+total-edge,ty=footer()+(end-footer()-10)/2;
        if(page>0)foot(left,edge,prev,false,"翻向上一页",()->go.accept(page-1));
        else center(prev,left+edge/2,ty,edge,BROWN);
        if(page+1<count)foot(right,edge,next,true,"继续阅读",()->go.accept(page+1));
        else center(next,right+edge/2,ty,edge,BROWN);
        center((page+1)+"/"+count,left+total/2,ty,total-2*edge-2,INK);
    }
    /** Measurements relative to the letter, independent of the register.
     * Leave the entire body height intact for the usual short headings.
     * A long name gets its own line before the tabs instead of a smaller font. */
    record TabRow(int x,int y,int pitch,int height,int headingWidth,int ruleY){
        static final int GAP=3;
        int width(){return pitch-GAP;}
        int left(int i){return x+i*pitch;}
        static TabRow place(int width,boolean tight,int heading,int widest,int count){
            int head=tight?18:23,h=tight?15:17;
            int min=Math.max(32,widest+10);
            int room=width-head-4-heading-6;
            if(room>=count*min){
                int slot=Math.min(Math.max(46,min),room/count);
                int x=width-slot*count+GAP;
                return new TabRow(x,(head-h)/2,slot,h,x-5,head);
            }
            int slot=Math.min(Math.max(52,min),(width+GAP)/count);
            return new TabRow((width+GAP-count*slot)/2,head+1,slot,h,width,head+h+4);
        }
    }
    private int title(String text,int side,int a,int w){
        int h=tight?18:23,bar=h,head=w;
        int[] pages=selected==null?NO_TABS:tabs(selected);
        if(pages.length>0){
            int widest=0;
            for(int id:pages)widest=Math.max(widest,book.measure(FamilyPages.childTab(id)));
            TabRow row=TabRow.place(w,tight,book.measure(text),widest,pages.length);
            head=row.headingWidth();bar=row.ruleY();
            for(int i=0;i<pages.length;i++){
                int id=pages[i];
                button(a+row.left(i),top+row.y(),row.width(),row.height(),FamilyPages.childTab(id),
                    id==selected,null,()->turnChild(id));
            }
        }
        seal(side,a+h/2,top+h/2-1,h);
        text(text,a+h+4,top+(h-11)/2,head-h-5,RED);
        rule(a,top+bar,w);
        if(book.measure(text)>head-h-5)book.info(a,top,head,h,text);
        return top+bar+(tight?4:6);
    }
    private List<String> rowsFor(String text,int width){
        var key=new TextKey(text,width,CampaignType.book());
        var cached=wrapped.get(key);
        if(cached!=null)return cached;
        if(text.contains("    "))text=cn.blockcrown.sim.BookRows.align(text,width,book::measure);
        var lines=ReportLines.fields(text,width,book::measure);
        if(lines.isEmpty())lines=text.contains("“")?book.spokenLines(text,width):book.lines(text,width);
        if(wrapped.size()>=256)wrapped.clear();
        wrapped.put(key,lines);
        return lines;
    }
    private void append(List<Line> lines,String text,int span,int color){
        append(lines,text,span,color,null);
    }
    private void append(List<Line> lines,String text,int span,int color,Quote quote){
        if(text==null||text.isBlank())return;
        for(String part:text.split("\n"))for(String row:rowsFor(part,span-3))lines.add(new Line(row,color,quote,0));
    }
    private void longTitle(List<Line> lines,int w,int span){
        if(book.measure(heading)>w-(tight?18:23)-5)append(lines,heading,span,RED);
    }
    private int rows(int begin){return Math.max(1,(footer()-begin-3)/pitch);}
    // A quote can wrap across several rows. Advance between speakers only
    // after the portrait has actually finished speaking. Keep the final
    // speaker in view and never turn an open page into a repeating scene.
    private Quote reading;
    private int utterance,speechLeaf=-1,speechPage=-1;
    private View speechView;
    private boolean anotherVoice;
    private void follow(List<Line> lines,int first,int last){
        int page=selected==null?-1:selected;
        if(page!=speechPage||view!=speechView||leaf!=speechLeaf){
            speechPage=page;speechView=view;speechLeaf=leaf;
            reading=null;utterance=0;
        }
        Quote lead=null,previous=null,here=null,next=null;
        anotherVoice=false;
        int number=0;
        for(int i=first;i<last;i++){
            Quote q=lines.get(i).quote();
            if(q==null||q==previous)continue;
            if(lead==null)lead=q;
            if(q.id()!=lead.id())anotherVoice=true;
            if(number==utterance)here=q;
            if(number==utterance+1)next=q;
            number++;previous=q;
        }
        if(reading==null||!reading.equals(here)){
            reading=lead;utterance=0;
        }else{
            reading=here;
            if(next!=null&&ConversationPortrait.finished(here.words())){
                reading=next;utterance++;
            }
        }
    }
    private static final Line SPACE=new Line("",BROWN,null,0);
    private void keepParagraphs(List<Line> lines,int capacity){
        if(lines.size()<=capacity||!familyPage()||selected!=FamilyPages.SEAL&&!child(selected))return;
        for(int i=0;i<lines.size();){
            int limit=i+1;
            Line lead=lines.get(i);
            if(lead.quote()!=null){
                while(limit<lines.size()&&lines.get(limit).quote()==lead.quote())limit++;
            }else if(lead.panelWidth()>0){
                while(limit<lines.size()&&lines.get(limit).panelWidth()>0)limit++;
            }
            int pad=cn.blockcrown.sim.BookRows.padding(i,limit-i,capacity);
            if(pad>0)lines.addAll(i,java.util.Collections.nCopies(pad,SPACE));
            i=limit+pad;
        }
    }
    private int body(List<Line> lines,int a,int begin){
        return body(lines,a,begin,0);
    }
    private static boolean breakBefore(List<Line> lines,int i){
        Line row=lines.get(i),previous=lines.get(i-1);
        return row!=SPACE&&previous!=SPACE&&(previous.color()!=row.color()||
            row.quote()!=null&&row.quote()!=previous.quote());
    }
    private int body(List<Line> lines,int a,int begin,int choices){
        int spaceLeft=footer()-begin;
        int compact=cn.blockcrown.sim.BookRows.choicePitch(spaceLeft,lines.size(),pitch,choices);
        int step=compact>0?compact:pitch;
        int available=spaceLeft-(compact>0?cn.blockcrown.sim.BookRows.choiceStrip(choices):3);
        int count=Math.max(1,available/step);
        keepParagraphs(lines,count);
        leaves=Math.max(1,(lines.size()+count-1)/count);
        leaf=clamp(leaf,leaves);
        int first=leaf*count,last=Math.min(lines.size(),first+count),y=begin;
        int free=available-(last-first)*step;
        int breaks=0;
        for(int i=first+1;i<last;i++)if(breakBefore(lines,i))breaks++;
        follow(lines,first,last);
        for(int i=first;i<last;i++){
            Line row=lines.get(i);
            if(row==SPACE){y+=step;continue;}
            if(i>first&&free>0&&breakBefore(lines,i)){
                int space=Math.min((free+breaks-1)/breaks,tight?3:6);
                y+=space;free-=space;breaks--;
            }
            if(anotherVoice&&reading!=null&&reading==row.quote())
                g.fill(a-3,y-1,a-1,y+step-1,0x9d8d4c23);
            if(row.panelWidth()>0){
                int right=a+row.panelWidth();
                g.fill(a,y-1,right,y+step-1,0x16443315);
                if(i==first||lines.get(i-1).panelWidth()==0)g.fill(a,y-2,right,y-1,0x80745230);
                g.fill(a,y-1,a+2,y+step-1,0xbc89643b);
                book.text(g,row.text(),a+6,y,row.color());
            }else book.text(g,row.text(),a+1,y,row.color());
            y+=step;
        }
        return y;
    }
    // Keep the whole roster within one click even when the index column folds away.
    private void comrades(int a,int w){
        int h=tight?15:17,y=top+(tight?1:2);
        int slot=Math.min(71,(w-(tight?18:23)-book.measure(heading)-13)/3);
        if(slot<36)return;
        int start=a+w-3*slot;
        if(profile(selected)){
            int i=selected-FIRST_MATE;
            int prev=FIRST_MATE+(i+ComradeLook.COUNT-1)%ComradeLook.COUNT;
            int next=FIRST_MATE+(i+1)%ComradeLook.COUNT;
            button(start,y,slot-2,h,"上一位",false,ComradeLook.name(prev-FIRST_MATE),()->target(2,prev));
            button(start+slot,y,slot-2,h,"下一位",false,ComradeLook.name(next-FIRST_MATE),()->target(2,next));
            button(start+2*slot,y,slot-2,h,"返回名册",false,"军旅名册",()->target(2,MusterRoll.SERVICE));
            return;
        }
        for(var mate:registers.get(2))if(profile(mate.id())){
            int i=mate.id()-FIRST_MATE;
            String status=mate.status();
            String label=mate.title()+" "+Cohort.stateName(c.roll.status(i));
            button(start+i*slot,y,slot-2,h,book.measure(label)<=slot-5?label:mate.title(),mate.hot(),
                mate.title()+"    "+status,()->target(2,mate.id()));
        }
    }
    private void portrait(int speaker,int x,int y,int width){
        boolean same=profile(selected);
        int h=Math.min(footer()-y-(same?7:20),width*3/2);
        String name;
        Quote visible=reading;
        if(visible!=null&&(KinPortrait.speaker(visible.id())||family(visible.id())||
            child(selected)))speaker=visible.id();
        if(KinPortrait.speaker(speaker)){
            var child=sitter(speaker);
            if(child==null)return;
            voice=visible==null?"":visible.words();
            boolean atCourt=selected!=null&&selected==FamilyPages.SEAL;
            ConversationPortrait.relative(g,c,child,atCourt,x+2,y+2,width-4,h,voice);
            name=child.name();
        }else if(comrade>=0){
            int id=visible==null?comrade:visible.id();
            String words=visible==null?"":visible.words();
            ConversationPortrait.comrade(g,farewell!=null?farewell:c,id,x+2,y+2,width-4,h,words,selected);
            name=ComradeLook.name(id);
        }else if(family(speaker)){
            int id=speaker-FIRST_KIN;
            voice=visible==null?"":visible.words();
            ConversationPortrait.household(g,c,id,x+2,y+2,width-4,h,voice);
            name=Household.name(id);
        }else{
            voice=visible!=null&&visible.id()==speaker?visible.words():"";
            boolean peer=speaker>=Roadfolk.ALL.length;
            int id=peer?speaker-Roadfolk.ALL.length:speaker;
            ConversationPortrait.draw(g,c,peer,id,x+2,y+2,width-4,h,voice);
            name=Stories.name(speaker);
        }
        if(!same)center(name,x+width/2,y+h+7,width,INK);
    }
    /** Keep the question and the cost on screen together when space permits.
     * Choosing here still opens the same confirmation as the paged list. */
    private int inlineCount(Stories.Option[] options){
        boolean familyChoice=selected!=null&&(selected>=740&&selected<=749||child(selected));
        return (military()||familyChoice)&&!profile(selected)&&selected!=MusterRoll.SERVICE?options.length:0;
    }
    private boolean answers(Stories.Option[] options,int a,int start,int width){
        int total=inlineCount(options);
        if(total==0||total>3||leaves!=1)return false;
        int step=Math.min(32,(footer()-start-5)/total);
        if(step<25)return false;
        int b=footer()-total*step-3;
        for(var option:options){
            boolean ready=option.available()&&!besieging();
            String hint=ready?option.hint():option.available()?"围城期间只能查看":option.blocked();
            boolean hot=book.link(a,b,width,step-2,guard(()->{
                bookmark=leaf;leaf=choicePage=0;review=option;view=View.CHECK;
            }));
            g.fillGradient(a,b,a+width,b+step-2,hot?0xff755039:0x396c4929,hot?0xff47321f:0x226c4929);
            g.fill(a,b,a+2,b+step-2,ready?GREEN:RED);
            int mid=b+(step-2)/2;
            Heraldries.shine(g,a+8,mid-5,2,hot?GOLD:ready?GREEN:RED);
            text(option.label(),a+15,mid-10,width-18,hot?LIGHT:INK);
            text(hint,a+15,mid+1,width-18,hot?GOLD:ready?GREEN:RED);
            if(hot)book.tip(option.label(),hint,ready?"点击核对，确认后再生效":"查看条件");
            b+=step;
        }
        return true;
    }
    // Older saves put the heading on the same line as a reply. Match only
    // a whole answer or its delimited tail, never a surname or a numeric suffix.
    private static boolean replyTail(String message,String answer){
        if(answer==null||answer.isBlank()||message.length()<answer.length()||!message.endsWith(answer))return false;
        int i=message.length()-answer.length();
        return i==0||message.charAt(i-1)=='\n'||i>=3&&message.regionMatches(i-3," · ",0,3);
    }
    private static boolean repeated(String message,Council.Sheet sheet){
        if(message==null||message.isBlank()||sheet==null)return false;
        if(replyTail(message,sheet.subtitle()))return true;
        String previous="";
        for(String s:sheet.lines()){
            if(replyTail(message,s))return true;
            if(s.startsWith("旧契")||s.startsWith("界石")||s.startsWith("邻人证词")){
                int start=s.startsWith("邻人证词")?4:2;
                if(s.startsWith(" · ",start))start+=3;
                else if(s.startsWith("，",start)||s.startsWith("：",start))start++;
                String proof=s.substring(start).stripLeading();
                if(!proof.isBlank()&&message.startsWith(proof))return true;
            }
            if(!previous.isBlank()&&s.contains("：“")&&replyTail(message,previous+" "+s))return true;
            previous=s;
        }
        return false;
    }
    boolean answeredAtHome(){
        return familyPage()&&view==View.CLOSED&&receipt!=null;
    }
    boolean repeated(String message){
        return military()&&view==View.LETTER&&selected!=null&&selected==sheetId&&repeated(message,document);
    }
    private boolean familyPage(){return selected!=null&&selected>=700&&selected<800;}
    private String familyAction(){
        if(selected>=710&&selected<718)return "说话与差事";
        return switch(FamilyPages.childRoot(selected)){
            case 700->"更改称呼";
            case 720->"筹办婚礼";
            case 730->"取家名";
            case 731->"料理家宅";
            case 732,733,735,747,749->"商量";
            case FamilyPages.SEAL->Council.sealMenu();
            default->"回应";
        };
    }
    private static String localAction(Stories.Option[] options){
        int first=options[0].packet()&31;
        if(first==17)return "交粮";
        return first>=18||first==5?"查访与裁断":first==1?"商议修井":first==9?"商议军粮":"处置逃兵";
    }
    private String agreement(int id,int packet){
        if(id==Commons.LOCAL){
            int action=packet&31;
            if(action>=18)return "去查访";
            if(action==17)return "确认交粮";
            if(action>=5&&action<=8)return "确认裁断";
            if(action==12)return "接下护送";
            return "确认处理";
        }
        if(!familyPage())return "确认执行";
        if(id==720)return switch(packet&31){case 12,20->"签下婚书";case 13->"确认退婚";default->"就这么办";};
        if(id==732&&(packet&31)==5)return "确认和离";
        if(id>=710&&id<718)return switch(packet&31){
            case 3->"把信寄出";case 4,20->"接下差事";case 22->"定下婚期";case 29->"确认退婚";default->"答复";
        };
        return "就这么办";
    }
    private String profileButton(int id){
        return switch(c.roll.status(id-FIRST_MATE)){
            case Cohort.CAPTURED->"营救";
            case Cohort.DEAD->"遗物";
            default->"去留";
        };
    }
    private void serviceDetails(List<Line> lines,int span){
        var m=c.roster.get(c,selected-FIRST_MATE+1);
        if(m==null)return;
        int r=m.role;boolean kit=m.issued(c);
        append(lines,m.joined>0?"第 "+m.joined+" 日"+(m.origin>=0?"在"+c.sites.get(m.origin).name+"入队":"入队（"+m.sourceLabel()+"）"):"旧册未记入队日期",span,BROWN);
        int skill=Discipline.stored(m);
        append(lines,"兵种    "+Campaign.UNITS[r],span,BROWN);
        append(lines,"生命    "+TroopKit.health(r,kit,m.fights)+" 点",span,GREEN);
        append(lines,"护甲    "+(TroopKit.armour(r,kit)+Discipline.armour(skill))+" 点",span,GREEN);
        if(skill!=0)append(lines,Discipline.name(skill)+"（"+Discipline.effect(skill)+"）",span,GREEN);
    }
    /** An event can stay pending while the player checks the soldiers and pay. */
    private void musterButtons(int a,int w){
        int current=selected;
        int free=w-(tight?18:23)-book.measure(heading)-11;
        int h=tight?15:17,y=top+(tight?1:2);
        if(free<40)return;
        int slot=Math.min(78,free/2);
        if(slot<40){
            button(a+w-38,y,38,h,"军伍",false,"在花名册里查看装备、征兵升级",()->book.muster(current,false));
            return;
        }
        int r=a+w;
        button(r-slot*2,y,slot-2,h,slot>=53?"花名册 B":"花名册",false,
            "查看部下、装备、日饷与参战记录",()->book.muster(current,false));
        button(r-slot,y,slot,h,slot>=45?"征兵升级":"征兵",false,
            "查看兵源和晋升条件，军旅答复仍然保留",()->book.muster(current,true));
    }
    static int questionEdge(int width,int count,int index){return index*width/count;}
    private int questions(int a,int w,int y){
        int h=tight?15:17;
        for(int q=1;q<=questionCount;q++){
            int choice=q,left=a+questionEdge(w,questionCount,q-1),right=a+questionEdge(w,questionCount,q);
            button(left,y,right-left-2,h,FamilyTalk.label(q),q==question,q==question?null:FamilyTalk.hint(q),()->{
                if(pending!=null||selected==null||!FamilyTalk.page(selected)||choice>FamilyTalk.count(c,selected))return;
                question=choice;sheetId=-1;leaf=bookmark=choicePage=utterance=0;
                review=null;notice="";reading=null;speechPage=-1;
            });
        }
        return y+h+(tight?3:5);
    }
    private void letter(Council.Sheet sheet,int a,int w){
        int begin=title(heading,sheet.faction(),a,w);
        if(FamilyTalk.page(selected)&&questionCount>0)begin=questions(a,w,begin);
        if(selected==MusterRoll.SERVICE||profile(selected))comrades(a,w);
        else if(military()&&selected>MusterRoll.SERVICE&&(selected<=MusterRoll.ERRAND||selected==MusterRoll.EXILE))musterButtons(a,w);
        else if(selected==FamilyPages.HOUSE&&c.household.married(c.household.partner())){
            int free=w-(tight?18:23)-book.measure(heading)-11;
            int width=Math.min(free,book.measure(SideWords.GO_PARTNER)+16);
            if(width>=book.measure(SideWords.GO_PARTNER)+4)
                button(a+w-width,top+(tight?1:2),width,tight?15:17,SideWords.GO_PARTNER,false,SideWords.EW_OTHER,
                    ()->target(Council.KINSHIP,FamilyPages.HOME_LIFE));
        }
        int speaker=sheet.speaker()<0&&firstYoung>=0?firstYoung:sheet.speaker();
        boolean portrait=comrade>=0||family(speaker)||KinPortrait.speaker(speaker)||speaker>=0&&speaker<Roadfolk.ALL.length+Dominion.LORDS.length;
        int cw=tight?Math.min(79,w*3/10):Math.min(108,Math.max(98,w*34/100));
        int inset=portrait?cw+9:0,span=w-inset;
        var lines=new ArrayList<Line>();
        longTitle(lines,w,span);
        boolean elderEcho=selected==744&&sheet.speaker()>=0&&!c.household.recentVisit(c).isBlank()&&notice.endsWith(c.household.recentVisit(c));
        if(!notice.isBlank()&&!elderEcho&&!repeated(notice,sheet))append(lines,notice,span,RED);
        if(!localHeading(sheet))append(lines,sheet.subtitle(),span,GREEN);
        if(profile(selected))serviceDetails(lines,span);
        String[] original=sheet.lines();
        for(int i=0;i<original.length;i++){
            String line=original[i];
            int ink=military()&&!line.contains("“")?BROWN:INK;
            if(selected==MusterRoll.ROLL&&(line.contains(" +")||line.startsWith("付 12 银")))ink=GREEN;
            if(selected==Oarsman.PAGE&&oar!=null&&oar.focus()==i){
                leaf=lines.size()/rows(begin);
                oar=null;
            }
            append(lines,line,span,ink,quotes==null?null:quotes[i]);
        }

        int start=a,limit=a+w;
        if(narrow&&returnToDesk==null){
            foot(start,34,"目录",false,"查看本栏全部事项",this::list);start+=37;
        }
        int place=sheet.place();
        if(place>=0&&place<c.sites.size()){
            String town=c.sites.get(place).name;
            boolean named=sheet.subtitle().contains(town)||heading.contains(town);
            for(String line:sheet.lines())if(line.contains(town)){named=true;break;}
            if(!named)
                append(lines,(c.here==place? "已到":"地点  ")+town,span,BROWN);
            if(selected!=null&&(selected==720||selected==732)&&c.here==place&&c.career.attached<0&&c.household.feast()>0&&c.household.ceremony(c,place)&&c.household.present(c,c.household.partner())){
                foot(start,30,"赴宴",true,"进入婚宴，右键与亲友见面",book::enterFeast);start+=33;
            }else{foot(start,30,"定位",false,"在舆图上查看"+town,()->book.locate(place));start+=33;}
            if(place!=c.here&&!besieging()){
                foot(start,30,"前往",false,"率队前往"+town,()->book.go(place));start+=33;
            }
        }
        int last=body(lines,a+inset,begin,inlineCount(sheet.options()));
        boolean inline=answers(sheet.options(),a+inset,last,span);
        if(portrait)portrait(speaker,a,begin,cw);
        else ConversationActor.dismissComrade();
        int total=sheet.options().length;
        if(total>0&&!inline){
            int count=available(sheet.options());
            String label=profile(selected)?profileButton(selected):count==0?"查看条件":
                selected==Commons.LOCAL?localAction(sheet.options()):familyPage()?familyAction():!military()?"可选 "+count+" 项":
                "答复 "+count+" 项";
            int width=Math.max(profile(selected)?42:77,book.measure(label)+10);
            foot(limit-width,width,label,count>0,
                "共 "+total+" 项，当前能选 "+count+" 项。查看条件和代价",()->{bookmark=leaf;leaf=choicePage=0;view=View.ACTIONS;});
            limit-=width+3;
        }
        if(selected==MusterRoll.SERVICE||profile(selected)){
            boolean roster=selected==MusterRoll.SERVICE;
            int member=selected-FIRST_MATE+1;
            int free=limit-start-(leaves>1?88:0);
            if(free>=38){
                int width=Math.min(free,100);
                String label=roster?"征兵与升级":comrade>=0?"装备、晋升与交谈":"查看兵籍";
                foot(start,width,book.measure(label)>width-5?"军伍":label,true,
                     "打开军伍查看"+label,roster?book::enlist:()->book.inspect(member));
                start+=width+3;
            }
        }
        paging(start,limit-start,leaf,leaves,false,p->leaf=p);
    }

    private void actions(Council.Sheet sheet,int a,int w){
        var options=sheet.options();
        if(options.length==0){
            view=View.LETTER;leaf=0;notice="可选行动已更新";letter(sheet,a,w);return;
        }
        int begin=title(heading,sheet.faction(),a,w),space=footer()-begin-2;
        int rows=Math.max(1,space/(tight?26:34)),step=Math.min(41,space/rows);
        choicePages=(options.length+rows-1)/rows;
        choicePage=clamp(choicePage,choicePages);
        int first=choicePage*rows;
        for(int j=0;j<rows&&first+j<options.length;j++){
            var choice=options[first+j];
            int y=begin+j*step,h=step-2,cy=y+h/2;
            boolean hover=book.link(a,y,w,h,guard(()->{review=choice;view=View.CHECK;leaf=0;}));
            boolean ready=choice.available()&&!besieging();
            g.fill(a,y,a+w,y+h,hover?0xff564029:ready?0x32976a32:0x1e452d20);
            g.fill(a,y,a+2,y+h,ready?GREEN:BRASS);
            Heraldries.shine(g,a+10,cy,3,hover?GOLD:ready?GREEN:RED);
            if(!ready)Heraldries.shine(g,a+10,cy,1,hover?INK:LIGHT);
            String hint=ready?choice.hint():choice.available()?"围城期间只能查看":choice.blocked();
            text(choice.label(),a+18,cy-10,w-22,hover?LIGHT:INK);
            text(hint,a+18,cy+1,w-22,hover?GOLD:ready?BROWN:RED);
            if(hover&&(book.measure(choice.label())>w-22||book.measure(hint)>w-22))
                book.tip("点选后查看全文与条件");
        }
        foot(a,59,"返回详情",false,"查看原文",()->{view=View.LETTER;leaf=bookmark;});
        paging(a+63,w-63,choicePage,choicePages,false,p->choicePage=p);
    }

    private static boolean unchanged(Stories.Option[] options,Stories.Option old){
        for(var option:options)if(option.packet()==old.packet()&&option.available()==old.available()
             &&option.label().equals(old.label())&&option.hint().equals(old.hint())
             &&option.blocked().equals(old.blocked()))return true;
        return false;
    }
    private void check(Council.Sheet sheet,int a,int w){
        int begin=title(heading,sheet.faction(),a,w);
        var rows=new ArrayList<Line>();
        var option=review;
        boolean same=unchanged(sheet.options(),option);
        var facts=same&&familyPage()?cn.blockcrown.sim.FamilyPages.review(c,selected,option):null;
        longTitle(rows,w,w);
        append(rows,option.label(),w,INK);
        if(same){
            append(rows,option.hint(),w,GREEN);
            if(!option.blocked().isBlank())append(rows,option.blocked(),w,RED);
            if(besieging())append(rows,"围城期间只能查看，解围后可再议。",w,RED);
            if(facts==null&&!localHeading(sheet)&&!sheet.subtitle().equals(option.hint()))append(rows,sheet.subtitle(),w,BROWN);
        }else append(rows,"条件已有变化，请返回重新选择。",w,RED);
        // Preserve the final line for the balance even on a tight review page.
        // The offer's full price or deficit above stays visible before signing.
        if(facts!=null){
            for(String fact:facts){
                if(selected==FamilyPages.SEAL&&fact.contains("    ")&&!fact.contains("“")){
                    for(String field:rowsFor(fact,w-12))rows.add(new Line(field,GREEN,null,w));
                }else append(rows,fact,w,fact.contains("“")?INK:BROWN);
            }
        }
        else if((rows.size()+1)%rows(begin)==0){
            append(rows,"当前声望 "+c.renown+" 点，余银 "+c.gold+" 银。",w,BROWN);
        }else{
            append(rows,cn.blockcrown.sim.BookRows.line("声望",c.renown+" 点"),w,BROWN);
            append(rows,cn.blockcrown.sim.BookRows.line("余银",c.gold+" 银"),w,BROWN);
        }
        body(rows,a,begin);
        if(pending!=null){
            center("等待回音",a+w/2,footer()+2,w,BROWN);return;
        }
        foot(a,61,"返回选项",false,"不提交，重新选择",()->{view=View.ACTIONS;review=null;leaf=0;});
        paging(a+63,w-135,leaf,leaves,false,p->leaf=p);
        if(same&&option.available()&&!besieging()&&leaf==leaves-1){
            int id=selected;
            foot(a+w-68,68,agreement(id,option.packet()),true,"提交所选行动",()->{
                pending=c;sent=Util.getMillis();
                Net.send("council",id,option.packet());
            });
        }else center(!same?"已变更":besieging()?"围城中":!option.available()?"条件未足":"请读下页",a+w-34,footer()+2,68,RED);
    }

    private void closed(int a,int w){
        if(receipt!=null){
            int begin=title(receipt.title(),receipt.faction(),a,w);
            var rows=new ArrayList<Line>();
            int actor=receipt.speaker();
            int cw=tight?Math.min(79,w*3/10):Math.min(108,Math.max(98,w*34/100));
            if(actor<0&&familyPage())for(String line:receipt.lines()){
                int id=KinPortrait.speaking(c,selected,line);
                if(id>=0){actor=id;break;}
            }
            boolean teaching=child(selected)&&
                actor>=0&&actor<Roadfolk.ALL.length;
            boolean spoken=teaching||KinPortrait.speaker(actor)||family(actor)||military()&&actor>=8&&actor<8+Dominion.LORDS.length;
            comrade=-1;
            boolean signed=military()&&!spoken&&selected!=null&&profile(selected);
            if(signed){
                int id=selected-FIRST_MATE;
                if(ComradeLook.present(farewell!=null?farewell:c,id))comrade=id;
            }else if(military()&&!spoken)for(String line:receipt.lines()){
                Quote q=quote(line);
                if(q!=null){comrade=q.id();break;}
            }
            int inset=spoken||comrade>=0?cw+9:0;
            if(!receipt.subtitle().isBlank()){
                String hint=receipt.subtitle();
                // If the cost wraps, keep the signed number with its label.
                if(book.measure(hint)>w-inset-3&&hint.contains(" · ")){
                    int at=hint.lastIndexOf(" · ");
                    hint=hint.substring(0,at)+"\n"+hint.substring(at+3);
                }
                append(rows,hint,w-inset,GREEN);
            }
            for(String line:receipt.lines()){
                if(familyPage()&&line.contains("    ")&&!line.contains("“")){
                    int panel=w-inset;
                    for(String field:rowsFor(line,panel-12))rows.add(new Line(field,GREEN,null,panel));
                    continue;
                }
                int q=line.indexOf('“'),e=line.lastIndexOf('”');
                Quote speech;
                if(teaching){
                    speech=relativeLine(selected,line);
                    if(speech==null&&line.startsWith(Roadfolk.ALL[actor].name()+"：“")&&e>q)
                        speech=new Quote(actor,line.substring(q+1,e));
                }else if(KinPortrait.speaker(actor))speech=relativeLine(selected,line);
                else if(family(actor)){
                    boolean belongs=line.startsWith(Household.name(actor-FIRST_KIN)+"：“");
                    speech=belongs&&e>q?new Quote(actor,line.substring(q+1,e)):null;
                }else if(signed)speech=signedMate(comrade,line);
                else speech=comrade>=0?quote(line):spoken?attributed(actor,line):null;
                int tint=speech==null&&q<0?BROWN:INK;
                if(selected==FamilyPages.SEAL&&speech==null&&q>=0)tint=GREEN;
                append(rows,line,w-inset,tint,speech);
            }
            body(rows,a+inset,begin);
            if(spoken||comrade>=0){
                portrait(actor,a,begin,cw);
            }
            returnButton(a);
            paging(a+64,w-64,leaf,leaves,false,p->leaf=p);
            return;
        }
        int begin=title("事项已更新",-1,a,w);
        var rows=new ArrayList<Line>();
        append(rows,heading,w,INK);
        append(rows,notice.isBlank()?"此项已不在当前目录中。":notice,w,BROWN);
        body(rows,a,begin);
        returnButton(a);
        paging(a+64,w-64,leaf,leaves,false,p->leaf=p);
    }
}

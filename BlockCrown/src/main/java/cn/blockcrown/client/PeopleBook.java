package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.*;
import net.minecraft.client.gui.GuiGraphics;
import java.util.List;
import static cn.blockcrown.sim.Dominion.*;

/** Parchment conversation and address book. A click sends only the decision currently on the page. */
final class PeopleBook {
    static final int INK=0xff36271c,BROWN=0xff715036,PINE=0xff284838,RED=0xff833927,
        CREAM=0xfff7e4b8,GOLD=0xffebc67b,BRASS=0xff9e7946,SHADOW=0x75352418;
    static final int PER_PAGE=8;
    static int pages(int count){return (count+PER_PAGE-1)/PER_PAGE;}
    static boolean inField(Campaign c,Campaign.Party p){
        return p!=null&&p.count>0&&!c.compact.absent(c,p.hero);
    }
    static int flip(int id,int delta,int count){
        int page=Math.floorMod(id/PER_PAGE+delta,pages(count));
        return Math.min(count-1,page*PER_PAGE+id%PER_PAGE);
    }
    private final CampaignScreen book;
    private final StoryBook chronicle;
    private final ParleyBook parley;
    private final WagonBook wagon;
    private record Listing(String place,String role,String badge,int tint,String[] hint){}
    private Listing[] directory;
    private Campaign indexed;
    private Campaign oarSource;
    private Council.Entry oar;
    private static final int FAMILY_COUNT=8;
    private GuiGraphics g;
    private Campaign c;
    private int x,y,w,h,id,confirm=-1,edition,night=-2;
    private boolean nobles,index,story,family,negotiating,field;
    PeopleBook(CampaignScreen screen){
        book=screen;chronicle=new StoryBook(screen,this);parley=new ParleyBook(screen,this);
        wagon=new WagonBook(screen,this);
    }
    void open(boolean nobility,int person){
        family=false;nobles=nobility;id=Math.floorMod(person,count());
        mode(false,false);
    }
    void openFamily(int person){
        family=true;nobles=false;id=Math.floorMod(person,FAMILY_COUNT);
        mode(false,false);
    }
    void openWagon(int page){
        boolean keep=!family&&!nobles;
        open(false,keep?id:0);
        night=Math.max(-1,page);
        index=true;wagon.open(night);
    }
    void returnDirectory(){mode(true,false);}
    void openParley(int hero){
        open(true,hero);negotiating=true;
    }
    void openEncounter(){
        edition++;field=true;parley.reset();
    }
    boolean inParley(){return field;}
    void leaveEncounter(){
        // Campaign updates also call this when there is no encounter. Do not
        // dismiss a P confirmation on every turn of the campaign clock.
        if(field){edition++;field=false;parley.reset();}
    }
    void resumeChapter(int key){
        family=false;nobles=key>=Roadfolk.ALL.length;
        id=nobles?key-Roadfolk.ALL.length:key;
        mode(false,true);
    }
    private void mode(boolean list,boolean chapters){
        edition++;index=list;story=chapters&&!family;negotiating=false;field=false;
        night=-2;confirm=-1;chronicle.reset();parley.reset();
    }
    private int count(){return family?FAMILY_COUNT:nobles?LORDS.length:Roadfolk.ALL.length;}
    private int relative(){
        if(family)return id;
        if(c.household.partner()>=0)return c.household.partner();
        for(int i=0;i<FAMILY_COUNT;i++)if(c.household.present(c,i))return i;
        return 0;
    }
    private void pick(boolean nobility,int person){
        boolean chapters=story;
        open(nobility,person);
        story=chapters;
    }
    private void group(int which){
        boolean stay=index;
        if(which==2)openFamily(relative());
        else if(which==1)pick(true,nobles?id:Math.max(0,c.career.patron));
        else pick(false,c.tales.preferred(c));
        index=stay;
    }
    void rotate(int delta){
        if(night>=-1){edition++;wagon.rotate(delta);return;}
        boolean stay=index;
        int next=index?flip(id,delta,count()):id+delta;
        if(family)openFamily(next);
        else if(negotiating)openParley(next);
        else pick(nobles,next);
        index=stay;
    }
    void scroll(int delta){
        if(field){parley.scroll(delta);edition++;return;}
        if(night>=-1){edition++;wagon.scroll(delta);return;}
        if(!index&&((family||negotiating)?parley.scroll(delta):story&&chronicle.scroll(delta))){
            edition++;
            return;
        }
        rotate(delta);
    }
    // A key turn or a second mouse event may arrive before the next render.
    // Invalidate the whole old set, including replies on the other tab.
    Runnable guarded(Runnable visit){
        int painted=edition;
        return ()->{if(painted==edition){edition++;visit.run();}};
    }
    void act(int a,int b,int width,int height,String s,boolean on,String hint,Runnable visit){
        book.button(g,a,b,width,height,s,on,hint,guarded(visit));
    }
    void line(String s,int a,int b,int width,int color){book.text(g,book.fit(s,width),a,b,color);}
    void middle(String s,int a,int b,int width,int color){book.middle(g,book.fit(s,width),a,b,color);}
    private String name(int n){return family?Household.name(n):nobles?LORDS[n]:Roadfolk.ALL[n].name();}
    // Both people lead to the very same service sheet. Reading their
    // directory entry must never redeem a meeting or settle an account.
    private int actor(int n){return family?Roadfolk.ALL.length+LORDS.length+n:nobles?Stories.key(true,n):-1;}
    private Council.Entry oar(int n){
        if(!c.relations.oar.listed(c,actor(n)))return null;
        if(oarSource!=c){
            oarSource=c;oar=null;
            for(var item:Council.entries(c,2))if(item.id()==Oarsman.PAGE){oar=item;break;}
        }
        return oar;
    }
    // The U index shows the next speaker. In a personal entry that could
    // repeat this person's name, or name the other speaker when both can talk.
    private String oarStatus(int n,Council.Entry row){
        if(!c.relations.oar.settled())return row.status();
        return c.relations.oar.ready(c,actor(n))?"可交谈":"往事";
    }
    private void oarButton(int n,Council.Entry row,int left,int top,int width,int height){
        act(left,top,width,height,row.title(),c.relations.oar.ready(c,actor(n)),
            name(n)+"的军旅记录《"+row.title()+"》（"+oarStatus(n,row)+"）",()->book.service(row.id()));
    }
    private int side(int n){return family?c.household.side(c,n):nobles?lord(c,n).faction:n;}
    private boolean missing(int who){return !family&&!nobles&&c.stories.vanished(who);}
    /** A fading set of footprints belongs to the record, not to a present speaker. */
    void tracks(int left,int top,int width,int height){
        g.fill(left-1,top-1,left+width+1,top+height+1,0xff8a7048);
        g.fillGradient(left,top,left+width,top+height,0xffdad9c6,0xffc0c6bb);
        int size=Math.min(width,height),u=Math.max(1,size/36);
        for(int step=0;step<5;step++){
            int a=left+width/2+(step-2)*size/16+(step%2==1?u:-u);
            int b=top+height/2+(2-step)*size/8;
            int color=((180-step*31)<<24)|0x493c31;
            g.fill(a-u,b-2*u,a+u,b,color);
            g.fill(a-u,b+u,a+u,b+2*u,color);
        }
    }
    enum Speaker { PERSON, ENVOY, SAIR }
    String speaker(int left,int top,int width,int end,String words,String note,Speaker lead,int person){
        int room=end-top;
        boolean envoy=lead==Speaker.ENVOY,sair=lead==Speaker.SAIR;
        boolean absent=missing(id),second=envoy&&c.stories.tasks.topic()==1;
        boolean traveller=!envoy&&!absent&&!nobles;
        boolean caption=!sair&&room>=width+28;
        boolean status=traveller&&!note.isBlank()&&(!c.tales.with(id)||c.tales.pending(id));
        boolean extra=status&&room>=width+42;
        int height=room-(extra?47:caption?34:20);
        int crest=envoy?c.compact.decrees.effective(second?3:1):side(person);
        if(absent){
            ConversationActor.dismiss();
            tracks(left,top,width,height);
        }else if(sair){
            ConversationPortrait.sair(g,c,left,top,width,height,words);
        }else{
            if(envoy)ConversationPortrait.envoy(g,c,second,left,top,width,height,words);
            else ConversationPortrait.draw(g,c,nobles,person,left,top,width,height,words,!story);
            int badge=Math.max(14,Math.min(23,Math.min(height,width)/6));
            ConversationPortrait.emblem(g,left+width-2-badge/2,top+height-1-badge/2,crest,badge);
        }
        var peer=nobles&&!story&&c.domain.siege<0?lord(c,person):null;
        int locate=inField(c,peer)?Math.max(26,book.measure("定位")+8):0;
        int strip=locate>0?width-locate-2:width;
        if(locate>0&&strip<book.measure(name(person))+1){locate=0;strip=width;}
        int cx=left+strip/2,baseline=top+height+5;
        String label=sair?"赛尔":envoy?ChapterTasks.envoy(c,second):name(person);
        String title=envoy?(crest==CROWN?c.compact.decrees.name():Campaign.FACTIONS[crest]):
            absent?"往事":nobles?TITLES[person]:Roadfolk.occupation(c,person);
        int space=(strip-book.measure(label))/2-6;
        if(space>=8){
            g.fill(left+2,baseline+4,left+space,baseline+5,0x96865c32);
            g.fill(left+strip-space,baseline+4,left+strip-2,baseline+5,0x96865c32);
            Heraldries.shine(g,left+space,baseline+4,1,BRASS);
            Heraldries.shine(g,left+strip-space,baseline+4,1,BRASS);
        }
        middle(label,cx,baseline,strip,INK);
        cx=left+width/2;
        if(locate>0){
            int position=c.parties.indexOf(peer);
            act(left+width-locate,baseline-2,locate,13,"定位",false,
                near(c,peer)+"。只查看军团位置，不追击。",()->book.locateParty(position));
        }
        if(sair)return label;
        if(caption&&traveller){
            // Names and occupations stay separate from temporary news.
            String detail=note;
            int split=detail.indexOf("，");
            if(split>0&&book.measure(detail)>width)detail=detail.substring(0,split);
            middle(status&&!extra?detail:title,cx,baseline+13,width,BROWN);
            if(extra)middle(detail,cx,baseline+26,width,PINE);
        }else if(caption){
            String detail=note.isBlank()?title:note;
            String both=title+"，"+detail;
            middle(!detail.equals(title)&&book.measure(both)<=width?both:detail,cx,baseline+13,width,BROWN);
        }
        book.info(left,baseline-2,strip,end-baseline,label+"（"+title+"）",note);
        return label;
    }
    private void parchment(GuiGraphics gui,Campaign state,int left,int top,int width,int height){
        edition++;g=gui;c=state;x=left;y=top;w=width;h=height;
        g.fill(x+2,y+3,x+w+3,y+h+3,SHADOW);
        g.fill(x,y,x+w,y+h,0xffb3945d);
        Heraldries.vellum(g,x+1,y+1,w-2,h-2);
        Heraldries.wood(g,x+1,y+1,w-2,23);
    }
    void drawEncounter(GuiGraphics gui,Campaign state,int left,int top,int width,int height){
        parchment(gui,state,left,top,width,height);
        String other=c.encounter>=0&&c.encounter<c.parties.size()?"（"+c.parties.get(c.encounter).name+"）":"";
        line((c.defence()>=0?cn.blockcrown.sim.DefenceParley.title(c,c.defence()):"阵前交涉")+other,x+11,y+7,w-74,GOLD);
        act(x+w-55,y+4,48,16,"返回",false,"按 Esc 返回遭遇",this::leaveEncounter);
        parley.draw(g,c,c.defence()>=0?Relations.RAMPART:Relations.FIELD,x,y,w,h);
    }
    void draw(GuiGraphics gui,Campaign state,int left,int top,int width,int height){
        parchment(gui,state,left,top,width,height);
        if(night>=-1){wagon.draw(g,c,x,y,w,h);return;}
        int k=Math.max(26,Math.min(46,(w-146)/6)),key=family?-1:Stories.key(nobles,id);
        var errand=index?null:oar(id);
        int seal=errand==null?0:book.measure(errand.title())+8;
        if(errand!=null)k=Math.max(23,Math.min(k,(w-66-14-51-(nobles?2:0)-seal)/(nobles?5:4)));
        int tab=x+14+4*k;
        act(x+6,y+4,k,16,"旅伴",!family&&!nobles,"切至旅伴，优先显示当前托付。",()->group(0));
        act(x+8+k,y+4,k,16,"领主",nobles,"查看各家族的领主，交涉可商议借款",()->group(1));
        act(x+10+2*k,y+4,k,16,"亲友",family,"查看亲友的近况与行踪",()->group(2));
        act(x+12+3*k,y+4,k,16,index?"返回":"名录",index,family?"金色菱形标记能当面交谈的人":"金色菱形标记有新事的人物",()->mode(!index,story));
        boolean reading=story&&!index,ready=!family&&c.stories.ready(c,key);
        String role=family?name(id):Stories.role(c,key),status=family?c.household.stage(c,id):c.stories.status(c,key);
        if(family){
            act(tab,y+4,49,16,Council.TABS[Council.KINSHIP],false,"在" + Council.TABS[Council.KINSHIP] + "页查看来信和委托。",()->book.familyAffairs(index?-1:id));
        }else{
            String talkTab=missing(id)?"手记":!nobles&&c.stories.retired(id)?"近况":"交谈";
            act(tab,y+4,49,16,reading?talkTab:"人物线",reading||ready,
                reading?"返回"+talkTab:Stories.name(key)+"的人物线（"+status+"）",()->mode(false,!reading));
            if(ready&&!reading)Heraldries.shine(g,tab+5,y+11,2,GOLD);
        }
        int counterX=tab+51;
        if(index){
            act(counterX,y+4,k,16,"同袍",false,"在军旅名册查看同期的三位同袍。",book::comrades);
            counterX+=k+2;
        }else if(nobles){
            act(counterX,y+4,k,16,negotiating?"交谈":"交涉",negotiating,
                negotiating?"返回交谈":"查看接见条件、借款、偿付与交涉事项",()->{if(negotiating)open(true,id);else openParley(id);});
            counterX+=k+2;
        }else if(!family&&wagon.hasPages(c)){
            boolean fresh=wagon.attention(c);
            act(counterX,y+4,k,16,"夜话",fresh,"同车夜话、路上闲话与往事",()->openWagon(-1));
            counterX+=k+2;
        }
        if(errand!=null){
            oarButton(id,errand,counterX,y+4,seal,16);
            counterX+=seal;
        }
        counterX+=2;
        boolean canTurn=!index||pages(count())>1;
        int counterW=x+w-(canTurn?66:26)-counterX;
        String title=family?Household.trade(id):nobles?TITLES[id]:Roadfolk.occupation(c,id);
        String number=index?(id/PER_PAGE+1)+"/"+pages(count()):(id+1)+"/"+count();
        String shortTitle=index?(family?"亲友":nobles?"领主":"旅伴"):role;
        String full=(index?shortTitle:reading?status:title)+"  "+number;
        String counter=book.measure(full)<=counterW?full:shortTitle+" "+number;
        if(counterW>=book.measure(number)){
            line(book.measure(counter)<=counterW?counter:number,counterX,y+7,counterW,GOLD);
            if(!index)book.info(counterX,y+4,counterW,16,name(id)+"（"+title+"）",family?status:role+"，人物线"+status,"第 "+(id+1)+" 人，共 "+count()+" 人");
        }
        if(canTurn){
            act(x+w-62,y+4,16,16,"<",false,(index?"上页":"上一人")+"（左方向键）",()->rotate(-1));
            act(x+w-44,y+4,16,16,">",false,(index?"下页":"下一人")+"（右方向键）",()->rotate(1));
        }
        act(x+w-22,y+4,16,16,"×",false,"返回舆图",()->book.showPage(0));
        if(index)directory();
        else if(family||negotiating)parley.draw(g,c,(family?710:800)+id,x,y,w,h);
        else if(story)chronicle.draw(g,c,nobles,id,key,x,y,w,h);
        else talk();
    }
    /** A march target can be on the far side of the map from the actual party. */
    static String near(Campaign c,Campaign.Party p){
        if(p==null)return "不在军中";
        if(!inField(c,p))return Strategy.plan(c,p);
        Campaign.Site closest=null;
        double range=Double.MAX_VALUE;
        for(var site:c.sites){
            double d=(site.x-p.x)*(site.x-p.x)+(site.y-p.y)*(site.y-p.y);
            if(d<range){closest=site;range=d;}
        }
        return closest==null?"野外":(range<=1.65*1.65?"":"近")+closest.name;
    }
    private Listing listing(int n){
        // The UI receives whole snapshots. Build each visible card only once.
        if(indexed!=c){indexed=c;directory=new Listing[FAMILY_COUNT+LORDS.length+Roadfolk.ALL.length];}
        int key=family?Roadfolk.ALL.length+LORDS.length+n:Stories.key(nobles,n);
        if(directory[key]!=null)return directory[key];
        var notes=new java.util.ArrayList<String>();
        String role=family?Household.trade(n):Stories.role(c,key);
        String label=name(n)+"（"+role+"）",place,badge="";
        int tint=BROWN;
        if(family){
            place=c.household.where(c,n);
            notes.add(label);
            notes.add(Household.age(c,n)+" 岁，"+c.household.stage(c,n));
            notes.add(Household.kin(n)+"，"+place);
            if(c.household.present(c,n))tint=PINE;
        }else if(nobles){
            var p=lord(c,n);
            var contact=c.relations.contact(c,n);
            place=near(c,p);
            String lane=contact.channel();
            notes.add(name(n)+"（"+c.country(side(n))+role+"）");
            notes.add("交情 "+c.audience.bonds[n].trust+" 点"+(lane.isEmpty()?"":"，"+lane));
            notes.add(inField(c,p)?place+"，"+Strategy.plan(c,p):place);
            if(contact.debt()>0){
                badge="欠";tint=RED;
            }else if(c.relations.pledged(n)){badge="诺";tint=BROWN;}
            if(c.relations.pledged(n)||contact.debt()>0)notes.add(c.relations.obligations(n));
            if(contact.request()>0){
                if(badge.isEmpty()){badge="借";tint=PINE;}
                notes.add("可向其商借 "+contact.request()+" 银。");
            }else if(!contact.condition().isEmpty())notes.add(contact.condition());
            notes.add("人物线（"+c.stories.status(c,key)+"）");
        }else{
            String status=c.tales.status(c,n);
            place=missing(n)?status:c.tales.travelling(n)?"在队中":c.sites.get(c.tales.where(n)).name;
            if(c.tales.present(c,n))tint=PINE;
            notes.add(name(n)+"（"+Roadfolk.occupation(c,n)+"）");
            notes.add(c.tales.active==n?"同行前往"+status:status);
            notes.add("人物线（"+c.stories.status(c,key)+"）");
        }
        var errand=oar(n);
        if(errand!=null)notes.add("军旅记录《"+errand.title()+"》（"+oarStatus(n,errand)+"）");
        return directory[key]=new Listing(place,label,badge,tint,notes.toArray(String[]::new));
    }
    private void directory(){
        ConversationActor.dismiss();
        int start=id/PER_PAGE*PER_PAGE,count=count(),owner=-1;
        if(family||nobles)for(int n=start;n<Math.min(start+PER_PAGE,count);n++)
            if(oar(n)!=null){owner=n;break;}
        int bench=owner>=0||!family&&!nobles?(h<195?18:23):0;
        int cell=(w-16)/4,step=(h-29-bench)/2;
        for(int i=0;i<PER_PAGE&&start+i<count;i++){
            int n=start+i,a=x+8+i%4*cell,b=y+27+i/4*step;
            Listing row=listing(n);
            int size=Math.max(12,Math.min(cell-(nobles?31:17),step-32));
            boolean hover=book.link(a,b,cell-1,step-2,guarded(()->{if(family)openFamily(n);else pick(nobles,n);}));
            if(hover||n==id)g.fill(a,b,a+cell-1,b+step-2,hover?0x429e5e33:0x22654b2c);
            int l=a+(cell-size)/2,side=side(n);
            var actor=ConversationActor.card(c,nobles,family,n,side);
            if(actor==null)tracks(l,b+4,size,size);
            else{
                ConversationPortrait.card(g,actor,l,b+4,size);
                int crest=Math.min(22,size/2);
                ConversationPortrait.emblem(g,Math.max(a+crest/2+1,l+2),b+size+3-crest/2,side,crest);
            }
            int key=family?-1:Stories.key(nobles,n);
            String label=name(n);
            if((family?c.household.present(c,n):c.stories.ready(c,key))||n==owner&&c.relations.oar.ready(c,actor(n))){
                int pin=a+(cell+size)/2-2;
                Heraldries.shine(g,pin,b+7,5,INK);
                Heraldries.shine(g,pin,b+7,4,GOLD);
                Heraldries.shine(g,pin,b+6,1,CREAM);
            }
            if(!row.badge().isEmpty()){
                int cx=a+(cell-size)/2-9;
                g.fill(cx-6,b+3,cx+6,b+16,row.tint());
                middle(row.badge(),cx,b+5,12,CREAM);
                if(nobles&&!family&&c.relations.debt(n)>0&&c.relations.pledged(n)){
                    int rx=l+size+8,ry=b+Math.min(17,size-8);
                    g.fill(rx-6,ry,rx+6,ry+13,BROWN);
                    middle("诺",rx,ry+2,12,CREAM);
                }
            }
            middle(label,a+cell/2,b+size+8,cell-3,hover?RED:INK);
            middle(row.place(),a+cell/2,b+size+19,cell-3,row.tint());
            if(hover)book.tip(row.hint());
        }
        if(owner>=0){
            var item=oar(owner);
            int left=x+8,top=y+h-bench-2,span=w-16,bw=Math.max(74,book.measure(item.title())+14);
            g.fill(left,top,left+span,top+bench-2,0x216b4525);
            oarButton(owner,item,left,top,bw,bench-2);
            line(name(owner)+"（"+oarStatus(owner,item)+"）",left+bw+7,top+(bench-12)/2,span-bw-11,PINE);
        }else if(bench>0)wagon.strip(g,c,x+8,y+h-bench-2,w-16,bench-2);
    }
    private void talk(){
        boolean tiny=h<195||w<380;
        boolean absent=missing(id);
        Tales.Scene scene=nobles?c.audience.scene(c,id):c.tales.scene(c,id);
        boolean voiced=nobles?!scene.speech().isBlank():!c.tales.narrated(c,id)&&!c.stories.silent(id);
        int count=scene.options().length,upper=y+(tiny?29:34),end=y+h-8;
        int card=Math.min((int)(w*.32),h-(tiny?72:114));
        if(tiny)card=Math.max(card,Math.min(w/3+1,book.measure("步行相见")*2+7));
        int left=x+10,right=left+card+13,body=x+w-right-11;
        // A narrow card has room for both actions side by side. Keep a route
        // preview available at the same sizes as the march and inspect actions.
        int actionH=tiny?14:17,statusY=end-actionH,firstW=tiny?(card-1)/2:card;
        int secondX=tiny?left+firstW+1:left,secondW=left+card-secondX,secondY=tiny?statusY:statusY-19;
        // A letter can quote its author without making the model speak.
        boolean speaking=voiced&&(nobles?Audience.present(c,id):c.tales.present(c,id));
        speaker(left,upper,card,absent?end:secondY,speaking?scene.speech():"",
                nobles?HOUSE[id]+"家族，领兵 "+lord(c,id).count+" 人":c.tales.status(c,id),Speaker.PERSON,id);
        int trust=nobles?c.audience.bonds[id].trust:c.tales.links[id].trust;
        if(nobles){
            var lord=lord(c,id);int p=c.parties.indexOf(lord);
            if(!inField(c,lord))middle(lord==null?"不在军中":Strategy.plan(c,lord),left+card/2,statusY+(actionH-10)/2,card,BROWN);
            else{
                if(c.domain.siege>=0)
                    act(left,statusY,firstW,actionH,"军团定位",false,"在舆图上查看军团",()->book.locateParty(p));
                else act(left,statusY,firstW,actionH,"追踪军团",false,"追赶 "+name(id)+"。敌对时会遭遇战斗",()->{book.showPage(0);Net.send("chase",p,0);});
                act(secondX,secondY,secondW,actionH,"实地察看",true,"在实地查看这支军团",()->Net.send("inspect",p,0));
            }
        }else if(!absent){
            int goal=c.tales.goal(id);
            if(c.domain.siege>=0){
                if(goal>=0)act(left,statusY,card,actionH,"舆图定位",false,"只查看位置，不出发",()->book.locate(goal));
                else middle("围城中",left+card/2,statusY+(actionH-10)/2,card,BROWN);
            }else if(goal>=0&&goal!=c.here){
                act(left,statusY,firstW,actionH,"去"+c.sites.get(goal).name,true,"率队行军至此处",()->book.go(goal));
                act(secondX,secondY,secondW,actionH,"舆图定位",false,"只查看位置，不出发",()->book.locate(goal));
            }else if(c.here>=0&&c.tales.present(c,id)){
                act(left,statusY,firstW,actionH,"当地市场",false,"采购旅途所需，按 P 返回人物簿",()->book.showPage(2));
                act(secondX,secondY,secondW,actionH,"步行相见",true,"进入实地，右键交谈",()->Net.send("enter",0,0));
            }
        }
        int divider=right-7;
        g.fill(divider,upper,divider+1,end,0x5d896637);
        g.fill(divider+1,upper,divider+2,end,0x64ffffdf);
        String relation=(nobles?"交情 ":"信任 ")+trust+" 点";
        int relationW=Math.min(body/2,Math.max(44,book.measure(relation)+5));
        line(scene.title(),right,upper,body-relationW,PINE);
        line(relation,right+body-relationW+5,upper,relationW-5,trust<0?RED:BROWN);
        if(book.measure(scene.title())>body-relationW||book.measure(relation)>relationW-5)
            book.info(right,upper,body,13,scene.title(),relation);
        g.fill(right,upper+13,right+body,upper+14,0x92825d33);
        Heraldries.shine(g,right+body-relationW,upper+13,1,BRASS);
        int step=tiny?16:h<230?20:24;
        int bottom=end-count*step;
        int gap=tiny?11:13,yy=upper+(tiny?16:21);
        var dialogue=book.spokenLines(!voiced?scene.speech():"“"+scene.speech()+"”",body-4);
        String pending=nobles?c.relations.obligations(id):"";
        String remark=nobles&&Strategy.spokenReason(c,lord(c,id))?
            LORDS[id]+"对部下说：“"+scene.aside()+"”":scene.aside();
        var note=new java.util.ArrayList<String>();
        if(!pending.isBlank())note.addAll(book.lines(pending,body-4));
        note.addAll(book.lines(remark,body-4));
        int reserve=Math.min(note.size(),tiny?1:2)*gap+(tiny?0:3);
        int space=Math.max(1,(bottom-yy-reserve-1)/gap);
        boolean cut=dialogue.size()>space;
        for(int i=0;i<Math.min(space,dialogue.size());i++){
            String s=dialogue.get(i);
            line(s+(cut&&i==space-1?"…":""),right+2,yy,body-3,INK);yy+=gap;
        }
        int noteY=yy+(tiny?0:4);
        int limit=Math.max(0,(bottom-noteY-1)/gap);
        for(int i=0;i<Math.min(note.size(),limit);i++){
            String s=note.get(i);
            if(i==limit-1&&limit<note.size())s+="…";
            line(s,right+2,noteY,body-3,BROWN);noteY+=gap;
        }
        if(cut||note.size()>limit){
            if(pending.isBlank())book.info(right,upper+15,body,bottom-upper-15,scene.speech(),remark);
            else book.info(right,upper+15,body,bottom-upper-15,scene.speech(),pending,remark);
        }
        if(count==0&&noteY<end-22)act(right+1,end-18,body-2,17,"查阅名录",false,"查看其他人的下落",()->mode(true,false));
        int hintY=noteY+13<=bottom?bottom-12:-1;
        if(!nobles&&!absent&&!c.stories.silent(id)&&!cut&&note.size()<=limit){
            int freeEnd=count==0?end-22:hintY>=0?hintY:bottom;
            journal(right,noteY+4,body,freeEnd-4,scene.speech());
        }
        for(int i=0;i<count;i++)choice(scene.options()[i],right,bottom+i*step,body,step-2,hintY);
    }
    /** The journal may use blank parchment only. It adds no actions or scrolling and leaves
     * room for the existing option help, including the narrow book's directory link. */
    private void journal(int left,int start,int width,int end,String spoken){
        int room=end-start;
        if(room<34)return;
        var memory=Aftermath.journal(c,id);
        if(memory==null)return;
        boolean wide=room>=90&&width>=216;
        int pitch=wide?15:12,head=wide?28:20,inset=wide?24:17,span=width-inset-3;
        String owner=memory.name()+"的同行记";
        String quote=memory.quote();
        if(quote==null||quote.isBlank()||spoken.contains(quote))quote="";
        else quote="“"+quote+"”";
        var event=book.lines(memory.event(),span);
        var note=book.lines(memory.note(),span);
        var words=quote.isEmpty()?List.<String>of():book.lines(quote,span);
        int base=head+(event.size()+note.size())*pitch+4,extra=words.isEmpty()?0:6+words.size()*pitch;
        boolean compact=base>room,showQuote=base+extra<=room;
        int clipped=Math.min(note.size(),(room-head)/pitch);
        int used=compact?head+pitch*clipped:base+(showQuote?extra:0);
        int top=start+(room-used)*2/5,cy=top+head/2-2,rail=left+(wide?12:8);
        int label=left+inset+2,from=label+book.measure(owner)+8,right=left+width-2;
        String title=book.fit(memory.title(),Math.max(0,right-from-14));
        int last=right-book.measure(title);
        Heraldries.stamp(g,7,5,rail,cy,wide?24:17);
        book.text(g,owner,label,cy-5,RED);
        if(last-7>from){
            g.fill(from,cy,last-7,cy+1,0x978d6539);
            g.fill(from,cy+1,last-7,cy+2,0x60fff1c4);
            Heraldries.shine(g,from,cy,1,BRASS);
            Heraldries.shine(g,last-7,cy,1,BRASS);
        }
        book.text(g,title,last,cy-5,BROWN);
        int yy=top+head,first=yy+4,ink=Heraldries.color(id);
        if(!compact)g.fill(rail,first,rail+1,top+used-pitch+5,0x76886038);
        Heraldries.shine(g,rail,first,2,ink);
        if(compact){
            for(int i=0;i<clipped;i++){
                String tail=i==clipped-1&&clipped<note.size()?"…":"";
                line(note.get(i)+tail,label,yy,span,INK);yy+=pitch;
            }
        }else{
            for(String line:event){book.text(g,line,label,yy,PINE);yy+=pitch;}
            yy+=4;
            for(String line:note){book.text(g,line,label,yy,INK);yy+=pitch;}
            if(showQuote&&!words.isEmpty()){
                yy+=6;
                Heraldries.shine(g,rail,yy+4,2,ink);
                for(String line:words){book.text(g,line,label,yy,BROWN);yy+=pitch;}
            }
        }
        if(compact||!showQuote||!title.equals(memory.title()))
            book.info(left,top,width,used,owner,memory.title(),memory.event(),memory.note(),quote);
    }
    private void choice(Tales.Reply r,int a,int b,int ww,int hh,int hintY){
        int code=r.code();
        // The audience may be unavailable, yet its conditions and the lord's
        // correspondence still need to be reachable. Only the later seal binds.
        boolean entry=nobles&&(code==Audience.DISCUSS||code==Audience.APOLOGY||code==Audience.SWEAR);
        boolean enabled=entry||r.available();
        int packet=nobles?(entry?0:Audience.ticket(c,id,code)):Tales.token(c.tales.links[id],code);
        // Joining now fills an empty seat. Only parting or giving up a
        // commission needs the old second press. A full wagon is read-only.
        boolean risky=!nobles&&(code==Tales.FAIL||code==Tales.PART);
        boolean verify=enabled&&risky&&confirm==packet;
        int chosen=id;
        boolean peer=nobles;
        boolean hover=book.link(a,b,ww,hh,guarded(()->{
            if(!enabled)return;
            if(entry){
                openParley(chosen);
                if(code==Audience.SWEAR)parley.inquire(c,chosen);
                return;
            }
            if(risky&&!verify){confirm=packet;return;}
            confirm=-1;
            Net.send(peer?"audience":"talk",chosen,packet);
        }));
        int edge=enabled?(verify?RED:hover?0xffbb8b43:0xff90704a):0x57836b4f;
        int bg=!enabled?0x1746301c:hover?0xff57412a:0x26ae833d;
        g.fill(a,b,a+ww,b+hh,edge);
        g.fill(a+1,b+1,a+ww-1,b+hh-1,enabled?(hover?bg:0xffe9d6a9):0xffd5c49f);
        if(enabled&&!hover)g.fill(a+1,b+1,a+ww-1,b+2,0x87fff8cd);
        int cy=b+(hh-10)/2;
        Heraldries.shine(g,a+8,b+hh/2,3,!enabled?0x77816a4b:hover?GOLD:verify?RED:PINE);
        line(verify? "再点确认，"+r.label():r.label(),a+17,cy,ww-21,!enabled?BROWN:hover?CREAM:verify?RED:INK);
        if(hover){
            String hint=r.available()?r.hint():entry?"交涉条件未满足。"+r.blocked():r.blocked();
            if(hintY>=0&&book.measure(hint)<=ww-4&&book.measure(r.label())<=ww-21)
                line(hint,a+2,hintY,ww-4,enabled?PINE:RED);
            else book.tip(r.label(),hint);
        }
    }
}

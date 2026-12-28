package cn.blockcrown.sim;

import java.util.ArrayList;

/**
 * Personal turning points, separate from the rolling log of orders and prices.
 * A positive key pins the FIRST occurrence. Keep both memory and network views
 * bounded even when the player repeatedly enlists or fights for many years.
 */
public final class Chronicle {
    public static final int LIMIT=40;
    // answer predates the distinction between player input, dialogue and numbers.
    // Keep the exact stored string for receipts, companion memories and old saves.
    public static final int ORIGINAL=0, CHOICE=1, WITNESS=2, RESULT=3;
    static final int START=1, OATH=2, PROMOTION=3, GRANT=7, INDEPENDENCE=8, CROWN=9,
        VICTORY=10, DEFEAT=11, ATTACK=12, DEFENCE=13, JOIN=14, RELEASE=15,
        LOSS=16, WORKS=17, ORDER=18, PEACE=19, REPLY=20, TALE=32;
    // 21..31 are military replies. 32..39 are separate roadfolk outcomes.

    public static final class Entry {
        public int key,day,hour,minute,realm,rank,merit,renown,gold,men,wins;
        public String title,detail,answer="";
        public int answerRole;
        // A later accession, change of title or exile must not rewrite an old entry.
        private String polity;
        public String country(){
            if(realm<0)return "自由之身";
            return realm==Dominion.CROWN&&polity!=null?polity:Council.nation(realm);
        }
        public String position(){return Career.position(realm,rank);}
    }
    public ArrayList<Entry> pages=new ArrayList<>();

    void add(Campaign c,int key,String title,String detail){append(c,key,title,detail,"",ORIGINAL);}
    // Old callers can still import an untyped line. Never infer a choice from its punctuation.
    void add(Campaign c,int key,String title,String detail,String raw){append(c,key,title,detail,raw,ORIGINAL);}
    void choice(Campaign c,int key,String title,String detail,String picked){append(c,key,title,detail,picked,CHOICE);}
    void reply(Campaign c,int key,String title,String detail,String spoken){append(c,key,title,detail,spoken,WITNESS);}
    void result(Campaign c,int key,String title,String detail,String outcome){append(c,key,title,detail,outcome,RESULT);}
    private void append(Campaign c,int key,String title,String detail,String answer,int role){
        Entry e=new Entry();
        if(key>0&&key<LIMIT&&pages.stream().noneMatch(old->old.key==key))e.key=key;
        e.title=title;e.detail=detail;e.answer=answer==null?"":answer;
        e.answerRole=e.answer.isBlank()?ORIGINAL:role;
        e.day=c.day();e.hour=c.hour();e.minute=c.minute();
        e.realm=c.career.realm;e.rank=c.career.rank;e.merit=c.career.merit;
        if(e.realm==Dominion.CROWN)e.polity=c.country(e.realm);
        e.renown=c.renown;e.gold=c.gold;e.men=c.count();e.wins=c.victories;
        pages.add(0,e);
        while(pages.size()>LIMIT){
            int at=pages.size()-1;
            while(at>0&&pages.get(at).key!=0)at--;
            pages.remove(at);
        }
    }
    public static void resume(Campaign c){
        if(c.chronicle==null||c.chronicle.pages==null)c.chronicle=new Chronicle();
        if(c.chronicle.pages.isEmpty())c.chronicle.add(c,START,"续写旧卷",
            "你接过从前的军籍和钱袋。从今天起，打过的仗、得到的任命和收到的回信，都记在这本年表里。");
    }
}

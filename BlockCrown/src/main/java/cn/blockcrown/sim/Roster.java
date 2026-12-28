package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.StringJoiner;

/**
 * The identities in Campaign.troops, Company.wounded and Site.watch. No additional
 * bodies, wages or inventory. The first three entries refer to the existing Cohort;
 * its story state and injury deadlines remain authoritative.
 */
public final class Roster {
    public static final int READY=Cohort.READY,WOUNDED=Cohort.WOUNDED,CAPTURED=Cohort.CAPTURED,
        HOME=Cohort.HOME,DEAD=Cohort.DEAD,POSTED=5,LEFT=6;
    private static final int NAMED=ComradeLook.COUNT,ARCHIVE=32;
    // Serialized provenance in old and current ledgers. Only sourceLabel is
    // display copy. A change to a menu or sentence must not reclassify a man.
    static final String HIRED="招募",LEVY="封地征集",FROM_WATCH="调自驻军"; // legacy-entry
    public static final class Man {
        /** id never changes. member is the old zero-based Cohort index, or -1. */
        public int id,role,member=-1,status,joined,origin=-1,post=-1;
        /** Positive only for recruits sent directly to a watch. Until their first
         * travelling assignment joined remains zero, even across an evacuation. */
        public int enlistedAtPost;
        // Zero is deliberately unknown in saves predating departure snapshots.
        private int uniform;
        // Zero means follow the arm's contract. The other fields likewise
        // default to "not recorded" for ledgers predating personal orders.
        private int fitting,orderNumber,former,transferDay;
        private int study,studiedAt;
        public int study(){return study;}
        public int studiedAt(){return studiedAt;}
        // Site numbers here are one-based. Legacy departures, desertions and
        // lost garrisons cannot accidentally become eligible for rehire.
        private int restSite,retired,rejoined,retiredFit;
        public int restSite(){return restSite-1;}
        public int retired(){return retired;}
        public int rejoined(){return rejoined;}
        public int recallMode(Campaign c){
            if(retiredFit!=0)return retiredFit;
            if(uniformIssued()==c.company.uses(role))return Barracks.FOLLOW;
            return uniformIssued()?Barracks.ISSUE:Barracks.PLAIN;
        }
        public int deadline(){return retired>0?retired+Payroll.DAYS:0;}
        public boolean waiting(Campaign c){
            return status==LEFT&&retired>0&&rejoined==0&&left==retired&&c.day()<=deadline();
        }
        private boolean validRetirement(Campaign c){
            if(restSite==0)return retired==0&&rejoined==0&&retiredFit==0;
            if(member>=0||restSite<1||restSite>c.sites.size()||!c.sites.get(restSite-1).town||
               retired<1||retired>c.day()||retired<joined||fights<Barracks.VETERAN)return false;
            if(rejoined==0)return status==LEFT&&left==retired&&lastBattle<=retired&&hasUniform()&&
                (retiredFit==0||retiredFit==(uniformIssued()?Barracks.ISSUE:Barracks.PLAIN));
            return retiredFit==0&&rejoined>retired&&rejoined<=deadline()&&rejoined<=c.day()&&returns>0&&lastReturn>=rejoined;
        }
        void learn(Campaign c,int choice){study=choice;studiedAt=c.day();revised();}
        private void clearStudy(){study=studiedAt=0;}
        public int fitting(){return fitting;}
        public int previousRole(){return former;}
        public int transferred(){return transferDay;}
        int revision(){return orderNumber;}
        private void revised(){orderNumber=(orderNumber+1)&0x0fff_ffff;}
        void fit(int mode){fitting=mode;revised();}
        public boolean issued(Campaign c){
            if(status!=READY&&status!=WOUNDED)return uniformIssued();
            return fitting==0?c.company.uses(role):fitting==2&&c.company.owns(role);
        }
        void retrain(Campaign c,int to){
            former=role;transferDay=c.day();fit(0);clearStudy();
            c.troops[role]--;role=to;c.troops[to]++;
            if(member>=0)c.roll.cohort.promote(member,to);
        }
        // Only fights alongside the player count in the last roll call.
        // Older ledgers have no evidence separating them from detached service.
        public int fights,together,kills,wounds,returns,promoted,lastBattle,lastWound,lastReturn,left;
        // A recall, ransom or transfer is also a return, never a new recovery.
        public int lastRecovery;
        public String name,source;
        public String sourceLabel(){
            if(source==null)return "";
            return switch(source){
                case HIRED->"招募";
                case LEVY->"封地征集";
                case FROM_WATCH->"调自驻军";
                default->source;
            };
        }
        boolean newLevy(){return HIRED.equals(source)||LEVY.equals(source);}
        boolean fromWatch(){return enlistedAtPost>0||FROM_WATCH.equals(source);}
        public int face(Campaign c){return Terrain.hash(c.seed,-1,id)%8;}
        public int visage(Campaign c){return Visage.soldier(c.seed,-1,0,id);}
        public boolean hasUniform(){
            return uniform>0&&(status==DEAD||status==LEFT||status==HOME||status==CAPTURED);
        }
        public int uniformSide(){return hasUniform()?(uniform-1)/2:-1;}
        public boolean uniformIssued(){return hasUniform()&&(uniform&1)==0;}
        private void remember(Campaign c){
            // Only the transition out of a real billet is evidence. In
            // particular a captive sent home keeps the flag of the capture.
            if(status!=READY&&status!=POSTED)return;
            int side=status==POSTED?c.sites.get(post).faction:c.gear.color;
            boolean issued=status==READY&&issued(c);
            if(side>=0&&side<=Dominion.AMBER)uniform=1+2*side+(issued?1:0);
        }
        private void fought(Campaign c,int credit){fought(c,credit,true);}
        private void fought(Campaign c,int credit,boolean alongside){
            if(alongside)together++;
            fights++;lastBattle=c.day();kills+=Math.max(0,credit);
        }
        // A retreat has a real casualty roll and score, but did not finish
        // a battle. Merely redeploying cannot qualify an officer or a veteran.
        private void deployed(Campaign c,int score,boolean withdrew){
            if(withdrew)kills+=Math.max(0,score);
            else fought(c,score);
        }
        private void wounded(Campaign c){
            revised();status=WOUNDED;wounds++;lastWound=c.day();
        }
        private void returned(Campaign c){
            revised();
            if(status==WOUNDED)lastRecovery=c.day();
            if(status==POSTED&&enlistedAtPost>0&&joined==0)joined=c.day();
            else{returns++;lastReturn=c.day();}
            status=READY;post=-1;left=0;uniform=0;
        }
    }
    private int next=NAMED+1;
    private final ArrayList<Man> company=new ArrayList<>(),posted=new ArrayList<>(),archive=new ArrayList<>();

    // Payroll can be read during a casualty transition. Never synchronise
    // aggregate counts or create new roster entries from a payroll query.
    boolean comradeIssue(Campaign c,int id,int role){
        if(id<company.size()&&company.get(id).role==role){
            Man m=company.get(id);
            if(m.status==READY||m.status==WOUNDED||m.hasUniform())return m.issued(c);
        }
        return c.company.uses(role);
    }
    int individual(Campaign c,int role,boolean paidOnly){
        int n=0;
        for(Man m:company)if(m.role==role&&m.fitting!=0&&(m.status==READY||
            m.status==WOUNDED&&(!paidOnly||m.member>=0)))n++;
        return n;
    }
    int issueDelta(Campaign c,int role,int seats,boolean injured){
        int change=0;
        for(Man m:company){
            if(seats<=0)break;
            if(m.role!=role||m.status!=(injured?WOUNDED:READY)||injured&&m.member>=0)continue;
            seats--;
            if(m.fitting!=0&&m.issued(c)!=c.company.uses(role))change+=m.issued(c)?1:-1;
        }
        return change;
    }

    void start(Campaign c){
        initialize(c,true);
    }
    /** Old saves have identities for the three comrades only, and no individual
     * dates or combat history. An absent ledger must never imply a new campaign. */
    public boolean upgradeLegacy(Campaign c){
        boolean old=company.isEmpty();
        sync(c);
        trim(c);
        return old;
    }
    private void initialize(Campaign c,boolean fresh){
        if(!company.isEmpty())return;
        for(int i=0;i<NAMED;i++){
            Man m=new Man();m.id=i+1;m.name=ComradeLook.name(i);m.member=i;
            m.role=c.roll.cohort.role[i];m.status=c.roll.status(i);
            m.source=fresh?"同乡":"旧册未记";
            if(fresh){m.joined=c.day();m.origin=0;}
            company.add(m);
        }
    }
    String captiveName(Campaign c,int id,int origin){
        return name(c,-id,origin);
    }
    private String name(Campaign c,int id,int origin){
        // Use local rolls first. Large detachments can exhaust a village's names.
        // Identity selection must not consume strategy or battle randomness.
        int key=Terrain.hash(c.seed,id,0);
        int home=origin>=0?origin:Council.CAPITAL[key%8];
        var used=new HashSet<String>();
        for(Man m:company)used.add(m.name);
        for(Man m:posted)used.add(m.name);
        for(Man m:archive)used.add(m.name);
        if(c.company.parole!=null)c.company.parole.reserve(used);
        String fallback=null;
        for(int j=0;j<=8;j++){
            int place=j==0?home:Council.CAPITAL[(key+j)&7];
            for(int offset=0;offset<24;offset++){
                String s=Civic.name(place,key%24+offset,false);
                if(s.startsWith("老")||s.endsWith("叔")||s.endsWith("婶")||s.endsWith("爷")||
                    s.endsWith("娘")||s.equals("赛尔")||s.equals("陆仓")||s.equals("吴大槐")||
                    s.equals("韩二顺")||s.equals("赫连生"))continue;
                if(!used.contains(s))return s;
                // A very large garrison can exhaust the local name pool.
                // Keep the small escort unambiguous even in that case.
                if(fallback==null&&(c.company.parole==null||!c.company.parole.reserved(s)))fallback=s;
            }
        }
        return fallback;
    }
    private Man create(Campaign c,int role,int origin,String source){
        Man m=new Man();
        m.id=next++;m.role=role;m.origin=origin;m.name=name(c,m.id,origin);
        m.joined=source==null?0:c.day();m.source=source==null?"旧册未记":source;
        return m;
    }
    /** Fill truly unrecorded seats on import only. Aggregate counts remain authoritative
     * even for partial armies. A missing seat never creates a battle, death or reward. */
    private void sync(Campaign c){
        initialize(c,false);
        int[] missing=new int[8];
        for(int r=0;r<4;r++){
            missing[r]=c.roll.ordinary(c,r);
            missing[4+r]=c.company.wounded[r];
        }
        for(int i=0;i<NAMED;i++){
            Man m=company.get(i);
            if(m.role!=c.roll.cohort.role[i]||m.status!=c.roll.status(i)){
                m.uniform=0;
                if(m.role!=c.roll.cohort.role[i])m.clearStudy();
                if(m.role!=c.roll.cohort.role[i]||c.roll.status(i)>WOUNDED)m.fit(0);
            }
            m.role=c.roll.cohort.role[i];m.status=c.roll.status(i);
        }
        for(int i=NAMED;i<company.size();){
            Man m=company.get(i);
            int at=m.role+(m.status==WOUNDED?4:0);
            if(missing[at]>0){missing[at]--;i++;}
            else company.remove(i);
        }
        for(int i=0;i<8;i++)for(int n=0;n<missing[i];n++){
            Man m=create(c,i%4,-1,null);
            if(i>=4)m.status=WOUNDED;
            company.add(m);
        }
    }
    private static boolean seated(Campaign c,Man m){
        return m.member<0||m.status!=READY||ComradeLook.present(c,m.member);
    }
    public List<Man> people(Campaign c){
        sync(c);
        var out=new ArrayList<Man>(company.size());
        for(Man m:company)if(seated(c,m))out.add(m);
        return out;
    }
    public List<Man> history(Campaign c){
        trim(c);
        var out=new ArrayList<Man>(posted);
        out.addAll(archive);
        return out;
    }
    /** Reading a post must not call sync/trim in the middle of a battle. Use
     * the same reverse seat budget as reconcile, without applying losses. */
    List<Man> station(Campaign c,int site){
        int[] allowed=c.sites.get(site).watch.clone();
        var seats=new ArrayList<Man>();
        for(int i=posted.size()-1;i>=0;i--){
            Man m=posted.get(i);
            if(m.post==site&&m.status==POSTED&&allowed[m.role]-- > 0)seats.add(m);
        }
        seats.sort(java.util.Comparator.comparingInt(m->m.id));
        return seats;
    }
    private static Man find(List<Man> men,int id){
        for(Man m:men)if(m.id==id)return m;
        return null;
    }
    public Man get(Campaign c,int id){
        if(id<=0)return null;
        sync(c);
        Man m=find(company,id);
        if(m!=null)return seated(c,m)?m:null;
        trim(c);m=find(posted,id);
        return m!=null?m:find(archive,id);
    }
    public Man slot(Campaign c,int role,int seat){
        if(role<0||role>=4||seat<0||seat>=c.troops[role])return null;
        sync(c);
        for(Man m:company)if(m.status==READY&&m.role==role&&seat--==0)return m;
        return null;
    }

    /** A city may also have anonymous guards. Only assign the posted names
     * to actual seats of their arm. A missing entry stays anonymous. */
    public ComradeLook.Slot postedSlot(Campaign c,int site,int role,int seat){
        if(site<0||site>=c.sites.size()||role<0||role>=4||seat<0||
            seat>=c.sites.get(site).watch[role]||posted.isEmpty())return null;
        for(Man m:posted)if(m.post==site&&m.role==role&&seat--==0)
            return new ComradeLook.Slot(role,m.id,-1);
        return null;
    }

    void recruit(Campaign c,int role,int n,int origin,String source){
        if(n<=0)return;
        sync(c);
        for(int i=0;i<n;i++)company.add(create(c,role,origin,source));
        c.troops[role]+=n;
    }
    int volunteer(Campaign c,Parole.Entry e){
        sync(c);
        var m=new Man();
        m.id=next++;m.name=e.name();m.role=0;m.origin=e.site();m.joined=c.day();
        m.source="自愿入伍（"+e.source()+"）";
        company.add(m);c.troops[0]++;
        return m.id;
    }
    public String reason(Campaign c,int id,int role){
        return TrainingRoll.reason(c,get(c,id),role);
    }
    /** The entire roll was checked before changing the first uniform. */
    String train(Campaign c,int role,List<Man> selected,boolean personal){
        StringJoiner names=new StringJoiner("、");
        for(Man m:selected){
            m.fit(0);m.role=role;m.promoted=c.day();
            if(m.member>=0)c.roll.cohort.promote(m.member,role);
            if(m.member>=0||personal)names.add(m.name);
        }
        return names.toString();
    }

    private static void memorial(Campaign c,Man m){
        int place=m.post;
        if(place<0&&c.mission.active()){
            // Escorts fight en route. Their mission.site is the departure
            // point, just as a rearguard may be far from its friendly base.
            if(c.mission.type!=FieldMission.REARGUARD&&c.mission.type!=FieldMission.NAVAL&&
                (c.mission.chapter==null||!c.mission.chapter.escort()))place=c.mission.site;
        }else if(place<0&&c.encounter>=0&&c.encounter<c.parties.size()){
            var foe=c.parties.get(c.encounter);
            place=foe.kind==Dominion.GATE?foe.origin:c.defence();
        }
        if(place<0)place=c.here;
        var ledger=c.compact.congress.ending;
        if(place>=0&&place<c.sites.size())ledger.fallen(m.name,place,m.together);
        else ledger.fieldLoss(m.name,WorldAI.closest(c,c.x,c.y,-1),m.together);
    }
    private void archive(Campaign c,Man m,int status){
        archive(c,m,status,true);
    }
    private void archive(Campaign c,Man m,int status,boolean observed){
        if(observed&&m.status==POSTED)c.governor.departed(c,m.post,m.id);
        if(observed)m.remember(c);
        if(status==DEAD&&m.member<0&&m.fights>0)memorial(c,m);
        m.fit(0);m.status=status;m.left=observed?c.day():0;m.post=-1;
        archive.add(0,m);
        if(archive.size()>ARCHIVE){
            // At most six veterans are being held. More recent deaths and
            // disbandments must not silently invalidate a quoted return date.
            int i=ARCHIVE;
            while(i>0&&archive.get(i).waiting(c))i--;
            archive.remove(i);
        }
    }
    int waiting(Campaign c){
        int n=0;
        for(Man m:archive)if(m.waiting(c))n++;
        return n;
    }
    boolean retire(Campaign c,Man m,boolean keep){
        if(m.member>=0||m.status!=READY||c.troops[m.role]<=0||!company.contains(m))return false;
        if(keep){
            if(m.retired!=0||m.fights<Barracks.VETERAN||waiting(c)>=Payroll.PLACES)return false;
            m.restSite=c.here+1;m.retired=c.day();m.retiredFit=m.fitting;
        }
        company.remove(m);c.troops[m.role]--;
        archive(c,m,LEFT);
        return true;
    }
    boolean rehire(Campaign c,Man m){
        if(!m.waiting(c)||c.day()<=m.retired||m.restSite()!=c.here||!archive.remove(m))return false;
        // Keep a named order. When an arm changed defaults in the interim,
        // pin his actual old equipment rather than silently changing his pay.
        int mode=m.recallMode(c);
        m.rejoined=c.day();m.retiredFit=0;m.returned(c);m.fit(mode);
        company.add(m);c.troops[m.role]++;
        return true;
    }
    void named(Campaign c,int i,int status){
        initialize(c,false);
        Man m=company.get(i);
        if(m.role!=c.roll.cohort.role[i])m.clearStudy();
        m.role=c.roll.cohort.role[i];
        if(status==READY)m.returned(c);
        else if(status==WOUNDED)m.wounded(c);
        else{
            if(status==DEAD&&withdrawing)m.fought(c,0);
            m.remember(c);m.fit(0);m.status=status;m.left=c.day();
        }
    }
    void recover(Campaign c,int arm,int n){
        if(n<=0)return;
        sync(c);
        for(Man m:company)if(m.member<0&&m.role==arm&&m.status==WOUNDED){
            m.returned(c);if(--n==0)break;
        }
    }
    // The patient is an identity, never the current position in the roll.
    // Cohort casualties have their own return date and remain on payroll.
    boolean recoverOne(Campaign c,int id){
        Man m=get(c,id);
        if(m==null||m.member>=0||m.status!=WOUNDED||c.company.wounded[m.role]<1||!company.contains(m))return false;
        m.returned(c);c.company.wounded[m.role]--;c.troops[m.role]++;
        return true;
    }
    void leave(Campaign c,int arm){
        Man m=slot(c,arm,c.troops[arm]-1);
        if(m!=null&&m.member<0){company.remove(m);archive(c,m,LEFT);}
    }
    void wound(Campaign c,int arm,int seat){
        Man m=slot(c,arm,seat);
        if(m!=null)m.wounded(c);
    }
    /** Only the still-living occupants of a lost cutter. The normal casualty
     * roll has finished; no passenger may take a second wound or a spare berth.
     * A retreat sends survivors to their existing recovery queue. */
    int survivors(Campaign c,Field watch,int[] afloat,boolean won){
        if(watch==null||afloat==null||afloat.length==0||c.mission.type!=FieldMission.NAVAL)return 0;
        int recovered=0;
        var seen=new HashSet<Integer>();
        for(int id:afloat){
            if(id<=0||!seen.add(id)||index(watch.ids,id)<0||index(watch.fallen,id)>=0)continue;
            Man m=find(company,id);
            if(m==null||m.status!=READY||!seated(c,m)||c.troops[m.role]<1)continue;
            if(!won){
                if(m.member>=0)c.roll.cohort.wreck(c,m.member);
                else{m.wounded(c);c.company.wounded[m.role]++;}
                c.troops[m.role]--;
            }
            recovered++;
        }
        return recovered;
    }
    void guard(Campaign c,boolean named,int arm,boolean win){
        Man m=named?get(c,2):slot(c,arm,c.troops[arm]-1);
        if(m==null)return;
        m.fought(c,0,false);
        if(!named&&!win){company.remove(m);archive(c,m,DEAD);}
    }

    // This is a one-shot handoff from the live battlefield, never a save payload.
    record Field(int[] ids,int[] fallen,int[] kills){}
    private transient Field field;
    Field deployment(){return field;}
    private transient ArrayList<Man> casualties;
    // A soldier who fell before the retreat keeps this last battle on his
    // memorial. Survivors cannot earn a new grade by immediately turning back.
    private transient boolean withdrawing;
    public void field(int[] ids,int[] fallen,int[] kills){
        field=ids==null?null:new Field(ids.clone(),fallen==null?null:fallen.clone(),kills==null?null:kills.clone());
    }
    private static int index(int[] ids,int id){
        if(ids!=null)for(int i=0;i<ids.length;i++)if(ids[i]==id)return i;
        return -1;
    }
    /** Deployment follows the same selection as Battle. Only an actual field
     * report can attribute individual kills or override the old named-loss mask. */
    int begin(Campaign c,int[] losses,boolean legacyMask,boolean withdrew){
        sync(c);
        Field report=field;field=null;
        withdrawing=withdrew;
        casualties=new ArrayList<>();
        int mask=-1;
        if(report!=null){
            if(report.fallen!=null)mask=0;
            var seen=new HashSet<Integer>();
            for(int i=0;i<report.ids.length;i++){
                int id=report.ids[i];
                if(id<=0||!seen.add(id))continue;
                Man m=find(company,id);
                if(m==null||m.status!=READY||!seated(c,m))continue;
                m.deployed(c,report.kills!=null&&i<report.kills.length?report.kills[i]:0,withdrew);
                if(index(report.fallen,id)>=0){
                    if(m.member>=0)mask|=1<<m.member;
                    else casualties.add(m);
                }
            }
        }else if(losses!=null||!c.mission.active()){
            int[] seats=c.mission.active()&&c.mission.type==FieldMission.NAVAL?NavalCrew.deployment(c):
                ComradeLook.deployment(c,c.mission.active()?c.mission.allowed(c):c.count());
            for(Man m:company)if(m.status==READY&&seats[m.role]>0){
                m.deployed(c,0,withdrew);seats[m.role]--;
                if(m.member<0)casualties.add(m);
            }
            // A legacy field report removed seats from the back of each rank.
            // Ordinary auto-battle losses rotate without using campaign RNG.
            if(legacyMask)java.util.Collections.reverse(casualties);
            else casualties.sort(java.util.Comparator.comparingInt(m->Terrain.hash(c.seed,m.id,c.battles+m.fights)));
        }
        return mask;
    }
    void loss(Campaign c,int arm,int n,int healed){
        if(n<=0)return;
        for(Man m:casualties)if(m.role==arm&&m.status==READY){
            if(healed>0){healed--;m.wounded(c);}
            else{if(withdrawing)m.fought(c,0);company.remove(m);archive(c,m,DEAD);}
            if(--n==0)return;
        }
        // Older callers may supply only the four role totals. If a list was
        // partial, consume exactly the remaining ordinary losses of this arm.
        for(int i=company.size()-1;i>=NAMED&&n>0;i--){
            Man m=company.get(i);
            if(m.role!=arm||m.status!=READY)continue;
            if(healed>0){healed--;m.wounded(c);}
            else{if(withdrawing)m.fought(c,0);company.remove(i);archive(c,m,DEAD);}
            n--;
        }
    }
    void finish(){casualties=null;withdrawing=false;}

    public String postReason(Campaign c,int id,boolean toPost){
        Man m=get(c,id);
        if(m==null)return "查无此人";
        if(m.member>=0)return "同袍不可调驻";
        if(toPost&&m.status!=READY)return "只可调驻在队士兵";
        if(!toPost&&m.status!=POSTED)return "此人未驻防";
        if(!toPost&&m.post!=c.here)return "请先前往"+c.sites.get(m.post).name;
        if(!toPost&&c.governor.serves(m))return "请在总督页选择卸任并召回";
        if(c.here<0)return "请先到自己的封地";
        var local=c.sites.get(c.here);
        if(local.lord!=Dominion.HOLDER){
            // Early ledgers posted the player's soldiers even when the Crown
            // awarded the town to someone else. Restore only their own names.
            if(toPost||m.joined==0&&m.enlistedAtPost>0)return "请先到自己的封地";
            if(local.faction!=c.career.realm&&local.faction!=c.compact.congress.blocs.fieldSide(c)||
               c.compact.estates.neutral(c,c.here)||c.compact.decrees.autonomous(c.here))return "仅可从本国驻地召回旧部";
            if(!c.company.friendly(c)||c.encounter>=0||c.mission.active())return "战事结束后可召回旧部";
        }
        if(toPost&&c.freeBunks(c.sites.get(c.here))<=0)return "营房已满";
        if(!toPost&&c.company.occupied(c)>=c.limit())return "编制已满（含伤员）";
        return "";
    }
    void post(Campaign c,int id,int direction){
        if(direction!=1&&direction!=-1)return;
        String reason=postReason(c,id,direction==1);
        if(!reason.isEmpty()){c.message=reason;return;}
        Man m=get(c,id);
        transfer(c,c.here,m,direction);
        c.message=m.name+(direction>0?"进驻":"离开")+c.sites.get(c.here).name;
    }
    private void transfer(Campaign c,int site,Man m,int sign){
        if(sign>0){
            company.remove(m);m.fit(0);m.status=POSTED;m.post=site;posted.add(m);
        }else{
            c.governor.departed(c,site,m.id);
            posted.remove(m);m.returned(c);company.add(m);
        }
        c.sites.get(site).watch[m.role]+=sign;
        c.troops[m.role]-=sign;
    }
    /** Never select the standing captain or current deputy for an automatic
     * detachment. Keep the most experienced people with their company. */
    private List<Man> available(Campaign c,boolean guard){
        sync(c);
        var officers=new HashSet<Integer>();
        for(int g=Lineup.FOOT;g<=Lineup.HORSE;g++){
            officers.add(c.lineup.leader(g));
            Man present=c.lineup.leading(c,g);
            if(present!=null)officers.add(present.id);
        }
        var pick=new ArrayList<Man>();
        for(Man m:company)if(m.member<0&&m.status==READY&&(!guard||m.fitting()==0)&&!officers.contains(m.id))pick.add(m);
        pick.sort(java.util.Comparator.comparingInt((Man m)->m.study()>0?2:m.fights>=Barracks.VETERAN?1:0)
            .thenComparingInt(m->m.fitting()==0?0:1).thenComparingInt(m->m.fights).thenComparingInt(m->m.role)
            .thenComparingInt(m->m.kills).thenComparingInt(m->-m.id));
        return pick;
    }
    void occupy(Campaign c,int site,int limit){
        if(limit<=0||c.sites.get(site).lord!=Dominion.HOLDER)return;
        for(Man m:available(c,true)){
            if(limit<=0||c.count()<=1||c.freeBunks(c.sites.get(site))<=0||c.company.escortFor(c.count()-1)<c.company.prisoners)break;
            if(c.load()>c.capacity()-4-(m.role==3?TroopKit.HORSE_LOAD:0))continue;
            transfer(c,site,m,1);
            limit--;
        }
    }
    List<Man> releases(Campaign c,int n){
        var pick=available(c,false);
        return pick.subList(0,Math.min(n,pick.size()));
    }
    void discharge(Campaign c,List<Man> men){
        for(Man m:men)if(m.member<0&&m.status==READY&&company.remove(m)){
            c.troops[m.role]--;archive(c,m,LEFT);
        }
    }
    void garrison(Campaign c,int site,int role,int count){
        if(count==0)return;
        sync(c);
        reconcile(c,site,false);
        if(count>0){
            for(int i=company.size()-1;i>=NAMED&&count>0;i--){
                Man m=company.get(i);
                if(m.role==role&&m.status==READY){transfer(c,site,m,1);count--;}
            }
        }else{
            for(int i=posted.size()-1;i>=0&&count<0;i--){
                Man m=posted.get(i);
                if(m.role==role&&m.post==site&&!c.governor.serves(m)){transfer(c,site,m,-1);count++;}
            }
            if(count<0){
                Man officer=c.governor.officer(c,site);
                int held=officer!=null&&officer.role==role?1:0;
                count=Math.max(count,held-c.sites.get(site).watch[role]);
            }
            if(count<0){
                c.sites.get(site).watch[role]+=count;
                recruit(c,role,-count,site,FROM_WATCH);
            }
        }
    }
    void reinforce(Campaign c,int site,int role,int n,String source){
        reconcile(c,site,false);
        for(int i=0;i<n;i++){
            Man m=create(c,role,site,source);
            m.enlistedAtPost=c.day();m.joined=0;
            m.status=POSTED;m.post=site;posted.add(m);
        }
        c.sites.get(site).watch[role]+=n;
    }
    /** Preserve identity when guard detachments change forts. Only losses in a
     * known fight are reported as deaths. A dispersal is a departure. */
    void evacuate(Campaign c,int from,int to,int role,int n){
        if(n<=0||posted.isEmpty())return;
        reconcile(c,from,false);reconcile(c,to,false);
        for(Man m:posted)if(m.post==from&&m.role==role){
            c.governor.departed(c,from,m.id);
            m.post=to;
            if(--n==0)break;
        }
    }
    void overrun(Campaign c,int site){
        reconcile(c,site,false);
        for(int i=posted.size()-1;i>=0;i--)if(posted.get(i).post==site){
            Man m=posted.remove(i);m.fought(c,0,false);archive(c,m,DEAD);
        }
    }
    void release(Campaign c,int site){
        for(int i=posted.size()-1;i>=0;i--)if(posted.get(i).post==site)
            archive(c,posted.remove(i),LEFT);
    }
    private void trim(Campaign c){
        if(posted.isEmpty())return;
        boolean[] checked=new boolean[c.sites.size()];
        for(Man m:posted)checked[m.post]=true;
        // A stale watch count discovered on load is no evidence of what a
        // former guard was wearing, nor even who held the site at the time.
        for(int i=0;i<checked.length;i++)if(checked[i])settleWatch(c,i,false,false,false,false);
    }
    /** The watch ledger has already paid the head count. Identify the actual
     * casualties, even when the rest of their rank was anonymous. Never bill
     * a posted soldier to the player's travelling party or its medical tent. */
    void defend(Campaign c,int site,Field report,int[] lost,boolean withdrew){
        if(posted.isEmpty())return;
        boolean identified=false;
        int[] budget=lost.clone();
        for(int i=posted.size()-1;i>=0;i--){
            Man m=posted.get(i);
            if(m.post!=site)continue;
            int seat=index(report.ids,m.id);
            if(seat<0)continue;
            identified=true;
            boolean dead=budget[m.role]>0&&index(report.fallen,m.id)>=0;
            m.deployed(c,report.kills!=null&&seat<report.kills.length?report.kills[seat]:0,withdrew&&!dead);
            if(dead){
                budget[m.role]--;
                archive(c,posted.remove(i),DEAD);
            }
        }
        // Older reports contain no watch identities. Keep their count-based
        // fallback. With real identities the only remaining work is trimming.
        reconcile(c,site,!identified,true,withdrew);
    }
    void reconcile(Campaign c,int site,boolean combat){
        reconcile(c,site,combat,false);
    }
    void reconcile(Campaign c,int site,boolean combat,boolean alongside){
        reconcile(c,site,combat,alongside,false);
    }
    void reconcile(Campaign c,int site,boolean combat,boolean alongside,boolean withdrew){
        settleWatch(c,site,combat,alongside,true,withdrew);
    }
    private void settleWatch(Campaign c,int site,boolean combat,boolean alongside,boolean observed,boolean withdrew){
        if(posted.isEmpty())return;
        int[] available=c.sites.get(site).watch.clone();
        for(int i=posted.size()-1;i>=0;i--){
            Man m=posted.get(i);
            if(m.post!=site)continue;
            boolean lost=--available[m.role]<0;
            if(combat&&(!withdrew||lost))m.fought(c,0,alongside);
            if(lost)archive(c,posted.remove(i),combat?DEAD:LEFT,observed);
        }
    }

    public boolean valid(Campaign c){
        if(next<=NAMED||company==null||posted==null||archive==null||archive.size()>ARCHIVE)return false;
        if(company.isEmpty())return next==NAMED+1&&posted.isEmpty()&&archive.isEmpty();
        if(company.size()<NAMED)return false;
        var ids=new HashSet<Integer>();
        for(var group:List.of(company,posted,archive)){
            for(int i=0;i<group.size();i++){
                Man m=group.get(i);
                if(m==null||m.id<=0||m.id>=next||!ids.add(m.id)||m.role<0||m.role>3||
                    m.name==null||m.name.isBlank()||m.source==null||m.name.length()>32||m.source.length()>64||
                    m.origin< -1||m.origin>=c.sites.size()||m.joined<0||m.joined>c.day()||
                    m.enlistedAtPost<0||m.enlistedAtPost>c.day()||
                    m.enlistedAtPost>0&&(m.member>=0||m.joined==0&&(group==company||m.returns>0)||
                        m.joined>0&&m.joined<m.enlistedAtPost)||
                    m.uniform<0||m.uniform>2*(Dominion.AMBER+1)||m.uniform>0&&!m.hasUniform()||
                    m.fitting<0||m.fitting>2||m.fitting!=0&&m.status!=READY&&m.status!=WOUNDED||
                    m.study<0||m.study>2||m.studiedAt<0||m.studiedAt>c.day()||(m.study==0)!=(m.studiedAt==0)||
                    m.study>0&&(m.role==0||m.fights<Barracks.VETERAN)||
                    m.orderNumber<0||m.orderNumber>0x0fff_ffff||m.former<0||m.former>3||
                    m.transferDay<0||m.transferDay>c.day()||(m.former>0)!=(m.transferDay>0)||
                    m.fights<0||m.together<0||m.together>m.fights||m.kills<0||m.wounds<0||m.returns<0||m.promoted<0||
                    m.lastBattle<0||m.lastWound<0||m.lastReturn<0||m.left<0||
                    m.lastRecovery<0||m.lastRecovery>m.lastReturn||!m.validRetirement(c))return false;
                if(group==company&&i<NAMED){
                    if(m.member!=i||m.id!=i+1||!m.name.equals(ComradeLook.name(i))||m.status<READY||m.status>DEAD)return false;
                }else if(m.member!=-1||m.id<=NAMED)return false;
                if(group==posted){
                    if(m.status!=POSTED||m.post<0||m.post>=c.sites.size())return false;
                }else if(m.post!=-1)return false;
                if(group==archive&&m.status!=DEAD&&m.status!=LEFT)return false;
                if(group==company&&i>=NAMED&&m.status!=READY&&m.status!=WOUNDED)return false;
            }
        }
        return waiting(c)<=Payroll.PLACES;
    }
}

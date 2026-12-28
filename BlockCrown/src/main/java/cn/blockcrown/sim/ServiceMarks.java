package cn.blockcrown.sim;

/** Decorations only. KIT 0..10 describe the physical outfit and identity,
 * 11..14 belong to trades / family dress. No new entity data slot or save
 * field. The six bits are also a small, bounded key for baked arm meshes. */
public final class ServiceMarks {
    private ServiceMarks(){}
    public static final int NONE=0,APPOINTED=1,ACTING=2;
    private static final int SHIFT=15,MASK=63;
    public static int apply(int kit,int design){
        return (kit&~(MASK<<SHIFT))|((design&MASK)<<SHIFT);
    }
    public static int read(int kit){return (kit>>>SHIFT)&MASK;}
    public static int grade(int design){return design&3;}
    public static int school(int design){return (design>>>2)&3;}
    public static int rank(int design){return (design>>>4)&3;}
    public static int design(Campaign c,Roster.Man m,int arm){
        if(m==null||arm<0||arm>3)return 0;
        int grade=TroopKit.grade(m.fights);
        if(grade==0||arm!=m.role)return grade;
        int school=Discipline.stored(m)>0?m.study():0;
        int group=Lineup.group(arm),rank=NONE;
        if(Lineup.eligible(m,group)&&c.lineup.leader(group)!=0){
            if(c.lineup.leader(group)==m.id)rank=APPOINTED;
            else{
                var substitute=c.lineup.leading(c,group);
                if(substitute!=null&&substitute.id==m.id)rank=ACTING;
            }
        }
        return grade|(school<<2)|(rank<<4);
    }
}

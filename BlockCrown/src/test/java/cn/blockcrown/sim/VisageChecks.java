package cn.blockcrown.sim;

import java.util.HashSet;
import static cn.blockcrown.sim.Visage.*;

/** Appearance has its own seed and no stake in battle results, equipment costs or elapsed time. */
public final class VisageChecks {
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    private static void packing(){
        int[] bits={1,5,8,11,14,17,21,24,27},sizes={16,8,8,8,8,16,8,8,8};
        check(FIELDS==bits.length&&PRESETS==32&&valid(0)&&valid(1),"shape");
        check("阔面".equals(option(FACE,5)),"face label");
        int full=1;
        for(int f=0;f<FIELDS;f++){
            check(count(f)==sizes[f]&&!label(f).isBlank(),"field "+f);
            var names=new HashSet<String>();
            for(int v=0;v<count(f);v++){
                check(!option(f,v).isBlank()&&names.add(option(f,v)),"name "+f);
                check(set(1,f,v)==(1|v<<bits[f]),"layout "+f);
                check(set(0,f,v)==set(preset(0),f,v),"first edit "+f);
                int changed=set(full,f,v);
                check(valid(changed)&&get(changed,f)==v,"round trip "+f);
                for(int j=0;j<FIELDS;j++)if(j!=f)check(get(changed,j)==get(full,j),"spill "+j);
            }
            check(set(full,f,-1)==full&&set(full,f,count(f))==full,"invalid field value");
            full=set(full,f,count(f)-1);
        }
        check(full==0x3fffffff&&set(full,-1,0)==full&&set(full,FIELDS,1)==full,"boundary");
        var faces=new HashSet<Integer>();var names=new HashSet<String>();
        for(int i=0;i<PRESETS;i++){
            int v=preset(i);
            check(v!=0&&valid(v)&&faces.add(v)&&names.add(name(i))&&!name(i).isBlank(),"preset "+i);
        }
    }
    private static void population(){
        for(int group=0;group<6;group++){
            int[] skin=new int[16],brow=new int[16];
            for(int unit=0;unit<128;unit++){
                int last=-1;
                for(int i=0;i<64;i++){
                    int code=group<4?soldier(143748,unit,group,i):local(143748,unit,group,i,group==5);
                    check(code!=0&&valid(code)&&get(code,BROW)!=last,"adjacent "+unit+"/"+i);
                    last=get(code,BROW);
                    skin[get(code,EYE)]|=1<<get(code,SKIN);
                    brow[get(code,EYE)]|=1<<last;
                }
            }
            for(int i=0;i<16;i++)check(skin[i]==255&&brow[i]==255,"locked combinations "+group+"/"+i);
        }
        for(long seed:new long[]{0,-1,143748,Long.MIN_VALUE,Long.MAX_VALUE}){
            int first=soldier(seed,-1,3,1),worker=local(seed,0,0,0,false),rolled=random(seed);
            for(int n=0;n<200;n++)random(seed+n);
            check(rolled==random(seed)&&valid(rolled)&&rolled!=0,"editor random");
            check(first==soldier(seed,-1,3,1)&&worker==local(seed,0,0,0,false),"spawn order");
        }
    }
    private static void commands() throws ReflectiveOperationException {
        Campaign c=new Campaign();c.random=1234567;
        int gold=c.gold,time=c.time,weight=c.gear.weight(),armor=c.gear.armor(),face=preset(31);
        check(c.gear.visage==0,"legacy default");
        c.command("visage",face,0);
        check(c.gear.visage==face,"saved face");
        for(int bad:new int[]{-1,Integer.MIN_VALUE,2,0x3ffffffe,0x40000001,Integer.MAX_VALUE}){
            check(!valid(bad),"invalid code");
            c.command("visage",bad,0);
            check(c.gear.visage==face,"invalid order accepted");
        }
        c.command("visage",1,3);
        c.encounter=0;c.command("visage",0,0);c.encounter=-1;
        check(c.gear.visage==face&&c.random==1234567&&c.gold==gold&&c.time==time&&
              c.gear.weight()==weight&&c.gear.armor()==armor,"appearance changed gameplay");
        try{
            Class<?> gson=Class.forName("com.google.gson.Gson");
            var json=gson.getConstructor().newInstance();
            var read=gson.getMethod("fromJson",String.class,Class.class);
            var save=(String)gson.getMethod("toJson",Object.class).invoke(json,c);
            var copy=(Campaign)read.invoke(json,save,Campaign.class);
            var old=(Campaign)read.invoke(json,save.replace(",\"visage\":"+face,""),Campaign.class);
            check(copy.gear.visage==face&&old.gear.visage==0,"save compatibility");
            System.out.println("VISAGE_SAVE new=true old=true");
        }catch(ClassNotFoundException skip){System.out.println("VISAGE_SAVE Gson unavailable");}
        c.command("visage",0,0);check(c.gear.visage==0,"restore original skin");
    }
    public static void main(String[] args) throws ReflectiveOperationException {
        packing();population();commands();
        System.out.println("VISAGE_OK presets=32 fields=9 residents=49152");
    }
}

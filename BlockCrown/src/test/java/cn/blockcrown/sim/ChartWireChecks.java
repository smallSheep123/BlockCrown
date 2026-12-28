package cn.blockcrown.sim;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;

/** The Forge packet contains one byte array with this exact payload. */
public final class ChartWireChecks {
    private static int checks;
    private static void check(boolean b){checks++;if(!b)throw new AssertionError("Wire check "+checks);}
    private static void reject(byte[] message){
        checks++;
        try{ChartWire.unpack(message);throw new AssertionError("accepted malformed map");}
        catch(IllegalArgumentException valid){}
    }
    private static byte[] roundtrip(String s){
        var bytes=ChartWire.pack(s);
        check(bytes.length<=ChartWire.PACKET_LIMIT);
        check(ChartWire.unpack(bytes).equals(s));
        return bytes;
    }
    public static void main(String[] args)throws Exception{
        roundtrip("");roundtrip("银杉 · 霜隘 · ⚔️ · 𠀀");
        byte[] packed=roundtrip("军旅名册 · 八国会盟".repeat(12000));
        check(packed.length<6000);
        for(int i:new int[]{0,1,3,4,7,packed.length-1})reject(Arrays.copyOf(packed,i));
        reject(Arrays.copyOf(packed,packed.length+1));
        byte[] bad=packed.clone();bad[bad.length-2]^=23;reject(bad);
        for(int z:new int[]{-1,1,65536,ChartWire.LIMIT,ChartWire.LIMIT+1,Integer.MAX_VALUE}){
            bad=packed.clone();ByteBuffer.wrap(bad).putInt(z);reject(bad);
        }
        reject(new byte[ChartWire.PACKET_LIMIT+1]);reject(new byte[]{0,0,0,0,-1,0});
        roundtrip("x".repeat(ChartWire.LIMIT));
        try{ChartWire.pack("z".repeat(ChartWire.LIMIT+1));throw new AssertionError("max");}
        catch(IllegalArgumentException ok){}
        Random r=new Random(719);
        for(int k:new int[]{1,2,17,512,1023,1024,1025,7000,128000,249000}){
            StringBuilder random=new StringBuilder(k);
            for(int i=0;i<k;i++)random.append((char)(0x4e00+r.nextInt(19000)));
            roundtrip(random.toString());
        }
        String stats="Gson absent";
        try{
            var type=Class.forName("com.google.gson.Gson");
            var gson=type.getConstructor().newInstance();
            String s=(String)type.getMethod("toJson",Object.class).invoke(gson,Campaign.create(143748));
            byte[] snapshot=roundtrip(s);int size=s.getBytes(StandardCharsets.UTF_8).length;
            check(snapshot.length<size/2);
            stats=size+" -> "+snapshot.length+" bytes";
        }catch(ClassNotFoundException optional){}
        System.out.println("Chart wire checks "+checks+" · "+stats);
    }
}

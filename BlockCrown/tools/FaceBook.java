import cn.blockcrown.client.VisagePaint;
import cn.blockcrown.sim.Visage;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Household;
import cn.blockcrown.sim.Audience;
import cn.blockcrown.sim.Roadfolk;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.Properties;
import java.util.StringJoiner;

/** Build the offline field guide from the same pixels used by the character renderer.
 * Run from the project root with JDK 17. No Minecraft installation or forge classes needed. */
public final class FaceBook {
    private static final int TILE=16;
    private static final int[] POSES={
        VisagePaint.REST,VisagePaint.BLINK,VisagePaint.SPEAK,VisagePaint.VOWEL,VisagePaint.FIGHT,
        VisagePaint.HURT,VisagePaint.GRIN,VisagePaint.SAD,VisagePaint.QUESTION,VisagePaint.SURPRISE,
        VisagePaint.CONCERN,VisagePaint.SOFT_REPLY,VisagePaint.ASK,VisagePaint.SMILE
    };
    // Read names, affiliations and first conversations from the release classes.
    // The gap at 32–47 is reserved for service actors, not relatives.
    private record Actor(int face,String name,String trade,String context,String quote) {
        Actor {
            if(name.isBlank()||trade.isBlank()||context.isBlank()||quote.isBlank())
                throw new IllegalArgumentException("Unfinished actor "+face);
        }
    }
    private static Actor[] cast(){
        var list=new java.util.ArrayList<Actor>();
        for(int i=0;i<Dominion.LORDS.length;i++)
            list.add(new Actor(8+i,Dominion.LORDS[i],Dominion.TITLES[i],Dominion.HOUSE[i]+"家族",Audience.recollection(i)));
        for(int i=0;i<Roadfolk.ALL.length;i++){
            var p=Roadfolk.ALL[i];
            list.add(new Actor(24+i,p.name(),p.work(),p.title(),p.first()));
        }
        for(int i=0;VisagePaint.household(48+i);i++)
            list.add(new Actor(48+i,Household.name(i),Household.trade(i),Household.kin(i),Household.greeting(i)));
        if(list.size()!=32||list.stream().map(Actor::name).distinct().count()!=list.size())
            throw new IllegalStateException("Portrait directory out of sync");
        return list.toArray(Actor[]::new);
    }
    private static final Actor[] CAST=cast();

    private static String array(String... strings){
        var result=new StringJoiner(",","[","]");
        for(String s:strings){
            result.add("\""+s.replace("\\","\\\\").replace("\"","\\\"")
                .replace("<","\\u003C").replace("\n","\\n").replace("\r","\\r")+"\"");
        }
        return result.toString();
    }

    private static String catalogue(){
        String[] eyes=new String[Visage.count(Visage.EYE)];
        Arrays.setAll(eyes,i->Visage.option(Visage.EYE,i));
        var people=new StringJoiner(",\n","[","]");
        String[] labels=new String[Visage.FIELDS];
        Arrays.setAll(labels,Visage::label);
        for(int i=0;i<Visage.PRESETS;i++){
            int code=Visage.preset(i);
            String[] data=new String[Visage.FIELDS+1];
            data[0]=Visage.name(i);
            for(int k=0;k<Visage.FIELDS;k++)data[k+1]=Visage.option(k,Visage.get(code,k));
            people.add(array(data));
        }
        for(Actor row:CAST)people.add(array(row.name,row.trade,row.context,row.quote));
        return "{\"eyes\":"+array(eyes)+",\"fields\":"+array(labels)+",\"presets\":"+Visage.PRESETS+",\"people\":"+people+"}";
    }

    // The second sheet has four strips of fourteen expressions across each row.
    // Draw complete heads again: eyebrows, scars and other features may overlap the eyes.
    private static byte[] atlas(boolean trial) throws IOException {
        int eyes=Visage.count(Visage.EYE);
        int columns=trial?4:1;
        int faces=trial?Visage.PRESETS*eyes:Visage.PRESETS+CAST.length;
        int rows=(faces+columns-1)/columns;
        var sheet=new BufferedImage(columns*POSES.length*TILE,rows*TILE,BufferedImage.TYPE_INT_RGB);
        for(int r=0;r<faces;r++){
            int code=trial?Visage.set(Visage.preset(r/eyes),Visage.EYE,r%eyes):Visage.preset(r);
            for(int c=0;c<POSES.length;c++){
                int[] texels=code!=0?VisagePaint.paint(code,POSES[c]):
                    VisagePaint.paintNamed(CAST[r-Visage.PRESETS].face,POSES[c]);
                // The entire front of the head is UV (16,16)–(31,31) on the 128px skin.
                int start=16*VisagePaint.SIZE+16;
                for(int y=0;y<TILE;y++)for(int x=0;x<TILE;x++){
                    if((texels[start+y*VisagePaint.SIZE+x]>>>24)!=255)
                        throw new IllegalStateException("Transparent face at "+r+"/"+c);
                }
                int left=((r%columns)*POSES.length+c)*TILE;
                sheet.setRGB(left,(r/columns)*TILE,TILE,TILE,texels,start,VisagePaint.SIZE);
            }
        }
        var bytes=new ByteArrayOutputStream();
        ImageIO.setUseCache(false);
        if(!ImageIO.write(sheet,"png",bytes))throw new IOException("PNG writer unavailable");
        byte[] png=bytes.toByteArray();
        var check=ImageIO.read(new ByteArrayInputStream(png));
        int w=sheet.getWidth(),h=sheet.getHeight();
        if(!Arrays.equals(sheet.getRGB(0,0,w,h,null,0,w),check.getRGB(0,0,w,h,null,0,w)))
            throw new IOException("PNG round trip changed face pixels");
        return png;
    }

    public static void main(String[] args) throws IOException {
        if(args.length!=1)throw new IllegalArgumentException("FaceBook <output.html>");
        var out=Path.of(args[0]).toAbsolutePath();
        byte[] png=atlas(false),eyes=atlas(true);
        String template=Files.readString(Path.of("tools","atelier","faces.html"));
        var properties=new Properties();
        try(var in=Files.newBufferedReader(Path.of("gradle.properties"))){
            properties.load(in);
        }
        String version=properties.getProperty("mod_version","");
        if(!version.matches("[0-9]+([.][0-9]+)+([-+][0-9A-Za-z.-]+)?"))
            throw new IOException("Missing or invalid mod_version");
        if(!template.contains("{{EYES}}")||!template.contains("{{ATLAS}}")||!template.contains("{{FOLIO}}")||!template.contains("{{VERSION}}"))
            throw new IOException("Missing portrait placeholders");
        String html=template.replace("{{ATLAS}}",Base64.getEncoder().encodeToString(png))
            .replace("{{EYES}}",Base64.getEncoder().encodeToString(eyes))
            .replace("{{FOLIO}}",catalogue()).replace("{{VERSION}}",version);
        Files.createDirectories(out.getParent());
        Files.writeString(out,html);
        System.out.printf("FaceBook %d faces x %d poses, %d eye studies, PNGs %d bytes, HTML %d bytes%n",
            Visage.PRESETS+CAST.length,POSES.length,
            Visage.PRESETS*Visage.count(Visage.EYE)*POSES.length,png.length+eyes.length,Files.size(out));
    }
}

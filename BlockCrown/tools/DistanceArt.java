import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.Random;
import javax.imageio.ImageIO;

/** A repeatable, seam-free mineral texture for the campaign far mesh. */
public final class DistanceArt {
    static final int SIZE=256;
    static final double[][] field=new double[SIZE][SIZE];
    static void octave(Random rng,int scale,double amount){
        int n=SIZE/scale;
        double[][] grid=new double[n][n];
        for(int i=0;i<n;i++)for(int j=0;j<n;j++)grid[i][j]=rng.nextDouble()*2-1;
        for(int i=0;i<SIZE;i++)for(int j=0;j<SIZE;j++){
            int x=i/scale,z=j/scale,a=(x+1)%n,b=(z+1)%n;
            double u=(i%scale)/(double)scale,v=(j%scale)/(double)scale;
            field[i][j]+=amount*((1-v)*((1-u)*grid[x][z]+u*grid[a][z])+v*((1-u)*grid[x][b]+u*grid[a][b]));
        }
    }
    public static void main(String[] args)throws Exception{
        var rng=new Random(811237);
        octave(rng,32,14);octave(rng,16,18);octave(rng,8,14);
        octave(rng,4,14);octave(rng,2,15);octave(rng,1,18);
        var out=Path.of("src/main/resources/assets/blockcrown/textures/terrain");
        Files.createDirectories(out);
        var img=new BufferedImage(SIZE,SIZE,BufferedImage.TYPE_INT_RGB);
        for(int x=0;x<SIZE;x++)for(int z=0;z<SIZE;z++){
            double grit=field[x][z]+(field[x][z]-field[(x+1)%SIZE][(z+2)%SIZE])*.32;
            int c=(int)Math.max(200,Math.min(244,222+grit*.38));
            img.setRGB(x,z,0x010101*c);
        }
        ImageIO.write(img,"png",out.resolve("grain.png").toFile());
    }
}

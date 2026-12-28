import java.io.File;
import java.nio.file.Path;
import net.minecraftforge.srgutils.IMappingFile;

/** Compose the locally installed Mojang -> obfuscated and obfuscated -> SRG mappings. */
final class MakeMappings {
    public static void main(String[] args) throws Exception {
        IMappingFile named = IMappingFile.load(new File(args[0]));
        IMappingFile runtime = IMappingFile.load(new File(args[1]));
        IMappingFile mapping = named.chain(runtime);
        String client = "net/minecraft/client/Minecraft";
        if (!client.equals(mapping.remapClass(client)) ||
                !mapping.getClass(client).remapMethod("getInstance", "()L" + client + ";").startsWith("m_")) {
            throw new IllegalArgumentException("Incompatible SRG or Mojang mapping inputs");
        }
        mapping.write(Path.of(args[2]), IMappingFile.Format.TSRG2, false);
    }
}

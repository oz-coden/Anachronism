import java.nio.file.Path;

public class FinishArt {
    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0], "assets/anachronism/textures");
        BundleArt.generate(root);
        WeaponArt.generate(root);
        EntityArt.generate(root);
        CopperArt.generate(root);
        StoneArt.generate(root);
        MachineArt.generate(root);
    }
}

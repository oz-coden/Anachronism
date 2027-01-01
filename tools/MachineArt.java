import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/** Original, deterministic 16-pixel machine textures. */
public final class MachineArt {
    private static final String[] AGES = {"", "exposed_", "weathered_", "oxidized_"};
    // Outline, shadow, body, bevel, glint, patina.
    private static final int[][] METAL = {
        {0x512d31,0x914432,0xc66b41,0xe99158,0xffc78a,0xa95739},
        {0x493334,0x805041,0xad7454,0xd09369,0xf0bd88,0x678c73},
        {0x293e3b,0x426554,0x739779,0x96b58c,0xc8d5a3,0x418d7b},
        {0x193b3c,0x28685e,0x409681,0x69b79a,0xa2dcc0,0x317d73}
    };
    private static final int INK=0x27232c, DARK=0x433d45, STEEL=0x77747a,
        EDGE=0xaaa6a0, SILVER=0xd8d2be, RED=0xdc432d, HOT=0xff9a43,
        LIGHT=0xffefac, WHITE=0xfffbdc;
    private final BufferedImage image = new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB);

    private MachineArt() {}

    private void p(int x,int y,int c) {
        image.setRGB(x,y,0xff000000 | c);
    }

    private void box(int x,int y,int w,int h,int c) {
        for(int j=y;j<y+h;j++) for(int i=x;i<x+w;i++) p(i,j,c);
    }

    private void bevel(int x,int y,int w,int h,int hi,int mid,int lo) {
        box(x,y,w,h,mid);
        box(x,y,w,1,hi); box(x,y,1,h,hi);
        box(x,y+h-1,w,1,lo); box(x+w-1,y,1,h,lo);
    }

    private void save(Path dir,String name) throws IOException {
        Path target=dir.resolve(name+".png");
        try(var bytes=Files.newOutputStream(target,StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING,StandardOpenOption.WRITE,
                LinkOption.NOFOLLOW_LINKS);
            var out=new MemoryCacheImageOutputStream(bytes)) {
            if(!ImageIO.write(image,"png",out)) throw new IOException("PNG writer unavailable");
        }
    }

    private void copper(int age) {
        int[] m=METAL[age];
        box(0,0,16,16,m[2]);
        // Small, fixed islands of tarnish rather than per-pixel noise.
        for(int i=0;i<4+age*2;i++) {
            int x=(i*7+3)%14, y=(i*5+i/3+2)%15;
            box(x,y,2,1,m[5]);
            if((i&1)==0) p(x+1,y+1,m[5]);
        }
    }

    private void bolt(int x,int y,int[] m) {
        box(x,y,2,2,m[0]); p(x,y,m[4]); p(x+1,y,m[3]);
    }

    private void bulb(int age,boolean lit,boolean powered) {
        int[] m=METAL[age];
        copper(age);
        for(int y=0;y<16;y++) for(int x=0;x<16;x++) {
            int u=Math.min(x,15-x), v=Math.min(y,15-y);
            int d=Math.min(u,v), sum=u+v;
            if(d==0) p(x,y,m[0]);
            else if(d==1) p(x,y,x+y<15?m[3]:m[1]);
            if(d>=2 && sum>=7) p(x,y,m[0]);
            if(d>=3 && sum>=8) {
                int c=lit?0xe88835:0x44353a;
                if(d>=4 && sum>=10) c=lit?0xffcb60:0x594249;
                if(d>=5 && sum>=11) c=lit?LIGHT:0x382e38;
                if(d>=6) c=lit?WHITE:0x282632;
                p(x,y,c);
            }
        }
        // The glass catchlight and two filament feet remain when switched off.
        box(5,4,3,1,lit?WHITE:0x94716a);
        p(4,5,lit?LIGHT:0x79616a);
        for(int x:new int[]{6,9}) {
            box(x,9,1,3,lit?0xffb544:0x836054);
            p(x,8,lit?WHITE:0xb0805c);
        }
        box(7,9,2,1,lit?WHITE:0xb0805c);
        for(int x:new int[]{2,12}) for(int y:new int[]{2,12}) bolt(x,y,m);
        // Separate perimeter contacts: four bright bars, independent of the lens.
        for(int i=5;i<=10;i++) {
            int c=powered?(i==5||i==10?RED:LIGHT):INK;
            p(i,1,c); p(i,14,c); p(1,i,c); p(14,i,c);
            int b=powered?RED:m[0];
            p(i,2,b); p(i,13,b); p(2,i,b); p(13,i,b);
        }
    }

    private void chest(int age,String face) {
        int[] m=METAL[age];
        copper(age);
        // Horizontal faces sample [1,15) on both axes.
        if(face.equals("rim")) {
            box(0,0,16,16,m[0]);
            bevel(1,1,14,14,m[1],INK,m[0]);
            box(1,6,14,1,m[0]);
            for(int x:new int[]{3,11}) {
                box(x,5,2,3,m[1]); box(x,5,2,1,m[4]);
                p(x,6,m[3]); p(x,7,m[0]);
            }
            return;
        }
        if(face.equals("top")||face.equals("bottom")) {
            boolean top=face.equals("top");
            for(int y=1;y<15;y++) for(int x=1;x<15;x++) {
                int d=Math.min(Math.min(x,15-x),Math.min(y,15-y));
                if(d==1) p(x,y,m[0]);
                if(d==2) p(x,y,x+y<15?m[4]:m[1]);
                if(d==3) p(x,y,x+y<15?m[1]:m[3]);
                if(!top && d>3 && (x==6||x==9)) p(x,y,m[1]);
            }
            if(top) {
                for(int x:new int[]{4,10}) for(int y:new int[]{4,10}) bolt(x,y,m);
                for(int y=5;y<=10;y++) for(int x=5;x<=10;x++) {
                    int r=Math.abs(2*x-15)+Math.abs(2*y-15);
                    if(r==6) p(x,y,x+y<15?m[1]:m[3]);
                }
            } else {
                for(int x:new int[]{2,11}) for(int y:new int[]{2,11})
                    bevel(x,y,3,3,m[2],m[1],m[0]);
            }
            return;
        }
        // Lid v=2..6.5, body v=7..16. Keep both sections aligned.
        for(int y=2;y<16;y++) {
            p(1,y,m[0]); p(14,y,m[0]);
            p(2,y,m[3]); p(13,y,m[1]);
        }
        box(1,2,14,1,m[0]); box(2,3,12,1,m[4]);
        box(2,5,12,1,m[1]); box(1,6,14,1,m[0]);
        box(1,7,14,1,m[0]); box(2,8,12,1,m[3]);
        box(2,14,12,1,m[1]); box(1,15,14,1,m[0]);
        for(int x:new int[]{3,11}) {
            bolt(x,12,m);
            p(x,4,m[1]); p(x+1,4,m[4]);
        }
        switch(face) {
            case "front" -> {
                // Escutcheon behind the model's separate iron latch.
                box(6,4,4,6,m[0]); box(5,5,6,3,m[1]);
                box(6,5,4,4,m[0]); box(6,9,4,1,m[3]);
                box(7,10,2,1,m[0]); p(6,5,m[4]);
            }
            case "back" -> {
                for(int x:new int[]{3,11}) {
                    box(x,4,2,6,m[0]); box(x,8,2,1,m[3]);
                    p(x,9,m[4]);
                }
            }
            case "side" -> {
                box(5,9,6,3,m[1]); box(6,10,4,2,m[0]);
                box(5,10,1,2,m[3]); box(5,12,6,1,m[3]);
                box(6,11,4,1,m[1]);
            }
            default -> throw new IllegalArgumentException(face);
        }
    }

    private void housing() {
        box(0,0,16,16,INK);
        bevel(1,1,14,14,SILVER,STEEL,DARK);
        bevel(2,2,12,12,DARK,EDGE,SILVER);
        for(int x:new int[]{1,13}) for(int y:new int[]{1,13}) {
            box(x,y,2,2,DARK); p(x,y,SILVER); p(x+1,y,STEEL);
        }
    }

    private void crafter(String face,boolean active) {
        housing();
        int lamp=active?LIGHT:0x542e37, border=active?RED:INK;
        switch(face) {
            case "top" -> {
                box(2,2,12,12,active?HOT:0x472e31);
                for(int y=3;y<=11;y+=4) for(int x=3;x<=11;x+=4) {
                    bevel(x,y,3,3,active?WHITE:0xf0ab68,
                        active?LIGHT:0xc57a48,active?0xe47331:0x824433);
                }
                for(int x:new int[]{6,10}) for(int y:new int[]{6,10}) p(x,y,lamp);
            }
            case "front" -> {
                bevel(3,3,10,10,DARK,INK,SILVER);
                box(4,5,8,6,0x191923);
                box(5,4,6,1,border); box(5,11,6,1,border);
                for(int x=5;x<=10;x++) {
                    int y=6+Math.min(x-5,10-x);
                    box(x,y,1,2,active?WHITE:STEEL);
                }
                for(int x:new int[]{3,12}) box(x,6,1,4,lamp);
                box(5,12,6,1,active?HOT:STEEL);
            }
            case "back" -> {
                box(3,3,10,10,DARK);
                for(int y=4;y<=11;y++) for(int x=4;x<=11;x++) {
                    int r=Math.abs(2*x-15)+Math.abs(2*y-15);
                    if(r<=10) p(x,y,border);
                    if(r<=6) p(x,y,lamp);
                    if(r<=2) p(x,y,active?WHITE:INK);
                }
                for(int x:new int[]{3,11}) for(int y:new int[]{3,11}) {
                    box(x,y,2,2,STEEL); p(x,y,SILVER);
                }
                box(7,12,2,2,border);
            }
            case "side" -> {
                bevel(3,3,10,10,DARK,STEEL,SILVER);
                for(int y:new int[]{4,6,8}) {
                    box(5,y,6,1,INK); box(5,y+1,6,1,EDGE);
                }
                box(3,10,10,3,border); box(4,11,8,1,lamp);
                if(active) box(5,10,6,1,HOT);
                for(int x:new int[]{3,12}) box(x,4,1,5,active?LIGHT:DARK);
            }
            case "bottom" -> {
                bevel(3,3,10,10,DARK,STEEL,EDGE);
                bevel(5,5,6,6,EDGE,DARK,INK);
                for(int y:new int[]{6,8}) box(6,y,4,1,INK);
                for(int x:new int[]{3,11}) for(int y:new int[]{3,11}) {
                    box(x,y,2,2,INK); p(x,y,EDGE);
                }
            }
            default -> throw new IllegalArgumentException(face);
        }
    }

    public static void generate(Path root) throws IOException {
        Path dir=root.resolve("block");
        if(Files.isSymbolicLink(dir)) throw new IOException("Unexpected block symlink");
        Files.createDirectories(dir);
        MachineArt art=new MachineArt();
        for(int age=0;age<AGES.length;age++) {
            String prefix=AGES[age]+"copper_";
            for(int state=0;state<4;state++) {
                boolean lit=(state&2)!=0, powered=(state&1)!=0;
                art.bulb(age,lit,powered);
                art.save(dir,prefix+"bulb"+(lit?"_lit":"")+(powered?"_powered":""));
            }
            for(String face:new String[]{"front","side","back","top","bottom","rim"}) {
                art.chest(age,face);
                art.save(dir,prefix+"chest_"+face);
            }
        }
        for(String face:new String[]{"front","back","side","top","bottom"}) {
            art.crafter(face,false);
            art.save(dir,"crafter_"+face);
            if(!face.equals("bottom")) {
                art.crafter(face,true);
                String suffix=face.equals("front")||face.equals("top")?"_crafting":"_triggered";
                art.save(dir,"crafter_"+face+suffix);
            }
        }
    }
}

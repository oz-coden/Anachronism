import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/** Original, deterministic 64x64 entity textures. */
public final class EntityArt {
    private EntityArt() {}

    private static final int TOP=0, BOTTOM=1, WEST=2, FRONT=3, EAST=4, BACK=5;
    private static final int[] METAL={
        0x191b24,0x353441,0x565260,0x77737e,0x9996a0,
        0xbab8bf,0xd3d2d7,0xe9e8ea,0xf9f9f7,0xffffff
    };
    private static final int[] AIR={
        0x171c3c,0x28315c,0x394b80,0x506ba0,0x7195c5,
        0x92bce0,0xb5e0f2,0xd9f6ff,0xf5ffff,0x89fff0
    };

    @FunctionalInterface
    private interface Paint {
        int pixel(int face,int x,int y,int w,int h);
    }

    private static final class Sheet {
        final BufferedImage image=new BufferedImage(64,64,BufferedImage.TYPE_INT_ARGB);
        final boolean[] used=new boolean[4096];

        void face(int u,int v,int w,int h,int f,Paint paint) {
            for(int y=0;y<h;y++) for(int x=0;x<w;x++) {
                int a=u+x,b=v+y;
                if(a<0||b<0||a>=64||b>=64||used[b*64+a])
                    throw new IllegalStateException("Invalid UV: "+a+","+b);
                used[b*64+a]=true;
                image.setRGB(a,b,paint.pixel(f,x,y,w,h));
            }
        }

        // Mojmaps ModelPart.Cube: two caps above the four lateral faces.
        void box(int u,int v,int w,int h,int d,Paint paint) {
            face(u+d,v,w,d,TOP,paint);
            face(u+d+w,v,w,d,BOTTOM,paint);
            face(u,v+d,d,h,WEST,paint);
            face(u+d,v+d,w,h,FRONT,paint);
            face(u+d+w,v+d,d,h,EAST,paint);
            face(u+2*d+w,v+d,w,h,BACK,paint);
        }
    }

    private static int metal(int i) {
        return 0xff000000|METAL[Math.max(0,Math.min(9,i))];
    }
    private static int air(int i) { return 0xff000000|AIR[i]; }
    private static int mist(int i,int alpha) { return (alpha<<24)|AIR[i]; }
    private static boolean edge(int x,int w) { return x==0||x==w-1; }
    private static int pattern(String[] rows,int x,int y) {
        return rows[y].charAt(x)-'0';
    }

    private static int plate(int f,int x,int y,int w,int h) {
        int n=switch(f) {
            case TOP -> 7;
            case BOTTOM -> 3;
            case FRONT -> 6;
            case BACK -> 5;
            default -> 5;
        };
        if(y==0)n++;
        if(y==h-1&&h>1)n-=2;
        if(x==0)n++;
        if(x==w-1&&w>1)n--;
        if(w>=5&&x==1&&y>0&&y<h-1)n++;
        return n;
    }

    private static final String[] GOLEM_FACE={
        "4555555554",
        "6733673365",
        "6211261124",
        "5211221124",
        "5654444564",
        "3443323443"
    };
    private static final String[] CHEST={
        "34444443",
        "67555564",
        "76222254",
        "65222254",
        "54444443",
        "45555554",
        "23333332"
    };
    private static final String[] BADGE={"7885","3093","4332"};

    private static Sheet golem() {
        Sheet s=new Sheet();
        // Neutral luminance keeps all four multiplicative oxidation tints legible.
        s.box(0,0,10,6,8,(f,x,y,w,h)->{
            if(f==FRONT)return metal(pattern(GOLEM_FACE,x,y));
            int n=plate(f,x,y,w,h);
            if(f==WEST||f==EAST) {
                int a=f==WEST?x:w-1-x;
                if(y==0)n=4;
                if(a==2&&y==2)n=8;
                if(a==2&&y==3)n=2;
                if(a==5&&y>=2&&y<=3)n=3;
            }
            if(f==BACK) {
                if(y==0)n=4;
                if(x>=3&&x<=6&&(y==2||y==3))n=y==2?2:7;
                if((x==1||x==8)&&y==4)n=8;
            }
            return metal(n);
        });
        // Nose bridge and dark underside.
        s.box(38,0,2,3,2,(f,x,y,w,h)->{
            if(f==FRONT)return metal(y==0?8-x:y==1?7-2*x:4-x);
            return metal(f==TOP?8:f==BOTTOM?2:5-y);
        });
        // Both raised eyes use the same 2x2 front at (51,1).
        s.box(50,0,2,2,1,(f,x,y,w,h)->{
            if(f==FRONT)return metal(y==0&&x==0?9:y==0?1:0);
            return metal(f==TOP?3:1);
        });
        // Folded crown with a raised perimeter and antenna socket.
        s.box(0,52,11,1,9,(f,x,y,w,h)->{
            if(f==TOP) {
                int r=Math.min(Math.min(x,w-1-x),Math.min(y,h-1-y));
                if(r==0)return metal(y==0||x==0?9:5);
                if(Math.abs(x-5)<=1&&Math.abs(y-4)<=1)return metal(3);
                if((x==2||x==8)&&(y==2||y==6))return metal(9);
                return metal(r==1?6:7);
            }
            if(f==BOTTOM)return metal(3);
            return metal(edge(x,w)?5:x==1||x==2?9:7);
        });
        s.box(38,6,2,3,2,(f,x,y,w,h)->
            metal(f==TOP?7:f==BOTTOM?2:y==0?3:y==2?4:8-3*x));
        s.box(46,6,4,2,4,(f,x,y,w,h)->{
            if(f==TOP)return metal(edge(x,w)&&edge(y,h)?5:edge(x,w)||edge(y,h)?7:9);
            if(f==BOTTOM)return metal(3);
            return metal(y==0?(x==1?9:7):edge(x,w)?3:5);
        });
        s.box(0,15,8,7,6,(f,x,y,w,h)->{
            if(f==FRONT)return metal(pattern(CHEST,x,y));
            int n=plate(f,x,y,w,h);
            if(f==BACK&&x>=2&&x<=5&&y>=1&&y<=4) {
                n=(y==1||y==4)?7:(x==2||x==5)?3:2;
            }
            if((f==WEST||f==EAST)&&y==2&&x>=2&&x<=3)n=2;
            return metal(n);
        });
        s.box(38,25,4,3,1,(f,x,y,w,h)->
            metal(f==FRONT?pattern(BADGE,x,y):f==TOP?8:3));
        s.box(0,41,10,2,8,(f,x,y,w,h)->{
            if(f==TOP)return metal(edge(x,w)||edge(y,h)?7:4);
            if(f==BOTTOM)return metal(3);
            if((x==1||x==w-2)&&y==0)return metal(9);
            if(f==FRONT&&(x==4||x==5))return metal(y==0?8:5);
            return metal(y==0?6:3);
        });
        // Shared arm/leg UVs are mirrored by the model, not duplicated here.
        s.box(0,29,3,7,4,(f,x,y,w,h)->{
            if(f<TOP+2)return metal(plate(f,x,y,w,h));
            if(y==0)return metal(7);
            if(y==2||y==4)return metal(3);
            if(y==3)return metal(x==1?5:2);
            if(y==1&&(f==WEST||f==EAST)&&x==1)return metal(9);
            return metal(plate(f,x,y,w,h));
        });
        s.box(36,16,4,2,5,(f,x,y,w,h)->{
            if(f==TOP)return metal(edge(x,w)||edge(y,h)?7:4);
            if(f==BOTTOM)return metal(y==2?2:edge(x,w)?4:5);
            return metal(y==0?(x==1?9:7):(x==2?2:4));
        });
        s.box(16,29,4,5,5,(f,x,y,w,h)->{
            if(f==TOP)return metal(3);
            if(f==BOTTOM)return metal(y==1||y==3?2:4);
            if(y==0)return metal(3);
            if(y==2)return metal(4);
            if(y==4)return metal(2);
            return metal(x==1?8:edge(x,w)?5:6);
        });
        s.box(38,31,4,2,1,(f,x,y,w,h)->{
            if(f==TOP)return metal(x==1?9:7);
            if(f==BOTTOM)return metal(2);
            return metal(y==0?edge(x,w)?5:7:3);
        });
        return s;
    }

    private static final String[] WIND_FACE={
        "45677654",
        "34566543",
        "21033012",
        "09800890",
        "13722731",
        "23455432",
        "12233221"
    };
    private static final String[] WIND_SIDE={
        "34556654",
        "23445543",
        "12233454",
        "01122343",
        "12344332",
        "23432221",
        "12221111"
    };

    private static int blade(int f,int x,int y,int w,int h) {
        // The rear face traverses the blade in the opposite direction.
        if(f==WEST)return mist(y==0?5:4,x==0?58:86);
        if(f==EAST)return mist(y==0?7:6,x==0?190:162);
        int t=f==BACK?w-1-x:x;
        int p=t*7/(w-1);
        if(f==TOP||f==BOTTOM) {
            int a=p<2?48:p<5?112:165;
            return mist(f==TOP?(p>=5?7:6):4,f==BOTTOM?a-20:a);
        }
        if(y==0) {
            if(p==0)return 0;
            return mist(p<3?5:p<5?6:p==6?8:7,p<3?97:p<5?158:215);
        }
        if(p==7)return 0;
        return mist(p<2?4:p<5?5:6,p<2?72:p<5?138:181);
    }

    private static Sheet breeze() {
        Sheet s=new Sheet();
        s.box(0,0,8,7,8,(f,x,y,w,h)->{
            if(f==FRONT)return air(pattern(WIND_FACE,x,y));
            if(f==WEST||f==EAST)
                return air(pattern(WIND_SIDE,f==WEST?w-1-x:x,y));
            if(f==TOP) {
                int r=Math.min(Math.min(x,7-x),Math.min(y,7-y));
                if(r==0)return air(4);
                if((x==2&&y>=2&&y<=4)||(y==2&&x>=3&&x<=5))return air(7);
                if((x==5&&y>=3&&y<=5)||(y==5&&x>=2&&x<=4))return air(3);
                return air(r==1?5:6);
            }
            if(f==BOTTOM)return air(edge(x,w)||edge(y,h)?1:2);
            int k=Math.abs(2*x-7)/2;
            if(y==0)return air(5);
            if(y==6)return air(1);
            if(y==2+k||y==3+k)return air(y==2+k?4:2);
            return air(y<3?3:2);
        });
        s.box(32,10,2,4,2,(f,x,y,w,h)->{
            if(f==TOP)return air(x==y?8:7);
            if(f==BOTTOM)return air(2);
            return air(y==0?7:y==1?6-x:y==2?4-x:3-x);
        });
        // Faceted central jewel, equally readable on every rotating face.
        s.box(32,0,4,4,4,(f,x,y,w,h)->{
            boolean a=edge(x,w),b=edge(y,h);
            if(a&&b)return air(f==BOTTOM?2:3);
            if(!a&&!b)return air(x==1&&y==1?8:9);
            return air(y==0?7:y==3?4:x==0?6:5);
        });
        s.box(0,16,8,2,2,EntityArt::blade);
        s.box(0,21,6,2,2,EntityArt::blade);
        s.box(0,26,4,2,2,EntityArt::blade);
        s.box(32,18,2,2,2,(f,x,y,w,h)->{
            if(f==TOP)return mist(8,235);
            if(f==BOTTOM)return mist(4,126);
            return mist(y==0?7-x:5-x,y==0?225:155);
        });
        return s;
    }

    private static void save(Path file,Sheet sheet) throws IOException {
        try(OutputStream out=Files.newOutputStream(file,StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING,StandardOpenOption.WRITE,
                LinkOption.NOFOLLOW_LINKS);
            MemoryCacheImageOutputStream png=new MemoryCacheImageOutputStream(out)) {
            if(!ImageIO.write(sheet.image,"png",png))throw new IOException("PNG writer unavailable");
        }
    }

    public static void generate(Path root) throws IOException {
        Sheet wind=breeze(),copper=golem();
        Path dir=root.resolve("entity");
        if(Files.isSymbolicLink(dir))throw new IOException("Symbolic entity directory");
        Files.createDirectories(dir);
        save(dir.resolve("breeze.png"),wind);
        save(dir.resolve("copper_golem.png"),copper);
    }
}

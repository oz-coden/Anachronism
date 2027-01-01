import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageOutputStream;

public final class CopperArt {
    private static final String[] AGE={"","exposed_","weathered_","oxidized_"};
    private static final int[][] METAL={
        {0x492b2b,0x733b31,0x9e4c36,0xc86b43,0xe68b58,0xffb77a,0xffda9c},
        {0x493332,0x704637,0x93593f,0xb67550,0xd49165,0xedb184,0xffd5a0},
        {0x293c38,0x385749,0x50745b,0x709477,0x8db292,0xadd0a7,0xcce3b6},
        {0x183b39,0x245749,0x327864,0x489881,0x68b79b,0x8bd4b5,0xb5ebcc}
    };
    private final Path root;
    private final int age;
    private BufferedImage image;

    private CopperArt(Path root,int age){this.root=root;this.age=age;}

    public static void generate(Path root) throws IOException {
        for(String dir:new String[]{"block","item"}){
            Path p=root.resolve(dir);
            if(Files.isSymbolicLink(p))throw new IOException("Symbolic directory: "+p);
            Files.createDirectories(p);
        }
        for(int a=0;a<4;a++){
            CopperArt art=new CopperArt(root,a);
            art.grate();art.bars();art.chain();art.lantern();
            art.door(true);art.door(false);art.doorItem();
            art.trapdoor();art.chiseled();
            if(a==0)art.torch();
        }
    }

    private void start(){image=new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB);}
    private void save(String folder,String name) throws IOException {
        Path p=root.resolve(folder).resolve(AGE[age]+name+".png");
        if(Files.isSymbolicLink(p))throw new IOException("Symbolic file: "+p);
        try(var stream=Files.newOutputStream(p);
            var out=new MemoryCacheImageOutputStream(stream)){
            if(!ImageIO.write(image,"png",out))throw new IOException("PNG writer unavailable");
        }
    }
    private void block(String n)throws IOException{save("block",n);}
    private void item(String n)throws IOException{save("item",n);}
    private static int noise(int x,int y){
        int v=x*1973+y*9277+89173;
        v=(v^(v>>>13))*1274126177;
        return (v^(v>>>16))&255;
    }
    private void rgb(int x,int y,int c){image.setRGB(x,y,0xff000000|c);}
    private void metal(int x,int y,int k){
        int a=age;
        int n=noise(x/2,y/2)*3+noise(x,y);
        if(a==1&&n<204)a=2;
        else if(a==2&&n>812)a=1;
        else if(a==2&&n<205)a=3;
        rgb(x,y,METAL[a][Math.max(0,Math.min(6,k))]);
    }
    private void stamp(int x,int y,String... rows){
        for(int j=0;j<rows.length;j++)for(int i=0;i<rows[j].length();i++){
            char c=rows[j].charAt(i);
            if(c=='.')continue;
            if(c>='0'&&c<='6')metal(x+i,y+j,c-'0');
            else rgb(x+i,y+j,switch(c){
                case 'a'->0x278e85;case 'b'->0x46d4b6;
                case 'c'->0x8fffe0;case 'd'->0xe0fff0;
                case 'g'->0xffcf78;default->0x955433;
            });
        }
    }
    private static int edge(int v){return Math.min(v,15-v);}
    private static int rim(int x,int y){
        int d=Math.min(edge(x),edge(y));
        boolean lit=x==d||y==d;
        return switch(d){case 0->lit?3:1;case 1->lit?5:2;case 2->lit?2:4;default->3;};
    }
    private void rivets(){
        for(int x:new int[]{1,13})for(int y:new int[]{1,13})
            stamp(x,y,"52","21");
    }

    private void grate()throws IOException{
        start();
        for(int y=0;y<16;y++)for(int x=0;x<16;x++){
            int u=x%5,v=y%5;
            if(edge(x)==0||edge(y)==0){metal(x,y,x==15||y==15?1:4);continue;}
            if(u==0||v==0)metal(x,y,u==0&&v==0?5:3);
            else if(u==1||v==1)metal(x,y,u==1&&v==1?2:1);
            else if(u==4&&v==4)metal(x,y,4);
        }
        block("copper_grate");
    }
    private void bars()throws IOException{
        start();
        for(int y=0;y<16;y++)for(int x=0;x<16;x++){
            int u=edge(x);
            boolean rail=y==2||y==3||y==12||y==13;
            boolean post=u==7||u==2||u==3;
            if(!post&&!rail)continue;
            int k=rail?(y==2||y==12?4:1):
                (x==2||x==7||x==12?4:2);
            if(rail&&post)k=(y==2||y==12)?5:2;
            if(u==7&&(y==4||y==14))k=1;
            metal(x,y,k);
        }
        block("copper_bars");
    }
    private void chain()throws IOException{
        start();
        for(int plane=0;plane<2;plane++)for(int y=0;y<16;y++){
            int v=(y+4*plane)%8;
            int x=3*plane;
            if(v==0||v==5){
                metal(x+1,y,v==0?5:1);
                metal(x,y,v==0?4:2);metal(x+2,y,v==0?3:1);
            }else if(v<5){
                metal(x,y,v==1?5:4);metal(x+2,y,v==4?1:2);
            }else metal(x+1,y,v==6?2:4);
        }
        block("copper_chain");
        start();
        for(int i=0;i<3;i++){
            int x=9-4*i,y=1+4*i;
            stamp(x,y,"..451.",".54.31","43..21","42..1.",".231..","..1...");
        }
        stamp(8,5,".51","431","21.");
        stamp(4,9,".51","431","21.");
        item("copper_chain");
    }
    private void lantern()throws IOException{
        start();
        // Separate metal cap, horizontal faces, side window and suspension strips.
        for(int y=0;y<9;y++)for(int x=0;x<12;x++){
            int u=x%6,v=y-3;
            int k=y<3?(y==0?4:2):
                (u==0||v==0?4:u==5||v==5?1:3);
            if(y>=3&&u>=2&&u<=3&&v>=2&&v<=3)k=2;
            metal(x,y,k);
        }
        stamp(0,0,"4553","3221");
        stamp(1,7,"4553","2111");
        stamp(0,9,"455432","3bccb1","4cddc2","3cddc1","3bccb1","4aaaa2","322211");
        stamp(12,0,".43.","42.2","4..2","3..1",".21.");
        stamp(12,5,".43.","42.2","4..2",".21.");
        stamp(10,9,".453.","42.21","4...1","3...1",".211.");
        block("copper_lantern");
        start();
        stamp(3,0,
            "....43....",
            "...4..2...",
            "...3..1...",
            "....21....",
            "..455432..",
            "..322211..",
            ".45555432.",
            "14abbbba21",
            "13bccdcb21",
            "14cddddc21",
            "13cddddc21",
            "13bccdcb21",
            "12abbbba11",
            "1455443321",
            ".32222211.",
            "..11..11..");
        item("copper_lantern");
    }
    private void torch()throws IOException{
        start();
        stamp(7,6,"dc","cb","ba","54","31","42","32","42","31","21");
        block("copper_torch");
    }
    private void door(boolean top)throws IOException{
        start();
        for(int y=0;y<16;y++)for(int x=0;x<16;x++){
            int u=edge(x),v=top?y:15-y;
            int k;
            if(u<3)k=x==0||x==15?1:x==1?5:x==14?2:3;
            else if(v<3)k=v==0?1:v==1?(top?5:3):2;
            else if(v>=13)k=v==13?1:v==14?4:3;
            else if(top){
                if(u==3||v==3||v==12)k=x==3||v==3?1:4;
                else if(u==7)k=x==7?4:2;
                else if(v==7||v==8)k=v==7?4:2;
                else continue;
            }else{
                int r=Math.abs(2*x-15)+Math.abs(2*y-15);
                k=u==3||v==3||v==12?1:u==4||v==4||v==11?4:
                    r==6?1:r==4?5:r==2?2:3;
            }
            metal(x,y,k);
        }
        for(int y:new int[]{top?3:10,top?11:2})stamp(0,y,"432","211");
        if(!top)stamp(12,1,"210","5g1","321",".1.");
        block("copper_door_"+(top?"top":"bottom"));
    }
    private void doorItem()throws IOException{
        start();
        stamp(4,0,"45555432","43222221","42..3.21","32..3.21",
            "43444321","32..3.21","32..3.21","43222221",
            "45544321","321112g1","32444221","32313221",
            "32444221","32111221","43333321","21111111");
        item("copper_door");
    }
    private void trapdoor()throws IOException{
        start();
        for(int y=0;y<16;y++)for(int x=0;x<16;x++){
            int u=edge(x),v=edge(y);
            if(u<3||v<3)metal(x,y,rim(x,y));
            else if(u==7||v==7)metal(x,y,x==7||y==7?4:2);
            else if(u==3&&v==3)metal(x,y,3);
        }
        rivets();stamp(7,7,"52","21");
        stamp(3,0,"432","211");stamp(10,0,"432","211");
        block("copper_trapdoor");
    }
    private void chiseled()throws IOException{
        start();
        for(int y=0;y<16;y++)for(int x=0;x<16;x++){
            int u=edge(x),v=edge(y),d=Math.min(u,v);
            int r=14-u-v;
            int k=rim(x,y);
            if(d>=3){
                k=switch(r){
                    case 0->5;case 1->2;case 2->1;
                    case 3->x+y<15?5:2;case 4->3;case 5->1;
                    default->u==v?4:3;
                };
                if(d==3&&Math.max(u,v)<6)k=2;
                if(d==4&&u==v)k=5;
            }
            metal(x,y,k);
        }
        block("chiseled_copper");
    }
}
